package com.seawater.tv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** 取数 + 解析。两个接口各自独立失败，能拿到多少给多少。 */
public class Api {

    public static final double LAT = 36.0917;
    public static final double LON = 120.4697;

    private static final String MARINE =
            "https://marine-api.open-meteo.com/v1/marine?latitude=" + LAT + "&longitude=" + LON
            + "&hourly=sea_surface_temperature&past_days=2&forecast_days=6"
            + "&timezone=Asia%2FShanghai";

    private static final String AIR =
            "https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
            + "&current=temperature_2m,apparent_temperature,wind_speed_10m"
            + "&daily=temperature_2m_max,temperature_2m_min"
            + "&past_days=2&forecast_days=6&timezone=Asia%2FShanghai";

    public static String fetchMarine() throws Exception { return get(MARINE); }
    public static String fetchAir() throws Exception { return get(AIR); }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("Accept-Encoding", "identity");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    // ---------------------------------------------------------------- 解析

    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Shanghai");
    private static final SimpleDateFormat DAY_FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final String[] ZHOULABEL = {"周日", "周一", "周二", "周三", "周四", "周五", "周六"};

    static { DAY_FMT.setTimeZone(TZ); }

    public static Snapshot build(String marineJson, String airJson,
                                 long seaFetchedAt, long airFetchedAt,
                                 boolean seaFromCache, boolean airFromCache) {
        Snapshot s = new Snapshot();
        s.seaFetchedAtMs = seaFetchedAt;
        s.airFetchedAtMs = airFetchedAt;
        s.seaFromCache = seaFromCache;
        s.airFromCache = airFromCache;

        try { parseMarine(s, marineJson); } catch (Exception ignored) { }
        try { parseAir(s, airJson); } catch (Exception ignored) { }

        if (s.dayValue[2] != null) s.trendText = trend(s);
        return s;
    }

    private static void parseMarine(Snapshot s, String json) throws Exception {
        if (json == null) return;
        JSONObject root = new JSONObject(json);
        JSONObject hourly = root.optJSONObject("hourly");
        if (hourly == null) return;
        JSONArray times = hourly.optJSONArray("time");
        JSONArray vals = hourly.optJSONArray("sea_surface_temperature");
        if (times == null || vals == null) return;

        // 按日期归组：date -> (hour -> value)
        Map<String, Map<Integer, Double>> byDay = new LinkedHashMap<>();
        for (int i = 0; i < times.length(); i++) {
            String t = times.optString(i, "");
            if (t.length() < 13) continue;
            String date = t.substring(0, 10);
            int hour = Integer.parseInt(t.substring(11, 13));
            Map<Integer, Double> m = byDay.get(date);
            if (m == null) { m = new LinkedHashMap<>(); byDay.put(date, m); }
            if (!vals.isNull(i)) m.put(hour, vals.optDouble(i));
        }
        if (byDay.isEmpty()) return;

        List<String> dates = new ArrayList<>(byDay.keySet());
        String today = DAY_FMT.format(new Date());
        int ti = dates.indexOf(today);
        if (ti < 0) ti = Math.min(2, dates.size() - 1);

        // 8 天窗口：今天前 2 天 ~ 今天后 5 天
        for (int k = 0; k < 8; k++) {
            int di = ti - 2 + k;
            if (di < 0 || di >= dates.size()) { s.dayLabel[k] = ""; s.dayValue[k] = null; continue; }
            String date = dates.get(di);
            s.dayLabel[k] = label(ti, di, date);
            s.dayDate[k] = monthDay(date);
            s.dayValue[k] = dailyValue(byDay.get(date));
        }

        // 当前海温：今天当前小时的值，取不到就往前找
        int hourNow = Calendar.getInstance(TZ).get(Calendar.HOUR_OF_DAY);
        Map<Integer, Double> todayMap = byDay.get(dates.get(Math.max(0, ti)));
        if (todayMap != null) {
            Double v = null;
            for (int h = hourNow; h >= 0; h--) {
                if (todayMap.containsKey(h)) { v = todayMap.get(h); break; }
            }
            if (v == null) v = dailyValue(todayMap);
            s.seaNow = round1(v);
        }
    }

    private static String label(int todayIdx, int idx, String date) {
        int d = idx - todayIdx;
        if (d == -2) return "前天";
        if (d == -1) return "昨天";
        if (d == 0) return "今天";
        if (d == 1) return "明天";
        if (d == 2) return "后天";
        try {
            Calendar c = Calendar.getInstance(TZ);
            c.setTime(DAY_FMT.parse(date));
            return ZHOULABEL[c.get(Calendar.DAY_OF_WEEK) - 1];
        } catch (Exception e) {
            return date.substring(5);
        }
    }

    /** 优先取 12:00，取不到就取当天非空值的平均。 */
    private static Double dailyValue(Map<Integer, Double> day) {
        if (day == null || day.isEmpty()) return null;
        Double noon = day.get(12);
        if (noon != null) return round1(noon);
        double sum = 0; int n = 0;
        for (Double v : day.values()) { sum += v; n++; }
        return n == 0 ? null : round1(sum / n);
    }

    private static void parseAir(Snapshot s, String json) throws Exception {
        if (json == null) return;
        JSONObject root = new JSONObject(json);
        JSONObject cur = root.optJSONObject("current");
        if (cur != null) {
            s.airNow = optDouble(cur, "temperature_2m");
            s.airFelt = optDouble(cur, "apparent_temperature");
            Double w = optDouble(cur, "wind_speed_10m");
            if (w != null) s.windText = w >= 30 ? "风大" : (w >= 15 ? "有风" : "微风");
        }
        JSONObject daily = root.optJSONObject("daily");
        if (daily == null) return;
        JSONArray times = daily.optJSONArray("time");
        if (times == null) return;
        JSONArray mx = daily.optJSONArray("temperature_2m_max");
        JSONArray mn = daily.optJSONArray("temperature_2m_min");

        // 和海水一样按日期对齐，旧缓存只有 3 天也不会错位
        String today = DAY_FMT.format(new Date());
        int ti = -1;
        for (int i = 0; i < times.length(); i++) {
            if (today.equals(times.optString(i, ""))) { ti = i; break; }
        }
        if (ti < 0) ti = Math.min(2, times.length() - 1);

        for (int k = 0; k < 8; k++) {
            int di = ti - 2 + k;
            if (di < 0 || di >= times.length()) continue;
            s.airMaxDay[k] = at(mx, di);
            s.airMinDay[k] = at(mn, di);
        }
        s.airMax = s.airMaxDay[2];
        s.airMin = s.airMinDay[2];
    }

    private static Double at(JSONArray a, int i) {
        if (a == null || i < 0 || i >= a.length() || a.isNull(i)) return null;
        return round1(a.optDouble(i));
    }

    /** 2026-11-30 -> 11月30日 */
    private static String monthDay(String iso) {
        try {
            return Integer.parseInt(iso.substring(5, 7)) + "月"
                    + Integer.parseInt(iso.substring(8, 10)) + "日";
        } catch (Exception e) {
            return iso;
        }
    }

    private static Double optDouble(JSONObject o, String k) {
        if (!o.has(k) || o.isNull(k)) return null;
        return round1(o.optDouble(k));
    }

    private static String trend(Snapshot s) {
        Double a = s.dayValue[2];
        Double b = null;
        int days = 0;
        for (int i = 7; i > 2; i--) {
            if (s.dayValue[i] != null) { b = s.dayValue[i]; days = i - 2; break; }
        }
        if (a == null || b == null) return "";
        double d = b - a;
        if (d <= -0.15) return String.format(Locale.US, "在降温：%d 天后约低 %.1f°", days, -d);
        if (d >= 0.15) return String.format(Locale.US, "在升温：%d 天后约高 %.1f°", days, d);
        return "基本持平";
    }

    static Double round1(Double v) {
        if (v == null) return null;
        return Math.round(v * 10) / 10.0;
    }
}
