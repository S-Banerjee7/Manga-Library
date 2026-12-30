# Release verification

Use this for every change. A pull request is a candidate. Record the approved release name, Git commit, deployed commit and successful database migration separately. This candidate targets schema 28. The last recorded production release uses V26. Verify the actual source first. A V26 upgrade applies V27 and V28 even with Moriarty disabled. Review [recovery](../BACKUP_AND_RECOVERY.md#v28-moriarty) and test the switches with credentials absent. Keep the live account limit at five. Do not switch automatic deployment on to test a branch.

## Review the candidate

- [ ] Read [the development agreement](../AGENTS.md), current and planned work, relevant architecture decisions and the actual diff. Identify the last approved version, branch, outstanding changes and exact test commit. Check for secrets, local files, personal information and unapproved costs. Keep existing migrations immutable.
- [ ] Confirm current behavior for readers, staff and admins. Use isolated data. Test duplicate requests, slow and failed saves, account isolation, role checks, expired links and private API access. Exercise authentication, Gmail, Telegram and backups using fixtures or separately authorized test credentials.
- [ ] Review the [welcome journey](ONBOARDING.md) against changed features. Update demonstrations, availability, illustrations, terminology, navigation, help and the release record. Verify automatic launch for new sign-ins, resume, skip and permanent manual replay for all readers. Include small phones, landscape, desktop, keyboard, zoom, reduced motion and missing images. Obtain design approval for major new artwork or a changed Moriarty introduction.
- [ ] Synchronize README, reader guide, environment example and reference, API, architecture, recovery, operating procedures, testing report, changelog, roadmap and development status. Validate a clean setup and recovery from the written instructions without a chat transcript. Record any untested steps explicitly.
- [ ] Run the commands below on a disposable checkout with Docker, Java 25, Maven 3.9, Python 3 and Node 24. Check the number of tests skipped. A skipped database suite is insufficient. The preview workflow runs the documentation and generated contract checks after Maven. Review intentional changes by regenerating the contract without --check and inspecting the diff.

```sh
git diff --check
python3 scripts/check_docs.py
mvn -B -ntp -s backend/build-settings.xml -f backend/pom.xml verify
python3 scripts/api_contract.py --check
(cd frontend && npm ci && npm test && npm run build && npm audit --omit=dev --audit-level=high)
```

Use [verify](../.github/workflows/verify.yml) for the disposable Compose browser tests. Never set TEST_DISPOSABLE on a real installation. Run the [packaged service check](../.github/workflows/host.yml) on the candidate before rollout. Record build and test results, limitations and any manual decisions in [verification](../TESTING.md). Review CI on the final revision and resolve failures before merge.

## Hosted cutover

1. Confirm explicit release and deployment approval, exact tested revision, target, owner, rollback plan, verified UTC history, TLS identity, database grants, storage headroom and the retained five-account configuration. Record the active commit and schema. Disable other deployments, duplicate webhook consumers and scheduled writers.
2. Obtain a fresh independent verified encrypted recovery point. Keep its key separately. Use the recorded private V20 rehearsal for the baseline and the isolated upgrade matrix for migration coverage. Record any missing hosted-copy upgrade evidence separately. For a new rehearsal restore to isolated MySQL 8.4 and check counts, roles, library history, artwork, connections, raw labels, migrations and welcome preferences. See [the recovery guide](../BACKUP_AND_RECOVERY.md). Stop on a failed or missing check.
3. For the single-service rolling host, follow [the maintenance sequence](../RENDER.md). Deploy the approved commit with VAULT_MAINTENANCE=true. Confirm /index.html returns 200, ordinary routes report maintenance and all prior writers have stopped. Deploy that same commit with VAULT_MAINTENANCE=false. Watch preflight, a verified final snapshot, Flyway and inventory comparison. Stop on any discrepancy.
4. Verify the served commit, authentication, role boundaries, sign-up policy, newest-first Readers view, inbox destinations, progress, exports and settings. Test both public pages and private routes without cookies. Confirm one active scheduler and webhook. Check only authorized test mail and chat destinations. Review logs privately. Save a new recovery point before retiring the isolated source.
5. If the schema changed, do not redeploy an older writer blindly. Stay in maintenance, preserve evidence and follow [migration and rollback](OPERATIONS.md#move-the-server-or-restore-after-a-failure). Reconcile intervening writes before restoring traffic. Record the actual deployment date, revision and remaining work only after confirmation.

## Anonymous reachability check

Run the following twice, including after a real idle period, from an independent connection. The probe uses anonymous GETs, expects the ownership file and public policy links, rejects redirects and checks that the library stays private.

```sh
python3 scripts/check_public.py https://YOUR-PUBLIC-ORIGIN
```

If the first pass fails, record latency and correlate the origin startup logs. A later success cannot establish reliable cold-start access. Compare robots.txt to frontend/public/robots.txt. A response generated before the application starts needs a hosting-layer solution. Keep Google review paused until both passes are consistently successful, the property is verified, and the configured URLs and application name are confirmed.

## Google branding review

The earlier verification attempt reported eight issues. Check the exact HTTPS origin registered for the app. The homepage is /about.html. The private login entry is /. Keep the verification HTML file at its original public path.

| Reported issue | Candidate response | Before requesting review |
| --- | --- | --- |
| Homepage unreachable | Static About page with relative assets | Check fresh anonymous GET and repeat after a cold start. Inspect status, timing and any redirects. |
| Ownership unrecognized | Preserve the public verification file | Confirm the exact property and the relevant account in Search Console and Google Auth Platform. |
| Missing privacy link | Visible header and footer links | Follow the link with JavaScript disabled and compare with the configured policy URL. |
| Privacy URL unreachable | Static /privacy.html | Repeat cold and warm GET checks without cookies. Resolve intermittent failures first. |
| Insufficient policy | Account and library data, sender permissions, optional services, retention, deletion and contact | Confirm the operator’s actual practices, scopes, support address and policy date. |
| Homepage behind login | Separate public homepage | Set the console homepage to /about.html. Verify it remains readable when signed out. |
| App purpose unclear | Reading tracker summary and concrete usage examples | Check that the first screen explains the product and the role of email. |
| Name mismatch | Glypharyn in the heading, page title and navigation | Match the exact spelling on the consent screen and linked pages. |

After deployment check /robots.txt again in Search Console, including the prior 401 report. Check that the configured Terms URL points to /terms.html and that private APIs still reject anonymous requests. Follow the waiting period in the ownership notice before retrying. Select the fixed-issues option only when all checks pass. A verified property does not establish approval of the OAuth brand.

Review README branding, quick start and links. Remove duplicate versions, development notes and personal details. Keep older release history in the changelog.
