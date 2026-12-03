#!/usr/bin/env python3
"""生成 App 用的节气/三伏日期表。

节气用 Meeus 太阳视黄经公式求交点，换算成 Asia/Shanghai 的日期；
数九（一九…九九）由 App 从冬至当天起算，不单独存表；
三伏按「夏至三庚入伏、立秋一庚末伏」计算，表里存初伏起点和总天数。

三伏需要知道哪一天是庚日。以 2026-07-15（2026 年初伏）为锚点，
每 10 天一个庚日；2024/2025 的初伏也能对上公开日历。

用法：
    python3 tools/build_solar_terms_res.py
"""
from __future__ import annotations

import csv
import datetime as dt
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "app" / "res" / "raw" / "solar_terms.csv"

START_YEAR = 2000
END_YEAR = 2100
TERM_YEAR_MIN = START_YEAR - 1
TERM_YEAR_MAX = END_YEAR + 1

# 按公历年的先后顺序：小寒…冬至
TERMS = [
    (285, "小寒"), (300, "大寒"), (315, "立春"), (330, "雨水"),
    (345, "惊蛰"), (0, "春分"), (15, "清明"), (30, "谷雨"),
    (45, "立夏"), (60, "小满"), (75, "芒种"), (90, "夏至"),
    (105, "小暑"), (120, "大暑"), (135, "立秋"), (150, "处暑"),
    (165, "白露"), (180, "秋分"), (195, "寒露"), (210, "霜降"),
    (225, "立冬"), (240, "小雪"), (255, "大雪"), (270, "冬至"),
]

ROUGH = {
    285: (1, 5), 300: (1, 20), 315: (2, 4), 330: (2, 19),
    345: (3, 5), 0: (3, 20), 15: (4, 5), 30: (4, 20),
    45: (5, 5), 60: (5, 21), 75: (6, 5), 90: (6, 21),
    105: (7, 7), 120: (7, 22), 135: (8, 7), 150: (8, 23),
    165: (9, 7), 180: (9, 23), 195: (10, 8), 210: (10, 23),
    225: (11, 7), 240: (11, 22), 255: (12, 7), 270: (12, 21),
}

GENG_ANCHOR = dt.date(2026, 7, 15)  # 2026 年初伏，庚日


def jd_from_dt(value: dt.datetime) -> float:
    y, m, d = value.year, value.month, value.day
    frac = (value.hour + value.minute / 60 + value.second / 3600) / 24
    if m <= 2:
        y -= 1
        m += 12
    a = y // 100
    b = 2 - a + a // 4
    return int(365.25 * (y + 4716)) + int(30.6001 * (m + 1)) + d + b - 1524.5 + frac


def dt_from_jd(jd: float) -> dt.datetime:
    jd += 0.5
    z = int(jd)
    f = jd - z
    if z < 2299161:
        a = z
    else:
        alpha = int((z - 1867216.25) / 36524.25)
        a = z + 1 + alpha - alpha // 4
    b = a + 1524
    c = int((b - 122.1) / 365.25)
    d = int(365.25 * c)
    e = int((b - d) / 30.6001)
    day = b - d - int(30.6001 * e) + f
    month = e - 1 if e < 14 else e - 13
    year = c - 4716 if month > 2 else c - 4715
    whole = int(day)
    secs = int(round((day - whole) * 86400))
    return dt.datetime(year, month, whole) + dt.timedelta(seconds=secs)


def apparent_longitude(jd: float) -> float:
    t = (jd - 2451545.0) / 36525.0
    l0 = 280.46646 + t * (36000.76983 + t * 0.0003032)
    m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
    mr = math.radians(m)
    c = (math.sin(mr) * (1.914602 - t * (0.004817 + 0.000014 * t))
         + math.sin(2 * mr) * (0.019993 - 0.000101 * t)
         + math.sin(3 * mr) * 0.000289)
    omega = 125.04 - 1934.136 * t
    return (l0 + c - 0.00569 - 0.00478 * math.sin(math.radians(omega))) % 360


def term_date(year: int, target: int) -> dt.date:
    month, day = ROUGH[target]
    jd = jd_from_dt(dt.datetime(year, month, day, 12))
    for _ in range(20):
        longitude = apparent_longitude(jd)
        diff = ((target - longitude + 180) % 360) - 180
        jd += diff / 0.98564736
    local = dt_from_jd(jd) + dt.timedelta(hours=8)
    return local.date()


def first_geng_on_or_after(day: dt.date) -> dt.date:
    for i in range(10):
        d = day + dt.timedelta(days=i)
        if (d - GENG_ANCHOR).days % 10 == 0:
            return d
    raise RuntimeError("庚日计算失败")


def sanfu(year: int) -> tuple[dt.date, int]:
    xiazhi = term_date(year, 90)
    liqiu = term_date(year, 135)
    chufu = first_geng_on_or_after(xiazhi) + dt.timedelta(days=20)
    mofu = first_geng_on_or_after(liqiu)
    return chufu, (mofu - chufu).days + 10


def mmdd(value: dt.date) -> str:
    return f"{value.month:02d}-{value.day:02d}"


def main() -> None:
    # 先缓存所有节气的具体日期，避免三九/三伏反复算
    cache: dict[int, dict[int, dt.date]] = {}
    for year in range(TERM_YEAR_MIN, TERM_YEAR_MAX + 1):
        cache[year] = {target: term_date(year, target) for target, _ in TERMS}

    # 自检：公开日历的 2024/2025/2026 初伏与总天数
    for year, expected_start, expected_days in [
        (2024, dt.date(2024, 7, 15), 40),
        (2025, dt.date(2025, 7, 20), 30),
        (2026, dt.date(2026, 7, 15), 40),
    ]:
        start, days = sanfu(year)
        if start != expected_start or days != expected_days:
            raise RuntimeError(f"{year} 三伏自检失败: {start} {days}")

    rows = []
    for year in range(START_YEAR, END_YEAR + 1):
        terms = cache[year]
        row = [year] + [mmdd(terms[target]) for target, _ in TERMS]
        sanfu_start, sanfu_days = sanfu(year)
        row += [mmdd(sanfu_start), sanfu_days]
        rows.append(row)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    with OUT.open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(["year"] + [f"t{i}" for i in range(24)]
                        + ["sanfu_start", "sanfu_days"])
        writer.writerows(rows)

    print(f"{OUT}  {len(rows)} rows")
    print("2026 节气:", " ".join(f"{name}{mmdd(cache[2026][target])}"
                                for target, name in TERMS))
    print("2026 三伏:", sanfu(2026))
    print("2027 三九:", cache[2026][270] + dt.timedelta(days=18))


if __name__ == "__main__":
    main()
