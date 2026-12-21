package com.example.vlc_r

object Constants {
    // SharedPreferences storage
    const val PREFS_NAME = "vlc_r_prefs"

    // Connection modes
    const val KEY_CONNECTION_MODE = "connection_mode"
    const val MODE_BLUETOOTH = "bluetooth"
    const val MODE_WIFI = "wifi"

    // Wi-Fi / hotspot VLC HTTP API settings
    const val KEY_WIFI_HOST = "wifi_host"
    const val KEY_WIFI_PORT = "wifi_port"
    const val KEY_WIFI_PASSWORD = "wifi_password"
    const val DEFAULT_WIFI_HOST = "192.168.1.100"
    const val DEFAULT_WIFI_PORT = 8080

    // VLC HTTP API base (used when Wi-Fi/hotspot is available)
    val VLC_HTTP_BASE = "http://192.168.1.100:8080/requests/status.json"

    // Bluetooth RFCOMM UUID (standard SPP)
    val BLUETOOTH_SPP_UUID: java.util.UUID =
        java.util.UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    // Command strings sent over Bluetooth (match VLC Http API commands)
    val CMD_PLAY      = "pl_play"
    val CMD_PAUSE     = "pl_pause"
    val CMD_NEXT      = "pl_next"
    val CMD_PREV      = "pl_previous"
    val CMD_VOL_UP    = "volume?val=+10"
    val CMD_VOL_DOWN  = "volume?val=-10"
    val CMD_SEEK      = "seek?val=+10"
    // add more as needed

    /** Shared-Preference key that stores the last connected Bluetooth device address. */
    val LAST_CONNECTED_DEVICE_ADDRESS = "last_connected_device_address"
}
