# One Render service and Enzonic MySQL

The V30 candidate adds persisted delivery settings and queues. Verify one writer before reconnecting any channel. A sleeping service may dispatch late. See [reading delivery and verification](docs/READING_DELIVERY.md).

## Upgrading from Flyway 16–26

V29 adds [registry and artwork state](BACKUP_AND_RECOVERY.md#v29-registry-and-artwork). Keep provider keys absent during isolated recovery. See [configuration](docs/CONFIGURATION.md#moriarty-ranking) for the only four optional inference settings.

V21 adds the welcome step. V22 adds onboarding editions, shared alert choices, exclusions and comment destinations. V23 retains a private original title, saved tracking choices and a settings revision. V24 adds the direct reply target and a separate Telegram chapter preference. V25 adds reporting days and separate rereads. V26 adds edition source revisions and tracks gaps in scheduled backup verification. The release name is independent of this number. Leave automatic deployment off. First record the live commit, verified backup, reader inventory and UTC settings. Test the archive in a fresh isolated database using [the recovery procedure](BACKUP_AND_RECOVERY.md). Do not proceed until the operator approves the release. See [release checks](docs/RELEASE.md) and [the settings reference](docs/CONFIGURATION.md).

For a rolling host, use two deployments of the same tested commit. Save `VAULT_MAINTENANCE=true` before deploying that commit for the first time. This starts only a maintenance listener on PORT. GET /index.html returns 200 for the Render probe. Other requests return 503 with Retry-After. Confirm the maintenance log, wait for the old instance to terminate and check that no other writer is active. Then set `VAULT_MAINTENANCE=false` and deploy the same commit again. Monitor the TLS, grants, UTC default, recovery point, Flyway and inventory messages before testing the service. Leave the switch false for normal operation.

On preflight failure keep the maintenance listener live and inspect the failed stage. Connection acquisition includes initial authentication and the TLS handshake. Check the provider event at the same UTC time. A session cipher query failure can indicate a connection or permission problem. An empty cipher or failed identity check requires correcting trusted TLS configuration. Keep exactly one sslMode=VERIFY_IDENTITY setting. Never copy the connection URL into reports. When reporting errors use only the stage, safe category and elapsed time. A clock check measures the current database default and cannot establish how every historical value was recorded. If migration started, inspect Flyway state before any retry. Do not bypass checks or repoint an old writer at a changed schema.

Use a single writer and manual deployment. Preserve the configured VAULT_MAX_ACCOUNTS and VAULT_LOGIN_LIMIT values, private environment variables and existing Dropbox settings. Confirm that historical database timestamps were recorded in UTC before upgrading. V19 sets UTC for each application database connection. Investigate any existing offset before migration.

For these versions the Render startup gate checks verified TLS, migration grants, a new verified independent Dropbox backup and basic reader inventory around Flyway. A failed preflight stops the migration. Check the archive and test recovery in isolation. Never reset Flyway or drop tables to get past an error. V19 adds catalogue identity and source tables, preferences and registration records. Keep the old application stopped during the change. If a migration fails, inspect the schema and use the verified recovery process before switching versions.

After deployment check public access to /robots.txt, /about.html, /privacy.html and /terms.html with no cookies. Private API requests must still require authentication. Check a reader’s calendar and settings, then test optional providers from Admin. Confirm bot and email delivery with designated test accounts before relying on them. Kitsu starts disabled. No additional paid worker is required.

## Glypharyn release and domain changes

Use `main`, manual deploy, Free Docker and the root Dockerfile. Keep one active writer. The previous service must not compete for the same webhook or scheduled jobs. Preserve its settings privately until the new service has passed verification and retirement is approved. Render assigns a service URL. Server-side links use `RENDER_EXTERNAL_URL` by default. For a custom HTTPS origin set `PUBLIC_URL` and `TELEGRAM_PUBLIC_URL` to the same trusted origin without path or trailing slash. The frontend uses relative API and asset paths. Verify the webhook registration log, a private chat and a sign-in on the new origin. Sessions and browser-only preferences do not follow domains.

For a V12 upgrade verify an independent encrypted recovery point before deployment. The Render migration guard checks database TLS, explicit grants, the most recent encrypted copy, and pre/post inventory. See [disaster recovery](BACKUP_AND_RECOVERY.md). Never give an empty database the existing backup configuration to bootstrap a new installation. Keep the old origin out of traffic during the cutover. Confirm usage of shared free hours in Render.

For an explicitly authorized final V12 backup, set V12_CUTOVER_BACKUP=true before the first migration deploy. Pause the previous service before starting. This takes a second snapshot after checking the existing one. Clear the flag after cutover. It does nothing once the migration has finished.

### Gmail over HTTPS

1. In a private Google Cloud project enable Gmail API, configure the OAuth consent screen, and add the sending mailbox as a test user if required. Use only [gmail.send](https://developers.google.com/workspace/gmail/api/auth/scopes).
2. Create a web client. For a one-time private setup add `https://developers.google.com/oauthplayground` as an authorized redirect. In [OAuth Playground](https://developers.google.com/oauthplayground/) use your own client credentials, offline access and a consent prompt. Authorize the sender, exchange the code, securely retain the refresh token and remove the temporary redirect. Never paste a token in chat or Git.
3. Set `MAIL_PROVIDER=gmail`, `MAIL_FROM` to the authorized Gmail address, `GMAIL_CLIENT_ID`, `GMAIL_CLIENT_SECRET` and `GMAIL_REFRESH_TOKEN` in the service environment only. The From display name follows the site name (Glypharyn). The underlying Gmail address is still visible in message details. A mailbox name alone grants no access. Testing-mode OAuth grants can [expire after seven days](https://developers.google.com/identity/protocols/oauth2#expiration). Review consent and verification requirements before public use.
4. For external production, use the public URLs under your HTTPS service origin ending in /about.html, /privacy.html and /terms.html. Review the notices first. Register the hostname, verify ownership if required and publish from Audience. Renew the grant with your own client after leaving Testing. If a token or secret appears in a screenshot, revoke the grant, rotate the secret and replace the credentials before use.
5. Keep registration closed. Bind and verify a test address in Settings before enabling invitations. Verify code expiry and recovery. If delivery fails, inspect the mail error counter, OAuth grant and environment. No SMTP, mailbox reading, or paid relay is required. Implement the Mail interface for another provider.

For a persistent sender, select the same project in [Google Auth Platform](https://console.cloud.google.com/auth/audience). Review Branding and Data Access. In Audience choose **Publish app**, confirm, and check for **In production**. [OAuth verification](https://support.google.com/cloud/answer/15549945) is a separate review. This setting leaves website registration unchanged. Repeat step 2 with the same client after publishing, replace only `GMAIL_REFRESH_TOKEN` in the active service and deploy the approved revision. Verify the refresh log and receipt of a verification code before relying on recovery. Never share the token or code.

Use a private, invitation-only library. The root Dockerfile builds the Vite client and bundles its assets into the Spring Boot JAR. The browser downloads the React app from Render over HTTPS. Its API calls stay on that same origin. GitHub supplies code at build time only. Spring owns the metadata clients and connects to Enzonic with Connector/J. Codespaces and Compose are separate installations.

## Optional manual recovery

Before upgrading, keep an independent, verified pre-migration export. Flyway V13 adds optional reading origins, pending additions and backup confirmations, and refreshes linked chat menus. No new service or schedule is needed. [Configure the private app folder and offline key](BACKUP_AND_RECOVERY.md) only after approval. A missing backup configuration leaves personal exports available. Test on an isolated database and a separate storage folder first.

## Configure a free web service

1. Use the repository root, the reviewed and approved release branch, Docker runtime and `./Dockerfile`. Choose a US region close to the database. Select Free. Use a single instance. Check the current [Render limits](https://render.com/docs/free) and the database dashboard before relying on free usage.
2. Use the [Render Environment page](https://render.com/docs/configure-environment-variables) for the following settings. Copy the host, database name and username from Enzonic's Connect tab. Replace placeholders in the table. Never commit actual connection settings.

| Variable | Value |
| --- | --- |
| DB_URL | `jdbc:mysql://HOST:3306/DATABASE?sslMode=VERIFY_IDENTITY&connectTimeout=15000&socketTimeout=60000&rewriteBatchedStatements=true` |
| DB_USER | Enzonic database user |
| DB_PASSWORD | Enzonic database password, entered privately |
| ADMIN_PASSWORD | Different, unique initial password of 24–64 random ASCII characters |
| PORT and SERVER_PORT | Set both to `10000` |
| COOKIE_SECURE | `true` |
| VAULT_MAX_ACCOUNTS | `5` including the administrator |
| VAULT_LOGIN_LIMIT | `15` recommended shared attempts per minute for this installation |
| VAULT_WELCOME | true for new accounts only |
| METADATA_ENABLED | `true` for public source checks, or `false` for offline work |

3. Use `/index.html` for Render's frequent health probe. This checks Spring and its embedded client without polling a sleeping database. Save and deploy. Review the deploy result. An initial missing setting can prevent startup. Check [Connector/J certificate verification](https://dev.mysql.com/doc/connector-j/en/connector-j-server-authentication.html) if TLS fails. Retain hostname verification.
4. Start from an empty database for a new installation. Flyway applies schema migrations at startup. The administrator is created only once, with username `admin`. Afterward change the password under Profile. Updating the environment alone does not reset an existing account.
5. Verify the HTTPS root, direct navigation to `/library`, and `/actuator/health` returning UP. Confirm sign-in and the reader list. Check a small example and a restart before transferring any private history. Review external catalogue availability separately. A healthy homepage alone does not prove MySQL or catalogue access.

## Upgrading saved titles and chapter links

Flyway V10 adds one nullable text column for private reader patterns. Keep an independent database backup and deploy the tested commit with the existing database settings. No reset, new service or additional credentials are required. Check startup, the health response, Favorites and a known public series. If outbound metadata requests are disabled, manual lists and private patterns still work. Verify that the service branch contains the release before deploying. New installations can use main after the release has merged.

## Telegram setup

1. In Telegram, send `/newbot` to [BotFather](https://t.me/BotFather). Choose a name and a unique username ending in `bot`. Use a dedicated bot since registration replaces its webhook.
2. In the Render service, open **Environment**. Add `TELEGRAM_BOT_TOKEN` with the private token as its value. Use **Save and deploy** with an image containing the Telegram integration. If upgrading an older image, deploy the latest tested commit. Keep tokens out of source control, screenshots, issue reports and chats.
3. Spring reads Render's `RENDER_EXTERNAL_URL` and registers the HTTPS webhook on startup. For another public HTTPS deployment, supply `TELEGRAM_PUBLIC_URL` as the public origin. An unset token disables the bot. Registration retries every two minutes while the service runs. Use only one deployment per bot token.
4. Open **Settings → Telegram** and follow [the pairing guide](GUIDE.md#project-lily--telegram). Try `/recent` or `/search` with a known title. Compare the saved chapter with the website. Free hosting can delay the first reply after an idle period.

Flyway V11 adds account links and update receipts. V12 preserves existing pairings in slot one and adds preferences, tracking, the release inbox and activity records. Use the same bot token and service. No separate worker or paid scheduler is needed. After deployment verify that Telegram shows Online in Settings. The webhook retries registration while the service is active. Incoming requests can wake a sleeping service. Release alerts and monthly reports may arrive late. Check the connection status in Settings if delivery fails. Back up MySQL privately before upgrades. Removing the token from the environment and redeploying disables processing. Revoke a compromised token in BotFather. Readers can disconnect in Settings at any time.

## Operational limits

The Docker image pauses polling after two idle minutes and uses at most four database connections. Free compute can sleep. Automatic updates are best effort and resume on activity. Closing the browser reduces polling. The account limit prevents further creation and never removes existing accounts. A banned account still counts. Five accounts do not guarantee free operation.

Prefer a fresh personal JSON export before switching from Codespaces. Choose Merge if the destination already contains titles. See the [recovery guide](docs/OPERATIONS.md#move-your-codespaces-library). Keep an independent private full database backup for accounts and discussions. A Git update never moves the Codespaces database. Telegram runs in Spring via webhooks. Plan to host any future local inference separately.
