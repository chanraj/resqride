package com.resqride.sdk.network

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.Executor
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EventClientTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    // Run send()'s flush synchronously on the calling thread so assertions are deterministic.
    private val directExecutor = Executor { it.run() }

    @Before
    fun clearQueue() {
        context.getSharedPreferences("resqride_event_queue", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun payload(id: String) =
        CrashEventPayload(id, "2026-06-26T10:00:00Z", 12.97, 77.59, mapOf("scenario" to "crash"))

    /** Toggleable fake transport standing in for network connectivity. */
    private class FakePoster(var online: Boolean) : EventPoster {
        var attempts = 0
        override fun post(json: JSONObject): Boolean {
            attempts++
            return online
        }
    }

    @Test
    fun `successful send leaves nothing queued`() {
        val poster = FakePoster(online = true)
        val client = EventClient(context, "https://api.test", poster, directExecutor)

        client.send(payload("r1"))

        assertEquals(0, client.pendingCount())
        assertEquals(1, poster.attempts)
    }

    @Test
    fun `events sent while offline are queued and not lost`() {
        val poster = FakePoster(online = false)
        val client = EventClient(context, "https://api.test", poster, directExecutor)

        client.send(payload("r1"))
        client.send(payload("r2"))

        // a rider going through a dead zone must not silently drop crash events
        assertEquals(2, client.pendingCount())
    }

    @Test
    fun `queued events flush when connectivity returns`() {
        val poster = FakePoster(online = false)
        val client = EventClient(context, "https://api.test", poster, directExecutor)

        client.send(payload("r1"))
        client.send(payload("r2"))
        assertEquals(2, client.pendingCount())

        poster.online = true
        client.flushQueue() // e.g. triggered by a connectivity-restored callback

        assertEquals(0, client.pendingCount())
    }

    @Test
    fun `a failed post is retried on the next flush, not dropped`() {
        // fails the very first attempt, succeeds afterwards
        val flaky = object : EventPoster {
            var calls = 0
            override fun post(json: JSONObject): Boolean = ++calls > 1
        }
        val client = EventClient(context, "https://api.test", flaky, directExecutor)

        client.send(payload("r1")) // first attempt fails -> stays queued
        assertEquals(1, client.pendingCount())

        client.flushQueue() // second attempt succeeds
        assertEquals(0, client.pendingCount())
    }
}
