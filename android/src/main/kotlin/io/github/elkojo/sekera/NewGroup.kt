package io.github.elkojo.sekera

import sekera.core.CsvImport
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Member

/** What a new group starts with. */
class NewGroup(
    val currency: Currency,
    val members: List<Member>,
    val me: String?,
    /** From a file. They need all [members], and the currency cannot change. */
    val entries: List<Entry> = emptyList(),
    /** Line numbers of the file that could not be read. */
    val unreadable: List<Int> = emptyList(),
) {
    companion object {
        /** The same people again, for the next trip. The groups stay independent. */
        fun like(group: Group): NewGroup {
            val members = group.activeMembers.map { it.id to it.copy(id = randomId()) }
            return NewGroup(group.currency!!, members.map { it.second }, members.find { it.first == group.me }?.second?.id)
        }

        fun from(file: CsvImport) = NewGroup(file.currency, file.members.sortedBy { it.name.lowercase() }, null, file.entries, file.unreadable)
    }
}

/** Spreadsheets and some apps write UTF-16, which starts with a mark. */
fun decodeText(bytes: ByteArray): String {
    fun startsWith(vararg mark: Int) = bytes.size >= mark.size && mark.withIndex().all { (i, b) -> bytes[i] == b.toByte() }
    return when {
        startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> bytes.decodeToString()
    }
}
