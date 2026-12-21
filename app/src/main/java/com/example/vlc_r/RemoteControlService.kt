package com.example.vlc_r

import android.app.ForegroundService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log

const val CHANNEL_ID = "vlc_r_remote_channel"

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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelName = "VLC‑R Remote"
            val channelDescription = "Channel for VLC‑R remote control notifications"
            val channel = NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_LOW)
            channel.description = channelDescription
            val manager: NotificationManager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        // Create the channel (required for Oreo+)
        createNotificationChannel()
        // Start foreground notification so the service stays alive
        val notification = android.app.Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("VLC‑R")
            .setContentText("Remote active")
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .build()
        startForeground(1, notification)
        return START_STICKY
    }

    override fun onDestroy() {
        bluetooth.disconnect()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder = null
}