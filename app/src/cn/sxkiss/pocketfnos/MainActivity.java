package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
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
 * 步骤：① 兼容性检测 → ② 下载飞牛镜像 → ③ 镜像就位 → ④ QEMU 启动 + 管理页
 */
public class MainActivity extends Activity {
    private static final int COLOR_BG = 0xFF0F1420;
    private static final int COLOR_CARD = 0xFF1A2130;
    private static final int COLOR_ACCENT = 0xFF2E7CF6;
    private static final int COLOR_OK = 0xFF34C77B;
    private static final int COLOR_WARN = 0xFFF5A623;
    private static final int COLOR_ERR = 0xFFE5484D;
    // 对话框是系统白底，必须用深色文字（上面那些是深色页面用的浅色）
    private static final int DLG_TEXT = 0xFF1A1A1A;
    private static final int DLG_SUB = 0xFF666666;
    private static final int DLG_ACCENT = 0xFF1A5FC7;
    private static final int DLG_ERR = 0xFFC62828;
    private static final int COLOR_TEXT = 0xFFE8ECF4;
    private static final int COLOR_SUB = 0xFF8A93A6;

    private TextView[] stepTitles = new TextView[4];
    private TextView[] stepDetails = new TextView[4];
    private ProgressBar[] stepBars = new ProgressBar[4];
    private TextView[] stepStatus = new TextView[4];
    private Button nextBtn, adminBtn;
    private TextView header;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private File filesDir, isoFile;
    private int currentStep = 0;
    private boolean[] stepDone = new boolean[4];
    private boolean[] stepFail = new boolean[4];

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Logger.init(this);
        Logger.reset();
        try {
            Logger.i("APP 启动 v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName
                    + " (" + getPackageManager().getPackageInfo(getPackageName(), 0).versionCode + ")");
        } catch (Exception ignored) {
            Logger.i("APP 启动");
        }
        CrashHandler.install(this);
        try {
            CrashHandler.showLastCrash(this);
        } catch (Throwable ignored) { }
        try {
            buildUi(savedInstanceState);
        } catch (Throwable e) {
            android.widget.TextView tv = new android.widget.TextView(this);
            java.io.StringWriter sw = new java.io.StringWriter();
            e.printStackTrace(new java.io.PrintWriter(sw));
            tv.setText("启动失败:\n\n" + sw.toString());
            tv.setTextSize(11);
            tv.setPadding(20, 40, 20, 40);
            android.widget.ScrollView sv = new android.widget.ScrollView(this);
            sv.addView(tv);
            setContentView(sv);
        }
        // 版本检测：有更新弹窗（用 git 仓库 releases 地址）
        UpdateChecker.check(this);
        // 悬浮球权限引导：未授权时提示去设置，保活悬浮球需要“显示在其他应用上层”
        requestOverlayIfNeeded();
    }

    private void requestOverlayIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT < 23) return;
        if (android.provider.Settings.canDrawOverlays(this)) return;
        new android.app.AlertDialog.Builder(this)
                .setTitle("开启悬浮球保活")
                .setMessage("需要「显示在其他应用上层」权限，才能在启动飞牛后显示可拖动的灵动岛悬浮球，避免主 APP 被系统杀掉。")
                .setPositiveButton("去开启", (d, w) -> {
                    try {
                        Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    } catch (Throwable t) {
                        android.widget.Toast.makeText(this, "无法打开设置，请手动授予悬浮窗权限", android.widget.Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("暂不", null)
                .show();
    }

    private void buildUi(Bundle savedInstanceState) {
        filesDir = getFilesDir();
        isoFile = new File(filesDir, "fnos.iso");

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
            root.addView(card, clp);
        }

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
        adminBtn.setOnClickListener(v -> AdminActivity.open(this, lastPort));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.setMargins(0, dp(10), 0, 0);
        root.addView(adminBtn, alp);

        // 资源配置按钮（CPU/内存可在 APP 内调整，不写死）
        Button cfgBtn = new Button(this);
        cfgBtn.setText("资源配置（CPU / 内存）");
        cfgBtn.setTextSize(15);
        cfgBtn.setTextColor(COLOR_TEXT);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(COLOR_CARD);
        cb.setCornerRadius(dp(14));
        cb.setStroke(dp(1), COLOR_SUB);
        cfgBtn.setBackground(cb);
        cfgBtn.setPadding(0, dp(12), 0, dp(12));
        cfgBtn.setOnClickListener(v -> showVmConfigDialog());
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp2.setMargins(0, dp(10), 0, 0);
        root.addView(cfgBtn, clp2);

        // 重置飞牛系统（常驻：不管飞牛能否启动都能重置，故障恢复用）
        Button resetBtn = new Button(this);
        resetBtn.setText("重置飞牛系统");
        resetBtn.setTextSize(15);
        resetBtn.setTextColor(Color.parseColor("#FFB454"));
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(COLOR_CARD);
        rb.setCornerRadius(dp(14));
        rb.setStroke(dp(1), Color.parseColor("#FFB454"));
        resetBtn.setBackground(rb);
        resetBtn.setPadding(0, dp(12), 0, dp(12));
        resetBtn.setOnClickListener(v -> showResetDialog());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.setMargins(0, dp(10), 0, 0);
        root.addView(resetBtn, rlp);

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


    private void autoStart() {
        // 重开 APP 时先检测后台飞牛是否还在跑：
        // 点返回只杀前台 Activity，FnosService（含 QEMU + 悬浮球）是独立前台服务，仍活着。
        // 若管理页端口能拿到真实 HTTP 响应，直接恢复"运行中"界面，不重新走四步向导。
        new Thread(() -> {
            int runningPort = detectRunningFnos();
            if (runningPort > 0) {
                Logger.i("检测到飞牛已在后台运行（端口 " + runningPort + "），恢复运行界面");
                ui.post(() -> restoreRunningState(runningPort));
            } else {
                ui.post(() -> runStep(0));
            }
        }, "fnos-recheck").start();
    }

    /**
     * 快速检测后台飞牛是否在运行。
     * 管理页端口能拿到非空 HTTP 响应即认为在跑（hostfwd 监听不代表 guest 就绪，必须真实响应）。
     * 返回运行中的端口，0=未运行。
     */
    private int detectRunningFnos() {
        java.util.LinkedHashSet<Integer> candidates = new java.util.LinkedHashSet<>();
        candidates.add(5666);
        candidates.add(5667);
        for (int[] p : VmConfig.ports(this)) candidates.add(p[0]);
        for (int port : candidates) {
            if (!Http.probe("http://127.0.0.1:" + port)) continue;
            try {
                String body = Http.get("http://127.0.0.1:" + port + "/");
                if (body != null && !body.isEmpty()) return port;
            } catch (Throwable ignored) { }
        }
        return 0;
    }

    /** 恢复"飞牛运行中"界面：四步全绿，显示管理页按钮，隐藏启动按钮 */
    private void restoreRunningState(int port) {
        lastPort = port;
        done(0, "✓ 设备兼容");
        done(1, "✓ 系统镜像已存在（跳过下载）");
        done(2, "✓ 镜像就位");
        done(3, "✓ 飞牛运行中（后台）");
        setDetail(3, "飞牛系统正在后台运行，可直接打开管理页");
        for (int i = 0; i < 4; i++) stepTitles[i].setTextColor(COLOR_OK);
        nextBtn.setVisibility(View.GONE);
        adminBtn.setVisibility(View.VISIBLE);
    }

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
            } catch (Throwable e) {
                Logger.e("step" + i + " 异常", e);
                fail(i, "出错: " + e.getMessage());
            }
        }).start();
    }

    private void stepDetect() throws Exception {
        String arch = System.getProperty("os.arch", "");
        boolean arm64 = arch.contains("aarch64") || arch.contains("arm64");
        // 真实物理内存：/proc/meminfo MemTotal（rt.maxMemory() 只是 APP 堆上限，不能判断设备内存）
        long memTotalKb = 0;
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader("/proc/meminfo"))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("MemTotal")) {
                    memTotalKb = Long.parseLong(line.replaceAll("[^0-9]", "").trim());
                    break;
                }
            }
        }
        long memMb = memTotalKb / 1024;
        File d = Environment.getExternalStorageDirectory();
        long freeGb = d != null ? d.getFreeSpace() / 1024 / 1024 / 1024 : 0;
        String kernel = System.getProperty("os.version", "?");

        boolean memOk = memMb >= 2048;
        boolean diskOk = freeGb >= 9;
        boolean allOk = arm64 && memOk && diskOk;

        StringBuilder sb = new StringBuilder();
        sb.append(arm64 ? "处理器：支持" : "处理器：不支持 " + arch).append("\n");
        sb.append("内存：").append(memOk ? "充足 " : "不足 ").append(memMb / 1024).append(" GB\n");
        sb.append("存储：").append(diskOk ? "充足 " : "不足 ").append(freeGb).append(" GB（需 9 GB 以上）");
        setDetail(0, sb.toString());
        if (!allOk) { fail(0, "设备不满足要求"); return; }
        done(0, "✓ 设备兼容");
        // 镜像已存在则跳过下载
        if (isoFile.exists() && isoFile.length() > 1024 * 1024) {
            ui.post(() -> runStep(1));
            return;
        }
        ui.post(() -> { nextBtn.setText("下载飞牛系统"); });
    }

    private void stepDownload() throws Exception {
        // 已下载过：直接跳过（不重复下载 3GB 镜像）
        if (isoFile.exists() && isoFile.length() > 1024 * 1024) {
            done(1, "✓ 系统镜像已存在（跳过下载）");
            setDetail(1, "无需重复下载");
            ui.postDelayed(() -> runStep(2), 600);
            return;
        }
        setBar(1, true, 0);
        // 1) 抓下载页拿 armsr ISO 地址
        setDetail(1, "正在连接下载服务器…");
        String page = Http.get("https://fnnas.com/download-arm");
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https://iso\\.liveupdate\\.fnnas\\.com/arm/iso/armsr/[^\"]+\\.iso")
                .matcher(page);
        if (!m.find()) throw new Exception("未找到镜像地址");
        String isoUrl = m.group();
        lastIsoUrl = isoUrl;
        // 2) 官方签名接口换签名直链
        setDetail(1, "准备下载…");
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
        done(1, "✓ 下载完成");
        ui.post(() -> nextBtn.setText("初始化飞牛系统"));
    }

    private void stepInit() throws Exception {
        // 系统镜像就位，启动时由虚拟机加载
        if (new File(getApplicationInfo().nativeLibraryDir, "libqemu-system-aarch64.so").exists()) {
            File vm = new File(filesDir, "vm");
            vm.mkdirs();
            // ISO 保持原位置（filesDir/fnos.iso）不动——移动会破坏下载检测导致重复下载
            boolean isoOk = isoFile.isFile() && isoFile.length() > 1024 * 1024;
            done(2, isoOk ? "✓ 镜像就位" : "✓ 就绪");
            setDetail(2, "启动时自动加载系统镜像");
            ui.post(() -> nextBtn.setText("启动飞牛"));
            return;
        }
    }

    private void stepBoot() throws Exception {
        setDetail(3, "正在启动飞牛，首次需要安装系统，请耐心等待…");
        FnosService.start(this);
        int port = detectPortQemu();
        if (port == 0) throw new Exception("管理页未响应，请稍后重试");
        done(3, "✓ 飞牛已启动");
        String lanIp = localWifiIp();
        if (lanIp != null) {
            Logger.i("局域网访问飞牛: http://" + lanIp + ":5666 （同网段设备可用）");
        }
        ui.post(() -> {
            nextBtn.setVisibility(View.GONE);
            adminBtn.setVisibility(View.VISIBLE);
        });
        try {
            AdminActivity.open(this, port);
        } catch (Throwable t) {
            Logger.e("管理页容器异常", t);
        }
    }

    private int lastPort = 5666;

    /** QEMU 模式：按用户端口映射探测（默认 5666/5667 直通），安装阶段较慢，给足 30 分钟 */
    private int detectPortQemu() {
        boolean logged = false;
        java.util.LinkedHashSet<Integer> candidates = new java.util.LinkedHashSet<>();
        candidates.add(5666);
        candidates.add(5667);
        for (int[] p : VmConfig.ports(this)) candidates.add(p[0]);
        int[] ports = new int[candidates.size()];
        int idx = 0;
        for (int p : candidates) ports[idx++] = p;
        for (int i = 0; i < 360; i++) {
            // 注意：QEMU hostfwd 一启动就监听宿主端口，TCP 通不代表 guest 服务就绪，
            // 必须拿到真实 HTTP 响应才算飞牛已起（否则会误报"就绪"）
            for (int p : ports) {
                if (!Http.probe("http://127.0.0.1:" + p)) continue;
                try {
                    String body = Http.get("http://127.0.0.1:" + p + "/");
                    if (body != null && body.length() > 0) {
                        lastPort = p;
                        Logger.i("管理页响应前 200 字符: "
                                + body.substring(0, Math.min(200, body.length())).replace('\n', ' '));
                        return p;
                    }
                } catch (Throwable t) {
                    if (!logged) { Logger.i("端口 " + p + " 已监听但 HTTP 无有效响应: " + t.getMessage()); logged = true; }
                }
            }
            try { Thread.sleep(5000); } catch (InterruptedException ignored) { }
        }
        return 0;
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

    /** 重置系统盘（数据盘保留）——常驻入口与长按入口共用 */
    private void showResetDialog() {
        new android.app.AlertDialog.Builder(this)
                .setTitle("重置飞牛系统")
                .setMessage("只清除系统盘并重装，数据盘里的文件全部保留。\n\n此操作会重新安装飞牛，首次较慢。\n\n确认重置？")
                .setNegativeButton("取消", null)
                .setPositiveButton("重置系统", (d, w) -> {
                    QemuLauncher.resetSystem(filesDir);
                    Logger.i("已重置系统盘（数据盘保留）");
                    finish();
                    startActivity(getIntent());
                })
                .show();
    }

    /**
     * 资源配置对话框。
     * 内存/CPU 滑杆调节，保存后下次启动生效。
     */
    private void showVmConfigDialog() {
        long totalMb = VmConfig.totalMemMb(this);
        int totalCores = VmConfig.totalCores();
        int recMem = VmConfig.recommendedMemMb(this);
        int recCpu = VmConfig.recommendedCores();

        int maxMemGb = Math.max(2, (int) (totalMb / 1024));
        int curMemGb = Math.max(2, Math.min(VmConfig.memMb(this) / 1024, maxMemGb));
        int curCpu = Math.max(2, Math.min(VmConfig.cores(this), totalCores));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, 0);

        TextView info = new TextView(this);
        info.setText("手机共 " + totalMb / 1024 + "GB 内存 / " + totalCores + " 核\n"
                + "推荐：内存 " + (recMem / 1024) + "GB，CPU " + recCpu + " 核\n"
                + "（给安卓留余量，避免系统卡死）");
        info.setTextSize(13);
        info.setTextColor(DLG_SUB);
        box.addView(info);

        TextView memLabel = new TextView(this);
        memLabel.setTextSize(15);
        memLabel.setTextColor(DLG_TEXT);
        memLabel.setPadding(0, dp(18), 0, 0);
        box.addView(memLabel);

        android.widget.SeekBar memBar = new android.widget.SeekBar(this);
        memBar.setMax(maxMemGb - 2);          // 2GB ~ 总内存
        memBar.setProgress(curMemGb - 2);
        memLabel.setText("内存：" + curMemGb + " GB");
        memBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean fromUser) {
                memLabel.setText("内存：" + (p + 2) + " GB");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { }
        });
        box.addView(memBar);

        TextView cpuLabel = new TextView(this);
        cpuLabel.setTextSize(15);
        cpuLabel.setTextColor(DLG_TEXT);
        cpuLabel.setPadding(0, dp(18), 0, 0);
        cpuLabel.setText("CPU：" + curCpu + " 核");
        box.addView(cpuLabel);

        android.widget.SeekBar cpuBar = new android.widget.SeekBar(this);
        cpuBar.setMax(Math.max(1, totalCores - 2));   // 2 ~ 总核数
        cpuBar.setProgress(curCpu - 2);
        cpuBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int p, boolean fromUser) {
                cpuLabel.setText("CPU：" + (p + 2) + " 核");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { }
        });
        box.addView(cpuBar);

        TextView note = new TextView(this);
        note.setText("\n改完需重启飞牛生效");
        note.setTextSize(12);
        note.setTextColor(DLG_SUB);
        box.addView(note);

        Button portBtn = new Button(this);
        portBtn.setText("端口映射设置（" + VmConfig.ports(this).size() + " 条）");
        portBtn.setTextSize(14);
        portBtn.setTextColor(DLG_ACCENT);
        portBtn.setPadding(0, dp(10), 0, 0);
        portBtn.setOnClickListener(v -> showPortDialog());
        box.addView(portBtn);

        Button dnsBtn = new Button(this);
        dnsBtn.setText("DNS 设置（当前：" + VmConfig.dns(this) + "）");
        dnsBtn.setTextSize(14);
        dnsBtn.setTextColor(DLG_ACCENT);
        dnsBtn.setPadding(0, dp(10), 0, 0);
        dnsBtn.setOnClickListener(v -> showDnsDialog());
        box.addView(dnsBtn);

        new android.app.AlertDialog.Builder(this)
                .setTitle("资源配置")
                .setView(box)
                .setNeutralButton("恢复推荐值", (d, w) -> {
                    VmConfig.resetAuto(this);
                    Logger.i("资源配置已恢复为自动推荐");
                })
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    int memGb = memBar.getProgress() + 2;
                    int cpu = cpuBar.getProgress() + 2;
                    VmConfig.set(this, memGb * 1024, cpu);
                    Logger.i("资源配置已保存：" + memGb + "GB 内存 / " + cpu + " 核");
                })
                .show();
    }

    /**
     * DNS 设置。
     *
     * QEMU 用户态网络的 DHCP 只能给 guest 下发一个 IPv4 DNS（libslirp 硬限制：
     * DHCP option 6 固定 4 字节），所以这里一次选一个；默认国内。
     */
    private void showDnsDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, 0);

        TextView tip = new TextView(this);
        tip.setText("飞牛系统使用的 DNS。\n"
                + "默认国内（阿里 223.5.5.5），访问国外服务多时可换国际 DNS。\n"
                + "改完需重启飞牛生效。");
        tip.setTextSize(12);
        tip.setTextColor(DLG_SUB);
        box.addView(tip);

        String cur = VmConfig.dns(this);

        String[][] presets = {
                {"国内 · 阿里 DNS", "223.5.5.5"},
                {"国内 · 腾讯 DNS", "119.29.29.29"},
                {"国内 · 114 DNS", "114.114.114.114"},
                {"国际 · Google", "8.8.8.8"},
                {"国际 · Cloudflare", "1.1.1.1"},
        };
        for (String[] p : presets) {
            boolean selected = p[1].equals(cur);
            Button b = new Button(this);
            b.setText((selected ? "✓ " : "") + p[0] + "  " + p[1]);
            b.setTextSize(14);
            b.setTextColor(selected ? DLG_ACCENT : DLG_TEXT);
            b.setAllCaps(false);
            b.setOnClickListener(v -> {
                VmConfig.setDns(this, p[1]);
                Logger.i("DNS 已设置为 " + p[1] + "（重启飞牛生效）");
                showDnsDialog();
                // 顺手测一下可达性，不可达就提示（不阻止保存，可能只是暂时不通）
                final String ip = p[1];
                new Thread(() -> {
                    boolean ok = DnsUtil.probe(ip, "www.baidu.com", 3000);
                    if (!ok) ui.post(() -> toast("提示：" + ip + " 当前解析不通\n如果你的网络访问受限，建议换国内 DNS"));
                }, "dns-probe").start();
            });
            box.addView(b);
        }

        Button custom = new Button(this);
        custom.setText("自定义 DNS…");
        custom.setTextSize(14);
        custom.setTextColor(DLG_ACCENT);
        custom.setAllCaps(false);
        custom.setOnClickListener(v -> showCustomDnsDialog());
        box.addView(custom);

        new android.app.AlertDialog.Builder(this)
                .setTitle("DNS 设置")
                .setView(box)
                .setNeutralButton("恢复默认", (d, w) -> {
                    VmConfig.resetDns(this);
                    Logger.i("DNS 已恢复默认（" + VmConfig.DEFAULT_DNS + "）");
                    showDnsDialog();
                })
                .setPositiveButton("完成", null)
                .show();
    }

    private void showCustomDnsDialog() {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        in.setHint("如 223.5.5.5");
        in.setText(VmConfig.dns(this));
        in.setSelection(in.getText().length());

        new android.app.AlertDialog.Builder(this)
                .setTitle("自定义 DNS")
                .setView(in)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String s = in.getText().toString().trim();
                    // 严格校验：非法地址会让 QEMU 启动参数解析失败、虚拟机直接起不来
                    if (!DnsUtil.isValidIpv4(s)) {
                        toast("DNS 地址无效：" + s + "\n请填 0-255 之间的四段地址，如 223.5.5.5");
                        return;
                    }
                    // 实测可用性：能解析才算数，否则填了也是没网
                    toast("正在测试 DNS " + s + " …");
                    new Thread(() -> {
                        boolean ok = DnsUtil.probe(s, "www.baidu.com", 3000);
                        ui.post(() -> {
                            if (!ok) {
                                toast("DNS " + s + " 无法解析域名，可能不可达\n已取消保存，请换一个");
                                return;
                            }
                            VmConfig.setDns(this, s);
                            Logger.i("DNS 已设置为 " + s + "（已实测可用，重启飞牛生效）");
                            showDnsDialog();
                        });
                    }, "dns-probe").start();
                })
                .show();
    }

    private void toast(String msg) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_LONG).show();
    }

    /**
     * 端口映射管理。
     * 局域网访问方式：手机IP:宿主端口
     */
    private void showPortDialog() {
        java.util.List<int[]> list = VmConfig.ports(this);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, 0);

        TextView tip = new TextView(this);
        String ip = localWifiIp();
        tip.setText("局域网访问：http://" + (ip != null ? ip : "手机IP") + ":宿主端口\n"
                + "（同一 WiFi 下的设备可用这个地址访问）");
        tip.setTextSize(12);
        tip.setTextColor(DLG_SUB);
        box.addView(tip);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(0, dp(10), 0, 0);

        for (int[] p : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView tv = new TextView(this);
            tv.setText("宿主 " + p[0] + "  →  飞牛 " + p[1]);
            tv.setTextSize(14);
            tv.setTextColor(DLG_TEXT);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(tv, lp);
            Button del = new Button(this);
            del.setText("删除");
            del.setTextSize(12);
            del.setTextColor(DLG_ERR);
            int host = p[0], guest = p[1];
            del.setOnClickListener(v -> {
                java.util.List<int[]> cur = VmConfig.ports(this);
                for (int i = 0; i < cur.size(); i++) {
                    if (cur.get(i)[0] == host && cur.get(i)[1] == guest) { cur.remove(i); break; }
                }
                VmConfig.setPorts(this, cur);
                Logger.i("已删除端口映射 " + host + "→" + guest);
                showPortDialog();
            });
            row.addView(del);
            listBox.addView(row);
        }
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无映射");
            empty.setTextSize(13);
            empty.setTextColor(DLG_SUB);
            listBox.addView(empty);
        }
        sv.addView(listBox);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(180));
        box.addView(sv, slp);

        Button addBtn = new Button(this);
        addBtn.setText("＋ 新增映射");
        addBtn.setTextSize(14);
        addBtn.setTextColor(DLG_ACCENT);
        addBtn.setOnClickListener(v -> showAddPortDialog());
        box.addView(addBtn);

        new android.app.AlertDialog.Builder(this)
                .setTitle("端口映射")
                .setView(box)
                .setNeutralButton("恢复默认", (d, w) -> {
                    VmConfig.resetPorts(this);
                    Logger.i("端口映射已恢复默认");
                    showPortDialog();
                })
                .setPositiveButton("完成", (d, w) -> {
                    Logger.i("端口映射已保存，共 " + VmConfig.ports(this).size() + " 条（重启生效）");
                })
                .show();
    }

    /** 新增一条端口映射：宿主端口 → 飞牛端口 */
    private void showAddPortDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, 0);

        TextView l1 = new TextView(this);
        l1.setText("宿主机端口（手机对外暴露的）");
        l1.setTextSize(13);
        l1.setTextColor(DLG_SUB);
        box.addView(l1);
        android.widget.EditText hostIn = new android.widget.EditText(this);
        hostIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        hostIn.setHint("如 8080");
        hostIn.setTextColor(DLG_TEXT);
        hostIn.setHintTextColor(DLG_SUB);
        box.addView(hostIn);

        TextView l2 = new TextView(this);
        l2.setText("飞牛内部端口（guest 里服务监听的）");
        l2.setTextSize(13);
        l2.setTextColor(DLG_SUB);
        l2.setPadding(0, dp(12), 0, 0);
        box.addView(l2);
        android.widget.EditText guestIn = new android.widget.EditText(this);
        guestIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        guestIn.setHint("如 8080");
        guestIn.setTextColor(DLG_TEXT);
        guestIn.setHintTextColor(DLG_SUB);
        box.addView(guestIn);

        new android.app.AlertDialog.Builder(this)
                .setTitle("新增端口映射")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("添加", (d, w) -> {
                    try {
                        int h = Integer.parseInt(hostIn.getText().toString().trim());
                        int g = Integer.parseInt(guestIn.getText().toString().trim());
                        if (h < 1 || h > 65535 || g < 1 || g > 65535) {
                            Logger.i("端口范围无效（1-65535）");
                            return;
                        }
                        java.util.List<int[]> cur = VmConfig.ports(this);
                        for (int[] p : cur) {
                            if (p[0] == h) { Logger.i("宿主端口 " + h + " 已存在映射"); return; }
                        }
                        cur.add(new int[]{h, g});
                        VmConfig.setPorts(this, cur);
                        Logger.i("已新增端口映射 " + h + "→" + g);
                        showPortDialog();
                    } catch (NumberFormatException e) {
                        Logger.i("端口格式错误");
                    }
                })
                .show();
    }

    /** 取本机 WiFi/局域网 IPv4（取不到返回 null） */
    private String localWifiIp() {
        try {
            java.util.Enumeration<java.net.NetworkInterface> nis =
                    java.net.NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                java.net.NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName();
                if (n.startsWith("tun") || n.startsWith("rmnet") || n.startsWith("dummy")) continue;
                java.util.Enumeration<java.net.InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    java.net.InetAddress a = as.nextElement();
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) {
                        String ip = a.getHostAddress();
                        if (ip != null && ip.startsWith("192.168.")
                                || (ip != null && ip.startsWith("10.") && !ip.startsWith("10.0.2."))
                                || (ip != null && ip.startsWith("172."))) {
                            return ip;
                        }
                    }
                }
            }
        } catch (Throwable ignored) { }
        return null;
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
