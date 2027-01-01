# Operate Glypharyn

For the V30 development branch start with [Moriarty configuration](CONFIGURATION.md#moriarty-ranking). To suspend assistance choose Admin → Moriarty, turn off **Everyone** and confirm. Already dispatched requests may finish. Ordinary reading and reversal of eligible actions remain available. See [diagnostics](MORIARTY.md#troubleshooting).

Start with a private checkout of a reviewed commit. Record the commit, schema version and backup location separately from credentials. The repository contains application code. It cannot recreate a lost database or a lost recovery key.

## Capacity and sign-in

Treat VAULT_MAX_ACCOUNTS and VAULT_LOGIN_LIMIT as independent configuration. A lower account ceiling freezes admissions while existing readers keep access. A shared process login budget can temporarily delay unrelated readers. Check 429 responses and the retry interval before increasing capacity. Keep per-address protections. Use a shared rolling limiter before enabling multiple replicas. Never size report pages, quotas, caches or worker loops from example limits.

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

## Transfer one integration at a time

Keep a private record of the old configuration, last successful action and rollback checkpoint. Never copy live credentials into test installations. A credential rotation on the same provider and moving to a different account have different consequences. Test only with explicitly authorized destinations.

### Gmail sender

1. Confirm control of the destination mailbox and Google project. Record the authorized sender, app name, verified domain, approved scopes and callback settings privately. Keep private addresses out of the repository.
2. Prepare the sender's authorized Gmail credentials in the private environment. Use the provider authorization flow for the new sender. Verify the account and send permission. An old account's refresh token cannot identify the new mailbox.
3. Quiesce the old sender before changing MAIL_PROVIDER, MAIL_FROM, GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET and GMAIL_REFRESH_TOKEN together. Keep PUBLIC_URL on the reader-facing HTTPS origin. Do not change reader verification or delivery preferences.
4. After a controlled restart check Admin → Gmail. Send one approved test and check sender name, purpose, destination links and delivery. Do not resubmit uncertain deliveries automatically.
5. If this fails, stop the new sender and restore the entire old credential set if it is still valid. Otherwise leave optional mail off and preserve administrator access. Revoke superseded credentials after acceptance.

### Telegram

1. For the same bot, record the previous origin, pending webhook state and active service. Keep the previous writer stopped while transferring the webhook. Preserve linked chats, opt-ins, pause settings and delivery positions.
2. Set TELEGRAM_PUBLIC_URL and TELEGRAM_BOT_TOKEN privately on the single destination. Restart, inspect webhook registration and test /alerts, Back, Close and /status in an approved chat. Check that alerts edit the same message.
3. A different bot needs separate reader enrollment. Disable the old bot first. Readers must initiate and verify their links with the new bot. Do not carry a previous bot's permission over by assuming that a matching numeric chat ID is sufficient.
4. To revert, stop the new webhook consumer, restore the old valid token and origin, and verify registration once. For a revoked token obtain a replacement from the bot owner. Check for queued updates before accepting writes.

### Dropbox and keys

1. Verify and download an independent encrypted snapshot, its corresponding history and the matching key held separately. Record the last snapshot identity privately. Rehearse recovery before changing storage.
2. Prepare a new restricted app folder and authorize it using [the recovery procedure](../BACKUP_AND_RECOVERY.md). Keep the source intact. Avoid copying or editing the encrypted rotation ledger into a different provider history.
3. With scheduled writes paused, set DROPBOX_APP_KEY, DROPBOX_APP_SECRET and DROPBOX_REFRESH_TOKEN as one set. Keep BACKUP_KEY unchanged for an ordinary storage move. A new encryption key requires retaining older keys privately with their archive generations.
4. Start a fresh backup on the destination. Confirm the verified receipt, download and run the private rehearsal. Inspect both the new archive and availability of older copies before enabling the monthly schedule.
5. If the new folder or token fails, stop new backup jobs, revert the storage settings with the matching key and verify the last independent point. Never run retention or deletion experiments on the source folder.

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

## Shared catalogue corrections

1. Open **Admin → Moriarty** and enable **Everyone**, then enable review and save the controls. Keep the administrator’s own assistance enabled. Open **Case Files**. Expand a title and check its edition UUID, format, publication and count. Choose **Check saved evidence** to compare related titles, credited authors, formats, chapter counts and conflicting labels. Expand **Compare saved covers** for a visual check. Use **Set up a source for this edition** to prefill the edition and format in Source Manager. Review permission and language before activation. Similar names can represent independent adaptations.
2. **Check saved evidence** reads recorded aliases, origins and registered sources. **Compare with provider** requests fresh catalogue metadata when configured and permitted. The latter is an ordinary metadata request. Both replace pending choices for this edition. Neither applies a change.
3. Select a verified value, choose a different offered value to revise it, or dismiss the current findings. **Select spacing fixes** replaces the selection on this page. Review the old and new values for up to 24 changes, then approve. A stale or expired choice requires fresh inspection. Changes affect shared presentation. Private progress and manual reader overrides remain independent.
4. Open **Shared action history**. Check the actor, time, batch and changed fields. Select one, several or the batch on this page. Inspect Older if a batch crosses pages. Undo and verify the catalogue. Reverse newer corrections first when appropriate. Never force a change over newer data. Only already reversed rows older than 30 days qualify for cleanup. Cleanup is permanent.
5. Reader link and collection receipts remain in that reader’s settings. See [review limits](MORIARTY.md#approval-and-recovery) and the [recovery guide](../BACKUP_AND_RECOVERY.md#v28-moriarty).
