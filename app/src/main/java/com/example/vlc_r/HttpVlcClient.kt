package com.example.vlc_r

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * VLC HTTP API client used for Wi-Fi / hotspot control.
 *
 * VLC's web interface normally listens on port 8080 and exposes commands at:
 * http://<host>:<port>/requests/status.json?command=<command>
 */
class HttpVlcClient(
    host: String = Constants.DEFAULT_WIFI_HOST,
    port: Int = Constants.DEFAULT_WIFI_PORT,
    private val password: String = "",
    context: Context? = null
) {

    private val appContext: Context? = context?.applicationContext
    private val client: OkHttpClient = OkHttpClient.Builder().apply {
        val factory = VlcDiscovery.lanSocketFactory(appContext)
        if (factory != null) {
            socketFactory(factory)
        }
        connectTimeout(4, TimeUnit.SECONDS)
        readTimeout(4, TimeUnit.SECONDS)
    }.build()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val trimmedHost: String = host.trim()
    private val scheme: String = if (trimmedHost.startsWith("https://")) "https" else "http"
    private val rawHostPart: String = trimmedHost
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
        .substringBefore('/')
    private val parsedHostPort: Pair<String, Int?> = parseHostPort(rawHostPart)
    private val cleanHost: String = parsedHostPort.first
    private val embeddedPort: Int? = parsedHostPort.second
    private val hostForUrl: String =
        if (cleanHost.contains(':') && !cleanHost.startsWith("[")) "[$cleanHost]" else cleanHost
    private val effectivePort: Int = embeddedPort ?: port
    private val displayAddress: String = "$scheme://$hostForUrl:$effectivePort"
    private val baseUrl: String = "$displayAddress/requests/status.json"

    fun play() = send("pl_play")
    fun pause() = send("pl_pause")
    fun next() = send("pl_next")
    fun prev() = send("pl_previous")
    fun stop() = send("pl_stop")
    fun volume(delta: Int) = send("volume?val=$delta")
    fun seek(percent: Int) =
        send("seek?val=${percent.coerceIn(0, 100)}%25")
    fun fullscreen() = send("fullscreen")
    fun toggleLoop() = send("pl_loop")
    fun repeatToggle() = send("pl_repeat")
    fun randomToggle() = send("pl_random")
    fun setAspectRatio(ratio: String) = send("aspectratio?val=$ratio")
    fun setSpeed(speed: Float) = send("rate?val=$speed")

    /** Checks whether VLC's HTTP interface is reachable and accepts our password. */
    fun testConnection(callback: (Boolean, String) -> Unit) {
        val request = buildRequest(baseUrl) ?: run {
            callback(false, "Invalid VLC address: $displayAddress")
            return
        }

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                val local = VlcDiscovery.localAddressSummary(appContext)
                val ipInfo = if (local != null) {
                    " This phone: $local."
                } else {
                    " Phone is not on a Wi-Fi/hotspot LAN."
                }
                val causes = generateSequence<Throwable>(e) { it.cause }.take(8).toList()
                val causeText = causes
                    .mapNotNull { it.message }
                    .joinToString(" | ")
                val noRoute = causeText.contains("unreachable", ignoreCase = true) ||
                    causeText.contains("no route", ignoreCase = true)
                val timedOut = causes.any { it is SocketTimeoutException } ||
                    causeText.contains("timed out", ignoreCase = true) ||
                    causeText.contains("timeout", ignoreCase = true)
                val refused = causeText.contains("refused", ignoreCase = true)
                val outsideSubnet =
                    VlcDiscovery.isHostInLocalSubnet(cleanHost, appContext) == false
                val guidance = when {
                    VlcDiscovery.isLocalAddress(cleanHost, appContext) ->
                        " That is this phone's own address, not the computer running VLC. " +
                            "Enter the computer's Wi-Fi/hotspot IP, or tap Auto-detect in Connection settings."
                    noRoute -> buildString {
                        append(" The phone reports no route to that address.")
                        if (outsideSubnet) {
                            append(" The computer's IP is outside this phone's subnet.")
                        }
                        append(" Turn off mobile data and any VPN on the phone, then put the phone " +
                            "and computer on the same Wi-Fi/hotspot (using a hotspot is the most reliable).")
                    }
                    timedOut ->
                        " The connection timed out — the computer did not answer on port " +
                            "$effectivePort. Allow VLC/port $effectivePort in Windows Firewall " +
                            "on all profiles, disable any third-party firewall/VPN, and check that " +
                            "the Wi-Fi router does not isolate clients."
                    refused ->
                        " The computer refused the connection on port $effectivePort. " +
                            "Make sure VLC's Web interface is enabled and listening on that port."
                    outsideSubnet ->
                        " The computer's IP is outside this phone's subnet. Use the computer's " +
                            "Wi-Fi/hotspot IP, or put both devices on the same hotspot."
                    else ->
                        " Enable VLC Web interface, allow port $effectivePort in the firewall, " +
                            "and make sure phone and VLC are on the same Wi-Fi/hotspot."
                }
                postResult(
                    callback,
                    false,
                    "Cannot reach VLC at $displayAddress.$ipInfo$guidance"
                )
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    when {
                        it.isSuccessful -> {
                            val body = it.body?.string() ?: ""
                            if (body.contains("\"state\"") || body.contains("\"volume\"")) {
                                postResult(
                                    callback,
                                    true,
                                    "Connected to VLC at $displayAddress"
                                )
                            } else {
                                postResult(
                                    callback,
                                    false,
                                    "A server responded at $displayAddress, but it is not VLC's HTTP interface."
                                )
                            }
                        }
                        it.code == 401 -> postResult(
                            callback,
                            false,
                            "VLC rejected the password (HTTP 401) at $displayAddress. " +
                                "Check the VLC HTTP password in Connection settings."
                        )
                        else -> postResult(
                            callback,
                            false,
                            "VLC responded with HTTP ${it.code} at $displayAddress"
                        )
                    }
                }
            }
        })
    }

    private fun send(command: String) {
        // Manager commands use the "command?val=..." shorthand; VLC expects
        // the query string parameters to be separated with '&'.
        val parts = command.split("?", limit = 2)
        val commandName = parts[0]
        val args = if (parts.size > 1) parts[1] else ""
        val url = buildString {
            append(baseUrl)
            append("?command=")
            append(commandName)
            if (args.isNotEmpty()) {
                append("&")
                append(args)
            }
        }

        val request = buildRequest(url) ?: return
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w("HttpVlcClient", "VLC request failed: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    if (!it.isSuccessful) {
                        Log.w("HttpVlcClient", "VLC HTTP ${it.code} for $commandName")
                    }
                }
            }
        })
    }

    private fun buildRequest(url: String): Request? {
        return try {
            val builder = Request.Builder().url(url)
            if (password.isNotEmpty()) {
                builder.header("Authorization", Credentials.basic("", password))
            }
            builder.build()
        } catch (e: IllegalArgumentException) {
            Log.w("HttpVlcClient", "Invalid VLC URL: $url")
            null
        }
    }

    private fun postResult(callback: (Boolean, String) -> Unit, ok: Boolean, message: String) {
        mainHandler.post { callback(ok, message) }
    }

    private fun parseHostPort(value: String): Pair<String, Int?> {
        // Bracketed IPv6, optionally followed by :port
        if (value.startsWith("[")) {
            val end = value.indexOf(']')
            if (end > 0) {
                val hostPart = value.substring(1, end)
                val rest = value.substring(end + 1)
                val portPart = if (rest.startsWith(":")) rest.substring(1).toIntOrNull() else null
                return hostPart to portPart
            }
        }
        // hostname/IPv4 with :port (a single colon)
        val firstColon = value.indexOf(':')
        val lastColon = value.lastIndexOf(':')
        if (firstColon > 0 && firstColon == lastColon) {
            val maybePort = value.substring(lastColon + 1).toIntOrNull()
            if (maybePort != null) {
                return value.substring(0, firstColon) to maybePort
            }
        }
        // Plain hostname, IPv4, or bare IPv6 address without a port
        return value to null
    }
}
