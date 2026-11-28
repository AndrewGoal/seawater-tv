package com.seawater.tv;

import android.content.Context;
import android.content.SharedPreferences;

/** 上一次成功拿到的原始 JSON，存着就永不白屏。 */
public class Cache {
    private static final String PREF = "seawater_cache";
    private final SharedPreferences sp;

    public Cache(Context ctx) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public void save(String marineJson, String airJson, long ts) {
        sp.edit()
          .putString("marine", marineJson)
          .putString("air", airJson)
          .putLong("ts", ts)
          .apply();
    }

    public String marine() { return sp.getString("marine", null); }
    public String air()    { return sp.getString("air", null); }
    public long ts()       { return sp.getLong("ts", 0L); }

    /** 有海温原始数据才算有缓存。 */
    public boolean hasUsable() { return marine() != null; }
}
