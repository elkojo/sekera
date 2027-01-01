package io.github.elkojo.sekera.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.elkojo.sekera.EntryForm
import io.github.elkojo.sekera.EntryForm.Problem
import io.github.elkojo.sekera.Group
import io.github.elkojo.sekera.R
import io.github.elkojo.sekera.Rates
import io.github.elkojo.sekera.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import sekera.core.Currency
import sekera.core.Entry
import sekera.core.Kind
import sekera.core.Member
import sekera.core.SplitMode
import sekera.core.formatAmount
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Keeps what was typed when the phone is rotated. */
private class FormHolder(private val start: EntryForm, private val group: Group, private val settings: Settings, private val rates: Rates) : ViewModel() {
    var form by mutableStateOf(start)
    var automaticRates by mutableStateOf(settings.automaticRates)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var request: Job? = null
    val changed get() = form != start

    fun chooseCurrency(currency: Currency) {
        form = form.copy(currency = currency).withTypedRate(EntryForm.lastRate(group, currency))
        updateRate()
    }

    fun chooseTime(time: Long) {
        val otherDay = form.copy(time = time).day != form.day
        form = form.copy(time = time)
        // A rate that somebody typed stays as it is.
        if (otherDay && form.rateSource != EntryForm.MANUAL) updateRate()
    }

    fun typeRate(text: String) {
        stop()
        form = form.withTypedRate(text)
    }

    fun typeCharged(text: String) {
        stop()
        form = form.withCharged(text)
    }

    fun turnAutomaticRates(on: Boolean) {
        automaticRates = on
        settings.automaticRates = on
        updateRate()
    }

    private fun stop() {
        request?.cancel()
        loading = false
        failed = false
    }

    private fun updateRate() {
        stop()
        if (!automaticRates || !form.isForeign) return
        loading = true
        request = viewModelScope.launch {
            try {
                val found = rates.get(form.currency, form.groupCurrency, LocalDate.parse(form.day))
                form = form.copy(rate = found.rate, charged = "", rateDate = found.date, rateSource = Rates.SOURCE)
            } catch (_: IOException) {
                // An automatic rate of another day must not pass for the right one.
                form = form.withTypedRate(form.rate)
                failed = true
            }
            loading = false
        }
    }
}

private val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)

@Composable
fun EntryScreen(
    group: Group, isNew: Boolean, isCopy: Boolean, settings: Settings, rates: Rates, start: () -> EntryForm, back: () -> Unit,
    save: (Entry, basedOn: String?) -> Unit, delete: (id: String, basedOn: String) -> Unit, history: (String) -> Unit, copy: (String) -> Unit,
) {
    val holder = viewModel { FormHolder(start(), group, settings, rates) }
    val form = holder.form
    fun set(change: EntryForm.() -> EntryForm) { holder.form = holder.form.change() }

    // Somebody inactive stays visible in entries that already include them.
    val involved = remember { form.sharing + form.paid.keys + setOfNotNull(form.payer, form.receiver) }
    val members = group.state.members.values.filter { it.active || it.id in involved }.sortedBy { it.name.lowercase() }
    var tried by remember { mutableStateOf(false) }
    val leaving = askBeforeLeaving(holder.changed, back)
    var similar by remember { mutableStateOf<Entry?>(null) }
    similar?.let {
        AlertDialog(
            onDismissRequest = { similar = null }, title = { Text(stringResource(R.string.duplicate)) },
            text = {
                val what = listOf(it.note, display(it.amount, form.currency), it.paidBy.joinToString { part -> group.nameOf(part.member) }, displayDate(it.time))
                Text(stringResource(R.string.duplicate_help, what.filter(String::isNotEmpty).joinToString(" · ")))
            },
            confirmButton = { TextButton({ similar = null; form.toEntry()?.let { entry -> save(entry, form.basedOn) } }) { Text(stringResource(R.string.save_anyway)) } },
            dismissButton = { TextButton({ similar = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Screen(
        stringResource(if (isNew) R.string.new_entry else R.string.edit_entry), { leaving(back) },
        actions = {
            TextButton({
                tried = true
                form.toEntry()?.let { entry ->
                    // Who makes a copy wants a second one.
                    similar = if (isNew && !isCopy) form.similarIn(group) else null
                    if (similar == null) save(entry, form.basedOn)
                }
            }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Choice(
                listOf(Kind.EXPENSE to R.string.expense, Kind.INCOME to R.string.income, Kind.REPAYMENT to R.string.repayment), form.kind,
            ) { set { copy(kind = it) } }
            form.problem?.takeIf { tried }?.let { Text(stringResource(textOf(it)), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
            var amountFocused by remember { mutableStateOf(false) }
            // The cursor has to follow a sign that was added with a button.
            var cursor by remember { mutableStateOf(TextRange(form.amount.length)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    TextFieldValue(form.amount, cursor), { new -> cursor = new.selection; if (new.text != form.amount) set { copy(amount = new.text.take(200)) } },
                    Modifier.weight(1f).onFocusChanged { amountFocused = it.isFocused }, label = { Text(stringResource(R.string.amount)) }, singleLine = true, keyboardOptions = decimal,
                    supportingText = if (form.isSum) ({ Text("= " + display(form.total!!, form.currency)) }) else null,
                )
                val recent = remember { listOf(form.groupCurrency.code) + group.state.entries.values.sortedByDescending { it.time }.map { it.currency }.distinct() }
                CurrencyButton(form.currency, recent, choose = holder::chooseCurrency)
            }
            // The number keyboards of most phones have no such keys.
            if (amountFocused) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((sign, name) in listOf("+" to R.string.plus, "−" to R.string.minus, "×" to R.string.times, "÷" to R.string.divided)) {
                    val description = stringResource(name)
                    TextButton(
                        {
                            val text = form.amount.trimEnd() + " $sign "
                            set { copy(amount = text) }
                            cursor = TextRange(text.length)
                        },
                        Modifier.semantics { contentDescription = description }, enabled = form.amount.trimEnd().lastOrNull()?.isDigit() == true,
                    ) { Text(sign, style = MaterialTheme.typography.titleLarge) }
                }
            }
            if (form.isForeign) {
                OutlinedTextField(
                    form.rate, holder::typeRate, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = decimal,
                    label = { Text(stringResource(R.string.rate, form.groupCurrency.code, form.currency.code)) },
                    supportingText = { form.converted?.takeIf { form.charged.isBlank() }?.let { Text("= " + display(it, form.groupCurrency)) } },
                )
                OutlinedTextField(
                    form.charged, holder::typeCharged, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = decimal,
                    label = { Text(stringResource(R.string.charged, form.groupCurrency.code)) }, supportingText = { Text(stringResource(R.string.charged_help)) },
                )
                AutomaticRates(holder)
            }
            OutlinedTextField(
                form.note, { set { copy(note = it.take(500)) } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.note)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            DateButton(form.time, holder::chooseTime)
            if (form.kind == Kind.REPAYMENT) {
                Heading(stringResource(R.string.from))
                People(members, form.payer) { set { copy(payer = it) } }
                Heading(stringResource(R.string.to))
                People(members, form.receiver) { set { copy(receiver = it) } }
            } else {
                Payers(form, members, ::set)
                Shares(form, members, ::set)
            }
            if (!isNew) {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.SpaceBetween) {
                    TextButton({ history(form.id) }) { Text(stringResource(R.string.history)) }
                    TextButton({ leaving { copy(form.id) } }) { Text(stringResource(R.string.copy)) }
                    TextButton({ form.basedOn?.let { delete(form.id, it) } }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun AutomaticRates(holder: FormHolder) {
    Row(
        Modifier.fillMaxWidth().toggleable(holder.automaticRates, role = Role.Switch, onValueChange = holder::turnAutomaticRates).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.automatic_rates))
            Text(
                when {
                    !holder.automaticRates -> stringResource(R.string.automatic_rates_help)
                    holder.loading -> stringResource(R.string.rate_loading)
                    holder.failed -> stringResource(R.string.rate_failed)
                    holder.form.rateSource == Rates.SOURCE -> stringResource(R.string.rate_from, holder.form.rateDate?.let(::displayDay).orEmpty())
                    else -> stringResource(R.string.rate_typed)
                },
                color = if (holder.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(holder.automaticRates, null)
    }
}

private fun textOf(problem: Problem) = when (problem) {
    Problem.AMOUNT -> R.string.problem_amount
    Problem.RATE -> R.string.problem_rate
    Problem.PAYER -> R.string.problem_payer
    Problem.PAID_TOTAL -> R.string.problem_paid_total
    Problem.RECEIVER -> R.string.problem_receiver
    Problem.NOBODY -> R.string.problem_nobody
    Problem.WEIGHTS -> R.string.problem_weights
    Problem.EXACT_TOTAL -> R.string.problem_exact_total
    Problem.EXTRAS -> R.string.problem_extras
}

@Composable
private fun Payers(form: EntryForm, members: List<Member>, set: (EntryForm.() -> EntryForm) -> Unit) {
    Heading(stringResource(if (form.kind == Kind.INCOME) R.string.received_by else R.string.paid_by))
    if (!form.severalPayers) {
        People(members, form.payer, stringResource(R.string.several_people), { set { copy(severalPayers = true, paid = listOfNotNull(payer?.let { it to (total?.let { sum -> formatAmount(sum, currency) } ?: "") }).toMap()) } }) {
            set { copy(payer = it) }
        }
        return
    }
    FilterChip(true, { set { copy(severalPayers = false) } }, { Text(stringResource(R.string.several_people)) })
    for (member in members) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(member.name, Modifier.weight(1f))
            AmountField(form.paid[member.id].orEmpty(), member.name) { set { copy(paid = paid + (member.id to it)) } }
        }
    }
    Sum(form.paidTotal, form)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shares(form: EntryForm, members: List<Member>, set: (EntryForm.() -> EntryForm) -> Unit) {
    Heading(stringResource(R.string.split))
    Choice(listOf(SplitMode.EQUAL to R.string.equally, SplitMode.WEIGHT to R.string.by_weight, SplitMode.EXACT to R.string.exactly), form.splitMode) {
        set { copy(splitMode = it) }
    }
    if (members.size > 2) Row {
        TextButton({ set { copy(sharing = members.filter { it.active }.map { it.id }.toSet()) } }) { Text(stringResource(R.string.all)) }
        TextButton({ set { copy(sharing = emptySet()) } }) { Text(stringResource(R.string.none)) }
    }
    if (form.splitMode == SplitMode.EQUAL && members.size > 1) {
        FilterChip(form.extras != null, { set { copy(extras = if (extras == null) emptyMap() else null) } }, { Text(stringResource(R.string.extras)) })
        if (form.extras != null) Text(stringResource(R.string.extras_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    val shares = remember(form) { form.toEntry()?.shares()?.associate { it.member to it.value }.orEmpty() }
    for (member in members) {
        val included = member.id in form.sharing
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).toggleable(included, role = Role.Checkbox) { on -> set { copy(sharing = if (on) sharing + member.id else sharing - member.id) } }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(included, null)
                Text(member.name, Modifier.padding(start = 12.dp).weight(1f))
            }
            val weight = stringResource(R.string.weight)
            if (included && form.splitMode == SplitMode.WEIGHT) {
                OutlinedTextField(
                    form.weights[member.id].orEmpty(), { set { copy(weights = weights + (member.id to it)) } },
                    Modifier.padding(start = 8.dp).width(80.dp).semantics { contentDescription = "$weight, ${member.name}" },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text(weight, maxLines = 1) },
                )
            }
            val extra = stringResource(R.string.extra)
            if (included && form.splitMode == SplitMode.EQUAL && form.extras != null) {
                OutlinedTextField(
                    form.extras?.get(member.id).orEmpty(), { set { copy(extras = extras.orEmpty() + (member.id to it)) } },
                    Modifier.padding(start = 8.dp).width(96.dp).semantics { contentDescription = "$extra, ${member.name}" },
                    singleLine = true, keyboardOptions = decimal, label = { Text(extra, maxLines = 1) },
                )
            }
            // What comes out is last in the line, after what was typed.
            if (form.splitMode != SplitMode.EXACT) shares[member.id]?.let {
                Text(display(it, form.currency), Modifier.padding(start = 8.dp).widthIn(min = 96.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
            }
            if (included && form.splitMode == SplitMode.EXACT) AmountField(form.exact[member.id].orEmpty(), member.name) { set { copy(exact = exact + (member.id to it)) } }
        }
    }
    if (form.splitMode != SplitMode.EXACT) return
    Sum(form.exactTotal, form)
    if (form.left <= 0) return
    Text(stringResource(R.string.give_rest, display(form.left, form.currency)), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (member in members) AssistChip({ set { withRestFor(member.id) } }, { Text(member.name) })
    }
}

@Composable
private fun AmountField(value: String, label: String, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.padding(start = 8.dp).width(120.dp), singleLine = true, keyboardOptions = decimal, label = { Text(label, maxLines = 1) },
)

@Composable
private fun Sum(sum: Long, form: EntryForm) {
    val total = form.total ?: 0
    Text(
        stringResource(R.string.sum_of, display(sum, form.currency), display(total, form.currency)), Modifier.padding(top = 8.dp),
        color = if (sum == total) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun People(members: List<Member>, chosen: String?, extra: String? = null, chooseExtra: () -> Unit = {}, choose: (String) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (member in members) FilterChip(member.id == chosen, { choose(member.id) }, { Text(member.name) })
        if (extra != null) FilterChip(false, chooseExtra, { Text(extra) })
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeButton(time: Long, choose: (Long) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }) { Text(displayTime(context, time)) }
    if (!open) return
    val local = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    val state = rememberTimePickerState(local.hour, local.minute, DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({
                open = false
                choose(local.withHour(state.hour).withMinute(state.minute).toInstant().toEpochMilli())
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
        // The version for typing fits on every screen, also with large text.
        text = { TimeInput(state) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(time: Long, choose: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.date))
        TextButton({ open = true }) { Text(displayDate(time)) }
        TimeButton(time, choose)
    }
    if (!open) return
    val local = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    // The picker works with midnight in UTC, whatever the phone's time zone is.
    val state = rememberDatePickerState(local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({
                open = false
                state.selectedDateMillis?.let { day ->
                    val clock: LocalTime = local.toLocalTime()
                    choose(Instant.ofEpochMilli(day).atZone(ZoneOffset.UTC).toLocalDate().atTime(clock).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state) }
}
