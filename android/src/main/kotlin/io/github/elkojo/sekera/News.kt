package io.github.elkojo.sekera

import sekera.core.Change
import sekera.core.Entry

/** Something that somebody else did. [author] is null if it is not known who. */
sealed interface News {
    val author: String?

    data class Added(override val author: String?, val entry: Entry) : News

    data class Changed(override val author: String?, val entry: Entry) : News

    data class Deleted(override val author: String?, val entry: Entry) : News

    data class NewMember(override val author: String?, val name: String) : News
}

/** What the user should hear about after [old] became [new]: only other people's changes, and only entries with a part for the user. */
fun newsBetween(old: Group, new: Group): List<News> {
    val known = old.operations.mapTo(mutableSetOf()) { it.id }
    val foreign = new.operations.filter { operation ->
        operation.id !in known && operation.device != new.device && (new.me == null || new.state.devices[operation.device] != new.me)
    }
    val authors = LinkedHashMap<String, String?>()
    val members = LinkedHashMap<String, String?>()
    for (operation in foreign.sortedWith(compareBy({ it.clock }, { it.id }))) {
        val author = new.authorOf(operation.device)
        when (val change = operation.change) {
            is Change.SetEntry -> authors[change.entry.id] = author
            is Change.DeleteEntry -> authors[change.entryId] = author
            is Change.SetMember -> if (change.member.id !in old.state.members) members[change.member.id] = author
            else -> Unit
        }
    }
    fun Group.entry(id: String) = state.entries[id] ?: state.incomplete[id]
    fun Entry.concernsMe() = new.me == null || (paidBy + splitBetween).any { it.member == new.me }

    return members.map { (id, author) -> News.NewMember(author, new.nameOf(id)) } + authors.mapNotNull { (id, author) ->
        val before = old.entry(id)
        val after = new.entry(id)
        when {
            before == after || (before?.concernsMe() != true && after?.concernsMe() != true) -> null
            before == null -> News.Added(author, after!!)
            after == null -> News.Deleted(author, before)
            else -> News.Changed(author, after)
        }
    }
}
