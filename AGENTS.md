# Glypharyn development agreement

Start with [the project map](ARCHITECTURE.md), [current status](DEVELOPMENT_STATUS.md), [operations](docs/OPERATIONS.md) and [release checks](docs/RELEASE.md). Check the actual branch and diff. Use [configuration](docs/CONFIGURATION.md), [recovery](BACKUP_AND_RECOVERY.md) and [API](API_DOCUMENTATION.md) when relevant.

Keep one modular Spring Boot 4 / Java 25 application and a Vite React client. All business rules and provider requests belong on the server. Preserve raw chapter labels. Never run tests against personal data. Add migrations instead of rewriting applied ones. Update TESTING.md and DEVELOPMENT_STATUS.md after verification. Never commit secrets, database dumps, private account or hosting identifiers, screenshots with personal data or personal lists. Commit major releases to GitHub with current README, API, deployment and verification documentation. Check the diff for private data and record actual test results. Keep the default branch current through reviewed or authorized merges.

- Review the latest implementation and relevant documentation before making changes.
- Preserve the responsibilities and long-term direction of Project Glypharyn, Project Lily and Project Moriarty.
- Maintain backward compatibility, existing user data, security, privacy and free-tier constraints.
- Prefer validated configuration and authorized administrative controls over unnecessary hardcoded operational restrictions.
- Preserve established branding, documentation structure and architectural decisions unless a justified improvement is necessary.
- Keep all relevant documentation, OpenAPI specifications, configuration references, recovery guides, changelog and development status synchronized with the actual implementation.
- Maintain complete, accurate, step-by-step operational documentation so I can independently install, configure, run, administer, troubleshoot, upgrade, migrate and recover Glypharyn **without assistance from AI or access to previous conversations**.
- Keep instructions ready for fresh installations, Docker and non-Docker operation, offline usage, hosting and database migration, Gmail, Telegram, Dropbox, environment configuration and complete disaster recovery from encrypted backups.
- Ensure future developers and AI assistants can understand and continue the project using the repository alone.
- Update onboarding, help content and visual demonstrations whenever affected functionality changes, including future Moriarty integration.
- Remove outdated, contradictory or duplicated instructions and verify documentation links and commands.
- Test affected functionality, security, backward compatibility and both mobile and desktop interfaces using isolated environments.
- Never expose credentials, personal data or unnecessary internal infrastructure information.
- Follow established backup, migration, Git commit, release and deployment approval procedures.

- Record the exact tested tree, schema, archive verification and isolated restore results separately. Test chapter exclusions independently from Dropped reply suppression, cover old email scope and keep public display labels separate from login names.
- Require explicit scope for production changes and a verified independent backup before migrations. Allow one writer. Never reset applied Flyway history.
- Before each release check onboarding descriptions, demonstrations, artwork, availability, navigation and help against the actual app. Test both screen sizes and record changes. Reuse approved originals. Introduce Moriarty only after it works, with separate design approval, permissions and privacy guidance.
- Use engineering judgment to improve maintainability and administrator control within the cost and security constraints. A release is incomplete if a human cannot administer or recover it using the repository alone.

Keep the root README concise. Show the purpose, current features, quick start and links to maintained guides. Put release history in CHANGELOG.md, deployment state in DEVELOPMENT_STATUS.md and detailed procedures in the relevant guides. Check all examples and remove private addresses before publication.

See [reading progress and edition sources](docs/READING_AND_SOURCES.md) for the ledger rules, corrections, rereading workflow and source permissions. Keep the 81-count regression, legacy dates and archive relationships intact. Exercise migration from the deployed baseline and restore a populated target. Keep live provider access off in fixtures. Record skips and failed checks separately from passes.
