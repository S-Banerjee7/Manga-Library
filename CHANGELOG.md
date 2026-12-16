# Changelog

## 0.6.0 · 16 December 2026

- Added an admin panel, recent reader activity, session revocation, account controls, comment badges and moderation history.
- Added reversible catalogue bans across Discover and improved small-screen controls.
- Fixed ordering of lettered chapter parts and ranges. Flyway V8 adds moderation records and marks cached release lists for reindexing.
- Added optional idle pauses for metered hosting.

## 0.5.0 · 16 December 2026

- Added a searchable match queue, Later, manual format selection, direct MangaBaka URLs, unlink and revision-checked undo.
- Fixed parsing of numeric text totals and repeated release lists. Kept original ranges, marked stale sources and separated reported counts from releases.
- Added reading trends, activity and catalogue breakdowns, signed-in discussions, replies, spoilers and mobile control improvements.
- Added Flyway V7 and a compact web image option for testing with separate MySQL.

## 0.4.0 · 16 December 2026

- Added four rotating format feeds, search, shuffle, previews, bookmark and favorite controls, mobile tabs and reduced-motion support.
- Linked Discover cards to existing chapters and personal metadata. Added private saved marks to JSON v4, retaining support for v1 through v3.
- Added a cloud setup guide and optional HTTPS Compose configuration.

## 0.3.0 · 16 December 2026

- Added invited readers, profile photos, custom covers and editable metadata.
- Introduced release sources, manual and paginated chapter lists, publication tracking and a single primary genre. Additional genres migrate to tags.
- Added mobile and desktop search, filters, view controls and cover previews. Updated the product name to MangaVault.
- Added v3 portable exports and metadata-only merge. Older personal backups remain readable.

## 0.2.0 · 15 December 2026

- Added Genres & Tags, individual and bulk edits, provider reset, usage counts, filters and recommendation scoring from personal selections.
- Added version 2 JSON backups with source metadata, personal labels and support for version 1 restores.
- Improved local alias matching, cover references and ambiguous special chapter handling.
- Added an embedded client option for Linux and browser and API regression tests.

## 0.1.0 · 15 December 2026

- Started the Java 25, Spring Boot 4, MySQL 8.4 and React TypeScript monorepo.
- Added administrator sessions, portable exports, Flyway migrations and local deployment files.
- Added durable text, CSV and JSON imports, duplicate policies, reversible progress and manual conflict review.
- Integrated MangaBaka lookup, local catalogue matching, cover streaming and Java recommendations.
- Added responsive library views, chapters, history, collections, ratings, filters and analytics.
- Fixed a MySQL reserved name, unsupported cover URL format, narrow mobile filters, overly broad search results, rapid save conflicts and rollback of repeated updates to one title.
- Added Maven, Vitest, Playwright, native API and 10,000-entry benchmark checks.
