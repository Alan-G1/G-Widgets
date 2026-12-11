# G•Widgets

<p align="center">
  <img src="docs/images/glass-color.png" width="49%" alt="Glass widgets - color">
  <img src="docs/images/glass-mono.png" width="49%" alt="Glass widgets - monochrome">
</p>

<p align="center">
  <img src="docs/images/readme-header.png" width="100%" alt="G•Widgets widgets preview">
</p>

[Русский](README.md) · English

![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84)
[![Release](https://img.shields.io/badge/version-3.0.2-blue)](https://github.com/Alan-G1/G-Widgets/releases/latest)

A collection of Android home screen widgets in Material 3 Expressive and Glass styles, with dynamic Material You colors, Google Sans, and light and dark themes.

## Widgets

| Widget | Description |
| --- | --- |
| G•Rates Classic | 13 currency and crypto pairs, charts from 24 hours to 1 year |
| G•Rates Plus | Main currency or cryptocurrency, chart and up to two additional quotes |
| G•Clock | Classic and Plus digital clocks |
| G•Clock Discs | Clock with rotating digits |
| G•Clock Analog | Five analog clock faces |
| G•Weather | Current weather, Classic and Plus styles |
| G•Search | Google Search and Lens, Classic, Plus I, Plus II and Plus III, with a choice of assistant in the Plus styles |

Appearance settings offer shared and per-widget Material / Glass styles, Material transparency, Glass blur (0–10%), a global light or dark Glass text color, and a wallpaper preview.

## Installation

1. Download the APK from [Releases](https://github.com/Alan-G1/G-Widgets/releases/latest) (Android 12+).
2. Open the app, then add a widget from your home screen's widget picker.

**Version 2.3.4 introduces a new signing certificate.** To move from 2.3.3 or earlier, uninstall the old app and install the new APK. Settings and placed widgets must be restored. Subsequent releases signed with the new certificate support in-place updates. Download APKs only from the official repository.

## Glass style

Enable the G•Widgets Glass accessibility service in Android settings for background refraction and blur. The service captures the area behind widgets on the home screen and processes it locally. The app does not save raw screenshots to disk or send them over the network. Widgets use Material when the service is disabled. The G•Search glass search chooser uses native window blur without screen capture and stays translucent if blur is unavailable.

## Data sources

Market data: [Bank of Russia](https://www.cbr.ru/eng/), [MOEX ISS](https://iss.moex.com/), [Bybit](https://bybit-exchange.github.io/docs/v5/intro).
Weather: [Open-Meteo](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); free API for non-commercial use).
