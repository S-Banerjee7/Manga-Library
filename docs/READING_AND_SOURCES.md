# Reading progress and edition sources

## V34 destination precedence

Reading destinations are separate from release tracking and sequence evidence. Disabled tracking, local lists, manual addresses, reader patterns and existing feed overrides keep their original behavior. For an eligible edition, resolve personal chapter, personal title, shared chapter, shared title, then existing automatic behavior. A personal title therefore wins over a shared exception. Choices have separate edition and language scopes. Saving a choice never resets the feed cursor, approvals, chapter records or analytics.

Only tested active registry feeds with unique direct links participate. A source problem disqualifies its links for opening. A known stable chapter identity or identical direct destination may establish a fallback. Matching labels alone cannot. Title fallback is temporary. A chapter fallback is an explicit one-time action and unattended channels omit it. No reliable substitute means unavailable. Clear one choice with Auto. Shared changes require administrator confirmation, are logged and can be reversed by reselecting the previous option. No historical evidence is reclassified.

In the V28 candidate a repeated supplemental chapter label with different destinations cannot establish a direct link. Keep the primary link when one already exists. Check the edition and use the source index when uncertain. [Moriarty review](MORIARTY.md#approval-and-recovery) can order checks and record approved links. It cannot infer a URL, approve a source or change reading progress.

## Reader controls

The chapter on a title is your ordinary position. Use the regular chapter field to log reading. For a typo, choose **Reading progress → Fix a mistake**. A correction moves the cursor without earning activity. To reverse the most recent eligible update and its activity, use Undo before correcting anything. Undo also reverses a recent correction. An intervening import can make an older undo unsafe. Check history in that case. Do not resubmit an old command with a newer revision.

**Start a separate reread** keeps ordinary progress and release eligibility unchanged. The Rereading status still works on its own. Enter a starting label and a target. Use 0 before chapter one. If the edition begins with a prologue, use the actual label. Choose a full pass only when you can confirm the beginning and known endpoint. A passage from 50 through 200 stays partial.

- Pause keeps the same session. Dropped pauses a session and blocks both positions. Returning to Reading leaves the session paused.
- Reaching the exact target through a reading update enables confirmation of a full pass. A correction to that label cannot confirm a pass. New releases never extend it automatically. A pass through chapter 200 remains valid even after chapter 210 arrives.
- Use Extend for a later comparable target. If a rematch changes the edition, verify the original match or close as partial and start again. No automatic renumbering occurs.
- On Telegram, open a library title and choose **Reread · Fix a mistake**. Lily gives commands for the current revision. For example, a displayed command like `/reread #42@7 start 50 / 200` records a passage. Use the updated command after every change.

## How the totals work

History is the ledger. Sum active credit on ordinary and reread updates once. A legacy event without a credit interval retains its recorded movement. Imports, starting points, corrections, pauses, status changes, extensions, closing and undo rows add zero. Current and highest numeric positions are separate from activity. A reader-confirmed pass does not independently verify every chapter or indicate that publication ended.

| Input | Recorded movement |
| --- | --- |
| 0 → 50 → 20 → 21 → 50 → 51 | 51 active, 50 after undo. Gross forward movement remains 81 |
| Unknown → 50 → 52 | 2 |
| 12.5a → 12.5b | 0, with both labels retained |
| Imported 200, then reread 0 → 75 | 75 recorded, all within the reread subset |
| Prologue → 1 | 0 because the prior numeric position is unknown |

Numeric ranges use the final number where recognized. Labels without a reliable numeric base contribute no inferred movement. A saved starting position establishes no historical reading. Deleting a title removes its linked sessions and history, which also changes the retained library total. Export before removing titles.

New events store their UTC time, effective zone and local day. Weeks begin Monday. A progress change and a positive gain are different measures. For new events only days with active credit count. Reversing an interval removes its credit from the original days. Streaks use consecutive calendar days. Undo excludes the original event on its original day. Legacy timestamps have no verified original zone and still use the current zone. Their movement is labelled earlier activity. Historical dates are never invented.

## Source Manager

Built-in catalogue, search, chart and reader adapters retain their existing controls. The registry adds edition-specific series links and release feeds. It does not grant rights to fetch content or override a reader’s explicit source. It does not run scripts, crawl linked pages or import an entire catalogue.

1. Open **Admin → Sources**. Enter a title or alias and paste a public series or feed address. Select **Check link and find titles**. Choose the edition by title, format and author. Check suggested identifiers under Advanced and inspect any duplicate warnings. If a title is missing, load it in Discover first. An unrecognized site can still be a browser link. A supported series adapter needs permission and an enabled source before live testing.
2. For a browser-only link, try `https://example.org/books/{id}`. Preview two labels offline. Save the draft, open that version, check the edition, validate and activate. No server request to the example host occurs.
3. For JSON, try an endpoint with a series ID in the path, such as `https://example.org/books/{id}/releases?page={page}`. Configure rows as `releases`, label as `chapter`, optional title as `title` and synopsis as `summary`. Preview this sample offline.

```json
{"summary":"An expedition to a forgotten library.","releases":[{"chapter":"12.5a","title":"The letter"},{"chapter":"13","title":"Home"}]}
```

The preview should show chapter 13 first. For feeds with chapter destinations use the supported `{link}` option only when the feed supplies reliable same-host links. Check conflicts and the language first. For XML, RSS, Atom and HTML use simple element, class or ID selectors. For example, use `.release` for rows, then choose `.chapter` within each row. RSS and Atom presets read item or entry titles. Do not enable a mixed series feed without a reliable per-row series ID. Inspect language and unusual numbering manually. Auto-matching by name is disabled.

4. Record permission evidence for retrieval, retained metadata, display, redistribution, attribution, rate limits and commercial use. AI use needs separate permission. Keep an uncertain source as a link or draft. Store no secrets in the editor. Administrators can see revision history.
5. An operator must approve the exact HTTPS destination and permitted path independently. See [configuration](CONFIGURATION.md). Test the saved version. A successful test permits activation for one hour. Check the affected count, labels, series identity, language, planned frequency and synopsis. The captured synopsis fills missing catalogue text only. A reader override takes precedence.
6. Activate the reviewed revision. Lower numeric priority wins, followed by the stable key. A new feed identity establishes a baseline. Switching sources by itself should send no historical release notification. Scheduled updates retain the previous listing on a failed or unrecognizable response. A different revision can be tested without taking down the current one.
7. To roll back, select an older revision of the same binding, review rights again, retest and activate. Disable removes the default and retains history. Archive a disabled source to record retirement. Do not delete catalogue or reader data to remove a source.

### Transport and recovery limits

Only direct, pinned HTTPS with public IPv4, normal certificate and hostname verification, no redirects and an uncompressed HTTP 200 response with Content-Length is supported. Chunked transfer, compressed content, redirect chains and dynamically rendered pages require separate adapter work. Refresh uses at most three pages, 150 items per page, 256 KiB per page, one due source per scheduler tick and a minimum six-hour interval. The scheduler respects metadata and idle controls. A sleeping host may miss the planned time.

For a nonstandard provider, implement an isolated adapter under the metadata package. Define a stable identifier, supported formats, permission record, attribution and limits. Require exact edition evidence. Add offline fixtures for invalid responses, stale data, cross-edition collisions, safe fallback and baseline changes. Never weaken destination checks to make a test pass. Confirm storage and redistribution rights before publishing results.

A personal version 5 JSON export includes the reader’s sessions and event references. It excludes server credentials and the administrator’s source registry. A whole-database archive includes the registry and its revisions. After restoring an archive, verify configuration, live versions and permissions before re-enabling outbound work. Start only one writer. Use [release verification](RELEASE.md) and [recovery](../BACKUP_AND_RECOVERY.md) for the handover.

## Saved English chapter evidence

The optional MangaDex lookup requires the public MangaUpdates reference, compatible original language, a single matching series and English chapter IDs. A name-only match cannot populate the index. Primary destinations and personal templates retain precedence. The stored key includes edition UUID, source key, series ID and the exact source label. A changed chapter ID blocks reuse for that label. Conflicting series block the supplemental list. Recheck the source rather than guessing an offset. A later source change selects a different evidence key.

Completed coverage can be reused without a fresh lookup. The index records observed IDs, without any guarantee of permanent availability. The comparison can flag zero, decimal, volume, season and special labels. Three consistent distinct chapter names can suggest a numbering shift where both sources supply names. It never applies the shift. Manual templates remain reader assertions. They are never promoted into the shared evidence registry.

## Sequence design for the draft

These are acceptance rules for ongoing work. Verify the checklist before relying on them. Lock the owned title and validate its revision before mutating a pass. An ordinary pass and each reread have distinct edition identity, start and cursor. The explicit first eligible chapter is inclusive. Otherwise start with the earliest known eligible record. An empty cursor means no read records. A boundary alone never constitutes reading.

| Reader operation | Position and records | Audit and activity |
|---|---|---|
| Add or import | Save the supplied position. Blank stays unread. | Save an existing position by default. Count reading only when explicitly selected. Restore never creates new gains. |
| Read through a target | Fill known eligible records from the boundary through the target without a dialog. Keep records below a later boundary outside the pass. | Record one operation for the newly read interval. Retrying a committed update cannot duplicate it. |
| Unmark or correct | Clear the selected record and the entire later suffix of this pass. Use the actual prior ordered record or empty. | Preserve the earlier events. Recalculate affected credit without recording another gain. |
| Undo | Validate the current state, restore the prior cursor, boundary, sequence and linked status in one transaction. | Retain the reversal link. Never infer an automatic change from an adjacent legacy row. |
| Metadata or source change | Preserve manual mappings and the identity of each pass. Uncertain order or coverage remains unknown. | No new reading. Never infer a chapter link from a number. |

A real Chapter 0, prologue or fraction counts as started. A placeholder or a reread boundary does not. Plan to Read requires a never-started title. Starting a reread, pausing or dropping requires prior reading. Previously saved contradictory rows must remain recoverable.

Historically entries.edition stores a medium filter, validated by Matches.format, including legacy oel. The provider edition identifier is catalogue.edition_uid. Preserve both. New OEL choices belong in a separate origin field alongside the medium. A reader pin must survive metadata refresh.

### January clarification for V33

Within one pass, 0 → 50 → 20 → 21 → 50 → 51 gives 51 active credits. The original forward movements still sum to 81 in the audit. Moving back to 20 removes the suffix of the first credit. Undoing the final step leaves 50. A separate reread earns independent credit. Retain pre-migration rows and avoid retrospectively classifying unknown historical sessions.

Existing positions default to zero credit, including imports with verified chapter lists. A reader can explicitly log reading from the beginning today or use a recorded starting point and save a new chapter. Without a verified list, 100 → 158 earns 58 reader-reported credits. 1 through 158 from a blank position earns 158 when expressly logged as reading. No inferred chapter rows or links are generated. The reporting day and time zone stay with the event. Later feed refreshes cannot grant extra credit or change the original basis. Corrections truncate previous awards on their original dates. Undo restores them. Distinct passes have separate ledgers.

### Correction receipts and evidence

Before a correction, check the linked edition and available language-specific lists. A complete unambiguous order determines the retained prefix, including specials. Identical labels alone cannot establish identity. A report ending at an unranked label remains an aggregate. For an unresolved report, request only the remaining amount in that report. The accepted range is zero through the still-active amount. Reject a supplied override when the system can determine the answer. Do not turn an uncertain list into verified coverage.

Record the original interval and basis on the award. A correction stores each affected award's event key and before/after amount, reducing credit on the original reporting day. Preserve the source identities, order, boundary and context used in the decision. Undo validates the linked receipt in the same pass and restores those prior amounts without reading a new source order. Earlier V33 arrays remain readable. The original position, activity, corrections and undo are distinct events.

### Reading a reversed chapter again

A chapter counts once while it has active credit in a pass. If you undo C to return to B and then mark D, both C and D become read and earn two credits together. The same rule applies if a correction removed C from a larger interval. The original audit entry stays intact. If C remained credited and a source simply reordered A, B and C, advancing to D adds only D. An unchanged D submitted again adds nothing.

### Corrections across dated reports

Use the saved identities and linked ordering first. If the corrected chapter lies in an unresolved group of reports, list the possible reports newest first with the original reading day, endpoint and remaining active amount. Choose the report containing the corrected position and enter only the count still read in that report. Keep older reports intact, reverse later affected credits, and subtract only the difference from the chosen report. A report with five active chapters may retain zero through five. Never spread a count across dates. No write occurs while the question is open.

The server repeats the check under the reader's title lock, using the same revision, edition and reading pass. Reject stale selections or overrides of a determined result. Store the selection and all changed amounts on one correction receipt. Undo restores the prior cursor, checked chapters and original awards together. No new reading, alert or new reporting day is created by a correction.

### Inactivity and corrections

An ordinary gain sets the last-read timestamp. A partial reduction keeps the time of that activity. Fully reversing a suffix restores the timestamp saved immediately before the earliest fully reversed gain, including an unknown value. Undo uses the prior timestamp on the correction. A position-only import supplies no activity date. Never backfill a date from an edit or a provider.

Automatic On Hold uses the database clock and calendar months. Reading titles with a known last-read time and a saved chapter qualify three calendar months after the later of ordinary activity and resuming Reading. An active, credited reread within those months also prevents a hold. Unknown ordinary activity dates stay out of automatic changes. The first active scheduler sweep after startup checks eligibility. A full batch of 50 allows another check on the next active sweep, otherwise checks are hourly. Idle or sleeping hosts catch up after waking. The existing entry lock and status history apply. No new alert is sent by this check.

### Reviewing a dated correction

The original award stays in the evidence for its day. The active amount can be smaller after a reversal. For a manual position correction, compare the current and proposed amounts and the pass total before saving. A later report that falls beyond the corrected endpoint cannot retain credit. Earlier reports remain unchanged. If you cannot identify the affected report, leave the selection blank and check the dates or chapter names. Nothing is allocated to another day.

### Count-only correction

To correct an overstated reader report, choose **Fix a reported count** for the ordinary pass or active reread. The same action is available in Lily. Choose the dated report, enter a lower count and check the day, pass and lifetime impact. Saving reduces that report alone. This leaves the current position, verified chapter list, other reports and reread eligibility untouched. Removing the last credit on a day can affect streaks. Undo restores the original amounts. The original report and subsequent correction stay in history. This option never changes a verified award or reallocates credit to a different date. To change the position itself use the consecutive position correction instead.

### Recheck a verified report

Use **Recheck evidence** in reading history if a chapter may have been mislabelled or replaced. This compares the original credited identities, labels, sequence and source associations against the linked list available now. It may use a cached list. A match means the linked data agrees with the saved interval, not independent proof that the provider was right. A missing, conflicting or incomplete list cannot confirm the report. If the edition changed, check the edition mapping first.

The comparison is read-only. It preserves the original verification evidence, credit, reading dates, progress, chapter flags and undo stack. Confirm a corrected source mapping separately. Use the existing position correction or undo when appropriate. A source discrepancy never unlocks a count-only edit of verified credit.

### Later evidence for a reader report

A later reading operation can record a link from an existing report to a verified interval when the pass, boundary, both endpoints and full active amount agree. A saved manual list must also match in order. This association belongs to the later receipt. The report keeps its original basis, amount and date. An unmatched aggregate stays unassigned. Only the active prefix protects identities against duplicate credit after a reorder. Undoing the later operation removes its association from active accounting.
