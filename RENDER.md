# One Render service and Enzonic MySQL

Use a private, invitation-only library. The root Dockerfile builds the Vite client and bundles its assets into the Spring Boot JAR. The browser downloads the React app from Render over HTTPS. Its API calls stay on that same origin. GitHub supplies code at build time only. Spring owns the metadata clients and connects to Enzonic with Connector/J. Codespaces and Compose are separate installations.

## Configure a free web service

1. Use the repository root, branch `improve/reader-sources` for this release, Docker runtime and `./Dockerfile`. Choose a US region close to the database. Select Free. Use a single instance. Check the current [Render limits](https://render.com/docs/free) and the database dashboard before relying on free usage.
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
| VAULT_LOGIN_LIMIT | `15` login attempts per minute across this small installation |
| METADATA_ENABLED | `true` for public source checks, or `false` for offline work |

3. Use `/index.html` for Render's frequent health probe. This checks Spring and its embedded client without polling a sleeping database. Save and deploy. Review the deploy result. An initial missing setting can prevent startup. Check [Connector/J certificate verification](https://dev.mysql.com/doc/connector-j/en/connector-j-server-authentication.html) if TLS fails. Retain hostname verification.
4. Start from an empty database for a new installation. Flyway applies schema migrations at startup. The administrator is created only once, with username `admin`. Afterward change the password under Profile. Updating the environment alone does not reset an existing account.
5. Verify the HTTPS root, direct navigation to `/library`, and `/actuator/health` returning UP. Confirm sign-in and the reader list. Check a small example and a restart before transferring any private history. Review external catalogue availability separately. A healthy homepage alone does not prove MySQL or catalogue access.

## Upgrading saved titles and chapter links

Flyway V10 adds one nullable text column for private reader patterns. Keep an independent database backup and deploy the tested commit with the existing database settings. No reset, new service or additional credentials are required. Check startup, the health response, Favorites and a known public series. If outbound metadata requests are disabled, manual lists and private patterns still work. Verify that the service branch contains the release before deploying. New installations can use main after the release has merged.

## Operational limits

The Docker image pauses polling after two idle minutes and uses at most four database connections. Free compute can sleep. Automatic updates are best effort and resume on activity. Closing the browser reduces polling. The account limit prevents further creation and never removes existing accounts. A banned account still counts. Five accounts do not guarantee free operation.

Prefer a fresh personal JSON export before switching from Codespaces. Choose Merge if the destination already contains titles. See the [recovery guide](README.md#move-your-codespaces-library). Keep an independent private full database backup for accounts and discussions. A Git update never moves the Codespaces database. Keep Telegram and local inference separate from this small container. Future clients should use authenticated Spring services with account-scoped access.
