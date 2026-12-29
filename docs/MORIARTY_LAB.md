# Moriarty · development laboratory

The original lab started on the reader-experience tree at 2113fff. These tests are preserved separately from the [V28 application code](MORIARTY.md). The prototype lives exclusively in the Java test source set. No application registration, credentials, network adapter, scheduled tasks, export, schema change or live deployment is part of this experiment. Never put provider keys in a fixture. No second service is required.

From the repository root with Java 25 and Maven, run the following command.

```sh
mvn -B -ntp -s backend/build-settings.xml -f backend/pom.xml -Dtest=MoriartyLabTest test
```

The tests supply synthetic candidates and fake adapters. The JUnit temporary directory is private test storage. A durable counter file is reopened within the test and removed on teardown. A daily UTC counter records attempts before dispatch and charges failed attempts too. One writer at a time reserves global, provider, model, user and workload capacity. Background work cannot use the interactive reserve. File locking and atomic replacement are designed for this single-host experiment only. Missing storage, invalid counters, blocked pricing and model failures must fall back to ordinary results. Never store this ledger on an ephemeral host as a production budget.

## Boundaries and decisions

Ranking already weights tags, genres, authors, formats and explicit reader signals. RecommendationProvider.batch remains authoritative for eligibility and exclusions. Use its prefiltered result once per session. Pass only temporary indexes and restricted format categories to the fake reranker. Accept an exact permutation or keep the baseline. Store the result for the session, page the snapshot, and reject another reader. Future real sessions need expiry, preference and catalogue invalidation, and a new snapshot when filters change. This experiment does not change website or Telegram ranking.

The policy selects ordered, enabled and capable models only. The free label is simulated. Before adding any real adapter require verified prices with expiry, opt-in external processing, administrator authorization, operator-managed credentials, a strict outbound allowlist, bounded responses and a local-only option. Refuse unknown pricing. Use a transactional durable service for cross-process limits, tokens including reasoning and tool usage, provider reset windows, rolling rate limits, and feature budgets. Use one in-process client with bounded concurrency before considering a separate inference server. Never run a large model inside the small web container.

A later admin panel should offer a master switch, provider status, independent test configuration, consent scope, spending disabled by default, usage summaries, cancellation, cooldown and audit without prompts or addresses. Resolve identities from authenticated sessions. Keep memory off by default. No model receives database access, reader secrets or authority to execute tools. Consider read-only catalogue queries and explanations after ranking parity. Writes would require normal validation and confirmation. Keep source credentials and AI credentials separate.

## Next evidence

Compare stable baseline and candidate results on synthetic relevance labels, top-k hits, distinct authors and formats, forbidden IDs, duplicates and pagination. Record cold and warm latency, peak memory and failure fallback for five readers. A forced permutation demonstrates mechanics only. It establishes no recommendation benefit or real provider availability. Before integration, rebase onto a reviewed release, rerun the complete suite with disposable databases, rehearse restore, review opt-in controls and obtain separate approval for real traffic, integration, tour changes and deployment.
