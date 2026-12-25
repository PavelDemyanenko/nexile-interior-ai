#!/usr/bin/env bash
# Runs ansible-playbook from the venv (~/.venvs/ansible, see requirements.txt) with blocking stdio - ansible
# refuses to start when stdout/stderr are non-blocking pipes (some terminals, CI, agents).
#   ./ansible.sh -i inventory/test playbooks/site.yml --check --diff
set -euo pipefail
cd "$(dirname "$0")"
VENV="${ANSIBLE_VENV:-$HOME/.venvs/ansible}"
[ -x "$VENV/bin/ansible-playbook" ] || { python3 -m venv "$VENV" && "$VENV/bin/pip" install -q -r requirements.txt; }
exec python3 - "$VENV/bin/ansible-playbook" "$@" <<'PY'
import os, sys
for fd in (0, 1, 2):
    try:
        os.set_blocking(fd, True)
    except OSError:
        pass
os.execv(sys.argv[1], sys.argv[1:])
PY
