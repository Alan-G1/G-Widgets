package com.marketwidget.rates;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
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
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.TreeMap;

public class RatesRefreshWorker extends Worker {
    private static final Object WORK_LOCK = new Object();
    static final String INPUT_FORCE_CHARTS = "force_chart_history_refresh";

    private static final String BYBIT_BASE =
            "https://api.bybit.com/v5/market/tickers?category=spot&symbol=";
    private static final String BYBIT_KLINE_BASE =
            "https://api.bybit.com/v5/market/kline";
    private static final String CBR_OFFICIAL_URL =
            "https://www.cbr.ru/scripts/XML_daily.asp";
    private static final String CBR_MIRROR_URL =
            "https://www.cbr-xml-daily.ru/daily_utf8.xml";
    private static final String CBR_DYNAMIC_URL =
            "https://www.cbr.ru/scripts/XML_dynamic.asp";

    private static final long CRYPTO_HISTORY_REFRESH_MS = 60L * 60L * 1000L;
    private static final long USD_HISTORY_REFRESH_MS = 6L * 60L * 60L * 1000L;
    private static final int USD_HISTORY_DAYS = 30;
    private static final long WEEK_MS = 7L * 24L * 60L * 60L * 1000L;

    public RatesRefreshWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        synchronized (WORK_LOCK) {
            if (isStopped()) return Result.failure();
            return doWorkLocked();
        }
    }

    private Result doWorkLocked() {
        Context context = getApplicationContext();
        if (!hasInternetConnection(context)) {
            RatesStore.setStatus(context, "Нет подключения к сети");
            WidgetRenderer.updateAll(context);
            return Result.retry();
        }
        SharedPreferences.Editor editor = RatesStore.prefs(context).edit();
        List<String> failures = new ArrayList<>();
        int updatedSources = 0;
        String cbrHistoryEndDate = "";

        // Validate every currency before accepting a source; try the mirror on invalid XML too.
        if (isStopped()) return Result.failure();
        String cbrXml = null;
        String mirrorXml = null;
        boolean mirrorAttempted = false;
        try { cbrXml = getText(CBR_OFFICIAL_URL); } catch (Exception ignored) {}
        String[][] currencies = {
                {"USD", RatesStore.USD_RUB},
                {"EUR", RatesStore.EUR_RUB},
                {"CNY", RatesStore.CNY_RUB}
        };
        for (String[] currency : currencies) {
            if (isStopped()) return Result.failure();
            CbrRate rate = null;
            Exception failure = null;
            if (cbrXml != null) {
                try { rate = parseCbrRate(cbrXml, currency[0], false); }
                catch (Exception e) { failure = e; }
            }
            if (rate == null) {
                if (!mirrorAttempted) {
                    mirrorAttempted = true;
                    try { mirrorXml = getText(CBR_MIRROR_URL); }
                    catch (Exception e) { failure = e; }
                }
                if (mirrorXml != null) {
                    try { rate = parseCbrRate(mirrorXml, currency[0], true); }
                    catch (Exception e) { failure = e; }
                }
            }
            if (rate == null) {
                editor.putBoolean(RatesStore.QUOTE_FAILED_PREFIX + currency[1], true);
                failures.add(currency[0] + " " + (failure == null ? "ERR" : shortError(failure)));
                continue;
            }
            recordQuote(editor, currency[1], rate.value.toPlainString());
            if ("USD".equals(currency[0])) {
                editor.putString(RatesStore.USD_DATE, rate.date);
                cbrHistoryEndDate = rate.date;
            }
            updatedSources++;
        }

        // Each Bybit Spot instrument is independent.
        String[][] pairs = {
                {"GRAMUSDT", RatesStore.GRAM_USDT, "GRAM"},
                {"MNTUSDT", RatesStore.MNT_USDT, "MNT"},
                {"BTCUSDT", RatesStore.BTC_USDT, "BTC"},
                {"ETHUSDT", RatesStore.ETH_USDT, "ETH"}
        };

        for (String[] pair : pairs) {
            if (isStopped()) return Result.failure();
            try {
                String price = getBybitSpotPrice(pair[0]);
                recordQuote(editor, pair[1], price);
                updatedSources++;
            } catch (Exception e) {
                editor.putBoolean(RatesStore.QUOTE_FAILED_PREFIX + pair[1], true);
                failures.add(pair[2] + " " + shortError(e));
            }
        }

        String time = new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(System.currentTimeMillis()));

        if (updatedSources > 0) {
            editor.putLong(RatesStore.UPDATED_AT, System.currentTimeMillis());
            editor.putString(RatesStore.STATUS, (updatedSources < 7
                    ? "Частично " + updatedSources + "/7 · " : "Обновлено ") + time);
        } else {
            editor.putString(RatesStore.STATUS,
                    "Нет связи · " + joinFailures(failures));
        }

        // Commit and display quote values before any historical requests. A slow chart
        // endpoint must never delay fresh prices from the current quote endpoints.
        if (isStopped()) return Result.failure();
        editor.apply();
        WidgetRenderer.updateAll(context);

        if (isStopped()) return Result.failure();

        // Historical charts refresh independently. Their source diagnostics stay
        // internal; the widget footer remains dedicated to the last quote update time.
        boolean forceChartRefresh = getInputData()
                .getBoolean(INPUT_FORCE_CHARTS, false);
        refreshHistoricalCharts(context, cbrHistoryEndDate, forceChartRefresh);
        WidgetRenderer.updateAll(context);

        // Retry only when every current quote source failed.
        return updatedSources == 0 ? Result.retry() : Result.success();
    }

    private static void recordQuote(SharedPreferences.Editor editor, String key, String value) {
        editor.putString(key, value);
        editor.putLong(RatesStore.QUOTE_TIME_PREFIX + key, System.currentTimeMillis());
        editor.putBoolean(RatesStore.QUOTE_FAILED_PREFIX + key, false);
    }

    private static boolean hasInternetConnection(Context context) {
        ConnectivityManager manager = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        Network active = manager.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(active);
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private static String refreshHistoricalCharts(
            Context context, String cbrEndDate, boolean forceRefresh) {
        String usdStatus = loadCbrHistory(context, RatesStore.USD_RUB, "R01235", cbrEndDate, forceRefresh);
        String eurStatus = loadCbrHistory(context, RatesStore.EUR_RUB, "R01239", cbrEndDate, forceRefresh);
        String cnyStatus = loadCbrHistory(context, RatesStore.CNY_RUB, "R01375", cbrEndDate, forceRefresh);
        String gramStatus = loadCryptoHistory(context, "GRAMUSDT", RatesStore.GRAM_USDT, forceRefresh);
        String mntStatus = loadCryptoHistory(context, "MNTUSDT", RatesStore.MNT_USDT, forceRefresh);
        String btcStatus = loadCryptoHistory(context, "BTCUSDT", RatesStore.BTC_USDT, forceRefresh);
        String ethStatus = loadCryptoHistory(context, "ETHUSDT", RatesStore.ETH_USDT, forceRefresh);
        return "ЦБ " + usdStatus + "/" + eurStatus + "/" + cnyStatus
                + " G" + gramStatus + " M" + mntStatus + " B" + btcStatus + " E" + ethStatus;
    }

    private static String loadCbrHistory(
            Context context, String key, String valuteId,
            String cbrEndDate, boolean forceRefresh) {
        if (!forceRefresh && !RatesHistory.shouldRefresh(
                context, key, USD_HISTORY_REFRESH_MS)) {
            return RatesHistory.getLastStatus(context, key);
        }
        RatesHistory.markRefreshAttempt(context, key);
        try {
            List<Double> values = getCbrHistory(cbrEndDate, valuteId);
            RatesHistory.replaceValues(context, key, values);
            return Integer.toString(values.size());
        } catch (Exception e) {
            String status = "!" + shortError(e);
            RatesHistory.setLastStatus(context, key, status);
            return status;
        }
    }

    private static String loadCryptoHistory(
            Context context, String symbol, String ratesKey, boolean forceRefresh) {
        if (!forceRefresh && !RatesHistory.shouldRefresh(
                context, ratesKey, CRYPTO_HISTORY_REFRESH_MS)) {
            return RatesHistory.getLastStatus(context, ratesKey);
        }

        RatesHistory.markRefreshAttempt(context, ratesKey);
        try {
            List<Double> values = getBybitSpotHistory(symbol);
            RatesHistory.replaceValues(context, ratesKey, values);
            return Integer.toString(values.size());
        } catch (Exception e) {
            String status = "!" + shortError(e);
            RatesHistory.setLastStatus(context, ratesKey, status);
            return status;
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

    private static List<Double> getBybitSpotHistory(String symbol) throws Exception {
        long end = System.currentTimeMillis();
        long start = end - WEEK_MS;
        Exception primaryFailure = null;

        String[] hosts = {
                "https://api.bybit.com",
                "https://api.bytick.com"
        };

        for (String host : hosts) {
            String address = host + "/v5/market/kline"
                    + "?category=spot"
                    + "&symbol=" + symbol
                    + "&interval=60"
                    + "&start=" + start
                    + "&end=" + end
                    + "&limit=200";
            try {
                String json = getText(address, 6000, 8000);
                return parseBybitSpotHistory(json, symbol, start, end);
            } catch (Exception e) {
                if (primaryFailure == null) primaryFailure = e;
            }
        }

        String detail = primaryFailure == null || primaryFailure.getMessage() == null
                ? "request failed"
                : primaryFailure.getMessage();
        throw new IllegalStateException("Bybit " + detail, primaryFailure);
    }

    private static List<Double> parseBybitSpotHistory(
            String json, String symbol, long start, long end) throws Exception {
        JSONObject response = new JSONObject(json);
        int retCode = response.optInt("retCode", -1);
        if (retCode != 0) {
            throw new IllegalStateException(
                    "Bybit kline " + retCode + ": " + response.optString("retMsg"));
        }

        JSONArray candles = response.getJSONObject("result").getJSONArray("list");
        TreeMap<Long, Double> ordered = new TreeMap<>();

        for (int i = 0; i < candles.length(); i++) {
            JSONArray candle = candles.optJSONArray(i);
            if (candle == null || candle.length() < 5) continue;

            long timestamp;
            try {
                timestamp = Long.parseLong(candle.getString(0));
            } catch (Exception ignored) {
                continue;
            }
            if (timestamp < start || timestamp > end) continue;

            try {
                BigDecimal close = new BigDecimal(candle.getString(4));
                if (close.signum() > 0) {
                    ordered.put(timestamp, close.doubleValue());
                }
            } catch (Exception ignored) {
                // Ignore invalid candle and keep valid entries.
            }
        }

        if (ordered.isEmpty()) {
            throw new IllegalStateException("No Bybit candles for " + symbol);
        }
        return new ArrayList<>(ordered.values());
    }

    private static List<Double> getCbrHistory(String latestCbrDate, String valuteId) throws Exception {
        TimeZone moscow = TimeZone.getTimeZone("Europe/Moscow");
        SimpleDateFormat sourceFormat = new SimpleDateFormat("dd.MM.yyyy", Locale.US);
        sourceFormat.setLenient(false);
        sourceFormat.setTimeZone(moscow);

        Date endDate;
        try {
            endDate = latestCbrDate == null || latestCbrDate.trim().isEmpty()
                    ? new Date()
                    : sourceFormat.parse(latestCbrDate.trim());
        } catch (Exception ignored) {
            endDate = new Date();
        }

        Calendar end = Calendar.getInstance(moscow, Locale.US);
        end.setTime(endDate == null ? new Date() : endDate);
        Calendar start = (Calendar) end.clone();
        // The CBR publishes the official USD rate on business days only.
        // A 30-calendar-day window therefore yields roughly 20–23 real observations.
        start.add(Calendar.DAY_OF_YEAR, -(USD_HISTORY_DAYS - 1));

        SimpleDateFormat requestFormat = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        requestFormat.setTimeZone(moscow);
        String date1 = URLEncoder.encode(requestFormat.format(start.getTime()), "UTF-8");
        String date2 = URLEncoder.encode(requestFormat.format(end.getTime()), "UTF-8");

        String address = CBR_DYNAMIC_URL
                + "?date_req1=" + date1
                + "&date_req2=" + date2
                + "&VAL_NM_RQ=" + valuteId;

        return parseCbrDynamic(getText(address, 6000, 8000));
    }

    private static List<Double> parseCbrDynamic(String xml) throws Exception {
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new StringReader(xml));

        TreeMap<Long, Double> ordered = new TreeMap<>();
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd.MM.yyyy", Locale.US);
        dateFormat.setLenient(false);

        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG
                    && "Record".equals(parser.getName())) {
                String recordDate = parser.getAttributeValue(null, "Date");
                String nominal = "1";
                String amount = null;
                String unitRate = null;
                int recordDepth = parser.getDepth();

                while (true) {
                    int inner = parser.next();
                    if (inner == XmlPullParser.END_TAG
                            && parser.getDepth() == recordDepth) {
                        break;
                    }

                    if (inner == XmlPullParser.START_TAG) {
                        String tag = parser.getName();
                        if ("Nominal".equals(tag)) {
                            nominal = parser.nextText().trim();
                        } else if ("Value".equals(tag)) {
                            amount = parser.nextText().trim();
                        } else if ("VunitRate".equals(tag)) {
                            unitRate = parser.nextText().trim();
                        }
                    }
                }

                if (recordDate != null) {
                    BigDecimal value = null;
                    if (unitRate != null && !unitRate.isEmpty()) {
                        value = parseCbrDecimal(unitRate);
                    } else if (amount != null && !amount.isEmpty()) {
                        BigDecimal raw = parseCbrDecimal(amount);
                        BigDecimal nominalValue = parseCbrDecimal(nominal);
                        if (nominalValue.signum() > 0) {
                            value = raw.divide(
                                    nominalValue, 8,
                                    java.math.RoundingMode.HALF_UP);
                        }
                    }

                    if (value != null && value.signum() > 0) {
                        Date date = dateFormat.parse(recordDate);
                        if (date != null) {
                            ordered.put(date.getTime(), value.doubleValue());
                        }
                    }
                }
            }
            event = parser.next();
        }

        if (ordered.isEmpty()) {
            throw new IllegalStateException("No records in CBR dynamic XML");
        }
        return new ArrayList<>(ordered.values());
    }

    private static BigDecimal parseCbrDecimal(String raw) {
        return new BigDecimal(raw.replace(" ", "").replace(',', '.'));
    }

    private static CbrRate parseCbrRate(String xml, String targetCode, boolean fromMirror) throws Exception {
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

                if (targetCode.equals(charCode) && amount != null) {
                    BigDecimal raw = parseCbrDecimal(amount);
                    value = raw.divide(
                                    parseCbrDecimal(nominal),
                                    8,
                                    java.math.RoundingMode.HALF_UP)
                            .stripTrailingZeros();
                    break;
                }
            }
            event = parser.next();
        }

        if (value == null || value.signum() <= 0) {
            throw new IllegalStateException("" + targetCode + " valid rate not found in XML response");
        }
        java.time.LocalDate.parse(date, java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu")
                .withResolverStyle(java.time.format.ResolverStyle.STRICT));
        return new CbrRate(value, date, fromMirror);
    }

    private static String getText(String address) throws Exception {
        return getText(address, 10000, 12000);
    }

    private static String getText(
            String address, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(connectTimeoutMs);
            connection.setReadTimeout(readTimeoutMs);
            connection.setUseCaches(false);
            connection.setRequestProperty(
                    "Accept", "application/json, application/xml, text/xml, */*");
            connection.setRequestProperty(
                    "User-Agent", "ALAN-G-RATES/1.1 Android");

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
                char[] buffer = new char[8192];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    if (body.length() + count > 1024 * 1024) {
                        throw new IllegalStateException("Response too large");
                    }
                    body.append(buffer, 0, count);
                }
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
        if (message != null) {
            int httpAt = message.indexOf("HTTP ");
            if (httpAt >= 0) {
                int start = httpAt + 5;
                int end = start;
                while (end < message.length() && Character.isDigit(message.charAt(end))) end++;
                if (end > start) return message.substring(start, end);
            }
            int bybitCode = message.indexOf("Bybit kline ");
            if (bybitCode >= 0) {
                int start = bybitCode + "Bybit kline ".length();
                int end = start;
                while (end < message.length() && Character.isDigit(message.charAt(end))) end++;
                if (end > start) return message.substring(start, end);
            }
            if (message.contains("No Bybit candles")
                    || message.contains("No USD records")) return "EMPTY";
            if (message.startsWith("основной: ")) return "CBR";
        }
        return "ERR";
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
