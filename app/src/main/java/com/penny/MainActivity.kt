package com.penny

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.penny.core.Cents
import com.penny.later.LaterDialogActivity
import com.penny.owed.OwedActions
import com.penny.owed.OwedScreen
import com.penny.ui.theme.PennyTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val projectionFlow = eventStore.projection
        setContent {
            PennyTheme {
                val log by projectionFlow.collectAsState(initial = null)
                OwedScreen(
                    pool = log?.laterPool(),
                    items = log?.owedItems().orEmpty(),
                    outstanding = log?.owedOutstanding() ?: Cents.ZERO,
                    onOpenLater = { startActivity(Intent(this, LaterDialogActivity::class.java)) },
                    onAdd = { who, amount, day, note ->
                        lifecycleScope.launch { OwedActions.add(this@MainActivity, who, amount, day, note) }
                    },
                    onSettle = { id -> lifecycleScope.launch { OwedActions.settle(this@MainActivity, id) } },
                    onUnsettle = { id -> lifecycleScope.launch { OwedActions.unsettle(this@MainActivity, id) } },
                )
            }
        }
    }
}
