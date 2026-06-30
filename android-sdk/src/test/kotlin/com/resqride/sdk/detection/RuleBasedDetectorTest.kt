package com.resqride.sdk.detection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleBasedDetectorTest {
    private val detector = RuleBasedDetector()

    @Test
    fun `detects spike then tilt change then stillness as a crash`() {
        val window = SensorWindow(
            accelerationMagnitude = listOf(9.8f, 9.8f, 30.0f, 11.0f, 9.9f, 9.8f, 9.8f, 9.8f),
            tiltAngle = listOf(0f, 2f, 4f, 78f, 80f, 81f, 80f, 80f),
            speed = listOf(8f, 8f, 4f, 0f, 0f, 0f, 0f, 0f),
        )

        assertTrue(detector.onSensorWindow(window))
    }

    @Test
    fun `does not flag a normal ride with no impact spike`() {
        val window = SensorWindow(
            accelerationMagnitude = listOf(9.8f, 10.1f, 9.6f, 9.9f, 9.8f),
            tiltAngle = listOf(0f, 1f, 0f, 1f, 0f),
            speed = listOf(8f, 8f, 8f, 8f, 8f),
        )

        assertFalse(detector.onSensorWindow(window))
    }

    @Test
    fun `does not flag a pothole bump that keeps moving afterwards`() {
        // Spike + tilt change, but the rider keeps riding (no trailing stillness) —
        // this is exactly the false-positive case called out in
        // docs/build-context.md section 5 (potholes, speed breakers).
        val window = SensorWindow(
            accelerationMagnitude = listOf(9.8f, 30.0f, 10.0f, 9.8f, 9.8f),
            tiltAngle = listOf(0f, 0f, 50f, 50f, 50f),
            speed = listOf(8f, 7f, 7f, 8f, 8f),
        )

        assertFalse(detector.onSensorWindow(window))
    }

    @Test
    fun `does not flag a deliberate stop with kickstand drop (no abrupt tilt change)`() {
        val window = SensorWindow(
            accelerationMagnitude = listOf(9.8f, 9.8f, 9.8f, 9.8f, 9.8f),
            tiltAngle = listOf(0f, 0f, 5f, 5f, 5f),
            speed = listOf(8f, 4f, 0f, 0f, 0f),
        )

        assertFalse(detector.onSensorWindow(window))
    }
}
