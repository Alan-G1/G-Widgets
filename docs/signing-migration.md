# Миграция подписи перед открытием репозитория

Не переводить репозиторий в public до завершения всех этапов. Старый ключ уже был записан в Git и должен считаться потенциально скомпрометированным; перенос в Secrets не устраняет предыдущую доступность ключа.

## 1. Резервная копия и Secrets (выполняет владелец)

Требуются Git, GitHub CLI и Python 3. Авторизуйся в GitHub CLI с правами владельца. Используй новый каталог на зашифрованном диске или томе вне репозитория. Скопируй резервную копию в отдельное защищённое хранилище; не публикуй её и не передавай ключи или пароли в чат.

```powershell
gh auth login
gh repo clone alan140503-hub/G-Widgets
cd G-Widgets
git switch security/signing-secrets
python tools/migrate_signing.py --backup-dir "X:\G-Widgets-signing-backup"
```

Замени X: на свой зашифрованный том. Скрипт берёт оригинальные файлы из проверенного коммита 2.0.0, проверяет локальную копию и передаёт значения напрямую в `gh secret set` через stdin. Base64 — лишь кодирование; GitHub Secrets обеспечивает защищённое хранение. После выполнения в Settings → Secrets and variables → Actions должны появиться четыре секрета: GW_KEYSTORE_BASE64, GW_STORE_PASSWORD, GW_KEY_ALIAS, GW_KEY_PASSWORD.

## 2. Проверка совместимости

На ветке security/signing-secrets вручную запусти Build G•Widgets APK через Actions → Run workflow (выбери ветку) либо:

```powershell
gh workflow run build-apk.yml --ref security/signing-secrets
```

Сборка проверит подпись нового APK посредством Android apksigner и сравнит SHA-256 сертификата с опубликованным APK v2.0.0. Только после успешной проверки допускается объединение с main. APK устанавливается поверх прежней версии при корректном versionCode и идентификаторе приложения; проверка на смартфоне остаётся обязательной при смене ключа.

Обычные push-сборки рабочих веток не получают ключ основной версии и публикуют отдельный G•Widgets DEV, который устанавливается рядом со стабильным приложением. Для совместимых обновлений DEV предусмотрена отдельная подпись; см. [docs/dev-builds.md](dev-builds.md). При отсутствии Secrets совместимая сборка прекращается, а не подписывается случайным ключом.

## 3. Очистка истории и переход к public

До переписывания истории: проверить резервную копию и подписанную сборку; сохранить метаданные Releases, теги и APK; согласовать остановку всех push. Проверить все исторические пути и архивы на ключи, пароли и прочие секреты. Использовать актуальный git-filter-repo с --sensitive-data-removal для всех затронутых веток и тегов. Старые коммиты и ссылки изменятся; PR refs и кэш GitHub могут потребовать обращения в GitHub Support. Старые клоны и копии нельзя очистить удалённо. Не восстанавливать их обратно в очищенную историю.

Рекомендуется безопасная ротация ключа до public. Для Android 12+ изучить APK Signature Scheme v3/v3.1 и apksigner rotate, включая выбор rotation-min-sdk-version и проверку обновления на API 31/32 и 33+. Не менять ключ обычной заменой без плана обновления. Проверка сертификата CI в дальнейшем должна учитывать согласованную цепочку ротации. Если ключ уже скопирован, никакая очистка истории не может сделать старый ключ снова секретным.

Перед открытием проверить также лицензии, исходники сторонних иконок, архивы, приватные данные и зависимости; настроить защиту ветки main и ограничение доступа к секретам. Публичный репозиторий не должен содержать закрытый ключ ни в исходниках, ни в доступной истории.

## Официальные материалы

- [Android Developers — Sign your app](https://developer.android.com/studio/publish/app-signing)
- [Android Developers — apksigner](https://developer.android.com/tools/apksigner)
- [GitHub — Using secrets in GitHub Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)
- [GitHub — Removing sensitive data from a repository](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)
