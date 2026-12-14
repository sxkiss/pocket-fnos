package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.widget.Toast;

import java.io.File;

/**
 * 版本检测 + 自动更新。
 * 版本源：GitHub releases API（仓库地址即 git 地址，不硬编码版本号）。
 * 逻辑：启动时异步查最新版本 tag，与当前 versionName 比较；有新版本弹窗显示更新说明，
 * 用户确认后下载 APK 到公开缓存目录并通过 FileProvider 触发系统安装器。
 */
public class UpdateChecker {
    private static final String REPO = "sxkiss/pocket-fnos";

    /**
     * 版本信息源（按顺序尝试，命中即用）。
     *
     * 国内直连 api.github.com 经常超时/被限流，所以内置镜像源兜底：
     * gh-proxy.com 可代理 GitHub API 与 release 下载，且支持 Range（断点续传）。
     * 顺序：国内镜像优先（更快更稳），失败再走官方直连。
     */
    private static final String[] API_SOURCES = {
            "https://gh-proxy.com/https://api.github.com/repos/" + REPO + "/releases/latest",
            "https://api.github.com/repos/" + REPO + "/releases/latest",
    };

    /** APK 下载源：镜像 + 官方直连（URL 由 releases JSON 给出，这里做前缀替换） */
    private static final String[] DOWNLOAD_PROXY_PREFIXES = {
            "https://gh-proxy.com/",
            "",   // 直连
    };

    /** 异步检查；只在有新版本时回调 activity 弹窗。检查结果写入日志。 */
    static void check(final Activity activity) {
        new Thread(() -> {
            String json = null;
            String usedSource = null;
            for (String api : API_SOURCES) {
                try {
                    String r = Http.get(api);
                    if (r != null && r.contains("\"tag_name\"")) {
                        json = r;
                        usedSource = api.contains("gh-proxy") ? "国内镜像" : "官方直连";
                        break;
                    }
                } catch (Throwable t) {
                    Logger.i("版本检测源失败(" + (api.contains("gh-proxy") ? "镜像" : "官方") + "): " + t.getMessage());
                }
            }
            if (json == null) {
                Logger.i("版本检测失败：所有源均不可用");
                return;
            }
            try {
                String tag = jsonStr(json, "tag_name");
                String body = jsonStr(json, "body");
                String apkUrl = firstApkUrl(json);
                PackageInfo pi = activity.getPackageManager()
                        .getPackageInfo(activity.getPackageName(), 0);
                String cur = pi.versionName;
                int cmp = compareVersion(cur, stripV(tag));
                Logger.i("版本检测(" + usedSource + "): 当前 " + cur + " / 最新 " + stripV(tag)
                        + " → " + (cmp < 0 ? "有更新" : "已是最新"));
                if (cmp < 0) {
                    final String fTag = stripV(tag), fBody = body, fUrl = apkUrl;
                    if (apkUrl == null) Logger.i("版本检测: 未解析到 APK 直链，弹窗改为打开下载页");
                    activity.runOnUiThread(() -> showUpdateDialog(activity, fTag, fBody, fUrl));
                }
            } catch (Throwable t) {
                Logger.i("版本检测解析失败: " + t.getMessage());
            }
        }, "update-check").start();
    }

    private static void showUpdateDialog(Activity a, String tag, String body, String url) {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(a);
        b.setTitle("发现新版本 " + tag);
        String notes = (body == null || body.trim().isEmpty())
                ? "本次更新包含功能优化与问题修复。\n\n如需查看详细更新内容，可点下方按钮前往发布页。"
                : body.trim();
        if (notes.length() > 800) notes = notes.substring(0, 800) + "…";
        b.setMessage("当前版本可更新到 " + tag + "\n\n" + notes);
        if (url != null) {
            // 有 APK 直链：应用内下载安装
            b.setPositiveButton("下载更新", (d, w) -> downloadAndInstall(a, url, tag));
        } else {
            // 无直链：退化为打开 release 页面，由用户手动下载
            b.setPositiveButton("去下载页", (d, w) -> {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/" + REPO + "/releases/latest"));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    a.startActivity(i);
                } catch (Throwable t) {
                    Toast.makeText(a, "打开失败: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
        b.setNegativeButton("稍后", null);
        b.show();
    }

    private static void downloadAndInstall(Activity a, String url, String tag) {
        ProgressDialog pd = new ProgressDialog(a);
        pd.setTitle("下载更新");
        pd.setMessage("正在下载 v" + tag + "…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setCancelable(false);
        pd.show();
        final File dst = new File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "pocket-fnos-" + tag + ".apk");
        new Thread(() -> {
            Throwable last = null;
            // 多源：国内镜像优先，失败再直连
            for (String prefix : DOWNLOAD_PROXY_PREFIXES) {
                String u = prefix + url;
                try {
                    if (dst.exists()) dst.delete();
                    Download.downloadPlain(u, dst, (done, total) ->
                            a.runOnUiThread(() -> {
                                pd.setMax(total > 0 ? (int) (total / 1024) : 100);
                                pd.setProgress(total > 0 ? (int) (done / 1024) : 0);
                            }));
                    if (dst.length() < 1024 * 1024) throw new java.io.IOException("下载文件过小");
                    final String srcName = prefix.isEmpty() ? "官方直连" : "国内镜像";
                    Logger.i("更新包下载完成（" + srcName + "）：" + dst.length() + " 字节");
                    a.runOnUiThread(() -> {
                        pd.dismiss();
                        install(a, dst);
                    });
                    return;
                } catch (Throwable t) {
                    last = t;
                    Logger.i("更新包下载失败(" + (prefix.isEmpty() ? "官方" : "镜像") + "): " + t.getMessage());
                }
            }
            final Throwable err = last;
            a.runOnUiThread(() -> {
                pd.dismiss();
                Toast.makeText(a, "下载失败: " + (err == null ? "未知错误" : err.getMessage()), Toast.LENGTH_LONG).show();
            });
        }, "update-dl").start();
    }

    private static void install(Activity a, File apk) {
        try {
            Uri uri;
            if (Build.VERSION.SDK_INT >= 24) {
                uri = UpdateProvider.uriFor(a, apk);
            } else {
                uri = Uri.fromFile(apk);
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(a, "安装失败: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** 简单版本号比较：按点分段数字比较，非数字段按 0 处理。返回 <0 表示 a<b（有新版本）。 */
    static int compareVersion(String a, String b) {
        String[] x = a.split("[^0-9]+");
        String[] y = b.split("[^0-9]+");
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            int xi = i < x.length && !x[i].isEmpty() ? parseInt(x[i]) : 0;
            int yi = i < y.length && !y[i].isEmpty() ? parseInt(y[i]) : 0;
            if (xi != yi) return Integer.compare(xi, yi);
        }
        return 0;
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Throwable t) { return 0; }
    }

    private static String stripV(String s) {
        return s == null ? "" : s.replaceAll("(?i)^v", "").trim();
    }

    /** 从 JSON 字符串里取某个字符串字段（简易，不依赖 JSON 库） */
    private static String jsonStr(String json, String key) {
        String marker = "\"" + key + "\"";
        int i = json.indexOf(marker);
        if (i < 0) return null;
        int c = json.indexOf(':', i + marker.length());
        if (c < 0) return null;
        int q = json.indexOf('"', c + 1);
        if (q < 0) return null;
        StringBuilder sb = new StringBuilder();
        for (int k = q + 1; k < json.length(); k++) {
            char ch = json.charAt(k);
            if (ch == '\\' && k + 1 < json.length()) {
                char nx = json.charAt(++k);
                sb.append(nx == 'n' ? '\n' : nx == 'r' ? '\r' : nx == 't' ? '\t' : nx);
            } else if (ch == '"') {
                break;
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    /**
     * 从 releases JSON 的 assets 里取第一个 .apk 的 browser_download_url。
     *
     * 注意：搜索串必须带引号（"browser_download_url"），因为 jsonStr 是按
     * marker="key" 去找的。之前用不带引号的 "browser_download_url" 定位后再
     * substring，导致 jsonStr 找不到带引号的 marker → 永远返回 null →
     * 有新版本也不弹窗（日志却显示"有更新"）。
     */
    private static String firstApkUrl(String json) {
        int from = 0;
        while (true) {
            int i = json.indexOf("\"browser_download_url\"", from);
            if (i < 0) return null;
            String u = jsonStr(json.substring(i), "browser_download_url");
            from = i + 22;   // "\"browser_download_url\"" 长度 22，跳过当前避免死循环
            if (u != null && u.toLowerCase().endsWith(".apk")) return u;
        }
    }
}
