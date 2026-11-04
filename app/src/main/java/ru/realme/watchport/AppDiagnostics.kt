package ru.realme.watchport

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Optional, app-private diagnostic log that the user can explicitly share. */
internal object AppDiagnostics {
    const val SUPPORT_EMAIL = "zm2105@gmail.com"
    private const val PREFERENCES = "watchfaces_settings"
    private const val ENABLED_KEY = "diagnostics_enabled"
    private const val FILE_NAME = "diagnostics.log"
    private const val MAX_LOG_BYTES = 2L * 1024L * 1024L
    private val lock = Any()
    private val macAddress = Regex("(?i)\\b(?:[0-9a-f]{2}:){5}[0-9a-f]{2}\\b")

    fun isEnabled(context: Context): Boolean = preferences(context).getBoolean(ENABLED_KEY, false)

    fun hasLog(context: Context): Boolean {
        val file = File(context.filesDir, FILE_NAME)
        return file.isFile && file.length() > 0L
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        if (!enabled) {
            info(context, "Diagnostics", "Diagnostic logging disabled")
            preferences(context).edit().putBoolean(ENABLED_KEY, false).apply()
            return
        }
        preferences(context).edit().putBoolean(ENABLED_KEY, true).apply()
        info(
            context,
            "Diagnostics",
            "Diagnostic logging enabled; app=${appVersion(context)}; " +
                "android=${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}); " +
                "device=${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    fun info(context: Context, tag: String, message: String) = write(context, Log.INFO, "I", tag, message, null)

    fun warn(context: Context, tag: String, message: String) = write(context, Log.WARN, "W", tag, message, null)

    fun error(context: Context, tag: String, message: String, error: Throwable? = null) =
        write(context, Log.ERROR, "E", tag, message, error)

    fun createExportFile(context: Context): File? {
        val source = File(context.filesDir, FILE_NAME)
        if (!source.isFile || source.length() == 0L) return null
        val exportDirectory = File(context.cacheDir, "exports")
        if (!exportDirectory.exists() && !exportDirectory.mkdirs()) return null
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val destination = File(exportDirectory, "Realme-Faces-diagnostics-$timestamp.txt")
        return try {
            source.copyTo(destination, overwrite = true)
            destination
        } catch (_: Exception) {
            null
        }
    }

    private fun write(context: Context, priority: Int, level: String, tag: String, message: String, error: Throwable?) {
        if (!isEnabled(context)) return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSSZ", Locale.ROOT).format(Date())
        val safeMessage = macAddress.replace(message, "<redacted-address>")
        val throwableText = error?.let { "\n${Log.getStackTraceString(it)}" }.orEmpty()
        val line = "$timestamp $level/$tag: $safeMessage$throwableText\n"
        synchronized(lock) {
            try {
                val file = File(context.filesDir, FILE_NAME)
                if (!file.exists() || file.length() == 0L) {
                    file.writeText("# Realme Faces diagnostic log\n", Charsets.UTF_8)
                } else if (file.length() + line.toByteArray(Charsets.UTF_8).size > MAX_LOG_BYTES) {
                    file.writeText("# Realme Faces diagnostic log (older entries trimmed)\n", Charsets.UTF_8)
                }
                file.appendText(line, Charsets.UTF_8)
            } catch (_: Exception) {
                // Diagnostics must never interrupt Bluetooth or UI operations.
            }
        }
        Log.println(priority, tag, safeMessage)
        error?.let { Log.println(priority, tag, Log.getStackTraceString(it)) }
    }

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    private fun appVersion(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unknown"
}
