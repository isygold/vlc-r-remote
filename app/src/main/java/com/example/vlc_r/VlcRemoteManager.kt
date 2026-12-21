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

    // expose other API methods as needed
}