# Feature ideas

Revision R14, 2027-01-01. New in R14: the web app says when there is a new version, and can notify while it is open. In R13: it has the remaining functions of the Android app, except notifications and automatic backup. In R12: fetched exchange rates and CSV there. In R11: backup and update files there. In R10: it has the change history, restoring, and "Why this balance?". In R09: a QR code for invites. In R08: it can create groups. In R07: it can edit groups and search. In R06: the order for the web app. In R05: F13, F21, F22, F27, F30 and F39 are done, and the filters of F1 except the one for the kind. A rolling list of ideas for later. What is done names the version, the rest is not decided. Changes to the list go into the next revision.

- **Numbers stay.** An idea keeps its number, even when it is done or rejected. New ideas get the next free number.
- **Status:** idea, chosen, done (with version), rejected (with reason).
- **Value:** my estimate for a group of friends on a trip. **Effort:** S is hours, M is a day or so, L is several days of work, with tests.
- **Data:** "yes" means that the stored format changes, see the trap at the end.

## Best first picks

| # | Idea | Why first |
|---|---|---|
| F8 | Statistics | Needs no change of the stored data, except for categories |
| F14 | Recent activity | The data is there already |
| F7, F9, F28 | Categories, recurring entries, couples | They change the stored data. Do them in one version, so that friends update only once. |


## Functions

| # | Idea | Value | Effort | Data | Notes | Asked for | Status |
|---|---|---|---|---|---|---|---|
| F1 | Search entries by text, filter by person, kind and currency | High | M | no | | Reviews of two apps. Paid in Splitwise. | done (0.4.0) as one text field, filters for person and currency (0.6.0) |
| F2 | Archive a group: hidden under "Archived", can be brought back | High | S | no | For this phone only. No notifications while archived. | Splitwise review, IHateMoney | done (0.4.0) |
| F3 | Simple sums in the amount field | High | S | no | Only + - × ÷, calculated in whole units, never with floating point | Spliit (8 + 3 votes) | done (0.4.0) |
| F4 | "All" and "None" buttons for the split, and remember the last choice | Medium | S | no | | Reviews of two apps | done (0.4.0), without remembering the last choice |
| F5 | Split by percent | Medium | S | no | Can be stored as weights. Must add up to 100. | IHateMoney (23 votes) | idea |
| F6 | Copy an entry as the start of a new one | Medium | S | no | | Spliit (5 + 2) | done (0.4.0) |
| F7 | Categories with icons | Medium | M | yes | A short fixed list first. Own categories later. Base for F8. | IHateMoney tags (4), reviews | idea |
| F8 | Statistics: total, spent and paid per person, per category, month and currency | Medium | M | no | Own simple drawing, no chart library. Categories need F7. | Spliit (9), reviews | idea |
| F9 | Recurring entries, for example rent | Medium | L | yes | Most wanted in two open source apps. Hard part: two phones must not both create the same entry. An entry ID made from the rule and the date solves it. | Spliit (34), SplitPro (13), IHateMoney (7), review | idea |
| F10 | Receipt photos | Medium | L | yes | Relays take only about 20 kB per event. Options: small pictures only, photos that stay on one phone, or encrypted storage on a public file server. | Cospend (10), IHateMoney, review | idea |
| F11 | Itemized bill: who had what | Medium | L | maybe | Can start as a helper that fills in exact amounts, without new data | Spliit (10), review | idea |
| F12 | Remind somebody: a ready-made text with the debt, sent through any app | High | S | no | The user presses the button. No automatic nagging. | tricount review | done (0.5.0) |
| F13 | "Mark everything as paid" at the end of a trip | Medium | S | no | Creates all suggested repayments at once, after a question | IHateMoney (1) | done (0.6.0) |
| F14 | Recent activity: one list of everything that changed in the group | Medium | M | no | The data exists already as the change history | Spliit, reviews of two apps | idea |
| F15 | Member page: balance, spent, paid, and that person's entries | Medium | M | no | |  | idea |
| F16 | Share a summary as text or PDF | Medium | M | no | For friends without the app. The CSV export is already planned for version 1. | Reviews of two apps | idea |
| F17 | Choose between few payments and direct debts | Low | M | yes | Some people want to pay exactly the person who paid for them | Spliit, tricount review | idea |
| F18 | Comments on an entry | Low | M | yes | "Was this with the tip?" |  | idea |
| F19 | Home screen widget and a shortcut to "Add entry" | Medium | M | no | The shortcut alone is S |  | idea |
| F20 | Time of the entry, not only the day | Low | S | no | The time is stored already, but cannot be changed. Belongs together with V17. |  | done (0.4.0) |
| F21 | Undo after deleting | Medium | S | no | A short message with "Undo". Restoring exists, but is well hidden. | IHateMoney (3), Cospend | done (0.6.0) |
| F22 | Ask before a half-filled form is thrown away | High | S | no | Today "back" loses what was typed |  | done (0.6.0), also for groups |
| F23 | Members who may only read | Low | L | yes | Cannot be fully enforced: everybody has the group's key. The other phones could ignore their changes. | Spliit (3), Cospend (2) | idea |
| F24 | App lock with fingerprint or PIN | Low | S | no | |  | idea |
| F25 | Import from other apps | Medium | M | no | Splitwise import was ruled out for version 1. Here only as a reminder that users of other projects ask for it. | Spliit (12), SplitPro (8) | partly done (0.4.0): CSV |
| F26 | More languages | Low | M | no | German, Slovak and Polish would fit first |  | partly done (0.5.0): Slovak, and a setting for the language |
| F27 | Equal split with extras: "equal, but 5 more for Anna" | High | M | maybe | Without new data it can be stored as exact amounts, but then the extras are not visible when editing | Spliit (3), reviews of three apps | done (0.6.0), saved as exact amounts |
| F28 | Couples and families settle as one, although every person is listed in the entries | High | M | yes | Today a couple can only be one member with weight 2 | Spliit (1), IHateMoney, reviews of two apps | idea |
| F29 | Explain a balance: the entries behind it, and why the suggested payments look as they do | High | M | no |  | Spliit (3 + 2) | done (0.5.0) |
| F30 | Show only entries that concern me | Medium | S | no | Can be part of F1 | Spliit (1), two tricount reviews | done (0.6.0) |
| F31 | New group with the members and weights of an old one | High | S | no | Names only. Everybody still joins with a new invite. | Cospend asks for templates (2) | done (0.4.0) |
| F32 | Balance with one person over all groups | Medium | M | no | Hard part: knowing that two members are the same person. Only as information, a repayment still belongs to one group. | Spliit (5 + 2) | idea |
| F33 | One rate for the whole trip, and change all rates of a currency at once | Medium | M | maybe | Useful for cash that was exchanged once. Changing old entries moves balances, so ask first. | tricount review | idea |
| F34 | Type the amount that the bank really charged, and let the app work out the rate | High | S | no | The converted amount is stored already | Splid review | done (0.4.0) |
| F35 | Split by days: who stayed how many nights | Medium | M | no | A helper that fills in the weights. Good for shared flats and people who arrive later. | Cospend (2) | idea |
| F36 | Automatic backup to a folder that the user chose | High | M | no | Every week, and keep the last few. Off by default. Needs a decision about the password. | A tricount review tells of a trip lost by an update | done (0.5.0), password optional |
| F37 | Shared kitty: a member that pays and receives, but never takes part in the split | Medium | M | maybe | Weights start at 1 today | Cospend has it | idea |
| F38 | "Save and add another" | Medium | S | no | For typing in a stack of receipts | Spliit | idea |
| F39 | Warn if the same amount was already entered on that day | Medium | S | no | Two people often enter the same bill. Only a hint, never blocks. | Splid review fears duplicates | done (0.6.0), not for copies |
| F40 | Long press on an entry: edit, copy, delete | Medium | S | no | Every action must also exist without the long press | Seen in another app | idea |
| F41 | Tip and discount: add 10%, or take off 15% | Low | S | no | Fits well with F3 | tricount and Splitwise reviews | idea |
| F42 | Stay fast with more than 1,000 entries | Medium | M | no | Measure first. Sekera calculates the whole group again after every change. | IHateMoney: slow with 1,200 entries | idea |
| F43 | Exact amounts: show what is left, and give the rest to one person with a tap | High | S | no | Today the form shows only "80 of 100" | tricount review | done (0.4.0) |
| F44 | Merge two members who are the same person | Medium | M | yes | Can happen since 0.3.0, when somebody overlooks their name and adds it again | Own idea | idea |

## Look

| # | Idea | Value | Effort | Data | Notes | Asked for | Status |
|---|---|---|---|---|---|---|---|
| V1 | Round avatars with initials, a fixed colour per member | High | S | no | The colour comes from the member ID, so all phones agree. Always with the full name: in one reviewer's flat, three of four names start with S. Photos would be a later step and need space. |  | done (0.4.0) |
| V2 | Entries grouped under month or day, with the sum | Medium | S | no | | Spliit (5) | done (0.5.0), by month |
| V3 | Header in the group: my balance in large type, total spent, number of entries | High | S | no | |  | done (0.4.0) |
| V4 | Small avatars on each entry: who it was for | Medium | S | no | Needs V1. At most 4, then "+3". | Splid review | idea |
| V5 | Show what an entry means for me: "you get 200" or "you owe 50" | High | S | no | Under the amount, in green or red | tricount review | done (0.4.0) |
| V6 | Bars for the balances, left for debt, right for credit | Medium | S | no | Reads faster than numbers, and is clearer than floating bubbles |  | idea |
| V7 | Payments drawn as avatar, arrow, avatar | Medium | S | no | Needs V1 |  | idea |
| V8 | A colour or emoji per group | Medium | S | no | For this phone only |  | idea |
| V9 | Different icons for expense, income and repayment | Medium | S | no | Repayments stand out in the list. Later the category icon takes this place. |  | idea |
| V10 | Large amount at the top of the entry form | Medium | S | no | The amount is what people type first |  | idea |
| V11 | Friendlier empty screens with the axe and one clear button | Low | S | no | |  | idea |
| V12 | A small "all settled" moment: the axe is buried | Low | S | no | Fits the name. In Czech: "zakopat válečnou sekeru". |  | idea |
| V13 | Cards and a little more colour in the group list | Medium | S | no | Needs V8 to look good |  | idea |
| V14 | Colours from the phone's wallpaper (Android 12 and newer) | Low | S | no | As a choice, the green stays the default |  | idea |
| V15 | Shorter entry form: what, how much, who paid, for whom. Everything else under "More". | High | M | no | Most entries need only these four. Open "More" by itself if something in it is set. | Cospend (3), review "too many steps" | idea |
| V16 | Start an entry by tapping the avatar of who paid | Medium | S | no | Needs V1 or V3 | Praised in a review | idea |
| V17 | Show the time next to the date of each entry in the list | Medium | S | no | The time is stored already. Show it in the 12 or 24 hour form that the phone uses. It is the time when the entry was typed in, not when the money was spent, so F20 should come with it. Check the line with large text. | The owner | done (0.4.0) |

Colour must never be the only sign. A plus, a minus or a word always goes with green and red.

## Web app: what the Android app has and the web app does not yet

Confirmed by the owner on 2027-01-01 as coming later. In this order, unless decided otherwise:

1. Edit a group: add and rename people, weights, make somebody inactive, rename the group. Done.
2. Search and filter entries. Done.
3. Create a group. Done.
4. Show the QR code of an invite on the page, so that a phone next to the computer can join. Done.
5. Change history, restoring deleted entries, "Why this balance?". Done.
6. Backup, update files, fetched exchange rates and CSV. Done.
7. Notifications while Sekera is open. Done. When it is closed they need push, which an Android phone in the group would have to send. That needs a test with an iPhone and a new Android version.
8. Settings with appearance and text size, scan a QR code, mute and archive groups, the relay list, removing access, copy an entry, a new group with the same people, reminders. Done.
9. Automatic backup: most browsers do not let a page write into a folder, and nothing runs while the page is closed. Not planned.

## Seen elsewhere, but not for Sekera

| Idea | Reason |
|---|---|
| Ads, and watching a video to unlock something | Never, see `CLAUDE.md` |
| Paid functions: charts, receipts, recurring entries, own categories | Everything in Sekera is free |
| Accounts with email addresses, visible to the whole group | Sekera needs no account |
| Reading receipts or choosing categories with an online AI service | Sends private data to a third party. Possible only if it runs on the phone. |
| Bank connection, own payment card, payments | The app only keeps track of debts |
| QR code for paying a debt | Ruled out by the owner on 2026-12-31. For the record: four reviews in the Czech store of another app are about it. |
| Limits on how many entries a day | The most frequent complaint about Splitwise |
| Talking assistant, web addresses for other programs (API), user accounts | Need a server or a big company's service |

## What Sekera already has, and others are asked for

Several payers, incomes for the whole group, a currency for each entry, change history with names, restoring deleted entries, working offline, no account, no ads, a group total that ignores tiny leftovers, members without the app, and weights per member. These are worth showing in the README and on Zapstore.

## Lessons from the complaints

- **Never take a function away.** The angriest reviews follow updates that removed something: "None" in the split, own expenses only, the change history, the export.
- **Never lose data in an update.** Every new database version needs its test, as planned in `CLAUDE.md`.
- **Joining must lead into the member list.** In another app, somebody joined a group and could not become part of the expenses.

## Trap: new fields and older app versions

An older version of Sekera ignores a field that it does not know, such as a category. If somebody then edits that entry with the older version, **the field is silently lost**. The ideas marked "yes" need a plan for this first. One option is to store such things as separate operations, which older versions keep without understanding them. They then ask the user to update. It is best to do this once, for several ideas together.

## Sources

Looked at on 2027-01-01. Numbers in brackets are thumbs-up on GitHub, two numbers mean two requests. Votes come from people who run or use these projects, so they show a direction, not a measurement.

- **Reviews:** 303 App Store reviews from the US, UK, Germany and Czechia, for Splid, tricount, Splitwise and another app. About 80 of them matched words that point to a wish or a complaint, and those were looked through. Android reviews could not be read.
- **Open source, most wanted requests:** [Spliit](https://github.com/spliit-app/spliit/issues), [SplitPro](https://github.com/oss-apps/split-pro/issues), [Cospend](https://github.com/julien-nc/cospend-nc/issues), [IHateMoney](https://github.com/spiral-project/ihatemoney/issues).
- **Pages:** [Splid](https://splid.app/english), [tricount](https://tricount.com/), [Splitwise Pro](https://www.splitwise.com/pro), [Kittysplit](https://kittysplit.com/en/), and trying out how such apps work in daily use.
