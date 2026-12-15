#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
test -s "$1"
count=$(docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u vault -N -B mangavault -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE()"')
[ "$count" = 0 ] || { echo "Restore only into an empty schema in a fresh installation." >&2; exit 1; }
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u vault mangavault' < "$1"
