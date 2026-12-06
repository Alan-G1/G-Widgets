# Сборка G•Widgets

Android SDK 36, JDK 17, Gradle 8.11.1, Python 3 и Pillow.

```bash
python3 tools/generate_launcher_icons.py
gradle testDebugUnitTest assembleRelease
```

CI проверяет тесты и release-сборку с R8 без ключей распространения. Локальный APK не предназначен для обновления официальной версии.

Подписание официального release APK выполняется отдельной задачей CI после успешной сборки и тестов, только для main через окружение release-signing. Сертификат проверяется по закреплённому SHA-256; ключ не передаётся Gradle. С версии 2.3.4 действует новый сертификат.

Подписанные APK доступны в [Releases](https://github.com/Alan-G1/G-Widgets/releases).

[Android app signing](https://developer.android.com/studio/publish/app-signing) · [R8](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization)
