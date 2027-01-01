package io.github.elkojo.sekera.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.R
import sekera.core.Entry

@Composable
fun HistoryScreen(group: Group, id: String, back: () -> Unit, restore: (Entry, latest: String) -> Unit) = Screen(stringResource(R.string.history), back) { padding ->
    val versions = group.state.history[id].orEmpty()
    LazyColumn(contentPadding = padding) {
        items(versions.reversed(), key = { it.operation }) { version ->
            val entry = version.entry
            val what = when {
                entry == null -> R.string.was_deleted
                version === versions.first() -> R.string.was_created
                else -> R.string.was_changed
            }
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(listOfNotNull(stringResource(what), group.authorOf(version.device), displayDateTime(LocalContext.current, version.time)).joinToString(" · "), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.primary)
                if (version.conflict) Text(stringResource(R.string.conflict), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                if (entry != null) EntryItem(group, entry)
                if (entry != null && entry != versions.last().entry) {
                    TextButton({ restore(entry, versions.last().operation) }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.restore)) }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
fun DeletedScreen(group: Group, back: () -> Unit, open: (String) -> Unit) = Screen(stringResource(R.string.deleted_entries), back) { padding ->
    val deleted = group.state.history.filterValues { it.last().entry == null }
        .mapNotNull { (id, versions) -> versions.lastOrNull { it.entry != null }?.entry?.let { id to it } }
    if (deleted.isEmpty()) Text(stringResource(R.string.no_deleted), Modifier.padding(padding).padding(24.dp))
    LazyColumn(contentPadding = padding) {
        items(deleted, key = { it.first }) { (id, entry) ->
            EntryItem(group, entry, Modifier.clickable { open(id) })
            HorizontalDivider()
        }
    }
}
