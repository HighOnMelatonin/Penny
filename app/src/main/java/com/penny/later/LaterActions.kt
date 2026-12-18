package com.penny.later

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.penny.core.Cents
import com.penny.core.Commands
import com.penny.eventStore

/**
 * Later-pool actions shared by the widget and the dialog. Each one appends an event and then
 * refreshes every widget straight away.
 */
object LaterActions {

    /** Returns false if there is no cycle to withdraw from. */
    suspend fun withdraw(context: Context, amount: Cents): Boolean {
        val event = context.eventStore.appendOne { log ->
            if (log.currentCycle() == null) null else Commands.withdraw(log, amount)
        }
        refresh(context)
        return event != null
    }

    /** Cancels the most recent withdrawal or reset; does nothing if there's nothing to undo. */
    suspend fun undo(context: Context) {
        context.eventStore.appendOne { log -> Commands.undo(log) }
        refresh(context)
    }

    /** Manual reset: starts a new cycle with [budget]. */
    suspend fun startCycle(context: Context, budget: Cents) {
        context.eventStore.appendOne { Commands.startCycle(budget) }
        refresh(context)
    }

    suspend fun refresh(context: Context) {
        LaterWidget().updateAll(context)
    }
}
