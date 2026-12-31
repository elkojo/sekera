package io.github.elkojo.sekera.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.set
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.elkojo.sekera.Background
import io.github.elkojo.sekera.Backup
import io.github.elkojo.sekera.DEFAULT_RELAYS
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.MainActivity
import io.github.elkojo.sekera.Notifications
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.SekeraApp
import io.github.elkojo.sekera.Settings
import io.github.elkojo.sekera.Theme
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sekera.core.Change
import sekera.sync.Invite
import sekera.sync.isRelayAddress

/** Explains Sekera to people who do not have it, and opens the app for those who do. */
private const val INVITE_PAGE = "https://elkojo.github.io/sekera/"

private const val MAX_FILE = 20_000_000

@Composable
fun ShareScreen(app: SekeraApp, group: Group, back: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val messages = remember { SnackbarHostState() }
    var removing by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val askToNotify = rememberNotificationQuestion()

    Screen(stringResource(R.string.share_group), back, snackbar = { SnackbarHost(messages) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            if (group.lostAccess) {
                Text(stringResource(R.string.lost_access), color = MaterialTheme.colorScheme.error)
                return@Column
            }
            if (!group.shared) {
                Text(stringResource(R.string.share_help))
                Button(
                    {
                        askToNotify()
                        app.scope.launch { app.groups.change(group.id, listOf(Change.SetRelays(DEFAULT_RELAYS))) }
                    },
                    Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.start_sharing)) }
                return@Column
            }

            val link = remember(group) { group.invite().link(INVITE_PAGE) }
            Text(stringResource(R.string.invite_warning))
            QrCode(link)
            Button({ sendText(context, resources.getString(R.string.invite_text, group.name, link)) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.send_invite))
            }
            SyncState(app, group)

            Heading(stringResource(R.string.phones))
            Text(stringResource(R.string.phones_help), style = MaterialTheme.typography.bodySmall)
            for (device in group.state.devices.keys.sortedBy { group.authorOf(it) ?: "\uFFFF" }) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    val name = group.authorOf(device) ?: stringResource(R.string.unknown_phone, device.take(6))
                    Text(if (device == group.device) stringResource(R.string.this_phone, name) else name, Modifier.weight(1f))
                    if (device != group.device) TextButton({ removing = device }, enabled = !busy) { Text(stringResource(R.string.remove_access)) }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            Heading(stringResource(R.string.update_file))
            Text(stringResource(R.string.update_file_help), style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ app.scope.launch { sendUpdateFile(context, app, group) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.send_update_file)) }

            Relays(group) { relays -> app.scope.launch { app.groups.change(group.id, listOf(Change.SetRelays(relays))) } }
            SwitchRow(stringResource(R.string.mute), null, group.muted) { app.scope.launch { app.groups.setMuted(group.id, it) } }
        }
    }

    removing?.let { device ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.remove_access_question, group.authorOf(device) ?: stringResource(R.string.unknown_phone, device.take(6)))) },
            confirmButton = {
                TextButton({
                    removing = null
                    busy = true
                    app.scope.launch {
                        val done = app.syncer.removeAccess(group.id, setOf(device))
                        busy = false
                        messages.showSnackbar(resources.getString(if (done) R.string.access_removed else R.string.no_connection))
                    }
                }) { Text(stringResource(R.string.remove_access)) }
            },
            dismissButton = { TextButton({ removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SyncState(app: SekeraApp, group: Group) {
    val all by app.syncer.status.collectAsStateWithLifecycle()
    val status = all[group.id]
    var running by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(
            when {
                running -> stringResource(R.string.syncing)
                status == null -> stringResource(R.string.not_synced)
                status.working.isEmpty() -> stringResource(R.string.no_connection)
                else -> stringResource(R.string.synced, displayDateTime(status.time), status.working.size, status.working.size + status.failed.size)
            },
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
        )
        TextButton(
            { running = true; app.scope.launch { app.syncer.sync(setOf(group.id)); running = false } }, enabled = !running,
        ) { Text(stringResource(R.string.sync_now)) }
    }
}

@Composable
private fun Relays(group: Group, save: (List<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val current = group.state.relays.ifEmpty { group.relays }
    var text by rememberSaveable(current) { mutableStateOf(current.joinToString("\n")) }
    TextButton({ open = !open }) { Text(stringResource(R.string.relays)) }
    if (!open) return
    val relays = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val valid = relays.size in 1..8 && relays.all(::isRelayAddress)
    Text(stringResource(R.string.relays_help), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), isError = !valid, label = { Text(stringResource(R.string.relays)) })
    TextButton({ save(relays) }, enabled = valid && relays != current) { Text(stringResource(R.string.save)) }
}

@Composable
private fun QrCode(text: String) {
    val image = remember(text) {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 4)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
        createBitmap(matrix.width, matrix.height, Bitmap.Config.RGB_565).also { bitmap ->
            for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
                bitmap[x, y] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            }
        }.asImageBitmap()
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(image, stringResource(R.string.qr_code), Modifier.size(300.dp).background(Color.White), filterQuality = FilterQuality.None)
    }
}

/** Other apps to send to. Sekera can receive the same things, but sending them to itself makes no sense. */
private fun chooserFor(context: Context, intent: Intent) =
    Intent.createChooser(intent, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))

private fun sendText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(chooserFor(context, intent))
}

private suspend fun sendUpdateFile(context: Context, app: SekeraApp, group: Group) {
    val uri = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(folder, "update-${LocalDate.now()}.sekera")
        file.writeText(app.groups.updateFile(group.id))
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
    val intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(chooserFor(context, intent))
}

/** Asks for permission to show notifications, where Android needs it. */
@Composable
private fun rememberNotificationQuestion(): () -> Unit {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    return { if (Build.VERSION.SDK_INT >= 33 && !Notifications.allowed(context)) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

/** [link] is what another app sent, if anything. [joined] gets the group. */
@Composable
fun JoinScreen(app: SekeraApp, link: String, back: () -> Unit, joined: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(link) }
    val invite = remember(text) { Invite.read(text) }
    val askToNotify = rememberNotificationQuestion()
    val scan = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let { text = it } }
    val prompt = stringResource(R.string.scan_help)

    Screen(stringResource(R.string.join_group), back) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.join_help))
            OutlinedButton(
                { scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setBeepEnabled(false).setOrientationLocked(false).setPrompt(prompt)) },
                Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.scan)) }
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.invite_link)) }, maxLines = 4,
                isError = text.isNotBlank() && invite == null,
                supportingText = { if (text.isNotBlank() && invite == null) Text(stringResource(R.string.invite_wrong)) },
            )
            if (invite != null) {
                Text(stringResource(R.string.join_question, invite.name), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.join_relays, invite.relays.joinToString { it.removePrefix("wss://") }), style = MaterialTheme.typography.bodySmall)
                Button({
                    askToNotify()
                    app.scope.launch {
                        app.groups.join(invite)
                        joined(invite.group)
                        app.syncer.sync(setOf(invite.group))
                    }
                }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.join)) }
            }
        }
    }
}

/** What to tell the user about a file from another app, and which screen fits. */
class OpenedFile(val message: Int, val route: String?)

suspend fun openFile(context: Context, app: SekeraApp, uri: Uri): OpenedFile = withContext(Dispatchers.IO) {
    val text = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readNBytesUpTo(MAX_FILE + 1)
            if (bytes.size > MAX_FILE) null else bytes.decodeToString()
        }
    } catch (_: java.io.IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
    if (text == null) return@withContext OpenedFile(R.string.file_unreadable, null)
    if (Backup.isBackup(text)) return@withContext OpenedFile(R.string.file_is_backup, "backup")
    val groups = app.groups.readUpdateFile(text)
    if (groups.isEmpty()) OpenedFile(R.string.file_not_for_me, null) else OpenedFile(R.string.file_added, "group/${groups.first().id}")
}

private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

@SuppressLint("BatteryLife") // Only on request, for instant notifications without a push service. The app is not on Google Play.
@Composable
fun SettingsScreen(app: SekeraApp, back: () -> Unit) {
    val context = LocalContext.current
    val settings = app.settings
    var interval by remember { mutableStateOf(settings.checkInterval) }
    var instant by remember { mutableStateOf(settings.instant) }
    var rates by remember { mutableStateOf(settings.automaticRates) }
    val askToNotify = rememberNotificationQuestion()

    Screen(stringResource(R.string.settings), back) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Heading(stringResource(R.string.theme))
            Choice(listOf(Theme.SYSTEM to R.string.theme_system, Theme.LIGHT to R.string.theme_light, Theme.DARK to R.string.theme_dark), settings.theme) {
                settings.theme = it
                app.updateTheme()
            }
            Spacer(Modifier.height(16.dp))
            if (!Notifications.allowed(context)) Text(stringResource(R.string.notifications_blocked), color = MaterialTheme.colorScheme.error)
            Heading(stringResource(R.string.check_interval))
            Text(stringResource(R.string.check_interval_help), style = MaterialTheme.typography.bodySmall)
            for (minutes in Settings.INTERVALS) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) {
                        interval = minutes
                        settings.checkInterval = minutes
                        app.updateBackground()
                        if (minutes > 0) askToNotify()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(interval == minutes, null, Modifier.padding(12.dp))
                    Text(
                        when {
                            minutes == 0 -> stringResource(R.string.never)
                            minutes < 60 -> pluralStringResource(R.plurals.minutes, minutes, minutes)
                            else -> pluralStringResource(R.plurals.hours, minutes / 60, minutes / 60)
                        },
                    )
                }
            }
            SwitchRow(stringResource(R.string.instant), stringResource(R.string.instant_help), instant) { on ->
                instant = on
                settings.instant = on
                app.updateBackground()
                if (on) {
                    askToNotify()
                    if (!Background.ignoresBatteryLimits(context)) {
                        context.startActivity(Intent(ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
                    }
                }
            }
            SwitchRow(stringResource(R.string.automatic_rates), stringResource(R.string.automatic_rates_help), rates) { rates = it; settings.automaticRates = it }
        }
    }
}

@Composable
fun SwitchRow(title: String, help: String?, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 12.dp)) {
        Text(title)
        if (help != null) Text(help, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Switch(on, null)
}
