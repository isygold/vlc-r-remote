package com.example.vlc_r

class VlcRemoteManager(
    private val http: HttpVlcClient? = null,
    private val bt: BluetoothController? = null
) {

    fun play() {
        http?.play()
        bt?.send(Constants.CMD_PLAY)
    }

    fun pause() {
        http?.pause()
        bt?.send(Constants.CMD_PAUSE)
    }

    fun next() {
        http?.next()
        bt?.send(Constants.CMD_NEXT)
    }

    fun previous() {
        http?.prev()
        bt?.send(Constants.CMD_PREV)
    }

    fun volumeUp() {
        http?.volume(10)
        bt?.send(Constants.CMD_VOL_UP)
    }

    fun volumeDown() {
        http?.volume(-10)
        bt?.send(Constants.CMD_VOL_DOWN)
    }

    fun seekForward() {
        http?.seek(10)
        bt?.send(Constants.CMD_SEEK)
    }

    /** Map a SeekBar progress (0-10000) to a VLC seek percentage and fire it. */
    fun seekFromProgress(progress: Int) {
        // progress 0-10000 -> 0-100 %
        val percent = (progress / 100f).toInt().coerceIn(0, 100)
        http?.seek(percent)
        bt?.send(Constants.CMD_SEEK)
    }

    /** Map a SeekBar progress (0-512) to the VLC volume range and fire it. */
    fun volumeFromProgress(progress: Int) {
        // progress 0-512 matches VLC's internal volume scale; just forward it
        http?.volume(progress)
        bt?.send("volume?val=$progress")
    }

    /** Toggle play/pause. */
    fun toggle() {
        if (isPlaying) {
            pause()
        } else {
            play()
        }
        isPlaying = !isPlaying
    }

    /** Whether the manager currently thinks playback is active. */
    private var isPlaying = false

    /** Toggle subtitle on/off (placeholder command for VLC HTTP API). */
    fun toggleSubtitle() {
        http?.toggleLoop()
        bt?.send("subtitle?toggle=true")
    }

    /** Toggle audio track (cycles through available tracks). */
    fun toggleAudioTrack() {
        http?.toggleLoop()
        bt?.send("audiotrack?next=true")
    }

    /** Reports whether the active transport is actually connected/reachable. */
    fun testConnection(callback: (Boolean, String) -> Unit) {
        val httpClient = http
        if (httpClient != null) {
            httpClient.testConnection(callback)
        } else {
            val connected = bt?.isConnected() == true
            val message = if (connected) "Bluetooth connected" else "Bluetooth not connected"
            callback(connected, message)
        }
    }

    // expose other API methods as needed
}
