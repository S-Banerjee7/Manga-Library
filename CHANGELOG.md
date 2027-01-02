# Changelog

## Draft V34

Added source preferences by title and chapter and administrator defaults for readers using automatic routing. Exact chapter overrides require a choice before using a substitute. Reading history and feed selection remain independent.

## Unreleased · PR 21 reading integrity

Readers can now select a dated report when linked sources cannot locate a correction across several days. The website and Lily offer one undo for the entire correction. Readers can also reduce a reported count without moving their position. Inactivity checks account for reversed gains and active rereads. A verified report can be rechecked against available source evidence without changing history.

Added initial position intent, separate reader-reported and chapter-list credits, inclusive reading boundaries, correction and undo handling, elapsed-period comparisons and history visibility preferences. See [coverage](docs/INTELLIGENCE.md) for open work.

## Unreleased · V30

Add shared reading notifications, independent channel claims, a separate Mail configuration and notifications area, per-reader timing and limits, nine email templates, queue controls and an on-demand Lily challenge. Add chained Telegram shelf filtering and confirmed collection additions. See [reading delivery and verification](docs/READING_DELIVERY.md).

## Unreleased · V29

Shared reviewed models, separate website and Lily controls, scoped conversation history, whole-queue review, Lily reading sessions, C3 admin emblem, independent artwork and a stable six-scene welcome tour. See [remaining work](docs/INTELLIGENCE.md).

## Unreleased · Moriarty · schema V28 · 30 December 2026

- Separate the admin Everyone switch from My account for all readers. Add optional explanations for individual and bulk previews, taste, chat and chapter coverage. Preserve exclusions in suggested results.
- Add a title and alias picker, source suggestions, shared chapter lists and English Wikisource results in Lily. Separate digest entries on phones and simplify backup notifications.
- Add Case Files, source evidence, field-specific metadata corrections, dismissal, history, cleanup and guarded bulk undo. Preserve reviewed fields during automatic refreshes.
- Store edition-scoped MangaDex chapter identifiers. Withhold conflicting destinations. Add coverage and numbering clues and evidence groups for batch review.
- Add reader-specific Trending highlights, more varied eligible picks, comparison and catch-up questions, category-only picks ordering, temporary result reuse, provider diagnostics, cancellation, review reserves and reader reset credits.
- Restrict character replies to intentional requests. Refresh operating guides, configuration, privacy and [verification](TESTING.md).

## Earlier development milestone · Moriarty · schema V27

- Add local guidance, optional search ranking, For You explanations, Trending guidance and on-demand Taste Analysis. Readers can control assistance, personalisation and external ranking independently.
- Introduce the approved Professor identity and separate replayable guide. Keep Lily’s welcome tour and ordinary commands independent.
- Add admin controls, provider checks, daily reservations and catalogue issue inspection. No credentials are required for local use.
- Add confirmed collection additions and tracked match approval with revision-checked selective undo. Reject ambiguous supplemental chapter links.
- Extend migration preflight, snapshot inventory and [recovery checks](BACKUP_AND_RECOVERY.md#v28-moriarty). Read the [handoff and limitations](docs/MORIARTY.md) before rollout.

## Reader interface and Lily follow-up · 29 December 2026

- Remove the calendar strip that covered the profile menu on Reading History and Latest Updates. Shorten only compact catalogue totals. Serve larger desktop tour images.
- Separate catalogue searches from chapter links. Keep English edition matches conservative, preserve chapter labels and allow unambiguous whole-number padding.
- Simplify Lily’s commands, monthly recap and trending results. Add paged examples, a confirmation for chat unlinking and separate active, disabled and unused feed diagnostics.

## V26 · Reader experience · 29 December 2026

- V26 adds revisioned links and release mappings with offline previews and controlled activation. Backup scheduling records gaps prospectively.
- V25 separates reread sessions, stores local reporting dates for new changes, adds correction controls and exports personal JSON v5.
- V24 keeps nested replies on their original page, adds independent Telegram chapter delivery and supports bulk channel settings. Backup outcomes go to the admin inbox and eligible linked chats.
- Distinct completion feedback, publication flag, simpler page choices, inline profile, collection creation with a title and collection deselection.
- Six-scene first-login tour with Lantern Hall as the opening, permanent replay in Settings and progress saved per reader. Flyway 21 adds a nullable column. Existing accounts stay exempt.
- Shared status and category tracking, saved choices under Full Library, website chapter exclusions, paged Lily details, private direct replies and per-section inbox clearing. V22 and V23 carry the new fields.
- Original private names remain searchable after a rename. Shared forward progress calculations preserve raw chapter history. Hosted startup reports safe failure categories.
- Admin signup notices open Readers in newest-first order. General alerts link to the corresponding account, chat, moderation, deletion or recovery section.
- In-place Telegram status pages, dismissal controls, richer Kitsu records, broader title matching and personalized results only after positive signals.
- Validated account capacity, admin counts, Compose login budget, revised public notices, API and independent operating guides. See [upgrade requirements](docs/RELEASE.md).

## V20 · Reading controls

Added independent personal and publication labels, a status dial, ordered quick writes, Dropped confirmation and notification rules, status history and matching Telegram controls. Schema 20 added local bookmarks and status timing. See [the approved change](https://github.com/S-Banerjee7/Manga-Library/pull/17).

## V19 · Catalogue and reader controls

- Track editions independently of external search results. Review near matches in a dialog and search manually in place.
- Reverse sort order, jump to a page, mark a title completed and manage a collection directly from its tile.
- Compare calendar periods and request a weekly reading recap from Lily. Choose notification topics independently for each channel.
- Use a saved time zone and sign in by username or verified email. Review registration, connections, staff activity and self-deletions in Admin.

## V18 · 19 December 2026

- Open library entries or title previews directly from admin activity.
- Switch between Global and Local in Discover and Telegram. Staff can manage provider priority.
- Choose a personal accent colour in Settings.

## Reader experience · December 2026

- Added Gmail connection controls, multipart mail and clearer registration feedback.
- Added optional seven-day device sign-in, reader password checks and animated inbox dismissal.
- Added Trending, Lily’s /foryou and /trending commands, MangaDex details and admin discussion links.
- Added an optional monthly recovery schedule and Google site ownership file.

## 18 December 2026

### Project Glypharyn

- Replaced the legacy M PNG with a 120 px rendering of the G, linked the touch icon and made the logo visible on the mobile Home tab.

- New identity, G favicon, local greeting, global loading feedback and For You mobile shortcut. Main artwork stays unchanged.
- Two inbox views, reply threads, swipe dismissal, source-labelled reading history, better search, discovery filtering, community ratings and alternate-title import review.
- Administrator recovery console, encrypted Dropbox snapshots, five verified recovery points and offline restore instructions.
- Closed-by-default admission, email verification and recovery, permanent usernames, protected deletion, scoped moderator reports, runtime monitoring and provider switches.
- Flyway V13–V16 preserve existing account and reading data. Follow the [upgrade procedure](BACKUP_AND_RECOVERY.md) before migration.

### Project Lily

- Added optional email updates for account activity and new chapters. Each verified Gmail mailbox belongs to one account. Replacing it turns optional mail off until the reader opts in again.
- Added paged library access, clearer usage examples, alert settings, notification preferences and confirmed additions from forwarded notes.
- Added administrator recovery commands and a separate confirmation for personal JSON, CSV or TXT chat delivery.

### Project Moriarty

- Documented the future interface and privacy requirements. No AI model or external service runs.
