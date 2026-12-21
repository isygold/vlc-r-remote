package com.example.vlc_r

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Best-effort discovery of a VLC HTTP interface on the phone's local Wi-Fi or
 * hotspot subnet. Scans the local /24 of each private IPv4 interface for
 * VLC's /requests/status.json endpoint.
 */
object VlcDiscovery {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun findVlcHost(port: Int, callback: (String?) -> Unit) {
        Thread {
            val found = scan(port)
            mainHandler.post { callback(found) }
        }.start()
    }

    fun localIpv4(): String? {
        for ((ip, _) in localSubnets()) {
            if (ip.isNotEmpty()) return ip
        }
        return null
    }

    private fun scan(port: Int): String? {
        val candidates = candidateIps()
        if (candidates.isEmpty()) return null

        val client = OkHttpClient.Builder()
            .connectTimeout(500, TimeUnit.MILLISECONDS)
            .readTimeout(700, TimeUnit.MILLISECONDS)
            .callTimeout(1000, TimeUnit.MILLISECONDS)
            .build()

        val executor = Executors.newFixedThreadPool(48)
        val found = AtomicReference<String?>(null)
        val latch = CountDownLatch(candidates.size)

        for (ip in candidates) {
            executor.execute {
                try {
                    if (found.get() == null) {
                        val request = Request.Builder()
                            .url("http://$ip:$port/requests/status.json")
                            .build()
                        client.newCall(request).execute().use { response ->
                            if (response.isSuccessful) {
                                val body = response.body?.string() ?: ""
                                if (body.contains("\"state\"") || body.contains("volume")) {
                                    found.compareAndSet(null, ip)
                                }
                            } else if (response.code == 401) {
                                // VLC's HTTP interface is password-protected.
                                found.compareAndSet(null, ip)
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    latch.countDown()
                }
            }
        }

        try {
            latch.await(8, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
        }
        executor.shutdownNow()
        return found.get()
    }

    private fun localSubnets(): List<Pair<String, Inet4Address>> {
        val result = ArrayList<Pair<String, Inet4Address>>()
        val interfaces = try {
            Collections.list(NetworkInterface.getNetworkInterfaces())
        } catch (_: Exception) {
            return result
        }

        for (iface in interfaces) {
            try {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                if (name.startsWith("rmnet") || name.startsWith("ccmni") ||
                    name.startsWith("pdp") || name.startsWith("wwan") ||
                    name.startsWith("dummy") || name.startsWith("tun")
                ) {
                    continue
                }
                for (addr in Collections.list(iface.inetAddresses)) {
                    val v4 = addr as? Inet4Address ?: continue
                    if (v4.isLoopbackAddress || !v4.isSiteLocalAddress) continue
                    result.add(v4.hostAddress.orEmpty() to v4)
                }
            } catch (_: Exception) {
            }
        }
        return result
    }

    private fun candidateIps(): List<String> {
        val result = LinkedHashSet<String>()
        for ((_, v4) in localSubnets()) {
            val ip = ipToInt(v4.address)
            val mask = (-1) shl 8 // /24 subnet
            val network = ip and mask
            val broadcast = network or mask.inv()
            var cur = network + 1
            while (cur < broadcast) {
                if (cur != ip) result.add(intToIp(cur))
                cur++
            }
        }
        return result.toList()
    }

    private fun ipToInt(bytes: ByteArray): Int {
        if (bytes.size < 4) return 0
        return ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
    }

    private fun intToIp(value: Int): String {
        return "${(value ushr 24) and 0xFF}.${(value ushr 16) and 0xFF}." +
            "${(value ushr 8) and 0xFF}.${value and 0xFF}"
    }
}
