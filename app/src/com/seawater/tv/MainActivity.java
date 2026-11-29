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
        board = new BoardView(this);
        setContentView(board);
        hideSystemUi();
    }

    @Override
    protected void onStart() {
        super.onStart();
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
        if (!cache.hasUsable()) return null;
        return Api.build(cache.marine(), cache.air(), cache.ts(), true);
    }

    private void refresh() {
        if (loading) return;
        loading = true;
        board.setRefreshing(true);
        new Thread(new Runnable() {
            @Override public void run() {
                String marine = null, air = null;
                try { marine = Api.fetchMarine(); } catch (Exception ignored) { }
                try { air = Api.fetchAir(); } catch (Exception ignored) { }
                final String fm = marine, fa = air;
                runOnUiThread(new Runnable() {
                    @Override public void run() { apply(fm, fa); }
                });
            }
        }, "fetch").start();
    }

    private void apply(String marine, String air) {
        loading = false;
        board.setRefreshing(false);

        boolean noNetwork = marine == null && air == null;
        if (noNetwork) {
            if (cache.hasUsable()) board.setData(loadCache());   // 有缓存就继续显示
            else board.setError();
            return;
        }

        long now = System.currentTimeMillis();
        String useMarine = marine != null ? marine : cache.marine();
        String useAir = air != null ? air : cache.air();
        if (marine != null) cache.save(marine, air != null ? air : cache.air(), now);

        boolean stale = marine == null || air == null;
        board.setData(Api.build(useMarine, useAir, now, stale));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_BACK) { finish(); return true; }

        if (board.isError()) {          // 出错状态：按任意键重试
            refresh();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            board.moveFocus(-1);        // 左右键翻看 8 天，循环
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            board.moveFocus(1);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            refresh();                  // 正常状态：OK 手动刷新
        }
        return true;                    // 其余按键一律吞掉，老人乱按不会退出
    }
}
