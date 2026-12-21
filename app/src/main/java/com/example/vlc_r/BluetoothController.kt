package com.example.vlc_r

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.util.UUID

class BluetoothController(
    private val ctx: Context,
    private val onCommand: (String) -> Unit   // callback with command string
) {
    private val adapter: BluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    private var socket: BluetoothSocket? = null
    private var readerThread: Thread? = null

    fun connect(device: BluetoothDevice) {
        val connectThread = Thread(
            {
                try {
                    socket = device.createRfcommSocketToServiceRecord(
                        Constants.BLUETOOTH_SPP_UUID)
                    socket?.connect()
                    startReader()
                } catch (e: Exception) {
                    onCommand("BT_ERROR: ${e.message}")
                }
            },
            "BT-Connect"
        )
        connectThread.start()
    }

    private fun startReader() {
        readerThread = Thread(
            {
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
            },
            "BT-Reader"
        )
        readerThread?.start()
    }

    fun send(command: String) {
        val bytes = (command + "\n").toByteArray()
        socket?.outputStream?.write(bytes)
    }

    fun disconnect() {
        readerThread?.interrupt()
        socket?.close()
    }
}