# Architecture

## V30 reading delivery

A common policy checks per-reader events and revalidates per-channel claims. Short transactions record intent before outbound calls. The web service owns the sweep and handles ambiguous acknowledgements separately from definite failures. See [reading delivery and verification](docs/READING_DELIVERY.md).

## V29 development

[Governance and routing](docs/MORIARTY.md) are shared between HTTP and Telegram. Durable model settings, aggregate-friendly attempt records and background artwork live in MySQL. Session conversation state and active work are transient. Routes consume only constrained task input, and mutation endpoints recheck identity and evidence. See [scope and verification limits](docs/INTELLIGENCE.md).

## Reader state across clients

The Spring application owns eligibility. AlertRules combines list and status flags, LilySettings and LilyMenu serialize preference changes per reader, and LilyNews reads release milestones, inbox rows and independent delivery positions. Keep Full library exclusive, ordinary exclusions chapter-only and channel consent independent. Discussion records a direct reply reference and a public display label. Never share a reader’s original_title as a catalogue alias.

Library records raw events. Insights, CalendarReport and LilyNews use Releases.forwardGain for movement between known numbers. Streaks count active edit days. Publication totals remain a separate feed. Preserve this distinction when changing statistics, personal exports and restore logic.

## Maintainer map

Use [operations](docs/OPERATIONS.md) to run independently and [the release checklist](docs/RELEASE.md) to ship changes. Paths start at backend/src/main/java/com/mangavault unless indicated.

| Responsibility | Entry points and invariants |
| --- | --- |
| Identity | auth/Security, Profiles, Access, Operations and LoginBudget. Every new reader uses the same serialized creation transaction. The signed-in owner scopes reader data. Admin controls account grants, moderation permissions and capacity visibility. Keep CSRF, session version checks and account boundaries. |
| Library | library/Library and Shelves. Accounts own entries and collections. Entries optionally reference a catalogue edition. Preserve raw chapter strings, local marks, notes, revision conflicts, history and distinct publication state. |
| Discovery | metadata/Discovery, SourceOptions, Kitsu and Covers. Discover keeps partial and exact matches. Matching uses stricter identity rules. Provider requests stay on the server with explicit source switches. |
| For You | recommendation/Ranking and DiscoverApi. Owner-specific preferences use genres, tags, authors and format. Empty positive profiles stop before remote expansion. Score is a ranking heuristic, never a probability. |
| Messaging | auth/Mail and Access handle Gmail delivery. telegram/TelegramApi validates incoming updates and edits callback messages. TelegramBot routes linked chats to reader operations. Preserve cancellation, deduplication and revalidation on writes. |
| Recovery | recovery/MigrationGate, RecoveryService, BackupLedger, MysqlSnapshot and VaultArchive. Flyway SQL lives under backend/src/main/resources/db/migration. Personal exports and operator archives have different scopes. |
| Web client | frontend/src/main.tsx mounts authenticated routes. api.ts handles CSRF and query state. ReadingActions.tsx queues optimistic quick writes. Welcome.tsx is lazy loaded. Keep the original logo and reader themes. See [onboarding](docs/ONBOARDING.md). |

Glypharyn owns the application. Lily shares its library, notification preferences and permissions through Telegram. [Moriarty](docs/MORIARTY.md) is a disabled-by-default module in this V28 candidate. It reads local ranking signals and delegates personal changes to existing services. CaseFiles validates and records approved shared metadata edits. ChapterEvidence stores public English chapter identifiers independently of model availability. See [decisions](DECISIONS.md), [roadmap](ROADMAP.md), [provider policy](PROVIDERS.md) and [tests](TESTING.md).

## V19 edition identity and clocks

Each catalogue row has a unique edition UUID. A deterministic namespace covers signed legacy IDs. New app writes allocate random UUIDs. The old numeric foreign keys and API routes remain compatible. A separate edition_sources row maps each supported provider to its remote key. Refresh follows these keys and verifies identity and format. A secondary lookup can supply missing fields. It cannot replace a preferred title or silently overwrite a known total. Failed refreshes retain the last successful version and wait six hours before retrying in the background.

Consolidation requires an explicit cross-reference, compatible formats and one unambiguous destination. If a reader owns both rows they are kept for review. A merged UUID resolves through edition_redirects. Assisted confirmation rechecks the account, revision, conflicts and catalogue in the transaction. Preview approval and undo receipts expire after 30 minutes or cache eviction.

JDBC sessions use UTC. Browser detection writes a region once when no preference exists. ReaderTime resolves the saved IANA zone or Asia/Kolkata. History instants stay fixed when preferences change. Calendar windows use local midnight and an exclusive end so daylight saving transitions can span 23 or 25 hours. Series publication years and source date labels remain calendar values. Elapsed security deadlines and the operator backup schedule remain independent of display preferences.

## Device sign-in and discovery

Trusted sign-in uses an optional HttpOnly SameSite Strict cookie. Only a digest, account ID, login version and seven-day expiry persist. Login version checks enforce the latest login and moderation changes. Catalogue writes group up to eight titles per transaction. Discover shows cached first-page matches during remote requests. Global Trending alternates public provider charts in staff-defined order and deduplicates shared MangaUpdates identifiers. Cache keys contain only providers and formats. Bans apply before pagination, then the viewer’s own library is joined. Local ranks increases recorded over 30 days in the shared Discover pool, then community rating. Lily uses the same ranking and recommendation providers. MangaDex details use public series, English releases and statistics when available.

## Project boundaries

```mermaid
flowchart TD
  Web[React client] --> Security[Project Glypharyn]
  Chat[Private chat] --> Lily[Project Lily]
  Lily --> Core[Owner-scoped services]
  Security --> Core
  Core --> MySQL[(MySQL)]
  Core --> Ranking[Local ranking]
  Security --> Moriarty[Project Moriarty]
  Moriarty --> Ranking
  Moriarty --> Core
  Moriarty -.-> Router[Optional analysis]
  Core --> Sources[Provider adapters]
  Security --> Mail[HTTPS email]
  Security --> Backup[Admin recovery]
  Lily --> Backup
  Backup --> MySQL
  Backup --> Storage[Encrypted Dropbox folder]
```

These are responsibilities inside a single application. Stable Java packages, archive framing, secret derivation, personal export versions, browser preference keys and API paths preserve compatibility. The HTML title supplies the client name and `common.Brand` supplies server copy. The bot keeps its own identity. The avatar, hero artwork and existing cover storage stay separate from the G favicon.

### Authorization and future plans

Role checks operate on authenticated account IDs. Each protected request compares its server session version to MySQL. Signing in again, recovery, bans and changing grants invalidate old sessions. Changing grants also disconnects Telegram. A moderator may resolve flags on Reader comments. Additional bits allow removal or muting. Every action locks the actor and target before writing an audit record. Admin URLs, backups, grants and protected accounts stay out of moderator scope. Revoke a moderator role before using ordinary reader management.

Account creation serializes on the administrator row. Username and verified email are database-unique. The Mail interface isolates credential handling. Verification uses purpose-bound single-use SHA-256 digests with a 20-minute lifetime. Public issuance and completion have a process-wide rate budget plus per-address delivery cooldown. Passwords use BCrypt. A reset requires the still-bound address and revokes linked chats. Use edge throttling and durable abuse controls before a public launch.

FREE and PREMIUM are dormant account labels. All readers retain the same features. Plan labels never confer permissions. Future Lily capabilities and ad-free preferences belong behind server-side eligibility decisions, independently of staff roles. Project Moriarty reads Ranking without replacing `RecommendationProvider`. Its web client previews selections and asks for confirmation. The server rechecks the actor, grants, targets and revisions. Never pass account credentials, recovery data or private reading histories to a model.

### Capacity review

The root container limits heap to 164 MiB, CPUs visible to Java to one, Tomcat threads to 24 and Hikari connections to four with zero minimum idle. Backups temporarily use one extra connection and an advisory lock. The default two-minute activity window pauses routine polling. No scheduler keeps the host awake. Monitor API attempts, average duration, server errors, heap, import status, source activity and mail failures on demand. In-memory counters restart with the process. Use Render metrics for container memory and CPU.

Cached browses share public results. Reader flags are joined afterwards. Cover bytes use a bounded 24 MiB cache. Per-source requests are rate limited. Fuzzy local discovery currently examines up to 3,000 recent rows per format and local ranking takes up to 1,000 candidates. Large libraries and artwork-heavy exports can strain heap. Personal exports materialize data before delivery. Lily serializes file generation and caps sends at 8 MiB. Use a streamed export before increasing limits.

Review query plans at each capacity increase, especially full-library watch joins, alias scans and ranking. Indexing includes per-owner notification order, expiring token lookup and unresolved flag ordering. Retain one instance until sessions, mail delivery, rate limits, webhook ownership and scheduled work have shared coordination. Update receipts deduplicate Telegram changes. Delivery following a network timeout may repeat. Free-host sleep delays alerts and recaps.

## Single-service hosting

[Render deployment](RENDER.md) uses the root Dockerfile. GitHub is the build source. Render terminates HTTPS and forwards the web UI, client routes and same-origin API to one Spring process. Only Spring opens the TLS database connection to Enzonic MySQL. The embedded client has no database configuration. The account version advances on successful login. An earlier session is rejected at its next API check. The optional Telegram adapter shares the Spring process. Local inference is a future extension.

## Telegram account links

Spring registers a webhook when configured. The webhook checks a token-derived secret and accepts private messages and button presses from the chat owner. Browser pairing and disconnect use normal session and CSRF checks. The database stores a digest of a five-minute single-use pairing code. Each reader can connect two private chats. A unique chat ID and a constrained two-slot key enforce ownership and capacity. A pending link occupies an available slot. Account deletion, a ban, an administrator sign-out or password change revokes the link.

The bot uses owner-scoped library queries and progress transactions. Update receipts commit with changes to prevent duplicate delivery from applying an action twice. Receipts contain bot and update IDs with timestamps and are pruned after three days on incoming traffic. Progress buttons carry the entry revision. Removal requires a short-lived confirmation bound to the reader, title and revision. The webhook returns a Telegram sendMessage response. A lost reply can be checked with /progress. Personal JSON exports exclude Telegram links, receipts and preferences. A progress preview expires after five minutes, binds the chat, entry and revision, and is consumed on save. Admin routes require the administrator role. The command log stores action categories for 30 days. Pairing codes are excluded.

A scheduled job uses the active work window. It compares the highest listed label against a per-reader, per-item source baseline. Source changes reset the baseline. A correction below the high point cannot trigger a second alert. New listings ahead of progress populate the dashboard inbox for 45 days. The API returns at most 60 library notices. A separate cursor for each chat advances through matching notices in order, sending up to three per sweep. Sending can retry after a failure, so exactly-once delivery is not guaranteed. The recap compares completed calendar months in Asia/Kolkata. Telegram and reader queries share the existing service and database.

For user-supplied NovelUpdates series links and WEBTOON list links, Spring constructs a fixed public endpoint. A bounded five-minute cache shares recent results. Only labels actually present in a listing are added. Manual lists remain local. Numeric published filters run in the library query before pagination and never infer chapters from personal progress.

## Saved editions and chapter destinations

The saved shelf joins marks and favorite entries for the current owner. A linked catalogue ID represents one edition. Manual entries can appear without a catalogue record. Formats remain independent even when their translated names coincide.

An open title can request a supplemental MangaDex page. Spring uses public catalogue details, checks language and edition identity, and caches public matches for four hours and English pages for 30 minutes. The client joins the exact raw label to preserve decimal and suffix distinctions. An ambiguous result leaves the index available. English WEBTOON archive pages use the published viewer href and matching series number with RSS fallback on the first page. Only the private response expands a reader pattern. Neither shared feeds nor outbound requests to arbitrary reader domains receive this setting. Following a link opens a new tab without writing progress.

## One deployable backend

With the desktop Maven profile Spring serves the packaged React files and forwards client routes to the index page. In Compose the browser loads the Vite build from Nginx and uses relative /api paths. Nginx forwards requests to Spring MVC. Only the web port is published on loopback. MySQL 8.4 uses InnoDB, utf8mb4 and a named volume. The test and development paths can also run all three processes natively.

The backend is a Java 25 modular monolith. The auth package uses Spring Security sessions, BCrypt, a Spring Data JPA account repository, Hibernate validation and MapStruct profile mapping. Public registration is closed. The first administrator comes from the environment. Services obtain the authenticated owner's ID on the server. The remaining modules use parameterized Spring JDBC queries and transaction management. Writes use request records. Many read projections use SQL maps. A complete typed response layer remains work for the next API revision.

## Data ownership and consistency

Accounts own library entries, job logs and recommendation feedback. Catalogue IDs reference MangaBaka. Entries retain a private title key, reading status, raw chapter string, optional precise DECIMAL position, nullable DECIMAL rating, favorite state, notes, collection labels and revision. An owner can link a provider ID once. Cached catalogue data never supplies a personal rating or current position. Deleting an entry cascades to its chapter records and history. Job logs survive to support audits and safe retries.

Progress actions lock the entry and compare its revision. A bulk request sorts IDs before locking and commits atomically. Undo restores the last eligible manual position and marks the original history event undone. A title at chapter 121 has no inferred list of 121 read records. Deleting a chapter record leaves progress intact.

## Import sequence

The browser decodes UTF-8 and requests preview. The server normalizes whitespace, keeps numeric title components, identifies special labels and compares case-folded NFKC keys against existing and preceding rows. Plain text is retained per row. JSON and CSV preserve parsed row content, with serialization differences possible. Fuzzy names are for provider suggestions only.

Confirmation transactionally stages jobs and items. A scheduled worker takes 100 rows under a locked job, updates progress, records previous values and commits counters together. The durable state is in MySQL. After restart, running jobs continue from pending rows. Cancel leaves already committed work. Rollback walks applied rows in reverse. The expected revision advances only for consecutive changes by the same import. Any intervening manual edit protects that entry. Manual progress history remains separate from imported activity.

## Catalogue

MetadataProvider isolates the remote client. Spring RestClient fetches public series results. Caffeine retains up to 300 search results for six hours. Resilience4j limits request frequency. Failed lookups back off before entering review. Exact, unique active comic titles in a bounded result set are eligible for automatic linking. Aliases, initials and Jaro-Winkler similarity are heuristic review hints. Ambiguity leaves a local entry intact. Results are bounded, so manually confirm important links. A Spring Batch tasklet can stream a local v1 JSONL file in a background thread. Only requested, uniquely matched series are retained. This optional scan may be rerun after interruption.

The catalogue stores top-level descriptive fields and remote artwork references. A fixed-host, no-redirect JPEG endpoint limits response bytes and sends no-store. The scheduled refresh checks stale catalogue rows and records increases in reported chapter totals. A provider total may include specials or corrections. It does not establish the latest readable chapter or an accurate unread count.

## Genre and tag ownership

Migration V3 adds nullable personal lists on entries. A null list inherits MangaBaka metadata, a saved list takes priority, and an empty string explicitly clears the field. Each list is independent. The label index counts each label once per title. Search, filters, exports and recommendations use the effective labels. Bulk edits lock affected entries and check the observed count. Edits increase the revision, so subsequent rollback cannot silently overwrite them.

## Recommendations and eventual AI

The local ranking profile combines the library, Discover favorites, bookmarks and reactions. The first batch skips a popularity lookup when at least 60 catalogue rows exist. The browser reuses fresh Discover pages for three minutes and invalidates them on writes. Each For You batch excludes previously displayed IDs, reacted titles, linked titles and global bans before ranking up to 1,000 candidates. A format filter narrows the candidate pool. Later batches also request pages from Discover’s shared public cache, rotating formats when no filter is set. The client keeps the previous results until refresh or a format change. The server receives only the current selection and previously displayed IDs. Provider page requests contain no reading history.

RecommendationProvider ranks up to 1,000 cached candidates. Ratings, completion, favorite flags and explicit reactions contribute preference weights. The ranker weighs tags at 40%, genres at 32%, authors at 16% and format at 12%, normalized over available fields. Logarithmic scaling moderates the influence of common labels. Hide, like and dislike remove the reacted title from the current feed. Like and dislike also influence related candidates. Local title keys, aliases and IDs exclude known entries. The score is a ranking aid. Imported chapter counts are never interpreted as reading frequency.

The optional RecommendationReranker and EmbeddingProvider contracts reserve future integration points. A local Spring AI or Ollama adapter should operate on a small verified candidate set, check permissions and validate returned IDs, with Java ranking as fallback. Neither contract is needed to run For You. The optional Moriarty router is independent of both.

## Client

React Router handles navigation, TanStack Query manages REST data and invalidation, Zustand holds transient session and save status, TanStack Table paginates previews, and Recharts displays personal distributions. Tailwind, CSS tokens, a local shadcn-style button using Radix Slot and CVA, self-hosted Inter, Lucide and Motion form the interface. Analytics and import tools load on demand. The theme preference is browser-local. Application records live in MySQL.

See [reading progress and edition sources](docs/READING_AND_SOURCES.md) for the ledger rules, corrections, rereading workflow and source permissions.

## Long-term reading archive direction

Keep the work, its edition and language, source identity, and personal reading pass distinct. A future expansion should accommodate world comics, short fiction, novelettes, novels and multilingual books, including completed works with no ongoing feed. Allow independent issue, volume, chapter, section, page and completion units, including compound positions such as volume plus chapter. Preserve raw labels and unknown totals. A source adapter supplies evidence about a particular edition and unit. A reading event records the unit, provenance, time and pass. Avoid summing unlike units or manufacturing coverage. This direction does not enable new media or change today's chapter semantics.
