# Termux Tunnel Widget

A minimal, zero-network-permission Android home-screen widget and Quick Settings tile for controlling a Termux-hosted SSH reverse tunnel (such as remote ADB over Tailscale/SSH) with live status feedback.

## Features

- **Two Home-Screen Widgets**:
  - **Compact Card (`2×1`)**: Status dot, route subtitle, silent tap-to-refresh, and pill toggle button.
  - **Detail Card (`2×2`)**: Live status pill badge (`运行中` / `已停止` / `5555 失效` / `检测中` / `异常`), PID & timestamp, refresh icon, and full-width toggle button.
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
3. Place a control script at `~/.local/bin/adb-tunnel-ctl` (see [`scripts/adb-tunnel-ctl.example`](scripts/adb-tunnel-ctl.example)) and `chmod +x ~/.local/bin/adb-tunnel-ctl`.
4. Install the APK built by GitHub Actions, open **Tunnel Widget**, grant the Termux `RUN_COMMAND` permission, and add the desktop widget or Quick Settings tile.

## Control Script Output Protocol

The control script receives one argument (`start`, `stop`, `toggle`, or `status`) and prints a single status line to `stdout`:

```text
STATE=ON;ADB5555=UP;PID=12345;DETAIL=:5555 → :15555
```

Supported `STATE` values: `ON`, `OFF`, `NO_ADB`, `ERROR`.

## CI / Release Signing

GitHub Actions (`.github/workflows/build.yml`) compiles and verifies the APK automatically on every push. To sign with a persistent release keystore, configure repository secrets:

- `SIGNING_KEYSTORE_B64` (base64-encoded PKCS12 `.p12` or `.jks` keystore)
- `SIGNING_STORE_PASSWORD`
- `SIGNING_KEY_ALIAS`
- `SIGNING_KEY_PASSWORD`
