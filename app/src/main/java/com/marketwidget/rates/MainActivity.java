package com.marketwidget.rates;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String[] PREF_KEYS = {
            RatesStore.SHOW_USD,
            RatesStore.SHOW_EUR,
            RatesStore.SHOW_CNY,
            RatesStore.SHOW_GRAM,
            RatesStore.SHOW_MNT,
            RatesStore.SHOW_BTC,
            RatesStore.SHOW_ETH
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        View root = findViewById(R.id.main_root);
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.statusBars()
                            | WindowInsets.Type.navigationBars()
                            | WindowInsets.Type.displayCutout());
            view.setPadding(baseLeft, baseTop + bars.top,
                    baseRight, baseBottom + bars.bottom);
            return insets;
        });

        int[] switchIds = {
                R.id.show_usd,
                R.id.show_eur,
                R.id.show_cny,
                R.id.show_gram,
                R.id.show_mnt,
                R.id.show_btc,
                R.id.show_eth
        };

        CompoundButton[] switches = new CompoundButton[switchIds.length];
        for (int i = 0; i < switchIds.length; i++) {
            switches[i] = findViewById(switchIds[i]);
            switches[i].setChecked(RatesStore.prefs(this).getBoolean(PREF_KEYS[i], true));
        }
        updateSelectionCount(switches);

        for (int i = 0; i < switches.length; i++) {
            final int index = i;
            switches[i].setOnCheckedChangeListener((button, checked) -> {
                if (!hasAnySelection(switches)) {
                    button.setChecked(true);
                    Toast.makeText(this, "Выберите хотя бы один инструмент", Toast.LENGTH_SHORT).show();
                    return;
                }

                RatesStore.prefs(this).edit()
                        .putBoolean(PREF_KEYS[index], checked)
                        .apply();
                updateSelectionCount(switches);
                WidgetRenderer.updateAll(this);
            });
        }

        Button refresh = findViewById(R.id.refresh_now);
        refresh.setOnClickListener(view -> {
            RatesStore.setStatus(this, "Обновляем котировки…");
            WidgetRenderer.updateAll(this);
            RefreshScheduler.refreshNow(this);
            Toast.makeText(this, "Обновление котировок запущено", Toast.LENGTH_SHORT).show();
        });

        WidgetPreviews.publish(this);
        WidgetRenderer.updateAll(this);
        android.appwidget.AppWidgetManager widgets = android.appwidget.AppWidgetManager.getInstance(this);
        new ClockWidgetProvider().onUpdate(this, widgets,
                widgets.getAppWidgetIds(new android.content.ComponentName(this, ClockWidgetProvider.class)));
        new AnalogClockWidgetProvider().onUpdate(this, widgets,
                widgets.getAppWidgetIds(new android.content.ComponentName(this, AnalogClockWidgetProvider.class)));
        new WeatherWidgetProvider().onUpdate(this, widgets,
                widgets.getAppWidgetIds(new android.content.ComponentName(this, WeatherWidgetProvider.class)));
        if (android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetIds(
                new android.content.ComponentName(this, RatesWidgetProvider.class)).length > 0) {
            RefreshScheduler.schedulePeriodic(this);
        }
    }

    private void updateSelectionCount(CompoundButton[] switches) {
        int selected = 0;
        for (CompoundButton item : switches) {
            if (item.isChecked()) selected++;
        }
        TextView count = findViewById(R.id.selection_count);
        count.setText(selected + " из 7 выбрано");
    }

    private static boolean hasAnySelection(CompoundButton[] switches) {
        for (CompoundButton item : switches) {
            if (item.isChecked()) return true;
        }
        return false;
    }
}
