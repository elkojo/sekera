package io.github.elkojo.sekera.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.elkojo.sekera.EntryForm
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.Groups
import io.github.elkojo.sekera.Rates
import io.github.elkojo.sekera.Settings
import io.github.elkojo.sekera.randomId
import kotlinx.coroutines.CoroutineScope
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
fun SekeraUi(groups: Groups, settings: Settings, rates: Rates, scope: CoroutineScope) = MaterialTheme(if (isSystemInDarkTheme()) dark else light) {
    val loaded by groups.all.collectAsStateWithLifecycle()
    val all = loaded ?: return@MaterialTheme
    val nav = rememberNavController()

    fun change(group: String, vararg changes: Change) {
        scope.launch { groups.change(group, changes.toList()) }
    }

    // A group can disappear while its screen is still closing.
    fun NavBackStackEntry.group(): Group? = all[arguments?.getString("group")]

    NavHost(nav, startDestination = "groups") {
        composable("groups") {
            GroupListScreen(all.values, open = { nav.navigate("group/$it") }, create = { nav.navigate("new") }, backup = { nav.navigate("backup") })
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
                remove = {
                    nav.popBackStack("groups", inclusive = false)
                    scope.launch { groups.remove(group.id) }
                },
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
                group, isNew = id == null, settings, rates,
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
