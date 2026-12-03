package com.seawater.tv;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * 石老人海水浴场的历史海温统计。
 *
 * 数据来自 Copernicus L3S 1982–2026 的日值，预先压成三个小 CSV 放在 res/raw：
 *   history_daily.csv    366 天：中位数 / 四分位 / P10 / P90 / 最低 / 最高 / 年份数
 *   history_years.csv    每个日历日的逐年值，用来找「最接近哪一年」
 *   history_monthly.csv  12 个月：中位数 / 四分位 / P10 / P90 / 最低 / 最高
 *
 * 全部按 Asia/Shanghai 的日历日解释。加载失败时对应查询返回 null，界面自然隐藏历史块。
 */
public class History {

    public static class Day {
        public final double median, q1, q3, p10, p90, min, max;
        public final int years;

        Day(double median, double q1, double q3, double p10, double p90,
            double min, double max, int years) {
            this.median = median;
            this.q1 = q1;
            this.q3 = q3;
            this.p10 = p10;
            this.p90 = p90;
            this.min = min;
            this.max = max;
            this.years = years;
        }
    }

    public static class Month {
        public final int month;
        public final double median, q1, q3, p10, p90, min, max;
        public final int days;

        Month(int month, double median, double q1, double q3, double p10, double p90,
              double min, double max, int days) {
            this.month = month;
            this.median = median;
            this.q1 = q1;
            this.q3 = q3;
            this.p10 = p10;
            this.p90 = p90;
            this.min = min;
            this.max = max;
            this.days = days;
        }
    }

    public static class YearValue {
        public final int year;
        public final double value;

        YearValue(int year, double value) {
            this.year = year;
            this.value = value;
        }
    }

    public static class Closest {
        public final int year;
        public final double value;

        Closest(int year, double value) {
            this.year = year;
            this.value = value;
        }
    }

    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Shanghai");
    private static final int KEY_OFFSET = 32;

    private final Day[] days = new Day[13 * KEY_OFFSET];
    private final Month[] months = new Month[13];
    private final Map<Integer, List<YearValue>> years = new HashMap<>();
    private boolean loaded;

    public History(Context ctx) {
        try {
            loadDaily(ctx);
            loadMonthly(ctx);
            loadYears(ctx);
            loaded = true;
        } catch (Exception e) {
            Log.w("History", "history data load failed", e);
        }
    }

    public boolean isLoaded() {
        return loaded;
    }

    public Day day(int month, int day) {
        if (month < 1 || month > 12 || day < 1 || day > 31) return null;
        return days[month * KEY_OFFSET + day];
    }

    public Month month(int month) {
        if (month < 1 || month > 12) return null;
        return months[month];
    }

    public List<YearValue> years(int month, int day) {
        List<YearValue> list = years.get(month * KEY_OFFSET + day);
        return list == null ? Collections.<YearValue>emptyList() : list;
    }

    /** 同一日历日历史最低值对应的年份。 */
    public YearValue minYear(int month, int day) {
        return extreme(month, day, true);
    }

    /** 同一日历日历史最高值对应的年份。 */
    public YearValue maxYear(int month, int day) {
        return extreme(month, day, false);
    }

    private YearValue extreme(int month, int day, boolean min) {
        List<YearValue> list = years(month, day);
        if (list.isEmpty()) return null;
        YearValue best = null;
        for (YearValue y : list) {
            if (best == null
                    || (min ? y.value < best.value : y.value > best.value)
                    || (Math.abs(y.value - best.value) <= 1e-9 && y.year > best.year)) {
                best = y;
            }
        }
        return best;
    }

    /** 同一日历日里，历史值最接近 value 的那一年。 */
    public Closest closest(int month, int day, double value) {
        List<YearValue> list = years(month, day);
        if (list.isEmpty()) return null;
        YearValue best = null;
        double bestDiff = Double.MAX_VALUE;
        for (YearValue y : list) {
            double diff = Math.abs(y.value - value);
            if (diff < bestDiff - 1e-9
                    || (Math.abs(diff - bestDiff) <= 1e-9 && (best == null || y.year > best.year))) {
                best = y;
                bestDiff = diff;
            }
        }
        return best == null ? null : new Closest(best.year, best.value);
    }

    /** 今天偏移 offset 天后的月/日，按上海时区。offset=0 是今天。 */
    public static int[] monthDay(int offset) {
        Calendar c = Calendar.getInstance(TZ);
        c.add(Calendar.DAY_OF_MONTH, offset);
        return new int[]{c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)};
    }

    public static int currentMonth() {
        return Calendar.getInstance(TZ).get(Calendar.MONTH) + 1;
    }

    // ---------------------------------------------------------------- 读取

    private void loadDaily(Context ctx) throws Exception {
        BufferedReader br = open(ctx, R.raw.history_daily);
        try {
            br.readLine();                                  // header
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 9) continue;
                int[] md = parseMonthDay(f[0]);
                if (md == null) continue;
                days[md[0] * KEY_OFFSET + md[1]] = new Day(
                        parseDouble(f[1]), parseDouble(f[2]), parseDouble(f[3]),
                        parseDouble(f[4]), parseDouble(f[5]), parseDouble(f[6]),
                        parseDouble(f[7]), parseInt(f[8]));
            }
        } finally {
            br.close();
        }
    }

    private void loadMonthly(Context ctx) throws Exception {
        BufferedReader br = open(ctx, R.raw.history_monthly);
        try {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 9) continue;
                int m = parseInt(f[0]);
                if (m < 1 || m > 12) continue;
                months[m] = new Month(m,
                        parseDouble(f[1]), parseDouble(f[2]), parseDouble(f[3]),
                        parseDouble(f[4]), parseDouble(f[5]), parseDouble(f[6]),
                        parseDouble(f[7]), parseInt(f[8]));
            }
        } finally {
            br.close();
        }
    }

    private void loadYears(Context ctx) throws Exception {
        BufferedReader br = open(ctx, R.raw.history_years);
        try {
            br.readLine();
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 3) continue;
                int[] md = parseMonthDay(f[0]);
                if (md == null) continue;
                int key = md[0] * KEY_OFFSET + md[1];
                List<YearValue> list = years.get(key);
                if (list == null) {
                    list = new ArrayList<>();
                    years.put(key, list);
                }
                list.add(new YearValue(parseInt(f[1]), parseDouble(f[2])));
            }
        } finally {
            br.close();
        }
    }

    private static BufferedReader open(Context ctx, int id) {
        return new BufferedReader(new InputStreamReader(
                ctx.getResources().openRawResource(id), java.nio.charset.StandardCharsets.UTF_8));
    }

    private static int[] parseMonthDay(String s) {
        int p = s.indexOf('-');
        if (p <= 0) return null;
        int m = parseInt(s.substring(0, p));
        int d = parseInt(s.substring(p + 1));
        if (m < 1 || m > 12 || d < 1 || d > 31) return null;
        return new int[]{m, d};
    }

    private static double parseDouble(String s) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }
}
