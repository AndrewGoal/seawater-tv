package com.seawater.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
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
    static final float SEA_BLOCK_CY = 406f;   // 左侧整块（标签+数字+结论条）的垂直中心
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

    static final int STATE_READY = 0, STATE_ERROR = 1;

    private Snapshot data;
    private int state = STATE_READY;
    private boolean refreshing = false;
    private int focus = 2;        // 0..7，2 = 今天

    public void moveFocus(int delta) {
        focus = (focus + delta + 8) % 8;
        invalidate();
    }

    public void resetFocus() {
        if (focus != 2) { focus = 2; invalidate(); }
    }

    private boolean isToday() { return focus == 2; }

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

        drawTopBar(canvas);
        drawTube(canvas);
        drawLeaders(canvas);
        drawSea(canvas);
        drawAirList(canvas);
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

    private void drawTopBar(Canvas canvas) {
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
        if (data != null) {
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
        text(canvas, "左右键 前一天/后一天 · 确认键 刷新 · 返回 退出",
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
