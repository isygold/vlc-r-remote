package com.example.vlc_r

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentTransaction

class MainActivity : AppCompatActivity(), BluetoothController.ConnectListener {

    private var selectedDevice: BluetoothDevice? = null
    private var bluetoothController: BluetoothController? = null
    private var lastConnectedAddress: String = ""

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("vlc_r_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        lastConnectedAddress = prefs.getString(
            Constants.LAST_CONNECTED_DEVICE_ADDRESS, ""
        ) ?: ""

        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            Toast.makeText(this, "Bluetooth not supported on this device", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val pairedDevices: Set<BluetoothDevice> = adapter.bondedDevices

        if (lastConnectedAddress.isNotEmpty()) {
            bluetoothController = BluetoothController(
                this,
                { cmd -> Log.d("MAIN", "BT cmd: $cmd") },
                connectListener = this
            )
            bluetoothController!!.connect(lastConnectedAddress)
        } else if (pairedDevices.isNotEmpty()) {
            selectedDevice = pairedDevices.iterator().next()
            bluetoothController = BluetoothController(
                this,
                { cmd -> Log.d("MAIN", "BT cmd: $cmd") },
                connectListener = this
            )
            bluetoothController!!.connect(selectedDevice!!)
        } else {
            Toast.makeText(this, "No paired Bluetooth devices found", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onConnected() {
        val editor = prefs.edit()
        if (lastConnectedAddress.isNotEmpty()) {
            editor.putString(Constants.LAST_CONNECTED_DEVICE_ADDRESS, lastConnectedAddress)
        }
        selectedDevice?.let { device ->
            editor.putString(Constants.LAST_CONNECTED_DEVICE_ADDRESS, device.address)
        }
        editor.apply()

        supportFragmentManager
            .beginTransaction()
            .replace(R.id.fragment_container, RemoteControlFragment())
            .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
            .commit()
    }

    override fun onError(msg: String) {
        Toast.makeText(this, "Bluetooth connect error: $msg", Toast.LENGTH_LONG).show()
    }
}
