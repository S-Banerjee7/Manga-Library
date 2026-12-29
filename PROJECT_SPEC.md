# Glypharyn scope

A private tracker with an administrator and invited readers for manga, manhwa and manhua. One Spring Boot REST application owns the business rules, authentication, provider integration and MySQL persistence. The React client supports desktop and mobile browsers.

## Core requirements

- Preserve personal titles and chapter labels, including decimals, through preview, confirmation, editing, rollback and backup. Require review for uncertain splits.
- Retrieve permitted series metadata through Spring Boot. Keep provider records separate from personal progress and label selections. Support manual matching and offline work.
- Browse, filter, add, rename, remove and reset genres and tags. Use the current selections in recommendations. Show shared interests when recommending titles.
- Support reading status, collections, notes, favorites, half-star ratings, chapter management, personal history, updates, exports and recovery.
- Keep the application usable without external AI. Keep [Moriarty](docs/MORIARTY.md) optional, free-only and server-controlled. Self-hosted inference is a later option.
- Use Java 25, Spring Boot 4, MySQL 8.4, React, TypeScript, Vite, Tailwind CSS and Docker Compose. Support a native build with the same API and database.
- Verify behavior with automated backend, browser and recovery tests. Keep credentials, personal inputs, catalogue dumps and backups private.

[Development status](DEVELOPMENT_STATUS.md) records available features and limitations. [Roadmap](ROADMAP.md) covers future work.
