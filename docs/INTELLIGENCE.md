# Moriarty 2.0 and Lily coverage

## C2.4 · provider preferences

- [ ] Test shared edition and chapter defaults in Source Manager with an administrator and two readers. Check confirmation, audit, stale writes, clear and recovery.
- [ ] Test personal title and independent chapter choices across website, Lily and delivery. Use an equivalent alternative automatically for title preferences only. Ask before substituting an explicit chapter. Keep both settings after failure. Validate unknown identity, language changes and primary feed isolation.
- [ ] Measure real linked-source overlap separately. This implementation covers tested registry destinations, without treating equal labels or direct links as proof of sequence. C1 and the remaining C2 work stay open.

## PR 21 · C1.13–16 follow-up

[Run 53252843021](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53252843021) on 0455d0e6 passed 164 backend and 23 frontend tests. Browser results were 27 passed, two skipped and one sign-in timeout before the dated correction test. The HTTP status was unavailable. The disposable fixture now checks login status and waits one nginx slot only on 429. The dashboard assertion and production throttling remain intact. Check DatabaseTest.datedReportsKeepEarlierDaysAndUndoAcrossChannels for 4/8/6 → 4/5/6 → 4/3/0 and both undos, including unchanged original dates and receipts. Re-run the workflow to verify.

Base is main c38be43, schema 28. O refers to the original specification. N refers to the follow-up requests. Numbers in the brief column identify the current milestone. Existing capabilities still require regression checks. Checked means inspected, implemented means connected in code, local means exercised with fixtures, partial means work remains and open means outstanding. No row implies a production release.

| ID | Area | Brief | Baseline or gap | Upgrade evidence |
|---|---|---|---|---|
| O1 | Project objective | 2 | Optional assistance shares the current app | Partial · See the five reader journeys below. External answers unmeasured. |
| O2 | Existing project and development approach | 1 | The original foundation experiment is preserved | Checked · Based on main c38be43. Kept earlier experiments separate. |
| O3 | Core architecture | 2 | Separate services select evidence, prompts, routing, policy, review and actions | Implemented · Governance, Prompts, Router and Registry are shared. LilyDesk handles Telegram state. |
| O4 | Hosting and resource requirements | 4 | One web service, bounded concurrency, short-lived caches | Partial · Bounded in-process work. Hosted capacity and restart behaviour unmeasured. |
| O5 | Multiple free AI providers | 3 | Three external adapters and local fallback | Partial · Three adapters and eleven disabled routes. See the model register for account gates. |
| O6 | Graceful degradation and system independence | 2 | Failed, unavailable or disabled inference falls back to ordinary results | Local · MoriartyTest exercises failure cooldown and fallback. No outage drill against live keys. |
| O7 | Intelligence escalation strategy | 4 | Local evidence comes first | Partial · Task preference and bounded retries. No independent model comparison. |
| O8 | Intelligent search | 8 | Searches names, aliases, themes, metadata and exclusions | Partial · Catalogue candidates and related terms. Deep recall and semantic search need benchmarks. |
| O9 | Assisted Match Review | 6 | Individual review can compare title, format, aliases, chapter labels and candidate evidence | Partial · Investigation evidence and reviewed choices. No corpus accuracy estimate. |
| O10 | Bulk Match Review | 6 | Batches of up to 12 with grouping, pause, resume, second opinions, confirmation and guarded undo | Partial · AssistedReview runs the list in groups. Recent previews survive same-tab navigation. Reload, sign-out or expiry clears them. |
| O11 | Individual chapter linking | 6 | Raw chapter labels, exact mappings, conflict checks and saved English MangaDex evidence | Partial · ReleaseClient and saved evidence can resolve exact chapters. Unmapped editions remain. |
| O12 | Intelligent Source Management | 6 | Guided source setup, edition lookup, supported mappings and coverage checks | Partial · Existing source templates and assisted setup. No general adapter generator. |
| O13 | Intelligent Title Management and Catalogue Health | 7 | Case Files examines duplicates, metadata, source conflicts and possible corrections | Partial · Existing Case Files and reversible spacing proposals. Broader repair pending. |
| O14 | Learning from verified corrections | 7 | Verified evidence and pinned fields persist | Partial · Feedback affects local choices. No generalized learning from corrections. |
| O15 | Advanced For You recommendations | 8 | My picks reorders eligible For You candidates by fit, reader signals and creator variety | Partial · Existing For You plus contextual ranking. Longitudinal evaluation outstanding. |
| O16 | Intelligent Trending | 8 | Personal highlights summarize up to 60 chart entries without changing their ranking | Partial · Chart order retained. Momentum explanations incomplete. |
| O17 | Taste Analysis | 8 | Taste Analysis provides an estimated percentage, positive signals, reservations and confidence | Partial · Taste scores and explanation. No calibrated outcome study. |
| O18 | Moriarty chatbot | 5 | Website chat supports discovery, statistics, comparisons, navigation, catch-up and reviewed additions to existing collections | Partial · Question context and constrained answer slots. Not general research. |
| O19 | Contextual assistance throughout Glypharyn | 5 | Contextual actions link to relevant screens and selected titles | Partial · Subject selection in feeds and library. Wider context tests needed. |
| O20 | Additional intelligence opportunities | 8 | Shared services support later extensions | Partial · See N23–37 for remaining extensions. |
| O21 | Task-specific system prompts | 2 | Separate task instructions and output validation for ordering and advisory responses | Implemented · Versioned Prompts and slot validation. Provider quality unverified. |
| O22 | Privacy-first context management | 5 | Owner checks, limited evidence, per-account consent and an explicit external action | Partial · Policy checks and account opt-outs. Provider guarantees depend on account settings. |
| O23 | Temporary conversation context | 5 | Up to six exchanges in temporary UI state | Partial · Session-scoped rolling exchanges. No durable summary or cross-device history. |
| O24 | Reader-level Moriarty preferences | 5 | Settings → Moriarty → My account applies to readers and admins | Implemented · My account and external AI choices. Existing exclusions retained. |
| O25 | Moriarty Admin Control Centre | 10 | Admin → Moriarty → Everyone has confirmation | Partial · Registry and feature switches. Automated provider maintenance pending. |
| O26 | Quota management and workload prioritization | 4 | Durable attempt counters, UTC reset, review reserve and per-reader limits | Partial · UTC ledgers and ceilings. Native provider balances not synchronized. |
| O27 | Caching and efficiency | 4 | Up to 60 validated results for ten minutes, scoped to the actor, task and evidence | Local · MoriartyTest checks private cache isolation. Full invalidation matrix pending. |
| O28 | Action proposals, history and undo | 5 | Reviewed edits use revision checks and approval records | Local · DatabaseTest checks approval, boundaries and undo. No blanket write authority. |
| O29 | Proactive intelligence | 4 | On-demand diagnostics and evidence checks | Partial · Existing scheduled notices. Proactive investigation suggestions pending. |
| O30 | Moriarty's visual identity | 10 | The approved A5 Professor emblem distinguishes Moriarty from Lily | Implemented · A5 Professor emblem retained and C3 Lily added. |
| O31 | Moriarty's personality and writing style | 10 | Separate guidance and character responses | Partial · Character responses and separate Telegram persona. More dialogue evaluation needed. |
| O32 | Seamless design and user experience | 10 | Compact controls, mobile layouts and reduced motion | Partial · See screenshot checks below. |
| O33 | Moriarty introduction and guide tour | 10 | Separate replayable Moriarty guide | Deferred · Keep the guide in Settings. Hold all new welcome scenes for the next update unless requested sooner. |
| O34 | Future Lily integration | 9 | Lily keeps independent commands | Partial · LilyDesk, shared models and independent existing commands. See N29–37. |
| O35 | Preservation of existing Glypharyn functionality | 11 | Reader boundaries, upgrades, backups, application startup and regression tests are covered | Local · UpgradeTest and RestoreTest cover schema transitions and recovery. |
| O36 | Implementation workflow | 11 | Scoped integration, documentation, CI, recovery testing and reviewed merge | Partial · Branch checks only. Hosted rehearsal and release decision remain separate. |
| O37 | Overall expectations | 11 | The system has usable local workflows | Partial · The open rows below remain in scope. |
| N1 | AI navigation | 10 | Reported UI issue | Implemented · AI group and accessible Professor shortcut. Mobile layout review continues. |
| N2 | Coverage comparison | 6 | Reported UI issue | Implemented · Chapter counts and conflicts remain visible locally. Optional analysis now uses saved policy directly. |
| N3 | Chat results | 10 | Reported UI issue | Partial · Popup results, title actions and visible viewport handling. Test with physical phone keyboards. |
| N4 | Discovery | 8 | Reported UI issue | Partial · Discovery candidates and related themes. No complete research pipeline. |
| N5 | Guide controls | 10 | Reported UI issue | Implemented · Settings guide with replay. Confirm keyboard and short viewport navigation. |
| N6 | Scoped titles | 5 | Reported UI issue | Partial · Title-scoped conversation. Expand non-library evidence. |
| N7 | Settings guide | 10 | Reported UI issue | Implemented · Settings contains guide, action history and undo. |
| N8 | Personal recommendations | 8 | Reported UI issue | Partial · Existing preference ranking. Negative signals and diversity need evaluation. |
| N9 | Analytics | 8 | Reported UI issue | Local · CalendarReport answers reader-specific week, month and year comparisons for progress and releases. Deeper pattern analysis remains. |
| N10 | Bulk review | 6 | Reported UI issue | Partial · Whole queue, selectable previews, pause and guarded approval. Persistent jobs pending. |
| N11 | Source linking | 6 | Reported UI issue | Partial · Source Manager handoff and saved links. Automatic verified multi-source mapping incomplete. |
| N12 | Admin wrapping | 10 | Reported UI issue | Local · Narrow checkbox and Case Files dismissal checks passed. Dense real cases remain unmeasured. |
| N13 | Profile focus | 10 | Reported UI issue | Local · Profile & password opens, scrolls and focuses the first available input at both test widths. |
| N14 | Privacy links | 10 | Reported UI issue | Local · Removed redundant links from the assistant and Lily panel. Public privacy access retained. |
| N15 | Tour stability | 10 | Reported UI issue | Local · See tour geometry and motion tests below. |
| N16 | Personal choice | 5 | Reported UI issue | Implemented · Simplified Settings. Prior personal data restrictions still apply. |
| N17 | Usage telemetry | 10 | Reported UI issue | Partial · Daily and seven-day attempts, outcomes, latency and reported tokens. No provider-native accounting. |
| N18 | Activity grouping | 10 | Reported UI issue | Local · Group reader activity by action and day. Requests and completed settings changes have different labels. Admin entries stay separate. |
| N19 | Result wrapping | 10 | Reported UI issue | Local · Comedy and Romance fit on one line at both test widths. Internationalization checks remain. |
| N20 | Artwork overrides | 10 | Reported UI issue | Local · Separate artwork slots, normalized uploads, previous version and reset. Hosted redeploy unverified. |
| N21 | Attribution | 10 | Reported UI issue | Implemented · Reader lists omit source boilerplate. About & credits in Settings retains attribution, licence and changes. |
| N22 | Source controls | 6 | Reported UI issue | Implemented · Built-in selectors now explain outages, changing services and when an adapter is required. New protocols still require reviewed code. |
| N23 | Cases and graph | 7 | Extension requested | Partial · Existing edition inspections and corrections. No full relationship graph. |
| N24 | Reading DNA | 8 | Extension requested | Partial · Existing Taste profile. No complete evolving trait model. |
| N25 | Reading tools | 8 | Extension requested | Partial · Compare two or three results by their available metadata and estimated personal fit. Plan a session from unread results. Full backlog, adaptation and chapter-bounded research remain open. |
| N26 | Chat and memory | 5 | Extension requested | Partial · Tab context survives close, bounded questions and recent candidates. Compact retrieval keeps an earlier search and three recent questions. No generated summary. |
| N27 | Model registry and quotas | 3 | Extension requested | Partial · See registry and budget notes. No automatic quota reconciliation. |
| N28 | Separate voices | 9 | Extension requested | Partial · Separate persona instructions and lore. Evaluate real responses. |
| N29 | Natural language | 9 | Extension requested | Partial · Chained shelf filtering, tentative novel matches and confirmed collection membership. Multilingual and broader intent coverage incomplete. |
| N30a | Forwarding and sessions | 9 | Extension requested | Partial · Text forwards, batch preview and timed reading sessions. No screenshot or document extraction. |
| N30b | Chapter finder | 9 | Extension requested | Partial · Chapter jump and paged source lists. Broader novel resolution pending. |
| N31 | Alerts and bundles | 9 | Extension requested | Partial · [V30 policies, linked thresholds, schedules and per-channel queues](READING_DELIVERY.md). Season, translation and alternate events need human verification. Live delivery untested. |
| N32 | Recommendations and feedback | 9 | Extension requested | Partial · Existing suggestions and mystery pick. Full feedback loop pending. |
| N33 | Optional challenges and roulette | 9 | Extension requested | Partial · Mystery reveal, forgotten shelf and on-demand monthly three-title challenge. Anniversary and mood work remains. |
| N34 | Professor handoff | 9 | Extension requested | Partial · Professor switch and return to Lily. Real chat round trip unverified. |
| N35 | Dashboard | 9 | Extension requested | Implemented · Library, active and favourite counts, reading and discovery shortcuts, activity, settings and conditional Professor access. |
| N36 | Admin reports | 9 | Extension requested | Partial · Telegram-specific attempt and success trends. Scheduled health reports pending. |
| N37 | Telegram inference | 9 | Extension requested | Partial · Shared routing in Telegram. No live inference or Telegram delivery evidence. |

## Verification record · 31 December 2026

The [V29 operator guide](MORIARTY.md) is the model register. No production credentials, external inference, production migrations or reader records were used for these tests. See [release checks](RELEASE.md).

| Journey | Evidence | Still to demonstrate |
|---|---|---|
| Ask and follow up | Character, filtering, invalid output and isolated cache tests. The tab keeps scoped history after closing the panel. | Real factual follow-ups, multilingual dialogue, cited research, summaries and handling untrusted files. |
| Find the right chapter | SourceSafetyTest, LilySearchTest and DatabaseTest use fixtures. Chapter evidence is visible without AI. | Measure exact links opened per eligible title and per source, including offsets, disputed numbering, novels and missing chapters. Saved IDs alone cannot measure success. |
| Resolve a batch | Existing approval and undo tests, whole-list UI with bounded groups. | Run a labelled ambiguous sample, measure false positives, corrections and stale conflicts, and implement restartable reviews. |
| Get a recommendation | Known-slot ordering and local discovery tests. | Evaluate withheld preferences, disliked titles and explanation quality. No comparative accuracy result. |
| Operate the service | DatabaseTest plus 12 upgrade and 3 restore cases. Registry rows, call records and artwork survive isolated recovery. | Recheck with actual provider accounts, a hosted restart, verified backup and rollback destination before cutover. |
| Covers | A public MangaUpdates sample of 25 search records included four PNGs previously filtered out. One PNG and one JPEG fetched successfully. The adapter now accepts validated PNGs from the same constrained CDN. | Count complete page loads across representative editions, including retired art. The two spot checks are not a delivery rate. |

The normal Maven run passed 78 tests and skipped 38 Docker tests. A separate disposable native MySQL 8.4 run replaced container provisioning only and exercised 23 DatabaseTest cases and all 15 upgrade and restore cases. Frontend build and 20 unit tests passed. Playwright ran three welcome scenarios and two intelligence layouts with mocked API data. The browser checks cover the C3 admin panel, Telegram-only activity filter, both time ranges, admin checkbox dimensions, Case Files, profile focus, genre wrapping, reopening a selected title, clearing the assistant, a simulated keyboard resize, fit comparison, session planning and tour navigation. An early test used the wrong label selector for the period dropdown. The final checks use its accessible role. This is not a live Telegram, Render or provider test.

InvestigationTest supplies simulated JSON, including a malformed answer, an alternate approved model, HTTP retry timing and distinct Lily and Professor cache entries. DatabaseTest also checks elapsed day grouping, credits for failed attempts, stale catalogue references and a monthly question after opt-out. These tests do not establish the quality of real model output.

## Visual regressions

The original narrow screenshots showed vertical checkbox text, cramped allowance rows, split genre words, duplicated privacy and guide links, a stale context notice and ambiguous chapter evidence. Keep screenshots private. Use synthetic readers for reruns.

- The first geometry test missed the moving header because it watched only the footer. At 320 and 1440 CSS pixels the original logo shifted about 33 and 58 pixels. Explicit grid tracks, an independent art layer and a fixed logo box keep the wordmark, logo, Close, progress and footer anchored. The dialogue still rises 9 px over 350 ms, with reduced motion support. Check all six steps plus Back at both widths with Moriarty enabled.
- The C3 quill over an open book appears in Lily administration. No Telegram profile or new character artwork changed. Keep the existing Lily scenes. Future work only after renewed direction — one or two optional Moriarty scenes with a fictional recommendation, separate copy and artwork review, and no changes to saved reader progress.
- Remaining visual checks include virtual keyboards, magnification, long translated labels, real provider errors and high-density lists.

### Reproduction and measured limits

- A local synthetic list of 29 labels started with zero destinations. Supplying three example links for 0, 6 and 86 resolved exactly 0 and 6. The range labels 0-1 and 0-6 and suffix 86a stayed separate. Page conflicts and disputed padded aliases block supplemental links while preserving direct links. This is a fixture result, not a production coverage estimate.
- Same-tab preview restoration checks the authenticated session, ordered IDs, revisions, editions, labels and title text. It keeps no approvals selected. A test switches readers and changes an entry revision. Server checks still apply at confirmation.
- A packaged build with synthetic MySQL passed the recovery and isolation smoke script. Five readers made 75 mixed requests with median 18.1 ms and p95 38.3 ms in that run. Hosted latency remains unknown. The six-scene browser run passed 22 tests with the separate admin scenario passing on another fresh schema. The live metadata scenario was disabled.

## Continuation

Keep outstanding rows in scope. Prioritize exact source evidence and corpus tests, resumable review, reliable multi-turn answers and the remaining Lily actions. Re-run the browser cases and compare backup and restored counts after any new persistence change. Keep this branch out of production until the release review.

## V31 additions and verification plan

Follow the earlier O and N rows alongside these milestones. Keep the welcome artwork deferred.

| Item | Baseline | Acceptance check | Progress |
|---|---|---|---|
| A1 · Account codes | Long email tokens and a fixed timer | Eight characters, five minutes by default, masked delivery, paste and expiry, atomic consumption, replacement and throttling | Backend lifecycle passed in isolation. Browser and mailbox checks pending. |
| A2 · Registry and evidence | Disabled routes cannot be tested | Separate public test, privacy, cost, modality, tools, structured output and actual availability. Reject confidential context. | Disabled-route test and adapter fixtures passed. Account eligibility and real model behaviour unverified. |
| A3 · Lily files | Metadata only | Independently authorize and test image, text, PDF and OCR. Bound extraction and log outcomes. | Local PDF, text and OCR samples passed. Vision blocked without a tested route. Telegram end-to-end pending. |
| A4 · Session progress | Whole-number addition | Decimal and special labels follow the evidence. Decline gaps and stale sessions. | Local sequence fixtures. Wider languages and special cases pending. |
| A5 · Match Review | Browser state lost on reload | Persist work per reader. Resume without overwriting newer decisions. | Local MySQL scan restored after restart. No autonomous retries. |
| A6 · Source Manager | Incomplete coverage and comparison | Redesign source selection, measure real exact links and incorrect matches separately. | Saved-sample comparison and revision filters added. Repair, real coverage and matching precision remain open. |
| A7 · Lily operations | Partial language and report support | Verify multilingual follow-ups, independent controls and scheduled admin summaries. | Daily admin snapshots implemented. Full multilingual and control audit pending. |
| A8 · Mail and recovery | Pending queue and receipt limitations | Rehearse a pending delivery through recovery. Keep acceptance distinct from receipt. | Recovery fixtures passed. No verified mailbox receipt signal. |

### V32 operating rules

- **Match Review** keeps one scan per reader for seven days after the last saved result. Check 12 at a time or up to 1,000 in a whole scan. One foreground step at a time saves at most five candidates in 32 KiB. Pause stops after the in-flight check. Resume replays evidence and retries from the first missing result. Each replay checks ownership, entry revision, format, conflicts and existing links and issues fresh short-lived choices. Discard removes the run. Confirm and undo still use the existing guarded batch flow. Selections, approvals and undo receipts do not survive a restart. No unattended writes or provider calls during sleep.
- **Daily health** defaults off per administrator. The next ten-minute check after the selected local hour records counts inside Lily. A sleeping service can catch up for today only. Uniqueness is per admin and local date. The panel shows the latest 30 reports. Turn it off to stop collection. This schedule sends nothing and has no effect on reader alerts.
- **Lily file controls** start off, require an admin configuration test and explicit enablement, use revision checks and record outcomes. Disable to stop future processing. Local text covers UTF-8 TXT, CSV and Markdown. PDF checks extract up to five pages, with scanned first-page fallback only when OCR is enabled. PNG and JPEG can use local OCR or a tested image route. A safety scan also runs before remote analysis. There is one active file slot and a 4 MiB input cap. A failed check cannot authorize file analysis. A reading change requires an explicit preview decision.
- **Model gates** distinguish public catalogue evidence, reader-scoped reading information and confidential material. Reject recognized credentials, addresses and identifiers. Do not include account records. OCR screening cannot prove arbitrary images contain no private information. Personal analysis requires the reader settings and the applicable global and feature permissions. Use only account-approved free, zero-retention and no-training routes. Credentials and a catalogue listing do not establish account entitlement. Provider quota and policy remain binding on tests. Model tests may use a disabled candidate with public synthetic inputs. A text pass is required for activation. Image, structured JSON and inert tool-call probes are independent. A tool probe grants no application permissions. A passed probe is point-in-time evidence only.

### Source comparison and next regression audit

Compare at most eight tested samples of the same edition and language, each at most 512 KiB. Exclude manual browser links. Use distinct nonempty labels as the denominator and count only one-to-one HTTPS mappings. A repeated pair counts once. Reject competing links and destinations shared across labels. Extra and absent counts compare linked labels with the selected revision. A saved link does not prove a live chapter or a correct match. Keep unavailable datasets unknown. In the next review compare the same permitted, independently labelled titles before and after. Report precision, rejected cases, wrong editions, gaps and unknowns separately.

Before completion, re-read every section of the original 2.0 specification and check all O, N and A rows against the current branch. Only the added Moriarty welcome scenes and artwork are on hold. Map new requirements to existing ones, make conflicts explicit and retest affected workflows across the web app, Lily, Moriarty, Mail, all notification channels, authentication, reader isolation, migrations and restore. A visible control alone is insufficient.

### PR 21 supplement · January acceptance ledger

All original O, N and A rows remain in scope. Only the additional Moriarty tour scenes and art remain deferred.

| Section | Required evidence | State at intake |
|---|---|---|
| S0–1 | Verify draft head, privacy boundaries and CI | 8884bb80 had 138 backend and 21 frontend passes. Browser 22 passed, 2 skipped, Mail selector failed. |
| S2 | Variable admission and login budgets, over-capacity, concurrent requests and fair delivery above five readers | Partial. Check report pagination and notification fan-out. |
| S3 | Format persistence, duplicate-safe creation, navigate to durable ID, baseline vs intentional gains, clear ratings | Partial. Verify full round trips. |
| S4 | Shared transitions, start evidence, actual prior status, Plan guard, inactivity, corrections, atomic undo and reread | New rule applies to Dropped, On Hold, Rereading and separate reread starts. Exercise blank, 0, 0.5 and checklist cases. |
| S5 | Compare calendar periods, date-only stability, legacy and all-time buckets | Partial. Verify DST and period boundaries in reports and UI. |
| S6 | Never started versus verified chapters remaining and unknown availability | Partial. No redundant Not Started filter. |
| S7.1–4 | Provider permissions, free quotas, identity scoring, English aliases, normalized scores | Open audit. No inference from listings alone. |
| S7.5–6 | Exact chapter union, source admin, recovery, coverage and latency on named examples | Saved sample comparison only. Live quality unknown. |
| S8 | Card hierarchy, release badges, Discover filters and durable personal features | Partial. Mobile and desktop checks pending. |
| S9 | Lily activity and shared conversational presentation | Partial. Check bot and web parity with AI disabled. |
| S10–12 | Isolated regression, upgrade and restore, linked evidence and review of reference screens | Pending. Never commit private data or reference images. |

## January owner decisions and acceptance checklist

This table amends the O, N, A and S rows above. Later owner decisions take precedence. An unchecked row requires work or evidence even when a control is visible. Continue in phase order. Preserve the existing Lily and Moriarty implementation on the draft branch. Only additional Moriarty welcome scenes and artwork remain on design hold.

| ID | Acceptance check and dependencies | Evidence or work left |
|---|---|---|
| [x] C0 | Preserve the AI baseline and establish the test failure before further changes | 1158efe5 passed run 53131626892. 5429a003 preserved the second milestone. Run 53132484800 failed one assertion that looked for 17 after undo restored 012.5a. |
| [ ] C1.1 | Shared create, import, website, Lily and any future approved assistant action default existing positions to zero credit. Offer explicit reading per add or batch. Preserve a reader report as distinct from verified chapter coverage. Preserve blank titles, retries, restore and existing records. | Check event intent, job restart, rollback and reader-local reports. Supersedes S3 default. |
| [ ] C1.2 | Unread means never started. Permit Plan to Read only then. Require actual reading before Dropped, On Hold, Rereading or a separate pass. Include genuine zero, prologue and fractional evidence. Ignore placeholder zero. | Check Library, Reading, all controls, Lily and authorized callers, restored titles and conflicting legacy states. Supersedes S4 and S6 below-one rule. |
| [ ] C1.3 | Each reader, edition and pass has a persistent inclusive start. Mark a known target to fill the interval silently. Unmark to clear the suffix, return to the predecessor and retain reversible history. | Exercise 100 to 105, 20 to 105, unmark 40, undo, retries, stale revision, parallel and bulk writes. |
| [ ] C1.4 | Keep ordinary and reread positions independent. Use verified ordering for fractions, zero, prologues, specials, split episodes, ranges and gaps. Preserve language and manual links. Surface unknown coverage. | Audit checklist, source reader, daily totals, calendar, monthly, streaks, inactivity, milestones, first read, corrections and reversals. |
| [ ] C1.5 | Pair automatic status changes and undo. Global undo history defaults to hidden with per-reader inherit, show and hide options. Never change stored audit, analytics or admin history on display changes. | Test account isolation, role checks, restore and intervening edits. |
| [ ] C1.6 | Show like-for-like elapsed weeks, months and years with exact dates and labeled optional previous whole periods. | Verify calendar, dashboard, history, releases and bot around DST, leap years and short months. |
| [ ] C1.7 | Add only backward-compatible migrations when needed. Preserve old jobs, accounts, history, preferences and backups. | Synthetic upgrade, export and restore, rollback and isolation checks. No production operations. |
| [ ] C2.1 | Keep format, OEL origin and provider edition separate. Preserve earlier OEL rows and deliberate mappings. | Check Matches, Details, importer, metadata refresh, search, filters and personal recovery. |
| [ ] C2.2 | Manual pin always wins until unpinned. Settings offer manual by default, English or original. Prefer verified English primary, verified English alias, native and provider fallback. | Preserve aliases and original titles in search. Verify refresh, rename, pin, unpin and account isolation. |
| [ ] C2.3 | Complete S7 provider inventory, rights, free routing, coverage scoring, language-aware links, manual mapping protection and source administration. | Measure fixture and permitted real coverage separately. No invented links or paid fallback. |
| [ ] C3 | Complete S6, S8 and remaining core UI including chapters remaining versus unknown, library cards, ratings, filters, collections and mobile usability. | Verify counts and measured browser behavior across widths before expanding AI. |
| [ ] C4 | Resume O, N, A and S9 assistance work only after core stabilization. Guided, approved progress writes must use the same validation, revision, receipts and undo as readers. | Preserve individual and global switches, ZDR, free-only inference, provider failures, permissions, independent Lily and Mail and AI-off functionality. |
| [ ] C5 | Revisit every original and supplemental row. Document code, isolated data tests, UI, integration, recovery, limitations, commit IDs and any unverified scenarios. | No merge, release, production migration, paid service or real notifications. Consult the owner for material behavior, migration, permission, privacy or mapping conflicts. |

### Additional reading acceptance criteria

- [ ] C1.8 Keep positions, reader reports and independently verified sequences distinct. Freeze report day, zone, pass, channel and basis. Import at 158 gives zero by default. Explicit 1–158 gives 158. Reporting 100 → 158 gives 58. No generated chapters. Reconcile later evidence without rewriting reported history.
- [ ] C1.9 Count only active pass intervals. Gross forward movement of 81 in the correction fixture leaves 51 active, then 50 after undo. A second pass is independent. Exercise restart, export, old backups, late evidence, concurrent retries, website, Lily and approved Moriarty calls.

### C1 checkpoint evidence · 1 January 2027

| Scope | Branch evidence | Still required |
|---|---|---|
| C1.1–C1.5, C1.8–C1.9 | f2a80760 adds V33, ReadingSequence, history preferences, pass boundaries and reversal handling. 27521029 adds explicit counts, a separate reported basis and regression cases in DatabaseTest and vault.spec.ts. | Verify web, Lily, imports, later partial lists and exact eligibility. Resolve ambiguous corrections to unordered specials. Keep AI expansion paused. |
| C1.6 | CalendarReport and CalendarBoards compare elapsed periods. Reading.ACTIVE centralizes inclusion. ReadingPass, clock and readingTools tests cover totals and civil dates. | Verify the current head in CI and browsers. Check source-change events independently. |
| C1.7 | Run 53154165887 passed all 15 upgrade cases and 3 restore cases. Two other tests failed and fixes are in 27521029. | Recheck run 53154963656 and the latest branch run. Exercise populated V33 recovery with mixed evidence and settings. |

### 2 January · additional acceptance checks

- [ ] C1.10 Resolve progress and corrections from reliable linked evidence first. Page through applicable sources, retain identity, language, edition, exact labels, nonstandard units, alternate destinations and provenance. Never collapse chapters on a shared label alone. Verify that every mutation keeps a continuous pass from its own inclusive start.
- [ ] C1.11 The owner resolved the special-chapter question. When no trustworthy ordering or identity exists or sources materially conflict, ask only for the count remaining from the affected report. Reverse the difference on the original date, preserve reported provenance and restore the prior state in one undo. Test later changes in labels and order, overlapping sources, partial retrieval, retries and account isolation.
- [ ] C4.1 Protect Lily forwarding as a core workflow. Captions, original filenames and forwarded text always work independently of AI. Keep the original filename in LilyFiles.Input. Preserve add for missing titles and progress preview for existing titles. Show conflicting title, edition or chapter for review. Never inspect file contents automatically. Offer separate Read file or Read image actions when available. Respect approval, sequential progress and undo. Retest every forwarding fixture with providers and OCR off and on.
- [ ] C5.1 Recheck both specifications and all supplements against implementation and tests, including ordinary use with no AI. No extra welcome scenes in this cycle.

### C1 correction verification

- C1.7–9 · The V33 baseline d941f8d0 passed workflow 53189250161. Follow-up cases in DatabaseTest include a corrected report restored to a different local entry and a reread starting at its first checked unit.
- C1.10 · Partial. ReadingEvidence and ReadingSequence in 416d89ad combine compatible English MangaDex and WEBTOON identities and matching stored feeds. ReadingEvidenceTest checks overlap, conflict, cycles and ties. The source catalogue still needs measured coverage, full language and mapping support, and evidence when responses lack stable chapter identifiers. Partial or conflicting lists must never supply made-up units.
- C1.11 · Partial. The server stores before and after values by original award, with a pass-scoped receipt and history provenance. ReadingPass and TelegramBot handle unresolved reports. Check the latest workflow, corrections after multiple cross-source changes, all entry points and populated recovery. Guided Moriarty writes remain for C4.
- [ ] C1.12 Protect active chapter identities only. In A → B → C → D, undo C to B, then select D. C and D must both be checked and earn two credits together. Repeat after shortening a single A–C award to B. A source-only reorder with A, B and C still active must earn one at D. Verify flags, stored interval, history, repeated submission, undo and lifetime totals in DatabaseTest.
- [ ] C1.13 When reliable sources and stored evidence cannot locate a correction across days, show dated reports with endpoints and active amounts. Require selection and a local retained count. Keep earlier activity, reverse later activity, keep the original reporting dates and undo everything together. ReadingSequence, LibraryApi, Reading, ReadingPass and TelegramBot share this flow. Check DatabaseTest datedReportsKeepEarlierDaysAndUndoAcrossChannels and separatePassCanRetainZeroWithoutChangingOrdinaryReports, plus the mobile vault.spec.ts report selection. Test stale and foreign choices, source changes and recovery before closing C1.
- [ ] C1.14 Separate count-only reductions from position corrections. Limit reductions to the reader's active, unverified reported credits. Preserve all positions, verified coverage, later activity and report evidence. Compare the original, current and projected amounts, affected days, pass and lifetime totals. Never infer a date when the reader is unsure. Verify one undo and recovery, including a separate reread. Exercise the website, Lily, stale revisions and refusal for verified awards.
- [ ] C1.15 Verify calendar-month inactivity, an unknown clock, recent reading, resume grace, active rereads, more than 50 eligible rows, corrections, undo and scheduler catch-up. Test the idle-window and lock behavior independently of the database fixture.
- [ ] C1.16 Recheck a verified report from history. Compare the frozen interval to available evidence for the same edition, including stable identities, changed labels, sequence and source changes. Do not change verified credit, position, receipts or dates. Cover conflicting evidence, unavailable sources, replacement IDs, ownership and a cached match. Matching provider data cannot independently prove the provider correct. No automatic rewriting or reader-supplied changes to verified credit.
- [ ] C2.4 Readers can prefer a linked provider per title and separately override one chapter. Keep a minimal Source control and a compact chapter menu. A chapter choice takes precedence over a title preference. Automatic removes only that level. Keep choices personal, edition and language scoped. Preserve manual mappings and archived activity. The reader approved automatic verified title fallback and asking before a chapter substitution. The V34 draft adds Source Manager defaults and reader preferences for tested registry sources. Verify persisted choices, exact links, isolated accounts, synchronization and restore.
