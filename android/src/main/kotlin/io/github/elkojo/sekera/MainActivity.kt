package io.github.elkojo.sekera

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.elkojo.sekera.ui.SekeraUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** What another app or a notification asked to open. */
sealed interface Incoming {
    data class OpenGroup(val group: String) : Incoming

    data object OpenSettings : Incoming

    data class Link(val text: String) : Incoming

    data class File(val uri: Uri) : Incoming
}

class MainActivity : ComponentActivity() {
    private val incoming = MutableStateFlow<Incoming?>(null)

    /** Applies the text size. Doing it here also covers dialogs and menus. */
    override fun attachBaseContext(base: Context) {
        val percent = (base.applicationContext as SekeraApp).settings.textSize
        // Only the font size is set, everything else still follows the system.
        val size = Configuration().apply { fontScale = base.resources.configuration.fontScale * percent / 100 }
        super.attachBaseContext(if (percent == 100) base else base.createConfigurationContext(size))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SekeraApp
        if (savedInstanceState == null) incoming.value = read(intent)
        setContent { SekeraUi(app, incoming) }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.visible = true
                app.updateInstant()
                try {
                    app.syncer.live.collect {}
                } finally {
                    app.visible = false
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)?.let { incoming.value = it }
    }

    private fun read(intent: Intent): Incoming? {
        intent.getStringExtra(GROUP)?.let { return Incoming.OpenGroup(it) }
        if (intent.getBooleanExtra(SETTINGS, false)) return Incoming.OpenSettings
        val data = intent.data
        val file = if (intent.action == Intent.ACTION_SEND) IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) else data
        return when {
            file?.scheme == "content" -> Incoming.File(file)
            intent.action == Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(Incoming::Link)
            data != null -> Incoming.Link(data.toString())
            else -> null
        }
    }

    companion object {
        const val GROUP = "group"
        const val SETTINGS = "settings"
    }
}
