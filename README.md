# Market Rates Widget (Android)

Небольшое Android-приложение с одним домашним виджетом:

- USD/RUB — официальный курс Банка России (XML daily rates).
- GRAM/USDT, MNT/USDT и BTC/USDT — последние цены **Bybit Spot** (публичный V5 API, без API-ключа).
- Автоматические цвета Material You на Android 12+ (системная палитра Pixel / Monet).
- Большая отдельная кнопка обновления.
- Автообновление через WorkManager раз в 15 минут, если Android и сеть позволяют выполнить задачу.
- Последние успешно полученные значения сохраняются локально и остаются видны при временной ошибке сети.

## Сборка APK

1. Откройте эту папку в Android Studio (Hedgehog или новее; рекомендуется актуальная версия).
2. Дождитесь синхронизации Gradle и установите Android SDK Platform 36, если Android Studio попросит.
3. Выберите **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Debug APK появится в `app/build/outputs/apk/debug/app-debug.apk`.

Также можно собрать из терминала из корня проекта командой `gradle assembleDebug`, если установлен совместимый Gradle (8.11.1) и Android SDK 36.

## Установка виджета

После установки приложения нажмите и удерживайте пустое место на главном экране Pixel → **Виджеты** → **Market Rates** → перетащите виджет на экран.

## Источники и важные особенности

- Bybit: `GET https://api.bybit.com/v5/market/tickers?category=spot&symbol=...`
- ЦБ РФ: `https://www.cbr.ru/scripts/XML_daily.asp`
- USD/RUB — официальный курс ЦБ, а не внутридневная биржевая котировка. В выходные и праздники он может оставаться прежним до следующей публикации.
- Для криптовалют используется поле `lastPrice` спотового рынка Bybit. API-ключ не нужен.
- Android может сдвигать фоновые задачи ради экономии батареи; ручная кнопка запускает немедленную задачу.

## Технические параметры

- Package: `com.marketwidget.rates`
- minSdk: 31 (Android 12+; required for system Monet palette colors)
- targetSdk: 35
- compileSdk: 36
- Java 17
