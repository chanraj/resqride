package com.resqride.sdk.sensors

import android.content.Context
import android.os.Build
import java.io.BufferedWriter
import java.io.File

/** Metadata describing one logging session — the labels that make the data usable. */
data class RideSession(
    val riderId: String,
    val carryMode: CarryMode,
    val deviceModel: String = Build.MODEL,
    val sessionId: String = System.currentTimeMillis().toString(),
)

/**
 * Continuously appends raw sensor samples to rotating CSV files in app-internal
 * storage, so pilot shifts generate the data the Phase-2 model needs — there is no
 * labeled crash dataset at project start, the pilot itself produces it
 * (docs/build-context.md section 5, cold-start data plan).
 *
 * The CSV header matches what the backend /api/replay tuner expects
 * (timestamp, accel_magnitude, tilt_angle, speed), so a captured shift log can be
 * replayed directly. The [RideSession] (rider id + carry mode + session id) is
 * encoded into each filename so files stay self-describing on the device and the
 * uploader can tag them correctly even across app restarts.
 *
 * Rolling buffer: each file holds up to [maxSamplesPerFile] rows and only the
 * newest [maxFiles] are kept, bounding storage on budget phones. Writes are
 * buffered and flushed every [flushEverySamples] to keep disk I/O (and battery
 * cost) low.
 */
class SensorLogger(
    context: Context,
    val session: RideSession,
    private val maxFiles: Int = 24,
    private val maxSamplesPerFile: Int = 16 * 60 * 30,  // ~30 min at ~16 Hz
    private val flushEverySamples: Int = 64,
) {
    private val dir: File = File(context.filesDir, "resqride_logs").apply { mkdirs() }
    private val startMs = System.currentTimeMillis()
    private var fileSeq = 0

    private var writer: BufferedWriter? = null
    private var currentFile: File? = null
    private var samplesInFile = 0
    private var samplesSinceFlush = 0

    @Synchronized
    fun log(accelMagnitude: Float, tilt: Float, speed: Float) {
        if (samplesInFile >= maxSamplesPerFile) closeCurrent()
        val w = writer ?: openNewFile()

        val tSeconds = (System.currentTimeMillis() - startMs) / 1000.0
        w.write("$tSeconds,$accelMagnitude,$tilt,$speed\n")
        samplesInFile++

        if (++samplesSinceFlush >= flushEverySamples) {
            w.flush()
            samplesSinceFlush = 0
        }
    }

    @Synchronized
    fun flush() {
        writer?.flush()
    }

    @Synchronized
    fun close() {
        closeCurrent()
    }

    /** Closed log files ready to upload (excludes the file currently being written). */
    @Synchronized
    fun completedFiles(): List<File> =
        dir.listFiles { f -> f.name.endsWith(".csv") && f != currentFile }
            ?.sortedBy { it.lastModified() } ?: emptyList()

    private fun closeCurrent() {
        writer?.let {
            it.flush()
            it.close()
        }
        writer = null
        currentFile = null
        samplesInFile = 0
        samplesSinceFlush = 0
    }

    private fun openNewFile(): BufferedWriter {
        val name = "ride-${sanitize(session.riderId)}-${session.carryMode.wireValue}-" +
            "${sanitize(session.sessionId)}-${fileSeq++}.csv"
        val file = File(dir, name)
        val w = file.bufferedWriter()
        w.write("timestamp,accel_magnitude,tilt_angle,speed\n")
        writer = w
        currentFile = file
        prune()
        return w
    }

    private fun prune() {
        val files = dir.listFiles { f -> f.name.endsWith(".csv") }
            ?.sortedBy { it.lastModified() } ?: return
        if (files.size > maxFiles) {
            files.take(files.size - maxFiles).forEach { it.delete() }
        }
    }

    /** Metadata recovered from a log filename written by this logger. */
    data class FileMeta(val riderId: String, val carryMode: CarryMode, val sessionId: String)

    companion object {
        // riderId / sessionId are sanitized to be dash-free so "-" can delimit fields.
        private fun sanitize(value: String): String =
            value.replace(Regex("[^A-Za-z0-9_]"), "_").take(40).ifEmpty { "unknown" }

        /** Parses the rider id / carry mode / session id back out of a log filename. */
        fun metaFromFileName(name: String): FileMeta? {
            val parts = name.removeSuffix(".csv").split("-")
            if (parts.size < 5 || parts[0] != "ride") return null
            return FileMeta(parts[1], CarryMode.fromWire(parts[2]), parts[3])
        }
    }
}
