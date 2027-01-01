package io.github.elkojo.sekera

import sekera.core.Change
import sekera.core.Currency
import sekera.core.Member

/** One person in the form. [needed]: already in the group or in entries, so the name must not be empty. */
data class MemberForm(val id: String, val name: String = "", val weight: String = "1", val active: Boolean = true, val needed: Boolean = false) {
    constructor(member: Member) : this(member.id, member.name, "${member.weight}", member.active, needed = true)

    /** Null if something is missing or wrong. */
    fun toMember(): Member? = weight.trim().toLongOrNull()?.takeIf { it in 1..1000 && name.isNotBlank() }?.let { Member(id, name.trim(), it, active) }
}

/** What was typed about a group: its name, its currency and its people. */
data class GroupForm(val name: String, val currency: Currency, val members: List<MemberForm>, val me: String?) {
    /** Lines for new people that stayed empty are ignored. */
    private val used = members.filter { it.needed || it.name.isNotBlank() }

    val valid: Boolean = name.isNotBlank() && used.isNotEmpty() && used.all { it.toMember() != null }

    /** The member who uses this device, if there is such a line. */
    val user: String? get() = me?.takeIf { used.any { member -> member.id == it } }

    fun with(member: String, change: MemberForm.() -> MemberForm) = copy(members = members.map { if (it.id == member) it.change() else it })

    fun withNewMember() = copy(members = members + MemberForm(randomId()))

    /**
     * What to record. For an existing group only what differs from [start], so that changes of others that arrived
     * in the meantime stay. [group] is the group as it is now.
     */
    fun changes(start: GroupForm, group: Group?): List<Change> {
        check(valid)
        if (group == null) return listOf(Change.SetGroup(name.trim(), currency.code)) + used.map { Change.SetMember(it.toMember()!!) }
        val now = Change.SetGroup(group.state.name, (group.currency ?: currency).code)
        val new = Change.SetGroup(if (name == start.name) now.name else name.trim(), if (currency == start.currency || isCurrencyFixed(group)) now.currency else currency.code)
        return listOf(new).filter { it != now } + used.mapNotNull { typed ->
            val old = start.members.find { it.id == typed.id }
            val current = group.state.members[typed.id]
            val mine = typed.toMember()!!
            val merged = if (old == null || current == null) mine else Member(
                typed.id,
                if (typed.name == old.name) current.name else mine.name,
                if (typed.weight == old.weight) current.weight else mine.weight,
                if (typed.active == old.active) current.active else mine.active,
            )
            if (merged == current) null else Change.SetMember(merged)
        }
    }

    companion object {
        const val MAX_NAME = 100

        /** Two empty lines, the first one for the user. */
        fun new() = List(2) { MemberForm(randomId()) }.let { GroupForm("", Currency.of("EUR")!!, it, it.first().id) }

        fun from(start: NewGroup) = GroupForm("", start.currency, start.members.map(::MemberForm), start.me)

        fun edit(group: Group) = GroupForm(
            group.state.name, group.currency!!, group.state.members.values.sortedBy { it.name.lowercase() }.map(::MemberForm), group.me,
        )

        /** Balances are kept in the currency of the group, so it stays once there are entries. */
        fun isCurrencyFixed(group: Group) = group.state.history.isNotEmpty()
    }
}
