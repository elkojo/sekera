# Sekera

A free and open source app for splitting group expenses. It has sharing and notifications, and nobody has to run a server. In Czech, "mít sekeru" (to have an axe) means to owe money.

Revision R27, 2027-01-01. This file must keep the name `CLAUDE.md` so that Claude Code loads it. All other project documents use `_R00`, `_R01`, and so on.

**Status:** Phases 1 to 3 are done: groups can be shared between phones. The owner tried sharing, notifications on GrapheneOS, and update files through Signal and WhatsApp on real phones, and all of it works (reported 2027-01-01). The relay test of Phase 0 runs until 2027-01-14, see `docs/Relay_Test_R00.md`. Early test versions are published on Zapstore, so that the owner can install them easily. CSV import and export exist since 0.4.0, automatic backup and Slovak since 0.5.0. The first version of the web app is published since 2027-01-01. The owner tried it together with the Android app on real devices on 2027-01-01, and it works. It was not tried on a real iPhone yet. The web app has all functions of the Android app except notifications while it is closed and automatic backup. Next: the iPhone and push test, and the rest of Phase 4.

## Decisions

Chosen by the owner on 2026-12-31. Do not reopen them without a new reason.

| Topic | Decision |
|---|---|
| Name | Sekera |
| Android app ID | `io.github.elkojo.sekera`. It cannot change after the first release. |
| Transport | Public Nostr relays, end-to-end encrypted. No server of our own. |
| Signal, WhatsApp | Used to send invite links and encrypted update files through the Android share sheet. No automatic sync through them. |
| Platforms | Android first, and it must work fully on GrapheneOS. Then a web app (PWA) for anyone, on every system: iPhone users, and people who neither want to install an APK nor have Zapstore. |
| Sign-in | None needed. The app creates a key silently and the user types a name. Nostr users can link their profile with Amber. |
| Notifications | Periodic check, with the interval chosen by each user. Instant delivery is an opt-in. |
| Extras in v1 | Multiple currencies including satoshi, CSV import and export. No Splitwise import. |
| Repayments | The app only keeps track of the debt balance. Repayments are marked as paid. No payment QR codes and no Lightning payments. |
| Distribution | Zapstore, direct APK installation, or the web app. Not Google Play. No registration with Google as a developer. |
| Currencies | Each group has a default currency, for example CZK. Every single entry (expense, income or repayment) can use another one, for example EUR or `SAT` (whole satoshis). |
| Default currency of a new group | EUR, can be changed while creating the group |
| Exchange rates | Typed by hand, or fetched automatically if the user turns that on. Off by default. |
| Licence | GPL-3.0 |
| Who made a change | Somebody who joined must say who they are before changing anything |
| Text size | 85, 100, 115, 130 or 150 %, multiplied with the Android font size |
| App updates | For people without Zapstore: check never (default), every day, week or month, or on demand. Downloads and installs from within the app. |
| Backup password | Optional, and of any length |
| Automatic backup | Off by default. Every week, keeps the last 5 files. Optional password, asked once and stored on the phone. |
| Languages | English, Czech and Slovak, chosen in the settings. The default is the language of the phone. |
| Main screen | A gear opens the settings, which also hold backup and import. "Join" is a tinted button. |

### Defaults chosen by Claude, not yet confirmed by the owner

- Every member can edit and delete every entry. The change history shows who did what.
- A group's default currency cannot be changed after its first entry.
- Android `minSdk` is 26, the minimum of the Quartz library.
- The web app comes after the Android v1 release.

## Scope

### Version 1 (Android)

- Groups with a name, currency and members. A member can be just a name, without the app.
- Default weight per member (a couple counts as 2). Members can be made inactive.
- Expenses, incomes (negative expenses) and repayments ("mark as paid").
- One or more payers. Splits: equal, by weight, exact amounts.
- Balances, and a "who pays whom" list with few transfers.
- Change history for every entry, and restore of deleted entries.
- The entry form starts with the group's default currency, and the user can switch it for that entry. The rate is typed by hand, or fetched automatically if the user turned that on. A fetched rate can be edited.
- Invite by link or QR code.
- Update files that can be shared through any app.
- Notifications with a selectable interval, and mute per group.
- CSV export and import.
- Backup to a file, encrypted if the user types a password. Automatic every week if turned on.
- "Why this balance?": the sums and entries behind a balance.
- Reminder text with a debt, sent through any app.
- Check for changes on demand by pulling the list down.

### Version 2 (web app)

Join a group, see balances, add and edit entries, mark as paid.

### Later, only if asked for

The rolling list of ideas is `docs/Feature_Ideas_R14.md`, or its latest revision. Nothing in it is decided.

Recurring expenses, receipt photos, categories and statistics, switching debt minimization off, UnifiedPush, Tor.

### Never

Ads, analytics, accounts, making payments, Google Play services or Firebase, a server that we must operate.

## How it works

### Principle

Every phone holds the complete group data. Relays are only a mailbox and may lose anything at any time. The app must be fully usable offline.

### Data: a log of signed operations

A group is a set of immutable operations. The current state is calculated from that set and is never synced itself.

- Each operation has: ID (hash of its content), format version, device key, sequence number per device, Lamport clock, wall-clock time, type, entity ID, payload and signature.
- An edit is a new operation holding the complete new version of the entry. The highest `(Lamport clock, operation ID)` wins. A delete is also an operation.
- An edit records which version it was based on, so that conflicting edits can be shown in the history.
- The result must not depend on the order in which operations arrive. Duplicates must have no effect.
- Operations of an unknown type or newer version are kept, and the user is told to update the app.

### Money rules

- Amounts are integers in the smallest unit (`Long`). Never use `Float` or `Double` for money.
- Each currency has its own number of decimals. CZK has 2, JPY has 0, `SAT` has 0.
- 1 BTC = 100,000,000 SAT. `SAT` is our own code, not an ISO 4217 code.
- An entry in a foreign currency stores the original amount, the rate (as decimal text), the rate's date and source, and the converted amount. Past balances must never move when rates change.
- Balances are always calculated in the group's default currency.
- The amount field accepts sums such as `12.50 + 3`. `calculate` uses fractions and rounds once at the end.
- **Never round the shares of single entries.** Store the total and whole-number weights, calculate shares in millionths of the smallest unit, and round only the final balances (largest remainder, sum stays zero). Shares are rounded to whole units only for display.
  - Rounding every entry leaves several tiny suggested payments that nobody owes. Rounding once at the end does not.
- Who pays whom: repeatedly match the largest debtor with the largest creditor. This needs at most n - 1 transfers. The true minimum is NP-hard and not needed.
- Do not suggest payments of 5 smallest units or less (0.05 CZK, 5 SAT). Treat such a balance as settled.

### Encryption and transport

- Each group has a random 32-byte secret. A Nostr key pair for the group is derived from it with HKDF.
- Operations are encrypted with NIP-44 and published as events signed by the group key. Phones fetch them by filtering on the group's public key.
- Inside the encryption, each operation is signed by the device key of its author. Members therefore cannot impersonate each other.
- Event kind: 78 (NIP-78). Nine of ten tested relays accepted it.
- Each group stores its own relay list (3 to 5 relays), which members can change.
- **Repair:** phones keep the original signed events. Gaps in the per-device sequence numbers reveal missing operations, and any member's phone can publish a missing event again unchanged. Use NIP-77 comparison where a relay supports it.
- **Removing someone's access:** create a new group secret, encrypt it separately to every remaining device, and publish the history again under the new secret. Old invite links stop giving access to new data. The removed person keeps what they already had.

Rejected alternatives:

| Alternative | Reason |
|---|---|
| Marmot (MLS group encryption) | Complex, and we want new members to read the full history. Forward secrecy matters little here. |
| One gift wrap (NIP-59) per member | Multiplies the number of events, and new members would not see the history. |
| Delta Chat mini app (webxdc) | Everyone would need a supported messenger. |
| Direct phone-to-phone (iroh) | Both phones would probably have to be online together. |
| Syncthing or Nextcloud folder | Too hard for non-technical friends. |

### How sharing is built

- `sync` holds the protocol and knows nothing about Android. `Syncer` in the app runs it.
- One event carries as many operations as fit into 20,000 bytes. A relay sees neither how many there are nor who wrote them.
- Normal sync reads everything from 2 days before the newest known event, because clocks and relays can be slow. Once a week, or when numbers are missing, it compares everything and sends what the relay lost.
- Syncs can overlap. Each relay has its own queue, so that one that hangs delays no other. A waiting sync uses the result of an attempt that began after it. A group moves to a new secret only when no sync uses the old one (`keepingKeys`).
- A phone moves to a new group secret only after a relay has the announcement under the old secret. Otherwise the others could never follow.
- Removing access needs a connection. If two people do it within the same seconds, the group can split. Then one of them needs a new invite.
- An invite never replaces a secret that still works. It could be old, or a trick by somebody who was removed.
- A phone announces itself after joining. Without that it would be left out of the next secret.
- When the relay list changes, the previous list is used as well, because others may not know yet.
- While the app is open, or in instant mode, it listens on all relays. Android tells it when there is a network again.
- Nothing runs in the background until a group is shared, except the check for a new app version if the user turned it on.
- Default relays: nos.lol, relay.primal.net, offchain.pub, nostr.mom. Review after the relay test ends.
- The first app version stored unsigned operations. `signAgain` converts them, also from old backups. Remove it before v1.0.0.

### Identity

- Members are entries in the group. A device claims a member with "This is me". One member can have several devices. Whoever creates a group is linked at once. Whoever joins is asked in a dialog as soon as the data is there, and again before the first change, otherwise the others would read "Somebody added". Until then the group list shows "Who are you?". The claim is stored together with the change.
- The device key signs all operations. Amber (NIP-55) signs one statement that links the Nostr profile to the device key, so it is not needed for every expense.
- The app never asks for, sees or stores an `nsec`.
- Lost phone: restore the backup file, or have a friend send a new invite and claim the same member again. The backup holds the group secrets but not the device key, because two phones must never sign as the same one.
- Linking a Nostr profile with Amber is not built yet.

### Sharing

- **Invite link:** `https://sekera.app/#<data>`, holding the group secret, relays and group name. The part after `#` is not sent to the web host. The same data goes in the QR code. The page is `web/invite/index.html`. Without an invite in the address, the same page introduces Sekera (see "Home page"). GitHub Actions publishes it, together with the web app in `app/`, after every change on `main` that concerns them. So a push to `main` goes live. The domain belongs to the owner (Namecheap) and points to GitHub Pages since 2027-01-01. GitHub forwards the old address `elkojo.github.io/sekera/`, which is in older invites and in Android up to 0.6.0. Never move the web app to another address without need: browsers keep the data separately for each one. The page opens the app through `sekera://join#<data>`.
- Anyone with the link can read and change the group. The app must say so when sharing it.
- **Update file:** an encrypted file with the same signed events that go to relays. It is sent with `ACTION_SEND` and opened from Signal, WhatsApp, email or a file manager. Importing it twice must have no effect. This also works as sync when no relay is reachable.

### Notifications

- **Interval:** off, 15 min, 30 min, 1 h, 3 h, 6 h, 12 h or 24 h. The default is 15 min. This uses WorkManager, whose minimum is 15 min. A check every 5 min was tried and left out by the owner on 2027-01-01: Android delayed it to 9 min, and instant mode is better for that. Android may delay checks to save battery, and the settings screen must say so.
- The settings show the last check in the background, and offer the battery exemption if Android limits the app. The owner wants this only there, not as a question while sharing. Without that, changes may only arrive when the app is opened.
- **Instant (opt-in):** a foreground service of type `specialUse` keeps a relay connection open. Turning it on asks for the battery exemption.
- Notify about every new, changed or deleted entry and every new member, also if it does not affect me (decided by the owner on 2027-01-01). Never about my own changes. Imports and first sync give one summary at most.
- Only the group on the screen gives no notification. It shows a message at the bottom instead. Opening a group removes its notifications.
- Storing and announcing received changes must not be interrupted. Before 0.4.0 Android could stop a sync in between, and then nobody ever heard of the change.
- Notifications are created on the phone after decryption. No content goes through a push service.

### Exchange rates

- Source: [Frankfurter](https://frankfurter.dev/) v2, for example `https://api.frankfurter.dev/v2/rates?base=BTC&quotes=CZK&date=2026-07-01`. It is open source and needs no key.
- Checked on 2026-12-31: it returns CZK, EUR, USD and BTC, has past BTC rates, and allows browser requests (CORS).
- For `SAT`, always ask with `base=BTC` and calculate the inverse ourselves. The service gives only about 5 significant digits in the other direction.
- Convert `SAT` through BTC. Example: at 1 BTC = 1,130,568 CZK, 100 CZK is about 8,845 SAT.
- `Rates` in `shared` has the rules for both apps. Each app only brings its own download. The page allows the address of the service in its CSP.
- If the service fails, the form keeps the rate last used in the group, says that no rate could be fetched, and lets the user type one.
- The service is contacted only when the user picks a foreign currency or changes the day, and only if automatic rates are on. A rate typed by hand is never overwritten by a change of the day.

### Web app

- It is for anyone, not only for iPhones (the owner, 2027-01-01). Many people do not want to install an APK and do not have Zapstore. Test it in Chrome and Firefox on Android as well as in Safari.
- It is a static page (such as GitHub Pages) with no server logic. The core is shared through Kotlin/JS.
- iOS has no periodic background sync, so without push it updates only when opened.
- Web push works on iOS only after the app is added to the Home Screen and the user has allowed it with a tap.
- **Idea to test:** the iPhone shares its push address and its own VAPID key inside the encrypted group. A friend's Android phone then sends the push directly to Apple. Browsers may not be able to send it, so iPhone to iPhone may not work.
- **Trap:** a Home Screen app has separate storage from Safari. If the user joins in Safari and then installs, the group is gone. Guide them to install first and join second.
- iOS can still delete stored data, so the app must recover from relays and the invite link.

### Home page

Decided by the owner on 2027-01-01.

- `sekera.app` has two faces at one address: with an invite after the `#` it shows only the invite, otherwise the introduction. The address of invites must never change.
- Three cards: in the browser, as an app from the browser (PWA), Android app (Zapstore or APK). The best one for the device comes first and is marked. On iPhones that is the Home Screen, because of the separate storage.
- One drawn picture instead of screenshots, one page with questions that unfold. Search engines may list it. No note about a test version: nothing is collected, and everybody takes care of their own data. The questions say so.
- English texts are in `index.html`, Czech and Slovak in `home.js`. The language is shared with the web app. `icon.svg` is a copy of `metadata/icon.svg`.
- GitHub is asked for the newest APK only when somebody taps the download.
- In the web app the icon and name lead to the home page, but not when it is installed, because a second window would open. The settings have the link everywhere.

### Import

- `exportCsv` and `importCsv` are in `core`. An import always makes a new group, so that it can never damage an existing one. The user checks the names first.
- Texts that a spreadsheet would run as a formula get a `'` in front. The import removes it again.
- Besides our own table, the import reads one other format. It is described in `CLAUDE.local.md`, which is private and not in git.

## Technology

- Kotlin Multiplatform. Pin all versions in `gradle/libs.versions.toml`.
- Android: Jetpack Compose, the built-in SQLite, WorkManager (from Phase 3). The database only stores operations, so no database library is needed.
- Compose stays at BOM 2026.09.00 until Android SDK 37.1 or newer is installed.
- Operations are stored as the exact text that was hashed. Never write that text again from a decoded operation, because the ID would change. The format is fixed by a test in `core`.
- Backup file with a password: AES-256-GCM, key from the password through PBKDF2-HMAC-SHA256 with 600,000 rounds. Without a password: plain text, and the screen says what that means. The format is in `shared`, so that both apps read the same files. A test holds a file written by 0.6.1, which must always stay readable.
- The text size is set in `MainActivity.attachBaseContext`, because a Compose setting would not reach dialogs and menus.
- `Choice` turns into separate chips when a text does not fit. Use it instead of segmented buttons.
- Automatic backup: `AutoBackup` writes into a folder chosen through Android's file picker. It reads the new file again before it deletes old ones, and deletes only files with this phone's own name pattern. An empty backup is never written. If it fails, the list of groups says so.
- "Somebody had extras" is a helper in the form for an equal split. It is saved as exact amounts, because the stored format has nothing for it.
- Use `askBeforeLeaving` on every screen where typed text could be lost.
- `GroupState.statement` explains a balance. The share is calculated from the other numbers, so that the sums on the screen always add up.
- Language: Android 13 and newer keeps the choice itself. For older versions `Language.kt` sets it in `attachBaseContext` and for notifications. To try that path on a new emulator, change `byAndroid` for a moment.
- Android's own backup and phone transfer are switched off, because two phones must never share a device ID.
- The icon is drawn twice: `metadata/icon.svg` (`icon.png` is made from it) and `ic_bill.xml`. Change both together. Themed icons show only the axe. `ic_notification.xml` is a simpler axe, made for the status bar.
- Appearance: system, light or dark, chosen in the settings. The default is system.
- Archived groups are only hidden on this phone. They still sync, but give no notifications. The list is in the settings, not in the backup.
- Use `AddButton` for floating buttons. The usual Compose variant hides its text from screen readers.
- All texts exist in `values` (English), `values-cs` (Czech) and `values-sk` (Slovak). Change all three together, also on the page `web/invite`.
- Nostr: [Quartz](https://github.com/vitorpamplona/quartz) (MIT), behind our own small interface so that it can be replaced.
  - Maven Central had 2.15.1 as its newest version on 2026-12-31, for Android, JVM, iOS, macOS and Linux, but not for the web.
  - The app uses 2.15.1 from Maven Central. Quartz has no web version. In the browser, `nostr-tools` and the `noble` libraries do the same work (tested 2027-01-01, see `tasks/todo.md`).
  - Its Android variant needs native code, so tests that use keys or signatures run in `sync` or on a phone, not in the Android unit tests.
- QR codes: ZXing, no Google services. The web app draws them with the small library `qr`. Always dark on white, also in the dark design. After a change of an npm library, run `./gradlew kotlinUpgradeYarnLock` first, on its own. Connections: OkHttp.
- Web app: written in Kotlin with plain HTML elements, not in TypeScript, because it then uses `shared` directly. No framework.
  - Texts come from the Android `strings.xml` files at build time. Texts only for the web are in `Texts.kt`, in all three languages.
  - Names and notes are only ever set as text, never as HTML. The page also forbids foreign scripts (CSP).
  - Data is in IndexedDB. Only one tab may be active, because two tabs would sign with the same numbers (`whenAlone`).
  - Files go out through the share window if the browser takes them, otherwise as a download. Chrome takes no `.sekera` files. Any file chosen is recognised by its content, no matter which button was used.
  - `Settings.kt` keeps the choices of this browser (appearance, text size, rates, archived groups) in `localStorage`. The dark colours are twice in `style.css`, change both together.
  - Scanning uses `qr/decode.js` and the camera. An iPhone needs it, because its camera app opens links in Safari, which does not share data with the Home Screen app.
  - New version: the service worker stores it, then a bar offers to reload. Sekera looks for one when the user comes back (at most once an hour) and every 3 hours.
  - Notifications (off by default) work only while the page is open in the background, where it then keeps listening. They are not offered on iPhones, which stop such pages at once. Android pauses them soon, and the settings say so.
  - Checked on 2027-01-01: Mozilla's push service allows requests from web pages (CORS), Google's and Apple's did not. So a browser cannot notify most others, but an Android phone could.
  - The invite is removed from the address as soon as the page opens.
- `GroupForm.changes` records only what the user changed in the form. Recording the whole form would undo what others changed in the meantime.

```
core/      Pure Kotlin: operations, state, splits, balances, currencies, CSV (Phase 4). No I/O.
shared/    What Android and the web app have in common: groups, syncing, news, the forms for entries and groups, the search.
sync/      Encryption, relays, repair, invite links, update files.
android/   Interface, database, WorkManager, notifications, share sheet, Amber.
web/       `web/app` is the web app (Phase 5).
           `web/invite` is the home page, and the page behind invite links.
tools/     Helper scripts, such as the relay test.
```

`core` must not depend on Nostr, Android or the network.

### Commands

```
./gradlew :core:jvmTest :core:jsNodeTest          # all core tests, on both platforms
./gradlew :core:jvmTest --tests '*MoneyTest*'     # one test class
./gradlew :sync:jvmTest                           # sync tests with fake relays
./gradlew :sync:jsNodeTest :shared:jvmTest :shared:jsNodeTest
./gradlew :web:site                               # invite page and web app, in web/app/build/site
LIVE_RELAY=wss://nos.lol ./gradlew :sync:jvmTest --rerun   # the same, plus one test on a real relay
./gradlew :android:testDebugUnitTest :android:lintDebug
./gradlew :android:connectedDebugAndroidTest      # needs a phone or emulator set to English and US region
./gradlew :android:assembleDebug                  # APK in android/build/outputs/apk/debug
node tools/relay-test/relay-test.mjs check        # which test events do the relays still have?
```

`core` is built for the JVM (used by the Android app) and JavaScript (used by the web app). Every core test must pass on both.

## Plan

Finish a phase only when its check passes. Write the detailed plan for each phase in `tasks/todo.md`.

| Phase | Work | Finished when |
|---|---|---|
| 0. Prove the risks | Small throwaway tests, listed below | Each test has a written result and this file is updated |
| 1. Core | Operations, state, splits, balances, currencies | All core tests below pass |
| 2. Android, offline | Groups, entries, balances, history, backup | A whole trip can be tracked on one phone in flight mode |
| 3. Sharing | Relays, invites, update files, notifications, removing access | Two phones agree after offline edits and after a relay loses data |
| 4. Release v1 | Import, export, translations, publishing | Installed from Zapstore and from the APK, on GrapheneOS and on a stock Android phone |
| 5. Web app | Static web app, push if the test succeeded | An iPhone and an Android browser join a group of the Android app, and all show the same balances |

### Phase 0 tests

1. **Relays:** which public relays accept our events from an unknown key, and do they still have them after 14 days? Choose the default relays from the results.
2. **Background checks:** do the 15-minute checks and instant mode work on GrapheneOS without Google Play?
3. **Update files:** do they open correctly from Signal and WhatsApp on Android?
4. **iPhone push:** can an Android phone send a push directly to an iPhone web app?
5. **Quartz:** which version and source to use, and does it work on the web?

### Needed from the owner

- A GrapheneOS phone and an iPhone for testing.

## Testing

Core tests use random data and must prove that:

- All balances in a group add up to zero.
- Exact shares always add up to the total, in every currency including `SAT`.
- Any order of operations, with duplicates, gives the same state.
- The suggested transfers settle every balance, except leftovers of 5 smallest units or less, in at most n - 1 steps.

Sync tests use a fake relay that drops, repeats, delays and reorders events. A bug fix starts with a test that fails.

## Security and privacy

- **Private files:** never commit or upload anything listed as private in `.gitignore`. Use only invented data in tests that go into git. Read `CLAUDE.local.md` for the wording rules before every commit.
- Never log secrets, invite links or decrypted content. Keep secrets out of cloud backups.
- Treat every incoming event, link, file and CSV as hostile: check size, signature and values before use.
- Use established cryptography libraries only. Do not write our own.
- No Google Play services, Firebase or tracking library, including indirect dependencies. Check this in CI.
- State the limits honestly in the README:
  - Relays see IP addresses, times, message sizes and a pseudonymous group key.
  - Anyone who gets the group secret can read all history (NIP-44 has no forward secrecy).
  - The rate service sees an IP address and which currencies are requested.
  - GitHub sees an IP address when the app checks for a new version.

## Distribution

- **Zapstore:** follow the owner's Zapstore playbook (see the global notes). The owner does the claim and publish steps. Never ask for keystores, passwords, `nsec` or `.env`.
- **Every change for the owner is a new version:** raise `versionCode` by 1 and `versionName`, commit, push, then push the tag `vX.Y.Z`. GitHub Actions tests, builds, signs and attaches the APK. `zsp` said that Zapstore now picks up new GitHub releases by itself. Until that is seen to work, the owner runs `zsp publish`. For 0.3.0 nothing had happened 15 minutes after the release, then the owner published it by hand (two confirmations in Amber). The owner also ran it for 0.6.0, so automatic pickup is still unproven. The proof of ownership expires on 2028-12-30. Fixes raise the last number, new features the middle one.
- Published data must stay readable. From the first published version on, every change of the database or the operation format needs a conversion and a test for it.
- The release build is shrunk by R8 and holds only 64-bit ARM code. To try it on an emulator: `./gradlew :android:assembleRelease -Pabi=x86_64`. The debug build can hide problems that only shrinking causes.
- **Direct APK:** the same signed APK file is attached to the GitHub Release, with its SHA-256 checksum. Always use the same signing key, otherwise Android refuses the update.
- **Updates from within the app:** the app reads the version from the address that `releases/latest` forwards to, then downloads `Sekera-vX.Y.Z.apk` and its `.sha256`. Keep these file names, otherwise older versions cannot update. The checksum only finds broken downloads. The protection is Android's check of the signing key.
- The README explains both ways to install, for people who have never installed an APK.
- **Google developer verification:** the owner will not register. Google plans to extend verification to all apps on certified Android devices worldwide in 2027. Friends on stock Android will then need a one-time setup with a one-day wait before they can install or update the app.
  - The README and `docs/Instalace_R09.md` (Czech, or its latest revision) explain this setup. Change both together. Both also offer the web app.
  - Read on 2027-01-01: Google names no exact worldwide date. Updates fail if the setup is off or was only allowed for 7 days. Installing with ADB stays free. The steps were not tried on a phone yet.
  - GrapheneOS is probably not affected, but I found no official statement.

## Research notes (2026-12-31)

No existing open source app was found that has sharing, notifications and no server to run.

| Project | Licence | Why it does not fit |
|---|---|---|
| [Spliit](https://github.com/spliit-app/spliit) | MIT | Mature, but needs a server and PostgreSQL. Good reference for features. |
| [SplitPro](https://github.com/oss-apps/split-pro) | See repository | Self-hosted server |
| [Zplit](https://github.com/AOSSIE-Org/Zplit) | GPL-3.0 | Syncs only between nearby phones (Wi-Fi Direct, Bluetooth, NFC) |
| [PeerSplit](https://github.com/tanayvk/peersplit) | Fair source | Not open source. Notifications and currencies only planned. |
| [splostr](https://github.com/chmac/splostr) | AGPL-3.0 | Uses Nostr, no commits since February 2023. Do not copy its code. |

- **Relays:** NIP-59 allows relays not to store wrapped messages, and relay information (NIP-11) has no field for how long data is kept. This is why every phone keeps everything.
- **Push:** RFC 8030 and RFC 8292 let anyone who has the push address, and the VAPID key if one is set, send a push. The iPhone idea and a later UnifiedPush option rely on this.
- **GrapheneOS:** its FAQ says that apps without a hard dependency on Google Play services have fully working notifications.
- **Signal and WhatsApp:** no official way was found for other apps to use personal chats. signal-cli is unofficial and needs its own registered or linked account.

Sources: [NIPs](https://github.com/nostr-protocol/nips), [Marmot](https://github.com/marmot-protocol/marmot), [webxdc](https://webxdc.org/docs/), [iroh bindings](https://github.com/n0-computer/iroh-ffi), [WorkManager minimum](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest), [service types](https://developer.android.com/develop/background-work/services/fgs/service-types), [Android sharing](https://developer.android.com/training/sharing/send), [developer verification](https://developer.android.com/developer-verification), [iOS web push](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/), [iOS storage](https://webkit.org/tracking-prevention/), [Kotlin platform status](https://kotlinlang.org/docs/multiplatform/supported-platforms.html), [UnifiedPush](https://unifiedpush.org/developers/spec/android/), [GrapheneOS FAQ](https://grapheneos.org/faq), [signal-cli](https://github.com/AsamK/signal-cli).
