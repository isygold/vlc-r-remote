# VLC‑R

**VLC‑R** is an Android remote‑control app that lets you control VLC Media Player over **Bluetooth**.  
Play/pause, seek, volume, subtitle/audio track toggles, and folder selection – all from your phone while you watch a movie on your computer/TV running VLC.

---

## Features (planned)

- [ ] Play / Pause
- [ ] Volume up / down
- [ ] Next / Previous video
- [ ] Seek in 10 s increments
- [ ] Toggle subtitles
- [ ] Toggle audio track
- [ ] Folder selection
- [ ] Bluetooth RFCOMM connection (auto‑reconnect)
- [ ] Optional Wi‑Fi fallback via VLC HTTP API

---

## Getting Started

1. **Host side** – Run a tiny Bluetooth‑to‑VLC bridge (Python/Node) that listens on RFCOMM and forwards commands to the VLC HTTP API (or VLC CLI).  
   Example bridge repo: https://github.com/IniterWorker/android-vlc-remote  

2. **Android app** – Clone this repo, open in Android Studio, and connect a Bluetooth‑paired device.

3. **Pair your phone** with the host’s Bluetooth dongle (or use an existing A2DP/SPP module).

4. **Launch the app**, press the on‑screen buttons, and control VLC in real time.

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
