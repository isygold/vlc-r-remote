package com.example.vlc_r

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log

const val CHANNEL_ID = "vlc_r_remote_channel"

class RemoteControlService : Service() {

    private val bluetooth = BluetoothController(this, { cmd ->
        handleCommand(cmd)
    })

    private val manager = VlcRemoteManager(bt = bluetooth)

    private fun handleCommand(cmd: String) {
        // Convert high-level command to actual action
        when (cmd) {
            "play" -> manager.play()
            "pause" -> manager.pause()
            "next" -> manager.next()
            "prev" -> manager.previous()
            "vol_up" -> manager.volumeUp()
            "vol_down" -> manager.volumeDown()
            "seek" -> manager.seekForward()
            else -> Log.d("BT", "unknown $cmd")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VLC-R Remote",
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = "Channel for VLC-R remote control notifications"
            val notificationManager: NotificationManager =
                getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("VLC-R")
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

    override fun onBind(intent: Intent?): IBinder? = null
}
