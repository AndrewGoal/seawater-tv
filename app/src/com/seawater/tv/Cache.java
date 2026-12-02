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

    public void saveMarine(String json, long ts) {
        sp.edit()
          .putString("marine", json)
          .putLong("marine_ts", ts)
          .apply();
    }

    public void saveAir(String json, long ts) {
        sp.edit()
          .putString("air", json)
          .putLong("air_ts", ts)
          .apply();
    }

    public String marine() { return sp.getString("marine", null); }
    public String air()    { return sp.getString("air", null); }

    /** 旧缓存只有 ts，升级后两个来源都先沿用它；新版本不再改写 ts。 */
    public long marineTs() { return sp.getLong("marine_ts", sp.getLong("ts", 0L)); }
    public long airTs()    { return sp.getLong("air_ts", sp.getLong("ts", 0L)); }

    /** 有海温原始数据才算有缓存。 */
    public boolean hasUsable() { return marine() != null; }
}
