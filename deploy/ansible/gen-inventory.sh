#!/usr/bin/env bash
# Builds inventory/<env>/ (hosts + group_vars) from ../yc/.state/<env>.json written by provision.sh.
#   ENV=test ./gen-inventory.sh
set -euo pipefail
cd "$(dirname "$0")"
ENV_NAME="${ENV:-test}"
STATE="../yc/.state/$ENV_NAME.json"
[ -f "$STATE" ] || { echo "no $STATE - run deploy/yc/provision.sh first" >&2; exit 1; }
mkdir -p "inventory/$ENV_NAME/group_vars"
python3 - "$STATE" "$ENV_NAME" <<'PY'
import json, os, sys
st = json.load(open(sys.argv[1])); env = sys.argv[2]
out = f"inventory/{env}"
# The VPS abroad that carries the OpenRouter tunnel. A dyn-DNS NAME, never an IP: this address has
# already moved several times, and a
# pinned IP silently took OpenRouter down for every generation until it was noticed (2026-12-02).
vps = os.environ.get("VPS_HOST", st.get("vps_host", "conscioussuddens.crabdance.com"))
vps_key = os.environ.get("VPS_SSH_KEY", os.path.expanduser("~/.ssh/id_vps"))
# provider=yandex  - a VM provisioned by ../yc/provision.sh: metadata IAM service, the public IP is
#                    NATed onto a private one, the cloud user is `ubuntu`, Docker comes from the distro.
# provider=external - any other host (prod moved to a FirstVDS box on 2026-12-19): no metadata
#                    service, so secrets come from a local root-only store and the registry login
#                    uses a token minted by the `yc` profile on the control machine.
provider = st.get("provider", "yandex")
external = provider != "yandex"
ssh_user = st.get("ssh_user", "root" if external else "ubuntu")
secrets_mode = st.get("secrets_mode", "local" if external else "lockbox")
registry_login_mode = st.get("registry_login_mode", "control-machine" if external else "iam-metadata")
# Empty docker_packages = Docker is already installed from another source (Docker CE); apt would
# refuse to put docker.io next to docker-ce.
docker_packages = st.get("docker_packages", [] if external else ["docker.io", "docker-compose-v2"])
caddy_bind_ip = st.get("caddy_bind_ip", st["vm_private_ip"])
admin_user = st.get("admin_user", ssh_user)
# Retired OpenRouter models fail every generation with a provider 404, so the slug is explicit here.
openrouter_reasoning_model = os.environ.get(
    "OPENROUTER_REASONING_MODEL", st.get("openrouter_reasoning_model", "google/gemini-3.5-flash"))
# Per-env default so CORS isn't silently empty (= every browser preflight 403s) whenever this
# inventory gets regenerated without someone remembering to pass -e cors_allowed_origins=... by
# hand - that's exactly how interior-ai.example.com lost access to the test API (found 2026-10-04).
# Override for one-off testing with -e, same as before; prod has no known frontend yet, stays empty.
cors_allowed_origins = os.environ.get("CORS_ALLOWED_ORIGINS", {
    "test": "https://interior-ai.example.com",
}.get(env, ""))
# Outgoing mail through a plain mailbox (example registrar: smtp.example.com:465, implicit TLS - the only SMTP port the VM can reach).
# Empty host = mail stays off (EMAIL_ENABLED=false). The mailbox password is NOT here: it lives in Lockbox
# (printf '%s' '<password>' | ENV=test ../yc/set-secret.sh EMAIL_SMTP_PASSWORD).
email_defaults = {"test": {"email_smtp_host": "smtp.example.com", "email_smtp_port": "465",
                           "email_smtp_username": "no-reply@example.com",
                           # the website serves /password-reset (the link in the reset email)
                           "password_reset_base_url": "https://interior-ai.example.com",
                           # the website page that opens the app from the "design ready" email
                           "app_link_base_url": "https://interior-ai.example.com",
                           # the operator's mailbox for "a manual task is waiting" + the admin console it links to
                           "operator_notify_email": "",
                           "operator_admin_url": "https://interior-ai.example.com/admin",
                           # own hostname for this API (A record api.interior-ai -> the VM, Caddy issues the certificate);
                           # emails/PDF carry it instead of the <ip>.sslip.io name, the mobile app still uses public_host
                           "api_domain": "api.interior-ai.example.com",
                           "use_api_domain_in_emails": "true"}}.get(env, {})
hosts = {"all": {"children": {
    "app": {"hosts": {f"designgen-{env}-app": {
        "ansible_host": st["public_ip"], "ansible_user": ssh_user,
        "ansible_ssh_private_key_file": st["ssh_key"],
        "ansible_ssh_common_args": (
            "-o StrictHostKeyChecking=accept-new -o ProxyCommand='ssh -i %s -o StrictHostKeyChecking=accept-new "
            "-o BatchMode=yes -W %%h:%%p -q %s'" % (st["ssh_jump_key"], st["ssh_jump"])) if st.get("ssh_jump") else
            "-o StrictHostKeyChecking=accept-new"}}},
    "vps": {"hosts": {"vps": {"ansible_host": vps, "ansible_user": "root",
        "ansible_ssh_private_key_file": vps_key}}},
}}}
json.dump(hosts, open(f"{out}/hosts.yml", "w"), indent=2)
gv = {
  "env_name": env,
  "public_ip": st["public_ip"], "public_host": st["public_host"], "vm_private_ip": st["vm_private_ip"],
  "pg_host": st["pg_host"], "redis_host": st["redis_host"], "db_name": st["db_name"], "db_user": st["db_user"],
  "bucket": st["bucket"], "queue_tasks": st["queue_tasks"], "queue_dlq": st["queue_dlq"],
  "registry_host": st["registry_host"], "lockbox_secret_id": st["lockbox_secret_id"],
  "image": st.get("image", ""), "tunnel_public_key": st.get("tunnel_public_key", ""),
  "vps_host": vps,
  "provider": provider,
  "admin_user": admin_user,
  "docker_packages": docker_packages,
  "caddy_bind_ip": caddy_bind_ip,
  "secrets_mode": secrets_mode,
  "secrets_local_store": st.get("secrets_local_store", "/etc/designgen/secret-store"),
  "registry_login_mode": registry_login_mode,
  "openrouter_reasoning_model": openrouter_reasoning_model,
  "openrouter_via_tunnel": True,
  "cors_allowed_origins": cors_allowed_origins,
  "manual_auto_process_enabled": os.environ.get("MANUAL_AUTO_PROCESS_ENABLED", st.get("manual_auto_process_enabled", "false")),
  **{k: os.environ.get(k.upper(), v) for k, v in email_defaults.items()},
}
json.dump(gv, open(f"{out}/group_vars/all.yml", "w"), indent=2)
print(f"wrote {out}/hosts.yml and group_vars/all.yml")
PY
