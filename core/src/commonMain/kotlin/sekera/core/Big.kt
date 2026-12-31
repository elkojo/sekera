package sekera.core

/** Whole number of any size, backed by the platform's own implementation. */
internal expect class Big : Comparable<Big> {
    operator fun plus(other: Big): Big
    operator fun minus(other: Big): Big
    operator fun times(other: Big): Big

    /** Rounds towards zero. */
    operator fun div(other: Big): Big

    /** Has the sign of the left side, like `%` on [Long]. */
    operator fun rem(other: Big): Big
    override fun compareTo(other: Big): Int
}

/** [digits] must be a valid whole number. */
internal expect fun big(digits: String): Big

internal fun big(value: Long): Big = big(value.toString())

internal fun Big.toLongOrNull(): Long? = toString().toLongOrNull()

internal fun powerOfTen(exponent: Int): Big = big("1" + "0".repeat(exponent))
