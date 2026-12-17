package com.luizbizzio.darkquest

import android.content.Context

/** Delay before the displays turn off, in minutes (0 = immediately). Audio is never touched. */
internal object DisplayDelay {
    val options = listOf(0, 15, 30, 45, 60, 90, 120)
    private fun prefs(c: Context) = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
    fun minutes(c: Context): Int = prefs(c).getInt("delay_minutes", 0).takeIf { it in options } ?: 0
    fun set(c: Context, minutes: Int) { prefs(c).edit().putInt("delay_minutes", minutes).apply() }
    fun label(c: Context, minutes: Int = minutes(c)): String =
        if (minutes == 0) c.getString(R.string.timer_off) else c.getString(R.string.timer_minutes, minutes)
}
