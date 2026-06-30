package com.resqride.sdk.network

import android.content.Context
import android.os.Build
import com.resqride.sdk.sensors.SensorLogger
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Uploads completed sensor-log files to the backend (POST /api/logs), tagging each
 * with the rider id / carry mode / session id recovered from its filename. Files
 * are deleted only after a successful upload; on failure the upload stops and
 * retries next time, so nothing is lost in a dead zone and storage is freed once
 * delivery is confirmed.
 *
 * Intended to run when monitoring is stopped (end of shift) so no file is mid-write;
 * as a safety net, files modified in the last couple of seconds are skipped.
 */
class LogUploader(
    context: Context,
    private val baseUrl: String,
    private val executor: Executor = Executors.newSingleThreadExecutor(),
) {
    private val dir = File(context.filesDir, "resqride_logs")
    private val deviceModel: String = Build.MODEL

    /** Uploads all pending logs off the calling thread; reports how many were sent. */
    fun uploadPending(onDone: (uploaded: Int) -> Unit = {}) {
        executor.execute { onDone(uploadAll()) }
    }

    private fun uploadAll(): Int {
        val files = dir.listFiles { f -> f.name.endsWith(".csv") }
            ?.sortedBy { it.lastModified() } ?: return 0
        var uploaded = 0
        for (file in files) {
            if (System.currentTimeMillis() - file.lastModified() < 2_000) continue // may be mid-write
            val meta = SensorLogger.metaFromFileName(file.name) ?: continue
            if (postFile(file, meta)) {
                file.delete()
                uploaded++
            } else {
                break // offline / server down — keep the rest queued, preserve order
            }
        }
        return uploaded
    }

    private fun postFile(file: File, meta: SensorLogger.FileMeta): Boolean {
        return try {
            multipartPost(
                urlStr = "$baseUrl/api/logs",
                fields = mapOf(
                    "rider_id" to meta.riderId,
                    "carry_mode" to meta.carryMode.wireValue,
                    "session_id" to meta.sessionId,
                    "device_model" to deviceModel,
                ),
                fileField = "file",
                file = file,
            )
        } catch (e: IOException) {
            false
        }
    }

    private fun multipartPost(
        urlStr: String,
        fields: Map<String, String>,
        fileField: String,
        file: File,
    ): Boolean {
        val boundary = "----resqride${System.currentTimeMillis()}"
        val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }

        val head = buildString {
            for ((k, v) in fields) {
                append("--$boundary\r\n")
                append("Content-Disposition: form-data; name=\"$k\"\r\n\r\n")
                append("$v\r\n")
            }
            append("--$boundary\r\n")
            append("Content-Disposition: form-data; name=\"$fileField\"; filename=\"${file.name}\"\r\n")
            append("Content-Type: text/csv\r\n\r\n")
        }
        val tail = "\r\n--$boundary--\r\n"

        connection.outputStream.use { out ->
            out.write(head.toByteArray())
            file.inputStream().use { it.copyTo(out) }
            out.write(tail.toByteArray())
            out.flush()
        }

        val ok = connection.responseCode in 200..299
        connection.disconnect()
        return ok
    }
}
