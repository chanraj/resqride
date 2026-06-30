package com.resqride.sdk.detection

import kotlin.math.abs

/**
 * Phase 1 detection: pure rule-based thresholds, no trained model.
 *
 * Looks for, in order, within [window]:
 *   1. A spike in acceleration magnitude (sudden deceleration/impact)
 *   2. An abrupt change in tilt angle shortly after the spike (bike going down)
 *   3. A trailing period of near-stillness (a fallen rider doesn't keep moving)
 *
 * Thresholds below are placeholders pending real ride-test data (see
 * docs/build-context.md section 6.6) — they are deliberately named constants so
 * they can be tuned without touching the detection logic.
 */
class RuleBasedDetector(
    private val config: Thresholds = Thresholds(),
) {
    data class Thresholds(
        // m/s^2 above gravity baseline (~9.8) counted as an impact spike.
        val accelSpikeThreshold: Float = 25.0f,
        // degrees of tilt change between consecutive samples counted as "abrupt".
        val tiltChangeThreshold: Float = 45.0f,
        // m/s below which the rider/bike is considered "still".
        val stillnessSpeedThreshold: Float = 1.0f,
        // how many trailing samples must be still to confirm a fall (not just a brief stop).
        val stillnessSampleCount: Int = 5,
    )

    /**
     * Returns true if [window] matches the spike -> tilt-change -> stillness pattern.
     */
    fun onSensorWindow(window: SensorWindow): Boolean {
        val spikeIndex = findAccelSpike(window.accelerationMagnitude) ?: return false
        if (!hasAbruptTiltChangeAfter(window.tiltAngle, spikeIndex)) return false
        return hasTrailingStillness(window.speed, spikeIndex)
    }

    private fun findAccelSpike(accel: List<Float>): Int? {
        val index = accel.indexOfFirst { it >= config.accelSpikeThreshold }
        return if (index >= 0) index else null
    }

    private fun hasAbruptTiltChangeAfter(tilt: List<Float>, fromIndex: Int): Boolean {
        for (i in fromIndex until tilt.size - 1) {
            if (abs(tilt[i + 1] - tilt[i]) >= config.tiltChangeThreshold) return true
        }
        return false
    }

    private fun hasTrailingStillness(speed: List<Float>, fromIndex: Int): Boolean {
        val trailing = speed.drop(fromIndex).takeLast(config.stillnessSampleCount)
        if (trailing.size < config.stillnessSampleCount) return false
        return trailing.all { it <= config.stillnessSpeedThreshold }
    }
}

data class SensorWindow(
    val accelerationMagnitude: List<Float>,
    val tiltAngle: List<Float>,
    val speed: List<Float>,
)
