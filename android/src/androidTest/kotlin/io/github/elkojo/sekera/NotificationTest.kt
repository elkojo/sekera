package io.github.elkojo.sekera

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Part
import sekera.core.SplitMode
import sekera.core.operationText
import sekera.sync.Nostr
import sekera.sync.SignedOperation

/** The real app and the real status bar. */
@RunWith(AndroidJUnit4::class)
class NotificationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as SekeraApp
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val id = randomId()
    private val friend = Nostr.newSecretKey()
    private var count = 0L

    @Before
    fun setUp() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        app.groups.change(id, listOf(Change.SetGroup("Trip", "CZK"), Change.SetMember(Member("a", "Anna")), Change.SetMember(Member("b", "Bob"))), me = "a")
    }

    @After
    fun cleanUp() = runBlocking {
        app.openGroup = null
        Notifications.clear(app, id)
        app.groups.remove(id)
    }

    private fun friendChanges(amount: Long) = runBlocking {
        val entry = Entry("1", Kind.EXPENSE, amount, "CZK", listOf(Part("b", amount)), SplitMode.EQUAL, listOf(Part("b", 1)))
        count++
        val text = operationText(id, Nostr.publicKey(friend), count, 100 + count, 0, Change.SetEntry(entry))
        app.groups.receive(id, listOf(SignedOperation(text, Nostr.sign(Nostr.hash(text), friend))))
    }

    private fun shown() = manager.activeNotifications.filter { it.tag?.startsWith("$id ") == true }

    private fun waitFor(number: Int) = runBlocking { withTimeout(5000) { while (shown().size != number) delay(50) } }

    @Test
    fun everyChangeIsShownUntilTheGroupIsOpened() {
        friendChanges(100)
        waitFor(1)
        manager.cancelAll()
        waitFor(0)
        friendChanges(200) // an update of the same entry
        waitFor(1)
        app.openGroup = id
        waitFor(0)
        friendChanges(300)
        runBlocking { delay(500) }
        assertEquals("the change is on the screen already", 0, shown().size)
        app.openGroup = null
        friendChanges(400)
        waitFor(1)
    }
}
