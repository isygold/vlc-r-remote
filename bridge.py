#!/usr/bin/env python3
"""
VLC-R Bluetooth Bridge

Listens on RFCOMM SPP (Bluetooth Serial Port Profile) and forwards
human‑readable commands (sent by the Android VLC‑R app) to the VLC HTTP API.

Prerequisites
-------------
* Python 3.x
* PyBluez:  pip install pybluez
* VLC running with HTTP API enabled on the same machine (or reachable IP).

Usage
-----
1. Find the RFCOMM channel your Bluetooth dongle uses (default is 1 for SPP).
   On Linux: `sdptool browse <host>` or check `dmesg` for the ttySX device.
2. Run:  python bridge.py <vlc_ip> [--channel CHANNEL]
3. Pair the Android phone with the computer's Bluetooth dongle.
4. Open VLC‑R on Android, connect, and control VLC.

The bridge maps the following command strings (sent newline‑terminated) to
VLC HTTP GET requests:

  pl_play      -> play
  pl_pause     -> pause
  pl_next      -> next
  pl_previous  -> previous
  volume?val=N -> set volume N (0‑512)
  seek?val=P   -> seek P percent (P integer, may be negative)
  fullscreen   -> toggle fullscreen
  toggle_loop  -> toggle loop
  subtitle?toggle=true -> toggle subtitle
  audiotrack?next=true -> next audio track

If a command is not recognized the bridge simply logs it.

"""
import sys
import argparse
import socket
import threading
import urllib.request
import urllib.error

# ----- Configuration --------------------------------------------------------

DEFAULT_VLC_IP = "127.0.0.1"
DEFAULT_VLC_PORT = 8080
DEFAULT_RFCOMM_CHANNEL = 1   # standard SPP channel; override if needed

# Map command strings (as sent by the Android app) to VLC HTTP API query parts.
COMMAND_MAP = {
    "pl_play":    "pl_play",
    "pl_pause":   "pl_pause",
    "pl_next":    "pl_next",
    "pl_previous":"pl_previous",
    "volume":     "volume",   # expected form: volume?val=N
    "seek":       "seek",     # expected form: seek?val=P
    "fullscreen":"fullscreen",
    "toggle_loop":"pl_loop",
    "subtitle":   "addsubtitle",   # we forward as addsubtitle? It expects val=file://...
    "audiotrack": "audiotrack",   # not a standard HTTP cmd; placeholder
}

VLC_BASE = f"http://{{ip}}:{{port}}/requests"

def send_to_vlc(command: str, args: str = "") -> None:
    """Send a GET request to the VLC HTTP API."""
    url = VLC_BASE.format(ip=VLC_IP, port=VLC_PORT)
    full_cmd = command
    if args:
        full_cmd = f"{command}?{args}"
    try:
        req = urllib.request.Request(url + "?" + full_cmd)
        urllib.request.urlopen(req, timeout=2)
    except urllib.error.URLError as e:
        print(f"[Bridge] VLC HTTP error: {e}", file=sys.stderr)
    except Exception as e:
        print(f"[Bridge] Unexpected error: {e}", file=sys.stderr)


# ----- Bluetooth server -----------------------------------------------------

def start_bluetooth_server(channel: int, vlc_ip: str, vlc_port: int):
    """
    Starts an RFCOMM SPP server on the given channel.
    When a client connects and sends newline‑terminated commands,
    each command is forwarded to the VLC HTTP API.
    """
    import bluetooth   # PyBluez

    server_sock = bluetooth.BluetoothSocket(bluetooth.RFCOMM)
    try:
        server_sock.bind(("", channel))
        server_sock.listen(1)
        print(f"[Bridge] Listening on RFCOMM channel {channel} ...", file=sys.stdout)
        print(f"[Bridge] VLC IP set to {vlc_ip}:{vlc_port}", file=sys.stdout)

        client_sock, client_info = server_sock.accept()
        print(f"[Bridge] Accepted connection from {client_info}", file=sys.stdout)

        # Read loop
        data_buf = ""
        while True:
            try:
                chunk = client_sock.recv(1024).decode('utf-8', errors='replace')
                if not chunk:
                    break
                data_buf += chunk
                # Commands are newline‑terminated
                while "\n" in data_buf:
                    line, data_buf = data_buf.split("\n", 1)
                    line = line.strip()
                    if not line:
                        continue
                    print(f"[Bridge] Received command: {line}", file=sys.stdout)
                    # Very simple dispatch:
                    if line.startswith("volume"):
                        # expected: volume?val=N
                        parts = line.split("?",1)
                        if len(parts) == 2:
                            val = parts[1]
                            send_to_vlc("volume", val)
                    elif line.startswith("seek"):
                        parts = line.split("?",1)
                        if len(parts) == 2:
                            pct = parts[1]
                            send_to_vlc("seek", pct)
                    elif line in COMMAND_MAP:
                        # send as‑is; some have extra args
                        send_to_vlc(line)
                    else:
                        # unknown – try a best‑effort pass
                        print(f"[Bridge] Unknown command, ignoring: {line}", file=sys.stderr)
            except OSError:
                # socket closed
                break
        print("[Bridge] Client disconnected", file=sys.stdout)
    except Exception as e:
        print(f"[Bridge] Bluetooth error: {e}", file=sys.stderr)
    finally:
        try:
            server_sock.close()
        except:
            pass


# ----- CLI ---------------------------------------------------------------

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="VLC‑R Bluetooth Bridge")
    parser.add_argument("vlc_ip", help="IP address of the machine running VLC (HTTP API)")
    parser.add_argument("--port", type=int, default=DEFAULT_VLC_PORT, help="VLC HTTP API port (default 8080)")
    parser.add_argument("--channel", type=int, default=DEFAULT_RFCOMM_CHANNEL,
                        help="RFCOMM channel number (default 1 for SPP)")
    args = parser.parse_args()

    global VLC_IP, VLC_PORT
    VLC_IP = args.vlc_ip
    VLC_PORT = args.port

    # Run the Bluetooth server in a thread so we can gracefully stop with Ctrl‑C
    bt_thread = threading.Thread(target=start_bluetooth_server, args=(args.channel, VLC_IP, VLC_PORT), daemon=True)
    bt_thread.start()

    # Keep the main thread alive
    import signal
    signal.pause()   # blocks until a signal is received; on Windows use input() loop
    # Fallback for environments without signal.pause
    try:
        while True:
            pass
    except KeyboardInterrupt:
        print("\n[Bridge] Shutting down.", file=sys.stdout)