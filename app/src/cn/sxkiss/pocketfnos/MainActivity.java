package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * 口袋飞牛主界面 —— 向导式四步流，进入 APP 自动检测兼容性。
 * 步骤：① 兼容性检测（自动） → ② 下载飞牛镜像（自动签名直链+断点续传）
 *       → ③ 初始化（抽取 rootfs） → ④ 启动（proot + 管理页）
 */
public class MainActivity extends Activity {
    private static final int COLOR_BG = 0xFF0F1420;
    private static final int COLOR_CARD = 0xFF1A2130;
    private static final int COLOR_ACCENT = 0xFF2E7CF6;
    private static final int COLOR_OK = 0xFF34C77B;
    private static final int COLOR_WARN = 0xFFF5A623;
    private static final int COLOR_ERR = 0xFFE5484D;
    private static final int COLOR_TEXT = 0xFFE8ECF4;
    private static final int COLOR_SUB = 0xFF8A93A6;

    private LinearLayout stepsBox;
    private TextView[] stepTitles = new TextView[4];
    private TextView[] stepDetails = new TextView[4];
    private ProgressBar[] stepBars = new ProgressBar[4];
    private TextView[] stepStatus = new TextView[4];
    private Button nextBtn, adminBtn;
    private TextView header;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private File filesDir, isoFile, rootfsDir;
    private int currentStep = 0;
    private boolean[] stepDone = new boolean[4];
    private boolean[] stepFail = new boolean[4];

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        filesDir = getFilesDir();
        isoFile = new File(filesDir, "fnos.iso");
        rootfsDir = new File(filesDir, "rootfs");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, dp(28), pad, pad);

        // 顶部标题
        header = new TextView(this);
        header.setText("口袋飞牛");
        header.setTextSize(26);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(COLOR_TEXT);
        root.addView(header);
        TextView sub = new TextView(this);
        sub.setText("手机里的口袋 NAS · 飞牛 fnOS");
        sub.setTextSize(13);
        sub.setTextColor(COLOR_SUB);
        root.addView(sub);
        root.addView(space(dp(20)));

        // 四个步骤卡片
        String[] titles = {"① 兼容性检测", "② 下载飞牛系统", "③ 初始化系统", "④ 启动飞牛"};
        for (int i = 0; i < 4; i++) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(COLOR_CARD);
            bg.setCornerRadius(dp(14));
            card.setBackground(bg);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            stepTitles[i] = new TextView(this);
            stepTitles[i].setText(titles[i]);
            stepTitles[i].setTextSize(16);
            stepTitles[i].setTypeface(Typeface.DEFAULT_BOLD);
            stepTitles[i].setTextColor(COLOR_SUB);
            stepTitles[i].setWeightSum(1);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(stepTitles[i], tp);

            stepStatus[i] = new TextView(this);
            stepStatus[i].setText("待执行");
            stepStatus[i].setTextSize(12);
            stepStatus[i].setTextColor(COLOR_SUB);
            row.addView(stepStatus[i]);
            card.addView(row);

            stepDetails[i] = new TextView(this);
            stepDetails[i].setTextSize(12);
            stepDetails[i].setTextColor(COLOR_SUB);
            stepDetails[i].setPadding(0, dp(6), 0, 0);
            card.addView(stepDetails[i]);

            stepBars[i] = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            stepBars[i].getProgressDrawable().setTint(COLOR_ACCENT);
            stepBars[i].setVisibility(View.GONE);
            stepBars[i].setPadding(0, dp(8), 0, 0);
            card.addView(stepBars[i]);

            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.setMargins(0, 0, 0, dp(12));
            stepsAdd(card, clp);
        }
        stepsBox = root;

        // 底部主按钮
        nextBtn = new Button(this);
        nextBtn.setText("开始检测");
        nextBtn.setTextSize(16);
        nextBtn.setTypeface(Typeface.DEFAULT_BOLD);
        nextBtn.setTextColor(Color.WHITE);
        GradientDrawable nb = new GradientDrawable();
        nb.setColor(COLOR_ACCENT);
        nb.setCornerRadius(dp(14));
        nextBtn.setBackground(nb);
        nextBtn.setPadding(0, dp(14), 0, dp(14));
        nextBtn.setOnClickListener(v -> advance());
        root.addView(nextBtn);

        adminBtn = new Button(this);
        adminBtn.setText("打开飞牛管理页");
        adminBtn.setTextSize(15);
        adminBtn.setTextColor(COLOR_TEXT);
        GradientDrawable ab = new GradientDrawable();
        ab.setColor(COLOR_CARD);
        ab.setCornerRadius(dp(14));
        ab.setStroke(dp(1), COLOR_SUB);
        adminBtn.setBackground(ab);
        adminBtn.setPadding(0, dp(12), 0, dp(12));
        adminBtn.setVisibility(View.GONE);
        adminBtn.setOnClickListener(v -> AdminActivity.open(this));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, dp(10), 0, 0);
        root.addView(adminBtn, alp);

        TextView foot = new TextView(this);
        foot.setText("无需 root · 数据保存在 APP 私有空间");
        foot.setTextSize(11);
        foot.setTextColor(COLOR_SUB);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(16), 0, 0);
        root.addView(foot);

        scroll.addView(root);
        setContentView(scroll);

        // 进入即自动检测
        ui.postDelayed(this::autoStart, 400);
    }

    private void stepsAdd(View v, LinearLayout.LayoutParams lp) { stepsBox.addView(v, lp); }

    private void autoStart() { runStep(0); }

    private void advance() {
        int next = -1;
        for (int i = 0; i < 4; i++) if (!stepDone[i]) { next = i; break; }
        if (next >= 0) runStep(next);
    }

    private void runStep(int i) {
        currentStep = i;
        for (int k = 0; k < 4; k++) {
            boolean active = k == i;
            stepTitles[k].setTextColor(active ? COLOR_TEXT : (stepDone[k] ? COLOR_OK : COLOR_SUB));
        }
        setStatus(i, "进行中…", COLOR_ACCENT);
        new Thread(() -> {
            try {
                switch (i) {
                    case 0: stepDetect(); break;
                    case 1: stepDownload(); break;
                    case 2: stepInit(); break;
                    case 3: stepBoot(); break;
                }
            } catch (Exception e) {
                fail(i, "出错: " + e.getMessage());
            }
        }).start();
    }

    private void stepDetect() throws Exception {
        String arch = System.getProperty("os.arch", "");
        boolean arm64 = arch.contains("aarch64") || arch.contains("arm64");
        Runtime rt = Runtime.getRuntime();
        long memMb = rt.maxMemory() / 1024 / 1024;
        File d = Environment.getExternalStorageDirectory();
        long freeGb = d != null ? d.getFreeSpace() / 1024 / 1024 / 1024 : 0;
        String kernel = System.getProperty("os.version", "?");

        boolean memOk = memMb >= 2048;
        boolean diskOk = freeGb >= 9;
        boolean allOk = arm64 && memOk && diskOk;

        StringBuilder sb = new StringBuilder();
        sb.append("CPU: ").append(arm64 ? "✓ arm64" : "✗ " + arch).append("\n");
        sb.append("内存: ").append(memOk ? "✓ " : "✗ ").append(memMb).append(" MB 可用\n");
        sb.append("存储: ").append(diskOk ? "✓ " : "✗ ").append(freeGb).append(" GB 空闲, 需≥9GB\n");
        sb.append("内核: ").append(kernel);
        setDetail(0, sb.toString());
        if (!allOk) { fail(0, "设备不满足要求"); return; }
        done(0, "✓ 设备兼容");
        ui.post(() -> { nextBtn.setText("下载飞牛系统 (约 1.2GB)"); });
    }

    private void stepDownload() throws Exception {
        setBar(1, true, 0);
        // 1) 抓下载页拿 armsr ISO 地址
        setDetail(1, "获取镜像清单…");
        String page = Http.get("https://fnnas.com/download-arm");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https://iso\\.liveupdate\\.fnnas\\.com/arm/iso/armsr/[^\"]+\\.iso")
                .matcher(page);
        if (!m.find()) throw new Exception("未找到镜像地址");
        String isoUrl = m.group();
        lastIsoUrl = isoUrl;
        // 2) 官方签名接口换签名直链
        setDetail(1, "获取下载签名…");
        String signResp = Http.postJson("https://fnnas.com/asset/download-sign",
                "{\"url\":\"" + isoUrl + "\"}");
        java.util.regex.Matcher sm = java.util.regex.Pattern
                .compile("\"url\":\"([^\"]+)\"").matcher(signResp);
        if (!sm.find()) throw new Exception("签名获取失败: " + signResp.substring(0, Math.min(120, signResp.length())));
        String signedUrl = sm.group(1).replace("\\/", "/");
        // 3) 断点续传下载
        File part = new File(filesDir, "fnos.iso.part");
        Download.download(signedUrl, part, (p, total) -> {
            int pct = total > 0 ? (int) (p * 100 / total) : 0;
            ui.post(() -> {
                stepBars[1].setProgress(pct);
                setDetail(1, String.format("下载中 %d%%  (%d MB / %d MB)",
                        pct, p / 1024 / 1024, total / 1024 / 1024));
            });
        });
        // 完成：.part → .iso
        if (isoFile.exists()) isoFile.delete();
        if (!part.renameTo(isoFile)) throw new Exception("下载文件移动失败");
        done(1, "✓ 下载完成 " + isoFile.length() / 1024 / 1024 + " MB");
        ui.post(() -> nextBtn.setText("初始化飞牛系统"));
    }

    private void stepInit() throws Exception {
        setBar(2, true, 8);
        setDetail(2, "抽取 rootfs（约需几分钟，视存储速度）…");
        // fwprep 第一版：shell 流程由 FnosService 的脚本资产执行
        int rc = Fwprep.run(this, isoFile, filesDir, (msg, pct) -> ui.post(() -> {
            if (pct >= 0) { stepBars[2].setProgress(pct); setBar(2, true, pct); }
            setDetail(2, msg);
        }));
        if (rc != 0) throw new Exception("初始化失败 (code " + rc + ")");
        done(2, "✓ 系统就绪");
        ui.post(() -> nextBtn.setText("启动飞牛"));
    }

    private void stepBoot() throws Exception {
        setDetail(3, "proot 拉起 fnOS（Web 管理页 127.0.0.1:8000）…");
        FnosService.start(this);
        // 轮询管理页可用性
        for (int i = 0; i < 60; i++) {
            if (Http.probe("http://127.0.0.1:8000")) {
                done(3, "✓ 飞牛已启动");
                ui.post(() -> {
                    nextBtn.setVisibility(View.GONE);
                    adminBtn.setVisibility(View.VISIBLE);
                });
                AdminActivity.open(this);
                return;
            }
            Thread.sleep(2000);
        }
        throw new Exception("管理页未响应（查看通知栏日志）");
    }

    // —— 状态 UI ——
    private void setStatus(int i, String s, int color) {
        ui.post(() -> { stepStatus[i].setText(s); stepStatus[i].setTextColor(color); });
    }
    private void setDetail(int i, String s) {
        ui.post(() -> stepDetails[i].setText(s));
    }
    private void setBar(int i, boolean show, int pct) {
        ui.post(() -> {
            stepBars[i].setVisibility(show ? View.VISIBLE : View.GONE);
            if (pct >= 0) stepBars[i].setProgress(pct);
        });
    }
    private void done(int i, String msg) {
        stepDone[i] = true; stepFail[i] = false;
        setStatus(i, msg, COLOR_OK);
        setBar(i, false, -1);
    }
    private void fail(int i, String msg) {
        stepFail[i] = true;
        setStatus(i, "✗ 失败", COLOR_ERR);
        setDetail(i, msg);
        ui.post(() -> nextBtn.setText("重试本步"));
    }

    private TextView space(int h) {
        TextView t = new TextView(this);
        t.setHeight(h);
        return t;
    }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    /** 下载签名续签：保存最近一次的裸镜像 URL，过期时重新走官方签名接口 */
    static Download.Signer signer() {
        return () -> {
            try {
                if (lastIsoUrl == null) return null;
                String resp = Http.postJson("https://fnnas.com/asset/download-sign",
                        "{\"url\":\"" + lastIsoUrl + "\"}");
                java.util.regex.Matcher sm = java.util.regex.Pattern
                        .compile("\"url\":\"([^\"]+)\"").matcher(resp);
                return sm.find() ? sm.group(1).replace("\\/", "/") : null;
            } catch (Exception e) {
                return null;
            }
        };
    }

    private static String lastIsoUrl;

    @Override protected void onDestroy() {
        Download.cancel();
        super.onDestroy();
    }
}
