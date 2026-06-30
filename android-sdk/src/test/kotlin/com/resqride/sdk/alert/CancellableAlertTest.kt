package com.resqride.sdk.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class CancellableAlertTest {
    @Test
    fun `fires onConfirmed when countdown elapses uncancelled`() {
        val alert = CancellableAlert(countdownSeconds = 3)
        var confirmed = false
        var cancelled = false

        alert.show(onConfirmed = { confirmed = true }, onCancelled = { cancelled = true })
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertTrue(confirmed)
        assertFalse(cancelled)
    }

    @Test
    fun `fires onCancelled and never onConfirmed when dismissed mid-countdown`() {
        val alert = CancellableAlert(countdownSeconds = 10)
        var confirmed = false
        var cancelled = false
        val mainLooper = shadowOf(android.os.Looper.getMainLooper())

        alert.show(onConfirmed = { confirmed = true }, onCancelled = { cancelled = true })
        mainLooper.idleFor(java.time.Duration.ofSeconds(2))
        alert.cancel()
        mainLooper.idle()

        assertTrue(cancelled)
        assertFalse(confirmed)
    }

    @Test
    fun `reports remaining seconds on each tick`() {
        val alert = CancellableAlert(countdownSeconds = 2)
        val ticks = mutableListOf<Int>()

        alert.show(onTick = { ticks.add(it) }, onConfirmed = {}, onCancelled = {})
        shadowOf(android.os.Looper.getMainLooper()).idle()

        assertEquals(listOf(2, 1, 0), ticks)
    }
}
