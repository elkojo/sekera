package io.github.elkojo.sekera

import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode
import sekera.core.operationText
import sekera.sync.SignedOperation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupFormTest {
    private fun group(vararg extra: Change): Group {
        val changes = listOf(Change.SetGroup("Trip", "CZK"), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob"))) + extra
        return Group(StoredGroup("g", "a", "1".repeat(64), changes.mapIndexed { i, it -> SignedOperation(operationText("g", "phone", i + 1L, i + 1L, 0, it), "") }), "phone")
    }

    private val lunch = Entry("e", Kind.EXPENSE, 123450, "CZK", listOf(Part("a", 123450)), SplitMode.EQUAL, listOf(Part("a", 1), Part("b", 1)), note = "Oběd v Říčanech", time = 0)

    @Test
    fun onlyWhatWasChangedIsRecorded() {
        val start = GroupForm.edit(group())
        assertEquals(emptyList(), start.changes(start, group()))
        assertEquals(listOf<Change>(Change.SetGroup("Alps", "CZK")), start.copy(name = " Alps ").changes(start, group()))
        assertEquals(listOf<Change>(Change.SetMember(Member("b", "Bob", 2))), start.with("b") { copy(weight = "2") }.changes(start, group()))
        assertEquals(listOf<Change>(Change.SetMember(Member("b", "Bob", active = false))), start.with("b") { copy(active = false) }.changes(start, group()))
    }

    @Test
    fun changesOfOthersInTheMeantimeStay() {
        val start = GroupForm.edit(group())
        val now = group(Change.SetMember(Member("b", "Robert")), Change.SetMember(Member("c", "Cyril")), Change.SetGroup("Alps", "CZK"))
        assertEquals(emptyList(), start.changes(start, now))
        assertEquals(listOf<Change>(Change.SetMember(Member("b", "Robert", 3))), start.with("b") { copy(weight = "3") }.changes(start, now))
    }

    @Test
    fun newPeople() {
        val start = GroupForm.edit(group())
        val empty = start.withNewMember()
        assertTrue(empty.valid)
        assertEquals(emptyList(), empty.changes(start, group()))
        val added = empty.with(empty.members.last().id) { copy(name = " Dana ") }
        assertEquals(listOf<Change>(Change.SetMember(Member(empty.members.last().id, "Dana"))), added.changes(start, group()))
        assertEquals("a", added.user)
        assertNull(start.copy(me = "nobody").user)
    }

    @Test
    fun newGroup() {
        val start = GroupForm.new()
        assertFalse(start.valid)
        assertFalse(start.copy(name = "Alps").valid)
        val me = start.members.first().id
        val form = start.copy(name = " Alps ").with(me) { copy(name = "Anna") }
        assertTrue(form.valid)
        assertEquals(listOf(Change.SetGroup("Alps", "EUR"), Change.SetMember(Member(me, "Anna"))), form.changes(start, null))
        assertEquals(me, form.user)
    }

    @Test
    fun nameAndWeightAreChecked() {
        val start = GroupForm.edit(group())
        assertFalse(start.copy(name = " ").valid)
        assertFalse(start.with("a") { copy(name = "") }.valid)
        for (weight in listOf("", "0", "1001", "1.5", "x")) assertFalse(start.with("a") { copy(weight = weight) }.valid)
    }

    @Test
    fun currencyStaysOnceThereAreEntries() {
        val euro = Currency.of("EUR")!!
        val start = GroupForm.edit(group())
        assertEquals(listOf<Change>(Change.SetGroup("Trip", "EUR")), start.copy(currency = euro).changes(start, group()))
        assertEquals(emptyList(), start.copy(currency = euro).changes(start, group(Change.SetEntry(lunch))))
    }

    @Test
    fun search() {
        val group = group(Change.SetEntry(lunch))
        for (text in listOf("", "obed", "OBĚD ricanech", "anna obed", "1234.5", "1234,5", "czk bob")) assertTrue(EntryFilter(text).matches(group, lunch), text)
        for (text in listOf("dinner", "obed cyril", "EUR")) assertFalse(EntryFilter(text).matches(group, lunch), text)
        assertTrue(EntryFilter(person = "b", currency = "CZK").matches(group, lunch))
        assertFalse(EntryFilter(person = "c").matches(group, lunch))
        assertFalse(EntryFilter(currency = "EUR").matches(group, lunch))
    }
}
