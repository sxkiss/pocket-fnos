<div align="center">

# 🐮 Pocket fnOS

**Run full fnOS on your Android phone — no root required**

[![Platform](https://img.shields.io/badge/platform-Android%2010%2B-green.svg)](https://github.com/sxkiss/pocket-fnos/releases)
[![Arch](https://img.shields.io/badge/arch-arm64-blue.svg)](https://github.com/sxkiss/pocket-fnos/releases)
[![Release](https://img.shields.io/github/v/release/sxkiss/pocket-fnos?color=orange)](https://github.com/sxkiss/pocket-fnos/releases)
[![License](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)

[Download](#-download) • [Usage](#-usage) • [How It Works](#how-it-works) • [中文](README.md)

</div>

---

> ## ⚠️ Disclaimer
>
> **This project is for learning and research purposes only.**
> fnOS and related trademarks belong to their original owners. This project is not affiliated with the fnOS team.
> Use responsibly and in compliance with applicable laws.

---

## 📝 Introduction

Pocket fnOS runs the full fnOS NAS system on your Android phone via an embedded ARM virtual machine — turning your phone into a portable NAS.

- 🎯 **Full system**: real kernel + systemd, all fnOS services boot natively
- 🔒 **No root**: runs with normal app permissions, data stays in app-private storage
- 💾 **Dual disks**: system disk and data disk are separate; resetting keeps your data
- ⚙️ **Configurable**: CPU, memory and port mappings adjustable in-app
- 🌐 **LAN access**: any device on the same Wi-Fi can reach the NAS

## ✨ Features

| Feature | Description |
|---------|-------------|
| One-tap install | Automatic installer with scripted answers |
| Resource config | Memory / CPU sliders with recommended values |
| Port mapping | Expose any service inside fnOS to the network |
| Web admin | Built-in WebView console, or access via LAN browser |
| Resumable download | System image download supports resume |

## 📲 Download

Get the latest APK from the [Releases page](https://github.com/sxkiss/pocket-fnos/releases).

**Requirements**: arm64 device · Android 10+ · 6GB+ RAM recommended · 9GB+ free storage

## 🚀 Usage

1. Install the app — compatibility check runs automatically
2. Download the fnOS image (~1.2GB, resumable)
3. Tap "Start" — first run installs the system automatically (be patient)
4. Open the admin console and create your admin account

## Troubleshooting & Logs

If startup fails, freezes, or goes black, check the logs first - most issues can be pinpointed there.

### Log Paths

| File | Path | Description |
|---|---|---|
| `log.txt` | `/storage/emulated/0/Android/data/cn.sxkiss.pocketfnos/files/log.txt` | Main app log: startup, version checks, errors (2MB rolling; older log is `log.old.txt`) |
| `console.log` | `/storage/emulated/0/Android/data/cn.sxkiss.pocketfnos/files/vm/console.log` | QEMU serial output: GRUB, kernel boot, full install/service process |

Open the path above with a file manager to view/export. When reporting an issue, send both files.

For a list of common log messages and their meanings, see the Chinese version of this README.

## 🔧 How It Works

Full-system virtualization with QEMU — not a container, not a shell:

```
qemu-system-aarch64 (bionic build) → UEFI → GRUB → kernel → systemd → fnOS
```

- Kernel/initrd are extracted from the ISO to boot the text-mode installer directly
- QEMU user-mode NAT with port forwarding provides LAN access
- R8 obfuscation on release builds; fixed signing certificate for seamless upgrades

## 📱 Screenshots

<div align="center">

**App main screen — all steps done, fnOS running**

<img src="docs/images/preview-app.jpg" width="280" alt="App main screen">

**Inside fnOS — device info**

<img src="docs/images/preview-fnos.jpg" width="280" alt="fnOS device info">

</div>

## ☕ Donate

If this project helps you, feel free to buy the author a coffee~

<div align="center">
<img src="docs/images/donate.png" width="320" alt="Donate">
</div>

## 📄 License

[MIT](LICENSE)
