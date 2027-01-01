package io.github.elkojo.sekera.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.elkojo.sekera.R
import kotlinx.coroutines.launch
import sekera.core.Currency
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "1 234,50 CZK", written the way the phone's language does it. */
fun display(amount: Long, currency: Currency): String {
    val format = NumberFormat.getNumberInstance()
    format.minimumFractionDigits = currency.decimals
    format.maximumFractionDigits = currency.decimals
    return format.format(BigDecimal.valueOf(amount, currency.decimals)) + "\u00A0" + currency.code
}

fun displayDate(time: Long): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

/** [day] is written like "2026-12-31". */
fun displayDay(day: String): String =
    runCatching { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.parse(day)) }.getOrDefault("?")

fun displayDateTime(time: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    back: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    snackbar: @Composable () -> Unit = {},
    tagline: String? = null,
    content: @Composable (PaddingValues) -> Unit,
) = Scaffold(
    modifier = Modifier.imePadding(),
    topBar = {
        TopAppBar(
            // Two lines need more height when the text is large.
            expandedHeight = if (tagline == null) TopAppBarDefaults.TopAppBarExpandedHeight else with(LocalDensity.current) { maxOf(64.dp, 56.sp.toDp()) },
            title = {
                Column {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (tagline != null) {
                        // Gets smaller where there is no room for it, such as in Czech with large text.
                        Text(
                            tagline, color = MaterialTheme.colorScheme.onSurfaceVariant, autoSize = TextAutoSize.StepBased(10.sp, 16.sp, 0.5.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
            navigationIcon = {
                if (back != null) IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            },
            actions = actions,
        )
    },
    floatingActionButton = floating,
    snackbarHost = snackbar,
    content = content,
)

/** The variant with separate text and icon parameters hides its text from screen readers. */
@Composable
fun AddButton(text: String, click: () -> Unit) = ExtendedFloatingActionButton(click) {
    Icon(Icons.Default.Add, null)
    Text(text, Modifier.padding(start = 12.dp))
}

@Composable
fun Heading(text: String) =
    Text(text, Modifier.padding(top = 16.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)

/** One of a few options, side by side. If a text is too long for that, each button gets the width it needs. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(options: List<Pair<T, Int>>, chosen: T, choose: (T) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val texts = options.map { (_, text) -> stringResource(text) }
    val measurer = rememberTextMeasurer()
    val widest = texts.maxOf { measurer.measure(it, MaterialTheme.typography.labelLarge, maxLines = 1).size.width }
    val room = with(LocalDensity.current) { (maxWidth / options.size - 26.dp).toPx() } // without the padding and border of a button
    if (widest <= room) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, _) ->
                SegmentedButton(value == chosen, { choose(value) }, SegmentedButtonDefaults.itemShape(index, options.size), icon = {}) { Text(texts[index], maxLines = 1) }
            }
        }
    } else {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, (value, _) -> FilterChip(value == chosen, { choose(value) }, { Text(texts[index]) }) }
        }
    }
}

/** One of many options. Shows only the chosen one until it is tapped. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ComboBox(label: String, options: List<Pair<T, String>>, chosen: T, choose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        OutlinedTextField(
            options.find { it.first == chosen }?.second.orEmpty(), {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
        )
        ExposedDropdownMenu(open, { open = false }) {
            for ((value, text) in options) DropdownMenuItem({ Text(text) }, { open = false; choose(value) })
        }
    }
}

/** Pulling the content down runs [check], which returns the message to show. Null if there is nothing to check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToCheck(check: (suspend () -> Int)?, messages: SnackbarHostState, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (check == null) {
        Box(modifier, content = content)
        return
    }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var busy by remember { mutableStateOf(false) }
    PullToRefreshBox(
        busy,
        {
            if (!busy) scope.launch {
                busy = true
                val message = try {
                    check()
                } finally {
                    busy = false
                }
                messages.showSnackbar(resources.getString(message))
            }
        },
        modifier, content = content,
    )
}

/** Shows the chosen currency. A tap opens a searchable list, with [first] at the top. */
@Composable
fun CurrencyButton(currency: Currency, first: List<String>, enabled: Boolean = true, choose: (Currency) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, enabled = enabled) { Text(currency.code) }
    if (!open) return
    var search by remember { mutableStateOf("") }
    val sorted = remember(first) {
        (first + listOf("CZK", "EUR", "SAT", "USD", "PLN")).distinct().mapNotNull(Currency::of).let { top -> top + (Currency.all - top.toSet()).sortedBy { it.code } }
    }
    fun nameOf(c: Currency) = if (c.code == Currency.SAT) "Satoshi (Bitcoin)" else runCatching { java.util.Currency.getInstance(c.code).displayName }.getOrDefault(c.code)
    AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.currency)) },
        text = {
            Column {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.search_currency)) }, singleLine = true)
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(sorted.filter { search.isBlank() || "${it.code} ${nameOf(it)}".contains(search.trim(), ignoreCase = true) }, key = { it.code }) {
                        Text(
                            "${it.code}  ${nameOf(it)}",
                            Modifier.fillMaxWidth().clickable { open = false; choose(it) }.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
    )
}
