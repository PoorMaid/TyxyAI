package com.tyxy.webapp;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class ChildMain extends Activity {

    WebView web;
    TextView titleBar;
    TextView addrBar;
    ImageView splash;
    TextView errBox;
    LinearLayout root;
    String mode = "file";
    String webUrl = "";
    String entry = "index.html";
    boolean showTitle = true;
    boolean showAddr = true;
    boolean lockHost = false;
    boolean saveData = true;
    boolean dlAllowed = true;
    MediaPlayer bgm;
    String currentUrl = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        readConfig();
        buildUi();
        applyBg();
        applySplash();
        loadTarget();
        startBgm();
    }

    String assetText(String name) {
        try {
            InputStream in = getAssets().open(name);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            return new String(bo.toByteArray(), "UTF-8").trim();
        } catch (Throwable t) {
            return "";
        }
    }

    String line(String text, int idx) {
        if (text == null) return "";
        String[] ps = text.split("\n");
        if (idx < ps.length) return ps[idx].trim();
        return "";
    }

    void readConfig() {
        mode = assetText("mode.txt");
        if (mode.length() == 0) mode = "file";
        String w = assetText("web.txt");
        String wType = line(w, 0);
        webUrl = line(w, 1);
        showAddr = "1".equals(line(w, 2));
        lockHost = "1".equals(line(w, 3));
        if ("1".equals(wType)) mode = "web";
        entry = assetText("entry.txt");
        if (entry.length() == 0) entry = "index.html";
        String ui = assetText("ui.txt");
        showTitle = !"0".equals(line(ui, 0));
        String label = line(ui, 1);
        if (label.length() > 0) setTitle(label);
        saveData = !"0".equals(line(assetText("data.txt"), 0));
        dlAllowed = !"0".equals(line(assetText("dl.txt"), 0));
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setLayoutParams(new LinearLayout.LayoutParams(-1, -1));

        if (showTitle) {
            titleBar = new TextView(this);
            titleBar.setTextColor(Color.WHITE);
            titleBar.setTextSize(15);
            titleBar.setGravity(Gravity.CENTER);
            titleBar.setPadding(24, 20, 24, 20);
            titleBar.setBackgroundColor(0xFF121A20);
            titleBar.setText(getTitle());
            root.addView(titleBar, new LinearLayout.LayoutParams(-1, -2));
        }
        if (showAddr) {
            addrBar = new TextView(this);
            addrBar.setTextColor(0xFFB9D4C9);
            addrBar.setTextSize(11);
            addrBar.setSingleLine(true);
            addrBar.setPadding(24, 10, 24, 10);
            addrBar.setBackgroundColor(0xFF0A1218);
            root.addView(addrBar, new LinearLayout.LayoutParams(-1, -2));
        }

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(-1, -1, 1f));
        root.addView(wrap, new LinearLayout.LayoutParams(-1, -1, 1f));

        web = new WebView(this);
        web.setBackgroundColor(Color.WHITE);
        wrap.addView(web, new LinearLayout.LayoutParams(-1, -1, 1f));

        splash = new ImageView(this);
        splash.setScaleType(ImageView.ScaleType.CENTER_CROP);
        splash.setVisibility(View.GONE);
        root.addView(splash, new LinearLayout.LayoutParams(-1, -1));

        errBox = new TextView(this);
        errBox.setTextColor(Color.WHITE);
        errBox.setTextSize(13);
        errBox.setGravity(Gravity.CENTER);
        errBox.setPadding(40, 60, 40, 60);
        errBox.setBackgroundColor(0xC0101A1F);
        errBox.setVisibility(View.GONE);
        root.addView(errBox, new LinearLayout.LayoutParams(-1, -1));

        setContentView(root);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(saveData ? WebSettings.LOAD_DEFAULT : WebSettings.LOAD_NO_CACHE);
        s.setSupportMultipleWindows(false);
        try {
            s.setAllowFileAccess(true);
            s.setAllowFileAccessFromFileURLs(true);
            s.setAllowUniversalAccessFromFileURLs(true);
        } catch (Throwable t) { }
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                currentUrl = url;
                hideErr();
                if (addrBar != null) addrBar.setText(url);
            }
            @Override
            public void onPageFinished(WebView view, String url) {
                currentUrl = url;
                if (splash != null) splash.setVisibility(View.GONE);
            }
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                showErr(failingUrl, description);
            }
            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                String url = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                showErr(url, error != null ? error.getDescription() + "" : "加载失败");
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (lockHost && webUrl.length() > 0) {
                    String base = hostOf(webUrl);
                    if (url != null && url.length() > 0 && !hostOf(url).endsWith(base)) {
                        try {
                            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                            startActivity(i);
                        } catch (Throwable t) { }
                        return true;
                    }
                }
                return false;
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        web.setDownloadListener(new DownloadListener() {
            public void onDownloadStart(String url, String userAgent, String contentDisposition, String mimeType, long length) {
                if (!dlAllowed) return;
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) { }
            }
        });
    }

    String hostOf(String u) {
        try {
            Uri x = Uri.parse(u);
            String h = x.getHost();
            return h == null ? u : h;
        } catch (Throwable t) {
            return u;
        }
    }

    void applyBg() {
        String bg = assetText("bg.txt");
        if (!"1".equals(bg)) return;
        try {
            InputStream in = getAssets().open("bg.png");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size());
            if (bmp != null) web.setBackground(new BitmapDrawable(getResources(), bmp));
        } catch (Throwable t) { }
    }

    void applySplash() {
        try {
            InputStream in = getAssets().open("splash.png");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            splash.setImageBitmap(android.graphics.BitmapFactory.decodeByteArray(bo.toByteArray(), 0, bo.size()));
            splash.setVisibility(View.VISIBLE);
        } catch (Throwable t) {
            splash.setVisibility(View.GONE);
        }
    }

    void loadTarget() {
        if ("web".equals(mode) && webUrl.length() > 0) {
            currentUrl = webUrl;
            web.loadUrl(webUrl);
        } else {
            String safe = entry.replaceAll("^/+", "");
            currentUrl = "file:///android_asset/www/" + safe;
            web.loadUrl(currentUrl);
        }
    }

    void showErr(String url, String desc) {
        if (errBox == null) return;
        if (url != null && url.startsWith("file:")) return;
        errBox.setVisibility(View.VISIBLE);
        StringBuilder sb = new StringBuilder();
        sb.append("页面没打开\n\n");
        if (desc != null && desc.length() > 0) sb.append(desc).append("\n\n");
        if (url != null && url.length() > 0) sb.append(url).append("\n\n");
        sb.append("点下面按钮重试");
        errBox.setText(sb.toString());
        errBox.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hideErr();
                loadTarget();
            }
        });
    }

    void hideErr() {
        if (errBox != null) errBox.setVisibility(View.GONE);
    }

    void startBgm() {
        android.content.res.AssetFileDescriptor fd = null;
        try {
            fd = getAssets().openFd("bgm.mp3");
            bgm = new MediaPlayer();
            bgm.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            bgm.setLooping(true);
            bgm.prepare();
            bgm.start();
        } catch (Throwable t) {
            bgm = null;
        } finally {
            if (fd != null) { try { fd.close(); } catch (Throwable t) { } }
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (bgm != null) { try { bgm.pause(); } catch (Throwable t) { } }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (bgm != null) { try { bgm.start(); } catch (Throwable t) { } }
    }

    @Override
    protected void onDestroy() {
        if (bgm != null) {
            try { bgm.stop(); bgm.release(); } catch (Throwable t) { }
            bgm = null;
        }
        if (web != null) {
            try {
                ((LinearLayout) web.getParent()).removeView(web);
                web.destroy();
            } catch (Throwable t) { }
            web = null;
        }
        super.onDestroy();
    }
}
