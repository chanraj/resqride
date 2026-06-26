package com.resqride.sdk.detection

// Phase 1 detection: pure rule-based thresholds, no trained model.
// Looks for: acceleration spike -> abrupt tilt change -> period of near-stillness.
class RuleBasedDetector {
    fun onSensorWindow(window: SensorWindow): Boolean {
        TODO("threshold logic — tune against real Indian road conditions")
    }
}

data class SensorWindow(
    val accelerationMagnitude: List<Float>,
    val tiltAngle: List<Float>,
    val speed: List<Float>,
)
