package sekera.sync

import sekera.core.Change
import sekera.core.Member
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InviteAndFileTest {
    private val key = Nostr.newSecretKey()
    private val invite = Invite(GROUP, key, listOf("wss://nos.lol", "wss://relay.example.org:444/path"), "Výlet 🪓")
    private val page = "https://example.org/sekera/"

    @Test
    fun readsInvitesFromLinksAndMessages() {
        val link = invite.link(page)
        assertEquals(invite, Invite.read(link))
        assertEquals(invite, Invite.read("Join us:\n$link\nSee you!"))
        assertTrue(link.length < 500)
    }

    @Test
    fun rejectsBadInvites() {
        val bad = listOf(
            invite.copy(key = "0".repeat(64)), invite.copy(key = "x"), invite.copy(group = "../x"), invite.copy(relays = emptyList()),
            invite.copy(relays = listOf("ws://nos.lol")), invite.copy(relays = listOf("wss://a@b")), invite.copy(relays = listOf("https://nos.lol")),
        )
        for (one in bad) assertNull(Invite.read(one.link(page)), one.toString())
        for (text in listOf("", page, "$page#", "$page#${"A".repeat(100)}", invite.link(page).dropLast(20))) assertNull(Invite.read(text), text)
    }

    @Test
    fun longTextsInAnyLanguageFit() {
        val key = Nostr.newSecretKey()
        val operations = SignedOperation.create(GROUP, emptyList(), List(20) { Change.SetMember(Member("m$it", "\"漢".repeat(3000))) }, key, 0)
        val events = pack(operations, key, 1)
        assertEquals(operations, events.flatMap { unpack(it, key) })
        assertTrue(events.all { it.json.length < 65_000 }, "${events.maxOf { it.json.length }}")
    }

    @Test
    fun updateFilesNeedTheGroupKey() {
        val operations = SignedOperation.create(GROUP, emptyList(), List(300) { Change.SetMember(Member("m$it", "Name $it")) }, Nostr.newSecretKey(), 0)
        val events = assertNotNull(UpdateFile.read(UpdateFile.write(operations, key, 1)))
        assertTrue(events.size > 1)
        assertEquals(operations, events.flatMap { unpack(it, key) })
        assertTrue(events.flatMap { unpack(it, Nostr.newSecretKey()) }.isEmpty())
        assertNull(UpdateFile.read("hello"))
        assertNull(UpdateFile.read("""{"sekera":2,"events":[]}"""))
    }
}
