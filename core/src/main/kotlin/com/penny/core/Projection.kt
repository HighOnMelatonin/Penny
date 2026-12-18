package com.penny.core

/** A later-pool cycle, started by a [Payload.CycleStarted] event whose ID is [id]. */
data class Cycle(val id: String, val budget: Cents, val startedAtMs: Long)

/** The later pool for the current cycle. [remaining] may be negative; it is never blocked. */
data class LaterPool(val cycle: Cycle?, val spent: Cents) {
    /** Null until the first cycle has been started. */
    val remaining: Cents? get() = cycle?.let { it.budget - spent }
}

/** An owed-to-me item. [id] is the ID of its [Payload.OwedAdded] event. */
data class OwedItem(
    val id: String,
    val who: String,
    val amount: Cents,
    val dateEpochDay: Long,
    val note: String?,
    /** IDs of the still-active settle events; empty when not settled. */
    val settleEventIds: List<String>,
) {
    val settled: Boolean get() = settleEventIds.isNotEmpty()
}

/**
 * Read-only view computed from the event log. Nothing is stored as a running balance: every
 * total here is recomputed from the events.
 *
 * An event is *active* unless an active [Payload.Voided] event targets it. A void only counts
 * if it comes after its target in [EventOrder], which also rules out void loops.
 */
class Projection(events: Collection<Event>) {

    /** All events, de-duplicated by ID and sorted in log order. */
    val events: List<Event> = events.distinctBy { it.id }.sortedWith(EventOrder)

    private val byId: Map<String, Event> = this.events.associateBy { it.id }
    private val position: Map<String, Int> = this.events.withIndex().associate { it.value.id to it.index }
    private val voidsByTarget: Map<String, List<Event>> = this.events
        .filter { it.payload is Payload.Voided }
        .groupBy { (it.payload as Payload.Voided).targetEventId }
    private val activeCache = HashMap<String, Boolean>()

    val latestTimestampMs: Long get() = events.maxOfOrNull { it.timestampMs } ?: Long.MIN_VALUE
    val maxCounter: Long get() = events.maxOfOrNull { it.counter } ?: 0L

    operator fun get(eventId: String): Event? = byId[eventId]

    /** Whether [eventId] exists and has not been cancelled. */
    fun isActive(eventId: String): Boolean {
        activeCache[eventId]?.let { return it }
        val pos = position[eventId] ?: return false
        val result = voidsByTarget[eventId].orEmpty().none { void ->
            position.getValue(void.id) > pos && isActive(void.id)
        }
        activeCache[eventId] = result
        return result
    }

    private fun active(ledger: Ledger): Sequence<Event> =
        events.asSequence().filter { it.ledger == ledger && isActive(it.id) }

    // ---- Later pool ----

    /** The latest still-active cycle, or null if none has been started (or all were undone). */
    fun currentCycle(ledger: Ledger = Ledger.ME): Cycle? =
        active(ledger).lastOrNull { it.payload is Payload.CycleStarted }?.toCycle()

    /** All still-active cycles, oldest first. */
    fun cycles(ledger: Ledger = Ledger.ME): List<Cycle> =
        active(ledger).filter { it.payload is Payload.CycleStarted }.map { it.toCycle() }.toList()

    fun spentIn(cycleId: String, ledger: Ledger = Ledger.ME): Cents =
        active(ledger)
            .filter { it.cycleId == cycleId }
            .mapNotNull { (it.payload as? Payload.Withdrawn)?.amount }
            .asIterable().sum()

    fun laterPool(ledger: Ledger = Ledger.ME): LaterPool {
        val cycle = currentCycle(ledger)
        return LaterPool(cycle, cycle?.let { spentIn(it.id, ledger) } ?: Cents.ZERO)
    }

    /**
     * What the widget's Undo cancels: the most recent still-active later-pool action (a
     * withdrawal or a reset). Pressing Undo again moves one action further back.
     */
    fun lastUndoableLaterPoolEvent(ledger: Ledger = Ledger.ME): Event? =
        active(ledger).lastOrNull { it.payload is Payload.Withdrawn || it.payload is Payload.CycleStarted }

    // ---- Owed to me ----

    fun owedItems(ledger: Ledger = Ledger.ME): List<OwedItem> {
        val activeEvents = active(ledger).toList()
        val settlesByItem = activeEvents
            .filter { it.payload is Payload.OwedSettled }
            .groupBy({ (it.payload as Payload.OwedSettled).itemId }, { it.id })
        return activeEvents.mapNotNull { e ->
            val p = e.payload as? Payload.OwedAdded ?: return@mapNotNull null
            OwedItem(e.id, p.who, p.amount, p.dateEpochDay, p.note, settlesByItem[e.id].orEmpty())
        }
    }

    /** Total still owed, excluding settled items. Never includes later-pool events. */
    fun owedOutstanding(ledger: Ledger = Ledger.ME): Cents =
        owedItems(ledger).filterNot { it.settled }.map { it.amount }.sum()

    private fun Event.toCycle(): Cycle =
        Cycle(id, (payload as Payload.CycleStarted).budget, timestampMs)
}
