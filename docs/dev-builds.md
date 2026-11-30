# G•Widgets DEV

Один исходный код, два независимых приложения:

| Вариант | Application ID | Назначение |
| --- | --- | --- |
| debug (совместимая сборка CI) | com.marketwidget.rates | Основное приложение, оригинальный ключ |
| dev | com.marketwidget.rates.dev | Alpha/beta-тестирование, отдельная подпись |

Вариант dev наследует debug, добавляет applicationIdSuffix, versionNameSuffix, отдельные имена приложения/виджетов через source set. Namespace и полные имена классов провайдеров и конфигурационных Activity остаются прежними: android:configure задаёт имя класса, пакет берётся из провайдера. Данные и рабочие столы независимы. CI проверяет ID, название и корректность APK-подписи. Стабильный pipeline и проверка сертификата 2.0.0 сохранены.

## Установка

В Actions открой успешную сборку рабочей ветки и скачай G-Widgets-DEV-apk либо G-Widgets-DEV-apk-TEMPORARY-SIGNATURE. Распакуй ZIP, установи app-dev.apk. Основное приложение не удаляй. Если временная подпись отличается от предыдущей DEV, Android потребует удалить только DEV, не стабильную версию.

## Постоянная подпись DEV (однократная настройка владельцем)

Создай новый отдельный ключ на доверенном ПК вне репозитория, например интерактивной командой:

```powershell
keytool -genkeypair -v -keystore X:\G-Widgets-dev.jks -alias gwidgets-dev -keyalg RSA -keysize 3072 -validity 10000
```

Используй защищённый том, сильный пароль, резервную копию. Не используй оригинальный ключ G•Widgets. В Settings → Secrets and variables → Actions добавь четыре отдельных repository secrets:

- GW_DEV_KEYSTORE_BASE64 — base64 файла DEV keystore (кодирование, не шифрование).
- GW_DEV_STORE_PASSWORD — пароль хранилища.
- GW_DEV_KEY_ALIAS — alias.
- GW_DEV_KEY_PASSWORD — пароль ключа.

Не вставляй ключ/пароли в чат или Git. Можно передать значения через stdin в GitHub CLI. Доступ к DEV secrets предоставляется сборкам рабочих веток этого приватного репозитория; разрешай push только доверенным участникам. При отсутствии всех четырёх secrets CI создаёт явно маркированный временный DEV; при частичной настройке сборка завершится ошибкой, чтобы не менять подпись незаметно. После установки первой сборки с постоянным ключом сохраняй его и увеличивай versionCode для следующих alpha/beta. Первая миграция с временного DEV может потребовать удаления только DEV.

Локально: `gradle testDevUnitTest assembleDev --no-daemon`. Для постоянной подписи передай окружение GW_DEV_SIGNING_STORE_FILE, GW_DEV_SIGNING_STORE_PASSWORD, GW_DEV_SIGNING_KEY_ALIAS, GW_DEV_SIGNING_KEY_PASSWORD и GW_REQUIRE_DEV_SIGNING=true из защищённого хранилища.

Проверки на устройстве: установка рядом с 2.0.0; оба приложения и все виджеты в лаунчере; настройка часов и погоды в DEV; обновление DEV с тем же ключом без удаления. До проверки на устройстве результат не считается подтверждённым.

## Android Developers

- https://developer.android.com/build/build-variants
- https://developer.android.com/studio/publish/app-signing
- https://developer.android.com/reference/android/appwidget/AppWidgetProviderInfo
