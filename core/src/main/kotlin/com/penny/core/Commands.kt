package com.penny.core

import java.util.UUID

/** An event that hasn't been stamped with ID, device, time and counter yet. */
data class Draft(val payload: Payload, val cycleId: String?, val ledger: Ledger = Ledger.ME)

/** Turns user actions into [Draft]s, checking them against the current log. */
object Commands {

    /** Manual reset. The new event's own ID becomes the cycle ID (see [EventFactory]). */
    fun startCycle(budget: Cents, ledger: Ledger = Ledger.ME): Draft {
        require(!budget.isNegative) { "Budget can't be negative" }
        return Draft(Payload.CycleStarted(budget), cycleId = null, ledger = ledger)
    }

    fun withdraw(log: Projection, amount: Cents, ledger: Ledger = Ledger.ME): Draft {
        require(amount.isPositive) { "Amount must be more than zero" }
        val cycle = checkNotNull(log.currentCycle(ledger)) { "No cycle started yet" }
        return Draft(Payload.Withdrawn(amount), cycle.id, ledger)
    }

    /** Cancels the most recent later-pool action, or returns null if there's nothing to undo. */
    fun undo(log: Projection, ledger: Ledger = Ledger.ME): Draft? {
        val target = log.lastUndoableLaterPoolEvent(ledger) ?: return null
        return void(log, target.id)
    }

    /** Cancels any active event. Voiding a `Voided` event brings its target back. */
    fun void(log: Projection, targetEventId: String): Draft {
        val target = requireNotNull(log[targetEventId]) { "No event $targetEventId" }
        require(log.isActive(targetEventId)) { "Event $targetEventId is already cancelled" }
        return Draft(
            Payload.Voided(targetEventId),
            log.currentCycle(target.ledger)?.id,
            target.ledger,
        )
    }

    fun addOwed(
        log: Projection,
        who: String,
        amount: Cents,
        dateEpochDay: Long,
        note: String?,
        ledger: Ledger = Ledger.ME,
    ): Draft {
        require(who.isNotBlank()) { "Who is required" }
        require(amount.isPositive) { "Amount must be more than zero" }
        return Draft(
            Payload.OwedAdded(who.trim(), amount, dateEpochDay, note?.trim()?.takeIf { it.isNotEmpty() }),
            log.currentCycle(ledger)?.id,
            ledger,
        )
    }

    fun settleOwed(log: Projection, itemId: String): Draft {
        val event = requireNotNull(log[itemId]) { "No owed item $itemId" }
        val item = requireNotNull(log.owedItems(event.ledger).find { it.id == itemId }) { "No owed item $itemId" }
        require(!item.settled) { "Already settled" }
        return Draft(Payload.OwedSettled(itemId), log.currentCycle(event.ledger)?.id, event.ledger)
    }

    /** Marks a settled item as outstanding again by voiding its settle event(s). */
    fun unsettleOwed(log: Projection, itemId: String): List<Draft> {
        val event = requireNotNull(log[itemId]) { "No owed item $itemId" }
        val item = requireNotNull(log.owedItems(event.ledger).find { it.id == itemId }) { "No owed item $itemId" }
        return item.settleEventIds.map { void(log, it) }
    }
}

/** Stamps [Draft]s with ID, device, timestamp and counter. */
class EventFactory(
    private val deviceId: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    /**
     * Creates events for [drafts] in order, after everything in [log]. Timestamps never go
     * backwards relative to the log, so a new action is always "most recent" even if the
     * phone's clock was moved back; the counter breaks ties.
     */
    fun create(log: Projection, drafts: List<Draft>): List<Event> {
        var timestamp = maxOf(clock(), log.latestTimestampMs)
        var counter = log.maxCounter
        return drafts.map { draft ->
            counter += 1
            val id = newId()
            Event(
                id = id,
                deviceId = deviceId,
                timestampMs = timestamp,
                counter = counter,
                cycleId = if (draft.payload is Payload.CycleStarted) id else draft.cycleId,
                ledger = draft.ledger,
                payload = draft.payload,
            ).also { timestamp = maxOf(timestamp, it.timestampMs) }
        }
    }

    fun create(log: Projection, draft: Draft): Event = create(log, listOf(draft)).single()
}
