package com.seawater.tv;

/** 一屏所需的全部数据。任何字段都允许为 null（= 暂无）。 */
public class Snapshot {
    public long seaFetchedAtMs;           // 海水数据最后成功获取时间；0 = 未知
    public long airFetchedAtMs;           // 气温数据最后成功获取时间；0 = 未知
    public boolean seaFromCache;
    public boolean airFromCache;

    public Double seaNow;                 // 当前海水温度
    public String[] dayLabel = new String[8];   // 前天/昨天/今天/明天/后天/周X
    public String[] dayDate = new String[8];    // 11月30日
    public String[] dayIso = new String[8];     // 2026-11-30，给节气/农历定位用
    public Double[] dayValue = new Double[8];
    public String trendText = "";         // 在降温：5 天后约低 1.2°

    public Double airNow;                 // 当前气温
    public Double airMax;                 // 今日最高
    public Double airMin;                 // 今日最低
    public Double airFelt;                // 体感
    public String windText = "";          // 风大 / 有风 / 微风

    // 与 8 天窗口对齐的逐日气温；[2] = 今天
    public Double[] airMaxDay = new Double[8];
    public Double[] airMinDay = new Double[8];

    public boolean hasSea() { return seaNow != null; }
    public boolean hasAirRange() { return airMax != null && airMin != null; }
}
