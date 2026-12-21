package com.example.vlc_r

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.UUID

class BluetoothController(
    private val ctx: Context,
    private val onCommand: (String) -> Unit,
    private val connectListener: ConnectListener? = null
) {
    // -----------------------------------------------------------------------
    // Inner interface that the host (Activity/Fragment) can implement to be
    // notified about the connection result.
    // -----------------------------------------------------------------------
    interface ConnectListener {
        fun onConnected()
        fun onError(msg: String)
    }

    // -----------------------------------------------------------------------
    // Handler that posts results back to the main UI thread.
    // -----------------------------------------------------------------------
    private val mainHandler = Handler(Looper.getMainLooper())

    // -----------------------------------------------------------------------
    // Bluetooth assets
    // -----------------------------------------------------------------------
    private val adapter: BluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    private var socket: BluetoothSocket? = null

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------
    /** Attempt to connect to the given device.  When the connection finishes
     *  the {@link ConnectListener#onConnected()} or
     *  {@link ConnectListener#onError(String)} callbacks are fired on the
     *  main thread. */
    fun connect(device: BluetoothDevice) {
        val connectThread = Thread(
            {
                try {
                    socket = device.createRfcommSocketToServiceRecord(
                        Constants.BLUETOOTH_SPP_UUID)
                    socket?.connect()
                    // Connection succeeded – notify the listener on the UI thread.
                    mainHandler.post { connectListener?.onConnected() }
                    // Start the blocking reader loop so we can receive commands.
                    runReader()
                } catch (e: Exception) {
                    // Connection failed – notify the listener.
                    mainHandler.post { connectListener?.onError(e.message) }
                }
            },
            "BT-Connect"
        )
        connectThread.start()
    }

    /** Convenience method that tries to connect to the first bonded device
     *  and then calls the supplied {@link #onCommand} callback for each
     *  incoming command string.  The listener is *not* used here (it is
     *  optional). */
    fun startListening(onCommand: (String) -> Unit) {
        // This method is kept for backwards compatibility; the usual flow is
        // to call {@link #connect(BluetoothDevice)} together with a listener.
    }

    /** Returns true if a socket is currently connected. */
    fun isConnected(): Boolean = socket?.isConnected == true

    // -----------------------------------------------------------------------
    // Incoming command reader (blocking).  Each line terminated by '\n' is
    // forwarded to the user‑supplied {@link onCommand} lambda.
    // -----------------------------------------------------------------------
    private fun runReader() {
        val out = socket?.outputStream
        val in = socket?.inputStream
        var buffer = StringBuilder()
        var b: Int
        while (true) {
            try {
                b = in.read()
                when {
                    b == -1 -> break
                    b == '\n' -> {
                        val cmd = buffer.toString().trim()
                        buffer.setLength(0)
                        onCommand(cmd)   // UI will translate to VLC command
                    }
                    else -> buffer.appendCodePoint(b)
                }
            } catch (e: Exception) {
                onCommand("BT_READ_ERROR: ${e.message}")
                break
            }
        }
    }

    fun send(command: String) {
        val bytes = (command + "\n").toByteArray()
        socket?.outputStream?.write(bytes)
    }

    fun disconnect() {
        try {
            socket?.close()
        } catch (e: Exception) {
            Log.d("BT", "close error: ${e.message}")
        }
    }
}