package sekera.sync

import kotlinx.coroutines.test.runTest
import sekera.core.Change
import sekera.core.Member
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val DAY = 86400L
private const val START = 1_800_000_000L

class SyncTest {
    private val key = Nostr.newSecretKey()
    private fun member(id: String) = Change.SetMember(Member(id, id))

    @Test
    fun aNewPhoneGetsTheWholeHistory() = runTest {
        val relay = FakeRelay("r")
        val anna = Phone(key).apply { change(Change.SetGroup("Trip", "CZK")) }
        for (i in 1..40) { anna.change(member("m$i")); anna.sync(listOf(relay), START + i) }
        val bob = Phone(key).apply { sync(listOf(relay), START + DAY) }
        assertEquals(anna.state, bob.state)
        assertEquals(40, bob.state.members.size)
    }

    @Test
    fun nothingIsSentTwice() = runTest {
        val relay = FakeRelay("r")
        val anna = Phone(key).apply { change(member("a")) }
        val bob = Phone(key)
        repeat(5) { anna.sync(listOf(relay), START + it * 5 * DAY); bob.sync(listOf(relay), START + it * 5 * DAY) }
        assertEquals(1, relay.events.size)
    }

    @Test
    fun phonesWithASlowClockAreHeard() = runTest {
        val relay = listOf(FakeRelay("r"))
        val anna = Phone(key).apply { change(member("a")); sync(relay, START) }
        val bob = Phone(key).apply { sync(relay, START + 1); change(member("b")); sync(relay, START - DAY) }
        anna.sync(relay, START + 60)
        assertEquals(bob.state, anna.state)
    }

    @Test
    fun membersRestoreWhatARelayLost() = runTest {
        val relay = FakeRelay("r")
        val anna = Phone(key).apply { change(member("a")); sync(listOf(relay), START) }
        val bob = Phone(key).apply { sync(listOf(relay), START + 1) }
        relay.events.clear()
        bob.sync(listOf(relay), START + 8 * DAY) // Anna is gone, Bob brings back her operation
        val cyril = Phone(key).apply { sync(listOf(relay), START + 8 * DAY + 1) }
        assertEquals(anna.state, cyril.state)
    }

    @Test
    fun relaysSeeNothingReadable() = runTest {
        val relay = FakeRelay("r")
        Phone(key).apply { change(member("Anna Nováková")); sync(listOf(relay), START) }
        val text = relay.events.single().json
        for (secret in listOf("Anna", "setMember", GROUP, key)) assertFalse(secret in text, secret)
        assertTrue(Phone(Nostr.newSecretKey()).also { it.sync(listOf(relay), START) }.stored.isEmpty())
    }

    @Test
    fun forgedOperationsAreIgnored() = runTest {
        val relay = FakeRelay("r")
        val anna = Phone(key).apply { change(member("a")) }
        val real = anna.stored.values.single()
        val forged = listOf(
            real.copy(text = real.text.replace("\"name\":\"a\"", "\"name\":\"x\"")),
            real.copy(signature = Nostr.sign(real.id, Nostr.newSecretKey())),
            SignedOperation.create("f".repeat(32), emptyList(), listOf(member("x")), anna.deviceKey, 0).single(),
            SignedOperation("{}", "00"),
        )
        relay.events += pack(forged, key, START)
        relay.events += Nostr.event("not encrypted", key, START)
        assertTrue(Phone(key).also { it.sync(listOf(relay), START) }.stored.isEmpty())
    }

    /** Phones that are often offline, and relays that lose, repeat and shuffle. In the end all must agree. */
    @Test
    fun everybodyAgreesInTheEnd() = runTest {
        for (seed in 1..40) {
            val random = Random(seed)
            val relays = List(3) { FakeRelay("r$it", random) }
            val phones = List(4) { Phone(key) }
            phones[0].change(Change.SetGroup("Trip", "CZK"))
            var now = START
            repeat(40) {
                now += random.nextLong(1, 2 * DAY)
                relays.forEach { it.loseConnection = 0.2; it.online = random.nextInt(4) > 0; if (random.nextInt(10) == 0) it.lose(0.5) }
                val phone = phones.random(random)
                phone.change(member("m${random.nextInt(10)}"))
                if (random.nextBoolean()) phone.sync(relays, now)
            }
            relays.forEach { it.loseConnection = 0.0; it.online = true }
            repeat(2) { now += 8 * DAY; phones.forEach { it.sync(relays, now) } }
            phones.forEach { assertEquals(phones[0].state, it.state, "seed $seed") }
            assertEquals(phones.flatMap { it.stored.keys }.toSet(), phones[0].stored.keys)
            assertFalse(hasGaps(phones[0].operations))
        }
    }

    @Test
    fun aRemovedPhoneGetsNothingNew() = runTest {
        val relays = listOf(FakeRelay("r1"), FakeRelay("r2"))
        val (anna, bob, eve) = List(3) { Phone(key) }
        anna.change(Change.SetGroup("Trip", "CZK"))
        for (round in 1..2) for (phone in listOf(anna, bob, eve)) { if (round == 1) phone.change(Change.SetPhone(null)); phone.sync(relays, START + round) }

        bob.change(member("written offline"))
        anna.change(changeKey(key, anna.deviceKey, anna.state.devices.keys - eve.device))
        anna.change(member("after"))
        // Still offline: the old key stays until the others can learn of the new one.
        relays.forEach { it.online = false }
        anna.sync(relays, START + 9)
        assertEquals(key, anna.groupKey)
        relays.forEach { it.online = true }
        for (time in 10..12) for (phone in listOf(anna, bob, eve)) phone.sync(relays, START + time)

        assertNotEquals(key, anna.groupKey)
        assertEquals(anna.groupKey, bob.groupKey)
        assertEquals(anna.state, bob.state)
        assertTrue("written offline" in anna.state.members)
        assertEquals(Access.Lost, accessAfter(eve.operations, eve.groupKey, eve.deviceKey))
        anna.change(member("secret"))
        for (phone in listOf(anna, bob, eve)) phone.sync(relays, START + 20)
        assertTrue("secret" in bob.state.members)
        assertFalse("secret" in eve.state.members)

        // Somebody invited later sees the whole history.
        assertEquals(anna.state, Phone(anna.groupKey).also { it.sync(relays, START + 21) }.state)
    }

    @Test
    fun simultaneousKeyChangesLeadToOneKey() = runTest {
        val relay = listOf(FakeRelay("r"))
        val phones = List(3) { Phone(key).apply { change(Change.SetPhone(null)) } }
        repeat(2) { phones.forEach { p -> p.sync(relay, START + it) } }
        for (phone in phones.take(2)) phone.change(changeKey(key, phone.deviceKey, phone.state.devices.keys))
        // Both write before anybody reads.
        for (phone in phones.take(2)) relay[0].events += pack(phone.stored.values.toList(), key, START + 3)
        repeat(3) { phones.forEach { p -> p.sync(relay, START + 4 + it) } }
        assertEquals(1, phones.map { it.groupKey }.toSet().size)
        assertEquals(1, phones.map { it.state }.toSet().size)
    }
}
