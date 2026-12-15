#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
umask 077
mkdir -p backups
name="backups/vault-$(date -u +%Y%m%dT%H%M%SZ).sql"
trap 'rm -f "$name.part"' EXIT
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump --no-tablespaces --set-gtid-purged=OFF --single-transaction -u vault mangavault' > "$name.part"
test -s "$name.part"
mv "$name.part" "$name"
echo "$name"
