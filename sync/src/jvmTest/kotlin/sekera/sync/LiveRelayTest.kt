package sekera.sync

import kotlinx.coroutines.runBlocking
import sekera.core.Change
import sekera.core.Member
import kotlin.test.Test
import kotlin.test.assertEquals

/** Talks to a real relay with invented data. Runs only if LIVE_RELAY is set, for example to wss://nos.lol */
class LiveRelayTest {
    @Test
    fun twoPhonesThroughARealRelay() {
        val address = System.getenv("LIVE_RELAY") ?: return
        val key = Nostr.newSecretKey()
        val now = System.currentTimeMillis() / 1000
        runBlocking {
            val anna = Phone(key).apply { change(Change.SetGroup("Test", "EUR"), Change.SetMember(Member("a", "Test"))) }
            WebRelay.open(address).use { syncWithRelay(GROUP, key, it, anna, now) }
            val bob = Phone(key)
            WebRelay.open(address).use { syncWithRelay(GROUP, key, it, bob, now + 1) }
            assertEquals(anna.state, bob.state)
            assertEquals("Test", bob.state.name)
        }
    }
}
