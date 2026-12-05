# Сборки G•Widgets

- Стабильные APK — в [Releases](https://github.com/Alan-G1/G-Widgets/releases).
- Тестовые APK — в артефакте `G-Widgets-compatible-apk` в GitHub Actions. Устанавливать `app-release.apk` поверх приложения без удаления.
- Все распространяемые версии используют `com.marketwidget.rates`, исходный сертификат и возрастающий versionCode. Локальный debug APK не подходит для обновления официальной сборки.
- CI запускает модульные тесты, собирает release с R8 и проверяет сертификат относительно v2.0.0, манифест и размер APK. Mapping сохраняется отдельно для диагностики.
- Подпись доступна только main и явно разрешённым временным веткам приватного репозитория. После успешной публикации временные разрешения и объединённые ветки удаляются.
- Репозиторий остаётся приватным до завершения [аудита подписи](signing-migration.md).

[Версии Android](https://developer.android.com/studio/publish/versioning) · [Подпись APK](https://developer.android.com/studio/publish/app-signing) · [R8](https://developer.android.com/topic/performance/app-optimization/enable-app-optimization)
