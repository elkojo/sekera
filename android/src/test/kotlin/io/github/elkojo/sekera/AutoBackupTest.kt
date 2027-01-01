package io.github.elkojo.sekera

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class AutoBackupTest {
    private val start = LocalDateTime.of(2026, 12, 20, 9, 5, 7)
    private val own = List(8) { AutoBackup.nameOf("abc123", start.plusWeeks(it.toLong())) }

    @Test
    fun deletesOnlyTheOldestOfItsOwn() {
        assertEquals("sekera-auto-abc123-2026-12-20-090507.backup", own.first())
        val others = List(9) { AutoBackup.nameOf("other1", start.plusDays(it.toLong())) } +
            listOf("holiday.jpg", "sekera-2026-12-20.backup", "sekera-auto-abc123-notes.backup", "my ${own[0]}", "${own[0]}.txt")
        assertEquals(own.take(3).toSet(), AutoBackup.tooOld((own + others).shuffled(), "abc123").toSet())
    }

    @Test
    fun keepsEverythingWhileThereAreFew() = assertEquals(emptyList(), AutoBackup.tooOld(own.take(AutoBackup.KEEP), "abc123"))
}
