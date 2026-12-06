package com.seawater.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * 整屏手绘。所有坐标都按 1920x1080 设计稿写死，运行时按屏幕宽度等比缩放，
 * 所以大屏上和在浏览器里看到的原型逐像素一致。
 */
public class BoardView extends View {

    // ---------------- 设计稿坐标 ----------------
    static final float W = 1920f, H = 1080f;

    static final float TUBE_X = 918f, TUBE_W = 84f, TUBE_TOP = 30f, TUBE_BOT = 746f;
    static final float TUBE_R = 42f;
    static final float S_LO = -20f, S_HI = 40f;

    static final float SEA_X = 98f;
    static final float SEA_BLOCK_CY = 393f;   // 左侧整块（标签+数字+结论条+历史）的垂直中心
    static final float BADGE_H = 92f;

    static final float LIST_X = 1160f, LABEL_W = 126f;
    static final float TITLE_CY = 139f;
    static final float ROW_TOP = 196f, ROW_H = 134f;

    static final float RULE_Y = 764f, DAY_TITLE_CY = 800f;
    static final float CELL_TOP = 845f, CELL_H = 183f, CELL_GAP = 16f;
    static final float CELL_W = (1776f - 7 * CELL_GAP) / 8f;

    // ---------------- 颜色 ----------------
    static final int C_BG = 0xFF04121C;
    static final int C_CARD = 0xFF0C2536;
    static final int C_CARD_TODAY = 0xFF123C56;
    static final int C_TUBE_FILL = 0xFF0A2130;
    static final int C_TUBE_LINE = 0xFF1D4A66;
    static final int C_SEA = 0xFF6FD3FF;
    static final int C_AIR = 0xFFFFC266;
    // 温度色阶：HSV 色相 230°(冷蓝) → 360°(热红)，短路径经过品红，S/V 固定
    static final float RAMP_HUE_COLD = 230f, RAMP_HUE_HOT = 360f;
    static final float RAMP_S = 0.70f, RAMP_V = 1.0f;
    static int ramp(double t) { return ramp(t, RAMP_S); }
    static int ramp(double t, float sat) {
        t = Math.max(0, Math.min(1, t));
        float h = (RAMP_HUE_COLD + (RAMP_HUE_HOT - RAMP_HUE_COLD) * (float) t) % 360f;
        return Color.HSVToColor(new float[]{h, sat, RAMP_V});
    }
    static final int C_MAX = 0xFFFF4D4D;   // 最热
    static final int C_MIN = 0xFF4D7BFF;   // 最冷
    static final int C_FELT = 0xFFA9C6DD;
    static final int C_LABEL = 0xFF8FB6D4;
    static final int C_DIM = 0xFF7F9DB8;
    static final int C_PLACE = 0xFFD3E8FB;
    static final int C_MUTED = 0xFF7896B2;
    static final int C_UNIT = 0xFF3F8FBD;
    static final int C_DELTA = 0xFF7590A8;
    static final int C_NA = 0xFF6F879C;
    static final int C_RULE = 0xFF16374E;
    static final int C_END = 0xFF55738C;
    static final int C_HINT = 0xFF5F7F99;
    static final int C_BADGE_TX = 0xFFD6EFFF;
    static final int C_BADGE_BD = 0xFF2F7FB8;
    static final int C_WARM = 0xFFFFB648;
    static final int C_COLD = 0xFF8FC7FF;
    static final int C_SUB = 0xFFA9C6DD;
    static final int C_NEAR = 0xFFB9D6EA;

    static final int STATE_READY = 0, STATE_ERROR = 1;

    static final int PAGE_HOME = 0, PAGE_DOWN = 1, PAGE_UP = 2;

    private Snapshot data;
    private History history;
    private SolarTerm solarTerm;
    private int state = STATE_READY;
    private boolean refreshing = false;
    private int focus = 2;        // 0..7，2 = 今天
    private int page = PAGE_HOME;

    public void moveFocus(int delta) {
        focus = (focus + delta + 8) % 8;
        invalidate();
    }

    public void resetFocus() {
        if (focus != 2) { focus = 2; invalidate(); }
    }

    public void setHistory(History h) {
        history = h;
        invalidate();
    }

    public void setSolarTerm(SolarTerm s) {
        solarTerm = s;
        invalidate();
    }

    public boolean isHome() { return page == PAGE_HOME; }

    public boolean isDownPage() { return page == PAGE_DOWN; }

    public boolean isUpPage() { return page == PAGE_UP; }

    public void showHome() {
        if (page != PAGE_HOME) { page = PAGE_HOME; invalidate(); }
    }

    public void showDown() {
        if (page != PAGE_DOWN) { page = PAGE_DOWN; invalidate(); }
    }

    public void showUp() {
        if (page != PAGE_UP) { page = PAGE_UP; invalidate(); }
    }

    private boolean isToday() { return focus == 2; }

    /** 优先用接口返回的日期，避免跨零点时本地日历和 8 天窗口错开。 */
    private int[] monthDayOfFocus() {
        if (data != null && data.dayDate[focus] != null) {
            String s = data.dayDate[focus];
            int m = s.indexOf('月'), d = s.indexOf('日');
            if (m > 0 && d > m) {
                try {
                    return new int[]{Integer.parseInt(s.substring(0, m)),
                            Integer.parseInt(s.substring(m + 1, d))};
                } catch (Exception ignored) { }
            }
        }
        return History.monthDay(focus - 2);
    }

    /** 焦点日的完整公历日期：2026-12-03 → {2026,12,3}。 */
    private int[] focusDate() {
        if (data != null && data.dayIso[focus] != null) {
            String s = data.dayIso[focus];
            if (s.length() >= 10) {
                try {
                    return new int[]{Integer.parseInt(s.substring(0, 4)),
                            Integer.parseInt(s.substring(5, 7)),
                            Integer.parseInt(s.substring(8, 10))};
                } catch (Exception ignored) { }
            }
        }
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        c.add(Calendar.DAY_OF_MONTH, focus - 2);
        return new int[]{c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH)};
    }

    /** 今天的月份也优先用接口日期，跨零点/旧缓存时和 8 天窗口保持一致。 */
    private int monthOfToday() {
        if (data != null && data.dayDate[2] != null) {
            String s = data.dayDate[2];
            int m = s.indexOf('月');
            if (m > 0) {
                try {
                    return Integer.parseInt(s.substring(0, m));
                } catch (Exception ignored) { }
            }
        }
        return History.currentMonth();
    }

    private Double seaOfFocus() {
        return data == null ? null : (isToday() ? data.seaNow : data.dayValue[focus]);
    }

    private Double maxOfFocus() {
        return data == null ? null : (isToday() ? data.airMax : data.airMaxDay[focus]);
    }

    private Double minOfFocus() {
        return data == null ? null : (isToday() ? data.airMin : data.airMinDay[focus]);
    }

    private final float sx, sy;   // 缩放与居中偏移

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface tfBold = Typeface.create("sans-serif", Typeface.BOLD);
    private final Typeface tfMed = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Typeface tfReg = Typeface.create("sans-serif", Typeface.NORMAL);
    private final RectF r = new RectF();
    private final Path path = new Path();

    public BoardView(Context c) {
        super(c);
        sx = 1f;
        sy = 1f;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setData(Snapshot s) {
        data = s;
        state = STATE_READY;
        invalidate();
    }

    public void setError() {
        state = STATE_ERROR;
        invalidate();
    }

    public void setRefreshing(boolean b) {
        refreshing = b;
        invalidate();
    }

    public boolean isError() { return state == STATE_ERROR; }

    private float yOf(double v) {
        double t = (v - S_LO) / (S_HI - S_LO);
        if (t < 0) t = 0;
        if (t > 1) t = 1;
        return (float) (TUBE_BOT - t * (TUBE_BOT - TUBE_TOP));
    }

    // ---------------- 绘制 ----------------

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float k = getWidth() / W;
        canvas.save();
        canvas.scale(k, k);
        canvas.translate(0, (getHeight() / k - H) / 2f);

        drawBackground(canvas);

        if (state == STATE_ERROR) {
            drawError(canvas);
            canvas.restore();
            if (refreshing) postInvalidateDelayed(80);   // 错误屏的转圈也要动
            return;
        }

        if (page == PAGE_DOWN) {
            drawDownPage(canvas);
            canvas.restore();
            return;
        }
        if (page == PAGE_UP) {
            drawUpPage(canvas);
            canvas.restore();
            return;
        }

        drawTopBar(canvas, true);
        drawTube(canvas);
        drawLeaders(canvas);
        drawSea(canvas);
        drawHomeHistory(canvas);
        drawAirList(canvas);
        drawSeasonInfo(canvas);
        drawDays(canvas);

        if (refreshing) drawSpinner(canvas, 1830f, 88f, 22f);
        canvas.restore();

        // 转圈要靠不断重绘才转得起来
        if (refreshing) postInvalidateDelayed(80);
    }

    private void drawBackground(Canvas canvas) {
        p.setShader(null);
        p.setColor(C_BG);
        canvas.drawRect(0, 0, W, H, p);

        p.setShader(new RadialGradient(200f, 120f, 1500f,
                new int[]{0xFF0E3049, 0x000E3049}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, H, p);

        p.setShader(new RadialGradient(1720f, 1000f, 1100f,
                new int[]{0xFF0A2436, 0x000A2436}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, W, H, p);
        p.setShader(null);
    }

    private void drawTopBar(Canvas canvas, boolean includeFetch) {
        text(canvas, "石老人海水浴场", SEA_X - 6, 88, 50, tfBold, C_PLACE, 0.02f, Paint.Align.LEFT);
        float w1 = width("石老人海水浴场", 50, tfBold, 0.02f);
        text(canvas, "青岛 · 崂山", SEA_X - 6 + w1 + 22, 88, 38, tfMed, C_MUTED, 0, Paint.Align.LEFT);

        String date = new java.text.SimpleDateFormat("M月d日 EEE", Locale.CHINA)
                .format(new java.util.Date());
        float wd = width(date, 38, tfMed, 0);
        text(canvas, date, 1848, 88, 38, tfMed, C_MUTED, 0, Paint.Align.RIGHT);
        String clock = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date());
        text(canvas, clock, 1848 - wd - 24, 88, 50, tfBold, C_PLACE, 0, Paint.Align.RIGHT);

        // 两个数据源各自最后成功获取的时间；用缓存时在对应行尾标「缓存」
        if (includeFetch && data != null) {
            String sea = "海水 " + fetchTime(data.seaFetchedAtMs)
                    + (data.seaFromCache ? " · 缓存" : "");
            String air = "气温 " + fetchTime(data.airFetchedAtMs)
                    + (data.airFromCache ? " · 缓存" : "");
            text(canvas, sea, 1848, 142, 26, tfReg, C_DIM, 0, Paint.Align.RIGHT);
            text(canvas, air, 1848, 174, 26, tfReg, C_DIM, 0, Paint.Align.RIGHT);
        }
    }

    /** 最后获取时间：今天只显示时:分，昨天/更早补上日期。 */
    private String fetchTime(long ms) {
        if (ms <= 0) return "—";
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(ms);
        String hm = new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms));
        if (t.get(Calendar.YEAR) != now.get(Calendar.YEAR)) {
            return new java.text.SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA).format(new Date(ms));
        }
        if (t.get(Calendar.DAY_OF_YEAR) != now.get(Calendar.DAY_OF_YEAR)) {
            Calendar y = Calendar.getInstance();
            y.add(Calendar.DAY_OF_YEAR, -1);
            if (y.get(Calendar.YEAR) == t.get(Calendar.YEAR)
                    && y.get(Calendar.DAY_OF_YEAR) == t.get(Calendar.DAY_OF_YEAR)) {
                return "昨天 " + hm;
            }
            return new java.text.SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(new Date(ms));
        }
        return hm;
    }

    private void drawTube(Canvas canvas) {
        r.set(TUBE_X, TUBE_TOP, TUBE_X + TUBE_W, TUBE_BOT);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(C_TUBE_FILL);
        canvas.drawRoundRect(r, TUBE_R, TUBE_R, p);

        // 焦点日的气温跨度：热→冷渐变，两端浓、中间淡
        Double dmax = maxOfFocus(), dmin = minOfFocus();
        if (dmax != null && dmin != null && dmax > dmin) {
            float top = yOf(dmax), bot = yOf(dmin);
            canvas.save();
            path.reset();
            path.addRoundRect(r, TUBE_R, TUBE_R, Path.Direction.CW);
            canvas.clipPath(path);
            int hot  = (ramp(1.0) & 0x00FFFFFF) | 0x9E000000;
            int hotM = (ramp(0.62) & 0x00FFFFFF) | 0x57000000;
            int coldM= (ramp(0.38) & 0x00FFFFFF) | 0x57000000;
            int cold = (ramp(0.0) & 0x00FFFFFF) | 0x9E000000;
            p.setShader(new LinearGradient(0, top, 0, bot,
                    new int[]{hot, hotM, coldM, cold},
                    new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(TUBE_X, top, TUBE_X + TUBE_W, bot, p);
            p.setShader(null);
            canvas.restore();
        }

        line.setColor(C_TUBE_LINE);
        line.setStrokeWidth(4f);
        canvas.drawRoundRect(r, TUBE_R, TUBE_R, line);

        // 刻度两端
        text(canvas, "40°", TUBE_X - 22, TUBE_TOP + 24, 34, tfMed, C_END, 0.01f, Paint.Align.RIGHT);
        text(canvas, "−20°", TUBE_X - 22, TUBE_BOT - 30, 34, tfMed, C_END, 0.01f, Paint.Align.RIGHT);
    }

    private void drawLeaders(Canvas canvas) {
        if (data == null) return;

        Double sea = seaOfFocus();
        if (sea != null) {
            float y = yOf(sea);
            float x1 = SEA_X + width(fmt1(sea), 240, tfBold, -0.025f)
                    + width("°C", 76, tfBold, 0) + 34;
            line.setColor(C_SEA);
            line.setStrokeWidth(5f);
            float x1c = Math.max(x1, 700f);
            canvas.drawLine(x1c, y, TUBE_X, y, line);
            arrowHead(canvas, x1c, y, TUBE_X, y);
        }

        boolean today = isToday();
        Double[] vals = today
                ? new Double[]{data.airMax, data.airNow, data.airMin, data.airFelt}
                : new Double[]{maxOfFocus(), null, minOfFocus(), null};
        int[] cols = today ? airColors() : new int[]{C_MAX, 0, C_MIN, 0};
        int[] order = rowOrder();
        int n = today ? 4 : 2;
        for (int s = 0; s < n; s++) {
            int i = today ? order[s] : (s == 0 ? 0 : 2);
            int slot = today ? s : (s == 0 ? 0 : 3);
            if (vals[i] == null) continue;
            float y = yOf(vals[i]);
            float y1 = ROW_TOP + ROW_H * slot + ROW_H / 2f;
            // 最高/最低 收在管心（色带横向中心），弧线最后一小段沿色带边缘水平进入
            float x2 = (i == 0 || i == 2) ? TUBE_X + TUBE_W / 2f : TUBE_X + TUBE_W;
            line.setColor(cols[i]);
            line.setStrokeWidth(4f);
            if (i == 0 || i == 2) {
                leaderCurve(canvas, LIST_X - 26, y1, x2, y, i == 0 ? -1f : 1f);
            } else {
                canvas.drawLine(LIST_X - 26, y1, x2, y, line);
            }
            if (today && (i == 1 || i == 3)) arrowHead(canvas, LIST_X - 26, y1, x2, y);   // 当前 / 体感
        }
    }

    /**
     * 最高/最低的引线：起止点和直连时完全一样（文字左侧 → 区间横向中心），
     * 中间从色带外侧绕进来，末端竖直落下，与区间的水平边界成 90°，全程不穿色带。
     */
    private void leaderCurve(Canvas canvas, float x0, float y0, float x1, float y1, float side) {
        float dx = x0 - x1;
        path.reset();
        path.moveTo(x0, y0);
        path.cubicTo(x0 - dx * 0.50f, y0, x1, y1 + side * 46f, x1, y1);
        canvas.drawPath(path, line);
    }

    /** 鱼钩形倒钩：从箭尖贴杆向后，末端收成窄口，两条对称，不填充。 */
    private void arrowHead(Canvas canvas, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1f) return;
        float ux = dx / len, uy = dy / len;   // 指向箭尖
        float bx = -ux, by = -uy;             // 沿杆往回
        float nx = -uy, ny = ux;              // 法线
        for (int side = -1; side <= 1; side += 2) {
            float sw = side;
            path.reset();
            path.moveTo(x2, y2);
            path.cubicTo(
                    x2 + bx * 20f + nx * sw * 2f, y2 + by * 20f + ny * sw * 2f,
                    x2 + bx * 42f + nx * sw * 4f, y2 + by * 42f + ny * sw * 4f,
                    x2 + bx * 54f + nx * sw * 9f, y2 + by * 54f + ny * sw * 9f);
            canvas.drawPath(path, line);
        }
    }

    private void drawSea(Canvas canvas) {
        Double v = seaOfFocus();
        // 整块纵向居中，不再跟着水位线上上下下（每天布局都稳定）
        float cy = SEA_BLOCK_CY - 12f;

        float lw = text(canvas, "海水温度", SEA_X, cy - 155, 46, tfBold, C_LABEL, 0.26f, Paint.Align.LEFT);
        if (data != null) {           // 今天也带上「· 今天」，和翻看其他日期时一致
            String day = data.dayLabel[focus];
            if (day != null && day.length() > 0) {
                text(canvas, "· " + day, SEA_X + lw + 10, cy - 155, 38, tfMed, C_MUTED, 0.04f, Paint.Align.LEFT);
            }
        }

        if (v == null) {
            text(canvas, "暂无", SEA_X, cy, 120, tfBold, C_NA, 0, Paint.Align.LEFT);
            return;
        }

        float nw = text(canvas, fmt1(v), SEA_X, cy, 240, tfBold, C_SEA, -0.025f, Paint.Align.LEFT);
        text(canvas, "°C", SEA_X + nw + 14, cy + 22, 76, tfBold, C_UNIT, 0, Paint.Align.LEFT);

        // 结论条：只讲关系，不做判断；看其他天时隐藏
        if (isToday() && data != null && data.airNow != null) {
            double diff = v - data.airNow;
            boolean warmer = diff >= 0;
            String head = warmer ? "比空气暖 " : "比空气冷 ";
            String val = String.format(Locale.US, "%.1f°", Math.abs(diff));
            float hw = width(head, 46, tfBold, 0.01f);
            float vw = width(val, 46, tfBold, 0.01f);
            float bw = 56 + hw + vw;
            float by = cy + 119;
            r.set(SEA_X, by, SEA_X + bw, by + BADGE_H);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x226FD3FF);
            canvas.drawRoundRect(r, 18, 18, p);
            line.setColor(C_BADGE_BD);
            line.setStrokeWidth(3f);
            canvas.drawRoundRect(r, 18, 18, line);
            float ty = by + BADGE_H / 2f - 2;
            text(canvas, head, SEA_X + 28, ty, 46, tfBold, C_BADGE_TX, 0.01f, Paint.Align.LEFT);
            text(canvas, val, SEA_X + 28 + hw, ty, 46, tfBold, C_SEA, 0.01f, Paint.Align.LEFT);
        }
    }

    /** 首页往年中位数两行 + 温度计上的「往年」刻度。 */
    private void drawHomeHistory(Canvas canvas) {
        if (history == null) return;
        int[] md = monthDayOfFocus();
        History.Day h = history.day(md[0], md[1]);
        if (h == null) return;

        float cy = SEA_BLOCK_CY - 12f;
        float y1 = isToday() ? cy + 245f : cy + 166f;
        float y2 = y1 + 52f;
        float x = SEA_X + 6f;

        float w = text(canvas, "往年同期", x, y1, 40, tfMed, C_DIM, 0.02f, Paint.Align.LEFT);
        float xv = x + w + 14f;
        float wv = text(canvas, fmt1(h.median) + "°", xv, y1, 46, tfBold, C_PLACE, 0, Paint.Align.LEFT);
        float wy = text(canvas, h.years + "个年份", xv + wv + 12f, y1, 28, tfReg, C_HINT, 0, Paint.Align.LEFT);
        drawHistoryTick(canvas, h.median, xv + wv + 12f + wy + 14f, y1);

        Double v = seaOfFocus();
        if (v == null) return;
        double diff = v - h.median;
        if (Math.abs(diff) < 0.2) {
            text(canvas, "和往年差不多", x, y2, 42, tfBold, C_PLACE, 0.01f, Paint.Align.LEFT);
        } else {
            String head = diff > 0 ? "比往年暖 " : "比往年冷 ";
            int color = diff > 0 ? C_WARM : C_COLD;
            float hw = text(canvas, head, x, y2, 42, tfBold, color, 0.01f, Paint.Align.LEFT);
            text(canvas, fmt1(Math.abs(diff)) + "°", x + hw, y2, 46, tfBold, color, 0, Paint.Align.LEFT);
        }
    }

    /** 从「……个年份」末尾斜拉到温度计上的历史中位数，末端同款鱼钩箭头。 */
    private void drawHistoryTick(Canvas canvas, double median, float startX, float startY) {
        float y = yOf(median);
        line.setColor(C_PLACE);
        line.setStrokeWidth(5f);
        canvas.drawLine(startX, startY, TUBE_X, y, line);
        arrowHead(canvas, startX, startY, TUBE_X, y);
    }

    private void drawAirList(Canvas canvas) {
        boolean today = isToday();
        String title = "今日气温";
        if (!today && data != null) {
            String date = data.dayDate[focus] != null ? data.dayDate[focus] : data.dayLabel[focus];
            if (date != null && date.length() > 0) title = date + " 气温";
        }
        text(canvas, title, LIST_X, TITLE_CY, 44, tfMed, C_LABEL, 0.09f, Paint.Align.LEFT);

        String[] keys = {"最高", "当前", "最低", "体感"};
        Double[] vals = data == null ? new Double[4]
                : (today ? new Double[]{data.airMax, data.airNow, data.airMin, data.airFelt}
                         : new Double[]{maxOfFocus(), null, minOfFocus(), null});
        int[] cols = today ? airColors() : new int[]{C_MAX, 0, C_MIN, 0};
        int[] order = rowOrder();
        int n = today ? 4 : 2;

        for (int s = 0; s < n; s++) {
            int i = today ? order[s] : (s == 0 ? 0 : 2);
            int slot = today ? s : (s == 0 ? 0 : 3);
            float cy = ROW_TOP + ROW_H * slot + ROW_H / 2f;
            text(canvas, keys[i], LIST_X, cy, 40, tfReg, C_DIM, 0, Paint.Align.LEFT);
            if (vals[i] == null) {
                text(canvas, "暂无", LIST_X + LABEL_W, cy, 56, tfMed, C_NA, 0, Paint.Align.LEFT);
            } else {
                float vw = text(canvas, deg(vals[i]), LIST_X + LABEL_W, cy, 68, tfBold, cols[i], 0, Paint.Align.LEFT);
                if (i == 3 && data != null && data.windText.length() > 0) {
                    text(canvas, data.windText, LIST_X + LABEL_W + vw + 18, cy + 4, 38, tfReg, C_DIM, 0, Paint.Align.LEFT);
                }
            }
        }
    }

    /** 右栏空白处：阴历、节气、数九、三伏，全部跟着焦点日期走。 */
    private void drawSeasonInfo(Canvas canvas) {
        if (solarTerm == null) return;
        int[] fd = focusDate();
        SolarTerm.Info info = solarTerm.forDate(fd[0], fd[1], fd[2]);
        if (info == null || info.term == null) return;

        float right = 1848f;

        // 阴历 · 冬月初三
        String lunar = Lunar.of(fd[0], fd[1], fd[2]);
        if (lunar != null) {
            float labelW = width("阴历", 26, tfMed, 0.04f);
            float sepW = width(" · ", 26, tfReg, 0);
            float dateW = width(lunar, 34, tfBold, 0.02f);
            float x = right - labelW - sepW - dateW;
            text(canvas, "阴历", x, 560, 26, tfMed, C_HINT, 0.04f, Paint.Align.LEFT);
            x += labelW;
            text(canvas, " · ", x, 560, 26, tfReg, C_HINT, 0, Paint.Align.LEFT);
            x += sepW;
            text(canvas, lunar, x, 560, 34, tfBold, C_PLACE, 0.02f, Paint.Align.LEFT);
        }

        // 节气 · 小雪
        float labelW = width("节气", 28, tfMed, 0.04f);
        float sepW = width(" · ", 28, tfReg, 0);
        float nameW = width(info.term.name, 42, tfBold, 0.02f);
        float x = right - labelW - sepW - nameW;
        text(canvas, "节气", x, 604, 28, tfMed, C_HINT, 0.04f, Paint.Align.LEFT);
        x += labelW;
        text(canvas, " · ", x, 604, 28, tfReg, C_HINT, 0, Paint.Align.LEFT);
        x += sepW;
        text(canvas, info.term.name, x, 604, 42, tfBold, C_PLACE, 0.02f, Paint.Align.LEFT);

        // 第12天 / 共15天
        drawRightText(canvas, "第" + info.term.day + "天 / 共" + info.term.total + "天",
                right, 644, 30, tfMed, C_DIM);

        if (info.period != null) {
            int color = info.period.name.contains("伏") ? C_WARM : C_COLD;
            drawPeriodLine(canvas, info.period, 680, color);
        }
    }

    private void drawPeriodLine(Canvas canvas, SolarTerm.Period p, float cy, int color) {
        boolean active = p.day > 0;
        float labelW = width(p.name, 30, tfBold, 0.02f);
        String detail = active ? " 第" + p.day + "天 / 共" + p.total + "天" : " 未到";
        float detailW = width(detail, 26, tfMed, 0);
        float x = 1848f - labelW - detailW;
        text(canvas, p.name, x, cy, 30, tfBold, active ? color : C_HINT,
                0.02f, Paint.Align.LEFT);
        text(canvas, detail, x + labelW, cy, 26, tfMed,
                active ? C_DIM : C_HINT, 0, Paint.Align.LEFT);
    }

    private void drawRightText(Canvas canvas, String s, float right, float cy,
                               float size, Typeface tf, int color) {
        float w = width(s, size, tf, 0);
        text(canvas, s, right - w, cy, size, tf, color, 0, Paint.Align.LEFT);
    }

    /** 居中对齐，但左右不超出页面安全边距。 */
    private void drawClampedLabel(Canvas canvas, String s, float centerX, float cy,
                                  float size, int color) {
        float w = width(s, size, tfMed, 0);
        float x = centerX - w / 2f;
        if (x < 72f) x = 72f;
        if (x + w > 1848f) x = 1848f - w;
        text(canvas, s, x, cy, size, tfMed, color, 0, Paint.Align.LEFT);
    }

    /** 四行颜色：最高=最热色、最低=最冷色，当前/体感按其在今日区间里的位置插值。 */
    private int[] airColors() {
        Double max = data == null ? null : data.airMax;
        Double min = data == null ? null : data.airMin;
        int cNow, cFelt;
        if (max != null && min != null && max > min) {
            cNow  = data.airNow  == null ? C_AIR  : ramp((data.airNow  - min) / (max - min));
            // 体感是换算值：同一色相但降饱和，视觉上更"虚"一档
            cFelt = data.airFelt == null ? C_FELT : ramp((data.airFelt - min) / (max - min), 0.42f);
        } else {
            cNow = C_AIR; cFelt = C_FELT;
        }
        return new int[]{C_MAX, cNow, C_MIN, cFelt};
    }

    /** 显示顺序：最高永远第一、最低永远最后，中间两个按温度从高到低。 */
    private int[] rowOrder() {
        Double now = data == null ? null : data.airNow;
        Double felt = data == null ? null : data.airFelt;
        boolean nowFirst;
        if (now == null) nowFirst = false;
        else if (felt == null) nowFirst = true;
        else nowFirst = now >= felt;
        return nowFirst ? new int[]{0, 1, 3, 2} : new int[]{0, 3, 1, 2};
    }

    private void drawDays(Canvas canvas) {
        line.setColor(C_RULE);
        line.setStrokeWidth(2f);
        canvas.drawLine(72, RULE_Y, 1848, RULE_Y, line);

        text(canvas, "最近 8 天 海水温度", 72, DAY_TITLE_CY, 38, tfBold, C_LABEL, 0.06f, Paint.Align.LEFT);
        float tw = width("最近 8 天 海水温度", 38, tfBold, 0.06f);
        if (data != null && data.trendText.length() > 0) {
            text(canvas, data.trendText, 72 + tw + 18, DAY_TITLE_CY + 2, 34, tfMed,
                    C_MUTED, 0, Paint.Align.LEFT);
        }
        text(canvas, "左右键 选日期 · 上下键 历史 · 确认键 刷新 · 返回 退出",
                1848, DAY_TITLE_CY, 28, tfReg, C_HINT, 0, Paint.Align.RIGHT);

        for (int i = 0; i < 8; i++) {
            float x = 72 + i * (CELL_W + CELL_GAP);
            boolean today = i == 2;
            r.set(x, CELL_TOP, x + CELL_W, CELL_TOP + CELL_H);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(today ? C_CARD_TODAY : C_CARD);
            canvas.drawRoundRect(r, 18, 18, p);
            if (i == focus) {          // 焦点框：今天也靠这个框，避免两个高亮
                line.setColor(0xFFD3E8FB);
                line.setStrokeWidth(4f);
                canvas.drawRoundRect(r, 18, 18, line);
            }

            float cx = x + CELL_W / 2f;
            String name = data == null ? "" : data.dayLabel[i];
            text(canvas, name == null ? "" : name, cx, CELL_TOP + 30, 36, tfBold, 0xFF9FC0DA, 0, Paint.Align.CENTER);

            Double v = data == null ? null : data.dayValue[i];
            if (v == null) {
                text(canvas, "暂无", cx, CELL_TOP + 95, 40, tfMed, C_NA, 0, Paint.Align.CENTER);
            } else {
                text(canvas, fmt1(v), cx, CELL_TOP + 95, 72, tfBold, C_SEA, 0, Paint.Align.CENTER);
            }

            if (i > 0 && data != null && data.dayValue[i] != null && data.dayValue[i - 1] != null) {
                double d = v - data.dayValue[i - 1];
                String t = Math.abs(d) < 0.05 ? "持平" : String.format(Locale.US, "%s%.1f",
                        d < 0 ? "−" : "+", Math.abs(d));
                text(canvas, t, cx, CELL_TOP + 152, 30, tfMed, today ? 0xFFD3E8FB : C_DELTA, 0, Paint.Align.CENTER);
            }
        }
    }

    // ================= 二级页 =================

    /** 下键：聚焦日的单日历史详情。 */
    private void drawDownPage(Canvas canvas) {
        drawTopBar(canvas, false);

        String date = (data != null && data.dayDate[focus] != null
                && data.dayDate[focus].length() > 0) ? data.dayDate[focus] : "今天";
        text(canvas, date + " · 往年海水温度", 72, 170, 46, tfBold, C_PLACE, 0.04f, Paint.Align.LEFT);
        text(canvas, "按上键回首页 · 左右键换天", 1848, 170, 28, tfReg, C_HINT, 0, Paint.Align.RIGHT);

        int[] md = monthDayOfFocus();
        History.Day h = history == null ? null : history.day(md[0], md[1]);
        Double v = seaOfFocus();

        drawDownLeft(canvas, h, v, md);
        drawDownChart(canvas, h, v, md);
    }

    private void drawDownLeft(Canvas canvas, History.Day h, Double v, int[] md) {
        String label;
        if (focus == 2) {
            label = "现在海水 · 今天";
        } else if (focus > 2) {
            label = "预报海水 · " + (data != null ? data.dayLabel[focus] : "");
        } else {
            label = (data != null ? data.dayLabel[focus] : "") + "海水";
        }
        float lw = text(canvas, label, 72, 300, 40, tfMed, C_LABEL, 0.04f, Paint.Align.LEFT);
        if (data != null) {
            String t = "海水 " + fetchTime(data.seaFetchedAtMs)
                    + (data.seaFromCache ? " · 缓存" : "");
            text(canvas, t, 72 + lw + 14, 300, 24, tfReg, C_HINT, 0, Paint.Align.LEFT);
        }

        if (v == null) {
            text(canvas, "暂无", 72, 420, 120, tfBold, C_NA, 0, Paint.Align.LEFT);
            return;
        }
        float nw = text(canvas, fmt1(v), 72, 420, 178, tfBold, C_SEA, -0.02f, Paint.Align.LEFT);
        text(canvas, "°C", 72 + nw + 12, 434, 64, tfBold, C_UNIT, 0, Paint.Align.LEFT);

        if (h == null) {
            text(canvas, "暂无往年记录", 72, 560, 40, tfMed, C_NA, 0, Paint.Align.LEFT);
            return;
        }

        double diff = v - h.median;
        String head, sub, val = null;
        int color;
        if (v > h.max) {
            head = "比往年都暖";
            sub = "高出往年最高 " + fmt1(v - h.max) + "°";
            color = C_WARM;
        } else if (v < h.min) {
            head = "比往年都冷";
            sub = "低于往年最低 " + fmt1(h.min - v) + "°";
            color = C_COLD;
        } else if (Math.abs(diff) < 0.2) {
            head = "和往年差不多";
            sub = "往年一般 " + fmt1(h.median) + "°";
            color = C_PLACE;
        } else if (diff > 0) {
            head = "比往年暖 ";
            val = fmt1(diff) + "°";
            sub = (v > h.q3 ? "在往年里算偏暖，往年一般 " : "往年一般 ") + fmt1(h.median) + "°";
            color = C_WARM;
        } else {
            head = "比往年冷 ";
            val = fmt1(-diff) + "°";
            sub = (v < h.q1 ? "在往年里算偏冷，往年一般 " : "往年一般 ") + fmt1(h.median) + "°";
            color = C_COLD;
        }

        float y = 560;
        if (val == null) {
            text(canvas, head, 72, y, 52, tfBold, color, 0.01f, Paint.Align.LEFT);
        } else {
            float hw = text(canvas, head, 72, y, 52, tfBold, color, 0.01f, Paint.Align.LEFT);
            text(canvas, val, 72 + hw, y, 58, tfBold, color, 0, Paint.Align.LEFT);
        }
        text(canvas, sub, 72, 612, 34, tfMed, C_SUB, 0.01f, Paint.Align.LEFT);

        History.Closest near = history.closest(md[0], md[1], v);
        if (near != null) {
            float x = 72;
            float w = text(canvas, "最接近 ", x, 660, 30, tfReg, C_DIM, 0, Paint.Align.LEFT);
            x += w;
            w = text(canvas, near.year + " 年", x, 660, 30, tfMed, C_NEAR, 0, Paint.Align.LEFT);
            x += w;
            w = text(canvas, "同一天 ", x, 660, 30, tfReg, C_DIM, 0, Paint.Align.LEFT);
            x += w;
            text(canvas, fmt1(near.value) + "°", x, 660, 30, tfMed, C_NEAR, 0, Paint.Align.LEFT);
        }
    }

    /** 当日历史：细线=最低~最高，粗条=Q1~Q3，白线=中位数，虚线=现在/预报。 */
    private void drawDownChart(Canvas canvas, History.Day h, Double v, int[] md) {
        if (h == null) return;

        final float DX = 630f, DY = 250f;
        final float left = DX + 78f, right = DX + 1218f - 96f;
        final float barY = DY + 336f, barH = 64f;

        double lo = Math.floor(Math.min(h.min, v == null ? h.min : v) * 2) / 2.0;
        double hi = Math.ceil(Math.max(h.max, v == null ? h.max : v) * 2) / 2.0;
        if (hi - lo < 0.5) hi = lo + 0.5;

        float xMin = xAt(h.min, lo, hi, left, right);
        float xMax = xAt(h.max, lo, hi, left, right);
        float xQ1 = xAt(h.q1, lo, hi, left, right);
        float xQ3 = xAt(h.q3, lo, hi, left, right);
        float xMed = xAt(h.median, lo, hi, left, right);

        text(canvas, "往年这一天 · 共" + h.years + "年记录", left, DY + 34f,
                28, tfReg, C_HINT, 0, Paint.Align.LEFT);

        if (v != null) {
            float xSea = xAt(v, lo, hi, left, right);
            dash.setColor(C_SEA);
            dash.setStrokeWidth(4f);
            dash.setStyle(Paint.Style.STROKE);
            dash.setStrokeCap(Paint.Cap.ROUND);
            dash.setPathEffect(new DashPathEffect(new float[]{10f, 8f}, 0f));
            canvas.drawLine(xSea, DY + 112f, xSea, barY - 4f, dash);

            path.reset();
            path.moveTo(xSea - 15f, barY - 26f);
            path.lineTo(xSea + 15f, barY - 26f);
            path.lineTo(xSea, barY - 2f);
            path.close();
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(C_SEA);
            canvas.drawPath(path, p);

            String label = (focus == 2 ? "现在 " : focus > 2 ? "预报 "
                    : (data != null ? data.dayLabel[focus] + " " : "")) + fmt1(v) + "°";
            float tw = width(label, 46, tfBold, 0);
            float tx = Math.max(left + tw / 2f, Math.min(xSea, 1848f - tw / 2f));
            text(canvas, label, tx, DY + 88f, 46, tfBold, C_SEA, 0, Paint.Align.CENTER);
        }

        line.setColor(0xFF3F6F8E);
        line.setStrokeWidth(7f);
        line.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(xMin, barY, xMax, barY, line);
        canvas.drawLine(xMin, barY - 22f, xMin, barY + 22f, line);
        canvas.drawLine(xMax, barY - 22f, xMax, barY + 22f, line);

        r.set(xQ1, barY - barH / 2f, Math.max(xQ1 + 2f, xQ3), barY + barH / 2f);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x576FD3FF);
        canvas.drawRoundRect(r, 16f, 16f, p);
        line.setColor(0xFF4F9CC4);
        line.setStrokeWidth(3f);
        canvas.drawRoundRect(r, 16f, 16f, line);

        line.setColor(C_PLACE);
        line.setStrokeWidth(6f);
        canvas.drawLine(xMed, barY - 48f, xMed, barY + 68f, line);
        text(canvas, "往年一般 " + fmt1(h.median) + "°", xMed, DY + 456f,
                36, tfBold, C_PLACE, 0, Paint.Align.CENTER);

        History.YearValue minYear = history == null ? null : history.minYear(md[0], md[1]);
        History.YearValue maxYear = history == null ? null : history.maxYear(md[0], md[1]);
        drawClampedLabel(canvas, "最低" + fmt1(h.min) + "°", xMin, DY + 514f, 30, C_DIM);
        if (minYear != null) {
            drawClampedLabel(canvas, "↑" + minYear.year + "年", xMin, DY + 546f, 26, C_HINT);
        }
        drawClampedLabel(canvas, "最高" + fmt1(h.max) + "°", xMax, DY + 514f, 30, C_DIM);
        if (maxYear != null) {
            drawClampedLabel(canvas, "↑" + maxYear.year + "年", xMax, DY + 546f, 26, C_HINT);
        }

        text(canvas, "粗条是一半日子的范围 · 细线是往年最低到最高 · 白线是往年一般",
                left, DY + 596f, 28, tfReg, C_HINT, 0, Paint.Align.LEFT);
    }

    /** 上键：全年月度中位数 + 现在的位置。 */
    private void drawUpPage(Canvas canvas) {
        drawTopBar(canvas, false);

        String date = (data != null && data.dayDate[focus] != null
                && data.dayDate[focus].length() > 0) ? data.dayDate[focus] : "今天";
        float tw = text(canvas, date + " · 全年海水温度", 72, 170, 46, tfBold, C_PLACE, 0.04f, Paint.Align.LEFT);
        text(canvas, "往年每月 · 现在的位置", 72 + tw + 18f, 172, 36, tfMed, C_DIM, 0, Paint.Align.LEFT);
        text(canvas, "按下键回首页 · 左右键换天", 1848, 170, 28, tfReg, C_HINT, 0, Paint.Align.RIGHT);

        int[] fmd = monthDayOfFocus();
        int curMonth = fmd[0];
        History.Month hm = history == null ? null : history.month(curMonth);
        Double now = seaOfFocus();

        String seaLabel;
        if (focus == 2) {
            seaLabel = "现在海水 · 今天";
        } else if (focus > 2) {
            seaLabel = "预报海水 · " + (data != null ? data.dayLabel[focus] : "");
        } else {
            seaLabel = (data != null ? data.dayLabel[focus] : "") + "海水";
        }
        float lw = text(canvas, seaLabel, 72, 280, 38, tfMed, C_LABEL, 0.06f, Paint.Align.LEFT);
        if (data != null) {
            String t = "海水 " + fetchTime(data.seaFetchedAtMs)
                    + (data.seaFromCache ? " · 缓存" : "");
            text(canvas, t, 72 + lw + 14f, 280, 24, tfReg, C_HINT, 0, Paint.Align.LEFT);
        }

        if (now == null) {
            text(canvas, "暂无", 72, 365, 120, tfBold, C_NA, 0, Paint.Align.LEFT);
        } else {
            float nw = text(canvas, fmt1(now), 72, 365, 150, tfBold, C_SEA, -0.02f, Paint.Align.LEFT);
            text(canvas, "°C", 72 + nw + 10f, 378, 56, tfBold, C_UNIT, 0, Paint.Align.LEFT);
        }

        if (hm != null && now != null) {
            double diff = now - hm.median;
            String badge;
            int color, bg, border;
            if (Math.abs(diff) < 0.2) {
                badge = "和往年 " + curMonth + " 月差不多";
                color = C_PLACE; bg = 0x1FD3E8FB; border = 0x66D3E8FB;
            } else if (diff > 0) {
                badge = "比往年 " + curMonth + " 月暖 " + fmt1(diff) + "°";
                color = C_WARM; bg = 0x1AFFB648; border = 0x8CFFB648;
            } else {
                badge = "比往年 " + curMonth + " 月冷 " + fmt1(-diff) + "°";
                color = C_COLD; bg = 0x1A8FC7FF; border = 0x8C8FC7FF;
            }
            drawPill(canvas, 72, 458, badge, 36, color, bg, border);
        }

        line.setColor(C_RULE);
        line.setStrokeWidth(2f);
        canvas.drawLine(72, 550, 492, 550, line);

        if (hm != null) {
            text(canvas, "往年 " + curMonth + " 月一般", 72, 580, 30, tfMed, C_DIM, 0.04f, Paint.Align.LEFT);
            text(canvas, fmt1(hm.median) + "°", 72, 625, 48, tfBold, C_SEA, 0, Paint.Align.LEFT);
            text(canvas, "八成年份在 " + fmt1(hm.p10) + "–" + fmt1(hm.p90) + "°",
                    72, 670, 28, tfReg, C_DIM, 0, Paint.Align.LEFT);
            if (now != null) {
                String range = now > hm.p90 ? "高于这个范围"
                        : now < hm.p10 ? "低于这个范围" : "就在这个范围里";
                text(canvas, range, 72, 706, 28, tfReg, C_DIM, 0, Paint.Align.LEFT);
            }
        }

        drawUpChart(canvas, curMonth, now);
    }

    private void drawUpChart(Canvas canvas, int curMonth, Double now) {
        final float L = 664f, R = 1650f, T = 302f, B = 772f;

        for (int v = 0; v <= 30; v += 10) {
            float y = yUp(v, T, B);
            line.setColor(C_RULE);
            line.setStrokeWidth(2f);
            canvas.drawLine(L, y, R, y, line);
            text(canvas, v + "°", L - 22f, y, 28, tfMed, C_END, 0, Paint.Align.RIGHT);
        }

        float slot = (R - L) / 12f;
        float bw = 62f;
        for (int i = 1; i <= 12; i++) {
            History.Month hm = history == null ? null : history.month(i);
            if (hm == null) continue;
            float cx = L + slot * (i - 1) + slot / 2f;
            float top = yUp(hm.median, T, B);
            if (top < T) top = T;
            if (top > B) top = B;
            boolean cur = i == curMonth;

            r.set(cx - bw / 2f, top, cx + bw / 2f, B);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(cur ? 0x806FD3FF : 0x2E6FD3FF);
            canvas.drawRoundRect(r, 12f, 12f, p);
            line.setColor(cur ? 0xFF9FDEFD : 0x4D6FD3FF);
            line.setStrokeWidth(cur ? 3f : 2f);
            canvas.drawRoundRect(r, 12f, 12f, line);

            text(canvas, fmt1(hm.median) + "°", cx, top - 24f, cur ? 30 : 25,
                    cur ? tfBold : tfMed, cur ? 0xFFE8F7FF : C_DIM, 0, Paint.Align.CENTER);
            text(canvas, i + "月", cx, B + 40f, cur ? 32 : 29,
                    cur ? tfBold : tfMed, cur ? C_PLACE : C_DIM, 0, Paint.Align.CENTER);
        }

        if (now != null) {
            float yNow = yUp(now, T, B);
            if (yNow < T) yNow = T;
            if (yNow > B) yNow = B;

            dash.setColor(0xFFBDEAFF);
            dash.setStrokeWidth(4f);
            dash.setStyle(Paint.Style.STROKE);
            dash.setStrokeCap(Paint.Cap.ROUND);
            dash.setPathEffect(new DashPathEffect(new float[]{14f, 10f}, 0f));
            canvas.drawLine(L, yNow, R, yNow, dash);

            float cx = L + slot * (curMonth - 1) + slot / 2f;
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFD6F4FF);
            canvas.drawCircle(cx, yNow, 9f, p);
            line.setColor(0xFF2F7FB8);
            line.setStrokeWidth(4f);
            canvas.drawCircle(cx, yNow, 9f, line);

            float bx = 1668f, bh = 96f;
            float by = yNow - bh / 2f;
            if (by < 60f) by = 60f;
            if (by + bh > 1000f) by = 1000f - bh;
            r.set(bx, by, bx + 168f, by + bh);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x1F6FD3FF);
            canvas.drawRoundRect(r, 18f, 18f, p);
            line.setColor(0xFF2F7FB8);
            line.setStrokeWidth(3f);
            canvas.drawRoundRect(r, 18f, 18f, line);
            text(canvas, "现在", bx + 84f, by + 30f, 26, tfMed, C_DIM, 0, Paint.Align.CENTER);
            text(canvas, fmt1(now) + "°", bx + 84f, by + 66f, 42, tfBold, C_SEA, 0, Paint.Align.CENTER);
        }

        text(canvas, "柱子是往年每月的中间温度；虚线是现在海水温度的位置。",
                L, 864f, 25, tfReg, C_END, 0, Paint.Align.LEFT);
    }

    private void drawPill(Canvas canvas, float x, float top, String s, float size,
                          int color, int bg, int border) {
        float w = width(s, size, tfBold, 0) + 52f;
        float h = 64f;
        r.set(x, top, x + w, top + h);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        canvas.drawRoundRect(r, 18f, 18f, p);
        line.setColor(border);
        line.setStrokeWidth(3f);
        canvas.drawRoundRect(r, 18f, 18f, line);
        text(canvas, s, x + 26f, top + h / 2f - 1f, size, tfBold, color, 0, Paint.Align.LEFT);
    }

    private float xAt(double value, double lo, double hi, float left, float right) {
        return (float) (left + (value - lo) / (hi - lo) * (right - left));
    }

    private float yUp(double value, float top, float bottom) {
        return (float) (bottom - value / 30.0 * (bottom - top));
    }

    private void drawError(Canvas canvas) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xEE04121C);
        canvas.drawRect(0, 0, W, H, p);

        text(canvas, "没连上网", W / 2f, 470, 96, tfBold, 0xFFD3E8FB, 0.04f, Paint.Align.CENTER);
        text(canvas, refreshing ? "正在重试…" : "按任意键重试", W / 2f, 570, 48, tfMed, C_MUTED, 0, Paint.Align.CENTER);

        if (refreshing) drawSpinner(canvas, W / 2f, 660, 34);
    }

    private void drawSpinner(Canvas canvas, float cx, float cy, float radius) {
        float base = (System.currentTimeMillis() % 1200) / 1200f * 360f;
        line.setColor(0x336FD3FF);
        line.setStrokeWidth(radius * 0.28f);
        canvas.drawCircle(cx, cy, radius, line);
        line.setColor(C_SEA);
        r.set(cx - radius, cy - radius, cx + radius, cy + radius);
        canvas.drawArc(r, base, 110, false, line);
    }

    // ---------------- 文字工具 ----------------

    private void setup(Paint paint, float size, Typeface tf, int color, float spacing, Paint.Align align) {
        paint.setTextSize(size);
        paint.setTypeface(tf);
        paint.setColor(color);
        paint.setLetterSpacing(spacing);
        paint.setTextAlign(align);
    }

    /** 以视觉中线对齐绘制，返回文本宽度。 */
    private float text(Canvas c, String s, float x, float cy, float size, Typeface tf,
                       int color, float spacing, Paint.Align align) {
        setup(p, size, tf, color, spacing, align);
        p.setStyle(Paint.Style.FILL);
        Paint.FontMetrics fm = p.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) / 2f;
        c.drawText(s, x, baseline, p);
        return p.measureText(s);
    }

    private float width(String s, float size, Typeface tf, float spacing) {
        setup(p, size, tf, Color.WHITE, spacing, Paint.Align.LEFT);
        return p.measureText(s);
    }

    private String fmt1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private String deg(double v) {
        if (v < 0) return String.format(Locale.US, "−%.1f°", -v);
        return String.format(Locale.US, "%.1f°", v);
    }
}
