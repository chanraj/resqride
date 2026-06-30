package com.resqride.sdk.sensors

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SensorLoggerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val logDir = File(context.filesDir, "resqride_logs")
    private val session = RideSession("mate-anil", CarryMode.POCKET, "Redmi Note 10", "sess1")

    @Test
    fun `rotates files and prunes to the retention cap`() {
        val logger = SensorLogger(context, session, maxFiles = 2, maxSamplesPerFile = 5, flushEverySamples = 1)
        repeat(30) { logger.log(9.8f, 5f, 7f) }
        logger.close()

        val files = logDir.listFiles { f -> f.name.endsWith(".csv") }!!
        assertTrue("retention cap should be honored", files.size <= 2)
    }

    @Test
    fun `writes the replay-compatible header and numeric rows`() {
        val logger = SensorLogger(context, session, maxFiles = 5, maxSamplesPerFile = 100, flushEverySamples = 1)
        logger.log(12.3f, 45.6f, 7.8f)
        logger.close()

        val file = logger.completedFiles().first()
        val lines = file.readLines()
        assertEquals("timestamp,accel_magnitude,tilt_angle,speed", lines.first())
        val cols = lines[1].split(",")
        assertEquals(4, cols.size)
        assertEquals(12.3f, cols[1].toFloat(), 0.001f)
        assertEquals(45.6f, cols[2].toFloat(), 0.001f)
        assertEquals(7.8f, cols[3].toFloat(), 0.001f)
    }

    @Test
    fun `encodes session metadata into the filename and parses it back`() {
        val logger = SensorLogger(context, session, flushEverySamples = 1)
        logger.log(9.8f, 5f, 7f)
        logger.close()

        val file = logger.completedFiles().first()
        val meta = SensorLogger.metaFromFileName(file.name)
        assertNotNull(meta)
        assertEquals("mate-anil".replace("-", "_"), meta!!.riderId) // riderId is sanitized dash-free
        assertEquals(CarryMode.POCKET, meta.carryMode)
        assertEquals("sess1", meta.sessionId)
    }
}
