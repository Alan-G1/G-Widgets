# Alpha-сборки G•Widgets

Одно приложение на телефоне: `com.marketwidget.rates`. Стабильный APK хранится в Releases, alpha — в артефактах GitHub Actions, и заменяет установленное приложение при обновлении. Отдельный DEV не используется. При установке alpha с большим versionCode обычный откат к более старому стабильному APK невозможен без специальной процедуры; следующий стабильный выпуск должен иметь versionCode выше всех предшествующих alpha.

- `main` — проверенный основной код; рабочая ветка аналоговых часов `feature/analog-clock` — согласованный источник alpha APK.
- При push CI выполняет тесты, подписывает APK существующим ключом из четырёх GW_* Secrets и сравнивает сертификат с v2.0.0, проверяет ID и название приложения.
- Скачивать только артефакт **G-Widgets-compatible-apk**; распаковать app-debug.apk и установить поверх G•Widgets, не удаляя приложение. Обычная локальная debug-подпись для обновлений не подходит.
- Для следующих задач согласовать доверенную ветку и обновить список в workflow. Прочие ветки выполняют проверку компиляции, но не публикуют APK.
- Приватный репозиторий не открывать до финального аудита и решения по ротации ключа. Repository secrets доступны доверенным workflow; ограничение условий CI не заменяет контроль доступа и защиту окружения.
- Android Developers: [Version your app](https://developer.android.com/studio/publish/versioning), [Sign your app](https://developer.android.com/studio/publish/app-signing), [How app updates work](https://developer.android.com/google/play/app-updates).
