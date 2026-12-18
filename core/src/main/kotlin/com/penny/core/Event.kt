package com.penny.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Separate books that never mix in totals. v1 only writes [ME]. */
enum class Ledger(val key: String) {
    ME("me"),
    FAMILY("family");

    companion object {
        fun fromKey(key: String): Ledger =
            entries.firstOrNull { it.key == key } ?: throw IllegalArgumentException("Unknown ledger: $key")
    }
}

/**
 * One entry in the append-only event log. Events are never edited or deleted; cancelling one
 * is done by appending a [Payload.Voided] event that points at it.
 *
 * @property id UUID of this event.
 * @property deviceId UUID of the device that created it (generated once per install).
 * @property timestampMs wall-clock time in epoch milliseconds.
 * @property counter Lamport-style counter: one more than the highest counter in the log.
 * @property cycleId ID of the [Payload.CycleStarted] event of the cycle this event belongs to.
 *   A `CycleStarted` event belongs to the cycle it starts, so its cycleId is its own id.
 *   Null only for owed-list events created before the first cycle was ever started.
 * @property ledger which book the event belongs to.
 */
data class Event(
    val id: String,
    val deviceId: String,
    val timestampMs: Long,
    val counter: Long,
    val cycleId: String?,
    val ledger: Ledger,
    val payload: Payload,
) {
    val type: String get() = payload.type
}

/** Event bodies. Each is stored as JSON alongside its [type] name; see [PayloadCodec]. */
@Serializable
sealed interface Payload {
    val type: String

    /** Manual reset: starts a new later-pool cycle with [budget]. */
    @Serializable
    @SerialName(CycleStarted.TYPE)
    data class CycleStarted(val budget: Cents) : Payload {
        override val type: String get() = TYPE
        companion object { const val TYPE = "CycleStarted" }
    }

    /** Spending from the later pool in the current cycle. */
    @Serializable
    @SerialName(Withdrawn.TYPE)
    data class Withdrawn(val amount: Cents) : Payload {
        override val type: String get() = TYPE
        companion object { const val TYPE = "Withdrawn" }
    }

    /** A new owed-to-me item. The item's ID is the ID of this event. */
    @Serializable
    @SerialName(OwedAdded.TYPE)
    data class OwedAdded(
        val who: String,
        val amount: Cents,
        val dateEpochDay: Long,
        val note: String? = null,
    ) : Payload {
        override val type: String get() = TYPE
        companion object { const val TYPE = "OwedAdded" }
    }

    /** Marks the owed item [itemId] as settled. */
    @Serializable
    @SerialName(OwedSettled.TYPE)
    data class OwedSettled(val itemId: String) : Payload {
        override val type: String get() = TYPE
        companion object { const val TYPE = "OwedSettled" }
    }

    /** Cancels [targetEventId]. Voiding a `Voided` event brings its target back. */
    @Serializable
    @SerialName(Voided.TYPE)
    data class Voided(val targetEventId: String) : Payload {
        override val type: String get() = TYPE
        companion object { const val TYPE = "Voided" }
    }
}

/** Log order from the README: timestamp, then counter, then device ID as tie-breaker. */
val EventOrder: Comparator<Event> =
    compareBy<Event>({ it.timestampMs }, { it.counter }, { it.deviceId })
