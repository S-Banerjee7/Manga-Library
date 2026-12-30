# Decisions and upstream checks

Verified on 15 December 2026 against a native Java 25 build and MySQL 8.4 test instance.

| Decision | Reason and limits |
| --- | --- |
| Spring Boot 4.0.10 and Java 25 | [System requirements](https://docs.spring.io/spring-boot/4.0/system-requirements.html) cover this runtime. The Maven build, Flyway MySQL module, Connector/J and generated OpenAPI endpoint ran together. Springdoc 3.0.3 serves authenticated documentation. |
| Invited readers | One bootstrap administrator creates separate reader credentials. Personal data is scoped by account. Public catalogue records and provider release caches are shared. |
| MySQL job tables | Per-row audit, pause, replay and reverse operations need durable application state. Spring Batch handles the separate offline catalogue scan. |
| Separate metadata phase | The title and progress are usable before external calls finish. Provider failure never discards a title. This deliberately moves provider review after confirmation. |
| Fixed catalogue integration | [MangaBaka API](https://mangabaka.org/developers) supplies unauthenticated catalogue search and individual records. Live checks covered a manhwa, a manga and ambiguous search results. v1 has the desired title, genre and tag fields. Keep the adapter replaceable because the [dump reference](https://mangabaka.org/developers/dumps) calls this shape legacy. |
| Limits and rights | [Search limits](https://mangabaka.org/developers/concepts/rate-limits-and-caching) list 30 requests per minute. Default interval is 2.6 seconds per instance. Run a single worker instance per installation. For large imports prefer the provider dump. No catalogue harvesting via API. |
| Artwork | [Cover guide](https://mangabaka.org/developers/guides/show-cover-images) lists 360-pixel JPEG. The application requests the image on demand. No image files are persisted. Source credit stays visible. |
| Data rights | [Data license](https://mangabaka.org/about/data-license) identifies top-level data separately from third-party source blocks. The adapter ignores source blocks, preserves attribution and uses a refreshable cache. No blanket rights to redistribute artwork, train models or publish commercially are assumed. |
| Other providers | [AniList terms](https://docs.anilist.co/guide/terms-of-use) restrict competing tracking services. No AniList API is used. MangaDex, MyAnimeList and MangaUpdates remain unapproved candidates. Their usage and caching terms need separate validation before enabling adapters. |
| Optional intelligence · V28 candidate | [Moriarty](docs/MORIARTY.md) uses ordinary Java and MySQL locally. External analysis can explain existing evidence, suggest supported themes and order known results. A person approves changes separately. This keeps identity, permissions, progress and writes independent of inference. |
| One repository | The desktop and Compose builds share the same source, authentication, database and APIs. Only the delivery of static assets changes. Personal data and runtime credentials are excluded. |

Useful references include [Flyway MySQL configuration](https://documentation.red-gate.com/flyway/reference/database-driver-reference/mysql) and [Springdoc](https://springdoc.org/).
