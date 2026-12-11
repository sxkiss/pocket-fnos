package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;

/**
 * 口袋飞牛 (Pocket fnOS) — 在安卓上以普通 APP 运行飞牛 fnOS。
 *
 * 第一版流程（三步流：检查→下载→启动）：
 *   1. 检查设备：arm64 / 内存 / 存储空间
 *   2. 下载系统：内嵌 WebView 打开 fnnas.com/download-arm 抓签名直链 → DownloadManager 断点续传
 *   3. 启动：fwprep 抽取 rootfs → proot 拉起 fnOS → WebView 打开管理页 (127.0.0.1:8000)
 */
public class MainActivity extends Activity {
    private static final String DL_PAGE = "https://fnnas.com/download-arm";
    private WebView web;
    private TextView log;
    private LinearLayout buttons;
    private File filesDir, isoFile, rootfsDir;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        filesDir = getFilesDir();
        isoFile = new File(filesDir, "fnos.iso");
        rootfsDir = new File(filesDir, "rootfs");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("口袋飞牛 (Pocket fnOS)\n手机里的口袋 NAS");
        title.setTextSize(20);
        root.addView(title);

        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.VERTICAL);
        root.addView(buttons);

        addButton("① 检查设备", new View.OnClickListener() {
            @Override public void onClick(View v) { checkDevice(); }
        });
        addButton("② 下载飞牛系统", new View.OnClickListener() {
            @Override public void onClick(View v) { openDownload(); }
        });
        addButton("③ 启动飞牛", new View.OnClickListener() {
            @Override public void onClick(View v) { startFnos(); }
        });
        addButton("打开管理页", new View.OnClickListener() {
            @Override public void onClick(View v) { openAdmin(); }
        });

        log = new TextView(this);
        log.setText("就绪");
        log.setTextSize(13);
        ScrollView sv = new ScrollView(this);
        sv.addView(log);
        root.addView(sv);
        setContentView(root);

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                // 拦截签名直链交给系统下载器（断点续传）
                if (url.contains("sign=") && (url.endsWith(".iso") || url.endsWith(".iso")
                        || url.contains(".iso?") || url.contains(".img.gz?"))) {
                    FirmwareDownload.start(MainActivity.this, url);
                    appendLog("已开始下载: " + shortUrl(url));
                    return true;
                }
                return false;
            }
        });
    }

    private void addButton(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        buttons.addView(b);
    }

    private void appendLog(String s) {
        log.append("\n" + s);
    }

    private String shortUrl(String u) {
        return u.length() > 80 ? u.substring(0, 80) + "…" : u;
    }

    private void checkDevice() {
        StringBuilder sb = new StringBuilder();
        sb.append("CPU: ").append(System.getProperty("os.arch")).append("\n");
        Runtime rt = Runtime.getRuntime();
        sb.append("内存(可用): ").append(rt.maxMemory() / 1024 / 1024).append(" MB\n");
        File d = Environment.getExternalStorageDirectory();
        if (d != null) sb.append("存储(总): ").append(d.getTotalSpace() / 1024 / 1024 / 1024).append(" GB\n");
        sb.append("rootfs 已安装: ").append(rootfsDir.isDirectory() ? "是" : "否").append("\n");
        sb.append("ISO 已下载: ").append(isoFile.exists() ? isoFile.length() / 1024 / 1024 + " MB" : "否").append("\n");
        appendLog("── 设备检查 ──\n" + sb);
    }

    private void openDownload() {
        setContentView(web);
        web.loadUrl(DL_PAGE);
        // 提示：点击下载页上的「直接下载」→ 公测声明 → 确定继续下载，签名直链会被自动接管
        appendLog("已打开飞牛官方下载页，点击「直接下载」→「确定，继续下载」即可自动开始下载");
    }

    private void startFnos() {
        if (!isoFile.exists() && !rootfsDir.isDirectory()) {
            appendLog("请先下载系统（步骤②），下载完成后再次点击启动");
            return;
        }
        appendLog("启动流程：抽取 rootfs → proot 拉起 fnOS → 管理页 127.0.0.1:8000");
        FnosService.start(this);
    }

    private void openAdmin() {
        setContentView(web);
        web.loadUrl("http://127.0.0.1:8000");
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack() && web.getVisibility() == View.VISIBLE) web.goBack();
        else super.onBackPressed();
    }
}
