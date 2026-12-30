<h1 align="center"><img src="frontend/public/glyph.svg" width="30" height="30" align="absmiddle" alt=""> Glypharyn</h1>

<p align="center">A private reading library for manga, webtoons and novels.</p>
<p align="center"><a href="#quick-start">Quick start</a> · <a href="GUIDE.md">User guide</a> · <a href="START-HERE.md">Without Docker</a> · <a href="CHANGELOG.md">Changelog</a></p>

## Your library

[Track a reread, correct a chapter or configure an edition source](docs/READING_AND_SOURCES.md).

- **Pick up where you stopped.** Save chapter numbers, including extras and decimals. Open a matching reader link when available.
- **Bring your list.** Import titles, review alternative names in batches and organize your shelves with collections, ratings and tags.
- **Find your next read.** Browse global charts, switch to local chapter activity, or get personal suggestions in For You.
- **Follow new chapters.** Combine reading statuses and lists, mute individual chapter alerts, and choose email or Telegram delivery.
- **Keep a copy.** Export your library as JSON for recovery or use CSV and text for a readable list.

Built with Java 25, Spring Boot, MySQL 8.4 and React.

## Quick start

Install Docker with Compose v2 and Python 3. From a fresh checkout, run the following commands.

```sh
python3 scripts/init.py
docker compose up -d --build --wait
```

On Windows, use `py -3 scripts/init.py` for the first command. Open [localhost:8088](http://127.0.0.1:8088) and sign in as `admin` with the generated `ADMIN_PASSWORD` from `.env`. Keep that file private. For local tracking without online catalogue lookups, set `METADATA_ENABLED=false` before starting Compose.

Registration starts closed with a default limit of five accounts including the administrator. Start with **Add title** or [try a small import](GUIDE.md#try-a-small-list-first). Email and Telegram are optional.

## Guides

| Goal | Guide |
| --- | --- |
| Choose a setup or move hosts | [Operations](docs/OPERATIONS.md) |
| Set limits and integrations | [Configuration](docs/CONFIGURATION.md) |
| Run locally without containers | [Linux setup](START-HERE.md) |
| Manage readers and track chapters | [Reader and operator guide](GUIDE.md) |
| Install or upgrade | [Deployment](DEPLOYMENT.md) |
| Protect your library | [Backup and recovery](BACKUP_AND_RECOVERY.md) |
| Understand data sources | [Provider policies and attribution](PROVIDERS.md) |

## Development

**Project Glypharyn** runs the website and shared library. **Project Lily** connects Telegram to the same reading tools. [**Project Moriarty**](docs/MORIARTY.md) is an unreleased V28 feature. Administrators can enable local guidance, catalogue search, Taste Analysis, personal Trending highlights and reversible catalogue review. Every account has its own **My account** switch. Administrators also have **Everyone** in the Admin panel. External analysis needs separate permission and a deliberate request. Ordinary recommendations stay local.

[Architecture](ARCHITECTURE.md) · [API](API_DOCUMENTATION.md) · [Tests](TESTING.md) · [Roadmap](ROADMAP.md) · [Release checklist](docs/RELEASE.md)

Catalogue data via [MangaBaka](https://mangabaka.org/) under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Chapter listings via MangaUpdates and MangaDex. Artwork belongs to its respective owners.
