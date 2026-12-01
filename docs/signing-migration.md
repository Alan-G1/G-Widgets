# Подпись и безопасность G•Widgets

## Выполнено

- Владелец создал зашифрованную резервную копию исходного ключа и конфигурации.
- Четыре Secrets GW_KEYSTORE_BASE64, GW_STORE_PASSWORD, GW_KEY_ALIAS, GW_KEY_PASSWORD настроены.
- Подпись нового APK совпала с сертификатом опубликованного v2.0.0; проверка автоматизирована.
- Материалы подписи удалены из актуального дерева; история веток и тегов переписана 1 декабря 2026 года, опубликованные APK сохранены.
- Контрольные сборки после очистки прошли.
- Серверные ссылки старых PR и кеш GitHub не очищались через поддержку по решению владельца. Старый ключ считается потенциально скомпрометированным; не открывать репозиторий до решения по ротации и финального аудита.

## Сборка

См. [Alpha-сборки](alpha-builds.md). Сохранять существующий applicationId, сертификат и идентификаторы провайдеров. При отсутствии Secrets совместимая сборка прекращается. Не передавать ключи и пароли через чат, Git, логи или артефакты. Сохранять резервную копию в VeraCrypt; не использовать старые клоны с прежней историей для push.

## Перед открытием репозитория

Проверить все refs и исторические объекты, кеш и старые PR, лицензии, исходники сторонних ресурсов, приватные данные и зависимости. Безопасно ротировать ключ с проверкой цепочки подписи Android APK Signature Scheme v3/v3.1, включая API 31/32 и 33+. Не менять ключ обычной заменой без плана обновления. Проверка сертификата CI должна учитывать согласованную цепочку ротации. Настроить ограничение доступа и защиту ветки main. Полная серверная очистка и ротация пока отложены.

- [Android Developers — Sign your app](https://developer.android.com/studio/publish/app-signing)
- [Android Developers — apksigner](https://developer.android.com/tools/apksigner)
- [GitHub — Using secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)
- [GitHub — Removing sensitive data](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
