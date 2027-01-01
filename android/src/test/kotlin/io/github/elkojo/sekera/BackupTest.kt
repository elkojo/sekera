package io.github.elkojo.sekera

import sekera.sync.SignedOperation
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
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
    private val file = Backup.write(groups, "correct horse")

    @Test
    fun readsWhatItWrites() {
        assertEquals(groups.map { BackupGroup.Signed(it) }, Backup.read(file, "correct horse"))
        assertFalse(file.decodeToString().contains("operations"))
    }

    @Test
    fun anyPasswordWorksAndNoneIsNeeded() {
        val signed = groups.map { BackupGroup.Signed(it) }
        for (password in listOf("1", " ", "ř", "x".repeat(500))) assertEquals(signed, Backup.read(Backup.write(groups, password), password))
        val open = Backup.write(groups, "")
        assertTrue(Backup.isBackup(open.decodeToString()))
        for (password in listOf("", "typed for nothing")) assertEquals(signed, Backup.read(open, password))
        assertFailsWith<Backup.NeedsPassword> { Backup.read(file, "") }
        assertFailsWith<Backup.WrongPasswordOrDamaged> { Backup.read(open.copyOf(open.size - 5), "") }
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

    @Test
    fun readsBackupsOfTheFirstVersion() {
        val start = "SEKERA1\n".toByteArray() + ByteArray(28).also(SecureRandom()::nextBytes)
        val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA256").generateSecret(PBEKeySpec("correct horse".toCharArray(), start.copyOfRange(8, 24), 600_000, 256)).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, start.copyOfRange(24, 36)))
            updateAAD(start)
        }
        val old = start + cipher.doFinal("""{"groups":[{"id":"g","me":"a","operations":{"1":"text"}}]}""".toByteArray())
        assertEquals(listOf<BackupGroup>(BackupGroup.Unsigned("g", "a", mapOf("1" to "text"))), Backup.read(old, "correct horse"))
    }
}
