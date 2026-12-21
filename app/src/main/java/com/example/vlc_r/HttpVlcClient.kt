package com.example.vlc_r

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

/**
 * VLC HTTP API client used for Wi-Fi / hotspot control.
 *
 * VLC's web interface normally listens on port 8080 and exposes commands at:
 * http://<host>:<port>/requests/status.json?command=<command>
 */
class HttpVlcClient(
    host: String = Constants.DEFAULT_WIFI_HOST,
    port: Int = Constants.DEFAULT_WIFI_PORT,
    private val password: String = ""
) {

    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val trimmedHost: String = host.trim()
    private val scheme: String = if (trimmedHost.startsWith("https://")) "https" else "http"
    private val hostAndPort: String = trimmedHost
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
        .substringBefore('/')
    private val embeddedPort: Int? = hostAndPort.substringAfter(':', "").toIntOrNull()
    private val cleanHost: String =
        if (embeddedPort != null) hostAndPort.substringBefore(':') else hostAndPort
    private val effectivePort: Int = embeddedPort ?: port
    private val displayAddress: String = "$scheme://$cleanHost:$effectivePort"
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
                val phoneIp = VlcDiscovery.localIpv4()
                val ipInfo = if (phoneIp != null) " Phone IP: $phoneIp." else ""
                postResult(
                    callback,
                    false,
                    "Cannot reach VLC at $displayAddress.$ipInfo " +
                        "Enable VLC Web interface and allow port $effectivePort in the firewall."
                )
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    when {
                        it.isSuccessful -> postResult(
                            callback,
                            true,
                            "Connected to VLC at $displayAddress"
                        )
                        it.code == 401 -> postResult(
                            callback,
                            false,
                            "VLC rejected the password (HTTP 401) at $displayAddress"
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
}
