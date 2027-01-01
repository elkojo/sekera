package io.github.elkojo.sekera.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.NewGroup
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.randomId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import sekera.core.Change
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.IGNORED_LEFTOVER
import sekera.core.Kind
import sekera.core.Member
import sekera.core.Payment
import sekera.core.effectOn
import sekera.core.formatAmount
import sekera.core.statement
import sekera.core.suggestPayments
import sekera.core.totalSpent
import java.text.Normalizer
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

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
    groups: Collection<Group>, open: (String) -> Unit, create: () -> Unit, join: () -> Unit, settings: () -> Unit,
    archived: Set<String>, backupFailed: Boolean, backup: () -> Unit, check: (suspend () -> Int)?, messages: SnackbarHostState = remember { SnackbarHostState() },
) = Screen(
    stringResource(R.string.app_name), back = null,
    actions = {
        FilledTonalButton(join, contentPadding = PaddingValues(16.dp, 4.dp)) { Text(stringResource(R.string.join_group), style = MaterialTheme.typography.titleMedium) }
        IconButton(settings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
    },
    floating = { AddButton(stringResource(R.string.new_group), create) },
    snackbar = { SnackbarHost(messages) },
    tagline = stringResource(R.string.tagline),
) { padding ->
    var showOld by rememberSaveable { mutableStateOf(false) }
    if (groups.isEmpty()) Text(stringResource(R.string.no_groups), Modifier.padding(padding).padding(24.dp))
    PullToCheck(check, messages, Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (groups.any { it.shared && !it.lostAccess && !it.muted && it.id !in archived }) item { NotificationWarning(Modifier.padding(16.dp, 8.dp)) }
            if (backupFailed) item(key = "backup") {
                Column(Modifier.padding(16.dp, 8.dp)) {
                    Text(stringResource(R.string.auto_backup_failed), color = MaterialTheme.colorScheme.error)
                    TextButton(backup) { Text(stringResource(R.string.backup)) }
                }
            }
            val (old, current) = groups.sortedByDescending { it.lastChange }.partition { it.id in archived }
            items(current, key = { it.id }) { GroupItem(it, open) }
            if (old.isEmpty()) return@LazyColumn
            item(key = "archived") {
                TextButton({ showOld = !showOld }, Modifier.padding(8.dp)) {
                    Text(stringResource(R.string.archived, old.size))
                    Icon(if (showOld) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
            }
            if (showOld) items(old, key = { it.id }) { GroupItem(it, open) }
        }
    }
}

@Composable
private fun GroupItem(group: Group, open: (String) -> Unit) {
    ListItem(
        headlineContent = { Text(group.name) },
        supportingContent = {
            if (group.mustSayWho) Text(stringResource(R.string.who_are_you), color = MaterialTheme.colorScheme.error) else Text(myBalance(group))
        },
        modifier = Modifier.clickable { open(group.id) },
    )
    HorizontalDivider()
}

@Composable
fun GroupScreen(
    group: Group, back: () -> Unit, edit: () -> Unit, deleted: () -> Unit,
    share: () -> Unit, remove: () -> Unit, setMe: (List<Change>, String) -> Unit,
    openEntry: (String) -> Unit, newEntry: () -> Unit, markPaid: (Payment) -> Unit, markAllPaid: () -> Unit, check: (suspend () -> Int)?,
    explain: (String) -> Unit, archived: Boolean, archive: (Boolean) -> Unit, samePeople: () -> Unit, export: () -> Unit, news: Flow<String>, messages: SnackbarHostState,
) {
    LaunchedEffect(news) { news.collectLatest { messages.showSnackbar(it, duration = SnackbarDuration.Long) } }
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
                DropdownMenuItem({ Text(stringResource(if (archived) R.string.unarchive else R.string.archive)) }, { menu = false; archive(!archived) })
                if (group.currency != null) {
                    DropdownMenuItem({ Text(stringResource(R.string.same_people)) }, { menu = false; samePeople() })
                    DropdownMenuItem({ Text(stringResource(R.string.export_csv)) }, { menu = false; export() }, enabled = group.state.entries.isNotEmpty())
                }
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
                        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(16.dp)) {
                            Text(stringResource(R.string.who_are_you), style = MaterialTheme.typography.titleMedium)
                            WhoAreYou(group, setMe)
                        }
                    }
                    if (group.state.needsUpdate) Warning(stringResource(R.string.needs_update))
                    if (group.state.incomplete.isNotEmpty()) Warning(stringResource(R.string.incomplete, group.state.incomplete.size))
                    if (tab == 0) Entries(group, openEntry) else Balances(group, markPaid, markAllPaid, explain)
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
fun WhoAreYouDialog(group: Group, close: () -> Unit, closeText: Int = R.string.cancel, choose: (List<Change>, String) -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(stringResource(R.string.who_are_you)) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { WhoAreYou(group, choose) } },
    confirmButton = { TextButton(close) { Text(stringResource(closeText)) } },
)

@Composable
private fun Warning(text: String) = Text(text, Modifier.padding(16.dp, 8.dp), color = MaterialTheme.colorScheme.error)

@Composable
private fun balanceColor(balance: Long) = when {
    balance > IGNORED_LEFTOVER -> MaterialTheme.colorScheme.primary
    balance < -IGNORED_LEFTOVER -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** The two numbers that people open a group for. */
@Composable
private fun Summary(group: Group, entries: Int) {
    val currency = group.currency ?: return
    if (entries == 0) return
    Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
        if (group.me != null) Text(myBalance(group), style = MaterialTheme.typography.titleLarge, color = balanceColor(group.balances[group.me] ?: 0))
        Text(
            stringResource(R.string.total_spent, display(group.state.totalSpent(), currency)) + " · " + pluralStringResource(R.plurals.entry_count, entries, entries),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
    }
    HorizontalDivider()
}

/** With fewer entries a search field would only be in the way. */
private const val SEARCH_FROM = 10

/** Every word has to appear in the purpose, a name, the amount or the currency. */
private fun matches(group: Group, entry: Entry, search: String): Boolean {
    if (search.isBlank()) return true
    val amount = formatAmount(entry.amount, Currency.of(entry.currency)!!)
    val text = (listOf(entry.note, amount, amount.replace('.', ','), entry.currency) + (entry.paidBy + entry.splitBetween).map { group.nameOf(it.member) }).joinToString("\n")
    return search.trim().split(Regex("\\s+")).all { plain(text).contains(plain(it)) }
}

/** So that "obed" finds "Oběd". */
private fun plain(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

@Composable
private fun Entries(group: Group, open: (String) -> Unit) {
    val entries = remember(group) { (group.state.entries + group.state.incomplete).values.sortedWith(compareByDescending<Entry> { it.time }.thenBy { it.id }) }
    if (entries.isEmpty() && group.currency != null) Text(stringResource(R.string.no_entries), Modifier.padding(24.dp))
    var search by rememberSaveable { mutableStateOf("") }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var currency by rememberSaveable { mutableStateOf<String?>(null) }
    val found = remember(entries, search, person, currency) {
        entries.filter { entry ->
            matches(group, entry, search) && (currency == null || entry.currency == currency) &&
                (person == null || (entry.paidBy + entry.splitBetween).any { it.member == person })
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "header") { Summary(group, entries.size) }
        if (entries.size >= SEARCH_FROM || search.isNotEmpty() || person != null || currency != null) item(key = "search") {
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth().padding(16.dp, 8.dp), singleLine = true, label = { Text(stringResource(R.string.search)) },
                trailingIcon = if (search.isEmpty()) null else ({ IconButton({ search = "" }) { Icon(Icons.Default.Clear, stringResource(R.string.clear)) } }),
            )
            val currencies = remember(entries) { entries.map { it.currency }.distinct().sorted() }
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (group.me != null) FilterChip(person == group.me, { person = if (person == group.me) null else group.me }, { Text(stringResource(R.string.only_mine)) })
                val people = group.state.members.values.filter { it.id != group.me }.sortedBy { it.name.lowercase() }.map { it.id to it.name }
                FilterMenu(R.string.person, R.string.all, people, person.takeIf { it != group.me }) { person = it }
                if (currencies.size > 1 || currency != null) FilterMenu(R.string.currency, R.string.any_currency, currencies.map { it to it }, currency) { currency = it }
            }
            if (found.isEmpty()) Text(stringResource(R.string.nothing_found), Modifier.padding(24.dp))
        }
        byMonth(group, found) { entry -> EntryItem(group, entry, Modifier.clickable { open(entry.id) }) }
    }
}

/** Shows [label] until something is chosen. */
@Composable
private fun FilterMenu(label: Int, any: Int, options: List<Pair<String, String>>, chosen: String?, choose: (String?) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    FilterChip(
        chosen != null, { open = true }, { Text(options.find { it.first == chosen }?.second ?: stringResource(label)) },
        trailingIcon = { Icon(Icons.Default.KeyboardArrowDown, null) },
    )
    DropdownMenu(open, { open = false }) {
        DropdownMenuItem({ Text(stringResource(any)) }, { open = false; choose(null) })
        for ((value, text) in options) DropdownMenuItem({ Text(text) }, { open = false; choose(value) })
    }
}

/** [entries] are the newest first. Every month starts with its name and what was spent in it. */
private fun LazyListScope.byMonth(group: Group, entries: List<Entry>, show: @Composable (Entry) -> Unit) {
    for ((month, own) in entries.groupBy { YearMonth.from(Instant.ofEpochMilli(it.time).atZone(ZoneId.systemDefault())) }) {
        item(key = "$month") {
            val spent = own.filter { it.id in group.state.entries }.totalSpent()
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp, 8.dp).semantics { heading() },
                Arrangement.spacedBy(12.dp, Alignment.Start), Alignment.CenterVertically,
            ) {
                Text(displayMonth(month), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                group.currency?.let { Text(display(spent, it), style = MaterialTheme.typography.titleSmall) }
            }
        }
        items(own, key = { it.id }) { entry ->
            show(entry)
            HorizontalDivider()
        }
    }
}

/** Why somebody has this balance: the sums, and all entries with a part for them. */
@Composable
fun StatementScreen(group: Group, member: String, back: () -> Unit, open: (String) -> Unit) = Screen(group.nameOf(member), back) { padding ->
    val currency = group.currency ?: return@Screen
    val statement = remember(group, member) { group.state.statement(member) }
    val entries = remember(group, member) {
        group.state.entries.values.filter { it.effectOn(member) != null }.sortedWith(compareByDescending<Entry> { it.time }.thenBy { it.id })
    }
    LazyColumn(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(), contentPadding = PaddingValues(bottom = 48.dp)) {
        item(key = "sums") {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                Sum(R.string.paid_for_group, statement.paid, currency)
                Sum(R.string.own_share, -statement.share, currency)
                if (statement.repaid != 0L) Sum(R.string.repayments, statement.repaid, currency)
                HorizontalDivider()
                Sum(R.string.balance, statement.balance, currency, MaterialTheme.typography.titleMedium, balanceColor(statement.balance))
                Text(
                    stringResource(
                        when {
                            statement.balance > IGNORED_LEFTOVER -> R.string.balance_positive
                            statement.balance < -IGNORED_LEFTOVER -> R.string.balance_negative
                            else -> R.string.settled
                        },
                    ),
                    Modifier.padding(top = 8.dp),
                )
                Text(stringResource(R.string.few_payments), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        byMonth(group, entries) { entry -> EntryItem(group, entry, Modifier.clickable { open(entry.id) }, member) }
    }
}

@Composable
private fun Sum(text: Int, amount: Long, currency: Currency, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Color.Unspecified) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(text), Modifier.weight(1f), style = style)
        Text((if (amount > 0) "+" else "") + display(amount, currency), style = style, color = color)
    }

@Composable
fun EntryItem(group: Group, entry: Entry, modifier: Modifier = Modifier, person: String? = group.me) {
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
    val first = entry.paidBy.first().member
    ListItem(
        leadingContent = { Avatar(first, group.nameOf(first)) },
        headlineContent = { Text(entry.note.ifEmpty { kind }) },
        supportingContent = { Text(listOfNotNull(people, kind.takeIf { entry.kind == Kind.INCOME }, displayDateTime(LocalContext.current, entry.time)).joinToString(" · ")) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(display(entry.amount, currency), style = MaterialTheme.typography.titleMedium)
                if (groupCurrency != null) Text(display(entry.conversion!!.amount, groupCurrency), style = MaterialTheme.typography.bodySmall)
                val own = group.currency
                val effect = person?.let(entry::effectOn)
                if (own != null && effect != null) {
                    val signed = (if (effect > 0) "+" else "") + display(effect, own)
                    Text(
                        if (person == group.me) stringResource(R.string.for_you, signed) else "${group.nameOf(person)}: $signed", style = MaterialTheme.typography.bodySmall,
                        color = if (effect > 0) MaterialTheme.colorScheme.primary else if (effect < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun Balances(group: Group, markPaid: (Payment) -> Unit, markAllPaid: () -> Unit, explain: (String) -> Unit) {
    val context = LocalContext.current
    val currency = group.currency ?: return
    val payments = remember(group) { suggestPayments(group.balances) }
    LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 96.dp)) {
        items(group.balances.entries.sortedBy { group.nameOf(it.key).lowercase() }, key = { it.key }) { (member, balance) ->
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.why_balance)) { explain(member) }.padding(vertical = 6.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Avatar(member, group.nameOf(member))
                Text(group.nameOf(member), Modifier.weight(1f))
                Text((if (balance > 0) "+" else "") + display(balance, currency), color = balanceColor(balance))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Heading(stringResource(R.string.payments)) }
        if (payments.isEmpty()) item { Text(stringResource(R.string.settled)) }
        items(payments) { payment ->
            val pays = stringResource(R.string.pays, group.nameOf(payment.from), group.nameOf(payment.to))
            val amount = display(payment.amount, currency)
            val reminder = stringResource(R.string.reminder, group.name, "$pays, $amount")
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(pays)
                Text(amount, style = MaterialTheme.typography.titleMedium)
                FlowRow(Modifier.fillMaxWidth(), Arrangement.End) {
                    TextButton({ sendText(context, reminder) }) { Text(stringResource(R.string.remind)) }
                    TextButton({ markPaid(payment) }) { Text(stringResource(R.string.mark_paid)) }
                }
            }
        }
        if (payments.size > 1) item {
            val lines = payments.map { stringResource(R.string.pays, group.nameOf(it.from), group.nameOf(it.to)) + ", " + display(it.amount, currency) }
            val all = stringResource(R.string.reminder, group.name, "\n" + lines.joinToString("\n"))
            OutlinedButton({ sendText(context, all) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.remind_all)) }
            var asking by remember { mutableStateOf(false) }
            OutlinedButton({ asking = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mark_all_paid)) }
            if (asking) AlertDialog(
                onDismissRequest = { asking = false }, title = { Text(stringResource(R.string.mark_all_paid)) },
                text = { Text(stringResource(R.string.mark_all_question) + "\n\n" + lines.joinToString("\n"), Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { TextButton({ asking = false; markAllPaid() }) { Text(stringResource(R.string.mark_paid)) } },
                dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

private const val MAX_NAME = 100

private data class MemberDraft(val id: String, val name: String = "", val weight: String = "1", val active: Boolean = true)

/** Keeps what was typed when the phone is rotated. */
private class GroupDraft(group: Group?, val start: NewGroup?) : ViewModel() {
    var name by mutableStateOf(group?.state?.name.orEmpty())
    var currency by mutableStateOf(group?.currency ?: start?.currency ?: Currency.of("EUR")!!)
    var members by mutableStateOf(
        (group?.state?.members?.values ?: start?.members)?.sortedBy { it.name.lowercase() }?.map { MemberDraft(it.id, it.name, "${it.weight}", it.active) }
            ?: List(2) { MemberDraft(randomId()) },
    )
    var me by mutableStateOf(if (group != null) group.me else if (start != null) start.me else members.first().id)

    private fun content() = listOf(name, currency, members, me)
    private val original = content()
    val changed get() = content() != original
}

@Composable
fun GroupEditScreen(group: Group?, back: () -> Unit, save: (List<Change>, me: String?) -> Unit, remove: (() -> Unit)? = null, start: NewGroup? = null) {
    val draft = viewModel { GroupDraft(group, start) }
    val leaving = askBeforeLeaving(draft.changed, back)
    val imported = draft.start?.entries.orEmpty()
    var asking by remember { mutableStateOf(false) }
    val known = group?.state?.members.orEmpty()
    // Empty lines are ignored for new members, but an existing member needs a name.
    val used = draft.members.filter { m -> m.name.isNotBlank() || m.id in known || imported.isNotEmpty() && draft.start!!.members.any { it.id == m.id } }
    val members = used.mapNotNull { m ->
        m.weight.trim().toLongOrNull()?.takeIf { it in 1..1000 && m.name.isNotBlank() }?.let { Member(m.id, m.name.trim(), it, m.active) }
    }
    val valid = draft.name.isNotBlank() && members.isNotEmpty() && members.size == used.size
    val currencyFixed = group?.state?.history?.isNotEmpty() == true || imported.isNotEmpty()

    fun update(id: String, change: MemberDraft.() -> MemberDraft) {
        draft.members = draft.members.map { if (it.id == id) it.change() else it }
    }

    Screen(
        stringResource(if (group == null) R.string.new_group else R.string.edit_group), { leaving(back) },
        actions = {
            TextButton(
                {
                    val changes = buildList {
                        if (group == null || draft.name.trim() != group.state.name || draft.currency != group.currency) {
                            add(Change.SetGroup(draft.name.trim(), draft.currency.code))
                        }
                        members.filter { known[it.id] != it }.forEach { add(Change.SetMember(it)) }
                        imported.forEach { add(Change.SetEntry(it)) }
                    }
                    save(changes, draft.me?.takeIf { me -> members.any { it.id == me } })
                },
                enabled = valid,
            ) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (imported.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.import_found, imported.size, imported.size))
                val bad = draft.start!!.unreadable
                if (bad.isNotEmpty()) Text(stringResource(R.string.import_unreadable, bad.take(20).joinToString()), color = MaterialTheme.colorScheme.error)
            }
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(draft.name, { draft.name = it.take(MAX_NAME) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.group_name)) }, singleLine = true, keyboardOptions = words)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.group_currency))
                CurrencyButton(draft.currency, emptyList(), enabled = !currencyFixed) { draft.currency = it }
            }
            if (currencyFixed && imported.isEmpty()) Text(stringResource(R.string.currency_fixed), style = MaterialTheme.typography.bodySmall)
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
