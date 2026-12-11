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

/** 飞牛 Web 管理页（127.0.0.1:8000）全屏容器 */
public class AdminActivity extends Activity {
    static void open(Activity from) {
        from.startActivity(new android.content.Intent(from, AdminActivity.class));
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
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                // 外部链接交给系统
                return url != null && url.startsWith("http") && !url.contains("127.0.0.1");
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        web.loadUrl("http://127.0.0.1:8000");
    }

    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
