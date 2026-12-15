#!/usr/bin/env bash
# Run the same Spring Boot application with the embedded Vite build.
set -euo pipefail
cd "$(dirname "$0")/.."
jar=backend/target/mangavault-0.4.0.jar
if [[ ! -r "$jar" ]] || ! command -v java >/dev/null; then
  echo 'Java 25 and the desktop build are required. See START-HERE.md.' >&2
  exit 1
fi
if [[ -z ${DB_PASSWORD:-} ]]; then
  read -rsp 'MySQL password for the application user> ' DB_PASSWORD
  echo
fi
if [[ -z ${ADMIN_PASSWORD:-} ]]; then
  read -rsp 'MangaVault admin password (14–72 ASCII characters)> ' ADMIN_PASSWORD
  echo
fi
if [[ -z $DB_PASSWORD || -z $ADMIN_PASSWORD || "$DB_PASSWORD" == "$ADMIN_PASSWORD" ]]; then
  echo 'Provide two different, nonempty passwords.' >&2
  exit 1
fi
export DB_PASSWORD ADMIN_PASSWORD
port=${APP_PORT:-8080}
echo "After Spring starts, open http://127.0.0.1:$port and sign in as admin."
exec java -jar "$jar" --server.address=127.0.0.1 --server.port="$port"
