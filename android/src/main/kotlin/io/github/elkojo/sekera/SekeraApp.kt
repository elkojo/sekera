package io.github.elkojo.sekera

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SekeraApp : Application() {
    /** Saving must finish even when the user leaves the screen. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val groups by lazy { Groups(Store(this)) }
    val settings by lazy { Settings(this) }
    var rates = Rates()

    override fun onCreate() {
        super.onCreate()
        scope.launch { groups.load() }
    }
}
