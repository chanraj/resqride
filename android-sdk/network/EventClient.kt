package com.resqride.sdk.network

// Sends confirmed crash events to the backend; must queue/retry on poor connectivity.
class EventClient {
    fun send(event: CrashEventPayload) {
        TODO("POST to backend /api/events/crash; on failure enqueue locally and retry")
    }
}

data class CrashEventPayload(
    val riderId: String,
    val timestamp: String,
    val latitude: Double,
    val longitude: Double,
    val sensorSnippet: Map<String, Any>,
)
