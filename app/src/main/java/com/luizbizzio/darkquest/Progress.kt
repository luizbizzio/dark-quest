package com.luizbizzio.darkquest

/** Current step of a background ADB operation, shown by the UI (0 = none). */
internal object Progress {
    @Volatile var phase: Int = 0
}
