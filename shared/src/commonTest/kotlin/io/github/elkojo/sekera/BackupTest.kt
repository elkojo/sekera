package io.github.elkojo.sekera

import sekera.sync.SignedOperation
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupTest {
    private val groups = listOf(
        StoredGroup("g", "a", "key 1", listOf(SignedOperation("Příliš žluťoučký", "s")), "Trip", listOf("wss://a", "wss://b")),
        StoredGroup("h", null, "key 2", emptyList()),
    )
    private suspend fun file() = Backup.write(groups, "correct horse")

    @Test
    fun readsWhatItWrites() = runTest {
        val file = file()
        assertEquals(groups.map { BackupGroup.Signed(it) }, Backup.read(file, "correct horse"))
        assertFalse(file.decodeToString().contains("operations"))
    }

    @Test
    fun anyPasswordWorksAndNoneIsNeeded() = runTest {
        val file = file()
        val signed = groups.map { BackupGroup.Signed(it) }
        for (password in listOf("1", " ", "ř", "x".repeat(500))) assertEquals(signed, Backup.read(Backup.write(groups, password), password))
        val open = Backup.write(groups, "")
        assertTrue(Backup.isBackup(open.decodeToString()))
        for (password in listOf("", "typed for nothing")) assertEquals(signed, Backup.read(open, password))
        assertFailsWith<Backup.NeedsPassword> { Backup.read(file, "") }
        assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(open.copyOf(open.size - 5), "") }
    }

    @Test
    fun rejectsWrongPasswordsAndDamage() = runTest {
        val file = file()
        assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(file, "wrong horse") }
        for (position in listOf(10, 30, file.size - 1)) {
            val damaged = file.copyOf().also { it[position] = (it[position] + 1).toByte() }
            assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(damaged, "correct horse") }
        }
        assertFailsWith<Backup.NotABackup> { Backup.read("hello".encodeToByteArray(), "correct horse") }
    }

    /** Written by Sekera 0.6.1 for Android. Both platforms must always be able to open it. */
    @Test
    fun readsPublishedBackups() = runTest {
        val file = Base64.decode("U0VLRVJBMgod7868PmqI7sPQUYecS9/cRV8SfZdXp1gMkdW39G5ojPK+mUoO0Aj6prOZcFgpKNhnrjvQZ4nCqc8DFhPWe19XwgoP3RzrFRjcOllqlIPeqv4e7hIAVBu5GV5+W6AdKbuwsgQG0Vw/XkDK+f8X1t6+V5r2YnFa72XONZiMmDcPN09XsUCGt5haMpNjfAeWeJQ2hSq6MGH0VSuPTLpCUBhPf3lSZFZMxccOto8ts5ikQcItrocq")
        val group = StoredGroup("g", "a", "key 1", listOf(SignedOperation("Žlutý kůň", "s")), "Trip", listOf("wss://a"))
        assertEquals(listOf<BackupGroup>(BackupGroup.Signed(group)), Backup.read(file, "Heslo ř 🪓"))
    }

    @Test
    fun readsBackupsOfTheFirstVersion() = runTest {
        val file = Base64.decode("U0VLRVJBMQrmO3rEPYYRPjrOiClozPCfIm9RShGHCa+9FqTdvs3ySCoFMNIdfr/3HRyUfkEb/UyPVDd41a2WwqmcPKynjnaeykwg/BMYKszd7THegNtvvKHOd/XoO5yPIq+bYFc7nnyw2PEaIbQ=")
        assertEquals(listOf<BackupGroup>(BackupGroup.Unsigned("g", "a", mapOf("1" to "text"))), Backup.read(file, "correct horse"))
    }
}
