package cn.sxkiss.pocketfnos;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 灵动岛式悬浮球：常驻屏幕左侧，可拖动并自动吸附左右边缘。
 * 平时是小圆球，点击展开成胶囊，显示飞牛运行状态；提供「回 APP」与「关闭悬浮球」。
 * 由 FnosService 在前台服务里创建，服务存活即悬浮球存活，形成保活可视化锚点。
 */
public class FloatBall {
    private final Context ctx;
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private final View ball;
    private final View expanded;
    private boolean showingExpanded = false;

    // 拖动判定
    private int downX, downY;
    private int initialX, initialY;
    private boolean moved = false;

    private static final int BALL = 58;      // 小圆球直径 dp
    private static final float EDGE = 8;     // 吸附边距 dp

    FloatBall(Context ctx) {
        this.ctx = ctx;
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        lp = new WindowManager.LayoutParams();
        if (Build.VERSION.SDK_INT >= 26) {
            lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            lp.type = WindowManager.LayoutParams.TYPE_PHONE;
        }
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        lp.format = PixelFormat.TRANSLUCENT;
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.width = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;

        ball = buildBall();
        expanded = buildExpanded();
        // 默认左侧、垂直居中偏上
        lp.x = dp(EDGE);
        lp.y = (screenH() - dp(BALL)) / 3;
    }

    boolean canShow() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx);
    }

    void show() {
        if (!canShow()) { Logger.i("悬浮球：无绘制权限，跳过"); return; }
        try { wm.addView(ball, lp); } catch (Throwable t) { Logger.e("悬浮球添加失败", t); }
    }

    void hide() {
        try { wm.removeView(ball); } catch (Throwable ignored) { }
        try { wm.removeView(expanded); } catch (Throwable ignored) { }
    }

    /** 服务状态更新时刷新胶囊文案 */
    void updateStatus(String text) {
        TextView tv = expanded.findViewWithTag("status");
        if (tv != null) tv.setText(text);
    }

    private View buildBall() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int d = dp(BALL);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#2E7CF6"));
        bg.setStroke(dp(2), Color.parseColor("#8FC0FF"));
        box.setBackground(bg);
        box.setLayoutParams(new LinearLayout.LayoutParams(d, d));

        TextView t = new TextView(ctx);
        t.setText("🐮");
        t.setTextSize(18);
        t.setTextColor(Color.WHITE);
        box.addView(t);

        box.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = (int) e.getRawX(); downY = (int) e.getRawY();
                        initialX = lp.x; initialY = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) e.getRawX() - downX;
                        int dy = (int) e.getRawY() - downY;
                        if (Math.abs(dx) > 6 || Math.abs(dy) > 6) moved = true;
                        lp.x = clampX(initialX + dx);
                        lp.y = clampY(initialY + dy);
                        try { wm.updateViewLayout(ball, lp); } catch (Throwable ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            toggleExpanded();
                        } else {
                            // 松手吸附：靠近左/右边缘
                            snapToEdge();
                        }
                        return true;
                }
                return false;
            }
        });
        return box;
    }

    private View buildExpanded() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int h = dp(52);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(26));
        bg.setColor(Color.parseColor("#121826"));
        bg.setStroke(dp(1), Color.parseColor("#2E7CF6"));
        box.setBackground(bg);
        box.setPadding(dp(14), 0, dp(8), 0);

        TextView dot = new TextView(ctx);
        dot.setText("●");
        dot.setTextSize(12);
        dot.setTextColor(Color.parseColor("#34C77B"));
        box.addView(dot);

        TextView status = new TextView(ctx);
        status.setTag("status");
        status.setText("飞牛运行中");
        status.setTextSize(13);
        status.setTextColor(Color.WHITE);
        status.setPadding(dp(8), 0, dp(10), 0);
        box.addView(status);

        TextView back = new TextView(ctx);
        back.setText("回 APP");
        back.setTextSize(12);
        back.setTextColor(Color.parseColor("#8FC0FF"));
        back.setPadding(dp(10), dp(6), dp(10), dp(6));
        back.setOnClickListener(v -> {
            Intent i = new Intent(ctx, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ctx.startActivity(i);
            collapse();
        });
        box.addView(back);

        TextView close = new TextView(ctx);
        close.setText("✕");
        close.setTextSize(14);
        close.setTextColor(Color.parseColor("#8A93A6"));
        close.setPadding(dp(8), dp(6), dp(8), dp(6));
        close.setOnClickListener(v -> {
            hide();
            android.widget.Toast.makeText(ctx, "悬浮球已关闭，下次启动 APP 会重新出现", android.widget.Toast.LENGTH_SHORT).show();
        });
        box.addView(close);

        box.setLayoutParams(new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, h));
        return box;
    }

    private void toggleExpanded() {
        if (showingExpanded) collapse(); else expand();
    }

    private void expand() {
        if (!canShow()) return;
        // 统一用绝对坐标（gravity=TOP|START），胶囊保持在悬浮球当前一侧
        int half = screenW() / 2;
        lp.x = lp.x < half ? dp(EDGE) : Math.max(dp(EDGE), screenW() - expandedWidth() - dp(EDGE));
        lp.y = clampY(lp.y);
        try {
            wm.removeView(ball);
            wm.addView(expanded, lp);
            showingExpanded = true;
        } catch (Throwable ignored) { }
    }

    private void collapse() {
        // collapse 回到当前视图所在一侧
        int half = screenW() / 2;
        View cur = showingExpanded ? expanded : ball;
        int cx = lp.x;
        lp.x = cx < half ? dp(EDGE) : Math.max(dp(EDGE), screenW() - dp(BALL) - dp(EDGE));
        try {
            wm.removeView(cur);
            wm.addView(ball, lp);
            showingExpanded = false;
        } catch (Throwable ignored) { }
    }

    private void snapToEdge() {
        // 拉近哪边就吸附哪边，用绝对坐标
        boolean left = lp.x < screenW() / 2;
        lp.x = left ? dp(EDGE) : Math.max(dp(EDGE), screenW() - dp(BALL) - dp(EDGE));
        try { wm.updateViewLayout(ball, lp); } catch (Throwable ignored) { }
    }

    private int expandedWidth() { return dp(230); }

    private int clampX(int x) { return Math.max(dp(EDGE), Math.min(x, screenW() - dp(BALL) - dp(EDGE))); }
    private int clampY(int y) { return Math.max(dp(40), Math.min(y, screenH() - dp(BALL) - dp(40))); }
    private int screenW() { return ctx.getResources().getDisplayMetrics().widthPixels; }
    private int screenH() { return ctx.getResources().getDisplayMetrics().heightPixels; }
    private int dp(float v) { return (int) (v * ctx.getResources().getDisplayMetrics().density); }
}
