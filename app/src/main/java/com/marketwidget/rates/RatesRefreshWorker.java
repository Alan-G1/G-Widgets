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
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RatesRefreshWorker extends Worker {
    private static final String BYBIT_BASE =
            "https://api.bybit.com/v5/market/tickers?category=spot&symbol=";

    // Official Bank of Russia feed and a documented UTF-8 mirror of the same XML dataset.
    private static final String CBR_OFFICIAL_URL =
            "https://www.cbr.ru/scripts/XML_daily.asp";
    private static final String CBR_MIRROR_URL =
            "https://www.cbr-xml-daily.ru/daily_utf8.xml";

    public RatesRefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SharedPreferences.Editor editor = RatesStore.prefs(context).edit();
        List<String> failures = new ArrayList<>();
        int updatedSources = 0;
        boolean usedCbrMirror = false;

        // USD/RUB is independent of Bybit. If cbr.ru fails, try its documented XML mirror.
        try {
            CbrRate cbr = getCbrRate();
            editor.putString(RatesStore.USD_RUB, cbr.value.toPlainString());
            editor.putString(RatesStore.USD_DATE, cbr.date);
            RatesHistory.addUsdSample(context, cbr.value.doubleValue(), cbr.date);
            updatedSources++;
            usedCbrMirror = cbr.fromMirror;
        } catch (Exception e) {
            failures.add("ЦБ " + shortError(e));
        }

        // Each Bybit pair is fetched and saved independently. One symbol failure must
        // not prevent the other pairs or the USD/RUB rate from being refreshed.
        String[][] pairs = {
                {"GRAMUSDT", RatesStore.GRAM_USDT, "GRAM"},
                {"MNTUSDT", RatesStore.MNT_USDT, "MNT"},
                {"BTCUSDT", RatesStore.BTC_USDT, "BTC"}
        };

        for (String[] pair : pairs) {
            try {
                String price = getBybitSpotPrice(pair[0]);
                editor.putString(pair[1], price);
                RatesHistory.addCryptoSample(context, pair[1], price);
                updatedSources++;
            } catch (Exception e) {
                failures.add(pair[2] + " " + shortError(e));
            }
        }

        String time = new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(System.currentTimeMillis()));

        if (updatedSources > 0) {
            editor.putLong(RatesStore.UPDATED_AT, System.currentTimeMillis());
            StringBuilder status = new StringBuilder("Обновлено ").append(time);
            if (usedCbrMirror) status.append(" · резерв ЦБ");
            if (!failures.isEmpty()) {
                status.append(" · нет: ").append(joinFailures(failures));
            }
            editor.putString(RatesStore.STATUS, status.toString());
        } else {
            editor.putString(RatesStore.STATUS,
                    "Нет связи · " + joinFailures(failures));
        }

        editor.apply();
        WidgetRenderer.updateAll(context);

        // Retry only when every source failed. Partial success is useful and should not
        // cause WorkManager to repeatedly hit working APIs just because one is down.
        return updatedSources == 0 ? Result.retry() : Result.success();
    }

    private static CbrRate getCbrRate() throws Exception {
        Exception officialFailure;
        try {
            return parseUsdRate(getText(CBR_OFFICIAL_URL), false);
        } catch (Exception e) {
            officialFailure = e;
        }

        try {
            return parseUsdRate(getText(CBR_MIRROR_URL), true);
        } catch (Exception mirrorFailure) {
            throw new IllegalStateException(
                    "основной: " + shortError(officialFailure)
                            + ", резерв: " + shortError(mirrorFailure),
                    mirrorFailure);
        }
    }

    private static String getBybitSpotPrice(String symbol) throws Exception {
        JSONObject response = new JSONObject(getText(BYBIT_BASE + symbol));
        int retCode = response.optInt("retCode", -1);
        if (retCode != 0) {
            throw new IllegalStateException(
                    "Bybit API error: " + response.optString("retMsg"));
        }

        JSONObject result = response.getJSONObject("result");
        JSONArray list = result.getJSONArray("list");
        if (list.length() == 0) {
            throw new IllegalStateException("No Spot ticker for " + symbol);
        }

        String price = list.getJSONObject(0).getString("lastPrice");
        BigDecimal parsed = new BigDecimal(price);
        if (parsed.signum() <= 0) {
            throw new IllegalStateException("Invalid price for " + symbol);
        }
        return parsed.stripTrailingZeros().toPlainString();
    }

    private static CbrRate parseUsdRate(String xml, boolean fromMirror) throws Exception {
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
                    if (inner == XmlPullParser.END_TAG
                            && parser.getDepth() == valuteDepth) break;

                    if (inner == XmlPullParser.START_TAG) {
                        String tag = parser.getName();
                        if ("CharCode".equals(tag)) charCode = parser.nextText().trim();
                        else if ("Nominal".equals(tag)) nominal = parser.nextText().trim();
                        else if ("Value".equals(tag)) amount = parser.nextText().trim();
                    }
                }

                if ("USD".equals(charCode) && amount != null) {
                    BigDecimal raw = new BigDecimal(
                            amount.replace(" ", "").replace(',', '.'));
                    value = raw.divide(
                                    new BigDecimal(nominal.replace(',', '.')),
                                    8,
                                    java.math.RoundingMode.HALF_UP)
                            .stripTrailingZeros();
                    break;
                }
            }
            event = parser.next();
        }

        if (value == null) {
            throw new IllegalStateException("USD rate not found in XML response");
        }
        return new CbrRate(value, date, fromMirror);
    }

    private static String getText(String address) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(12000);
            connection.setUseCaches(false);
            connection.setRequestProperty(
                    "Accept", "application/json, application/xml, text/xml, */*");
            connection.setRequestProperty(
                    "User-Agent", "MarketRatesWidget/1.0 Android");

            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            if (stream == null) {
                throw new IllegalStateException("HTTP " + status);
            }

            StringBuilder body = new StringBuilder();
            String contentType = connection.getContentType();
            Charset charset = StandardCharsets.UTF_8;
            if (contentType != null
                    && contentType.toLowerCase(Locale.ROOT).contains("windows-1251")) {
                charset = Charset.forName("windows-1251");
            }

            try (BufferedReader reader =
                         new BufferedReader(new InputStreamReader(stream, charset))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }

            if (status < 200 || status >= 300) {
                throw new IllegalStateException("HTTP " + status);
            }
            return body.toString();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String shortError(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof UnknownHostException) return "DNS";
            if (current instanceof SocketTimeoutException) return "тайм-аут";
            current = current.getCause();
        }

        String message = error.getMessage();
        if (message != null && message.startsWith("HTTP ")) {
            int end = message.indexOf(':');
            return end > 0 ? message.substring(0, end) : message;
        }
        if (message != null && message.startsWith("основной: ")) {
            return message;
        }
        return error.getClass().getSimpleName();
    }

    private static String joinFailures(List<String> failures) {
        StringBuilder result = new StringBuilder();
        for (String failure : failures) {
            if (result.length() > 0) result.append(", ");
            result.append(failure);
        }
        return result.length() == 0 ? "неизвестно" : result.toString();
    }

    private static final class CbrRate {
        final BigDecimal value;
        final String date;
        final boolean fromMirror;

        CbrRate(BigDecimal value, String date, boolean fromMirror) {
            this.value = value;
            this.date = date;
            this.fromMirror = fromMirror;
        }
    }
}
