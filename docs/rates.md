# G•Rates Classic

Одиннадцать инструментов, выбор источника валют (ЦБ РФ или MOEX ISS), порядок и периоды 24ч, 7д, 30д, 90д, 1г сохраняются по ID виджета. При открытии настроек из приложения выбирается размещённый экземпляр; шаблон новых виджетов доступен отдельно.

Кэш котировок общий по инструменту и источнику; история — дополнительно по периоду. TRX/USDT и XRP/USDT выключены по умолчанию. Worker объединяет запросы активных экземпляров, получает пакет Bybit Spot для нескольких пар, при необходимости использует резервный хост. При ошибке сохраняется последний успешный ответ. Графики используют реальные временные метки; старый кэш без меток заменяется при следующей успешной загрузке. Смена периода сразу обновляет заголовок и использует кэш выбранного периода; недостающая история загружается отдельно.

Автообновление запрашивается примерно каждые 20 минут. Свежие котировки и история переиспользуются; ручное обновление запрашивает новые данные. Фактический трафик и расход батареи зависят от набора инструментов, сети и лаунчера.

[Bybit Spot tickers](https://bybit-exchange.github.io/docs/v5/market/tickers) · [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work) · [Настройки виджетов](https://developer.android.com/develop/ui/views/appwidgets/configuration)

## G•Rates Plus

An independent widget with a primary asset and up to two optional secondary assets. Any slot accepts cryptocurrencies or USD/RUB, EUR/RUB, and CNY/RUB. Fiat pairs use official Bank of Russia rates. Quotes and history are shared with G•Rates Classic for matching instruments, sources, and periods.

- Compact: logo, symbol, large price, change badge and read-only period label; no chart or period button.
- Medium and tall: primary chart, compact period control, horizontal secondary cards with independent change badges.
- Wide and tall: chart with price scale, five period controls and two side-by-side secondary cards.
- Secondary cards have a 6 dp gap and use Android's system widget inner corner radius. No secondary sparklines.
- All percentage changes refer to the same selected period. Tapping a secondary asset promotes it to the primary position.

Responsive layouts use actual host dimensions, not launcher grid counts. See [Android widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts), [widget enhancements](https://developer.android.com/develop/ui/views/appwidgets/enhance) and [RemoteViews](https://developer.android.com/reference/android/widget/RemoteViews).
