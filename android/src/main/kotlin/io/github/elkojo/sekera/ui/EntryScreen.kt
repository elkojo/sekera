package io.github.elkojo.sekera.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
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
import sekera.core.parseAmount
import java.io.IOException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Keeps what was typed when the phone is rotated. */
private class FormHolder(start: EntryForm, private val group: Group, private val settings: Settings, private val rates: Rates) : ViewModel() {
    var form by mutableStateOf(start)
    var automaticRates by mutableStateOf(settings.automaticRates)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var request: Job? = null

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
                val found = rates.get(form.currency, form.groupCurrency, form.day)
                form = form.copy(rate = found.rate, rateDate = found.date, rateSource = Rates.SOURCE)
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
    group: Group, isNew: Boolean, settings: Settings, rates: Rates, start: () -> EntryForm, back: () -> Unit,
    save: (Entry, basedOn: String?) -> Unit, delete: (id: String, basedOn: String) -> Unit, history: (String) -> Unit,
) {
    val holder = viewModel { FormHolder(start(), group, settings, rates) }
    val form = holder.form
    fun set(change: EntryForm.() -> EntryForm) { holder.form = holder.form.change() }

    // Somebody inactive stays visible in entries that already include them.
    val involved = remember { form.sharing + form.paid.keys + setOfNotNull(form.payer, form.receiver) }
    val members = group.state.members.values.filter { it.active || it.id in involved }.sortedBy { it.name.lowercase() }
    var tried by remember { mutableStateOf(false) }

    Screen(
        stringResource(if (isNew) R.string.new_entry else R.string.edit_entry), back,
        actions = {
            TextButton({ tried = true; form.toEntry()?.let { save(it, form.basedOn) } }) { Text(stringResource(R.string.save)) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Choice(
                listOf(Kind.EXPENSE to R.string.expense, Kind.INCOME to R.string.income, Kind.REPAYMENT to R.string.repayment), form.kind,
            ) { set { copy(kind = it) } }
            form.problem?.takeIf { tried }?.let { Text(stringResource(textOf(it)), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(form.amount, { set { copy(amount = it) } }, Modifier.weight(1f), label = { Text(stringResource(R.string.amount)) }, singleLine = true, keyboardOptions = decimal)
                val recent = remember { listOf(form.groupCurrency.code) + group.state.entries.values.sortedByDescending { it.time }.map { it.currency }.distinct() }
                CurrencyButton(form.currency, recent, choose = holder::chooseCurrency)
            }
            if (form.isForeign) {
                OutlinedTextField(
                    form.rate, holder::typeRate, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = decimal,
                    label = { Text(stringResource(R.string.rate, form.groupCurrency.code, form.currency.code)) },
                    supportingText = { form.converted?.let { Text("= " + display(it, form.groupCurrency)) } },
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
}

@Composable
private fun Payers(form: EntryForm, members: List<Member>, set: (EntryForm.() -> EntryForm) -> Unit) {
    Heading(stringResource(if (form.kind == Kind.INCOME) R.string.received_by else R.string.paid_by))
    if (!form.severalPayers) {
        People(members, form.payer, stringResource(R.string.several_people), { set { copy(severalPayers = true, paid = listOfNotNull(payer?.let { it to amount }).toMap()) } }) {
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

@Composable
private fun Shares(form: EntryForm, members: List<Member>, set: (EntryForm.() -> EntryForm) -> Unit) {
    Heading(stringResource(R.string.split))
    Choice(listOf(SplitMode.EQUAL to R.string.equally, SplitMode.WEIGHT to R.string.by_weight, SplitMode.EXACT to R.string.exactly), form.splitMode) {
        set { copy(splitMode = it) }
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
                if (form.splitMode != SplitMode.EXACT) shares[member.id]?.let { Text(display(it, form.currency), style = MaterialTheme.typography.bodyMedium) }
            }
            if (included && form.splitMode == SplitMode.WEIGHT) AmountField(form.weights[member.id].orEmpty(), member.name) { set { copy(weights = weights + (member.id to it)) } }
            if (included && form.splitMode == SplitMode.EXACT) AmountField(form.exact[member.id].orEmpty(), member.name) { set { copy(exact = exact + (member.id to it)) } }
        }
    }
    if (form.splitMode == SplitMode.EXACT) Sum(form.exactTotal, form)
}

@Composable
private fun AmountField(value: String, label: String, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.padding(start = 8.dp).width(120.dp), singleLine = true, keyboardOptions = decimal, label = { Text(label, maxLines = 1) },
)

@Composable
private fun Sum(sum: Long, form: EntryForm) {
    val total = parseAmount(form.amount, form.currency) ?: 0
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
private fun <T> Choice(options: List<Pair<T, Int>>, chosen: T, choose: (T) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { index, (value, text) ->
        SegmentedButton(value == chosen, { choose(value) }, SegmentedButtonDefaults.itemShape(index, options.size), icon = {}) { Text(stringResource(text), maxLines = 1) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateButton(time: Long, choose: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.date))
        TextButton({ open = true }) { Text(displayDate(time)) }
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
