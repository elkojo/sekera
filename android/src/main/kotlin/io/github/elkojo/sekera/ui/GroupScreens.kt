package io.github.elkojo.sekera.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.randomId
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.IGNORED_LEFTOVER
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Payment
import sekera.core.suggestPayments

@Composable
private fun myBalance(group: Group): String {
    val balance = group.balances[group.me] ?: return ""
    val currency = group.currency ?: return ""
    return when {
        balance > IGNORED_LEFTOVER -> stringResource(R.string.you_get, display(balance, currency))
        balance < -IGNORED_LEFTOVER -> stringResource(R.string.you_owe, display(-balance, currency))
        else -> stringResource(R.string.settled)
    }
}

@Composable
fun GroupListScreen(
    groups: Collection<Group>, open: (String) -> Unit, create: () -> Unit, join: () -> Unit, settings: () -> Unit, backup: () -> Unit,
    check: (suspend () -> Int)?, messages: SnackbarHostState = remember { SnackbarHostState() },
) = Screen(
    stringResource(R.string.app_name), back = null,
    actions = {
        var menu by remember { mutableStateOf(false) }
        TextButton(join) { Text(stringResource(R.string.join_group)) }
        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.settings)) }, { menu = false; settings() })
            DropdownMenuItem({ Text(stringResource(R.string.backup)) }, { menu = false; backup() })
        }
    },
    floating = { AddButton(stringResource(R.string.new_group), create) },
    snackbar = { SnackbarHost(messages) },
    tagline = stringResource(R.string.tagline),
) { padding ->
    if (groups.isEmpty()) Text(stringResource(R.string.no_groups), Modifier.padding(padding).padding(24.dp))
    PullToCheck(check, messages, Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            items(groups.sortedByDescending { it.lastChange }, key = { it.id }) { group ->
                ListItem(
                    headlineContent = { Text(group.name) },
                    supportingContent = { Text(myBalance(group)) },
                    modifier = Modifier.clickable { open(group.id) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun GroupScreen(
    group: Group, back: () -> Unit, edit: () -> Unit, deleted: () -> Unit,
    share: () -> Unit, remove: () -> Unit, setMe: (List<Change>, String) -> Unit,
    openEntry: (String) -> Unit, newEntry: () -> Unit, markPaid: (Payment) -> Unit, check: (suspend () -> Int)?,
) {
    val messages = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    if (asking) RemoveDialog(group.shared, { asking = false }, remove)
    Screen(
        group.name, back,
        actions = {
            IconButton(share) { Icon(Icons.Default.Share, stringResource(R.string.share_group)) }
            if (group.currency != null) IconButton(edit) { Icon(Icons.Default.Edit, stringResource(R.string.edit_group)) }
            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.deleted_entries)) }, { menu = false; deleted() })
                // Otherwise this is on the edit screen, which needs the group's data.
                if (group.currency == null) DropdownMenuItem({ Text(stringResource(R.string.remove_group)) }, { menu = false; asking = true })
            }
        },
        floating = {
            if (group.currency != null && group.activeMembers.size > 1) {
                AddButton(stringResource(R.string.add_entry), newEntry)
            }
        },
        snackbar = { SnackbarHost(messages) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.entries)) })
                Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.balances)) })
            }
            PullToCheck(check, messages, Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    if (group.lostAccess) Warning(stringResource(R.string.lost_access))
                    if (group.currency == null) Text(stringResource(R.string.waiting_for_data), Modifier.padding(24.dp))
                    if (group.mustSayWho) {
                        Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.who_are_you), style = MaterialTheme.typography.titleMedium)
                            WhoAreYou(group, setMe)
                        }
                    }
                    if (group.state.needsUpdate) Warning(stringResource(R.string.needs_update))
                    if (group.state.incomplete.isNotEmpty()) Warning(stringResource(R.string.incomplete, group.state.incomplete.size))
                    if (tab == 0) Entries(group, openEntry) else Balances(group, markPaid)
                }
            }
        }
    }
}

/** [choose] gets the member, and the change that adds it if it is new. */
@Composable
private fun WhoAreYou(group: Group, choose: (List<Change>, String) -> Unit) = Column(Modifier.fillMaxWidth()) {
    var typing by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.who_are_you_help), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (member in group.activeMembers) OutlinedButton({ choose(emptyList(), member.id) }) { Text(member.name) }
        TextButton({ typing = !typing }) { Text(stringResource(R.string.not_in_list)) }
    }
    if (!typing) return@Column
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            name, { name = it.take(MAX_NAME) }, Modifier.weight(1f), label = { Text(stringResource(R.string.member_name)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        TextButton(
            {
                // Somebody who overlooked their name in the list must not appear twice.
                val known = group.activeMembers.find { it.name.equals(name.trim(), ignoreCase = true) }
                val member = known ?: Member(randomId(), name.trim())
                choose(if (known == null) listOf(Change.SetMember(member)) else emptyList(), member.id)
            },
            enabled = name.isNotBlank(),
        ) { Text(stringResource(R.string.ok)) }
    }
}

@Composable
fun WhoAreYouDialog(group: Group, close: () -> Unit, choose: (List<Change>, String) -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(stringResource(R.string.who_are_you)) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { WhoAreYou(group, choose) } },
    confirmButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
)

@Composable
private fun Warning(text: String) = Text(text, Modifier.padding(16.dp, 8.dp), color = MaterialTheme.colorScheme.error)

@Composable
private fun Entries(group: Group, open: (String) -> Unit) {
    val entries = remember(group) { (group.state.entries + group.state.incomplete).values.sortedWith(compareByDescending<Entry> { it.time }.thenBy { it.id }) }
    if (entries.isEmpty() && group.currency != null) Text(stringResource(R.string.no_entries), Modifier.padding(24.dp))
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        items(entries, key = { it.id }) { entry ->
            EntryItem(group, entry, Modifier.clickable { open(entry.id) })
            HorizontalDivider()
        }
    }
}

@Composable
fun EntryItem(group: Group, entry: Entry, modifier: Modifier = Modifier) {
    val currency = Currency.of(entry.currency)!!
    val groupCurrency = entry.conversion?.let { Currency.of(it.to) }
    val payers = entry.paidBy.joinToString { group.nameOf(it.member) }
    val kind = stringResource(
        when (entry.kind) {
            Kind.EXPENSE -> R.string.expense
            Kind.INCOME -> R.string.income
            Kind.REPAYMENT -> R.string.repayment
        },
    )
    val people = if (entry.kind == Kind.REPAYMENT) "$payers → ${group.nameOf(entry.splitBetween.single().member)}" else payers
    ListItem(
        headlineContent = { Text(entry.note.ifEmpty { kind }) },
        supportingContent = { Text(listOfNotNull(people, kind.takeIf { entry.kind == Kind.INCOME }, displayDate(entry.time)).joinToString(" · ")) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(display(entry.amount, currency), style = MaterialTheme.typography.titleMedium)
                if (groupCurrency != null) Text(display(entry.conversion!!.amount, groupCurrency), style = MaterialTheme.typography.bodySmall)
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun Balances(group: Group, markPaid: (Payment) -> Unit) {
    val currency = group.currency ?: return
    val payments = remember(group) { suggestPayments(group.balances) }
    LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 96.dp)) {
        items(group.balances.entries.sortedBy { group.nameOf(it.key).lowercase() }, key = { it.key }) { (member, balance) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.SpaceBetween) {
                Text(group.nameOf(member))
                val color = when {
                    balance > IGNORED_LEFTOVER -> MaterialTheme.colorScheme.primary
                    balance < -IGNORED_LEFTOVER -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text((if (balance > 0) "+" else "") + display(balance, currency), color = color)
            }
        }
        item { Heading(stringResource(R.string.payments)) }
        if (payments.isEmpty()) item { Text(stringResource(R.string.settled)) }
        items(payments) { payment ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.pays, group.nameOf(payment.from), group.nameOf(payment.to)))
                    Text(display(payment.amount, currency), style = MaterialTheme.typography.titleMedium)
                }
                TextButton({ markPaid(payment) }) { Text(stringResource(R.string.mark_paid)) }
            }
        }
    }
}

private const val MAX_NAME = 100

private data class MemberDraft(val id: String, val name: String = "", val weight: String = "1", val active: Boolean = true)

/** Keeps what was typed when the phone is rotated. */
private class GroupDraft(group: Group?) : ViewModel() {
    var name by mutableStateOf(group?.state?.name.orEmpty())
    var currency by mutableStateOf(group?.currency ?: Currency.of("EUR")!!)
    var members by mutableStateOf(
        group?.state?.members?.values?.sortedBy { it.name.lowercase() }?.map { MemberDraft(it.id, it.name, "${it.weight}", it.active) }
            ?: List(2) { MemberDraft(randomId()) },
    )
    var me by mutableStateOf(if (group == null) members.first().id else group.me)
}

@Composable
fun GroupEditScreen(group: Group?, back: () -> Unit, save: (List<Change>, me: String?) -> Unit, remove: (() -> Unit)? = null) {
    val draft = viewModel { GroupDraft(group) }
    var asking by remember { mutableStateOf(false) }
    val known = group?.state?.members.orEmpty()
    // Empty lines are ignored for new members, but an existing member needs a name.
    val used = draft.members.filter { it.name.isNotBlank() || it.id in known }
    val members = used.mapNotNull { m ->
        m.weight.trim().toLongOrNull()?.takeIf { it in 1..1000 && m.name.isNotBlank() }?.let { Member(m.id, m.name.trim(), it, m.active) }
    }
    val valid = draft.name.isNotBlank() && members.isNotEmpty() && members.size == used.size
    val currencyFixed = group?.state?.history?.isNotEmpty() == true

    fun update(id: String, change: MemberDraft.() -> MemberDraft) {
        draft.members = draft.members.map { if (it.id == id) it.change() else it }
    }

    Screen(
        stringResource(if (group == null) R.string.new_group else R.string.edit_group), back,
        actions = {
            TextButton(
                {
                    val changes = buildList {
                        if (group == null || draft.name.trim() != group.state.name || draft.currency != group.currency) {
                            add(Change.SetGroup(draft.name.trim(), draft.currency.code))
                        }
                        members.filter { known[it.id] != it }.forEach { add(Change.SetMember(it)) }
                    }
                    save(changes, draft.me?.takeIf { me -> members.any { it.id == me } })
                },
                enabled = valid,
            ) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(draft.name, { draft.name = it.take(MAX_NAME) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.group_name)) }, singleLine = true, keyboardOptions = words)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.group_currency))
                CurrencyButton(draft.currency, emptyList(), enabled = !currencyFixed) { draft.currency = it }
            }
            if (currencyFixed) Text(stringResource(R.string.currency_fixed), style = MaterialTheme.typography.bodySmall)
            Heading(stringResource(R.string.members))
            Text(stringResource(R.string.weight_help), style = MaterialTheme.typography.bodySmall)
            for (member in draft.members) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val description = stringResource(R.string.this_is_me, member.name)
                    RadioButton(draft.me == member.id, { draft.me = member.id }, Modifier.semantics { contentDescription = description })
                    OutlinedTextField(member.name, { update(member.id) { copy(name = it.take(MAX_NAME)) } }, Modifier.weight(1f), label = { Text(stringResource(R.string.member_name)) }, singleLine = true, keyboardOptions = words)
                    OutlinedTextField(
                        member.weight, { update(member.id) { copy(weight = it) } }, Modifier.padding(start = 8.dp).width(80.dp),
                        label = { Text(stringResource(R.string.weight)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                if (member.id in known) {
                    Row(Modifier.padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(member.active, { update(member.id) { copy(active = it) } })
                        Text(stringResource(R.string.active))
                    }
                }
            }
            TextButton({ draft.members += MemberDraft(randomId()) }) { Text(stringResource(R.string.add_member)) }
            if (remove != null) TextButton({ asking = true }) { Text(stringResource(R.string.remove_group), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (asking && remove != null) RemoveDialog(group?.shared == true, { asking = false }, remove)
}

@Composable
private fun RemoveDialog(shared: Boolean, close: () -> Unit, remove: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    text = { Text(stringResource(if (shared) R.string.remove_shared_question else R.string.remove_group_question)) },
    confirmButton = { TextButton({ close(); remove() }) { Text(stringResource(R.string.remove_group)) } },
    dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
)
