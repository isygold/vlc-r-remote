package com.example.vlc_r

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentTransaction

class MainActivity : AppCompatActivity(), BluetoothController.ConnectListener {

    private var selectedDevice: BluetoothDevice? = null
    private var bluetoothController: BluetoothController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // -----------------------------------------------------------------
        // 1️⃣  Get a paired Bluetooth device (if any)
        // -----------------------------------------------------------------
        val pairedDevices: Set<BluetoothDevice> = BluetoothAdapter
            .getDefaultAdapter()
            .bondedDevices

        if (pairedDevices.isNotEmpty()) {
            // Pick the first bonded device – you can add a UI to let the user choose.
            selectedDevice = pairedDevices.iterator().next()

            // -----------------------------------------------------------------
            // 2️⃣  Create the Bluetooth controller and attempt connection.
            // -----------------------------------------------------------------
            bluetoothController = BluetoothController(
                this) { cmd ->
                    // Current simple passthrough – the fragment will interpret the cmd.
                    // For now we just log it.
                    Log.d("MAIN", "BT cmd: $cmd")
                },
                connectListener = this   // we implement ConnectListener
            }

            // Kick off the connection.
            bluetoothController?.connect(selectedDevice!!)
        } else {
            // No paired devices – show a toast and finish (or you could launch a pairing UI).
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_LONG).show()
            // Optionally finish the activity or navigate to a pairing screen.
        }
    }

    // -----------------------------------------------------------------
    // 3️⃣  ConnectListener callbacks – fired on the main UI thread.
    // -----------------------------------------------------------------
    override fun onConnected() {
        // Connection succeeded – switch to the remote‑control UI.
        val fragmentManager = supportFragmentManager
        fragmentManager
            .beginTransaction()
            .replace(R.id.fragment_container, RemoteControlFragment())
            .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
            .commit()
    }

    override fun onError(msg: String) {
        // Connection failed – inform the user.
        Toast.makeText(this, "Bluetooth connect error: $msg", Toast.LENGTH_LONG).show()
        // Optionally stay on the welcome screen or retry.
    }
}