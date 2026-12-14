package cn.sxkiss.pocketfnos;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 飞牛 Web 管理页（127.0.0.1:5666）全屏容器 */
public class AdminActivity extends Activity {
    static void open(Activity from, int port) {
        android.content.Intent it = new android.content.Intent(from, AdminActivity.class);
        it.putExtra("port", port);
        from.startActivity(it);
    }

    private WebView web;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F1420);

        // 顶栏
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFF1A2130);
        bar.setPadding(dp(16), dp(10), dp(16), dp(10));
        TextView title = new TextView(this);
        title.setText("飞牛 fnOS 管理页");
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFE8ECF4);
        title.setOnClickListener(v -> finish());
        bar.addView(title);
        root.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        // 电脑页面在手机上看全：按桌面宽度渲染（不做 viewport 自适应），双指可任意缩放
        web.getSettings().setUseWideViewPort(true);
        web.getSettings().setLoadWithOverviewMode(true);
        web.getSettings().setSupportZoom(true);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);
        web.setInitialScale(0);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                // 外部链接交给系统
                return url != null && url.startsWith("http") && !url.contains("127.0.0.1");
            }
            @Override public void onPageStarted(WebView v, String url, android.graphics.Bitmap f) {
                // 注入 PtcBridge 桩，供页面获取设备信息
                String bridge = "(function(){" +
                    "if(window.PtcBridge) return;" +
                    "var uid='pocket-fnos-' + Math.random().toString(36).slice(2,10);" +
                    "var st='pocket';" +
                    "try{var s=sessionStorage.getItem('__fnos.biz.oppo.webview-bridge.query.v1__');" +
                    "if(s){var o=JSON.parse(s); if(o.uniqueDeviceId) uid=o.uniqueDeviceId; if(o.state) st=o.state;}}catch(e){}" +
                    "window.PtcBridge={invoke:function(cmd,args){try{return JSON.stringify({code:0,data:{state:st,uniqueDeviceId:uid}});}catch(e){return null;}}," +
                    "onResult:function(cb){window.__ptcOnResult=cb;}};" +
                    "})();";
                v.evaluateJavascript(bridge, null);
                super.onPageStarted(v, url, f);
            }
            @Override public void onPageFinished(WebView v, String url) {
                // 强制可缩放：覆盖页面的 user-scalable=no / maximum-scale 限制，按桌面宽渲染
                v.evaluateJavascript(
                    "try{var m=document.querySelector('meta[name=viewport]');" +
                    "if(m){m.setAttribute('content','width=1280,initial-scale=0.3,minimum-scale=0.1,maximum-scale=5,user-scalable=yes');}" +
                    "else{m=document.createElement('meta');m.name='viewport';" +
                    "m.content='width=1280,initial-scale=0.3,minimum-scale=0.1,maximum-scale=5,user-scalable=yes';" +
                    "document.head.appendChild(m);}}catch(e){}", null);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        int port = getIntent().getIntExtra("port", 5666);
        web.loadUrl("http://127.0.0.1:" + port);
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
