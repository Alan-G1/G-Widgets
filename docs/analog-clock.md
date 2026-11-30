# G•Clock Analog — первая реализация

- Kotlin, отдельный AppWidgetProvider, 2×2, изменение размера с сохранением квадратной области циферблата; цифровые часы не изменены.
- Четыре стиля по согласованному дизайну. Стрелки в стиле исходного изображения владельца: широкая контурная часовая, тонкая минутная и тонкая секундная. Векторные ресурсы используют палитру проекта; вид зависит от лаунчера и темы.
- Системные AnalogClock и TextClock не требуют периодического запуска процесса приложения. Частота отображения секунд зависит от системы.
- Обязательная конфигурация при добавлении, повторная конфигурация через лаунчер Android 12+, отмена через системную кнопку назад, сохранение выбора по appWidgetId и удаление при удалении виджета. Превью выбора использует реальные RemoteViews.
- Предпросмотр Android 12–14: previewLayout; Android 15+: существующий механизм setWidgetPreview.
- Нажатие на часы открывает приложение Часы, на дату — календарь (существующий механизм).
- Проверить на Pixel: все четыре стиля, отмена, несколько экземпляров, изменение размеров, полночь/часовой пояс, переключение темы, превью лаунчера, нажатия. Сборка ветки — G•Widgets DEV, отдельное приложение, устанавливается рядом со стабильным; подпись основной версии не используется.

Официальные источники Android Developers:
- https://developer.android.com/develop/ui/views/appwidgets
- https://developer.android.com/develop/ui/views/appwidgets/configuration
- https://developer.android.com/develop/ui/views/appwidgets/layouts
- https://developer.android.com/develop/ui/views/appwidgets/previews
- https://developer.android.com/reference/android/widget/AnalogClock
- https://developer.android.com/reference/android/widget/RemoteViews
