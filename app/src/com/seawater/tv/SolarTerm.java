package com.seawater.tv;

import android.content.Context;
import android.util.Log;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * 节气、三九、三伏。
 *
 * 日期表由 tools/build_solar_terms_res.py 生成，覆盖 2000–2100：
 *   t0..t23 是按公历顺序排列的 24 个节气（小寒…冬至）
 *   sanfu_start / sanfu_days 是当年头伏第一天和三伏总天数（30 或 40）
 *
 * 数九从冬至当天起算，不单独存表；只负责「某天处于哪个节气/几九/哪一伏的第几天」。
 * 农历月日由 Lunar 类交给系统 ICU 计算。
 */
public class SolarTerm {

    public static class Term {
        public final String name;
        public final int day;
        public final int total;

        Term(String name, int day, int total) {
            this.name = name;
            this.day = day;
            this.total = total;
        }
    }

    public static class Period {
        public final String name;
        public final int day;
        public final int total;
        final int until;   // 0 = 正在时段内；>0 = 还有几天开始

        Period(String name, int day, int total, int until) {
            this.name = name;
            this.day = day;
            this.total = total;
            this.until = until;
        }
    }

    public static class Info {
        public final Term term;
        public final Period period;   // 数九或三伏，只显示更相关的一个

        Info(Term term, Period period) {
            this.term = term;
            this.period = period;
        }
    }

    private static final String[] NAMES = {
            "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
            "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
            "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
            "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    };
    private static final String[] JIU_NAMES = {
            "一九", "二九", "三九", "四九", "五九", "六九", "七九", "八九", "九九"
    };
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Shanghai");

    private static class YearData {
        final int[] tm = new int[24];
        final int[] td = new int[24];
        int sanfuMonth, sanfuDay, sanfuDays;
    }

    private static class Start {
        final long day;
        final String name;

        Start(long day, String name) {
            this.day = day;
            this.name = name;
        }
    }

    private final Map<Integer, YearData> years = new HashMap<>();
    private boolean loaded;

    public SolarTerm(Context ctx) {
        try {
            load(ctx);
            loaded = true;
        } catch (Exception e) {
            Log.w("SolarTerm", "solar term data load failed", e);
        }
    }

    public Info today() {
        if (!loaded) return null;
        Calendar c = Calendar.getInstance(TZ);
        return forDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH));
    }

    public Info forDate(int year, int month, int day) {
        if (!loaded) return null;
        long today = days(year, month, day);

        List<Start> starts = new ArrayList<>();
        for (int y = year - 1; y <= year + 1; y++) {
            YearData data = years.get(y);
            if (data == null) continue;
            for (int i = 0; i < 24; i++) {
                if (data.tm[i] == 0) continue;
                starts.add(new Start(days(y, data.tm[i], data.td[i]), NAMES[i]));
            }
        }
        if (starts.isEmpty()) return null;
        Collections.sort(starts, new Comparator<Start>() {
            @Override public int compare(Start a, Start b) {
                return Long.compare(a.day, b.day);
            }
        });

        int latest = -1;
        for (int i = 0; i < starts.size(); i++) {
            if (starts.get(i).day <= today) latest = i;
            else break;
        }
        if (latest < 0 || latest + 1 >= starts.size()) return null;
        Start current = starts.get(latest);
        Start next = starts.get(latest + 1);
        int termDay = (int) (today - current.day) + 1;
        int termTotal = (int) (next.day - current.day);

        // 数九：从最近一个冬至当天算一九第 1 天，每 9 天进一个九。
        long winterSolstice = Long.MIN_VALUE;
        for (Start start : starts) {
            if ("冬至".equals(start.name) && start.day <= today) {
                winterSolstice = start.day;
            }
        }
        Period shujiu;
        int jiuOffset = winterSolstice == Long.MIN_VALUE ? 81 : (int) (today - winterSolstice);
        if (jiuOffset >= 0 && jiuOffset < 81) {
            shujiu = new Period(JIU_NAMES[jiuOffset / 9], jiuOffset % 9 + 1, 9, 0);
        } else {
            long nextWinter = Long.MAX_VALUE;
            for (Start start : starts) {
                if ("冬至".equals(start.name) && start.day > today) {
                    nextWinter = start.day;
                    break;
                }
            }
            int until = nextWinter == Long.MAX_VALUE ? 9999 : (int) (nextWinter - today);
            shujiu = new Period("数九", 0, 81, until);
        }

        // 三伏：头伏 10 天，中伏 10/20 天，末伏 10 天。
        YearData data = years.get(year);
        Period sanfu;
        if (data == null || data.sanfuMonth == 0) {
            sanfu = new Period("三伏", 0, 40, 9999);
        } else {
            long sf = days(year, data.sanfuMonth, data.sanfuDay);
            long midStart = sf + 10;
            long lastStart = sf + data.sanfuDays - 10;
            if (today >= sf && today < midStart) {
                sanfu = new Period("头伏", (int) (today - sf) + 1, 10, 0);
            } else if (today >= midStart && today < lastStart) {
                sanfu = new Period("中伏", (int) (today - midStart) + 1,
                        data.sanfuDays - 20, 0);
            } else if (today >= lastStart && today < lastStart + 10) {
                sanfu = new Period("末伏", (int) (today - lastStart) + 1, 10, 0);
            } else {
                long nextSf;
                if (today < sf) {
                    nextSf = sf;
                } else {
                    YearData nd = years.get(year + 1);
                    nextSf = (nd == null || nd.sanfuMonth == 0) ? Long.MAX_VALUE
                            : days(year + 1, nd.sanfuMonth, nd.sanfuDay);
                }
                int until = nextSf == Long.MAX_VALUE ? 9999 : (int) (nextSf - today);
                sanfu = new Period("三伏", 0, data.sanfuDays, until);
            }
        }

        // 只显示一个：正在时段内的优先；都不在时显示更早开始的。
        Period period;
        if (shujiu.until == 0) period = shujiu;
        else if (sanfu.until == 0) period = sanfu;
        else period = shujiu.until <= sanfu.until ? shujiu : sanfu;

        return new Info(new Term(current.name, termDay, termTotal), period);
    }

    // ---------------------------------------------------------------- 读取

    private void load(Context ctx) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getResources().openRawResource(R.raw.solar_terms),
                java.nio.charset.StandardCharsets.UTF_8));
        try {
            br.readLine();                                  // header
            String line;
            while ((line = br.readLine()) != null) {
                String[] f = line.split(",");
                if (f.length < 27) continue;
                int year = parseInt(f[0]);
                YearData data = new YearData();
                for (int i = 0; i < 24; i++) {
                    int[] md = parseMonthDay(f[1 + i]);
                    if (md == null) continue;
                    data.tm[i] = md[0];
                    data.td[i] = md[1];
                }
                int[] sf = parseMonthDay(f[25]);
                if (sf != null) {
                    data.sanfuMonth = sf[0];
                    data.sanfuDay = sf[1];
                }
                data.sanfuDays = parseInt(f[26]);
                years.put(year, data);
            }
        } finally {
            br.close();
        }
    }

    private static int[] parseMonthDay(String s) {
        int p = s.indexOf('-');
        if (p <= 0) return null;
        int m = parseInt(s.substring(0, p));
        int d = parseInt(s.substring(p + 1));
        if (m < 1 || m > 12 || d < 1 || d > 31) return null;
        return new int[]{m, d};
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 公历日序（1970-01-01 起），只用来做日期差。 */
    private static long days(int y, int m, int d) {
        y -= m <= 2 ? 1 : 0;
        long era = (y >= 0 ? y : y - 399) / 400;
        long yoe = y - era * 400;
        long doy = (153 * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }
}
