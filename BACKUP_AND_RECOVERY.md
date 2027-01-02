# Database backup and disaster recovery

## Draft V34 destinations

V34 adds nullable JSON fields on entries and catalogue. It leaves every old source and reading event intact. The hosted gate now covers V33 upgrades. Keep one writer, obtain approval and verify an independent archive before any hosted migration. In isolation, compare both selection columns and all linked source versions after a full restore. A personal v5 JSON export carries only that reader's choices. Restoring rotates the preference token. A missing source never creates a registry record. Older backups have no destination preference. For rollback use the original build and its verified pre-upgrade copy in an empty target. Never downgrade in place.

## Draft V33 recovery

The additive migration introduces per-entry starting boundaries, activity intervals, their original labels and basis, import intent and history visibility. Earlier rows keep their original meaning. Do not rerun historical migrations. A full snapshot includes the history defaults table, account overrides and queued job flags. A personal JSON export carries entry starts and credit events. It does not set site-wide defaults.

On an isolated restore compare the original event IDs, session IDs, origin, date and zone, credit bounds, active gains and frozen labels. Check a corrected and an undone example and resume a paused reread. Confirm disabled transports remain disabled. Compare totals before enabling any workers. If validation fails, retain the original snapshot and investigate on a fresh copy. No production migration or rollback is authorized by this draft.

## V32 review and reporting

On a normal restart, a saved review is available to its owner for seven days. A disaster restore retains the tables but deliberately drops transient scan results. Start a new scan after recovery. Verify daily report schedules, history, Lily feature choices, account and delivery preferences, and channel claims against the backup. Recheck local dependencies and provider eligibility before enabling outbound services. Keep the previous database isolated and use only one writer.

## V31 verification and capability checks

The schema includes request budgets and capability records. New snapshots omit temporary authentication challenges and code counters. After recovery request fresh codes. Inspect queued, retrying and uncertain deliveries before reconnecting senders. Never replay an uncertain handoff.

## V30 reading delivery

Preserve the V29 registry and artwork plus delivery settings, channel records, alert visibility flags and original cursors. Hosted upgrades from V28 or V29 require an independently verified pre-upgrade snapshot and a single writer. Rehearse without credentials. Inspect outstanding claims and any post-snapshot sends before reconnecting. For rollback restore the matching snapshot into a separate empty database, reconcile later writes and point only the matching earlier application at that database. Never downgrade a migrated schema in place. See [reading delivery and verification](docs/READING_DELIVERY.md).

## V29 registry and artwork

Before migration, verify the source revision, stop competing writers and verify a fresh encrypted hosted backup. Keep a separate empty rollback destination. Rehearse privately in isolation without outbound delivery or provider credentials. V29 extends the Moriarty switches and defaults and adds model_routes, model_calls and background_art. Compare reader inventories, evidence, preferences, route revisions and artwork bytes by surface and variant. Confirm disabled routes remain disabled. Test public login art, private dashboard art and bundled fallback. Restoring an earlier schema needs its matching build first.

After an approved deployment verify health, sign-in, a sample library, independent switches, artwork after restart and single delivery ownership. On failure stop writes and retain later changes. Restore the matching old backup into the separate destination, compare and reconcile before switching. Never downgrade the live schema in place or repoint an old writer at migrated tables.

## Current recovery boundary

For the upgrade through Flyway 23, check the encrypted snapshot on an isolated MySQL 8.4 server before cutover. The full database includes welcome_step, welcome_edition, per-entry exclusions and original names, saved lists and delivery positions when those columns exist in the source schema. Personal JSON excludes this server preference. Older accounts migrate with NULL and stay exempt. Follow [restore without the original database](#recover-without-the-original-database) and the [cutover checklist](docs/OPERATIONS.md). Earlier version headings describe historical changes.

With only a downloaded snapshot and its corresponding key, skip decoding the ledger if it is unavailable. Authenticate the snapshot with the matching decoder, compare any independently retained checksum and inspect the dump completion marker and version before importing. Without the ledger you cannot independently establish which revision was most recent. A ledger alone contains no library. A missing key cannot be recovered from the repository.

### Private rehearsal before upgrading V20

Docker is optional for manual recovery. A separate, initially empty MySQL server with no outbound integrations also works. A DBeaver export of a single table or a statement count cannot establish a complete restore. If the initial state or import errors are uncertain, leave that database alone and repeat in a new isolated instance. Use the table counts in the authenticated snapshot, its final completion marker, the application checks below and a source inventory.

Use [the local verifier](scripts/rehearse_restore.py) with a fresh encrypted snapshot on a trusted computer. Install Python 3.10+, a full JDK 21 or newer for the standalone decoder, Git and local Docker. Keep a private working folder on encrypted storage outside the checkout. Confirm the hash of the source deployment and build its image before copying any backup files. These commands assume the repository root, a Bash terminal and the recorded V20 deployment. Stop if production has changed.

```bash
git archive --format=tar 7ab3e1297623a4ff38aba563d2e85f2e025eb2d1 | docker build -t glypharyn-rehearsal:v20 -
docker pull mysql:8.4
verifier="$PWD/scripts/rehearse_restore.py"
cd /path/to/private/folder
python3 "$verifier" snapshot.sql.mva --app-image glypharyn-rehearsal:v20
```

Enter the key only at the decoder prompt. This script accepts no production DB target. It uses a fresh MySQL container with no external network or published ports. It compares authenticated per-table row counts, selected foreign keys and the view, then checks application health and anonymous API denial over isolated loopback. A database-only run omits the last checks. On interruption check for remaining temporary files and rehearsal containers. A mismatch blocks cutover.

Compare the private inventory from the same point in time. Cover roles, series links, chapter labels and artwork, history, collections, saved marks, chat and mail settings and available welcome fields. A successful health check alone does not confirm reader-level behavior. Follow the full procedure below for a private application review. Never use personal data as a development test fixture.

## V19 checks

The encrypted database snapshot includes uploaded artwork, edition keys and redirects, time zones, delivery settings and the self-deletion log. Personal JSON exports carry the saved JPEG under art and include edition identity and metadata for linked entries. CSV and text exports are reading lists. Remote cover URLs depend on their providers. Keep the original artwork separately if you want the original file at full resolution.

Before a hosted upgrade, validate a fresh independent snapshot and check available space. After an isolated restore compare row counts, open a saved cover, verify raw chapter labels, confirm registration and role settings and check a sample of UUID lookups with metadata disabled. Verify that the following returns zero rows.

```sql
SELECT id FROM catalogue WHERE edition_uid IS NULL LIMIT 1;
```

## Monthly recovery points

In Database & Backup, enable monthly backups for the 7th in Asia/Kolkata. This is off by default. The app checks shortly after startup and every 15 minutes while running. It catches up from the 7th through the end of that month, including when first enabled. A whole month offline means a missed copy. The database claim delays retries for six hours. Disabling prevents future jobs and lets any active job finish. Manual and scheduled copies share the same five verified slots. Check history for failures and retention warnings. Results go to the admin inbox and active admin chats even if general Telegram alerts are off.

Keep recovery environments isolated. Before reconnecting a restored installation to the network, clear trusted_device and access_tokens, disable backup_schedule and leave Telegram and Dropbox secrets unset until the old writer has stopped. Review reader and chat links before enabling delivery.

## Glypharyn upgrade

Legacy encrypted archives and the existing independent ledger remain compatible. [Enzonic lists 3 GB per database](https://databases.enzonic.com/). Use `DB_QUOTA_BYTES=3000000000` for a conservative estimate unless the dashboard specifies a different byte value. InnoDB estimates can differ from billed storage.

For a Render V12 upgrade, use a quiet maintenance window with a recent, independently verified copy in the configured app folder. Confirm the correct database and operator before deploying. Startup checks encrypted transport and certificate settings, then checks SHOW GRANTS for SELECT, INSERT, UPDATE, DELETE, REFERENCES, CREATE, INDEX and ALTER on the intended schema. Indirect roles may require manual review. The latest verified file is downloaded, authenticated and decoded to a discard stream. A missing or mismatched recovery key stops migration. An empty schema with an existing backup key is rejected. V13–V16 add reading origins, bot confirmations, access controls, email verification, notifications and audit records. Counts for profiles, comments, entries, history and chat links are compared during this upgrade.

If a migration fails, stop traffic. MySQL DDL can commit separately. Review Flyway state and the inventory before any retry. Never blindly repair history, remove a migration or restart an older writer on the upgraded schema. Restore to an empty compatible database if needed. After recovery, review active sessions, invalidate outstanding access codes and reconfirm chat bindings before resuming mail and Telegram. Deleted personal data can remain in older recovery points. Reapply authorized erasures after restoration.

Lily `/export` is separate. Only a confirmed personal library file goes to a private cloud chat. The database archive, key and OAuth secrets never do.

## What to keep

The administrator can take a manual snapshot of the entire Glypharyn MySQL schema. Reader JSON exports still work separately. Keep an encrypted offline copy, its SHA-256 digest, the matching release or commit, the decoder source and this guide. Save the recovery key in a separate password manager with an offline recovery plan. Anyone who obtains the key and the archive can read every reader's data. Losing the key makes recovery impossible.

There is no keep-alive, cloud restore button or automatic write into a recovery target. Changes after the latest snapshot are outside that recovery point. Before upgrades, take and test an independent copy with the tools already available to you. For the first installation of this feature, use the provider's export or a verified MySQL dump before applying Flyway V13.

## Why a private Dropbox app folder

- [Enzonic](https://enzonic.com/cloud/databases) advertises free MySQL with idle suspension, storage limits and provider backups. A second copy under another provider protects against losing access to that account. Check the actual database quota in its control panel.
- [Render Free](https://render.com/docs/free) has ephemeral disk and can sleep after 15 idle minutes. Temporary files here contain encrypted data. The durable files live elsewhere. No new server or paid worker is used.
- [Dropbox Basic](https://help.dropbox.com/plans/dropbox-basic-faq) includes 2 GB shared with your other files. The [scoped app folder](https://developers.dropbox.com/oauth-guide) limits access to one application. It avoids managing a full-drive credential. Free plans, quotas and access policies can change. Use Basic, skip any paid trial, enable two-step verification and keep account recovery codes offline.
- The service caps each encrypted archive at 128 MiB, below the [single upload limit](https://developers.dropbox.com/dbx-performance-guide). Five retained copies need up to 640 MiB. Allow at least another 128 MiB for a new copy, plus history and any interrupted uploads. Leave additional headroom. A large database or substantial uploaded artwork may exceed this limit. Check backup size and monthly Render bandwidth before relying on this design. Verification reads the uploaded copy back, and rotation reads four more copies. A download also uses bandwidth. No automatic upgrades or paid fallback.

## First-time configuration

1. On a trusted device use the [Dropbox App Console](https://www.dropbox.com/developers/apps) to create a scoped API app with **App folder** access. Keep the folder private and dedicated to one installation. Enable files.content.read, files.content.write and files.metadata.read. Submit permission changes before authorization.
2. In a private terminal at the repository root run `python3 scripts/dropbox_setup.py` (Windows also supports `py scripts/dropbox_setup.py`). Enter the app key and secret. Open the printed Dropbox URL, approve the same app and paste the one-time code into the terminal. The helper requests offline access and prints a refresh token. Never share the terminal, take a screenshot or paste any secrets into issues or chat.
3. With JDK 25 installed, generate a random key locally, once, with the command below. Keep the complete Base64 string. Save it offline before configuring the service. The key is independent of Dropbox authorization. Revoking OAuth access does not replace it.

```sh
java backend/src/main/java/com/mangavault/recovery/VaultArchive.java generate
```

4. After deployment approval, add the variables below privately in the existing Render service's Environment settings. Keep the [normal service configuration](RENDER.md). Never use frontend variables or commit environment files.

| Variable | Purpose |
| --- | --- |
| BACKUP_KEY | Base64 encoding of the 32 random bytes |
| DROPBOX_APP_KEY, DROPBOX_APP_SECRET, DROPBOX_REFRESH_TOKEN | Credentials for the dedicated app folder |
| BACKUP_DB_USER, BACKUP_DB_PASSWORD | Prefer a separate account with SELECT on every application table and view, SHOW VIEW, and access to the named lock. If omitted the normal database login is used. A dedicated login must see the same schema as the app. |
| DB_PROVIDER | Optional display name |
| DB_QUOTA_BYTES | Optional positive integer for this database's limit in bytes. Without a limit the dashboard marks free space unknown. |

Use `DB_URL` with `sslMode=VERIFY_IDENTITY`, finite connect and socket timeouts and a hostname matching the server certificate. Never bypass certificate validation. Check the host allows GET_LOCK and enough concurrent connections. Avoid any migrations, DDL, provider maintenance or parallel deployments during a backup.

5. Open **Backup & Restore → Database & Backup** as administrator. Check connection time, schema, migration, account and entry counts and estimated space. Information schema reports approximate InnoDB row and index sizes. Counts for readers and library entries are exact at query time. Views have no separate row storage. A sleeping database can make the first query slow. Refresh manually. The panel only polls progress while open during an active job.
6. First validate with disposable data and a dedicated test app folder. Take a snapshot, download it, verify it offline and restore to a clean test database before trusting it. Never run the disposable test suite on production.

## Manual operation

Click **Create Database Backup** and confirm. The same pipeline runs from an active administrator's linked private chat.

| Command | Action |
| --- | --- |
| /backup | Request a single-use confirmation lasting two minutes. Tap Create backup or send /cancel. A result goes only to the initiating chat if still authorized. |
| /backupstatus | Current stage or latest attempt |
| /backups | Available points and attempt counts |
| /dbstatus | Connection latency, migration, accounts, entries and storage estimate |

Lily never sends archives, SQL, keys or database credentials. A restart, revoked connection or Telegram outage may interrupt the result message. Check the independent history before retrying.

The service takes a process lock and a MySQL named lock. It streams a [repeatable-read consistent snapshot](https://dev.mysql.com/doc/refman/8.4/en/innodb-consistent-read.html) of InnoDB data, table definitions and the application view. This includes accounts, password hashes, metadata, artwork, reading data, social and collection data, Telegram state and Flyway history. The view uses invoker permissions to avoid carrying the old server's definer. Server logins, grants, other schemas, custom routines, triggers, provider settings, environment variables, live sessions and external files are outside the application snapshot. Keep the service configuration separately.

SQL passes through gzip and authenticated AES-256-GCM frames. Each archive has a random salt, HMAC-SHA256 derived file key, sequential frame nonces and authenticated terminator. The service checks the remote revision, SHA-256 digest, authentication, decompression and byte count before publishing success. This verifies storage integrity. Run the restore drill to verify application behavior.

The separate encrypted `recovery-history.json.mva` preserves attempt metadata and expiration times after rotation. It uses revision-checked writes. After recording a new verified point, the service checks the other four retained files before retiring older revisions. Failure can leave extra files. Never remove the only working copy. The panel reflects the ledger and excludes orphaned uploads from storage statistics. Direct changes to the folder can invalidate it. Keep the folder and key stable. For key rotation first keep and test offline copies with the old key, then initialize a separate app folder and keep the old history accessible.

## Recover without the original database

1. Obtain explicit authorization for a restore. Stop writes and isolate the old service. Keep the original database and every backup untouched. Record the release, affected users, recovery point and time of the incident. Assess any permissions or chat links revoked since that time.
2. If the application works, expand a verified history item and choose **Download encrypted copy**. During a database outage the admin session and bot can be unavailable. Sign in to Dropbox independently, open the private app folder under Apps, and download the encrypted history and the matching `snapshot-…sql.mva`. Use an offline copy if Dropbox is unavailable. Verify the key and files in a private, access-restricted, encrypted directory outside the repository. Treat the decoded history as private too.
3. Run the following in a private terminal with JDK 25. Use the matching decoder path and substitute the actual downloaded filename for `snapshot.sql.mva`. The key prompt is hidden. The first command reads history, the second verifies without creating SQL, and the last writes a new file only. Compare the printed encrypted SHA-256 and decoded size (multiply the exact six-decimal MB value by 1,000,000 for the history byte count) with the verified history item before continuing.

```sh
decoder=/absolute/path/to/backend/src/main/java/com/mangavault/recovery/VaultArchive.java
umask 077
java "$decoder" recovery-history.json.mva history.json
java "$decoder" snapshot.sql.mva
java "$decoder" snapshot.sql.mva restore.sql
```

4. Provision a **fresh empty** compatible MySQL 8.4 schema with utf8mb4 and InnoDB. Use an account restricted to that new schema. Confirm the target hostname, schema name and empty result from SHOW FULL TABLES with a second check. Do not start Spring or Flyway first. The example uses a POSIX shell and the MySQL client. Supply the new provider's trusted CA file. Enter the password at the prompt. Never use the production hostname in this drill.

```sh
mysql --ssl-mode=VERIFY_IDENTITY --ssl-ca=provider-ca.pem --host=NEW_HOST --user=RESTORE_USER --password NEW_EMPTY_SCHEMA -e "SELECT DATABASE(), VERSION(); SHOW FULL TABLES;"
```

Only after verifying the target is empty and authorized, run the import. Do not use --force. If any step fails, stop and retry on another fresh schema after diagnosis. DDL can commit partially.

```sh
mysql --ssl-mode=VERIFY_IDENTITY --ssl-ca=provider-ca.pem --host=NEW_HOST --user=RESTORE_USER --password --default-character-set=utf8mb4 NEW_EMPTY_SCHEMA < restore.sql
```

5. Check the last line of the dump for the completion marker. Compare the row counts in its comments to the restored data. Confirm successful Flyway migrations, artwork, labels, progress, linked-chat counts and the view. The import temporarily disables foreign key checks, so check for orphaned records as well.

```sql
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT COUNT(*) FROM accounts;
SELECT COUNT(*) FROM entries;
SELECT COUNT(*) FROM history;
SELECT COUNT(*) FROM telegram_links;
SELECT COUNT(*) FROM reading_sources;
SELECT COUNT(*) FROM entries e LEFT JOIN accounts a ON a.id=e.owner WHERE a.id IS NULL;
SELECT COUNT(*) FROM history h LEFT JOIN entries e ON e.id=h.entry_id WHERE e.id IS NULL;
```

6. Recreate the app's grants on the new schema. Test the matching application commit in an isolated environment with metadata disabled, no Telegram token, no production Dropbox settings and no public access. Review pending imports, bans, account changes, deleted data, outstanding confirmations and chat ownership before reconnecting integrations. Old permissions may have been restored. Verify administrator and reader login, permissions, collections, comments, history, title progress and personal export. Check startup logs for validation failures. Keep the original service isolated.
7. After a separate cutover decision, update Render's DB_URL, DB_USER and DB_PASSWORD for the replacement and adjust the optional backup login and quota. Preserve secure cookies and certificate checks. Existing password hashes are restored. ADMIN_PASSWORD is only for initial account creation. Recheck the health endpoint, dashboard and latest titles. Re-enable approved integrations only after reviewing chat bindings and any pending actions. Keep a working offline copy and take a fresh verified snapshot. Remove temporary plaintext from the encrypted workspace in accordance with your data handling policy.

## Troubleshooting

- **No history or disabled button.** Check the administrator session and the four required secrets. Re-authorize the same Dropbox app if the token expired or was revoked. A wrong key cannot decrypt existing history. Do not replace the ledger to bypass an error.
- **Database unavailable or missing tables.** Allow the database to wake, refresh, then check verified TLS, account grants, the application migration level and connection capacity. Snapshotting fails closed for unsupported engines. Use a compatible schema and account.
- **Interrupted, full or slow storage.** An old running attempt is reconciled when the next job gets the lock. Failed uploads may leave unindexed encrypted files. Check the folder and size before retrying. Keep copies if retention did not finish. Failures before storage access or during a provider outage may only appear in current process status. An unavailable index cannot record a durable failure.
- **Integrity failure.** Stop. Re-download the same revision and check the offline key. Try the prior verified point and its matching key. Never import partially decrypted output. An encrypted history file and its snapshots on one account can be lost together, so keep an offline set.
- **Import error.** Confirm MySQL version, collation, CREATE VIEW permission and maximum packet size for large artwork. Restore only to a new schema. Check the matching release's Flyway checksums before any later upgrade.

## V18 recovery checks

A Dropbox recovery point includes the definitions and rows of every visible InnoDB table in the selected database, plus view definitions. It covers all accounts. It includes personal titles, the catalogue and match IDs, reading links, chapter labels, history, artwork stored in MySQL, notifications, trusted devices, backup scheduling and chart settings. Remote images and chapter pages referenced by URL are outside the snapshot. Keep the matching code revision, deployment settings, provider credentials and recovery key separately.

A verified point passed a download, revision and SHA-256 comparison, authenticated decoding and a size comparison. Only an isolated restore drill checks the restored data. Use the exact counts in the offline history and SQL comments for recovery checks. The dashboard and Telegram round sizes to decimal MB. Database storage includes indexes and allocated space, while the archive contains compressed logical data.

After step 5 above, compare the restored table counts with the dump, including the V17 and V18 tables. Run these read-only checks before reconnecting any integrations. Investigate missing catalogue rows or unexpected counts before cutover.

```sql
SELECT owner, COUNT(*) AS entries, COUNT(manga) AS linked FROM entries GROUP BY owner;
SELECT COUNT(*) AS missing_catalogue_rows
FROM entries e LEFT JOIN catalogue c ON c.id=e.manga
WHERE e.manga IS NOT NULL AND c.id IS NULL;
SELECT COUNT(*) FROM trusted_device;
SELECT enabled, completed_month FROM backup_schedule;
SELECT sources FROM chart_settings;
SELECT accent, COUNT(*) FROM accounts GROUP BY accent;
```

Sample a few matched and deferred editions and compare personal names, catalogue names, URLs and fractional chapter labels with a contemporaneous personal JSON export. Check the schedule before reconnecting Dropbox to avoid a catch-up backup from the drill. The V18 startup gate takes a recovery point when upgrading from V16 or V17 with a configured key. A pause during the TLS stage can also mean the database connection could not be opened. Check availability and certificate settings before retrying. Keep identity verification enabled.

### Personal files

Use JSON with **Backup & Restore** for a reader's library. CSV includes the saved name, chapter, reading status, match state, catalogue name and link, publication details and personal reading URL. Treat links and notes as private. TXT sorts the current personal names alphabetically and keeps chapter labels as saved. Matching preserves that name. Renaming or replacing an entry changes future exports. Keep the original import file separately. The Import Center reads only titles and chapters from CSV or TXT.

### Checking saved matches without a live catalogue

After restoring into an isolated database, compare these fields with a JSON export from the same time. The original saved name is the name in the entry at backup time. An older name that was manually replaced may only exist in an older file.

```sql
SELECT e.owner, e.title AS saved_name, e.chapter, e.sync_state,
       e.manga, c.title AS source_title, c.format, c.url AS source_url, c.mu_id
FROM entries e LEFT JOIN catalogue c ON c.id=e.manga
ORDER BY e.owner, e.title_key, e.id;
```

Approved links and the last individual undo record are database data. Pending previews and batch receipts live in memory and disappear after a restart. If MangaBaka is unavailable, retain the catalogue rows and existing links. Manual reading progress and stored metadata remain usable. Fresh searches, updates from that provider and covers hosted there may fail. Keep a copy of custom artwork and the original list. Never clear all links to switch providers. Verify each replacement by edition, author and a stable external ID where available.

## After the V20 baseline

V25 preserves legacy rows without inferred reporting dates. V26 also records source versions. The personal v5 JSON export can restore sessions and linked event IDs to a new library. Versions 1 through 4 remain readable. Whole-server archives also preserve administrator bindings and the schedule. External credentials and the recovery key must remain separate. A month without a verified scheduled result produces a gap notice after rollover once monitoring is active. A later manual copy cannot fill that earlier window.

On a failed migration stop writes and retain both the failed installation and the last verified archive. Restore into another empty database using an application compatible with that archive. Compare the inventory, comments, histories, open sessions and source revisions. Keep all messaging and jobs isolated. Reconcile newer writes under review using event IDs and account and edition relationships before switching a single writer. Never run a V20 writer against V26.

## V28 Moriarty

Both V27 and V28 run on a V26 upgrade even with all switches off. Follow the [release procedure](docs/RELEASE.md) first. For a V26 source, retain an independently verified encrypted archive and its separate key. Rehearse against a new, isolated database, first with the matching source build, then with the candidate. No real provider credentials, live webhook or competing writer should be present.

1. Compare the existing account, history, edition, source and chapter inventories. On a V26 upgrade verify one disabled control row, empty usage and actions, and default preferences. A V27 or V28 restore must preserve existing rows instead.
2. Check `moriarty_control`, `moriarty_reader`, `moriarty_usage` and `moriarty_actions` in the full snapshot. Check action owners against entries and eligible match reversals against `prior_matches`. On a disposable copy verify stale edits block undo. No chat transcripts or model keys belong in these tables.
3. In V28 check `chapter_evidence` and `moriarty_cases`. Preserve raw labels and null destinations, which signal ambiguity. Compare the number of active corrections with the corresponding edition fields and `catalogue.reviewed_fields` bits. Retain previous values and pin state for undo. A retired edition can leave historical evidence. Never transfer that evidence by matching a display name.
4. Restored switches and consents may predate a revocation. Keep credentials absent and reviews paused until permissions, provider terms and usage since the snapshot have been reconciled. Never assume restored counters equal remaining provider quota. Wait for reset if necessary.
5. Personal JSON transfers reading data only within its documented scope. It cannot transfer Moriarty settings or undo receipts. Replacing entries can remove associated history. A reader undo reverses the eligible link or collection membership, leaving the shared catalogue intact.

A failure after DDL requires isolation, inventory review and a clean replacement target. Keep the failed copy for diagnosis. Restore the verified V26 archive with its matching build, reconcile intervening writes and confirm one writer before reopening. Never delete a Flyway record or run an older build on the changed database as a shortcut.

### Native JSON during recovery

The V34 draft writer checks for native JSON columns before it streams rows. It emits UTF-8 text converted from hex for those values. Binary artwork and archive encryption are unchanged. A previous draft archive containing a non-null native JSON value can fail to import on MySQL even if it decrypted correctly. Preserve the original archive, restore a copy in isolation and verify known receipt text, preference fields and counts. Never retry into a partially populated target. When possible take a fresh archive with the corrected writer before any approved maintenance. Do not assume a historic backup contains the correction.
