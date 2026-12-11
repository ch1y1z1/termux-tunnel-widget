# Termux Tunnel Widget

A minimal, zero-network-permission Android home-screen widget and Quick Settings tile for controlling a Termux-hosted SSH reverse tunnel (such as remote ADB over Tailscale/SSH) with live status feedback.

## Features

- **One-Tap Post-Reboot ADB Recovery (v1.1.0)**: After a reboot, non-rooted devices lose the adbd TCP listener. The widget detects this (`NO_ADB` state) and its toggle button morphs into **一键恢复**: tapping it opens a self-driving recovery sheet that deploys the control script, auto-discovers the wireless-debugging TLS port via parallel loopback TCP port scanning and concurrent `adb connect` probing (immune to Android SELinux `/proc/net` restrictions and VPN mDNS filtering, with `/proc/net` uid-2000 fast path where readable), connects without any port typing, activates `adb tcpip` on a **random high port** (`20000–31999`, recorded in `~/.local/state/adb-tunnel/tcpip-port`), relaunches Shizuku-Next, releases the Termux transport, and restarts the reverse tunnel against that port. If wireless debugging is off, the sheet deep-links to developer options and auto-resumes on return. Manual port entry exists only as a hidden fallback.
- **Boot-Time State Refresh**: A `BOOT_COMPLETED` receiver refreshes widget state after reboot so the orange recovery prompt is accurate at first unlock.
- **Two Home-Screen Widgets**:
  - **Compact Card (`2×1`)**: Status dot, route subtitle, silent tap-to-refresh, and pill toggle button.
  - **Detail Card (`2×2`)**: Live status pill badge (`运行中` / `已停止` / `ADB 失效` / `检测中` / `异常`), PID & timestamp, refresh icon, and full-width toggle button.
- **Native Quick Settings Tile**: Toggle the tunnel directly from Android's notification shade with live subtitle updates.
- **Light & Dark Adaptive UI**: Rounded card styling (`24dp`) with subtle borders for modern Android / ColorOS / Material desktops.
- **Silent Background Execution**: Uses Termux's official `com.termux.RUN_COMMAND` API with `RUN_COMMAND_BACKGROUND=true` and `PendingIntent` result callback — no terminal popup window.
- **Zero Private Data & Zero Internet Permission**: No `INTERNET` permission requested; SSH keys, host IPs, and tunnel logic stay strictly inside Termux.

## Setup

1. Install **Termux** from F-Droid or GitHub Releases.
2. Enable external app commands in Termux:
   ```bash
   mkdir -p ~/.termux
   grep -q '^allow-external-apps' ~/.termux/termux.properties 2>/dev/null \
     && sed -i 's/^allow-external-apps.*/allow-external-apps = true/' ~/.termux/termux.properties \
     || echo 'allow-external-apps = true' >> ~/.termux/termux.properties
   termux-reload-settings
   ```
3. Place a control script at `~/.local/bin/adb-tunnel-ctl` (see [`scripts/adb-tunnel-ctl.example`](scripts/adb-tunnel-ctl.example)) and `chmod +x ~/.local/bin/adb-tunnel-ctl`. (Since v1.1.0 the app self-deploys and overwrites this script from its bundled asset on each recovery run, so manual edits belong in the repo, not on-device.)
4. Install the APK built by GitHub Actions, open **Tunnel Widget**, grant the Termux `RUN_COMMAND` permission, and add the desktop widget or Quick Settings tile.

## Control Script Output Protocol

The control script receives one argument (`start`, `stop`, `toggle`, `status`, `probe`, `restore [tlsPort]`, or `version`) and prints a single status line to `stdout`:

```text
STATE=ON;ADB5555=UP;PID=12345;PORT=51234;DETAIL=:51234 → :15555
```

Supported `STATE` values: `ON`, `OFF`, `NO_ADB`, `ERROR` (plus `TCPIP_UP` / `TLS_FOUND` / `NO_TLS` for `probe`). `ADB5555` is a legacy key meaning "adbd tcpip listener alive", regardless of the actual random high port. Restore errors carry `STAGE=SCAN|CONNECT|TCPIP|TUNNEL` for precise attribution, and `WARN=SHIZUKU` when the optional Shizuku relaunch could not be confirmed.

## CI / Release Signing

GitHub Actions (`.github/workflows/build.yml`) compiles and verifies the APK automatically on every push. To sign with a persistent release keystore, configure repository secrets:

- `SIGNING_KEYSTORE_B64` (base64-encoded PKCS12 `.p12` or `.jks` keystore)
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`
