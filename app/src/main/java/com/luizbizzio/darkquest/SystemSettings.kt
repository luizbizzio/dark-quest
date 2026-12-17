package com.luizbizzio.darkquest

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings

/**
 * Horizon OS routes the generic Settings.ACTION_* intents to its own Settings app, which hides
 * Developer options / Wireless debugging. Explicit components of AOSP Settings bypass that.
 */
internal object SystemSettings {
    private const val AOSP = "com.android.settings"
    private const val HIGHLIGHT = ":settings:fragment_args_key"

    private val developerOptions = ComponentName(AOSP, "$AOSP.Settings\$DevelopmentSettingsDashboardActivity")

    private fun candidates(): List<Intent> = listOf(
        // Android 12+: Developer options handles the Wireless debugging quick-settings tile's long press
        // (QS_TILE_PREFERENCES) by opening the Wireless debugging screen directly.
        Intent("android.service.quicksettings.action.QS_TILE_PREFERENCES").setComponent(developerOptions)
            .putExtra(Intent.EXTRA_COMPONENT_NAME,
                ComponentName(AOSP, "$AOSP.development.qstile.DevelopmentTiles\$WirelessDebugging")),
        // Older builds: Developer options with Wireless debugging highlighted.
        // No generic ACTION_* fallback: Horizon OS would send it to the Meta settings instead.
        Intent().setComponent(developerOptions).putExtra(HIGHLIGHT, "toggle_adb_wireless"),
    )

    /** Android developer options: turned on in Android Settings > About by tapping Build number 7 times. */
    fun developerOptionsOn(c: Context): Boolean =
        Settings.Global.getInt(c.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    /** Opens Wireless debugging (or, failing that, Android developer options). False if nothing opened. */
    fun openWirelessDebugging(c: Context): Boolean {
        if (!developerOptionsOn(c)) return false
        for (intent in candidates()) {
            try {
                c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    /**
     * Horizon OS refuses (SecurityException) or redirects every direct launch of Android Settings from an app.
     * Its app info page, addressed to com.android.settings so Horizon OS cannot take the intent, has an Open button
     * the system launches for the user (same approach as Lightning Launcher).
     */
    fun openAndroidSettings(c: Context): Boolean = try {
        c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$AOSP"))
            .setPackage(AOSP).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        true
    } catch (e: Exception) {
        SessionLog.add(c, "Android Settings app info failed: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(160)}")
        false
    }

    fun openWifi(c: Context) {
        runCatching { c.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Android only runs wireless debugging while connected to a Wi-Fi network (internet not required). */
    @Suppress("DEPRECATION")
    fun wifiConnected(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }
}
