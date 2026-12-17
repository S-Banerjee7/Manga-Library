# Architecture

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

The optional RecommendationReranker and EmbeddingProvider contracts reserve future integration points. A local Spring AI or Ollama adapter should operate on a small verified candidate set, check permissions and validate returned IDs, with Java ranking as fallback. No inference service is installed or invoked.

## Client

React Router handles navigation, TanStack Query manages REST data and invalidation, Zustand holds transient session and save status, TanStack Table paginates previews, and Recharts displays personal distributions. Tailwind, CSS tokens, a local shadcn-style button using Radix Slot and CVA, self-hosted Inter, Lucide and Motion form the interface. Analytics and import tools load on demand. The theme preference is browser-local. Application records live in MySQL.
