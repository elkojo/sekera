package io.github.elkojo.sekera.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.elkojo.sekera.Background
import io.github.elkojo.sekera.Language
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.SekeraApp
import io.github.elkojo.sekera.Settings
import io.github.elkojo.sekera.Theme
import java.io.IOException
import kotlinx.coroutines.launch

@SuppressLint("BatteryLife") // Only on request, for instant notifications without a push service. The app is not on Google Play.
private fun askToIgnoreBatteryLimits(context: Context) {
    if (!Background.ignoresBatteryLimits(context)) {
        context.startActivity(Intent(ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
    }
}

/** [toUpdate] scrolls to the new version of the app, which is at the end. */
@Composable
fun SettingsScreen(app: SekeraApp, toUpdate: Boolean, back: () -> Unit, backup: () -> Unit, import: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val settings = app.settings
    val messages = remember { SnackbarHostState() }
    var interval by remember { mutableIntStateOf(settings.checkInterval) }
    var instant by remember { mutableStateOf(settings.instant) }
    var rates by remember { mutableStateOf(settings.automaticRates) }
    val askToNotify = rememberNotificationQuestion()

    val scroll = rememberScrollState()
    val available = app.updates.available
    var shown by rememberSaveable { mutableStateOf(if (toUpdate) null else available) }
    LaunchedEffect(available) {
        if (available != null && available != shown) {
            repeat(2) { withFrameNanos {} } // until the button has its place
            scroll.animateScrollTo(scroll.maxValue)
        }
        shown = available
    }

    Screen(stringResource(R.string.settings), back, snackbar = { SnackbarHost(messages) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(scroll).padding(16.dp)) {
            val language = Language.chosen(context)
            ComboBox(stringResource(R.string.language), listOf("" to stringResource(R.string.theme_system)) + Language.ALL, language) {
                if (it != language && Language.choose(context, it)) activity?.recreate()
            }
            Heading(stringResource(R.string.theme))
            Choice(listOf(Theme.SYSTEM to R.string.theme_system, Theme.LIGHT to R.string.theme_light, Theme.DARK to R.string.theme_dark), settings.theme) {
                settings.theme = it
                app.updateTheme()
            }
            ComboBox(stringResource(R.string.text_size), Settings.TEXT_SIZES.map { it to stringResource(R.string.percent, it) }, settings.textSize) {
                if (it != settings.textSize) {
                    settings.textSize = it
                    activity?.recreate()
                }
            }

            Heading(stringResource(R.string.notifications))
            NotificationWarning()
            val intervals = Settings.INTERVALS.map { minutes ->
                minutes to when {
                    minutes == 0 -> stringResource(R.string.never)
                    minutes < 60 -> pluralStringResource(R.plurals.minutes, minutes, minutes)
                    else -> pluralStringResource(R.plurals.hours, minutes / 60, minutes / 60)
                }
            }
            ComboBox(stringResource(R.string.check_interval), intervals, interval) { minutes ->
                interval = minutes
                settings.checkInterval = minutes
                app.updateBackground()
                if (minutes > 0) askToNotify()
            }
            Text(stringResource(R.string.check_interval_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            if (interval > 0) {
                val last = settings.lastCheck
                Text(
                    if (last == 0L) stringResource(R.string.never_checked) else stringResource(R.string.last_check, displayDateTime(context, last)),
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                )
            }
            SwitchRow(stringResource(R.string.instant), stringResource(R.string.instant_help), instant) { on ->
                instant = on
                settings.instant = on
                app.updateBackground()
                if (on) {
                    askToNotify()
                    askToIgnoreBatteryLimits(context)
                }
            }
            var limited by remember { mutableStateOf(false) }
            LifecycleResumeEffect(Unit) {
                limited = !Background.ignoresBatteryLimits(context)
                onPauseOrDispose {}
            }
            if (limited && (interval > 0 || instant)) {
                Text(stringResource(R.string.battery_help), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                TextButton({ askToIgnoreBatteryLimits(context) }) { Text(stringResource(R.string.battery_allow)) }
            }

            Heading(stringResource(R.string.rates))
            SwitchRow(stringResource(R.string.automatic_rates), stringResource(R.string.automatic_rates_help), rates) { rates = it; settings.automaticRates = it }

            Heading(stringResource(R.string.data))
            OutlinedButton(backup, Modifier.fillMaxWidth()) { Text(stringResource(R.string.backup)) }
            OutlinedButton(import, Modifier.fillMaxWidth()) { Text(stringResource(R.string.import_csv)) }

            Heading(stringResource(R.string.updates))
            AppUpdates(app, messages, askToNotify)
        }
    }
}

@Composable
private fun AppUpdates(app: SekeraApp, messages: SnackbarHostState, askToNotify: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val settings = app.settings
    val updates = app.updates
    var interval by remember { mutableIntStateOf(settings.updateInterval) }
    var busy by remember { mutableStateOf(false) }

    /** [work] returns a message, if there is something to say. */
    fun run(work: suspend () -> String?) {
        busy = true
        scope.launch {
            val message = try {
                work()
            } catch (_: IOException) {
                resources.getString(R.string.update_failed)
            } finally {
                busy = false
            }
            if (message != null) messages.showSnackbar(message)
        }
    }

    val names = mapOf(0 to R.string.never, 1 to R.string.every_day, 7 to R.string.every_week, 30 to R.string.every_month)
    ComboBox(stringResource(R.string.update_interval), Settings.UPDATE_INTERVALS.map { it to stringResource(names.getValue(it)) }, interval) { days ->
        interval = days
        settings.updateInterval = days
        Background.scheduleUpdates(context, days)
        if (days > 0) askToNotify()
    }
    Text(stringResource(R.string.update_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    val available = updates.available
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(
            if (available == null) stringResource(R.string.installed_version, updates.installed) else stringResource(R.string.update_available, available),
            Modifier.weight(1f),
        )
        TextButton(
            { run { if (updates.check() == null) resources.getString(R.string.newest_installed) else null } }, enabled = !busy,
        ) { Text(stringResource(R.string.check_now)) }
    }
    if (available != null) {
        Button({ run { updates.install(context, updates.download(available)); null } }, Modifier.fillMaxWidth(), enabled = !busy) {
            Text(stringResource(R.string.update_install))
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
}
