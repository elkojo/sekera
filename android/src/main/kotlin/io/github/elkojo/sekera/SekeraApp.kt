package io.github.elkojo.sekera

import android.app.Application
import android.app.UiModeManager
import android.content.res.Configuration
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SekeraApp : Application() {
    /** Saving must finish even when the user leaves the screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val groups by lazy { Groups(Store(this), Dispatchers.IO) }
    val settings by lazy { Settings(this) }
    val syncer by lazy { Syncer(groups, scope, networks(this)) }
    var rates = Rates(::downloadText)
    val updates by lazy { Updates(this, settings) }
    val autoBackup by lazy { AutoBackup(this, settings, groups) }

    /** The group on the screen right now. Its changes are shown there instead of in a notification. */
    var openGroup: String? = null
        set(value) {
            field = value
            if (value != null) Notifications.clear(this, value)
        }
    private val newsOnScreen = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 10)

    /** Group and text of changes that arrive while the group is on the screen. */
    val news: SharedFlow<Pair<String, String>> = newsOnScreen.asSharedFlow()

    private fun announce(group: Group, news: List<News>) {
        if (group.id in settings.archived) return
        if (group.id == openGroup) newsOnScreen.tryEmit(group.id to Notifications.summary(Language.wrap(this), group, news)) else Notifications.show(this, group, news)
    }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        updateTheme()
        groups.onNews = ::announce
        groups.onLocalChange = { if (anyShared()) Background.send(this) }
        scope.launch { groups.load() }
        scope.launch { updates.removeOldDownloads() }
        // Nothing runs in the background until a group is shared.
        scope.launch { groups.all.filterNotNull().map { anyShared() }.distinctUntilChanged().collect { updateBackground() } }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The language may be another one now.
        Notifications.createChannels(this)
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
