# G•Widgets

Version 2.0.0-alpha01 — development branch, not a stable release.

Android 12+ widget collection with Material You colors, dark/light themes, native widget picker previews.

- **G•Rates:** USD/RUB, EUR/RUB, CNY/RUB and GRAM, MNT, BTC, ETH / USDT. Rates from Bank of Russia and Bybit; source charts and cache retained.
- **G•Clock:** system time and date via Android TextClock, no background polling.
- **G•Weather:** city selected manually during widget setup; temperature, feels-like, next three hourly forecast values and precipitation probability. Tap the city to change it, footer to refresh. Each weather widget has its own city and cached data. Open-Meteo (https://open-meteo.com/) data, CC BY 4.0; free endpoint for non-commercial use only.

On the home screen, long-press empty space → Widgets → G•Widgets. Android 12+ uses scalable preview layouts; Android 15+ generated previews are published after opening the app. Preview values are samples.

Application ID remains com.marketwidget.rates, existing rates provider unchanged. Java 17 and Kotlin 2.2.21 coexist. compileSdk 36, targetSdk 35, minSdk 31. Build: python3 tools/generate_launcher_icons.py, then gradle assembleDebug with Gradle 8.11.1. Stable debug signing inherited from 1.3.0 for update compatibility; migration to secure CI secrets is pending and must be planned separately. Do not redistribute signing materials.

This alpha is not a completed security audit remediation or full Kotlin migration.

Rate quotes marked with * are cached or stale; a partial source update is explicitly labeled. CI runs initial weather-code unit tests. Signing migration, historical time-axis preservation, comprehensive rate parser tests, and device validation are still pending.
