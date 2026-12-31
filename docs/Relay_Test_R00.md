# Relay test, first results

Phase 0, test 1. Published on 2026-12-31. Final check on or after 2027-01-14.

**Question:** which public relays accept our events from an unknown key, and do they still have them after 14 days?

**Method:** a throwaway group key signed 6 events holding encrypted random bytes: kinds 78 and 8737, each with 300, 4,000 and 30,000 bytes. All 6 went to 10 relays that announce no payment, sign-in or write limits.

## Result on the first day

| Relay | Accepted | Read back |
|---|---|---|
| nos.lol | 6 of 6 | 6 |
| relay.primal.net | 6 of 6 | 6 |
| relay.snort.social | 6 of 6 | 6 |
| offchain.pub | 6 of 6 | 6 |
| nostr.mom | 6 of 6 | 6 |
| relay.nostr.net | 6 of 6 | 6 |
| nostr.bitcoiner.social | 6 of 6 | 6 |
| nostr.data.haus | 6 of 6 | 6 |
| relay.damus.io | 6 of 6 | Not possible: it refused new connections (HTTP 503) |
| nostr.oxtr.dev | 0 of 6 | Refused everything: "blocked" |

- The standard kind 78 is accepted as well as the custom kind, so we use kind 78.
- Events of 30,000 bytes are no problem.
- No relay announces how long it keeps events.

## Next checks

    node tools/relay-test/relay-test.mjs check

The throwaway key and all raw results are in `tools/relay-test/state.json`. Do not delete this file before the final check.
