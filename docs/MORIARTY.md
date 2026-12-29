# Project Moriarty · V28 development handoff

**Unreleased.** The last recorded deployment is V26. This branch starts at main `0b2f5e2` and preserves the [synthetic lab](MORIARTY_LAB.md) from `063b6c6`. The original experiment was one commit ahead and 19 behind. Its tests remain isolated. See [verification](../TESTING.md), [release history](../CHANGELOG.md) and [deployment state](../DEVELOPMENT_STATUS.md) before continuing.

For readers start with [Using Moriarty](../GUIDE.md#using-moriarty). For operators use [configuration](CONFIGURATION.md#moriarty-ranking), [deployment](../RENDER.md) and [recovery](../BACKUP_AND_RECOVERY.md#v28-moriarty). For the HTTP contract use [the API guide](../API_DOCUMENTATION.md).

## Brief audit · 30 December 2026

Numbers refer to the 37 sections of the original brief. Live provider and release verification remain separate from implementation.

| Sections | Implemented | Limits and remaining work |
| --- | --- | --- |
| 1–4, 6–7 · architecture | Spring services, local tools, bounded model ranking and offline order. | Escalation supports structured orderings. No unrestricted generated dialogue. Production resource use is unmeasured. |
| 5, 21–22 · integration | Two opt-in adapters, three prompt profiles, reservation, validation and fallback. | Live accounts, billing controls, retention, quality and failover need verification. Cloudflare is an evaluation. |
| 8 · search | Scores up to 600 unbanned editions, prioritizing exact names. Checks aliases, format, publication, genre, tags, author and plot. Supports romance exclusions and some theme synonyms. | Up to eight results. Incomplete metadata and unusual wording limit recall. My library adds personal filters on top of the existing search service. Source search remains deterministic. |
| 9–10 · matches | Twelve-entry scans, pause and resume, duplicate checks, alias evidence, concern groups, alternative choices, optional review ordering, confirmation and undo. | Skipping leaves entries unresolved. A title alone cannot verify translations or season resets. Linking stays owner-scoped. |
| 11–12 · chapters and sources | [English evidence](READING_AND_SOURCES.md#saved-english-chapter-evidence), raw labels, primary links, conflict suppression, source status, coverage and shift clues. | Some sources expose only series pages. No inferred offsets, unknown-language guarantees or cross-edition reuse. |
| 13–14, 29 · catalogue | [Case Files](OPERATIONS.md#shared-catalogue-corrections) flags possible duplicates, spacing, missing fields, source failures, count and mapping conflicts. Reviewed values survive refresh. | Changes use existing aliases, spacing and eligible refresh values. No automatic merges, subjective image assessment or cross-edition correction transfer. |
| 15–16 · discovery | My picks sorts the eligible For You shortlist by fit and spreads creators. Trending summarizes up to 60 visible titles on request. | Repeated genre counts describe the selection. No inferred popularity causes or chart edits. Fit threshold 60, four matches maximum. |
| 17 · Taste Analysis | Local percentage, evidence, reservations and confidence for unlinked editions. | The open preview reuses results. Reopen after preference changes. Feedback uses ordinary For You reactions. |
| 18–19, 23–24 · assistance | Route hints, exact comparisons, related candidates, follow-ups, unread titles, indexed catch-up, counts, picks and confirmed collection additions. Reader controls and contextual buttons. | Bounded intents and local facts. No persistent transcript or arbitrary preference edits. Comparisons need unambiguous records. |
| 20, 34 · opportunities | Shared knowledge and ranking services remain independent. Lily retains commands and welcome scenes. | Expanded Telegram intelligence and self-hosted inference remain future work. |
| 25–28 · governance | Master and feature controls, reserve, reset credits, cancellation, diagnostics, cached results, approvals and guarded undo. | No background model workers. One configured model per provider. Attempts approximate cost. Cancellation cannot recall dispatched requests. |
| 30–33 · identity | A5 Professor, separate voices, compact taste control, replayable guide and reduced motion. | Reserve lore for direct requests. Keep normal introductions free of biography. |
| 35–37 · continuity | [Verification](../TESTING.md), [release procedure](RELEASE.md), [recovery](../BACKUP_AND_RECOVERY.md#v28-moriarty), [contract](openapi.json) and [changelog](../CHANGELOG.md). | Synthetic checks do not establish production readiness. |

## Responsibility and data flow

Inside `backend/src/main/java/com/mangavault`, Spring Security and Owner resolve the actor. The role gate for `/api/admin/**` stays authoritative. `moriarty/Governance` intersects global controls with the account preference. New readers inherit assistance and personal analysis when enabled. External permission starts false and is revoked on opt-out. Admin access does not grant access to another reader’s chat or proposals.

`Moriarty` routes guidance and authorized reads. `Insights` shares the Ranking profile without changing its eligibility rules. `Actions` coordinates Library, Shelves, MatchAssist and Matches inside transactions. The assistant has no provider-callable write tool. The website stores six exchanges in component memory and clears them on close, reset or a 15-minute conversation timeout. Short follow-ups append a supported format or completion filter to the previous query or compare the first two results. This is limited context. No persistent transcript, embeddings or model training are involved.

`frontend/src/Moriarty.tsx` owns the dialog, guide, taste and settings. `MoriartyAdmin.tsx` exposes the control centre. `Professor.tsx` implements the approved A5 monocled book-owl in silver, obsidian and emerald. Keep Lily’s warm, graceful, welcoming and knowledgeable voice separate from Moriarty’s analytical, composed and pragmatic observations. Let his mystery and occasional wit stay understated. Use `common/Characters` for purposeful character replies only. Avoid incidental lore, rivalry jokes and personality in security notices. No character data belongs in analysis prompts.

### Percentage and uncertainty

Existing Ranking signals include favourites, feedback, ratings, completion and negative evidence from Dropped. Match shared nonzero labels by field. Give author matches weight 1.4, genre and tag matches 1 and format 0.25, divided by the square root of the field’s distinct label count. Each contribution is weight times tanh of affinity divided by three inside the tanh. Divide the signed sum by total matched weight plus 0.6, scale by 50 and add 50. Round only at the end. Two non-format matches are required. Five or more give a broader evidence label. These counts measure overlap, not independent observations. The estimate is uncalibrated and sparse metadata can bias it.

### Prompts and limits

`Prompts` separates search.v1 (theme relevance), picks.v1 (diversity among eligible suggestions) and review.v1 (human review priority). Build only bounded sets of enum categories and zero-based slots. External search and picks ranking receive recognized themes and formats. Locally selected candidate categories can imply interests. Review receives match and numbering flags. Categories may reveal interests. Keep questions, titles, chapter values, notes, account IDs, chat history, source text and credentials outside the payload. The separate catalogue adapters still have their own [sharing rules](../PROVIDERS.md).

`Router` accepts only a complete unique permutation of 2–12 positions. It never interprets model prose, links or tool calls. One interactive request can attempt each enabled provider once within a seven-second wait budget. Each attempt waits up to four seconds, requests up to 384 output tokens and reads at most 16 KiB. One active attempt per provider, two total. No redirects, background queue, heartbeat or resident model. Failure, invalid ordering, missed consent or exhaustion returns local order. A failed provider cools down for at least 90 seconds with longer delays for numeric Retry-After. Cooldown is in memory and resets on restart. A dispatched call may finish after a switch changes. A failure or previous latency above 2.5 seconds lowers route preference. Up to 60 validated orderings are cached in memory for ten minutes by actor, task and exact ordered category input. Saving controls or cancelling clears this cache.

Reserve each attempt before dispatch under the control-row lock, including unsuccessful calls. No database connection is held over the network. UTC-day defaults are four per normal reader and twenty globally, with a separate twenty per provider. The admin bypasses only the individual cap. The control centre accepts 0–100 for the global and reader budgets, including a per-reader override. Limits count attempts, not tokens. The server prunes usage older than seven calendar days on the next accepted reservation. The admin sees totals by reader, provider and task without raw content. Administrators can credit personal attempts without changing provider or global totals. Review reserves reduce combined search and picks capacity. See the [budget example](CONFIGURATION.md#budget-example).

## Provider review

Reviewed public documentation on 29 December 2026. Provider availability, pricing and consent are independent checks. No live plan, credential, retention setting or output quality has been verified. Keep provider switches off until account-specific review. If a plan can incur charges, do not configure it.

| Candidate | Decision and primary references |
| --- | --- |
| Groq | Fixed [chat endpoint](https://console.groq.com/docs/api-reference), restricted model list. Recheck [free plan limits](https://console.groq.com/docs/rate-limits), [data controls](https://console.groq.com/docs/your-data) and applicable service and model terms. Require a non-billable organization and zero retention. |
| OpenRouter | Fixed chat endpoint with an explicit [free variant](https://openrouter.ai/docs/guides/routing/model-variants/free), zero price ceilings, data collection denied, zero retention required and upstream fallback disabled. Verify [routing](https://openrouter.ai/docs/guides/routing/provider-selection), [limits](https://openrouter.ai/docs/api/reference/limits), [retention exceptions](https://openrouter.ai/docs/guides/features/zdr) and [terms](https://openrouter.ai/terms). A model may have no eligible endpoint. |
| Cloudflare Workers AI | Evaluated only. Its [compute allowance](https://developers.cloudflare.com/workers-ai/platform/pricing/) needs a separate spend check. Review [data use](https://developers.cloudflare.com/workers-ai/platform/data-usage/) and model licensing before an adapter. |

## Approval and recovery

The ordinary match system issues short-lived tokens for reviewed editions. The server resolves every token for the current owner and rechecks edition identity, conflicts and revision before linking. Collection proposals include an existing shelf and selected entry revisions. Reject stale or duplicate selections. Each approved row stores the actor, entry, batch, time, expected revision and added membership or link target. The previous link state stays in prior_matches. History shows the newest 120 rows. Undo locks rows in order and checks the exact post-change revision and relationship. One stale selection aborts the transaction. A reader can still undo after disabling Moriarty. Removing entries removes their action rows. Undo never removes shared catalogue records.

CaseFiles offers expire after 15 minutes or eviction from a 240-entry process cache. The server accepts only its own offers and locks editions in sorted order. A batch is atomic. A dismissal applies to an evidence fingerprint. Corrections retain previous and accepted values, original pin state, actor, time, reason and batch. Fields use bits 1, 2, 4, 8, 16 and 32 for title, aliases, genres, tags, synopsis and cover. Keep these synchronized with Catalogue.write. Newer active corrections or differing values block undo.

The V27 migration adds four InnoDB tables. V28 adds shared action and chapter evidence tables plus pin, credit and reserve columns. The snapshot inventory guard checks all six tables. Reader history and preferences stay out of personal JSON. Restore into a separate schema and recheck consent before any external work. See [V28 recovery](../BACKUP_AND_RECOVERY.md#v28-moriarty).

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Sidebar missing | Admin master and guide switches, reader preference and a fresh session. Reopen Settings after a change. |
| No taste score | Check personal analysis, linked status, edition availability and shared non-format evidence. |
| Search stays local | Check explicit request, consent, recognizable categories, number of candidates, model approval date, free-only account, cooldown and remaining limits. Local fallback is expected. |
| Confirmation rejected | Refresh the title and scan again. A prior revision, changed target, expired approval or existing membership can invalidate a proposal. |
| Undo unavailable | Check current membership, match and newer edits. Preserve newer work and review manually. |
| Migration stops | Keep the writer offline. Check the UTC default, TLS, grants, independent backup and inventory in the recovery guide. |

## Next milestones

1. Benchmark relevance, source coverage, memory and query cost at realistic catalogue sizes. Check sparse metadata and ambiguous names with synthetic fixtures.
2. Add guided resolution of conflicting chapter IDs with authoritative evidence. Explore explicit edition relationships, richer recommendations and additional conversational intents. Preserve review for consequential changes.
3. Validate real adapters only with separate authorization, approved synthetic prompts and enforced spend controls. Measure latency, failure rates, provider resets, token costs and cancellation. Improve routing by capability and health. Add bounded background work only with an interactive reserve.
4. Evaluate an independently hosted Ollama or llama.cpp endpoint behind the same boundary. Keep inference outside the small web container. Later let Lily share approved knowledge tools under her own persona, permissions and Telegram lifecycle. Preserve her commands when Moriarty is off.
5. At each milestone synchronize the reader guide, architecture, configuration examples, OpenAPI, privacy text, operations, testing evidence, changelog and handoff. Record the tested commit, remaining gaps and actual deployment separately.
