package com.example.vlc_r

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.DialogInterface
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.FragmentTransaction

class MainActivity : AppCompatActivity(), BluetoothController.ConnectListener {

    companion object {
        private const val REQUEST_BLUETOOTH_PERMISSION = 1001
    }

    private var selectedDevice: BluetoothDevice? = null
    private var bluetoothController: BluetoothController? = null
    private var lastConnectedAddress: String = ""
    private var wifiDialog: AlertDialog? = null

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        lastConnectedAddress = prefs.getString(
            Constants.LAST_CONNECTED_DEVICE_ADDRESS, ""
        ) ?: ""

        // The app always opens directly in Wi-Fi / Hotspot mode, so Bluetooth
        // availability can never block access to the remote screen.
        findViewById<View>(R.id.toolbar)?.setOnClickListener {
            showConnectionSettings()
        }

        val savedHost = prefs.getString(Constants.KEY_WIFI_HOST, "") ?: ""
        val host = if (savedHost.isBlank()) Constants.DEFAULT_WIFI_HOST else savedHost
        val port = prefs.getInt(Constants.KEY_WIFI_PORT, Constants.DEFAULT_WIFI_PORT)
        val password = prefs.getString(Constants.KEY_WIFI_PASSWORD, "") ?: ""

        openRemoteControl(
            VlcRemoteManager(
                http = HttpVlcClient(host, port, password, applicationContext)
            )
        )

        if (savedHost.isBlank()) {
            window.decorView.post {
                if (!isFinishing && !isDestroyed) showWifiDialog()
            }
        } else {
            autoRediscoverIfNeeded(savedHost, port, password)
        }
    }

    /**
     * If the saved VLC host is unreachable, automatically look for VLC on the
     * current Wi-Fi/hotspot network using the phone's IPv4/IPv6 addresses and
     * gateway, then reconnect without any user interaction.
     */
    private fun autoRediscoverIfNeeded(host: String, port: Int, password: String) {
        if (!VlcDiscovery.hasLanConnection(applicationContext)) return
        VlcDiscovery.probeHost(applicationContext, host, port, password) { status ->
            if (isFinishing || isDestroyed) return@probeHost
            if (status != VlcHostStatus.UNREACHABLE) return@probeHost
            if (VlcDiscovery.isLocalAddress(host, applicationContext)) {
                // The saved host is this phone's own address and nothing is listening
                // there. Forget it and reopen auto-detection for the computer's VLC.
                prefs.edit().remove(Constants.KEY_WIFI_HOST).apply()
                wifiDialog?.dismiss()
                showWifiDialog()
                return@probeHost
            }
            if (!VlcDiscovery.hasLanConnection(applicationContext)) return@probeHost
            VlcDiscovery.findVlcHost(applicationContext, port, password) { result ->
                if (isFinishing || isDestroyed) return@findVlcHost
                if (result != null && !result.requiresPassword) {
                    val current = prefs.getString(Constants.KEY_WIFI_HOST, "") ?: ""
                    if (current != result.host) {
                        prefs.edit()
                            .putString(Constants.KEY_CONNECTION_MODE, Constants.MODE_WIFI)
                            .putString(Constants.KEY_WIFI_HOST, result.host)
                            .putInt(Constants.KEY_WIFI_PORT, port)
                            .apply()
                        openRemoteControl(
                            VlcRemoteManager(
                                http = HttpVlcClient(
                                    result.host,
                                    port,
                                    password,
                                    applicationContext
                                )
                            )
                        )
                        Toast.makeText(
                            applicationContext,
                            getString(R.string.vlc_reconnected_automatically, result.host),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    /** Opens the connection chooser (Wi-Fi / Hotspot or Bluetooth). */
    fun showConnectionSettings() {
        if (isFinishing) return
        val options = arrayOf(
            getString(R.string.mode_wifi),
            getString(R.string.mode_bluetooth)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_connection)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showWifiDialog()
                    1 -> connectBluetooth()
                }
            }
            .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun showWifiDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_wifi, null)
        val hostInput = view.findViewById<EditText>(R.id.wifi_host)
        val portInput = view.findViewById<EditText>(R.id.wifi_port)
        val passwordInput = view.findViewById<EditText>(R.id.wifi_password)
        val localNetworkView = view.findViewById<TextView>(R.id.tv_local_network)

        hostInput.setText(prefs.getString(Constants.KEY_WIFI_HOST, "") ?: "")
        portInput.setText(
            prefs.getInt(Constants.KEY_WIFI_PORT, Constants.DEFAULT_WIFI_PORT).toString()
        )
        passwordInput.setText(prefs.getString(Constants.KEY_WIFI_PASSWORD, "") ?: "")

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.wifi_dialog_title)
            .setView(view)
            .setPositiveButton(R.string.connect, null)
            .setNeutralButton(R.string.use_bluetooth) { _, _ -> connectBluetooth() }
            .setNegativeButton(R.string.cancel) { d, _ -> d.dismiss() }
            .create()
        wifiDialog = dialog
        dialog.setOnDismissListener {
            if (wifiDialog === dialog) wifiDialog = null
        }

        val autoConnectOnDiscover =
            (prefs.getString(Constants.KEY_WIFI_HOST, "") ?: "").isBlank()

        val detectButton = view.findViewById<Button>(R.id.btn_auto_detect)
        val detectStatus = view.findViewById<TextView>(R.id.tv_detect_status)

        fun startDetection() {
            val detectPort = portInput.text.toString().trim().toIntOrNull()
                ?.takeIf { it in 1..65535 } ?: Constants.DEFAULT_WIFI_PORT
            val summary = VlcDiscovery.localNetworkSummary(this@MainActivity)
            localNetworkView.text = if (summary != null) {
                getString(R.string.local_network_info, summary)
            } else {
                getString(R.string.local_network_none)
            }
            detectButton.isEnabled = false
            detectStatus.text = getString(R.string.detecting_vlc)
            val detectPassword = passwordInput.text.toString()
            VlcDiscovery.findVlcHost(
                this@MainActivity,
                detectPort,
                detectPassword
            ) { result ->
                if (dialog.isShowing) {
                    detectButton.isEnabled = true
                    if (result != null) {
                        hostInput.setText(result.host)
                        val password = passwordInput.text.toString()
                        when {
                            autoConnectOnDiscover && !result.requiresPassword &&
                                password.isEmpty() -> {
                                detectStatus.text =
                                    getString(R.string.vlc_found_connecting, result.host)
                                saveWifiAndOpen(result.host, detectPort, password, dialog)
                            }
                            result.requiresPassword && password.isEmpty() -> {
                                detectStatus.text =
                                    getString(
                                        R.string.vlc_found_password_required,
                                        result.host
                                    )
                            }
                            else -> {
                                detectStatus.text =
                                    getString(R.string.vlc_found, result.host)
                            }
                        }
                    } else {
                        detectStatus.text = getString(R.string.vlc_not_found, detectPort)
                    }
                }
            }
        }

        detectButton.setOnClickListener { startDetection() }

        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val host = hostInput.text.toString().trim()
                if (host.isEmpty()) {
                    Toast.makeText(this, R.string.wifi_host_required, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val port = portInput.text.toString().trim().toIntOrNull()
                if (port == null || port !in 1..65535) {
                    Toast.makeText(this, R.string.wifi_port_invalid, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                saveWifiAndOpen(host, port, passwordInput.text.toString(), dialog)
            }
        }
        dialog.show()
        startDetection()
    }

    private fun saveWifiAndOpen(
        host: String,
        port: Int,
        password: String,
        dialog: AlertDialog?
    ) {
        prefs.edit()
            .putString(Constants.KEY_CONNECTION_MODE, Constants.MODE_WIFI)
            .putString(Constants.KEY_WIFI_HOST, host)
            .putInt(Constants.KEY_WIFI_PORT, port)
            .putString(Constants.KEY_WIFI_PASSWORD, password)
            .apply()
        dialog?.dismiss()
        openRemoteControl(
            VlcRemoteManager(
                http = HttpVlcClient(host, port, password, applicationContext)
            )
        )
    }

    private fun connectBluetooth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT),
                REQUEST_BLUETOOTH_PERMISSION
            )
            return
        }
        startBluetoothConnection()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BLUETOOTH_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startBluetoothConnection()
            } else {
                Toast.makeText(this, R.string.bluetooth_permission_required, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startBluetoothConnection() {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) {
            Toast.makeText(this, R.string.bluetooth_not_supported, Toast.LENGTH_LONG).show()
            showConnectionSettings()
            return
        }

        val pairedDevices: Set<BluetoothDevice> = adapter.bondedDevices

        prefs.edit().putString(Constants.KEY_CONNECTION_MODE, Constants.MODE_BLUETOOTH).apply()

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
            Toast.makeText(this, R.string.no_paired_bluetooth_devices, Toast.LENGTH_LONG).show()
            showConnectionSettings()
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

        openRemoteControl(VlcRemoteManager(bt = bluetoothController))
    }

    private fun openRemoteControl(manager: VlcRemoteManager) {
        val fragment = RemoteControlFragment().apply {
            setRemoteManager(manager)
        }
        supportFragmentManager
            .beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .setTransition(FragmentTransaction.TRANSIT_FRAGMENT_OPEN)
            .commit()
    }

    override fun onError(msg: String) {
        Toast.makeText(this, "Bluetooth connect error: $msg", Toast.LENGTH_LONG).show()
    }
}
