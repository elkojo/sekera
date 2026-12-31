package sekera.core

/**
 * A currency and its number of decimals.
 *
 * Amounts are stored in the smallest unit, so the decimals of a listed currency must never change.
 */
public class Currency private constructor(public val code: String, public val decimals: Int) {
    override fun toString(): String = code

    public companion object {
        /** Whole satoshis. Our own code: 1 BTC = 100,000,000 SAT. */
        public const val SAT: String = "SAT"

        private val byDecimals = mapOf(
            0 to "BIF CLP DJF GNF ISK JPY KMF KRW PYG RWF SAT UGX VND VUV XAF XOF XPF",
            2 to "AED AFN ALL AMD ANG AOA ARS AUD AWG AZN BAM BBD BDT BGN BMD BND BOB BRL BSD BTN BWP BYN BZD " +
                "CAD CDF CHF CNH CNY COP CRC CUP CVE CZK DKK DOP DZD EGP ERN ETB EUR FJD FKP GBP GEL GGP GHS " +
                "GIP GMD GTQ GYD HKD HNL HRK HTG HUF IDR ILS IMP INR IRR JEP JMD KES KGS KHR KPW KYD KZT LAK " +
                "LBP LKR LRD LSL MAD MDL MGA MKD MMK MNT MOP MRU MUR MVR MWK MXN MYR MZN NAD NGN NIO NOK NPR " +
                "NZD PAB PEN PGK PHP PKR PLN QAR RON RSD RUB SAR SBD SCR SDG SEK SGD SHP SLE SOS SRD SSP STN " +
                "SVC SYP SZL THB TJS TMT TOP TRY TTD TWD TZS UAH USD UYU UZS VES WST XCD XCG YER ZAR ZMW ZWG",
            3 to "BHD IQD JOD KWD LYD OMR TND",
        )

        private val byCode: Map<String, Currency> =
            byDecimals.flatMap { (decimals, codes) -> codes.split(' ').map { Currency(it, decimals) } }
                .associateBy { it.code }

        public val all: Collection<Currency> get() = byCode.values

        /** The currency with this code, or null if this version of the app does not know it. */
        public fun of(code: String): Currency? = byCode[code]
    }
}

/** No single amount may be larger, in smallest units. This keeps all sums far away from overflow. */
public const val MAX_AMOUNT: Long = 1_000_000_000_000

/** Reads "12", "12.5" or "12,50" as smallest units. Null if it is not a valid amount in this currency. */
public fun parseAmount(text: String, currency: Currency): Long? {
    val match = Regex("""(\d{1,13})(?:[.,](\d+))?""").matchEntire(text.trim()) ?: return null
    val (whole, fraction) = match.destructured
    if (fraction.length > currency.decimals) return null
    return (whole + fraction.padEnd(currency.decimals, '0')).toLongOrNull()?.takeIf { it <= MAX_AMOUNT }
}

/** Plain text such as "-12.50": always a point, no grouping, all decimals. */
public fun formatAmount(amount: Long, currency: Currency): String {
    val sign = if (amount < 0) "-" else ""
    val digits = amount.toString().removePrefix("-").padStart(currency.decimals + 1, '0')
    if (currency.decimals == 0) return sign + digits
    return sign + digits.dropLast(currency.decimals) + "." + digits.takeLast(currency.decimals)
}
