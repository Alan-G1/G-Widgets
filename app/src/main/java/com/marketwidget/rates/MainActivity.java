package com.marketwidget.rates;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Button refresh = findViewById(R.id.refresh_now);
        refresh.setOnClickListener(view -> {
            RatesStore.setStatus(this, "Обновляем котировки…");
            WidgetRenderer.updateAll(this);
            RefreshScheduler.refreshNow(this);
        });
        RefreshScheduler.schedulePeriodic(this);
        RefreshScheduler.refreshNow(this);
    }
}
