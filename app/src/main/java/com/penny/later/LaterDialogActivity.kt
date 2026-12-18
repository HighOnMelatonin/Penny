package com.penny.later

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.lifecycleScope
import com.penny.core.Cents
import com.penny.core.LaterPool
import com.penny.eventStore
import com.penny.ui.theme.PennyTheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Small dialog opened from the widget: set the first Later amount, log a custom withdrawal,
 * or start a new cycle (manual reset) with an editable budget.
 */
class LaterDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val poolFlow = eventStore.projection.map { it.laterPool() }
        setContent {
            PennyTheme {
                val pool by poolFlow.collectAsState(initial = null)
                Dialog(onDismissRequest = ::finish) {
                    pool?.let { current ->
                        LaterDialog(
                            pool = current,
                            onWithdraw = { amount -> runAndClose { LaterActions.withdraw(this, amount) } },
                            onStartCycle = { budget -> runAndClose { LaterActions.startCycle(this, budget) } },
                            onUndo = { runAndClose { LaterActions.undo(this) } },
                            onCancel = ::finish,
                        )
                    }
                }
            }
        }
    }

    /** Runs an action to completion (event saved, widget refreshed), then closes the dialog. */
    private fun runAndClose(action: suspend LaterDialogActivity.() -> Unit) {
        lifecycleScope.launch {
            action()
            finish()
        }
    }
}

private val DEFAULT_BUDGET = Cents.ofDollars(500)

@Composable
private fun LaterDialog(
    pool: LaterPool,
    onWithdraw: (Cents) -> Unit,
    onStartCycle: (Cents) -> Unit,
    onUndo: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val cycle = pool.cycle
            val remaining = pool.remaining
            if (cycle == null || remaining == null) {
                Text("Set your Later amount", style = MaterialTheme.typography.headlineSmall)
                BudgetForm(buttonLabel = "Start", onSubmit = onStartCycle)
                TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
                return@Column
            }

            Column {
                Text(
                    "Later: ${remaining.format()} left",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (remaining.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "Budget ${cycle.budget.format()} · spent ${pool.spent.format()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            WithdrawForm(onWithdraw = onWithdraw)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onWithdraw(Cents.ofDollars(100)) }) { Text("−$100") }
                OutlinedButton(onClick = onUndo) { Text("Undo") }
            }

            HorizontalDivider()

            var showReset by rememberSaveable { mutableStateOf(false) }
            if (showReset) {
                Text("Start a new cycle", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Leftover isn't carried over. This cycle's history is kept.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BudgetForm(buttonLabel = "Start new cycle", onSubmit = onStartCycle)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!showReset) TextButton(onClick = { showReset = true }) { Text("Reset cycle…") }
                else TextButton(onClick = { showReset = false }) { Text("Don't reset") }
                TextButton(onClick = onCancel) { Text("Close") }
            }
        }
    }
}

@Composable
private fun WithdrawForm(onWithdraw: (Cents) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AmountField(
            value = text,
            onValueChange = { text = it; error = null },
            label = "Custom amount",
            error = error,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = {
            val amount = Cents.parse(text)
            if (amount == null || !amount.isPositive) error = "Enter an amount" else onWithdraw(amount)
        }) { Text("Spend") }
    }
}

@Composable
private fun BudgetForm(buttonLabel: String, onSubmit: (Cents) -> Unit) {
    var text by rememberSaveable { mutableStateOf(plainAmount(DEFAULT_BUDGET)) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AmountField(
            value = text,
            onValueChange = { text = it; error = null },
            label = "Budget",
            error = error,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val budget = Cents.parse(text)
                if (budget == null) error = "Enter an amount" else onSubmit(budget)
            },
            modifier = Modifier.align(Alignment.End),
        ) { Text(buttonLabel) }
    }
}

@Composable
private fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        prefix = { Text("$") },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** Amount for an input field: "500" or "500.50", no "$" or separators. */
private fun plainAmount(c: Cents): String =
    if (c.value % 100 == 0L) (c.value / 100).toString()
    else "${c.value / 100}.${(c.value % 100).toString().padStart(2, '0')}"
