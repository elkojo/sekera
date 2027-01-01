package sekera.core

private const val MAX_ROWS = 20_000

/** Reads comma or semicolon separated values. Values in quotes can contain anything. Null if a quote is never closed. */
internal fun readCsv(text: String): List<List<String>>? {
    val clean = text.removePrefix("\uFEFF")
    val firstLine = clean.substringBefore('\n')
    val separator = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val value = StringBuilder()
    var quoted = false
    var i = 0
    fun endRow() {
        row += value.toString()
        value.clear()
        if (row.size > 1 || row[0].isNotBlank()) rows += row
        row = mutableListOf()
    }
    while (i < clean.length) {
        val c = clean[i]
        when {
            quoted && c == '"' && clean.getOrNull(i + 1) == '"' -> { value.append('"'); i++ }
            c == '"' && (quoted || value.isBlank()) -> { if (!quoted) value.clear(); quoted = !quoted }
            quoted -> value.append(c)
            c == separator -> { row += value.toString(); value.clear() }
            c == '\n' -> endRow()
            c != '\r' -> value.append(c)
        }
        i++
    }
    if (quoted) return null
    if (row.isNotEmpty() || value.isNotEmpty()) endRow()
    return rows
}

/** A spreadsheet would run a text that starts like this as a formula. */
private val formula = Regex("""^'*[=+\-@\t\r]""")

private fun protect(text: String) = if (formula.containsMatchIn(text)) "'$text" else text

private fun unprotect(text: String) = if (text.startsWith("'") && formula.containsMatchIn(text)) text.drop(1) else text

private fun quote(text: String) = "\"" + text.replace("\"", "\"\"") + "\""

/** Seconds are enough. Written as UTC, such as "2026-08-10 18:16:47". */
internal fun formatTime(time: Long): String {
    val seconds = time.floorDiv(1000L)
    val days = seconds.floorDiv(86_400L)
    val ofDay = seconds.mod(86_400L)
    // Howard Hinnant's calendar arithmetic: years start in March, so the leap day comes last.
    val shifted = days + 719_468
    val era = shifted.floorDiv(146_097L)
    val ofEra = shifted.mod(146_097L)
    val yearOfEra = (ofEra - ofEra / 1460 + ofEra / 36_524 - ofEra / 146_096) / 365
    val ofYear = ofEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val marchMonth = (5 * ofYear + 2) / 153
    val day = ofYear - (153 * marchMonth + 2) / 5 + 1
    val month = if (marchMonth < 10) marchMonth + 3 else marchMonth - 9
    val year = yearOfEra + era * 400 + if (month <= 2) 1 else 0
    fun two(n: Long) = "$n".padStart(2, '0')
    return "${"$year".padStart(4, '0')}-${two(month)}-${two(day)} ${two(ofDay / 3600)}:${two(ofDay / 60 % 60)}:${two(ofDay % 60)}"
}

internal fun parseTime(text: String): Long? {
    val match = Regex("""(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2})(?::(\d{2}))?)?""").matchEntire(text.trim()) ?: return null
    val (year, month, day, hour, minute) = match.groupValues.drop(1).map { it.ifEmpty { "0" }.toLong() }
    val second = match.groupValues[6].ifEmpty { "0" }.toLong()
    if (month !in 1..12 || day !in 1..31 || hour > 23 || minute > 59 || second > 59) return null
    val y = if (month <= 2) year - 1 else year
    val era = y.floorDiv(400L)
    val yearOfEra = y.mod(400L)
    val ofYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
    val days = era * 146_097 + yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + ofYear - 719_468
    val time = (days * 86_400 + hour * 3600 + minute * 60 + second) * 1000
    // A day such as February 30 would silently become another one.
    return time.takeIf { formatTime(it).startsWith(text.trim().take(10)) }
}

private val columns = listOf(
    "Date & time (UTC)", "Type", "Purpose", "Amount", "Currency", "Who paid", "Paid amounts", "For whom", "Split", "Split amounts",
    "Exchange rate", "Rate date", "Rate source", "Converted amount", "Group currency",
)

/** All entries of a group as a table, oldest first. [importCsv] reads it back. */
public fun GroupState.exportCsv(): String {
    val groupCurrency = currency ?: return ""
    val names = mutableMapOf<String, String>()
    for (member in members.values.sortedBy { it.id }) {
        // The list separator cannot be part of a name, and two people need two names.
        val plain = member.name.replace(';', ',').trim()
        names[member.id] = generateSequence(1) { it + 1 }.map { if (it == 1) plain else "$plain ($it)" }.first { it !in names.values }
    }
    fun people(parts: List<Part>) = parts.joinToString(";") { names[it.member] ?: "?" }
    val rows = entries.values.sortedWith(compareBy({ it.time }, { it.id })).map { entry ->
        val own = Currency.of(entry.currency)!!
        fun amounts(parts: List<Part>) = parts.joinToString(";") { formatAmount(it.value, own) }
        listOf(
            formatTime(entry.time), entry.kind.name.lowercase(), protect(entry.note), formatAmount(entry.amount, own), own.code,
            protect(people(entry.paidBy)), amounts(entry.paidBy), protect(people(entry.splitBetween)), entry.splitMode.name.lowercase(),
            if (entry.splitMode == SplitMode.EXACT) amounts(entry.splitBetween) else entry.splitBetween.joinToString(";") { "${it.value}" },
            entry.conversion?.rate.orEmpty(), entry.conversion?.date.orEmpty(), entry.conversion?.source.orEmpty(),
            formatAmount(entry.conversion?.amount ?: entry.amount, groupCurrency), groupCurrency.code,
        )
    }
    // Excel needs the mark at the beginning to read accents correctly.
    return "\uFEFF" + (listOf(columns) + rows).joinToString("") { row -> row.joinToString(",", transform = ::quote) + "\r\n" }
}

/** What a file contains. [unreadable] has the numbers of lines that make no sense, counted like a spreadsheet does. */
public class CsvImport(public val currency: Currency, public val members: List<Member>, public val entries: List<Entry>, public val unreadable: List<Int>)

/**
 * Reads the table of [exportCsv], or that of an app which writes split amounts and rates such as "CZK:0.0412" on a EUR
 * entry, meaning 1 CZK = 0.0412 EUR. Null if it is neither.
 */
public fun importCsv(text: String, newId: () -> String): CsvImport? {
    val rows = readCsv(text)?.takeIf { it.size in 2..MAX_ROWS } ?: return null
    val header = rows[0].map { it.trim() }
    val own = "Group currency" in header
    val timeColumn = if (own) columns[0] else "Date & time"
    if (!header.containsAll(listOf("Who paid", "Amount", "Currency", "For whom", "Split amounts", timeColumn))) return null
    fun List<String>.get(column: String) = getOrNull(header.indexOf(column)).orEmpty().trim()

    // The currency of the group is in every line, in the rate of foreign entries, or that of entries without a rate.
    val body = rows.drop(1)
    val codes = if (own) body.map { it.get("Group currency") } else {
        body.mapNotNull { it.get("Exchange rate").substringBefore(':', "").ifEmpty { null } }.ifEmpty { body.map { it.get("Currency") } }
    }
    val currency = codes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.let { Currency.of(it.key) } ?: return null

    val members = LinkedHashMap<String, Member>()
    val entries = mutableListOf<Entry>()
    val unreadable = mutableListOf<Int>()
    for ((index, row) in body.withIndex()) {
        val before = members.keys.toSet()
        fun people(column: String): List<String>? {
            val names = unprotect(row.get(column)).split(';').map { it.trim() }
            if (names.any { it.isEmpty() || it.length > 100 } || names.distinct().size != names.size) return null
            return names.map { name -> members.getOrPut(name) { Member(newId(), name) }.id }
        }
        val entry = readEntry(own, row::get, ::people, currency, timeColumn, newId)?.takeIf { it.isWellFormed() }
        if (entry != null) entries += entry else {
            unreadable += index + 2
            members.keys.retainAll(before)
        }
    }
    return if (entries.isEmpty()) null else CsvImport(currency, members.values.toList(), entries, unreadable)
}

private fun readEntry(own: Boolean, get: (String) -> String, people: (String) -> List<String>?, group: Currency, timeColumn: String, newId: () -> String): Entry? {
    val currency = Currency.of(get("Currency")) ?: return null
    val written = get("Amount")
    val amount = parseAmount(written.removePrefix("-"), currency)?.takeIf { it > 0 } ?: return null
    val kind = when (get("Type").lowercase()) {
        "repayment", "transfer" -> Kind.REPAYMENT
        "income" -> Kind.INCOME
        "expense", "" -> if (written.startsWith("-")) Kind.INCOME else Kind.EXPENSE
        else -> return null
    }
    val time = parseTime(get(timeColumn)) ?: return null
    fun amounts(column: String): List<Long>? =
        get(column).split(';').map { parseAmount(it.trim().removePrefix("-"), currency) }.takeIf { null !in it }?.filterNotNull()

    val payers = people("Who paid") ?: return null
    val paid = when {
        payers.size == 1 -> listOf(amount)
        own -> amounts("Paid amounts") ?: return null
        else -> return null // not known how it would be written
    }
    val receivers = people("For whom") ?: return null
    if (paid.size != payers.size) return null
    val (mode, values) = when {
        kind == Kind.REPAYMENT -> SplitMode.EQUAL to List(receivers.size) { 1L }
        !own -> guessSplit(amount, amounts("Split amounts")?.takeIf { it.size == receivers.size } ?: return null) ?: return null
        get("Split") == "exact" -> SplitMode.EXACT to (amounts("Split amounts") ?: return null)
        else -> {
            val mode = if (get("Split") == "weight") SplitMode.WEIGHT else SplitMode.EQUAL
            mode to get("Split amounts").split(';').map { it.trim().toLongOrNull() ?: return null }
        }
    }
    if (values.size != receivers.size) return null

    val conversion = if (currency == group) null else {
        val converted = parseAmount(get("Converted amount").removePrefix("-"), group) ?: return null
        val day = get("Rate date").takeIf { parseTime(it) != null } ?: formatTime(time).take(10)
        Conversion(group.code, converted, if (own) get("Exchange rate") else rateOf(amount, currency, converted, group), day, if (own) get("Rate source").take(50) else "import")
    }
    fun parts(ids: List<String>, values: List<Long>) = ids.zip(values).filter { it.second > 0 }.map { Part(it.first, it.second) }.sortedBy { it.member }
    return Entry(newId(), kind, amount, currency.code, parts(payers, paid), mode, parts(receivers, values), conversion, unprotect(get("Purpose")).take(500), time)
}

/** The rate that turns [amount] into [converted], with enough digits to give the same result again. */
public fun rateOf(amount: Long, from: Currency, converted: Long, to: Currency): String {
    val decimals = 12
    val upper = big(converted) * powerOfTen(from.decimals + decimals)
    val lower = big(amount) * powerOfTen(to.decimals)
    val digits = ((upper * big(2) + lower) / (lower * big(2))).toString().padStart(decimals + 1, '0')
    return (digits.dropLast(decimals) + "." + digits.takeLast(decimals)).trimEnd('0').trimEnd('.')
}

/**
 * Finds the weights behind rounded [shares], which often do not add up to [amount]. If there are no simple weights,
 * the shares are used as they are and the largest one takes the difference.
 */
private fun guessSplit(amount: Long, shares: List<Long>): Pair<SplitMode, List<Long>>? {
    val sum = shares.sum()
    val people = shares.count { it > 0 }
    if (people == 0) return null
    for (total in people.toLong()..20L) {
        val weights = shares.map { if (it == 0L) 0 else maxOf(1, (it * total * 2 + sum) / (sum * 2)) }
        if (weights.sum() != total) continue
        val close = shares.zip(weights).all { (share, weight) -> (share * total - amount * weight).let { if (it < 0) -it else it } <= total }
        if (close) return (if (weights.all { it <= 1 }) SplitMode.EQUAL else SplitMode.WEIGHT) to weights
    }
    val difference = amount - sum
    if (difference !in -people.toLong()..people.toLong()) return null
    val largest = shares.indexOf(shares.max())
    return SplitMode.EXACT to shares.mapIndexed { index, share -> if (index == largest) share + difference else share }
}
