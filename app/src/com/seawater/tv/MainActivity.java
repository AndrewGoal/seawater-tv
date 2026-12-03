package com.seawater.tv;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;

/** 只有一个屏，一个 View。打开即取数，按任意键在失败时重试。 */
public class MainActivity extends Activity {

    private BoardView board;
    private Cache cache;
    private History history;
    private SolarTerm solarTerm;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean loading;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (board != null) board.invalidate();   // 让时钟走到分钟
            h.postDelayed(this, 20000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cache = new Cache(this);
        history = new History(this);
        solarTerm = new SolarTerm(this);
        board = new BoardView(this);
        board.setHistory(history);
        board.setSolarTerm(solarTerm);
        setContentView(board);
        hideSystemUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
        board.showHome();
        board.resetFocus();                          // 每次打开都从今天开始
        Snapshot cached = loadCache();
        if (cached != null) board.setData(cached);   // 先给缓存，绝不白屏
        refresh();
    }

    @Override protected void onResume() { super.onResume(); hideSystemUi(); h.postDelayed(ticker, 20000); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(ticker); }

    private void hideSystemUi() {
        board.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
              | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
              | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private Snapshot loadCache() {
        String marine = cache.marine(), air = cache.air();
        if (marine == null) return null;
        return Api.build(marine, air, cache.marineTs(), cache.airTs(),
                true, air != null);
    }

    private void refresh() {
        if (loading) return;
        loading = true;
        board.setRefreshing(true);
        new Thread(new Runnable() {
            @Override public void run() {
                String marine = null, air = null;
                long marineAt = 0, airAt = 0;
                try { marine = Api.fetchMarine(); } catch (Exception ignored) { }
                if (marine != null) marineAt = System.currentTimeMillis();
                try { air = Api.fetchAir(); } catch (Exception ignored) { }
                if (air != null) airAt = System.currentTimeMillis();
                final String fm = marine, fa = air;
                final long fmt = marineAt, fat = airAt;
                runOnUiThread(new Runnable() {
                    @Override public void run() { apply(fm, fa, fmt, fat); }
                });
            }
        }, "fetch").start();
    }

    private void apply(String marine, String air, long marineAt, long airAt) {
        loading = false;
        board.setRefreshing(false);

        boolean noNetwork = marine == null && air == null;
        if (noNetwork) {
            if (cache.hasUsable()) board.setData(loadCache());   // 有缓存就继续显示
            else board.setError();
            return;
        }

        String useMarine = marine != null ? marine : cache.marine();
        String useAir = air != null ? air : cache.air();
        long useMarineAt = marine != null ? marineAt : cache.marineTs();
        long useAirAt = air != null ? airAt : cache.airTs();
        if (marine != null) cache.saveMarine(marine, marineAt);
        if (air != null) cache.saveAir(air, airAt);

        board.setData(Api.build(useMarine, useAir, useMarineAt, useAirAt,
                marine == null && useMarine != null,
                air == null && useAir != null));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (!board.isHome()) {      // 二级页先回首页，再按一次才退出
                board.showHome();
            } else {
                finish();
            }
            return true;
        }

        if (board.isError()) {          // 出错状态：按任意键重试
            refresh();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            if (board.isHome()) board.showUp();       // 首页上键：全年月度
            else if (board.isDownPage()) board.showHome();  // 按日页上键：回首页
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (board.isHome()) board.showDown();     // 首页下键：当日历史
            else if (board.isUpPage()) board.showHome();    // 按月页下键：回首页
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (board.isHome()) board.moveFocus(-1);  // 左右键只在首页翻看 8 天
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (board.isHome()) board.moveFocus(1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            refresh();                  // 正常状态：OK 手动刷新
        }
        return true;                    // 其余按键一律吞掉，老人乱按不会退出
    }
}
