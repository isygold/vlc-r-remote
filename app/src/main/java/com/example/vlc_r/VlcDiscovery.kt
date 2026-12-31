package com.example.vlc_r

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.SocketFactory

data class DiscoveryResult(
    val host: String,
    val requiresPassword: Boolean
)

enum class VlcHostStatus {
    REACHABLE,
    AUTH_REQUIRED,
    UNREACHABLE
}

/**
 * Best-effort discovery of VLC's HTTP interface on the phone's current
 * Wi-Fi / hotspot network.
 *
 * The phone's own Wi-Fi IPv4 address gives the subnet to scan, while the
 * current gateways, DNS servers and IPv6 prefix/gateway are tried first. This
 * covers the common hotspot case where the VLC computer itself is the gateway.
 * IPv6 cannot be subnet-scanned like IPv4, so localhost, the IPv6 gateway,
 * DNS servers and the prefix's ::1 address are probed directly.
 */
object VlcDiscovery {
    private val mainHandler = Handler(Looper.getMainLooper())

    private data class LocalV4(val ip: String, val prefixLength: Int)

    private data class NetworkSnapshot(
        val ipv4Hosts: List<String> = emptyList(),
        val ipv6Hosts: List<String> = emptyList(),
        val ipv6LinkLocal: List<String> = emptyList(),
        val ipv4Subnets: List<LocalV4> = emptyList(),
        val gateways: List<String> = emptyList(),
        val dnsServers: List<String> = emptyList()
    ) {
        val hasLanAddress: Boolean
            get() = ipv4Hosts.isNotEmpty() || ipv6Hosts.isNotEmpty() || ipv6LinkLocal.isNotEmpty()
    }

    fun findVlcHost(
        context: Context?,
        port: Int,
        password: String = "",
        callback: (DiscoveryResult?) -> Unit
    ) {
        val appContext = context?.applicationContext
        Thread {
            val snapshot = snapshot(appContext)
            val found = scan(appContext, snapshot, port, password)
            mainHandler.post { callback(found) }
        }.start()
    }

    fun probeHost(
        context: Context?,
        host: String,
        port: Int,
        password: String = "",
        callback: (VlcHostStatus) -> Unit
    ) {
        val appContext = context?.applicationContext
        Thread {
            val status = probe(appContext, host, port, password)
            mainHandler.post { callback(status) }
        }.start()
    }

    /** Human-readable list of the phone's current LAN IPv4/IPv6 addresses and gateway. */
    fun localNetworkSummary(context: Context?): String? {
        val snap = snapshot(context?.applicationContext)
        if (!snap.hasLanAddress && snap.gateways.isEmpty()) return null
        val parts = ArrayList<String>()
        if (snap.ipv4Hosts.isNotEmpty()) {
            parts.add("IPv4 " + snap.ipv4Hosts.distinct().joinToString(", "))
        }
        if (snap.ipv6Hosts.isNotEmpty()) {
            parts.add("IPv6 " + snap.ipv6Hosts.distinct().joinToString(", "))
        } else if (snap.ipv6LinkLocal.isNotEmpty()) {
            val addresses = snap.ipv6LinkLocal
                .distinct()
                .map { it.substringBefore('%') }
                .joinToString(", ")
            parts.add("IPv6 link-local $addresses")
        }
        if (snap.gateways.isNotEmpty()) {
            parts.add("gateway " + snap.gateways.distinct().joinToString(", "))
        }
        return parts.joinToString(" · ")
    }

    fun hasLanConnection(context: Context?): Boolean {
        return snapshot(context?.applicationContext).hasLanAddress
    }

    /** True when the host refers to this phone itself (including localhost). */
    fun isLocalAddress(host: String, context: Context? = null): Boolean {
        var h = host.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
            .substringBefore('/')
        if (h.startsWith("[")) {
            val end = h.indexOf(']')
            if (end > 0) h = h.substring(1, end)
        } else {
            val firstColon = h.indexOf(':')
            val lastColon = h.lastIndexOf(':')
            if (firstColon > 0 && firstColon == lastColon) {
                val port = h.substring(lastColon + 1).toIntOrNull()
                if (port != null) h = h.substring(0, firstColon)
            }
        }
        h = h.substringBefore('%')
        if (h.isEmpty()) return false
        if (h.equals("localhost", ignoreCase = true) || h == "127.0.0.1" || h == "::1") {
            return true
        }
        val snap = snapshot(context?.applicationContext)
        for (v in snap.ipv4Hosts) {
            if (v == h) return true
        }
        for (v in snap.ipv6Hosts) {
            if (v.equals(h, ignoreCase = true)) return true
        }
        for (v in snap.ipv6LinkLocal) {
            if (v.substringBefore('%').equals(h, ignoreCase = true)) return true
        }
        return false
    }

    /**
     * True/false when [host] is an IPv4 address and this phone has at least one
     * LAN IPv4 subnet; null when it cannot be determined (IPv6/hostname).
     */
    fun isHostInLocalSubnet(host: String, context: Context? = null): Boolean? {
        val target = parseIpv4Int(host.trim().substringBefore('%')) ?: return null
        val snap = snapshot(context?.applicationContext)
        if (snap.ipv4Subnets.isEmpty()) return null
        for (subnet in snap.ipv4Subnets) {
            val local = parseIpv4Int(subnet.ip) ?: continue
            val prefix = subnet.prefixLength
            if (prefix !in 1..32) continue
            val mask = if (prefix == 32) -1 else (-1) shl (32 - prefix)
            if ((target and mask) == (local and mask)) return true
        }
        return false
    }

    /** Used in error messages: this phone's LAN IPv4/prefix, gateway and IPv6 addresses. */
    fun localAddressSummary(context: Context? = null): String? {
        val snap = snapshot(context?.applicationContext)
        val parts = ArrayList<String>()
        if (snap.ipv4Hosts.isNotEmpty()) {
            val prefixes = snap.ipv4Subnets.associate { it.ip to it.prefixLength }
            val labels = snap.ipv4Hosts.distinct().map { ip ->
                val prefix = prefixes[ip]
                if (prefix != null && prefix in 1..32) "$ip/$prefix" else ip
            }
            parts.add("IPv4 " + labels.joinToString(", "))
        }
        if (snap.ipv6Hosts.isNotEmpty()) {
            parts.add("IPv6 " + snap.ipv6Hosts.distinct().joinToString(", "))
        } else if (snap.ipv6LinkLocal.isNotEmpty()) {
            val addresses = snap.ipv6LinkLocal
                .distinct()
                .map { it.substringBefore('%') }
                .joinToString(", ")
            parts.add("IPv6 link-local $addresses")
        }
        if (snap.gateways.isNotEmpty()) {
            parts.add("gateway " + snap.gateways.distinct().joinToString(", "))
        }
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    private fun parseIpv4Int(value: String): Int? {
        val parts = value.split('.')
        if (parts.size != 4) return null
        var result = 0
        for (part in parts) {
            val n = part.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            result = (result shl 8) or n
        }
        return result
    }

    /** Kept for compatibility: first LAN IPv4 address, or null. */
    fun localIpv4(): String? {
        return snapshot(null).ipv4Hosts.firstOrNull()
    }

    fun lanSocketFactory(context: Context?): SocketFactory? {
        val appContext = context?.applicationContext ?: return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return try {
            @Suppress("DEPRECATION")
            val all = cm.allNetworks
            val ordered = ArrayList<Network>()
            try {
                cm.activeNetwork?.let { ordered.add(it) }
            } catch (_: Exception) {
            }
            ordered.addAll(all)
            var factory: SocketFactory? = null
            for (network in ordered) {
                val caps = try {
                    cm.getNetworkCapabilities(network)
                } catch (_: Exception) {
                    null
                } ?: continue
                val isLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                if (isLan) {
                    factory = network.socketFactory
                    break
                }
            }
            factory
        } catch (_: Exception) {
            null
        }
    }

    private fun snapshot(context: Context?): NetworkSnapshot {
        val ipv4 = LinkedHashSet<String>()
        val ipv6 = LinkedHashSet<String>()
        val linkLocal6 = LinkedHashSet<String>()
        val subnets = LinkedHashMap<String, LocalV4>()
        val gateways = LinkedHashSet<String>()
        val dns = LinkedHashSet<String>()

        fun addIpv4(addr: InetAddress?, prefixLength: Int) {
            val v4 = addr as? Inet4Address ?: return
            if (!isLanIpv4(v4)) return
            val host = v4.hostAddress ?: return
            ipv4.add(host)
            if (!subnets.containsKey(host)) {
                subnets[host] = LocalV4(host, prefixLength)
            }
        }

        fun addIpv6(addr: InetAddress?) {
            val v6 = addr as? Inet6Address ?: return
            if (v6.isLoopbackAddress || v6.isMulticastAddress || v6.isAnyLocalAddress) return
            val host = v6.hostAddress ?: return
            if (v6.isLinkLocalAddress) {
                linkLocal6.add(host)
            } else {
                ipv6.add(host)
            }
        }

        fun candidateAddress(addr: InetAddress?): String? {
            return when (addr) {
                is Inet4Address -> if (isLanIpv4(addr)) addr.hostAddress else null
                is Inet6Address -> if (isUsableIpv6(addr)) addr.hostAddress else null
                else -> null
            }
        }

        if (context != null) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null) {
                try {
                    @Suppress("DEPRECATION")
                    val networks = cm.allNetworks
                    for (network in networks) {
                        val caps = try {
                            cm.getNetworkCapabilities(network)
                        } catch (_: Exception) {
                            null
                        }
                        val isLan = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
                            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
                        // Only inspect Wi-Fi/Ethernet networks. This avoids scanning
                        // carrier CGNAT subnets on mobile data, while still including
                        // Wi-Fi networks that have no internet (unvalidated).
                        if (!isLan) continue
                        val lp = try {
                            cm.getLinkProperties(network)
                        } catch (_: Exception) {
                            null
                        } ?: continue
                        for (la in lp.linkAddresses) {
                            val addr = la.address
                            if (addr is Inet4Address) {
                                addIpv4(addr, la.prefixLength)
                            } else {
                                addIpv6(addr)
                            }
                        }
                        for (route in lp.routes) {
                            val gw = route.gateway ?: continue
                            val candidate = candidateAddress(gw) ?: continue
                            gateways.add(candidate)
                        }
                        for (dnsAddr in lp.dnsServers) {
                            val candidate = candidateAddress(dnsAddr) ?: continue
                            dns.add(candidate)
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }

        // Also enumerate interfaces directly: this picks up hotspot AP interfaces
        // (ap0/swlan0/wlan1 etc.) that may not appear as a ConnectivityManager network.
        try {
            for (iface in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                try {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.lowercase()
                    if (isIgnoredInterface(name)) continue
                    for (ia in iface.interfaceAddresses) {
                        val addr = ia.address
                        if (addr is Inet4Address) {
                            addIpv4(addr, ia.networkPrefixLength.toInt())
                        }
                    }
                    for (addr in Collections.list(iface.inetAddresses)) {
                        if (addr is Inet6Address) addIpv6(addr)
                        if (addr is Inet4Address) addIpv4(addr, 24)
                    }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }

        return NetworkSnapshot(
            ipv4Hosts = ipv4.toList(),
            ipv6Hosts = ipv6.toList(),
            ipv6LinkLocal = linkLocal6.toList(),
            ipv4Subnets = subnets.values.toList(),
            gateways = gateways.toList(),
            dnsServers = dns.toList()
        )
    }

    private fun isIgnoredInterface(name: String): Boolean {
        val blocked = listOf(
            "rmnet", "ccmni", "pdp", "wwan", "radio", "tun", "tap",
            "dummy", "sit", "ip6tnl", "gre", "ipsec", "ppp", "lo"
        )
        for (prefix in blocked) {
            if (name.startsWith(prefix)) return true
        }
        return false
    }

    private fun isLanIpv4(addr: Inet4Address): Boolean {
        if (addr.isLoopbackAddress || addr.isAnyLocalAddress ||
            addr.isLinkLocalAddress || addr.isMulticastAddress
        ) {
            return false
        }
        if (addr.isSiteLocalAddress) return true
        val b = addr.address
        if (b.size != 4) return false
        val first = b[0].toInt() and 0xFF
        val second = b[1].toInt() and 0xFF
        // Carrier-grade NAT range 100.64.0.0/10, used by some routers/hotspots.
        return first == 100 && second in 64..127
    }

    private fun isUsableIpv6(addr: Inet6Address): Boolean {
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isMulticastAddress || addr.isAnyLocalAddress
        ) {
            return false
        }
        return true
    }

    private fun candidateHosts(snap: NetworkSnapshot): List<String> {
        val result = LinkedHashSet<String>()

        // 1. Useful when VLC is running on the phone itself.
        result.add("127.0.0.1")
        result.add("::1")

        // 2. Gateways and DNS servers. This is the key hotspot case: when the
        //    computer shares its hotspot, its address is the phone's gateway.
        for (gw in snap.gateways) result.add(gw)
        for (dnsHost in snap.dnsServers) result.add(dnsHost)

        // 3. Derive the usual router address (prefix::1) from the phone's IPv6 /64.
        for (v6 in snap.ipv6Hosts) {
            ipv6PrefixGatewayCandidate(v6)?.let { result.add(it) }
        }

        // 4. Every other address in the local IPv4 subnet(s).
        for (subnet in snap.ipv4Subnets) {
            addIpv4SubnetCandidates(result, subnet)
        }

        // The phone's own LAN address cannot be the remote VLC host; localhost
        // already covers VLC running on this phone.
        val local = LinkedHashSet<String>()
        local.addAll(snap.ipv4Hosts)
        local.addAll(snap.ipv6Hosts)
        result.removeAll(local)

        return result.toList()
    }

    private fun addIpv4SubnetCandidates(result: MutableSet<String>, subnet: LocalV4) {
        val bytes = try {
            InetAddress.getByName(subnet.ip).address
        } catch (_: Exception) {
            return
        }
        if (bytes.size != 4) return
        val ip = ipToInt(bytes)
        // Use the interface prefix when it is smaller than /24; never scan a
        // huge network (e.g. /16) — limit to the /24 around this phone.
        val prefix = subnet.prefixLength.coerceIn(24, 30)
        val mask = (-1) shl (32 - prefix)
        val network = ip and mask
        val broadcast = network or mask.inv()

        val priority = intArrayOf(network + 1, network + 2, network + 254, network + 100)
        for (p in priority) {
            if (p > network && p < broadcast && p != ip) result.add(intToIp(p))
        }

        var cur = network + 1
        while (cur < broadcast) {
            if (cur != ip) result.add(intToIp(cur))
            cur++
        }
    }

    private fun ipv6PrefixGatewayCandidate(host: String): String? {
        return try {
            val addr = InetAddress.getByName(host.substringBefore('%')) as? Inet6Address
                ?: return null
            val bytes = addr.address
            if (bytes.size != 16) return null
            val prefixBytes = ByteArray(16)
            System.arraycopy(bytes, 0, prefixBytes, 0, 8)
            prefixBytes[15] = 1
            val candidate = InetAddress.getByAddress(prefixBytes) as? Inet6Address
                ?: return null
            candidate.hostAddress?.substringBefore('%')
        } catch (_: Exception) {
            null
        }
    }

    private fun scan(
        context: Context?,
        snap: NetworkSnapshot,
        port: Int,
        password: String
    ): DiscoveryResult? {
        val candidates = candidateHosts(snap)
        if (candidates.isEmpty()) return null

        val client = buildClient(context, fast = true)
        val executor = Executors.newFixedThreadPool(minOf(64, candidates.size))
        val openHost = AtomicReference<DiscoveryResult?>(null)
        val authHost = AtomicReference<DiscoveryResult?>(null)
        val finished = CountDownLatch(1)
        val remaining = AtomicInteger(0)

        for (host in candidates) {
            remaining.incrementAndGet()
            try {
                executor.execute {
                    try {
                        if (openHost.get() == null) {
                            val status = probeWithClient(client, host, port, password)
                            when (status) {
                                VlcHostStatus.REACHABLE -> {
                                    if (openHost.compareAndSet(
                                            null,
                                            DiscoveryResult(host, requiresPassword = false)
                                        )
                                    ) {
                                        finished.countDown()
                                    }
                                }
                                VlcHostStatus.AUTH_REQUIRED -> {
                                    authHost.compareAndSet(
                                        null,
                                        DiscoveryResult(host, requiresPassword = true)
                                    )
                                }
                                VlcHostStatus.UNREACHABLE -> {
                                }
                            }
                        }
                    } finally {
                        if (remaining.decrementAndGet() == 0) {
                            finished.countDown()
                        }
                    }
                }
            } catch (_: Exception) {
                if (remaining.decrementAndGet() == 0) {
                    finished.countDown()
                }
            }
        }

        try {
            finished.await(8, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
        }
        client.dispatcher.cancelAll()
        executor.shutdownNow()
        try {
            client.dispatcher.executorService.shutdown()
        } catch (_: Exception) {
        }
        return openHost.get() ?: authHost.get()
    }

    private fun probe(
        context: Context?,
        host: String,
        port: Int,
        password: String
    ): VlcHostStatus {
        val client = buildClient(context, fast = false)
        return try {
            probeWithClient(client, host, port, password)
        } finally {
            try {
                client.dispatcher.executorService.shutdown()
            } catch (_: Exception) {
            }
        }
    }

    private fun probeWithClient(
        client: OkHttpClient,
        host: String,
        port: Int,
        password: String
    ): VlcHostStatus {
        val request = try {
            val builder = Request.Builder().url(statusUrl(host, port))
            if (password.isNotEmpty()) {
                builder.header("Authorization", Credentials.basic("", password))
            }
            builder.build()
        } catch (_: Exception) {
            return VlcHostStatus.UNREACHABLE
        }

        return try {
            client.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val body = response.body?.string() ?: ""
                        if (body.contains("\"state\"") || body.contains("\"volume\"")) {
                            VlcHostStatus.REACHABLE
                        } else {
                            VlcHostStatus.UNREACHABLE
                        }
                    }
                    response.code == 401 -> VlcHostStatus.AUTH_REQUIRED
                    else -> VlcHostStatus.UNREACHABLE
                }
            }
        } catch (_: Exception) {
            VlcHostStatus.UNREACHABLE
        }
    }

    private fun statusUrl(host: String, port: Int): String {
        val bracketed =
            if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        return "http://$bracketed:$port/requests/status.json"
    }

    private fun buildClient(context: Context?, fast: Boolean): OkHttpClient {
        val builder = OkHttpClient.Builder()
        if (fast) {
            builder.connectTimeout(400, TimeUnit.MILLISECONDS)
                .readTimeout(700, TimeUnit.MILLISECONDS)
                .callTimeout(900, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
        } else {
            builder.connectTimeout(2500, TimeUnit.MILLISECONDS)
                .readTimeout(2500, TimeUnit.MILLISECONDS)
                .callTimeout(4000, TimeUnit.MILLISECONDS)
        }
        val factory = lanSocketFactory(context)
        if (factory != null) {
            builder.socketFactory(factory)
        }
        return builder.build()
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
