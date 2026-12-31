package sekera.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CurrencyTableTest {
    @Test
    fun decimalsMatchTheIsoTableInJava() {
        val iso = java.util.Currency.getAvailableCurrencies().associateBy { it.currencyCode }
        val notInIso = Currency.all.filter { it.code !in iso }
        assertEquals(setOf("CNH", "GGP", "IMP", "JEP", "SAT"), notInIso.map { it.code }.toSet())
        for (currency in Currency.all - notInIso.toSet()) {
            assertEquals(iso.getValue(currency.code).defaultFractionDigits, currency.decimals, currency.code)
        }
        assertTrue(Currency.all.size > 150)
    }
}
