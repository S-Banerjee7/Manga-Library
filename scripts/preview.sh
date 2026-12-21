#!/usr/bin/env bash
# Start the same three services as the local installation. Never log passwords.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ ${CI:-false} == true ]]; then
  python3 scripts/check_docs.py
  python3 scripts/api_contract.py --check
fi
if [[ -L .env ]] || git ls-files --error-unmatch -- .env >/dev/null 2>&1; then
  echo 'Expected a private, untracked .env file.' >&2
  exit 1
fi
python3 scripts/init.py
if [[ ${CODESPACES:-false} == true ]]; then
  export APP_PORT=8088 COOKIE_SECURE=true
fi

for attempt in {1..60}; do
  if docker info >/dev/null 2>&1; then break; fi
  if [[ $attempt == 60 ]]; then
    echo 'Docker is still starting. Retry with bash scripts/preview.sh.' >&2
    exit 1
  fi
  sleep 2
done

docker compose up -d --build --wait
echo 'Glypharyn is ready. Sign in as admin with ADMIN_PASSWORD from .env.'
if [[ ${CODESPACES:-false} == true ]]; then
  echo 'Open Ports, check that Glypharyn (8088) is Private, then click Open in Browser.'
fi
