# Moriarty and Lily · V29 development

See [coverage and limits](INTELLIGENCE.md), [setup](CONFIGURATION.md#moriarty-ranking) and [recovery](../BACKUP_AND_RECOVERY.md). The deployed V28 baseline is separate from this candidate.

## Responsibility and data flow

The library owns permissions, catalogue facts and changes. Moriarty ranks supplied evidence and offers analysis. Lily handles Telegram commands, previews and conversational handoffs. Turning assistance off leaves ordinary library operations available. Lily is welcoming and Moriarty is analytical. Their fictional birthdays are 17 and 30 December 2026 respectively.

### Percentage and uncertainty

A compatibility percentage is an estimate of fit. It cannot establish identity, availability or a correct chapter. Review format, edition and source evidence. A missing chapter ID or disagreement needs a human check.

### Prompts and limits

Versioned prompts restrict model choices to supplied candidates. Private results can be reused briefly per actor. The website keeps a rolling window in tab storage scoped to the current session, subject and preference. Closing the panel preserves it. The defaults are 20 exchanges and 120 idle minutes, configurable within 1–40 and 5–720. Follow-ups can draw on three recent questions, an older search and up to eight result IDs. Explicit title questions start a separate scope. The comparison panel reads supplied genres and retrieves personal fit on request. Session planning uses only listed whole-number gaps and never writes progress. Clear starts over. This is not permanent chat storage.

## Provider review

These are disabled seed candidates. Public listing, permission to use a particular account and a successful authenticated answer are three different checks. No route has a verified live inference result in this development run. No automatic replacement was made.

| Adapter | Candidate IDs | Evidence and decision |
|---|---|---|
| Groq | `openai/gpt-oss-120b`, `qwen/qwen3.8-27b`, `openai/gpt-oss-20b` | Public documentation leads only. Refresh with the actual account. |
| OpenRouter | `nvidia/nemotron-3.5-super-vl:free`, `nvidia/nemotron-3-ultra-550b-a55b:free`, `nvidia/nemotron-3.5-lightning:free`, `google/gemma-4-31b-it:free`, `google/gemma-4-26b-a4b-it:free` | Public catalogue candidates. No verified zero-retention endpoint or capacity for these credentials. |
| Cloudflare | `@cf/zai-org/glm-4.7-flash`, `@cf/google/gemma-4-26b-a4b-it`, `@cf/openai/gpt-oss-120b` | Optional. Leave disabled unless the specific model is available, non-billable and meets retention requirements. |

OpenRouter alternatives `z-ai/glm-5.3:free` and `nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free` were not activated. A public catalogue entry alone is insufficient. Automatic selectors, unbounded costs and arbitrary inference hosts are excluded.

| Provider | Review before use |
|---|---|
| Groq | Fixed [chat endpoint](https://console.groq.com/docs/api-reference), reviewed model IDs. Recheck [free plan limits](https://console.groq.com/docs/rate-limits), [data controls](https://console.groq.com/docs/your-data) and applicable service and model terms. Require a non-billable organization and zero retention. |
| OpenRouter | Fixed chat endpoint with an explicit [free variant](https://openrouter.ai/docs/guides/routing/model-variants/free), zero price ceilings, data collection denied, zero retention required and upstream fallback disabled. Verify [routing](https://openrouter.ai/docs/guides/routing/provider-selection), [limits](https://openrouter.ai/docs/api/reference/limits), [retention exceptions](https://openrouter.ai/docs/guides/features/zdr) and [terms](https://openrouter.ai/terms). A model may have no eligible endpoint. |
| Cloudflare Workers AI | Optional route, disabled by default. Check the [compute allowance](https://developers.cloudflare.com/workers-ai/platform/pricing/), [data use](https://developers.cloudflare.com/workers-ai/platform/data-usage/), free plan and model licences before enabling it. |

## Approval and recovery

The default Maximum mode weights task fit and priority. Dynamic also penalizes recent failures and latency, Hybrid reduces that penalty and Static skips it. These are local scores. Neither resets nor native balances are inferred from provider dashboards. Two calls can be active, at most one per provider, with bounded attempts and cooldowns. After a failed model, independent providers get priority before an eligible alternate at the same provider. Provider-wide cooldowns still block sibling models. Local results remain available. No external background retraining runs.

Untouched installation defaults become 1,000 personal and 5,000 shared daily attempts. Existing custom limits persist. Day boundaries are UTC. Retries count toward shared limits, unsuccessful calls are credited back for reader limits, and administrators still share global and route limits. Reserve capacity for review. A zero route ceiling inherits shared limits. Treat dashboard quotas as additional limits. Diagnostics show today or seven UTC days of observed calls, outcomes, average latency and available token counts. Unknown usage is not evidence of zero cost.

Changes require a preview, authorization and a current revision. Use Settings → Moriarty → Action history for eligible reversals. Review catalogue corrections separately as an administrator. A stale record requires a new review.

## Troubleshooting

Refresh the provider catalogue after an ID change. Retire the old row, register its replacement and repeat eligibility and sample checks. Changing protocol, model output format or destination host requires an adapter and tests. For a missing chapter, check the edition and public source link before remapping. Keep ambiguous labels unresolved. An unsupported site needs a reviewed adapter or an existing compatible template, never a guessed URL.

## Next milestones

See [open work and test evidence](INTELLIGENCE.md). Native balance sync, automatic model repair, full catalogue graph, durable batch jobs and conversational quality measurements remain outstanding.
