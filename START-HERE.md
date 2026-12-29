# Run Glypharyn locally on Linux

The desktop bundle serves the React client and Spring Boot API from one Java process. You need Java 25, a running local MySQL 8.4 server and Bash. A matching prebuilt bundle, if available, works without Docker, Maven or Node. Run it from a folder you control.

## 1. Prepare MySQL once

Use `java -version` and `mysql --version` to check your installations. If needed, get [Java 25](https://adoptium.net/temurin/releases/?version=25) and [MySQL Community Server 8.4](https://dev.mysql.com/downloads/mysql/8.4.html). Start MySQL. Sign in with your database administrator account, for example with `mysql -u root -p`. Use a new database and replace the placeholder below with a strong random password before running these statements.

```sql
CREATE DATABASE mangavault CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'vault'@'localhost' IDENTIFIED BY '<unique-database-password>';
GRANT ALL ON mangavault.* TO 'vault'@'localhost';
```

Exit MySQL. The app uses port 3306 by default. If this database or user already exists, check its contents and permissions before proceeding. Keep an existing installation and its credentials intact.

## 2. Start the app

Extract the bundle and open a terminal in the folder containing this guide. When using the Git repository, install Maven 3.9 and Node 24 with npm, then build the desktop JAR with the commands below. Skip the build for the prebuilt ZIP.

```bash
(cd frontend && npm ci && npm run build)
mvn -f backend/pom.xml clean package -Pdesktop
```

Start the server each time with

```bash
bash scripts/start.sh
```

Enter the MySQL password you chose for vault, then a separate admin password of 14–72 ASCII characters. Input is hidden. Save both in a password manager. Your first launch creates the admin account. Use the same passwords on later launches. Changing the startup value cannot reset an existing account.

Once Spring finishes starting, open [Glypharyn](http://127.0.0.1:8080). Sign in as **admin** using the second password. Leave the terminal open. Press Ctrl+C there to stop. If port 8080 is busy, run `APP_PORT=8090 bash scripts/start.sh` and open port 8090 instead.

## 3. Load your reading list

Open **Backup & Restore → Restore library** in an empty library. Choose a trusted Glypharyn or legacy MangaVault backup file, check the title count and click **Restore library**. Restore once. Use **Import Center** for subsequent plain text lists. A match review spreadsheet is for inspection only.

Online metadata is enabled by default. Spring requests records by provider ID, searches unmatched titles and loads artwork from MangaBaka. Release lookups use MangaUpdates or MangaDex. Local labels, progress, notes and ratings stay in MySQL. To start without external lookups run `METADATA_ENABLED=false bash scripts/start.sh`. In this mode the backup still provides saved genres and tags. New online matches, uncached recommendations and covers need connectivity.

Browse **Genres & Tags**. Select any label to filter your library or use its pencil to rename or remove it across titles. Open a title to edit its own genres or tags. Saving a list protects that list during sync. Reset it to resume following MangaBaka. To correct a catalogue link, open the title and select **Review match**.

## Moving to Docker later

Export a fresh JSON backup first. Stop the native app and follow the Compose instructions in [the repository](https://github.com/S-Banerjee7/Manga-Library). Docker uses a separate MySQL volume. Restore your export into the empty Docker installation. Keep the old database until you verify the transfer. For full server history, including feedback and import jobs, keep a separate MySQL dump.

Metadata and artwork references come from [MangaBaka](https://mangabaka.org/about/data-license). Use this app privately and keep exports out of public repositories.
