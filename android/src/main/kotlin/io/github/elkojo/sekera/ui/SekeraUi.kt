package io.github.elkojo.sekera.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.SekeraApp
import io.github.elkojo.sekera.Theme
import io.github.elkojo.sekera.randomId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import sekera.core.Change
import sekera.core.Payment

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

    NavHost(nav, startDestination = "groups") {
        composable("groups") {
            GroupListScreen(all.values, open = { nav.navigate("group/$it") }, create = { nav.navigate("new") }, backup = { nav.navigate("backup") }, join = { nav.navigate("join") }, settings = { nav.navigate("settings") })
        }
        composable("settings") { SettingsScreen(app, back = nav::popBackStack) }
        composable("join?link={link}", listOf(navArgument("link") { type = NavType.StringType; defaultValue = "" })) { entry ->
            JoinScreen(app, entry.arguments?.getString("link").orEmpty(), back = nav::popBackStack, joined = { nav.navigate("group/$it") { popUpTo("groups") } })
        }
        composable("group/{group}/share") { entry ->
            val group = entry.group() ?: return@composable
            ShareScreen(app, group, back = nav::popBackStack)
        }
        composable("backup") { BackupScreen(groups, scope, back = nav::popBackStack) }
        composable("new") {
            GroupEditScreen(
                group = null, back = nav::popBackStack,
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
            GroupScreen(
                group, back = nav::popBackStack,
                edit = { nav.navigate("group/${group.id}/edit") },
                deleted = { nav.navigate("group/${group.id}/deleted") },
                remove = { remove(group.id) },
                share = { nav.navigate("group/${group.id}/share") },
                setMe = { member -> scope.launch { groups.setMe(group.id, member) } },
                openEntry = { nav.navigate("group/${group.id}/entry?id=$it") },
                newEntry = { nav.navigate("group/${group.id}/entry") },
                markPaid = { nav.navigate("group/${group.id}/entry?from=${it.from}&to=${it.to}&amount=${it.amount}") },
            )
        }
        composable("group/{group}/edit") { entry ->
            val group = entry.group() ?: return@composable
            GroupEditScreen(
                group, back = nav::popBackStack,
                save = { changes, me ->
                    scope.launch {
                        if (changes.isNotEmpty()) groups.change(group.id, changes)
                        if (me != group.me) groups.setMe(group.id, me)
                    }
                    nav.popBackStack()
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
                restore = { old, latest -> change(group.id, Change.SetEntry(old, basedOn = latest)) },
            )
        }
        val optional = listOf("id", "from", "to", "amount").map { navArgument(it) { type = NavType.StringType; nullable = true } }
        composable("group/{group}/entry?id={id}&from={from}&to={to}&amount={amount}", optional) { entry ->
            val group = entry.group() ?: return@composable
            val id = entry.arguments?.getString("id")
            EntryScreen(
                group, isNew = id == null, app.settings, app.rates,
                start = {
                    val from = entry.arguments?.getString("from")
                    val existing = group.state.entries[id] ?: group.state.incomplete[id]
                    when {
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
                    change(group.id, Change.SetEntry(saved, basedOn))
                    nav.popBackStack()
                },
                delete = { deletedId, basedOn ->
                    change(group.id, Change.DeleteEntry(deletedId, basedOn))
                    nav.popBackStack()
                },
                history = { nav.navigate("group/${group.id}/history/$it") },
            )
        }
    }
}
