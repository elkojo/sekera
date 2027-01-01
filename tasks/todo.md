# Sekera: current work

## Phase 0, test 1: relays

- [x] Script that publishes encrypted dummy events and checks them later (`tools/relay-test`)
- [x] Published on 2026-12-31 to 10 relays
- [ ] Check now and then: `node tools/relay-test/relay-test.mjs check`
- [ ] Final check on or after 2027-01-14, then choose the default relays

## Phase 1: core

Pure Kotlin, no I/O. Runs on the JVM (Android app) and JavaScript (web app).

- [x] Gradle project with a pinned wrapper
- [x] Currencies with fixed decimals, including SAT. Reading and writing amounts.
- [x] Exchange rates as decimal text, conversion without floating point
- [x] Splitting an amount by weights without losing a unit
- [x] Entries (expense, income, repayment) and the rules that reject bad ones
- [x] Operations and the group state calculated from them, with history and conflicts
- [x] Balances, rounded once at the end
- [x] Suggested payments
- [x] Tests: random data on both platforms
- [x] Update CLAUDE.md

### Review

- 20 tests on the JVM and 19 on JavaScript pass. The extra one compares our currency table with Java's.
- Eight deliberate mistakes were put into a copy of the code. The tests caught all of them.
- Changed from the plan: shares are calculated in millionths of the smallest unit instead of exact fractions, because fractions can grow very large in big groups.
- `core` uses no library except the Kotlin standard library.

## Phase 2: Android app, offline

- [x] Storage format for operations, database
- [x] Groups and members: create, edit, inactive members, "this is me", remove from phone
- [x] Entries: all kinds, several payers, three split types, other currencies
- [x] Exchange rates by hand, or automatic from frankfurter.dev as an opt-in
- [x] EUR as the default currency of new groups
- [x] Balances, suggested payments, mark as paid
- [x] History, deleted entries, restore
- [x] Encrypted backup and restore
- [x] English and Czech
- [ ] Try it on a real phone with GrapheneOS

### Review

- Tested on an Android 16 emulator without Google services, in flight mode: a whole trip through the real interface, and a backup restored on an emptied app.
- Not tested: a real phone, Android 8 (the oldest supported version), large text sizes, right-to-left languages.
- Leaving a half-filled form with "back" discards it without asking.

## Phase 3: sharing

- [x] Every operation is signed by its phone. Old groups and old backups are converted.
- [x] `sync` module: encryption, relays, repair, invites, update files, new group secret
- [x] Share screen: QR code, invite link, phones with access, update file, relays, mute
- [x] Join by QR code, link or pasted text, then "Who are you?"
- [x] Notifications, check interval, instant mode, start after a reboot
- [x] History shows who made a change
- [x] Page behind the invite link (`web/invite`)
- [x] Publish that page
- [ ] Real phones: GrapheneOS, camera, battery use, files from Signal and WhatsApp
- [ ] Link a Nostr profile with Amber

## First test version on Zapstore (v0.1.1)

- [x] README, licence, icon, `zapstore.yaml`, release workflow
- [x] Release build tried on an emulator, with backup, reinstall and restore
- [x] Public repository `elkojo/sekera`
- [x] Signing key and GitHub secrets (owner)
- [x] Tag `v0.1.1`, check the signed APK. `v0.1.0` was never released: a test ran out of time on GitHub.
- [x] Claim and publish with `zsp` (owner). Listed on 2026-12-31.
- [ ] See whether Zapstore picks up the next release by itself

## Version 0.2.0: icon, appearance, tagline

- [x] New icon: the axe at 45 degrees splits a bill
- [x] Appearance: system, light or dark
- [x] Tagline under the name: "debt tab", in Czech "kdo má u koho sekeru"
- [x] Tests and lint pass. The shrunk release build was tried on an emulator (Android 16) in English and Czech.
- [x] Released on GitHub. Zapstore did not show it within 4 minutes.

## Version 0.2.1: icon again

- [x] The axe is larger, turned like the owner's sketch, and cuts between the two halves of the bill
- [x] Simpler axe for notifications, clear next to the clock
- [x] Fixed: if Android refused to start instant mode in the background, it stayed off until the app was restarted. Now it starts when the app is opened. Checked on an emulator by blocking the start; there is no automatic test for it.
- [ ] Zapstore shows 0.2.1, by itself or after `zsp publish`

## Version 0.3.0: the owner's list of 2027-01-01

Decided by the owner: must say who they are before the first change, combo box for the interval, text size 85 to 150% in 5 steps, updates installed from within the app.

- [x] 1. Notification icon: larger and heavier axe
- [x] 2. "Somebody added": a phone that joined has to choose its member before it changes anything, with "I am not in the list"
- [x] 3. Larger tagline
- [x] 4. "Check for changes" as a combo box
- [x] 5. Pull down to check now, in the group list and in a group
- [x] 6. Text size, and repair the three-part buttons that cut off long words
- [x] 7. App updates, off by default: never, 1 day, 1 week, 1 month, and "Check now"
- [x] 8. Backup without a password, or with any password
- [x] Tests, lint, release build on an emulator in English and Czech
- [x] On Zapstore since 2027-01-01, published by the owner with `zsp publish`. Not picked up by itself within 15 minutes.
- [ ] On real phones: status bar icon, update from 0.3.0 to the next version from within the app

### Review

- Cause of "Somebody added": the creator of a group is linked to a member at once, but whoever joins had to tap "Who are you?" and could ignore it. Two phone tests failed before the change and pass now.
- The old icon was as wide as others, but thin. The new one has about 40% more ink.
- Tried from 80% to 200% font size: only the three-part buttons broke.
- The update was tried with a build called 0.2.0, which found and downloaded the real 0.2.1 from GitHub. Android then refused it only because the emulator is not an ARM phone. The very last step is therefore untested.

## Version 0.4.0: missed notifications, CSV, quicker entries

Decided by the owner: notify about every change by others, no check every 5 minutes after all (Android delayed it to 9), battery exemption only in the settings, a gear for the settings, weight box on the left and the calculated amount on the right.

- [x] Notifications: never lose one when Android stops a sync, also for changes found while opening the app, say when Android blocks them or limits the background
- [x] Gear for the settings, "Join" as a tinted button
- [x] Split by weight: weight first, amount last
- [x] CSV export and import (planned for Phase 4)
- [x] From the idea list: F1 text search, F3 sums, F4 all or none, F6 copy, F20 and V17 time, F31 same people, F43 give the rest to one person, F2 archive, F34 what the bank charged, V1 avatars, V3 header, V5 what an entry means for me
- [x] Tests, lint, release build on an emulator in English and Czech
- [x] Released, and on Zapstore
- [ ] On the owner's phone: does the icon appear now? If not, look at "Last check in the background" in the settings.

### Review

- Proven cause: a sync that Android stopped between storing and announcing a change lost the notification. The new test fails on the old code.
- Also silent before: changes found while the app was open or being opened, entries without a part for the user, blocked notifications (said only in the settings). Which of these the owner saw is not known.
- The trip test left its group on the phone and failed when run twice. It cleans up now.

## Version 0.5.0: safety, trust, languages

Decided by the owner: language as a setting, Slovak, all four functions below, optional password for the automatic backup.

- [x] Language: system, English, Czech, Slovak. Also on the invite page.
- [x] F36 automatic backup to a chosen folder, weekly, keeps the last 5 of this phone
- [x] F29 "Why this balance?": totals and entries behind it
- [x] F12 reminder text through any app
- [x] V2 entries grouped by month, with a sum
- [x] Tests, lint, release build on an emulator in all three languages
- [x] Released, and on Zapstore

### Review

- No change of the stored group data. 0.4.0 and 0.5.0 work together.
- Tried on the emulator with a real folder: 7 backups leave the newest 5, another file stays, the file opens with the password, a missing folder gives a warning on the main screen. The next run is planned in 7 days. A run by Android itself after a week was not waited for.
- The language setting for Android before 13 was tried on Android 16 with the switch forced. Not tried on a real old phone.
- The Slovak texts were written by Claude. The owner checked them on 2027-01-01.

## Towards 1.0

- [x] Owner, real phones: sharing by link and QR code, notifications on GrapheneOS, update files through Signal and WhatsApp (all work, reported 2027-01-01)
- [x] Install steps for friends, in the README and in Czech
- [ ] Try Google's "advanced flow" on a stock phone when it is available here, and correct the steps
- [x] Slovak checked by the owner (2027-01-01). Mistakes are corrected when somebody reports them.
- [ ] Relay test on 2027-01-14, then choose the default relays
- [ ] Remove `signAgain` just before 1.0.0

## Version 0.6.0: quicker and safer entry

Chosen by the owner. No change of the stored data.

- [x] "Who are you?" opens by itself after joining (reported by the owner: easy to overlook before)
- [x] F22 ask before typed text is thrown away, F21 undo after deleting, F39 possible duplicate
- [x] F13 mark everything as paid, F1 and F30 filters, F27 equal split with extras
- [x] Tests, lint, release build on an emulator
- [x] Released, and on Zapstore

## Phase 5, first test: does the protocol work in a browser?

- [x] Same keys, encryption and signatures as the Android app, in both directions
- [x] `core` in a browser gives the same balances
- [x] Read and write on the default relays from a web page

Result of 2027-01-01, in a separate copy, with an invented group: `sync` runs in JavaScript with `nostr-tools` 2.27.0, `@noble/curves` and `@noble/hashes` 2.4.0 behind the `Nostr` interface. All 13 sync tests pass in Node. Chrome on a computer read and wrote on all four default relays. Protocol code: 480 kB, 144 kB compressed. 1,000 operations were decrypted and checked in 0.4 s. Not tried: Safari, Firefox, a real phone.

- [ ] Push from an Android phone to an iPhone (needs an iPhone)

## Phase 5, first version of the web app (2027-01-01)

- [x] Move groups, syncing, news and the entry form to `shared`, used by Android and the web
- [x] Join by link, who are you, entries, balances, add, edit, delete with undo, mark as paid
- [x] English, Czech, Slovak. Light and dark.
- [x] Opens and works offline, sends later. Only one active tab.
- [x] Invite page: "Continue in the browser"
- [x] Shown to the owner, who asked to publish it
- [x] `pages.yml` tests, builds and publishes `:web:site`
- [x] The owner tried the web app together with the Android app: works
- [ ] Try it on a real iPhone
- [x] README and install guide: mention the web app
- [x] Edit a group, search and filter entries
- [x] Create a group
- [x] Show the QR code of an invite, and a better pencil
- [x] Change history, restoring deleted entries, "Why this balance?"
- [x] Backup and update files. The backup format moved from `android` to `shared`, unchanged.
- [x] Fetched exchange rates, CSV export and import. The rules for rates and for reading tables moved from `android` to `shared`.
- [x] Settings, scan a QR code, mute, archive, relays, remove access, copy, same people, reminders. Menus as in the Android app.
- [x] Message about a new version, and notifications while it is open
- [x] Tried by the owner on real devices on 2027-01-01: a notification in Brave on a computer, and scanning an invite with the web app
- [x] Home page with an introduction, three ways to use Sekera, questions, in three languages. The title of the web app leads there.
- [ ] Next: iPhone and push test (see `docs/Feature_Ideas_R14.md`)
- [x] Android 0.6.1: invites use sekera.app, and saving "Edit group" no longer undoes what others changed while the form was open

Checked: 19 phone tests, unit tests, lint and the shrunk Android build. Two Chrome profiles over the real relays: an entry arrived in 0.3 s, and one made offline arrived later. The main steps also in Firefox and WebKit, the engine of Safari.
Not checked: real phones. The shrunk Android build was only built, not opened.

Not in this version: creating groups, settings, backup, history, fetched exchange rates, update files, push.
nos.lol and nostr.mom refused connections during the tests (429, too many). The other two were enough.

Known limit, also on Android: if two people edit the same person in a group before hearing of each other (for example offline), the later save wins as a whole. A rename can then be lost, and has to be typed again. Entries have a history for this, people do not.

Fixed on 2027-01-01, in both apps: a relay that did not answer delayed everything to the other relays by up to 20 seconds, and several changes added up. Each relay has its own queue now (`SyncerTest`). Android has it since 0.6.2.
