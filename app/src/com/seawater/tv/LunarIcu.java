package com.seawater.tv;

import android.icu.util.ChineseCalendar;

/** API 24+ 才加载：用系统 ICU 的 ChineseCalendar 转农历月日。 */
public class LunarIcu {

    private static final String[] MONTHS = {
            "", "正月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "冬月", "腊月"
    };
    private static final String[] DIGITS = {
            "", "一", "二", "三", "四", "五", "六", "七", "八", "九"
    };

    public static String of(int year, int month, int day) {
        ChineseCalendar cc = new ChineseCalendar();
        cc.setTimeZone(android.icu.util.TimeZone.getTimeZone("Asia/Shanghai"));
        java.util.GregorianCalendar gc = new java.util.GregorianCalendar(
                java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        gc.clear();
        gc.set(year, month - 1, day, 12, 0, 0);
        cc.setTimeInMillis(gc.getTimeInMillis());

        int lunarMonth = cc.get(ChineseCalendar.MONTH) + 1;
        int lunarDay = cc.get(ChineseCalendar.DAY_OF_MONTH);
        boolean leap = cc.get(ChineseCalendar.IS_LEAP_MONTH) == 1;
        String monthName = MONTHS[lunarMonth];
        if (leap) monthName = "闰" + monthName;
        return monthName + dayName(lunarDay);
    }

    private static String dayName(int day) {
        if (day == 10) return "初十";
        if (day == 20) return "二十";
        if (day == 30) return "三十";
        int tens = day / 10;
        int ones = day % 10;
        String prefix = tens == 0 ? "初" : tens == 1 ? "十" : tens == 2 ? "廿" : "三";
        return prefix + DIGITS[ones];
    }
}
