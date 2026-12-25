# Deploying DesignGen to Yandex Cloud (`deploy/yc` + `deploy/ansible`)

Runbook for the cloud environments. `deploy/yc` creates and inspects **cloud resources** (`yc` + `aws` CLI, bash),
`deploy/ansible` configures the **VM** and rolls out the application. State of an environment (ids, hosts, IP) lives in
`deploy/yc/.state/<env>.json` (git-ignored; secrets are never written there).

The `test` environment exists and is verified end to end (see "Verified state" at the bottom). `prod` uses the same scripts
with `ENV=prod` and bigger sizes; it has not been created yet.

## 1. Architecture

One always-on VM runs the application (API **and** queue consumer in one process, Spring profiles `yc-prod,api,single`)
behind Caddy (HTTPS on `<ip-with-dashes>.sslip.io`, no domain needed). Everything stateful is a managed service.

```
internet ─443─▶ VM designgen-<env>-app
                 ├─ Caddy 2.8 (host network, bound to the VM's private IP; Let's Encrypt for <ip>.sslip.io)
                 └─ designgen container (host network, :8080, uid 1000, image tag = git commit)
                      ├─ Managed PostgreSQL 16 + pgvector   :6432 (pooler; :5432 is not reachable in MDB)
                      ├─ Managed Redis (Valkey 7.2)          :6379, inside the private subnet
                      ├─ Message Queue (YMQ): <prefix>-tasks ──redrive after 3 receives──▶ <prefix>-tasks-dlq
                      ├─ Object Storage bucket designgen-<env>-<suffix> (static service-account key)
                      └─ 127.0.0.2:443 ─ssh -L─▶ VPS abroad ─▶ openrouter.ai:443   (TLS end to end)
Secrets: Lockbox secret designgen-<env> ──(designgen-secrets.service, VM service account)──▶ tmpfs /run/designgen
```

Why not Serverless Containers: the app polls its queue on a timer, runs `@Scheduled` jobs (nightly subscription
reconciliation, token cleanup, stuck-task reaper), Redis pub/sub and WebSockets - all frozen while a serverless instance is idle.

Why the SSH tunnel: OpenRouter (image generation, reasoning model, embeddings) answers **403 to Russian IPs, including
Yandex Cloud**. The VPS abroad is only a byte relay: TLS is between the app and the real `openrouter.ai`, `/etc/hosts` on the
VM maps `openrouter.ai` to `127.0.0.2`. Ports 80/443 of the VPS belong to another service (hysteria), so a reverse proxy
there was not an option. Google GenAI is not used in the cloud at all (`llm.provider=openrouter`).

## 2. Prerequisites (operator workstation)

* `yc` initialised (`yc config list`), `aws`, `docker`, `mvn`, JDK 25, `python3`, `jq`, `ssh`/`scp`, `openssl`.
* SSH key for the VPS: `~/.ssh/id_vps` (root login by key). `VPS_HOST` defaults to the address in `lib.sh`.
* `OPENROUTER_API_KEY` in `blueprint/designgen/.env.local` (read from the file, never printed).
* Ansible needs nothing preinstalled: `deploy/ansible/ansible.sh` creates the venv `~/.venvs/ansible` on first use.
* **Network caveat (WSL / operator's ISP):** traffic from the operator's network to the VM's public IP is dropped (ports 22,
  80, 443 time out, while the VPS reaches them). `provision.sh` therefore records `ssh_jump` (the VPS) in the state file and
  every helper (`vm_ssh`, `vm_scp`, `smoke.sh`, `migrate-data.sh`, `grant-role.sh`, the Ansible inventory) goes through it with
  `ProxyCommand ssh -W`. Mobile clients and browsers on other networks reach the VM directly.
  To test the public URL from the workstation use `vm_ssh 'curl ...'` or a proxy/VPN that exits elsewhere.

## 3. Scripts

| Script | Purpose |
|---|---|
| `provision.sh` | Idempotent creation of everything: service account + roles, network/subnet, security groups, static IP, Lockbox secret (generated DB/Redis passwords, JWT RSA key, tunnel ed25519 key, webhook secrets), PostgreSQL + database + extensions, Redis, queues, bucket, container registry, VM. ~25 min the first time. Writes `.state/<env>.json`. Re-run to repair/adopt what exists. |
| `build.sh` | `mvn package` → `docker build` → push `cr.yandex/<registry>/designgen:<12-char-git-hash>`; also mirrors `caddy:2.8` into the registry. Refuses a dirty tree (`ALLOW_DIRTY=1` → tag `<hash>-dirty`, throwaway only; the check ignores `.idea`). Prints the tag on its last line. |
| `migrate-data.sh --db [--products-from CONTAINER]` | Copies **content** (presets + children, product catalog) from the local stack to the cloud DB. Refuses if the cloud DB already has generation tasks (`FORCE=1` overrides). |
| `migrate-data.sh --files` | Syncs the `presets/` and `products/` prefixes of the local MinIO bucket `designs` to the cloud bucket and compares object count and total size. **Always read the verify lines** (see Troubleshooting). |
| `migrate-data.sh --verify` | Row counts + checksums of the migrated tables. |
| `smoke.sh [--generate]` | ~30 checks through the public URL and inside the VM (health, auth, guests, sessions, tunnel, no relax consumer...). `--generate` is currently a stub - see section 9. Exit code 0 = all passed. |
| `grant-role.sh EMAIL [ROLE]` | Gives a registered account a role (default `ADMIN`) directly in the DB. The user must sign in again afterwards. |
| `set-secret.sh [-f file] KEY` | Adds/updates one Lockbox entry (value from stdin). |
| `store-ops-secret.sh KEY` | Operator-only secrets (e.g. VPS password) in the separate Lockbox secret `designgen-ops`, which the VM cannot read. |
| `pause.sh` / `resume.sh` | Stop/start the VM and both clusters between sessions (disks and the IP stay billed). |
| `teardown.sh` | Deletes the whole environment; asks to type the environment name. Irreversible. |

Parameters: `env/<name>.env` (copy `env/example.env`) or environment variables - sizes, zone, `SSH_CIDR`, `VPS_HOST`,
`DELETION_PROTECTION` (turn **on** for prod). Nothing secret belongs in those files.

## 4. Flow: from an empty folder to a running test environment

```bash
cd deploy/yc
ENV=test ./provision.sh                          # ~25 min
cd ../ansible && ENV=test ./gen-inventory.sh     # inventory/test from ../yc/.state/test.json
./ansible.sh -i inventory/test playbooks/site.yml --check --diff   # dry run; then without the flags
./ansible.sh -i inventory/test playbooks/db_init.yml               # schema + search_path, once
cd ../yc && ENV=test ./build.sh                  # needs a clean tree; last line = tag
cd ../ansible && ./ansible.sh -i inventory/test playbooks/deploy.yml -e image=cr.yandex/<registry>/designgen:<hash>
cd ../yc
ENV=test ./migrate-data.sh --db --products-from <container-with-the-catalog>
ENV=test ./migrate-data.sh --files
ENV=test ./migrate-data.sh --verify
ENV=test ./smoke.sh
```

Then, once: register an account in the app, `ENV=test ./grant-role.sh you@example.com`, sign in again and call
`POST /api/v1/products/backfill-embeddings` (admin) - see section 7. Roll back = `deploy.yml` with the previous commit's
image; tags are commit hashes and there is **no `latest`**. A second `site.yml` run must report `changed=0`.

## 5. Application configuration in the cloud (what differs from local)

* Profiles `yc-prod,api,single`. `yc-prod` = production security: the mock payment provider is **forbidden**, `/actuator/**` needs ADMIN
  (only `/actuator/health` is public), JWT keys are mandatory, Liquibase context `prod` (no test users).
  `single` = servlet web server + queue producer + queue consumer in one process (`queue.relax.enabled=false`).
  Split into two containers later with profiles `api` and `worker` - no code change needed.
* LLM: `llm.provider=openrouter`. Image generation = `OpenRouterAiGateway`; reasoning ReAct loop =
  `OpenRouterModelConfig` (`google/gemini-2.5-flash`, tool calling); embeddings = `ProductEmbeddingConfig`
  (`google/gemini-embedding-001`, 768 dims). `SPRING_AI_MODEL_CHAT=none` so no Google client is built and no Google key is needed.
  `ReActNode` derives its per-call options from the reasoning model's own default options, so it works with any provider.
* RELAX / Google Batch does not exist in the cloud (the "economy" tier is processed manually by an operator): no relax queue,
  `POST /design/generate` with `mode=Relax` is rejected with 400, `RelaxTaskConsumer` and `BatchFallbackScheduler` are off.
* Queue: `designgen-<env>-tasks`, visibility timeout 600 s, redrive to the DLQ after 3 receives. The application never reads the
  DLQ - `StuckTaskReaper` (`design.task.stuck-timeout-minutes`, default 20) fails tasks stuck in PENDING/PROCESSING, refunds their
  credits and notifies the user; a redelivered message for an already finished task is ignored.
* Guests (role `GUEST`, "continue without account") are a **storefront only**: 403 `GUEST_NOT_ALLOWED` on uploads, generation
  (AI, paid manual, free manual), orders and shopping-list mail. Registered users get one free manual generation per account,
  one per device (`X-Device-Id`, sent by the mobile app) and a global daily cap `FREE_MANUAL_DAILY_CAP` (default 20).
* Rate limits (per IP/user, Redis): register and guest-session groups are strict, `/auth/**` 10/min, generation/uploads/orders have
  their own, everything else under `/api/**` a default group, webhooks a separate one. Caddy overwrites `X-Forwarded-For`
  (`API_TRUSTED_PROXY_HOPS=1`), so the limits cannot be dodged by header spoofing.
* CORS/WebSocket origins come from `CORS_ALLOWED_ORIGINS` / `WEBSOCKET_ALLOWED_ORIGINS` (never `*`).
* Mail is on through a plain SMTP mailbox (example registrar `no-reply@example.com`, `smtp.example.com:465`, `EMAIL_PROVIDER=smtp`; password in Lockbox
  `EMAIL_SMTP_PASSWORD`; switched on by `email_smtp_host` in the generated inventory). Postbox still needs a verified domain and is not used.
  Push is off (`PUSH_ENABLED=false`). Spam: enable DKIM and DMARC for `example.com` at example registrar.
* Billing: `BILLING_ENABLED=true` with a real `PaymentVerificationService` provider. Until real provider credentials are stored (`set-secret.sh`) the
  syntactically valid **placeholder** RSA key is used: the app starts and purchases fail safely. A `mock:` invoice is not honoured
  mock refuses to start in production.

### Managed PostgreSQL specifics (learned the hard way)

* The extension appears in `pg_extension` as **`pgvector`** (not `vector`) and is enabled through the API
  (`yc managed-postgresql database update --extensions uuid-ossp,pgcrypto,pgvector`), not with `CREATE EXTENSION`.
  Liquibase `v002/v030/v031` accept both names; the SQL type is still called `vector`.
* Only the pooler port **6432** is reachable. Use it everywhere (JDBC URL, `psql`, scripts).
* The application user is not a superuser and cannot create/alter roles. `v001` tolerates the missing local-dev role `design`
  (`validCheckSum ANY`, exception-safe `DO` block). Granting `mdb_admin` to the user did not help and is not used.
* `db_init.yml` creates the schema `designgen` and sets the user's `search_path`.

## 6. Secrets

Generated by `provision.sh` and written **only** to the Lockbox secret `designgen-<env>` (no local copy). The VM pulls them into
tmpfs at boot and on every service start (`designgen-secrets.service` → `/run/designgen/app.env` and `/run/designgen/secrets/*`,
root-only; `jwt_private.pem` is chowned to uid 1000 for the container). Entries named `file__<name>` become files, everything
else environment variables. File entries get a trailing newline appended - Lockbox strips it and `ssh`/OpenSSL then fail with
`error in libcrypto`.

Change one entry: `printf '%s' VALUE | ENV=test ./set-secret.sh BILLING_CALLBACK_SECRET`, then `sudo systemctl restart designgen-secrets designgen` on the VM
(or re-run `deploy.yml`). Never paste secrets into chat, commits or logs; the scripts never print them.

Operator secrets (VPS root password) are in `designgen-ops`, unreadable by the VM. **The VPS password was exposed in a chat and
must be rotated.** sshd on the VPS was not modified (password login is still on).

## 7. Embeddings

Catalog embeddings are rebuilt **in the cloud through OpenRouter** instead of copying vectors: OpenRouter's
`google/gemini-embedding-001` equals Google's plain output (cosine 1.0000) but not the `RETRIEVAL_DOCUMENT` task-type variant
the local catalog was indexed with (~0.85), and vectors of different kinds must not be mixed. `product_embeddings_enabled`
defaults to true in the Ansible template. After the catalog is loaded: register → `grant-role.sh` → sign in →
`POST /api/v1/products/backfill-embeddings` (returns `{"indexed":387,"failed":0,"total":387}`; costs a few cents).
The HNSW index `product_embedding_hnsw_idx` is created by Liquibase `v031`.

## 8. Money

Minimal test environment ≈ 330–400 ₽/day (~10–12k ₽/month): PostgreSQL 2 vCPU/4 GB ~3–4k, Redis ~2.5–4k, VM ~3–3.5k, the rest
is small. **4000 ₽ lasts ~10–12 days of continuous running.** `pause.sh` between sessions; `teardown.sh` + `provision.sh` to
rebuild (~1 hour incl. data migration). Set a budget alert (50 %/80 %) in the billing console; when a grant expires the
resources stop. OpenRouter is billed separately (~$0.15 per image generation).

## 9. Paid generation check (manual, until `smoke.sh --generate` is implemented)

Costs ~$0.15 at OpenRouter. Needs a registered non-guest account with ≥ 6 credits:

1. Register through the API/app; give credits in the DB (there is no free credit grant): as root on the VM after
   `. /run/designgen/app.env`, with `psql -h <pg_host> -p 6432` (`PGSSLMODE=require`):
   `insert into designgen.credit_account(user_id,balance) select user_id,20 from designgen.app_user where email='…' on conflict(user_id) do update set balance=20;`
2. `POST /api/v1/uploads` (multipart `file`, `contentType`) → `imagePath`.
3. `POST /api/v1/design/generate` `{"imagePath":…,"presetSlug":"scandinavian-minimal","resolution":"1K","mode":"FAST"}` → `taskId`.
4. Poll `GET /api/v1/design/task/{id}/status` every 10 s: PENDING → PROCESSING (40/55/65/70 %) → COMPLETED in ~50 s.
5. `GET /api/v1/files/<finalImagePath>` returns the PNG; credits dropped by 6 (1K FAST); `suggestedProducts` is filled from the catalog.

## 10. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `openrouter-tunnel` restart loop, `error in libcrypto` | key without trailing newline; fixed in `fetch-secrets.sh.j2` (re-run `site.yml`). |
| SSH/curl to the VM's IP times out from the workstation | expected, the ISP drops it; use the jump-host helpers. |
| `psql: Connection timed out` on 5432 | MDB exposes only 6432. |
| App crash loop: `role "design" does not exist` / `permission denied to alter role` / `permission denied to create extension "vector"` | image older than the Liquibase fixes (`v001`, `v002`, `v030`, `v031`); deploy a current image. |
| Generation FAILED instantly with `ClassCastException ...ChatOptions` | image older than the `ReActNode` fix; deploy a current image. |
| `PROC_3008 Insufficient credits` | account has fewer credits than the cost (1K FAST = 6). |
| Deploy waits forever for health | `journalctl -u designgen` / `docker logs designgen` on the VM (through `vm_ssh`). |
| Images missing in the app although the DB is migrated | `migrate-data.sh --files` did not really copy (verify lines missing or different): once it ended after "Uploading" with only 3 placeholder files in `.state/data/files`, cause unknown. Re-run and confirm `identical` for `presets/` (893 objects, 644 669 616 B) and `products/` (387, 229 070 158 B) - the current local MinIO. |
| `--verify` warns about `design_preset` checksum | row-text hashing differs between local and MDB; a column-wise comparison is identical. |
| `aws` fails with `Failed to connect to proxy URL` | the shell has `http(s)_proxy`; the scripts set `no_proxy='*'` for the local MinIO. |
| `Permission denied` reading `/run/designgen/app.env` | root-only by design; use `sudo bash -s` (the scripts do). |

## 11. Verified state (test environment, 2026-09-20)

Provisioned, `site.yml` idempotent, image built from a clean tree and deployed, `smoke.sh` all checks pass, 132 presets
(761 gallery images, 530 colours, 540 key elements), 387 products and 387 embeddings, 893 + 387 files in the bucket, paid
FAST 1K generation from two different photos COMPLETED in ~50 s with 8 matched products.
Not done: real payment-provider credentials, a domain (mail, own certificate), `prod`, monitoring/alerts, budget alert, DLQ alert
on the VM, restart/failover tests from the plan (`docker stop` during a generation, DLQ path).

## 12. Mobile app

Release builds must point at the environment:
`./gradlew :androidApp:assembleRelease -PAPI_BASE_URL=https://<ip-with-dashes>.sslip.io` plus the `RELEASE_STORE_*` signing
properties. Debug builds keep using `http://127.0.0.1:8080` through `adb reverse` (see the mobile project's `AGENTS.md`).

### Update 2026-10-10 (product images regenerated)

All 387 product images are now AI-generated from text descriptions (not copies of marketplace photos); they replaced the
objects under the same keys `products/<id>.jpg` in the local MinIO and in the bucket (`migrate-data.sh --files` +
removal of the 10 unreferenced placeholder objects, so `products/` = 387 objects, 229 070 158 B). Verified: every
`image_url` key exists, all 1280 files answer 200 through `/api/v1/files/...`, products are byte-identical to the
generated set, 132 presets / 761 gallery images unchanged. `designgen.product.visual_description` (the source text) was copied
to the cloud DB with a column-only UPDATE (checksum verified). Image URLs did not change, so the mobile app's image cache keeps
showing the old covers on devices that already had them - see `TODO.md` ("Старые обложки товаров").

Later the same day 19 product images turned out to be wrong (18 were byte-identical copies of other products' files, the birch
dining table had no image of its own) and were regenerated; the bucket was re-synced (`products/` = 387 objects, 229 070 158 B, identical
to the local MinIO and to the `designgen-product-images` repository). Check for duplicates after any bulk replacement:
`md5sum *.jpg | awk '{print $1}' | sort | uniq -d` must be empty.


## 12. After the zone `ru-central1-a` outage (2026-10-11)

**Backups of the VM-hosted PostgreSQL:** `ENV=test ./pg-local-backup.sh` pulls a verified `pg_dump` over SSH into `~/designgen-release-vault/pg-backups/` (keeps 14; schedule it yourself, e.g. daily; needs SSH from your IP).

The environment now lives in **zone `ru-central1-d`** (VM `designgen-test-app-d`, PostgreSQL and Redis as containers on the VM: since 2026-10-19 `pg_host=127.0.0.1`, image `pgvector:pg16` from our registry, data in volume `designgen_pg_data`; the managed cluster was deleted to save money - **no automatic PITR, take `pg_dump` backups yourself**; scripts pick the port/TLS via `pg_port`/`pg_sslmode` in `lib.sh`).
`provision.sh` still assumes the original network/zone and finds resources by name - **do not re-run it to move zones**; follow the manual runbook in
`docs/interior-design-generator/infrastructure/2026-10-yandex-outage-and-recovery.md` (off-cloud backup first, PITR restore, VM within the zone quotas -
10 GB SSD / 20 GB HDD in zones d/e, 2 static IPs -, state file update, `gen-inventory.sh`, `site.yml`, `deploy.yml`, DNS switch). Clients use the DNS name
`api.interior-ai.example.com`. `smoke.sh` registers a user - not for the cloud. Helper `db-select.sh "select ..."` reads the DB read-only.
