package com.penny.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.penny.core.Draft
import com.penny.core.Event
import com.penny.core.EventFactory
import com.penny.core.Ledger
import com.penny.core.PayloadCodec
import com.penny.core.Projection
import com.penny.db.Event_log
import com.penny.db.PennyDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * The append-only event log on disk. The only write is [append]; there is no update or delete.
 * Everything shown in the UI is a [Projection] computed from the full log.
 */
class EventStore(
    private val db: PennyDatabase,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val queries = db.pennyQueries
    private val writeLock = Mutex()

    /** Emits a fresh [Projection] whenever the log changes. */
    val projection: Flow<Projection> =
        queries.selectAll().asFlow().mapToList(io).map { rows -> Projection(rows.map { it.toEvent() }) }

    /** The log as it is right now. */
    suspend fun current(): Projection = withContext(io) { loadProjection() }

    /**
     * Builds drafts from the current log and appends them as events, all in one transaction so
     * the drafts are checked against exactly the log they're added to. Returns the new events
     * (empty if [build] returned no drafts).
     */
    suspend fun append(build: (Projection) -> List<Draft>): List<Event> = writeLock.withLock {
        withContext(io) {
            db.transactionWithResult {
                val log = loadProjection()
                val drafts = build(log)
                if (drafts.isEmpty()) return@transactionWithResult emptyList()
                val events = EventFactory(deviceId(), clock).create(log, drafts)
                events.forEach { e ->
                    queries.insert(
                        id = e.id,
                        device_id = e.deviceId,
                        timestamp_ms = e.timestampMs,
                        counter = e.counter,
                        cycle_id = e.cycleId,
                        ledger = e.ledger.key,
                        type = e.type,
                        payload = PayloadCodec.encode(e.payload),
                    )
                }
                events
            }
        }
    }

    /** Appends a single draft, or nothing if [build] returns null (e.g. nothing to undo). */
    suspend fun appendOne(build: (Projection) -> Draft?): Event? =
        append { log -> listOfNotNull(build(log)) }.firstOrNull()

    /** This install's device ID: a UUID created on first use and kept for the life of the install. */
    private fun deviceId(): String {
        queries.putMetaIfAbsent(KEY_DEVICE_ID, UUID.randomUUID().toString())
        return queries.getMeta(KEY_DEVICE_ID).executeAsOne()
    }

    private fun loadProjection(): Projection =
        Projection(queries.selectAll().executeAsList().map { it.toEvent() })

    private fun Event_log.toEvent(): Event = Event(
        id = id,
        deviceId = device_id,
        timestampMs = timestamp_ms,
        counter = counter,
        cycleId = cycle_id,
        ledger = Ledger.fromKey(ledger),
        payload = PayloadCodec.decode(type, payload),
    )

    private companion object {
        const val KEY_DEVICE_ID = "device_id"
    }
}
