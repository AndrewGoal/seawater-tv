# 青岛石老人附近海域海表温度：数据质量与逐日气候态

## 数据来源与范围
- 来源：Copernicus Marine ODYSSEA 多年度卫星融合海表温度产品
- Product ID: SST_GLO_PHY_L3S_MY_010_039
- Dataset ID: cmems_obs-sst_glo_phy_my_l3s_P1D-m_202311
- 文件标题：Merged collation of sea surface temperature from multiple satellite sources
- 变量：adjusted_sea_surface_temperature
- 原始单位：K；输出单位：°C（摄氏度 = K - 273.15）
- 文件时间轴：1982-01-01 至 2026-09-19，共 16333 个日历日

## 空间选点策略
使用石老人附近四个最近的有效海洋网格点构成小区域：
- 纬度：35.950°N、36.050°N
- 经度：120.450°E、120.550°E
- 四个网格点：35.95N/120.45E、35.95N/120.55E、36.05N/120.45E、36.05N/120.55E
- 以石老人海滩约 36.09N, 120.49E 作粗略参考，四点距离约 5.7–16.5 km。
- 每个日期先对当天有值的网格点求空间平均；至少需要 2 个有效网格点才保留该日区域平均，避免单像元代表整个区域。
- 不做缺测插值。缺测日温度为空。

## 数据质量
- 四个网格点总有效像元-日观测数：21,229
- 区域日均值有效天数：5,817/16,333（35.6%）
- 区域日均值有效日期：1982-01-04 至 2026-09-17
- 四点范围内质量等级计数：Q4=1,653, Q5=19,576
- Q4 表示 acceptable quality，Q5 表示 best quality；未发现 Q3 或更低质量的有效像元。
- 区域日均值总体均值/最低/最高：14.20/1.76/29.35 °C
- 每个日历日（MM-DD）跨年样本数：中位数 16 年，范围 3–26 年。

## 统计定义
- Daily climatology：将不同年份的同一月-日（例如所有年份的 11-29）放在一起统计，给出均值、中位数、25/75 分位数（箱线图 IQR）、10/90 分位数、极值和样本年数。
- Monthly boxplot：将全部有效日区域平均按月份分组，绘制每个月的箱线图；箱体为 Q1–Q3，中线为中位数，须为 1.5×IQR 范围（图中为清晰起见不显示离群点）。
- 年度覆盖率单独提供，早期年份观测较少，解释年度均值时应结合覆盖率。

## 预报对照
- 2026-11-29 至 2026-12-05 的 7 天预报来自 Mare.Milazzo 青岛海温页面，预报列表依次为 13.5、13.4、13.3、13.4、13.5、13.6、13.6°C。页面另显示 11 月 29 日日平均约 13.4°C；当日预报值与日平均口径略有差别。
- 预报数据与历史 Copernicus 区域统计不是同一产品/同一网格，适合做气候背景比较，不应视为严格同源验证。
- 当前预报数据来源页面：https://mare.milazzo.life/zh/sea-temperature-qingdao-cn-1797929/

## 文件说明
- Shilaoren_nearby_daily_area_SST.csv：逐日区域平均值及有效网格数、质量等级计数。
- Shilaoren_daily_climatology_by_calendar_day.csv：全年 366 个日历日的历史均值、中位数、分位数和样本数。
- Shilaoren_monthly_boxplot_statistics.csv：每月箱线图统计值。
- Shilaoren_forecast_vs_historical_climatology_2026-11-29.csv：当前 7 天预报与对应历史逐日气候态对照。
- Shilaoren_grid_cell_quality_audit.csv：27 个网格点的数据覆盖和质量等级审计。
- Shilaoren_annual_coverage_and_mean.csv：年度有效日数、覆盖率和年度平均值。
- Shilaoren_daily_climatology_with_forecast.png：每日气候态曲线、IQR 阴影和当前预报叠加。
- Shilaoren_monthly_boxplot.png：12 个月箱线图。


## 统计来源
https://chatgpt.com/share/6b0feb75-6fd4-83ee-a97d-18b6da35abef
