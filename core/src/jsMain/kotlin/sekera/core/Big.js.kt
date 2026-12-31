package sekera.core

@JsName("BigInt")
private external fun nativeBigInt(digits: String): dynamic

internal actual class Big(private val value: dynamic) : Comparable<Big> {
    actual operator fun plus(other: Big): Big = Big(value + other.value)
    actual operator fun minus(other: Big): Big = Big(value - other.value)
    actual operator fun times(other: Big): Big = Big(value * other.value)
    actual operator fun div(other: Big): Big = Big(value / other.value)
    actual operator fun rem(other: Big): Big = Big(value % other.value)
    actual override fun compareTo(other: Big): Int =
        if (value < other.value) -1 else if (value > other.value) 1 else 0
    override fun toString(): String = value.toString().unsafeCast<String>()
}

internal actual fun big(digits: String): Big = Big(nativeBigInt(digits))
