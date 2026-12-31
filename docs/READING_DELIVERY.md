# Reading notifications and Mail

V30 development. One installation owns the scheduled work. It uses the existing web service and database. No intelligence provider, paid service, extra worker or new environment variable is needed.

## First use

1. Open Admin → Mail → Email Configuration. This area shows the masked sender, setup status, connections and account mail errors. For an incomplete sender follow [Gmail configuration](CONFIGURATION.md). Keep the existing Gmail integration. Ordinary policy and template changes take effect from the database.
2. Check the connection. This checks authorization. To check receipt, deliberately send a test to the signed-in administrator’s verified mailbox and inspect the inbox and spam folder. No test is sent when opening Mail. Authorization, provider acceptance and receipt are distinct.
3. In Email Notifications open Shared policy, then review each channel’s limits, defaults and reader limits. Confirm policy changes. The default enables ordinary chapter and publication-completion alerts only where the reader already qualifies. Review new types before enabling them. Saving defaults affects readers without a saved channel choice. Changing channel limits constrains existing choices.
4. Readers use Settings → Lily’s updates. Verify an address, choose an email chapter list and configure series notices. The shared chapter lists can be selected without a Telegram connection. In Reading alerts & schedules choose Website, Telegram or Email. To receive only a threshold notice, enable Unread threshold and disable Chapter releases. Set five or ten as desired. Keep the email chapter list enabled. Changes to this schedule do not subscribe a disconnected mailbox or change another channel.
5. Choose a template in Email Notifications. Adjust subject, introduction, typeface, accent, brand text, built-in logo, spacing, progress and reading actions. Check mobile and desktop samples, then save. Restore default draft requires Save to take effect. A sample uses synthetic titles, safe internal links and a test subject. It goes only to the requesting verified administrator after confirmation, at most once per minute per instance. Samples never mark a reader alert sent.

## Precedence

| Order | Rule | Effect |
|---|---|---|
| 1 | Event exists for this reader and edition | A newly observed forward release on the same healthy source qualifies. A new source establishes a baseline. A total alone does not create an event. |
| 2 | Account and title | Bans, excluded titles, completed reading and dropped titles prevent new reading sends. Reading past a queued chapter suppresses it. A feed change or an invalid destination excludes stale delivery. |
| 3 | Channel enrollment | Website uses shared lists or the original inbox fallback. Email requires a verified address and the chosen chapter scope. Existing library and favorites scopes retain their meaning. Telegram requires a linked, active, unblocked chat, its chapter switch and a shared list match. Each chat has a separate record. Series completion uses the existing publication topic instead of the chapter list. |
| 4 | Shared policy | The master switch and enabled event set form the widest permission. Disabling a reading category here stops it for all channels. |
| 5 | Channel and administrator limit for this reader | Both must permit the category and delivery mode. Limits cannot opt a reader in. Administrators cannot rewrite an existing personal choice through this form. |
| 6 | Personal selection | A saved per-channel selection replaces the administrator default. The greatest applicable unread minimum wins. Disabled switches take precedence. A scheduled requirement or a disabled instant option requires digests everywhere in that channel’s policy chain. If no mode is allowed, delivery is off. |
| 7 | Timing and dispatch | The reader’s account time zone applies to all channels. The effective schedule and all quiet intervals apply. The dispatcher rechecks eligibility, current address or chat binding, title and timing before claiming. A send already handed off cannot be recalled. |

The ceiling for a channel initially allows every category, instant and scheduled modes, with a minimum of one. The initial reader default is instant, with a threshold of five if selected. Schedule choices are daily, twice daily twelve hours apart or Mondays. Equal quiet times mean no restriction. A quiet interval crossing midnight resumes the next day. Conflicting quiet periods without a common window suppress delivery. Configure the desired time and frequency through defaults or personal choices. The channel and reader limits may force scheduled mode and restrict allowed hours.

The sweep normally runs once per minute during active service. Sleeping or idle hosts can deliver late. Bundles use event creation time and the next local slot. Overdue work resumes when active, outside quiet hours. The configured group size is 1–12 items, eight by default. Telegram caps a digest at four cards. Website bundles release inbox rows at the scheduled time. They do not merge the reader’s separate title actions. Optional priority puts series, season and threshold events first. A pass handles at most five external batches per channel and locks up to 30 candidates at a time.

## Evidence for each event

| Event | Trigger and limits |
|---|---|
| Chapter release | Uses the existing release high-water mark and the current saved position. Original labels are preserved. |
| Threshold | Counts distinct, unambiguous linked chapter labels ahead of the saved position in the available feed. This is a lower bound. Gaps, totals, ranges and conflicting destinations do not create unread counts. One threshold alert per saved position and minimum replaces the corresponding release. Later releases can still use ordinary alerts when both types are enabled. |
| Series completion | The existing publication-change monitor observes a transition from a known state to finished, for a subscribed title without a manual override. This never marks the reader finished. |
| Season, translation and alternate source | Admin → Mail → Email Notifications → Confirm a catalogue event. Verify the event with the actual publisher or source first. Search for the exact edition, select the event and specify the linked chapter. Confirm once. An administrator supplies the event classification. A lone chapter, a long publication gap or a provider prediction does not establish the event. The app requires a saved HTTPS destination for the label and checks each reader separately. These are assisted announcements, not autonomous detection. |
| Reminder | Optional Sunday reminder for one active title last read over seven days earlier. No catch-up if the entire Sunday was missed. |
| Milestone | Optional recorded manual progress to chapters 10, 25, 50, 100, 200, 500 or 1000. The sweep looks back one hour and rechecks the current position. |
| Digest | Uses a dedicated template for eligible events that reach their scheduled slot together. |

Read next requires a known consecutive destination. Latest requires a known destination for the listed label. Identical actions collapse. Missing links remain absent. All chapters opens the correct title section and Manage alerts opens the reader’s preferences. A previously stored link can go offline. No network availability claim is made.

## Delivery records and recovery

Open Queue & delivery activity. Choose a channel or all, event, reader and UTC date range. Search by state, reason, reader or identifier. Totals count event records and attempted handoffs per event, not distinct provider requests or billable usage. Existing authentication, replies, account emails, old pending releases, recaps and other legacy publication topics retain their original delivery paths. The new log covers routed reading alerts. It is not a historical Gmail mailbox or a read-receipt service.

- Website success is Published. Email and Telegram success is Accepted. No receipt is inferred. A failed channel does not advance another. A paused chat does not block email.
- The owner, channel, chat slot, kind and event key identify a send. Identical keys cannot queue twice while retained. Duplicate counts measure repeated insert attempts, excluding events suppressed earlier by the feed baseline. The gap between different manual announcements of the same kind for one entry defaults to 24 hours and permits 0–168 hours.
- Temporary unavailability or a definite rate-limit rejection uses Retry. The default allows three automatic attempts including the first, 15 minutes apart. Set 1–8 and 1–1440 minutes. A definite rejection or exhaustion stops at Failed. Fix the cause before confirming one manual retry after a minute. Cancel only Queued or Retry. Cancellation is final. No automatic replay follows an opt-in.
- Uncertain includes lost acknowledgements and a Sending claim interrupted for ten minutes. Inspect provider evidence independently. No automatic or manual resend is offered for this state. This favors avoiding duplicates over trying to guarantee receipt.
- Settings use revision checks. Reload before editing stale forms. Reverse a policy change by restoring the earlier choices and confirming. A sent notification cannot be undone. A queued item may be cancelled. Undo a Lily collection addition in Settings → Action history if the edition revision still matches. This removes the membership and keeps the collection.
- Delivery records age out after 45 days, potentially sooner on account, entry or source inbox deletion. Do not put credentials, private links or reader information in templates.

Follow [backup and recovery](../BACKUP_AND_RECOVERY.md). Rehearse upgrades on an isolated copy with outbound credentials absent. Inspect restored pending work before reconnecting a sender. Disable reading notifications or cancel stale records before restoring provider access. A backup can predate a successful external handoff. Never run two senders against different copies.

## Acceptance evidence and outstanding checks

On a disposable native MySQL 8.4 instance, a baseline followed by one forward change produced one published website record, one email retry, one Telegram retry and no record for a paused second chat. Stale settings, retries of published events and cross-account selection reuse were rejected. All nine templates rendered using the sample API. The edited subject, channel schedules, threshold and cancellation persisted after application restart.

An isolated fake transport exercised the actual queue. A successful handoff stayed single on a second pass. Five known links produced next and latest actions. An uncertain submission stayed single. Two different due events shared one digest, duplicate event keys coalesced and muting before dispatch prevented a queued send. No real mailbox, chat, hosted scheduler or production data was used. Test live receipt with a consenting administrator and an isolated connected chat before rollout. Validate dark mode and images in actual clients. SVG support varies. Recheck provider quotas independently.
