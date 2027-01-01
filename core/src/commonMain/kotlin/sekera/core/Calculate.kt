package sekera.core

private val token = Regex("""\s*(\d{1,13}(?:[.,]\d{1,13})?|[-+*/×÷−:])""")

/** A fraction, so that nothing is rounded before the end. The lower part is always positive. */
private class Fraction(val upper: Big, val lower: Big) {
    fun plus(other: Fraction, sign: Long) = Fraction(upper * other.lower + other.upper * lower * big(sign), lower * other.lower)
}

private fun fraction(number: String): Fraction {
    val (whole, decimals) = number.replace(',', '.').split('.').let { it[0] to it.getOrElse(1) { "" } }
    return Fraction(big(whole + decimals), powerOfTen(decimals.length))
}

/**
 * Reads an amount or a simple sum such as "12.50 + 3 × 4" as smallest units. Times and divided come before plus and
 * minus. The result is rounded half up. Null if it is not complete, not valid, negative or too large.
 */
public fun calculate(text: String, currency: Currency): Long? {
    parseAmount(text, currency)?.let { return it }
    if (text.length > 200) return null
    val tokens = mutableListOf<String>()
    var position = 0
    val trimmed = text.trim()
    while (position < trimmed.length) {
        val match = token.find(trimmed, position)?.takeIf { it.range.first == position } ?: return null
        tokens += match.groupValues[1]
        position = match.range.last + 1
    }
    // A single number has to be a valid amount, so that "1.234" is not rounded without notice.
    if (tokens.size < 3 || tokens.size % 2 == 0) return null
    if (tokens.withIndex().any { (index, token) -> token[0].isDigit() != (index % 2 == 0) }) return null

    var sum = Fraction(big(0), big(1))
    var sign = 1L
    var term = fraction(tokens[0])
    for (index in 1 until tokens.size step 2) {
        val next = fraction(tokens[index + 1])
        when (tokens[index]) {
            "*", "×" -> term = Fraction(term.upper * next.upper, term.lower * next.lower)
            "/", "÷", ":" -> {
                if (next.upper <= big(0)) return null
                term = Fraction(term.upper * next.lower, term.lower * next.upper)
            }
            else -> {
                sum = sum.plus(term, sign)
                sign = if (tokens[index] == "+") 1 else -1
                term = next
            }
        }
    }
    sum = sum.plus(term, sign)
    if (sum.upper < big(0)) return null
    val result = (sum.upper * powerOfTen(currency.decimals) * big(2) + sum.lower) / (sum.lower * big(2))
    return result.toLongOrNull()?.takeIf { it <= MAX_AMOUNT }
}
