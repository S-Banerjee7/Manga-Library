# Development status · 0.2.0

Updated 15 December 2026. This is a working release for private local use. See PROJECT_SPEC.md and ROADMAP.md for scope.

## Implemented

- Spring Boot 4.0.10 with Java 25, MySQL 8.4, four Flyway migrations, BCrypt administrator login, cookie sessions, CSRF, role checks, owner-scoped REST access and health endpoint.
- UTF-8 pasted and uploaded TXT, CSV and JSON lists. Preview, manual fixes, raw labels, decimal positions, flagged review, duplicate policies, persistent worker, progress, pause, resume, cancellation, conflict logs and revision-guarded rollback.
- MangaBaka catalogue search, post-import enrichment, manual correction, optional Spring Batch JSONL scan, scheduled refresh, remote JPEG display and source links. Cached personal data stays available during outages.
- A single-JAR Linux option with embedded Vite assets. Genres & Tags supports title-level and library-wide edits, source reset, counts, combined filters and recommendation signals.
- Library grid, compact and table views, status, favorite, rating and format filters, notes, personal titles, collections, half-stars, sorting, dashboard and basic analytics.
- Chapter Manager with direct labels, increments, reset, undo, progress history, independent chapter records, read state and bulk +1 and ratings. File-based bulk changes use the import workflow.
- Explore, local content recommendations and feedback. Java interfaces reserve local model integration points. No model is required.
- TXT, CSV and JSON downloads, personal JSON restore, SQL backup and fresh-schema restore scripts. Local Git history, Nginx, Compose, CI configuration, user documentation and authenticated OpenAPI.

## Verification

The [test report](TESTING.md) records native backend, MySQL, Chromium, local Nginx, live provider, benchmark and restore results. GitHub Actions verified the Docker builds, MySQL Testcontainers tests, Compose health checks and offline browser workflows. The packaged Linux application also passed the live provider test. No live service was deployed.

## Known limits and remaining work

- The application supports one administrator. Registration, multiple roles in the UI, credential rotation, a dedicated security audit and comprehensive operational logging remain pending.
- Preview is in memory and uses server validation. Browser files are limited to 5 MB and 50,000 rows. CSV or JSON rows are reconstructed. Original text input is retained per line. A manual title edit can change the duplicate outcome shown in preview. The worker reevaluates the selected policy on write. Distinct series with identical personal titles need disambiguating text.
- Online metadata review happens after import. Requests use a bounded result set. Check important matches manually. Provider terms, availability and coverage can change. A full catalogue scan was exercised. Large live sync remains untested. The local scan requires an extracted, trusted file. When remote access is disabled, pending titles may retain a queued label. Artwork is never stored offline.
- The update feed tracks increases in reported totals. Verified current publication chapter feeds, reliable unread counts, per-source notifications and detailed chapter record edit history remain pending. Undo applies to personal progress, not record deletion. Position and chapter records are intentionally independent.
- Collections currently use comma-separated labels. More advanced sorting, density, saved filters, fuzzy library search, collection ordering, extensive metadata overrides, multi-provider configuration and customizable dashboard sections remain open.
- Recommendations use fixed weights and a bounded pool. Personalization depends on available metadata and ratings. Advanced diversity, editable preference weights, feedback reversal, quality evaluation and semantic ranking remain open.
- Portable JSON recovery requires an empty library. It excludes account credentials, recommendation feedback, job logs and full provider snapshots. Use full SQL dumps for complete server recovery. Scheduled retention, encryption automation, restore comparison and very large JSON streaming remain open.
- No Ollama, local language model, vector store or assistant is active. The next tasks are a Docker volume recovery drill, additional catalogue checks and expanded regression coverage. See ROADMAP.md.
