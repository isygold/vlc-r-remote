# VLC‑R

**VLC‑R** is an Android remote‑control app that lets you control VLC Media Player over **Bluetooth** or **Wi‑Fi / Hotspot**.
Play/pause, seek, volume, subtitle/audio track toggles, and folder selection – all from your phone while you watch a movie on your computer/TV running VLC.

---

## Features

- [x] Play / Pause
- [x] Volume up / down
- [x] Next / Previous video
- [x] Seek in 10 s increments
- [x] Toggle subtitles
- [x] Toggle audio track
- [ ] Folder selection *(placeholder – not yet implemented)*
- [x] Bluetooth RFCOMM connection with auto‑reconnect (remembers the last paired device)
- [x] Wi‑Fi / Hotspot mode via the direct VLC HTTP API
- [x] Connection chooser on startup (Wi‑Fi/Hotspot or Bluetooth)
- [x] Live VLC connection test / status indicator
- [x] Automatic Wi‑Fi/hotspot host discovery using the phone's IPv4/IPv6 network and gateway
- [x] Automatic reconnect when the saved host is unreachable on the current network

---

---

## Getting Started

### 1. Host‑side Bluetooth bridge (Python)

The repository includes a small Python script (`bridge.py`) that listens on an RFCOMM SPP channel and forwards the newline‑terminated commands sent by the Android app to the VLC HTTP API.

**Prerequisites**

- Python 3.x
- `pip install pybluez`  (Python Bluetooth library)
- VLC media player running on the same machine (or reachable IP) with the **HTTP API** enabled:
  * Open VLC → `Tools → Preferences → Input / Codecs → Show setting: All` → `Access interfaces → Check "HTTP"` → Save.

**Installation & running**

```bash
# 1️⃣ Clone this repo (already done) and navigate into it
cd vlc-r

# 2️⃣ Install the Python dependency
pip install pybluez

# 3️⃣ Find the RFCOMM channel your Bluetooth dongle uses.
#    On Linux you can run `sdptool browse <local‑bluetooth‑address>`;
#    the SPP channel is usually 1, but you can override it with `--channel N`.

# 4️⃣ Start the bridge, replacing <VLC_IP> with the IP of the VLC host:
python bridge.py <VLC_IP> [--channel 1]   # default channel 1, change if needed
```

The bridge will print something like:

```
[Bridge] Listening on RFCOMM channel 1 ... 
[Bridge] VLC IP set to 192.168.1.42:8080
[Bridge] Accepted connection from ('00:1A:2B:3C:4D:5E', 50256)
[Bridge] Received command: pl_play
```

**Command mapping** (sent newline‑terminated from the Android app)

| Command (sent by app) | VLC HTTP API equivalent |
|-----------------------|--------------------------|
| `pl_play`             | `pl_play`                |
| `pl_pause`            | `pl_pause`               |
| `pl_next`             | `pl_next`                |
| `pl_previous`         | `pl_previous`            |
| `volume?val=N`        | Sets VLC volume N (0‑512)|
| `seek?val=P`          | Seeks P % forward/backward|
| `fullscreen`          | Toggles fullscreen       |
| `pl_loop`             | Toggles playlist loop    |
| `pl_repeat`           | Toggles repeat (currently playing item) |
| `pl_random`           | Toggles random playback |
| `aspectratio?val=16:9`| Sets aspect ratio (example) |
| `rate?val=1.5`        | Changes playback speed (example 1.5×) |
| `subtitle?toggle=true` | (placeholder – currently ignored by the simple bridge) |
| `audiotrack?next=true`| (placeholder)            |

If an unknown command is received the bridge logs it and continues.

### 2. Android app — Wi‑Fi / Hotspot mode (no bridge needed)

Use this mode when the phone and the VLC computer are on the same Wi‑Fi network, or when one of them is sharing a hotspot with the other.

1. Enable VLC's web interface on the machine running VLC:
   - Open VLC → `Tools → Preferences → Main interfaces` → check **Web**.
   - Under `Main interfaces → Lua`, set the HTTP port (default `8080`) and, if desired, a password.
   - Save and restart VLC.
2. In VLC‑R choose **Wi‑Fi / Hotspot (VLC HTTP)** on the connection screen.
3. Let VLC‑R auto-detect VLC, or enter its address manually.
   - The app reads the phone's current Wi‑Fi/hotspot **IPv4 and IPv6 addresses and gateway** automatically and shows them in the connection dialog.
   - It derives the local IPv4 subnet from the phone's Wi‑Fi IP, tries the gateway/DNS addresses first (when the computer shares its hotspot it is usually the gateway, e.g. `192.168.43.1`), and probes IPv6 candidates (gateway, `prefix::1` and `::1`). It also tries `127.0.0.1`/`::1` if VLC is running on the phone itself.
   - On first setup, VLC is found and connected automatically when no password is required. If a saved host becomes unreachable, the app re-discovers and reconnects automatically on the current network.
   - You can still tap **Auto-detect VLC (IPv4 / IPv6)** or enter the computer's IP/hostname manually, including IPv6 such as `2001:db8::5` or `[fe80::1]`.
   - The phone's HTTP requests are bound to the active Wi‑Fi/LAN network, so local control works even when Wi‑Fi has no internet and mobile data is active.
   - If the saved host is actually this phone's own IP (e.g. the red test message shows the same address under "This phone") and nothing is listening there, the app forgets it and reopens auto-detection automatically.
4. Tap **Connect** if prompted — the remote screen shows a live **VLC connection test** result.

**Quick check on the computer**

- Open `http://localhost:8080` in the computer's browser. If the VLC web page does not load, enable **Tools → Preferences → Main interfaces → Web** and restart VLC.
- Find the computer's LAN IP (`ipconfig` on Windows, `ipconfig getifaddr en0` on macOS, `hostname -I` on Linux) and open `http://<computer-ip>:8080` from the computer first. If localhost works but the LAN IP does not, allow port `8080` through the firewall (and make sure VLC is listening on all interfaces, e.g. `--http-host=0.0.0.0`).
- If the computer is sharing its hotspot, its IP is usually the phone's gateway; if the phone is sharing the hotspot, the computer gets a client address on the phone's hotspot subnet — **Auto-detect** scans that subnet for it.

### 3. Android app — Bluetooth mode

- Connect a Bluetooth‑paired device (the computer’s Bluetooth dongle running the bridge).
- Choose **Bluetooth (RFCOMM bridge)** on the connection screen.
- Launch the app, press the on‑screen buttons, and control VLC in real time.
- Build/install APK from the GitHub Actions artifact `vlc-r-debug-apk` (or open the project in Android Studio).

### 4. Pairing

- On the computer, make the Bluetooth dongle discoverable and pair with the Android phone.
- Accept any PIN/passkey prompts.
- Once paired, the Android app will **remember the last connected device** (its Bluetooth address) and automatically reconnect to it on every launch. If the saved device is no longer bonded, the app falls back to the first available paired device.
- You can also manually select a different device by going to the Android Bluetooth settings.

---

## Project Structure (high‑level)

```
vlc-r/
├─ app/
│  ├─ src/main/
│  │  ├─ java/com/example/vlc_r/
│  │  │  ├─ MainActivity.kt
│  │  │  ├─ RemoteControlFragment.kt
│  │  │  ├─ VlcRemoteManager.kt
│  │  │  ├─ BluetoothController.kt
│  │  │  ├─ HttpVlcClient.kt
│  │  │  ├─ Constants.kt
│  │  │  └─ RemoteControlService.kt
│  │  └─ res/layout/  (XML UI layouts)
│  └─ AndroidManifest.xml
├─ bridge.py            ← Python Bluetooth bridge (new)
├─ README.md
├─ build.gradle
└─ .github/
   └─ workflows/   (CI later)
```

---

## Credits

- **MistaKD/Bluetooth_Remote_VLC** – original feature list and UI ideas.  
- **IniterWorker/android‑vlc‑remote** – VLC HTTP API command reference (`VLC_API.md`).  
- **CloneTV/VLC‑TV‑Remote** – Android‑TV remote UI patterns.  
- **nicolasbrailo/VlcFreemote** – general remote‑control design language.

*Feel free to open issues, fork, or submit PRs. Happy viewing!*

---

## Project Structure (high‑level)

```
vlc-r/
├─ app/
│  ├─ src/main/
│  │  ├─ java/com/example/vlc_r/
│  │  │  ├─ MainActivity.kt
│  │  │  ├─ RemoteControlFragment.kt
│  │  │  ├─ VlcRemoteManager.kt
│  │  │  ├─ BluetoothController.kt
│  │  │  ├─ HttpVlcClient.kt
│  │  │  ├─ Constants.kt
│  │  │  └─ RemoteControlService.kt
│  │  └─ res/layout/  (XML UI layouts)
│  └─ AndroidManifest.xml
├─ README.md
├─ build.gradle
└─ .github/
   └─ workflows/   (CI later)
```

---

## Credits

- **MistaKD/Bluetooth_Remote_VLC** – original feature list and UI ideas.  
- **IniterWorker/android‑vlc‑remote** – VLC HTTP API command reference (`VLC_API.md`).  
- **CloneTV/VLC‑TV‑Remote** – Android‑TV remote UI patterns.  
- **nicolasbrailo/VlcFreemote** – general remote‑control design language.

---

*Feel free to open issues, fork, or submit PRs. Happy viewing!*
