package sekera.core

/**
 * Splits [total] in proportion to [weights]. The parts always add up exactly to [total].
 *
 * Units left over from rounding down go to the largest remainders. Ties go to whoever comes first.
 */
internal fun split(total: Big, weights: List<Long>): List<Big> {
    val sum = big(weights.sum())
    val exact = weights.map { total * big(it) }
    val parts = exact.map { it / sum }
    return parts.giveUnits(total - parts.sum(), remainders = exact.map { it % sum })
}

/** Adds one unit each to the [count] parts with the largest [remainders]. */
internal fun List<Big>.giveUnits(count: Big, remainders: List<Big>): List<Big> {
    val lucky = indices.sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
        .take(count.toString().toInt()).toSet()
    return mapIndexed { index, part -> if (index in lucky) part + big(1) else part }
}

internal fun Iterable<Big>.sum(): Big = fold(big(0)) { sum, value -> sum + value }
