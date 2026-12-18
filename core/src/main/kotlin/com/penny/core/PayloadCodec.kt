package com.penny.core

import kotlinx.serialization.json.Json

/** Converts payloads to and from the `type` + JSON `payload` columns of the event table. */
object PayloadCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: Payload): String = when (payload) {
        is Payload.CycleStarted -> json.encodeToString(Payload.CycleStarted.serializer(), payload)
        is Payload.Withdrawn -> json.encodeToString(Payload.Withdrawn.serializer(), payload)
        is Payload.OwedAdded -> json.encodeToString(Payload.OwedAdded.serializer(), payload)
        is Payload.OwedSettled -> json.encodeToString(Payload.OwedSettled.serializer(), payload)
        is Payload.Voided -> json.encodeToString(Payload.Voided.serializer(), payload)
    }

    fun decode(type: String, payloadJson: String): Payload = when (type) {
        Payload.CycleStarted.TYPE -> json.decodeFromString(Payload.CycleStarted.serializer(), payloadJson)
        Payload.Withdrawn.TYPE -> json.decodeFromString(Payload.Withdrawn.serializer(), payloadJson)
        Payload.OwedAdded.TYPE -> json.decodeFromString(Payload.OwedAdded.serializer(), payloadJson)
        Payload.OwedSettled.TYPE -> json.decodeFromString(Payload.OwedSettled.serializer(), payloadJson)
        Payload.Voided.TYPE -> json.decodeFromString(Payload.Voided.serializer(), payloadJson)
        else -> throw IllegalArgumentException("Unknown event type: $type")
    }
}
