# REST API

## Reading destinations

GET `/api/library/{id}/releases` includes an optional destinations panel. PUT `/api/library/{id}/destinations` for the current reader. Administrators use GET and PUT `/api/admin/sources/{id}/destinations` with a catalogue ID instead. Send edition, language, revision (decimal string), stamp, key and label from the current panel. Use an empty label for a title and empty key to clear just that choice. Shared writes also require confirm set to yes. All writes need session and CSRF. Reload after a stale selection.

Options list currently usable exact labels. A decision with ask permits an explicit single-use link. A null url must never be filled by a supplemental match or a notification. Choice tokens are independent of progress revisions. No supplied URL is accepted as a destination.

## Draft reading ledger

Existing session and CSRF rules apply. Omit `readNow` or set it to false for a position. True means the new title was read through the supplied position today. Import jobs use `creditToday`, default false for new titles. Restore does not opt in.

POST `/api/progress` accepts the same revision-bound array as quick updates. `boundary` assigns an optional first label before reading. `report` takes an end label and positive integer amount, such as `[{"id":42,"revision":7,"action":"report","label":"158","amount":58}]`. Use `correct` for a position change with no gain and `undo` for reversal. Reported counts cannot exceed the new interval. Known ordered records take precedence. Saved history includes the reporting zone, day, origin, session and activity basis. The verified and reported subtotals of GET `/api/reading` overlap ordinary and reread buckets and must never be added to the total again.

GET `/api/history/preferences` returns preference and defaultVisible. PUT the same path with `{"preference":"inherit"}`, show or hide for the current reader. Administrators may PUT show or hide to `/api/admin/history/default`. Reader choice wins for display only. The initial default hides reversals. Raw history and personal exports retain them.

## V30 reading delivery

GET and POST /api/account/reading-delivery access only the current reader. The administrator-only /api/admin/reading-delivery supports GET for policies and POST for confirmed revision-checked changes. Below that path use GET /log and /editions and POST /sample, /announce and /queue. Sample sends require both send and confirmed. All mutations require the existing session and CSRF token. See [request models](docs/openapi.json). See [reading delivery and verification](docs/READING_DELIVERY.md).

## Registry and artwork · V29

See [OpenAPI](docs/openapi.json). Admin GET /api/admin/moriarty/registry returns revisioned options, routes, credential presence, seven days of UTC metrics grouped by days_ago and chapter counts. PUT a complete route with revision -1 to register disabled or its current revision to edit. PUT /options under the registry for channel policy. POST /discover?provider=groq or another supported adapter for available candidates. POST /test with a saved enabled route for a synthetic probe. Mutations require a current CSRF token. Reload after a stale edit.

GET /api/background/{surface}/{variant} selects login or dashboard and desktop or mobile. Only the two login assets allow anonymous requests. Admin GET under /api/admin/background returns the previous version. PUT there with base64 content, x and y from 0 to 100 and shade from 0 to 90. Null content restores the bundled default. The authenticated session also returns a random conversation namespace.

## Current contract

The [OpenAPI file](docs/openapi.json) is generated from a disposable authenticated Spring context and augmented with the authentication filters. Run the Maven verification suite with Docker, then run python3 scripts/api_contract.py and review the diff. Use the examples below for dynamic map responses.

| Method and path | Access and result |
| --- | --- |
| GET /api/reading | Reader lifetime activity and pass counts. |
| GET /api/reading/{id} | Latest 100 passes for an owned entry, open pass first. |
| POST /api/reading/{id} | Send revision, action, requestId and the applicable session UID, label, target, full and confirm fields. Use a new UUID per action. Refresh on conflict. |
| GET /api/admin/sources | Admin revision history, 25 per page. Pass the last version ID as before for older rows. |
| POST /api/admin/sources | Admin suggest, preview, draft, test, activate, disable or archive. Suggest accepts a title or alias in data and an optional series address in config.endpoint. It reports local editions, duplicate bindings and supported capabilities. Preview is offline. Test uses the saved version and operator restrictions. |
| GET /api/admin/capacity | Admin only. Returns limit, used and nonnegative remaining. Counts every account. |
| GET /api/me | Includes welcome_step. Null indicates no automatic tour, 0–5 a pending step and 6 dismissal or completion. |
| PUT /api/me/welcome | Signed-in reader with CSRF. Send {"step":2}. Only pending state changes. A completed reader cannot be re-enrolled this way. |
| POST /api/collections | Send {"action":"create","name":"Weekend","ids":[42]} to create and attach owned titles atomically. Missing or empty ids creates an empty collection. |
| POST /api/recommendations/more | A reader without usable positive preferences receives an empty items array, more false and needsPreferences true. |

## V19 additions

Admin-only Gmail diagnostics use GET `/api/admin/gmail/health` for sender configuration, linked status, account-mail error count and the last manual checks since startup. POST `/api/admin/gmail/check` refreshes the OAuth grant. POST `/api/admin/gmail/test` sends a fixed message to the signed-in administrator's verified mailbox. Both POSTs require CSRF, allow one attempt each per two minutes per instance and return a result with `ok`, `message` and `at`. A positive send result means provider acceptance. Confirm arrival in the mailbox.

Use the authenticated session and CSRF token for mutations. No reader operation accepts another account ID for preferences.

| Route | Use |
| --- | --- |
| GET /api/editions/{uid} | Resolve a catalogue UUID or merged alias with recorded provider keys. |
| GET or POST /api/admin/catalogue-options | Admin only. Send both boolean fields combine and kitsu. Enabling Kitsu requires a successful search. |
| GET or POST /api/account/time-zone | GET lists available zones. POST accepts zone and detect. Detection fills an unset reader preference. A manual change uses detect false. The server returns the effective zone. |
| GET /api/calendar | Three calendar totals and earlier periods. Use releases=true for recorded publication increases. |
| GET or POST /api/account/topics | Send channel mail or chat, enabled and one bit. Ongoing 1, hiatus 2, cancelled 4, completed 8, upcoming 16, annual recap 32, comment reply 64. |
| GET /api/admin/departures | Admin only. Up to 100 self-deletions, optionally placing a focus ID first. |
| GET /api/admin/log | Recent administrator and moderator activity. |

The login form field username accepts a username or a verified linked Gmail address. GET /api/me includes reader_zone. POST /api/match-assist/preview can return an individual choice token per candidate. Send approved tokens to /api/match-assist/apply. A missing choice means the entry needs a separate check.

## Reader controls and discovery

Authenticated POST /api/account/email/unlink requires the current password and linked email. Admin GET /api/admin/gmail lists connections. POST /api/admin/gmail/{id}/unlink accepts the acting administrator password and current reader email. Both clear pending codes and optional delivery. Admin POST /api/admin/database/monthly?enabled=true or false sets the schedule. Use CSRF tokens for changes.

POST /api/login accepts remember=yes on a trusted browser. GET /api/session can resume the matching login for seven days. GET /api/discover/trending takes format, mode (global by default or local) and a one-based page, returning the Discover feed shape.

- GET and POST /api/discover/chart-sources require ADMIN or MODERATOR. POST accepts ordered arrays sources and previous of unique codes mu, mb and kitsu. Empty disables online charts.
- GET and POST /api/account/appearance read or update the signed-in account's accent (violet, ocean, mint, rose, amber, sky).
- GET /api/admin/title resolves a series or an unambiguous title. The normal card request returns the acting account’s entry, if present.

## Glypharyn and Lily additions

Paths below are relative to `/api`. Mutations require the session CSRF header except the private Telegram webhook, which uses its own secret. A reader cannot change username or role through profile updates.

| Endpoint | Scope and behavior |
| --- | --- |
| GET `/access/options` | Registration mode, mail configuration and full flag |
| POST `/access/request` | Email and purpose `register` or `reset`. Responses omit account existence |
| POST `/access/complete` | Purpose, code and password. Supply username and displayName for signup. Only invite honors skipBinding |
| POST `/account/email` | Send email and current account password, then include the emailed code to verify. The optional invitation flag skipBinding is irrelevant here |
| POST /account/delivery | Verified Gmail required. Choose general (boolean) and chapters (off, favorites, library or tracked) |
| POST `/account/delete` | Username and current password, protected administrator excluded |
| POST `/admin/username/{id}` | Rename a non-administrator account and expire sessions |
| POST `/admin/access` | Administrator chooses purpose `closed`, `invite` or `public`. Add email to send an invitation in invite mode |
| POST `/admin/grant/{id}` | Administrator sets role READER or MODERATOR, permissions mask (1 review, 2 remove, 4 mute) and tier FREE or PREMIUM |
| GET `/admin/operations` and `/admin/providers` | Restricted runtime counters, recent staff actions, jobs and provider attempts |
| POST `/flags/{id}` | Report a Reader comment once |
| GET `/staff` and POST `/staff/{id}/{action}` | Restricted queue and per-action permission checks for resolve, remove or mute |
| GET and POST `/notices` | Read general items and preferences. Actions include general, updates, swipe, delivery, open, read, seen, dismiss, release and the scoped clear actions below |
| Lily `/export` | Personal file only, bound to the current private chat, two-minute confirmation |

See [the OpenAPI snapshot](docs/openapi.json). Native development exposes /v3/api-docs and /swagger-ui/index.html on the backend for signed-in administrators. Only /api is proxied by the web container. The snapshot includes controller routes and the two session filters. Spring Security handles login and logout through filters.

## Administrator disaster recovery

All five endpoints require a current administrator session. Use the session CSRF token for POST. These endpoints operate independently of personal JSON export and restore. There is no database import endpoint. See [recovery instructions](BACKUP_AND_RECOVERY.md).

| Path under /api/admin/database | Verb | Result |
| --- | --- | --- |
| /health | GET | Connection and query time, checked timestamp, schema, MySQL and Flyway versions, exact readers and entries, per-table estimated records and bytes, optional quota |
| /progress | GET | Running flag, stage, configuration presence and retention limit. Poll only during a manual job |
| /history | GET | Encrypted ledger contents after server-side verification, newest first, or a warning. Missing points means history is unavailable. Times are epoch milliseconds |
| /backup | POST | Request a manual job without a body. Returns current progress, 409 for process contention or 503 when disabled. Check history for completion |
| /download/{id} | GET | UUID of a verified archive. Streams an encrypted attachment after validation. Missing points return 404, verification failure returns 502 |

History rows from progress edits can now include origin (Website or Telegram). The source field continues to record manual, import or undo semantics. Legacy records can lack origin.

## Session sequence

1. GET /api/session. Keep the session cookie and the returned csrf string.
2. POST /api/login with form fields username and password and the X-CSRF-TOKEN header. Success returns 204 and supersedes the previous login on that account. A configured login limit returns 429 when exhausted. Invalid credentials return 401.
3. Fetch /api/session again to get the new token. Include it in X-CSRF-TOKEN for all subsequent writes. Use the same site and session cookie.
4. POST /api/logout with the token. Refresh session state before the next login.

Chapter tracking accepts a mask of Favorites 1, Bookmarks 2, Custom 4, Reading 16, Rereading 32, Plan to Read 64, On Hold 128, Completed 256 and Unclassified 512. Use Full library 8 alone, or 0 for none. The toggle action takes one bit. Use the returned alert_revision as expectedRevision to reject stale actions. Full library keeps saved_alerts until switched off. Custom membership and website exclusions are independent. Only chapter alerts use ordinary exclusions. Older email scopes remain separate until explicitly changed.

For example, POST /api/telegram/manage with {"action":"toggle","alerts":16,"expectedRevision":3} toggles Reading. For a title use {"action":"exclude","entry":42} or include. Fetch settings again after saving. An invalid bit, another reader’s title or stale selection requires a refresh. A reply notice uses reply_id and reply_series or a personal target. Use focus on the authorized comment route to locate an older thread.

All paths below use the /api prefix. Send JSON unless a route specifies otherwise. Responses for writes are often empty. The browser refreshes affected queries after saving.

| Path | Method | Data |
| --- | --- | --- |
| /telegram | GET | Registration state, bot username, linked flag, masked links, alerts, monthly, blocked, tracking and recent action types |
| /telegram/link | POST | Issue a private five-minute pairing URL and code, replacing any unclaimed code |
| /telegram/link | DELETE | Revoke all chats and pairing codes for the current account |
| /telegram/manage | POST | Send action and applicable fields. Use slot 1 or 2 for rename (with name), pause, resume or unlink. Use cancel for a pending link, revoke for all, track or untrack with entry, or preferences with alerts and monthly |
| /admin/telegram/{id} | GET | Administrator only. Review a reader’s Telegram settings and activity |
| /admin/telegram/{id}/manage | POST | Administrator only. Same actions for a reader, plus block (revokes all) and allow |
| /inbox | GET | Up to 60 library release notices, favorites first |
| /notices | POST | Query action clear-general, clear-updates or clear-favorites. Supply item from through_id of the corresponding GET result. A positive ID is required. Only the signed-in reader’s qualifying rows up to that server boundary are dismissed. Retrying with the same boundary preserves later arrivals. |
| /inbox/read | POST | Query through (inclusive notice ID) and optional favorites boolean to mark notices seen |
| /telegram/webhook | POST | Telegram Update JSON with X-Telegram-Bot-Api-Secret-Token. This route uses webhook authentication instead of browser CSRF. Returns an editMessageText or sendMessage response, or an empty acknowledgement after handling the edit directly |
| /profile | GET | Username and role |
| /library | GET | Use manageable=true for Chapter Manager to omit Completed and Dropped before pagination. q, name (titles and aliases only), coverage (exact insights category), unread, started, status, favorite, rating, format, shelves, genres, tags, sync_state, sort, minPublished, maxPublished, recent, page and size. Published chapters sorts descending by the larger of the numeric release and catalogue total while tracking is on. The latest field retains the feed label. catalogue_ahead indicates that the badge displays total. Bounds are inclusive and optional. Page starts at zero and size is capped at 100. Returns rows and total. |
| /library | POST | title, chapter and optional manga ID already in catalogue. Returns ID. |
| /library/{id}/quick | PUT | Send revision and exactly one of status, favorite or bookmark. Include confirmed=true in the JSON body when entering Dropped. Returns the updated entry. |
| /library/{id} | GET, PUT, DELETE | Entering Dropped through the full editor requires the confirmed=true query parameter. For PUT send title, revision, rating, status, favorite, notes, shelves and manga. DELETE requires revision query parameter. |
| /match-assist/queue | GET | Signed-in reader’s unlinked review entries, ordered by title and ID |
| /match-assist/preview | POST | Send id and revision. Returns ranked suggestions with provider and evidence, plus a reason for manual review or an opaque approval token. No library writes. |
| /match-assist/apply | POST | Send tokens (1–12 unique approvals). Returns receipt. A stale or conflicting selection rolls back the entire batch. |
| /match-assist/undo | POST | Send receipt to undo the unchanged batch atomically. Both types of credential are owner-bound and held in a bounded process cache for at most 30 minutes. |
| /library/{id}/match | PUT | revision and action (confirm, skip, link, unlink or undo). Supply manga for link or optional format for unlink. Undo requires the matching unchanged revision. |
| /comments/{series} | GET, POST | GET uses page from zero, with 20 roots plus replies. POST body, spoiler boolean and optional parent thread ID. Use series 0 with entry query parameter for an owned unlinked title. |
| /comments/{series}/{id} | PUT, DELETE | Author can edit body and spoiler flag or remove text. Admin may remove other posts. Replies remain. |
| /insights | GET | Reader-specific metrics, days of 7, 30, 90 or 365 using the saved account time zone. Manual activity excludes undone events and imports. |
| /progress | POST | Array of id, revision, action and optional amount or label. Actions are set, reset, add and undo. |
| /ratings | PUT | titles array of id and revision pairs plus a common rating. Null clears a rating. |
| /library/{id}/chapters | GET, PUT, DELETE | PUT takes label, read and order. Supply key in query for edits and deletes. |
| /history/{id}/evidence | GET | Compare one owned verified history event with the linked sequence. Returns match, changed, edition, loading or unavailable, with counts and a label example. May use cached evidence. No write or reclassification. |
| /history | GET | Optional id filter. Returns the most recent 200 changes. Events with source=status use display labels and never change the chapter. |
| /imports/preview | POST | text and format, one of txt, csv and json |
| /imports | POST, GET | POST rows from preview with policy keep, replace, higher, skip or ask. GET recent job counts and states. |
| /imports/{id} | GET | Personal job log and originals |
| /imports/{id}/{action} | POST | pause, resume, cancel, retry or rollback |
| /catalogue/dump | GET, POST | Local file availability and progress, or start a scan |
| /discover/feed | GET | Required format (manga, manhwa, manhua, novel), optional q, shuffle, page (starts at 1) and cached (boolean). Returns cards, sources and more. Online pages combine the two provider pages. A full provider page suggests there may be more results. Cached browsing uses 24 cards with one lookahead row. |
| /discover/cards | GET | Comma-separated ids, up to 100. Each card includes a public comic, the current reader’s linked entry if available, bookmark and favorite state. |
| /discover/saved | GET | kind=bookmark or favorite. Use kind=favorite&includeLibrary=true for one shelf including library hearts. A manual favorite has a private entry and a null comic. Without includeLibrary, the original Discover-only query remains available. |
| /discover/{id}/mark | PUT | kind, boolean value and current entry revision for a linked favorite. |
| /discover/{id}/add | POST | Add explicitly or return an existing entry ID. Negative catalogue keys represent MangaUpdates records pending reconciliation. |
| /explore | GET | Optional q. Returns online flag and hits with title match hints. |
| /library/{id}/sync | POST | Queue a metadata check |
| /covers/{id} | GET | JPEG for a known provider ID, subject to availability |
| /labels | GET | Genres and tags with distinct title counts, ordered by usage |
| /labels | PUT | Rename across the owner’s matching entries. Send kind, from, to and the last observed count. A null to removes the label. |
| /library/{id}/labels | PUT | Set one list using kind, revision and values. Set reset to true to inherit metadata. |
| /recommendations | GET | Ranked catalogue candidates with score and reason |
| /recommendations/more | POST | Send format (empty for all), zero-based page and seen (up to 6,000 displayed catalogue IDs). Returns items (up to 30) and more. The next public page can have zero eligible items. Reset page and seen on refresh or format change. |
| /feedback/{id} | POST | reaction query parameter like, dislike or hide |
| /analytics, /updates | GET | Personal aggregates and observed provider total increases |
| /export/{format} | GET | JSON personal backup, CSV with match state and source links, or alphabetical TXT with personal names and current chapter labels |
| /restore | POST | Legacy synchronous restore for administrators. Personal JSON v1–5 into an empty library. |
| /admin/restoration | POST | Start a personal JSON job with mode=restore, merge or replace. Replacement requires confirm=REPLACE. One running job per server. |
| /admin/restoration | GET | Current administrator’s last job on this process. Returns id, stage, percent, added and message. |
| /admin/readers/{id} | DELETE | Administrator only. Supply the exact username in a JSON username field. Only standard reader accounts can be removed. |
| /collections | GET, POST | Read personal collection counts. Write action, name and next for rename or ids for add/remove. Actions include create, rename, add, remove and delete. |
| /sources/listing | POST | Parse copied public chapter rows from the text field. Returns manual labels and available details. |
| /enrich | POST | Administrator only. Apply a trusted v3, v4 or v5 catalogue to matching entries. Returns the count. |
| /me | GET, PUT | Own profile. Save displayName and JPEG avatar. A password change requires current and password. |
| /admin/readers/{id} | GET | Admin only. Up to 30 recent updates, chapter changes and visible comments per category. |
| /admin/readers/{id} | PUT | Admin only, standard targets. Send action `profile` with unchanged username, displayName and badges (up to three, 24 characters each), `reset password` with password, or `remove photo`, `sign out`, `ban`, `unban`, `mute` or `unmute`. |
| /admin/readers/{id}/comments/{comment} | DELETE | Admin only. Remove the selected reader's comment. |
| /admin/bans | GET | Admin only. List hidden catalogue titles. |
| /admin/bans/{id} | PUT, DELETE | Admin only. Hide from Discover or restore by catalogue ID. |
| /admin/log | GET | Admin only. Latest 80 moderation actions. |
| /admin/readers | GET, POST | Administrator only. List accounts or create a reader with username and password. VAULT_MAX_ACCOUNTS counts all accounts and defaults to five when absent. Invalid values prevent startup. |
| /titles | POST | Only title required. Optional chapter, manga, genre, tags, summary, publication, url, disabled, manual, externalCover, art and readerPattern. This optional HTTPS pattern has exactly one {chapter} in its path or query. The details endpoint accepts the same field. Send an empty string to clear it. Entry and JSON exports use reader_pattern. |
| /sources/lookup | POST | Read provider details from a supported HTTPS series URL in url. |
| /library/{id}/details | PUT | Save source and metadata fields with the current revision. Omit art to keep it. Send an empty string to reset it. |
| /library/{id}/confirm | POST | Accept a suggested catalogue match with revision. |
| /library/{id}/readers | POST | Optional page starting at 1. Returns series, items and more for supplemental English MangaDex links. Requires an eligible comic and enabled metadata. No selection returns an empty list. The client joins exact labels and leaves progress unchanged. |
| /library/{id}/releases | GET, POST | Return the current feed or queue a check. Each item can include readerUrl for the exact chapter. Missing or null means no direct link. Opening a link does not write progress. POST with more=true to fetch another page. |
| /library/{id}/art | GET | Uploaded cover for an owned title. |
| /library/{id}/source-cover | GET | Proxy an approved provider cover for an owned title. |

## Example bodies

Set personal tags on a title using its current revision

```json
{"kind":"tags","revision":2,"values":["Time Travel","Found Family"]}
```

Use `genres` or `tags` as kind. An empty values array clears that list. Each list accepts up to 180 labels of 1–150 characters each without commas, with a combined limit of 15,000 characters. Names are deduplicated without regard to case. A bulk change locks the matching rows and checks the affected count before writing. Reload after a conflict.

Preview a list

```json
{"text":"Solo leveling 121\n86 12","format":"txt"}
```

Advance an entry at revision zero

```json
[{"id":1,"revision":0,"action":"add","amount":1}]
```

Set a non-numeric position without inferring chapter records

```json
[{"id":1,"revision":1,"action":"set","label":"Side Story 2"}]
```

Use current IDs and revisions from your installation. Status 400 means invalid input, 401 a missing session, 403 a rejected request, 404 a missing record and 409 a duplicate or concurrency conflict. On conflict re-read before editing. Never blindly replay a progress increment.

## Moriarty · V29 candidate

All routes use the signed-in session. Supply the session CSRF header for mutations including analytical POSTs. See the [wire schemas](docs/openapi.json), [reader guide](GUIDE.md#using-moriarty) and [policy](docs/MORIARTY.md). No endpoint accepts model-generated URLs or executable commands. A suggested theme must match the supported vocabulary. Case inspection includes related editions and conflicting chapter labels for review.

| Method and path | Contract |
| --- | --- |
| GET / PUT `/api/moriarty` | Effective feature gates and reader choices. Write the complete enabled, personal and external booleans. |
| POST `/api/moriarty/ask` | Use text (1–240 characters) for questions. For explicit external analysis use external true with focus chat, or supply focus taste, chapters, catalogue or source with a subject ID. Chapters uses an owned entry. Catalogue and source require an administrator. Results can include notes, route, hits or owned entries. |
| GET `/api/moriarty/taste/{manga}` | Unbanned catalogue ID outside the owner’s linked library. Missing or null score means insufficient evidence. |
| POST `/api/moriarty/review` | Two to twelve flag sets for ordering, or one to twelve with corresponding unique entries from fresh previews for individual or batch analysis. Returns order, assisted and optional explanations. Match preview tokens remain authoritative. |
| POST `/api/moriarty/matches` | Selected match-assist tokens. Returns a durable batch UUID in receipt. |
| POST `/api/moriarty/collection` | Existing shelf and 1–12 entries with id and revision. Returns a receipt. |
| GET `/api/moriarty/history` | Latest 120 owner action rows. Eligibility is checked again on undo. |
| POST `/api/moriarty/undo` | Batch UUID plus actions array of action IDs. Empty selects all outstanding rows in that batch. Conflicts abort the transaction. |
| GET / PUT `/api/admin/moriarty` | Admin status, model readiness, attempts and controls. Send the complete controls object including current revision and reviewReserve (0 through dailyCap). |
| PUT `/api/admin/moriarty/limit` | Reader ID and cap from 0 to 1,000,000. Null restores the default. No administrator-specific cap. |
| POST `/api/moriarty/highlights` | Array of 1–60 catalogue IDs. Returns genre counts and up to four personal fits of at least 60%. No ranking mutation. |
| POST `/api/admin/moriarty/cancel` | Cancel active model work and discard cached orderings. No refund. |
| POST `/api/admin/moriarty/reset/{reader}` | Credit attempts already made by a non-admin against that reader’s UTC day limit. Aggregate counters remain. |
| GET `/api/admin/moriarty/cases` | Zero-based page, up to 24 issues, dismissal tokens and possible spacing proposals. |
| POST `/api/admin/moriarty/cases/{edition}/inspect` | Edition UUID. Returns source state and available choices. Explicit refresh=true compares an authorized metadata provider. |
| POST `/api/admin/moriarty/cases` | Submit tokens array with 1–24 server offers. Rechecks actor, field, current evidence and edition. |
| GET or DELETE `/api/admin/moriarty/cases/history` | 48 latest shared actions, optional exclusive before ID. DELETE removes up to 500 reversals older than 30 days. |
| POST `/api/admin/moriarty/cases/undo` | Submit ids array of 1–24 actions. A later live correction or differing value prevents reversal. |

Release listings may include saved English evidence. The readers response includes a conflicts array. Preserve the series identity when combining pages. Missing or conflicting evidence must never supply a speculative URL.

Expect 400 for disabled or invalid requests, 401 after session expiry, 403 for CSRF or role failure, 404 for inaccessible records and 409 for stale writes. An unavailable model can still return a successful local result.

### Reading corrections in draft PR 21

Use the current entry revision and a single step for a correction. POST to `/api/progress` with action `correct` and the destination label. Omit `amount`. Only a 409 response with code `remaining_credit` calls for a remaining count. Retry the same revision and label with the retained integer in `amount`. Zero removes the entire affected report. The server rechecks the evidence and rejects overrides of known results. Other conflicts require a refresh. Use action `undo` at the updated revision to reverse the latest change.

For a separate pass, POST to `/api/reading/{id}` with its session UID, a request UUID and current revision. Use `correct` first and `retain` with the count in the string field `target` only after the same ambiguity response. Use `report` with the actual new count in `target` for a positive reader report. This leaves the pass endpoint unchanged. The ordinary `report` action uses `amount`. The history summary shows the basis and effective activity. Restore data also contains internal interval evidence.

A `remaining_credit` conflict returns `reports` in reverse event order. Each item has an opaque `id`, original `day` (empty if unavailable), endpoint `end` and active integer `maximum`. When several reports qualify, include the selected `reportId` with the retry in the same progress step or reread command. Preserve the original entry revision. The count is local to that report and may be zero. A single candidate still accepts a count alone. Never infer a selection from a list index in an API client. The server validates ownership, pass, current evidence and amount again. One undo restores the entire change.

The report list distinguishes `original` from the current `maximum`. The response also includes fixed adjustments (`fixed`), pass credit (`total`), `lifetime` and affected date totals (`daily`). Subtract each affected amount from its own date. Never assume a missing day or allocate amounts to today's date.

For a count-only correction use `reduce` with the same revision and no label. Leave out the amount and report ID to request eligible reports through the same 409 response. Submit the chosen `reportId` and a strictly lower nonnegative integer in ordinary `amount` or reread `target`. This changes one unverified report in this pass. It does not change a chapter, a verified event or any other report. Undo uses the normal revision-bound operation. History can include `original_gain`, `count_before` and `count_after` while raw receipts remain in the archive.
