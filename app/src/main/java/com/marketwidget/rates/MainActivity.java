package com.marketwidget.rates;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String[] PREF_KEYS = {
            RatesStore.SHOW_USD,
            RatesStore.SHOW_GRAM,
            RatesStore.SHOW_MNT,
            RatesStore.SHOW_BTC
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        int[] checkboxIds = {
                R.id.show_usd,
                R.id.show_gram,
                R.id.show_mnt,
                R.id.show_btc
        };

        CheckBox[] checkBoxes = new CheckBox[checkboxIds.length];
        for (int i = 0; i < checkboxIds.length; i++) {
            checkBoxes[i] = findViewById(checkboxIds[i]);
            checkBoxes[i].setChecked(RatesStore.prefs(this).getBoolean(PREF_KEYS[i], true));
        }

        for (int i = 0; i < checkBoxes.length; i++) {
            final int index = i;
            checkBoxes[i].setOnCheckedChangeListener((button, checked) -> {
                if (!hasAnySelection(checkBoxes)) {
                    button.setChecked(true);
                    Toast.makeText(this, "Выберите хотя бы один инструмент", Toast.LENGTH_SHORT).show();
                    return;
                }

                RatesStore.prefs(this).edit()
                        .putBoolean(PREF_KEYS[index], checked)
                        .apply();
                WidgetRenderer.updateAll(this);
            });
        }

        Button refresh = findViewById(R.id.refresh_now);
        refresh.setOnClickListener(view -> {
            RatesStore.setStatus(this, "Обновляем котировки…");
            WidgetRenderer.updateAll(this);
            RefreshScheduler.refreshNow(this);
        });

        RefreshScheduler.schedulePeriodic(this);
        RefreshScheduler.refreshNow(this);
    }

    private static boolean hasAnySelection(CheckBox[] checkBoxes) {
        for (CheckBox checkBox : checkBoxes) {
            if (checkBox.isChecked()) return true;
        }
        return false;
    }
}
