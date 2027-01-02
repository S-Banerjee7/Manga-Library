# Verification report

## V34 source selection checks

Run 53292345744 reached both stacked undo assertions and then rejected stale revision 9 in the following clarification. The test now supplies 11 after two additional mutations. The revision guard is unchanged.

Check DestinationsTest and DatabaseTest.editionDefaultsAndPersonalChoicesAreIndependent for personal precedence, wrong languages, unavailable providers, same-label conflicts, stale writes, permission boundaries, delivery links and personal restore. Run the browser fixture for a blocked supplemental substitution at 360 and 1280 pixels. UpgradeTest now includes a V33 starting point and checks that old entries inherit no new preferences. All fixtures are offline. A fixture pass does not establish live provider accuracy.

## PR 21 · C1.13–16 follow-up

[Run 53252843021](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53252843021) on 0455d0e6 passed 164 backend and 23 frontend tests. Browser results were 27 passed, two skipped and one sign-in timeout before the dated correction test. The HTTP status was unavailable. The disposable fixture now checks login status and waits one nginx slot only on 429. The dashboard assertion and production throttling remain intact. Check DatabaseTest.datedReportsKeepEarlierDaysAndUndoAcrossChannels for 4/8/6 → 4/5/6 → 4/3/0 and both undos, including unchanged original dates and receipts. Re-run the workflow to verify.

## Reading integrity draft

[Run 53192921346](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53192921346) passed for 0fc2bc56, tree `300a2c7403980df9d5aab26dc9b5a1d8ccb669a2`, V33. It reported 157 backend tests, 23 frontend tests and 26 browser passes with two skips. This predates the multi-day selection tests. For that change, verify that 4, 8 and 6 become 4, 5 and 0 when the reader selects the middle report and retains five. A single undo must return 4, 8 and 6 on the original dates. Also check zero retained in an independent reread.

[ad139b4c](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53152750105) passed 141 backend and 22 frontend tests plus 24 Chromium cases with 2 skipped. The documentation check covered 27 guides, 57 configuration keys, 146 API paths and V32. This predates V33.

The V33 suite exercises the 81 gross / 51 active regression, rollback to 50, separate reread, synthetic 20–105 boundary, trusted and reported intervals, status checks, stale revisions and visibility. Check the isolated upgrade matrix, the latest workflow and the exact draft revision before relying on results. A scratch JVM check exercised 100 seeds of 100 cursor transitions with stub storage, including ordered and numeric updates and undo. It does not establish database or browser correctness.

V30 exercises native MySQL restart persistence, channel separation and a simulated transport. Check real receipt independently before rollout. See [reading delivery and verification](docs/READING_DELIVERY.md).

## Development · 31 December 2026

V30 on feature/moriarty-2-lily follows the deployed V28 baseline. See [current evidence and outstanding work](docs/INTELLIGENCE.md). Run the frontend build, unit suite and Playwright intelligence and welcome specs, backend tests and isolated recovery matrix. Earlier release records below describe prior candidates.

## Historical record

## V28 integration verification · 30 December 2026

[Switch and source checkpoint e7fc52f](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52682814424) passed 120 Java tests with zero skips, including 11 upgrade cases, plus 14 frontend tests, build, contract checks, browser regression and dependency audit. Chromium passed 19 cases. The clean administrator install runs separately and the live provider scenario is opt-in. [Packaged application 8858fb0](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52683297982) passed isolated MySQL restore, rollback, isolation and administrator checks. The frontend still reports a bundle size advisory. Flyway reports a compatibility notice for MySQL 8.4.

Check the latest revision in Actions before release. New coverage includes account independence, conflicting editions and phone email wrapping. Run Maven verification before Playwright to generate the synthetic messages used by the digest browser test. No real messages are sent. Chromium does not simulate Gmail’s own style changes. Real inference, delivery, provider availability and production readiness require separate evidence.

## Earlier Moriarty V28 checkpoint · 30 December 2026

Implementation [3d3013e](https://github.com/S-Banerjee7/Manga-Library/commit/3d3013e97c6e46781a55a6c501336df3f6ea02f0) has tree `ceb1f56638470fc022b945b9a9cf2e8443920799`. The following results are from isolated development runs across this milestone. See the [brief audit](docs/INTELLIGENCE.md) and [release checklist](docs/RELEASE.md).

| Check | Evidence |
| --- | --- |
| Client | Node 24, 14 tests across six files passed. TypeScript and Vite production build passed. The main bundle still exceeds 500 kB. Tests include uncertain numbering, conflicting links, sparse taste evidence and match groups. |
| Java | Java 25 Maven test run reported 104 tests, 66 passed and 38 skipped without Docker. The five Moriarty unit cases also passed on the final application build. Fake transports exercised malformed order rejection, alternate routing, cooldown, reader cache isolation and local recovery. |
| MySQL | The skipped suites were exercised separately with native loopback MySQL 8.4 in UTC. Disposable copies adapted the container setup. DatabaseTest 23, AccessTest 10, AssistDatabaseTest 1 and RestoreTest 3 passed. DatabaseTest was repeated after adding owner-scoped library search. Verified the 81-count regression, reader isolation, Telegram verification, intentional character replies, quota credits, review reserve, chapter conflict suppression, approval and stale-write protection. |
| Encrypted recovery | UpgradeTest passed isolated archive round trips for V26 → V28, V27 → V28 and V28 → V28, each with 612 synthetic entries. The V28 source included chapter evidence and a shared action. RestoreTest exercised corrupted archives and history preservation. Flyway warns about the tested MySQL range. No hosted recovery point was created or used. |
| Browser | Chromium, reduced motion, synthetic administrator. Sign-in, master activation, alias approval and reversal, birthday reply, conversation clearing, empty unread list, guide skip and opt-out after reload passed. The admin page and dialog fit at 320, 390 and 1320 pixels. Local Trending kept both fixture titles in order after personal highlighting. Taste Analysis displayed supporting evidence. |
| Contract and documentation | 25 guides, 57 configuration keys, 127 API paths and schema V28 passed the checker. Generated OpenAPI matched the disposable Springdoc export after applying the documented schema generator. No former path was removed. |

Remaining release evidence includes Docker packaging and the full browser matrix, historical upgrade sources V18–V25, realistic catalogue performance, current provider account terms, real model quality, live source coverage and delivery. Keep model credentials absent for isolated checks. Production remains outside this evidence.

## Moriarty V27 · development evidence · 29 December 2026

Implementation [bccd695](https://github.com/S-Banerjee7/Manga-Library/commit/bccd695383de55bccd8f19e54c1034fbadd99e99) has tree `aece553b037e7bfb26059406ce7a0af4a4c9bdc6`. This is a development checkpoint. The V26 release evidence below belongs to the prior deployment.

| Check | Result and scope |
| --- | --- |
| Foundation | The five original lab tests passed after porting to main. They use fakes and do not exercise the live transports. |
| Java 25 / MySQL 8.4 | Docker was unavailable. A disposable copy of the test harness supplied native loopback MySQL schemas instead of Testcontainers. The V26 → V27 and V27 → V27 encrypted archive cases passed with 612 synthetic entries each. The first run rejected a non-UTC server default. The repeat used UTC. No hosted archive or live account was accessed. Flyway warns about its tested MySQL range. |
| API and isolation | An earlier 21-case DatabaseTest run passed 20 cases and caught a missing optional external flag in the new case. After correction, the focused rerun passed that case, contract export and four Moriarty unit tests. They cover disabled access, authenticated shelf isolation, a confirmed two-entry collection addition, selective undo after deactivation, newer-edit protection, birthdays, sparse evidence, invalid model orderings and policy expiry. |
| Client | Node 24, 12 tests passed across five files. TypeScript and Vite production build passed. Vite warns about a main bundle over 500 kB. Check transfer cost before rollout. |
| Documentation | The guide checker validated 25 guides, 57 keys, 120 API paths and schema 27. Regeneration from the disposable Springdoc output matched the checked-in contract. |
| Browser | A local Chromium smoke test with reduced motion passed sign-in, admin activation, the dedicated character response, clear, unread lookup, guide skip and opt-out after reload. The dialog and document fit at 320, 390 and 1320 pixels. An initial immediate checkbox assertion ran before the preference save settled. The repeat waited for the response and checked the reloaded state. |
| Release gaps | No full Docker matrix, hosted cutover, live provider or delivery checks, relevance benchmark, provider quota exhaustion trial, production restore or five-reader load run for this tree. The complete browser regression suite remains a release check. |

Run the [release commands](docs/RELEASE.md#review-the-candidate) with Docker to reproduce the official matrix. For focused Java checks use `mvn -B -ntp -s backend/build-settings.xml -f backend/pom.xml -Dtest=MoriartyTest,MoriartyLabTest,DatabaseTest,UpgradeTest test`. Confirm that database cases actually execute.

## Reader interface and Lily follow-up

[Candidate checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52514938021), [PR checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52514996025) and [merged verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52516413612) passed. The tested tree was `3072f0b5e5d04258c21d2ad31c1e324357d7e2f2`. The merge had zero file differences. The merged run passed 99 JVM tests with no skips, nine frontend tests, 19 browser cases, the 110-path API check and the production dependency audit. Two browser cases were gated. The [packaged service](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52516413491) passed the separate clean-install administrator case and 75 mixed requests with five synthetic readers. The live provider case remained off. Local Chromium lacked its executable, so browser evidence comes from CI.

Production startup validated 26 migrations. Flyway warned about its tested MySQL version range and found no pending migration. The Telegram webhook registered and Gmail authorization refreshed. Anonymous browser checks opened the sign-in page, About, Privacy, Terms and robots.txt. Production reader actions, live external chapter coverage, delayed message delivery during maintenance and end-to-end Telegram or Gmail delivery were not exercised.

The frontend unit suite covers invalid URLs, chapter padding, competing destinations and preservation of raw part labels. Run the browser scenarios for releases, welcome and readers in the disposable stack. Verify desktop image selection, replay, both profile dropdowns and separate progress actions. The standalone image uses a second clean MySQL stack for the administrator test.

The JVM suite uses synthetic chats and fixture providers. Check the same-message navigation tests, expired and cross-chat actions, cancellations, role limits, unused feed records and search pagination across provider batches. No real Telegram message or third-party reader session is required. A fixture pass cannot guarantee a live site has a particular chapter.

## V26 · 29 December 2026

[Candidate verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52361399455) and [merged verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52451687993) passed on the same content. Each ran 93 backend tests with no skips, seven frontend tests and 19 Chromium cases. Of the two gated browser cases, the [packaged workflow](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52451688003) ran the clean administrator case separately. The live provider case remained unrun. The production dependency audit reported zero known vulnerabilities. Documentation and the generated contract passed checks for 23 guides, 51 configuration keys and 110 API paths.

Nine isolated MySQL 8.4 archive tests covered V18–26, including a V20 upgrade and a populated V26 restore. Each used synthetic data. Packaged tests verified that a restored personal export retained activity totals and full and partial session counts. The merged package served 75 mixed requests from five disposable accounts with a median of 9.6 ms and a p95 of 16.0 ms on the runner. This sample cannot predict production latency.

The controlled deployment reported a verified pre-upgrade archive, six successful migrations and matching inventory. The health probe passed. These checks do not exercise signed-in production reader workflows or live provider delivery. The earlier hosted connection timeout remains unexplained.

### Earlier candidate evidence

[Intermediate verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/51976808117) on 694318e passed 83 JVM tests, seven client tests and 15 browser cases. Three browser cases failed and two were skipped. The inbox scenario opened Settings instead of the dashboard. Discover expected the old empty selection after leaving Full library, and stopped before cleaning up its shared library. The subsequent edition restore failed with that library still populated. The revised scenarios open the dashboard and verify that Bookmarks returns before clearing it. The final verification above supersedes this intermediate run. The [packaged service](https://github.com/S-Banerjee7/Manga-Library/actions/runs/51976800725) passed on the intermediate revision. Review the final commit’s checks separately.

Live catalogue probes returned Mushoku Tensei for a partial search and cover metadata for Chainsaw Man. A cover fetch returned HTTP 403. Provider image availability remains unverified. Repeated public checks succeeded on warm requests after earlier timeouts and inconsistent robots responses. Repeat from cold before requesting branding review.

Local checks on the candidate passed seven frontend unit tests, the TypeScript and production build, and five focused Chromium scenarios. These included a phone-width public page with scripts disabled, delayed writes, the six-scene tour, resume, replay after completion, a legacy account replay at 375 and 1280 pixels, and the administrator's General inbox link through to the Readers tab. Browser fixtures used synthetic responses. An early legacy fixture returned the wrong shape for a time zone update. The corrected fixture exercises the real response shape. See the pull request for the complete disposable installation run, including replay after Skip and the encrypted restore tests. Viewports are emulated.

The [public verification matrix](docs/RELEASE.md#google-branding-review) covers all eight reported issues. About, Privacy and Terms include public navigation and describe the sender and optional services. Public policy copy omits hosting vendor, database engine and operational configuration while retaining the categories of processing. Earlier anonymous hosted checks returned the pages, verification file and robots.txt on retry, with private library and admin endpoints returning 401. An initial homepage timeout requires a fresh cold-start check. This evidence predates rollout of the candidate.

The encrypted recovery tests use synthetic MySQL databases and a storage fixture. CI uses no production credentials. Hosted migration evidence appears above. Real provider delivery and OAuth acceptance require separate verification. Run [release verification](docs/RELEASE.md) on the approved revision before any production switch.

## V20 · Reading controls

[Restore checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50681203492) at 8866d06 passed 70 Java tests, including both encrypted restore paths. After the visual refinement, seven local frontend tests, the production build and both focused Chromium scenarios passed. The browser checks compare selected and idle backgrounds, borders and shadows, verify green completion in both themes, and distinguish personal status from a finished publication. Outside-library tiles and previews retain two marking controls.

[PR 17 verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50678981631) at 0ba2d89 passed 69 Java tests, 7 frontend tests and 13 browser scenarios. Two separate live-provider and gated admin scenarios were skipped. The production dependency audit reported zero vulnerabilities. The [packaged image](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50678932366) passed on disposable MySQL 8.4.

A repeat Chromium check showed the selected state within two frames during a simulated 420 ms save. Three quick taps persisted the final choice. At 320 to 1440 px, checks covered touch, keyboard, delayed saves, rejected changes, provider failures, duplicate selection and navigation. These were emulated viewports. The release rehearsal now tests encrypted snapshots from both V18 and V19, preserving raw chapters, bookmarks, status and paused chat links. Consult the final PR check for the expanded run.

The initial [branch run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50678225429) passed 69 Java tests on disposable MySQL including the status, inactivity, Telegram confirmation, freeze and release tests. The browser suite encountered a stale V19 expectation after the database correctly reported V20. The assertion now requires V20. See the latest commit checks for the full rerun.

Local Java 25 verification passed 42 tests and skipped 27 Docker-dependent tests. Seven frontend tests passed, including both provider choices. TypeScript and Vite built successfully. Chromium passed the two focused tests in reading.spec.ts with synthetic data, blocked saves, conflict rollback, mobile touch, desktop keyboard, reduced motion, notification persistence and signed-out navigation without JavaScript. The packaged check verifies the public HTML and assets, the ownership file, a protected API and the expected migration. No test uses live mail, Telegram delivery or private backups.

## V19 · 20 December 2026

The [release checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50646968699) passed the Maven verification and frontend build stages. UpgradeTest creates an encrypted V18 snapshot from synthetic data, restores into a second MySQL 8.4 container, applies V19 and compares inventory, dates, chapter labels and edition sources. MaintenanceTest checks the probe and rejection of writes. AccessTest checks diagnostic permissions, CSRF, fixed recipient and throttling with mocked Gmail. The packaged image checks include the public robots file and protected Gmail endpoints. Consult the final commit checks for browser and container results. No hosted archive, private key or real mailbox is part of CI.

[Integrated verification on c0802fb](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50630604760) passed. Java 25 and disposable MySQL ran 65 backend tests with zero skipped. The frontend passed 6 unit tests, TypeScript and the Vite build. Chromium passed 10 browser scenarios. The live-provider and separately gated administrator scenarios were skipped. The production dependency audit reported zero known vulnerabilities.

Coverage includes closing registration before signing in with both identifiers, a reader with no Gmail, automatic versus manual time zones, daylight saving conversion, self-deletion and admin notice, source conflict and status deduplication, offline matching, explicit edition approval, batch rollback and undo, the 360 px published-chapter filter and JPEG export and merge restore. No reader data, production database, live delivery or external archive was used.

[Additional mobile checks on 79e7273](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50631108033) use a Tokyo browser, switch the account to New York, navigate to both calendar views, inspect trends, check protected admin endpoints and jump through saved titles. Refer to the pull request checks for the final tree. A test migration initially exposed an unsafe nondeterministic SQL backfill. V19 uses deterministic IDs for historical rows.

## V18 · 19 December 2026

[PR #13 verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50494172007) passed 55 backend tests, one frontend unit test and 10 browser scenarios. Two browser scenarios were skipped. The production npm audit found no known vulnerabilities.

The disposable tests cover source selection permissions, concurrent settings edits, chart merging, Telegram mode controls, accent isolation and persistence. At 360 px the browser test uses a simulated activity list with real library and catalogue endpoints. It opens a preview, adds the title and verifies that a later click opens the reader's own entry. Live chart responses and Telegram delivery are outside this run.

Deployment verified the encrypted recovery point before applying V18 to V17. Startup completed, the Telegram webhook registered and Gmail authorization refreshed successfully.

## V17 · 19 December 2026

[Final verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50488533942) passed 53 backend tests, one frontend unit test and ten browser scenarios. Two browser scenarios were skipped. The production npm audit found no known vulnerabilities. Sixty simulated library reads had a median of 27 ms and p95 of 165 ms. These measurements exclude live catalogue provider latency.

Startup verified an encrypted recovery point before applying V17. The Gmail authorization refresh and Telegram webhook registration both succeeded. The public verification file and seven-day sign-in option were visible in a signed-out browser. This check did not send a real email or Telegram message. The scheduled backup tests used a simulated storage job.

[Initial Gmail and mobile checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50487684063) passed. Additional tests in PR #12 cover failed registration delivery, multipart messages, session restoration and sign-out, scheduled job claims, bot access and reader permissions. Tests use disposable data. Provider acceptance does not prove inbox placement.

## Glypharyn and Lily · 18 December 2026

The mobile navigation regression also checks that Home displays the G with the drawer closed, the SVG favicon is linked, and the public touch icon decodes to the expected PNG dimensions. When updating branding, inspect both logo variants alongside the login screen.

The [merged release](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50323871577) passed 46 backend tests, one frontend unit test and eight Chromium scenarios. The browser run skipped the separate clean-install administrator scenario and live provider scenario. The production npm dependency audit reported zero known vulnerabilities. Sixty synthetic owner reads across five libraries of 600 entries each had a median of 28 ms and p95 of 181 ms in CI.

During cutover the new service verified TLS, grants and a previous independent archive, then created and verified a fresh V12 archive before applying V13–V16. The seven before-and-after counts matched for accounts, populated display names, avatars, comments, library entries, history and linked chats. This compares counts only. The public health check returned UP, registration was closed, email was enabled and unauthenticated database diagnostics returned 401. The webhook registered and Gmail OAuth refreshed. Message receipt remains untested on live accounts. The restore and destructive retention drills used disposable data.

[Migration and role checks](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50297477289) passed 45 Java tests and eight browser scenarios. The disposable five-way HTTP exercise performed 25 requests on one moderator session with a measured p95 of 21 ms in CI. These measurements do not predict production latency. Tests include a race for the remaining account slots and V12 profile and discussion data migrated and restored into a fresh database. No live secrets were used in CI.

The email suite uses a fake transport and synthetic messages. It checks Gmail aliases, duplicate binding, opt-in filtering and a second pass without duplicate delivery. A five-reader fixture exercises 600 entries per reader. The administrator bot test substitutes the recovery service to exercise status routing, cancellation, confirmation, replay rejection and handoff after commit. Encryption, storage and recovery are tested separately.

A [repeat run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50325511703) failed at moderator reauthentication without reporting the HTTP status. The browser suite shares a single source IP. It now checks for 204 explicitly and waits one nginx refill interval for a single retry only on 429. A 401, 403 or any other unexpected response fails immediately. Production limits are unchanged.

For a release candidate, run the verification workflow with network providers disabled. Confirm sign-in isolation, a denied moderator backup command, inbox controls and desktop/mobile layouts. Test storage corruption and rotation only on a separate backend. Keep production backup validation read-only except for the explicitly requested backup files. Do not test account deletion, posting or recovery against reader data.

## Recovery, alerts and responsive controls · 18 December 2026

The [branch integration run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50131775631) passed 44 Java tests, the frontend unit test and production build, eight Chromium scenarios and the production dependency audit. The log also showed scheduled work trying to use a disposable database during teardown. The [follow-up check](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50132374058) passed the same suite with no shutdown errors after stopping test timers before database removal. It checks backup account visibility in the service and adds recovery assertions for a wrong key, stored hash, artwork and reading origin. A separate local mock checked the Dropbox authorization helper's offline flow with synthetic values.

RestoreTest uses two separate MySQL 8.4 containers and synthetic rows. A concurrent write checks snapshot consistency. The decoded SQL is imported into the second server, the application view is queried and Flyway validates the restored migrations. A memory-backed fake store exercises rotation and corrupted uploads. DatabaseTest covers forwarded small capitals, consent, origin, role checks, alert selection and pagination. Browser checks cover admin monitoring with storage disabled, role restrictions, empty results, outside clicks and notification layout at 360 and 1280 pixels.

These checks use no live reader accounts, Telegram token or Dropbox secrets. They do not prove a provider's TLS, grants, OAuth setup, remaining quota, message delivery or transfer speed. Follow the [manual recovery drill](BACKUP_AND_RECOVERY.md) on a dedicated test installation.

## Inbox, search and linked chats · 17 December 2026

The [implementation check](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50055908795) passed 40 Java tests, the frontend unit test and the production build. Its browser run caught a Telegram preference that did not persist. The follow-up uses optional request fields for action-specific inputs and checks the write response and saved preferences. A separate intermittent chapter editing timeout prompted explicit waits for search results and save controls. Use the final pull request checks for the complete browser and dependency results.

The database suite uses disposable MySQL. It distinguishes unread from chapter zero, tests exact and approximate title matches, checks coverage filters and simulates a lagging feed, recovery and repeated numbers. Telegram tests exercise the two-chat limit, unverified access, stale progress, confirmation, undo, unlinking and synthetic captions and PDF filenames. The browser suite checks the greeting, mobile inbox filters, blank progress, notification selection and denial of administrator endpoints to standard readers. Live Telegram delivery, monthly scheduling over a calendar boundary, third-party reader availability and production speed are outside these automated checks.

## Chapter counts and For You · 17 December 2026

The [implementation run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49892437231) passed the Java verification step. DatabaseTest checks a catalogue total of 412 with a 396–397 release range and a saved position of 411, a lower catalogue number, disabled tracking, format filtering and exclusion of previously shown IDs. The browser tests exercise Fill list, 30 distinct chapter URLs, a higher catalogue badge, appending recommendations and starting over. Provider responses for browser fixtures are simulated. See the pull request checks for the final build and browser results.

## Telegram · 17 December 2026

[Verification on disposable MySQL](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49844052747) passed 35 Java tests, one frontend unit test, the production build, Compose startup, seven browser scenarios and the production dependency audit. Two opt-in scenarios were skipped. A scheduled task logged a database disconnect during test teardown.

DatabaseTest covers link consumption, an unrelated chat, existing library progress, decimal labels, undo, duplicate delivery, stale buttons, confirmed deletion, add, search and unlink. MockMvc checks the disabled webhook and protected pairing routes. These tests use synthetic updates without a Telegram token. For a live smoke test use a dedicated bot and test reader, pair in Settings, add a disposable title, compare /progress with the web page, set a decimal chapter, undo and disconnect.

## Saved editions and per-chapter links

[Disposable verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49834762444) passed 33 Java tests, one frontend unit test, the production build, Compose startup, seven offline Playwright scenarios and the production dependency audit. Two opt-in scenarios were skipped. The test database logged a transaction error at teardown after the assertions. The saved shelf test checks a favorite before and after adding it to the library, a single grid and format filtering. The release scenario checks 30 distinct destinations after saving and reloading a private URL pattern. Parser fixtures cover matching, conflicting identifiers, ambiguous English titles, decimals, ranges and source precedence.

The follow-up adds an English WEBTOON archive fixture with mismatched episode numbers and an unrelated series, plus a simulated MangaUpdates list with one matching English MangaDex chapter. Run the verification workflow for the corresponding commit. No private accounts or production libraries are required. Offline tests cannot establish provider uptime, regional access or coverage of any individual title.

## Collection reading and Discover pagination

[Verification on disposable MySQL](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49824470395) passed 30 Java tests, the production web build, Vitest, seven offline Chromium scenarios and the production dependency audit. Two opt-in scenarios were skipped. The Java test runner logged a shutdown timeout after completion. The expanded scenarios check opening a collection, navigating back from a title, clearing and reselecting a backup, the empty sign-in username, and two non-overlapping cached pages for all four formats. Live provider availability and browser extensions are outside those tests.

For chapter links, run ReleaseTest and the disposable releases browser scenario. The parser fixtures cover a WEBTOON episode whose URL number differs from its display label, the MADNovels feed, MangaDex English IDs and legacy releases without links. The browser scenario uses a simulated feed to verify a new-tab link and separate progress controls.

## Recovery and profile changes · 16 December 2026

[GitHub verification](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49792732221) passed 29 Java tests, Vitest, the production frontend build, Docker Compose, seven offline browser scenarios and the production dependency audit. Tests start with an empty username and explicitly enter the administrator username. Source parsers use offline fixtures. Live access from Render depends on each provider.

[Extended workflow run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49793173817) passed on disposable data. The final Playwright scenario also tests copied chapter rows, collection creation, membership, rename and deletion, merge keeping personal progress, the 100% indicator, refusal of unconfirmed replacement, rollback on an invalid chapter reference, successful replacement, denial of reader-initiated deletion, typed confirmation, deleted account sign-out and quick logout.

## Reader, release-source and hosting checks · 16 December 2026

[Verification run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49777414682) passed 28 Java tests, one Vitest test, the TypeScript and Vite build, Docker Compose startup, seven Playwright scenarios and the production dependency audit. Two opt-in browser scenarios were skipped. The new reader test uses separate contexts, checks invalid and duplicate submissions, and verifies only the newest sign-in survives. Database tests exercise inclusive bounds, unknowns, suffixes, ranges and pagination. Provider parsing uses offline HTML and RSS fixtures. No live coverage guarantee is implied.

[Standalone image check](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49778055348) built the root Dockerfile and ran it on port 10000 with a disposable MySQL 8.4 container, a five-account configuration and a 512 MiB web container limit. Health, the SPA fallback, JavaScript, session state, anonymous rejection and the admin HTTP regression passed. The end-of-run memory sample was 238 MiB. This is not a peak measurement. Local HTTP used a disposable password and disabled secure cookies. Production needs separate HTTPS, TLS and live provider checks. The check runs on Dockerfile or workflow changes and can also be started manually.

## Version 0.6.0

On 16 December 2026 the Vite build, Vitest, HTTP regression, six offline Chromium scenarios and the separate two-account Playwright scenario passed with Java 25 and disposable MySQL 8.4. The latter exercises the reader and administrator views, badges, ban and restore, release ordering and overflow checks from 320 to 1280 CSS pixels. Live catalogue testing was skipped for this change.

Use a separate empty disposable database for each of the following tests. Disable metadata, export its own ADMIN_PASSWORD and run the test only against that instance. The API test requires Python requests. The browser test requires the frontend Playwright installation and Chromium.

```sh
TEST_DISPOSABLE=yes API_PORT=8080 python3 scripts/check_admin.py
cd frontend
TEST_DISPOSABLE=yes TEST_ADMIN=yes TEST_URL=http://127.0.0.1:8088 npx playwright test admin.spec.ts
```

The API scenario verifies server-side role boundaries, comment controls, badge restrictions, session invalidation, rename and password reset. On a separate database, the concurrent Discover test with four readers plus the administrator passed. Java alone peaked around 286 MiB resident memory with a 164 MiB heap and four database connections. This short local test gives no uptime or hosting cost guarantee. No external deployment was used.

## Version 0.5.0

On 16 December 2026 the Vite production build, Vitest and six offline Playwright scenarios passed with Java 25 and disposable native MySQL 8.4. The new 360 px test covers deferral, undo, confirmation, switching format, retaining a decimal position and manual release range, linking by catalogue URL, spoiler controls, activity and page width. The HTTP regression includes separate readers, moderation, cross-edition replies and unauthorized edits. A public catalogue response was also parsed through the Java adapter to check string-valued chapter totals.

The separate live Playwright scenario passed for matching, loading a cover, rating, finding recommendations and adding a title. Two live edition lookups kept the same synthetic fractional position. One returned both a chapter feed and a reported count. The other returned only a reported count. The offline correction test also covers switching the analytics period and following a format link into a filtered library.

The optional single-service cloud Dockerfile and external hosting accounts have not been deployed. The standard Compose workflow is verified separately by GitHub Actions.

## Version 0.4.0

Verified 16 December 2026 on Java 25, native MySQL 8.4 and Chromium with disposable schemas. The native suite passed 21 Java tests with Docker-only cases skipped. The Vite production build, Vitest and HTTP regression passed. Five offline Playwright scenarios passed, including backup restore, keeping saved titles out of the library, explicit add, fractional progress, favorite synchronization and bookmark removal. The live match, image, recommendation and add scenario passed separately.

All four live feeds returned 24 cards with both providers responding. The inspected desktop grid loaded all 24 images. Manual browser automation checked cover previews, shuffle, and mobile widths of 340 and 390 pixels. The repeatable browser test also checks 360 pixels. A separate two-account API check confirmed bookmark and favorite isolation, idempotent add and retention of both marks when provider IDs converge. External coverage varies.

A simultaneous save test found a MySQL lock-order conflict. Discover now takes the catalogue lock first and transfers a favorite only for the linked entry. A synchronized 15-reader test passed with individual fractional progress and varied combinations of bookmarks and favorites. This checks correctness under contention on a test machine. It does not guarantee cloud capacity.

To repeat, use a fresh disposable native server with metadata disabled, no other readers, and Python requests installed. With ADMIN_PASSWORD already exported in the test shell, run `TEST_DISPOSABLE=yes API_PORT=8080 python3 scripts/check_discover.py`. This creates fifteen test accounts. Use a new database for every run.

The combined HTTPS Compose configuration and Caddyfile validated locally. The six container image tags listed Arm64 support when checked. No hosting account, public VM or certificate was provisioned.

## Version 0.3.0

Tested on 16 December 2026 with Java 25, MySQL 8.4 and Chromium against disposable schemas. The native build passed 21 Java tests. Two Testcontainers tests required Docker and were skipped locally. Vitest and the production Vite build passed.

The native HTTP regression checked label weighting, revisions, import conflict handling, progress, rollback, backups and filters. A separate exercise created 15 reader accounts and used 15 concurrent sessions to add the same synthetic title with different progress, read their shelves repeatedly and export. Other owners' entries and release lists were unavailable. Reader requests to the admin account list and catalogue scan were denied. This checks functional isolation on one host. It does not measure production capacity.

A synthetic 600-entry import from the previous backup format received a v3 metadata merge. All 600 progress labels survived unchanged. The 300 provisional matches were visible for review and confirmation removed one flag. A manual feed round trip preserved decimals, order and the latest listed chapter.

The offline Playwright suite exercises title creation, profile pictures, cover uploads, source removal, manual releases, combined search, label editing, list and table views, progress, recovery and mobile navigation. The live scenario checks catalogue lookup, cover rendering, recommendation and add. Responsive inspection covered the library, title, genres, profile, chapter manager and imports at 375 px and desktop details at 1280 px. API checks covered MangaBaka, MangaUpdates and MangaDex with public test series. Results and coverage can change.

## Version 0.2.0

Verified on 15 December 2026 with Java 25, native MySQL 8.4 and Chromium. The desktop package build ran 18 passing Java tests with two Docker tests skipped. Vitest passed and Vite built production assets. All four Playwright scenarios passed, including live provider lookup, JSON recovery and desktop and mobile label editing. The offline suite also passed from the extracted Linux package. The layout was checked at 360, 390 and 1300 pixels.

The V4 upgrade normalized cached genre slugs in an existing MySQL installation. The native HTTP regression passed with a synthetic catalogue. A candidate scored 0 with no overlap, 12 with a matching genre and 26 with a matching genre and tag. A backup round trip kept that score. Clearing the signals returned the score to 0. The tests also checked source inheritance, revisions and filtering. The Spring Batch path scanned a complete local v1 catalogue. Compose configuration validated locally. Docker Engine was unavailable on the native test host.

[GitHub Actions run 49601596230](https://github.com/S-Banerjee7/Manga-Library/actions/runs/49601596230) verified the full container build for commit 580b9e4. All 20 Java tests passed, including both MySQL Testcontainers tests. The frontend tests and build passed. Compose reported MySQL, the backend and the web service healthy. All three offline Playwright tests passed through the web container. The external provider case runs separately in the native suite. The production npm audit reported zero known vulnerabilities at the time of the run.

## Version 0.1.0 baseline

Run on 15 December 2026. The native environment provided Debian 13 on x86-64. It reported an AMD EPYC 9V45, nine logical CPUs available to the process and approximately 9.7 GiB memory. The tests used a disposable local MySQL 8.4.13.1 installation, Zulu Java 25.0.5.1, Maven 3.9.12, Node 24.24, Vite 7.3.8 and Chromium through Playwright. No user library was required.

| Check | Actual result |
| --- | --- |
| Maven clean verify | Build passed. 16 tests passed, including parser variants and Mockito ranking. Two Docker-dependent tests skipped. |
| Flyway and startup | Applied both schema migrations. Tested clean startup and restart with existing data. |
| Frontend | TypeScript and production Vite build passed. Vitest and React Testing Library passed the rating test. npm production audit reported zero known vulnerabilities at check time. |
| Playwright | Three workflows passed in 39.4 seconds on the final Vite run. Desktop import, progress, undo, rating, notes, chapter creation, label change, read status, removal and JSON recovery. Mobile file preview and correction at 390 × 844. Live provider matching, synopsis, rendered JPEG, five-star rating, recommendation and add. |
| Native HTTP regression | Checked unauthenticated access, CSRF, profile, CSV and JSON parsing, case-insensitive duplicates, idempotent reimport, three same-title updates and rollback, stale revision rejection, bulk rating, invalid rating, pause, resume, cancellation and downloads. Passed. |
| Native Nginx | Config syntax passed with native paths and loopback upstream. Served production assets, authenticated in Chromium, loaded the dashboard and verified two remote images. Repeated after Spring Boot restart. |
| Backup | JSON restore into an empty library preserved rating, position, notes, status and history. A separate native mysqldump and mysql import into a fresh schema retained all three test entries and both history records. |
| Catalogue | Live searches returned real results. Solo leveling 121 matched MangaBaka ID 3397. The input 86 12 was parsed correctly and left for manual review. A local 30-record JSONL sample matched Solo Leveling while online requests were disabled. |
| Docker | Compose v2.39.4 config validation passed. Docker Engine was unavailable. No container builds, Compose startup, Compose backup scripts, Testcontainers execution or remote GitHub Actions run were verified. |

The dedicated Browser plugin was unavailable. Playwright used an npm-distributed Chromium executable after the default binary proved unavailable. Browser runs exercised actual Spring Boot REST APIs and MySQL. No mock server or seeded production rows were used.

## Large import

A single run used 10,000 generated titles, 100-row job transactions, a 300 ms worker delay, JDBC batch rewriting, local storage and disabled metadata. Preview took 0.16 seconds, confirmation and staging 0.22 seconds, and total elapsed time including polling was 35.09 seconds. All 10,000 applied, with zero skipped or failed. The median observed retrieval of the first 24 entries was 26.49 ms over 44 HTTP samples during import. One manual change to 120.10 was retained during rollback. The other 9,999 titles were removed.

This measures the local import path, not catalogue enrichment, full browser rendering of a huge file or concurrent multi-user capacity. This run preceded the additional per-row guard for chained rollback. Re-test on the intended hardware before predicting throughput.

## Reproduce

From the project root with Java 25, Maven and Node 24

```sh
mvn -B -ntp -f backend/pom.xml clean verify
cd frontend
npm ci
npm test
npm run build
npm audit --omit=dev
npx playwright install chromium
```

For Playwright start a **fresh, disposable** instance using DEPLOYMENT.md. Export the initial ADMIN_PASSWORD to the test process. Use an empty database so the personal restore branch is exercised. In frontend run

```sh
TEST_DISPOSABLE=yes TEST_URL=http://127.0.0.1:8088 TEST_LIVE=yes npm run e2e
```

For Vite use its URL and port instead. TEST_LIVE=yes requires access to the live metadata service. Omit it for the three offline workflows. Set CHROMIUM_BIN to a local Chromium executable if needed. On Windows use PowerShell environment variables such as `$env:TEST_DISPOSABLE='yes'`. Keep test logs private. Never use an existing personal installation as the test target.

The Python regression and benchmark clients require requests. Install it in a temporary virtual environment. Set ADMIN_PASSWORD and run against separate empty disposable native backends with METADATA_ENABLED=false. API_PORT defaults to 8080. The benchmark uses port 8090 and requires an empty schema.

```sh
TEST_DISPOSABLE=yes API_PORT=8080 python3 scripts/check_api.py
TEST_DISPOSABLE=yes BENCH_PORT=8090 python3 scripts/benchmark.py
```

A Docker daemon enables the two integration tests automatically. The CI workflow runs the offline browser path on a fresh Compose installation. The Docker-specific SQL backup and restore scripts still need a separate recovery drill.

The [access follow-up](https://github.com/S-Banerjee7/Manga-Library/actions/runs/50373398615) passed Maven verification with a mock sender, duplicate send rejection, single-use redemption and the concurrent account cap. Test the mobile settings grid at 360, 412 and 1280 pixels. The browser access test uses simulated delivery and cannot establish Gmail inbox delivery. Telegram paging uses synthetic callbacks.

## Verification and chat privacy · 19 December 2026

AccessTest sends authenticated Settings JSON through Spring MVC with CSRF and a simulated mail provider, then verifies redemption and rejects reuse. DatabaseTest checks anonymous, invalid, paused, blocked, banned and linked chats. The browser suite checks Gmail field visibility, expiry and wordmark proportions on phones and desktop. Live mailbox delivery requires a separate verification request by the reader.

GmailSenderTest intercepts both verification and digest requests offline and decodes their Gmail API messages to check the sender name and configured address.

The Settings browser test checks the short privacy notice, expandable provider details, policy link and mobile width at 360 pixels. The import and chapter tests use the reader-facing labels for confirming a title and setting a chapter link.

### Library exports and reader activity

- JDK 25 Maven test run passed 35 tests locally. Docker was unavailable, so 21 container-dependent tests were skipped locally. PersonalExportTest uses synthetic data to check alphabetical TXT, blank and fractional labels, source links, separate reading and publication fields and spreadsheet escaping.
- Frontend build and three Vitest tests passed. In Chromium against synthetic API responses at 360 and 1366 px, the login visibility control worked and the last of 30 records was reachable without clipping or horizontal overflow for progress, comments and recently updated titles.
- For release verification use the Docker-enabled workflow for MySQL and restore tests. A synthetic restore does not validate the contents of a production archive.

### Assisted matching · 20 December 2026

JDK 25 passed 37 tests locally. The 22 Docker-dependent cases require the GitHub workflow, including a new MySQL 8.4 transaction test with a simulated provider. Matching tests cover intact comma-containing aliases, ambiguous adaptations, format and chapter conflicts, short and numeric names and incomplete results. The frontend build and four Vitest tests passed. Synthetic Chromium checks at 360 and 1366 px verified selection, duplicate exclusion, separate confirmation and batch undo without horizontal overflow. No personal data or live catalogue answers are used as test fixtures.

## Channel and discussion regression checks

Use the disposable MySQL suite. DatabaseTest and DeliveryProbe exercise reply recipients, pagination, self replies, chapter exclusions and channel toggles with fake transports. RestoreTest uses a synthetic schedule and verifies sanitized admin notices. UpgradeTest includes V23. Exercise both screen sizes, disconnect the last chat and try a stale preference revision. Check that shared list choices remain available. Real transport acceptance requires separate opt-in accounts and evidence.

## Reading sessions and source registry

The synthetic upgrade matrix restores separate archives from schemas 18 through 26. Its target case has a paused pass, dated movement and a source revision. Run the workflow against disposable MySQL. The package check covers the admin source lifecycle, reader isolation and independent chapter cursors. The browser suite exercises the phone preview and personal JSON v5 restoration. A green release requires results from the intended commit. Report skipped external tests separately.

The first V25 run passed 87 backend tests and stopped on the API contract check. The next run passed that check and exposed a browser restore rejection of v5. The first V26 package passed in 512 MiB, with a single 248.2 MiB sample. Its browser run reproduced the file-picker issue. These intermediate results do not certify later changes.

The V26 verification at `34061047a293` passed 93 backend tests, seven client tests and 19 browser scenarios. The clean-install admin and live-provider scenarios were skipped in that run. The [subsequent packaged run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/52358226851) exercised the clean administrator scenario separately. It also checked failed replacement rollback, repeated merge, concurrent reread saves, source rollback and the Dropped pause. Five isolated readers issued 75 mixed requests with a 9.6 ms median and 14.7 ms p95. The container peaked at 259.1 MiB of 512 MiB. These measurements are for small test libraries on a hosted runner. They do not predict public capacity or prove live delivery. Recheck the final commit after any further edits.

[Initial V33 run](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53154165887) ran 145 backend tests. One assertion missed a legitimate status event and a saved baseline entered interval recalculation. The follow-up asserts exact history sources for both visibility settings and limits recalculation to credit and correction rows.

The V33 checkpoint 899320bd passed 148 backend and 23 frontend tests in [run 53155654062](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53155654062). The API comparison stopped preview before Chromium. The optional creditToday field belongs on ImportBatch. Batch carries match approval tokens.

### 2 January 2027 · V33

[Run 53189250161](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53189250161) on d941f8d0, tree 7011d6fefcf10db13280ec4faa27475c1d4f62f3, passed 148 Java tests, 23 frontend tests and 25 browser cases. Two browser cases were skipped. The contract check covered 27 guides, 57 configuration keys and 148 API paths. This verifies the import schema fix. It predates correction receipts.

416d89ad adds retained-count and later-source fixtures. The Java 21 harness used the production ledger with stubbed storage and source rows across 200 seeds of 100 numeric or ordered attempts. Random backward moves and undo agreed with the expected active prefix. An eight-unit report retained five and restored eight with and without linked ordering. This exercise does not validate SQL, serialization or HTTP. Additional integration cases exercise Lily, recovery after ID remapping, first-unit rereads and the mobile correction form.

A separate source-reordering regression first retained three units instead of two when C moved before B. With frozen chapter identities the same harness retained two, restored three on undo, then earned one when advancing to D across already counted units. The local merge check also passed 1,000 generated overlaps with added identity conflicts and ordering cycles. See DatabaseTest.reorderedSourceCannotDuplicateOrRepriceVerifiedIdentities for the database case.

C1.12 database regressions exercise a whole undone award (undoCThenSelectDRecreditsCAndDExactlyOnce), a shortened interval (shortenedAwardReleasesOnlyItsReversedSuffix) and a provider-only reorder (reorderedStillActiveChapterCannotEarnAgain). Expected new activity is respectively two, two and one. Each ends with four active verified chapters. The first case also replays D, checks the C and D receipt and undoes it back to B.

### Dated report and inactivity checks

For three separate reports of four, eight and six, reducing the middle count to five leaves 15 credits and the third position. A position correction ending in the middle report leaves nine credits. Verify the daily amounts, original evidence, one undo, invalid entry revision, unknown report ID and rejection for verified awards. DatabaseTest also checks ordinary activity time after correction and undo, more than one batch of inactive titles, active reread protection and grace after resuming. Check the workflow for the tested revision before relying on these additions.

[Run 53250495134](https://github.com/S-Banerjee7/Manga-Library/actions/runs/53250495134) passed for 3a98ae43, tree `03bc889562ad9e3de2913100adc69a54ba428abc`, schema 33. It ran 159 backend tests including 15 upgrade and three restore cases, 23 frontend tests and 27 browser passes with two skips. This precedes count-only reductions and read-only comparison.

The comparison fixture exercises a changed label and order, substitution under an identical label, unavailable evidence, ownership and retained history. The frontend test uses intercepted synthetic history and comparison responses. A separate MySQL test covers undo after restoring a count-only correction. These checks do not establish live provider quality.

### Additional V34 checks

- DatabaseTest.verifiedReorderCannotReissueAnEarlierReportOrChangeItsProvenance begins with two reported chapters, attaches a source, reads C, moves A and B past C and renames B. Selecting D, undoing it and selecting it again must leave two reported and two verified credits.
- InactivityWindowTest checks an idle tick, wake and next tick. DatabaseTest.activeReaderLockWinsAgainstInactivitySweep holds a reader lock while a separate transaction processes an idle control. It rolls back sweep writes and verifies the reader's next update.
- Restore a populated V34 snapshot and compare both preference column counts. Test stale source changes between preview and save. In the Source Manager fixture, select both a title and a chapter, and verify that neither request is sent before Apply.

Workflow 53293258991 on 1df85168 ran 168 backend tests. One fixture omitted SourceMapping.pages and failed deserialization. The new fixture supplies all primitive fields. Invalid optional registry records are excluded from destination menus without relaxing mapping validation. Browser and frontend stages did not run on that commit.

Workflow 53294091272 on 03797137 passed 171 backend tests. The new populated V34 archive failed on a binary literal inserted into a native JSON column. Keep this fixture. Retest V33 and V34 with a multilingual JSON receipt, both destination columns, earlier upgrade paths and binary art. Verify the exact final build independently.
