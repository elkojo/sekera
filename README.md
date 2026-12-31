# Sekera

<img src="metadata/icon.png" width="96" alt="An axe on a green background">

Split shared expenses with friends: a trip, a flat, a party. Free and open source, without an account and without a server that somebody has to run. In Czech, "mít sekeru" (to have an axe) means to owe money.

**This is an early test version.** Make a backup now and then (menu, Backup).

## What it does

- Expenses, incomes and repayments, with one or more payers. Equal, weighted or exact splits.
- A default currency for each group, and any other currency for a single entry, including satoshis.
- Shows who should pay whom, with few payments. It only keeps track of debts and never moves money.
- Sharing with a QR code or a link. Everybody can add and change entries, and the history shows who did what.
- Works offline. Every phone keeps the whole group.
- Notifications, checked every 15 minutes to 24 hours as you choose, or at once in instant mode.
- Encrypted backup to a file.
- English and Czech. Android 8 or newer, on a 64-bit phone. No Google services needed.

## Install

**With Zapstore:** install [Zapstore](https://zapstore.dev), search for Sekera and tap Install. Updates come the same way.

**Without Zapstore:** open the [latest release](https://github.com/elkojo/sekera/releases/latest) on your phone and download the file that ends in `.apk`. Open it. Android asks once whether your browser may install apps. Allow it and tap Install.

Google plans to block apps of unregistered developers on most Android phones in 2027, unless you go through a one-time setup. This app's developer is not registered.

## Join a group

A friend shows you a QR code (Share icon in the group) or sends you a link. In Sekera, tap Join, then scan the code or paste the link.

## How sharing works

Changes are encrypted on your phone and left on public [Nostr](https://nostr.com) relays, where the phones of your group pick them up. Every phone has everything, so a relay that loses data does no harm. You can also send the changes as an encrypted file through any messenger.

## Limits you should know

- Relays cannot read anything, but they see your IP address, when you send, how much, and a random number that stands for the group.
- Anyone who has the invite can read and change the group. You can remove a phone's access, but it keeps what it already has.
- If the group's secret leaks, all its earlier messages on the relays can be read as well.
- Automatic exchange rates are off at first. If you turn them on, [frankfurter.dev](https://frankfurter.dev) sees your IP address, the currencies and the day, but no amounts.
- Nobody outside the project has checked the security yet.

## Build it yourself

Needs JDK 21 and the Android SDK.

    ./gradlew :android:assembleDebug

The design and all decisions are described in [CLAUDE.md](CLAUDE.md).

## Licence

[GPL-3.0](LICENSE)
