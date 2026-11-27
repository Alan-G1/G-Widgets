package com.marketwidget.rates;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RatesRefreshWorker extends Worker {
    private static final String BYBIT_BASE = "https://api.bybit.com/v5/market/tickers?category=spot&symbol=";
    private static final String CBR_URL = "https://www.cbr.ru/scripts/XML_daily.asp";

    public RatesRefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        String stage = "";
        try {
            // Получаем всё до записи в кэш: старый полный набор не потеряется при частичной ошибке.
            stage = "ЦБ РФ";
            String usdXml = getText(CBR_URL);
            CbrRate cbr = parseUsdRate(usdXml);
            stage = "Bybit GRAM";
            String gram = getBybitSpotPrice("GRAMUSDT");
            stage = "Bybit MNT";
            String mnt = getBybitSpotPrice("MNTUSDT");
            stage = "Bybit BTC";
            String btc = getBybitSpotPrice("BTCUSDT");

            long now = System.currentTimeMillis();
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));
            SharedPreferences.Editor editor = RatesStore.prefs(context).edit();
            editor.putString(RatesStore.USD_RUB, cbr.value.toPlainString());
            editor.putString(RatesStore.USD_DATE, cbr.date);
            editor.putString(RatesStore.GRAM_USDT, gram);
            editor.putString(RatesStore.MNT_USDT, mnt);
            editor.putString(RatesStore.BTC_USDT, btc);
            editor.putLong(RatesStore.UPDATED_AT, now);
            editor.putString(RatesStore.STATUS, "Обновлено " + time);
            editor.apply();

            WidgetRenderer.updateAll(context);
            return Result.success();
        } catch (Exception exception) {
            String detail = exception.getMessage();
            String error = exception.getClass().getSimpleName()
                    + (detail == null || detail.isEmpty() ? "" : ": " + detail);
            if (error.length() > 70) error = error.substring(0, 70);
            RatesStore.setStatus(context, "Ошибка " + stage + " · " + error);
            WidgetRenderer.updateAll(context);
            return Result.retry();
        }
    }

    private static String getBybitSpotPrice(String symbol) throws Exception {
        JSONObject response = new JSONObject(getText(BYBIT_BASE + symbol));
        int retCode = response.optInt("retCode", -1);
        if (retCode != 0) {
            throw new IllegalStateException("Bybit API error for " + symbol + ": " + response.optString("retMsg"));
        }
        JSONObject result = response.getJSONObject("result");
        JSONArray list = result.getJSONArray("list");
        if (list.length() == 0) {
            throw new IllegalStateException("No Bybit Spot ticker for " + symbol);
        }
        String price = list.getJSONObject(0).getString("lastPrice");
        BigDecimal parsed = new BigDecimal(price);
        if (parsed.signum() <= 0) {
            throw new IllegalStateException("Invalid price for " + symbol);
        }
        return parsed.stripTrailingZeros().toPlainString();
    }

    private static CbrRate parseUsdRate(String xml) throws Exception {
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new StringReader(xml));
        String date = "";
        BigDecimal value = null;
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "ValCurs".equals(parser.getName())) {
                String foundDate = parser.getAttributeValue(null, "Date");
                if (foundDate != null) date = foundDate;
            }
            if (event == XmlPullParser.START_TAG && "Valute".equals(parser.getName())) {
                String charCode = null;
                String nominal = "1";
                String amount = null;
                int valuteDepth = parser.getDepth();
                while (true) {
                    int inner = parser.next();
                    if (inner == XmlPullParser.END_TAG && parser.getDepth() == valuteDepth) break;
                    if (inner == XmlPullParser.START_TAG) {
                        String tag = parser.getName();
                        if ("CharCode".equals(tag)) charCode = parser.nextText().trim();
                        else if ("Nominal".equals(tag)) nominal = parser.nextText().trim();
                        else if ("Value".equals(tag)) amount = parser.nextText().trim();
                    }
                }
                if ("USD".equals(charCode) && amount != null) {
                    BigDecimal raw = new BigDecimal(amount.replace(" ", "").replace(',', '.'));
                    value = raw.divide(new BigDecimal(nominal.replace(',', '.')), 8, java.math.RoundingMode.HALF_UP)
                            .stripTrailingZeros();
                    break;
                }
            }
            event = parser.next();
        }
        if (value == null) throw new IllegalStateException("USD rate not found in CBR response");
        return new CbrRate(value, date);
    }

    private static String getText(String address) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json, application/xml, text/xml, */*");
            connection.setRequestProperty("User-Agent", "MarketRatesWidget/1.0 Android");
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IllegalStateException("HTTP " + status);
            StringBuilder body = new StringBuilder();
            String contentType = connection.getContentType();
            Charset charset = StandardCharsets.UTF_8;
            if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("windows-1251")) {
                charset = Charset.forName("windows-1251");
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, charset))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            if (status < 200 || status >= 300) throw new IllegalStateException("HTTP " + status + ": " + body);
            return body.toString();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static final class CbrRate {
        final BigDecimal value;
        final String date;
        CbrRate(BigDecimal value, String date) {
            this.value = value;
            this.date = date;
        }
    }
}

