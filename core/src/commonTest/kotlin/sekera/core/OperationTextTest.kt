package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class OperationTextTest {
    private fun text(change: Change) = operationText("g", "phone", 3, 7, 1000, change)

    @Test
    fun readsWhatItWrites() {
        val entry = expense(currency = "EUR", conversion = Conversion("CZK", 2451, "24.508", "2026-12-31", "manual"), note = "Oběd \"U Sekery\"")
        val changes = listOf(
            Change.SetGroup("Hory", "CZK"),
            Change.SetMember(Member("a", "Anna", weight = 2, active = false)),
            Change.SetEntry(entry, basedOn = "x"),
            Change.SetEntry(entry),
            Change.DeleteEntry("e", "x"),
            Change.SetPhone("a"),
            Change.SetPhone(null),
            Change.SetRelays(listOf("wss://a", "wss://b")),
            Change.ChangeKey("old", "new", mapOf("phone" to "secret")),
        )
        for (change in changes) {
            assertEquals(Operation("id", "phone", 3, 7, 1000, change), readOperation("id", text(change), "g"))
        }
    }

    /** IDs are hashes of the text, so the format must stay exactly the same. */
    @Test
    fun formatIsFixed() {
        assertEquals(
            """{"format":1,"group":"g","device":"phone","sequence":3,"clock":7,"time":1000,"change":{"type":"setGroup","name":"Hory","currency":"CZK"}}""",
            text(Change.SetGroup("Hory", "CZK")),
        )
    }

    @Test
    fun keepsChangesFromNewerVersions() {
        val valid = text(Change.SetGroup("Hory", "CZK"))
        for (newer in listOf(valid.replace("setGroup", "setPhoto"), valid.replace("\"format\":1", "\"format\":2"))) {
            assertIs<Change.Unknown>(readOperation("id", newer, "g")?.change)
        }
    }

    @Test
    fun rejectsDamagedTextAndOtherGroups() {
        val valid = text(Change.SetGroup("Hory", "CZK"))
        assertNull(readOperation("id", valid, "other"))
        for (bad in listOf("", "{}", "null", "[]", valid.dropLast(2), valid.replace("\"clock\":7", "\"clock\":-7"), valid.replace("\"clock\":7", "\"clock\":${Long.MAX_VALUE}"))) {
            assertNull(readOperation("id", bad, "g"), bad)
        }
    }
}
