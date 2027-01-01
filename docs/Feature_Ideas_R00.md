# Feature ideas

Revision R00, 2027-01-01. A rolling list of ideas for later. Nothing here is decided or started. Changes to the list go into the next revision.

- **Numbers stay.** An idea keeps its number, even when it is done or rejected. New ideas get the next free number.
- **Status:** idea, chosen, done (with version), rejected (with reason).
- **Value:** my estimate for a group of friends on a trip. **Effort:** S is hours, M is a day or so, L is several days of work, with tests.
- **Data:** "yes" means that the stored format changes, see the trap at the end.

## Best first picks

| # | Idea | Why first |
|---|---|---|
| V1 | Member avatars with initials and colours | Largest visual gain. Makes every list faster to read. |
| V3 | Group header with my balance and the total | The two numbers people open the app for |
| F1 | Search and filter entries | A long trip easily has 50 entries |
| F2 | Archive old groups | The group list stays short after years of trips |
| F3 | Calculator in the amount field | "12.50+8+3" at the table, without another app |
| V2 | Entries grouped by month or day | Cheap, and gives the list structure |

None of them changes the stored data or needs the internet.

## Functions

| # | Idea | Value | Effort | Data | Notes | Status |
|---|---|---|---|---|---|---|
| F1 | Search entries by text, filter by person, kind and currency | High | M | no | | idea |
| F2 | Archive a group: hidden under "Archived", can be brought back | High | S | no | For this phone only. No notifications while archived. | idea |
| F3 | Simple sums in the amount field | High | S | no | Only + - × ÷, calculated in whole units, never with floating point | idea |
| F4 | "All" and "None" buttons for the split, and remember the last choice | Medium | S | no | | idea |
| F5 | Split by percent | Medium | S | no | Can be stored as weights. Must add up to 100. | idea |
| F6 | Copy an entry as the start of a new one | Medium | S | no | | idea |
| F7 | Categories with icons | Medium | M | yes | A short fixed list first. Own categories later. Base for F8. | idea |
| F8 | Statistics: total, spent and paid per person, per category, month and currency | Medium | M | no | Own simple drawing, no chart library. Categories need F7. | idea |
| F9 | Recurring entries, for example rent | Medium | L | yes | Most wanted in two open source apps. Hard part: two phones must not both create the same entry. An entry ID made from the rule and the date solves it. | idea |
| F10 | Receipt photos | Medium | L | yes | Relays take only about 20 kB per event. Options: small pictures only, photos that stay on one phone, or encrypted storage on a public file server. | idea |
| F11 | Itemized bill: who had what | Medium | L | maybe | Can start as a helper that fills in exact amounts, without new data | idea |
| F12 | Remind somebody: a ready-made text with the debt, sent through any app | High | S | no | The user presses the button. No automatic nagging. | idea |
| F13 | "Mark everything as paid" at the end of a trip | Medium | S | no | Creates all suggested repayments at once, after a question | idea |
| F14 | Recent activity: one list of everything that changed in the group | Medium | M | no | The data exists already as the change history | idea |
| F15 | Member page: balance, spent, paid, and that person's entries | Medium | M | no | | idea |
| F16 | Share a summary as text or PDF | Medium | M | no | For friends without the app. The CSV export is already planned for version 1. | idea |
| F17 | Choose between few payments and direct debts | Low | M | yes | Some people want to pay exactly the person who paid for them | idea |
| F18 | Comments on an entry | Low | M | yes | "Was this with the tip?" | idea |
| F19 | Home screen widget and a shortcut to "Add entry" | Medium | M | no | The shortcut alone is S | idea |
| F20 | Time of the entry, not only the day | Low | S | no | The time is stored already, but cannot be changed | idea |
| F21 | Undo after deleting | Medium | S | no | A short message with "Undo". Restoring exists, but is well hidden. | idea |
| F22 | Ask before a half-filled form is thrown away | High | S | no | Today "back" loses what was typed | idea |
| F23 | Members who may only read | Low | L | yes | Cannot be fully enforced: everybody has the group's key. The other phones could ignore their changes. | idea |
| F24 | App lock with fingerprint or PIN | Low | S | no | | idea |
| F25 | Import from other apps | Medium | M | no | Splitwise import was ruled out for version 1. Here only as a reminder that users of other projects ask for it. | idea |
| F26 | More languages | Low | M | no | German, Slovak and Polish would fit first | idea |

## Look

| # | Idea | Value | Effort | Data | Notes | Status |
|---|---|---|---|---|---|---|
| V1 | Round avatars with initials, a fixed colour per member | High | S | no | The colour comes from the member ID, so all phones agree. Photos would be a later step and need space. | idea |
| V2 | Entries grouped under month or day, with the sum | Medium | S | no | | idea |
| V3 | Header in the group: my balance in large type, total spent, number of entries | High | S | no | | idea |
| V4 | Small avatars on each entry: who it was for | Medium | S | no | Needs V1. At most 4, then "+3". | idea |
| V5 | Show what an entry means for me: "you get 200" or "you owe 50" | High | S | no | Under the amount, in green or red | idea |
| V6 | Bars for the balances, left for debt, right for credit | Medium | S | no | Reads faster than numbers, and is clearer than floating bubbles | idea |
| V7 | Payments drawn as avatar, arrow, avatar | Medium | S | no | Needs V1 | idea |
| V8 | A colour or emoji per group | Medium | S | no | For this phone only | idea |
| V9 | Different icons for expense, income and repayment | Medium | S | no | Repayments stand out in the list. Later the category icon takes this place. | idea |
| V10 | Large amount at the top of the entry form | Medium | S | no | The amount is what people type first | idea |
| V11 | Friendlier empty screens with the axe and one clear button | Low | S | no | | idea |
| V12 | A small "all settled" moment: the axe is buried | Low | S | no | Fits the name. In Czech: "zakopat válečnou sekeru". | idea |
| V13 | Cards and a little more colour in the group list | Medium | S | no | Needs V8 to look good | idea |
| V14 | Colours from the phone's wallpaper (Android 12 and newer) | Low | S | no | As a choice, the green stays the default | idea |

Colour must never be the only sign. A plus, a minus or a word always goes with green and red.

## Seen elsewhere, but not for Sekera

| Idea | Reason |
|---|---|
| Ads, and watching a video to unlock something | Never, see `CLAUDE.md` |
| Paid functions: charts, receipts, recurring entries, own categories | Everything in Sekera is free |
| Accounts with email addresses, visible to the whole group | Sekera needs no account |
| Reading receipts or choosing categories with an online AI service | Sends private data to a third party. Possible only if it runs on the phone. |
| Bank connection, own payment card, payments | The app only keeps track of debts |

## Trap: new fields and older app versions

An older version of Sekera ignores a field that it does not know, such as a category. If somebody then edits that entry with the older version, **the field is silently lost**. The ideas marked "yes" need a plan for this first. One option is to store such things as separate operations, which older versions keep without understanding them. They then ask the user to update. It is best to do this once, for several ideas together.

## Sources

Looked at on 2027-01-01. Votes are thumbs-up on GitHub.

- [Spliit](https://github.com/spliit-app/spliit): recurring entries (34 votes), itemized bills (10), spending per category (9), sums in the amount field (8), grouping by month (5). It has categories, search and receipt pictures.
- [SplitPro](https://github.com/oss-apps/split-pro): offline use (15), recurring entries (13), default split (6), avatars (5), total per person (4).
- [Splid](https://splid.app/english): summaries as PDF or Excel. [tricount](https://tricount.com/): spending insights, and a view of who still needs a reminder.
- The Android app itself, and trying out how such apps work in daily use.
