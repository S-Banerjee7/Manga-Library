# Project Moriarty · V27 development handoff

**Unreleased.** The last recorded deployment is V26. This branch starts at main `0b2f5e2` and preserves the [synthetic lab](MORIARTY_LAB.md) from `063b6c6`. The original experiment was one commit ahead and 19 behind. Its tests remain isolated. See [verification](../TESTING.md), [release history](../CHANGELOG.md) and [deployment state](../DEVELOPMENT_STATUS.md) before continuing.

For readers start with [Using Moriarty](../GUIDE.md#using-moriarty). For operators use [configuration](CONFIGURATION.md#moriarty-ranking), [deployment](../RENDER.md) and [recovery](../BACKUP_AND_RECOVERY.md#v27-moriarty). For the HTTP contract use [the API guide](../API_DOCUMENTATION.md).

## What works in this branch

| Surface | Implemented | Boundary |
| --- | --- | --- |
| Assistant | Local intent matching, short follow-ups, navigation hints, recent shelf subsets, basic stats and collection proposals | No general-purpose generation or unrestricted tools |
| Search | Scores up to 600 recent unbanned records by title, alias, fuzzy name, format, publication, genres, tags, author and short description. Returns up to eight. | Coverage depends on stored metadata. An explicit external request can reorder multi-result theme searches. No invented links. |
| For You | Reads up to five candidates from the existing eligible batch with its reasons | No change to the feed ranker or Lily |
| Trending | Explains Global and Local evidence. Taste is available from the shared edition preview. | No inferred popularity causes, changes to chart positions or background inference |
| Taste Analysis | On demand for unlinked editions, using the authenticated reader’s local ranking profile | Spoiler-free estimate. No external model. The result lives in the open preview. |
| Match Review | Detects ambiguous, repeated and non-whole evidence in batches. Optional external priority ordering. Existing 12-item review, pause, manual selection and confirmation remain. | Review order cannot select a match. Personal entries belong to their reader. |
| Catalogue and sources | Admin view of up to 24 recent editions missing cover, synopsis or format or showing a source problem. Follow through to Source Manager. | Read-only inspection. No automatic shared edits, merges or invented artwork. |
| Chapters | Preserves verified direct URLs and raw labels. Rejects conflicting supplemental destinations, including padded aliases. | No guessed offsets. Existing series and manual fallback remain. No durable per-chapter evidence registry yet. |
| History | Tracked link batches and confirmed additions to existing collections. Undo one, selected or eligible groups. | Only actions in these two workflows. Independent manual edits and old receipts keep their existing rules. |

## Responsibility and data flow

Inside `backend/src/main/java/com/mangavault`, Spring Security and Owner resolve the actor. The role gate for `/api/admin/**` stays authoritative. `moriarty/Governance` intersects global controls with the account preference. New readers inherit assistance and personal analysis when enabled. External permission starts false and is revoked on opt-out. Admin access does not grant access to another reader’s chat or proposals.

`Moriarty` routes guidance and authorized reads. `Insights` shares the Ranking profile without changing its eligibility rules. `Actions` coordinates Library, Shelves, MatchAssist and Matches inside transactions. The assistant has no provider-callable write tool. The website stores six exchanges in component memory and clears them on close, reset or a 15-minute conversation timeout. Short follow-ups append a supported format or completion filter to the previous query. This is limited context. No persistent transcript, embeddings or model training are involved.

`frontend/src/Moriarty.tsx` owns the dialog, guide, taste and settings. `MoriartyAdmin.tsx` exposes the control centre. `Professor.tsx` implements the approved A5 monocled book-owl in silver, obsidian and emerald. Keep Lily’s art and warm, knowledgeable phrasing separate from Moriarty’s composed, pragmatic observations. Use `common/Characters` for purposeful character replies only. Avoid incidental lore, rivalry jokes and personality in security notices. No character data belongs in analysis prompts.

### Percentage and uncertainty

Existing Ranking signals include favourites, feedback, ratings, completion and negative evidence from Dropped. Match shared nonzero labels by field. Give author matches weight 1.4, genre and tag matches 1 and format 0.25, divided by the square root of the field’s distinct label count. Each contribution is weight times tanh of affinity divided by three inside the tanh. Divide the signed sum by total matched weight plus 0.6, scale by 50 and add 50. Round only at the end. Two non-format matches are required. Five or more give a broader evidence label. These counts measure overlap, not independent observations. The estimate is uncalibrated and sparse metadata can bias it.

### Prompts and limits

`Prompts` separates search.v1 (theme relevance) from review.v1 (human review priority). Build only bounded sets of enum categories and zero-based slots. External search receives recognized themes and formats. Review receives match and numbering flags. Categories may reveal interests. Keep questions, titles, chapter values, notes, account IDs, chat history, source text and credentials outside the payload. The separate catalogue adapters still have their own [sharing rules](../PROVIDERS.md).

`Router` accepts only a complete unique permutation of 2–12 positions. It never interprets model prose, links or tool calls. One interactive request can attempt each enabled provider once within a seven-second wait budget. Each attempt waits up to four seconds, requests up to 384 output tokens and reads at most 16 KiB. One active attempt per provider, two total. No redirects, background queue, heartbeat or resident model. Failure, invalid ordering, missed consent or exhaustion returns local order. A failed provider cools down for at least 90 seconds with longer delays for numeric Retry-After. Cooldown is in memory and resets on restart. A dispatched call may finish after a switch changes.

Reserve each attempt before dispatch under the control-row lock, including unsuccessful calls. No database connection is held over the network. UTC-day defaults are four per normal reader and twenty globally, with a separate twenty per provider. The admin bypasses only the individual cap. The control centre accepts 0–100 for the global and reader budgets, including a per-reader override. Limits count attempts, not tokens. The server prunes usage older than seven calendar days on the next accepted reservation. The admin sees totals by reader, provider and task without raw content. No production file counters or automatic quota resets by staff.

## Provider review

Reviewed public documentation on 29 December 2026. Provider availability, pricing and consent are independent checks. No live plan, credential, retention setting or output quality has been verified. Keep provider switches off until account-specific review. If a plan can incur charges, do not configure it.

| Candidate | Decision and primary references |
| --- | --- |
| Groq | Fixed [chat endpoint](https://console.groq.com/docs/api-reference), restricted model list. Recheck [free plan limits](https://console.groq.com/docs/rate-limits), [data controls](https://console.groq.com/docs/your-data) and applicable service and model terms. Require a non-billable organization and zero retention. |
| OpenRouter | Fixed chat endpoint with an explicit [free variant](https://openrouter.ai/docs/guides/routing/model-variants/free), zero price ceilings, data collection denied, zero retention required and upstream fallback disabled. Verify [routing](https://openrouter.ai/docs/guides/routing/provider-selection), [limits](https://openrouter.ai/docs/api/reference/limits), [retention exceptions](https://openrouter.ai/docs/guides/features/zdr) and [terms](https://openrouter.ai/terms). A model may have no eligible endpoint. |
| Cloudflare Workers AI | Evaluated only. Its [compute allowance](https://developers.cloudflare.com/workers-ai/platform/pricing/) needs a separate spend check. Review [data use](https://developers.cloudflare.com/workers-ai/platform/data-usage/) and model licensing before an adapter. |

## Approval and recovery

The ordinary match system issues short-lived tokens for reviewed editions. The server resolves every token for the current owner and rechecks edition identity, conflicts and revision before linking. Collection proposals include an existing shelf and selected entry revisions. Reject stale or duplicate selections. Each approved row stores the actor, entry, batch, time, expected revision and added membership or link target. The previous link state stays in prior_matches. History shows the newest 120 rows. Undo locks rows in order and checks the exact post-change revision and relationship. One stale selection aborts the transaction. A reader can still undo after disabling Moriarty. Removing entries removes their action rows. Undo never removes shared catalogue records.

The V27 migration adds four InnoDB tables. The snapshot inventory guard checks all four. Reader history and preferences stay out of personal JSON. Restore into a separate schema and recheck consent before any external work. See [V27 recovery](../BACKUP_AND_RECOVERY.md#v27-moriarty).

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

1. Extend the verified-source pipeline with edition-scoped mapping evidence, missing versus unresolved states, authorized offset proposals, language checks and reuse of confirmed corrections. Keep raw decimal and special labels.
2. Add curated catalogue cases with evidence, staff approval, selective reversal and cleanup. Test metadata conflicts and re-edits before introducing any shared mutation. Add reader feedback and relevance benchmarks for sparse shelves, Trending and For You.
3. Validate real adapters only with separate authorization, approved synthetic prompts and enforced spend controls. Measure latency, failure rates, provider resets, token costs and cancellation. Improve routing by capability and health. Add bounded background work only with an interactive reserve.
4. Evaluate an independently hosted Ollama or llama.cpp endpoint behind the same boundary. Keep inference outside the small web container. Later let Lily share approved knowledge tools under her own persona, permissions and Telegram lifecycle. Preserve her commands when Moriarty is off.
5. At each milestone synchronize the reader guide, architecture, configuration examples, OpenAPI, privacy text, operations, testing evidence, changelog and handoff. Record the tested commit, remaining gaps and actual deployment separately.
