# Installation and recovery

On the Moriarty development branch, even a local start applies V28 to the selected database. Use an empty disposable target or an isolated verified restore. Keep credentials for external analysis unset and check the [upgrade requirements](BACKUP_AND_RECOVERY.md#v28-moriarty) before connecting an existing database.

See [operations](docs/OPERATIONS.md) for a setup decision, migration and rotation steps, [configuration](docs/CONFIGURATION.md) for startup values and [release checks](docs/RELEASE.md) before any upgrade. The root image embeds the client. Compose uses a separate web gateway.

[Run the packaged Linux build without Docker](START-HERE.md) or choose one of the options below.

## Docker Compose

Use [Docker Desktop for Windows](https://docs.docker.com/desktop/setup/install/windows-install/) with Linux containers or install [Docker Engine for Linux](https://docs.docker.com/engine/install/) and the [Compose plugin](https://docs.docker.com/compose/install/linux/). Check both commands in the project root.

```sh
docker version
docker compose version
```

On Linux run `python3 scripts/init.py`. On Windows run `py -3 scripts/init.py`. The script generates three different random secrets and refuses to replace an existing file. Alternatively copy .env.example to .env and fill all three values with unique hexadecimal secrets. Keep this file outside Git and restrict access to the current user.

```sh
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

Visit http://127.0.0.1:8088. Use admin and the ADMIN_PASSWORD generated in .env. The first build requires internet access for dependencies. The Nginx web service serves the client and proxies /api. The backend and database are on the Compose network. The database is persisted in the database volume. Keep the project name stable. `docker compose stop` stops services. `docker compose start` resumes them. Removing the volume destroys the database.

Set APP_PORT to change the loopback port. Set COOKIE_SECURE=true only behind HTTPS. METADATA_ENABLED=false turns off outgoing metadata and image requests. METADATA_INTERVAL_MS defaults to 2600. Keep it at or above 2200. METADATA_REFRESH_DAYS defaults to 7. Restart after changes with `docker compose up -d --build --wait`. MySQL credentials and admin are initialized on the first run only. Preserve .env securely. Updating the file alone cannot rotate established credentials.

## Local catalogue option

For a very large collection, download the default legacy v1 JSONL dataset from [MangaBaka’s dumps page](https://mangabaka.org/developers/dumps) under its [license](https://mangabaka.org/about/data-license). Verify the provider checksum and extract the actual JSON lines file. Store it as storage/series.jsonl, readable by the backend user. Only trusted local files should be mounted. Use a drive with enough free space for the download and extraction. Do not commit the dump.

1. Start with METADATA_ENABLED=false. Import and confirm your reading list. Wait for the job to finish.
2. In Import Center, run **Match from JSONL**. The batch scan checks top-level series titles and aliases, normalizes punctuation and spacing and stores unique matches. It skips ambiguous results. Restarting a scan starts at its beginning.
3. Re-enable metadata to retrieve covers and process remaining titles online. Offline mode still supports personal progress and cached descriptions. Large online-only imports can take hours to enrich. The reading list is available during that time.

## Native development

Install Java 25, Maven 3.9, Node 24, npm and MySQL 8.4. In an administrator MySQL session create an isolated schema and application user. Replace the placeholder with a unique random password.

```sql
CREATE DATABASE mangavault CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'vault'@'localhost' IDENTIFIED BY '<unique-database-password>';
GRANT ALL ON mangavault.* TO 'vault'@'localhost';
```

Set DB_PASSWORD to that same value and ADMIN_PASSWORD to a separate strong initial secret. Use the server's environment manager, or read secrets interactively. On Bash use

```bash
read -rsp "Database password " DB_PASSWORD
read -rsp "Initial admin password " ADMIN_PASSWORD
export DB_PASSWORD ADMIN_PASSWORD
mvn -f backend/pom.xml spring-boot:run
```

On PowerShell 7 use

```powershell
$env:DB_PASSWORD = Read-Host "Database password" -MaskInput
$env:ADMIN_PASSWORD = Read-Host "Initial admin password" -MaskInput
mvn -f backend/pom.xml spring-boot:run
```

DB_USER defaults to vault. Set DB_URL for a different JDBC destination. For a local nonstandard port, use `jdbc:mysql://127.0.0.1:3307/mangavault?allowPublicKeyRetrieval=true&rewriteBatchedStatements=true`. Use certificate-verified TLS for any remote database. MANGABAKA_JSONL can point at a trusted extracted file for native runs. The backend listens on 8080 and Flyway applies migrations at startup. In a second terminal run

```sh
cd frontend
npm ci
npm run dev
```

Visit the local Vite URL. The development proxy forwards /api to 127.0.0.1 port 8080. Do not expose development ports to untrusted networks. Production assets come from `npm run build` and the JAR from `mvn -f backend/pom.xml package`.

## Backups

The browser JSON export includes personal entries, ratings, status, collections, IDs, notes, genres, tags, personal overrides, progress history and chapter records. Use Restore for an empty library or choose Merge or Replace after reviewing the [recovery guide](docs/OPERATIONS.md#move-your-codespaces-library). Version 2 also carries basic provider fields and cover references. Online refresh fills in the remaining details. Browser theme, job audit logs, account hashes and recommendation feedback are outside the portable JSON format. Use a full SQL backup for those server records. CSV protects against spreadsheet formula execution by prefixing high-risk cells. TXT is for simple progress sharing. Neither is a full backup.

On Linux or in WSL with Docker integration run `sh scripts/backup.sh`. This takes a private, single-transaction MySQL dump and moves it into backups on success. To schedule it, use a private host scheduler and an absolute path to the script. Retention is manual. Keep encrypted copies on another device. The dump contains personal data and password hashes. Only restore a dump you trust.

For a full restore drill, use a fresh Compose project name and a free APP_PORT in a separate project directory. Copy the trusted dump into backups there. Generate a separate .env for that isolated installation. Run the following, substituting your actual dump filename.

```sh
docker compose -p vaultrestore up -d --wait mysql
COMPOSE_PROJECT_NAME=vaultrestore sh scripts/restore.sh backups/vault-YYYYMMDDTHHMMSSZ.sql
docker compose -p vaultrestore up -d --build --wait
```

The script refuses populated schemas. Do not start the new backend before restoration. After restore use the original account password in the dump. Verify title count, a known decimal label, a rating, notes and progress history before trusting the restored copy.

## Updates and troubleshooting

- Back up before any upgrade. Preserve the Compose project name, .env and storage folder. Review migrations in backend/src/main/resources/db/migration. Apply updates with `docker compose up -d --build --wait`. Never edit migrations already applied.
- Check `docker compose logs --tail 100 mysql backend web`. Do not post secrets or private lists in support logs. A database startup failure can mean the volume already uses different credentials.
- A 401 or 403 can indicate a stale session. Reload and sign in again. Secure cookies require HTTPS. Nginx limits login attempts. A 409 means another edit or duplicate key prevented the change.
- For large imports, split input into files up to 5 MB and 50,000 rows each. The gateway accepts 64 MB request bodies for staged data and backups. Large exports and restores are held in memory. Use SQL dumps for large installations.
- If lookups fail, retain the title and retry from details. A missing cover is represented by a title placeholder. Check outgoing access to api.mangabaka.org and cdn.mangabaka.org.
- For private remote access use a trusted VPN or TLS reverse proxy in front of the loopback web port, secure cookies, restricted firewall rules and regular backups. This version has not had a public-facing security audit.
