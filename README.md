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
3. Enter the VLC machine's IP/hostname and port (default `8080`), plus the VLC HTTP password if one is set.
   - On a hotspot, the host is usually the hotspot gateway address (for example `192.168.43.1`).
   - You can also tap **Auto-detect VLC on network** to scan your local Wi‑Fi/hotspot subnet and fill in the host automatically.
4. Tap **Connect** — the remote screen shows a live **VLC connection test** result.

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
