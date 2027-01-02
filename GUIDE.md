# Glypharyn · Reader and operator guide

## Choosing where to read

Under **Released chapters**, choose a title source or select a different one on a chapter. Auto clears only the choice beside it. These controls appear for eligible linked feeds. If a title source fails, an equivalent verified link may open instead. An individual chapter always asks before switching. Choosing a link once leaves your preference and progress alone.

In **Admin → Source Manager**, find and select an edition. Open **Reading defaults**, choose a title source or a chapter and select **Apply for everyone**. Check the language first. Personal choices take priority. Choose Auto and apply to clear that default.

## Saving a position and recording reading

Adding a title or importing a list saves your current position. A saved 158 alone earns zero chapters. If you read from the beginning today, select that option when adding the title. Use the batch checkbox only if that is true for every new title.

Open a title and choose **Reading progress → Log reading today**. Enter the last chapter and how many you just read. From 100 to 158, enter 158 and 58. If only the last eight were new reading, enter 158 and 8. With a known chapter list the count must agree with that sequence. Use **Fix a mistake** to move without new credit. Under **Start reading from chapter**, set an optional first chapter before starting. Marking a chapter fills known earlier chapters in that pass. Unmarking it also clears later ones.

In Lily use the title’s reread controls and copy the current command with its revision. For example, `/reread #42@7 report 158 / 58` logs ordinary reading. A stale command has no effect. A reader report contributes to statistics even when chapter coverage is unknown. It creates no chapter links. See [reading rules](docs/READING_AND_SOURCES.md) for details.

## Reading alerts

Open Settings → Lily’s updates → Reading alerts & schedules. Choose the channel, select alert types and set quiet hours. Try /challenge in Lily for an optional monthly goal. To organize related novels, try “Show completed manhwa”, “Only those rated above four”, “Which have novels?” and “Add the unread novels to Originals”. Check the suggested editions before confirming. The search uses local titles and aliases and does not prove an adaptation relationship. See [reading delivery and verification](docs/READING_DELIVERY.md).

## Getting started

New readers can skip the welcome tour or pick up from the last saved step. Every reader can open **Settings → Welcome tour → Replay welcome tour** at any time, including after finishing or skipping. Replay starts at the beginning and leaves your saved step alone. The sample story never enters your library. Open **Settings → Account → Profile & password** to manage your name, picture and password in place.

Use **Personal details → Collections** to choose several existing collections and save details. **New collection → Create and add title** saves that membership immediately. Collection names are unique per reader ignoring case and outside spaces. In **Collections**, select the same tile again to close it. The page picker shows one number per choice.

A solid green check is your completion mark. An outline flag in Discover describes a finished publication. A reader can drop a finished series. Use Discover or Trending until For You has a positive signal. Favourite or highly rate a linked story to get started. A low rating or Dropped reduces related suggestions. Results can be empty if there are no matching unseen stories.

Administrators can open **Inbox → General → A new reader joined** to go straight to **Admin → Readers**. The newest registrations appear first. Accounts with unknown creation dates follow the dated accounts. Alerts about a chat, reported comment, monthly backup or account deletion open their respective controls.

In Telegram use **/status**, then Next or Previous in the same message. Cancel closes the selector. Close exits a browsing menu. Cancel on a pending confirmation abandons that action. Closing the alerts menu keeps changes already applied.

A private, self-hosted tracker for manga, manhwa, manhua and novels. Glypharyn imports reading lists, matches titles, manages chapters, rates series and ranks recommendations locally. No AI model, external account, paid service or ChatGPT extension is required.

## Reading status and alerts

The heart marks a favorite. The bookmark saves a title for later. The green check toggles completion. The compass opens a four-way selector and changes into the symbol for your current choice. Use the center book or tap the same choice again to go back to Reading. Edit title still includes Unclassified. Personal status is separate from publication status.

- **Plan to Read** uses a calendar. Saving a new chapter starts Reading.
- **On Hold** uses amber pause bars. Chapters and alerts remain active. The next new chapter you record returns the title to Reading. While the service is active it checks for Reading entries with saved progress and at least three months since the last read and last explicit status change. An automatic hold appears in history. Entries with no known reading time are skipped.
- **Dropped** uses a coral stop sign. Confirm to keep the title and its current position, pause alerts and lock progress. Your history shows the chapter followed by Dropped. Changing away from Dropped adds Dropped → Resumed. This records an event without changing the chapter or inflating reading statistics.
- **Rereading** uses violet loop arrows. Updating the chapter preserves this status.

Completed and Dropped leave Chapter Manager. A completed title can still receive release alerts. Change its status to bring it back. In Telegram send `/status`, `/status Winter Moon` or `/status #42`. Choose the correct edition. A drop confirmation expires after five minutes. The website reads the same library on refresh, focus and normal polling.

## One application, three projects

| Project | Responsibility |
| --- | --- |
| **Project Glypharyn** | Website, catalogue, identity, permissions, reader data and recovery |
| **Project Lily** | Lily the Librarian, private Telegram commands, progress and notifications |
| **Project Moriarty** | Optional [search, guidance, Taste Analysis and assisted review](#using-moriarty) in the V29 development build |

[Architecture](ARCHITECTURE.md) · [Roadmap](ROADMAP.md) · [Changes](CHANGELOG.md) · [Provider review](PROVIDERS.md) · [Verification](TESTING.md)

### Personalize your library

Choose **Settings → Appearance → Accent colour**. Violet is the default. Your choice follows your account across devices. Light, dark and pure black themes are still selected separately in each browser.

**Discover → Trending** opens Global. It combines MangaUpdates weekly rankings and MangaBaka Rising. Local shows recent chapter activity in the shared catalogue. The same choices appear in Telegram under **/trending**. Your library affects the saved badges and progress you see, never your position in the global list.

Administrators and moderators can expand **Global trending sources** in their panels. Check a source to add it, uncheck to remove it, or choose First to change which chart leads. Turning both off leaves Local available. The list is limited to supported providers.

In reader activity, tap a title to open your own library entry or see a preview with comments below the synopsis. If a manually entered title has no clear match, choose its format to search Discover.

### Access and notifications

The private deployment defaults to **five accounts including the administrator**. Registration starts closed. Admin → Registration, permissions & service health controls invitations, public sign-up, moderator capabilities and future plan labels. Use your username or verified Gmail and your password. Closing registration leaves existing accounts active. Remember me keeps a trusted sign-in for up to seven days. Only administrators can rename readers. Public registration requires verified Gmail. An invited reader may skip linking the invitation mailbox. Admin-created accounts can link Gmail later. Configure [HTTPS mail](RENDER.md) to bind an address, invite someone or recover a password. Readers can delete their own accounts in Settings after confirming their username and password. The administrator remains protected.

The dashboard uses local browser time. Open the inbox to switch between General and Manga updates. General includes replies and linked chats. Settings → Inbox controls swipe dismissal and optional Telegram delivery. The chapter tab uses configured alert lists when selected and otherwise shows library updates. Discover sorting, genre and tag refinements apply to the loaded page. Community ratings are separate from your stars.

### Lily’s updates

In Settings, verify a Gmail address with your current Glypharyn password and the code sent to the requested Gmail inbox. Enter the code in Settings. Telegram is separate. Each mailbox maps to one account, including dotted names and plus labels. In **Settings → Gmail**, confirm your password to unlink your address. Recovery by email will stop. Admins can review connections and unlink a reader with their own administrator password in **Admin → Gmail**. Replacing a verified address switches off optional emails. Choose replies and account activity separately from chapter updates. Choose Off or Use shared chapter lists. An existing favorites-only or full-library email preference remains separate until you explicitly switch it. New selections start from the current inbox so older updates stay quiet. Delivery can wait while the host sleeps. If a delivery fails, the next attempt waits 30 minutes. An ambiguous timeout may cause a duplicate.

## Recovery for administrators

Open **Backup & Restore → Database & Backup** to check database health, space estimates and the independent backup history. The optional encrypted backup feature requires a private Dropbox app folder and an offline recovery key. The optional monthly schedule runs on the 7th, India time. Five verified snapshots are retained across all backup types. Personal JSON, CSV and TXT exports remain separate. Read [BACKUP_AND_RECOVERY.md](BACKUP_AND_RECOVERY.md) before enabling full database backups or recovering a system.

## Project Lily · Telegram

An administrator can [enable the optional bot on Render](RENDER.md#telegram-setup). Open **Settings → Telegram → Connect Telegram**. Choose **Open Telegram** and tap **Start** within five minutes. On another device, copy the private command under **Link on another device**. Anyone with that code can pair a chat before it expires, so keep it private. Select **Check connection** if the screen hasn't refreshed. Repeat with **Connect second account** for a second private chat. Each chat belongs to one reader. Both chats use that reader’s library and notification preferences.

Unlinked, paused and blocked chats receive only a generic verification prompt. The introduction and command guide require an active link.

### Save a reading update

Send `Garden 10`, forward a post headed **Garden** with **Chapter 10** underneath, or forward a PDF named `[ch010] Garden.pdf`. Lily uses the text, caption or filename. She does not download the file. Check the title and edition, then tap **Save chapter** within five minutes. If your position was 5, the reply shows **5 → 10** and a gain of 5. A new preview replaces the old one. Tap **Cancel** or send `/cancel` to discard it. A conflicting web edit requires a new preview.

When a forwarded title is missing, Lily previews its name and chapter. Check both and tap **Save position only** within five minutes to create it at that position. Choose **Read from start today** only if you read the whole range today. Cancel incorrect guesses and type the corrected title and chapter. Similar names may require choosing an existing edition. Reading History identifies new website and Telegram changes. Older manual changes have an unknown origin.

| Send in a linked private chat | Result |
| --- | --- |
| `/start` or `/help` | Open the reading menu or browse four help pages with examples. Previous and Next update the same message |
| `/trending` or `/foryou` | Select a format for trending titles or browse your personal picks. Tap a title for details. |
| `/recent` or `/search Garden` | Recently read shows your most recent reads. Search finds a library title. Use the entry number to distinguish editions |
| `/export` | Choose JSON, CSV or TXT, then confirm sharing your personal file with the private chat. Only JSON supports full personal restore. |
| `/library` | Browse eight titles at a time with Previous and Next in one message. Tap a title for options |
| `/progress #42` | See the saved chapter, listing gap and tracking options. Open the next numbered chapter when available |
| `/read #42 50.5` | Preview a progress change. Lettered chapters such as 45a also work |
| `/undo #42` | Review and confirm the last eligible change before reversing it |
| `/latest` | See chapter listings for your alert selection, with favorites first. Adding a title does not count as a release. Lily requests checks for supported feeds on the current page. Refresh for the results |
| `/latest #42` | See saved numbers and request a check for a supported feed |
| `/chapter #42 50` | Open a chapter through a direct link. Use /read separately when you finish |
| `/catalog Garden` | Choose MangaBaka or MangaUpdates for series information. NovelUpdates opens as a separate website |
| `/find Garden` | Choose an available site, shared series or linked title. MangaDex lists English chapters. Wikisource offers English works with subpages. For supported WEBTOON and MADNovels series paste the series URL after /find. Page through results in place and tap a chapter to open it |
| `/status` | Browse a reading status or search by title to change one |
| `/reread #42` | Review reread options and corrections for this edition |
| `/add Garden` or `/remove #42` | Add an unread title immediately or confirm removal within two minutes |
| `/alerts` | Toggle the same preferences used on the website, including the monthly recap |
| `/tracking` | Review custom titles. Open any library title and tap Custom tracking to toggle it |
| `/weekly` | Compare this Monday onward with the previous full week |
| `/month` | See this month’s reading recap |

For saved sources such as WEBTOON or MADNovels, Lily displays the chapter links already available for matching library titles. In the website, open the title and check **Released chapters**. Use **Load more chapters** if available. A site with only series metadata cannot supply a chapter address. Check **Edit source & details** for manual links. No new provider permissions are required.

Search menus expire after ten minutes or a restart. Send the command again if a search expires. The old `/dex Garden` shortcut goes straight to the MangaDex search. `/catalogue` also works. Use **Alerts → Edit custom list** for tracking and tap a library result for progress. The shortcuts `/tracking` and `/progress` still work.

Administrator chats also support `/unlink` to disconnect their own chat after a two-minute confirmation prompt, `/dbstatus`, `/backup` with confirmation, `/backupstatus` and `/backups`. Other readers disconnect in Settings.

Use **Settings → Telegram** to rename, pause, resume or disconnect chats. Combine **Favorites**, **Bookmarks**, **Custom list** and any number of reading statuses. Turn **Full library** off to restore your saved choices. Tapping another option while Full library is on restores those choices and toggles that option. In **Advanced**, mute chapters for a title across lists. Comments and account notices remain separate. Dropped also pauses replies. Completed can still receive chapter alerts. Use **Alert details** in Lily to see the active selection, exclusions and chat state. Under **Tracking**, search for a library title and choose **Track**. Saved titles outside the library need a supported feed to receive alerts. A new listing can include a direct reader link. **Choose reader** looks for alternatives for that chapter. Availability depends on the feed, English reader coverage and any private reader pattern. No link is guessed from a catalogue total. Telegram and external search services receive the information you send them.

The monthly recap is enabled by default. It counts chapters with active credit on the dates you read them. An ongoing month compares the elapsed days with the same number of days in the previous month, up to its end. A finished month compares full months. Corrections remove the affected credit. For example 0 → 50 → 20 → 21 → 50 → 51 leaves 51 chapters credited. Undoing the last update leaves 50. Each separate reread earns its own credit.

In `/admin`, active errors include enabled release feeds in use and failing active managed sources. A cached error marked **unused** belongs to a feed outside the current polling list. No cleanup is needed. A disabled source stays paused. For an active failure check the site and series, allow the indicated retry time during active use, then check again. See **Source Manager** for managed feeds. Never enable a provider without permission.

**Admin → Telegram** lets administrators inspect masked connections, activity, alert preferences and tracked titles. They can pause, disconnect, cancel pending links, block access or allow fresh verification. In an admin-linked chat use `/admin` for service statistics and `/admin username` to pause a reader’s chat. A paused chat can be resumed by the reader. Blocking revokes both links. Activity shows action names and times, without chat text or files.

### Clear one part of your inbox

Use **Clear all** in General to dismiss notices without deleting conversations. In Manga updates use **Clear favorites** for that filter or **Clear all** for all matching chapter notices. This includes older matching notices outside the visible page. Later arrivals are retained. Mark as read keeps the notices visible.

## Finding titles

Your library keeps the first known personal title searchable when you rename an entry. Review Match changes the catalogue link. A name that was already overwritten before this upgrade cannot be reconstructed. Library and Discover searches tolerate missing articles such as “the” in “Ode of the Brave”. Discover also tries a provider query with “of the” when needed. The source must have the title or an alias. Empty results hide page controls. Click outside the search filters or press Escape to close them.

## Reading dashboard

- A blank chapter means **Unread**. Type **0** and save to record a real chapter zero. Use the book icon marked **Unread titles** in My Library or **Unread only** in Chapter Manager.
- Click a **Release coverage** row in Analytics to open those titles in My Library. Clear the filter chip to return to the whole shelf.
- Open the inbox icon beside the greeting to switch between **All titles** and **Favorites**. Up to 60 notices appear, favorites first. **Mark as read** clears notification indicators without moving reading progress.
- Open a title and select **Edit source & details** to switch feeds. The first successful observation sets a baseline. New alerts require a higher listed chapter above the saved position. Source changes start a fresh baseline. Catalogue totals, lagging feeds and manual lists do not generate announcements. Checks resume after the server wakes.
- Search favors exact title or alias matches. Shorter titles, small spelling variations and edition suffixes can help when an exact match is missing. Remote coverage depends on the provider. Check the edition before changing a match.

## Move your Codespaces library

Download JSON from **Backup & Restore** in Codespaces. Open the hosted app, sign in as the administrator and use **Backup & Restore** to select the file. Review the counts and choose a mode. **Cancel** clears the selected file and confirmation before submission. Once a restore starts, let the transaction finish.

| Mode | What happens to your current library |
| --- | --- |
| Restore | Requires zero titles. Imports the backup into that account. |
| Merge | Adds missing titles. An existing normalized title or linked catalogue ID wins. Progress, notes and history for skipped duplicates stay as they were. |
| Replace | Rebuilds your titles, collections, chapter records, history and bookmarks from the file. Download the current library, verify the file, type REPLACE and confirm before continuing. |

Wait for 100% and check a few titles and chapter labels. The counter uses processed records and reaches 100% after the database commits. You can return to the page while the server is running. A restart clears the status. Check the actual library before retrying. Keep the original export until you have verified the result. Personal exports exclude accounts, passwords, comments, job logs and recommendation feedback. Use private SQL backups for complete server recovery.

## Collections and preferences

In **Collections**, click a name to browse its covers, search, sort, see progress and mark one more chapter read with **+1**. Open the cover for full details. Choose **Manage collection** or **Add titles** for an empty collection. Search the library, check titles and choose **Add selected**. **View collection** returns to the reading view. Switch to **In this collection** to remove titles. Rename or delete the collection without deleting titles. Titles may belong to several collections.

**Settings** saves theme, default view, order, page size, text size, motion and refresh preferences in this browser. **Log out** is below Settings in the avatar menu and sidebar. Sign-in starts empty unless your browser fills saved credentials. To remove a reader, open **Admin → Readers**, select their account, open **Delete reader**, type the exact username and confirm. This permanently removes their private library and comment text. Replies by others are preserved.

## Reader sign-in and chapter filters

Under **Admin → Readers**, enter a username such as `sample_reader`. Use 3–40 English letters, digits, dots, dashes or underscores and start with a letter or digit. Use **Display name** for spaces. New reader passwords need eight or more characters including a capital, number and symbol. Prefer a long, unique password. The initial administrator setup requires at least 14 characters. A later login ends the previous browser session on its next API request. Tabs in one browser can share a session.

In **My Library**, select **Published chapters** in the existing sort menu. The same range appears under **Filters** and in the top search filters. For up to 20, leave Min empty and enter 20 in Max. For 45–50, fill both. For at least 50, enter 50 in Min only. Bounds are inclusive. While tracking is on, the badge and range use the larger of the catalogue total and the highest numeric release. For example, if the catalogue counts 412 chapters including extras and the release list ends at 397, the badge reads **Catalogue total · 412**. The list still ends at 397. Your last read chapter stays unchanged. Use **Refresh** for catalogue metadata and **Check releases** for the source list. Unknown counts are excluded from ranges. **Chapter** sorts personal progress.

For **NovelUpdates**, paste an HTTPS series URL. If the site is unavailable, choose **Try MADNovels feed** and check the translated title before saving. The alternate uses a matching URL slug and can include premium releases. Or open **Import copied novel listing**, paste the visible title through the release rows and choose **Read listing**. Check the manual labels before saving. For **WEBTOON**, paste the series list URL with its title number. Choose **Load details**, review and save. These sources supply recent listings only. Availability depends on the source. Novel volume labels remain intact and are not converted to global numbers. Manual chapters take priority for these links. Clear them to use automatic checks. Re-save older bookmarks to enable the new integrations.

See [Render with Enzonic MySQL](RENDER.md) for single-service hosting and verification.

## Manage readers and Discover

Open **Admin** from the account menu or navigation. In **Readers**, choose a standard account to edit its display name or decorative badges, remove a photo, reset a password, sign out sessions, mute comments or ban access. A password reset or ban signs the reader out on their next API request. Unbanning requires a fresh login.

Tell readers that administrators can see recent title updates, chapter activity, comments and the last sign-in. This view omits private notes and credentials. The **Admin** label on comments comes from the account role. Custom badges grant no permissions. **Activity log** records moderation actions.

In Discover, select the ban icon on a cover to hide that catalogue entry for everyone. Library entries, bookmarks and reading progress stay intact. Choose **Admin → Banned titles** to restore it. For a full backup including accounts, comments and moderation data, keep a private MySQL backup alongside personal exports.

## Correct a title or edition

Open the title and choose **Review match**. Select a format, search by name or paste the full HTTPS MangaBaka series URL, check the cover and format, and choose **Use match**. **Unlink match** drops an incorrect catalogue association. **Save format only** is available for unlinked titles. Give adaptations distinct personal names. A catalogue edition can only be linked once per reader. Your progress, history, notes and personal labels stay with your own entry. Recheck any manual chapter feed after a change. Use **Undo match change** before making another edit to that entry.

In **Match Review**, search the queue, confirm suggestions in place or set them aside with **Later**. Find linked titles again under **Confirmed**. **Latest** shows the highest loaded release number. Ranges keep the original label in the chapter list. **Reported total** comes from the catalogue and may include extras. If the source falls behind, the saved position stays unchanged.

**Analytics** separates library totals from dated manual activity. **Comments** are shared with signed-in readers. Only post information you want them to see. An unlinked discussion uses the same normalized personal title and format. Linking a different edition opens a different discussion. Personal JSON exports exclude discussions and undo records. Use full MySQL backups for a group.

See [hosting without a payment card](NO-CARD.md) for trial limits and setup.

## Open a chapter

In **Released chapters**, click an underlined chapter to open the source reader in a new tab. Choose **Set progress** separately when you finish. The link uses the actual chapter ID or supplied reader URL. The displayed label can differ from the episode number in the URL.

For direct links, use **Edit source & details** to save the correct MangaDex series (English feed), English WEBTOON series list or MADNovels series. Clear any manual list only if you want to switch to automatic tracking. Choose **Check releases** after saving. Recent checks can be cached for five minutes. **Load more chapters** retrieves older pages when the provider supports them.

When you open a MangaUpdates-backed comic or save a new source, Glypharyn checks for a matching English MangaDex edition if online metadata is enabled. It uses the public provider title and format. A unique source ID match takes priority. You can see how many chapters have links. **Find older English links** checks further pages. **Load more chapters** extends the release list itself. English WEBTOON links use the actual episode viewer address, including on supported archive pages.

**Manual chapter list** controls the rows. Open **Edit source & details**. For an incomplete feed, enter the last whole number in **Number chapters from 1 through** and press **Fill list**. For example, 30 creates 30 draft rows. Edit the draft to remove gaps or add extras like `2.5`. You can also type individual numbers separated by commas or new lines. Typing `30` in the list creates a single row. Review the draft and save. To go back to automatic checks, empty the draft, restore a supported series link and save. For MangaUpdates and MangaDex, clear the automatic series link before saving a manual list.

**Chapter reader link** controls the destination for each unlinked row. Leave it blank to use only links supplied by the sources. Compare the URLs for two chapters to see whether just the number changes. If a reader uses predictable public URLs, expand **Edit source & details → Chapter reader link (optional)**. Replace just the chapter number in a real English link with `{chapter}`, for example `https://example.org/story/chapter-{chapter}`. Review the preview and save. This supplies links for unlinked single chapter numbers, including decimals and letter suffixes. It works with manually entered chapters too. Never paste login links or access codes. Your pattern is included in your private JSON backup. Clear it to remove it or when switching editions. Pattern links are generated from your input and may lead to unavailable pages.

Unlinked labels remain usable for progress. Catalogue totals, manual entries, MangaUpdates and NovelUpdates listings alone do not identify a verified reader page. Availability, sign-in, payment and region rules depend on the source. No chapter content is stored by Glypharyn.

## Discover

At the bottom of **For You**, choose **Load more picks** to append up to 30 additional titles while keeping the current ones. The format filter applies before ranking. **Refresh picks** starts a new list using your current library and feedback. Highly ranked titles may appear again. If a provider page has no eligible items, try the next batch or another format.

Choose **Manga**, **Manhwa**, **Manhua** or **Novel** in the sidebar or on the phone tabs. Open a cover for details. Use **Previous** and **Next** after the last row, including in a search. The address retains the format, search and page. Shuffle reorders the page. **Browse cached titles** includes saved or linked series and previously discovered records. Results depend on source availability, and rankings can overlap between providers.

- Bookmark a title for later or tap its heart to favorite it. Both are personal. Only **Add** puts a discovery into **My Library**.
- **Favorites** combines personal library favorites and Discover hearts in one grid. Bookmarks stay independent. Both pages support title or alias search and format filters. A linked edition appears once. Novels and comic adaptations keep separate cards and reading positions. Remove the heart or bookmark from an unwanted edition to hide it on that page without deleting a library title.
- An existing match shows your last read chapter and the latest known release when available. The cover opens your original library record. Check **Match Review** if an imported name or translation has not been linked correctly.
- Spring retrieves public metadata from MangaBaka and MangaUpdates. A source may lack tags, artwork or a publication status. Previously fetched discovery results can be browsed during an outage.

For a cloud setup without installing Docker on your computer, see the [server and HTTPS guide](HOSTING.md).

## Upgrade an existing installation

Export your private JSON first. In your existing Codespace, keep the same project folder, database volume and .env file. Run

```sh
git pull --ff-only origin main
bash scripts/preview.sh
```

Flyway migrates the current schema. On port 8088, sign in again. **Backup & Restore → Apply metadata** accepts a trusted version 3, 4 or 5 JSON file for an existing library. It fills compatible catalogue records using normalized title names. Conflicting links and missing titles are skipped. Progress, ratings, notes and personal label overrides stay in place. Choose **Merge** to add missing titles or **Replace** to rebuild the personal library. Keep backups and reading lists outside Git.

## Readers and release tracking

- Open the account menu → **Profile** to change your photo, display name or password. The administrator can create readers with separate credentials. Readers can export their own data. The administrator imports full backups into their own library and manages the shared public catalogue. Open registration is disabled.
- Use **Add title** with just a name or paste a series URL and choose **Load details**. MangaBaka provides catalogue metadata and a MangaUpdates link when available. MangaUpdates and MangaDex series links also support direct lookups. Select a publication status or leave the catalogue default.
- **Released chapters** separates reading progress, highest listed numeric chapter and reported total. Select **Set progress** on any row. Load more pages for older releases. A list can be incomplete, contain ranges or lag an official release. Chapter content stays on the source site.
- **Edit source & details** lets you change the URL, turn tracking off, upload artwork, or paste chapter numbers separated by commas or newlines. Other HTTPS sites are saved as bookmarks for manual lists. The server contacts only configured providers, including the NovelUpdates series page and WEBTOON RSS feed for supported links. Remote cover availability varies.
- A single genre describes each classified title. Additional provider genres become tags. To review a suggested edition, open **Match Review** and confirm it or search for a different one.
- Automatic feeds share a cache across readers. The scheduler checks a feed approximately every eight hours while the server runs. A manual request prioritizes a check with a five-minute cooldown. The initial queue takes time for large libraries. MangaDex uses English releases. MangaUpdates uses its series release index. No missing chapter numbers are generated.

## Try it online

[Open Glypharyn in GitHub Codespaces](https://codespaces.new/S-Banerjee7/Manga-Library)

1. Sign in to GitHub, review the machine choice and quota, then choose **Create codespace**. Your browser opens the editor. Docker, Spring Boot and MySQL run in the codespace.
2. Let the first build finish. In the file explorer, open the generated **.env** file and copy the value after **ADMIN_PASSWORD=**. Keep the file private.
3. Open the **Ports** tab in the bottom panel. Check that **Glypharyn (8088)** is **Private** and click its globe icon to open the app in a new tab. Sign in as **admin**. If the page opened early, refresh after startup. To retry startup, run `bash scripts/preview.sh` in the codespace terminal.
4. The new library is empty. Try **Discover** to add a sample title. To load your own backup instead, choose **Backup & Restore → Restore library** inside the empty app. Choose the file directly from your computer. Keep personal files out of the repository and editor. A restore stores the data on GitHub's cloud machine. With metadata enabled, Spring sends unmatched title searches, provider IDs and artwork requests to MangaBaka and MangaUpdates. To turn those off, set **METADATA_ENABLED=false** in **.env** and rerun the startup command before importing.
5. Export a backup before deleting or rebuilding the codespace. [Stop or delete the codespace](https://github.com/codespaces) when finished. Stopping ends active compute usage. Storage can still count toward your [GitHub quota](https://docs.github.com/en/billing/concepts/product-billing/github-codespaces).

The app uses the same Compose services as the local setup. Only the web port is forwarded. Keep the [forwarded port private](https://docs.github.com/en/codespaces/reference/security-in-github-codespaces).

## Run without Docker

Use the [Linux setup guide](START-HERE.md) for a single Spring Boot process serving the React app at http://127.0.0.1:8080. It uses Java 25 and MySQL 8.4. Building from source also requires Maven and Node. The packaged desktop build includes all frontend assets.

## Genres and tags

MangaBaka supplies initial genres and tags when a title is matched. Open **Genres & Tags** to browse counts, search, filter and edit across your library. Use **Add to title** to assign labels, including to an unmatched entry. Edit the two lists independently on a title page. A saved personal list survives metadata refreshes. **Reset to source** restores provider updates for that list. Removing a label across the library changes all currently affected titles.

**For You** uses your current genres and tags along with ratings, favorites, bookmarks, reading status, authors and format. Saved Discover titles contribute interests even before you add them. It looks for the same labels on retrieved candidates. A custom tag can help organize your library immediately. For it to affect a candidate's score, that candidate must have the matching tag. Explore more titles to expand the local candidate pool.

## Run with Docker Compose

Use Docker with the Compose v2 plugin, plus Python 3 for one-time password generation. From the extracted project root on Linux, run

```sh
python3 scripts/init.py
docker compose up -d --build --wait
```

On Windows with Docker Desktop in Linux container mode, run these in PowerShell

```powershell
py -3 scripts/init.py
docker compose up -d --build --wait
```

Open [Glypharyn](http://127.0.0.1:8088), use **admin** and read **ADMIN_PASSWORD** from the generated **.env** file. Keep it private. Python is optional if you copy **.env.example** to **.env** yourself and fill in three different random secrets of 24–64 ASCII characters. Initial setup creates the account only once. Changing the environment later does not reset a database password or an existing account.

The server binds to loopback. To turn off all external metadata requests before your first import, set **METADATA_ENABLED=false** in **.env** before starting. By default, title queries and cover requests go through Spring Boot to MangaBaka. Spring may use a public provider title for English reader search. It also sends public series identifiers to MangaUpdates and MangaDex for enabled feeds. Your ratings, progress and notes stay in MySQL. See [deployment](DEPLOYMENT.md) for native development, HTTPS, upgrades and backups.

## Try a small list first

1. Open **Import Center** and paste the following lines. You can also drop a UTF-8 file.

   ```text
   Solo leveling 121
   Nano Machine 230
   86 12
   20th Century Boys 100
   A Sample Title 120.10
   ```

2. Select **Preview import**. Inspect the title and chapter columns. Correct ambiguous splits, then confirm or skip each flagged row. Keep existing chapters is the default. Duplicate policies apply to the title after editing. The server checks again at write time.
3. Confirm. Jobs run in the background. **Cancel** stops remaining work. **Rollback** reverses unchanged entries from that job. Save the job log if you need to inspect conflicts. Review decimal labels manually if the numbers compare equal but have different text.
4. **My Library** opens a title's details. Set a reading status, rate in half-stars, enter notes and select existing collections or create one. **Match Review** lists unresolved online lookups. Review match on any detail page can correct a link.
5. In **Chapter Manager**, try **+1** followed by **Undo**. Progress and individual chapter records are independent. Choose several rows on one page for bulk actions.
6. **Discover** searches the provider. **For You** ranks candidates already retrieved, including popular titles. A larger, rated shelf gives the ranker more information.
7. **Backup & Restore** exports private JSON, CSV or text. Keep your original list and a separate database backup before importing thousands of titles.

For CSV, use title and chapter as the first two columns. A header beginning with title is optional. JSON accepts an array such as `[{"title":"86","chapter":"120.10"}]`. Quote numeric labels to preserve trailing zeros. Ordinary import takes titles and progress only. Use the recovery modes above for a full personal export.

## Project guide

- [Status and known limits](DEVELOPMENT_STATUS.md) · [Test report](TESTING.md) · [Roadmap](ROADMAP.md)
- [Architecture](ARCHITECTURE.md) · [Decisions](DECISIONS.md) · [REST reference](API_DOCUMENTATION.md)
- [Project scope](PROJECT_SPEC.md) · [Change history](CHANGELOG.md) · [Contributor guidance](AGENTS.md)

Metadata and release references come from [MangaBaka](https://mangabaka.org/), [MangaUpdates](https://www.mangaupdates.com/) and [MangaDex](https://mangadex.org/). This build targets personal, non-commercial use. Review its [data license](https://mangabaka.org/about/data-license) and applicable rights before using the catalogue elsewhere. The source archive contains no provider catalogue, copyrighted chapter scans, personal lists, database dumps or credentials.

## Calendar and alerts

The first browser sets a reader’s time zone automatically, even without Gmail. Asia/Kolkata is the fallback and the initial administrator zone. Under **Settings → Time zone**, select a city or use this device, then save. Another device or trip will not overwrite your selection. Historical dates and groupings follow the new setting. Source publication dates keep their original labels. The shared database backup keeps its India schedule.

In **Reading History**, Recently updated shows recorded forward reading progress. **Latest Updates** shows increases in linked catalogue totals observed after you added each title. A correction can count as an increase. Tap a card to compare this week, month or year so far with the previous full period. Weeks start Monday. An initial reading position is a baseline. Analytics retains its rolling windows.

Use **Settings → Updates** to enable individual publication changes, replies or the yearly recap for Gmail and Telegram separately. Each annual recap covers the last completed calendar year and is sent on an active check after New Year. A sleeping service can delay delivery. Keep the chapter and monthly options in the channel sections.

## Sorting and chapter labels

Use the arrow beside a sort field to reverse it. Choose a page number or enter it and press Go. Discover sorts its current page. For You builds recommendations incrementally. The completion check marks your personal reading status. Tap again to resume Reading. It leaves chapter numbers intact. Use the Completed filter or the dashboard count to find finished books. Deleting a collection removes only the grouping.

The chapter label stores the exact text such as 12.5 or Special A. Position controls the record order. History tracks changes to your reading position. The cover picker accepts images up to 8 MiB and saves a resized JPEG in the library and JSON backup.

## Check chapter links

Open **Compare chapter coverage** on a title. The counts refer to loaded chapters, including links from the main list and additional English matches. **Show gaps** narrows the list to chapters without a usable link. Where available, load older chapters or change the reading source. A range such as 0–6 remains a single label. Changing this filter never edits progress.

## Assisted matching

**Checking** means a background lookup is queued or awaiting retry. **Suggested matches** contains provisional links waiting for confirmation. **Later** holds titles you set aside.

In **Match Review**, choose **Review in batches**. This list covers all your unlinked titles ready for review, regardless of the filters below. Already linked titles, background checks and entries in Later stay out. Review a group or choose the whole queue. The app works through groups of up to 12. Online lookups send each title to the enabled catalogue sources. Pause finishes the current lookup. Choose **Discard scan** to start over. If you navigate away, return in the same tab and choose **Restore** while the preview is still in memory. The list is checked again before resuming. Changes to a checked entry invalidate the preview. Selections and confirmations always start empty. Reloading the tab or signing out clears the preview.

Compare the proposed name, alternative title, edition, author and chapter count. A close spelling is only a suggestion. Even a unique exact name can describe a different adaptation. Use **Compare & choose** to pick a specific result in the dialog. **Search manually** opens a full editor in place. Its **Use match** action saves that one entry immediately. Leave uncertain rows unchecked. Select the matches you want, choose **Review selection**, then **Confirm links**. No scan automatically accepts a suggestion. Saved names and chapter labels stay intact.

Use **Undo batch** before moving on. Previews and batch undo expire after 30 minutes or earlier if the server restarts or its cache fills up. An unchanged entry also has individual undo in Match Review. If a later edit blocks batch undo, use the individual controls for the others. Reload the list after changes in another tab or an interrupted save. Reloading drops unsaved selections.

## Delivery and conversations

In Settings, verify Gmail or connect a Telegram chat before choosing delivery. Use the All optional row to turn a whole column on or off. Some means only part of the column is on. Turning everything on uses the shared chapter lists. Review these lists separately, even if you only use the website. Turning a delivery channel off keeps the lists and title mutes. Password recovery and verification remain available.

Reply under any visible comment. The reply stays in the original conversation. Use the author reference above the reply to return to its immediate parent. Only the person you answered is eligible for a reply alert. A chapter mute leaves replies available. Dropped suppresses them.

Administrators can check the general inbox for Dropbox results. Select a result to open Database & Backup. Telegram follows the account activity setting. If delivery is interrupted, inspect backup history before retrying.

See [reading progress and edition sources](docs/READING_AND_SOURCES.md) for the ledger rules, corrections, rereading workflow and source permissions.

## Using Moriarty

Everyone has **Settings → Moriarty → My account**. Administrators also have **Admin panel → Moriarty → Everyone**. Pausing everyone preserves individual choices. Turn **Use external AI** off for local help. Read the privacy page for details.

Open the Professor emblem and ask “How do I connect Lily?” or “How many chapters did I read this month?” or use **Ask about this title**. Closing the panel keeps the current conversation in this tab until it expires. Clear it to start fresh. Find the guide, action history and eligible undo choices in Settings. Check proposed changes before approving. Review a stale proposal again.

In a search result, open **Compare titles** and choose two or three editions. Check their listed themes, creators and publication details. **Compare my fit** uses your Taste Analysis when available. Moriarty suggests a starting point only when all the selected titles have estimates and one has a clear lead with at least 60% fit.

Ask for **Unread chapters** and open **Plan a reading session**. Choose a chapter budget to see the shortest gaps first. These estimates use whole chapter numbers from the returned titles. Check special numbering and missing translations on the title page. Planning never marks anything read.

## Lily on Telegram

Use /start to find shortcuts, /lookup for a chapter, /session followed by a title to start reading and /batch for several updates. Review the proposed chapter changes before saving. Use /discard to abandon a pending batch. /forgotten looks for older titles, /mystery hides a pick until /reveal, and /why helps inspect alert eligibility. Use /professor to ask for help when available and /lily to return. Ordinary commands are available without an inference provider.

Administrators can use **Admin panel → Lily** to adjust conversational help and the Professor handoff, inspect Telegram attempts and open shared model settings. Linked reader controls remain separate from model review. The quill and book identify Lily in the website interface.

### Correcting a reading report

Open **Reading progress → Fix a mistake** and enter the last chapter you actually finished. A known sequence fills or clears intervening chapters automatically. If an earlier report covered eight chapters and only five still count, enter **5** when asked. The other three come off the original day. Choose **Undo correction** to restore it.

In Lily, use the revision shown by the title controls. Use `fix` for ordinary reading or `correct` for a separate reread. Supply a suffix such as ` / 5` only if Lily asks how many remain. An explicit reread count uses a command such as `read Winter special / 8`. A saved starting position by itself adds no activity.

### Reviewing a verified report

Open a title’s reading history and choose **Recheck evidence** beside the report. Compare any changed labels, ordering or missing chapters with the linked edition. A matching list can still contain a provider error. Rechecking leaves all reading records and totals intact.

### Correcting progress across several reading days

Use **Fix a mistake** and enter the correct chapter. When the chapter order is clear, Glypharyn adjusts activity automatically. If the order is unclear, choose the report that contains the corrected chapter and enter how many chapters in that report are still read. Use the endpoint to distinguish two reports on the same date. Earlier reports keep their credit. Later ones lose their credit but remain in history. **Undo correction** restores all of them together.

In Lily, use the correction command shown for the title. If Lily lists several reports, append ` / 2 / 5` to keep five chapters from report number two. Follow the page commands for longer lists. For one report, append just ` / 5`. Tap **Undo** to restore the previous progress.

If your position is correct but you overcounted a day, choose **Fix a reported count** instead. Check the date, original credit, current credit and totals. Save the lower number or cancel. The chapters and other days stay as they were. In Lily, open the title's reread controls and choose **Fix a reported count** or **Fix a reread count**. Use the report number and remaining count shown in the example. Review the changes and apply them only if the date and amounts are right.
