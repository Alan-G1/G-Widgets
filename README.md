# G•Widgets

Русский · [English](README.en.md)

![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84)
[![Release](https://img.shields.io/badge/version-2.3.2-blue)](https://github.com/Alan-G1/G-Widgets/releases/latest)

Коллекция виджетов для рабочего стола Android в стиле Material 3 Expressive. Динамические цвета Material You, Google Sans, светлая и тёмная темы.

## Виджеты

| Виджет | Описание |
| --- | --- |
| G•Rates Classic | 11 валютных и криптовалютных пар, графики за 24 часа — 1 год |
| G•Rates Plus | Основная криптовалюта, большой график и до двух дополнительных котировок (alpha) |
| G•Clock | Цифровые часы Classic и Plus |
| G•Clock Discs | Часы с вращающимися цифрами |
| G•Clock Analog | Пять аналоговых циферблатов |
| G•Weather | Текущая погода, стили Classic и Plus |

Настройки и прозрачность фона можно задавать отдельно для каждого виджета.

В сборке `2.3.3-alpha07` у G•Clock Plus квадратная плашка минут, а у G•Rates Plus компактнее процент и больше боковые поля в формате с графиком и двумя карточками. В настройках котировок используются переключатели без значков.

## Установка

1. Скачайте APK из [Releases](https://github.com/Alan-G1/G-Widgets/releases/latest) (Android 12+).
2. Откройте приложение, затем добавьте нужный виджет через меню рабочего стола.

Новые версии устанавливаются поверх предыдущих при совпадении подписи.

## Источники данных

Котировки: [Банк России](https://www.cbr.ru/), [MOEX ISS](https://iss.moex.com/), [Bybit](https://bybit-exchange.github.io/docs/v5/intro).
Погода: [Open-Meteo](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); бесплатный API для некоммерческого использования).

## Сборка

Kotlin, Android SDK 36, JDK 17, Gradle 8.11.1, Python 3 и Pillow.

```bash
python3 tools/generate_launcher_icons.py
gradle testDebugUnitTest assembleDebug
```

[Сборки](https://github.com/Alan-G1/G-Widgets/actions) · [История версий](https://github.com/Alan-G1/G-Widgets/releases) · [Google Sans](app/src/main/res/raw/google_sans_ofl.txt) · [Иконки криптовалют](app/src/main/res/raw/web3icons_license.txt)
