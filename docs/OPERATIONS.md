# Operate Glypharyn

Start with a private checkout of a reviewed commit. Record the commit, schema version and backup location separately from credentials. The repository contains application code. It cannot recreate a lost database or a lost recovery key.

## Pick one installation

| Use case | First steps | Data location |
| --- | --- | --- |
| Docker on your computer | Install Docker with Compose v2 and Python 3. Run the commands below. | Local named MySQL volume |
| Linux without Docker | Follow [native installation](../START-HERE.md) to create an empty MySQL 8.4 schema and a dedicated login. Use JDK 25, Bash, Node 24 and Maven 3.9 to build from source, then run bash scripts/start.sh. | The configured MySQL server |
| Temporary Codespace | Create one from the intended branch. The dev container runs bash scripts/preview.sh on start. Wait for all three services, confirm port 8088 is private and open it from Ports. Never use the public visibility option for this preview. | Separate volume in the Codespace |
| Hosted service | Use [single-service deployment](../RENDER.md) for the root Dockerfile and an external MySQL database. Check quotas, private secrets, certificate trust, HTTPS and backup access before moving data. | External MySQL server |

For Docker run these commands from the repository root.

```sh
docker version
docker compose version
python3 scripts/init.py
docker compose config --quiet
docker compose up -d --build --wait
docker compose ps
```

Open [the local site](http://127.0.0.1:8088) and sign in as admin with the generated ADMIN_PASSWORD from the private .env file. Change the account password under Settings. The bootstrap variable cannot reset a stored account. Use a dedicated test entry to check that a chapter survives a reload. Stop with **docker compose stop** and resume with **docker compose start**. Preserve the named database volume. Never use volume removal as a troubleshooting shortcut. If the web port conflicts, change APP_PORT and recreate with the up command. See [deployment](../DEPLOYMENT.md) and [configuration](CONFIGURATION.md).

For offline use, prepare the application, database, dependencies and images online first. Set METADATA_ENABLED=false, omit mail, Telegram and Dropbox credentials and restart. Sign in with an existing local username and password. Track progress, edit personal data, manage collections and export JSON. Remote lookups, remote images, links, mail verification, chat commands and cloud backup require connectivity. Keep a private local database copy and verify it separately. An offline browser alone cannot serve the app.

## Accounts and optional services

1. Leave registration closed until delivery is tested. In Admin review available capacity, then use Readers to add a local account. Check that the reader can sign in and cannot access Admin. Invitation and public signup depend on verified email. Changing registration mode invalidates pending invitations. Bans retain data and count toward capacity. Confirm the account identity before restrictions, sign-out, password reset or deletion. Grant only necessary moderator permissions. Use the activity log to review changes.
2. For email follow [Gmail sender setup](../RENDER.md#gmail-over-https). Configure the sending mailbox, credentials and public origin privately. Restart, run the connection check, then use a permitted test mailbox for the delivery check. Inspect the inbox and spam folder. Verify reader email separately through Settings. Keep signup closed if verification fails.
3. Follow [Telegram setup](../RENDER.md#telegram-setup). Allow a single webhook owner. Pair a private chat in Settings and verify that its library matches its account. Review linked chats, mute or revoke unused connections and check general and release preferences separately. Avoid using the live bot in a test deployment.
4. Use [Dropbox setup](../BACKUP_AND_RECOVERY.md#first-time-configuration) to configure a dedicated app folder and independent offline key. From Database & Backup check schema, table sizes, remaining storage, prior errors and the last verified recovery point. Run a manual backup before relying on the monthly schedule. Download the encrypted copy and rehearse restoration. A successful upload alone is insufficient.
5. Keep one release record with the tested commit, database version, source and target counts, UTC clock check, backup verification time, last restore drill and outstanding issues. Keep credentials and identities out of that record. Review capacity, storage and delivery after each change.

## Move your Codespaces library

For a personal move, use Backup & Restore and download your JSON locally before deleting or rebuilding a Codespace. Open the destination as the intended reader. Restore into an empty library or use Merge for an existing library after previewing conflicts. Check the title count, raw chapter labels, uploaded covers, ratings and history. Keep the old copy until verified. A spreadsheet or Git push cannot restore the server. To preserve all accounts, roles, messages and integrations, use the full migration below.

## Move the server or restore after a failure

1. Freeze writes and scheduled jobs. Record the working commit, MySQL version, UTC settings, successful Flyway versions, grants, table counts and storage requirements. Verify an independent backup after the last writes. If the source is gone, use the most recent authenticated archive and record the gap since its timestamp.
2. Provision a separate empty MySQL 8.4 schema with utf8mb4, InnoDB, UTC and a dedicated schema-scoped user. Check capacity, restore privileges, TLS hostname validation and certificate trust. Keep all application instances disconnected from the target.
3. Use [the exact decoder, import and validation commands](../BACKUP_AND_RECOVERY.md#recover-without-the-original-database). Work on an encrypted volume with JDK 25. Authenticate snapshot.sql.mva with its matching key, then decode into a new file. Do not run Flyway against the empty target first. Never import over a partially restored schema. Compare row counts, foreign keys, views and migration checksums.
4. Start the matching build privately against the new database. Omit external service credentials, disable metadata and keep old jobs stopped. Check permissions, progress, artwork, collections, status history and exports. A restarted process discards in-memory sessions. Review restored remember-me tokens, login codes, invitations, linked chats and pending jobs. For a security incident revoke trusted devices before reopening. On the verified replacement only, an authorized database operator can clear trusted_device to require fresh sign-in for everyone. Rotate compromised credentials and do not restore revoked privileges.
5. Obtain cutover approval. Configure DB_URL, DB_USER, DB_PASSWORD, optional backup credentials, quota, PUBLIC_URL, secure cookies and the webhook origin on the new host. Use the [release procedure](RELEASE.md) for upgrades. Restore one integration at a time. Check the HTTPS origin, private API protection, new recovery point and reader access before directing traffic. Keep the source isolated. Do not retire it until the owner accepts the transfer.
6. If validation fails, keep traffic paused. Before any new writes a verified unchanged source can be reactivated with its matching build once the replacement is stopped. After new writes, reconcile the difference before any rollback. Never point an older application at an unverified newer schema.

## Common failures

| Symptom | What to check |
| --- | --- |
| Startup fails | Inspect docker compose ps and local service logs privately. Verify ports, account limit syntax, database reachability, schema grants and migration history. Changing .env does not rotate credentials inside an initialized MySQL volume. |
| Sign-in returns 429 | Wait for the login window. Check the reverse proxy and VAULT_LOGIN_LIMIT separately. Do not weaken authentication to diagnose it. |
| Missing metadata | Check global and provider gates, catalogue opt-in, matching edition and provider availability. A missing image can be legitimate. Preserve manual fields. |
| Backup or migration fails | Check disk and database quotas, privileges, trusted certificates, UTC, archive key and storage grant. Stop after a partial DDL import. Use a new empty target for another attempt. |
| Email or chat fails | Check the configured identity, token status, public HTTPS origin, webhook owner, paused chats and delivery preferences. Test only with approved accounts. |
| A secret was exposed | Restrict access, revoke the exposed grant, generate a replacement, update the private host settings, restart one writer and verify functionality. Changing the archive key requires retaining the old key offline for old archives. Do not overwrite an existing recovery history with an incompatible key. |
