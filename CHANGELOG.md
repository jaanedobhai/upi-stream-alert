# Changelog

All notable releases of **UPI StreamAlert** are documented here. Prebuilt APKs for every version are available on the [GitHub Releases](https://github.com/jaanedobhai/upi-stream-alert/releases) page.

---

## [v1.3.3] - 2026-12-25 (Latest)
- **PhonePe Sender Extraction:** Added support for PhonePe's `"Money received — <NAME> has sent ₹<AMOUNT> to your bank account..."` notification format so real donor names appear instead of `"UPI Supporter"`.
- **Title Deduplication:** Prevented repeated notification title prefixes in `UPIParser`.
- **Unit Tests in CI:** Added JUnit tests (`UPIParserTest`) covering PhonePe, BHIM, Google Pay, and outgoing/request rejection, executed on every CI build via `./gradlew testReleaseUnitTest`.

## [v1.3.2] - 2026-12-05
- **Dynamic Extras Extraction:** Scans all `CharSequence` extras dynamically and preserves raw UPI diagnostics during active shade scans.
- **Status Bar Scroll Clip:** Fixed `NestedScrollView` clipping so scrolled content never bleeds behind the system status bar.

## [v1.3.1] - 2026-12-05
- **Active Shade Catch-Up:** Automatically checks recent active notifications on `onListenerConnected()` to recover missed alerts after OEM background kills.
- **Live Listener Diagnostics:** Added `"Scan Active Notifications"` button and event/package telemetry inside Settings.
- **Button Polish:** Refined `⚡ ₹100 Test` pill button label sizing to prevent ellipsis truncation.

## [v1.3.0] - 2026-12-04
- **Apple Cupertino UI Overhaul:** Symmetric `52dp` pill buttons, cohesive OLED surface palette, smooth accordion & modal transitions (`200ms–220ms` ease-out), tactile press scale feedback, and staggered alert history entry animations.
- **Android 15/16 Edge-to-Edge Insets:** Proper `WindowInsetsCompat` padding so the header clears the status bar cleanly.

## [v1.2.0] - 2026-12-04
- **Full Adaptive Icon:** Replaced legacy bordered icon with full-bleed adaptive icon (`mipmap-anydpi-v26` + `432×432` xxxhdpi foreground).
- **Android 16 FGS & Token Toggle:** Added `FOREGROUND_SERVICE_SPECIAL_USE`, runtime `POST_NOTIFICATIONS`, expanded BHIM 3.0 regexes, password visibility toggle for Auth Token, and v1 + v2 + v3 persistent release signing.

## [v1.1.0] - 2026-08-15
- **Persistent History & Custom Test Builder:** Local alert log persistence, Apple-style dark cards, collapsible server settings accordion, and interactive Custom Alert dialog.

## [v1.0.2] - 2026-08-14
- **Custom Launcher Icon Build:** Added custom emerald/gold rupee launcher icon assets.

## [v1.0.1] - 2026-08-14
- **Zero-Config Instant Cloud Relay:** Default `ntfy.sh` SSE relay integration and initial parser improvements.

## [v1.0.0] - 2026-08-14
- **Initial Release:** Android `NotificationListenerService`, OBS/StreamElements custom widget, and optional Node.js + Socket.IO relay server.
