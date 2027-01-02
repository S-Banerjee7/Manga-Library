# Configuration reference

Admin → Mail separates Gmail setup from reading policies. Initial sender credentials are unchanged. See [reading delivery and verification](READING_DELIVERY.md).

Use [the example](../.env.example) for a fresh private installation. Run **python3 scripts/init.py** once to generate unique passwords. It refuses to overwrite an existing file. Never paste secrets in Git, issues, command lines, client code or screenshots. Examples use reserved domains. Treat database endpoints, account addresses and all credentials as private.

All rows take effect at process startup. In Compose, edit the private .env and run **docker compose up -d --build --wait**. A restart alone retains the old environment. For native operation export the desired values into the launching process. For a hosted change use the service environment and an approved deploy of the intended commit. Saving values alone does not change a running process. Changing these settings does not migrate, copy or delete existing data.

Account capacity, login frequency, reader allowances and free provider budgets are separate settings. Examples are adjustable. Scale bounded scans using stable pagination, including administrators and readers beyond the first page.

## Required installation settings

| Variable | Default, example and impact |
| --- | --- |
| MYSQL_ROOT_PASSWORD | Compose only, required secret for first volume initialization. Use the generated value. Changing it later does not rotate the database login. |
| DB_PASSWORD | Required private password for DB_USER. Compose initializes MySQL with it. Missing or wrong credentials prevent startup. |
| ADMIN_PASSWORD | Required private bootstrap value. Choose an independent 24–64 character random ASCII value. The initial check requires at least 14 characters and at most 72 UTF-8 bytes. Changing the variable cannot reset an existing admin. |
| DB_USER, DB_URL | Native defaults are vault and local MySQL on port 3306, schema mangavault. Compose fixes these to its internal mysql service. For an external database use the provider endpoint, user and schema and sslMode=VERIFY_IDENTITY as in [host settings](../RENDER.md). A different URL selects another database and may run Flyway. Check the destination and backup first. |
| APP_PORT, SERVER_PORT, PORT | Compose exposes loopback APP_PORT 8088. scripts/start.sh uses APP_PORT 8080 by default. Direct Spring uses SERVER_PORT 8080. The maintenance listener uses PORT or 10000. Align container routing and health probes with the active listener. |

## Optional controls

| Variable | Default, format and effect |
| --- | --- |
| VAULT_MAX_ACCOUNTS | 5 if absent. Set a positive decimal integer through 2147483647, for example 8 on a larger private host. Empty, zero, negative, nonnumeric and overflowing values block startup. All roles, banned accounts and existing accounts count. Lowering it freezes new admissions until space exists. Deletion is never automatic. Invitations do not reserve a place. |
| VAULT_LOGIN_LIMIT | 0 disables the application budget. Example 15 on a small single service. A positive Java integer counts all POST /api/login attempts over the preceding minute per process. Excess returns 429 and Retry-After 60. Invalid or negative values prevent startup. Compose also has an independent Nginx per-address rule of 10 per minute with burst 5. Raising this value cannot override Nginx. |
| VAULT_WELCOME | true. Set false to suppress automatic tours and exempt accounts created while off. Pending progress can resume after re-enabling. Replay always works. |
| COOKIE_SECURE, SERVER_SERVLET_SESSION_TIMEOUT | false for local HTTP, true in the root image. Use true behind HTTPS. A secure cookie on plain HTTP breaks sign-in. Session timeout defaults to 8h. A duration such as 4h changes inactivity expiry. Remembered devices use separate seven-day credentials. |
| VAULT_IDLE_SECONDS | 0 in Spring or Compose, 120 in the root image. Positive seconds gate scheduled polling between visits. Host sleep can delay notifications and backups. |
| VAULT_MAINTENANCE | false. True starts only a maintenance listener in the standalone Java entry point. It prevents application writes and jobs on that process. Check all older instances have stopped. See [cutover](../RENDER.md). |
| V12_CUTOVER_BACKUP | false. Legacy authorized V12 transition only. Keep off on current schemas. |
| DB_PROVIDER, DB_QUOTA_BYTES | Optional dashboard label and positive byte limit. Default inferred MySQL or Enzonic and 0 for unknown. Example 3000000000 only for a confirmed decimal 3 GB quota. Table and index estimates cannot measure host-level free space. |
| METADATA_ENABLED, METADATA_INTERVAL_MS, METADATA_REFRESH_DAYS | true, 2600 milliseconds and 7 days. Use false for isolated runs. Keep positive conservative intervals and test provider load before changing. |
| MANGABAKA_JSONL | Optional path /data/series.jsonl in the container. Compose mounts storage read-only. Missing source prevents local dump ingestion. |
| SOURCE_WS, SOURCE_MB, SOURCE_MU, SOURCE_DEX, SOURCE_KITSU | Default true for the respective provider gates. Kitsu also requires the administrator’s catalogue opt-in, initially off. Respect [provider conditions](../PROVIDERS.md). |
| SOURCE_NU, SOURCE_WT, SOURCE_MAD | Default false. Enable only permitted NovelUpdates, WEBTOON or MADNovels lookups. Disabled sources cannot supply fresh records. |

## Optional external services

| Group | Keys, dependencies and failure behaviour |
| --- | --- |
| Public origin | PUBLIC_URL is the HTTPS origin for mail links. TELEGRAM_PUBLIC_URL is the bot origin. Each falls back to RENDER_EXTERNAL_URL on Render. Use https://library.example.org with no trailing slash, path or query. Wrong values can break delivery or route callbacks to the wrong deployment. |
| Email | MAIL_PROVIDER=gmail with MAIL_FROM equal to the authorized Gmail mailbox. Set private GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET and GMAIL_REFRESH_TOKEN together. Empty defaults disable sending. Invalid grants can fail despite a configured indicator. Use [sender setup](../RENDER.md#gmail-over-https) and test the admin address. |
| Lily | TELEGRAM_BOT_TOKEN is a private BotFather token. Default empty disables the bot. Use a unique bot and public origin per environment. Never start two deployments with one token. |
| Recovery | Private DROPBOX_APP_KEY, DROPBOX_APP_SECRET, DROPBOX_REFRESH_TOKEN and BACKUP_KEY default empty. Use the setup tool and key format in [recovery](../BACKUP_AND_RECOVERY.md). All four are needed. Wrong keys make existing archives unreadable. BACKUP_DB_USER and BACKUP_DB_PASSWORD optionally select a dedicated snapshot login. Keep them paired or leave both unset to use the application connection. Missing backup access blocks protected upgrades. |

## Hosted identity checks

Render supplies RENDER, RENDER_SERVICE_ID and RENDER_EXTERNAL_URL. The hosted migration preflight requires the public service marker when a Render instance is detected. Check it in the service dashboard if startup stops before connection acquisition. Keep the database URL private. Configure one sslMode=VERIFY_IDENTITY parameter, a trusted certificate chain and the database certificate hostname. Leave the user cap at five on the existing host.

## Small-host defaults

The [root Dockerfile](../Dockerfile) sets JAVA_TOOL_OPTIONS for a 164 MB heap, a 512 KB thread stack and one active processor. It sets SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=4, SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=0, SPRING_DATASOURCE_HIKARI_IDLE_TIMEOUT=30000 milliseconds and SERVER_TOMCAT_THREADS_MAX=24. SPRINGDOC_API_DOCS_ENABLED=false and SPRINGDOC_SWAGGER_UI_ENABLED=false keep runtime API pages off in this image. Native builds use framework defaults unless overridden. Observe memory, connection limits and latency on an isolated load test before raising capacity. An invalid JVM option can stop boot. Increasing accounts does not increase host resources.

Configure registration mode, catalogue sources, charts and backup scheduling through authorized controls. Keep integrity validation, five-point retention, token expiry and input size guards enforced on the server. Do not tune these through guessed environment keys. Use explicit true or false for switches and decimal integers for counts. Check startup and health for parsing errors. If a change fails, restore the previous configuration before retrying.

## Source operator controls

Existing adapters continue to work without registry settings. Each additional automated binding uses a dedicated environment prefix matching its key in uppercase. For the example key north_42_en the service expects the following names.

| Name | Operator action |
| --- | --- |
| GLYPH_SOURCE_NORTH_42_EN_ROOT | Set the exact permitted public HTTPS root ending in a slash, scoped to this series where possible. |
| GLYPH_SOURCE_NORTH_42_EN_IP | Pin a reviewed public IPv4 address for that host. Recheck when the provider changes infrastructure. |
| GLYPH_SOURCE_NORTH_42_EN_TOKEN | Optional server-side bearer credential for this binding and origin only. Never put it in templates, samples, repository files or logs. |

Leave these unset until access, storage, attribution and sharing are approved. Recreate the application with the approved runtime environment after a change. For Docker Compose, explicitly map just the permitted names into the application service with a private override file. Operator approval for new origins is intentional. A failed pin or TLS check stops the request. Review [mapping and fallback](READING_AND_SOURCES.md).

## Moriarty ranking

V29 uses four optional server variables. Remove legacy model, reason model, expiry and enable variables from deployment instructions. Never copy credentials into browser fields, source control, fixtures or screenshots.

| Variable | Purpose |
|---|---|
| MORIARTY_GROQ_KEY | Dedicated [Groq project key](https://console.groq.com/keys) |
| MORIARTY_OPENROUTER_KEY | Restricted [OpenRouter key](https://openrouter.ai/settings/keys) |
| MORIARTY_CLOUDFLARE_ACCOUNT | Cloudflare account ID |
| MORIARTY_CLOUDFLARE_KEY | Account-scoped Workers AI token |

1. Check [model eligibility and routing](MORIARTY.md#provider-review) privately. Confirm no paid upgrade, funding, overage or training, zero retention and appropriate terms for the account, endpoint and model. If uncertain leave the route off. Local ceilings cannot guarantee provider billing behaviour.
2. For an authorized environment only, enter the appropriate secrets in Render Environment and restart once. Missing credentials leave those routes unavailable. Changes to compatible model IDs after setup use the registry.
3. In Admin panel → Moriarty, refresh a provider catalogue, compare the exact ID and register it if absent. Check specialty, priority, daily ceiling and provider controls. Review free access and retention before enabling and saving a route. Check Everyone and My account as needed. A listing is not a successful answer.
4. Use Test saved route with the public sample. Inspect today’s outcome and latency. Disable a failing or unapproved route. Test ordinary local search with all providers off. Verify website and Telegram policies independently. Never use real reader questions for testing.
5. Recheck eligibility after plan or policy changes. Retire obsolete IDs manually. The former date variables no longer expire approvals. See [V29 coverage](INTELLIGENCE.md) for unverified work.

GLYPHARYN_CODE_SECONDS sets registration and reset code expiry in seconds. Default 300, bounded to 60–900. Restart after changes. Invitation and linked-address codes remain separate.
