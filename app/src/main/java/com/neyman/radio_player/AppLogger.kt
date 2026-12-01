package com.neyman.radio_player

import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.File
import java.io.FileWriter
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val LOG_FILE_NAME = "radio_debug.log"
    private const val MAX_LOG_SIZE_BYTES = 1500 * 1024L
    private val lock = Any()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun isEnabled(context: Context): Boolean {
        return try {
            val prefs = context.getSharedPreferences("radio_prefs", Context.MODE_PRIVATE)
            prefs.getBoolean("logging_enabled", false)
        } catch (e: Exception) {
            false
        }
    }

    fun log(context: Context, tag: String, message: String) {
        if (!isEnabled(context)) return
        synchronized(lock) {
            try {
                val file = File(context.filesDir, LOG_FILE_NAME)
                if (file.exists() && file.length() > MAX_LOG_SIZE_BYTES) {
                    val lines = file.readLines(Charsets.UTF_8)
                    val keepFrom = (lines.size / 2).coerceAtLeast(0)
                    file.writeText(lines.drop(keepFrom).joinToString("\n") + "\n", Charsets.UTF_8)
                }
                val timestamp = timeFormat.format(Date())
                FileWriter(file, true).use { fw ->
                    fw.append("[$timestamp] [$tag] $message\n")
                }
            } catch (_: Exception) {
            }
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            try {
                val file = File(context.filesDir, LOG_FILE_NAME)
                if (file.exists()) {
                    file.delete()
                }
            } catch (_: Exception) {
            }
        }
        try {
            Runtime.getRuntime().exec("logcat -c")
        } catch (_: Exception) {
        }
    }

    fun hasLogs(context: Context): Boolean {
        synchronized(lock) {
            val file = File(context.filesDir, LOG_FILE_NAME)
            return file.exists() && file.length() > 0L
        }
    }

    fun buildExportContent(context: Context): String {
        val sb = StringBuilder()
        val versionName = UpdateManager.getCurrentVersionName(context)
        sb.append("=== Radio Player Debug Log ===\n")
        sb.append("App Version: ").append(versionName).append("\n")
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Device: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n")
        sb.append("Exported: ").append(timeFormat.format(Date())).append("\n")
        sb.append("==============================\n\n")

        synchronized(lock) {
            val file = File(context.filesDir, LOG_FILE_NAME)
            if (file.exists() && file.length() > 0L) {
                try {
                    sb.append(file.readText(Charsets.UTF_8))
                } catch (_: Exception) {
                }
            }
        }

        if (isEnabled(context)) {
            try {
                val pid = android.os.Process.myPid()
                val process = Runtime.getRuntime().exec("logcat -d -t 300 --pid=$pid")
                val reader = BufferedReader(InputStreamReader(process.inputStream))
                val lc = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    lc.append(line).append("\n")
                }
                if (lc.isNotEmpty()) {
                    sb.append("\n--- System Logcat (PID ").append(pid).append(") ---\n")
                    sb.append(lc)
                }
            } catch (_: Exception) {
            }
        }

        return sb.toString()
    }
}
