# Development status · Current release

## V34 · destination preferences in draft

Shared title and chapter defaults are useful for a broken link affecting many readers. The first implementation scopes them to a catalogue edition and its active language, with separate reader choices. Source Manager administers them. They do not rewrite the primary release feed. Scope currently covers eligible tested registry feeds. Standalone saved evidence, unrelated editions, template URLs and guessed links are excluded. Check workflow evidence before release.

## PR 21 · C1.13–16 follow-up

[Run 53252843021](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53252843021) on 0455d0e6 passed 164 backend and 23 frontend tests. Browser results were 27 passed, two skipped and one sign-in timeout before the dated correction test. The HTTP status was unavailable. The disposable fixture now checks login status and waits one nginx slot only on 429. The dashboard assertion and production throttling remain intact. Check DatabaseTest.datedReportsKeepEarlierDaysAndUndoAcrossChannels for 4/8/6 → 4/5/6 → 4/3/0 and both undos, including unchanged original dates and receipts. Re-run the workflow to verify.

## PR 21 · reading integrity in progress

V33 commit 0fc2bc56 passed the branch workflow. The next change adds multi-day report selection for unresolved corrections on the web and in Lily. It uses the existing V33 history receipt, with no new migration. The draft also separates unverified count reductions from position changes, previews the affected dates and lifetime impact, and checks inactivity in bounded batches. History now supports a read-only comparison of verified awards against the linked list. This can use cached results. The broader C1 checks remain open.

On 2 January 2027 the corrected import contract passed V33 CI at d941f8d0. The next draft, 416d89ad, added linked chapter evidence and undo receipts. Follow-up changes preserve archive order, support bounded pagination and add cross-channel recovery checks. Verify the newest head independently. No production change is authorized.

The V32 baseline ad139b4c passed the isolated workflow. V33 work began at f2a80760. Only the draft branch is targeted. Work in order through [C1–C5](docs/INTELLIGENCE.md). Verify data integrity, then catalogue and sources, then UI, before expanding assistant capabilities. The approved production state is unchanged by this work.

## V32 work in draft · 1 January 2027

The active draft adds resumable, reader-driven Match Review checks and daily in-panel Lily reports. V31 adds route checks and independently controlled file readers. See the [coverage checklist](docs/INTELLIGENCE.md). This remains development work. No production send, provider-account or release verification is implied.

## V31 account verification

Registration and password recovery use short codes and retain separate purpose, mailbox and expiry checks. The draft adds recovery coverage for pending delivery records and persistent administration. See [the checklist](docs/INTELLIGENCE.md).

V30 work continues on draft PR #21. The six-scene welcome tour stays in place. Live provider, outbound notification and deployment verification remain open. See [reading delivery and verification](docs/READING_DELIVERY.md).

## Development · 31 December 2026

V30 on feature/moriarty-2-lily follows the deployed V28 baseline. See [current evidence and outstanding work](docs/INTELLIGENCE.md). Run the frontend build, unit suite and Playwright intelligence and welcome specs, backend tests and isolated recovery matrix. Earlier release records below describe prior candidates.

## Historical record

## Unreleased · Project Moriarty · 30 December 2026

Development branch `feature/moriarty-integration` starts at `0b2f5e2`. The original foundation is intact. [Implementation 3d3013e](https://github.com/S-Banerjee7/Manga-Library/commit/3d3013e97c6e46781a55a6c501336df3f6ea02f0) was the earlier V28 development checkpoint. The integration follow-up adds shared chapter discovery, guided source registration, mobile email layouts, per-task analysis and independent site and reader controls. See the [implementation and remaining milestones](docs/MORIARTY.md), [verification](TESTING.md) and [change list](CHANGELOG.md). The V28 candidate adds Case Files, verified chapter evidence, richer discovery and quota controls. V27 and V28 change the database regardless of the master switch. No production cutover, provider account validation or live inference is recorded here. The V26 deployment below remains the last recorded production baseline.

## Reader interface and Lily follow-up · V26 compatible

[PR 19](https://github.com/S-Banerjee7/Manga-Library/pull/19) shipped on 29 December 2026 at [7ee3485](https://github.com/S-Banerjee7/Manga-Library/commit/7ee3485a5f5ae74286cfbad8199be49aeb6fb961). The maintenance and application builds used identical code. The previous writer was deactivated. A deployment session interruption extended maintenance to about 2 hours 50 minutes. The service returned at 14:55 UTC. For future cutovers arrange an independent timer and an operator able to resume the verified deployment if the controlling session disconnects.

This patch retains the V26 schema, backup format, access limits and provider settings. The [reader guide](GUIDE.md) describes chapter searches and the new help pages. Existing chat menus refresh on the first active delivery sweep after startup. [Release checks](docs/RELEASE.md) apply to the final commit. Confirm the deployed revision in hosting history.

## V26 · Reader experience · 29 December 2026

[PR 18](https://github.com/S-Banerjee7/Manga-Library/pull/18) shipped at [889425b](https://github.com/S-Banerjee7/Manga-Library/commit/889425bcd82be5f35becc5a5eead1dc9eaa1ebfe). The previous writer was retired under maintenance. The application verified an encrypted recovery point, migrated V20 through V26, verified the reader inventory and catalogue identities, and passed the hosting health probe. The separate recovery destination was unused.

V21–24 add welcome progress, shared alerts, saved preferences, original titles, reply navigation and channel controls. V25 adds independent reading sessions and dated reporting. V26 adds managed edition sources and backup schedule history. See [reader and operator workflows](docs/READING_AND_SOURCES.md), [changes](CHANGELOG.md) and [verification](TESTING.md).

Real delivery to consenting recipients, current provider coverage and Google verification remain separate checks. Keep the [release safeguards](docs/RELEASE.md) for future upgrades. In that release Moriarty remained a separate experiment.

## V20 · Reading controls

In-library icons change colour on neutral buttons. Title details label personal status and series publication separately. Reading uses blue, Rereading violet and Completed green. Reader controls use immediate feedback and ordered writes per title. Chapter Manager filters before counting or pagination. Progress checks cover manual, bulk, undo, chapter records, imports and Telegram. Status events are distinct from chapter activity and survive personal backups. Dropped suppresses release and publication notices and comment alerts for that entry. Existing channel preferences and tracking remain intact.

The dashboard links to reader-specific filters. Notification switches save independent channel bits. Edition comparisons and manual search show adapter or stored provider names with an unknown fallback. Static public pages explain the app, sender permissions and retention. External ownership checks remain separate. See [verification](TESTING.md) and [upgrade precautions](RENDER.md).

The [initial release checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50678981631) and packaged image passed. The additional V19 restore case checks that refreshing the Telegram menu preserves a paused chat. Hosted migration still requires maintenance, a verified recovery point and matching inventory before reopening.

## V19 · 20 December 2026

See [verification](TESTING.md) and [deployment checks](RENDER.md). The release requires an independent verified database copy before upgrading the hosted installation. A maintenance-only listener allows a rolling host to retire the previous writer before Flyway starts. Database & Backup shows the migration version, engine, latest verified copy and estimated table storage. Admin → Gmail supports a connection check and a test message to the administrator’s own linked address.

| Request | Implementation and limits |
| --- | --- |
| Provider independence | Stable edition UUIDs, provider keys, merged-ID lookup and cached metadata. Existing routes and foreign keys retain their numeric IDs. A provider outage can leave a title stale. |
| Broader coverage | Combined MangaBaka and MangaUpdates manual search, opt-in Kitsu search and chart, additional browser research links. Catalogue activation belongs to admins. Staff can add supported charts after a probe. Arbitrary URLs and scraped mirrors are excluded. |
| Assisted matches | Name variants, cached choices, inline comparison, manual editor, explicit confirmation, conflict checks and batch undo. Ambiguity stays with the reader. The batch queue only includes unlinked titles ready for review. |
| Sorting and navigation | Directional sorting, phone filter layout, jumps in numbered lists including comments, imports, saved titles and collections. Discover sorting is per page. For You and incremental chapter feeds build on previous results. |
| Reader interface | Discovery publication badges, Trending selection, stronger action controls, separate collection counts and direct confirmed deletion. Existing icon filters, links, status editor and chapter history remain. Use the check to finish or resume and the Completed filter to browse. |
| Calendar | History and Latest Updates show taps for comparisons with previous full periods. Release totals reflect observed increases and can include corrections. Analytics keeps rolling windows with streak and pace details. |
| Time zones | Automatic initial device zone for readers, manual override for everyone. Gmail is optional. A different device cannot reset the saved choice. Shared operational backups use India time. |
| Delivery | Telegram /weekly, opt-in annual summaries and separate status and reply choices by channel. Unknown states, personal overrides, absent source data and idle hosting limit delivery. No yearly command. |
| Reader management | Gmail and Telegram summaries with dedicated controls, staff actions in the activity log, signup method for new accounts and minimal self-deletion records linked from the administrator inbox. Older origins stay unknown. |
| Sign-in | Remember me, username or linked verified Gmail. Registration closure preserves existing access. Admin-created users can continue with username alone. |
| Artwork | Input up to 8 MiB. The optimized uploaded JPEG travels with JSON and database backups. Text exports and external images have different limits. |
| Branding | Public robots.txt and updated sign-in and privacy information. Google verifies domain ownership separately. No Google resubmission or production change is part of this branch. |

Open checks before rollout include hosted backup verification, independent restore rehearsal, external source health, live delivery and the Google review. No verification or matching rate is inferred from private reading lists.

## V18 · Global charts and personal appearance

[PR #13](https://github.com/S-Banerjee7/Manga-Library/pull/13) passed the [integrated checks](TESTING.md). Discover and Telegram share a Global and Local selector. Administrators and moderators can manage the two supported charts. Reader accent choices follow the account. Admin activity opens the viewer’s saved entry or a series preview. See [GUIDE.md](GUIDE.md) and [PROVIDERS.md](PROVIDERS.md) for details.

## V17 release checks

The first [reader controls build](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50487684063) passed. [PR #12](https://github.com/S-Banerjee7/Manga-Library/pull/12) passed its integrated checks and shipped on 19 December 2026. See [verification results](TESTING.md) for test scope and remaining live checks. See GUIDE.md for user flows and RENDER.md for upgrade checks. The monthly schedule and trusted device option default to off.

Updated 19 December 2026. This release supports private local and hosted libraries. See PROJECT_SPEC.md and ROADMAP.md for scope.

## Project Glypharyn

The [G emblem](frontend/public/glyph.svg) appears on the sign-in screen, sidebar and mobile Home tab. The [120 px PNG](frontend/public/icon.png) is a raster export of the same artwork. Google OAuth branding is configured separately in the sender's Cloud project.

The [release](https://github.com/S-Banerjee7/Manga-Library/pull/6) is live from main on a single free service. The former service is suspended. Keep it suspended to avoid a second writer and duplicate jobs on a newer schema. See [test results](TESTING.md) for verification boundaries. After publishing the sender OAuth project, rotate the testing refresh token and verify receipt using the account owner's mailbox.

Closed by default. The authenticated site and private Telegram webhook run together. V14–V16 add registration, email, moderation, notifications and expiring file confirmations. See [configuration](RENDER.md) and [launch limits](ROADMAP.md). GitHub test evidence is recorded separately from production rollout.

## Project Moriarty

See the [V28 development handoff](docs/MORIARTY.md). Local ranking remains the recommendation engine. No external account or deployed integration has been validated.

## Manual recovery and Project Lily · 18 December 2026

[Manual recovery](BACKUP_AND_RECOVERY.md) adds a private, externally stored history, a five-copy retention window, verified downloads and a standalone offline decoder. Both admin entry points use the same service. The cutover verified live storage access. Keep a separate offline key and an encrypted download for a privately authorized recovery drill. Backups remain manual.

Flyway V13 adds progress origin and expiring confirmations. Lily supports paged library browsing, shared alerts, per-page manual feed checks, and new-title confirmation. Administrator chats alone can unlink by command. History and updates use aligned responsive rows, alerts have compact controls, shelves and labels have refreshed navigation, and title queries tolerate missing articles.

## Reader tools and private Telegram alerts · 17 December 2026

Unread filters preserve explicit chapter zero. Analytics release groups link to the matching shelf. The dashboard shows a personal greeting and a compact inbox. Library and discovery searches use title and alias matching, and For You includes saved title signals. Cache reuse reduces repeated requests. First loads still depend on remote availability.

Flyway V12 keeps existing Telegram links and supports two connections per reader. Progress notes from text, captions and filenames need confirmation. Notifications can use favorites, bookmarks, custom titles or the entire library. Monthly activity reports use chapter gains, and administrator tools support connection review and revocation. See [setup](RENDER.md#telegram-setup), [instructions](GUIDE.md#project-lily--telegram) and [verification](TESTING.md).

## Published counts and recommendations · 17 December 2026

The badge, Telegram progress and published ranges distinguish a higher catalogue total from an incomplete source list. Manual lists include a numbered draft generator, and the optional reader pattern has a worked example and preview. For You supports more batches and a fresh rerank, with public catalogue expansion when enabled. See [test coverage](TESTING.md) for the scope of verification.

## Telegram · 17 December 2026

A webhook in the existing Spring service supports private chat linking, progress lookup and edits, undo, recent titles, release checks, linked chapters and confirmed removal. Each installation needs a dedicated token. See [setup](RENDER.md#telegram-setup), [commands](GUIDE.md#project-lily--telegram) and [verification](TESTING.md). Live delivery requires a configured bot.

## Saved titles and chapter links

Favorites combines Discover and library entries. Both saved pages expose format and alias filters. English lookup can supplement MangaUpdates listings. Older WEBTOON pages can supply direct episode links. Private chapter URL patterns are optional and included in JSON recovery. [Verification](TESTING.md) distinguishes offline tests from live provider coverage.

## Reading and discovery

Opening a collection shows its members, progress and quick updates. Management is separate. Discover supports provider and cached pages for each format, including searches. Backup preview can be cancelled before submission. The sign-in form requests empty credentials. Browser extensions may override this preference.

MangaDex English chapters, English WEBTOON episode links and MADNovels chapter pages use provider-specific destinations. Existing cached feeds acquire links on refresh. Chapter availability varies. The direct link and progress controls are independent.

## Reader and hosting improvements

The [single-service image](RENDER.md) was verified with disposable MySQL under a 512 MiB container limit. Actual Render, Enzonic and external source availability depend on the deployment. The application supports optional account and sign-in limits, latest-login session replacement, field-specific reader feedback and published chapter ranges in search and library filters. NovelUpdates and WEBTOON use recent public listings for submitted links. Existing manual lists remain available. See [verification](TESTING.md).

[Recovery and reader testing](TESTING.md) covers transactional restore modes, collection management, confirmed reader deletion and the blank login form. Settings are local to each browser. Novel listings support an alternate MADNovels source and pasted release rows. Keep manual lists when provider access is unreliable.

## Implemented

- Administrator-only account and activity controls, role-based comment labels, custom reader badges, mute and ban actions, session revocation and moderation history.
- Discover exclusions with a searchable restore list. Lettered release ordering and cached feed repair. See [verification](TESTING.md) for the mobile and multi-account checks.

- Edition-aware match correction, one-step undo, queue filters and inline review actions.
- Shared edition discussions with replies, spoiler toggles, editing, deletion and moderation. Separate catalogue totals and numbered releases with source warnings.
- Optional root Dockerfile for running the packaged web service against external MySQL. See [hosting without a card](NO-CARD.md) for limits.

- Reader profiles and passwords, admin-created accounts, cover uploads, label-aware search, manual chapter lists, paginated provider feeds, source switching, publication overrides, responsive detail and library views, portable v4 backups and non-destructive metadata merge.
- Spring Boot 4.0.10 with Java 25, MySQL 8.4, eight Flyway migrations, BCrypt administrator login, cookie sessions, CSRF, role checks, owner-scoped REST access and health endpoint.
- UTF-8 pasted and uploaded TXT, CSV and JSON lists. Preview, manual fixes, raw labels, decimal positions, flagged review, duplicate policies, persistent worker, progress, pause, resume, cancellation, conflict logs and revision-guarded rollback.
- MangaBaka catalogue search, post-import enrichment, manual correction, optional Spring Batch JSONL scan, scheduled refresh, remote JPEG display and source links. Cached personal data stays available during outages.
- A single-JAR Linux option with embedded Vite assets. Genres & Tags supports title-level and library-wide edits, source reset, counts, combined filters and recommendation signals.
- Library grid, compact and table views, status, favorite, rating and format filters, notes, personal titles, collections, half-stars, sorting, dashboard, streaks, period trends, coverage and breakdowns.
- Chapter Manager with direct labels, increments, reset, undo, progress history, independent chapter records, read state and bulk +1 and ratings. File-based bulk changes use the import workflow.
- Four paginated Discover feeds with library progress, per-reader bookmarks, shared favorite state, provider identity reconciliation, mobile tabs and optional HTTPS proxy configuration.
- Local content recommendations and feedback. Java interfaces reserve local model integration points. No model is required.
- TXT, CSV and JSON downloads, personal JSON restore, SQL backup and fresh-schema restore scripts. Local Git history, Nginx, Compose, CI configuration, user documentation and authenticated OpenAPI.

## Verification

The synchronized Discover test verified separate marks and progress for 15 concurrent readers on one series. The [test report](TESTING.md) records native backend, MySQL, Chromium, local Nginx, live provider, benchmark and restore results. For the prior release GitHub Actions verified the Docker builds, MySQL Testcontainers tests, Compose health checks and offline browser workflows. The packaged Linux application also passed the live provider test. See RENDER.md for the single-service deployment.

## Known limits and remaining work

- Readers are created by an administrator. A production security review, recovery tools, host benchmarking and operational monitoring remain pending.
- Preview is in memory and uses server validation. Browser files are limited to 5 MB and 50,000 rows. CSV or JSON rows are reconstructed. Original text input is retained per line. A manual title edit can change the duplicate outcome shown in preview. The worker reevaluates the selected policy on write. Distinct series with identical personal titles need disambiguating text.
- Online metadata review happens after import. Requests use a bounded result set. Check important matches manually. Provider terms, availability and coverage can change. A full catalogue scan was exercised. Large live sync remains untested. The local scan requires an extracted, trusted file. When remote access is disabled, pending titles may retain a queued label. Uploaded artwork is stored in MySQL. Remote covers require connectivity.
- The update feed tracks increases in reported totals. Direct reader coverage varies by source. Exact counts of missing chapters and detailed chapter record edit history remain pending. Undo applies to personal progress, not record deletion. Position and chapter records are intentionally independent.
- Collections currently use comma-separated labels. More advanced sorting, density, saved filters, fuzzy library search, collection ordering, extensive metadata overrides, multi-provider configuration and customizable dashboard sections remain open.
- Recommendations use fixed weights and a bounded pool. Personalization depends on available metadata and ratings. Advanced diversity, editable preference weights, feedback reversal, quality evaluation and semantic ranking remain open.
- Portable JSON recovery supports Restore, Merge and confirmed Replace for the current administrator. Progress is kept in memory on one instance. Large files must fit the Java heap. It excludes account credentials, recommendation feedback, job logs and full provider snapshots. Use full SQL dumps for complete server recovery. Scheduled retention, encryption automation, restore comparison and very large JSON streaming remain open.
- No Ollama, local language model, vector store or assistant is active. The next tasks are a Docker volume recovery drill, additional catalogue checks and expanded regression coverage. See ROADMAP.md.

Account and Lily follow-up · Username sign-in, invitation opt-out, account limits, folded bookmark mark, public OAuth information pages and in-place Telegram navigation. No new schema migration. Status summaries for moderators exclude archives and operational controls.

Gmail verification accepts the Settings request without invitation fields. Telegram introductions and controls require an active chat link. The sidebar and sign-in icon scale with the wordmark. No schema or credential changes.

Verification and notification emails use the site name Glypharyn in the From header. The sending address still comes from the deployment environment.

Reader screens now explain actions, privacy choices and common errors in everyday language. Settings keeps site-by-site sharing details in an expandable section. Administrative diagnostics remain available to staff.

### Reader activity and portable exports

Reader activity uses page scrolling. Password fields have individual visibility controls and title details show publication badges. Match review exposes alternate names and optional external searches. TXT uses sorted personal names and current labels. CSV adds catalogue and reading links. The personal JSON format and database schema remain unchanged. Dashboard and bot storage use decimal MB. See BACKUP_AND_RECOVERY.md for V18 restore checks.

## Assisted matching · 20 December 2026

Match Review can check unlinked entries in groups of 12 using the existing rate-limited MangaBaka client. Manual review stays available. Server-side approvals require an exact name and an explicit selection. Apply and undo use transactions and revision guards. No new database migration, scheduled task, external subscription or configuration is needed. The existing V18 recovery procedure covers saved matches. See [reader steps](GUIDE.md#assisted-matching) and [verification](TESTING.md).

### Follow-up checks

The next V34 tests exercise reader locks during the inactivity sweep, idle wake, shared-source confirmation and recovery of populated source preferences. The reading ledger can freeze a later exact match to a reader-reported interval on a subsequent receipt. This protects against duplicate credit when source IDs move or labels change. A report without matching evidence stays aggregated. The active English ordering adapters exclude unavailable, untested and template-only managed sources. Broader multilingual evidence coverage remains open.

The populated V34 recovery rehearsal exposed a native JSON import error in the earlier snapshot writer. The correction converts only those hex literals to utf8mb4. Rehearse with nonempty JSON independently from encryption and integrity verification. No production archive was accessed.
