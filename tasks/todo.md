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
