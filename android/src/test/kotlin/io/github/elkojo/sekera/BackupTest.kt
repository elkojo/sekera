package io.github.elkojo.sekera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BackupTest {
    private val groups = listOf(StoredGroup("g", "a", listOf(StoredOperation("1", "Příliš žluťoučký"))), StoredGroup("h", null, emptyList()))
    private val file = Backup.write(groups, "correct horse")

    @Test
    fun readsWhatItWrites() {
        assertEquals(groups, Backup.read(file, "correct horse"))
        assertFalse(file.decodeToString().contains("operations"))
    }

    @Test
    fun rejectsWrongPasswordsAndDamage() {
        assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(file, "wrong horse") }
        for (position in listOf(10, 30, file.size - 1)) {
            val damaged = file.copyOf().also { it[position] = (it[position] + 1).toByte() }
            assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(damaged, "correct horse") }
        }
        assertFailsWith<Backup.NotABackup> { Backup.read("hello".toByteArray(), "correct horse") }
    }
}
