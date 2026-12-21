package com.example.vlc_r

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.SharedPreferences
import.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentTransaction
import androidx.preference.PreferenceManager

class MainActivity : AppCompatActivity(), BluetoothController.ConnectListener {

    private var selectedDevice: BluetoothDevice? = null
    private var bluetoothController: BluetoothController? = null
    private var lastConnectedAddress: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // -----------------------------------------------------------------
        // 1️⃣  Retrieve the last connected Bluetooth address (if any)
        // -----------------------------------------------------------------
        val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(this)
        lastConnectedAddress = prefs.getString(
            Constants.LAST_CONNECTED_DEVICE_ADDRESS, ""
        )

        // -----------------------------------------------------------------
        // 2️⃣  Decide which device to connect to
        // -----------------------------------------------------------------
        val pairedDevices: Set<BluetoothDevice> = BluetoothAdapter
            .getDefaultAdapter()
            .bondedDevices

        if (lastConnectedAddress.isNotEmpty()) {
            // Try to reuse the previously connected address.
            bluetoothController = BluetoothController(
                this) { cmd ->
                    // we don't need to process commands here; the fragment will.
                    Log.d("MAIN", "BT cmd: $cmd")
                },
                connectListener = this
            )
            // connect using the saved address string
            bluetoothController!!.connect(lastConnectedAddress)
        } else if (pairedDevices.isNotEmpty()) {
            // Fall back to the first bonded device.
            selectedDevice = pairedDevices.iterator().next()

            bluetoothController = BluetoothController(
                this) { cmd ->
                    Log.d("MAIN", "BT cmd: $cmd")
                },
                connectListener = this
            )
            // connect using the BluetoothDevice object
            bluetoothController!!.connect(selectedDevice!!)
        } else {
            // No paired devices at all.
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_LONG).show()
            // Optionally finish the activity.
            finish()
            return
        }
    }

    // -----------------------------------------------------------------
    // 3️⃣  ConnectListener callbacks – fired on the main UI thread.
    // -----------------------------------------------------------------
    override fun onConnected() {
        // Connection succeeded – save the device address for next launch.
        val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(this)
        val editor = prefs.edit()
        // We can store the address of the connected device.
        // The BluetoothController does not expose the address directly here,
        // but we can retrieve it from the adapter's remote device if needed.
        // For simplicity, we store the address we attempted to connect to.
        // In a real app you would capture the address from the socket.
        // Here we just store the lastConnectedAddress if it's not empty.
        if (lastConnectedAddress.isNotEmpty()) {
            editor.putString(Constants.LAST_CONNECTED_DEVICE_ADDRESS, lastConnectedAddress)
        }
        // If we fell back to a bonded device, we also store its address.
        selectedDevice?.let { device ->
            editor.putString(Constants.LAST_CONNECTED_DEVICE_ADDRESS, device.address)
        }
        editor.apply()

        // Switch to the remote‑control UI.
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