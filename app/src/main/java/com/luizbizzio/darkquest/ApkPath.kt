package com.luizbizzio.darkquest

/** Source paths are supplied by PackageManager, but must remain shell-safe. */
internal object ApkPath {
    private val safe = Regex("/[A-Za-z0-9_./=+~\\-]+\\.apk")
    fun helperCommand(path: String): String {
        require(safe.matches(path) && path.split('/').none { it == ".." || it == "." }) {
            "Unexpected APK path format"
        }
        // Absolute path prevents tilde expansion; no shell metacharacters are accepted.
        return "CLASSPATH=" + path + " app_process /system/bin " + DisplayPowerHelper::class.java.name
    }
}
