package sekera.core

import java.math.BigInteger

internal actual class Big(private val value: BigInteger) : Comparable<Big> {
    actual operator fun plus(other: Big): Big = Big(value + other.value)
    actual operator fun minus(other: Big): Big = Big(value - other.value)
    actual operator fun times(other: Big): Big = Big(value * other.value)
    actual operator fun div(other: Big): Big = Big(value / other.value)
    actual operator fun rem(other: Big): Big = Big(value.rem(other.value))
    actual override fun compareTo(other: Big): Int = value.compareTo(other.value)
    override fun toString(): String = value.toString()
}

internal actual fun big(digits: String): Big = Big(BigInteger(digits))
