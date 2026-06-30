package com.resqride.sdk.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import com.resqride.sdk.detection.SensorWindow
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Reads accelerometer, gyroscope, and GPS while the host app is on-duty, and emits
 * rolling [SensorWindow]s to [onWindow].
 *
 * Must be driven from inside a foreground service (see docs/build-context.md section
 * 6.1) — OEM background-kill on Xiaomi/Oppo/Vivo will silently stop sensor delivery
 * otherwise. This class does not start the service itself; the host's foreground
 * service should call [start]/[stop] from its lifecycle.
 *
 * Sampling rate is tuned for battery: SENSOR_DELAY_GAME (~20ms) is overkill for a
 * fall signal and drains budget phones over a 10-12hr shift, so SENSOR_DELAY_UI is
 * used (~60ms) -- revisit alongside real battery-impact testing.
 */
class SensorReader(
    private val context: Context,
    private val windowSizeSamples: Int = 50,
    private val logger: SensorLogger? = null,
    private val onWindow: (SensorWindow) -> Unit,
) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val accelMagnitudes = mutableListOf<Float>()
    private val tiltAngles = mutableListOf<Float>()
    private val speeds = mutableListOf<Float>()
    private var lastSpeed: Float = 0f

    private val accelListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = event.values
            val magnitude = sqrt(x * x + y * y + z * z)
            val tilt = Math.toDegrees(atan2(sqrt((x * x + y * y).toDouble()), z.toDouble())).toFloat()
            pushSample(magnitude, tilt, lastSpeed)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val locationListener = LocationListener { location: Location ->
        lastSpeed = if (location.hasSpeed()) location.speed else lastSpeed
    }

    fun start() {
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sensorManager.registerListener(accelListener, it, SensorManager.SENSOR_DELAY_UI)
        }
        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                /* minTimeMs = */ 1000L,
                /* minDistanceM = */ 0f,
                locationListener,
            )
        } catch (e: SecurityException) {
            // Host app is responsible for requesting location permission before calling start().
        }
    }

    fun stop() {
        sensorManager.unregisterListener(accelListener)
        locationManager.removeUpdates(locationListener)
        logger?.close()
        accelMagnitudes.clear()
        tiltAngles.clear()
        speeds.clear()
    }

    private fun pushSample(accelMagnitude: Float, tilt: Float, speed: Float) {
        logger?.log(accelMagnitude, tilt, speed)
        accelMagnitudes.add(accelMagnitude)
        tiltAngles.add(tilt)
        speeds.add(speed)

        if (accelMagnitudes.size >= windowSizeSamples) {
            onWindow(
                SensorWindow(
                    accelerationMagnitude = accelMagnitudes.toList(),
                    tiltAngle = tiltAngles.toList(),
                    speed = speeds.toList(),
                ),
            )
            accelMagnitudes.clear()
            tiltAngles.clear()
            speeds.clear()
        }
    }
}
