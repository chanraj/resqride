package com.resqride.sdk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.resqride.sdk.alert.CancellableAlert
import com.resqride.sdk.detection.RuleBasedDetector
import com.resqride.sdk.detection.SensorWindow
import com.resqride.sdk.network.CrashEventPayload
import com.resqride.sdk.network.EventClient
import com.resqride.sdk.sensors.CarryMode
import com.resqride.sdk.sensors.RideSession
import com.resqride.sdk.sensors.SensorLogger
import com.resqride.sdk.sensors.SensorReader
import java.time.Instant

/**
 * Wires the four SDK components together: sensors -> detector -> cancellable alert
 * -> network client.
 *
 * Runs as a foreground service with a persistent notification per
 * docs/build-context.md section 6.1 — without this, OEM background-kill on
 * Xiaomi/Oppo/Vivo silently stops detection mid-shift. The host app starts/stops
 * this service around the rider's on-duty window (e.g. when they go online for
 * deliveries) and must supply [riderId] and [backendBaseUrl] via the start [Intent].
 */
class CrashDetectionService : Service() {
    private var sensorReader: SensorReader? = null
    private lateinit var eventClient: EventClient
    private val detector = RuleBasedDetector()
    private val alert = CancellableAlert()

    private var riderId: String = "unknown"

    override fun onCreate() {
        super.onCreate()
        eventClient = EventClient(applicationContext, baseUrl = DEFAULT_BACKEND_URL)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        riderId = intent?.getStringExtra(EXTRA_RIDER_ID) ?: riderId
        val carryMode = CarryMode.fromWire(intent?.getStringExtra(EXTRA_CARRY_MODE))

        startForeground(NOTIFICATION_ID, buildNotification())

        // Build the reader/logger here (not onCreate) because rider id and carry mode
        // arrive with the start intent. Log raw windows during the shift so pilot
        // rides become Phase-2 training data (docs/build-context.md section 5).
        if (sensorReader == null) {
            val session = RideSession(riderId = riderId, carryMode = carryMode)
            sensorReader = SensorReader(
                applicationContext,
                logger = SensorLogger(applicationContext, session),
                onWindow = ::handleWindow,
            )
        }
        sensorReader?.start()
        return START_STICKY
    }

    override fun onDestroy() {
        sensorReader?.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun handleWindow(window: SensorWindow) {
        if (!detector.onSensorWindow(window)) return
        alert.show(
            onConfirmed = { reportCrash(window) },
            onCancelled = { /* false positive dismissed by rider, nothing to send */ },
        )
    }

    private fun reportCrash(window: SensorWindow) {
        // GPS/location lookup is handled inside SensorReader; in a full implementation
        // the latest known location would be cached there and read here. Placeholder
        // coordinates kept at 0.0 until that wiring lands.
        eventClient.send(
            CrashEventPayload(
                riderId = riderId,
                timestamp = Instant.now().toString(),
                latitude = 0.0,
                longitude = 0.0,
                sensorSnippet = mapOf(
                    "acceleration_magnitude" to window.accelerationMagnitude,
                    "tilt_angle" to window.tiltAngle,
                    "speed" to window.speed,
                ),
            ),
        )
    }

    private fun buildNotification(): Notification {
        val channelId = "resqride_crash_detection"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Crash detection active", NotificationManager.IMPORTANCE_LOW),
            )
        }
        return Notification.Builder(this, channelId)
            .setContentTitle("ResQRide safety monitoring is on")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
    }

    companion object {
        const val EXTRA_RIDER_ID = "rider_id"
        const val EXTRA_CARRY_MODE = "carry_mode"
        private const val NOTIFICATION_ID = 1001
        private const val DEFAULT_BACKEND_URL = "https://api.resqride.example"
    }
}
