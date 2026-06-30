package com.resqride.sdk.network

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/** Posts one event payload and returns true on success. The default is an HTTPS
 *  POST; tests (and alternative transports) can swap in their own. */
fun interface EventPoster {
    fun post(json: JSONObject): Boolean
}

/**
 * Sends confirmed crash events to the backend. Connectivity on delivery routes is
 * unreliable (docs/build-context.md section 6.3), so events that fail to send are
 * persisted to a local queue and retried on the next [send] or [flushQueue] call,
 * rather than dropped.
 *
 * The queue is written with commit() (not apply()) because a queued crash must
 * survive an immediate process kill — losing a real crash event to a deferred disk
 * write is exactly the failure this class exists to prevent.
 */
class EventClient(
    private val context: Context,
    baseUrl: String,
    private val poster: EventPoster = HttpEventPoster(baseUrl),
    private val executor: Executor = Executors.newSingleThreadExecutor(),
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("resqride_event_queue", Context.MODE_PRIVATE)

    fun send(event: CrashEventPayload) {
        enqueue(event)
        executor.execute { flushQueue() }
    }

    /** Retries everything currently queued, e.g. on a connectivity-restored callback. */
    @Synchronized
    fun flushQueue() {
        val queue = readQueue()
        val remaining = JSONArray()
        for (i in 0 until queue.length()) {
            val json = queue.getJSONObject(i)
            if (!poster.post(json)) {
                remaining.put(json)
            }
        }
        writeQueue(remaining)
    }

    /** Number of events still waiting to be delivered. */
    fun pendingCount(): Int = readQueue().length()

    @Synchronized
    private fun enqueue(event: CrashEventPayload) {
        val queue = readQueue()
        queue.put(event.toJson())
        writeQueue(queue)
    }

    private fun readQueue(): JSONArray {
        val raw = prefs.getString(QUEUE_KEY, null) ?: return JSONArray()
        return JSONArray(raw)
    }

    private fun writeQueue(queue: JSONArray) {
        prefs.edit().putString(QUEUE_KEY, queue.toString()).commit()
    }

    companion object {
        private const val QUEUE_KEY = "pending_events"
    }
}

/** Default transport: a plain POST to <baseUrl>/api/events/crash. */
class HttpEventPoster(private val baseUrl: String) : EventPoster {
    override fun post(json: JSONObject): Boolean {
        return try {
            val url = URL("$baseUrl/api/events/crash")
            val connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.outputStream.use { it.write(json.toString().toByteArray()) }
            val success = connection.responseCode in 200..299
            connection.disconnect()
            success
        } catch (e: IOException) {
            false
        }
    }
}

data class CrashEventPayload(
    val riderId: String,
    val timestamp: String,
    val latitude: Double,
    val longitude: Double,
    val sensorSnippet: Map<String, Any>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rider_id", riderId)
        put("timestamp", timestamp)
        put("latitude", latitude)
        put("longitude", longitude)
        put("sensor_snippet", JSONObject(sensorSnippet))
    }
}
