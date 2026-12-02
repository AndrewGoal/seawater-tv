# 海水温度 · Android TV

给家里老人用的极简电视大屏：一眼看清 **青岛石老人海水浴场现在多少度**、
比空气暖还是冷、最近 8 天在升温还是降温。

![界面](design/proto_e2.png)

> 1920×1080 设计稿渲染，示例数据。真机上只有这一屏，没有菜单、没有按钮、没有二级页面。

## 为什么是这种设计

- **只回答三个问题**：海水多少度 / 跟今天气温差多少 / 这几天在变冷还是变暖。
- **遥控器只有 OK、方向键、返回**：OK 刷新，左右翻看前后几天，返回退出，其他键吞掉，乱按不会退出。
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

![聚焦明天](design/proto_focus.png)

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

输出 `seawater-tv.apk`（约 33 KB）。首次构建会自动生成 `keystore.jks`
（密码在脚本里，仅供自用）；**以后升级要保留这个文件**，否则签名变了只能先卸载再装。

依赖：JDK 17、Android SDK build-tools 34、`zip`、`keytool`。

## 改界面

界面不是 XML 布局，而是 `BoardView.java` 里按 1920×1080 设计坐标整屏 Canvas 绘制，
运行时按屏宽等比缩放。设计稿 `design/proto_e2.html` 用同一套坐标，改完可以 1:1 对照。

```bash
# 渲染设计稿为 1920×1080 PNG（?f=3 是聚焦「明天」的状态）
chromium --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1920,1080 \
  --screenshot=design/proto_e2.png --virtual-time-budget=1500 \
  "file://$PWD/design/proto_e2.html"
chromium --headless=new --disable-gpu --hide-scrollbars \
  --force-device-scale-factor=1 --window-size=1920,1080 \
  --screenshot=design/proto_focus.png --virtual-time-budget=1500 \
  "file://$PWD/design/proto_e2.html?f=3"

# 或者直接推到电视上看（需要先写电视地址）
echo 192.168.1.50:5555 > .tv
./push.sh design/proto_e2.html
```

详细版面、颜色、文案规则见 [`design/design-spec.md`](design/design-spec.md)。

## 数据

| 用途 | 接口 |
|---|---|
| 海温 | `marine-api.open-meteo.com/v1/marine`（`sea_surface_temperature`，past 2 天 + 未来 5 天） |
| 气温 | `api.open-meteo.com/v1/forecast`（当前/体感/风、逐日最高/最低） |

坐标 `36.0917, 120.4697`。免费、无需 API key。

**海温是 Copernicus 海洋模式的日更新值，不是岸边实测水温。**
模型格点落在浴场外海约 4 km，和岸边体感可能差 0.5–1°C。

## 目录

```
app/                     Android 工程（无 Gradle）
  AndroidManifest.xml
  res/                   图标、TV banner、字符串
  src/com/seawater/tv/
    MainActivity.java    生命周期、取数调度、按键
    BoardView.java       整屏 Canvas 手绘
    Api.java             HTTP + JSON 解析
    Cache.java           SharedPreferences 缓存
    Snapshot.java        一屏所需的数据
build.sh                 aapt2 + javac + d8 + apksigner
push.sh                  渲染设计稿并推到电视
design/
  design-spec.md         版面 / 颜色 / 数据 / 行为规格
  proto_e2.html          1920×1080 设计稿（1:1，?f=3 为非今天聚焦态）
  proto_e2.png           设计稿渲染
  proto_focus.png        聚焦「明天」的渲染
```

## 已知取舍

- 固定刻度让全年可比，但夏季 1–2°C 的日变化在温度计上只占十几像素。
- 右栏规则是「最高第一、最低最后」，大风天体感低于最低时，两条蓝色引线会交叉一次。
- 海温是模型值，不是浴场水温计；追求实时实测需要另找数据源。

## License

[MIT](LICENSE)
