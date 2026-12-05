# G•Weather — источники и обновления

Open-Meteo: Best Match, ECMWF IFS, ECMWF AIFS, DWD ICON, NOAA GFS. Город выбирается вручную, модель наследуется из общей настройки или задаётся для экземпляра. Поддерживаются Classic и Plus, температура только в °C.

## Кэш

- Город, модель, стиль, ревизия и последний успешный ответ сохраняются по ID виджета.
- Смена города или эффективной модели очищает прежние показания; смена стиля сохраняет их.
- Старые настройки без revision мигрируют без потери данных.
- Запросы для одинаковых координат и модели объединяются в рамках одного запуска worker.
- WorkManager запрашивает обновление примерно каждые 30 минут. Android может отложить выполнение.
- При сбое сохраняются прежние показания; через два часа появляется индикатор устаревших данных.
- Временные сетевые ошибки допускают повторную попытку с backoff; HTTP 429 и клиентские ошибки сохраняют ограничения. Ручное обновление обходит только временную сетевую блокировку.

## Отображение

Classic и Plus используют согласованные размеры с G•Clock. Формат добавления 2×1, квадратный 2×2 доступен при изменении размеров. Геометрия фиксирована для допустимых температур −99…99 °C. Прозрачность меняет только фон, предпросмотр использует текущий кэш и реальные RemoteViews.

## Проверки

Смена города и модели, миграция старых виджетов, сетевые ошибки, ручное обновление, несколько экземпляров, светлая и тёмная темы, EN/RU, размеры и читаемость. Проверять Pixel Launcher и Smart Launcher.

## Документация

- [Open-Meteo](https://open-meteo.com/en/docs) · [Лицензия](https://open-meteo.com/en/license)
- [Конфигурация виджетов](https://developer.android.com/develop/ui/views/appwidgets/configuration)
- [Размеры](https://developer.android.com/develop/ui/views/appwidgets/layouts) · [RemoteViews](https://developer.android.com/reference/android/widget/RemoteViews)
- [Обновление виджетов](https://developer.android.com/develop/ui/views/appwidgets/advanced)
- [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
