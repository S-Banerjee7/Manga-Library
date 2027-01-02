# Provider review · 20 December 2026

## V29 capability notes

See [inference eligibility](docs/MORIARTY.md#provider-review). MangaUpdates cover handling now validates PNG as well as JPEG on approved hosts. Chapter lists use provider evidence where supported. Catalogue metadata alone cannot establish a direct link. An unverified or conflicting destination stays unresolved.

Project Glypharyn and Project Lily share server-side lookups. Set `METADATA_ENABLED=false` for offline tracking. Each `SOURCE_*` flag is a separate process environment switch for network lookups. Restart after changes. Cached records, personal uploads, old links and links explicitly opened in a browser can remain visible. A network switch is not an erasure tool. Review previously cached data separately before public use.

| Service | Default | Evidence and launch decision |
| --- | --- | --- |
| MangaBaka · SOURCE_MB | On | [Data licence](https://mangabaka.org/about/data-license), [terms](https://mangabaka.org/about/terms), [commercial pricing](https://mangabaka.org/about/pricing). Use documented API access. Credit original data under CC BY-NC-SA 4.0 and preserve attribution and share-alike requirements. Third-party material and covers have separate rights. Recheck written permission before monetization or training. |
| MangaUpdates · SOURCE_MU | On | [API](https://api.mangaupdates.com/). Series metadata, listing and cover lookups. Current redistribution, commercial and rate terms could not be independently verified. Keep private pending confirmation. |
| Kitsu · SOURCE_KITSU | Off in Admin | [API documentation](https://github.com/hummingbird-me/api-docs). Optional anonymous manga search, details and most-followed list. Confirm provider terms before activation. Admin must pass a search probe. Charts also require a successful list request. No remote artwork is downloaded by this adapter. |
| MangaDex · SOURCE_DEX | On | [API documentation](https://api.mangadex.org/docs/). Metadata, chapter links and cover thumbnails only. Confirm current acceptable use, client identification, rate and commercial requirements directly before expansion. |
| WEBTOON · SOURCE_WT | Off | [Terms](https://www.webtoons.com/en/terms). Keep automated RSS and episode-list retrieval disabled pending explicit permission. User-opened links remain available. |
| NovelUpdates · SOURCE_NU | Off | [Terms](https://www.novelupdates.com/terms-of-service/). No confirmed commercial or automated catalogue licence. Manual lists remain available. |
| MADNovels · SOURCE_MAD | Off | [Terms](https://www.madnovels.com/terms) restrict automation and scraping. Do not enable automated access without express permission. |

Each network client has a bounded destination list. Personal source templates create browser links only. Never bypass provider blocks, login, payment or rate restrictions. No permission to rehost full chapters, translations or covers follows from a public URL. Obtain a separate licence or remove the corresponding data and functionality before a commercial launch. Consult providers about retention, attribution, opt-outs and deletion requests.

## Fallback policy

In Admin → Catalogue sources, combine MangaUpdates with manual MangaBaka searches or leave it as a fallback. Discover already queries both. Additional catalogue results can come from Kitsu. Set SOURCE_KITSU=false to block its requests at the host. Local metadata survives provider outages. A saved copy can be incomplete or stale. Only actual release records support chapter link alerts. A series total alone can reflect corrections.

Wikidata, Open Library, AniList and NovelUpdates are optional browser research links in manual review. No third-party catalogue is mirrored from those links. New HTTP origins require an adapter with validated identifiers, response limits, pacing, format checks and review of source terms. There is no arbitrary URL fetcher for staff.

## Global charts

The [MangaBaka API](https://mangabaka.org/developers/api) rising rail uses a seven-day window across all formats, capped at 20 series before filtering. [MangaUpdates](https://api.mangaupdates.com/) supplies up to 25 weekly positions per format. Public results are cached for 45 minutes and merged pages for 15 minutes. A format can be missing from the rising rail. The website and Telegram label the sources and keep local rankings separate. Existing metadata and source switches still take precedence over staff choices. No custom URLs, reader search terms or private library data are sent to ranking endpoints.

## Other integrations

- [Telegram Bot API](https://core.telegram.org/bots/api) handles private chats, callbacks, commands and confirmed personal exports. Telegram receives chat data. The database recovery file stays outside Telegram.
- [Gmail API](https://developers.google.com/workspace/gmail/api/guides/sending) sends verification and recovery mail via HTTPS. Restrict access to the sender and review OAuth publishing policies.
- [Dropbox](https://developers.dropbox.com/oauth-guide) holds encrypted backups. Its free storage is shared across the account. Review [recovery](BACKUP_AND_RECOVERY.md) and download independent copies.
- [Moriarty provider review](docs/MORIARTY.md#provider-review) covers optional evidence analysis separately. The English Wikisource integration searches titles and lists public chapter subpages. Use the [MediaWiki API](https://www.mediawiki.org/wiki/API:Main_page) responsibly and respect the terms of the particular work. Only use series adapters with permission. Catalogue access grants no permission to send reader libraries, prose, images or raw third-party records to a model.

See [reading progress and edition sources](docs/READING_AND_SOURCES.md) for the ledger rules, corrections, rereading workflow and source permissions.
