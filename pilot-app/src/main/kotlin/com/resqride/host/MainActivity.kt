package com.resqride.host

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.resqride.sdk.CrashDetectionService
import com.resqride.sdk.network.LogUploader
import com.resqride.sdk.sensors.CarryMode
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimal host app for the data-collection pilot. The SDK ships as a library inside
 * a delivery platform's app; this thin app exists only so colleagues can run the SDK
 * on their own phones during the pilot.
 *
 * It deliberately does NOT present itself as a safety device — this build collects
 * ride data to tune Phase-1 thresholds and to test foreground-service survival on
 * real budget phones. Detection is unvalidated; nobody should rely on it.
 */
class MainActivity : Activity() {

    private lateinit var riderInput: EditText
    private lateinit var carryGroup: RadioGroup
    private lateinit var status: TextView
    private val carryByButtonId = mutableMapOf<Int, CarryMode>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply { text = "ResQRide pilot"; textSize = 22f })
        root.addView(TextView(this).apply {
            text = "Data-collection build. NOT a working safety device — do not rely on it."
            setPadding(0, pad / 2, 0, pad)
        })

        root.addView(TextView(this).apply { text = "Rider ID" })
        riderInput = EditText(this).apply { hint = "e.g. anil-01" }
        root.addView(riderInput)

        root.addView(TextView(this).apply { text = "Phone carried as"; setPadding(0, pad, 0, 0) })
        carryGroup = RadioGroup(this)
        listOf(CarryMode.MOUNTED, CarryMode.POCKET, CarryMode.BAG).forEach { mode ->
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = mode.wireValue
            }
            carryGroup.addView(button)
            carryByButtonId[button.id] = mode
            if (mode == CarryMode.POCKET) button.isChecked = true // realistic default
        }
        root.addView(carryGroup)

        root.addView(Button(this).apply { text = "Start monitoring"; setOnClickListener { startMonitoring() } })
        root.addView(Button(this).apply { text = "Stop monitoring"; setOnClickListener { stopMonitoring() } })
        root.addView(Button(this).apply { text = "Share logs (WhatsApp / email / Drive)"; setOnClickListener { shareLogs() } })
        root.addView(Button(this).apply { text = "Upload to server (advanced)"; setOnClickListener { uploadLogs() } })

        status = TextView(this).apply { setPadding(0, pad, 0, 0) }
        root.addView(status)

        setContentView(ScrollView(this).apply { addView(root) })
        requestNeededPermissions()
    }

    private fun selectedCarry(): CarryMode =
        carryByButtonId[carryGroup.checkedRadioButtonId] ?: CarryMode.UNKNOWN

    private fun startMonitoring() {
        val rider = riderInput.text.toString().trim().ifEmpty { "unknown" }
        val intent = Intent(this, CrashDetectionService::class.java).apply {
            putExtra(CrashDetectionService.EXTRA_RIDER_ID, rider)
            putExtra(CrashDetectionService.EXTRA_CARRY_MODE, selectedCarry().wireValue)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        status.text = "Monitoring started for $rider (${selectedCarry().wireValue}).\n" +
            "Keep the app allowed to run in the background (disable battery optimization)."
    }

    private fun stopMonitoring() {
        stopService(Intent(this, CrashDetectionService::class.java))
        status.text = "Monitoring stopped. You can upload logs now."
    }

    private fun uploadLogs() {
        status.text = "Uploading…"
        LogUploader(applicationContext, BASE_URL).uploadPending { count ->
            runOnUiThread { status.text = "Uploaded $count log file(s) to $BASE_URL" }
        }
    }

    /**
     * Zips all recorded logs and opens the Android share sheet so the rider can send
     * them via WhatsApp / Gmail / Drive — no server or Wi-Fi setup needed. Best done
     * after Stop, so no file is mid-write.
     */
    private fun shareLogs() {
        val logsDir = File(filesDir, "resqride_logs")
        val csvs = logsDir.listFiles { f -> f.name.endsWith(".csv") }?.toList().orEmpty()
        if (csvs.isEmpty()) {
            status.text = "No logs to share yet — record a ride first."
            return
        }

        val zip = File(cacheDir, "resqride-logs-${System.currentTimeMillis()}.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { zos ->
            for (csv in csvs) {
                zos.putNextEntry(ZipEntry(csv.name))
                csv.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }

        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", zip)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ResQRide ride logs (${csvs.size} file(s))")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(share, "Share ride logs"))
        status.text = "Sharing ${csvs.size} log file(s)…"
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    companion object {
        // Point this at your dev machine's LAN IP (a phone can't reach localhost).
        // The Android emulator can use http://10.0.2.2:8010 to reach the host's 8010.
        private const val BASE_URL = "http://10.0.2.2:8010"
    }
}
