package com.penny.owed

import android.content.Context
import com.penny.core.Cents
import com.penny.core.Commands
import com.penny.eventStore

/**
 * Owed-to-me actions. These only append owed events; they never touch the later pool, so the
 * widget doesn't need refreshing.
 */
object OwedActions {

    suspend fun add(context: Context, who: String, amount: Cents, dateEpochDay: Long, note: String?) {
        context.eventStore.appendOne { log -> Commands.addOwed(log, who, amount, dateEpochDay, note) }
    }

    /** Does nothing if the item is already settled (e.g. a double tap). */
    suspend fun settle(context: Context, itemId: String) {
        context.eventStore.appendOne { log ->
            val item = log.owedItems().find { it.id == itemId }
            if (item == null || item.settled) null else Commands.settleOwed(log, itemId)
        }
    }

    /** Marks a settled item as outstanding again. Does nothing if it isn't settled. */
    suspend fun unsettle(context: Context, itemId: String) {
        context.eventStore.append { log ->
            if (log.owedItems().none { it.id == itemId }) emptyList() else Commands.unsettleOwed(log, itemId)
        }
    }
}
