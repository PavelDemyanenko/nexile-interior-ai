# deploy/ansible

Configures the VM and rolls out the application. The whole flow (resources, data migration, smoke tests, money,
troubleshooting) is in `../yc/README.md`; this file describes the Ansible part.

## Running

`./ansible.sh -i inventory/<env> playbooks/<playbook>.yml [-e var=value] [--check --diff]`

`ansible.sh` creates the venv `~/.venvs/ansible` on first use (`requirements.txt`: ansible-core 2.17), sets **blocking stdio**
(Ansible refuses non-blocking stdin/stdout, which is what a tool-driven shell gives it) and execs `ansible-playbook`.
When calling it from a script or an agent, redirect stdin (`</dev/null`) and stdout to a file.

`./gen-inventory.sh` (`ENV=test`) builds `inventory/<env>/hosts.yml` and `group_vars/all.yml` from
`../yc/.state/<env>.json`. Inventories are generated and not committed. Re-run it after `provision.sh` changed anything
(new IP, new cluster hosts, jump host).

**Jump host.** Some networks drop traffic to the VM's public IP, so when the state file has `ssh_jump` the VM's
`ansible_ssh_common_args` contains `ProxyCommand='ssh -i <vps key> -W %h:%p <ssh_jump>'` (the VPS abroad). The `vps` host
in the inventory is the same VPS, targeted directly by `site.yml` to authorise the tunnel key.

**The VPS is addressed by a dyn-DNS name** (`vps_host`, default `conscioussuddens.crabdance.com`), never by IP. Its
address has already moved several times and a pinned IP silently took OpenRouter down for every generation until someone
noticed (2026-12-02). `openrouter_tunnel` re-pins the host key whenever `vps_host` no longer matches `/etc/designgen/vps_known_hosts`.

## Hosts outside Yandex Cloud

`provider` in the state file selects the host kind; `gen-inventory.sh` derives the mode variables from it:

| | `provider: yandex` (default) | `provider: external` |
|---|---|---|
| Host | a VM from `../yc/provision.sh` | any other server (prod runs on a FirstVDS box since 2026-12-19) |
| `ssh_user` / `admin_user` | `ubuntu` | `root` (or whatever the state says) |
| Secrets (`secrets_mode`) | `lockbox` - IAM token from the metadata service | `local` - a root-only store on the host, published into tmpfs at boot |
| Registry login (`registry_login_mode`) | `iam-metadata` | `control-machine` - `yc iam create-token` runs locally and is piped into `docker login` on the host |
| Caddy `default_bind` (`caddy_bind_ip`) | the private IP (public is NATed) | the public IP (it is on the interface) |
| `docker_packages` | `docker.io`, `docker-compose-v2` | `[]` when Docker CE is already installed (apt would conflict) |

There is no metadata service outside Yandex Cloud, so `secrets_mode: local` expects `/etc/designgen/secret-store/`
(`app.env` plus `secrets/<name>`, root-only 0700/0600) to exist before the run - the role fails with a hint instead of
proceeding. Ansible never manages that content; fill it once from the Lockbox payload (`yc lockbox payload get
<lockbox_secret_id> --format json`: `file__<name>` entries become files, the rest become `KEY=value` lines). See
`../yc/state-example-external.json` for a complete external-host state file.

## Playbooks

| Playbook | Purpose | Notes |
|---|---|---|
| `playbooks/site.yml` | VPS: authorise the restricted tunnel key. Host: base packages, the secrets unit (Lockbox or the local store), OpenRouter tunnel, Caddy, static sites | Run with `--check --diff` first. A second run should report almost no changes (the secrets step rewrites tmpfs files and may show `changed`). |
| `playbooks/sites.yml` | VM: only the static sites infrastructure (Node, users, units, Caddy drop-ins) | Safe to re-run; does not touch the API. App code comes from each site's own repo. |
| `playbooks/db_init.yml` | schema `designgen` + `ALTER ROLE <user> SET search_path` | Connects to the pooler **port 6432** as the app user with the password from `/run/designgen/app.env`. Extensions are enabled by `provision.sh` through the API. Prints `pg_extension` (expect `pgcrypto`, `pgvector`, `plpgsql`, `uuid-ossp`). Run once per database. |
| `playbooks/deploy.yml -e image=<registry>/designgen:<git-hash>` | Pull the image, write `docker-compose.yml`/env, restart via `designgen.service`, wait for `http://127.0.0.1:8080/actuator/health` (40 tries) | `image` is **required** and must not end with `:latest`. Rollback = run again with an older hash. A `<hash>-dirty` image is for throwaway tests only. |

## Roles

| Role | What it does |
|---|---|
| `base` | apt refresh; base packages (`postgresql-client`, `jq`, time sync, unattended upgrades); Docker + Compose v2 only when `docker_packages` is non-empty (an external host may already run Docker CE, and `docker.io` conflicts with `docker-ce`); `admin_user` in the `docker` group unless it is root; **2 GB swap** (JVM + Caddy on 4 GB must not hit the OOM killer); runtime directories. |
| `secrets` | publishes `/run/designgen/app.env` + `/run/designgen/secrets/*` (tmpfs, root-only) through `designgen-secrets.service`. `secrets_mode: lockbox` uses `fetch-secrets.sh` - an IAM token from the VM metadata service, then the Lockbox payload (`payload.lockbox.api.cloud.yandex.net`); `secrets_mode: local` uses `load-secrets.sh` and copies the host's `secrets_local_store`. Both end with the same layout: `file__<name>` entries as files (a trailing newline is appended - required for OpenSSH keys and PEM), `app.env` root:1000 0640, `jwt_private.pem` chowned to uid 1000 (the container user) 0400, `tunnel_key` 0400. |
| `openrouter_tunnel` | `/etc/hosts`: `127.0.0.2 openrouter.ai`; pins the VPS host key and **re-pins it when `vps_host` changes**; `openrouter-tunnel.service` = `ssh -N -L 127.0.0.2:443:openrouter.ai:443 <vps>` with the key from `/run/designgen/secrets/tunnel_key`, `Restart=always`. With `openrouter_via_tunnel=false` the unit and hosts entry are removed. |
| `caddy` | `Caddyfile` for `public_host` (an `<ip-with-dashes>.sslip.io` name by default), bound to `caddy_bind_ip` (`default_bind`), because port 443 on `127.0.0.2` belongs to the tunnel. Blocks `/actuator/*` except `/actuator/health`, lets the payment webhook path through under `/api/v1/internal/`, sets security headers and body limits (large only on `/api/v1/uploads` and the operator's `manual-tasks/<id>/complete`), overwrites `X-Forwarded-For`, does not log webhook paths (`log_skip`; the secret is in the URL), passes WebSockets. Uses `handle` blocks - a `respond` placed after a catch-all `handle` never runs. |
| `designgen` | `app-static.env` (non-secret settings, including `OPENROUTER_REASONING_MODEL`), `docker-compose.yml` (host network, `user: 1000:1000`, Caddy from the registry mirror), `designgen.service` (oneshot `docker compose up -d` after secrets and the tunnel), registry login (`registry_login_mode`), pull, start, health wait. |
| `sites` | Static Next.js sites sharing the VM (`sites` list in group_vars; empty elsewhere): Node from the official tarball, a system user + `/opt/<name>` per site, systemd unit (`HOSTNAME=127.0.0.1`, `PORT` from the list), Caddy drop-ins in `/opt/designgen/sites-enabled/` imported by the main Caddyfile (one block per domain so a broken DNS name cannot block the others' certificates). Starts a unit only once its `server.js` is deployed. `.env.production` is a manually copied secret (0600, site user) - the role never writes it. |

## Variables

Generated into `group_vars/all.yml`: `env_name`, `provider`, `public_ip`, `public_host`, `vm_private_ip`, `caddy_bind_ip`,
`admin_user`, `docker_packages`, `secrets_mode`, `secrets_local_store`, `registry_login_mode`, `openrouter_reasoning_model`,
`pg_host`, `redis_host`, `db_name`, `db_user`, `bucket`, `queue_tasks`, `queue_dlq`, `registry_host`, `lockbox_secret_id`,
`tunnel_public_key`, `vps_host`, `openrouter_via_tunnel`; for `test` also the mail/links defaults `email_smtp_host`/`email_smtp_port`/`email_smtp_username`, `password_reset_base_url`,
`app_link_base_url`, `operator_notify_email`, `operator_admin_url`, `api_domain`, `use_api_domain_in_emails`,
`sites_node_version`, `sites` (static sites sharing the host; see the `sites` role).

Overridable with `-e`: `openrouter_via_tunnel=false` (OpenRouter reachable directly), `product_embeddings_enabled` (default
`true`), `cors_allowed_origins=https://landing.example`,
`openrouter_reasoning_model=google/gemini-3.5-flash`, `secrets_mode=local|lockbox`, `registry_login_mode=control-machine|iam-metadata|none`.

Static app settings worth knowing (`roles/designgen/templates/app-static.env.j2`): `TASK_QUEUE`, `QUEUE_VISIBILITY_TIMEOUT=600`,
`QUEUE_RELAX_ENABLED=false`, `API_TRUSTED_PROXY_HOPS=1`, `EMAIL_ENABLED` (true when `email_smtp_host` is set), `PUSH_ENABLED=false`,
`PASSWORD_RESET_BASE_URL`, `APP_LINK_BASE_URL`, `OPERATOR_NOTIFY_EMAIL`, `OPERATOR_ADMIN_URL`, `APP_BASE_URL_PROD` (the `api_domain` when `use_api_domain_in_emails`),
Redis on the VM itself when `redis_host` is `127.0.0.1` (a `redis` service in the compose file, image from our registry),
`BILLING_ENABLED=true`, JWT key file paths, PostgreSQL URL `jdbc:postgresql://<pg_host>:6432/<db>?sslmode=require` (when `pg_host` is `127.0.0.1` the compose template runs PostgreSQL on the VM and the URL is `jdbc:postgresql://127.0.0.1:5432/<db>`).
Secret values are not here - the `secrets` role publishes them into `/run/designgen` at start (from Lockbox, or from the
host's local store when `secrets_mode=local`).

## The tunnel

`openrouter-tunnel.service` keeps `ssh -N -L 127.0.0.2:443:openrouter.ai:443` open to the VPS and `/etc/hosts` maps
`openrouter.ai` to `127.0.0.2`, so the app speaks normal TLS to the real openrouter.ai and no proxy settings or base-URL
overrides are needed. The key installed on the VPS is restricted to that single forward
(`restrict,port-forwarding,permitopen="openrouter.ai:443"`): no shell, no other destinations. Existing VPS keys, sshd,
hysteria and Docker there are untouched. Check from the VM:
`systemctl is-active openrouter-tunnel; curl -s -o /dev/null -w '%{http_code}' https://openrouter.ai/api/v1/models` → `active`, `200`.

## Operating on the host

`ssh <ssh_user>@<public_ip>` (through the jump host when the state file sets `ssh_jump`:
`. ../yc/lib.sh; ENV=test vm_ssh '<command>'`). On the external prod host the user is `root`, so `sudo` is optional.
`docker logs -f designgen`, `journalctl -u designgen-secrets -u openrouter-tunnel -u designgen`,
`systemctl restart designgen-secrets designgen` (re-publish the secrets, then restart),
`cat /run/designgen/app.env` (root only - do not paste it anywhere).
