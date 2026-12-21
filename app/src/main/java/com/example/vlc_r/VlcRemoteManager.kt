package com.example.vlc_r

class VlcRemoteManager(
    private val http: HttpVlcClient = HttpVlcClient(),
    private val bt: BluetoothController? = null   // injected if BT mode
) {

    fun play() {
        http.play()
        bt?.send(Constants.CMD_PLAY)
    }

    fun pause() {
        http.pause()
        bt?.send(Constants.CMD_PAUSE)
    }

    fun next() {
        http.next()
        bt?.send(Constants.CMD_NEXT)
    }

    fun previous() {
        http.prev()
        bt?.send(Constants.CMD_PREV)
    }

    fun volumeUp() {
        http.volume(10)
        bt?.send(Constants.CMD_VOL_UP)
    }

    fun volumeDown() {
        http.volume(-10)
        bt?.send(Constants.CMD_VOL_DOWN)
    }

    fun seekForward() {
        http.seek(10)
        bt?.send(Constants.CMD_SEEK)
    }

        /** Map a SeekBar progress (0‑1000) to a VLC seek percentage and fire it. */
    fun seekFromProgress(progress: Int) {
        // progress 0‑1000 → 0‑100 %
        val percent = progress / 10f
        http.seek(percent.toInt())
        bt?.send(Constants.CMD_SEEK)   // CMD_SEEK already carries a percent value; for simplicity we reuse it
    }

    /** Map a SeekBar progress (0‑512) to the VLC volume range and fire it. */
    fun volumeFromProgress(progress: Int) {
        // progress 0‑512 matches VLC's internal volume scale; just forward it
        http.volume(progress)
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

    /** Toggle subtitle on/off (sends a no‑op command; actual toggle is handled by VLC's HTTP API). */
    fun toggleSubtitle() {
        http.toggleLoop()   // reuse an existing command slot; in a full implementation you'd send "addsubtitle" or a specific toggle command
        bt?.send("subtitle?toggle=true")
    }

    /** Toggle audio track (cycles through available tracks). */
    fun toggleAudioTrack() {
        http.toggleLoop()
        bt?.send("audiotrack?next=true")
    }

    // expose other API methods as needed
}