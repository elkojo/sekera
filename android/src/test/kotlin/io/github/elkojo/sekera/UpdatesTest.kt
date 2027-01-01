package io.github.elkojo.sekera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UpdatesTest {
    @Test
    fun findsTheVersionInOurAddressOnly() {
        assertEquals("0.10.2", versionIn("https://github.com/elkojo/sekera/releases/tag/v0.10.2"))
        for (wrong in listOf(
            null, "", "https://github.com/elkojo/sekera/releases", "https://github.com/login",
            "https://github.com/other/sekera/releases/tag/v1.0.0", "https://github.com/elkojo/sekera/releases/tag/v1.0.0/../../x",
            "https://github.com/elkojo/sekera/releases/tag/v1.0", "http://github.com/elkojo/sekera/releases/tag/v1.0.0",
        )) assertNull(versionIn(wrong), "$wrong")
    }

    @Test
    fun comparesNumbersAndNotText() {
        assertTrue(isNewer("0.10.0", "0.9.9"))
        assertTrue(isNewer("1.0.0", "0.99.99"))
        assertTrue(isNewer("0.3.1", "0.3.0"))
        assertFalse(isNewer("0.3.0", "0.3.0"))
        assertFalse(isNewer("0.2.9", "0.3.0"))
    }
}
