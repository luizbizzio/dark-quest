package com.luizbizzio.darkquest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkPathTest {
    @Test fun randomizedAndroidPath() {
        val path = "/data/app/~~AbC-12_x==/com.luizbizzio.darkquest-XyZ_34==/base.apk"
        assertEquals("CLASSPATH=" + path + " app_process /system/bin com.luizbizzio.darkquest.DisplayPowerHelper", ApkPath.helperCommand(path))
    }

    @Test fun normalPath() {
        assertTrue(ApkPath.helperCommand("/data/app/com.luizbizzio.darkquest-1/base.apk").startsWith("CLASSPATH=/data/app/"))
    }

    @Test fun rejectsUnsafePaths() {
        for (path in listOf("relative.apk", "/data/app/a;id.apk", "/data/app/a' b.apk",
            "/data/app/a\n.apk", "/data/app/../base.apk", "/data/app/base.txt")) {
            assertTrue("Should reject: " + path, runCatching { ApkPath.helperCommand(path) }.isFailure)
        }
    }
}
