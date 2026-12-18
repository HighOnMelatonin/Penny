package com.penny.core

/** In-memory event log with a deterministic clock and IDs (e1, e2, ...). */
class TestLog(deviceId: String = "device-a", startMs: Long = 1_000L) {
    var nowMs = startMs
    private var nextId = 0
    private val factory = EventFactory(deviceId, clock = { nowMs++ }, newId = { "e${++nextId}" })
    val events = mutableListOf<Event>()

    val log: Projection get() = Projection(events)

    fun apply(draft: Draft): Event = factory.create(log, draft).also { events += it }

    fun applyAll(drafts: List<Draft>): List<Event> = factory.create(log, drafts).also { events += it }

    fun start(dollars: Long): Event = apply(Commands.startCycle(Cents.ofDollars(dollars)))
    fun withdraw(cents: Long): Event = apply(Commands.withdraw(log, Cents(cents)))
    fun undo(): Event = apply(requireNotNull(Commands.undo(log)) { "nothing to undo" })
    fun remaining(): Cents? = log.laterPool().remaining
}
