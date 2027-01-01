package io.github.elkojo.sekera.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.elkojo.sekera.Backup
import io.github.elkojo.sekera.AutoBackup
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.SekeraApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun BackupScreen(app: SekeraApp, back: () -> Unit) {
    val groups = app.groups
    val scope = app.scope
    val context = LocalContext.current
    val resources = LocalResources.current
    // Saved, because Android may restart the app while the file picker is open.
    var password by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val messages = remember { SnackbarHostState() }

    fun run(done: Int, work: suspend () -> Unit) {
        busy = true
        scope.launch {
            val message = try {
                work()
                done
            } catch (e: CancellationException) {
                throw e
            } catch (_: Backup.WrongPasswordOrDamaged) {
                R.string.backup_wrong
            } catch (_: Backup.NeedsPassword) {
                R.string.backup_needs_password
            } catch (_: Backup.NotABackup) {
                R.string.backup_not
            } catch (_: Exception) {
                R.string.backup_failed
            }
            busy = false
            messages.showSnackbar(resources.getString(message))
        }
    }

    val create = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) run(R.string.backup_saved) {
            withContext(Dispatchers.IO) {
                val file = Backup.write(groups.export(), password)
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(file) }
            }
        }
    }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
        if (uri != null) run(R.string.backup_restored) {
            val restored = withContext(Dispatchers.IO) {
                Backup.read(context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }, password)
            }
            groups.import(restored)
        }
    }

    Screen(stringResource(R.string.backup), back, snackbar = { SnackbarHost(messages) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            val ready = !busy
            Text(stringResource(R.string.backup_help))
            OutlinedTextField(
                password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.password)) },
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            if (password.isEmpty()) Text(stringResource(R.string.backup_open), style = MaterialTheme.typography.bodySmall)
            Button({ create.launch("sekera-${LocalDate.now()}.backup") }, Modifier.fillMaxWidth(), ready) { Text(stringResource(R.string.create_backup)) }
            Text(stringResource(R.string.restore_help))
            OutlinedButton({ open.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), ready) { Text(stringResource(R.string.restore_backup)) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Automatic(app, messages)
        }
    }
}

@Composable
private fun Automatic(app: SekeraApp, messages: SnackbarHostState) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val backup = app.autoBackup
    var on by remember { mutableStateOf(backup.on) }
    var busy by remember { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    // Saved, because Android may restart the app while the folder is chosen.
    var password by rememberSaveable { mutableStateOf("") }

    fun run(done: Int, failed: Int, work: suspend () -> Boolean) {
        busy = true
        app.scope.launch {
            val worked = work()
            on = backup.on
            busy = false
            messages.showSnackbar(resources.getString(if (worked) done else failed))
        }
    }

    val choose = rememberLauncherForActivityResult(OpenDocumentTree()) { uri: Uri? ->
        val typed = password
        password = ""
        if (uri != null) run(R.string.auto_backup_started, R.string.auto_backup_folder_wrong) { backup.turnOn(uri, typed) }
    }

    Heading(stringResource(R.string.auto_backup))
    SwitchRow(stringResource(R.string.auto_backup_switch), stringResource(R.string.auto_backup_help, AutoBackup.KEEP), on) { new ->
        if (busy) return@SwitchRow
        if (new) asking = true else {
            backup.turnOff()
            on = false
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (on) {
        if (app.settings.backupFailed) Text(stringResource(R.string.auto_backup_failed), color = MaterialTheme.colorScheme.error)
        val last = app.settings.lastBackup
        if (last > 0) Text(stringResource(R.string.last_backup, displayDateTime(context, last)), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(if (app.settings.backupPassword.isEmpty()) R.string.auto_backup_open else R.string.auto_backup_locked), style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ run(R.string.backup_saved, R.string.auto_backup_failed) { backup.run() } }, Modifier.fillMaxWidth(), !busy) { Text(stringResource(R.string.backup_now)) }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false; password = "" },
            title = { Text(stringResource(R.string.auto_backup)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.auto_backup_password_help))
                    OutlinedTextField(
                        password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.password)) },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            },
            confirmButton = {
                TextButton({
                    asking = false
                    try {
                        choose.launch(null)
                    } catch (_: ActivityNotFoundException) {
                        run(R.string.auto_backup_started, R.string.auto_backup_folder_wrong) { false }
                    }
                }) { Text(stringResource(R.string.choose_folder)) }
            },
            dismissButton = { TextButton({ asking = false; password = "" }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
