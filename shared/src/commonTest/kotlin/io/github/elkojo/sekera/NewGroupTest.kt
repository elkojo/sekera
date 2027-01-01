package io.github.elkojo.sekera

import sekera.core.Change
import sekera.core.Member
import sekera.core.operationText
import sekera.sync.SignedOperation
import kotlin.test.Test
import kotlin.test.assertEquals

class NewGroupTest {
    private fun group(vararg extra: Change, weightOfB: Long = 1): Group {
        val changes = listOf(
            Change.SetGroup("Group", "CZK"), Change.SetMember(Member("a", "Anna")),
            Change.SetMember(Member("b", "Bob", weightOfB)), Change.SetMember(Member("c", "Cyril")),
        ) + extra
        val operations = changes.mapIndexed { i, change -> SignedOperation(operationText("g", "phone", i + 1L, i + 1L, 0, change), "") }
        return Group(StoredGroup("g", "a", "1".repeat(64), operations), "phone")
    }

    @Test
    fun samePeopleInANewGroup() {
        val start = NewGroup.like(group(Change.SetMember(Member("c", "Cyril", active = false)), weightOfB = 2))
        assertEquals(listOf("Anna" to 1L, "Bob" to 2L), start.members.map { it.name to it.weight })
        assertEquals("Anna", start.members.single { it.id == start.me }.name)
        assertEquals(true, start.members.none { it.id in setOf("a", "b") })
    }

    @Test
    fun tablesInAnyEncoding() {
        val text = "Oběd 🪓"
        val marked = "\uFEFF$text"
        val big = marked.flatMap { listOf((it.code shr 8).toByte(), it.code.toByte()) }
        val little = marked.flatMap { listOf(it.code.toByte(), (it.code shr 8).toByte()) }
        for (bytes in listOf(marked.encodeToByteArray(), big.toByteArray(), little.toByteArray())) assertEquals(text, decodeText(bytes).removePrefix("\uFEFF"))
        assertEquals("", decodeText(ByteArray(0)))
    }
}
