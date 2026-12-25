<div align="center">
  <img src="assets/app-icon.png" width="112" height="112" alt="UPI StreamAlert Logo" style="border-radius: 24px;" />
  <h1>UPI StreamAlert</h1>
  <p>
    <strong>Real-time, ₹0-fee UPI donation alerts for OBS Studio, StreamElements &amp; YouTube Live.</strong>
  </p>

  <p>
    <a href="https://github.com/jaanedobhai/upi-stream-alert/releases/latest">
      <img src="https://img.shields.io/github/v/release/jaanedobhai/upi-stream-alert?label=Latest%20APK&color=30D158&style=for-the-badge" alt="Latest Release" />
    </a>
    <a href="https://github.com/jaanedobhai/upi-stream-alert/actions/workflows/build-apk.yml">
      <img src="https://img.shields.io/github/actions/workflow/status/jaanedobhai/upi-stream-alert/build-apk.yml?branch=main&label=Android%20CI&style=for-the-badge" alt="Android CI" />
    </a>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%E2%80%9335)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android Version" />
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="MIT License" />
    </a>
  </p>

  <p>
    <a href="https://github.com/jaanedobhai/upi-stream-alert/releases/latest/download/UPI-StreamAlert.apk"><strong>⬇️ Download Latest APK (v1.3.3)</strong></a>
    &nbsp;•&nbsp;
    <a href="https://github.com/jaanedobhai/upi-stream-alert/releases"><strong>📦 All Versions (v1.0.0 – v1.3.3)</strong></a>
    &nbsp;•&nbsp;
    <a href="#-quick-setup-guide"><strong>🚀 Setup Guide</strong></a>
    &nbsp;•&nbsp;
    <a href="CHANGELOG.md"><strong>📝 Changelog</strong></a>
  </p>
</div>

---

## Overview

**UPI StreamAlert** bridges incoming Android UPI payment notifications directly to your live stream overlay — with **zero payment gateway fees**, **zero third-party middleman**, and **no dedicated backend server required**.

When a viewer sends money via **PhonePe, Google Pay, Paytm, or BHIM UPI**, the Android companion app parses the donor's name and INR amount locally, dispatches the alert over an instant cloud channel (`ntfy.sh`, Firebase, or an optional self-hosted Node.js relay), and triggers:

1. **Animated OBS / StreamElements Banner** (`Raju Ali Khan ne ₹100 UPI kiye hain!`)
2. **Echo-Free Hindi/Indian TTS Voice** (StreamElements Polly / Kalpana voice)
3. **Automated YouTube Live Chat Thank-You Bot** with native Unicode italics (`𝘙𝘢𝘫𝘶 𝘈𝘭𝘪 𝘒𝘩𝘢𝘯 thanks for the ₹100 UPI boss😎😎.`)

---

## Architecture

```mermaid
flowchart LR
    A["UPI Payment<br/>(PhonePe / GPay / Paytm / BHIM)"] --> B["Android App<br/>NotificationListenerService + UPIParser"]
    B --> C{"Cloud Relay<br/>(Zero-Config Default)"}
    C -->|"Default: SSE"| D["ntfy.sh Channel"]
    C -->|"Optional: WebSocket"| E["Node.js Relay (server.js)"]
    C -->|"Optional: Realtime DB"| F["Firebase"]
    D --> G["StreamElements Custom Widget / OBS"]
    E --> G
    F --> G
    G --> H["On-Screen Card + Chime + TTS + YouTube Chat Bot"]
```

---

## Key Features

### 📱 Android Companion App (`android-app/`)
- **Multi-App UPI Parser:** Extracts donor name and INR amount from **PhonePe**, **Google Pay**, **Paytm**, **BHIM UPI**, and generic bank credit notifications, while filtering out outgoing debits and collect requests.
- **Smart Indian Name Formatter:** Normalizes uppercase/unspaced handles (e.g. `RAJUALIKHAN` → `Raju Ali Khan`, `aman_sharma` → `Aman Sharma`).
- **Cupertino Dark UI:** Symmetric pill actions, persistent on-device alert history, quick `₹100` & custom test alert builder, password-toggleable auth token, and Android 15/16 edge-to-edge inset support.
- **Android 16 Diagnostics & Catch-Up:** Built-in active shade catch-up on listener rebind and live listener diagnostics inside Settings.
- **Signed Release Builds:** Built via GitHub Actions with consistent `v1 + v2 + v3` APK signing and automated JUnit parser tests (`UPIParserTest`).

### 🎬 StreamElements & OBS Overlay (`streamelements-widget/`)
- **Zero-Server SSE Connection:** Connects out-of-the-box via `ntfy.sh` Server-Sent Events (with optional Node.js Socket.IO or Firebase modes).
- **Minimum Amount Threshold:** Configurable `minAmount` filter in StreamElements widget settings.
- **Single-Fire Chat Bot Guard:** Multi-layer deduplication + OBS-exclusive broadcaster check so live chat messages post **exactly once** even when the StreamElements dashboard editor is open in a browser.
- **Clean Single-Channel Audio:** Single-instance playback with `speechSynthesis` collision guard to prevent overlapping TTS echo.

---

## 📦 Downloads (APKs)

All prebuilt APKs — from the latest release back to the original `v1.0.0` builds — are published under **[GitHub Releases](https://github.com/jaanedobhai/upi-stream-alert/releases)**:

| Version | Type | Highlights | Download |
| --- | --- | --- | --- |
| **v1.3.3** *(Latest)* | Signed Release | PhonePe `"<NAME> has sent ₹X"` donor extraction + CI JUnit tests | [Download v1.3.3](https://github.com/jaanedobhai/upi-stream-alert/releases/latest/download/UPI-StreamAlert.apk) |
| **v1.3.2** | Signed Release | Dynamic extras inspection & status bar scroll clipping fix | [v1.3.2 Release](https://github.com/jaanedobhai/upi-stream-alert/releases/tag/v1.3.2) |
| **v1.3.1** | Signed Release | Active notification shade catch-up & diagnostics scanner | [v1.3.1 Release](https://github.com/jaanedobhai/upi-stream-alert/releases/tag/v1.3.1) |
| **v1.3.0** | Signed Release | Cupertino rounded UI polish, tactile scale animations & edge-to-edge insets | [v1.3.0 Release](https://github.com/jaanedobhai/upi-stream-alert/releases/tag/v1.3.0) |
| **v1.2.0** | Signed Release | Adaptive launcher icon, Android 16 FGS fix, token toggle & v1/v2/v3 signing | [v1.2.0 Release](https://github.com/jaanedobhai/upi-stream-alert/releases/tag/v1.2.0) |
| **v1.1.0** | Legacy Debug | Cupertino card overhaul, persistent history & custom alert builder | [v1.1.0 Release](https://github.com/jaanedobhai/upi-stream-alert/releases/tag/v1.1.0) |
| **v1.0.0 – v1.0.2** | Legacy Debug | Initial builds (`ntfy.sh` relay & early icon iterations) | [Browse Archive](https://github.com/jaanedobhai/upi-stream-alert/releases) |

---

## 🚀 Quick Setup Guide

### Step 1: Android App Setup
1. Download and install [`UPI-StreamAlert.apk`](https://github.com/jaanedobhai/upi-stream-alert/releases/latest/download/UPI-StreamAlert.apk) on your Android phone.
   > **Sideloading Note (Android 14/15/16):**
   > - If Google Play Protect prompts during install, tap **More details → Install anyway**.
   > - If **Notification Access** is greyed out, open **Settings → Apps → UPI StreamAlert → `⋮` (top right) → Allow restricted settings**, then grant Notification Access.
2. Open **UPI StreamAlert** and grant **Notification Access**.
3. *(Recommended for uninterrupted background listening)* Set **Battery Usage → Unrestricted / Allow background activity**.
4. Open **⚙️ Relay Server & Cloud Settings** and confirm your channel URL (e.g., a unique private `https://ntfy.sh/your_private_topic` URL) and tap **Save Settings**.
5. Tap **⚡ ₹100 Test** to verify your overlay receives alerts.

> **Android 15/16 Privacy Redaction Note:** On Android 15/16 devices, apps whose notifications contain masked bank account patterns (such as BHIM's `account(XX0614)`) may be redacted by the OS as `"Sensitive notification content hidden"` for third-party listeners. **PhonePe** payment alerts (`"<NAME> has sent ₹X to your bank account..."`) pass cleanly with full donor names.

---

### Step 2: StreamElements / OBS Overlay Setup
1. Go to **StreamElements Dashboard → Streaming Tools → Overlays → New Overlay → Add Widget → Static / Custom → Custom Widget**.
2. Open the widget editor and paste the contents of:
   - `HTML` ← [`streamelements-widget/widget.html`](streamelements-widget/widget.html)
   - `CSS` ← [`streamelements-widget/widget.css`](streamelements-widget/widget.css)
   - `JS` ← [`streamelements-widget/widget.js`](streamelements-widget/widget.js)
   - `Fields` ← [`streamelements-widget/widget.json`](streamelements-widget/widget.json)
3. In the widget's left-side Settings panel:
   - Set **Instant Zero-Config Cloud URL** to match the exact `ntfy.sh` URL configured in your Android app.
   - *(Optional)* Add your **StreamElements JWT Token** (from *Account Settings → Channels → Show Secrets*) to enable automated YouTube/Twitch live chat thank-you messages.
4. Save the overlay and add its URL as a **Browser Source** in **OBS Studio**.

*(Alternatively, you can load [`streamelements-widget/standalone-overlay.html`](streamelements-widget/standalone-overlay.html) directly in OBS without StreamElements.)*

---

### Step 3: Optional Self-Hosted Relay Server (`server/`)

If you prefer running your own Node.js + Socket.IO server instead of `ntfy.sh`:

```bash
cd server
npm install
AUTH_TOKEN=your_secret_token npm start
```

Deploy directly to Render using [`render.yaml`](render.yaml), then switch the widget's `connectionMode` to `websocket` and point both the app and widget to your deployed URL.

---

## 🛠️ Building & Testing Locally

```bash
cd android-app
./gradlew testReleaseUnitTest assembleRelease
```

The signed release APK is output to `android-app/app/build/outputs/apk/release/app-release.apk` (when `upi_release.keystore` is present in `android-app/app/`). Every push to `main` also runs unit tests and builds a signed release APK automatically via [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml).

---

## 📁 Repository Structure

```text
upi-stream-alert/
├── .github/workflows/
│   └── build-apk.yml              # Automated JUnit test + signed release APK CI
├── android-app/                   # Native Kotlin Android companion app
│   └── app/src/
│       ├── main/java/com/upialert/app/
│       │   ├── MainActivity.kt
│       │   ├── UPINotificationListenerService.kt
│       │   ├── UPIParser.kt       # Multi-app UPI & Indian name tokenizer
│       │   ├── NetworkClient.kt
│       │   ├── AlertHistoryManager.kt
│       │   ├── DonationAdapter.kt
│       │   └── DonationModel.kt
│       └── test/java/com/upialert/app/
│           └── UPIParserTest.kt   # Unit tests for PhonePe, BHIM, GPay & filters
├── streamelements-widget/         # OBS / StreamElements custom widget
│   ├── widget.html
│   ├── widget.css
│   ├── widget.js
│   ├── widget.json
│   └── standalone-overlay.html
├── server/                        # Optional self-hosted Node.js + Socket.IO relay
│   ├── server.js
│   ├── test-alert.js
│   └── package.json
├── assets/
│   └── app-icon.png
├── CHANGELOG.md
├── LICENSE
├── render.yaml
└── deploy.sh
```

---

## Disclaimer

This project is intended for streamers who want to display live alerts for their own incoming UPI payments. Configure a **private, hard-to-guess topic URL** when using public `ntfy.sh` channels so third parties cannot spoof test alerts to your stream overlay.

## License

Licensed under the [MIT License](LICENSE).
