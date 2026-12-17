package com.luizbizzio.darkquest

import android.content.Context
import android.os.Build
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Base64
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors

/** The headset no longer accepts DarkQuest's key: the user must pair again. */
internal class PairingLostException(message: String) : Exception(message)

/** Authenticated ADB restricted to localhost. */
internal class LocalAdb private constructor(c: Context) : AbsAdbConnectionManager() {
    private val app: Context = c.applicationContext
    /** Strings in the language chosen in the app (or the headset language). */
    private fun str(id: Int): String = Language.wrap(app).getString(id)
    /** Whether `cmd display power-off` exists; checked once per process. */
    @Volatile private var displayCommand: Boolean? = null
    private val key: PrivateKey
    private val cert: Certificate
    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(15, TimeUnit.SECONDS)
        val p = c.getSharedPreferences("adb_identity", Context.MODE_PRIVATE)
        val savedCert = p.getString("cert", null)
        // "key_enc": wrapped by the Keystore. "key": plain text from earlier versions, migrated below.
        val pkcs8: ByteArray? = runCatching {
            p.getString("key_enc", null)?.let { KeyVault.open(Base64.decode(it, Base64.NO_WRAP)) }
                ?: p.getString("key", null)?.let { Base64.decode(it, Base64.NO_WRAP) }
        }.getOrNull()
        /** Encrypted when the Keystore works; plain text only as a fallback so the app never breaks. */
        fun store(edit: android.content.SharedPreferences.Editor, encoded: ByteArray) {
            val sealed = runCatching { KeyVault.seal(encoded) }.getOrNull()
            if (sealed != null) edit.putString("key_enc", Base64.encodeToString(sealed, Base64.NO_WRAP)).remove("key")
            else edit.putString("key", Base64.encodeToString(encoded, Base64.NO_WRAP)).remove("key_enc")
        }
        if (pkcs8 != null && savedCert != null) {
            key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
            cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(Base64.decode(savedCert, Base64.NO_WRAP)))
            if (p.contains("key")) check(p.edit().also { store(it, pkcs8) }.commit())  // upgrade: encrypt the old plain-text key
        } else {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val now = System.currentTimeMillis()
            val name = X500Name("CN=DarkQuest")
            val serial = BigInteger(128, SecureRandom()).add(BigInteger.ONE)
            val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(BouncyCastleProvider()).build(pair.private)
            val encoded = JcaX509v3CertificateBuilder(name, serial, Date(now - 60_000),
                Date(now + 315_360_000_000L), name, pair.public).build(signer).encoded
            key = pair.private
            cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(encoded))
            check(p.edit().also { store(it, key.encoded) }
                .putString("cert", Base64.encodeToString(cert.encoded, Base64.NO_WRAP)).commit())
        }
    }
    override fun getPrivateKey(): PrivateKey = key
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "DarkQuest"

    private fun connectLocal(port: Int) {
        require(port in 1..65535)
        if (isConnected) disconnect()
        check(connect("127.0.0.1", port)) { str(R.string.err_connect_failed) }
    }
    private fun pairLocal(port: Int, code: String) {
        require(port in 1..65535 && code.matches(Regex("[0-9]{6}")))
        check(pair("127.0.0.1", port, code)) { str(R.string.err_pairing_rejected) }
    }
    fun connectAuto(c: Context) {
        if (isConnected) disconnect()
        val p = connectionPrefs(c)
        if (!SystemSettings.wifiConnected(c)) error(str(R.string.msg_no_wifi))
        // Only ever turn wireless debugging ON (e.g. after a reboot). It is never turned off,
        // so other apps that use it keep working.
        if (hasRestorePermission(c) && Settings.Global.getInt(c.contentResolver, ADB_WIFI, 0) == 0) {
            Progress.phase = R.string.phase_enabling
            runCatching { Settings.Global.putInt(c.contentResolver, ADB_WIFI, 1) }
                .onSuccess { SessionLog.add(c, "Wireless debugging turned on.") }
        }
        Progress.phase = R.string.phase_connecting
        // Try the previously verified port first, then discover the new port if needed.
        val candidates = linkedSetOf<Int>()
        val last = p.getInt("last_port", -1)
        if (last in 1..65535) candidates.add(last)
        var failure: Exception? = null
        var pairingLost = false
        fun tryPort(port: Int): Boolean {
            try {
                connectLocal(port)
                val id = shell("id")
                check(id.contains("uid=2000(shell)")) { str(R.string.err_not_shell) }
                p.edit().putInt("last_port", port).putBoolean("authorized", true).apply()
                // Ask for the reconnect permission until granted (a few attempts, in case of a transient failure).
                val attempts = p.getInt("restore_grant_attempts", 0)
                if (!hasRestorePermission(c) && attempts < MAX_GRANT_ATTEMPTS) {
                    p.edit().putInt("restore_grant_attempts", attempts + 1).apply()
                    runCatching { enableRestore(c) }
                        .onSuccess { SessionLog.add(c, "Automatic reconnect permission granted.") }
                        .onFailure { SessionLog.add(c, "Automatic reconnect permission unavailable (attempt ${attempts + 1}): " + it.message.orEmpty()) }
                }
                return true
            } catch (e: Exception) {
                if (generateSequence(e as Throwable) { it.cause }.any { it is AdbPairingRequiredException }) pairingLost = true
                failure = e
                SessionLog.add(c, "Port $port failed: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(120)}")
                runCatching { disconnect() }
                return false
            }
        }
        for (port in candidates) if (tryPort(port)) return
        if (!pairingLost) {
            Progress.phase = R.string.phase_searching
            val discovered = AdbDiscovery.port(c, false)
            if (discovered != null) {
                Progress.phase = R.string.phase_connecting
                if (tryPort(discovered)) return
            }
        }
        if (pairingLost) {
            // The service is running but rejects our key: the pairing was revoked. Show setup again.
            p.edit().putBoolean("authorized", false).remove("last_port").apply()
            SessionLog.add(c, "Pairing revoked by the headset.")
            throw PairingLostException(str(R.string.pairing_lost))
        }
        throw failure ?: IllegalStateException(str(
            if (hasRestorePermission(c)) R.string.err_no_service_toggle else R.string.err_no_service))
    }

    fun pairAuto(c: Context, code: String) {
        if (!SystemSettings.wifiConnected(c)) error(str(R.string.msg_no_wifi))
        Progress.phase = R.string.phase_pairing
        val port = AdbDiscovery.port(c, true)
            ?: error(str(R.string.err_no_pairing_service))
        pairLocal(port, code)
        connectionPrefs(c).edit().putBoolean("authorized", true).putInt("restore_grant_attempts", 0).apply()
        SessionLog.add(c, "Paired on port $port.")
    }

    /** Grants DarkQuest WRITE_SECURE_SETTINGS so it can turn wireless debugging on after a reboot. */
    private fun enableRestore(c: Context) {
        check(isConnected)
        val name = c.packageName
        require(name.matches(Regex("[a-z][a-z0-9_.]*")))
        shell("pm grant $name $SECURE_SETTINGS")
        check(hasRestorePermission(c)) { "Horizon OS did not grant the permission." }
    }

    // A final marker avoids relying on EOF behavior of different ADB implementations.
    private fun shell(command: String): String {
        check(isConnected) { "ADB disconnected" }
        val marker = "__DARKQUEST_DONE__"
        val output = StringBuilder()
        openStream("shell:(" + command + ") 2>&1; echo; echo " + marker).use { stream ->
            val reader = stream.openInputStream().bufferedReader()
            while (true) {
                val line = reader.readLine() ?: error("ADB closed before completion")
                if (line.trim() == marker) break
                if (output.length < 24_000) output.append(line).append('\n')
            }
        }
        return output.toString().trim()
    }
    private fun helper(c: Context): String = ApkPath.helperCommand(c.applicationInfo.sourceDir)
    private fun hasDisplayCommand(): Boolean = displayCommand ?: shell("cmd display help").let {
        (it.contains("power-off") && it.contains("power-on")).also { found -> displayCommand = found }
    }
    fun screenOff(c: Context) {
        val result = if (hasDisplayCommand()) {
            shell("cmd display power-on 0 && cmd display power-off 0 && echo OFF_REQUEST_OK")
        } else {
            val command = helper(c)
            val probe = shell(command + " probe")
            check(probe.lineSequence().any { it.trim() == "PROBE_OK" }) { str(R.string.err_display_api) }
            shell(command + " off")
        }
        check(result.lineSequence().any { it.trim() == "OFF_REQUEST_OK" }) { str(R.string.err_display_rejected) }
    }
    fun restore(c: Context): String {
        return if (hasDisplayCommand()) shell("cmd display power-on 0 && echo RESTORE_REQUEST_OK")
        else shell(helper(c) + " on")
    }
    companion object {
        private const val ADB_WIFI = "adb_wifi_enabled"
        private const val MAX_GRANT_ATTEMPTS = 5
        private const val SECURE_SETTINGS = "android.permission.WRITE_SECURE_SETTINGS"
        val worker = Executors.newSingleThreadExecutor()
        fun connectionPrefs(c: Context) = c.getSharedPreferences("adb_connection", Context.MODE_PRIVATE)
        /** True when DarkQuest may turn wireless debugging on by itself (permission granted at setup). */
        fun hasRestorePermission(c: Context) = c.checkSelfPermission(SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
        @Volatile private var instance: LocalAdb? = null
        @Synchronized fun get(c: Context): LocalAdb = instance ?: LocalAdb(c.applicationContext).also { instance = it }
    }
}
