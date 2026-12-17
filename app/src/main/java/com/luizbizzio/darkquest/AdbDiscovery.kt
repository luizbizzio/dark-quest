package com.luizbizzio.darkquest

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import io.github.muntashirakon.adb.android.AdbMdns
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

/** Discover only services advertised on this device. Never connect to a remote host. */
@Suppress("DEPRECATION")
internal object AdbDiscovery {
    fun port(c: Context, pairing: Boolean, timeoutSeconds: Long = 8L): Int? {
        val first = runCatching { discover(c, pairing, timeoutSeconds) }.getOrNull()
        if (first != null) return first
        SessionLog.add(c, "Direct NSD did not find local ADB; trying library discovery.")
        val result = AtomicInteger(-1)
        val done = CountDownLatch(1)
        val type = if (pairing) AdbMdns.SERVICE_TYPE_TLS_PAIRING else AdbMdns.SERVICE_TYPE_TLS_CONNECT
        val mdns = AdbMdns(c.applicationContext, type) { host, port ->
            if (host != null && port in 1..65535) { result.set(port); done.countDown() }
        }
        try {
            mdns.start()
            done.await(timeoutSeconds, TimeUnit.SECONDS)
        } finally { runCatching { mdns.stop() } }
        return result.get().takeIf { it in 1..65535 }
    }

    private fun discover(c: Context, pairing: Boolean, timeoutSeconds: Long): Int? {
        val type = if (pairing) "_adb-tls-pairing._tcp" else "_adb-tls-connect._tcp"
        val nsd = c.getSystemService(NsdManager::class.java)
        val local = Collections.list(NetworkInterface.getNetworkInterfaces())
            .flatMap { Collections.list(it.inetAddresses) }.toSet()
        val found = AtomicInteger(-1)
        val done = CountDownLatch(1)
        val active = AtomicBoolean(true)
        val lock = c.applicationContext.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("DarkQuest:adb-discovery")
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                SessionLog.add(c, "NSD start failed: " + errorCode); done.countDown()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!active.get()) return
                runCatching {
                    nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            if (active.get() && local.any { it.address.contentEquals(info.host?.address ?: byteArrayOf()) } && info.port in 1..65535) {
                                if (found.compareAndSet(-1, info.port)) done.countDown()
                            }
                        }
                    })
                }
            }
        }
        try {
            lock?.setReferenceCounted(false)
            lock?.acquire()
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
            done.await(timeoutSeconds, TimeUnit.SECONDS)
            return found.get().takeIf { it in 1..65535 }
        } finally {
            active.set(false)
            runCatching { nsd.stopServiceDiscovery(listener) }
            runCatching { if (lock?.isHeld == true) lock.release() }
        }
    }
}
