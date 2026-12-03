# Component names are persisted by Android AppWidgetHost and WorkManager.
# Manifest entry points are also covered by AGP's generated keep rules.
-keep class com.marketwidget.rates.** extends android.appwidget.AppWidgetProvider { public <init>(); }
-keep class com.marketwidget.rates.** extends android.app.Activity { public <init>(); }
-keep class com.marketwidget.rates.RatesRefreshWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.marketwidget.rates.WeatherWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
# The enum identifiers are persisted in preferences. Retain their names and constants.
-keepclassmembers enum com.marketwidget.rates.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
