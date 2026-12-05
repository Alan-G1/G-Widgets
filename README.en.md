# G•Widgets

[Русский](README.md) · English

![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84)
[![Release](https://img.shields.io/badge/version-2.3.2-blue)](https://github.com/Alan-G1/G-Widgets/releases/latest)

A collection of Android home screen widgets with Material 3 Expressive design, dynamic Material You colors, Google Sans, and light and dark themes.

## Widgets

| Widget | Description |
| --- | --- |
| G•Rates Classic | 11 currency and crypto pairs, charts from 24 hours to 1 year |
| G•Rates Plus | Main cryptocurrency, large chart and up to two additional quotes (alpha) |
| G•Clock | Classic and Plus digital clocks |
| G•Clock Discs | Clock with rotating digits |
| G•Clock Analog | Five analog clock faces |
| G•Weather | Current weather, Classic and Plus styles |

Widget settings and background transparency can be customized individually.

In `2.3.3-alpha07`, G•Clock Plus has a square minute tile. G•Rates Plus uses a smaller percentage badge in compact mode and wider side padding in the two-card chart layout. Rate settings use icon-free switches.

## Installation

1. Download the APK from [Releases](https://github.com/Alan-G1/G-Widgets/releases/latest) (Android 12+).
2. Open the app, then add a widget from your home screen's widget picker.

Updates can be installed over previous versions signed with the same certificate.

## Data sources

Market data: [Bank of Russia](https://www.cbr.ru/eng/), [MOEX ISS](https://iss.moex.com/), [Bybit](https://bybit-exchange.github.io/docs/v5/intro).
Weather: [Open-Meteo](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); free API for non-commercial use).

## Build

Kotlin, Android SDK 36, JDK 17, Gradle 8.11.1, Python 3, and Pillow.

```bash
python3 tools/generate_launcher_icons.py
gradle testDebugUnitTest assembleDebug
```

[Builds](https://github.com/Alan-G1/G-Widgets/actions) · [Release history](https://github.com/Alan-G1/G-Widgets/releases) · [Google Sans](app/src/main/res/raw/google_sans_ofl.txt) · [Crypto icons](app/src/main/res/raw/web3icons_license.txt)
