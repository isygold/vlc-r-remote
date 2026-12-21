package com.example.vlc_r

import android.app.ForegroundService
import android.content.Intent
import android.os.IBinder
import android.util.Log

class RemoteControlService : ForegroundService() {

    private val manager = VlcRemoteManager()
    private val bluetooth = BluetoothController(this) { cmd ->
        // Convert high‑level command → actual action
        when (cmd) {
            "play"      -> manager.play()
            "pause"     -> manager.pause()
            "next"      -> manager.next()
            "prev"      -> manager.previous()
            "vol_up"    -> manager.volumeUp()
            "vol_down"  -> manager.volumeDown()
            "seek"      -> manager.seekForward()
            else -> Log.d("BT", "unknown $cmd")
        }
    }

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        // Start foreground notification so the service stays alive
        startForeground(1, android.app.Notification.Builder(this, "vlc_r")
            .setContentTitle("VLC‑R")
            .setContentText("Remote active")
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .build())
        return START_STICKY
    }

    override fun onDestroy() {
        bluetooth.disconnect()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = null
}