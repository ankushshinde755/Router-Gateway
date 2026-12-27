# Router Gateway (Router Portal for Android)

[![Release](https://img.shields.io/github/v/release/ankushshinde755/Router-Gateway?style=flat-square&label=RELEASE&color=2563EB)](https://github.com/ankushshinde755/Router-Gateway/releases/latest)
[![Release APK](https://img.shields.io/badge/RELEASE%20APK-300%20KB-00C853?style=flat-square)](https://github.com/ankushshinde755/Router-Gateway/releases/latest)
[![Get it on Obtainium](https://img.shields.io/badge/GET%20IT%20ON-OBTAINIUM-8E24AA?style=flat-square)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.ankush.routerportal%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fankushshinde755%2FRouter-Gateway%22%2C%22author%22%3A%22ankushshinde755%22%2C%22name%22%3A%22Router%20Portal%22%7D)
[![License](https://img.shields.io/badge/LICENSE-MIT-F57C00?style=flat-square)](LICENSE)

> **1-Tap Download:** [Download Latest Release APK](https://github.com/ankushshinde755/Router-Gateway/releases/latest)

An ultra-lightweight (~300 KB R8-minified APK), pure-Android SDK client for managing local Wi-Fi routers (TP-Link, Airtel, JioFiber, Asus, D-Link, OpenWrt, and any RFC1918 gateway IP) engineered for Wi-Fi process binding, hardware-backed encryption, biometric fingerprint protection, and strict private-LAN isolation.

## Features

- **Ultra-Lightweight Pure SDK Footprint:** Built with 100% native Android SDK classes (`WebView`, `BiometricPrompt`, `AndroidKeyStore`, `ConnectivityManager`) and `kotlin-stdlib` only. Zero Jetpack Compose, AndroidX, or third-party bloat.
- **Wi-Fi Process Binding & Auto Gateway Detection:** Locks app network traffic to the active Wi-Fi interface (`ConnectivityManager.bindProcessToNetwork`) so local gateway IPs (`192.168.1.1`, `192.168.0.1`, `10.0.0.1`) load reliably even while Mobile Data is active.
- **Encrypted Credential Vault & Auto-Fill:** Stores router admin username, password, and custom gateway IP locally in a 256-bit AES-GCM vault with React/DOM-compatible native setter auto-fill locked strictly to your local gateway IP.
- **Two-Tier Navigation Dock & Desktop Mode:** Scrollable router section tabs with active blue highlighting (*Home*, *Status*, *Wi-Fi*, *Devices*, *Network*, *Security*, *Reboot*) plus a dedicated utility bar (*Back*, *Desktop: ON/OFF* with 1150px viewport injection, *Lock: ON/OFF*, *Top*, and *Reload*).
- **Collapsible Full-Screen HUD:** Hide or restore the top bar and bottom dock anytime (*Hide* / *UI*).

## Security & Privacy Architecture

- **Hardware-Backed AES-256-GCM Encryption:** Router admin credentials, custom gateway IP, and auto-lock state are encrypted via `AndroidKeyStore` (256-bit AES-GCM with a randomized 12-byte IV per write).
- **Biometric Fingerprint Lock & Screen Protection:** Native `BiometricPrompt` (`BIOMETRIC_STRONG` + device PIN/pattern fallback), configurable automatic re-lock on backgrounding (`onStop()`), and `WindowManager.LayoutParams.FLAG_SECURE` to block screenshots and Recent Apps previews.
- **Strict LAN Sandbox & Zero-Backup Policy:** Blocks all external internet navigation (`shouldOverrideUrlLoading`), validates private RFC1918 IPv4 addresses, restricts self-signed TLS allowance strictly to the local gateway IP, disables third-party cookies and file/content URI access, and blocks cloud/USB backups (`android:allowBackup="false"`).

## Installation via Obtainium

1. Install [Obtainium](https://github.com/ImranR98/Obtainium).
2. Tap the **Get it on Obtainium** badge at the top of this page, or paste this URL inside Obtainium:
   ```text
   https://github.com/ankushshinde755/Router-Gateway
   ```
3. Obtainium automatically tracks `vX.Y.Z` GitHub Releases and installs `Router-Portal-vX.Y.Z.apk`.

## Repository Layout

```text
Router-Gateway/
+-- app/
|   +-- src/main/
|   |   +-- AndroidManifest.xml
|   |   +-- kotlin/com/ankush/routerportal/MainActivity.kt
|   |   +-- res/values/themes.xml
|   |   +-- res/xml/data_extraction_rules.xml
|   |   +-- res/xml/network_security_config.xml
|   +-- proguard-rules.pro
+-- .gitignore
+-- LICENSE
+-- README.md
+-- release.sh
```

## License

MIT License
