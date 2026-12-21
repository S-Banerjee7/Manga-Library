<h1 align="center"><img src="frontend/public/glyph.svg" width="30" height="30" align="absmiddle" alt=""> Glypharyn</h1>

<p align="center">A private reading library for manga, manhwa, manhua and novels.</p>
<p align="center"><a href="#quick-start">Quick start</a> · <a href="GUIDE.md">User guide</a> · <a href="START-HERE.md">Without Docker</a> · <a href="CHANGELOG.md">Changelog</a></p>

## Reading controls · V20

Bookmark, Favorite, Completed and Change status work from the library and title page. The status selector offers Plan to Read, On Hold, Dropped and Rereading. Select the open book to return to Reading. Edit title still offers the complete list. Use `/status` in a linked private Telegram chat to browse or add a title name to search.

Chapter Manager skips Completed and Dropped. Only Dropped locks chapter changes and pauses title alerts. See the [reader guide](GUIDE.md) and [hosted upgrade procedure](RENDER.md) before upgrading.

## V19 upgrade

Administrators can see the Flyway version directly in Database & Backup. Use Admin → Gmail to check Google authentication or send a test to your linked mailbox. The application never needs permission to read your inbox.

The library assigns each edition its own identity, keeps the sources it knows and uses saved results during outages. Compare close matches without leaving the batch. Choose a time zone in Settings for reading history, analytics, email and Lily. The first browser normally supplies it automatically.

See the [reader guide](GUIDE.md), [release checklist](DEVELOPMENT_STATUS.md), [test results](TESTING.md) and [migration instructions](RENDER.md) before upgrading a hosted library.

## Your library

- **Pick up where you stopped.** Save chapter numbers, including extras and decimals. Open a matching reader link when available.
- **Bring your list.** Import titles, review alternative names in batches and organize your shelves with collections, ratings and tags.
- **Find your next read.** Browse global charts, switch to local chapter activity, or get personal suggestions in For You.
- **Follow new chapters.** Choose inbox and email alerts, or connect a private Telegram chat to update your progress.
- **Keep a copy.** Export your library as JSON for recovery or use CSV and text for a readable list.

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
| Run locally without containers | [Linux setup](START-HERE.md) |
| Manage readers and track chapters | [Reader and operator guide](GUIDE.md) |
| Install or upgrade | [Deployment](DEPLOYMENT.md) |
| Protect your library | [Backup and recovery](BACKUP_AND_RECOVERY.md) |
| Understand data sources | [Provider policies and attribution](PROVIDERS.md) |

## Development

**Project Glypharyn** runs the website and shared library. **Project Lily** connects Telegram to the same reading tools. **Project Moriarty** reserves a future integration point. The current recommendations run locally without an AI service.

[Architecture](ARCHITECTURE.md) · [API](API_DOCUMENTATION.md) · [Tests](TESTING.md) · [Roadmap](ROADMAP.md)

Catalogue data via [MangaBaka](https://mangabaka.org/) under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). Chapter listings via MangaUpdates and MangaDex. Artwork belongs to its respective owners.
