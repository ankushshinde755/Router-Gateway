# Router Gateway (Router Portal for Android)

[![Add to Obtainium](https://img.shields.io/badge/Obtainium-Add%20App-2563EB?style=for-the-badge)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.ankush.routerportal%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fankushshinde755%2FRouter-Gateway%22%2C%22author%22%3A%22ankushshinde755%22%2C%22name%22%3A%22Router%20Portal%22%7D)

A lightweight, pure-SDK native Android client for managing local Wi-Fi routers (TP-Link, Airtel, JioFiber, Asus, D-Link, OpenWrt, and any RFC1918 gateway IP) without mobile-data routing conflicts or browser viewport issues.

## Key Features

- **Wi-Fi Process Binding:** Locks app network traffic to the active Wi-Fi interface (`ConnectivityManager.bindProcessToNetwork`) so local gateway IPs (`192.168.1.1`, `192.168.0.1`, `10.0.0.1`) load reliably even while Mobile Data is active.
- **Auto Gateway Detection:** Detects your Wi-Fi router's default IPv4 gateway automatically with support for custom private LAN IPs.
- **Hardware-Backed Credential Vault:** Encrypts router admin username, password, and custom gateway IP with 256-bit AES-GCM via `AndroidKeyStore`.
- **Biometric & PIN Lock:** Protects credentials with `BiometricPrompt` (fingerprint / face / device PIN) and optional auto-lock on minimize (`Lock: ON/OFF`).
- **Strict LAN Sandbox & Privacy:** Blocks external internet redirects, blocks screenshots and Recent Apps previews (`FLAG_SECURE`), disables cloud/USB backups, and locks auto-fill strictly to your local gateway IP.
- **Two-Tier Bottom Dock & Desktop Mode:** Quick-jump router section pills (*Home*, *Status*, *Wi-Fi*, *Devices*, *Network*, *Security*, *Reboot*), 1150px Desktop viewport toggle, and full-screen mode.

## Installation via Obtainium

1. Install [Obtainium](https://github.com/ImranR98/Obtainium).
2. Tap the **Add to Obtainium** badge above, or paste this URL inside Obtainium:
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
