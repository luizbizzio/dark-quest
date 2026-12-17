package com.luizbizzio.darkquest

import android.content.Context
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small local event log (no network). Shown only when the user copies diagnostics. */
internal object SessionLog {
    private fun prefs(context: Context) = context.getSharedPreferences("session_log", Context.MODE_PRIVATE)
    fun read(context: Context): String = prefs(context).getString("log", "") ?: ""

    @Synchronized fun add(context: Context, message: String) {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val updated = (read(context) + "\n" + time + "  " + message).trim().lines().takeLast(120).joinToString("\n")
        prefs(context).edit().putString("log", updated).apply()
    }

    /** Log plus the facts needed to understand it. Contains no keys, codes or network addresses. */
    fun report(context: Context): String {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        val p = LocalAdb.connectionPrefs(context)
        return buildString {
            appendLine("DarkQuest $version; language: ${Language.current(context).ifEmpty { "auto" }} -> ${Language.wrap(context).resources.configuration.locales[0].toLanguageTag()}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), build ${Build.DISPLAY}")
            appendLine("Wi-Fi: ${SystemSettings.wifiConnected(context)}; paired: ${p.getBoolean("authorized", false)}; " +
                "reconnect permission: ${LocalAdb.hasRestorePermission(context)}; grant attempts: ${p.getInt("restore_grant_attempts", 0)}")
            appendLine("Session running: ${AudioSessionService.running}; last error: ${AudioSessionService.lastError ?: "-"}")
            appendLine("---")
            append(read(context).ifBlank { "(empty)" })
        }
    }
}
