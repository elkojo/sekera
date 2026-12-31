package sekera.core

private val decimalNumber = Regex("""(\d{1,30})(?:\.(\d{1,30}))?""")

/** An exchange rate as a decimal number: how many units of the target currency one unit is worth. */
internal class Rate private constructor(val digits: Big, val decimals: Int) {
    companion object {
        /** Null unless [text] is a plain positive decimal number such as "24.508". */
        fun parse(text: String): Rate? {
            val (whole, fraction) = decimalNumber.matchEntire(text)?.destructured ?: return null
            val digits = big(whole + fraction)
            return if (digits > big(0)) Rate(digits, fraction.length) else null
        }
    }
}

/**
 * Converts [amount] with a [rate] given as decimal text, rounded half up to the smallest unit of [to].
 * Null if the rate is not valid or the result is too large.
 */
public fun convert(amount: Long, from: Currency, to: Currency, rate: String): Long? {
    if (amount !in 0..MAX_AMOUNT) return null
    val parsed = Rate.parse(rate) ?: return null
    val numerator = big(amount) * parsed.digits * powerOfTen(to.decimals)
    val denominator = powerOfTen(parsed.decimals + from.decimals)
    val rounded = (numerator * big(2) + denominator) / (denominator * big(2))
    return rounded.toLongOrNull()?.takeIf { it <= MAX_AMOUNT }
}
