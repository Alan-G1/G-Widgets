package com.marketwidget.rates;

import android.content.Context;
import android.content.SharedPreferences;

final class RatesStore {
    private static final String PREFS = "market_rates_cache";
    static final String USD_RUB = "usd_rub";
    static final String USD_DATE = "usd_date";
    static final String EUR_RUB = "eur_rub";
    static final String CNY_RUB = "cny_rub";
    static final String ETH_USDT = "eth_usdt";
    static final String GRAM_USDT = "gram_usdt";
    static final String MNT_USDT = "mnt_usdt";
    static final String BTC_USDT = "btc_usdt";
    static final String SHOW_USD = "show_usd";
    static final String SHOW_EUR = "show_eur";
    static final String SHOW_CNY = "show_cny";
    static final String SHOW_GRAM = "show_gram";
    static final String SHOW_MNT = "show_mnt";
    static final String SHOW_BTC = "show_btc";
    static final String SHOW_ETH = "show_eth";
    static final String UPDATED_AT = "updated_at";
    static final String STATUS = "status";
    static final String QUOTE_TIME_PREFIX = "quote_time_";
    static final String QUOTE_FAILED_PREFIX = "quote_failed_";

    private RatesStore() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void setStatus(Context context, String status) {
        prefs(context).edit().putString(STATUS, status).apply();
    }
}
