# Moriarty 2.0 and Lily coverage

Base is main c38be43, schema 28. O refers to the original specification. N refers to the follow-up requests. Numbers in the brief column identify the current milestone. Existing capabilities still require regression checks. Open means the upgrade remains unverified.

| ID | Area | Brief | Baseline or gap | Upgrade evidence |
|---|---|---|---|---|
| O1 | Project objective | 2 | Optional assistance shares the current app | Open |
| O2 | Existing project and development approach | 1 | The original foundation experiment is preserved | Open |
| O3 | Core architecture | 2 | Separate services select evidence, prompts, routing, policy, review and actions | Open |
| O4 | Hosting and resource requirements | 4 | One web service, bounded concurrency, short-lived caches | Open |
| O5 | Multiple free AI providers | 3 | Three external adapters and local fallback | Open |
| O6 | Graceful degradation and system independence | 2 | Failed, unavailable or disabled inference falls back to ordinary results | Open |
| O7 | Intelligence escalation strategy | 4 | Local evidence comes first | Open |
| O8 | Intelligent search | 8 | Searches names, aliases, themes, metadata and exclusions | Open |
| O9 | Assisted Match Review | 6 | Individual review can compare title, format, aliases, chapter labels and candidate evidence | Open |
| O10 | Bulk Match Review | 6 | Batches of up to 12 with grouping, pause, resume, second opinions, confirmation and guarded undo | Open |
| O11 | Individual chapter linking | 6 | Raw chapter labels, exact mappings, conflict checks and saved English MangaDex evidence | Open |
| O12 | Intelligent Source Management | 6 | Guided source setup, edition lookup, supported mappings and coverage checks | Open |
| O13 | Intelligent Title Management and Catalogue Health | 7 | Case Files examines duplicates, metadata, source conflicts and possible corrections | Open |
| O14 | Learning from verified corrections | 7 | Verified evidence and pinned fields persist | Open |
| O15 | Advanced For You recommendations | 8 | My picks reorders eligible For You candidates by fit, reader signals and creator variety | Open |
| O16 | Intelligent Trending | 8 | Personal highlights summarize up to 60 chart entries without changing their ranking | Open |
| O17 | Taste Analysis | 8 | Taste Analysis provides an estimated percentage, positive signals, reservations and confidence | Open |
| O18 | Moriarty chatbot | 5 | Website chat supports discovery, statistics, comparisons, navigation, catch-up and reviewed additions to existing collections | Open |
| O19 | Contextual assistance throughout Glypharyn | 5 | Contextual actions link to relevant screens and selected titles | Open |
| O20 | Additional intelligence opportunities | 8 | Shared services support later extensions | Open |
| O21 | Task-specific system prompts | 2 | Separate task instructions and output validation for ordering and advisory responses | Open |
| O22 | Privacy-first context management | 5 | Owner checks, limited evidence, per-account consent and an explicit external action | Open |
| O23 | Temporary conversation context | 5 | Up to six exchanges in temporary UI state | Open |
| O24 | Reader-level Moriarty preferences | 5 | Settings → Moriarty → My account applies to readers and admins | Open |
| O25 | Moriarty Admin Control Centre | 10 | Admin → Moriarty → Everyone has confirmation | Open |
| O26 | Quota management and workload prioritization | 4 | Durable attempt counters, UTC reset, review reserve and per-reader limits | Open |
| O27 | Caching and efficiency | 4 | Up to 60 validated results for ten minutes, scoped to the actor, task and evidence | Open |
| O28 | Action proposals, history and undo | 5 | Reviewed edits use revision checks and approval records | Open |
| O29 | Proactive intelligence | 4 | On-demand diagnostics and evidence checks | Open |
| O30 | Moriarty's visual identity | 10 | The approved A5 Professor emblem distinguishes Moriarty from Lily | Open |
| O31 | Moriarty's personality and writing style | 10 | Separate guidance and character responses | Open |
| O32 | Seamless design and user experience | 10 | Compact controls, mobile layouts and reduced motion | Open |
| O33 | Moriarty introduction and guide tour | 10 | Separate replayable Moriarty guide | Open |
| O34 | Future Lily integration | 9 | Lily keeps independent commands | Open |
| O35 | Preservation of existing Glypharyn functionality | 11 | Reader boundaries, upgrades, backups, application startup and regression tests are covered | Open |
| O36 | Implementation workflow | 11 | Scoped integration, documentation, CI, recovery testing and reviewed merge | Open |
| O37 | Overall expectations | 11 | The system has usable local workflows | Open |
| N1 | AI navigation | 10 | Reported UI issue | Open |
| N2 | Coverage comparison | 6 | Reported UI issue | Open |
| N3 | Chat results | 10 | Reported UI issue | Open |
| N4 | Discovery | 8 | Reported UI issue | Open |
| N5 | Guide controls | 10 | Reported UI issue | Open |
| N6 | Scoped titles | 5 | Reported UI issue | Open |
| N7 | Settings guide | 10 | Reported UI issue | Open |
| N8 | Personal recommendations | 8 | Reported UI issue | Open |
| N9 | Analytics | 8 | Reported UI issue | Open |
| N10 | Bulk review | 6 | Reported UI issue | Open |
| N11 | Source linking | 6 | Reported UI issue | Open |
| N12 | Admin wrapping | 10 | Reported UI issue | Open |
| N13 | Profile focus | 10 | Reported UI issue | Open |
| N14 | Privacy links | 10 | Reported UI issue | Open |
| N15 | Tour stability | 10 | Reported UI issue | Open |
| N16 | Personal choice | 5 | Reported UI issue | Open |
| N17 | Usage telemetry | 10 | Reported UI issue | Open |
| N18 | Activity grouping | 10 | Reported UI issue | Open |
| N19 | Result wrapping | 10 | Reported UI issue | Open |
| N20 | Artwork overrides | 10 | Reported UI issue | Open |
| N21 | Attribution | 10 | Reported UI issue | Open |
| N22 | Source controls | 6 | Reported UI issue | Open |
| N23 | Cases and graph | 7 | Extension requested | Open |
| N24 | Reading DNA | 8 | Extension requested | Open |
| N25 | Reading tools | 8 | Extension requested | Open |
| N26 | Chat and memory | 5 | Extension requested | Open |
| N27 | Model registry and quotas | 3 | Extension requested | Open |
| N28 | Separate voices | 9 | Extension requested | Open |
| N29 | Natural language | 9 | Extension requested | Open |
| N30a | Forwarding and sessions | 9 | Extension requested | Open |
| N30b | Chapter finder | 9 | Extension requested | Open |
| N31 | Alerts and bundles | 9 | Extension requested | Open |
| N32 | Recommendations and feedback | 9 | Extension requested | Open |
| N33 | Optional challenges and roulette | 9 | Extension requested | Open |
| N34 | Professor handoff | 9 | Extension requested | Open |
| N35 | Dashboard | 9 | Extension requested | Open |
| N36 | Admin reports | 9 | Extension requested | Open |
| N37 | Telegram inference | 9 | Extension requested | Open |
