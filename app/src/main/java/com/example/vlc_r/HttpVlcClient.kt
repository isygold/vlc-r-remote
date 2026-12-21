package com.example.vlc_r

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class HttpVlcClient(private val baseUrl: String = Constants.VLC_HTTP_BASE) {

    private val client = OkHttpClient()

    fun play()            = send("pl_play")
    fun pause()           = send("pl_pause")
    fun next()            = send("pl_next")
    fun prev()            = send("pl_previous")
    fun volume(delta: Int) = send("volume?val=${delta}")
    fun seek(percent: Int) = send("seek?val=$percent")
    fun fullscreen() = send("fullscreen")
    fun toggleLoop() = send("pl_loop")
    fun repeatToggle() = send("pl_repeat")
    fun randomToggle() = send("pl_random")
    fun setAspectRatio(ratio: String) = send("aspectratio?val=$ratio")
    fun setSpeed(speed: Float) = send("rate?val=$speed")
    // extend with other VLC API commands as needed

    private fun send(command: String) {
        val url = "$baseUrl?command=$command"
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute()   // fire‑and‑forget; switch to enqueue() if you want async
    }
}