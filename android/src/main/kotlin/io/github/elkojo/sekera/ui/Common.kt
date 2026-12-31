package io.github.elkojo.sekera.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.elkojo.sekera.R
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
            title = {
                Column {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (tagline != null) {
                        Text(tagline, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(options: List<Pair<T, Int>>, chosen: T, choose: (T) -> Unit) = SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
    options.forEachIndexed { index, (value, text) ->
        SegmentedButton(value == chosen, { choose(value) }, SegmentedButtonDefaults.itemShape(index, options.size), icon = {}) { Text(stringResource(text), maxLines = 1) }
    }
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
