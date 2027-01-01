package io.github.elkojo.sekera.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import io.github.elkojo.sekera.Groups
import io.github.elkojo.sekera.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun BackupScreen(groups: Groups, scope: CoroutineScope, back: () -> Unit) {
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
        }
    }
}
