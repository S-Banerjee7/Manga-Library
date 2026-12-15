# Roadmap

## Current vertical slice

Phases 1 through 8 have runnable code. The acceptance path spans login, personal import and match review, library search, details, chapter records, undo, ratings, discovery, non-LLM recommendations, exports and restore. See DEVELOPMENT_STATUS.md for scope boundaries.

## Next iteration

1. Add a full MySQL dump and restore drill to the Compose CI job. Expand typed API projections, explicit provider errors, audit records and password rotation.
2. Harden import review with local alias candidates, per-row provider previews, a correction queue for failed decisions, and streaming preview for very large files. Automate full catalogue regression checks.
3. Extend discovery beyond the cached candidate pool. Add editable preference weights, blocked genres, diversity controls, held-out evaluation and feedback management.
4. Extend the MangaUpdates and MangaDex feeds with additional verified providers. Expand collection management, activity analytics, saved searches, bulk chapter record operations and dashboard customization.
5. Add encrypted scheduled backups with retention controls and granular restore previews. Benchmark on the target host.

## Future deployment and Telegram

Measure memory, latency, MySQL storage and scheduled refresh behavior on the intended host with realistic libraries. Require HTTPS and reliable storage before inviting readers. A sleeping host suspends scheduled checks.

For future bot support, link a Telegram identity to a reader with a short-lived, single-use code created inside a signed-in session. Use a separate Spring adapter to call the same owner-scoped library and progress services. Support unlinking, deduplicate bot updates and keep bot credentials outside Git. No bot is active in this release.

## Optional phases 9 and 10

Evaluate permitted local embeddings, then an optional Spring AI and Ollama adapter for a configurable 4B-class model. Validate licensing and hardware before selecting a model. Limit inputs to approved fields. Reject invented IDs. Ship a conversational assistant only after a reliable offline fallback and explicit confirmation for edits.

## Release gate

Phase 11 includes a production security review, real-world catalogue verification, mobile accessibility, upgrade migration and disaster recovery exercises. This version is intended for private local evaluation.
