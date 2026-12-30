# The Star Atlas welcome tour

Every signed-in reader has **Settings → Welcome tour → Replay welcome tour**. Use the shortcut at the top of Settings. The latest approved tour starts on its first scene each time. Close, Escape or Done returns to Settings. A replay works equally for an older account, a reader who skipped or finished and an administrator previewing the experience. It makes no progress requests and changes no titles, settings or history.

## Edition 2

The approved Cinema layout uses midnight mint, editorial headings and short instructions. Lantern Hall opens the journey. Reading Nook introduces My Library. Silk Bookmark marks the chapter screen. Star Atlas appears once in Discover. Wisteria Bridge accompanies Lily's optional Telegram scene. Living Gallery brings daylight to the final screen. A consistent dark gradient and mint controls carry across the changes in colour. The images are original project artwork. Keep the master artwork outside the production bundle. Use the optimized copies under [art](../frontend/src/art) and preserve the logo and login artwork.

| Scene | What to check in the product |
| --- | --- |
| Welcome | Display name or username, supported reading formats |
| My Library | Add, import, collections, bookmark and favourite |
| Chapter Manager | Progress, Fix a mistake, Rereading status versus a separate reread, Completed versus publication Finished and the Dropped warning |
| Discover | Search, Trending, reader links and For You prerequisites |
| Lily | Connection through Settings and optional alerts |
| Your space | Appearance, email, Telegram and personal export |

The two practice controls use a fictional story in memory. They disappear when the dialog closes. No dashboard checklist, third-party tracking, new provider or AI call is required. Readers can try the controls again without tasks or reminders.

## Automatic display

1. [Profiles](../backend/src/main/java/com/mangavault/auth/Profiles.java) creates readers at step 0 when VAULT_WELCOME is enabled. Public and invitation registration use the same creation path as manual accounts. Sign in successfully to see the tour. Existing accounts migrate with NULL and receive no automatic prompt.
2. [The app shell](../frontend/src/main.tsx) imports [Welcome](../frontend/src/Welcome.tsx) on demand. Back and Next save steps 0 through 5 on the current account via PUT /api/me/welcome. An interrupted session resumes at its last saved step. When two sessions are active, the latest accepted step wins until dismissal.
3. Skip, Escape and completion save 6. Late progress cannot reopen a dismissed journey. Completion opens My Library. A failed final save warns the reader that the tour may reappear. Failed artwork leaves text and navigation usable.
4. Set VAULT_WELCOME=false and restart to suppress automatic onboarding. Accounts created while off remain exempt. Re-enabling allows previously interrupted accounts to resume. **Keep manual replay independent of this switch.** Full database snapshots include the preference. A personal reading list export has no effect on it.

## Updating the journey

Review the six rows above for every release. Keep minor copy changes in the same edition. For different step counts or a new edition, preserve old completed and exempt states, migrate pending positions explicitly, and update both server bounds and client rendering. Avoid reusing value 6 for a new step. Offer significant updates to existing readers through a separately dismissible introduction. Keep replay pointed at the current edition.

The V28 candidate keeps Lily’s six scenes intact. Check that Settings → Moriarty → My account is present for administrators and readers, including during a global pause. Only the Admin panel includes Everyone. Replay the separate Moriarty guide after both switches are on. Preserve her warm, graceful and welcoming guidance. Moriarty speaks with analytical restraint and occasional dry wit. Use the approved A5 Professor emblem in the assistant, including its compact toolbar treatment. When enabled, Ask Moriarty → Guide opens a separate four-step introduction with Skip and replay. It covers the division of roles, estimated compatibility, confirmation and privacy. Check guide access after opt-out and global suspension. Use the dedicated character responses for lore. Keep birthdays and rivalry out of routine onboarding.

Use [the browser tests](../frontend/e2e/welcome.spec.ts) and [the account test](../frontend/e2e/z-readers.spec.ts). Check small phones, landscape and widescreen, long names, keyboard focus, reduced motion, zoom and missing images. In the network panel confirm no tour images load on a dismissed reader’s normal visit. The six mobile WebPs total 878,380 bytes. From 721 CSS pixels the browser selects 1536 × 1024 desktop artwork (3,212,574 bytes across all six scenes). Each step requests only its selected image. If a desktop image fails, the mobile copy is the fallback. Lantern Hall shows Lily pulling a book by its spine at both sizes. The edition stays at 2 so this refinement never restarts a dismissed tour. Recheck after changing assets. Record the edition, changes and test results in the release notes.
