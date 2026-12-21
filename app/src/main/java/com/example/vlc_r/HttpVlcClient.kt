package com.example.vlc_r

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
    private val port: Int = Constants.DEFAULT_WIFI_PORT,
    private val password: String = ""
) {

    private val client = OkHttpClient()

    private val baseUrl: String = buildBaseUrl(host, port)

    fun play() = send("pl_play")
    fun pause() = send("pl_pause")
    fun next() = send("pl_next")
    fun prev() = send("pl_previous")
    fun stop() = send("pl_stop")
    fun volume(delta: Int) = send("volume?val=$delta")
    fun seek(percent: Int) = send("seek?val=$percent")
    fun fullscreen() = send("fullscreen")
    fun toggleLoop() = send("pl_loop")
    fun repeatToggle() = send("pl_repeat")
    fun randomToggle() = send("pl_random")
    fun setAspectRatio(ratio: String) = send("aspectratio?val=$ratio")
    fun setSpeed(speed: Float) = send("rate?val=$speed")

    private fun buildBaseUrl(rawHost: String, port: Int): String {
        val trimmed = rawHost.trim().trimEnd('/')
        val scheme = if (trimmed.startsWith("https://")) "https" else "http"
        val host = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
        return "$scheme://$host:$port/requests/status.json"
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

        val requestBuilder = Request.Builder().url(url)
        if (password.isNotEmpty()) {
            requestBuilder.header("Authorization", Credentials.basic("", password))
        }

        client.newCall(requestBuilder.build()).enqueue(object : Callback {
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
}
