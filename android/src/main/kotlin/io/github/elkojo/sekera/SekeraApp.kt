package io.github.elkojo.sekera

import android.app.Application
import android.app.UiModeManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SekeraApp : Application() {
    /** Saving must finish even when the user leaves the screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val groups by lazy { Groups(Store(this)) }
    val settings by lazy { Settings(this) }
    val syncer by lazy { Syncer(groups, scope, networks(this)) }
    var rates = Rates()
    val updates by lazy { Updates(this, settings) }

    /** The user sees changes on the screen, so no notifications are needed. */
    var visible = false

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        updateTheme()
        groups.onNews = { group, news -> if (!visible) Notifications.show(this, group, news) }
        groups.onLocalChange = { if (anyShared()) Background.send(this) }
        scope.launch { groups.load() }
        scope.launch { updates.removeOldDownloads() }
        // Nothing runs in the background until a group is shared.
        scope.launch { groups.all.filterNotNull().map { anyShared() }.distinctUntilChanged().collect { updateBackground() } }
    }

    /** Lets Android draw the start screen in the chosen colours. Older versions follow the system there. */
    fun updateTheme() {
        if (Build.VERSION.SDK_INT < 31) return
        val mode = when (settings.theme) {
            Theme.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            Theme.LIGHT -> UiModeManager.MODE_NIGHT_NO
            Theme.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        getSystemService(UiModeManager::class.java).setApplicationNightMode(mode)
    }

    private fun anyShared() = groups.all.value.orEmpty().values.any { it.shared && !it.lostAccess }

    fun updateBackground() {
        Background.schedule(this, if (anyShared()) settings.checkInterval else 0)
        updateInstant()
    }

    /** Also called when the app comes to the screen, because Android may have refused the start in the background, for example after an update. */
    fun updateInstant() {
        // Before the groups are loaded nobody knows whether one is shared.
        if (groups.all.value != null) Background.setInstant(this, anyShared() && settings.instant)
    }
}
