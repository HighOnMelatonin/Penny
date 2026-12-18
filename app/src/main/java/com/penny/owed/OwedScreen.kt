package com.penny.owed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.penny.core.Cents
import com.penny.core.Cycle
import com.penny.core.LaterPool
import com.penny.core.OwedItem
import com.penny.ui.theme.PennyTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val MS_PER_DAY = 86_400_000L

/**
 * Main screen: a summary of the later pool (tap to open the Later dialog) and the owed-to-me
 * list, which is a separate ledger and never affects the later pool.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwedScreen(
    pool: LaterPool?,
    items: List<OwedItem>,
    outstanding: Cents,
    onOpenLater: () -> Unit,
    onAdd: (who: String, amount: Cents, dateEpochDay: Long, note: String?) -> Unit,
    onSettle: (itemId: String) -> Unit,
    onUnsettle: (itemId: String) -> Unit,
) {
    var showAdd by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Penny") }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showAdd = true }) { Text("Add owed") }
        },
    ) { innerPadding ->
        val sorted = remember(items) {
            items.sortedWith(compareBy<OwedItem> { it.settled }.thenByDescending { it.dateEpochDay })
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { LaterCard(pool, onOpenLater) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("Owed to me", style = MaterialTheme.typography.titleLarge)
                    Text("${outstanding.format()} outstanding", style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider()
            }
            if (sorted.isEmpty()) {
                item {
                    Text(
                        "Nobody owes you anything yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(sorted, key = { it.id }) { item ->
                OwedRow(item, onSettle = { onSettle(item.id) }, onUnsettle = { onUnsettle(item.id) })
            }
        }
    }

    if (showAdd) {
        AddOwedDialog(
            onDismiss = { showAdd = false },
            onAdd = { who, amount, day, note ->
                onAdd(who, amount, day, note)
                showAdd = false
            },
        )
    }
}

@Composable
private fun LaterCard(pool: LaterPool?, onOpenLater: () -> Unit) {
    Card(onClick = onOpenLater, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val remaining = pool?.remaining
            if (pool?.cycle == null || remaining == null) {
                Text("Later: tap to start", style = MaterialTheme.typography.titleLarge)
            } else {
                Text(
                    "Later: ${remaining.format()} left",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (remaining.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Budget ${pool.cycle!!.budget.format()} · spent ${pool.spent.format()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OwedRow(item: OwedItem, onSettle: () -> Unit, onUnsettle: () -> Unit) {
    val dim = if (item.settled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(item.who, style = MaterialTheme.typography.titleMedium, color = dim)
                Text(
                    item.amount.format(),
                    style = MaterialTheme.typography.titleMedium,
                    color = dim,
                    textDecoration = if (item.settled) TextDecoration.LineThrough else null,
                )
            }
            Text(
                formatDate(item.dateEpochDay) + if (item.settled) " · settled" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            item.note?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (item.settled) TextButton(onClick = onUnsettle) { Text("Unsettle") }
        else OutlinedButton(onClick = onSettle) { Text("Settled") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddOwedDialog(
    onDismiss: () -> Unit,
    onAdd: (who: String, amount: Cents, dateEpochDay: Long, note: String?) -> Unit,
) {
    var who by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var whoError by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }
    var pickDate by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Someone owes me") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = who,
                    onValueChange = { who = it; whoError = false },
                    label = { Text("Who") },
                    singleLine = true,
                    isError = whoError,
                    supportingText = if (whoError) ({ Text("Enter a name") }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; amountError = false },
                    label = { Text("Amount") },
                    prefix = { Text("$") },
                    singleLine = true,
                    isError = amountError,
                    supportingText = if (amountError) ({ Text("Enter an amount") }) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Date: ${formatDate(day)}")
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = Cents.parse(amountText)?.takeIf { it.isPositive }
                whoError = who.isBlank()
                amountError = amount == null
                if (!whoError && amount != null) onAdd(who, amount, day, note.ifBlank { null })
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (pickDate) {
        // The date picker works in UTC milliseconds at midnight, which maps 1:1 to an epoch day.
        val state = rememberDatePickerState(initialSelectedDateMillis = day * MS_PER_DAY)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Math.floorDiv(it, MS_PER_DAY) }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun formatDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dateFormat)

@Preview(showBackground = true)
@Composable
private fun OwedScreenPreview() {
    val today = LocalDate.now().toEpochDay()
    PennyTheme {
        OwedScreen(
            pool = LaterPool(Cycle("c1", Cents.ofDollars(500), 0), Cents.ofDollars(200)),
            items = listOf(
                OwedItem("a", "Sam", Cents(4_250), today, "Concert tickets", emptyList()),
                OwedItem("b", "Alex", Cents.ofDollars(20), today - 3, null, listOf("s")),
            ),
            outstanding = Cents(4_250),
            onOpenLater = {},
            onAdd = { _, _, _, _ -> },
            onSettle = {},
            onUnsettle = {},
        )
    }
}
