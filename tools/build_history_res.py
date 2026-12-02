#!/usr/bin/env python3
"""把 dataOfhistory/ 里的历史统计压成 App 能直接读的小 CSV。

源数据是 Copernicus L3S 1982–2026 的日值统计；这里只保留界面用得到的字段，
生成的文件放进 app/res/raw/，随 APK 一起分发。源目录本身不参与构建。

用法：
    python3 tools/build_history_res.py
"""
from __future__ import annotations

import csv
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "dataOfhistory"
DST = ROOT / "app" / "res" / "raw"


def f2(value: str) -> str:
    return f"{float(value):.2f}"


def write_daily() -> int:
    src = SRC / "Shilaoren_daily_climatology_by_calendar_day.csv"
    out = DST / "history_daily.csv"
    rows = 0
    with src.open(newline="", encoding="utf-8") as f, out.open("w", newline="", encoding="utf-8") as o:
        reader = csv.DictReader(f)
        writer = csv.writer(o, lineterminator="\n")
        writer.writerow(["month_day", "median", "q1", "q3", "p10", "p90", "min", "max", "years"])
        for r in reader:
            writer.writerow([
                r["month_day"],
                f2(r["historical_median_c"]),
                f2(r["q25_c"]),
                f2(r["q75_c"]),
                f2(r["p10_c"]),
                f2(r["p90_c"]),
                f2(r["historical_min_c"]),
                f2(r["historical_max_c"]),
                int(r["sample_years"]),
            ])
            rows += 1
    return rows


def write_monthly() -> int:
    src = SRC / "Shilaoren_monthly_boxplot_statistics.csv"
    out = DST / "history_monthly.csv"
    rows = 0
    with src.open(newline="", encoding="utf-8") as f, out.open("w", newline="", encoding="utf-8") as o:
        reader = csv.DictReader(f)
        writer = csv.writer(o, lineterminator="\n")
        writer.writerow(["month", "median", "q1", "q3", "p10", "p90", "min", "max", "days"])
        for r in reader:
            writer.writerow([
                int(r["month"]),
                f2(r["median_c"]),
                f2(r["q25_c"]),
                f2(r["q75_c"]),
                f2(r["p10_c"]),
                f2(r["p90_c"]),
                f2(r["min_c"]),
                f2(r["max_c"]),
                int(r["sample_days"]),
            ])
            rows += 1
    return rows


def write_years() -> int:
    src = SRC / "Shilaoren_nearby_daily_area_SST.csv"
    out = DST / "history_years.csv"
    rows: list[tuple[str, int, str]] = []
    with src.open(newline="", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for r in reader:
            value = r["area_mean_sst_c"].strip()
            date = r["date"].strip()
            if not value or len(date) < 10:
                continue
            rows.append((date[5:], int(date[:4]), f2(value)))
    rows.sort(key=lambda x: (x[0], x[1]))
    with out.open("w", newline="", encoding="utf-8") as o:
        writer = csv.writer(o, lineterminator="\n")
        writer.writerow(["month_day", "year", "value"])
        writer.writerows(rows)
    return len(rows)


def main() -> None:
    DST.mkdir(parents=True, exist_ok=True)
    n_daily = write_daily()
    n_monthly = write_monthly()
    n_years = write_years()
    print(f"history_daily.csv   {n_daily} rows")
    print(f"history_monthly.csv {n_monthly} rows")
    print(f"history_years.csv   {n_years} rows")


if __name__ == "__main__":
    main()
