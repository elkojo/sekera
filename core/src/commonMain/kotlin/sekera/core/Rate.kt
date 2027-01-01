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

private val scientificNumber = Regex("""(\d{1,20})(?:\.(\d{1,20}))?(?:[eE]([+-]?\d{1,2}))?""")

/** A positive number such as "24.5" or "5.1e-5" as plain decimal text. Null if it is something else or has unusually many digits. */
public fun plainRate(text: String): String? {
    val (whole, fraction, exponent) = scientificNumber.matchEntire(text)?.destructured ?: return null
    val digits = (whole + fraction).trimStart('0')
    val decimals = fraction.length - (exponent.ifEmpty { "0" }.toInt())
    return if (digits.isEmpty() || digits.length > 20 || decimals !in -20..20) null else withPoint(digits, decimals)
}

private fun withPoint(digits: String, decimals: Int): String {
    if (decimals <= 0) return digits + "0".repeat(-decimals)
    val padded = digits.padStart(decimals + 1, '0')
    return (padded.dropLast(decimals) + "." + padded.takeLast(decimals)).trimEnd('0').trimEnd('.')
}

private const val SAT_DECIMALS = 8

/** What one satoshi is worth, if one bitcoin costs [price], which comes from [plainRate]. Exact. */
public fun rateFromSat(price: String): String = Rate.parse(price)!!.let { withPoint(it.digits.toString(), it.decimals + SAT_DECIMALS) }

/** How many satoshis one unit is worth, if one bitcoin costs [price]. With at least 12 digits. */
public fun rateToSat(price: String): String {
    val rate = Rate.parse(price)!!
    val decimals = (0..40).first { rate.digits * powerOfTen(11) <= powerOfTen(SAT_DECIMALS + rate.decimals + it) }
    val upper = powerOfTen(SAT_DECIMALS + rate.decimals + decimals)
    return withPoint(((upper * big(2) + rate.digits) / (rate.digits * big(2))).toString(), decimals)
}
