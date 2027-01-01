# Sekera

<img src="metadata/icon.png" width="96" alt="An axe splits a bill">

**[sekera.app](https://sekera.app/)**: introduction, and all ways to use it.

Split shared expenses with friends: a trip, a flat, a party. Free and open source, without an account and without a server that somebody has to run. In Czech, "mít sekeru" (to have an axe) means to owe money.

**This is an early test version.** Make a backup now and then (Settings, Backup).

## What it does

- Expenses, incomes and repayments, with one or more payers. Equal, weighted or exact splits.
- A default currency for each group, and any other currency for a single entry, including satoshis.
- Shows who should pay whom, with few payments. It only keeps track of debts and never moves money.
- Sharing with a QR code or a link. Everybody can add and change entries, and the history shows who did what.
- Works offline. Every phone keeps the whole group.
- Notifications about every change by others, checked every 15 minutes to 24 hours as you choose, or at once in instant mode.
- Nothing gets lost by accident: undo after deleting, a question before typed text is thrown away, and a hint if a bill was already entered.
- Quick entry: sums in the amount field, extras on top of an equal split, copies of earlier entries, and a new group with the same people.
- Finished groups can be archived.
- Export to a CSV table, and import from one.
- Backup to a file, encrypted if you choose a password. If you want, automatically every week to a folder that you choose.
- See why somebody has their balance, and send a reminder through any app.
- Light and dark appearance, and adjustable text size.
- English, Czech and Slovak. Android 8 or newer, on a 64-bit phone. No Google services needed.

## Use it in the browser

Nothing to install, for iPhones, computers and everybody else: open the invite link that a friend sent you and choose "Continue in the browser". The web app is at [sekera.app/app](https://sekera.app/app/).

- It can do almost everything the Android app can: create groups, invite with a link or QR code, join groups, show entries and balances, add, change, delete and search entries, mark debts as paid, edit a group and its people, show who changed what, restore deleted entries, save and restore a backup, send or open update files, fetch exchange rates, and export or import CSV. It can notify you only while it is open. Automatic backup and notifications while it is closed exist only in the Android app for now.
- It works offline. Changes by others arrive only while the page is open.
- Your browser keeps the data and may delete it. Keep the invite link: it brings a group back, except for changes that were not sent yet. A group that you created and never shared exists only in your browser.
- **iPhone and iPad:** first open the address above in Safari and add it to the Home Screen (Share, Add to Home Screen). Open Sekera from there, tap Join and paste the invite link, or create a group there. The Home Screen app does not see groups that you joined in Safari.

It is new, and was not tried on a real iPhone yet.

## Install on Android

Návod v češtině: [docs/Instalace_R09.md](docs/Instalace_R09.md)

**With Zapstore:** install [Zapstore](https://zapstore.dev), search for Sekera and tap Install. Updates come the same way.

**Without Zapstore**, on your Android phone:

1. Open the [latest release](https://github.com/elkojo/sekera/releases/latest) in your browser.
2. Under "Assets", tap the file that ends in `.apk`. If the browser warns about this kind of file, download it anyway.
3. Open the downloaded file. The first time, Android says that your browser may not install apps. Tap Settings, allow it, and go back.
4. Tap Install. If Google Play Protect warns about an unknown app, look for the details and choose to install anyway.
5. Open Sekera. You can now take the permission away from your browser again.

Only install Sekera from this page or from Zapstore.

**Updates without Zapstore:** in Sekera, open Settings, App updates. Check by hand, or let Sekera look for a new version every day, week or month. The first time, Android asks whether Sekera may install apps. Your groups stay.

### If Android blocks the installation (from 2027)

Google plans to block apps of developers who are not registered with Google. This concerns phones with Google Play and Android 8 or newer. It started in a few countries in September 2026 and is planned worldwide for 2027, without an exact date. The developer of Sekera is not registered. You can still install it after a one-time setup, which Google calls the "advanced flow":

1. Turn on the developer options of your phone.
2. Allow apps from unverified developers there, and confirm that nobody is talking you into it. If somebody on the phone is telling you to do this, stop: it is a common fraud.
3. Restart the phone and unlock it.
4. Wait one day, then confirm with your fingerprint, face or PIN.
5. Choose "indefinitely" rather than 7 days. Otherwise updates of Sekera will fail later.
6. Install Sekera as described above. Android still shows a warning, where you tap "Install Anyway".

After that you can turn the developer options off again. Names in the menus can differ. This follows [Google's description](https://developer.android.com/developer-verification/guides/faq) as of January 2027 and was not tried on a phone yet. Or use Sekera in the browser, which needs no installation.

## Join a group

A friend shows you a QR code (Share icon in the group) or sends you a link. In Sekera, tap Join, then scan the code or paste the link.

## How sharing works

Changes are encrypted on your phone and left on public [Nostr](https://nostr.com) relays, where the phones of your group pick them up. Every phone has everything, so a relay that loses data does no harm. You can also send the changes as an encrypted file through any messenger.

## Limits you should know

- Relays cannot read anything, but they see your IP address, when you send, how much, and a random number that stands for the group.
- Anyone who has the invite can read and change the group. You can remove a phone's access, but it keeps what it already has.
- If the group's secret leaks, all its earlier messages on the relays can be read as well.
- Automatic exchange rates are off at first. If you turn them on, [frankfurter.dev](https://frankfurter.dev) sees your IP address, the currencies and the day, but no amounts.
- Checks for a new version are off at first. Every check contacts GitHub, which sees your IP address.
- Android may delay or stop checks in the background to save battery. The settings show the last check and can ask Android for an exception.
- An exported table is not encrypted.
- A backup without a password can be read by anyone who gets the file. It also gives access to your shared groups.
- The password for automatic backups is stored on your phone, otherwise Sekera could not use it. Write it down somewhere else as well.
- Nobody outside the project has checked the security yet.

## Build it yourself

Needs JDK 21 and the Android SDK.

    ./gradlew :android:assembleDebug

The design and all decisions are described in [CLAUDE.md](CLAUDE.md).

## Licence

[GPL-3.0](LICENSE)
