package com.seawater.tv;

import android.os.Build;

/**
 * 公历转农历（只取月/日，例如「冬月初三」）。
 *
 * Android 7.0（API 24）起系统自带 android.icu.util.ChineseCalendar，
 * 直接用它算，避免在 App 里再维护一份农历表。更老的系统不支持时返回 null，
 * 首页只少了这一行，不影响其它内容。
 */
public class Lunar {

    public static String of(int year, int month, int day) {
        if (Build.VERSION.SDK_INT < 24) return null;
        try {
            // 反射加载，避免 API 21–23 在类校验阶段碰到不存在的 android.icu。
            Class<?> cls = Class.forName("com.seawater.tv.LunarIcu");
            java.lang.reflect.Method m = cls.getMethod(
                    "of", int.class, int.class, int.class);
            return (String) m.invoke(null, year, month, day);
        } catch (Throwable e) {
            return null;
        }
    }
}
