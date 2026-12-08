# 海水温度 · Android TV

给家里老人用的极简电视大屏：一眼看清 **青岛石老人海水浴场现在多少度**、
比空气暖还是冷、最近 8 天在升温还是降温；右下角看节气，按上键看全年每月，按下键看这一天的往年。

![界面](design/proto_history_home.png)

> 1920×1080 设计稿渲染，示例数据。首页只有这一屏；上下键打开两个全屏历史页，反方向键或返回键回首页。

## 为什么是这种设计

- **只回答三个问题**：海水多少度 / 跟今天气温差多少 / 这几天在变冷还是变暖。
- **再多一点背景**：上键看全年每月，下键看这一天往年一般多少度、在什么范围、最接近哪一年。
- **右下角看时令**：阴历、当前节气第几天/共几天；数九、三伏在对应时段显示当前九/伏的第几天。
- **遥控器只有 OK、方向键、返回**：首页上下进入历史页，历史页再按反方向回首页；
  左右翻看前后几天，OK 刷新，返回退出；其他键吞掉，乱按不会退出。
- **大字**：海水温度 240px、气温 68px，3 米外能看清；不依赖触摸、不需要滑动。
- **一支固定刻度的温度计**：−20° 到 40° 全年不变，海水、今日最高/最低、当前、体感
  全部落在同一把尺子上，今年和明年可以直接比位置。
- **不画折线图**：8 天通常只变 1–2°C，拉满纵轴会制造假波动；改用 8 个大字数字格。
- **左右键翻看某一天**：焦点在 8 天上循环移动，非今天只留那天的海水温度和最高/最低，
  不猜当前与体感；打开时永远从今天开始。
- **打开才取数**：不做后台刷新、不做定时任务、不开机自启。
- **断网也有东西看**：缓存上一次数据；彻底没缓存才显示「没连上网 · 按任意键重试」。
- **数据时间看得见**：右上角小字分别显示海水、气温最后成功获取的时间；
  哪个来源用了缓存，就在那一行末尾标「缓存」，不会把旧数据说成刚更新。

## 翻看某一天

按左右键，白色焦点框在 8 天里循环移动。非今天只显示那天的海水温度和最高/最低，
当前、体感、结论条都收起来，避免把今天的数据安到别的日子上；「今天」始终保留亮底和字样。
某一天接口没数据时，8 天格仍然显示星期和「暂无」，焦点页标题也显示那天的日期。

![聚焦明天](design/proto_history_focus.png)

## 历史海水（上下键）

首页左栏在「比空气暖」下面多两行：`往年同期 12.6° 16个年份`、`比往年暖 1.1°`。
温度计左侧用一条带鱼钩箭头的白色引线标出当天历史中位数，和海水温度是同一种引线画法；
引线从 `……个年份` 末尾斜拉到温度计中位数位置，所以不再单独写「往年」。
这两行和引线都跟着左右键的焦点日期走，不是固定今天。

![首页往年同期](design/proto_history_home.png)

**下键：单日详情。** 大字显示现在/预报海水，下面是判断、解释和
`最接近 2006 年同一天 13.1°`；右侧一条范围带：细线是往年最低~最高，
粗条是一半日子的范围，白线是往年一般，虚线是现在/预报的位置。
下方两个标签分两行显示，例如 `最低11.0°` / `↑2009年`、`最高14.2°` / `↑2024年`。

![单日历史](design/proto_history_down.png)

**上键：全年月度。** 12 根柱子是往年每月中位数，当前月份更亮；
横贯全图的虚线是现在海水温度，右侧小牌写 `现在 13.7°`；
左栏给出当前月的中位数和 `八成年份在 P10–P90°` 的范围。

![全年月度](design/proto_history_up.png)

- 历史主指标用**中位数**，不用平均数：同日有效年份只有 3–26 年，中位数更稳。
- 下键的粗条是 Q1–Q3（一半日子），上键的「八成年份」是 P10–P90；
  两种说法都在画面上用小字解释，不要求老人懂统计名词。
- 「最接近哪一年」取同一天历史值里离现在最近的一年，是气候类比，不是预报。
- 二级页是模态的：月度页按下回首页，按日页按上回首页；返回键也回首页；左右键在二级页也翻看 8 天。

### 阴历 / 节气 / 数九 / 三伏

首页右下角常显，节气连同日期进程整列竖排，阴历日期一列在其右侧：

```
大      十   ← 节气名 46px 纵向（当天是节气时放大变青）
雪      月
第      三   ← 进度：第 / X/Y / 天 三行小字
2/15    十
天           ← 阴历日期 46px 纵向
数九 未到     ← 实际进入时段：彩色高亮、字号放大
```

- 节气连同其日期进程（第X/共Y天）整列竖排，不用「节气」label；
  阴历日期一列在其右侧，两列同高起排。
- 下面只显示一个：数九或三伏；正在时段内的优先，都不在时显示更早开始的，
  不会同时出现两行 `未到`。实际进入时段的数九/三伏用彩色高亮、字号放大，
  未到则灰色小字。
- 全部跟着左右键的焦点日期走：焦点换到明天，阴历和节气也换到明天。
- `数九` 进入时段后显示当前九：`一九 第X天 / 共9天`、`二九…`、`三九…`，
  每九 9 天，共 81 天。三九就是冬至后的第 19–27 天。
- `三伏` 进入时段后显示当前伏：`头伏 第X天 / 共10天`、
  `中伏 第X天 / 共10或20天`、`末伏 第X天 / 共10天`。
- 不在时段内显示灰色 `未到`。
- 阴历用 Android 系统自带的 ICU 农历（Android 7.0+），更老的设备只隐藏阴历这一行。
- 节气按太阳视黄经每 15° 一个交点计算，日期取 `Asia/Shanghai`。
- 日期表 `app/res/raw/solar_terms.csv` 覆盖 2000–2100，由
  `tools/build_solar_terms_res.py` 生成；脚本会自检 2024/2025/2026 的头伏与总天数。

## 装到电视

要求 Android 5.0+（`minSdk 21`），电视或盒子带遥控器即可。

```bash
adb connect <电视IP>:5555
adb install -r seawater-tv.apk
adb shell am start -n com.seawater.tv/.MainActivity
```

装完后会出现在电视的「应用」里，名字叫 **海水温度**，图标是深底青色温度计。
部分电视的桌面不会自动把新 App 放到首屏，需要进「应用 / 全部应用」里找。

## 自己构建

不用 Gradle，`aapt2 → javac → d8 → zipalign → apksigner` 一条命令：

```bash
export ANDROID_SDK="$HOME/android-sdk"      # 需要 platforms;android-34 + build-tools;34.0.0
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./build.sh
```

输出 `seawater-tv.apk`（约 85 KB，含压缩后的历史/节气表）。首次构建会自动生成 `keystore.jks`
（密码在脚本里，仅供自用）；**以后升级要保留这个文件**，否则签名变了只能先卸载再装。

依赖：JDK 17、Android SDK build-tools 34、`zip`、`keytool`。

## 改界面

界面不是 XML 布局，而是 `BoardView.java` 里按 1920×1080 设计坐标整屏 Canvas 绘制，
运行时按屏宽等比缩放。首页和历史三页都在 `design/proto_history.html`
（首页直接打开，`?p=down` / `?p=up`，`?f=3` 聚焦「明天」），都用同一套坐标，
改完可以 1:1 对照；`design/proto_e2.html` 是最早一版首页稿，保留作对照。

```bash
# 渲染设计稿为 1920×1080 PNG（?f=3 是聚焦「明天」的状态）
chromium --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1920,1080 \
  --screenshot=design/proto_history_home.png --virtual-time-budget=1500 \
  "file://$PWD/design/proto_history.html"
chromium --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1920,1080 \
  --screenshot=design/proto_history_focus.png --virtual-time-budget=1500 \
  "file://$PWD/design/proto_history.html?f=3"

# 或者直接推到电视上看（需要先写电视地址）
echo 192.168.1.50:5555 > .tv
./push.sh
```

历史页的预览图已放在 `design/proto_history_*.png`，用同样命令加 `?p=down` / `?p=up`
重渲染；`?p=down&f=3` 是单日页聚焦「明天」的状态。

详细版面、颜色、文案规则见 [`design/design-spec.md`](design/design-spec.md)。

## 数据

| 用途 | 来源 |
|---|---|
| 实时海温 | `marine-api.open-meteo.com/v1/marine`（`sea_surface_temperature`，past 2 天 + 未来 5 天） |
| 实时气温 | `api.open-meteo.com/v1/forecast`（当前/体感/风、逐日最高/最低） |
| 历史统计 | 本地 `app/res/raw/history_*.csv`（Copernicus L3S 1982–2026） |
| 节气/三伏 | 本地 `app/res/raw/solar_terms.csv`（2000–2100） |
| 阴历 | Android 系统 ICU `ChineseCalendar`（API 24+） |

坐标 `36.0917, 120.4697`。实时接口免费、无需 API key。

**实时海温是海洋模式的日更新值，不是岸边实测水温。**
模型格点落在浴场外海约 4 km，和岸边体感可能差 0.5–1°C。

历史统计来自 Copernicus L3S 1982–2026 的日值：16,333 个日历日里 5,817 天有效（35.6%），
同一天的有效年份中位数约 16 年（3–26 年）。它和实时 Open-Meteo marine 不是同一产品，
上下键里的「往年」只作气候背景，不是同源实测对比。历史源文件放在 `dataOfhistory/`，
由 `tools/build_history_res.py` 压成三个小 CSV 后放进 `app/res/raw/`；App 构建和运行不直接读取源目录。
节气/三伏表由 `tools/build_solar_terms_res.py` 生成，覆盖 2000–2100；数九由冬至现算，阴历用系统 ICU。
超出日期表范围时对应文字块不显示。

## 目录

```
app/                     Android 工程（无 Gradle）
  AndroidManifest.xml
  res/                   图标、TV banner、字符串
    raw/                 历史统计 + 节气/三伏 CSV
  src/com/seawater/tv/
    MainActivity.java    生命周期、取数调度、按键
    BoardView.java       整屏 Canvas 手绘（首页 + 两个历史页）
    History.java         历史 CSV 解析 / 同日中位数 / 最接近年份
    SolarTerm.java       节气/数九/三伏日期表解析与当日定位
    Lunar.java           公历转农历（系统 ICU，API 24+）
    LunarIcu.java        ChineseCalendar 调用封装
    Api.java             HTTP + JSON 解析
    Cache.java           SharedPreferences 缓存
    Snapshot.java        一屏所需的数据
tools/
  build_history_res.py   从 dataOfhistory/ 生成 res/raw 三个小 CSV
  build_solar_terms_res.py  生成 2000–2100 节气/三伏表
dataOfhistory/           历史源数据、质量说明和统计图（Copernicus L3S）
build.sh                 aapt2 + javac + d8 + apksigner
push.sh                  渲染设计稿并推到电视
design/
  design-spec.md         版面 / 颜色 / 数据 / 行为规格
  proto_history.html     首页 + 历史页设计稿（?p=down / ?p=up / ?f=3）
  proto_e2.html          最早一版首页稿（保留对照）
  proto_history_*.png    首页、聚焦明天、单日、单日预报、全年月度渲染
  proto_e2.png           早期首页渲染（保留）
  proto_focus.png        早期聚焦「明天」渲染（保留）
```

## 已知取舍

- 固定刻度让全年可比，但夏季 1–2°C 的日变化在温度计上只占十几像素。
- 右栏规则是「最高第一、最低最后」，大风天体感低于最低时，两条蓝色引线会交叉一次。
- 海温是模型值，不是浴场水温计；追求实时实测需要另找数据源。
- 历史只有 35.6% 的日历日有效，同日样本 3–26 年；「往年一般」是气候背景，不是保证。
- 历史是 Copernicus L3S，实时是 Open-Meteo marine，两者不是同源产品；比较看位置，不看小数级差异。
- 节气/三伏表覆盖 2000–2100；阴历依赖 Android 7.0+ 的系统 ICU，更老的设备只隐藏阴历一行。

## License

[MIT](LICENSE)
