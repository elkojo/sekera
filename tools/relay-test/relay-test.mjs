// Phase 0, test 1: do public Nostr relays accept our kind of events, and how long do they keep them?
//
//   node relay-test.mjs publish   creates a throwaway group key and publishes 6 encrypted dummy events (once)
//   node relay-test.mjs check     looks which events are still there, and adds the result to state.json
//
// The events hold random bytes only. No real data is ever sent.
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { hkdfSync, randomBytes } from 'node:crypto'
import { finalizeEvent, getPublicKey, nip44 } from 'nostr-tools'

const RELAYS = [
  'relay.damus.io', 'nos.lol', 'relay.primal.net', 'relay.snort.social', 'offchain.pub',
  'nostr.mom', 'relay.nostr.net', 'nostr.oxtr.dev', 'nostr.bitcoiner.social', 'nostr.data.haus',
]
const KINDS = [78, 8737] // NIP-78 app data, and a custom kind from the regular (stored) range
const SIZES = [300, 4000, 30000] // bytes before encryption: one expense, a batch, a large import
const TIMEOUT_MS = 20000
const STATE = new URL('state.json', import.meta.url)

const groupKey = (secretHex) =>
  new Uint8Array(hkdfSync('sha256', Buffer.from(secretHex, 'hex'), Buffer.alloc(0), 'relay-test group key', 32))

const authEvent = (challenge, url, key) =>
  finalizeEvent({ kind: 22242, created_at: Math.floor(Date.now() / 1000), tags: [['relay', url], ['challenge', challenge]], content: '' }, key)

// Opens one connection, passes every relay message to `onMessage`, and resolves with whatever it hands to `done`.
function connect(relay, key, start, onMessage) {
  return new Promise((resolve) => {
    const url = `wss://${relay}`
    const ws = new WebSocket(url)
    let challenge = null
    let finished = false
    const done = (result) => { // closing a failed socket reports an error again, so act only once
      if (finished) return
      finished = true
      clearTimeout(timer)
      ws.close()
      resolve(result)
    }
    const timer = setTimeout(() => done({ error: 'timeout' }), TIMEOUT_MS)
    const send = (message) => ws.send(JSON.stringify(message))
    const authenticate = () => challenge && send(['AUTH', authEvent(challenge, url, key)])
    ws.onopen = () => start(send)
    ws.onerror = () => done({ error: 'connection failed' })
    ws.onmessage = ({ data }) => {
      const message = JSON.parse(data)
      if (message[0] === 'AUTH') challenge = message[1]
      else onMessage(message, { send, authenticate, done })
    }
  })
}

function publishTo(relay, events, key) {
  const results = {}
  const retried = new Set()
  return connect(relay, key, (send) => events.forEach((e) => send(['EVENT', e])), ([type, id, ok, reason], c) => {
    if (type !== 'OK' || !events.some((e) => e.id === id)) return
    if (!ok && String(reason).startsWith('auth-required') && !retried.has(id)) {
      retried.add(id)
      c.authenticate()
      setTimeout(() => c.send(['EVENT', events.find((e) => e.id === id)]), 1000)
      return
    }
    results[id] = ok ? 'accepted' : `refused: ${reason}`
    if (Object.keys(results).length === events.length) c.done({ results })
  }).then((r) => ({ results, ...r }))
}

function findOn(relay, ids, key) {
  const found = new Set()
  const filter = { authors: [getPublicKey(key)], kinds: KINDS }
  let retried = false
  return connect(relay, key, (send) => send(['REQ', 'q', filter]), ([type, , payload], c) => {
    if (type === 'EVENT' && ids.includes(payload.id)) found.add(payload.id)
    if (type === 'EOSE') c.done({ found: [...found] })
    if (type === 'CLOSED') {
      if (retried || !String(payload).startsWith('auth-required')) return c.done({ error: `closed: ${payload}` })
      retried = true
      c.authenticate()
      setTimeout(() => c.send(['REQ', 'q', filter]), 1000)
    }
  })
}

async function check(state) {
  const key = groupKey(state.secret)
  const ids = state.events.map((e) => e.id)
  const relays = Object.fromEntries(await Promise.all(state.relays.map(async (r) => [r, await findOn(r, ids, key)])))
  state.checks.push({ at: new Date().toISOString(), relays })
  writeFileSync(STATE, JSON.stringify(state, null, 1))

  const days = ((Date.now() - Date.parse(state.publishedAt)) / 864e5).toFixed(1)
  console.log(`\nStill stored after ${days} days (one column per event, kind/bytes):`)
  console.log(' '.repeat(26) + state.events.map((e) => `${e.kind}/${e.size}`.padEnd(12)).join(''))
  for (const [relay, r] of Object.entries(relays)) {
    const cells = state.events.map((e) => {
      if (r.error) return '?'
      if (r.found.includes(e.id)) return 'yes'
      return state.published[relay].results[e.id] === 'accepted' ? 'LOST' : '-'
    })
    console.log(relay.padEnd(26) + cells.map((c) => c.padEnd(12)).join('') + (r.error ?? ''))
  }
}

const command = process.argv[2]
if (command === 'publish') {
  if (existsSync(STATE)) throw new Error('Already published. Use "check".')
  const secret = randomBytes(32).toString('hex')
  const key = groupKey(secret)
  const conversation = nip44.v2.utils.getConversationKey(key, getPublicKey(key))
  const signed = KINDS.flatMap((kind) => SIZES.map((size) => ({
    size,
    event: finalizeEvent({
      kind,
      created_at: Math.floor(Date.now() / 1000),
      tags: [],
      content: nip44.v2.encrypt(randomBytes(size / 2).toString('hex'), conversation),
    }, key),
  })))
  const events = signed.map((s) => s.event)
  const published = Object.fromEntries(await Promise.all(RELAYS.map(async (r) => [r, await publishTo(r, events, key)])))
  const state = {
    publishedAt: new Date().toISOString(), secret, relays: RELAYS,
    events: signed.map(({ size, event }) => ({ id: event.id, kind: event.kind, size })), published, checks: [],
  }
  writeFileSync(STATE, JSON.stringify(state, null, 1))
  for (const [relay, r] of Object.entries(published)) {
    const problems = [...new Set(Object.values(r.results).filter((x) => x !== 'accepted'))]
    const accepted = Object.values(r.results).filter((x) => x === 'accepted').length
    console.log(`${relay.padEnd(26)}accepted ${accepted}/${events.length} ${r.error ?? ''} ${problems.join(' | ')}`)
  }
  await check(state)
} else if (command === 'check') {
  await check(JSON.parse(readFileSync(STATE, 'utf8')))
} else {
  console.log('Usage: node relay-test.mjs publish | check')
}
process.exit(0)
