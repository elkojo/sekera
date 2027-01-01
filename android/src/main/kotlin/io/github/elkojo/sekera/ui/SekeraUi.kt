package io.github.elkojo.sekera.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.elkojo.sekera.EntryForm
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.Incoming
import io.github.elkojo.sekera.NewGroup
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.SekeraApp
import io.github.elkojo.sekera.Theme
import io.github.elkojo.sekera.randomId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sekera.core.Change
import sekera.core.Entry
import sekera.core.Payment
import sekera.core.exportCsv

private val light = lightColorScheme(
    primary = Color(0xFF1F4D3A), onPrimary = Color.White, primaryContainer = Color(0xFFC9E8D6), onPrimaryContainer = Color(0xFF06281A),
    secondaryContainer = Color(0xFFDCE8DF), onSecondaryContainer = Color(0xFF14261C), tertiary = Color(0xFF8A4B14),
    background = Color(0xFFFAFBF8), surface = Color(0xFFFAFBF8), surfaceContainer = Color(0xFFEEF2EC), surfaceContainerHigh = Color(0xFFE8EDE6),
    surfaceContainerHighest = Color(0xFFE2E8E0),
)
private val dark = darkColorScheme(
    primary = Color(0xFF9FD5B7), onPrimary = Color(0xFF06281A), primaryContainer = Color(0xFF1F4D3A), onPrimaryContainer = Color(0xFFC9E8D6),
    secondaryContainer = Color(0xFF2C3D33), onSecondaryContainer = Color(0xFFDCE8DF), tertiary = Color(0xFFF0B98A),
    background = Color(0xFF111512), surface = Color(0xFF111512), surfaceContainer = Color(0xFF1C211D), surfaceContainerHigh = Color(0xFF262C27),
    surfaceContainerHighest = Color(0xFF313732),
)

@Composable
private fun SekeraTheme(theme: Theme, content: @Composable () -> Unit) {
    val useDark = when (theme) {
        Theme.SYSTEM -> isSystemInDarkTheme()
        Theme.LIGHT -> false
        Theme.DARK -> true
    }
    val activity = LocalActivity.current as? ComponentActivity
    // The clock and the buttons of the system must stay readable on our background.
    LaunchedEffect(useDark) {
        val none = android.graphics.Color.TRANSPARENT
        val bars = if (useDark) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none)
        activity?.enableEdgeToEdge(bars, bars)
        // Until the interface is drawn, for example after turning the phone.
        activity?.window?.decorView?.setBackgroundColor((if (useDark) dark else light).background.toArgb())
    }
    MaterialTheme(if (useDark) dark else light, content = content)
}

@Composable
fun SekeraUi(app: SekeraApp, incoming: MutableStateFlow<Incoming?>) = SekeraTheme(app.settings.theme) {
    val groups = app.groups
    val scope = app.scope
    val loaded by groups.all.collectAsStateWithLifecycle()
    val all = loaded ?: return@SekeraTheme
    val nav = rememberNavController()

    fun change(group: String, vararg changes: Change) {
        scope.launch { groups.change(group, changes.toList()) }
    }

    fun remove(group: String) {
        nav.popBackStack("groups", inclusive = false)
        scope.launch { groups.remove(group) }
    }

    var waiting by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    /** Runs [action] at once, or after the user has said who they are. */
    fun asMember(group: Group, action: () -> Unit) {
        if (group.mustSayWho) waiting = group.id to action else action()
    }

    /** What was just deleted, until the message about it is gone. */
    var deleted by remember { mutableStateOf<Pair<String, Entry>?>(null) }

    /** For pulling down. Goes on even if the user leaves the screen. */
    fun checkNow(shared: List<Group>): (suspend () -> Int)? {
        val ids = shared.filter { it.shared && !it.lostAccess }.map { it.id }.toSet()
        if (ids.isEmpty()) return null
        return { if (scope.async { app.syncer.sync(ids) }.await()) R.string.up_to_date else R.string.no_connection }
    }

    // A group can disappear while its screen is still closing.
    fun NavBackStackEntry.group(): Group? = all[arguments?.getString("group")]

    val context = LocalContext.current
    var message by rememberSaveable { mutableStateOf<Int?>(null) }
    val request by incoming.collectAsStateWithLifecycle()
    LaunchedEffect(request) {
        val current = request ?: return@LaunchedEffect
        incoming.value = null
        when (current) {
            is Incoming.OpenGroup -> if (current.group in all) nav.navigate("group/${current.group}") { popUpTo("groups") }
            is Incoming.OpenSettings -> nav.navigate("settings?update=true") { popUpTo("groups") }
            is Incoming.Link -> nav.navigate("join?link=${Uri.encode(current.text)}") { popUpTo("groups") }
            is Incoming.File -> scope.launch {
                val opened = openFile(context, app, current.uri)
                message = opened.message
                if (opened.route != null) nav.navigate(opened.route) { popUpTo("groups") }
            }
        }
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null }, text = { Text(stringResource(it)) },
            confirmButton = { TextButton({ message = null }) { Text(stringResource(R.string.ok)) } },
        )
    }

    waiting?.let { (id, action) ->
        val group = all[id] ?: return@let
        WhoAreYouDialog(group, close = { waiting = null }) { changes, me ->
            waiting = null
            scope.launch {
                groups.change(id, changes, me)
                action()
            }
        }
    }

    var table by remember { mutableStateOf<NewGroup?>(null) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val read = readTable(context, uri)
            if (read == null) message = R.string.import_wrong else {
                table = NewGroup.from(read)
                nav.navigate("new?import=true")
            }
        }
    }

    NavHost(nav, startDestination = "groups") {
        composable("groups") {
            GroupListScreen(all.values, open = { nav.navigate("group/$it") }, create = { nav.navigate("new") }, join = { nav.navigate("join") }, settings = { nav.navigate("settings") }, archived = app.settings.archived, backupFailed = app.settings.backupFailed, backup = { nav.navigate("backup") }, check = checkNow(all.values.toList()))
        }
        composable("settings?update={update}", listOf(navArgument("update") { type = NavType.BoolType; defaultValue = false })) { entry ->
            SettingsScreen(app, entry.arguments?.getBoolean("update") == true, back = nav::popBackStack, backup = { nav.navigate("backup") }, import = { open.launch(arrayOf("*/*")) })
        }
        composable("join?link={link}", listOf(navArgument("link") { type = NavType.StringType; defaultValue = "" })) { entry ->
            JoinScreen(app, entry.arguments?.getString("link").orEmpty(), back = nav::popBackStack, joined = { nav.navigate("group/$it") { popUpTo("groups") } })
        }
        composable("group/{group}/share") { entry ->
            val group = entry.group() ?: return@composable
            ShareScreen(app, group, back = nav::popBackStack)
        }
        composable("backup") { BackupScreen(app, back = nav::popBackStack) }
        composable(
            "new?like={like}&import={import}",
            listOf(navArgument("like") { type = NavType.StringType; nullable = true }, navArgument("import") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            val start = remember {
                if (entry.arguments?.getBoolean("import") == true) table else all[entry.arguments?.getString("like")]?.let(NewGroup::like)
            }
            GroupEditScreen(
                group = null, back = nav::popBackStack, start = start,
                save = { changes, me ->
                    val id = randomId()
                    scope.launch {
                        groups.change(id, changes, me)
                        nav.popBackStack()
                        nav.navigate("group/$id")
                    }
                },
            )
        }
        composable("group/{group}") { entry ->
            val group = entry.group() ?: return@composable
            LifecycleStartEffect(group.id) {
                app.openGroup = group.id
                onStopOrDispose { if (app.openGroup == group.id) app.openGroup = null }
            }
            val messages = remember { SnackbarHostState() }
            val resources = LocalResources.current
            // Asks as soon as the data is here, which can be a moment after joining.
            var later by rememberSaveable { mutableStateOf(false) }
            if (group.mustSayWho && !later && waiting == null) {
                WhoAreYouDialog(group, close = { later = true }, closeText = R.string.later) { changes, me -> scope.launch { groups.change(group.id, changes, me) } }
            }
            LaunchedEffect(deleted) {
                val (id, old) = deleted ?: return@LaunchedEffect
                try {
                    val result = messages.showSnackbar(resources.getString(R.string.entry_deleted), resources.getString(R.string.undo), duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) {
                        change(id, Change.SetEntry(old, basedOn = groups.all.value?.get(id)?.state?.history?.get(old.id)?.last()?.operation))
                    }
                } finally {
                    deleted = null
                }
            }
            val create = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri: Uri? ->
                if (uri != null) scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(group.state.exportCsv().encodeToByteArray()) } }.isSuccess
                    }
                    messages.showSnackbar(resources.getString(if (saved) R.string.export_saved else R.string.backup_failed))
                }
            }
            GroupScreen(
                group, back = nav::popBackStack,
                edit = { nav.navigate("group/${group.id}/edit") },
                deleted = { nav.navigate("group/${group.id}/deleted") },
                remove = { remove(group.id) },
                share = { nav.navigate("group/${group.id}/share") },
                setMe = { changes, member -> scope.launch { groups.change(group.id, changes, member) } },
                openEntry = { nav.navigate("group/${group.id}/entry?id=$it") },
                newEntry = { asMember(group) { nav.navigate("group/${group.id}/entry") } },
                markPaid = { asMember(group) { nav.navigate("group/${group.id}/entry?from=${it.from}&to=${it.to}&amount=${it.amount}") } },
                markAllPaid = { asMember(group) { change(group.id, *EntryForm.repayAll(group).map { Change.SetEntry(it) }.toTypedArray()) } },
                check = checkNow(listOf(group)),
                explain = { nav.navigate("group/${group.id}/member/$it") },
                archived = group.id in app.settings.archived,
                archive = { on ->
                    app.settings.archived = if (on) app.settings.archived + group.id else app.settings.archived - group.id
                    if (on) nav.popBackStack()
                },
                samePeople = { nav.navigate("new?like=${group.id}") },
                export = { create.launch(group.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").take(60) + ".csv") },
                news = remember(group.id) { app.news.filter { it.first == group.id }.map { it.second } }, messages = messages,
            )
        }
        composable("group/{group}/member/{member}") { entry ->
            val group = entry.group() ?: return@composable
            StatementScreen(group, entry.arguments?.getString("member").orEmpty(), back = nav::popBackStack, open = { nav.navigate("group/${group.id}/entry?id=$it") })
        }
        composable("group/{group}/edit") { entry ->
            val group = entry.group() ?: return@composable
            GroupEditScreen(
                group, back = nav::popBackStack,
                save = { changes, me ->
                    val store = {
                        if (changes.isNotEmpty() || me != group.me) scope.launch { groups.change(group.id, changes, me) }
                        nav.popBackStack()
                        Unit
                    }
                    if (me == null) asMember(group, store) else store()
                },
                remove = { remove(group.id) },
            )
        }
        composable("group/{group}/deleted") { entry ->
            val group = entry.group() ?: return@composable
            DeletedScreen(group, back = nav::popBackStack, open = { nav.navigate("group/${group.id}/history/$it") })
        }
        composable("group/{group}/history/{id}") { entry ->
            val group = entry.group() ?: return@composable
            HistoryScreen(
                group, entry.arguments?.getString("id").orEmpty(), back = nav::popBackStack,
                restore = { old, latest -> asMember(group) { change(group.id, Change.SetEntry(old, basedOn = latest)) } },
            )
        }
        val optional = listOf("id", "from", "to", "amount", "copy").map { navArgument(it) { type = NavType.StringType; nullable = true } }
        composable("group/{group}/entry?id={id}&from={from}&to={to}&amount={amount}&copy={copy}", optional) { entry ->
            val group = entry.group() ?: return@composable
            val id = entry.arguments?.getString("id")
            EntryScreen(
                group, isNew = id == null, isCopy = entry.arguments?.getString("copy") != null, app.settings, app.rates,
                start = {
                    val from = entry.arguments?.getString("from")
                    val existing = group.state.entries[id] ?: group.state.incomplete[id]
                    val original = group.state.entries[entry.arguments?.getString("copy")]
                    when {
                        original != null -> EntryForm.copyOf(group, original)
                        existing != null -> EntryForm.edit(group, existing)
                        from != null -> EntryForm.repayment(
                            group,
                            Payment(from, entry.arguments?.getString("to").orEmpty(), entry.arguments?.getString("amount")?.toLongOrNull() ?: 0),
                        )
                        else -> EntryForm.new(group)
                    }
                },
                back = nav::popBackStack,
                save = { saved, basedOn ->
                    asMember(group) {
                        change(group.id, Change.SetEntry(saved, basedOn))
                        nav.popBackStack()
                    }
                },
                delete = { deletedId, basedOn ->
                    asMember(group) {
                        val old = group.state.entries[deletedId] ?: group.state.incomplete[deletedId]
                        scope.launch {
                            groups.change(group.id, listOf(Change.DeleteEntry(deletedId, basedOn)))
                            if (old != null) deleted = group.id to old
                        }
                        // The message with "Undo" is there.
                        nav.popBackStack("group/{group}", inclusive = false)
                    }
                },
                history = { nav.navigate("group/${group.id}/history/$it") },
                copy = { asMember(group) { nav.navigate("group/${group.id}/entry?copy=$it") { popUpTo("group/{group}") } } },
            )
        }
    }
}
