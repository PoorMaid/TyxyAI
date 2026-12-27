package com.tyxy.agent;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.CheckBox;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {

    WebView wv;
    FrameLayout root;
    LinearLayout panel;
    TextView logView;
    TextView statusView;
    TextView taskLine;
    public static MainActivity CUR;
    TextView runBar;
    boolean trimmed;
    volatile boolean dead;
    boolean awake;
    String jsErrLast = "";
    long jsErrAt;
    long lockWarnAt;
    int guardPhase = -1;
    int guardStep = -1;
    long guardAt;
    long lockAt;

    boolean wantAwakeTick() {
        return Run.phase == Run.THINK || Run.phase == Run.EXEC;
    }

    boolean lockedNow() {
        try {
            android.app.KeyguardManager km = (android.app.KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    android.os.PowerManager.WakeLock wakeLock;

    void wakeScreen() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm == null || pm.isInteractive()) {
                return;
            }
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(android.os.PowerManager.FULL_WAKE_LOCK
                        | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP
                        | android.os.PowerManager.ON_AFTER_RELEASE, "tyxy:run");
                wakeLock.setReferenceCounted(false);
            }
            wakeLock.acquire(8000L);
            appendLog("屏幕是黑的，先点醒它（亮 8 秒，足够接着操作）");
        } catch (Throwable t) {
            appendLog("点醒屏幕失败：" + t);
        }
    }

    void checkLock() {
        long now = System.currentTimeMillis();
        if (now - lockAt < 2500) {
            return;
        }
        lockAt = now;
        if (!lockedNow()) {
            return;
        }
        wakeScreen();
        if (now - lockWarnAt < 20000) {
            return;
        }
        lockWarnAt = now;
        appendLog("手机锁屏了：现在点屏幕只会落在锁屏上，先解锁再让我继续");
        chatAdd("系统", "手机锁屏了。锁着的时候 AI 点不进任何应用，点了也白点。先解锁，我会接着跑。");
    }

    boolean waitUnlock(int maxSec) {
        if (!lockedNow()) {
            return true;
        }
        long t0 = System.currentTimeMillis();
        long limit = (maxSec <= 0 ? 90 : maxSec) * 1000L;
        appendLog("任务要动界面，但屏幕锁着：先亮屏，等你解锁（最多 " + (limit / 1000) + " 秒）");
        chatAdd("系统", "屏幕锁着，我先停下来等你解锁（会自己亮屏）。解开我就接着跑，不用你点别的。");
        boolean told = false;
        while (lockedNow() && System.currentTimeMillis() - t0 < limit) {
            wakeScreen();
            try {
                Thread.sleep(1500);
            } catch (Throwable t) {
                break;
            }
            if (!told && System.currentTimeMillis() - t0 > 20000) {
                told = true;
                chatAdd("系统", "还没解开。锁屏有密码的话我进不去，你解一下我立刻继续。");
            }
        }
        if (lockedNow()) {
            appendLog("等解锁超时，继续按原样执行（会失败）");
            return false;
        }
        appendLog("解锁了，继续");
        chatAdd("系统", "解锁了，接着跑。");
        return true;
    }

    boolean onMain() {
        return android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
    }

    void uiDo(Runnable r) {
        if (r == null) {
            return;
        }
        if (onMain()) {
            try {
                r.run();
            } catch (Throwable t) {
            }
            return;
        }
        try {
            runOnUiThread(r);
        } catch (Throwable t) {
        }
    }
    volatile String progKind = "";
    volatile int progA = 0;
    volatile int progB = 0;
    volatile long progAt = 0;
    ScrollView logScroll;
    String termCur = "";
    int termHistIdx = -1;
    TextView termView;
    EditText termInput;
    AlertDialog termDlgRef;
    TextView ball;
    FrameLayout ballLayer;
    FrameLayout stepLayer;
    android.app.Dialog canvasDlg;
    com.tyxy.agent.core.FlowCanvasView canvasView;
    TextView stepPill;
    View stepScrim;
    FrameLayout.LayoutParams drawerLp;
    FrameLayout.LayoutParams ballLp;
    boolean open;
    Cfg cfg;
    ValueCallback<Uri[]> chooser;
    final Handler ui = new Handler(Looper.getMainLooper());
    String lastUrl = "";
    StringBuilder logBuf = new StringBuilder();
    final ArrayList<String> logQ = new ArrayList<String>();
    volatile boolean logPumping;
    LinearLayout chatView;
    ScrollView chatScroll;
    LinearLayout msgBox;
    final ArrayList<View> msgOrder = new ArrayList<View>();
    final java.util.WeakHashMap<View, String> msgTexts = new java.util.WeakHashMap<View, String>();
    final java.util.WeakHashMap<View, Integer> msgTypes = new java.util.WeakHashMap<View, Integer>();
    TextView chatText;
    LinearLayout attachBox;
    LinearLayout quickBar;
    LinearLayout featRow;
    android.widget.HorizontalScrollView featHs;
    android.widget.HorizontalScrollView crewBar;
    LinearLayout crewBarRow;
    volatile String chatFocus = "";
    volatile String crewBarSig = "";
    volatile boolean featBusy;
    String featSig = "";
    TextView statusDot;
    android.net.Uri pendingCam;
    ArrayList<String> pending = new ArrayList<String>();
    String lastAiShown = "";
    final android.os.Handler uiH = new android.os.Handler(android.os.Looper.getMainLooper());
    static final int REQ_PICK = 7001;
    static final int REQ_CAM = 7002;
    EditText chatInput;
    EditText panelInput;
    boolean chatMode = true;

    static final int BG = 0xFF0B141A;
    static final int CARD = 0xFF111E26;
    static final int ACC = 0xFF3DDC97;
    static final int TXT = 0xFFE6F0F3;
    static final int SUB = 0xFF8FA6B2;
    static final int REQ_FILE = 3001;
    static final int REQ_VOICE = 7003;
    static final int REQ_GH_ZIP = 7010;
    static final int REQ_GH_UP = 7011;
    static final int REQ_GH_ASSET = 7012;
    EditText ghPathField;

    int dp(float v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            Crash.install(this);
        } catch (Throwable t) {
        }
        cfg = Cfg.load(this);
        try {
            Sz.prep(this);
        } catch (Throwable t) {
        }
        try {
            hookBinderUi();
        } catch (Throwable t) {
        }
        Rate.bind(this);
        Evt.init(this);
        Evt.add("app", "启动 v" + version());
        try {
            Cron.rearmAll(this);
        } catch (Throwable t) {
        }
        try {
            WebView.setWebContentsDebuggingEnabled(true);
        } catch (Throwable t) {
        }
        CUR = this;
        watchClip();
        try {
            Clips.keep(this);
        } catch (Throwable t) {
        }
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);
        setContentView(root);
        root.requestFocus();
        watchIme();

        wv = createWebView();
        root.addView(wv, new FrameLayout.LayoutParams(-1, -1));
        wv.setVisibility(View.GONE);
        root.post(new Runnable() {
            public void run() {
                try {
                    showLastCrash();
                } catch (Throwable t) {
                }
            }
        });
        try {
            NetKit.bind(getApplicationContext());
            Mcp.autoRefresh(getApplicationContext());
        } catch (Throwable t) {
        }
        if (!Care.noticeDone(this)) {
            root.postDelayed(new Runnable() {
                public void run() {
                    noticeDlg();
                }
            }, 800);
        }

        ball = new TextView(this);
        ball.setText("AI");
        ball.setTextColor(0xFF06231B);
        ball.setTextSize(13);
        ball.setGravity(Gravity.CENTER);
        ball.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(ACC);
        g.setShape(GradientDrawable.OVAL);
        ball.setBackground(g);
        ball.setElevation(dp(6));
        ball.setAlpha(0.82f);
        int bw = dp(52);
        int bx = getSharedPreferences("cfg", MODE_PRIVATE).getInt("ballx", -1);
        int by = getSharedPreferences("cfg", MODE_PRIVATE).getInt("bally", -1);
        if (bx < 0) {
            bx = getResources().getDisplayMetrics().widthPixels - bw - dp(10);
        }
        if (by < 0) {
            by = dp(96);
        }
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(bw, bw);
        blp.gravity = Gravity.TOP | Gravity.LEFT;
        blp.leftMargin = bx;
        blp.topMargin = by;
        ballLp = blp;

        webBack = new TextView(this);
        webBack.setText("⟵ 对话");
        webBack.setTextColor(0xFF06231B);
        webBack.setTextSize(12);
        webBack.setGravity(Gravity.CENTER);
        webBack.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable wbg = new GradientDrawable();
        wbg.setColor(ACC);
        wbg.setCornerRadius(dp(16));
        webBack.setBackground(wbg);
        webBack.setElevation(dp(5));
        webBack.setVisibility(View.GONE);
        webBack.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                backToChat();
            }
        });
        FrameLayout.LayoutParams wblp = new FrameLayout.LayoutParams(-2, -2);
        wblp.gravity = Gravity.TOP | Gravity.LEFT;
        wblp.topMargin = dp(96);
        wblp.leftMargin = dp(10);
        root.addView(webBack, wblp);
        webBack.bringToFront();

        panel = buildPanel();
        int ph = panelHeight();
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, ph);
        plp.gravity = Gravity.BOTTOM;
        panel.setVisibility(View.GONE);
        root.addView(panel, plp);

        chatView = buildChat();
        chatView.setBackgroundColor(BG);
        root.addView(chatView, new FrameLayout.LayoutParams(-1, -1));
        chatView.post(new Runnable() {
            public void run() {
                try {
                    ChatIO.migrate(MainActivity.this);
                } catch (Throwable t) {
                }
                restoreChat();
                webFocus(false);
                if (!handleAppIntent(getIntent())) {
                    chatView.postDelayed(new Runnable() {
                        public void run() {
                            resumeHint();
                        }
                    }, 1200);
                }
            }
        });
        chatView.setVisibility(View.VISIBLE);
        if (stepDrawer != null) {
            if (stepDrawer.getParent() != null) {
                ((android.view.ViewGroup) stepDrawer.getParent()).removeView(stepDrawer);
            }
            FrameLayout.LayoutParams dlp = drawerLp;
            if (dlp == null) {
                dlp = new FrameLayout.LayoutParams(drawerWidth(), -1);
                dlp.gravity = Gravity.RIGHT;
            }
            root.addView(stepDrawer, dlp);
            stepDrawer.setVisibility(View.GONE);
        }
        mountBall();
        try {
            panel.bringToFront();
        } catch (Throwable t) {
        }
        bolTop();

        try {
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(new rikka.shizuku.Shizuku.OnRequestPermissionResultListener() {
                public void onRequestPermissionResult(int code, int grant) {
                    boolean ok = grant == android.content.pm.PackageManager.PERMISSION_GRANTED;
                    appendLog("Shizuku 授权结果：" + (ok ? "已允许" : "被拒绝 code=" + grant));
                    chatAdd("系统", "Shizuku 授权" + (ok ? "成功，命令会走 shell 级" : "被拒绝"));
                }
            });
        } catch (Throwable t) {
            appendLog("注册 Shizuku 结果监听失败：" + t);
        }
        try {
            rikka.shizuku.Shizuku.addBinderReceivedListenerSticky(new rikka.shizuku.Shizuku.OnBinderReceivedListener() {
                public void onBinderReceived() {
                    appendLog("Shizuku binder 已连接");
                }
            });
            rikka.shizuku.Shizuku.addBinderDeadListener(new rikka.shizuku.Shizuku.OnBinderDeadListener() {
                public void onBinderDead() {
                    appendLog("Shizuku binder 断开（服务被杀或没启动）");
                }
            });
        } catch (Throwable t) {
            appendLog("注册 Shizuku binder 监听失败：" + t);
        }
        try {
            DhizukuBridge.init(this);
        } catch (Throwable t) {
        }
        try {
            Priv.boot(this);
        } catch (Throwable t) {
        }

        Agent.init(this, wv);
        String back = chatUrlSaved();
        backMissed = back.length() > 0;
        backWant = back;
        backAt = System.currentTimeMillis();
        wv.loadUrl(back.length() > 0 ? back : Site.home(this));
        if (back.length() > 0) {
            appendLog("接着上次的对话：" + back);
        }

        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    Exec.probeRoot();
                } catch (Throwable t) {
                }
                final boolean r = Exec.hasRoot();
                runOnUiThread(new Runnable() {
                    public void run() {
                        appendLog("启动完成 · " + Perm.describe(MainActivity.this));
                        appendLog(firstRunTip());
                        if (!r) {
                            appendLog("没有 root：命令以普通 shell 跑，pm/am 等系统命令会被拒");
                        }
                        if (!Screen.ready()) {
                            appendLog("无障碍没开：读屏、点击、取色用不了，点「无障碍」去开");
                        }
                        if (!Perm.allFiles(MainActivity.this)) {
                            appendLog("存储只有应用内权限：点「存储」给「所有文件访问」，否则 /sdcard 读写会失败");
                        }
                    }
                });
            }
        }, "tyxy-probe");

        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    if (fg || (Agent.I != null && Agent.I.running)) {
                        checkAlive();
                    }
                } catch (Throwable t) {
                }
                ui.postDelayed(this, 25000);
            }
        }, 25000);
    }

    String uaNow() {
        if (!onMain()) {
            String u = com.tyxy.agent.core.Wv.uaNow();
            return u != null && u.length() > 0 ? u : cfg.ua;
        }
        try {
            return wv == null ? cfg.ua : wv.getSettings().getUserAgentString();
        } catch (Throwable t) {
            return cfg.ua;
        }
    }

    String resolveUa() {
        if (cfg.ua != null && cfg.ua.length() > 0 && !Cfg.UA_AUTO.equals(cfg.ua)) {
            return cfg.ua;
        }
        return desktopify(android.webkit.WebSettings.getDefaultUserAgent(this));
    }

    static String desktopify(String ua) {
        if (ua == null) {
            return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0.0.0 Safari/537.36";
        }
        String s = ua;
        s = s.replaceAll("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)");
        s = s.replace(" Version/4.0", "");
        s = s.replace(" Mobile Safari", " Safari");
        s = s.replace("; wv", "");
        s = s.replace(" wv", "");
        return s;
    }

    WebView bw;
    FrameLayout webLayer;
    LinearLayout webBar;
    EditText webAddr;
    TextView webInfo;
    boolean webOn;
    int bwGen;
    String webUrlNow = "";
    TextView webBackBtn;
    TextView webFwdBtn;
    LinearLayout webAi;
    EditText webAsk;
    TextView webAns;
    TextView webAiTag;
    boolean webAskBusy;
    String webAnsSeen = "";
    int webAskTick;
    FrameLayout errPanel;
    TextView errMsgView;
    TextView errAddrView;

    boolean imeOn;
    public static boolean imeUserOn;

    void watchIme() {
        try {
            final View dv = getWindow().getDecorView();
            dv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                public void onGlobalLayout() {
                    try {
                        android.graphics.Rect rc = new android.graphics.Rect();
                        dv.getWindowVisibleDisplayFrame(rc);
                        int full = dv.getRootView().getHeight();
                        int shown = rc.bottom - rc.top;
                        boolean on = (full - shown) > dp(140);
                        if (on != imeOn) {
                            imeOn = on;
                            imeUserOn = on;
                        }
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    ArrayList<WebView> tabViews = new ArrayList<WebView>();
    ArrayList<String> tabUrls = new ArrayList<String>();
    ArrayList<String> tabTitles = new ArrayList<String>();
    int tabCur = 0;
    TextView webTabsBtn;

    byte[] readAll(File f) {
        byte[] b = new byte[(int) f.length()];
        try {
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int r = 0;
            while (r < b.length) {
                int n = in.read(b, r, b.length - r);
                if (n <= 0) {
                    break;
                }
                r += n;
            }
            in.close();
        } catch (Throwable t) {
            return new byte[0];
        }
        return b;
    }

    String hostKey() {
        String u = webUrlNow == null ? "" : webUrlNow;
        try {
            int i = u.indexOf("://");
            String h = i >= 0 ? u.substring(i + 3) : u;
            int sl = h.indexOf('/');
            if (sl >= 0) {
                h = h.substring(0, sl);
            }
            int c = h.indexOf(':');
            if (c >= 0) {
                h = h.substring(0, c);
            }
            h = h.toLowerCase(Locale.ROOT);
            String[] ps = h.split("\\.");
            if (ps.length >= 2) {
                return ps[ps.length - 2] + "." + ps[ps.length - 1];
            }
            return h.length() == 0 ? "any" : h;
        } catch (Throwable t) {
            return "any";
        }
    }

    public String uploadToPage(String path) {
        File f = new File(path);
        if (!f.exists() || f.length() <= 0) {
            return "文件不存在或空的：" + path;
        }
        long lim = 2L * 1024 * 1024;
        if (f.length() > lim) {
            return "文件 " + (f.length() / 1024) + "KB，超过 2MB 不塞（先切小再传）：" + path;
        }
        String info = jsRun(bw, "return Tyxy.attachInfo();", 5000);
        if (info == null) {
            return "读不到页面文件框（脚本没返回），先 <page do=\"diag\"/>";
        }
        if (info.indexOf("\"n\":0") >= 0) {
            String op1 = jsRun(bw, "return String(Tyxy.openAttach());", 6000);
            appendLog("附件入口第一级：" + op1);
            try {
                Thread.sleep(500);
            } catch (Throwable t) {
            }
            info = jsRun(bw, "return Tyxy.attachInfo();", 5000);
            if (info == null || info.indexOf("\"n\":0") >= 0) {
                String op2 = jsRun(bw, "return String(Tyxy.openAttach2());", 6000);
                appendLog("附件入口第二级（菜单项）：" + op2);
                try {
                    Thread.sleep(650);
                } catch (Throwable t2) {
                }
                info = jsRun(bw, "return Tyxy.attachInfo();", 5000);
                if (info == null || info.indexOf("\"n\":0") >= 0) {
                    return "这一页调不出文件框。一级（输入框左侧按钮）=" + (op1 == null ? "脚本没回" : op1)
                            + "，二级（弹出菜单里的「上传文件」）=" + (op2 == null ? "脚本没回" : op2)
                            + "，现状：" + info
                            + "。先 <page do=\"probechat\"/> 看页面上有哪些按钮，或手动点一次「+」看看弹出来的是什么。";
                }
                appendLog("二级点开后文件框：" + info);
            } else {
                appendLog("一级点开后文件框：" + info);
            }
        }
        byte[] b = readAll(f);
        if (b.length == 0) {
            return "读文件失败：" + path;
        }
        String b64 = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
        String nm = path.substring(path.lastIndexOf('/') + 1);
        String low = nm.toLowerCase(Locale.ROOT);
        String mime = "application/octet-stream";
        if (low.endsWith(".txt") || low.endsWith(".md") || low.endsWith(".csv") || low.endsWith(".json") || low.endsWith(".log")) {
            mime = "text/plain";
        } else if (low.endsWith(".pdf")) {
            mime = "application/pdf";
        } else if (low.endsWith(".png")) {
            mime = "image/png";
        } else if (low.endsWith(".jpg") || low.endsWith(".jpeg")) {
            mime = "image/jpeg";
        }
        int chunk = 200000;
        int total = (b64.length() + chunk - 1) / chunk;
        jsRun(bw, "return Tyxy.pushChunk(0,0,'');", 4000);
        for (int i = 0; i < total; i++) {
            int end = Math.min(b64.length(), (i + 1) * chunk);
            String part = b64.substring(i * chunk, end);
            String pr = jsRun(bw, "return Tyxy.pushChunk(" + i + "," + total + "," + jsLit(part) + ");", 6000);
            if (pr == null) {
                return "传第 " + (i + 1) + "/" + total + " 块时脚本没返回，重试一次 upload";
            }
        }
        String r = jsRun(bw, "return String(Tyxy.finishAttach(" + jsLit(nm) + "," + jsLit(mime) + "));", 10000);
        String st = jsRun(bw, "return JSON.stringify(window.__tyxyAttach||{});", 4000);
        if (r != null && r.indexOf("true") >= 0) {
            String cnt = jsRun(bw, "return String(Tyxy.attachCount());", 4000);
            return "已把 " + nm + "（" + (b.length / 1024) + "KB）塞进页面文件框，状态：" + st
                    + "，页面上附件块 " + cnt + " 个。确认出现附件卡片后 <page do=\"send\"/> 发出去；"
                    + "要是没出现，就先 <page do=\"js\" js=\"return Tyxy.attachInfo();\"/> 看文件框还在不在，再试一次 upload。";
        }
        return "塞不进去：" + st + "（换个站或先点开附件入口再试；小图/小 txt 一般能过）";
    }

    boolean condHit(String v, String op, String val) {
        if (v == null) {
            return false;
        }
        if (op.equals("等于") || op.equals("==") || op.equals("eq")) {
            return v.equals(val);
        }
        if (op.equals("不等") || op.equals("!=") || op.equals("ne")) {
            return !v.equals(val);
        }
        if (op.equals("包含") || op.equals("has") || op.equals("like")) {
            return v.indexOf(val) >= 0;
        }
        if (op.equals("不含")) {
            return v.indexOf(val) < 0;
        }
        if (op.equals("非空") || op.equals("exists")) {
            return v.length() > 0 && !v.equals("null") && !v.equals("<undefined>") && !v.startsWith("<无");
        }
        if (op.equals("空")) {
            return v.length() == 0 || v.equals("null") || v.equals("<undefined>");
        }
        if (op.equals("大于") || op.equals(">")) {
            try {
                return Double.parseDouble(v.trim()) > Double.parseDouble(val.trim());
            } catch (Throwable t) {
                return false;
            }
        }
        if (op.equals("小于") || op.equals("<")) {
            try {
                return Double.parseDouble(v.trim()) < Double.parseDouble(val.trim());
            } catch (Throwable t) {
                return false;
            }
        }
        return v.equals(val);
    }

    volatile int jsBusy = 0;

    String jsRun(WebView v, String body, int waitMs) {
        if (v == null || body == null || body.trim().length() == 0) {
            return null;
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return null;
        }
        String nonce = "n" + Long.toString(System.nanoTime(), 36);
        String code = "(function(){try{var __x=(function(){" + body + "\n}).call(window);"
                + "var __s;try{__s=JSON.stringify(__x)}catch(__q){__s=String(__x)}"
                + "if(__s===undefined){__s='<undefined>'}"
                + "return JSON.stringify({n:'" + nonce + "',v:__s})"
                + "}catch(e){return JSON.stringify({n:'" + nonce + "',e:String(e)})}})()";
        jsBusy++;
        try {
        for (int k = 0; k < 2; k++) {
            String raw = readJsFrom(v, code, waitMs);
            if (raw == null) {
                continue;
            }
            String json = Agent.unquote(raw);
            if (json == null || json.length() == 0 || json.indexOf(nonce) < 0) {
                continue;
            }
            try {
                org.json.JSONObject o = new org.json.JSONObject(json);
                if (o.has("e")) {
                    return "err:" + o.optString("e");
                }
                return o.optString("v");
            } catch (Throwable t) {
            }
        }
        return null;
        } finally {
            jsBusy--;
        }
    }

    int tabIndex(WebView v) {
        if (v == null) {
            return -1;
        }
        for (int i = 0; i < tabViews.size(); i++) {
            if (tabViews.get(i) == v) {
                return i;
            }
        }
        return -1;
    }

    WebView tabAt(int i) {
        if (i < 0 || i >= tabViews.size()) {
            return null;
        }
        return tabViews.get(i);
    }

    String tabMeta(int i, boolean title) {
        ArrayList<String> a = title ? tabTitles : tabUrls;
        if (i < 0 || i >= a.size()) {
            return "";
        }
        String v = a.get(i);
        return v == null ? "" : v;
    }

    void tabMetaSet(int i, String v, boolean title) {
        ArrayList<String> a = title ? tabTitles : tabUrls;
        while (a.size() <= i) {
            a.add("");
        }
        if (i >= 0) {
            a.set(i, v == null ? "" : v);
        }
    }

    String tabTag() {
        int n = tabViews.size();
        if (n <= 1) {
            return "";
        }
        return "[窗口 " + (tabCur + 1) + "/" + n + "] ";
    }

    void webTabsLabel() {
        if (webTabsBtn == null) {
            return;
        }
        int n = tabViews.size();
        webTabsBtn.setText(n > 1 ? ("▤" + n) : "▤");
    }

    void tabShow(int i) {
        WebView v = tabAt(i);
        if (v == null) {
            return;
        }
        tabCur = i;
        for (int k = 0; k < tabViews.size(); k++) {
            tabViews.get(k).setVisibility(k == i ? View.VISIBLE : View.GONE);
        }
        bw = v;
        hideErrPanel();
        String u = v.getUrl();
        webUrlNow = u == null ? "" : u;
        if (webAddr != null) {
            webAddr.setText(webUrlNow);
        }
        if (webInfo != null) {
            String tt = tabMeta(i, true);
            webInfo.setText(tt.length() > 0 ? (tt.length() > 24 ? tt.substring(0, 24) : tt) : shortUrl(webUrlNow));
        }
        webNavUpdate();
        webTabsLabel();
        applyAiBar();
        injectWebJs(v);
    }

    WebView tabNew(String url, boolean show) {
        if (webLayer == null) {
            buildWebLayer();
        }
        WebView v = createBrowserWebView();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.topMargin = webBar == null ? dp(58) : Math.max(webBar.getHeight(), dp(58));
        lp.bottomMargin = dp(46);
        webLayer.addView(v, 0, lp);
        v.setVisibility(View.GONE);
        tabViews.add(v);
        tabUrls.add("");
        tabTitles.add("");
        int idx = tabViews.size() - 1;
        if (url != null && url.length() > 0) {
            try {
                v.loadUrl(url);
            } catch (Throwable t) {
            }
        }
        if (show) {
            tabShow(idx);
        }
        applyAiBar();
        webTabsLabel();
        appendLog("新开窗口 " + tabViews.size() + "：" + shortUrl(url));
        return v;
    }

    void tabClose(int i) {
        WebView v = tabAt(i);
        if (v == null) {
            return;
        }
        try {
            webLayer.removeView(v);
            v.destroy();
        } catch (Throwable t) {
        }
        tabViews.remove(i);
        if (i < tabUrls.size()) {
            tabUrls.remove(i);
        }
        if (i < tabTitles.size()) {
            tabTitles.remove(i);
        }
        if (tabViews.isEmpty()) {
            tabNew("about:blank", true);
            return;
        }
        if (tabCur >= tabViews.size()) {
            tabCur = tabViews.size() - 1;
        }
        if (i < tabCur) {
            tabCur--;
        }
        if (tabCur < 0) {
            tabCur = 0;
        }
        tabShow(tabCur);
        webTabsLabel();
    }

    void webTabsDlg() {
        final int n = tabViews.size();
        final int tc = tabCur;
        final String[] items = new String[n + 3];
        for (int i = 0; i < n; i++) {
            String t0 = tabMeta(i, true);
            String u0 = tabMeta(i, false);
            if (t0.length() == 0) {
                t0 = shortUrl(u0);
            }
            if (t0.length() > 24) {
                t0 = t0.substring(0, 24) + "…";
            }
            items[i] = (i == tc ? "● " : "○ ") + (i + 1) + "  " + (t0.length() == 0 ? "空白页" : t0) + "  " + shortUrl(u0);
        }
        items[n] = "＋ 新窗口";
        items[n + 1] = "关掉当前窗口";
        items[n + 2] = "关掉其它窗口";
        Sheet.list(this, "窗口（" + n + " 个）", "点一个切过去；现在在第 " + (tc + 1) + " 个。长按顶栏的「▤」也能直接开新窗口", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w >= 0 && w < n) {
                            tabShow(w);
                        } else if (w == n) {
                            tabNew("https://www.bing.com/", true);
                        } else if (w == n + 1) {
                            tabClose(tabCur);
                        } else if (w == n + 2) {
                            WebView keep = tabAt(tabCur);
                            for (int i = tabViews.size() - 1; i >= 0; i--) {
                                if (tabViews.get(i) != keep) {
                                    tabClose(i);
                                }
                            }
                            tabShow(tabViews.indexOf(keep));
                        }
                    }
                });
    }

    String readJsFrom(final WebView v, String code, int waitMs) {
        if (v == null || code == null || code.length() == 0) {
            return null;
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return null;
        }
        final Object lock = new Object();
        final String[] box = new String[1];
        v.post(new Runnable() {
            public void run() {
                try {
                    v.evaluateJavascript(code, new ValueCallback<String>() {
                        public void onReceiveValue(String val) {
                            box[0] = val;
                            synchronized (lock) {
                                lock.notifyAll();
                            }
                        }
                    });
                } catch (Throwable t) {
                    synchronized (lock) {
                        lock.notifyAll();
                    }
                }
            }
        });
        synchronized (lock) {
            try {
                lock.wait(waitMs < 900 ? 900 : waitMs);
            } catch (Throwable t) {
            }
        }
        return box[0];
    }

    void onWebReply(String t) {
        if (t == null || t.trim().length() == 0) {
            return;
        }
        appendLog("浏览页内容有变化（不投喂执行，免得和对话站点抢）："
                + (t.length() > 50 ? t.substring(0, 50) : t));
    }

    WebView createBrowserWebView() {
        WebView v = new WebView(this);
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(webUaStr());
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setSupportMultipleWindows(false);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(v, true);
        v.addJavascriptInterface(new Bridge("web"), "TyxyAgent");
        hookDownload(v);
        v.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return false;
            }

            public void onPageStarted(WebView view, String url, android.graphics.Bitmap fav) {
                int ti = tabIndex(view);
                if (ti >= 0) {
                    tabMetaSet(ti, url, false);
                }
                hideErrPanel();
                try {
                    view.evaluateJavascript(com.tyxy.agent.core.Box.jsOf(MainActivity.this), null);
                } catch (Throwable t9) {
                }
                if (view != bw) {
                    return;
                }
                webUrlNow = url == null ? "" : url;
                if (webInfo != null) {
                    webInfo.setText("加载中…");
                }
            }

            public void onPageFinished(WebView view, String url) {
                int ti = tabIndex(view);
                if (ti >= 0) {
                    tabMetaSet(ti, url, false);
                }
                if (view == bw) {
                    webUrlNow = url == null ? "" : url;
                    if (webInfo != null) {
                        String tt = ti >= 0 ? tabMeta(ti, true) : "";
                        webInfo.setText(tt.length() > 0 ? (tt.length() > 24 ? tt.substring(0, 24) : tt) : shortUrl(url));
                    }
                    if (webAddr != null && !webAddr.isFocused()) {
                        webAddr.setText(url == null ? "" : url);
                    }
                    webNavUpdate();
                    webHisPush(url);
                }
                injectWebJs(view);
            }

            public void onReceivedError(WebView view, android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request != null && !request.isForMainFrame()) {
                    appendLog("子资源失败：" + (request.getUrl() == null ? "" : request.getUrl()));
                    return;
                }
                int code = error == null ? -1 : error.getErrorCode();
                String desc = error == null ? "" : String.valueOf(error.getDescription());
                String url = request == null ? "" : String.valueOf(request.getUrl());
                onReceivedError(view, code, desc, url);
            }

            public void onReceivedError(WebView view, int code, String desc, String failing) {
                if (webInfo != null) {
                    webInfo.setText("加载失败：" + desc);
                }
                appendLog("浏览页加载失败：" + code + " " + desc + " " + failing);
                showErrPanel(desc, failing);
            }

            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                final int ti = tabIndex(view);
                appendLog("窗口 " + (ti + 1) + " 的渲染进程没了，关掉它，别的窗口不受影响");
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (ti >= 0 && tabViews.size() > 1) {
                            tabClose(ti);
                        } else {
                            rebuildBrowser(++bwGen);
                        }
                    }
                });
                return true;
            }
        });
        v.setWebChromeClient(new WebChromeClient() {
            public void onReceivedTitle(WebView view, String title) {
                int ti = tabIndex(view);
                if (ti >= 0 && title != null && title.length() > 0) {
                    tabMetaSet(ti, title, true);
                }
                if (view == bw && webInfo != null && title != null && title.length() > 0) {
                    webInfo.setText(title.length() > 24 ? title.substring(0, 24) : title);
                }
            }

            public void onProgressChanged(WebView view, int p) {
                if (webInfo != null && p < 100) {
                    webInfo.setText("加载中…" + p + "%");
                }
            }
        });
        return v;
    }

    void rebuildBrowser(int g) {
        if (g != bwGen) {
            return;
        }
        if (webLayer == null) {
            return;
        }
        String keep = webUrlNow;
        try {
            if (bw != null) {
                webLayer.removeView(bw);
                bw.destroy();
            }
        } catch (Throwable t) {
        }
        bw = createBrowserWebView();
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(-1, -1);
        nlp.topMargin = webBar == null ? dp(58) : Math.max(webBar.getHeight(), dp(58));
        nlp.bottomMargin = dp(46);
        webLayer.addView(bw, 0, nlp);
        if (keep.length() > 4) {
            bw.loadUrl(keep);
        }
    }

    String preText(String raw) {
        StringBuilder b = new StringBuilder();
        try {
            String js = raw.trim();
            if (js.startsWith("\"")) {
                js = Agent.unquote(js);
            }
            org.json.JSONObject o = new org.json.JSONObject(js);
            int box = o.optInt("box", -1);
            int chip = o.optInt("chip", 0);
            int quota = o.optInt("quota", -1);
            String quotaText = o.optString("quotaText", "");
            int gen = o.optInt("gen", 0);
            int send = o.optInt("send", 0);
            int user = o.optInt("user", 0);
            String conv = o.optString("conv", "");
            String block = o.optString("block", "");
            int files = o.optInt("files", 8);
            int max = o.optInt("max", 16000);
            String addr = o.optString("addr", "");
            b.append("地址：").append(addr).append("\n");
            b.append("输入框：").append(box < 0 ? "没有" : box + " 字").append("　附件：").append(chip).append(" 个");
            if (files > 0) {
                b.append("（这站最多挂 ").append(files).append(" 个）");
            }
            b.append("\n");
            b.append("发送键：").append(send == 1 ? "可点" : "不可点").append("　生成中：").append(gen == 1 ? "是" : "否").append("\n");
            b.append("对话里已有你的消息：").append(user).append(" 条");
            if (conv.length() > 0) {
                b.append("　会话标识：").append(conv);
            }
            b.append("\n");
            if (quota >= 0) {
                b.append("免费额度：还剩 ").append(quota).append(" 条").append(quotaText.length() > 0 ? "（" + quotaText + "）" : "").append("\n");
            }
            b.append("单条建议：≤").append(max).append(" 字").append(box > max ? "（现在超了，会自动切片或分片）" : "").append("\n");
            b.append("\n结论：");
            if (block.length() > 0) {
                b.append("现在发不出去——").append(block).append("。先处理这个，别硬发。");
            } else if (box < 0) {
                b.append("这一页没有输入框，先 <page do=\"enter\"/> 下钻或 <page do=\"recover\"/>。");
            } else if (gen == 1) {
                b.append("正在生成回复，等它结束再发，别打断。");
            } else if (quota == 0) {
                b.append("免费额度用完了，换站或等恢复。");
            } else if (box == 0 && chip == 0) {
                b.append("输入框是空的（这是正常的空态）。把要发的字写进去就能发。");
            } else if (send == 0) {
                b.append("框里有字但发送键不可点——可能这站要等输入事件落定，或发送键藏在别处。先发一条短的试试，不行用 <page do=\"probechat\"/> 看按钮。");
            } else {
                b.append("可以发。直接发就行。");
            }
        } catch (Throwable t) {
            return "预检结果解析失败：" + t + "\n原文：" + (raw != null && raw.length() > 300 ? raw.substring(0, 300) : raw);
        }
        return b.toString();
    }

    String shortUrl(String u) {
        if (u == null) {
            return "";
        }
        String t = u.replace("https://", "").replace("http://", "");
        return t.length() > 40 ? t.substring(0, 40) : t;
    }

    void buildWebLayer() {
        if (webLayer != null) {
            return;
        }
        webLayer = new FrameLayout(this);
        webLayer.setBackgroundColor(BG);
        webLayer.setClickable(true);
        webLayer.setElevation(dp(12));
        webBar = new LinearLayout(this);
        webBar.setOrientation(LinearLayout.VERTICAL);
        webBar.setBackgroundColor(0xFF121A20);
        webBar.setPadding(dp(6), dp(6), dp(6), dp(4));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView close = webBtn("×", 34);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setWebLayer(false);
            }
        });
        webBackBtn = webBtn("◀", 30);
        webBackBtn.setTextColor(0x55CFE9DF);
        webBackBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (bw != null && bw.canGoBack()) {
                        bw.goBack();
                    } else {
                        setWebLayer(false);
                    }
                } catch (Throwable t) {
                }
            }
        });
        webBackBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                webHisDlg();
                return true;
            }
        });
        webFwdBtn = webBtn("▶", 30);
        webFwdBtn.setTextColor(0x55CFE9DF);
        webFwdBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (bw != null && bw.canGoForward()) {
                        bw.goForward();
                    }
                } catch (Throwable t) {
                }
            }
        });
        webAddr = new EditText(this);
        webAddr.setSingleLine(true);
        webAddr.setTextSize(13);
        webAddr.setTextColor(0xFFE6F2EC);
        webAddr.setHintTextColor(0xFF6F8794);
        webAddr.setHint("输入网址，或直接打关键词搜索");
        webAddr.setBackgroundColor(0xFF0A1218);
        webAddr.setPadding(dp(8), dp(4), dp(8), dp(4));
        webAddr.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        webAddr.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                webNav(webAddr.getText().toString());
                return true;
            }
        });
        webAddr.setFocusable(true);
        webAddr.setFocusableInTouchMode(true);
        webAddr.setCursorVisible(true);
        webAddr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (bw != null) {
                        bw.clearFocus();
                    }
                    webAddr.requestFocus();
                    String t0 = webAddr.getText().toString();
                    webAddr.setSelection(0, t0.length());
                } catch (Throwable t) {
                }
                showIme(webAddr);
            }
        });
        webAddr.setOnLongClickListener(new android.view.View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                String u = webUrlNow.length() > 0 ? webUrlNow : webAddr.getText().toString();
                copy(u);
                toastMsg("地址已复制");
                return true;
            }
        });
        TextView go = webBtn("⟳", 30);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (bw != null) {
                        bw.reload();
                    }
                } catch (Throwable t) {
                }
            }
        });
        go.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                try {
                    if (bw != null) {
                        bw.stopLoading();
                        toastMsg("已停止加载");
                    }
                } catch (Throwable t) {
                }
                return true;
            }
        });
        TextView more = webBtn("⋯", 30);
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webMenu();
            }
        });

        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, dp(38));
        mlp.weight = 1;
        row.addView(close, new LinearLayout.LayoutParams(dp(34), dp(38)));
        row.addView(webBackBtn, new LinearLayout.LayoutParams(dp(30), dp(38)));
        row.addView(webFwdBtn, new LinearLayout.LayoutParams(dp(30), dp(38)));
        row.addView(webAddr, mlp);
        row.addView(go, new LinearLayout.LayoutParams(dp(30), dp(38)));
        row.addView(more, new LinearLayout.LayoutParams(dp(30), dp(38)));

        webInfo = new TextView(this);
        webInfo.setTextColor(SUB);
        webInfo.setTextSize(11);
        webInfo.setSingleLine(true);
        webInfo.setPadding(dp(6), dp(2), dp(6), 0);
        webInfo.setText("AI 浏览器 · 和对话站点同时开着；点这行看「点不动」诊断");

        webTabsBtn = webBtn("▤", 30);
        webTabsBtn.setTextSize(13);
        webTabsBtn.setTextColor(0xFFCFE9DF);
        webTabsBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webTabsDlg();
            }
        });
        webTabsBtn.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                tabNew("https://www.bing.com/", true);
                return true;
            }
        });
        row.addView(webTabsBtn, new LinearLayout.LayoutParams(dp(30), dp(38)));

        webInfo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webTouchDlg();
            }
        });
        webBar.addView(row, new LinearLayout.LayoutParams(-1, dp(38)));
        webBar.addView(webInfo, new LinearLayout.LayoutParams(-1, -2));

        webBar.setClickable(true);
        webLayer.addView(webBar, new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP));
        bw = createBrowserWebView();
        final FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -1);
        blp.topMargin = dp(58);
        blp.bottomMargin = dp(46);
        webLayer.addView(bw, 0, blp);
        webBar.post(new Runnable() {
            public void run() {
                try {
                    int h0 = webBar.getHeight();
                    if (h0 > 0 && blp.topMargin != h0 && bw != null) {
                        blp.topMargin = h0;
                        bw.setLayoutParams(blp);
                    }
                } catch (Throwable t) {
                }
            }
        });

        webAi = new LinearLayout(this);
        webAi.setOrientation(LinearLayout.HORIZONTAL);
        webAi.setGravity(android.view.Gravity.CENTER_VERTICAL);
        webAi.setBackgroundColor(0xFF0D161C);
        webAi.setPadding(dp(6), dp(4), dp(6), dp(4));
        webAiTag = webBtn("AI", 32);
        webAiTag.setTextSize(13);
        webAiTag.setTextColor(0xFF06231B);
        GradientDrawable tagBg = new GradientDrawable();
        tagBg.setColor(ACC);
        tagBg.setCornerRadius(dp(8));
        webAiTag.setBackground(tagBg);
        webAiTag.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webAiMenu();
            }
        });
        webAsk = new EditText(this);
        webAsk.setSingleLine(true);
        webAsk.setTextSize(13);
        webAsk.setTextColor(0xFFE6F2EC);
        webAsk.setHintTextColor(0xFF6F8794);
        webAsk.setHint("让 AI 看这一页：总结 / 翻译 / 找入口 / 帮我点");
        webAsk.setBackgroundColor(0xFF0A1218);
        webAsk.setPadding(dp(8), dp(4), dp(8), dp(4));
        webAsk.setTextSize(12.5f);
        webAsk.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        webAsk.setFocusable(true);
        webAsk.setFocusableInTouchMode(true);
        webAsk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (bw != null) {
                        bw.clearFocus();
                    }
                    webAsk.requestFocus();
                } catch (Throwable t) {
                }
                showIme(webAsk);
            }
        });
        webAsk.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                webAiSend();
                return true;
            }
        });
        TextView wsend = webBtn("发", 34);
        wsend.setTextSize(14);
        wsend.setTextColor(ACC);
        wsend.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webAiSend();
            }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, dp(36));
        wlp.weight = 1;
        wlp.leftMargin = dp(6);
        webAi.addView(webAiTag, new LinearLayout.LayoutParams(dp(32), dp(32)));
        webAi.addView(webAsk, wlp);
        webAi.addView(wsend, new LinearLayout.LayoutParams(dp(34), dp(36)));
        webAi.setClickable(true);
        FrameLayout.LayoutParams ailp = new FrameLayout.LayoutParams(-1, dp(46));
        ailp.gravity = android.view.Gravity.BOTTOM;
        webLayer.addView(webAi, ailp);

        webAns = new TextView(this);
        webAns.setTextSize(12);
        webAns.setTextColor(0xFFE6F2EC);
        GradientDrawable ansBg = new GradientDrawable();
        ansBg.setColor(0xF00A1218);
        ansBg.setCornerRadius(dp(10));
        ansBg.setStroke(dp(1), 0x6633D6A0);
        webAns.setBackground(ansBg);
        webAns.setPadding(dp(10), dp(7), dp(10), dp(7));
        webAns.setMaxLines(4);
        webAns.setEllipsize(android.text.TextUtils.TruncateAt.END);
        webAns.setVisibility(View.GONE);
        webAns.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String s0 = webAns.getText().toString();
                if (s0.length() > 0) {
                    Sheet.info(MainActivity.this, "AI 回话", s0);
                }
            }
        });
        FrameLayout.LayoutParams wsl = new FrameLayout.LayoutParams(-1, -2);
        wsl.gravity = android.view.Gravity.BOTTOM;
        wsl.bottomMargin = dp(48);
        wsl.leftMargin = dp(6);
        wsl.rightMargin = dp(6);
        webLayer.addView(webAns, wsl);

        buildErrPanel();

        tabViews.clear();
        tabUrls.clear();
        tabTitles.clear();
        tabViews.add(bw);
        tabUrls.add("");
        tabTitles.add("");
        tabCur = 0;
        webTabsLabel();
        webLayer.setFocusableInTouchMode(true);
        webLayer.setVisibility(View.GONE);
        root.addView(webLayer, new FrameLayout.LayoutParams(-1, -1));
    }

    void buildErrPanel() {
        errPanel = new FrameLayout(this);
        errPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(-1, -1);
        ep.topMargin = dp(58);
        ep.bottomMargin = dp(46);

        LinearLayout card = Style.card(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = Style.label(this, "页面打不开", 15f, Style.TXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title, Style.lp(-1, -2, 0, 0, 0, dp(6)));

        errMsgView = Style.label(this, "", 12.5f, Style.SUB);
        errMsgView.setLineSpacing(dp(2), 1f);
        card.addView(errMsgView, Style.lp(-1, -2, 0, 0, 0, dp(6)));

        errAddrView = Style.label(this, "", 11f, Style.SUB);
        errAddrView.setSingleLine(true);
        errAddrView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        card.addView(errAddrView, Style.lp(-1, -2, 0, 0, 0, dp(12)));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        TextView retry = Style.button(this, "重试", true);
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hideErrPanel();
                try {
                    if (bw != null) {
                        bw.reload();
                    }
                } catch (Throwable t) {
                }
            }
        });
        TextView back = Style.button(this, "返回对话", false);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setWebLayer(false);
            }
        });
        bar.addView(retry, Style.lpw(0, -2, 0, 0, dp(8), 0, 1f));
        bar.addView(back, Style.lpw(0, -2, 0, 0, 0, 0, 1f));
        card.addView(bar, Style.lp(-1, -2, 0, 0, 0, 0));

        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, android.view.Gravity.CENTER);
        cp.leftMargin = dp(24);
        cp.rightMargin = dp(24);
        errPanel.addView(card, cp);
        webLayer.addView(errPanel, ep);
        webLayer.bringChildToFront(errPanel);
    }

    void showErrPanel(String desc, String url) {
        if (errPanel == null) {
            return;
        }
        if (errMsgView != null) {
            errMsgView.setText(desc == null || desc.trim().length() == 0 ? "加载失败，可能是网络不通、站点被拦或内核兼容问题。" : desc);
        }
        if (errAddrView != null) {
            errAddrView.setText(url == null ? "" : url);
        }
        errPanel.setVisibility(View.VISIBLE);
        errPanel.bringToFront();
    }

    void hideErrPanel() {
        if (errPanel != null) {
            errPanel.setVisibility(View.GONE);
        }
    }

    void showIme(final View v) {
        if (v == null) {
            return;
        }
        v.postDelayed(new Runnable() {
            public void run() {
                try {
                    android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (im != null) {
                        im.showSoftInput(v, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    }
                } catch (Throwable t) {
                }
            }
        }, 80L);
    }

    TextView webBtn(String txt, int w) {
        TextView t = new TextView(this);
        t.setText(txt);
        t.setTextColor(0xFFCFE9DF);
        t.setTextSize(17);
        t.setGravity(android.view.Gravity.CENTER);
        return t;
    }

    void setWebLayer(boolean on) {
        buildWebLayer();
        webOn = on;
        webLayer.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) {
            try {
                if (webLayer.getParent() == root) {
                    fixStack();
                    root.bringChildToFront(webLayer);
                }
                if (ballLayer != null && ballLayer.getParent() == root) {
                    root.bringChildToFront(ballLayer);
                }
                if (stepLayer != null && stepLayer.getParent() == root) {
                    root.bringChildToFront(stepLayer);
                }
                if (panel != null && panel.getVisibility() == View.VISIBLE && panel.getParent() == root) {
                    root.bringChildToFront(panel);
                }
                if (webBack != null && webBack.getVisibility() == View.VISIBLE && webBack.getParent() == root) {
                    root.bringChildToFront(webBack);
                }
            } catch (Throwable t) {
            }
            try {
                webLayer.requestFocus();
            } catch (Throwable t) {
            }
        }
        appendLog(on ? "打开浏览页（独立于对话站点）" : "收起浏览页，页面留在后台");
        if (on && webUrlNow.length() == 0 && bw != null) {
            webInfo.setText("还没有地址。点上面地址栏输入网址，或点「⋯」");
        }
        if (on) {
            webLayer.postDelayed(new Runnable() {
                public void run() {
                    try {
                        float ce = chatView == null ? 0f : chatView.getElevation();
                        if (webLayer.getElevation() <= ce) {
                            webLayer.setElevation(ce + dp(4));
                        }
                        if (webLayer.getParent() == root) {
                            root.bringChildToFront(webLayer);
                            if (ballLayer != null && ballLayer.getParent() == root) {
                                root.bringChildToFront(ballLayer);
                            }
                        }
                        if (!webLayer.isShown()) {
                            appendLog("浏览页没显示出来，已强制提到最前（若还是看不到，点「⋯」→ 体检这一页）");
                        }
                    } catch (Throwable t) {
                    }
                }
            }, 320L);
        }
    }

    void openBrowser(String url, boolean show) {
        String u = url == null ? "" : url.trim();
        if (u.length() == 0) {
            u = "about:blank";
        }
        final String fu = u;
        final boolean fs = show;
        runOnUiThread(new Runnable() {
            public void run() {
                buildWebLayer();
                if (fs) {
                    setWebLayer(true);
                }
                try {
                    if (fu.indexOf("://") < 0 && !fu.startsWith("about:")) {
                        bw.loadUrl("https://" + fu);
                    } else {
                        bw.loadUrl(fu);
                    }
                } catch (Throwable t) {
                    appendLog("浏览页打开失败：" + t);
                }
            }
        });
    }

    void webNav(String raw) {
        String q = raw == null ? "" : raw.trim();
        if (q.length() == 0) {
            return;
        }
        if (q.indexOf("://") < 0) {
            boolean likeUrl = q.indexOf('.') > 0 && q.indexOf(' ') < 0;
            q = likeUrl ? ("https://" + q) : ("https://www.bing.com/search?q=" + android.net.Uri.encode(q));
        }
        try {
            bw.loadUrl(q);
        } catch (Throwable t) {
            appendLog("地址栏打开失败：" + t);
        }
    }

    void webAskUrl() {
        final EditText et = new EditText(this);
        et.setHint("网址，或直接打关键词");
        et.setSingleLine(true);
        et.setTextColor(0xFFE6F2EC);
        et.setHintTextColor(0xFF6F8794);
        new android.app.AlertDialog.Builder(this)
                .setTitle("打开 AI 浏览器")
                .setMessage("这一页和对话站点同时开着，互不影响。开好以后可以让 AI 读它、点它、翻它。")
                .setView(et)
                .setPositiveButton("打开", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String q = et.getText().toString().trim();
                        if (q.length() == 0) {
                            return;
                        }
                        if (q.indexOf("://") < 0) {
                            boolean likeUrl = q.indexOf('.') > 0 && q.indexOf(' ') < 0;
                            q = likeUrl ? ("https://" + q) : ("https://www.bing.com/search?q=" + android.net.Uri.encode(q));
                        }
                        openBrowser(q, true);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void webFindDlg() {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setHint("要找的词");
        et.setTextColor(TXT);
        et.setHintTextColor(SUB);
        new android.app.AlertDialog.Builder(this)
                .setTitle("页内查找")
                .setView(et)
                .setPositiveButton("找", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String kw = et.getText().toString().trim();
                        if (kw.length() == 0 || bw == null) {
                            return;
                        }
                        webAnsShow("找「" + kw + "」…");
                        final String fk = kw;
                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                            public void run() {
                                String r = Agent.unquote(readJsFrom(bw,
                                        "(function(){try{var r=window.find(" + jsLit(fk) + ");"
                                                + "if(r){return '找到了，已跳到那一处'}"
                                                + "var b=document.body?document.body.innerText:'';"
                                                + "if(String(b).indexOf(" + jsLit(fk) + ")>=0){return '页里有这个词，但定位不到可视处（可能在折叠区）'}"
                                                + "return '这一页没有:'+" + jsLit(fk)
                                                + "}catch(e){return 'err:'+e}})()", 9000));
                                final String rr = r == null ? "找不了（脚本没挂上？先点「重新挂脚本」）" : r;
                                runOnUiThread(new Runnable() {
                                    public void run() {
                                        webAnsShow(rr);
                                    }
                                });
                            }
                        }, "tyxy-webfind");
                    }
                })
                .setNegativeButton("关", null)
                .show();
    }

    void webSaveText() {
        if (bw == null) {
            toastMsg("浏览页还没建起来");
            return;
        }
        webAnsShow("正在取正文准备保存…");
        final String u0 = webUrlNow;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String t0 = Agent.unquote(readJsFrom(bw,
                        "(function(){try{return Tyxy.pageText(20000)}catch(e){return 'err:'+e}})()", 12000));
                final String t = t0 == null ? "" : t0;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (t.length() < 20) {
                            webAnsShow("正文太短或读不到，先「重新挂脚本」再试");
                            return;
                        }
                        String head = "来源：" + u0 + "\n取于：" + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(new java.util.Date()) + "\n\n";
                        saveText("webtext", head + t);
                        webAnsShow("正文已准备保存（" + t.length() + " 字）");
                        webNote("正文存成 txt（" + t.length() + " 字）");
                    }
                });
            }
        }, "tyxy-websave");
    }

    void webHisDlg() {
        final String raw = Cfg.webHis(this);
        final java.util.ArrayList<String> us = new java.util.ArrayList<String>();
        java.util.ArrayList<String> show = new java.util.ArrayList<String>();
        String[] ln = raw.split("\n");
        for (int i = 0; i < ln.length && us.size() < 40; i++) {
            if (ln[i] == null) {
                continue;
            }
            int p1 = ln[i].indexOf('|');
            if (p1 < 0) {
                continue;
            }
            String uu = ln[i].substring(p1 + 1).trim();
            if (uu.length() < 8) {
                continue;
            }
            us.add(uu);
            show.add(shortUrl(uu) + "\n" + (uu.length() > 70 ? uu.substring(0, 70) + "…" : uu));
        }
        if (us.size() == 0) {
            toastMsg("还没走过页面。开几个网页就会记下来");
            return;
        }
        show.add("清空历史");
        Sheet.list(this, "浏览页历史", "最近 " + us.size() + " 条，点一条直接打开", show.toArray(new String[0]),
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == us.size()) {
                            Cfg.webHisSet(MainActivity.this, "");
                            toastMsg("历史已清空");
                            return;
                        }
                        if (w < 0 || w >= us.size()) {
                            return;
                        }
                        String u = us.get(w);
                        setWebLayer(true);
                        webNav(u);
                    }
                });
    }

    void webDiagDlg() {
        String[] items = new String[]{
                "全项诊断（一次看全，带复制）",
                "只验脚本（挂没挂上）",
                "页面读数（标题/正文/入口）",
                "阅读模式（只留正文，盖在页面上）",
                "切换手机版 / 电脑版",
                "重新挂脚本",
                "打开历史记录",
                "用系统浏览器打开"
        };
        Sheet.list(this, "浏览器诊断", "现在：" + shortUrl(webUrlNow), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    webDiagFull();
                } else if (w == 1) {
                    webSelfTest();
                } else if (w == 2) {
                    webReadDlg();
                } else if (w == 3) {
                    webClean();
                } else if (w == 4) {
                    webUaSwitch();
                } else if (w == 5) {
                    if (bw == null) {
                        toastMsg("浏览页还没建起来");
                        return;
                    }
                    injectWebJs();
                    toastMsg("已重新下发，稍等两秒再体检");
                } else if (w == 6) {
                    webHisDlg();
                } else if (w == 7) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(webUrlNow)));
                    } catch (Throwable t) {
                        toastMsg("没有可用的浏览器");
                    }
                }
            }
        });
    }

    String webDiagBuild() {
        StringBuilder sb = new StringBuilder();
        if (bw == null) {
            return "浏览页还没建起来：先 page do=\"open\" url=\"https://...\"";
        }
        String uaName = "mobile".equals(Cfg.webUa(this)) ? "手机版" : "电脑版";
        String u = webUrlNow;
                sb.append("地址：").append(u).append("\n");
                sb.append("UA：").append(uaName).append("\n");
                try {
                    sb.append("进度：").append(bw.getProgress()).append("%");
                    sb.append(" · 可后退：").append(bw.canGoBack() ? "是" : "否");
                    sb.append(" · 可前进：").append(bw.canGoForward() ? "是" : "否").append("\n");
                } catch (Throwable t) {
                }
                String probe = " (function(){try{var o={};o.tyxy=(typeof window.Tyxy==='object');"
                        + "o.mini=(window.__tyxyWebMini===1);"
                        + "o.hasText=(typeof (window.Tyxy&&window.Tyxy.pageText)==='function');"
                        + "o.title=document.title||'';o.ready=document.readyState||'';"
                        + "o.https=(location.protocol==='https:');"
                        + "o.frames=(document.querySelectorAll('iframe').length);"
                        + "o.cookie=(document.cookie||'').length;"
                        + "o.h=Math.round((document.body?document.body.scrollHeight:0)||0);"
                        + "o.y=Math.round(window.scrollY||0);"
                        + "o.len=(document.body?(document.body.innerText||'').length:0);"
                        + "return JSON.stringify(o)}catch(e){return 'err:'+e}})()";
                String js = Agent.unquote(readJsFrom(bw, probe, 8000));
                sb.append("探针：").append(js == null ? "没回话（页面可能还没就绪，或脚本被拦）" : js).append("\n");
                if (js != null && js.startsWith("err:")) {
                    sb.append("→ 脚本在页面里跑不起来，先点「重新挂脚本」或「重新加载」\n");
                }
                String t1 = Agent.unquote(readJsFrom(bw, "return String(document.title||'')", 5000));
                sb.append("标题：").append(t1 == null || t1.length() == 0 ? "（空）" : t1).append("\n");
                String t2 = Agent.unquote(readJsFrom(bw, "return String((document.body&&document.body.innerText||'').length)", 5000));
                sb.append("正文字数：").append(t2 == null ? "读不到" : t2).append("\n");
                String t3 = Agent.unquote(readJsFrom(bw,
                        "return String(document.querySelectorAll('a[href],button,[role=button]').length)", 5000));
                sb.append("可点元素：").append(t3 == null ? "数不到" : (t3 + " 个")).append("\n");
                String t4 = Agent.unquote(readJsFrom(bw,
                        "return String(document.querySelectorAll('input,textarea,[contenteditable=true]').length)", 5000));
                sb.append("输入框：").append(t4 == null ? "数不到" : (t4 + " 个")).append("\n");
                String t5 = Agent.unquote(readJsFrom(bw,
                        "(function(){try{return Tyxy.blockList()}catch(e){return 'err:'+e}})()", 6000));
                sb.append("挡路浮层：").append(t5 == null ? "读不到（脚本没挂上）" : t5).append("\n");
                try {
                    android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
                    android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                    if (am != null) {
                        am.getMemoryInfo(mi);
                        sb.append("可用内存：").append(mi.availMem / 1048576).append(" MB / 共 ")
                                .append(mi.totalMem / 1048576).append(" MB\n");
                        sb.append("低内存标记：").append(mi.lowMemory ? "是（该关掉不用的页面）" : "否").append("\n");
                    }
                } catch (Throwable t) {
                }
                sb.append("\n怎么读这份报告：\n");
                sb.append("· 探针里 tyxy=false、hasText=false：脚本没挂上，点「重新挂脚本」\n");
                sb.append("· mini=true：用的是精简脚本，功能少但能用；想要全功能就重载一次\n");
                sb.append("· 正文字数 0 但页面有内容：多半是前端还没渲染完，等两秒再体检\n");
                sb.append("· 输入框 0 个却想填表：那页确实没有输入框，或藏在 iframe 里\n");
                sb.append("· 挡路浮层的 count 大于 0：发不出去先 page do=\"junk\" 清一轮，清完再 blocklist 复查\n");
        return sb.toString();
    }

    int rescueCount = 0;

    void uiWait(Runnable r, long ms) {
        if (r == null) {
            return;
        }
        if (onMain()) {
            try {
                r.run();
            } catch (Throwable t) {
            }
            return;
        }
        final java.util.concurrent.CountDownLatch cd = new java.util.concurrent.CountDownLatch(1);
        final Runnable job = r;
        try {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        job.run();
                    } catch (Throwable t) {
                    } finally {
                        cd.countDown();
                    }
                }
            });
            cd.await(ms > 0 ? ms : 4000L, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
    }

    String probeInputNow() {
        String st = Agent.unquote(readJsFrom(wv, "(function(){try{"
                + "if(!window.Tyxy){return 'n-script';}"
                + "var t=document.querySelector('textarea,input[type=text],[contenteditable=\"true\"],div[role=\"textbox\"]');"
                + "if(!t){return 'n';}"
                + "var r=t.getBoundingClientRect();"
                + "if(r.width<12||r.height<8){return 's';}"
                + "return 'y';"
                + "}catch(e){return 'e';}})()", 4000));
        return st == null ? "" : st;
    }

    String rescueBuild() {
        StringBuilder sb = new StringBuilder();
        if (wv == null) {
            return "对话页还没起来，先回对话页等它加载完";
        }
        String cj = Agent.unquote(readJsFrom(wv,
                "(function(){try{return String(Tyxy&&Tyxy.clearJunk?Tyxy.clearJunk():'脚本没挂上')}catch(e){return 'err:'+e}})()", 7000));
        sb.append("① 清挡路浮层：").append(cj == null || cj.length() == 0 ? "没回话" : cj);
        String p1 = probeInputNow();
        sb.append("\n② 输入框：").append(explainProbe(p1));
        boolean ok = p1.indexOf("y") >= 0;
        if (!ok) {
            uiWait(new Runnable() {
                public void run() {
                    inject();
                }
            }, 6000L);
            try {
                Thread.sleep(1700L);
            } catch (Throwable t) {
            }
            String p2 = probeInputNow();
            sb.append("\n③ 重挂脚本后再看：").append(explainProbe(p2));
            ok = p2.indexOf("y") >= 0;
        } else {
            sb.append("\n③ 不用重挂脚本");
        }
        if (!ok) {
            uiWait(new Runnable() {
                public void run() {
                    try {
                        wv.reload();
                    } catch (Throwable t) {
                        appendLog("重载失败：" + t);
                    }
                }
            }, 6000L);
            sb.append("\n④ 还是没输入框，已经把页面重载了。等 3~5 秒再发，登录状态不动");
        } else {
            sb.append("\n④ 输入框在，直接发下一句就行");
        }
        rescueCount++;
        sb.append("\n（这台机器第 ").append(rescueCount).append(" 次用急救）");
        sb.append("\n还是发不出去就 <page do=\"diag\"/> 看报告，或者换一站试");
        return sb.toString();
    }

    String explainProbe(String p) {
        if (p == null || p.length() == 0) {
            return "读不到（脚本没回话）";
        }
        if (p.indexOf("n-script") >= 0) {
            return "页面里没有我们的脚本，正在重挂";
        }
        if (p.indexOf("n") >= 0) {
            return "这一页没有输入框（可能不是对话页，或还在加载）";
        }
        if (p.indexOf("s") >= 0) {
            return "输入框在，但被压成 0 尺寸（多半被浮层盖着）";
        }
        if (p.indexOf("e") >= 0) {
            return "脚本报错";
        }
        return "正常";
    }

    void rescuePage() {
        if (wv == null) {
            toastMsg("对话页还没起来");
            return;
        }
        chatAdd("系统", "开始急救：清挡路浮层 → 看输入框 → 不行重挂脚本 → 再不行重载页面。");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String rep = rescueBuild();
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", "急救结果：\n" + rep);
                        toastMsg("急救完成");
                    }
                });
            }
        }, "tyxy-rescue");
    }

    String junkWordsInfo() {
        String v = Cfg.junkWords(this);
        if (v == null || v.trim().length() == 0) {
            return "现在只有内置的（取消/关闭/跳过/仅限必要项/全部接受…）";
        }
        String one = v.replace("\n", " / ");
        if (one.length() > 30) {
            one = one.substring(0, 30) + "…";
        }
        return "已加 " + v.split("[,\uff0c\\n]").length + " 个：" + one;
    }

    void junkWordsDlg() {
        final EditText et = new EditText(this);
        et.setTextSize(12.5f);
        et.setTextColor(TXT);
        et.setHintTextColor(0xFF6F8A86);
        et.setHint("一行一个，或用逗号分开：关闭,我知道了,以后再说");
        et.setMinLines(5);
        et.setMaxLines(12);
        et.setText(Cfg.junkWords(this));
        et.setBackground(Style.round(0x1A3DDC97, dp(12), dp(1), 0x333DDC97));
        et.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(6));
        TextView tip = Style.label(this, "碰到新站点的弹层关不掉时，把那个按钮上的字加进来（最多 14 个字一个词）。"
                + "\n只会点浮在页面上的那一层，正文里的同名按钮不碰；删除/支付/订阅这类危险词永远不点。", 10.5f, 0xFF6F8A86);
        tip.setPadding(dp(2), 0, dp(2), dp(8));
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("挡路浮层按钮词")
                .setView(box)
                .setPositiveButton("存下来", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Cfg.junkWordsSet(MainActivity.this, et.getText().toString());
                        inject();
                        toastMsg("存好了，脚本已重挂，当前页立刻按新词清场");
                    }
                })
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Cfg.junkWordsSet(MainActivity.this, "");
                        inject();
                        toastMsg("已清空，只用内置词");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void webDiagFull() {
        if (bw == null) {
            toastMsg("浏览页还没建起来，先开一个网页");
            return;
        }
        webAnsShow("正在全项诊断…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String rep = webDiagBuild();
                runOnUiThread(new Runnable() {
                    public void run() {
                        webAnsShow("诊断完成，点这条看全文");
                        chatAdd("系统", "浏览器诊断：\n" + rep);
                        Sheet.info(MainActivity.this, "浏览器诊断", rep);
                        webNote("全项诊断完成");
                    }
                });
            }
        }, "tyxy-webdiag");
    }

    void webReadDlg() {
        if (bw == null) {
            toastMsg("浏览页还没建起来");
            return;
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String t0 = Agent.unquote(readJsFrom(bw,
                        "(function(){try{return Tyxy.pageText(2400)}catch(e){return 'err:'+e}})()", 8000));
                final String t = t0 == null ? "" : t0;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (t.length() == 0) {
                            webAnsShow("读不到正文。先点「重新挂脚本」，或等页面渲染完");
                            return;
                        }
                        Sheet.info(MainActivity.this, "这一页的正文（" + t.length() + " 字）", t);
                    }
                });
            }
        }, "tyxy-webread2");
    }

    void webClean() {
        if (bw == null) {
            toastMsg("浏览页还没建起来");
            return;
        }
        webAnsShow("正在提取正文…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String ti = Agent.unquote(readJsFrom(bw, "return String(document.title||'')", 5000));
                String t = Agent.unquote(readJsFrom(bw,
                        "(function(){try{var b=document.body?document.body.innerText:'';"
                                + "b=String(b).replace(/\r/g,'').replace(/[ \t]{2,}/g,' ').replace(/\n{3,}/g,'\n\n');"
                                + "return b.length>9000?b.slice(0,9000):b}catch(e){return 'err:'+e}})()", 9000));
                if (t == null || t.length() < 20) {
                    final String bad = t == null ? "读不到正文" : t;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            webAnsShow("阅读模式失败：" + bad);
                        }
                    });
                    return;
                }
                String title = ti == null || ti.length() == 0 ? "阅读模式" : ti;
                readJsFrom(bw, "(function(){try{return Tyxy.overlay(" + jsLit(title) + "," + jsLit(t) + ")}catch(e){return 'err:'+e}})()", 9000);
                final String okk = "阅读模式已盖在页面上（" + t.length() + " 字）";
                runOnUiThread(new Runnable() {
                    public void run() {
                        webAnsShow(okk);
                        webNote(okk);
                    }
                });
            }
        }, "tyxy-webclean");
    }

    void webSiteDlg() {
        final Site[] ss = Site.all();
        final int n = Math.min(ss.length, 12);
        final String[] items = new String[n];
        for (int i = 0; i < n; i++) {
            items[i] = ss[i].name + " · " + shortUrl(ss[i].home);
        }
        Sheet.list(this, "常用站", "点一个直接在浏览页打开，跟对话站点互不影响", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w >= 0 && w < n) {
                            openBrowser(ss[w].home, true);
                        }
                    }
                });
    }

    void webSelfTest() {
        if (bw == null) {
            toastMsg("浏览页还没建起来");
            return;
        }
        webAnsShow("正在体检这一页…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                StringBuilder sb = new StringBuilder();
                sb.append("地址：").append(webUrlNow).append("\n");
                String tt = Agent.unquote(readJsFrom(bw, "return (typeof Tyxy==='object')?'ok':'no-script'", 5000));
                boolean ok = "ok".equals(tt);
                sb.append("脚本：").append(ok ? "在（Tyxy 可用）" : "没挂上（点「重新加载并重挂脚本」）").append("\n");
                if (ok) {
                    String t1 = Agent.unquote(readJsFrom(bw, "return Tyxy.pageTitle()", 5000));
                    sb.append("标题：").append(t1 == null || t1.length() == 0 ? "（空）" : t1).append("\n");
                    String t2 = Agent.unquote(readJsFrom(bw, "return (Tyxy.pageText(200)||'').length", 5000));
                    sb.append("正文：").append(t2 == null ? "读不到" : ("可读 " + t2 + " 字（只取前 200 字计数）")).append("\n");
                    String t3 = Agent.unquote(readJsFrom(bw, "return ((Tyxy.pageLinks(40)||'').match(/\n/g)||[]).length", 5000));
                    sb.append("入口：").append(t3 == null ? "数不到" : ("约 " + t3 + " 个可点链接")).append("\n");
                    String t4 = Agent.unquote(readJsFrom(bw, "return Tyxy.pageText(120)", 5000));
                    if (t4 != null && t4.length() > 0) {
                        String shot = t4.replace("\n", " ");
                        if (shot.length() > 90) {
                            shot = shot.substring(0, 90) + "…";
                        }
                        sb.append("开头：").append(shot).append("\n");
                    }
                }
                final String rep = sb.toString();
                runOnUiThread(new Runnable() {
                    public void run() {
                        webAnsShow(rep);
                        chatAdd("系统", "浏览页体检：\n" + rep);
                        webNote("体检完成");
                    }
                });
            }
        }, "tyxy-webtest");
    }

    void webJsDlg() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(4));
        final EditText code = new EditText(this);
        code.setTextSize(12);
        code.setTextColor(0xFFE6F2EC);
        code.setHintTextColor(0xFF6F8794);
        code.setHint("return document.title;");
        code.setMinLines(4);
        code.setMaxLines(8);
        code.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        code.setBackgroundColor(0xFF0A1218);
        code.setPadding(dp(8), dp(6), dp(8), dp(6));
        code.setText("return document.title;");
        box.addView(code, new LinearLayout.LayoutParams(-1, -2));
        TextView ok = sheetBtn("执行");
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String c = code.getText().toString();
                webRunJs(c);
            }
        });
        TextView pg = sheetBtn("读正文");
        pg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                code.setText("return Tyxy.pageText(2000);");
            }
        });
        TextView lk = sheetBtn("列链接");
        lk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                code.setText("return Tyxy.pageLinks(40);");
            }
        });
        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setGravity(android.view.Gravity.RIGHT);
        acts.addView(lk, new LinearLayout.LayoutParams(-2, -2));
        acts.addView(pg, new LinearLayout.LayoutParams(-2, -2));
        acts.addView(ok, new LinearLayout.LayoutParams(-2, -2));
        box.addView(acts, new LinearLayout.LayoutParams(-1, -2));
        new android.app.AlertDialog.Builder(this)
                .setTitle("脚本台 · " + shortUrl(webUrlNow))
                .setMessage("这里跑的脚本只作用于浏览页，结果会回到下面这条提示上。")
                .setView(box)
                .setNegativeButton("关", null)
                .show();
    }

    void webRunJs(final String raw) {
        if (bw == null) {
            toastMsg("浏览页还没开");
            return;
        }
        final String c = raw == null ? "" : raw.trim();
        if (c.length() == 0) {
            toastMsg("先写点脚本");
            return;
        }
        webAnsShow("脚本执行中…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = Agent.unquote(readJsFrom(bw,
                        "(function(){try{" + c + "\n}catch(e){return 'err:'+e}})()", 9000));
                runOnUiThread(new Runnable() {
                    public void run() {
                        String t = r == null ? "读不到（页面可能还没挂上脚本，用「重挂」再来一次）" : r;
                        if (t.length() > 3000) {
                            t = t.substring(0, 3000) + "…";
                        }
                        webAnsShow(t);
                        chatAdd("系统", "浏览页脚本结果：\n" + t);
                    }
                });
            }
        }, "tyxy-webjs");
    }

    void webNote(String s) {
        if (s == null || s.trim().length() == 0) {
            return;
        }
        appendLog("浏览页 " + s.trim());
        if (webInfo != null && webOn) {
            String t = s.trim();
            if (t.length() > 46) {
                t = t.substring(0, 46) + "…";
            }
            webInfo.setText("AI 刚做了：" + t);
        }
    }

    void webAnsShow(String s) {
        if (webAns == null) {
            return;
        }
        String t = s == null ? "" : s.trim();
        webAns.setText(t);
        webAns.setVisibility(t.length() == 0 ? View.GONE : View.VISIBLE);
    }

    void webAiMenu() {
        String[] items = new String[]{
                "总结这一页讲了什么",
                "翻译这一页，译文盖在页面上",
                "列出这一页所有能点的入口",
                "把这一页的表格/清单整理成文字",
                "这一页有没有下载链接，帮我找",
                "帮我在这一页上点/填（我自己说）"
        };
        Sheet.list(this, "让 AI 看这一页", "它会在后台读、点、填、打字，你可以继续看页面", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String[] qs = new String[]{
                                "先读这一页，用三五句话说清它是什么、关键信息有哪些，再告诉我下一步能干什么。",
                                "把这一页翻译成中文：先 page do=\"trans\" 取正文，翻好后用 page do=\"overlay\" 把译文贴回页面上，标题写「中文译文」。",
                                "列出这一页所有能点的入口（page do=\"links\"），按用途分组，并标出你最建议我先点哪个。",
                                "把这一页里的表格或清单整理成文字给我，看不清就分段再读一次。",
                                "在这一页里找所有下载/获取类的入口，告诉我每个是什么、要不要登录，能直接点的帮我点开。",
                                "我下面会说具体怎么操作这一页，你听完就直接动手（点、填、翻、跑脚本都行），每一步做完告诉我结果。"
                        };
                        if (w >= 0 && w < qs.length) {
                            webAsk.setText(qs[w]);
                            webAiSend();
                        }
                    }
                });
    }

    void webAiSend() {
        if (webAskBusy) {
            Toast.makeText(this, "上一条还在等 AI 回，稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        if (bw == null || webUrlNow.length() == 0) {
            Toast.makeText(this, "先在地点栏开一个网页", Toast.LENGTH_SHORT).show();
            return;
        }
        String q = webAsk == null ? "" : webAsk.getText().toString().trim();
        if (q.length() == 0) {
            webAiMenu();
            return;
        }
        webAskBusy = true;
        if (webAiTag != null) {
            webAiTag.setText("等");
        }
        webAnsShow("已把这一页交给 AI，正在读…");
        webAsk.setText("");
        final String fu = webUrlNow;
        final String fq = q;
        final WebView bvv = bw;
        try {
            String[] last = ChatStore.tail(this, chatKey(), 1);
            webAnsSeen = last != null && last.length > 0 && last[0] != null ? last[0] : "";
        } catch (Throwable t) {
            webAnsSeen = "";
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String body = "";
                try {
                    String r = readJsFrom(bvv, "Tyxy.pageText(2600)", 6000);
                    body = r == null ? "" : r;
                } catch (Throwable t) {
                }
                if (body.startsWith("\"") && body.endsWith("\"") && body.length() > 2) {
                    body = body.substring(1, body.length() - 1);
                }
                body = body.replace("\\n", "\n").trim();
                if (body.length() > 2600) {
                    body = body.substring(0, 2600) + "…";
                }
                StringBuilder sb = new StringBuilder();
                sb.append("【AI 浏览器】我在另一个浏览器里看这个页面，你可以在后台帮我，也可以直接用 page 工具动它。\n");
                sb.append("地址：").append(fu).append("\n");
                if (body.length() > 0) {
                    sb.append("页面正文（节选）：\n").append(body).append("\n");
                } else {
                    sb.append("（正文没读到：可以自己用 page do=\"read\" 再看一次）\n");
                }
                sb.append("\n我的要求：").append(fq).append("\n");
                sb.append("\n提示：page 只作用于这个 AI 浏览器，不影响对话站点；要它看就用 read/html/links，要它动就用 click/type/send/js，要它盖字就用 overlay。");
                final String msg = sb.toString();
                runOnUiThread(new Runnable() {
                    public void run() {
                        sendQuick(msg);
                        webAnsWatch();
                    }
                });
            }
        });
    }

    void webAnsWatch() {
        webAskTick = 0;
        webWatchStep();
    }

    void webWatchStep() {
        if (!webOn) {
            webAskBusy = false;
            if (webAiTag != null) {
                webAiTag.setText("AI");
            }
            return;
        }
        if (webAskTick++ > 72) {
            webAskBusy = false;
            if (webAiTag != null) {
                webAiTag.setText("AI");
            }
            webAnsShow("AI 三分钟没回话。可以切回对话看它在干什么，或直接再问一次。");
            return;
        }
        try {
            String[] last = ChatStore.tail(this, chatKey(), 1);
            if (last != null && last.length > 0 && last[0] != null && !last[0].equals(webAnsSeen)) {
                String line = last[0];
                int t1 = line.indexOf('\t');
                int t2 = t1 < 0 ? -1 : line.indexOf('\t', t1 + 1);
                if (t1 > 0 && t2 > t1) {
                    String who = line.substring(0, t1);
                    String txt = line.substring(t2 + 1).trim();
                    if (txt.length() > 0 && !"我".equals(who) && !"系统".equals(who)) {
                        webAnsSeen = line;
                        webAskBusy = false;
                        if (webAiTag != null) {
                            webAiTag.setText("AI");
                        }
                        webAnsShow(txt);
                        return;
                    }
                }
            }
        } catch (Throwable t) {
        }
        ui.postDelayed(new Runnable() {
            public void run() {
                webWatchStep();
            }
        }, 2500L);
    }

    void webMenu() {
        ArrayList<Sheet.Card> cs = new ArrayList<Sheet.Card>();
        cs.add(new Sheet.Card("页面操作", ""));
        cs.add(mkCard("复制当前地址", "把网址复制到剪贴板", new Runnable() { public void run() { copy(webUrlNow); toastMsg("地址已复制"); } }));
        cs.add(mkCard("重新加载并重挂脚本", "刷新页面，重新注入脚本", new Runnable() { public void run() {
            try { bw.reload(); } catch (Throwable t) {}
        } }));
        cs.add(mkCard("页内查找", "找词并跳到对应位置", new Runnable() { public void run() { webFindDlg(); } }));
        cs.add(mkCard("阅读模式", "只留正文，去掉干扰元素", new Runnable() { public void run() { webClean(); } }));
        cs.add(mkCard("正文存成 txt", "存到 Download 目录", new Runnable() { public void run() { webSaveText(); } }));
        cs.add(mkCard("切换手机版 / 电脑版", "按桌面或移动 UA 重新加载", new Runnable() { public void run() { webUaSwitch(); } }));
        cs.add(mkCard("在系统浏览器打开", "用外部浏览器看当前页", new Runnable() { public void run() {
            try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(webUrlNow))); }
            catch (Throwable t) { toastMsg("没有可用的浏览器"); }
        } }));
        cs.add(mkCard("关掉页面释放内存", "清空当前页，下次重新加载", new Runnable() { public void run() {
            try {
                bw.loadUrl("about:blank");
                webUrlNow = "";
                webInfo.setText("已释放，下次打开重新加载");
            } catch (Throwable t) {}
        } }));

        cs.add(new Sheet.Card("AI 与工具", ""));
        cs.add(mkCard("正文交给对话 AI", "把这一页正文读进对话", new Runnable() { public void run() {
            final String u0 = webUrlNow;
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    final String t = Agent.unquote(readJsFrom(bw,
                            "(function(){try{return Tyxy.pageTitle()+String.fromCharCode(10)+Tyxy.pageText(5000)}catch(e){return 'err:'+e}})()", 9000));
                    runOnUiThread(new Runnable() {
                        public void run() {
                            chatAdd("系统", "浏览页正文（" + shortUrl(u0) + "）：\n" + (t == null ? "读不到" : t));
                        }
                    });
                }
            }, "tyxy-webread");
        } }));
        cs.add(mkCard("体检这一页", "验脚本 / 正文 / 链接", new Runnable() { public void run() { webSelfTest(); } }));
        cs.add(mkCard("浏览器诊断", "全项检查 + 一键复制", new Runnable() { public void run() { webDiagFull(); } }));
        cs.add(mkCard("脚本台", "自己跑 JS 看结果", new Runnable() { public void run() { webJsDlg(); } }));
        cs.add(mkCard("历史记录", "最近开过的页面", new Runnable() { public void run() { webHisDlg(); } }));
        cs.add(mkCard("常用站", "一键开 DeepSeek / 豆包 / Kimi…", new Runnable() { public void run() { webSiteDlg(); } }));

        cs.add(new Sheet.Card("故障与残留", ""));
        cs.add(mkCard("点不动？触摸诊断", "查哪一层挡住了 / 浮层残留", new Runnable() { public void run() { webTouchDlg(); } }));
        cs.add(mkCard("清页面残留", "浮层、锁滚动、盗焦点", new Runnable() { public void run() { webJunk(); } }));
        cs.add(mkCard(webAiHide ? "展开底部 AI 条" : "收起底部 AI 条", "页面底部按钮被压住时用", new Runnable() { public void run() {
            webAiHide = !webAiHide;
            applyAiBar();
            toastMsg(webAiHide ? "AI 条已收起，页面底部能点到了" : "AI 条已展开");
        } }));

        Sheet.cards(this, "浏览页", "现在：" + shortUrl(webUrlNow), cs);
    }

    void repool() {
        if (Agent.I != null) {
            inject(true);
        }
        injectWebJs();
    }

    void injectWebJs() {
        injectWebJs(bw);
    }

    void injectWebJs(final WebView v) {
        if (v == null) {
            return;
        }
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    injectWebJs(v);
                }
            });
            return;
        }
        try {
            final String wpid = com.tyxy.agent.core.ScriptPool.bindOf(this, v.getUrl());
            final String webcoreJs = com.tyxy.agent.core.ScriptPool.readWebcore(this, wpid);
            final String extJs = com.tyxy.agent.core.Ext.activeJs(this, v.getUrl());
            final String fpJs = com.tyxy.agent.core.Box.jsOf(this);
            final String js = fpJs + "window.__tyxyBuild=" + org.json.JSONObject.quote(verName()) + ";"
                    + "window.__tyxyJunk=" + Cfg.junkWordsJs(this) + ";"
                    + "window.__tyxyScript=" + org.json.JSONObject.quote(wpid) + ";"
                    + webcoreJs + ";" + extJs;
            v.evaluateJavascript(js, null);
            appendLog("浏览页工具脚本已下发（纯工具版，不动页面）"
                    + (com.tyxy.agent.core.ScriptPool.BASE.equals(wpid) ? "" : " · 脚本集 " + wpid));
            v.postDelayed(new Runnable() {
                public void run() {
                    try {
                        v.evaluateJavascript("(window.__tyxyCore===1&&typeof (window.Tyxy&&window.Tyxy.pageText)==='function')?'ok':'mini'",
                                new ValueCallback<String>() {
                                    public void onReceiveValue(String r) {
                                        if (r != null && r.indexOf("ok") >= 0) {
                                            return;
                                        }
                                        if (!com.tyxy.agent.core.ScriptPool.BASE.equals(wpid)) {
                                            try {
                                                String baseWeb = com.tyxy.agent.core.ScriptPool.readWebcore(MainActivity.this,
                                                        com.tyxy.agent.core.ScriptPool.BASE);
                                                v.evaluateJavascript("window.__tyxyScript=" + org.json.JSONObject.quote(com.tyxy.agent.core.ScriptPool.BASE)
                                                        + ";" + baseWeb, null);
                                            } catch (Throwable t) {
                                                injectWebMini(v);
                                            }
                                        } else {
                                            injectWebMini(v);
                                        }
                                    }
                                });
                    } catch (Throwable t) {
                    }
                }
            }, 900L);
        } catch (Throwable t) {
            appendLog("浏览页注入失败：" + t);
        }
    }

    void injectWebMini() {
        injectWebMini(bw);
    }

    void injectWebMini(final WebView v) {
        if (v != null && !onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    injectWebMini(v);
                }
            });
            return;
        }
        if (v == null) {
            return;
        }
        try {
            String miniJs = com.tyxy.agent.core.ScriptPool.readMini(this);
            v.evaluateJavascript("window.__tyxyWeb=1;" + miniJs, null);
            appendLog("浏览页用精简脚本（完整脚本没挂上，功能仍可用）");
            if (webInfo != null) {
                webInfo.setText("精简脚本已挂上 · 读/点/填/翻/贴都能用");
            }
        } catch (Throwable t) {
            appendLog("浏览页精简脚本注入失败：" + t);
        }
    }

    WebView createWebView() {
        WebView v = new WebView(this);
        WebSettings s = v.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUserAgentString(resolveUa());
        boolean dsk = false;
        try {
            dsk = com.tyxy.agent.core.Box.isDesk(this, com.tyxy.agent.core.Box.current(this));
        } catch (Throwable td) {
            dsk = false;
        }
        s.setLoadWithOverviewMode(dsk);
        s.setUseWideViewPort(dsk);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setSupportMultipleWindows(false);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(v, true);
        v.addJavascriptInterface(new Bridge(), "TyxyAgent");
        v.setWebViewClient(new WebViewClient() {
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap fav) {
                try {
                    view.evaluateJavascript(com.tyxy.agent.core.Box.jsOf(MainActivity.this), null);
                } catch (Throwable t) {
                }
            }

            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (isShareUrl(url)) {
                    appendLog("拦下分享页跳转：" + url);
                    chatAdd("系统", "刚才要跳到分享页，我拦下来了。这个软件不用分享页。");
                    return true;
                }
                lastUrl = url;
                saveChatUrl(url);
                return false;
            }

            public void onPageFinished(WebView view, String url) {
                if (wv == null || wv != view) {
                    appendLog("旧页面加载完成的回调，已忽略（换站时的那一次）");
                    return;
                }
                if (isShareUrl(url)) {
                    appendLog("停在分享页，往回退：" + url);
                    String back = chatUrlSaved();
                    if (back.length() > 0 && !isShareUrl(back)) {
                        view.loadUrl(back);
                        chatAdd("系统", "网页跑到分享页了，我退回你上次那个对话。");
                    } else if (view.canGoBack()) {
                        view.goBack();
                    }
                    return;
                }
                lastUrl = url;
                saveChatUrl(url);
                restoreSpaceLs(url);
                capAt = 0L;
                ui.postDelayed(new Runnable() {
                    public void run() {
                        capRefresh();
                    }
                }, 2600L);
                final String lu = url;
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        try {
                            Thread.sleep(3000);
                        } catch (Throwable t) {
                        }
                        learnRestore(lu);
                    }
                }, "tyxy-learnrestore");
                try {
                    Site st0 = Site.of(url);
                    if (st0 != null && !"cus".equals(st0.code)) {
                        String sh0 = Site.host(st0.home);
                        String uh0 = Site.host(url);
                        if (sh0.length() > 0 && uh0.length() > 0 && !sh0.equals(uh0)
                                && !isLoginUrl(url) && !isShareUrl(url)) {
                            int sx0 = url.indexOf("://");
                            String sch0 = sx0 > 0 ? url.substring(0, sx0) : "https";
                            String low0 = url.toLowerCase();
                            boolean guard = low0.contains("passport") || low0.contains("sso.")
                                    || low0.contains("oauth") || low0.contains("captcha")
                                    || low0.contains("verify") || low0.contains("accounts.");
                            if (!guard) {
                            String rec = keyOf(url).length() == 0 ? url : (sch0 + "://" + uh0 + "/");
                            if (!rec.equals(Cfg.siteHome(MainActivity.this, sh0))) {
                                Cfg.siteHomeSet(MainActivity.this, sh0, rec);
                                appendLog("记下这一站的真实入口：" + sh0 + " → " + rec);
                            }
                            }
                        }
                    }
                } catch (Throwable tcal2) {
                }
                if (isLoginUrl(url)) {
                    setStatus("需要登录");
                    appendLog("页面在登录页，先登录（" + Site.label(MainActivity.this) + "），登录完回到对话页会自动接上");
                }
                if (forceInject) {
                    forceInject = false;
                    inject(true);
                } else {
                    inject();
                }
                view.postDelayed(new Runnable() {
                    public void run() {
                        if (wv == null || Agent.I == null || !Agent.I.running) {
                            return;
                        }
                        try {
                            wv.evaluateJavascript("(function(){try{var p=window.Tyxy?window.Tyxy.probe():null;if(!p)return 'noscript';return (p.input?'in':'no')+'|'+(p.cand?p.cand.length:0);}catch(e){return 'e';}})()",
                                    new ValueCallback<String>() {
                                        public void onReceiveValue(String v) {
                                            String r = v == null ? "" : v.replace("\"", "");
                                            if (r.startsWith("no|")) {
                                                appendLog("这个页面没找到输入框（可能停在列表页，或这个站点结构不一样）：点右上「网页」看一眼");
                                            }
                                        }
                                    });
                        } catch (Throwable t) {
                        }
                    }
                }, 2600L);
                if (wv != null && keyOf(url).length() > 0) {
                    final WebView self = view;
                    view.postDelayed(new Runnable() {
                        public void run() {
                            if (wv == null || wv != self) {
                                return;
                            }
                            try {
                                wv.evaluateJavascript("(function(){try{var t=(document.body?document.body.innerText:'').slice(0,4000);"
                                        + "return /对话不存在|会话不存在|该对话已被删除|找不到该对话|Conversation not found/.test(t)?'gone':'';}"
                                        + "catch(e){return '';}})()", new android.webkit.ValueCallback<String>() {
                                    public void onReceiveValue(String v) {
                                        if (v != null && v.contains("gone")) {
                                            appendLog("这个会话在网页里已经不存在了（可能被删），退回首页重开一个");
                                            forgetChatUrl();
                                            chatAdd("系统", "这个对话在网页里已经没了（可能被删或过期），我退回首页给你开了新的。"
                                                    + "这边的记录一条没删；想接着干就换到能用的站点，再用「接力给这一站」把记录带过去。");
                                            if (wv != null) {
                                                wv.loadUrl(Site.home(MainActivity.this));
                                            }
                                        }
                                    }
                                });
                            } catch (Throwable t) {
                            }
                        }
                    }, 3000L);
                }
                final String loaded = url;
                view.postDelayed(new Runnable() {
                    public void run() {
                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        try {
                            if (Agent.I == null) {
                                return;
                            }
                            String n = Agent.I.readJs("(document.body?document.body.innerText.length:-1)");
                            int len = -1;
                            try {
                                len = Integer.parseInt(n == null ? "-1" : n.replace("\"", ""));
                            } catch (Throwable t) {
                            }
                            int pr = com.tyxy.agent.core.Wv.progress();
                            if (pr < 100 || len < 0) {
                                return;
                            }
                            String chRaw = Agent.I.readJs(
                                    "(window.Tyxy&&window.Tyxy.challenge)?String(window.Tyxy.challenge()):''");
                            String ch = chRaw == null ? "" : chRaw.replace("\"", "").trim();
                            if (ch.length() > 0) {
                                appendLog("这一站：" + ch + "（不是页面坏了，先等它过）");
                                return;
                            }
                            if (len >= 0 && len < 40) {
                                appendLog("页面几乎是空的（正文 " + len + " 字符，加载已 " + pr + "%），可能 WebView 内核太旧或页面被拦");
                                chatAdd("系统", "页面几乎是空白的（正文 " + len + " 字符）。若一直这样：点「重载」再试，或检查网络/站点是否被拦；已自动切到兼容 UA 并重载一次。");
                                if (!Cfg.UA_AUTO.equals(cfg.ua)) {
                                    cfg.ua = Cfg.UA_AUTO;
                                    cfg.save(MainActivity.this);
                                    com.tyxy.agent.core.Wv.ua(resolveUa());
                                    appendLog("已自动切到内核 UA 并重载一次：" + resolveUa());
                                    com.tyxy.agent.core.Wv.reload();
                                }
                            }
                        } catch (Throwable t) {
                        }
                    }
                        }, "tyxy-blank");
                    }
                }, 8000L);
            }

            public void onReceivedError(WebView view, android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request != null && !request.isForMainFrame()) {
                    appendLog("子资源失败：" + (request.getUrl() == null ? "" : request.getUrl()));
                    return;
                }
                int code = error == null ? -1 : error.getErrorCode();
                String desc = error == null ? "" : String.valueOf(error.getDescription());
                String url = request == null ? "" : String.valueOf(request.getUrl());
                onReceivedError(view, code, desc, url);
            }

            public void onReceivedError(WebView view, int code, String desc, String url) {
                appendLog("网页加载出错 " + code + "：" + desc);
                chatAdd("系统", "这一站没打开（" + (desc == null ? "网络或站点问题" : desc) + "）。可点左侧「重载」重试，或「新对话」回首页；多半是断网、站点被拦或内核太旧。");
                if (code == -2 || code == -6 || code == -8 || code == -9) {
                    if (System.currentTimeMillis() - lastNetRetry > 25000) {
                        lastNetRetry = System.currentTimeMillis();
                        appendLog("看着像断了网，25 秒后自动重试一次；要立刻重试就点「网页」关掉再开");
                        final WebView v2 = view;
                        view.postDelayed(new Runnable() {
                            public void run() {
                                try {
                                    if (v2 != null && isFinishing() == false) {
                                        v2.reload();
                                    }
                                } catch (Throwable t) {
                                }
                            }
                        }, 25000L);
                    }
                }
            }

            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                appendLog("网页进程崩了，正在重建（当前任务会被打断）");
                boolean wasRunning = Agent.I != null && Agent.I.running;
                if (wasRunning) {
                    try {
                        Agent.I.stop();
                    } catch (Throwable t) {
                    }
                }
                String url = chatUrlSaved();
                if (isShareUrl(url)) {
                    url = "";
                }
                if (url.length() == 0) {
                    url = lastUrl;
                }
                try {
                    root.removeView(view);
                } catch (Throwable t0) {
                }
                try {
                    view.destroy();
                } catch (Throwable t1) {
                }
                if (wv == view) {
                    wv = null;
                }
                rebuildWeb(url != null && url.startsWith("http") ? url : Site.home(MainActivity.this));
                if (wasRunning) {
                    appendLog("网页进程崩过，任务被打断；页面已重建，不自动续跑。要点「继续」或重发一句再接着做");
                    Task.get().finish(false, "网页进程崩了");
                }
                return true;
            }
        });
        v.setWebChromeClient(new WebChromeClient() {
            public boolean onJsAlert(WebView view, String url, String msg, JsResult r) {
                appendLog("网页弹窗：" + msg);
                r.confirm();
                return true;
            }

            public boolean onJsConfirm(WebView view, String url, String msg, JsResult r) {
                appendLog("网页确认框（自动取消）：" + msg);
                r.cancel();
                return true;
            }

            public boolean onJsPrompt(WebView view, String url, String msg, String def, JsPromptResult r) {
                appendLog("网页输入框（自动跳过）：" + msg);
                r.cancel();
                return true;
            }

            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) {
                    chooser.onReceiveValue(null);
                }
                chooser = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(Intent.createChooser(i, "选文件"), REQ_FILE);
                } catch (Throwable t) {
                    chooser = null;
                    appendLog("打不开文件选择器：" + t);
                    return false;
                }
                return true;
            }

            public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
                if (m.messageLevel() != android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                    return true;
                }
                String msg = m.message() == null ? "" : m.message();
                if (msg.indexOf("DOMNodeRemovedFromDocument") >= 0 || msg.indexOf("MutationEvent") >= 0
                        || msg.indexOf("deprecated") >= 0) {
                    return true;
                }
                long now = System.currentTimeMillis();
                if (msg.equals(jsErrLast) && now - jsErrAt < 6000) {
                    return true;
                }
                jsErrLast = msg;
                jsErrAt = now;
                appendLog("网页报错：" + (msg.length() > 160 ? msg.substring(0, 160) + "…" : msg));
                return true;
            }
        });
        hookDownload(v);
        return v;
    }

    void hookDownload(WebView v) {
        if (v == null) {
            return;
        }
        v.setDownloadListener(new DownloadListener() {
            public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
                try {
                    if (url != null && (url.startsWith("blob:") || url.startsWith("data:"))) {
                        Toast.makeText(MainActivity.this, "这个下载是页面自己生成的（blob/data），先点右键复制内容", Toast.LENGTH_LONG).show();
                        appendLog("下载被拦：页面内生链接 " + url);
                        return;
                    }
                    DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                    String ck = CookieManager.getInstance().getCookie(url);
                    if (ck != null && ck.length() > 0) {
                        r.addRequestHeader("Cookie", ck);
                    }
                    String name = android.webkit.URLUtil.guessFileName(url, cd, mime);
                    r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                    r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    r.addRequestHeader("User-Agent", ua);
                    r.setMimeType(mime);
                    ((DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
                    String sz = len > 0 ? ("（" + (len / 1024) + " KB）") : "";
                    Toast.makeText(MainActivity.this, "开始下载：" + name + sz, Toast.LENGTH_SHORT).show();
                    appendLog("开始下载：" + name + sz);
                    if (webOn && webAns != null) {
                        webAnsShow("开始下载：" + name + sz + "\n下完在通知栏点一下就能打开");
                    }
                } catch (Throwable t) {
                    appendLog("下载失败：" + t);
                    Toast.makeText(MainActivity.this, "下载失败：" + t, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    String webUaStr() {
        String m = Cfg.webUa(this);
        if ("mobile".equals(m)) {
            String d = null;
            try {
                d = WebSettings.getDefaultUserAgent(this);
            } catch (Throwable t) {
            }
            if (d != null && d.length() > 20) {
                return d;
            }
            return "Mozilla/5.0 (Linux; Android 9; PCHM00 Build/PKQ1.190630.001) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
        }
        return Cfg.UA_DEFAULT;
    }

    void webUaSwitch() {
        String m = Cfg.webUa(this);
        Cfg.webUaSet(this, "mobile".equals(m) ? "pc" : "mobile");
        String now = "mobile".equals(Cfg.webUa(this)) ? "手机版" : "电脑版";
        toastMsg("浏览页改用" + now + "，正在重载");
        appendLog("浏览页 UA 切成" + now);
        try {
            if (bw != null) {
                bw.getSettings().setUserAgentString(webUaStr());
                bw.reload();
            }
        } catch (Throwable t) {
        }
    }

    void webNavUpdate() {
        if (webBar == null || bw == null) {
            return;
        }
        try {
            boolean cb = bw.canGoBack();
            boolean cf = bw.canGoForward();
            if (webBackBtn != null) {
                webBackBtn.setTextColor(cb ? 0xFFCFE9DF : 0x55CFE9DF);
            }
            if (webFwdBtn != null) {
                webFwdBtn.setTextColor(cf ? 0xFFCFE9DF : 0x55CFE9DF);
            }
        } catch (Throwable t) {
        }
    }

    void webHisPush(String url) {
        if (url == null) {
            return;
        }
        String u = url.trim();
        if (u.length() < 8 || u.startsWith("about:") || u.startsWith("data:")) {
            return;
        }
        try {
            String old = Cfg.webHis(this);
            String ts = String.valueOf(System.currentTimeMillis());
            StringBuilder sb = new StringBuilder();
            sb.append(ts).append('|').append(u).append('\n');
            String[] ln = old.split("\n");
            int keep = 0;
            for (int i = 0; i < ln.length && keep < 29; i++) {
                if (ln[i] == null || ln[i].length() < 12) {
                    continue;
                }
                int p1 = ln[i].indexOf('|');
                if (p1 < 0) {
                    continue;
                }
                String uu = ln[i].substring(p1 + 1);
                if (uu.equals(u)) {
                    continue;
                }
                sb.append(ln[i]).append('\n');
                keep++;
            }
            Cfg.webHisSet(this, sb.toString());
        } catch (Throwable t) {
        }
    }

    void checkAlive() {
        try {
            String u = wv == null ? null : wv.getUrl();
            if (isLoginUrl(u) && Agent.I != null && Agent.I.running) {
                appendLog("检测到被踢回登录页，先停代理，重新登录后再点「开始代理」");
                Agent.I.stop();
                Toast.makeText(this, "DeepSeek 登录失效，已暂停代理", Toast.LENGTH_LONG).show();
                return;
            }
            wv.evaluateJavascript("!!window.Tyxy", new ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    boolean alive = v != null && v.contains("true");
                    if (!alive && lastUrl.contains("deepseek")) {
                        appendLog("页面脚本不见了，重新注入");
                        inject();
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    int panelHeight() {
        int h = getResources().getDisplayMetrics().heightPixels;
        int safe = h - dp(140);
        int want = (int) (h * 0.6f);
        if (h < dp(600)) {
            want = (int) (h * 0.52f);
        }
        int ph = Math.min(dp(420), want);
        if (ph > safe) {
            ph = safe;
        }
        if (ph < dp(180)) {
            ph = dp(180);
        }
        return ph;
    }

    LinearLayout buildPanel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadii(new float[]{dp(16), dp(16), dp(16), dp(16), 0, 0, 0, 0});
        p.setBackground(bg);
        p.setPadding(dp(10), dp(8), dp(10), dp(8));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        statusView = new TextView(this);
        statusView.setText("待命");
        statusView.setTextColor(ACC);
        statusView.setTextSize(13);
        statusView.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(statusView, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(btn("收起", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                togglePanel();
            }
        }));
        p.addView(head, new LinearLayout.LayoutParams(-1, dp(34)));
        taskLine = new TextView(this);
        taskLine.setTextSize(10.5f);
        taskLine.setTextColor(0xFF7FB3A2);
        taskLine.setSingleLine(true);
        taskLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        p.addView(taskLine, new LinearLayout.LayoutParams(-1, dp(16)));

        logScroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextColor(TXT);
        logView.setTextSize(11);
        logView.setLineSpacing(dp(2), 1f);
        logView.setTextIsSelectable(true);
        logView.setHorizontallyScrolling(false);
        logScroll.addView(logView);
        p.addView(logScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        r1.addView(btn("开始代理", ACC, new View.OnClickListener() {
            public void onClick(View v) {
                startAgent();
            }
        }), lp(1));
        r1.addView(btn("停止", 0xFFE05555, new View.OnClickListener() {
            public void onClick(View v) {
                stopAgent();
            }
        }), lp(1));
        r1.addView(btn("清空", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                logView.setText("");
                logBuf.setLength(0);
            }
        }), lp(1));
        p.addView(r1, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        r2.addView(btn("说明书", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                Agent.I.send(Agent.prompt());
                appendLog("已重发说明书");
            }
        }), lp(1));
        r2.addView(btn("存储", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                Perm.ask(MainActivity.this);
            }
        }), lp(1));
        r2.addView(btn("无障碍", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Throwable t) {
                    appendLog("打不开无障碍设置：" + t);
                }
            }
        }), lp(1));
        r2.addView(btn("设置", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                settingsPage();
            }
        }), lp(1));
        p.addView(r2, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout r3 = new LinearLayout(this);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        r3.addView(btn("重载", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                Manual.clear(MainActivity.this);
                wv.reload();
            }
        }), lp(1));
        r3.addView(btn("新对话", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                forgetChatUrl();
                wv.loadUrl(Site.home(MainActivity.this));
            }
        }), lp(1));
        r3.addView(btn("步骤", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                stepsDlg();
            }
        }), lp(1));
        r3.addView(btn("诊断", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                diagnoseDlg();
            }
        }), lp(1));
        r3.addView(btn("上次任务", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                togglePanel();
                resumeDlg();
            }
        }), lp(1));
        p.addView(r3, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout r4 = new LinearLayout(this);
        r4.setOrientation(LinearLayout.HORIZONTAL);
        r4.addView(btn("截屏授权", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                askCapture();
            }
        }), lp(1));
        r4.addView(btn("导出日志", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                saveText("tyxy-log", "蜥蜴AI " + version() + "\n" + Perm.describe(MainActivity.this) + "\n" + logBuf.toString());
            }
        }), lp(1));
        r4.addView(btn("收起面板", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                togglePanel();
            }
        }), lp(1));
        p.addView(r4, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout r5 = new LinearLayout(this);
        r5.setOrientation(LinearLayout.HORIZONTAL);
        r5.addView(btn("对话", ACC, new View.OnClickListener() {
            public void onClick(View v) {
                showWeb(false);
                if (open) {
                    togglePanel();
                }
            }
        }), lp(1));
        r5.addView(btn("网页", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                showWeb(true);
            }
        }), lp(1));
        r5.addView(btn("浏览", ACC, new View.OnClickListener() {
            public void onClick(View v) {
                if (bw == null || webUrlNow.length() == 0) {
                    webAskUrl();
                } else {
                    setWebLayer(true);
                }
            }
        }), lp(1));
        r5.addView(btn("诊断页", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                webDiagDlg();
            }
        }), lp(1));
        r5.addView(btn("授权", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                permDlg();
            }
        }), lp(1));
        r5.addView(btn("收起", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                togglePanel();
            }
        }), lp(1));
        p.addView(r5, new LinearLayout.LayoutParams(-1, dp(36)));

        LinearLayout r6 = new LinearLayout(this);
        r6.setOrientation(LinearLayout.HORIZONTAL);
        r6.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setColor(0xFF0E1A20);
        ibg.setCornerRadius(dp(10));
        ibg.setStroke(dp(1), 0x33FFFFFF);
        panelInput = new EditText(this);
        panelInput.setHint("在这儿直接交代一句，不用切回对话页");
        panelInput.setTextSize(12.5f);
        panelInput.setTextColor(TXT);
        panelInput.setHintTextColor(0xFF5C7480);
        panelInput.setBackgroundDrawable(ibg);
        panelInput.setSingleLine(true);
        panelInput.setPadding(dp(9), 0, dp(9), 0);
        panelInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        panelInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                panelSend();
                return true;
            }
        });
        r6.addView(panelInput, new LinearLayout.LayoutParams(0, dp(40), 1f));
        r6.addView(btn("发送", ACC, new View.OnClickListener() {
            public void onClick(View v) {
                panelSend();
            }
        }), new LinearLayout.LayoutParams(dp(62), dp(40)));
        LinearLayout.LayoutParams r6lp = new LinearLayout.LayoutParams(-1, dp(46));
        r6lp.setMargins(0, dp(2), 0, 0);
        p.addView(r6, r6lp);
        return p;
    }

    void panelSend() {
        if (panelInput == null) {
            return;
        }
        final String t = panelInput.getText().toString().trim();
        if (t.length() == 0) {
            return;
        }
        panelInput.setText("");
        try {
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            im.hideSoftInputFromWindow(panelInput.getWindowToken(), 0);
        } catch (Throwable t2) {
        }
        appendLog("面板里发了一句：" + (t.length() > 24 ? t.substring(0, 24) + "…" : t));
        sendQuick(t);
    }

    public String logTail(int n) {
        if (n < 5) {
            n = 5;
        }
        if (n > 200) {
            n = 200;
        }
        String all;
        synchronized (logBuf) {
            all = logBuf.toString();
        }
        if (all.length() == 0) {
            return "日志还是空的";
        }
        String[] lines = all.split("\n");
        int from = lines.length - n;
        if (from < 0) {
            from = 0;
        }
        StringBuilder b = new StringBuilder();
        for (int i = from; i < lines.length; i++) {
            b.append(lines[i]).append('\n');
        }
        return b.toString().trim();
    }

    void showLastCrash() {
        final String cl = Crash.last(this);
        if (cl == null || cl.length() == 0) {
            return;
        }
        if (!Crash.fresh(this)) {
            return;
        }
        chatAdd("系统", "上次运行崩过一次，原因已记录。若仍复现，可复制后在关于页通过反馈邮箱联系作者。");
        Sheet.list(this, "上次闪退了", "记录在 " + Crash.path(this), new String[]{"看完整堆栈", "复制后反馈作者", "清掉这条记录"}, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    sheetDlg("上次崩溃记录", cl);
                } else if (w == 1) {
                    clipSet(cl);
                    Toast.makeText(MainActivity.this, "已复制，可在关于页联系作者邮箱反馈", Toast.LENGTH_SHORT).show();
                } else {
                    Crash.clearLog(MainActivity.this);
                    Toast.makeText(MainActivity.this, "已清掉", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    Sheet.Card mkCard(String t, String s, Runnable r) {
        Sheet.Card c = new Sheet.Card(t, s, null, null, null);
        c.open = r;
        return c;
    }

    void headMenu() {
        final boolean ballHidden = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false);
        ArrayList<Sheet.Card> cs = new ArrayList<Sheet.Card>();

        cs.add(new Sheet.Card("对话与站点", ""));
        cs.add(mkCard("新对话", "清掉当前，开一个干净的对话", new Runnable() { public void run() { freshChat(); } }));
        cs.add(mkCard("历史对话", "翻看本机存档过的对话", new Runnable() { public void run() { chatsDlg(); } }));
        cs.add(mkCard("AI 浏览器", "另开一个网页窗口，AI 在旁协助", new Runnable() { public void run() {
            if (bw == null || webUrlNow.length() == 0) {
                openBrowser("https://www.bing.com/", true);
            } else {
                setWebLayer(true);
            }
        } }));
        cs.add(mkCard("切到网页界面", "只看当前站点页面", new Runnable() { public void run() { showWeb(true); } }));
        cs.add(mkCard("网页体检", "验当前页脚本 / 正文 / 链接", new Runnable() { public void run() { webHealthDlg(); } }));

        cs.add(new Sheet.Card("协作与工具", ""));
        cs.add(mkCard("编队", "几个站点的 AI 并行一起干", new Runnable() { public void run() { crewPage(); } }));
        cs.add(mkCard("本地 API 接口", "把这一站变成 OpenAI 兼容服务", new Runnable() { public void run() { apiPage(); } }));
        cs.add(mkCard("工具箱", "换算 / 单位 / 密码 / 空间 / 录音 / 自检", new Runnable() { public void run() { toolboxDlg(); } }));

        cs.add(new Sheet.Card("系统与维护", ""));
        cs.add(mkCard("授权中心", "权限 / Shizuku / Dhizuku 状态", new Runnable() { public void run() { permDlg(); } }));
        cs.add(mkCard("诊断与日志", "自检 / 事件 / 统计 / 运行日志", new Runnable() { public void run() { diagnoseDlg(); } }));
        cs.add(mkCard("分享守卫", "拦下过多少次分享跳转", new Runnable() { public void run() { shareGuardDlg(); } }));
        cs.add(mkCard(ballHidden ? "显示悬浮球" : "收起悬浮球", "主界面 AI 球的显示开关", new Runnable() { public void run() { setBallHidden(!ballHidden); } }));
        cs.add(mkCard("清空对话", "清屏幕上的对话，不动本机存档", new Runnable() { public void run() { clearChatDlg(); } }));
        cs.add(mkCard("设置", "字号 / 节奏 / 开关 / 备份等，分组管理", new Runnable() { public void run() { settingsPage(); } }));

        Sheet.cards(this, "快捷入口", "按分组找功能；长按右上「≡」可直接进设置", cs);
    }

    String plain(String v) {
        if (v == null) {
            return "";
        }
        String s = v;
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1);
        }
        s = s.replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\");
        return s;
    }

    void shareGuardDlg() {
        if (wv == null) {
            Toast.makeText(this, "网页还没准备好", Toast.LENGTH_SHORT).show();
            return;
        }
        String code = "(function(){try{var a=window.__tyxyTapLog||[];"
                + "var t=a.length?a.slice(-6).join('\\n'):'还没有记录';"
                + "return '已拦下分享入口/面板 '+((window.__tyxyShareBlock)||0)+' 次\\n\\n最近点击：\\n'+t;"
                + "}catch(e){return '取不到：'+e;}})()";
        try {
            wv.evaluateJavascript(code, new ValueCallback<String>() {
                public void onReceiveValue(final String v) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Sheet.info(MainActivity.this, "分享守卫", plain(v));
                        }
                    });
                }
            });
        } catch (Throwable t) {
            Toast.makeText(MainActivity.this, "取不到守卫状态：" + t, Toast.LENGTH_SHORT).show();
        }
    }

    LinearLayout buildChat() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(BG);
        v.setClickable(true);
        v.setFocusableInTouchMode(true);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(12), dp(8), dp(8), dp(6));
        TextView t = new TextView(this);
        t.setText("蜥蜴 AI");
        t.setTextColor(TXT);
        t.setTextSize(16.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        statusDot = new TextView(this);
        statusDot.setText("○ 空闲");
        statusDot.setTextColor(SUB);
        statusDot.setTextSize(10.5f);
        statusDot.setSingleLine(true);
        statusDot.setEllipsize(android.text.TextUtils.TruncateAt.END);
        statusDot.setMaxWidth(dp(64));
        statusDot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                selfCheck();
            }
        });
        head.addView(statusDot, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(8), dp(8));
        hlp.rightMargin = dp(8);
        acts.addView(healthDot(), hlp);
        TextView mnu = btn("≡", SUB, new View.OnClickListener() {
            public void onClick(View x) {
                headMenu();
            }
        });
        mnu.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View x) {
                settingsPage();
                return true;
            }
        });
        acts.addView(mnu, sizePx(40, 34));
        head.addView(acts, new LinearLayout.LayoutParams(-2, -2));
        v.addView(head, new LinearLayout.LayoutParams(-1, dp(44)));

        chatScroll = new ScrollView(this);
        chatScroll.setFillViewport(true);
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(10), dp(6), dp(10), dp(10));
        chatScroll.addView(msgBox, new android.widget.FrameLayout.LayoutParams(-1, -2));
        FrameLayout chatWrap = new FrameLayout(this);
        chatWrap.addView(chatScroll, new FrameLayout.LayoutParams(-1, -1));
        final TextView downBtn = new TextView(this);
        downBtn.setText("↓");
        downBtn.setTextSize(17);
        downBtn.setTextColor(0xFF06231B);
        downBtn.setGravity(Gravity.CENTER);
        GradientDrawable dbg = new GradientDrawable();
        dbg.setShape(GradientDrawable.OVAL);
        dbg.setColor(ACC);
        downBtn.setBackground(dbg);
        downBtn.setVisibility(View.GONE);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(38), dp(38));
        dlp.gravity = Gravity.RIGHT | Gravity.BOTTOM;
        dlp.rightMargin = dp(14);
        dlp.bottomMargin = dp(12);
        chatWrap.addView(downBtn, dlp);
        downBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
            }
        });
        jumpBar = new ChatJumpView(this);
        jumpBar.bind(jumpHost, ACC);
        FrameLayout.LayoutParams jlp = new FrameLayout.LayoutParams(dp(30), -1);
        jlp.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        jlp.topMargin = dp(30);
        jlp.bottomMargin = dp(60);
        chatWrap.addView(jumpBar, jlp);
        jumpBar.setVisibility(View.GONE);
        chatScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            public void onScrollChange(View v0, int sx, int sy, int osx, int osy) {
                if (chatScroll.getChildAt(0) == null) {
                    return;
                }
                int gap = chatScroll.getChildAt(0).getBottom() - (chatScroll.getHeight() + sy);
                downBtn.setVisibility(gap > dp(160) ? View.VISIBLE : View.GONE);
                int span = chatScroll.getChildAt(0).getHeight() - chatScroll.getHeight();
                float f = span <= 0 ? 0f : (float) sy / (float) span;
                if (f < 0f) {
                    f = 0f;
                }
                if (f > 1f) {
                    f = 1f;
                }
                flowSub = f;
                if (jumpBar != null) {
                    jumpBar.setSub(f);
                }
                long now = System.currentTimeMillis();
                if (!chatDrag) {
                    return;
                }
                if (!chatMoved) {
                    return;
                }
                if (sy <= dp(3) && flowFrom > 0 && now - flowUpAt > 700) {
                    flowUpAt = now;
                    chatMoved = false;
                    flowGoUp();
                } else if (span > 0 && sy >= span - dp(3) && flowFrom + flowN < flow.size() && now - flowDnAt > 700) {
                    flowDnAt = now;
                    chatMoved = false;
                    flowGoDn();
                }
            }
        });
        chatScroll.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v0, android.view.MotionEvent e0) {
                int a0 = e0.getActionMasked();
                if (a0 == android.view.MotionEvent.ACTION_DOWN) {
                    chatDrag = true;
                    chatMoved = false;
                } else if (a0 == android.view.MotionEvent.ACTION_MOVE) {
                    chatMoved = true;
                } else if (a0 == android.view.MotionEvent.ACTION_UP || a0 == android.view.MotionEvent.ACTION_CANCEL) {
                    chatDrag = false;
                }
                return false;
            }
        });

        final LinearLayout drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable dbg2 = new GradientDrawable();
        dbg2.setCornerRadii(new float[]{dp(16), dp(16), 0, 0, 0, 0, dp(16), dp(16)});
        dbg2.setColor(0xFA07100F);
        dbg2.setStroke(dp(1), 0x5533D6A0);
        drawer.setBackground(dbg2);
        LinearLayout dhead = new LinearLayout(this);
        dhead.setOrientation(LinearLayout.HORIZONTAL);
        dhead.setGravity(Gravity.CENTER_VERTICAL);
        dhead.setPadding(dp(12), dp(9), dp(6), dp(4));
        TextView dtitle = new TextView(this);
        dtitle.setText("执行步骤");
        dtitle.setTextSize(12);
        dtitle.setTextColor(TXT);
        dtitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        dhead.addView(dtitle, new LinearLayout.LayoutParams(0, -2, 1));
        TextView dcopy = sheetBtn("复制");
        dhead.addView(dcopy);
        TextView dclose = sheetBtn("收起");
        dhead.addView(dclose);
        drawer.addView(dhead, new LinearLayout.LayoutParams(-1, -2));
        final ScrollView dscroll = new ScrollView(this);
        final LinearLayout dbox = new LinearLayout(this);
        dbox.setOrientation(LinearLayout.VERTICAL);
        dbox.setPadding(dp(8), dp(2), dp(8), dp(10));
        dscroll.addView(dbox);
        drawer.addView(dscroll, new LinearLayout.LayoutParams(-1, 0, 1));
        FrameLayout.LayoutParams dlp2 = new FrameLayout.LayoutParams(drawerWidth(), -1);
        dlp2.gravity = Gravity.RIGHT;
        drawer.setVisibility(View.GONE);
        stepDrawer = drawer;
        drawerLp = dlp2;
        stepBox = dbox;
        dclose.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setDrawer(false);
            }
        });
        dcopy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ArrayList<Agent.Step> ls = Agent.I == null ? new ArrayList<Agent.Step>() : Agent.I.snapshot();
                StringBuilder sb = new StringBuilder();
                String pl = TaskStore.plan(MainActivity.this);
                if (pl.length() > 0) {
                    sb.append("计划\n").append(pl).append("\n\n");
                }
                for (int i = 0; i < ls.size(); i++) {
                    Agent.Step st = ls.get(i);
                    sb.append(st.ok ? "✓ " : "× ").append(st.n).append(' ').append(st.tool).append(' ')
                            .append(st.ms / 1000.0).append("s  ").append(st.desc).append('\n');
                }
                clipSet(sb.toString());
                Toast.makeText(MainActivity.this, "步骤已复制", Toast.LENGTH_SHORT).show();
            }
        });
        final TextView bar = new TextView(this);
        bar.setTextSize(10.5f);
        bar.setTextColor(0xFF7FD1B9);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(13), dp(3), dp(10), dp(3));
        GradientDrawable bgb = new GradientDrawable();
        bgb.setColor(0x0D33D6A0);
        bgb.setCornerRadius(dp(8));
        bar.setBackground(bgb);
        bar.setText(Run.text());
        runBar = bar;
        bar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                if (sendWaiting()) {
                    nowSend();
                }
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(26));
        blp.setMargins(dp(8), dp(2), dp(8), dp(2));
        v.addView(bar, blp);
        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    String bt = Run.text();
                    String extra = progText();
                    if (extra.length() > 0) {
                        bt = bt + " · " + extra;
                    }
                    if (sendWaiting()) {
                        bt = bt + " · 点这里立即发";
                    }
                    if (!bt.equals(bar.getText().toString())) {
                        bar.setText(bt);
                    }
                    int c = 0xFF7FD1B9;
                    if (Run.phase == Run.FAIL) {
                        c = 0xFFE05555;
                    } else if (Run.phase == Run.STOP) {
                        c = 0xFFC9A227;
                    } else if (Run.phase == Run.DONE) {
                        c = 0xFF48E0A8;
                    } else if (Run.phase == Run.IDLE) {
                        c = 0xFF6B8B96;
                    }
                    if (bar.getCurrentTextColor() != c) {
                        bar.setTextColor(c);
                    }
                    if (!qMsg.isEmpty() && Agent.I != null && !Agent.I.busy) {
                        String nx = qMsg.remove(0);
                        chatAdd("系统", "排队的那句发出去了" + (qMsg.isEmpty() ? "" : "，还剩 " + qMsg.size() + " 句"));
                        Agent.I.send(nx);
                        if (statusDot != null) {
                            statusDot.setText(qMsg.isEmpty() ? "● 就绪" : "● 排队 " + qMsg.size());
                        }
                    }
                    if (Run.phase != guardPhase || Run.lastStep != guardStep) {
                        guardPhase = Run.phase;
                        guardStep = Run.lastStep;
                        guardAt = System.currentTimeMillis();
                    } else if (Run.live()
                            && System.currentTimeMillis() - guardAt > (Run.phase == Run.WAIT ? 300000L : 240000L)) {
                        guardAt = System.currentTimeMillis();
                        Run.end(Run.FAIL, "看着像卡住了");
                        appendLog("连着 4 分钟还在「" + Run.name() + "」，没有新步骤。先按卡住处理，状态复位，不再一直读秒");
                        chatAdd("系统", "有 4 分钟没有任何新步骤，看着像卡住了。我先把状态复位了，别一直读秒空等："
                                + "点「继续」接着跑，或者在「步骤」里长按失败那一步单独重试。");
                        if (Agent.I != null && Agent.I.running) {
                            Agent.I.stop("看起来卡住，自动复位");
                        }
                    }
                    if (wantAwakeTick()) {
                        checkLock();
                    }
                    boolean wantAwake = Run.phase == Run.THINK || Run.phase == Run.EXEC;
                    if (wantAwake != awake) {
                        awake = wantAwake;
                        try {
                            if (wantAwake) {
                                getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            } else {
                                getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            }
                        } catch (Throwable t) {
                        }
                        appendLog(wantAwake ? "任务在跑，屏幕先不熄（跑完自动恢复）" : "任务结束，屏幕常亮已关闭");
                        if (wantAwake) {
                            wakeScreen();
                        }
                    }
                    if (taskLine != null && panel != null && panel.getVisibility() == View.VISIBLE) {
                        taskLine.setText(Task.get().phase() + " · 第 " + Task.get().steps + "/" + Task.get().budget
                                + " 步 · 失败 " + Task.get().fails + " 次 · 回填 " + (Ctx.used / 1000) + "k/"
                                + (Ctx.budget / 1000) + "k 字");
                    }
                    if (msgBox != null && msgBox.getChildCount() > 160) {
                        int cut = msgBox.getChildCount() - 160;
                        for (int q = 0; q < cut; q++) {
                            View old = msgBox.getChildAt(q);
                            if ((lastAiTv != null && old == lastAiTv.getParent()) || (lastAiBox != null && old == lastAiBox.getParent())) {
                                lastAiTv = null;
                                lastAiBox = null;
                                lastAiText = "";
                            }
                            dropMsgIndex(old);
                        }
                        msgBox.removeViews(0, cut);
                        if (!trimmed) {
                            trimmed = true;
                            appendLog("聊天太长了，最前面 " + cut + " 条收进存档（ChatStore 里还有）");
                        }
                    }
                } catch (Throwable t) {
                }
                ui.postDelayed(this, fg ? 300 : 1500);
            }
        }, 900);
        v.addView(chatWrap, new LinearLayout.LayoutParams(-1, 0, 1));

        attachBox = new LinearLayout(this);
        attachBox.setOrientation(LinearLayout.HORIZONTAL);
        attachBox.setPadding(dp(10), 0, dp(10), dp(2));
        attachBox.setVisibility(View.GONE);
        v.addView(attachBox, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout quick = new LinearLayout(this);
        quickBar = quick;
        quick.setOrientation(LinearLayout.HORIZONTAL);
        quick.setPadding(dp(8), 0, dp(8), 0);
        quick.addView(chip("浏览器", new View.OnClickListener() {
            public void onClick(View v) {
                if (bw == null || webUrlNow.length() == 0) {
                    webAskUrl();
                } else {
                    setWebLayer(true);
                }
            }
        }));
        quick.addView(chip("截图", new View.OnClickListener() {
            public void onClick(View x) {
                sendQuick("截取当前屏幕看看");
            }
        }));
        quick.addView(chip("读屏", new View.OnClickListener() {
            public void onClick(View x) {
                sendQuick("读一下当前屏幕，告诉我有什么");
            }
        }));
        quick.addView(chip("接手", new View.OnClickListener() {
            public void onClick(View x) {
                if (Agent.I == null) {
                    chatAdd("系统", "代理还没建好");
                    return;
                }
                Agent.I.takeOver();
            }
        }));
        quick.addView(chip("继续", new View.OnClickListener() {
            public void onClick(View x) {
                sendQuick("继续");
            }
        }));
        quick.addView(chip("停任务", new View.OnClickListener() {
            public void onClick(View x) {
                if (Agent.I != null) {
                    Agent.I.stop("你点了停任务");
                }
            }
        }));
        quick.addView(chip("立即发", new View.OnClickListener() {
            public void onClick(View v) {
                nowSend();
            }
        }));
        quick.addView(chip("算一下", new View.OnClickListener() {
            public void onClick(View v) {
                calcDlg();
            }
        }));
        quick.addView(chip("回首页", new View.OnClickListener() {
            public void onClick(View v) {
                goHome();
            }
        }));
        quick.addView(chip("停回复", new View.OnClickListener() {
            public void onClick(View x) {
                if (Agent.I != null) {
                    Agent.I.stopGen();
                    chatAdd("系统", "已让网页停止生成");
                }
            }
        }));
        quick.addView(chip("多选", new View.OnClickListener() {
            public void onClick(View x) {
                msgPickDlg();
            }
        }));
        quick.addView(chip("导出", new View.OnClickListener() {
            public void onClick(View x) {
                exportChat();
            }
        }));
        quick.addView(chip("复制", new View.OnClickListener() {
            public void onClick(View x) {
                String t = lastAiText == null ? "" : lastAiText.trim();
                if (t.length() == 0) {
                    chatAdd("系统", "还没有可复制的回复");
                    return;
                }
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("ai", t));
                chatAdd("系统", "已复制最后一条回复（" + t.length() + " 字）");
            }
        }));
        quick.addView(chip("诊断", new View.OnClickListener() {
            public void onClick(View x) {
                diagnoseDlg();
            }
        }));
        quick.addView(chip("体检", new View.OnClickListener() {
            public void onClick(View x) {
                webCheckDlg();
            }
        }));
        quick.addView(chip("急救", new View.OnClickListener() {
            public void onClick(View x) {
                rescuePage();
            }
        }));
        quick.addView(chip("清屏", new View.OnClickListener() {
            public void onClick(View x) {
                wipeMsgs();
                lastAiTv = null;
                lastAiText = "";
                lastAiShown = "";
                chatAdd("系统", "已清空屏幕，存档还在（要连存档清用「更多 → 清空对话」）");
            }
        }));
        quick.addView(chip("API", new View.OnClickListener() {
            public void onClick(View x) {
                apiPage();
            }
        }));
        quick.addView(chip("出图", new View.OnClickListener() {
            public void onClick(View x) {
                artPromptDlg();
            }
        }));
        quick.addView(chip("编队", new View.OnClickListener() {
            public void onClick(View x) {
                crewPage();
            }
        }));
        crewBarRow = new LinearLayout(this);
        crewBarRow.setOrientation(LinearLayout.HORIZONTAL);
        crewBarRow.setPadding(dp(8), 0, dp(8), 0);
        crewBar = new android.widget.HorizontalScrollView(this);
        crewBar.setHorizontalScrollBarEnabled(false);
        crewBar.setFillViewport(false);
        crewBar.addView(crewBarRow, new android.widget.FrameLayout.LayoutParams(-2, dp(30)));
        crewBar.setVisibility(View.GONE);
        v.addView(crewBar, new LinearLayout.LayoutParams(-1, dp(30)));
        featRow = new LinearLayout(this);
        featRow.setOrientation(LinearLayout.HORIZONTAL);
        featRow.setPadding(dp(8), 0, dp(8), 0);
        featHs = new android.widget.HorizontalScrollView(this);
        featHs.setHorizontalScrollBarEnabled(false);
        featHs.setFillViewport(false);
        featHs.addView(featRow, new android.widget.FrameLayout.LayoutParams(-2, dp(32)));
        featHs.setVisibility(View.GONE);
        v.addView(featHs, new LinearLayout.LayoutParams(-1, dp(32)));
        ui.postDelayed(new Runnable() {
            public void run() {
                try {
                    featRefresh();
                } catch (Throwable t) {
                }
                ui.postDelayed(this, 6000L);
            }
        }, 3200L);

        android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setFillViewport(false);
        addMine(quick);
        hsv.addView(quick, new android.widget.FrameLayout.LayoutParams(-2, dp(34)));
        v.addView(hsv, new LinearLayout.LayoutParams(-1, dp(34)));

        capHolder = new LinearLayout(this);
        capHolder.setOrientation(LinearLayout.HORIZONTAL);
        capHolder.setPadding(dp(8), 0, dp(8), 0);
        capHs = new android.widget.HorizontalScrollView(this);
        capHs.setHorizontalScrollBarEnabled(false);
        capHs.addView(capHolder, new android.widget.FrameLayout.LayoutParams(-2, dp(30)));
        capHs.setVisibility(View.GONE);
        v.addView(capHs, new LinearLayout.LayoutParams(-1, dp(30)));
        ui.postDelayed(new Runnable() {
            public void run() {
                capRefresh();
            }
        }, 9000L);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(2), dp(8), dp(8));

        TextView plus = new TextView(this);
        plus.setText("+");
        plus.setTextColor(TXT);
        plus.setTextSize(24);
        plus.setGravity(Gravity.CENTER);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(CARD);
        pb.setCornerRadius(dp(12));
        plus.setBackground(pb);
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                attachDlg();
            }
        });
        row.addView(plus, sizePx(42, 44));

        chatInput = new EditText(this);
        chatInput.setHint("");
        chatInput.setTextColor(TXT);
        chatInput.setHintTextColor(SUB);
        chatInput.setTextSize(cfg.font);
        chatInput.setMinHeight(dp(44));
        chatInput.setMaxLines(4);
        chatInput.setFocusableInTouchMode(true);
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(CARD);
        ib.setCornerRadius(dp(12));
        chatInput.setBackground(ib);
        chatInput.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, -2, 1);
        ilp.setMargins(dp(6), 0, dp(6), 0);
        row.addView(chatInput, ilp);
        chatInput.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence cs, int a, int b, int c) {
                lastTypeAt = System.currentTimeMillis();
            }

            public void afterTextChanged(android.text.Editable e) {
                try {
                    getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("draft", e.toString()).apply();
                } catch (Throwable t) {
                }
            }
        });
        chatInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView tv2, int action, android.view.KeyEvent e) {
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEND || (e != null && e.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER && e.getAction() == android.view.KeyEvent.ACTION_DOWN)) {
                    sendFromChat();
                    return true;
                }
                return false;
            }
        });

        View sendBtnV = btn("发送", ACC, new View.OnClickListener() {
            public void onClick(View x) {
                sendFromChat();
            }
        });
        sendBtnV.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View x) {
                startVoice();
                return true;
            }
        });
        row.addView(sendBtnV, sizePx(62, 44));
        v.addView(row, new LinearLayout.LayoutParams(-1, -2));

        if (!pollStarted) {
            pollStarted = true;
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(6000);
                    } catch (Throwable t) {
                    }
                    while (true) {
                        try {
                            Thread.sleep(2500);
                        } catch (Throwable t) {
                        }
                        try {
                            pollReply();
                        } catch (Throwable t2) {
                        }
                    }
                }
            }, "tyxy-poll");
        }
        return v;
    }

    View dot = null;

    View healthDot() {
        dot = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(PageGuard.color());
        dot.setBackground(g);
        dot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                webHealthDlg();
            }
        });
        return dot;
    }

    void paintDot() {
        if (dot == null) {
            return;
        }
        try {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(PageGuard.color());
            dot.setBackground(g);
            dot.animate().scaleX(1.5f).scaleY(1.5f).setDuration(110).withEndAction(new Runnable() {
                public void run() {
                    if (dot != null) {
                        dot.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
                    }
                }
            }).start();
        } catch (Throwable t) {
        }
    }

    void webHealthDlg() {
        if (wv == null) {
            chatAdd("系统", "网页还没起来");
            return;
        }
        PageGuard.check(wv, true, new PageGuard.Cb() {
            public void on(int st, String why, String raw) {
                paintDot();
                sheetDlg("网页体检 · " + PageGuard.label(), PageGuard.report());
            }
        });
    }

    int badStreak = 0;
    long lastAutoReload = 0;
    boolean loginHinted = false;

    void guardTick() {
        if (!fg || isFinishing() || wv == null) {
            return;
        }
        PageGuard.check(wv, false, new PageGuard.Cb() {
            public void on(int st, String why, String raw) {
                paintDot();
                if (st == PageGuard.OK || st == PageGuard.WARN) {
                    badStreak = 0;
                    loginHinted = false;
                    return;
                }
                if (st == PageGuard.LOGIN) {
                    if (!loginHinted) {
                        loginHinted = true;
                        chatAdd("系统", "网页像是退回登录页了。点右上「网页」看一眼，登录完这条就自己好。");
                    }
                    badStreak = 0;
                    return;
                }
                badStreak++;
                if (badStreak >= 3 && wv != null && System.currentTimeMillis() - lastAutoReload > 300000) {
                    lastAutoReload = System.currentTimeMillis();
                    badStreak = 0;
                    appendLog("网页连着 3 次不对劲，自动重载一次");
                    chatAdd("系统", "网页连着 3 次没回应，已自动重载。要是还不行，点圆点看体检详情。");
                    wv.reload();
                }
            }
        });
    }

    LinearLayout.LayoutParams sizePx(int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(w), dp(h));
        p.setMargins(dp(3), 0, dp(3), 0);
        return p;
    }

    void startVoice() {
        try {
            Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "说完自动放进输入框");
            startActivityForResult(i, REQ_VOICE);
        } catch (Throwable t) {
            appendLog("没有可用的语音识别（" + t.getClass().getSimpleName() + "），长按发送是语音输入");
            Toast.makeText(this, "这台机器没装语音识别服务，只能打字", Toast.LENGTH_LONG).show();
        }
    }

    boolean sendWaiting() {
        try {
            if (qMsg.size() > 0) {
                return true;
            }
            if (sendingUser) {
                return true;
            }
            return Rate.pausing();
        } catch (Throwable t) {
            return false;
        }
    }

    String siteSetTag(String host) {
        try {
            String sid = com.tyxy.agent.core.ScriptPool.bindOf(this, host);
            if (com.tyxy.agent.core.ScriptPool.BASE.equals(sid)) {
                return "　〔基础脚本〕";
            }
            com.tyxy.agent.core.ScriptPool.Meta sm = com.tyxy.agent.core.ScriptPool.meta(this, sid);
            String nm = sm == null || sm.name.length() == 0 ? sid : sm.name;
            return "　〔" + nm + "〕";
        } catch (Throwable t) {
            return "";
        }
    }

    String siteMark(String host) {
        String n = Cfg.siteNote(this, host);
        if (n.length() == 0) {
            return "";
        }
        String[] p = n.split("\\|");
        if (p.length < 1) {
            return "";
        }
        if ("0".equals(p[0])) {
            return "　✓";
        }
        if ("9".equals(p[0])) {
            return "　×";
        }
        return "　!";
    }

    void siteDlg() {
        final Site[] all = Site.all();
        final java.util.ArrayList<String[]> fav = Cfg.favList(this);
        final String curHost = Site.host(Site.home(this));
        final java.util.List<Sheet.Card> cards = new java.util.ArrayList<Sheet.Card>();
        cards.add(new Sheet.Card("独立空间 / 电脑环境 / 本地 API", "身份、桌面形态、本地 API 都在设置里",
                new String[]{"打开设置"},
                new Runnable[]{ new Runnable() { public void run() { settingsPage(); } } },
                new boolean[]{true}));
        cards.add(new Sheet.Card("常用站批量管理", "批量收藏、批量移出常用站，一次勾选多个",
                new String[]{"批量管理"},
                new Runnable[]{ new Runnable() { public void run() { siteBatchDlg(); } } },
                new boolean[]{true}));
        if (fav.size() > 0) {
            cards.add(new Sheet.Card("我的常用站 · " + fav.size(), ""));
            for (int i = 0; i < fav.size(); i++) {
                final String n = fav.get(i)[0], u = fav.get(i)[1], h = Site.host(u);
                cards.add(siteCard(n, u, h, h.equals(curHost), new Runnable() {
                    public void run() { favMenu(n, u); }
                }));
            }
        }
        cards.add(new Sheet.Card("换站点", ""));
        int last = -1;
        for (int i = 0; i < all.length; i++) {
            final int fi = i;
            int t = Site.tier(all[i].home);
            if (t != last) {
                last = t;
                int n = 0;
                for (int j = 0; j < all.length; j++) {
                    if (Site.tier(all[j].home) == t) {
                        n++;
                    }
                }
                cards.add(new Sheet.Card(Site.tierName(t) + " · " + n + " 个", ""));
            }
            final String home = all[i].home;
            final String h = Site.host(home);
            cards.add(siteCard(all[i].name, home, h, h.equals(curHost), new Runnable() {
                public void run() { siteMenu(fi); }
            }));
        }
        cards.add(new Sheet.Card("自定义网站网址", "填入任意 AI 对话页网址",
                new String[]{"添加"},
                new Runnable[]{ new Runnable() { public void run() { siteCustom(); } } },
                new boolean[]{true}));
        Sheet.cards(this, "对话站点 · " + all.length + " 个",
                "现在：" + Site.label(this)
                        + "\n排在前面的都能直接聊，要登录的排中间，打不开的和要梯子的排最后；点卡片看详情，按钮直接操作。",
                cards);
    }

    Sheet.Card siteCard(String name, String home, final String host, boolean current, final Runnable open) {
        String nt = "";
        int t = Site.tier(home);
        if (t != Site.T_FREE) {
            nt = Site.note(home);
            if (t == Site.T_BLOCK) {
                nt = Site.tip(home);
                if (nt.length() > 26) {
                    nt = nt.substring(0, 26) + "…";
                }
            }
        }
        String sub = host + siteMark(host) + siteSetTag(host) + (current ? "　· 当前" : "")
                + (nt.length() > 0 ? "　" + nt : "");
        Runnable sw = new Runnable() {
            public void run() { switchSite(home); }
        };
        Runnable fix = new Runnable() {
            public void run() {
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        final String r = siteTool("fix", "", "");
                        runOnUiThread(new Runnable() {
                            public void run() { chatAdd("系统", "校准结果：\n" + r); }
                        });
                    }
                }, "tyxy-autofix");
            }
        };
        Runnable pool = new Runnable() {
            public void run() { scriptPoolPick(host); }
        };
        Sheet.Card c = new Sheet.Card(name, sub,
                new String[]{"切换", "校准", "脚本集"},
                new Runnable[]{sw, fix, pool},
                new boolean[]{true, false, false});
        c.open = open;
        return c;
    }

    void fieldDlg() {
        final String box = com.tyxy.agent.core.Box.current(this);
        final org.json.JSONObject o = com.tyxy.agent.core.Box.now(this).toJson();
        final String[] keys = new String[]{"ua", "model", "android", "chrome", "sw", "sh", "dpr", "cores", "mem", "plat", "touch", "uap", "uapv", "gpu"};
        String[] names = new String[]{"UA（整条）", "机型", "Android 版本", "Chrome 主版本", "屏宽", "屏高", "像素比 dpr", "CPU 核数", "内存 G", "navigator.platform", "触摸点数", "UA-CH platform", "platformVersion", "GPU 串"};
        String[] it = new String[keys.length];
        for (int i = 0; i < keys.length; i++) {
            String v = o.optString(keys[i], "");
            if (v.length() > 34) {
                v = v.substring(0, 34) + "…";
            }
            it[i] = names[i] + "：" + v;
        }
        Sheet.list(this, "手改身份 · " + box, "点一项改一项，改完只固定这一项，其余还是自动生成的那台。\n全部清掉用上一页最后一项。",
                it, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final String kk = keys[w];
                        final EditText et = new EditText(MainActivity.this);
                        et.setSingleLine(kk.equals("ua") || kk.equals("gpu") ? false : true);
                        et.setText(String.valueOf(o.opt(kk)));
                        et.setTextSize(12);
                        et.setTextColor(TXT);
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("改 " + kk)
                                .setView(et)
                                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d2, int w2) {
                                        String r = com.tyxy.agent.core.Box.setField(MainActivity.this, box, kk, et.getText().toString());
                                        toastMsg(r.length() > 80 ? r.substring(0, 80) + "…" : r);
                                        com.tyxy.agent.core.Box.reload();
                                        capRefresh();
                                    }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                    }
                });
    }

    void apiDlg() {
        final boolean on0 = com.tyxy.agent.core.Api.running();
        String[] it = new String[]{
                on0 ? "关掉服务" : "现在开（默认端口 " + com.tyxy.agent.core.Api.savedPort(this) + "）",
                "改端口…",
                "设访问密码…",
                "复制 base_url",
                "复制 curl 示例",
                "浏览器打开验证页",
                "空闲自动关…（现在：" + (com.tyxy.agent.core.Api.idleMin(this) == 0 ? "关" : com.tyxy.agent.core.Api.idleMin(this) + " 分钟") + "）",
                "看接口清单"};
        Sheet.list(this, "本地 API · " + (on0 ? "运行中" : "没开"),
                com.tyxy.agent.core.Api.info(this)
                        + "\n\n把这一站的网页 AI 变成一个 OpenAI 兼容接口，同一 Wi-Fi 下的任何 Agent（Cherry Studio、NextChat、ChatBox、别的小龙虾）填上 base_url 和 key 就能用。\n"
                        + "一次只处理一条，网页输入框只有一个；本机 AI 正在跑的时候会返回 429，等它跑完再调。",
                it, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            if (on0) {
                                toastMsg(com.tyxy.agent.core.Api.stop());
                            } else {
                                String r = com.tyxy.agent.core.Api.start(MainActivity.this, 0);
                                toastMsg(r.length() > 120 ? r.substring(0, 120) + "…" : r);
                                appendLog(r);
                            }
                            apiDlg();
                            return;
                        }
                        if (w == 1) {
                            final EditText et = new EditText(MainActivity.this);
                            et.setSingleLine(true);
                            et.setText(String.valueOf(com.tyxy.agent.core.Api.savedPort(MainActivity.this)));
                            et.setTextColor(TXT);
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("API 端口")
                                    .setMessage("1024~65500。改完要重开服务才生效。")
                                    .setView(et)
                                    .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d2, int w2) {
                                            try {
                                                int v = Integer.parseInt(et.getText().toString().trim());
                                                if (v < 1024 || v > 65500) {
                                                    toastMsg("端口要给 1024~65500");
                                                    return;
                                                }
                                                com.tyxy.agent.core.Api.savePort(MainActivity.this, v);
                                                toastMsg("端口记成 " + v + "，重开服务生效");
                                                apiDlg();
                                            } catch (Throwable t) {
                                                toastMsg("不是数字");
                                            }
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                            return;
                        }
                        if (w == 2) {
                            final EditText et = new EditText(MainActivity.this);
                            et.setSingleLine(true);
                            et.setText(com.tyxy.agent.core.Api.key(MainActivity.this));
                            et.setHint("留空 = 不设密码");
                            et.setTextColor(TXT);
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("访问密码")
                                    .setMessage("设了以后调用方要带 Authorization: Bearer <密码>。局域网里建议设一个。")
                                    .setView(et)
                                    .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d2, int w2) {
                                            com.tyxy.agent.core.Api.setKey(MainActivity.this, et.getText().toString().trim());
                                            toastMsg("存好了");
                                            apiDlg();
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                            return;
                        }
                        if (w == 3) {
                            String u = com.tyxy.agent.core.Api.base(MainActivity.this);
                            try {
                                android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                cb.setPrimaryClip(android.content.ClipData.newPlainText("base", u));
                                toastMsg("已复制 " + u);
                            } catch (Throwable t) {
                            }
                            return;
                        }
                        if (w == 4) {
                            String u = com.tyxy.agent.core.Api.base(MainActivity.this);
                            String k2 = com.tyxy.agent.core.Api.key(MainActivity.this);
                            String curl = "curl " + u + "/chat/completions -H \"Content-Type: application/json\""
                                    + (k2.length() > 0 ? " -H \"Authorization: Bearer " + k2 + "\"" : "")
                                    + " -d '{\"model\":\"lizard-agent\",\"messages\":[{\"role\":\"user\",\"content\":\"你好\"}]}'";
                            try {
                                android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                cb.setPrimaryClip(android.content.ClipData.newPlainText("curl", curl));
                                toastMsg("curl 已复制");
                            } catch (Throwable t) {
                            }
                            appendLog(curl);
                            return;
                        }
                        if (w == 6) {
                            final EditText et = new EditText(MainActivity.this);
                            et.setSingleLine(true);
                            et.setText(String.valueOf(com.tyxy.agent.core.Api.idleMin(MainActivity.this)));
                            et.setTextColor(TXT);
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("空闲自动关")
                                    .setMessage("多少分钟没有请求就自动关掉服务。0 = 不自动关。\n省电，也防忘记关。")
                                    .setView(et)
                                    .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d3, int w3) {
                                            try {
                                                int v = Integer.parseInt(et.getText().toString().trim());
                                                com.tyxy.agent.core.Api.setIdle(MainActivity.this, v);
                                                toastMsg(v == 0 ? "不自动关了" : "空闲 " + v + " 分钟自动关");
                                                apiDlg();
                                            } catch (Throwable t) {
                                                toastMsg("不是数字");
                                            }
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                            return;
                        }
                        if (w == 5) {
                            if (!com.tyxy.agent.core.Api.running()) {
                                toastMsg("先开服务");
                                return;
                            }
                            openBrowser("http://127.0.0.1:" + com.tyxy.agent.core.Api.savedPort(MainActivity.this) + "/", true);
                            return;
                        }
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("接口清单")
                                .setMessage("GET  /v1/models\nPOST /v1/chat/completions（stream=true 走增量）\nGET  /api/state\nGET  /api/last\nPOST /api/send\nGET  /health\n\nopenai 兼容用法：base_url=" + com.tyxy.agent.core.Api.base(MainActivity.this) + "，model 随便填。")
                                .setPositiveButton("复制全文", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d2, int w2) {
                                        try {
                                            android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                            cb.setPrimaryClip(android.content.ClipData.newPlainText("api", com.tyxy.agent.core.Api.info(MainActivity.this)));
                                            toastMsg("已复制");
                                        } catch (Throwable t) {
                                        }
                                    }
                                })
                                .setNegativeButton("关闭", null)
                                .show();
                    }
                });
    }

    void shapeDlg() {
        final String box = com.tyxy.agent.core.Box.current(this);
        final boolean d0 = com.tyxy.agent.core.Box.isDesk(this, box);
        String[] it = new String[]{"手机身份（省内存，界面常被简化）", "电脑环境（桌面身份，站点给完整版）", "手改身份（逐项自己填）…", "看这台机器现在的完整身份", "全部清掉，回到自动生成"};
        Sheet.list(this, "电脑环境 / 手机身份", "空间：「" + box + "」现在 " + (d0 ? "电脑环境" : "手机身份")
                + "\n换形态会换掉 UA、UA-CH、platform、核数内存、屏幕、触点数、GPU 串，并重开页面；登录态不变。", it, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 2) {
                    fieldDlg();
                    return;
                }
                if (w == 4) {
                    toastMsg(com.tyxy.agent.core.Box.ovClear(MainActivity.this, box));
                    com.tyxy.agent.core.Box.reload();
                    return;
                }
                if (w == 3) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("这台机器现在的身份")
                            .setMessage(com.tyxy.agent.core.Box.personaText(MainActivity.this))
                            .setPositiveButton("复制全文", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    try {
                                        android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                        cb.setPrimaryClip(android.content.ClipData.newPlainText("persona", com.tyxy.agent.core.Box.personaText(MainActivity.this)));
                                        toastMsg("已复制");
                                    } catch (Throwable t) {
                                    }
                                }
                            })
                            .setNegativeButton("关闭", null)
                            .show();
                    return;
                }
                boolean want = w == 1;
                if (want == d0) {
                    toastMsg("已经是这个形态了，没动");
                    return;
                }
                com.tyxy.agent.core.Box.setDesk(MainActivity.this, box, want);
                applyShape(Agent.WV, want);
                com.tyxy.agent.core.Box.reload();
                toastMsg(want ? "已切到电脑环境，页面重开中" : "已切回手机身份，页面重开中");
                capRefresh();
            }
        });
    }

    java.util.ArrayList<String[]> capBoth() {
        java.util.ArrayList<String[]> out = new java.util.ArrayList<String[]>();
        if (Agent.I == null) {
            return out;
        }
        try {
            String raw = Agent.I.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.togs?window.Tyxy.togs(true):'[]')}catch(e){return '[]'}})()", 3500);
            String j2 = raw == null ? "" : raw.trim();
            if (j2.startsWith("\"")) {
                j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
            }
            if (j2.length() > 2) {
                org.json.JSONArray arr = new org.json.JSONArray(j2);
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    String nm = o.optString("n");
                    if (nm.length() == 0) {
                        continue;
                    }
                    String stt = o.isNull("on") ? "-1" : (o.optBoolean("on", false) ? "1" : "0");
                    out.add(new String[]{nm, stt});
                }
            }
        } catch (Throwable t) {
        }
        if (out.size() > 0) {
            return out;
        }
        try {
            String raw = Agent.I.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.feat?window.Tyxy.feat():'[]')}catch(e){return '[]'}})()", 3000);
            String j2 = raw == null ? "" : raw.trim();
            if (j2.startsWith("\"")) {
                j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
            }
            if (j2.length() > 2) {
                org.json.JSONArray arr = new org.json.JSONArray(j2);
                for (int i = 0; i < arr.length(); i++) {
                    String nm = arr.optString(i, "");
                    if (nm.length() > 0) {
                        out.add(new String[]{nm, "-1"});
                    }
                }
            }
        } catch (Throwable t2) {
        }
        if (out.size() > 0) {
            return out;
        }
        try {
            String js = "(function(){try{"
                    + "var R=[];var seen={};"
                    + "function nm(e){var a=e.getAttribute&&(e.getAttribute('aria-label')||e.getAttribute('title')||e.getAttribute('data-tip'));if(a&&a.length)return a.trim();var t=(e.innerText||e.textContent||'').replace(/\\s+/g,' ').trim();return t;}"
                    + "var q=document.querySelectorAll('button,[role=button],a[class*=btn],[class*=button],[class*=tool],[class*=act]');"
                    + "for(var i=0;i<q.length&&R.length<14;i++){var e=q[i];"
                    + "try{var r=e.getBoundingClientRect();if(r.width<10||r.height<8)continue;var st=getComputedStyle(e);if(st.display=='none'||st.visibility=='hidden'||st.opacity=='0')continue;}catch(x1){continue;}"
                    + "var t=nm(e);if(!t||t.length<1||t.length>14)continue;if(/\\n/.test(t))continue;"
                    + "if(seen[t])continue;seen[t]=1;R.push(t);}"
                    + "return JSON.stringify(R);}catch(e){return '[]'}})()";
            String raw = Agent.I.readJs(js, 3600);
            String j2 = raw == null ? "" : raw.trim();
            if (j2.startsWith("\"")) {
                j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
            }
            if (j2.length() > 2) {
                org.json.JSONArray arr = new org.json.JSONArray(j2);
                for (int i = 0; i < arr.length(); i++) {
                    String nm = arr.optString(i, "");
                    if (nm.length() > 0) {
                        out.add(new String[]{nm, "-1"});
                    }
                }
            }
        } catch (Throwable t3) {
        }
        return out;
    }

    LinearLayout capHolder;
    android.widget.HorizontalScrollView capHs;
    volatile long capAt;

    void capRefresh() {
        if (capHs == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - capAt < 1500L) {
            return;
        }
        capAt = now;
        com.tyxy.agent.core.Tasks.run("cap-scan", new Runnable() {
            public void run() {
                final java.util.ArrayList<String[]> cp = capBoth();
                uiDo(new Runnable() {
                    public void run() {
                        capFill(cp);
                    }
                });
            }
        });
    }

    void capFill(java.util.ArrayList<String[]> cp) {
        if (capHolder == null || capHs == null) {
            return;
        }
        capHolder.removeAllViews();
        if (cp == null || cp.size() == 0) {
            capHs.setVisibility(View.GONE);
            return;
        }
        for (int i = 0; i < cp.size(); i++) {
            final String nm = cp.get(i)[0];
            String stt = cp.get(i)[1];
            String lab = ("1".equals(stt) ? "● " : ("0".equals(stt) ? "○ " : "")) + nm;
            TextView c = chip(lab, new View.OnClickListener() {
                public void onClick(View x) {
                    toastMsg("点「" + nm + "」…");
                    com.tyxy.agent.core.Tasks.run("cap-tap", new Runnable() {
                        public void run() {
                            String r = siteTool("tap", nm, "");
                            final String rr = r == null ? "" : r;
                            uiDo(new Runnable() {
                                public void run() {
                                    chatAdd("系统", rr.length() > 300 ? rr.substring(0, 300) + "…" : rr);
                                }
                            });
                            capAt = 0L;
                            capRefresh();
                        }
                    });
                }
            });
            if ("1".equals(stt)) {
                c.setTextColor(ACC);
            }
            capHolder.addView(c);
        }
        capHs.setVisibility(View.VISIBLE);
    }

    void boxDlg() {
        final java.util.ArrayList<String> nn = com.tyxy.agent.core.Box.names(this);
        String cur = com.tyxy.agent.core.Box.current(this);
        final String[] items = new String[nn.size() + 2];
        for (int i = 0; i < nn.size(); i++) {
            com.tyxy.agent.core.Persona pp = com.tyxy.agent.core.Box.persona(this, nn.get(i));
            items[i] = nn.get(i) + (nn.get(i).equals(cur) ? " ← 现在这里" : "")
                    + (pp != null ? "　" + pp.brief() : "");
        }
        items[nn.size()] = "新建一个独立空间";
        items[nn.size() + 1] = "删掉某个独立空间";
        Sheet.list(this, "独立空间",
                "每个空间有自己的一份 cookie、缓存、本地存储和设备指纹，互相看不见。\n"
                        + "用处：某个站按「本地记的次数」给你限流时，换一个空间就重新算；换完还限，那就是按 IP 算的，得换网络。\n"
                        + "存档机制：切走时会把当前空间的登录凭据存起来，切回来还在。",
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w < 0) {
                            return;
                        }
                        if (w < nn.size()) {
                            final String nm = nn.get(w);
                            if (nm.equals(com.tyxy.agent.core.Box.current(MainActivity.this))) {
                                toastMsg("已经在这个空间里了");
                                return;
                            }
                            toastMsg("正在切到「" + nm + "」…");
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    String r = com.tyxy.agent.core.Box.switchTo(MainActivity.this, nm);
                                    final boolean dk = com.tyxy.agent.core.Box.isDesk(MainActivity.this, nm);
                                    uiDo(new Runnable() {
                                        public void run() {
                                            applyShape(Agent.WV, dk);
                                            capRefresh();
                                        }
                                    });
                                    chatAdd("系统", r);
                                }
                            }, "tyxy-box-switch");
                            return;
                        }
                        if (w == nn.size()) {
                            boxNewDlg();
                            return;
                        }
                        boxDelDlg(nn);
                    }
                });
    }

    void boxNewDlg() {
        final EditText et = new EditText(this);
        et.setHint("给这个空间起个名，比如 空间2");
        et.setText("空间" + (com.tyxy.agent.core.Box.names(this).size() + 1));
        new AlertDialog.Builder(this)
                .setTitle("新建独立空间")
                .setMessage("会清掉当前页的 cookie / 缓存 / 表单 / 本地存储，并换一套设备指纹，然后重开默认站。\n当前空间的登录凭据会先存档，不会丢。")
                .setView(et)
                .setPositiveButton("建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final String nm = et.getText().toString().trim();
                        if (nm.length() == 0) {
                            toastMsg("名字不能空");
                            return;
                        }
                        toastMsg("正在新建…");
                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                            public void run() {
                                int bq = Agent.I == null ? -1 : Agent.I.quotaProbe();
                                String r = com.tyxy.agent.core.Box.newBox(MainActivity.this, nm);
                                String q = com.tyxy.agent.core.Box.probeQuota(MainActivity.this, bq, true);
                                chatAdd("系统", r + "\n" + q);
                            }
                        }, "tyxy-box-new");
                    }
                })
                .setNegativeButton("不建", null)
                .show();
    }

    void boxDelDlg(final java.util.ArrayList<String> nn) {
        final java.util.ArrayList<String> cand = new java.util.ArrayList<String>();
        for (int i = 0; i < nn.size(); i++) {
            if (!com.tyxy.agent.core.Box.DEF.equals(nn.get(i))) {
                cand.add(nn.get(i));
            }
        }
        if (cand.size() == 0) {
            toastMsg("只有默认空间，没有可删的");
            return;
        }
        final String[] items = cand.toArray(new String[cand.size()]);
        Sheet.list(this, "删哪个", "只删这个空间的存档凭据，不影响别的空间", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                        if (w >= 0 && w < items.length) {
                            toastMsg(com.tyxy.agent.core.Box.del(MainActivity.this, items[w]));
                        }
                    }
                });
    }

    void siteMenu(final int idx) {
        final Site[] all = Site.all();
        if (idx < 0 || idx >= all.length) {
            return;
        }
        siteMenu(all[idx]);
    }

    void siteMenu(final Site st) {
        if (st == null) {
            return;
        }
        final String host = Site.host(st.home);
        String note = "";
        String chat = "";
        try {
            note = Cfg.siteNote(this, host);
        } catch (Throwable t) {
            note = "";
        }
        try {
            chat = Cfg.chatOf(this, host);
        } catch (Throwable t2) {
            chat = "";
        }
        StringBuilder info = new StringBuilder();
        info.append("入口：").append(st.home).append('\n');
        info.append("这一站：").append(Site.tierName(Site.tier(st.home))).append('\n');
        String stTip = Site.tip(st.home);
        if (stTip.length() > 0) {
            info.append("说明：").append(stTip).append('\n');
        }
        info.append("档案：").append(com.tyxy.agent.site.SiteBook.brief(st.home)).append('\n');
        String lvT = Cfg.siteLiveText(this, host);
        info.append("这台手机上：").append(lvT.length() > 0
                ? "真发出过、也收到过回复（" + lvT + "）"
                : "还没真收到过回复（只验到页面结构，不算通）").append('\n');
        if (note.length() > 0) {
            info.append("上次体检：").append(note).append('\n');
        }
        if (chat.length() > 0) {
            info.append("记住的对话页：").append(chat).append('\n');
        }
        String learned0 = "";
        try {
            learned0 = Cfg.siteHome(this, host);
        } catch (Throwable t3) {
            learned0 = "";
        }
        if (learned0.length() > 0) {
            info.append("学到的真实入口：").append(learned0).append('\n');
        }
        String spId = com.tyxy.agent.core.ScriptPool.bindOf(this, host);
        com.tyxy.agent.core.ScriptPool.Meta spm = com.tyxy.agent.core.ScriptPool.meta(this, spId);
        info.append("脚本集：").append(spm == null ? spId : spm.name).append('\n');
        info.append("现在这一站：").append(Site.label(this)).append('\n');
        final boolean favd = Cfg.favHas(MainActivity.this, st.home);
        final String[] items = new String[]{
                "切到这一站",
                "切过去并立刻校准（认输入框 / 发送键 / 回复区）",
                "只校准当前这一站（不换站）",
                "忘掉这一站学过的位置（读错、发错、按键点错时用）",
                "复制这一站的主页地址",
                "忘掉学到的入口（想回到默认首页时用）",
                "带着本机记录换到这一站，到了自动接着聊（接力）",
                "换绑这一站用的脚本集",
                "卸下脚本集（回到基础脚本）",
                favd ? "从常用站移除" : "★ 收藏这一站"
        };
        Sheet.list(this, st.name + "　" + host, info.toString() + "\n校准学到的位置会一直记住，换回来还在；一站只记一份，不影响别的站。",
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            switchSite(st.home);
                        } else if (w == 1) {
                            switchSite(st.home);
                            chatAdd("系统", "正在切到 " + st.name + "，页面好了我自动校准一次");
                            ui.postDelayed(new Runnable() {
                                public void run() {
                                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                                        public void run() {
                                            final String r = siteTool("fix", "", "");
                                            runOnUiThread(new Runnable() {
                                                public void run() {
                                                    chatAdd("系统", "校准结果（" + st.name + "）：\n" + r);
                                                }
                                            });
                                        }
                                    }, "tyxy-autofix");
                                }
                            }, 9000L);
                        } else if (w == 2) {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = siteTool("fix", "", "");
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            chatAdd("系统", "校准结果（当前这一站）：\n" + r);
                                        }
                                    });
                                }
                            }, "tyxy-autofix");
                        } else if (w == 3) {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = siteTool("forget", "", "");
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            chatAdd("系统", r);
                                        }
                                    });
                                }
                            }, "tyxy-forget");
                        } else if (w == 4) {
                            copy(st.home);
                            toastMsg("地址已复制：" + st.home);
                        } else if (w == 5) {
                            Cfg.siteHomeDel(MainActivity.this, host);
                            chatAdd("系统", "已忘掉 " + st.name + " 学到的入口，下次从默认首页 " + st.home + " 进");
                        } else if (w == 6) {
                            relayTo(st.name, "all", true);
                        } else if (w == 7) {
                            scriptPoolPick(host);
                        } else if (w == 8) {
                            String r = com.tyxy.agent.core.ScriptPool.unbind(MainActivity.this, host);
                            toastMsg(r);
                            if (Agent.I != null) {
                                inject(true);
                            }
                            injectWebJs();
                        } else if (w == 9) {
                            if (favd) {
                                Cfg.favDel(MainActivity.this, st.home);
                                toastMsg("已从常用站移除");
                            } else {
                                Cfg.favAdd(MainActivity.this, st.name, st.home);
                                toastMsg("已收藏到常用站");
                            }
                        }
                    }
                });
    }

    void siteCustom() {
        final EditText ed = new EditText(this);
        ed.setHint("https://example.com/");
        ed.setText(cfg.home == null ? "" : cfg.home);
        ed.setTextSize(13);
        ed.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("自定义站点首页")
                .setView(ed)
                .setPositiveButton("用这个", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = ed.getText().toString().trim();
                        if (!v.startsWith("http")) {
                            toastMsg("要 http:// 或 https:// 开头的完整网址");
                            return;
                        }
                        switchSite(v);
                        if (!Cfg.favHas(MainActivity.this, v)) {
                            Cfg.favAdd(MainActivity.this, Site.host(v), v);
                            toastMsg("已加到常用站，下次在站点列表顶部直接点");
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void pickSite(final String cur, final TextCb cb) {
        final Site[] all = Site.all();
        java.util.ArrayList<String> it = new java.util.ArrayList<String>();
        java.util.ArrayList<Integer> map = new java.util.ArrayList<Integer>();
        int last = -1;
        for (int i = 0; i < all.length; i++) {
            int t = Site.tier(all[i].home);
            if (t != last) {
                last = t;
                int n = 0;
                for (int j = 0; j < all.length; j++) {
                    if (Site.tier(all[j].home) == t) {
                        n++;
                    }
                }
                it.add("── " + Site.tierName(t) + " · " + n + " 个 ──");
                map.add(Integer.valueOf(-1));
            }
            String mark = all[i].home.equalsIgnoreCase(cur) ? " · 当前" : "";
            it.add(all[i].name + "　" + Site.host(all[i].home) + siteSetTag(Site.host(all[i].home)) + mark);
            map.add(Integer.valueOf(i));
        }
        it.add("自定义网址…");
        map.add(Integer.valueOf(-2));
        final String[] items = it.toArray(new String[0]);
        final int[] idx = new int[map.size()];
        for (int i = 0; i < map.size(); i++) {
            idx[i] = map.get(i).intValue();
        }
        Sheet.list(this, "选站点", "从清单里直接挑一个，不用手敲网址；挑完还能改。", items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w < 0 || w >= idx.length) {
                    return;
                }
                int v = idx[w];
                if (v >= 0) {
                    cb.on(all[v].home);
                } else if (v == -2) {
                    final EditText ed = new EditText(MainActivity.this);
                    ed.setHint("https://example.com/");
                    ed.setText(cur == null ? "" : cur);
                    ed.setTextSize(13);
                    ed.setSingleLine(true);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("自定义站点首页")
                            .setView(ed)
                            .setPositiveButton("用这个", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d2, int w2) {
                                    String u = ed.getText().toString().trim();
                                    if (!u.startsWith("http")) {
                                        toastMsg("要 http:// 或 https:// 开头的完整网址");
                                        return;
                                    }
                                    cb.on(u);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                }
            }
        });
    }

    void siteBatchDlg() {
        siteBatchDlg(null);
    }

    void siteBatchDlg(Boolean all) {
        final java.util.ArrayList<Site> allSites = new java.util.ArrayList<Site>();
        for (Site s : Site.all()) {
            allSites.add(s);
        }
        java.util.ArrayList<String[]> fav = Cfg.favList(this);
        for (int fi = 0; fi < fav.size(); fi++) {
            String[] f = fav.get(fi);
            boolean found = false;
            for (Site s : allSites) {
                if (s.home != null && s.home.equalsIgnoreCase(f[1])) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                allSites.add(new Site(f[0], f[1], "custom"));
            }
        }
        final int n = allSites.size();
        final String[] items = new String[n];
        final boolean[] state = new boolean[n];
        for (int i = 0; i < n; i++) {
            Site s = allSites.get(i);
            boolean on = Cfg.favHas(this, s.home);
            state[i] = Boolean.TRUE.equals(all) || (all == null && on);
            items[i] = s.name + "\n" + Site.host(s.home) + (on ? "　· 已收藏" : "");
        }
        final java.util.ArrayList<String[]> picked = new java.util.ArrayList<String[]>();
        Runnable refresh = new Runnable() {
            public void run() {
                picked.clear();
                for (int i = 0; i < n; i++) {
                    if (state[i]) {
                        picked.add(new String[]{allSites.get(i).name, allSites.get(i).home});
                    }
                }
            }
        };
        final android.app.Dialog[] dh = new android.app.Dialog[1];
        Runnable fill = new Runnable() {
            public void run() {
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                siteBatchDlg(Boolean.TRUE);
            }
        };
        Runnable clear = new Runnable() {
            public void run() {
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                siteBatchDlg(Boolean.FALSE);
            }
        };
        Runnable addSel = new Runnable() {
            public void run() {
                refresh.run();
                if (picked.size() == 0) {
                    toastMsg("先勾选要收藏的站");
                    return;
                }
                int k = Cfg.favAddMany(MainActivity.this, picked);
                toastMsg(k > 0 ? "已收藏 " + k + " 个到常用站" : "所选都已在常用站");
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                siteDlg();
            }
        };
        Runnable delSel = new Runnable() {
            public void run() {
                refresh.run();
                if (picked.size() == 0) {
                    toastMsg("先勾选要移出的站");
                    return;
                }
                java.util.ArrayList<String> homes = new java.util.ArrayList<String>();
                for (int i = 0; i < picked.size(); i++) {
                    homes.add(picked.get(i)[1]);
                }
                int k = Cfg.favDelMany(MainActivity.this, homes);
                toastMsg(k > 0 ? "已移出 " + k + " 个常用站" : "所选都不在常用站，没移出");
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                siteDlg();
            }
        };
        dh[0] = Sheet.multi(this, "批量管理常用站", "勾选站点批量收藏或移出常用站；内置站与自定义站都在这里。",
                items, null, state, refresh,
                new String[]{"全选", "清空", "收藏所选", "移出所选"},
                new Runnable[]{fill, clear, addSel, delSel},
                new boolean[]{false, false, true, false});
    }

    void favMenu(final String name, final String home) {
        String[] items = {"切到这一站", "详细操作（校准 / 脚本集 / 收藏管理）", "从常用站移除"};
        Sheet.list(this, "★ " + name + "　" + Site.host(home), home, items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    switchSite(home);
                } else if (w == 1) {
                    int idx = -1;
                    Site[] all = Site.all();
                    for (int i = 0; i < all.length; i++) {
                        if (all[i].home != null && all[i].home.equals(home)) {
                            idx = i;
                            break;
                        }
                    }
                    if (idx >= 0) {
                        siteMenu(idx);
                    } else {
                        siteMenu(new Site(Site.host(home), home, "custom"));
                    }
                } else if (w == 2) {
                    Cfg.favDel(MainActivity.this, home);
                    toastMsg("已从常用站移除");
                    siteDlg();
                }
            }
        });
    }

    String scriptTool(String d, String id, String part, String text, String host, String name, String desc,
            String start, String len, String file, String version, String author, String upUrl, String sites, String ids) {
        if (d == null) {
            d = "list";
        }
        d = d.trim().toLowerCase();
        if (d.equals("official") || d.equals("fetchofficial") || d.equals("fetch")) {
            String r = com.tyxy.agent.core.ScriptPool.refreshOfficial(this);
            repool();
            return r;
        }
        if (d.equals("updateall") || d.equals("update-all") || d.equals("refreshall")) {
            String r = com.tyxy.agent.core.ScriptPool.updateAll(this);
            repool();
            return r;
        }
        java.util.List<String> pidList = new java.util.ArrayList<String>();
        String rawIds = ids == null ? "" : ids.trim();
        if (rawIds.length() == 0) {
            rawIds = id == null ? "" : id.trim();
        }
        String[] idArr = rawIds.split("[,，\\s]+");
        for (int ii = 0; ii < idArr.length; ii++) {
            String s = idArr[ii].trim();
            if (s.length() > 0 && !pidList.contains(s)) {
                pidList.add(s);
            }
        }
        if (d.equals("delmany") || d.equals("rmany") || d.equals("delall")) {
            if (pidList.size() == 0) {
                return "批量删除要带 ids=\"集1,集2\"";
            }
            String r = com.tyxy.agent.core.ScriptPool.removeMany(this, pidList);
            repool();
            return r;
        }
        if (d.equals("bindmany") || d.equals("mountmany") || d.equals("bindallmany")) {
            if (pidList.size() == 0) {
                return "批量挂载要带 ids=\"集1,集2\"";
            }
            String r = com.tyxy.agent.core.ScriptPool.bindAllMany(this, pidList);
            repool();
            return r;
        }
        if (d.equals("copypart") || d.equals("pastepart")) {
            String dst = ids == null ? "" : ids.trim();
            if (dst.length() == 0) {
                return "复制片段要带 ids=\"目标集\"，id=\"源集\"";
            }
            String r = com.tyxy.agent.core.ScriptPool.copyPart(this, id == null ? "" : id.trim(), part, file, dst);
            repool();
            return r;
        }
        if (d.equals("list")) {
            java.util.List<com.tyxy.agent.core.ScriptPool.Meta> l = com.tyxy.agent.core.ScriptPool.list(this);
            StringBuilder b = new StringBuilder();
            b.append("脚本集 · ").append(l.size()).append(" 个\n");
            for (int i = 0; i < l.size(); i++) {
                com.tyxy.agent.core.ScriptPool.Meta m = l.get(i);
                com.tyxy.agent.core.ScriptPool.fillLines(this, m);
                b.append("· ").append(m.id).append("｜").append(m.name)
                        .append("｜对话 ").append(m.agentLines).append(" 行 · 浏览 ").append(m.webcoreLines).append(" 行")
                        .append(m.bound > 0 ? " · 绑 " + m.bound + " 站" : "");
                if (m.base) {
                    b.append("（内置基础，随官方包更新）");
                }
                if (m.desc.length() > 0) {
                    b.append("\n  说明：").append(m.desc);
                }
                b.append("\n");
            }
            b.append("读脚本：<script do=\"read\" id=\"…\" part=\"agent|webcore\" start=\"1\" len=\"120\"/>");
            return b.toString();
        }
        if (d.equals("new")) {
            com.tyxy.agent.core.ScriptPool.Meta mm = com.tyxy.agent.core.ScriptPool.create(this, name, desc);
            return mm == null ? "建集失败" : "已建脚本集 " + mm.id + "（" + mm.name + "），内容从基础脚本复制起步；覆盖写用 <script do=\"write\"/>";
        }
        if (id == null || id.length() == 0) {
            return "要带 id：<script do=\"" + d + "\" id=\"…\"/>";
        }
        String pid = com.tyxy.agent.core.ScriptPool.safeId(id);
        boolean base = com.tyxy.agent.core.ScriptPool.BASE.equals(pid);
        boolean builtin = com.tyxy.agent.core.ScriptPool.isBuiltinId(pid);
        if (d.equals("clone") || d.equals("copy")) {
            com.tyxy.agent.core.ScriptPool.Meta mm = com.tyxy.agent.core.ScriptPool.clone(this, pid, name, desc);
            return mm == null ? "复制集失败（源集不存在）" : "已复制 " + pid + " → " + mm.id + "（" + mm.name + "）；副本是自建集，可再改";
        }
        if (d.equals("rename")) {
            if (base || builtin) {
                return base ? "基础集改不了名" : "站点专用集改不了名";
            }
            com.tyxy.agent.core.ScriptPool.rename(this, pid, name);
            return "已改名：" + pid;
        }
        if (d.equals("desc") || d.equals("setdesc")) {
            if (base || builtin) {
                return base ? "基础集只读" : "站点专用集只读";
            }
            com.tyxy.agent.core.ScriptPool.setDesc(this, pid, desc);
            return "说明已存：" + pid;
        }
        if (d.equals("del") || d.equals("remove")) {
            if (base || builtin) {
                return base ? "基础集不能删" : "站点专用集不能删";
            }
            com.tyxy.agent.core.ScriptPool.remove(this, pid);
            repool();
            return "已删 " + pid + "；绑它的站点已回基础脚本";
        }
        if (d.equals("listparts") || d.equals("parts")) {
            java.util.List<String> pa = com.tyxy.agent.core.ScriptPool.listParts(this, pid, partOf(part));
            if (pa.size() == 0) {
                return pid + "（" + partOf(part) + "）没有片段；用 <script do=\"write\" id=\"…\" part=\"" + partOf(part) + "\" file=\"01-base.js\"/>";
            }
            StringBuilder b = new StringBuilder(pid + " · " + partOf(part) + " 片段（按名序合并注入）：\n");
            for (int i = 0; i < pa.size(); i++) {
                b.append("· ").append(pa.get(i)).append("\n");
            }
            return b.toString();
        }
        if (d.equals("read")) {
            String src;
            if (file != null && file.trim().length() > 0) {
                src = com.tyxy.agent.core.ScriptPool.readPartFile(this, pid, partOf(part), file.trim());
                if (src.length() == 0) {
                    return "没有这个片段：" + file.trim() + "（先 <script do=\"listparts\" id=\"" + pid + "\" part=\"" + partOf(part) + "\"/>）";
                }
            } else {
                src = "webcore".equals(part)
                        ? com.tyxy.agent.core.ScriptPool.readWebcore(this, pid)
                        : com.tyxy.agent.core.ScriptPool.readAgent(this, pid);
            }
            String[] lines = src.split("\n");
            int st = 1;
            int ln = 120;
            try {
                st = start.length() > 0 ? Integer.parseInt(start) : 1;
            } catch (Throwable t) {
                st = 1;
            }
            try {
                ln = len.length() > 0 ? Integer.parseInt(len) : 120;
            } catch (Throwable t) {
                ln = 120;
            }
            if (st < 1) {
                st = 1;
            }
            int end = Math.min(lines.length, st - 1 + ln);
            StringBuilder b = new StringBuilder();
            b.append("[").append(pid).append(" ").append(part == null ? "agent" : part)
                    .append(file != null && file.trim().length() > 0 ? " " + file.trim() : "")
                    .append(" 第 ").append(st).append("–").append(end).append(" 行 / 共 ").append(lines.length).append(" 行]\n");
            for (int i = st - 1; i < end; i++) {
                b.append(lines[i]).append("\n");
            }
            if (end < lines.length) {
                b.append("\n下一段：start=").append(end + 1);
            }
            return b.toString();
        }
        if (d.equals("delpart") || d.equals("removepart")) {
            if (base || builtin) {
                return "只读集，不能删片段";
            }
            if (file == null || file.trim().length() == 0) {
                return "删片段要带 file=\"片段名.js\"；先 <script do=\"listparts\"/>";
            }
            boolean ok = com.tyxy.agent.core.ScriptPool.delPartFile(this, pid, partOf(part), file.trim());
            repool();
            return ok ? "已删片段 " + file.trim() : "删失败（片段不存在或为旧平铺文件）";
        }
        if (d.equals("write") || d.equals("append")) {
            if (base || builtin) {
                return base ? "基础集只读，要改先 <script do=\"new\"/> 建一个自己的集" : "站点专用集只读，要改先 <script do=\"new\"/> 建一个自己的集";
            }
            String fn = file != null && file.trim().length() > 0 ? file.trim() : "01-custom.js";
            boolean ok = d.equals("write")
                    ? com.tyxy.agent.core.ScriptPool.writePartFile(this, pid, partOf(part), fn, text)
                    : com.tyxy.agent.core.ScriptPool.appendPart(this, pid, partOf(part), text);
            repool();
            return ok ? "已存 " + pid + "（" + partOf(part) + " / " + fn + "），脚本已重挂；写坏了会自动回退基础脚本" : "存失败（part 只能是 agent/webcore，片段名 ≤60 字符，文本 ≤30 万字符）";
        }
        if (d.equals("bind")) {
            String h = host == null || host.trim().length() == 0
                    ? Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl) : host;
            com.tyxy.agent.core.ScriptPool.bind(this, h, pid);
            repool();
            return "已把 " + h + " 绑到 " + pid + "；网页已重挂脚本";
        }
        if (d.equals("bound")) {
            java.util.List<String> hs = com.tyxy.agent.core.ScriptPool.boundHosts(this, pid);
            return hs.size() == 0 ? "没有站点绑这个集" : String.join("\n", hs);
        }
        if (d.equals("bindall") || d.equals("bind-all") || d.equals("mount")) {
            return com.tyxy.agent.core.ScriptPool.bindAll(this, pid);
        }
        if (d.equals("unbind") || d.equals("off") || d.equals("detach")) {
            String h = host == null || host.trim().length() == 0
                    ? Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl) : host;
            String r = com.tyxy.agent.core.ScriptPool.unbind(this, h);
            repool();
            return r;
        }
        if (d.equals("update") || d.equals("refresh")) {
            if (base) {
                return "基础集不能联网更新。";
            }
            String r = com.tyxy.agent.core.ScriptPool.updateFromUrl(this, pid);
            repool();
            return r;
        }
        if (d.equals("meta") || d.equals("setmeta")) {
            if (base) {
                return "基础集只读。";
            }
            com.tyxy.agent.core.ScriptPool.setMeta(this, pid, name, desc, version, author, upUrl, sites);
            return "已存集元信息：" + pid;
        }
        return "script 动作不认识：" + d + "（list/new/clone/rename/desc/del/listparts/read/write/append/delpart/bind/bound/bindall/unbind/update/meta/official/updateall/delmany/bindmany/copypart）";
    }

    String partOf(String p) {
        return "webcore".equals(p) || "js".equals(p) ? "webcore" : "agent";
    }

    String extBody(com.tyxy.agent.core.Ext.Item it) {
        if (it == null) {
            return "";
        }
        if ("http".equals(it.target)) {
            return it.cfg.optString("body", "");
        }
        if ("js".equals(it.target) || com.tyxy.agent.core.Ext.KIND_JS.equals(it.kind)) {
            return it.cfg.optString("code", "");
        }
        return it.cfg.optString("cmd", "");
    }

    void extSetBody(com.tyxy.agent.core.Ext.Item it, String body) {
        if (it == null) {
            return;
        }
        try {
            if ("http".equals(it.target)) {
                it.cfg.put("body", body);
            } else if ("js".equals(it.target) || com.tyxy.agent.core.Ext.KIND_JS.equals(it.kind)) {
                it.cfg.put("code", body);
            } else {
                it.cfg.put("cmd", body);
            }
            com.tyxy.agent.core.Ext.update(this, it.id, it.name, it.desc, it.cfg);
        } catch (Throwable t) {
        }
    }

    void extDlg() {
        java.util.List<com.tyxy.agent.core.Ext.Item> l = com.tyxy.agent.core.Ext.list(this);
        String[] items = new String[l.size() + 1];
        for (int i = 0; i < l.size(); i++) {
            com.tyxy.agent.core.Ext.Item it = l.get(i);
            items[i] = it.name + "｜" + it.kind + "/" + it.target + (it.enabled ? "" : "（停用）")
                    + (it.desc.length() > 0 ? " · " + it.desc : "");
        }
        items[l.size()] = "＋ 新建扩展";
        Sheet.list(this, "自定义扩展",
                "公用注册表：命令、HTTP 接口、网页 JS、附加注入脚本都加在这里；AI 用 <ext name=…/> 调，这里也能手动配。",
                items, -1, new Sheet.Cb() {
                    public void on(int i) {
                        if (i < l.size()) {
                            extItemDlg(l.get(i).id);
                        } else {
                            extNew();
                        }
                    }
                });
    }

    void extItemDlg(final String id) {
        final com.tyxy.agent.core.Ext.Item it = com.tyxy.agent.core.Ext.get(this, id);
        if (it == null) {
            toastMsg("这个扩展不在了");
            return;
        }
        java.util.ArrayList<String> arr = new java.util.ArrayList<String>();
        arr.add(it.enabled ? "停用（AI 暂时调不到）" : "启用（AI 可调）");
        arr.add("改名");
        arr.add("改说明");
        arr.add("编辑" + ("http".equals(it.target) ? "接口正文" : ("js".equals(it.target) || com.tyxy.agent.core.Ext.KIND_JS.equals(it.kind) ? "脚本正文" : "命令")));
        arr.add("看配置");
        arr.add("删除这个扩展");
        String[] a = arr.toArray(new String[0]);
        Sheet.list(this, it.name, it.kind + "/" + it.target + (it.host.length() > 0 ? " · " + it.host : "")
                + (it.desc.length() > 0 ? "\n说明：" + it.desc : ""), a, -1, new Sheet.Cb() {
            public void on(int i) {
                String v = a[i];
                if (v.startsWith("停用") || v.startsWith("启用")) {
                    com.tyxy.agent.core.Ext.setEnabled(MainActivity.this, it.id, !it.enabled);
                    toastMsg(it.enabled ? "已停用" : "已启用");
                    if (com.tyxy.agent.core.Ext.KIND_JS.equals(it.kind) && Agent.I != null) {
                        inject(true);
                    }
                } else if (v.equals("改名")) {
                    final EditText ed = new EditText(MainActivity.this);
                    ed.setText(it.name);
                    ed.setTextSize(13);
                    new AlertDialog.Builder(MainActivity.this).setTitle("改名").setView(ed)
                            .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    com.tyxy.agent.core.Ext.update(MainActivity.this, it.id, ed.getText().toString(), it.desc, it.cfg);
                                    toastMsg("已改名");
                                }
                            }).setNegativeButton("取消", null).show();
                } else if (v.equals("改说明")) {
                    final EditText ed = new EditText(MainActivity.this);
                    ed.setText(it.desc);
                    ed.setTextSize(13);
                    ed.setSingleLine(false);
                    new AlertDialog.Builder(MainActivity.this).setTitle("说明").setView(ed)
                            .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    com.tyxy.agent.core.Ext.update(MainActivity.this, it.id, it.name, ed.getText().toString(), it.cfg);
                                    toastMsg("已存说明");
                                }
                            }).setNegativeButton("取消", null).show();
                } else if (v.startsWith("编辑")) {
                    final EditText ed = new EditText(MainActivity.this);
                    ed.setText(extBody(it));
                    ed.setTextSize(11.5f);
                    ed.setSingleLine(false);
                    ed.setMinLines(6);
                    String hint = "shell 填命令行；http 填请求正文（URL/方法在建的时候定）；js 填网页里跑的脚本";
                    ed.setHint(hint);
                    new AlertDialog.Builder(MainActivity.this).setTitle("编辑正文").setView(ed)
                            .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    extSetBody(it, ed.getText().toString());
                                    toastMsg("已存，下次调用生效");
                                    if (com.tyxy.agent.core.Ext.KIND_JS.equals(it.kind) && Agent.I != null) {
                                        inject(true);
                                    }
                                }
                            }).setNegativeButton("取消", null).show();
                } else if (v.equals("看配置")) {
                    Sheet.info(MainActivity.this, it.name, it.cfg.toString());
                } else if (v.startsWith("删除")) {
                    Sheet.confirm(MainActivity.this, "删除「" + it.name + "」", "删了之后 AI 就调不到这条，配置一并清掉，不能恢复。确认删？", "删",
                            new Sheet.Go() {
                                public void run() {
                                    com.tyxy.agent.core.Ext.remove(MainActivity.this, it.id);
                                    toastMsg("已删");
                                }
                            });
                }
            }
        });
    }

    void extNew() {
        String[] kinds = {"shell 命令工具", "http 接口工具", "网页 JS 工具", "附加注入脚本（全局，挂到网页里）"};
        Sheet.list(this, "新建扩展 · 选类型", "类型定了以后还能在条目里改正文；名字起好就行。", kinds, -1, new Sheet.Cb() {
            public void on(int i) {
                String kind = com.tyxy.agent.core.Ext.KIND_TOOL;
                String target = "shell";
                if (i == 1) {
                    target = "http";
                } else if (i == 2) {
                    target = "js";
                } else if (i == 3) {
                    kind = com.tyxy.agent.core.Ext.KIND_JS;
                    target = "global";
                }
                final String fkind = kind;
                final String ftarget = target;
                final EditText ed = new EditText(MainActivity.this);
                ed.setHint("调用名，比如 备份 / 查额度 / 注入助手");
                ed.setTextSize(13);
                new AlertDialog.Builder(MainActivity.this).setTitle("新建 · 名字").setView(ed)
                        .setPositiveButton("建", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                String nm = ed.getText().toString().trim();
                                if (nm.length() == 0) {
                                    toastMsg("名字不能为空");
                                    return;
                                }
                                org.json.JSONObject cfg = new org.json.JSONObject();
                                com.tyxy.agent.core.Ext.Item it = com.tyxy.agent.core.Ext.add(
                                        MainActivity.this, nm, "", fkind, ftarget, "", cfg);
                                toastMsg("已建「" + it.name + "」，接着填正文");
                                extItemDlg(it.id);
                            }
                        }).setNegativeButton("取消", null).show();
            }
        });
    }

    void scriptPoolPick(final String host) {
        final java.util.List<com.tyxy.agent.core.ScriptPool.Meta> l = com.tyxy.agent.core.ScriptPool.list(this);
        final String cur = com.tyxy.agent.core.ScriptPool.bindOf(this, host);
        String[] items = new String[l.size()];
        for (int i = 0; i < l.size(); i++) {
            com.tyxy.agent.core.ScriptPool.Meta m = l.get(i);
            StringBuilder sb = new StringBuilder(m.name);
            if (m.id.equals(cur)) {
                sb.append(" · 现在这站用的");
            }
            if (m.version.length() > 0) {
                sb.append(" · v").append(m.version);
            }
            if (m.bound > 0) {
                sb.append(" · 绑 ").append(m.bound).append(" 站");
            }
            if (m.sites != null && !m.sites.isEmpty()) {
                sb.append(" · 适用：").append(String.join("、", m.sites));
            }
            items[i] = sb.toString();
        }
        Sheet.list(this, "选脚本集给这一站", "一个站点只能绑一个集；选基础脚本就是回退内置版。", items, -1, new Sheet.Cb() {
            public void on(int i) {
                String id = l.get(i).id;
                com.tyxy.agent.core.ScriptPool.bind(MainActivity.this, host, id);
                toastMsg("这一站已绑「" + l.get(i).name + "」");
                repool();
            }
        });
    }

    void scriptPoolDlg() {
        final java.util.List<com.tyxy.agent.core.ScriptPool.Meta> l = com.tyxy.agent.core.ScriptPool.list(this);
        final String curHost = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
        final java.util.List<Sheet.Card> cards = new java.util.ArrayList<Sheet.Card>();
        cards.add(new Sheet.Card("脚本集 · " + l.size() + " 个",
                "站点和脚本集分开存：一个站点绑一个集，集可被多个站共用；集被删掉，绑定它的站点自动回基础脚本。",
                new String[]{"全部更新", "拉取官方集", "批量管理", "新建脚本集"},
                new Runnable[]{
                        new Runnable() { public void run() {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = com.tyxy.agent.core.ScriptPool.updateAll(MainActivity.this);
                                    runOnUiThread(new Runnable() {
                                        public void run() { Sheet.info(MainActivity.this, "全部更新", r); }
                                    });
                                }
                            }, "tyxy-pool-updateall");
                        } },
                        new Runnable() { public void run() {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = com.tyxy.agent.core.ScriptPool.refreshOfficial(MainActivity.this);
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            Sheet.info(MainActivity.this, "拉取官方脚本集", r);
                                            scriptPoolDlg();
                                        }
                                    });
                                }
                            }, "tyxy-pool-official");
                        } },
                        new Runnable() { public void run() { scriptPoolBatchDlg(); } },
                        new Runnable() { public void run() { scriptPoolNew(); } }
                },
                new boolean[]{false, false, false, true}));
        for (int i = 0; i < l.size(); i++) {
            final com.tyxy.agent.core.ScriptPool.Meta m = l.get(i);
            StringBuilder sitesTag = new StringBuilder();
            if (m.sites != null) {
                for (int si = 0; si < m.sites.size(); si++) {
                    String ss = m.sites.get(si);
                    if (ss == null || ss.trim().length() == 0) {
                        continue;
                    }
                    if (sitesTag.length() > 0) {
                        sitesTag.append("、");
                    }
                    sitesTag.append(ss.trim());
                }
            }
            String head;
            if (m.builtin) {
                head = (m.probed ? "实测档案" : "待校准档案") + " · 单条≤" + m.max + "字"
                        + " · 附件" + (m.files <= 0 ? "无" : "≤" + m.files)
                        + " · 回复区" + m.aiCount + "组 · 用户气泡" + m.userCount + "组";
            } else if (m.agentLines > 0) {
                head = "对话 " + m.agentLines + " 行 · 浏览 " + m.webcoreLines + " 行";
            } else {
                head = "通用脚本";
            }
            String sub = head
                    + (m.bound > 0 ? " · 绑 " + m.bound + " 站" : "")
                    + (m.version.length() > 0 ? " · v" + m.version : "")
                    + (m.author.length() > 0 ? " · 作者 " + m.author : "")
                    + (sitesTag.length() > 0 ? " · 适用：" + sitesTag : "")
                    + (m.desc.length() > 0 ? "\n" + m.desc : "");
            java.util.ArrayList<String> names = new java.util.ArrayList<String>();
            java.util.ArrayList<Runnable> acts = new java.util.ArrayList<Runnable>();
            java.util.ArrayList<Boolean> prim = new java.util.ArrayList<Boolean>();
            names.add("绑当前站");
            prim.add(true);
            acts.add(new Runnable() {
                public void run() {
                    com.tyxy.agent.core.ScriptPool.bind(MainActivity.this, curHost, m.id);
                    toastMsg("已把当前站绑到「" + m.name + "」");
                    repool();
                }
            });
            if (!m.base) {
                names.add("挂载全部适用站");
                prim.add(false);
                acts.add(new Runnable() {
                    public void run() {
                        final String pid = m.id;
                        final String pname = m.name;
                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                            public void run() {
                                final String r = com.tyxy.agent.core.ScriptPool.bindAll(MainActivity.this, pid);
                                runOnUiThread(new Runnable() {
                                    public void run() {
                                        Sheet.info(MainActivity.this, "挂载「" + pname + "」", r);
                                        repool();
                                        scriptPoolDlg();
                                    }
                                });
                            }
                        }, "tyxy-pool-bindall");
                    }
                });
            }
            if (!m.base && !m.builtin) {
                names.add("更新");
                prim.add(false);
                acts.add(new Runnable() {
                    public void run() {
                        final String pid = m.id;
                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                            public void run() {
                                final String r = com.tyxy.agent.core.ScriptPool.updateFromUrl(MainActivity.this, pid);
                                runOnUiThread(new Runnable() {
                                    public void run() { Sheet.info(MainActivity.this, "更新「" + m.name + "」", r); }
                                });
                            }
                        }, "tyxy-pool-one");
                    }
                });
                names.add("删除");
                prim.add(false);
                acts.add(new Runnable() {
                    public void run() {
                        Sheet.confirm(MainActivity.this, "删除「" + m.name + "」",
                                "删了之后，绑它的站点会自动回到基础脚本，脚本内容一并清掉，不能恢复。确认删？", "删",
                                new Sheet.Go() {
                                    public void run() {
                                        com.tyxy.agent.core.ScriptPool.remove(MainActivity.this, m.id);
                                        toastMsg("已删，绑定站点回基础脚本");
                                        repool();
                                        scriptPoolDlg();
                                    }
                                });
                    }
                });
            }
            boolean[] pa = new boolean[prim.size()];
            for (int k = 0; k < prim.size(); k++) {
                pa[k] = prim.get(k);
            }
            String tag = m.base ? "（内置兜底）" : (m.builtin ? "（站点专用）" : (m.official ? "（官方）" : "（自建）"));
            Sheet.Card c = new Sheet.Card(m.name + tag, sub,
                    names.toArray(new String[0]), acts.toArray(new Runnable[0]), pa);
            c.open = new Runnable() {
                public void run() { scriptPoolItemDlg(m.id); }
            };
            cards.add(c);
        }
        Sheet.cards(this, "脚本集（网页注入脚本集）", "点卡片看全部片段与高级操作，按钮直接操作。", cards);
    }

    void scriptPoolBatchDlg() {
        scriptPoolBatchDlg(null);
    }

    void scriptPoolBatchDlg(Boolean all) {
        final java.util.List<com.tyxy.agent.core.ScriptPool.Meta> l = com.tyxy.agent.core.ScriptPool.list(this);
        final int n = l.size();
        final String[] items = new String[n];
        final boolean[] disabled = new boolean[n];
        final boolean[] state = new boolean[n];
        for (int i = 0; i < n; i++) {
            com.tyxy.agent.core.ScriptPool.Meta m = l.get(i);
            String tag = m.base ? "内置兜底" : (m.builtin ? "站点专用" : (m.official ? "官方" : "自建"));
            String sub = (m.agentLines > 0 ? "对话 " + m.agentLines + " 行 · 浏览 " + m.webcoreLines + " 行" : "通用脚本")
                    + (m.bound > 0 ? " · 绑 " + m.bound + " 站" : "");
            items[i] = m.name + "（" + tag + "）\n" + sub;
            disabled[i] = m.base || m.builtin;
            state[i] = Boolean.TRUE.equals(all) && !disabled[i];
        }
        final java.util.ArrayList<String> selected = new java.util.ArrayList<String>();
        final android.app.Dialog[] dh = new android.app.Dialog[1];
        Runnable refresh = new Runnable() {
            public void run() {
                selected.clear();
                for (int i = 0; i < n; i++) {
                    if (!disabled[i] && state[i]) {
                        selected.add(l.get(i).id);
                    }
                }
            }
        };
        Runnable fill = new Runnable() {
            public void run() {
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                scriptPoolBatchDlg(Boolean.TRUE);
            }
        };
        Runnable clear = new Runnable() {
            public void run() {
                if (dh[0] != null && dh[0].isShowing()) {
                    dh[0].dismiss();
                }
                scriptPoolBatchDlg(Boolean.FALSE);
            }
        };
        Runnable bindSel = new Runnable() {
            public void run() {
                refresh.run();
                if (selected.size() == 0) {
                    toastMsg("先勾选要挂载的自建集");
                    return;
                }
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        final String r = com.tyxy.agent.core.ScriptPool.bindAllMany(MainActivity.this, selected);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (dh[0] != null && dh[0].isShowing()) {
                                    dh[0].dismiss();
                                }
                                Sheet.info(MainActivity.this, "批量挂载", r);
                                repool();
                                scriptPoolDlg();
                            }
                        });
                    }
                }, "tyxy-pool-batch-bind");
            }
        };
        Runnable delSel = new Runnable() {
            public void run() {
                refresh.run();
                if (selected.size() == 0) {
                    toastMsg("先勾选要删的自建集");
                    return;
                }
                Sheet.confirm(MainActivity.this, "批量删除 " + selected.size() + " 个脚本集",
                        "删了之后，绑这些集的站点会自动回到基础脚本，内容一并清掉，不能恢复。确认删？", "删",
                        new Sheet.Go() {
                            public void run() {
                                String r = com.tyxy.agent.core.ScriptPool.removeMany(MainActivity.this, selected);
                                if (dh[0] != null && dh[0].isShowing()) {
                                    dh[0].dismiss();
                                }
                                toastMsg(r);
                                repool();
                                scriptPoolDlg();
                            }
                        });
            }
        };
        dh[0] = Sheet.multi(this, "批量管理脚本集", "勾选自建集可批量挂载或删除；基础集/站点专用集只读，不可选。",
                items, disabled, state, refresh,
                new String[]{"全选", "清空", "挂载所选", "删除所选"},
                new Runnable[]{fill, clear, bindSel, delSel},
                new boolean[]{false, false, true, false});
    }

    void scriptPoolItemDlg(final String id) {
        final com.tyxy.agent.core.ScriptPool.Meta m = com.tyxy.agent.core.ScriptPool.meta(this, id);
        if (m == null) {
            toastMsg("这个集不在了");
            return;
        }
        com.tyxy.agent.core.ScriptPool.fillLines(this, m);
        String curHost = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
        String curPool = com.tyxy.agent.core.ScriptPool.bindOf(this, curHost);
        boolean base = com.tyxy.agent.core.ScriptPool.BASE.equals(id);
        boolean builtin = com.tyxy.agent.core.ScriptPool.isBuiltinId(id);
        java.util.ArrayList<String> it = new java.util.ArrayList<String>();
        it.add("绑到当前站（" + Site.label(this) + "）"
                + (id.equals(curPool) ? " · 已绑" : ""));
        it.add("复制成新集（改一份自己的副本）");
        if (!base && !builtin) {
            it.add("改名");
            it.add("改说明");
        }
        if (builtin) {
            it.add("看站点适配档案（选择器与限额）");
        } else {
            it.add("看对话脚本（前 120 行）");
            it.add("看浏览脚本（前 120 行）");
        }
        if (!base && !builtin) {
            it.add("覆盖写对话脚本（粘贴整段）");
            it.add("覆盖写浏览脚本（粘贴整段）");
            it.add("追加一段到对话脚本");
            it.add("追加一段到浏览脚本");
            it.add("管理对话脚本片段");
            it.add("管理浏览脚本片段");
        }
        it.add("看绑定了哪些站");
        if (!base) {
            it.add("挂载到适用站点");
        }
        if (!base && !builtin) {
            it.add("按更新链接更新");
            it.add("登记/修改元信息");
            it.add("删除这个集（绑定站点自动回基础）");
        }
        String[] arr = it.toArray(new String[0]);
        String metaLine = "";
        if (m.builtin) {
            metaLine = "\n档案：" + (m.probed ? "本机实测" : "按结构编写，首次用点校准")
                    + " · 单条 ≤" + m.max + " 字"
                    + " · 附件 " + (m.files <= 0 ? "不支持" : "≤" + m.files + " 个")
                    + " · 回复区 " + m.aiCount + " 组候选 · 用户气泡 " + m.userCount + " 组候选"
                    + (m.wait > 0 ? " · 发送确认窗口 " + m.wait + "ms" : "")
                    + "\n适用站：" + (m.sites.size() > 0 ? String.join("、", m.sites) : "未登记");
        } else if (m.version.length() > 0 || m.author.length() > 0 || m.sites.size() > 0 || m.upUrl.length() > 0) {
            metaLine = "\n版本 " + (m.version.length() > 0 ? m.version : "—")
                    + " · 作者 " + (m.author.length() > 0 ? m.author : "—")
                    + "\n适用站：" + (m.sites.size() > 0 ? String.join("、", m.sites) : "未登记");
            if (m.upUrl.length() > 0) {
                metaLine += "\n更新链接：" + m.upUrl;
            }
        }
        String lineHead = m.builtin ? "站点专用档案集（只读）"
                : (m.agentLines > 0 ? "对话脚本 " + m.agentLines + " 行 · 浏览脚本 " + m.webcoreLines + " 行" : "通用脚本");
        Sheet.list(this, m.name, lineHead
                + (m.desc.length() > 0 ? "\n说明：" + m.desc : "") + metaLine, arr, -1, new Sheet.Cb() {
            public void on(int i) {
                String v = arr[i];
                if (v.startsWith("绑到当前站")) {
                    com.tyxy.agent.core.ScriptPool.bind(MainActivity.this, curHost, id);
                    toastMsg("已把当前站绑到「" + m.name + "」");
                    repool();
                } else if (v.equals("复制成新集（改一份自己的副本）")) {
                    final EditText ed = new EditText(MainActivity.this);
                    ed.setText(m.name + " 副本");
                    ed.setHint("副本名称");
                    ed.setTextSize(13);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("复制成新集")
                            .setView(ed)
                            .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    com.tyxy.agent.core.ScriptPool.Meta mm = com.tyxy.agent.core.ScriptPool.clone(
                                            MainActivity.this, id, ed.getText().toString(), "");
                                    if (mm == null) {
                                        toastMsg("复制失败");
                                        return;
                                    }
                                    toastMsg("已复制成「" + mm.name + "」");
                                    repool();
                                    scriptPoolItemDlg(mm.id);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                } else if (v.equals("改名")) {
                    scriptPoolRename(id);
                } else if (v.equals("改说明")) {
                    scriptPoolDesc(id);
                } else if (v.startsWith("看站点适配档案")) {
                    siteProfileDlg(m.bookKey);
                } else if (v.startsWith("看对话脚本")) {
                    scriptPoolView(id, "agent");
                } else if (v.startsWith("看浏览脚本")) {
                    scriptPoolView(id, "webcore");
                } else if (v.equals("覆盖写对话脚本（粘贴整段）")) {
                    scriptPoolEdit(id, "agent", false);
                } else if (v.equals("覆盖写浏览脚本（粘贴整段）")) {
                    scriptPoolEdit(id, "webcore", false);
                } else if (v.equals("追加一段到对话脚本")) {
                    scriptPoolEdit(id, "agent", true);
                } else if (v.equals("追加一段到浏览脚本")) {
                    scriptPoolEdit(id, "webcore", true);
                } else if (v.equals("管理对话脚本片段")) {
                    scriptPartDlg(id, "agent");
                } else if (v.equals("管理浏览脚本片段")) {
                    scriptPartDlg(id, "webcore");
                } else if (v.equals("看绑定了哪些站")) {
                    java.util.List<String> hs = com.tyxy.agent.core.ScriptPool.boundHosts(MainActivity.this, id);
                    String b = hs.size() == 0 ? "没有站点绑这个集" : String.join("\n", hs);
                    Sheet.info(MainActivity.this, "绑定「" + m.name + "」的站", b);
                } else if (v.equals("挂载到适用站点")) {
                    String r = com.tyxy.agent.core.ScriptPool.bindAll(MainActivity.this, id);
                    toastMsg(r);
                    repool();
                } else if (v.equals("按更新链接更新")) {
                    final String pid = id;
                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                        public void run() {
                            final String r = com.tyxy.agent.core.ScriptPool.updateFromUrl(MainActivity.this, pid);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    Sheet.info(MainActivity.this, "更新结果", r);
                                }
                            });
                        }
                    }, "tyxy-pool-update");
                } else if (v.equals("登记/修改元信息")) {
                    scriptPoolMetaDlg(id);
                } else if (v.startsWith("删除")) {
                    Sheet.confirm(MainActivity.this, "删除「" + m.name + "」",
                            "删了之后，绑它的站点会自动回到基础脚本，脚本内容一并清掉，不能恢复。确认删？", "删",
                            new Sheet.Go() {
                                public void run() {
                                    com.tyxy.agent.core.ScriptPool.remove(MainActivity.this, id);
                                    toastMsg("已删，绑定站点回基础脚本");
                                    repool();
                                    scriptPoolDlg();
                                }
                            });
                }
            }
        });
    }

    void siteProfileDlg(String bookKey) {
        com.tyxy.agent.site.SiteBook.P p = com.tyxy.agent.site.SiteBook.byKey(bookKey);
        if (p == null) {
            Sheet.info(this, "站点适配档案", "没有找到这一站的档案，可能还没登记。");
            return;
        }
        String url = p.hosts.length == 0 ? p.name : "https://" + p.hosts[0] + "/";
        Sheet.info(this, "站点适配档案 · " + p.name, com.tyxy.agent.site.SiteBook.detail(url));
    }

    void scriptPoolNew() {
        final EditText ed = new EditText(this);
        ed.setHint("比如：豆包适配 / 深色站专用");
        ed.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("新建脚本集（以基础脚本为起点）")
                .setView(ed)
                .setPositiveButton("建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.ScriptPool.Meta m = com.tyxy.agent.core.ScriptPool.create(
                                MainActivity.this, ed.getText().toString(), "");
                        if (m == null) {
                            toastMsg("建集失败");
                            return;
                        }
                        toastMsg("已建「" + m.name + "」，内容和基础脚本一致，可在集里改");
                        scriptPoolItemDlg(m.id);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void scriptPoolRename(String id) {
        final com.tyxy.agent.core.ScriptPool.Meta m = com.tyxy.agent.core.ScriptPool.meta(this, id);
        if (m == null) {
            return;
        }
        final EditText ed = new EditText(this);
        ed.setText(m.name);
        ed.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("改名")
                .setView(ed)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.ScriptPool.rename(MainActivity.this, id, ed.getText().toString());
                        toastMsg("已改名");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void scriptPoolDesc(String id) {
        final com.tyxy.agent.core.ScriptPool.Meta m = com.tyxy.agent.core.ScriptPool.meta(this, id);
        if (m == null) {
            return;
        }
        final EditText ed = new EditText(this);
        ed.setText(m.desc);
        ed.setTextSize(13);
        ed.setSingleLine(false);
        new AlertDialog.Builder(this)
                .setTitle("说明")
                .setView(ed)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.ScriptPool.setDesc(MainActivity.this, id, ed.getText().toString());
                        toastMsg("已存说明");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void scriptPoolMetaDlg(final String id) {
        final com.tyxy.agent.core.ScriptPool.Meta m = com.tyxy.agent.core.ScriptPool.meta(this, id);
        if (m == null) {
            return;
        }
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText ev = new EditText(this);
        ev.setHint("版本号，如 1.0.0");
        ev.setText(m.version);
        ev.setTextSize(13);
        final EditText ea = new EditText(this);
        ea.setHint("作者");
        ea.setText(m.author);
        ea.setTextSize(13);
        final EditText eu = new EditText(this);
        eu.setHint("更新链接（zip 或脚本直链，可空）");
        eu.setText(m.upUrl);
        eu.setTextSize(13);
        final EditText es = new EditText(this);
        es.setHint("适用站点域名，逗号分隔，如 doubao.com, kimi.com");
        es.setText(m.sites.size() > 0 ? String.join(",", m.sites) : "");
        es.setTextSize(13);
        v.addView(ev);
        v.addView(ea);
        v.addView(eu);
        v.addView(es);
        new AlertDialog.Builder(this)
                .setTitle("登记/修改元信息")
                .setView(v)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.ScriptPool.setMeta(MainActivity.this, id, null, null,
                                ev.getText().toString(), ea.getText().toString(),
                                eu.getText().toString(), es.getText().toString());
                        toastMsg("已存元信息");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void scriptPartDlg(final String id, final String part) {
        final java.util.List<String> parts = com.tyxy.agent.core.ScriptPool.listParts(this, id, part);
        final String NEW = "＋ 新建片段";
        java.util.ArrayList<String> all = new java.util.ArrayList<String>(parts);
        all.add(NEW);
        String[] arr = all.toArray(new String[0]);
        Sheet.list(this, (part.equals("agent") ? "对话脚本" : "浏览脚本") + "片段",
                "同一类片段按文件名顺序合并注入；可加多个，也能只改其中一段。", arr, -1, new Sheet.Cb() {
            public void on(int i) {
                if (i < 0 || i >= all.size()) {
                    return;
                }
                if (NEW.equals(all.get(i))) {
                    final EditText fn = new EditText(MainActivity.this);
                    fn.setHint("片段名，如 02-login.js");
                    fn.setText("02-custom.js");
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("新建片段")
                            .setView(fn)
                            .setPositiveButton("下一步", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    String name = fn.getText().toString().trim();
                                    if (!name.endsWith(".js")) {
                                        name = name + ".js";
                                    }
                                    scriptPartEdit(id, part, name, false);
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                    return;
                }
                final String ffn = all.get(i);
                String[] act = {"看内容", "覆盖写这段", "追加到这段", "删这段"};
                Sheet.list(MainActivity.this, ffn, "", act, -1, new Sheet.Cb() {
                    public void on(int w) {
                        if (w == 0) {
                            String src = com.tyxy.agent.core.ScriptPool.readPartFile(MainActivity.this, id, part, ffn);
                            Sheet.info(MainActivity.this, ffn, src.length() == 0 ? "（空）" : src);
                        } else if (w == 1 || w == 2) {
                            scriptPartEdit(id, part, ffn, w == 2);
                        } else if (w == 3) {
                            Sheet.confirm(MainActivity.this, "删片段", "删掉 " + ffn + "？", "删", new Sheet.Go() {
                                public void run() {
                                    boolean ok = com.tyxy.agent.core.ScriptPool.delPartFile(MainActivity.this, id, part, ffn);
                                    toastMsg(ok ? "已删片段" : "删失败（旧平铺文件不能在这删）");
                                    repool();
                                    scriptPartDlg(id, part);
                                }
                            });
                        }
                    }
                });
            }
        });
    }

    void scriptPartEdit(String id, String part, String fn, boolean append) {
        final String fpart = part;
        final String ffn = fn;
        final boolean fapp = append;
        final EditText ed = new EditText(this);
        ed.setTextSize(11.5f);
        ed.setSingleLine(false);
        ed.setMinLines(6);
        String old = com.tyxy.agent.core.ScriptPool.readPartFile(this, id, fpart, ffn);
        if (fapp) {
            ed.setHint("在这段末尾追加一段（换行开头）");
        }
        new AlertDialog.Builder(this)
                .setTitle((fapp ? "追加" : "覆盖写") + " · " + ffn)
                .setView(ed)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String tx = ed.getText().toString();
                        boolean ok;
                        if (fapp) {
                            String old = com.tyxy.agent.core.ScriptPool.readPartFile(MainActivity.this, id, fpart, ffn);
                            ok = com.tyxy.agent.core.ScriptPool.writePartFile(MainActivity.this, id, fpart, ffn, old + "\n" + tx);
                        } else {
                            ok = com.tyxy.agent.core.ScriptPool.writePartFile(MainActivity.this, id, fpart, ffn, tx);
                        }
                        toastMsg(ok ? "已存，脚本已重挂" : "存失败");
                        repool();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void scriptPoolView(String id, String part) {
        String src = "agent".equals(part)
                ? com.tyxy.agent.core.ScriptPool.readAgent(this, id)
                : com.tyxy.agent.core.ScriptPool.readWebcore(this, id);
        String[] lines = src.split("\n");
        int show = Math.min(120, lines.length);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < show; i++) {
            b.append(lines[i]).append("\n");
        }
        if (lines.length > 120) {
            b.append("\n……共 ").append(lines.length).append(" 行，这里只显示前 120 行；要全文用 <script do=\"read\"/> 工具分段取。");
        }
        Sheet.info(this, (part.equals("agent") ? "对话脚本" : "浏览脚本") + " · " + lines.length + " 行", b.toString());
    }

    void scriptPoolEdit(String id, String part, boolean append) {
        final String fpart = part;
        final boolean fapp = append;
        final EditText ed = new EditText(this);
        ed.setHint("把整段脚本贴进来；注意：写坏会导致页面脚本挂不上，程序会自动回退基础脚本");
        ed.setTextSize(11.5f);
        ed.setSingleLine(false);
        ed.setMinLines(6);
        String old = "agent".equals(fpart)
                ? com.tyxy.agent.core.ScriptPool.readAgent(this, id)
                : com.tyxy.agent.core.ScriptPool.readWebcore(this, id);
        if (fapp) {
            ed.setHint("在现有脚本末尾追加一段（换行开头）");
        }
        new AlertDialog.Builder(this)
                .setTitle((fapp ? "追加" : "覆盖写") + (fpart.equals("agent") ? "对话脚本" : "浏览脚本"))
                .setView(ed)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String tx = ed.getText().toString();
                        boolean ok;
                        if (fapp) {
                            ok = com.tyxy.agent.core.ScriptPool.appendPart(MainActivity.this, id, fpart, tx);
                        } else {
                            ok = com.tyxy.agent.core.ScriptPool.writePart(MainActivity.this, id, fpart, tx);
                        }
                        toastMsg(ok ? "已存，脚本已重挂" : "存失败（基础集只读）");
                        repool();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    volatile boolean forceInject;

    void rebuildWeb(final String url) {
        final int g = ++webGen;
        final String u = url == null || url.length() == 0 ? Site.home(this) : url;
        final android.view.ViewGroup par;
        final int idx;
        android.view.ViewGroup p0 = null;
        int i0 = 0;
        try {
            if (wv != null && wv.getParent() instanceof android.view.ViewGroup) {
                p0 = (android.view.ViewGroup) wv.getParent();
                i0 = p0.indexOfChild(wv);
                p0.removeView(wv);
            }
        } catch (Throwable t0) {
        }
        par = p0;
        idx = i0;
        try {
            if (wv != null) {
                wv.stopLoading();
                wv.loadUrl("about:blank");
            }
        } catch (Throwable t1) {
        }
        final WebView old = wv;
        wv = null;
        injectAt = 0;
        lastUrl = "";
        lastAiText = "";
        pendingLs = null;
        pendingLsDone = false;
        awaitingAt = 0;
        appendLog("网页按新站点重建：" + u);
        ui.postDelayed(new Runnable() {
            public void run() {
                if (g != webGen) {
                    try {
                        if (old != null) {
                            old.destroy();
                        }
                    } catch (Throwable t7) {
                    }
                    appendLog("又换了站，这次重建作废");
                    return;
                }
                try {
                    if (old != null) {
                        old.destroy();
                    }
                } catch (Throwable t1) {
                }
                WebView nv;
                try {
                    nv = createWebView();
                } catch (Throwable te) {
                    appendLog("建新网页失败：" + te);
                    return;
                }
                wv = nv;
                if (par != null) {
                    try {
                        par.addView(nv, idx < 0 ? 0 : idx, new android.widget.FrameLayout.LayoutParams(-1, -1));
                    } catch (Throwable ta) {
                        appendLog("挂新网页失败：" + ta);
                    }
                }
                try {
                    Agent.init(MainActivity.this, nv);
                } catch (Throwable t2) {
                    appendLog("重建后接代理失败：" + t2);
                }
                forceInject = true;
                nv.loadUrl(u);
                appendLog("新网页已挂好，脚本会强制重挂一次：" + u);
            }
        }, 160L);
    }

    String firstRunTip() {
        try {
            String nm = Site.label(this);
            String home = Site.host(Site.DEFAULT);
            String cur = com.tyxy.agent.core.Wv.url();
            if (cur == null || cur.length() < 6) {
                cur = Site.DEFAULT;
            }
            if (Site.needLogin(cur)) {
                return "首次用：这一站（" + nm + "）要登录，在网页里登一次，登录状态会记住";
            }
            if (Site.isSearch(cur)) {
                return "首次用：当前是搜索站（" + nm + "），不能对话。点站点菜单换一个";
            }
            return "首次用：" + nm + "（" + home + "）免登录，直接在输入框说话就行";
        } catch (Throwable t) {
            return "首次用：在网页里说话就行，不用先登录";
        }
    }

    void applyShape(WebView w, boolean desk) {
        if (w == null) {
            return;
        }
        try {
            WebSettings s = w.getSettings();
            s.setUseWideViewPort(desk);
            s.setLoadWithOverviewMode(desk);
            com.tyxy.agent.core.Box.applyUa(this, com.tyxy.agent.core.Box.current(this));
        } catch (Throwable t) {
        }
    }

    void switchSite(String home) {
        String v = home == null ? "" : home.trim();
        if (v.length() == 0) {
            v = Site.DEFAULT;
        }
        String cal = "";
        try {
            cal = Cfg.siteHome(this, Site.host(v));
        } catch (Throwable tcal) {
            cal = "";
        }
        if (cal.length() > 6 && Site.host(cal).length() > 0 && !cal.equals(v)) {
            appendLog("这一站学过入口：" + cal);
            v = cal;
        }
        String tgt = Site.host(v);
        long nowMs = System.currentTimeMillis();
        if (tgt.length() > 0 && tgt.equals(Site.host(cfg.home)) && nowMs - lastSiteAt < 6000L
                && wv != null && wv.getUrl() != null && wv.getUrl().indexOf(tgt) >= 0) {
            appendLog("同一站刚换过，不再重建：" + tgt);
            toastMsg("已经在这一站了，不用重开");
            return;
        }
        lastSiteAt = nowMs;
        try {
            String cur = wv == null ? null : wv.getUrl();
            if (cur != null && cur.startsWith("http") && !isShareUrl(cur) && keyOf(cur).length() > 0) {
                Cfg.chatOfSet(this, Site.host(cur), cur);
            }
        } catch (Throwable tc) {
        }
        String remember = Cfg.chatOf(this, tgt);
        String open = v;
        if (remember.length() > 0 && remember.indexOf(tgt) >= 0 && keyOf(remember).length() > 0) {
            open = remember;
        }
        String prev = Site.label(this);
        cfg.home = v;
        cfg.save(this);
        Site.reset();
        forgetChatUrl();
        appendLog("换站点：" + cfg.home + "（" + Site.label(this) + "）");
        String nl = Site.label(this);
        if (!nl.equals(prev)) {
            chatAdd("系统", "已换到 " + nl + "：网页整个重建，之前的页面状态不带走，登录状态由那个站点自己记。");
        }
        if (cfg.apiOnly) {
            chatAdd("系统", "API 专用模式：接口自动跟着换成「" + nl + "」，外部那些 Agent 不用改配置，"
                    + "下一次请求就用这一站回话（页面加载好才接活）。");
            if (Agent.I != null && Agent.I.running) {
                Agent.I.quiet();
            }
        }
        if (Site.needVpn(v)) {
            probeNet(v, Site.label(this));
        }
        rebuildWeb(open);
        String note = Cfg.siteNote(this, Site.host(v));
        String tail = "";
        if (note.length() > 0) {
            String[] parts = note.split("\\|");
            if (parts.length >= 1 && "0".equals(parts[0])) {
                tail = "，上次是通的";
            } else if (parts.length >= 3 && parts[2].length() > 0) {
                tail = "，上次没通（" + parts[2] + "）";
            } else if (parts.length >= 1 && "9".equals(parts[0])) {
                tail = "，上次脚本没挂上";
            }
        }
        toastMsg("正在打开 " + Site.label(this) + tail);
        refreshAuthHead(null);
        siteGen++;
        final int gen = siteGen;
        ui.postDelayed(new Runnable() {
            public void run() {
                if (gen != siteGen) {
                    return;
                }
                autoVerify();
            }
        }, 12000L);
    }

    void autoVerify() {
        autoVerify(0);
    }

    void autoVerify(final int round) {
        if (Agent.I == null || wv == null) {
            return;
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String js = "(function(){try{var o=window.Tyxy?window.Tyxy.probe():null;"
                        + "if(!o)return '{\"s\":9,\"w\":\"网页脚本没挂上\",\"h\":\"\"}';"
                        + "return JSON.stringify({s:o.state,w:String(o.why||''),h:String(o.host||''),b:String(o.build||'')});}"
                        + "catch(e){return '{\"s\":9,\"w\":\"脚本报错\",\"h\":\"\"}';}})()";
                String raw = Agent.I.readJs(js, 9000);
                String j2 = raw == null ? "" : Agent.unquote(raw);
                if (j2 == null || j2.length() < 2) {
                    return;
                }
                int st = 9;
                String why = "";
                String host = "";
                try {
                    org.json.JSONObject o = new org.json.JSONObject(j2);
                    st = o.optInt("s", 9);
                    why = o.optString("w", "");
                    host = o.optString("h", "");
                } catch (Throwable t) {
                    return;
                }
                if (st != 0 && round < 2) {
                    int pg = 100;
                    try {
                        WebView cur = wv;
                        pg = cur == null ? 100 : cur.getProgress();
                    } catch (Throwable tp) {
                    }
                    if (pg < 100) {
                        final int g2 = siteGen;
                        ui.postDelayed(new Runnable() {
                            public void run() {
                                if (g2 != siteGen) {
                                    return;
                                }
                                autoVerify(round + 1);
                            }
                        }, 6000L);
                        return;
                    }
                }
                Cfg.siteNoteSet(MainActivity.this, host, System.currentTimeMillis(), st, why);
                if (st == 0) {
                    learnBackup();
                }
                final String msg;
                if (st == 0) {
                    msg = "这一站通了：输入框和发送键都找到了（" + host + "）。直接说事就行。";
                } else if (st == 9) {
                    msg = "换站后脚本还没就绪" + (why == null || why.length() == 0 ? "" : "（" + why + "）")
                            + "。页面可能还在加载——等两秒它会自己重挂；两秒后还这样，点右上「网页」看一眼，或点「修复网页」，不用重启软件。";
                } else {
                    msg = "这一站还没就绪（" + why + "）。地址：" + host + "。要换请在站点面板再选一站，不用重启。";
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", msg);
                    }
                });
            }
        }, "tyxy-autoverify");
    }

    void goHome() {
        forgetChatUrl();
        appendLog("回站点首页：" + Site.home(this));
        if (wv != null) {
            wv.loadUrl(Site.home(this));
        }
        toastMsg("回首页了");
    }

    abstract static class LineCb {
        abstract void on(String s);
    }

    void askLine(String title, String hint, final LineCb cb) {
        final EditText ed = new EditText(this);
        ed.setHint(hint);
        ed.setTextSize(14);
        ed.setSingleLine(true);
        ed.setPadding(dp(14), dp(10), dp(14), dp(10));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(ed)
                .setPositiveButton("好", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        cb.on(ed.getText().toString().trim());
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void toolsDlg() {
        askLine("查工具", "搜名字或用途，比如 截图 / 文件 / 网页 / 算；留空列全部", new LineCb() {
            void on(String s) {
                Sheet.info(MainActivity.this, "工具清单", Tools.find(s));
            }
        });
    }

    void unitsDlg() {
        askLine("单位换算", "写三段：数值 原单位 目标单位，比如 100 km mile", new LineCb() {
            void on(String s) {
                String[] ps = s.split("\\s+");
                if (ps.length < 2) {
                    toastMsg("要写至少两段，比如 100 km");
                    return;
                }
                String to = ps.length > 2 ? ps[2] : "";
                Sheet.info(MainActivity.this, "单位换算",
                        Gadgets.units(ps[0], ps[1], to) + "\n\n也可以直接让 AI 用 <units v=\"…\" from=\"…\" to=\"…\"/>");
            }
        });
    }

    void randDlg() {
        askLine("随机密码", "要几位，比如 16", new LineCb() {
            void on(String s) {
                int n = 16;
                try {
                    n = Integer.parseInt(s.trim());
                } catch (Throwable t) {
                }
                if (n <= 0) {
                    n = 16;
                }
                String p = Gadgets.rand(0, 0, 0, n, "");
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("pw", p));
                } catch (Throwable t) {
                }
                Sheet.info(MainActivity.this, "随机密码（已复制）", p + "\n\n" + n + " 位，去掉容易看错的 0O1lI");
            }
        });
    }

    void toolboxDlg() {
        final String[] names = new String[]{"算一下", "单位换算", "随机密码", "看内存", "谁最占地方",
                "查工具", "查重复文件", "剪贴板", "录 15 秒", "停录音", "站点自检", "网页体检", "回首页"};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(6), dp(12), dp(10));
        LinearLayout row = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                box.addView(row, Style.lp(-1, dp(44), 0, 0, 0, 0));
            }
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(names[i]);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(12.5f);
            b.setTextColor(Style.TXT);
            b.setBackground(Style.round(0xFF12201C, dp(12), 0, 0));
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    toolPick(idx);
                }
            });
            Style.press(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.rightMargin = dp(8);
            row.addView(b, lp);
        }
        new AlertDialog.Builder(this)
                .setTitle("工具箱")
                .setView(box)
                .setNegativeButton("关", null)
                .show();
    }

    void toolPick(int i) {
        if (i == 0) {
            calcDlg();
        } else if (i == 1) {
            unitsDlg();
        } else if (i == 2) {
            randDlg();
        } else if (i == 3) {
            timeSpaceDlg();
        } else if (i == 4) {
            duDlg();
        } else if (i == 5) {
            toolsDlg();
        } else if (i == 6) {
            askLine("查重复文件", "扫哪个目录，默认 /sdcard/Download", new LineCb() {
                void on(String s) {
                    final String dir = s.length() == 0 ? "/sdcard/Download" : s;
                    toastMsg("正在算 md5，大目录要等一会儿");
                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                        public void run() {
                            final String r = Gadgets.hashdir(dir, 0);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    Sheet.info(MainActivity.this, "重复文件", r);
                                }
                            });
                        }
                    });
                }
            });
        } else if (i == 7) {
            String t = clipGet();
            Sheet.info(this, "剪贴板", (t == null || t.length() == 0) ? "现在是空的" : t);
        } else if (i == 8) {
            String r = Rec.start(this, "", 15);
            toastMsg(r);
        } else if (i == 9) {
            toastMsg(Rec.stop("你点了停"));
        } else if (i == 10) {
            siteCheck();
        } else if (i == 11) {
            webHealthDlg();
        } else if (i == 12) {
            goHome();
        }
    }

    void siteCheck() {
        if (wv == null) {
            toastMsg("网页还没起来");
            return;
        }
        if (Agent.I == null) {
            toastMsg("代理还没起来，先发一句话让它启动");
            return;
        }
        final String site = Site.label(this);
        toastMsg("正在体检当前站点");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String audit = "";
                try {
                    audit = siteAudit();
                } catch (Throwable t) {
                    audit = "探测没跑成：" + t;
                }
                String draft = Agent.unquote(Agent.I.readJs("(function(){try{return window.Tyxy&&window.Tyxy.draft?String(window.Tyxy.draft()):'noscript';}catch(e){return 'err';}})()", 3000));
                String dom = Agent.unquote(Agent.I.readJs("(function(){try{if(!window.Tyxy||!window.Tyxy.dom)return 'noscript';var a=window.Tyxy.dom('',6);return a?'能列出 '+(a.length?a.length:0)+' 个可点元素':'没列出元素';}catch(e){return 'err:'+e;}})()", 4000));
                final String msg = "站点：" + site + "\n\n" + audit
                        + "\n\n框里草稿字数：" + clean(draft)
                        + "\n可点元素：" + clean(dom)
                        + "\n\n这一份已经记进台账，换站后 <site do=\"list\"/> 能看到每站的等级、时间、有没有真收到过回复。";
                runOnUiThread(new Runnable() {
                    public void run() {
                        Sheet.info(MainActivity.this, "站点自检", msg);
                    }
                });
            }
        });
    }

    String clean(String s) {
        if (s == null) {
            return "?";
        }
        String t = s.trim();
        if (t.startsWith("\"") && t.endsWith("\"") && t.length() >= 2) {
            t = t.substring(1, t.length() - 1);
        }
        return t.replace("\\n", " ").replace("\\\"", "\"");
    }

    void calcDlg() {
        final EditText ed = new EditText(this);
        ed.setHint("比如 (1200-300)*0.85 或 sqrt(144)+pow(2,10)");
        ed.setTextSize(14);
        ed.setSingleLine(true);
        ed.setPadding(dp(14), dp(10), dp(14), dp(10));
        new AlertDialog.Builder(this)
                .setTitle("算一下")
                .setView(ed)
                .setPositiveButton("算", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = ed.getText().toString().trim();
                        if (v.length() == 0) {
                            return;
                        }
                        Sheet.info(MainActivity.this, "算一下", v + "\n= " + Gadgets.calc(v));
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void timeSpaceDlg() {
        String r = Gadgets.timeCall("", "", "", "") + "\n\n" + Gadgets.mem(this);
        Sheet.info(this, "时间与空间", r);
    }

    void duDlg() {
        toastMsg("正在扫 /sdcard，大目录要等几秒");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = Gadgets.du("/sdcard", 12, 0);
                runOnUiThread(new Runnable() {
                    public void run() {
                        Sheet.info(MainActivity.this, "谁最占地方", r);
                    }
                });
            }
        });
    }

    void webDraft() {
        if (wv == null) {
            toastMsg("网页还没加载好");
            return;
        }
        try {
            wv.evaluateJavascript("(function(){try{if(!window.Tyxy||!window.Tyxy.draft)return 'noscript';"
                    + "var n=window.Tyxy.draft();var e=document.querySelector('textarea')||document.querySelector('[contenteditable=\"true\"]');"
                    + "var t=e?(e.value!==undefined?e.value:e.innerText||''):'';t=String(t).replace(/\\s+/g,' ').slice(0,120);return n+'|'+t;}catch(e){return 'err:'+e}})()",
                    new ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            String r = v == null ? "?" : v.replace("\\\"", "\"");
                            if (r.indexOf("noscript") >= 0) {
                                toastMsg("脚本没挂上，先点「重挂网页脚本」");
                                return;
                            }
                            int p = r.indexOf('|');
                            String n = p > 0 ? r.substring(0, p) : "?";
                            String t = p > 0 ? r.substring(p + 1) : "";
                            StringBuilder b = new StringBuilder();
                            if ("-1".equals(n.trim())) {
                                b.append("页面上没找到输入框：可能停在对话列表页，或者这个站点结构不一样。\n\n");
                                b.append("点右上「网页」看一眼，进到某个对话里再试。");
                                Sheet.info(MainActivity.this, "网页输入框", b.toString());
                                return;
                            }
                            b.append("字数：").append(n).append("\n\n");
                            if (t.length() == 0) {
                                b.append("输入框是空的，可以正常发。");
                            } else {
                                b.append("开头一段：\n").append(t);
                                b.append("\n\n如果这不是你要发的内容，就是上次打断留下的残文，点「清掉输入框里的半截字」。");
                            }
                            appendLog("输入框当前：" + n + " 字");
                            Sheet.info(MainActivity.this, "网页输入框", b.toString());
                        }
                    });
        } catch (Throwable t) {
            appendLog("读输入框失败：" + t);
        }
    }

    void webClean(final boolean tell) {
        if (wv == null || Agent.I == null) {
            toastMsg("网页还没加载好");
            return;
        }
        if (Agent.I.typing) {
            toastMsg("正在打字，等它打完再清");
            return;
        }
        try {
            wv.evaluateJavascript("(function(){try{return window.Tyxy&&window.Tyxy.clearInput?String(window.Tyxy.clearInput()):'noscript'}catch(e){return 'err:'+e}})()", new ValueCallback<String>() {
                public void onReceiveValue(String v) {
                    String r = v == null ? "?" : v.replace("\"", "");
                    appendLog("清网页输入框：" + r);
                    if (tell) {
                        if (r.startsWith("true")) {
                            toastMsg("输入框清空了");
                        } else if (r.contains("noscript")) {
                            toastMsg("脚本没挂上，先点「重挂网页脚本」");
                        } else {
                            toastMsg("没清掉（" + r + "）：切到网页看一下输入框");
                        }
                    }
                }
            });
        } catch (Throwable t) {
            appendLog("清输入框失败：" + t);
        }
    }

    void webRemount() {
        if (wv == null) {
            toastMsg("网页还没加载好");
            return;
        }
        if (Agent.I != null && Agent.I.typing) {
            toastMsg("正在打字，重挂会打断，先别点");
            return;
        }
        inject(true);
        appendLog("手动重挂网页脚本");
        toastMsg("已重挂，1 秒后看日志确认");
    }

    void afterNotifyStop() {
        try {
            chatAdd("系统", "通知栏里点了停止");
            if (statusDot != null) {
                statusDot.setText(qMsg.isEmpty() ? "● 就绪" : "● 排队 " + qMsg.size());
            }
            if (runBar != null) {
                runBar.setText(Run.text());
            }
        } catch (Throwable t) {
        }
    }

    void nowSend() {
        boolean had = false;
        try {
            if (Agent.I != null && Agent.I.typing) {
                Toast.makeText(this, "正在往输入框打字，等它打完", Toast.LENGTH_SHORT).show();
                return;
            }
            Rate.skip();
            if (qMsg.size() > 0) {
                had = true;
                String nx = qMsg.remove(0);
                chatAdd("系统", "不等了，这句现在就发" + (qMsg.isEmpty() ? "" : "（还剩 " + qMsg.size() + " 句排着）"));
                if (statusDot != null) {
                    statusDot.setText(qMsg.isEmpty() ? "● 就绪" : "● 排队 " + qMsg.size());
                }
                if (Agent.I != null && nx != null) {
                    Agent.I.send(nx);
                }
            } else if (sendWaiting()) {
                had = true;
                chatAdd("系统", "不等节奏了，直接把这句注入网页");
            }
            if (had) {
                appendLog("点了立即发送：跳过节奏等待");
            } else {
                Toast.makeText(this, "现在没有在等的东西", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable t) {
            appendLog("立即发送出错：" + t);
        }
    }

    void sendFromChat() {
        String s2 = chatInput.getText().toString().trim();
        if (s2.length() == 0 && pending.size() == 0) {
            return;
        }
        chatInput.setText("");
        try {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("draft", "").apply();
        } catch (Throwable t) {
        }
        String here = lastUrl == null ? "" : lastUrl;
        if (here.indexOf("/a/chat/s/") < 0 && chatUrlSaved().length() > 0 && !warnedNewChat) {
            warnedNewChat = true;
            chatAdd("系统", "现在是新对话，之前的内容 AI 看不到。要接着上次聊，点「历史」选那个对话，或者重启应用会自动回到上次那个。");
        }
        boolean queued = false;
        if (Agent.I != null && Agent.I.running && Agent.I.busy && pending.size() == 0 && s2.length() > 0) {
            queued = true;
            qMsg.add(s2);
            chatInput.setText("");
        }
        StringBuilder show = new StringBuilder(s2);
        if (pending.size() > 0) {
            show.append("\n[附件 ").append(pending.size()).append(" 个]");
        }
        if (queued) {
            show.append("\n⏳ 排队中（正在执行第 ").append(Run.lastStep > 0 ? Run.lastStep : Run.steps).append(" 步）");
        }
        chatAdd("我", show.toString());
        if (queued) {
            chatAdd("系统", "这句排在第 " + qMsg.size() + " 位。正在动手机的时候插话容易点错，等这一轮工具跑完立刻发。");
            if (statusDot != null) {
                statusDot.setText("● 排队 " + qMsg.size());
            }
            return;
        }
        sendingUser = true;
        lastSendAt = System.currentTimeMillis();
        lastUserText = s2;
        lastUserAt = System.currentTimeMillis();
        userTextFresh = true;
        if (statusDot != null) {
            statusDot.setText("● 发送中…");
            statusDot.setTextColor(ACC);
        }
        TaskStore.save(this, s2.length() > 0 ? s2 : "[只有附件]", true);
        if (Agent.I != null) {
            if (!Agent.I.running) {
                appendLog("代理没在跑，但这句会直接发给 AI");
            }
            if (pending.size() > 0) {
                sentPending.clear();
                sentPending.addAll(pending);
                Agent.I.sendUser(s2, new ArrayList<String>(pending));
                pending.clear();
                updateAttachInfo();
            } else {
                Agent.I.send(s2);
            }
        }
    }

    void resumeHint() {
        String[] r = TaskStore.read(this);
        if (!"1".equals(r[0]) || r[1].length() == 0) {
            return;
        }
        if (TaskStore.stale(this)) {
            TaskStore.markDone(this);
            appendLog("上次那件事已经过了 24 小时，当它作废了，不再提");
            return;
        }
        int lastStep = TaskStore.lastStep(this);
        String t = r[1];
        if (t.length() > 60) {
            t = t.substring(0, 60) + "…";
        }
        appendLog("上次那件事没标完成：" + t + (lastStep > 0 ? "（停在第 " + lastStep + " 步）" : ""));
        chatAdd("系统", "上次那件事停在中途：" + t + "\n想接着做，点悬浮球面板里的「上次任务」；不想做就长期放着，我不会自己发。");
    }

    void resumeDlg() {
        String[] r = TaskStore.read(this);
        if (!"1".equals(r[0]) || r[1].length() == 0) {
            Sheet.info(this, "上次任务", "没有没做完的任务。");
            return;
        }
        if (TaskStore.stale(this)) {
            TaskStore.markDone(this);
            Sheet.info(this, "上次任务", "上次那件已经过了 24 小时，自动作废了，不再提。");
            return;
        }
        final String task = r[1];
        final String pg = TaskStore.progressText(this);
        final int lastStep = TaskStore.lastStep(this);
        String head = task.length() > 200 ? task.substring(0, 200) + "…" : task;
        String msg = head;
        if (lastStep > 0) {
            msg = msg + "\n\n上次停在第 " + lastStep + " 步。最近做过的：\n" + pg;
            if (msg.length() > 1400) {
                msg = msg.substring(0, 1400) + "…";
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(lastStep > 0 ? ("上次没做完 · 停在第 " + lastStep + " 步") : "上次的任务没做完")
                .setMessage(msg)
                .setPositiveButton("接着做", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (Agent.I == null) {
                            return;
                        }
                        Agent.I.start();
                        String send = "上次这件事：" + task + "\n\n先看一眼下面已经做过的，只做还没做的部分。如果其实已经做完了，直接说做完了，不要重复，也不要重新评估一遍。";
                        String plan = TaskStore.plan(MainActivity.this);
                        if (plan.length() > 0) {
                            send = send + "\n\n当时的计划：\n" + plan;
                        }
                        if (pg.length() > 0) {
                            send = send + "\n\n这些已经做过了：\n" + pg
                                    + "\n只补没成功的，别的别重来。";
                        }
                        sendQuick(send);
                        TaskStore.save(MainActivity.this, task, true);
                    }
                })
                .setNeutralButton("丢掉", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        TaskStore.clear(MainActivity.this);
                    }
                })
                .setNegativeButton("以后再说", null)
                .show();
    }

    void restoreChat() {
        restoring = true;
        try {
            flowLoad();
            int n = flow.size();
            if (n == 0) {
                restoring = false;
                return;
            }
            flowN = Math.min(WIN, n);
            flowFrom = n - flowN;
            if (flowFrom < 0) {
                flowFrom = 0;
            }
            restoring = false;
            renderFlow(false);
            if (chatScroll != null) {
                chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
            }
            if (n > WIN) {
                addBubble("本机存档共 " + n + " 条，先显示最后 " + flowN + " 条；右侧竖条可以拖，顶部有「更早」按钮", 3);
            }
        } catch (Throwable t) {
        }
        restoring = false;
    }

    void cronDlg() {
        final java.util.ArrayList<Cron.Item> all = Cron.load(this);
        final String listText = Cron.list(this);
        final String[] items;
        if (all.isEmpty()) {
            items = new String[]{"新建定时任务", "说明：到点会发一条消息给 AI，并让代理接管"};
        } else {
            items = new String[all.size() + 2];
            items[0] = "新建定时任务";
            for (int i = 0; i < all.size(); i++) {
                Cron.Item it = all.get(i);
                items[i + 1] = "删 " + Cron.span(it) + (it.everyMin > 0 ? "" : (it.daily ? " 每天" : " 一次"))
                        + (it.enabled ? "" : "（已停）") + "：" + Cron.brief(it.text);
            }
            items[items.length - 1] = "全部删掉";
        }
        Sheet.list(this, "定时任务", listText, items, -1, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            cronAddDlg();
                            return;
                        }
                        if (all.isEmpty()) {
                            return;
                        }
                        if (w == items.length - 1) {
                            for (int i = 0; i < all.size(); i++) {
                                Cron.del(MainActivity.this, "" + all.get(i).id);
                            }
                            chatAdd("系统", "定时任务已全部删除");
                            return;
                        }
                        Cron.Item it = all.get(w - 1);
                        String r = Cron.del(MainActivity.this, "" + it.id);
                        chatAdd("系统", r);
                    }
                });
    }

    void cronAddDlg() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);
        final EditText tTime = new EditText(this);
        tTime.setHint("时间，例：08:30（填了下面的间隔就忽略这里）");
        tTime.setText("08:30");
        box.addView(tTime);
        final EditText tEvery = new EditText(this);
        tEvery.setHint("每隔多久，例：30m、2h（不填就按上面的钟点）");
        box.addView(tEvery);
        final EditText tText = new EditText(this);
        tText.setHint("到点发给 AI 的话，例：汇报今天天气并提醒我带伞");
        tText.setMinLines(2);
        box.addView(tText);
        final CheckBox daily = new CheckBox(this);
        daily.setText("每天重复（不勾就只跑一次；填了间隔就不用管这个）");
        daily.setChecked(true);
        box.addView(daily);
        final CheckBox only = new CheckBox(this);
        only.setText("只提醒我，不交给 AI（省流量省额度）");
        box.addView(only);
        new AlertDialog.Builder(this)
                .setTitle("新建定时任务")
                .setView(box)
                .setPositiveButton("加上", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r;
                        int ev = Cron.everyOf(tEvery.getText().toString().trim());
                        if (ev > 0) {
                            r = Cron.addEvery(MainActivity.this, ev, tText.getText().toString().trim(), only.isChecked());
                        } else {
                            r = Cron.add(MainActivity.this, tTime.getText().toString().trim(),
                                    daily.isChecked(), tText.getText().toString().trim(), only.isChecked());
                        }
                        chatAdd("系统", r);
                        if (!Keep.battOk(MainActivity.this)) {
                            chatAdd("系统", "提醒：电池优化没放行，定时任务可能不准时甚至不响。点「保活」处理一下。");
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void evtDlg() {
        final String rep = Evt.readable(60);
        final AlertDialog d2 = new AlertDialog.Builder(this)
                .setTitle("事件流（今天）")
                .setMessage(rep)
                .setPositiveButton("导出", null)
                .setNeutralButton("复制", null)
                .setNegativeButton("关", null)
                .create();
        d2.setOnShowListener(new DialogInterface.OnShowListener() {
            public void onShow(DialogInterface dd) {
                d2.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        String p = Evt.export();
                        if (p.length() == 0) {
                            Toast.makeText(MainActivity.this, "没有可导出的记录", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        chatAdd("系统", "事件流已导出：" + p);
                        Toast.makeText(MainActivity.this, p, Toast.LENGTH_LONG).show();
                    }
                });
                d2.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("evt", rep));
                            Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                        } catch (Throwable t) {
                        }
                    }
                });
            }
        });
        d2.show();
    }

    void keepDlg() {
        final String rep = Keep.report(this);
        new AlertDialog.Builder(this)
                .setTitle("保活（后台不被打断）")
                .setMessage(rep)
                .setPositiveButton("电池白名单", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r = Keep.askBatt(MainActivity.this);
                        chatAdd("系统", r);
                    }
                })
                .setNeutralButton("自启动", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r = Keep.autoStart(MainActivity.this);
                        chatAdd("系统", r);
                    }
                })
                .setNegativeButton("关", null)
                .show();
    }

    interface KnobCb {
        void on(boolean v);
    }

    interface Pick {
        void on(int i);
    }

    interface TextCb {
        void on(String s);
    }

    static class Knob extends View {
        float p = 0f;
        boolean on = false;
        final android.graphics.Paint pt = new android.graphics.Paint(1);

        Knob(Context c, boolean v) {
            super(c);
            on = v;
            p = v ? 1f : 0f;
            setMinimumWidth(Style.dp(c, 44));
            setMinimumHeight(Style.dp(c, 26));
        }

        protected void onMeasure(int ws, int hs) {
            int w = Style.dp(getContext(), 44);
            int h = Style.dp(getContext(), 26);
            if (MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY) {
                w = MeasureSpec.getSize(ws);
            }
            if (MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY) {
                h = MeasureSpec.getSize(hs);
            }
            setMeasuredDimension(w, h);
        }

        void set(boolean v) {
            on = v;
            final float from = p;
            final float to = v ? 1f : 0f;
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(from, to);
            a.setDuration(170);
            a.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(android.animation.ValueAnimator an) {
                    p = ((Float) an.getAnimatedValue()).floatValue();
                    invalidate();
                }
            });
            a.start();
        }

        static int mix(int a, int b, float t) {
            int ar = (a >> 16) & 255;
            int ag = (a >> 8) & 255;
            int ab = a & 255;
            int br = (b >> 16) & 255;
            int bg = (b >> 8) & 255;
            int bb = b & 255;
            int r = (int) (ar + (br - ar) * t);
            int g = (int) (ag + (bg - ag) * t);
            int bl = (int) (ab + (bb - ab) * t);
            return 0xFF000000 | (r << 16) | (g << 8) | bl;
        }

        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float rad = h / 2f;
            pt.setColor(mix(0xFF25332F, Style.ACC, p));
            cv.drawRoundRect(0, 0, w, h, rad, rad, pt);
            float pad = Style.dp(getContext(), 3);
            float d2 = h - pad * 2;
            float x = pad + (w - d2 - pad * 2) * p;
            pt.setColor(p > 0.5f ? 0xFF06231B : 0xFFE9F2F0);
            cv.drawCircle(x + d2 / 2f, h / 2f, d2 / 2f, pt);
        }
    }

    View srow(String title, String sub, View right, final Runnable click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Style.label(this, title, 13f, Style.TXT), new LinearLayout.LayoutParams(-2, -2));
        if (sub != null && sub.length() > 0) {
            TextView s2 = Style.label(this, sub, 10.5f, Style.SUB);
            s2.setPadding(0, dp(3), 0, 0);
            s2.setMaxLines(2);
            col.addView(s2, new LinearLayout.LayoutParams(-2, -2));
        }
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) {
            LinearLayout rc = new LinearLayout(this);
            rc.setGravity(Gravity.CENTER_VERTICAL);
            ViewGroup.LayoutParams rlp = right.getLayoutParams();
            if (rlp == null) {
                rlp = new LinearLayout.LayoutParams(-2, -2);
            }
            rc.addView(right, rlp);
            row.addView(rc, new LinearLayout.LayoutParams(-2, -2));
        }
        if (click != null) {
            Style.press(row);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    click.run();
                }
            });
        }
        return row;
    }

    View sw(String title, String sub, boolean on, final KnobCb cb) {
        final Knob k = new Knob(this, on);
        k.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(26)));
        return srow(title, sub, k, new Runnable() {
            public void run() {
                boolean v = !k.on;
                k.set(v);
                cb.on(v);
            }
        });
    }

    View snav(String title, String sub, final Runnable click) {
        TextView ar = Style.label(this, "›", 17f, 0xFF5E7A75);
        return srow(title, sub, ar, click);
    }

    View sgroup(String title, View[] rows) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        if (title != null && title.length() > 0) {
            TextView h = Style.label(this, title, 10.5f, 0xFF6F8A86);
            h.setPadding(dp(8), 0, 0, dp(7));
            box.addView(h, new LinearLayout.LayoutParams(-2, -2));
        }
        LinearLayout card = Style.card(this);
        for (int i = 0; i < rows.length; i++) {
            if (i > 0) {
                View dv = new View(this);
                dv.setBackgroundColor(0x148FA6B2);
                card.addView(dv, new LinearLayout.LayoutParams(-1, dp(1)));
            }
            card.addView(rows[i], new LinearLayout.LayoutParams(-1, -2));
        }
        box.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    void pick(String title, String[] items, int cur, final Pick cb) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(22));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF13211F);
        float r2 = dp(22);
        bg.setCornerRadii(new float[]{r2, r2, r2, r2, 0, 0, 0, 0});
        box.setBackground(bg);
        TextView t = Style.label(this, title, 13f, Style.TXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(6), 0, 0, dp(10));
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(14), dp(13), dp(14), dp(13));
            r.setBackground(Style.round(i == cur ? 0x243DDC97 : 0x00000000, dp(13), 0, 0));
            r.addView(Style.label(this, items[i], 13f, i == cur ? Style.ACC : Style.TXT), new LinearLayout.LayoutParams(0, -2, 1f));
            if (i == cur) {
                r.addView(Style.label(this, "✓", 14f, Style.ACC), new LinearLayout.LayoutParams(-2, -2));
            }
            Style.press(r);
            r.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    d.dismiss();
                    cb.on(idx);
                }
            });
            box.addView(r, Style.lp(-1, -2, 0, dp(2), 0, 0));
        }
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams at = w.getAttributes();
            at.dimAmount = 0.55f;
            at.width = -1;
            at.height = -2;
            w.setAttributes(at);
        }
        d.show();
        Window w2 = d.getWindow();
        if (w2 != null) {
            w2.setLayout(-1, -2);
        }
    }

    String pageUrl() {
        try {
            return wv == null ? "" : String.valueOf(wv.getUrl());
        } catch (Throwable t) {
            return "";
        }
    }

    String jsSync(String code, long ms) {
        if (wv == null) {
            return "";
        }
        final String[] box = new String[]{null};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final Runnable task = new Runnable() {
            public void run() {
                try {
                    if (wv == null) {
                        latch.countDown();
                        return;
                    }
                    wv.evaluateJavascript(code, new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            box[0] = v;
                            latch.countDown();
                        }
                    });
                } catch (Throwable t) {
                    latch.countDown();
                }
            }
        };
        boolean main = android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
        if (main) {
            task.run();
            if (ms <= 0) {
                return "(异步发起，没等结果)";
            }
            return "(界面线程里不能等网页回话，已发起；稍后用同一条命令再查一次就能看到结果)";
        }
        try {
            runOnUiThread(task);
        } catch (Throwable t) {
            return "";
        }
        try {
            latch.await(ms, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
        String r = box[0];
        if (r == null) {
            return "(网页 1.5 秒内没回话：可能正在加载或脚本未注入，先用 <web/> 看状态，稍后重试)";
        }
        r = Agent.unquote(r);
        if (r == null || r.length() == 0) {
            return "(网页回了空值：元素可能不存在，或侧栏还没展开)";
        }
        return r;
    }

    String panelList() {
        return "panel 是「设置面板里的每个动作」的 AI 入口，do 取值：\n"
                + "clear      清空对话显示（存档保留）\n"
                + "clearall   连存档一起清（要 confirm=\"1\"）\n"
                + "selftest   逻辑自检（同「自检」）\n"
                + "events n=20 事件流\n"
                + "pack       导出诊断包，返回文件路径\n"
                + "clean      存储占用（各目录多大）\n"
                + "purge      真清理 out/evt/cache（要 confirm=\"1\"）\n"
                + "crash      上次崩溃记录\n"
                + "repair     修复网页（重载 + 清输入框残留 + 重置看门狗）\n"
                + "sendcheck  发送体检（输入框残留 / 回执 / 看门狗）\n"
                + "chats      列出网页里的对话（标题 + href）\n"
                + "switch h=\"href\"  切到那个对话\n"
                + "watch      看门狗与限流现状\n"
                + "ui         面板开关状态（悬浮球 / 折叠 / 字号）\n"
                + "open what=\"mcp|rate|setting|priv|chats|history|tpl|task|diag|manual|send|keep|more\"  在手机上把那个面板打开给用户看/填\n"
                + "全链路体检不在 panel 里：直接 <doctor/>（只读不改，卡住先跑它）。\n"
                + "无参数调用 <panel/> 就是这张表。";
    }

    String panelTool(String d, String x) {
        String k = d == null ? "" : d.trim().toLowerCase();
        if (k.length() == 0 || k.equals("list") || k.equals("help") || k.equals("?")) {
            return panelList();
        }
        if (k.equals("clear") || k.equals("清屏") || k.equals("cls")) {
            if (msgBox != null) {
                wipeMsgs();
            }
            foldedViews.clear();
            foldBar = null;
            lastAiTv = null;
            lastAiText = "";
            lastMarkAt = 0;
            chatAdd("系统", "对话显示已清，存档还在（重进会回来）。要连存档一起清：<panel do=\"clearall\" confirm=\"1\"/>");
            return "屏幕清了，存档保留";
        }
        if (k.equals("clearall")) {
            if (!"1".equals(x)) {
                return "会把本机这条对话的存档一起删掉，不可恢复。确实要清重发：<panel do=\"clearall\" confirm=\"1\"/>";
            }
            if (msgBox != null) {
                wipeMsgs();
            }
            foldedViews.clear();
            foldBar = null;
            lastAiTv = null;
            lastAiText = "";
            lastMarkAt = 0;
            ChatStore.clear(this, chatKey());
            return "屏幕与存档都清了";
        }
        if (k.equals("selftest") || k.equals("selfcheck") || k.equals("自检")) {
            String rep = SelfTest.run(this);
            appendLog("AI 触发自检：\n" + rep);
            return rep;
        }
        if (k.equals("events") || k.equals("event") || k.equals("事件")) {
            int n = 20;
            try {
                if (x != null && x.trim().length() > 0) {
                    n = Integer.parseInt(x.trim());
                }
            } catch (Throwable t) {
            }
            if (n < 1) {
                n = 20;
            }
            if (n > 300) {
                n = 300;
            }
            String s2 = Evt.readable(n);
            if (s2 == null || s2.trim().length() == 0) {
                return "事件流还是空的（没有任何操作记录）";
            }
            return s2;
        }
        if (k.equals("pack") || k.equals("diagpack") || k.equals("诊断包")) {
            return diagPack();
        }
        if (k.equals("clean") || k.equals("size") || k.equals("占用")) {
            return Clean.size(this);
        }
        if (k.equals("purge") || k.equals("sweep") || k.equals("清理")) {
            if (!"1".equals(x)) {
                return "会删掉 out/evt/cache 里的旧文件（不碰配置、不碰存档）。先看多大：<panel do=\"clean\"/>；"
                        + "确实要清重发：<panel do=\"purge\" confirm=\"1\"/>";
            }
            String r = Clean.sweep(this);
            return (r == null || r.equals("clean")) ? "没有可清的，已经挺干净" : r;
        }
        if (k.equals("crash") || k.equals("崩溃")) {
            String cl = Crash.last(this);
            if (cl == null || cl.length() == 0) {
                return "没有崩溃记录";
            }
            return cl;
        }
        if (k.equals("repair") || k.equals("修复") || k.equals("fix")) {
            StringBuilder sb = new StringBuilder();
            try {
                if (wv != null) {
                    wv.evaluateJavascript("try{window.Tyxy&&window.Tyxy.repair&&window.Tyxy.repair()}catch(e){}", null);
                    sb.append("已让脚本重置发送态；");
                }
            } catch (Throwable t) {
            }
            try {
                if (Agent.I != null) {
                    Agent.I.sweepDraft("panel repair");
                    sb.append("输入框残留已清；");
                }
            } catch (Throwable t) {
            }
            reloadPage();
            sb.append("页面已重载。等它加载完再发。");
            appendLog("AI 修复网页：" + sb);
            return sb.toString();
        }
        if (k.equals("sendcheck") || k.equals("体检") || k.equals("send")) {
            StringBuilder sb = new StringBuilder();
            sb.append("输入框残留：").append(jsSync("(function(){try{return window.Tyxy&&window.Tyxy.draft?String(window.Tyxy.draft()):'noscript'}catch(e){return 'err'}})()", 1200)).append(" 字\n");
            sb.append("发送键候选：").append(jsSync("(function(){try{var p=window.Tyxy&&window.Tyxy.probe?window.Tyxy.probe():null;return p?String(p.cand?p.cand.length:0):'noscript'}catch(e){return 'err'}})()", 1200)).append(" 个\n");
            sb.append("页面繁忙标记：").append(jsSync("(function(){try{return String(!!(window.Tyxy&&window.Tyxy.busy&&window.Tyxy.busy()))}catch(e){return 'err'}})()", 1200)).append("\n");
            if (Agent.I != null) {
                String ls = Agent.lastSentText;
                sb.append("上一条发出的内容：").append(ls == null || ls.length() == 0 ? "（无）" : ls.length() + " 字").append("\n");
                sb.append("看门狗：").append(Agent.I.watchText()).append("\n");
            } else {
                sb.append("代理未初始化（先点开始代理）\n");
            }
            sb.append("地址：").append(wv == null ? "?" : String.valueOf(wv.getUrl()));
            return sb.toString();
        }
        if (k.equals("chats") || k.equals("对话")) {
            String js = jsSync("(function(){try{return window.Tyxy&&window.Tyxy.chats?window.Tyxy.chats():'[]'}catch(e){return '[]'}})()", 1500);
            if (js == null || js.length() == 0) {
                return "没读到（脚本没注入或页面没登录）。先 <web do=\"reload\"/> 再试。";
            }
            StringBuilder sb = new StringBuilder();
            try {
                org.json.JSONArray a = new org.json.JSONArray(js);
                if (a.length() == 0) {
                    return "列表为空。侧栏可能是折叠或懒加载的，先让用户展开侧栏，再 <panel do=\"chats\"/>。";
                }
                sb.append("共 ").append(a.length()).append(" 个：\n");
                for (int i = 0; i < a.length() && i < 40; i++) {
                    org.json.JSONObject o = a.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    sb.append(i + 1).append(". ").append(o.optString("t", "?")).append("  h=").append(o.optString("h", "")).append("\n");
                }
            } catch (Throwable t) {
                return "解析失败：" + t + "\n原文：" + js;
            }
            sb.append("切过去：<panel do=\"switch\" h=\"上面那串 h\"/>");
            return sb.toString();
        }
        if (k.equals("switch") || k.equals("goto") || k.equals("切换")) {
            String h = x == null ? "" : x.trim();
            if (h.length() == 0) {
                return "要写 h：先 <panel do=\"chats\"/> 拿 href，再 <panel do=\"switch\" h=\"那个 href\"/>";
            }
            try {
                if (Agent.I != null) {
                    Agent.I.stop("AI 切到别的网页对话");
                }
            } catch (Throwable t) {
            }
            String r = jsSync("(function(){try{return window.Tyxy&&window.Tyxy.openChat?String(window.Tyxy.openChat("
                    + org.json.JSONObject.quote(h) + ")):'noscript'}catch(e){return 'err '+e}})()", 1200);
            chatAdd("系统", "切到：" + h);
            return "已切：" + h + "（脚本回：" + r + "）";
        }
        if (k.equals("stopgen") || k.equals("halt") || k.equals("停止生成") || k.equals("abortgen")) {
            String st = jsSync("(function(){try{var ok=window.Tyxy&&window.Tyxy.stopGen?window.Tyxy.stopGen():null;"
                    + "return String(ok)+'/'+String(!!(window.Tyxy&&window.Tyxy.busy&&window.Tyxy.busy()))}catch(e){return 'err '+e}})()", 1500);
            if (st == null || st.indexOf("err") == 0) {
                return "没找到接管脚本，先 <web do=\"reload\"/> 再试。返回：" + st;
            }
            chatAdd("系统", "已让网页停止生成（脚本回：" + st + "）");
            return "已点停止生成。脚本回：" + st
                    + "（前面是脚本是否找到停止键，后面是页面是否还在生成。还显示 true 就说明没点到真按钮，"
                    + "可以 <web do=\"probe\"/> 看现场，或让用户手动按一下。）";
        }
        if (k.equals("watch") || k.equals("看门狗")) {
            if (Agent.I == null) {
                return "代理未初始化";
            }
            return Agent.I.watchText();
        }
        if (k.equals("open") || k.equals("打开") || k.equals("show")) {
            String what = x == null ? "" : x.trim().toLowerCase();
            if (what.length() == 0) {
                return "要写 what：<panel do=\"open\" what=\"mcp|rate|setting|priv|chats|history|tpl|task|diag|manual|send|keep\"/>";
            }
            final String w2 = what;
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (w2.equals("mcp")) {
                            mcpDlg();
                        } else if (w2.equals("rate") || w2.equals("限流")) {
                            rateDlg();
                        } else if (w2.equals("setting") || w2.equals("all") || w2.equals("全部设置")) {
                            setDlg();
                        } else if (w2.equals("priv") || w2.equals("权限")) {
                            groupDlg(1);
                        } else if (w2.equals("chats") || w2.equals("对话")) {
                            chatsDlg();
                        } else if (w2.equals("history") || w2.equals("聊天记录")) {
                            historyDlg();
                        } else if (w2.equals("tpl") || w2.equals("模板")) {
                            tplDlg();
                        } else if (w2.equals("task") || w2.equals("定时")) {
                            cronDlg();
                        } else if (w2.equals("diag") || w2.equals("诊断")) {
                            diagnoseDlg();
                        } else if (w2.equals("manual") || w2.equals("说明书")) {
                            manualDlg();
                        } else if (w2.equals("send") || w2.equals("体检")) {
                            sendDlg();
                        } else if (w2.equals("keep") || w2.equals("保活")) {
                            keepDlg();
                        } else if (w2.equals("more") || w2.equals("更多")) {
                            moreDlg();
                        }
                    } catch (Throwable t) {
                        appendLog("AI 打开面板失败：" + t);
                    }
                }
            });
            return "已经在手机上打开「" + what + "」那个面板，让用户直接看/填；你这边不用等他操作，先说明要他做什么。";
        }
        if (k.equals("ui") || k.equals("界面")) {
            return "字号 " + cfg.font + " · 悬浮球 "
                    + (getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false) ? "隐藏" : "显示")
                    + " · 长按确认 " + cfg.confirmTouch + " · 危险确认 " + cfg.confirmRisky
                    + " · 屏幕：" + (wv == null ? "未创建" : wv.getWidth() + "x" + wv.getHeight());
        }
        return "不认识的 do=\"" + d + "\"。可用：" + panelList();
    }

    String webTool(String d, String u) {
        WebView bw = actWv != null ? actWv : this.bw;
        String k = d == null ? "" : d.trim().toLowerCase();
        try {
            if (k.equals("reload") || k.equals("reopen") || k.equals("refresh") || k.equals("重开")) {
                reloadPage();
                return "已重载对话页。地址：" + (wv == null ? "?" : String.valueOf(wv.getUrl()));
            }
            if (k.equals("nav") || k.equals("open") || k.equals("go")) {
                if (u == null || u.trim().length() == 0) {
                    return "要写 url：<web do=\"nav\" url=\"https://...\"/>";
                }
                String nu = u.trim();
                String now = wv == null ? "" : String.valueOf(wv.getUrl());
                wv.loadUrl(nu);
                if (siteKeyOf(nu).length() > 0 && !siteKeyOf(nu).equals(siteKeyOf(now))) {
                    return "已把对话站点切到 " + nu + "（这一页是对话大脑，换站等于把大脑换走）。"
                            + "只是想开个网页看内容、让用户也能看到，请改用 <page do=\"open\" url=\"…\"/>，那是 AI 浏览器，可以多窗口，对话这边不受影响。";
                }
                return "已打开 " + nu;
            }
            if (k.equals("clearcache") || k.equals("cache")) {
                if (wv != null) {
                    wv.clearCache(true);
                }
                appendLog("AI 清了网页缓存");
                return "网页缓存清了，登录态和聊天记录都没动。";
            }
            if (k.equals("cleardata") || k.equals("reset")) {
                try {
                    android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                    cm.removeAllCookies(null);
                    cm.flush();
                } catch (Throwable t) {
                }
                try {
                    android.webkit.WebStorage.getInstance().deleteAllData();
                } catch (Throwable t) {
                }
                try {
                    if (wv != null) {
                        wv.clearCache(true);
                        wv.clearFormData();
                        wv.clearHistory();
                        wv.clearSslPreferences();
                    }
                } catch (Throwable t) {
                }
                try {
                    forgetChatUrl();
                } catch (Throwable t) {
                }
                appendLog("AI 清空了网页全部数据");
                chatAdd("系统", "网页数据清干净了，登录态也一并清掉。现在跳到登录页，登完回来点「开始代理」。");
                openChatPage();
                return "清完了：cookie、本地存储、缓存、表单、历史全清，已跳到登录页。需要重新登录。";
            }
            String url = wv == null ? "?" : String.valueOf(wv.getUrl());
            String dft = "";
            if (Agent.I != null) {
                dft = Agent.I.readJs("(function(){try{var p=(window.Tyxy&&window.Tyxy.probe)?window.Tyxy.probe():null;if(!p)return 'no-script';var s='input='+(p.input?'yes':'no')+' len='+p.inputLen;if(p.login&&p.login.hit)s+=' login-page=yes';if(p.gen)s+=' generating=yes';return s}catch(e){return 'err'}})()", 1600);
            }
            return "地址：" + url + "\n页面：" + dft + "\n设的对话页：" + (chatUrlSaved().length() == 0 ? "(未设，跟随站点)" : chatUrlSaved());
        } catch (Throwable t) {
            return "网页操作失败：" + t;
        }
    }

    boolean webAiHide;
    java.util.HashMap<String, String> locks = new java.util.HashMap<String, String>();

    void applyAiBar() {
        if (webAi != null) {
            webAi.setVisibility(webAiHide ? View.GONE : View.VISIBLE);
        }
        int bm = webAiHide ? 0 : dp(46);
        for (int i = 0; i < tabViews.size(); i++) {
            View v = tabViews.get(i);
            if (v == null) {
                continue;
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (lp != null && lp.bottomMargin != bm) {
                lp.bottomMargin = bm;
                v.setLayoutParams(lp);
            }
        }
    }

    void webJunk() {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String r = Agent.unquote(readJsFrom(bw,
                        "(function(){try{return Tyxy.clearJunk()}catch(e){return 'err:'+e}})()", 6000));
                final String rr = r == null ? "读不到（脚本没挂上？先重挂脚本）" : r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        webAnsShow(rr);
                        appendLog("清页面残留：" + rr);
                    }
                });
            }
        });
    }

    String webLayerReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("窗口 ").append(tabCur + 1).append("/").append(tabViews.size())
                .append("：").append(shortUrl(webUrlNow)).append("\n");
        if (webLayer == null) {
            return sb.append("浏览页还没建起来").toString();
        }
        sb.append("图层（下→上）：");
        for (int i = 0; i < webLayer.getChildCount(); i++) {
            View v = webLayer.getChildAt(i);
            sb.append(v.getClass().getSimpleName());
            if (v == bw) {
                sb.append("*");
            }
            if (!v.isShown()) {
                sb.append("(隐)");
            }
            sb.append(" ");
        }
        sb.append("\n");
        if (webBar != null && bw != null) {
            int h = webBar.getHeight();
            int top = bw.getTop();
            sb.append("顶栏 ").append(h).append("px，页面起点 ").append(top).append("px");
            sb.append(h > top ? "（页面压住顶栏，地址栏会被吃掉）" : "（不重叠）").append("\n");
        }
        View f = getCurrentFocus();
        sb.append("焦点在：").append(f == null ? "无" : f.getClass().getSimpleName()).append("\n");
        sb.append("浏览层：").append(webOn ? "显示" : "收起").append("，真可见=").append(webLayer.isShown() ? "是" : "否").append("\n");
        sb.append("底部 AI 条：").append(webAiHide ? "已收起" : "展开").append("\n");
        return sb.toString();
    }

    void webTouchDlg() {
        final String head = webLayerReport();
        toastMsg("正在探这一页…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String probe = "";
                String scr = "";
                try {
                    String r1 = Agent.unquote(readJsFrom(bw, "(function(){try{return Tyxy.probe()}catch(e){return 'err:'+e}})()", 9000));
                    probe = r1 == null ? "无返回" : r1;
                    String r2 = Agent.unquote(readJsFrom(bw,
                            "(function(){try{return (window.__tyxyCore===1?'纯工具脚本已挂':'脚本没挂上')+' / Tyxy='+(typeof window.Tyxy)}catch(e){return 'err:'+e}})()", 4000));
                    scr = r2 == null ? "?" : r2;
                } catch (Throwable t) {
                    probe = "读不到：" + t;
                }
                final String full = head + "脚本：" + scr + "\n页面探针：" + probe;
                runOnUiThread(new Runnable() {
                    public void run() {
                        String[] items = new String[]{"复制这份报告", "清页面残留（浮层 / 锁滚动）", "重挂脚本", "重新加载这一页", "知道了"};
                        Sheet.list(MainActivity.this, "点不动？先看这里",
                                full.length() > 560 ? full.substring(0, 560) + "…" : full, items,
                                new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        d.dismiss();
                                        if (w == 0) {
                                            copy(full);
                                            toastMsg("已复制，可在关于页联系作者邮箱反馈");
                                        } else if (w == 1) {
                                            webJunk();
                                        } else if (w == 2) {
                                            injectWebJs(bw);
                                            toastMsg("脚本已重挂");
                                        } else if (w == 3) {
                                            try {
                                                bw.reload();
                                            } catch (Throwable t) {
                                            }
                                        }
                                    }
                                });
                    }
                });
            }
        });
    }

    String siteKeyOf(String u) {
        if (u == null || u.length() == 0) {
            return "";
        }
        String t = u.toLowerCase(Locale.ROOT);
        int p = t.indexOf("://");
        if (p > 0) {
            t = t.substring(p + 3);
        }
        int q = t.indexOf('/');
        if (q > 0) {
            t = t.substring(0, q);
        }
        int c = t.indexOf(':');
        if (c > 0) {
            t = t.substring(0, c);
        }
        String[] parts = t.split("\\.");
        if (parts.length <= 2) {
            return t;
        }
        return parts[parts.length - 2] + "." + parts[parts.length - 1];
    }

    File wfDir() {
        File d = new File(getFilesDir(), "wf");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    boolean wfOkName(String n) {
        if (n == null) {
            return false;
        }
        String t = n.trim();
        if (t.length() == 0 || t.length() > 24) {
            return false;
        }
        if (t.indexOf('/') >= 0 || t.indexOf('\\') >= 0 || t.startsWith(".")) {
            return false;
        }
        return true;
    }

    String wfList() {
        File[] fs = wfDir().listFiles();
        if (fs == null || fs.length == 0) {
            return "还没有工作流。存一个：<wf do=\"save\" name=\"巡检\">sh uptime\nsay 好了</wf>\n剧本语法：<run do=\"help\"/>";
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int i = 0; i < fs.length; i++) {
            if (!fs[i].isFile() || !fs[i].getName().endsWith(".txt")) {
                continue;
            }
            n++;
            String nm = fs[i].getName();
            nm = nm.substring(0, nm.length() - 4);
            sb.append(n).append(". ").append(nm).append("（").append(fs[i].length()).append(" 字节）\n");
        }
        if (n == 0) {
            return "还没有工作流。";
        }
        sb.append("跑：<wf do=\"run\" name=\"名字\"/>；定时：<wf do=\"cron\" name=\"名字\" every=\"30\"/>（30 分钟一次）");
        return sb.toString();
    }

    String wfSave(String name, String body) {
        if (!wfOkName(name)) {
            return "名字不行（1-24 字，不能带斜杠）。";
        }
        if (body == null || body.trim().length() == 0) {
            return "剧本是空的。把要跑的步骤写进标签正文，一行一条：<wf do=\"save\" name=\"巡检\">sh uptime\nsay 好了</wf>";
        }
        try {
            FileOutputStream fo = new FileOutputStream(new File(wfDir(), name.trim() + ".txt"));
            fo.write(body.getBytes("UTF-8"));
            fo.close();
            int lines = body.split("\n").length;
            return "工作流「" + name.trim() + "」已存，" + lines + " 行 " + body.length() + " 字。"
                    + "跑它：<wf do=\"run\" name=\"" + name.trim() + "\"/>";
        } catch (Throwable t) {
            return "存失败：" + t;
        }
    }

    String wfRead(String name) {
        if (!wfOkName(name)) {
            return null;
        }
        try {
            File f = new File(wfDir(), name.trim() + ".txt");
            if (!f.exists()) {
                return null;
            }
            InputStream in = new java.io.FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            in.close();
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        }
    }

    String wfRun(String name) {
        String b = wfRead(name);
        if (b == null) {
            return "没有这个工作流「" + name + "」。<wf do=\"list\"/> 看有哪些。";
        }
        appendLog("跑工作流：" + name);
        return "工作流「" + name.trim() + "」\n" + runScript(b);
    }

    String wfShow(String name) {
        String b = wfRead(name);
        if (b == null) {
            return "没有这个工作流「" + name + "」。";
        }
        return b;
    }

    String wfDel(String name) {
        if (!wfOkName(name)) {
            return "名字不行。";
        }
        try {
            File f = new File(wfDir(), name.trim() + ".txt");
            if (!f.exists()) {
                return "没有这个工作流「" + name + "」。";
            }
            f.delete();
            return "已删掉工作流「" + name.trim() + "」。";
        } catch (Throwable t) {
            return "删失败：" + t;
        }
    }

    String wfCron(String name, int every) {
        if (wfRead(name) == null) {
            return "没有这个工作流「" + name + "」，先存再定时。";
        }
        if (every < 1) {
            return "要写间隔分钟数，例如 every=\"30\" 表示每 30 分钟跑一次。";
        }
        if (every > 1440) {
            every = 1440;
        }
        String r = Cron.addEvery(this, every, "wf:" + name.trim(), false);
        return "工作流「" + name.trim() + "」已挂上定时：" + r
                + "\n到点我会收到「跑工作流」的指令并执行；App 没在前台时只提醒。";
    }

    void wfDlg() {
        File[] fs = wfDir().listFiles();
        java.util.ArrayList<String> names = new java.util.ArrayList<String>();
        if (fs != null) {
            for (File f : fs) {
                if (f.isFile() && f.getName().endsWith(".txt")) {
                    names.add(f.getName().substring(0, f.getName().length() - 4));
                }
            }
        }
        if (names.size() == 0) {
            Sheet.list(this, "工作流", "还没存过工作流。跟 AI 说：‹wf do=\"save\" name=\"巡检\"›sh uptime\nsay 好了‹/wf›",
                    new String[]{"关闭"}, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                        }
                    });
            return;
        }
        final java.util.ArrayList<String> nm = names;
        final String[] items = nm.toArray(new String[0]);
        Sheet.list(this, "工作流 · " + nm.size(), "点一个：跑 / 看内容 / 挂定时 / 删除", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w >= 0 && w < nm.size()) {
                            wfItemDlg(nm.get(w));
                        }
                    }
                });
    }

    void wfItemDlg(final String name) {
        String[] items = {"跑这个工作流", "看内容", "挂定时（每隔一阵）", "删除"};
        Sheet.list(this, name, wfShow(name), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                        public void run() {
                            final String r = wfRun(name);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    toastMsg(r.length() > 120 ? r.substring(0, 120) + "…" : r);
                                }
                            });
                        }
                    }, "tyxy-wf");
                } else if (w == 1) {
                    Sheet.info(MainActivity.this, "工作流 · " + name, wfShow(name));
                } else if (w == 2) {
                    final EditText et = new EditText(MainActivity.this);
                    et.setHint("间隔分钟数，如 30");
                    et.setText("30");
                    et.setTextSize(13);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("每隔多久跑一次")
                            .setView(et)
                            .setPositiveButton("挂上", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d2, int w2) {
                                    int every = (int) Tools.num(et.getText().toString(), 30);
                                    toastMsg(wfCron(name, every));
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                } else if (w == 3) {
                    Sheet.confirm(MainActivity.this, "删除工作流", "删掉「" + name + "」，定时也一起失效。", "删除", new Sheet.Go() {
                        public void run() {
                            toastMsg(wfDel(name));
                            wfDlg();
                        }
                    });
                }
            }
        });
    }

    void flowGraphDlg() {
        final java.util.ArrayList<String> names = com.tyxy.agent.core.FlowGraph.list(this);
        if (names.isEmpty()) {
            final String def = "我的流程";
            com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, def);
            g.save(MainActivity.this);
            flowCanvasDlg(def);
            return;
        }
        final java.util.ArrayList<String> items = new java.util.ArrayList<String>();
        for (int i = 0; i < names.size(); i++) {
            items.add(names.get(i));
        }
        items.add("＋ 新建流程图");
        Sheet.list(this, "节点图 · " + names.size(),
                "每张图是一套流程：节点记一步（记笔记 / 跑命令 / 开链接 / 开应用 / 开路径 / 改设置），连线定先后，单向或双向、可带注释。进画布后点空白处或顶栏「＋节点」加节点。",
                items.toArray(new String[0]), -1, new Sheet.Cb() {
                    public void on(int i) {
                        if (i < 0) {
                            return;
                        }
                        if (i == names.size()) {
                            final EditText ed = new EditText(MainActivity.this);
                            ed.setHint("流程图名，如 巡检流程");
                            ed.setTextSize(13);
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("新建流程图")
                                    .setMessage("先建一张空白图；进去后点空白处或顶栏「＋节点」逐步加节点。")
                                    .setView(ed)
                                    .setPositiveButton("建", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface d, int w) {
                                            String n = ed.getText().toString().trim();
                                            if (n.length() == 0) {
                                                toastMsg("要给个图名");
                                                return;
                                            }
                                            com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, n);
                                            g.save(MainActivity.this);
                                            flowGraphItemDlg(n);
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                        } else {
                            flowGraphItemDlg(names.get(i));
                        }
                    }
                });
    }

    void flowGraphItemDlg(final String name) {
        final com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(this, name);
        String[] items = g.nodes.isEmpty()
                ? new String[]{"打开画布（点空白加节点）", "加节点", "加连线", "跑这张图", "删除图"}
                : new String[]{"打开画布", "加节点", "加连线", "跑这张图", "删除图"};
        Sheet.list(this, name, g.describe(), items, -1, new Sheet.Cb() {
            public void on(int i) {
                if (i == 0) {
                    flowCanvasDlg(name);
                } else if (i == 1) {
                    flowNodeDlg(name);
                } else if (i == 2) {
                    flowEdgeDlg(name);
                } else if (i == 3) {
                    final String gn = name;
                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                        public void run() {
                            final com.tyxy.agent.core.FlowGraph gg = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, gn);
                            Tools.Call cc = new Tools.Call();
                            cc.name = "flow";
                            cc.attrs = "";
                            cc.body = gg.toText();
                            final String r = Flow.run(MainActivity.this, cc);
                            runOnUiThread(new Runnable() {
                                public void run() {
                                    Sheet.info(MainActivity.this, "跑图 · " + gn, r);
                                }
                            });
                        }
                    }, "tyxy-flowgraph");
                } else if (i == 4) {
                    Sheet.confirm(MainActivity.this, "删除图", "删掉「" + name + "」，节点和连线一起清掉，不能恢复。", "删", new Sheet.Go() {
                        public void run() {
                            toastMsg(com.tyxy.agent.core.FlowGraph.del(MainActivity.this, name));
                            flowGraphDlg();
                        }
                    });
                }
            }
        });
    }

    void flowNodeDlg(final String name) {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText eid = new EditText(this);
        eid.setHint("节点编号（留空自动）");
        final EditText et = new EditText(this);
        et.setHint("标题");
        final EditText ek = new EditText(this);
        ek.setHint("类型：note / exec / link / app / path / settings");
        final EditText ea = new EditText(this);
        ea.setHint("参数：命令 / 链接 / 包名 / 路径");
        final EditText es = new EditText(this);
        es.setHint("状态：idle / working / done / paused / fail（可自定义）");
        final EditText eb = new EditText(this);
        eb.setHint("内容（这一步要做什么）");
        eb.setMinLines(2);
        v.addView(eid);
        v.addView(et);
        v.addView(ek);
        v.addView(ea);
        v.addView(es);
        v.addView(eb);
        new AlertDialog.Builder(this)
                .setTitle("加节点")
                .setView(v)
                .setPositiveButton("加", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                        String r = g.addNode(eid.getText().toString(), et.getText().toString(),
                                eb.getText().toString(), ek.getText().toString(),
                                ea.getText().toString(), es.getText().toString());
                        g.save(MainActivity.this);
                        toastMsg(r);
                        flowGraphItemDlg(name);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void flowEdgeDlg(final String name) {
        flowEdgeForm(name);
    }

    void flowCanvasDlg(final String name) {
        try {
            if (canvasDlg != null) {
                try { canvasDlg.dismiss(); } catch (Throwable t) { }
            }
            final com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(this, name);
            if (g.nodes.isEmpty() && g.lastError.length() > 0) {
                toastMsg("读取图「" + name + "」失败：" + g.lastError);
            }
            final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar);
            LinearLayout root = Style.page(this);
            root.addView(Style.topBar(this, name, new Runnable() {
                public void run() { d.dismiss(); }
            }), new LinearLayout.LayoutParams(-1, -2));
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setPadding(dp(10), dp(8), dp(10), dp(8));
            bar.addView(barBtn("＋节点", true, new Runnable() {
                public void run() { flowNodeForm(name, null, -1, -1); }
            }));
            bar.addView(barBtn("＋连线", false, new Runnable() {
                public void run() { flowEdgeForm(name); }
            }));
            bar.addView(barBtn("跑图", false, new Runnable() {
                public void run() { flowRunGraph(name); }
            }));
            bar.addView(barBtn("适配", false, new Runnable() {
                public void run() { if (canvasView != null) canvasView.refit(); }
            }));
            bar.addView(barBtn("重排", false, new Runnable() {
                public void run() { if (canvasView != null) canvasView.resetLayout(); }
            }));
            root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
            final com.tyxy.agent.core.FlowCanvasView cv = new com.tyxy.agent.core.FlowCanvasView(this, g, new com.tyxy.agent.core.FlowCanvasView.Listener() {
                public void onTap(com.tyxy.agent.core.FlowGraph.Node n) {
                    flowNodeActDlg(name, n);
                }
                public void onBlank(float lx, float ly) {
                    flowNodeForm(name, null, lx, ly);
                }
                public void onMoved() {
                    if (canvasView != null) {
                        com.tyxy.agent.core.FlowGraph gg = canvasView.graph();
                        if (gg != null) gg.save(MainActivity.this);
                    }
                }
                public void onEdgeTap(final com.tyxy.agent.core.FlowGraph.Edge e) {
                    if (e == null) return;
                    String arrow = "bi".equals(e.dir) ? " ⇄ " : " → ";
                    String desc = e.from + arrow + e.to + (e.label != null && e.label.length() > 0 ? "（" + e.label + "）" : "");
                    Sheet.confirm(MainActivity.this, "删除连线",
                            "删掉这条连线：" + desc + "，不能恢复。", "删",
                            new Sheet.Go() {
                                public void run() {
                                    com.tyxy.agent.core.FlowGraph gg = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                                    toastMsg(gg.delEdge(e.from, e.to));
                                    gg.save(MainActivity.this);
                                    if (canvasDlg != null) {
                                        refreshCanvas(name);
                                    } else {
                                        flowGraphItemDlg(name);
                                    }
                                }
                            });
                }
            });
            canvasView = cv;
            root.addView(cv, new LinearLayout.LayoutParams(-1, 0, 1f));
            d.setOnDismissListener(new DialogInterface.OnDismissListener() {
                public void onDismiss(DialogInterface dd) {
                    canvasView = null;
                    canvasDlg = null;
                }
            });
            d.setContentView(root);
            canvasDlg = d;
            d.show();
            cv.post(new Runnable() {
                public void run() { cv.refit(); }
            });
        } catch (Throwable t) {
            toastMsg("画布打不开：" + t);
        }
    }

    void closeCanvas() {
        if (canvasDlg != null) {
            try { canvasDlg.dismiss(); } catch (Throwable t) { }
            canvasDlg = null;
        }
    }

    void refreshCanvas(String name) {
        if (canvasView == null) {
            return;
        }
        final com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(this, name);
        canvasView.reload(g);
    }

    TextView barBtn(String text, boolean primary, final Runnable r) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(primary ? BG : TXT);
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        t.setClickable(true);
        t.setBackgroundColor(primary ? ACC : CARD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(8);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { r.run(); }
        });
        return t;
    }

    void flowRunGraph(final String gn) {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final com.tyxy.agent.core.FlowGraph gg = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, gn);
                Tools.Call cc = new Tools.Call();
                cc.name = "flow";
                cc.attrs = "";
                cc.body = gg.toText();
                final String r = Flow.run(MainActivity.this, cc);
                runOnUiThread(new Runnable() {
                    public void run() { Sheet.info(MainActivity.this, "跑图 · " + gn, r); }
                });
            }
        }, "tyxy-flowgraph");
    }

    void flowNodeActDlg(final String name, final com.tyxy.agent.core.FlowGraph.Node n) {
        String[] items = {"查看内容", "编辑节点", "改状态", "删除节点"};
        Sheet.list(this, n.id + " · " + (n.title.length() > 0 ? n.title : n.kind),
                items, -1, new Sheet.Cb() {
                    public void on(int i) {
                        if (i == 0) {
                            Sheet.info(MainActivity.this, n.id,
                                    "类型：" + n.kind + "\n状态：" + n.stateText()
                                            + (n.arg.length() > 0 ? "\n参数：" + n.arg : "")
                                            + (n.body.length() > 0 ? "\n\n" + n.body : ""));
                        } else if (i == 1) {
                            flowNodeForm(name, n, -1, -1);
                        } else if (i == 2) {
                            flowStateDlg(name, n);
                        } else if (i == 3) {
                            Sheet.confirm(MainActivity.this, "删除节点",
                                    "删掉「" + n.id + "」，相关连线一并清掉，不能恢复。", "删",
                                    new Sheet.Go() {
                                        public void run() {
                                            com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                                            toastMsg(g.delNode(n.id));
                                            g.save(MainActivity.this);
                                            if (canvasDlg != null) {
                                                refreshCanvas(name);
                                            } else {
                                                flowGraphItemDlg(name);
                                            }
                                        }
                                    });
                        }
                    }
                });
    }

    void flowStateDlg(final String name, final com.tyxy.agent.core.FlowGraph.Node n) {
        String[] states = {"idle", "working", "done", "paused", "fail"};
        String[] labels = {"待命", "进行中", "已完成", "已暂停", "失败"};
        Sheet.list(this, "改状态 · " + n.id, labels, -1, new Sheet.Cb() {
            public void on(int i) {
                com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                com.tyxy.agent.core.FlowGraph.Node nn = g.node(n.id);
                if (nn != null) {
                    nn.state = states[i];
                    g.save(MainActivity.this);
                    if (canvasDlg != null) {
                        refreshCanvas(name);
                    } else {
                        flowGraphItemDlg(name);
                    }
                }
            }
        });
    }

    void flowNodeForm(final String name, final com.tyxy.agent.core.FlowGraph.Node preset, final double nx, final double ny) {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText eid = new EditText(this);
        eid.setHint("节点编号（留空自动）");
        final EditText et = new EditText(this);
        et.setHint("标题");
        final EditText ek = new EditText(this);
        ek.setHint("类型：note / exec / link / app / path / settings");
        final EditText ea = new EditText(this);
        ea.setHint("参数：命令 / 链接 / 包名 / 路径");
        final EditText es = new EditText(this);
        es.setHint("状态：idle / working / done / paused / fail");
        final EditText eb = new EditText(this);
        eb.setHint("内容（这一步要做什么）");
        eb.setMinLines(2);
        if (preset != null) {
            eid.setText(preset.id);
            eid.setEnabled(false);
            et.setText(preset.title);
            ek.setText(preset.kind);
            ea.setText(preset.arg);
            es.setText(preset.state);
            eb.setText(preset.body);
        }
        v.addView(eid);
        v.addView(et);
        v.addView(ek);
        v.addView(ea);
        v.addView(es);
        v.addView(eb);
        new AlertDialog.Builder(this)
                .setTitle(preset == null ? "新建节点" : "编辑节点 " + preset.id)
                .setView(v)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                        String r;
                        if (preset == null) {
                            r = g.addNode(eid.getText().toString(), et.getText().toString(),
                                    eb.getText().toString(), ek.getText().toString(),
                                    ea.getText().toString(), es.getText().toString(), nx, ny);
                        } else {
                            g.updNode(preset.id, et.getText().toString(), eb.getText().toString(),
                                    ek.getText().toString(), ea.getText().toString(), es.getText().toString());
                            r = "已改节点 " + preset.id;
                        }
                        g.save(MainActivity.this);
                        toastMsg(r);
                        if (canvasDlg != null) {
                            refreshCanvas(name);
                        } else {
                            flowGraphItemDlg(name);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private ArrayAdapter<String> spinnerAdapter(String[] items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int pos, View cv, android.view.ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, cv, parent);
                t.setTextColor(0xFFE6F0F3);
                t.setPadding(dp(12), dp(10), dp(12), dp(10));
                return t;
            }

            @Override
            public View getDropDownView(int pos, View cv, android.view.ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(pos, cv, parent);
                t.setTextColor(0xFFE6F0F3);
                t.setBackgroundColor(0xFF14251F);
                t.setPadding(dp(12), dp(12), dp(12), dp(12));
                return t;
            }
        };
    }

    void flowEdgeForm(final String name) {
        final com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(this, name);
        if (g.nodes.size() < 2) {
            toastMsg("先在图里加至少两个节点，再连线");
            return;
        }
        final String[] labels = new String[g.nodes.size()];
        for (int i = 0; i < g.nodes.size(); i++) {
            com.tyxy.agent.core.FlowGraph.Node n = g.nodes.get(i);
            String t = n.title != null && n.title.trim().length() > 0 ? n.title.trim() : n.id;
            labels[i] = t + "（" + n.id + "）";
        }
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final Spinner from = new Spinner(this);
        final Spinner to = new Spinner(this);
        ArrayAdapter<String> fa = spinnerAdapter(labels);
        fa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        from.setAdapter(fa);
        to.setAdapter(fa);
        final Spinner dir = new Spinner(this);
        String[] dirs = {"单向", "双向"};
        ArrayAdapter<String> da = spinnerAdapter(dirs);
        da.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        dir.setAdapter(da);
        final EditText el = new EditText(this);
        el.setHint("连线注释（可空）");
        v.addView(from);
        v.addView(to);
        v.addView(dir);
        v.addView(el);
        new AlertDialog.Builder(this)
                .setTitle("加连线")
                .setView(v)
                .setPositiveButton("连", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        com.tyxy.agent.core.FlowGraph gg = com.tyxy.agent.core.FlowGraph.load(MainActivity.this, name);
                        String f = gg.nodes.get(from.getSelectedItemPosition()).id;
                        String t = gg.nodes.get(to.getSelectedItemPosition()).id;
                        String dr = dir.getSelectedItemPosition() == 1 ? "bi" : "one";
                        String r = gg.addEdge(f, t, dr, el.getText().toString());
                        gg.save(MainActivity.this);
                        toastMsg(r);
                        if (canvasDlg != null) {
                            refreshCanvas(name);
                        } else {
                            flowGraphItemDlg(name);
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghDlg() {        final String st = com.tyxy.agent.core.Git.status(this);
        java.util.List<Sheet.Card> cs = new java.util.ArrayList<Sheet.Card>();
        cs.add(new Sheet.Card("账号状态", st));
        cs.add(new Sheet.Card("凭证", ""));
        cs.add(new Sheet.Card("填写 / 更换令牌", "粘贴个人访问令牌（PAT，需 repo 权限）并校验",
                new String[]{"保存并校验"}, new Runnable[]{new Runnable() {
            public void run() { ghTokenDlg(); }
        }}, new boolean[]{true}));
        cs.add(new Sheet.Card("导入凭证包", "选择本机 zip / yml / txt 凭证包，自动提取令牌并校验",
                new String[]{"浏览导入"}, new Runnable[]{new Runnable() {
            public void run() { ghImportDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("仓库与备份", ""));
        cs.add(new Sheet.Card("仓库列表", "列出当前账号下的公开 / 私有仓库",
                new String[]{"查看"}, new Runnable[]{new Runnable() {
            public void run() { ghRun(new GhTask() { String run() { return com.tyxy.agent.core.Git.repos(MainActivity.this); } }); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("新建私有仓", "为备份新建一个私有仓库",
                new String[]{"新建"}, new Runnable[]{new Runnable() {
            public void run() { ghNewRepoDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("上传文件到仓库", "从本机选择文件上传到指定仓内路径",
                new String[]{"选择上传"}, new Runnable[]{new Runnable() {
            public void run() { ghUploadDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("发布与云端", ""));
        cs.add(new Sheet.Card("上传 Release 资产", "上传 apk / zip 等作为 Release 附件",
                new String[]{"上传资产"}, new Runnable[]{new Runnable() {
            public void run() { ghAssetDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("查看 Release", "看仓库已发布的版本与附件",
                new String[]{"查看"}, new Runnable[]{new Runnable() {
            public void run() { ghReleaseDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("删除仓库文件", "按仓内路径删除仓库里的文件",
                new String[]{"删文件"}, new Runnable[]{new Runnable() {
            public void run() { ghDelFileDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("删除 Release 资产", "删除某个 Release 下的指定附件",
                new String[]{"删资产"}, new Runnable[]{new Runnable() {
            public void run() { ghDelAssetDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("删除整个 Release", "按标签删除整个 Release 及其附件",
                new String[]{"删 Release"}, new Runnable[]{new Runnable() {
            public void run() { ghDelReleaseDlg(); }
        }}, new boolean[]{false}));
        cs.add(new Sheet.Card("云端工作流", "查看仓库 Actions 工作流与运行记录",
                new String[]{"工作流", "运行记录"}, new Runnable[]{new Runnable() {
            public void run() { ghWorkflowsDlg(); }
        }, new Runnable() {
            public void run() { ghRunsDlg(); }
        }}, new boolean[]{false, false}));
        cs.add(new Sheet.Card("触发云端编译", "指定工作流与分支，手动触发一次云端 Actions",
                new String[]{"触发"}, new Runnable[]{new Runnable() {
            public void run() { ghDispatchDlg(); }
        }}, new boolean[]{false}));
        Sheet.cards(this, "GitHub 云端备份（可选）", "不登录不影响使用；登录后 AI 与你都可调用仓库、备份与发布。", cs);
    }

    abstract static class GhTask {
        abstract String run();
    }

    void ghRun(final GhTask t) {
        toastMsg("GitHub 请求中…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String r;
                try {
                    r = t.run();
                } catch (Throwable e) {
                    r = "出错：" + e;
                }
                final String rr = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        Sheet.info(MainActivity.this, "GitHub", rr);
                    }
                });
            }
        }, "tyxy-gh");
    }

    void ghTokenDlg() {
        final EditText et = new EditText(this);
        et.setHint("粘贴 GitHub 个人访问令牌（PAT，需含 repo 权限）");
        et.setText(com.tyxy.agent.core.Git.token(this));
        et.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("GitHub 令牌")
                .setView(et)
                .setPositiveButton("保存并校验", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        com.tyxy.agent.core.Git.setToken(MainActivity.this, et.getText().toString());
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.status(MainActivity.this);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghNewRepoDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText et = new EditText(this);
        et.setHint("仓库名，如 my-backup");
        et.setText("my-backup");
        et.setTextSize(13);
        final android.widget.CheckBox priv = new android.widget.CheckBox(this);
        priv.setText("私有仓库（仅自己可见，建议勾上）");
        priv.setChecked(true);
        v.addView(et);
        v.addView(priv);
        new AlertDialog.Builder(this)
                .setTitle("新建仓库")
                .setView(v)
                .setPositiveButton("创建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String name = et.getText().toString();
                        final boolean p = priv.isChecked();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.newRepo(MainActivity.this, name, p);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghUploadDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名，用当前登录账号）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etLocal = new EditText(this);
        etLocal.setHint("本地文件路径，或点浏览选择");
        etLocal.setText("");
        etLocal.setTextSize(13);
        final EditText etRemote = new EditText(this);
        etRemote.setHint("仓内路径（可空，用文件名）");
        etRemote.setText("");
        etRemote.setTextSize(13);
        v.addView(etRepo, Style.lp(-1, -2, 0, 0, 0, 0));
        android.widget.LinearLayout localBar = new android.widget.LinearLayout(this);
        localBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        localBar.addView(etLocal, Style.lpw(-1, -2, 0, 0, Style.dp(this, 8), 0, 1f));
        TextView br = Style.button(this, "浏览", false);
        br.setTextSize(12f);
        Style.press(br);
        br.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickLocalFile(REQ_GH_UP, "", etLocal); }
        });
        localBar.addView(br, Style.lp(-2, -2, 0, 0, 0, 0));
        v.addView(localBar, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        v.addView(etRemote, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("上传文件到仓")
                .setView(v)
                .setPositiveButton("上传", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String local = etLocal.getText().toString();
                        final String remote = etRemote.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.uploadLocalFile(MainActivity.this, repo, local, remote, "蜥蜴 AI 备份");
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghAssetDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etLocal = new EditText(this);
        etLocal.setHint("本地文件路径（apk/zip 等），或点浏览选择");
        etLocal.setText("");
        etLocal.setTextSize(13);
        final EditText etTag = new EditText(this);
        etTag.setHint("Release tag（可空，自动按时间建）");
        etTag.setText("");
        etTag.setTextSize(13);
        final EditText etName = new EditText(this);
        etName.setHint("资产文件名（可空，用本地文件名）");
        etName.setText("");
        etName.setTextSize(13);
        v.addView(etRepo, Style.lp(-1, -2, 0, 0, 0, 0));
        android.widget.LinearLayout localBar = new android.widget.LinearLayout(this);
        localBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        localBar.addView(etLocal, Style.lpw(-1, -2, 0, 0, Style.dp(this, 8), 0, 1f));
        TextView br = Style.button(this, "浏览", false);
        br.setTextSize(12f);
        Style.press(br);
        br.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickLocalFile(REQ_GH_ASSET, "", etLocal); }
        });
        localBar.addView(br, Style.lp(-2, -2, 0, 0, 0, 0));
        v.addView(localBar, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        v.addView(etTag, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        v.addView(etName, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("上传 Release 资产")
                .setView(v)
                .setPositiveButton("上传", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String local = etLocal.getText().toString();
                        final String tag = etTag.getText().toString();
                        final String name = etName.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.uploadAsset(MainActivity.this, repo, local, tag, name, "蜥蜴 AI 发布");
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghReleaseDlg() {
        final EditText et = new EditText(this);
        et.setHint("仓库 owner/仓名（可只填仓名）");
        et.setText("");
        et.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("看 Release")
                .setView(et)
                .setPositiveButton("查看", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = et.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.releases(MainActivity.this, repo);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghDelFileDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etPath = new EditText(this);
        etPath.setHint("仓内文件路径，如 源码/README.md");
        etPath.setText("");
        etPath.setTextSize(13);
        v.addView(etRepo, Style.lp(-1, -2, 0, 0, 0, 0));
        v.addView(etPath, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("删除仓库文件")
                .setView(v)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String path = etPath.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.deleteFile(MainActivity.this, repo, path, "蜥蜴 AI 删除");
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghDelAssetDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etTag = new EditText(this);
        etTag.setHint("Release 标签，如 v1.123");
        etTag.setText("");
        etTag.setTextSize(13);
        final EditText etAsset = new EditText(this);
        etAsset.setHint("资产文件名，如 TyxyAI-v1.123.apk");
        etAsset.setText("");
        etAsset.setTextSize(13);
        v.addView(etRepo, Style.lp(-1, -2, 0, 0, 0, 0));
        v.addView(etTag, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        v.addView(etAsset, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("删除 Release 资产")
                .setView(v)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String tag = etTag.getText().toString();
                        final String asset = etAsset.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.deleteAsset(MainActivity.this, repo, tag, asset);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghDelReleaseDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etTag = new EditText(this);
        etTag.setHint("Release 标签，如 v1.123");
        etTag.setText("");
        etTag.setTextSize(13);
        v.addView(etRepo, Style.lp(-1, -2, 0, 0, 0, 0));
        v.addView(etTag, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("删除整个 Release")
                .setView(v)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String tag = etTag.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.deleteRelease(MainActivity.this, repo, tag);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void pickLocalFile(int req, String filter, EditText field) {
        ghPathField = field;
        Intent i = new Intent(this, FileManActivity.class);
        i.putExtra("pick", "file");
        if (filter != null && filter.length() > 0) i.putExtra("filter", filter);
        startActivityForResult(i, req);
    }

    View pathRow(final EditText et, final int req, final String filter, String btnText) {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        v.addView(et, Style.lp(-1, -2, 0, 0, 0, 0));
        android.widget.LinearLayout bar = new android.widget.LinearLayout(this);
        bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        TextView br = Style.button(this, btnText, false);
        br.setTextSize(12f);
        Style.press(br);
        br.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { pickLocalFile(req, filter, et); }
        });
        bar.addView(br, Style.lp(-2, -2, 0, Style.dp(this, 10), 0, 0));
        v.addView(bar, Style.lp(-1, -2, 0, 0, 0, 0));
        return v;
    }

    void ghImportDlg() {
        final EditText et = new EditText(this);
        et.setHint("凭证包 zip 的本地路径，或点浏览选择");
        et.setText("");
        et.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("导入 GitHub 凭证包")
                .setView(pathRow(et, REQ_GH_ZIP, "zip,yml,yaml,yml,txt", "浏览选择凭证包"))
                .setPositiveButton("导入", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String path = et.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.importZip(MainActivity.this, path);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghWorkflowsDlg() {
        final EditText et = new EditText(this);
        et.setHint("仓库 owner/仓名（可只填仓名）");
        et.setText("");
        et.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("看云端工作流")
                .setView(et)
                .setPositiveButton("查看", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = et.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.workflows(MainActivity.this, repo);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghDispatchDlg() {
        android.widget.LinearLayout v = new android.widget.LinearLayout(this);
        v.setOrientation(android.widget.LinearLayout.VERTICAL);
        v.setPadding(40, 20, 40, 20);
        final EditText etRepo = new EditText(this);
        etRepo.setHint("仓库 owner/仓名（可只填仓名）");
        etRepo.setText("");
        etRepo.setTextSize(13);
        final EditText etWf = new EditText(this);
        etWf.setHint("工作流文件名或 id（如 build.yml）");
        etWf.setText("");
        etWf.setTextSize(13);
        final EditText etRef = new EditText(this);
        etRef.setHint("分支（可空，默认 main）");
        etRef.setText("main");
        etRef.setTextSize(13);
        v.addView(etRepo);
        v.addView(etWf);
        v.addView(etRef);
        new AlertDialog.Builder(this)
                .setTitle("触发云端工作流")
                .setView(v)
                .setPositiveButton("触发", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = etRepo.getText().toString();
                        final String wf = etWf.getText().toString();
                        final String ref = etRef.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.actionsDispatch(MainActivity.this, repo, wf, ref);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void ghRunsDlg() {
        final EditText et = new EditText(this);
        et.setHint("仓库 owner/仓名（可只填仓名）");
        et.setText("");
        et.setTextSize(13);
        new AlertDialog.Builder(this)
                .setTitle("看云端运行记录")
                .setView(et)
                .setPositiveButton("查看", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d2, int w2) {
                        final String repo = et.getText().toString();
                        ghRun(new GhTask() {
                            String run() {
                                return com.tyxy.agent.core.Git.runs(MainActivity.this, repo);
                            }
                        });
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void termDlg() {
        if (termCur.length() == 0) {
            com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(null);
            termCur = t.id;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setBackgroundColor(CARD);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final TextView sessBtn = new TextView(this);
        sessBtn.setTextColor(ACC);
        sessBtn.setTextSize(13);
        sessBtn.setPadding(dp(4), dp(6), dp(16), dp(6));
        TextView newBtn = topBtn("新会话");
        TextView envBtn = topBtn("环境检测");
        TextView chainBtn = topBtn("编译链");
        TextView instBtn = topBtn("安装环境");
        TextView clearBtn = topBtn("清屏");
        top.addView(sessBtn);
        top.addView(newBtn);
        top.addView(envBtn);
        top.addView(chainBtn);
        top.addView(instBtn);
        top.addView(clearBtn);

        ScrollView sv = new ScrollView(this);
        termView = new TextView(this);
        termView.setTextColor(TXT);
        termView.setTextSize(12);
        termView.setPadding(dp(4), dp(8), dp(4), dp(8));
        sv.addView(termView);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(android.view.Gravity.CENTER_VERTICAL);
        termInput = new EditText(this);
        termInput.setHint("输入命令，回车或点发送");
        termInput.setTextColor(TXT);
        termInput.setHintTextColor(SUB);
        termInput.setTextSize(13);
        android.widget.Button send = new android.widget.Button(this);
        send.setText("发送");
        send.setTextColor(0xFF06231B);
        send.setBackgroundColor(ACC);
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        termInput.setLayoutParams(inLp);
        bottom.addView(termInput);
        bottom.addView(send);

        root.addView(top);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        sv.setLayoutParams(svLp);
        root.addView(sv);
        root.addView(bottom);

        sessBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                termSessMenu(sessBtn);
            }
        });
        newBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(null);
                termCur = t.id;
                refreshTerm();
            }
        });
        envBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ghRun(new GhTask() {
                    String run() {
                        return com.tyxy.agent.core.EnvKit.probe();
                    }
                });
            }
        });
        chainBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ghRun(new GhTask() {
                    String run() {
                        return com.tyxy.agent.core.EnvKit.chain();
                    }
                });
            }
        });
        instBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                toastMsg("环境安装中…");
                ghRun(new GhTask() {
                    String run() {
                        return com.tyxy.agent.core.EnvKit.install();
                    }
                });
            }
        });
        clearBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                com.tyxy.agent.core.Term.clear(termCur);
                refreshTerm();
            }
        });
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                termSend();
            }
        });
        termInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                termSend();
                return true;
            }
        });
        termInput.setOnKeyListener(new View.OnKeyListener() {
            public boolean onKey(View v, int keyCode, android.view.KeyEvent e) {
                if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) {
                    return false;
                }
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) {
                    termHistMove(-1);
                    return true;
                }
                if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
                    termHistMove(1);
                    return true;
                }
                return false;
            }
        });

        termDlgRef = new AlertDialog.Builder(this)
                .setTitle("终端（多开会话，AI 与你共用）")
                .setView(root)
                .setNegativeButton("关闭", null)
                .create();
        refreshTerm();
        termDlgRef.show();
    }

    TextView topBtn(String s) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setTextColor(SUB);
        b.setTextSize(12);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
    }

    void termSessMenu(final TextView sessBtn) {
        java.util.List<com.tyxy.agent.core.Term.T> list = com.tyxy.agent.core.Term.list();
        String[] items = new String[list.size() + 2];
        for (int i = 0; i < list.size(); i++) {
            items[i] = list.get(i).name + "（" + list.get(i).id + "）";
        }
        items[list.size()] = "新建会话";
        items[list.size() + 1] = "关闭当前会话";
        Sheet.list(this, "切换终端", currentTermName(), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                java.util.List<com.tyxy.agent.core.Term.T> l = com.tyxy.agent.core.Term.list();
                if (w < l.size()) {
                    termCur = l.get(w).id;
                    refreshTerm();
                } else if (w == l.size()) {
                    com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(null);
                    termCur = t.id;
                    refreshTerm();
                } else {
                    com.tyxy.agent.core.Term.del(termCur);
                    java.util.List<com.tyxy.agent.core.Term.T> l2 = com.tyxy.agent.core.Term.list();
                    termCur = l2.isEmpty() ? "" : l2.get(0).id;
                    if (termCur.length() == 0) {
                        com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(null);
                        termCur = t.id;
                    }
                    refreshTerm();
                }
                termHistIdx = -1;
            }
        });
    }

    String currentTermName() {
        com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.get(termCur);
        return t == null ? "" : t.name;
    }

    void refreshTerm() {
        com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.get(termCur);
        if (t == null || termView == null) {
            return;
        }
        termView.setText(t.buf.toString());
        termView.post(new Runnable() {
            public void run() {
                termView.scrollTo(0, termView.getHeight());
            }
        });
    }

    void termSend() {
        if (termInput == null) {
            return;
        }
        final String cmd = termInput.getText().toString();
        if (cmd.trim().length() == 0) {
            return;
        }
        termHistIdx = -1;
        termInput.setText("");
        final String id = termCur;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = com.tyxy.agent.core.Term.run(id, cmd);
                runOnUiThread(new Runnable() {
                    public void run() {
                        refreshTerm();
                    }
                });
            }
        }, "tyxy-term");
    }

    void termHistMove(int dir) {
        com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.get(termCur);
        if (t == null || t.history.isEmpty()) {
            return;
        }
        int n = t.history.size();
        if (dir < 0) {
            termHistIdx = termHistIdx < 0 ? n - 1 : Math.max(0, termHistIdx - 1);
        } else {
            termHistIdx = termHistIdx >= n - 1 ? -1 : termHistIdx + 1;
        }
        if (termHistIdx < 0) {
            termInput.setText("");
            return;
        }
        termInput.setText(t.history.get(termHistIdx));
        termInput.setSelection(termInput.getText().length());
    }

    String runHelp() {
        return "剧本写法（一行一条，写进 <run>…</run> 或存成工作流；# 开头是注释）：\n"
                + "page 动作;;参数1;;参数2;;参数3   调网页工具（分号两个隔开，参数里可以带空格）\n"
                + "  例：page open;;https://a.com    page read;;1200    page js;;return document.title;\n"
                + "      page each;;.item;;20        page pick;;.price;;0;;text   page wait;;G.hp;;等于;;0;;12\n"
                + "      page lock;;G.hp             page chk    page click;;登录    page new;;https://a.com\n"
                + "web 动作 参数            操作对话站点那一页（web 状态 / web 重载 / web js;;表达式）\n"
                + "site 动作 参数           站点适配（site check / site list）\n"
                + "open 网址或站名         浏览页当前窗口打开\n"
                + "say 文字                 发一条消息给用户\n"
                + "log 文字                 只写日志\n"
                + "set $名 值               存变量（值里可引用 $out/$ok/$i 等已有变量）\n"
                + "wait 秒                  等待，最多 10 秒\n"
                + "if 条件 / elif 条件 / else / end     条件：包含 不含 等于 不等 空 非空\n"
                + "repeat 次数 / end        循环，最多 20 次，当前第几圈在 $i\n"
                + "call 工作流名            直接跑另一个工作流（可复用）\n"
                + "stop                     立刻中止\n"
                + "变量：$out 上一条输出、$ok 上一条 true/false、$step 步号、$i 循环圈数、$自己set的\n"
                + "例子：\n"
                + "page wait;;Tyxy.pageTitle();;包含;;星海;;8\n"
                + "if $ok 等于 true\n"
                + "repeat 3\n"
                + "page js;;return document.title;\n"
                + "log 第 $i 圈：$out\n"
                + "wait 1\n"
                + "end\n"
                + "else\n"
                + "say 页面标题没等到，先看看地址\n"
                + "end";
    }

    String runHead(String l) {
        int i = l.indexOf(' ');
        String h = i < 0 ? l : l.substring(0, i);
        return h.trim().toLowerCase(Locale.ROOT);
    }

    String runRest(String l) {
        int i = l.indexOf(' ');
        return i < 0 ? "" : l.substring(i + 1).trim();
    }

    String snip(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\n", " ⏎ ").trim();
        return t.length() > n ? t.substring(0, n) + "…" : t;
    }

    String runVar(String src, java.util.HashMap<String, String> v) {
        if (src == null || src.indexOf('$') < 0) {
            return src == null ? "" : src;
        }
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < src.length()) {
            char c = src.charAt(i);
            if (c == '$') {
                int j = i + 1;
                StringBuilder nm = new StringBuilder();
                while (j < src.length()) {
                    char d = src.charAt(j);
                    if ((d >= 'a' && d <= 'z') || (d >= 'A' && d <= 'Z') || (d >= '0' && d <= '9') || d == '_') {
                        nm.append(d);
                        j++;
                    } else {
                        break;
                    }
                }
                String key = nm.toString();
                if (key.length() > 0) {
                    String val = v.get(key);
                    sb.append(val == null ? "" : val);
                    i = j;
                    continue;
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    boolean runCond(String c, java.util.HashMap<String, String> v) {
        String t = runVar(c, v).trim();
        if (t.length() == 0) {
            return false;
        }
        String op = "";
        String left = t;
        String right = "";
        String[] ops = new String[]{" 包含 ", " 不含 ", " 等于 ", " 不等 ", " 空", " 非空"};
        for (int i = 0; i < ops.length; i++) {
            int p = t.indexOf(ops[i]);
            if (p > 0) {
                op = ops[i].trim();
                left = t.substring(0, p).trim();
                right = ops[i].endsWith(" ") ? t.substring(p + ops[i].length()).trim() : "";
                break;
            }
        }
        if (op.length() == 0) {
            return t.length() > 0 && !t.equals("false") && !t.equals("0");
        }
        if (op.equals("包含")) {
            return left.indexOf(right) >= 0;
        }
        if (op.equals("不含")) {
            return left.indexOf(right) < 0;
        }
        if (op.equals("等于")) {
            return left.equals(right);
        }
        if (op.equals("不等")) {
            return !left.equals(right);
        }
        if (op.equals("空")) {
            return left.length() == 0;
        }
        return left.length() > 0;
    }

    int runFindEnd(ArrayList<String> ls, int st) {
        int d = 0;
        for (int i = st; i < ls.size(); i++) {
            String h = runHead(ls.get(i));
            if (h.equals("if") || h.equals("repeat")) {
                d++;
            } else if (h.equals("end")) {
                d--;
                if (d == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    int runFindElse(ArrayList<String> ls, int st, int end) {
        int d = 0;
        for (int i = st; i < end; i++) {
            String h = runHead(ls.get(i));
            if (h.equals("if")) {
                d++;
            } else if (h.equals("end")) {
                d--;
            } else if (d == 1 && h.equals("else")) {
                return i;
            }
        }
        return -1;
    }

    String[] runSplit3(String rest) {
        String t = rest == null ? "" : rest.trim();
        String[] out = new String[]{"", "", "", ""};
        if (t.indexOf(";;") >= 0) {
            String[] p = t.split(";;", -1);
            for (int i = 0; i < p.length && i < 4; i++) {
                out[i] = p[i].trim();
            }
            return out;
        }
        int i0 = t.indexOf(' ');
        if (i0 < 0) {
            out[0] = t;
            return out;
        }
        out[0] = t.substring(0, i0).trim();
        String rest2 = t.substring(i0 + 1).trim();
        int i1 = rest2.indexOf(' ');
        if (i1 < 0) {
            out[1] = rest2;
            return out;
        }
        out[1] = rest2.substring(0, i1).trim();
        out[2] = rest2.substring(i1 + 1).trim();
        return out;
    }

    String[] runSplit2(String rest) {
        String t = rest == null ? "" : rest.trim();
        int i = t.indexOf(' ');
        if (i < 0) {
            return new String[]{t, ""};
        }
        return new String[]{t.substring(0, i), t.substring(i + 1).trim()};
    }

    String runScript(String body) {
        if (body == null || body.trim().length() == 0) {
            return runHelp();
        }
        String t0s = body.replace("\r", "");
        if (t0s.length() > 9000) {
            return "剧本太长（" + t0s.length() + " 字，最多 9000），拆成两段跑。";
        }
        String[] arr = t0s.split("\n");
        ArrayList<String> ls = new ArrayList<String>();
        for (int i = 0; i < arr.length; i++) {
            String l = arr[i].trim();
            if (l.length() == 0 || l.startsWith("#")) {
                continue;
            }
            ls.add(l);
        }
        if (ls.size() == 0) {
            return runHelp();
        }
        if (ls.size() > 80) {
            return "行数太多（" + ls.size() + " 行，最多 80），拆开跑。";
        }
        java.util.HashMap<String, String> v = new java.util.HashMap<String, String>();
        v.put("out", "");
        v.put("ok", "true");
        StringBuilder rep = new StringBuilder();
        int[] cnt = new int[]{0, 0};
        long t0 = System.currentTimeMillis();
        int end = runBlock(ls, 0, ls.size(), v, rep, cnt);
        long ms = System.currentTimeMillis() - t0;
        StringBuilder sb = new StringBuilder();
        sb.append("剧本跑完：").append(cnt[0]).append(" 步执行，失败 ").append(cnt[1]).append("，用时 ").append(ms).append("ms");
        sb.append("\n最后输出：").append(snip(v.get("out"), 300));
        if (end == -2) {
            sb.append("\n（遇到 stop，后面的没跑）");
        }
        appendLog("剧本 " + cnt[0] + " 步 / 失败 " + cnt[1] + " / " + ms + "ms");
        return sb.append("\n").append(rep).toString();
    }

    int runBlock(ArrayList<String> ls, int i, int stop, java.util.HashMap<String, String> v,
                 StringBuilder rep, int[] cnt) {
        while (i < stop) {
            String line = ls.get(i);
            String h = runHead(line);
            String rest = runRest(line);
            if (h.equals("if")) {
                int e = runFindEnd(ls, i);
                if (e < 0 || e > stop) {
                    cnt[1]++;
                    rep.append("× 第 ").append(i + 1).append(" 行 if 少了 end\n");
                    return -1;
                }
                ArrayList<Integer> bs = new ArrayList<Integer>();
                int els = -1;
                int dp = 0;
                for (int q = i + 1; q < e; q++) {
                    String hq = runHead(ls.get(q));
                    if (hq.equals("if") || hq.equals("repeat")) {
                        dp++;
                    } else if (hq.equals("end")) {
                        dp--;
                    } else if (dp == 0) {
                        if (hq.equals("elif")) {
                            bs.add(Integer.valueOf(q));
                        } else if (hq.equals("else")) {
                            if (els < 0) {
                                els = q;
                            }
                        }
                    }
                }
                int rf = -1;
                int rt = -1;
                if (runCond(rest, v)) {
                    rf = i + 1;
                    rt = bs.size() > 0 ? bs.get(0).intValue() : (els > 0 ? els : e);
                } else {
                    for (int bi = 0; bi < bs.size() && rf < 0; bi++) {
                        int q = bs.get(bi).intValue();
                        if (runCond(runRest(ls.get(q)), v)) {
                            rf = q + 1;
                            rt = (bi + 1 < bs.size()) ? bs.get(bi + 1).intValue() : (els > 0 ? els : e);
                        }
                    }
                    if (rf < 0 && els > 0) {
                        rf = els + 1;
                        rt = e;
                    }
                }
                if (rf > 0 && rt > rf) {
                    int r = runBlock(ls, rf, rt, v, rep, cnt);
                    if (r == -2) {
                        return -2;
                    }
                }
                i = e + 1;
                continue;
            }
            if (h.equals("repeat")) {
                int e = runFindEnd(ls, i);
                if (e < 0 || e > stop) {
                    cnt[1]++;
                    rep.append("× 第 ").append(i + 1).append(" 行 repeat 少了 end\n");
                    return -1;
                }
                int times = toInt(runVar(rest, v), 1);
                if (times < 0) {
                    times = 0;
                }
                if (times > 20) {
                    times = 20;
                }
                boolean brk = false;
                for (int k = 0; k < times && !brk; k++) {
                    v.put("i", String.valueOf(k + 1));
                    int r = runBlock(ls, i + 1, e, v, rep, cnt);
                    if (r == -2) {
                        brk = true;
                    }
                }
                if (brk) {
                    return -2;
                }
                i = e + 1;
                continue;
            }
            if (h.equals("elif") || h.equals("else") || h.equals("end") || h.equals("endrepeat")) {
                return -1;
            }
            if (h.equals("stop")) {
                rep.append("■ stop\n");
                return -2;
            }
            if (h.equals("set")) {
                String r2 = runVar(rest, v);
                int sp = r2.indexOf(' ');
                if (sp > 0) {
                    String nm = r2.substring(0, sp).replace("$", "").trim();
                    v.put(nm, r2.substring(sp + 1).trim());
                }
                continue;
            }
            cnt[0]++;
            int no = cnt[0];
            String out = "";
            boolean ok = true;
            try {
                if (h.equals("say") || h.equals("log")) {
                    out = runVar(rest, v);
                    appendLog("剧本：" + out);
                    if (h.equals("say")) {
                        final String s0 = out;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                chatAdd("剧本", s0);
                            }
                        });
                    }
                } else if (h.equals("sh") || h.equals("exec") || h.equals("cmd")) {
                    String cmd = runVar(rest, v);
                    if (cmd.length() == 0) {
                        out = "空命令，跳过";
                        ok = false;
                    } else {
                        Exec.R r = Exec.run(cmd, 30, "");
                        out = r.out == null ? "" : r.out.trim();
                        ok = r.code == 0;
                        if (!ok && out.length() == 0) {
                            out = "exit=" + r.code + " via=" + r.via;
                        }
                    }
                } else if (h.equals("page")) {
                    String[] sp = runSplit3(runVar(rest, v));
                    out = webTool(sp[0], sp[1], sp[2], sp[3]);
                    ok = out != null && !out.startsWith("err");
                } else if (h.equals("web")) {
                    String[] sp = runSplit2(runVar(rest, v));
                    out = webTool(sp[0], sp[1]);
                    ok = out != null && !out.startsWith("err");
                } else if (h.equals("site")) {
                    String[] sp = runSplit2(runVar(rest, v));
                    out = siteTool(sp[0], sp[1], "");
                    ok = out != null && !out.startsWith("err");
                } else if (h.equals("open")) {
                    final String u = resolveUrl(runVar(rest, v));
                    runOnUiThread(new Runnable() {
                        public void run() {
                            openBrowser(u, true);
                        }
                    });
                    out = "已打开 " + u;
                } else if (h.equals("wait") || h.equals("sleep")) {
                    int sec = toInt(runVar(rest, v), 1);
                    if (sec < 1) {
                        sec = 1;
                    }
                    if (sec > 10) {
                        sec = 10;
                    }
                    Thread.sleep(sec * 1000L);
                    out = "等了 " + sec + " 秒";
                } else if (h.equals("call")) {
                    String nm = runVar(rest, v).trim();
                    out = nm.length() == 0 ? "call 后面要写工作流名" : wfRun(nm);
                    ok = out != null && !out.startsWith("err");
                } else {
                    out = "不认识的指令「" + h + "」，跳过（可用：sh/page/web/site/open/say/log/set/wait/if/elif/else/end/repeat/call/stop）";
                    ok = false;
                }
            } catch (Throwable t) {
                out = "出错：" + t;
                ok = false;
            }
            v.put("out", out);
            v.put("ok", ok ? "true" : "false");
            v.put("step", String.valueOf(no));
            if (!ok) {
                cnt[1]++;
            }
            rep.append(no).append(ok ? " ok " : " FAIL ").append(line).append(" → ").append(snip(out, 140)).append("\n");
            appendLog("剧本步 " + no + (ok ? " ok " : " FAIL ") + snip(line, 40) + " → " + snip(out, 60));
            i++;
        }
        return -1;
    }

    String resolveUrl(String raw) {
        String target = raw == null ? "" : raw.trim();
        if (target.length() == 0) {
            return target;
        }
        if (target.startsWith("http://") || target.startsWith("https://")
                || target.startsWith("file:") || target.startsWith("about:")) {
            return target;
        }
        String low = target.toLowerCase(Locale.ROOT);
        Site[] ss0 = Site.all();
        Site hit = null;
        for (int i = 0; i < ss0.length && hit == null; i++) {
            if (ss0[i].name.toLowerCase(Locale.ROOT).equals(low) || ss0[i].code.equals(low)) {
                hit = ss0[i];
                continue;
            }
            for (int j = 0; j < ss0[i].alt.length; j++) {
                if (ss0[i].alt[j].toLowerCase(Locale.ROOT).equals(low)) {
                    hit = ss0[i];
                    break;
                }
            }
        }
        if (hit != null) {
            return hit.home;
        }
        if (low.indexOf('.') > 0 && low.indexOf(' ') < 0) {
            return "https://" + target;
        }
        return "https://www.bing.com/search?q=" + Uri.encode(target);
    }

    int toInt(String v, int def) {
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (Throwable t) {
            return def;
        }
    }

    String jsOut(String r) {
        if (r == null) {
            return "";
        }
        String v = r.trim();
        try {
            Object o = new org.json.JSONTokener(v).nextValue();
            if (o instanceof String) {
                v = (String) o;
            }
        } catch (Throwable t) {
        }
        return v;
    }

    String webTool(String d, String a0, String b0, String c0) {
        WebView bw = actWv != null ? actWv : this.bw;
        String k = d == null ? "" : d.trim().toLowerCase();
        String a = a0 == null ? "" : a0.trim();
        String b = b0 == null ? "" : b0;
        if (k.equals("feat") || k.equals("feats") || k.equals("funcs") || k.equals("功能")) {
            if (Agent.I == null) {
                return "代理还没起来";
            }
            String r = Agent.I.readJs("try{window.Tyxy&&window.Tyxy.featbar?window.Tyxy.featbar():'{}'}catch(e){'{}'}", 5000);
            String js = jsOut(r);
            org.json.JSONObject j;
            try {
                j = new org.json.JSONObject(js);
            } catch (Throwable t) {
                return "读不到功能清单（页面脚本可能没挂上）：" + js;
            }
            org.json.JSONArray ar = j.optJSONArray("list");
            StringBuilder sb = new StringBuilder();
            sb.append("这一站：").append(j.optString("site", "?")).append("（").append(j.optString("host", "?")).append("）\n");
            if (ar == null || ar.length() == 0) {
                sb.append("没识别到功能按钮。可能不是对话页、还没登录，或这一站功能入口藏得深。");
                return sb.toString();
            }
            for (int q = 0; q < ar.length(); q++) {
                org.json.JSONObject it = ar.optJSONObject(q);
                if (it == null) {
                    continue;
                }
                int on = it.optInt("on", -1);
                sb.append(q + 1).append(". ").append(it.optString("n", "?"))
                        .append(on == 1 ? " ● 开" : (on == 0 ? " ○ 关" : " （页面没找到，可能要先登录/展开）")).append("\n");
            }
            sb.append("点它：<page do=\"tap\" name=\"深度思考\"/>。界面上同一份清单在对话页底部那一行。");
            return sb.toString();
        }
        if (k.equals("tap") || k.equals("feattap") || k.equals("功能点击")) {
            if (Agent.I == null) {
                return "代理还没起来";
            }
            String nm = a.length() > 0 ? a : b;
            if (nm.length() == 0) {
                return "要说点哪个：<page do=\"tap\" name=\"深度思考\"/>";
            }
            String r = Agent.I.readJs("try{window.Tyxy&&window.Tyxy.tapFeat?window.Tyxy.tapFeat("
                    + Agent.jsStr(nm) + "):'no: 页面脚本没就绪'}catch(e){'no: '+e}", 6000);
            return jsOut(r);
        }
        if (k.equals("tabs") || k.equals("windows") || k.equals("wins")) {
            StringBuilder sb = new StringBuilder();
            sb.append("窗口 ").append(tabViews.size()).append(" 个，现在在第 ").append(tabCur + 1).append(" 个：\n");
            for (int i = 0; i < tabViews.size(); i++) {
                String t0 = tabMeta(i, true);
                String u0 = tabMeta(i, false);
                sb.append(i == tabCur ? "● " : "○ ").append(i + 1).append(" ")
                        .append(t0.length() == 0 ? "空白页" : t0).append(" · ").append(shortUrl(u0)).append("\n");
            }
            sb.append("换窗口 <page do=\"tab\" a=\"2\"/>；开新窗口 <page do=\"new\" url=\"…\"/>；关窗口 <page do=\"closetab\" a=\"2\"/>。");
            sb.append("\n注意：open 是在「当前窗口」里跳转，不会开新的；要让用户看见新页面就用 new。");
            return sb.toString();
        }
        if (k.equals("new") || k.equals("tabnew") || k.equals("newwin")) {
            String u = a.length() > 0 ? resolveUrl(a) : "https://www.bing.com/";
            if (tabViews.size() >= 8) {
                return "已经 8 个窗口了，先 closetab 关掉几个再开。";
            }
            final String fu = u;
            final int willBe = tabViews.size() + 1;
            runOnUiThread(new Runnable() {
                public void run() {
                    tabNew(fu, true);
                }
            });
            return "已开新窗口 " + willBe + "（" + shortUrl(u) + "）。用户顶栏「▤」里能看到它、也能直接点进去操控同一个页面。";
        }
        if (k.equals("tab") || k.equals("switchtab") || k.equals("use")) {
            int idx = toInt(a, 0) - 1;
            if (idx < 0 || idx >= tabViews.size()) {
                return "没有这个窗口。现在 " + tabViews.size() + " 个：" + (tabTag().length() > 0 ? tabTag() : "第 1 个");
            }
            final int fi = idx;
            runOnUiThread(new Runnable() {
                public void run() {
                    tabShow(fi);
                }
            });
            return "已切到窗口 " + (idx + 1) + "：" + shortUrl(tabMeta(idx, false));
        }
        if (k.equals("closetab") || k.equals("tabclose")) {
            int idx = a.length() > 0 ? toInt(a, 1) - 1 : tabCur;
            if (idx < 0 || idx >= tabViews.size()) {
                return "没有这个窗口。";
            }
            String was = shortUrl(tabMeta(idx, false));
            if (tabViews.size() <= 1) {
                return "只剩这一个窗口了。要清空就 <page do=\"open\" url=\"about:blank\"/>，要收起整层就 <page do=\"hide\"/>。";
            }
            final int fi2 = idx;
            runOnUiThread(new Runnable() {
                public void run() {
                    tabClose(fi2);
                }
            });
            return "已关掉窗口 " + (idx + 1) + "（" + was + "），还剩 " + (tabViews.size() - 1) + " 个。";
        }
        if (k.equals("open") || k.equals("nav") || k.equals("go")) {
            if (a.length() == 0) {
                return "要写 url：<page do=\"open\" url=\"https://example.com/\"/>，也可以直接写站名：<page do=\"open\" url=\"豆包\"/>";
            }
            String target = resolveUrl(a);
            openBrowser(target, true);
            return "浏览页已打开：" + target
                    + "\n这是 AI 浏览器，和对话站点互不影响。进来了就能：<page do=\"read\"/> 读正文、<page do=\"js\" js=\"return document.title\"/> 跑脚本、<page do=\"click\" text=\"登录\"/> 点东西。";
        }
        if (k.equals("show")) {
            runOnUiThread(new Runnable() {
                public void run() {
                    setWebLayer(true);
                }
            });
            return "浏览页已显示";
        }
        if (k.equals("hide") || k.equals("close")) {
            runOnUiThread(new Runnable() {
                public void run() {
                    setWebLayer(false);
                }
            });
            return "浏览页已收起（页面还在后台，随时 <page do=\"show\"/> 回来；要释放内存用 <page do=\"free\"/>）";
        }
        if (bw == null) {
            return "浏览页还没建起来。先 <page do=\"open\" url=\"https://...\"/> 打开一个网址。";
        }
        if (k.equals("free")) {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (bw != null) {
                            bw.loadUrl("about:blank");
                        }
                        webUrlNow = "";
                    } catch (Throwable t) {
                    }
                }
            });
            return "浏览页内容已释放（保留窗口，下次打开重新加载）";
        }
        if (k.equals("file") || k.equals("upload") || k.equals("attach")) {
            if (a.length() == 0) {
                return "要写路径：<page do=\"file\" path=\"/sdcard/正文.txt\"/>。这一页必须有文件输入框（先点页面「+ / 附件」把上传口打开），否则会告诉你没有。";
            }
            return uploadToPage(a);
        }
        if (k.equals("recover") || k.equals("heal")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            return Agent.I.recover();
        }
        if (k.equals("thr") || k.equals("threads")) {
            return com.tyxy.agent.core.Tasks.threads()
                    + "\n\n——— 短任务线程（Pool）———\n" + com.tyxy.agent.core.Pool.text()
                    + "\n\n跑超过 30 秒的：\n" + (com.tyxy.agent.core.Pool.slow(30).length() == 0
                    ? "（没有，都是短任务）" : com.tyxy.agent.core.Pool.slow(30));
        }
        if (k.equals("mem")) {
            return Gadgets.mem(this) + "\n" + com.tyxy.agent.core.Tasks.snapshot()
                    + "\n" + com.tyxy.agent.core.Pool.text();
        }
        if (k.equals("box")) {
            return com.tyxy.agent.core.Box.list(this);
        }
        if (k.equals("gc") || k.equals("tidy")) {
            return com.tyxy.agent.core.House.tidy(this);
        }
        if (k.equals("tasks") || k.equals("jobs")) {
            return com.tyxy.agent.core.Tasks.snapshot();
        }
        if (k.equals("desk") || k.equals("phone") || k.equals("form") || k.equals("shape")) {
            String a1 = a0 == null ? "" : a0.trim().toLowerCase();
            if (k.equals("desk")) {
                a1 = "desk";
            }
            if (k.equals("phone")) {
                a1 = "phone";
            }
            String box = com.tyxy.agent.core.Box.current(this);
            boolean desk = com.tyxy.agent.core.Box.isDesk(this, box);
            if (a1.length() == 0) {
                return "空间「" + box + "」现在是" + (desk ? "桌面身份（电脑环境）" : "手机身份")
                        + "。\n" + com.tyxy.agent.core.Box.now(this).brief()
                        + "\n切：<page do=\"desk\"/> 换电脑环境，<page do=\"phone\"/> 换回手机。切完会自动重开页面，登录态不变。";
            }
            boolean want = a1.equals("desk") || a1.equals("pc") || a1.equals("电脑") || a1.equals("on") || a1.equals("1");
            if (want == desk) {
                return "空间「" + box + "」已经是" + (desk ? "桌面身份" : "手机身份") + "，没动。";
            }
            com.tyxy.agent.core.Box.setDesk(this, box, want);
            applyShape(bw, want);
            com.tyxy.agent.core.Box.reload();
            return "已切到" + (want ? "桌面身份（电脑环境）" : "手机身份") + "：空间「" + box + "」\n"
                    + com.tyxy.agent.core.Box.now(this).brief()
                    + "\nUA、UA-CH、platform、核数/内存、屏幕、触点数、GPU 串全部按新形态换，页面已重开。\n"
                    + (want ? "桌面形态能拿到站点完整版界面（侧栏、模型选择、附件、更多设置常只在桌面版出现）。"
                    : "手机形态更省内存，部分站点界面会简化。");
        }
        if (k.equals("pre") || k.equals("precheck")) {
            String raw = Agent.unquote(jsRun(bw, "return String(Tyxy.pre?Tyxy.pre():'')", 4000));
            if (raw == null || raw.length() == 0) {
                return "读不到页面预检结果（脚本没挂上或页面还没渲染完）。先 <page do=\"recover\"/>。";
            }
            return preText(raw);
        }
        if (k.equals("audit")) {
            com.tyxy.agent.Site[] all = com.tyxy.agent.Site.all();
            StringBuilder ab = new StringBuilder();
            int miss = 0;
            int untested = 0;
            java.util.HashMap<String, Integer> cc = new java.util.HashMap<String, Integer>();
            for (int i = 0; i < all.length; i++) {
                Integer n0 = cc.get(all[i].code);
                cc.put(all[i].code, n0 == null ? 1 : n0 + 1);
            }
            ab.append("站点档案审计（共 ").append(all.length).append(" 站）\n");
            for (int i = 0; i < all.length; i++) {
                com.tyxy.agent.Site st = all[i];
                String host = com.tyxy.agent.core.PageHeal.host(st.home);
                com.tyxy.agent.site.SiteBook.P p = com.tyxy.agent.site.SiteBook.of(st.home);
                boolean fallback = p.key != null && p.key.startsWith("x-");
                boolean match = p.key != null && p.key.equals(st.code);
                int ok = com.tyxy.agent.core.SiteStat.okOf(host);
                int bad = com.tyxy.agent.core.SiteStat.badOf(host);
                ab.append(i + 1).append(". ").append(st.name).append("（").append(st.code).append("）");
                if (match) {
                    ab.append("  档案 ").append(p.key);
                } else if (fallback) {
                    miss++;
                    ab.append("  走外站兜底（确认窗口 ").append(p.wait).append("ms）");
                } else {
                    miss++;
                    ab.append("  ✗ 档案对不上（实际 ").append(p.key).append("）");
                }
                if (ok == 0 && bad == 0) {
                    untested++;
                    ab.append("　未实测");
                } else {
                    ab.append("　成功 ").append(ok).append(" / 失败 ").append(bad);
                }
                ab.append("\n");
            }
            StringBuilder dup = new StringBuilder();
            java.util.Iterator<String> it = cc.keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                if (cc.get(key) > 1) {
                    dup.append(" ").append(key).append("×").append(cc.get(key));
                }
            }
            if (dup.length() > 0) {
                ab.append("\n⚠ 代号冲突：").append(dup.toString().trim());
                ab.append("（同一个代号对应两个站，后一个会错用前一个的档案，发不出去却显示正常；必须改掉重复的那个代号）");
            }
            int aOk = 0;
            int aLogin = 0;
            int aVpn = 0;
            int aSearch = 0;
            for (int i = 0; i < all.length; i++) {
                int ac = com.tyxy.agent.Site.access(all[i].home);
                if (ac == com.tyxy.agent.Site.OK) {
                    aOk++;
                } else if (ac == com.tyxy.agent.Site.NOLOGIN) {
                    aLogin++;
                } else if (ac == com.tyxy.agent.Site.VPNONLY) {
                    aVpn++;
                } else {
                    aSearch++;
                }
            }
            ab.append("\n直连能用 ").append(aOk).append(" 站");
            if (aLogin > 0) {
                ab.append("，要先登录 ").append(aLogin).append(" 站");
            }
            if (aVpn > 0) {
                ab.append("，要挂梯子 ").append(aVpn).append(" 站");
            }
            if (aSearch > 0) {
                ab.append("，搜索站（不能对话）").append(aSearch).append(" 站");
            }
            ab.append("\n专用档案 ").append(all.length - miss).append(" 站，外站兜底 ").append(miss).append(" 站，未实测 ").append(untested).append(" 站。");
            ab.append("\n兜底的站按域名给了够长的确认窗口（20~26 秒），不会 12 秒就判死；要更准就在 SiteBook 的 ALL 里补一条实测档案。");
            return ab.toString();
        }
        if (k.equals("check") || k.equals("health")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            return com.tyxy.agent.core.SiteStat.check(Agent.I);
        }
        if (k.equals("quota")) {
            String q = jsRun(bw, "return String(Tyxy.quota?Tyxy.quota():'');", 3000);
            String qq = Agent.unquote(q);
            if (qq == null || qq.length() == 0) {
                return "这一页没读到免费额度提示（有些站不显示）。";
            }
            return "这一页显示：" + qq;
        }
        if (k.equals("sess") || k.equals("session")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            return com.tyxy.agent.core.Session.show(Agent.I);
        }
        if (k.equals("resume") || k.equals("lastsess")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            return com.tyxy.agent.core.Session.resume(Agent.I);
        }
        if (k.equals("newsess") || k.equals("newchat")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            return com.tyxy.agent.core.Session.fresh(Agent.I);
        }
        if (k.equals("anchor")) {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            String au = a;
            if (au.length() > 0) {
                String ru = resolveUrl(au);
                getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("anchor." + Agent.I.siteNow(), ru).apply();
                return "原对话锚点已设成 " + shortUrl(ru);
            }
            String an = Agent.I.anchorNow();
            String cur = com.tyxy.agent.core.Wv.url();
            return "锚点：" + (an.length() == 0 ? "还没有" : an) + "\n现在：" + (cur == null ? "" : cur)
                    + "\n不对就 <page do=\"anchor\" url=\"…\"/> 重设；页面乱了用 <page do=\"recover\"/>。";
        }
        if (k.equals("enter") || k.equals("enterchat")) {
            String rd = jsRun(bw, "return String(Tyxy.chatReady?Tyxy.chatReady():'?');", 3000);
            if (rd != null && rd.indexOf("1") >= 0) {
                return "这一页已经有输入框，不用下钻。";
            }
            String r1 = jsRun(bw, "return String(Tyxy.enterChat());", 5000);
            appendLog("入口下钻：" + r1);
            for (int i = 0; i < 20; i++) {
                try {
                    Thread.sleep(400);
                } catch (Throwable t) {
                }
                String rr = jsRun(bw, "return String(Tyxy.chatReady?Tyxy.chatReady():'?');", 2500);
                if (rr != null && rr.indexOf("1") >= 0) {
                    return "已经进入对话页（点了 " + r1 + "），输入框就绪，地址 " + bw.getUrl();
                }
            }
            return "点了入口（" + r1 + "）但还没长出输入框，地址现在是 " + bw.getUrl()
                    + "。可以再 enter 一次，或手动点一下「开始对话」。";
        }
        if (k.equals("profile") || k.equals("detail") || k.equals("档案")) {
            String u = a != null && a.length() > 0 ? a : bw.getUrl();
            return "站点适配档案：\n" + com.tyxy.agent.site.SiteBook.detail(u);
        }
        if (k.equals("site")) {
            String u = a != null && a.length() > 0 ? a : bw.getUrl();
            String live = jsRun(bw, "return String(window.__tyxySite?JSON.stringify(window.__tyxySite):'none');", 4000);
            return "站点档案：" + com.tyxy.agent.site.SiteBook.brief(u) + "\n页面上生效的：" + (live == null ? "脚本没回" : live);
        }
        if (k.equals("deliverprobe")) {
            String r = jsRun(bw, "return String(window.Tyxy&&window.Tyxy.deliverProbe?JSON.stringify(window.Tyxy.deliverProbe()):'noscript');", 5000);
            return r == null ? "读不到（脚本没回）" : ("发送现场：" + r);
        }
        if (k.equals("probechat")) {
            String r = jsRun(bw, "return Tyxy.probeChat();", 6000);
            if (r == null) {
                return "读不到页面结构（脚本没返回），先确认这一页加载完了，或点 <page do=\"rejs\"/> 重挂。";
            }
            return "页面结构：" + r;
        }
        if (k.equals("attachstate") || k.equals("attachoff")) {
            String site = hostKey();
            android.content.SharedPreferences sp = getSharedPreferences("cfg", MODE_PRIVATE);
            int bad = sp.getInt("atBad." + site, 0);
            boolean off = sp.getBoolean("atOff." + site, false);
            return "附件通道（" + site + "）：连续失败 " + bad + " 次，已降级成纯分片=" + off
                    + "。阈值 2 次；恢复用 <page do=\"attachreset\"/>。";
        }
        if (k.equals("attachreset")) {
            String site = hostKey();
            android.content.SharedPreferences.Editor e = getSharedPreferences("cfg", MODE_PRIVATE).edit();
            e.putInt("atBad." + site, 0);
            e.putBoolean("atOff." + site, false);
            e.apply();
            return "已清掉 " + site + " 的附件失败计数，下次长文会先试附件。";
        }
        if (k.equals("attachtest")) {
            String tp = "";
            try {
                File sd = new File(getFilesDir(), "selftest");
                if (!sd.exists()) {
                    sd.mkdirs();
                }
                File tf = new File(sd, "附件自检.txt");
                java.io.FileOutputStream fo = new java.io.FileOutputStream(tf);
                fo.write("这是蜥蜴AI上传自检文件。看到这张卡片说明附件通道可用。\n".getBytes("UTF-8"));
                fo.close();
                tp = tf.getAbsolutePath();
            } catch (Throwable t) {
                return "生成自检文件失败：" + t;
            }
            String i1 = jsRun(bw, "return Tyxy.attachInfo();", 5000);
            String rr = uploadToPage(tp);
            String i2 = jsRun(bw, "return Tyxy.attachInfo();", 5000);
            String c2 = jsRun(bw, "return String(Tyxy.attachCount());", 4000);
            return "① 传前文件框：" + i1 + "\n② 传后文件框：" + i2 + "\n③ 页面上附件块：" + c2 + " 个\n④ 结果：" + rr
                    + "\n（页面上能看到「附件自检.txt」这张卡片就是通的；没有就把这整段发给用户看）";
        }
        if (k.equals("jsfile") || k.equals("runfile")) {
            if (a.length() == 0) {
                return "要写 js 文件路径：<page do=\"jsfile\" path=\"/sdcard/x.js\"/>，文件里最后一句自己 return";
            }
            File jf = new File(a);
            if (!jf.exists()) {
                return "文件不存在：" + a;
            }
            String code = "";
            try {
                code = new String(readAll(jf), "UTF-8");
            } catch (Throwable t) {
                return "读脚本失败：" + t;
            }
            if (code.trim().length() == 0) {
                return "脚本是空的：" + a;
            }
            String r = jsRun(bw, code, 10000);
            if (r == null) {
                return "脚本没返回（超时或没挂上），先 <page do=\"diag\"/>";
            }
            if (r.startsWith("err:")) {
                return "脚本报错：" + r.substring(4);
            }
            return r;
        }
        if (k.equals("jssave") || k.equals("jsput")) {
            String nm = a;
            String body = b == null ? "" : b;
            if (nm.length() == 0) {
                return "要写：<page do=\"jssave\" name=\"x\" body=\"…\"/> 或 name=文件名 body=脚本";
            }
            if (!nm.toLowerCase().endsWith(".js")) {
                nm = nm + ".js";
            }
            try {
                File jdir = new File(getFilesDir(), "js");
                if (!jdir.exists()) {
                    jdir.mkdirs();
                }
                File f = new File(jdir, nm);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                fo.write(body.getBytes("UTF-8"));
                fo.close();
                return "已存 " + f.getAbsolutePath() + "（" + body.length() + " 字），执行用 <page do=\"jsfile\" path=\"" + f.getAbsolutePath() + "\"/>";
            } catch (Throwable t) {
                return "存脚本失败：" + t;
            }
        }
        if (k.equals("jslist")) {
            File jdir2 = new File(getFilesDir(), "js");
            File[] fs = jdir2.listFiles();
            if (fs == null || fs.length == 0) {
                return "还没有存过脚本（<page do=\"jssave\" name=\"x\" body=\"…\"/> 存一个）";
            }
            StringBuilder sb = new StringBuilder("存的脚本 " + fs.length + " 个：\n");
            for (int i = 0; i < fs.length; i++) {
                sb.append(fs[i].getName()).append("  ").append(fs[i].length()).append("B\n");
            }
            return sb.toString().trim();
        }
        if (k.equals("limit")) {
            String r = jsRun(bw, "return Tyxy.limit();", 6000);
            if (r == null) {
                return "读不到输入框上限（脚本没返回），先 <page do=\"diag\"/>";
            }
            return "输入框情况：" + r + "（maxlength 为空就是没有硬上限，按长文阈值走附件）";
        }
        if (k.equals("each") || k.equals("list")) {
            if (a.length() == 0) {
                return "要写选择器：<page do=\"each\" sel=\".item\" max=\"20\"/>，逐条返回 序号|标签|文本|链接";
            }
            int mm = 20;
            try {
                mm = Integer.parseInt(b.trim());
            } catch (Throwable t) {
            }
            String r = jsRun(bw, "return Tyxy.each(" + jsLit(a) + "," + mm + ");", 6000);
            if (r == null) {
                return "遍历失败：脚本没返回，先 <page do=\"diag\"/> 看 webcore 挂没挂上";
            }
            return r;
        }
        if (k.equals("pick")) {
            if (a.length() == 0) {
                return "要写选择器：<page do=\"pick\" sel=\".price\" n=\"0\" at=\"text\"/>（at 可 text/html/value/cls/num/任意属性名）";
            }
            int idx = 0;
            try {
                idx = Integer.parseInt(b.trim());
            } catch (Throwable t) {
            }
            String at = c0 == null ? "" : c0.trim();
            if (at.length() == 0) {
                at = "text";
            }
            String r = jsRun(bw, "return Tyxy.pick(" + jsLit(a) + "," + idx + "," + jsLit(at) + ");", 6000);
            if (r == null) {
                return "取值失败：脚本没返回";
            }
            return r;
        }
        if (k.equals("lock")) {
            if (a.length() == 0) {
                return "要写表达式：<page do=\"lock\" js=\"G.hp\"/>，之后用 <page do=\"chk\"/> 看它变没变";
            }
            String cur = jsRun(bw, "return (" + a + ");", 6000);
            if (cur == null) {
                return "锁定失败：脚本没返回";
            }
            locks.put(a, cur);
            return "已锁定 " + a + " = " + cur + "（可 <page do=\"chk\"/> 比对，<page do=\"unlock\"/> 清空）";
        }
        if (k.equals("unlock")) {
            int n = locks.size();
            locks.clear();
            return "已清空 " + n + " 个锁定值";
        }
        if (k.equals("chk") || k.equals("diff")) {
            if (locks.size() == 0) {
                return "还没有锁定任何值，先 <page do=\"lock\" js=\"表达式\"/>";
            }
            StringBuilder sb = new StringBuilder();
            java.util.Iterator<String> it = locks.keySet().iterator();
            while (it.hasNext()) {
                String key = it.next();
                String was = locks.get(key);
                String now = jsRun(bw, "return (" + key + ");", 5000);
                boolean same = now != null && now.equals(was);
                sb.append(same ? "= " : "* 变了 ").append(key).append(" → ").append(now);
                if (!same) {
                    sb.append("（锁定时 ").append(was).append("）");
                }
                sb.append("\n");
            }
            return sb.toString().trim();
        }
        if (k.equals("wait")) {
            if (a.length() == 0) {
                return "要写表达式：<page do=\"wait\" js=\"G.hp\" op=\"等于\" val=\"0\" sec=\"15\"/>";
            }
            String op = b.trim();
            int sec = 12;
            int bar = op.indexOf('|');
            if (bar >= 0) {
                sec = toInt(op.substring(bar + 1), 12);
                op = op.substring(0, bar).trim();
            }
            if (sec < 1) {
                sec = 1;
            }
            if (sec > 30) {
                sec = 30;
            }
            String cv = c0 == null ? "" : c0.trim();
            String base = null;
            long t0 = System.currentTimeMillis();
            String last = null;
            boolean chg = op.length() == 0 || op.equals("变化") || op.equals("change");
            while (System.currentTimeMillis() - t0 < sec * 1000L) {
                last = jsRun(bw, "return (" + a + ");", 5000);
                if (chg) {
                    if (base == null) {
                        base = last;
                    } else if (last != null && !last.equals(base)) {
                        return "命中变化（" + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s）：" + a + " 从 " + base + " → " + last;
                    }
                } else if (last != null && condHit(last, op, cv)) {
                    return "命中（" + ((System.currentTimeMillis() - t0) / 100) / 10.0 + "s）：" + a + " = " + last;
                }
                try {
                    Thread.sleep(260);
                } catch (Throwable t) {
                }
            }
            return "等了 " + sec + " 秒没命中" + (op.length() > 0 ? "（" + op + " " + cv + "）" : "") + "，最后值：" + last + "。可加大 sec，或先 <page do=\"js\"/> 确认表达式在当前页面真能取到值";
        }
        if (k.equals("js") || k.equals("eval") || k.equals("run")) {
            if (a.length() == 0) {
                return "要写 js：脚本体，最后自己 return，例如 <page do=\"js\" js=\"return document.title;\"/>";
            }
            String v = jsRun(bw, a, 6000);
            if (v == null) {
                return "脚本没有返回（超时 / 页面在加载 / 最后一句没 return）。先 <page do=\"diag\"/> 看脚本挂没挂上，再重试。";
            }
            if (v.startsWith("err:")) {
                return "脚本报错：" + v.substring(4)
                        + "\n提示：脚本只能看到 window 上的东西。游戏/应用把状态放在函数里的局部变量（闭包），外面读不到——先 <page do=\"keys\"/> 看有没有暴露，没有就 <page do=\"scan\"/>，再不行只能读源码或截图。";
            }
            if (v == null || v.length() == 0 || "<undefined>".equals(v)) {
                return "脚本跑完了但没返回值（最后一句要 return）";
            }
            return v;
        }
        if (k.equals("keys") || k.equals("globals")) {
            String r = readJsFrom(bw, "(function(){try{"
                    + "var out=[];for(var kk in window){"
                    + "if(kk.indexOf('__tyxy')===0||kk==='Tyxy'||kk==='TyxyAgent')continue;"
                    + "var vv;try{vv=window[kk]}catch(e){continue}"
                    + "if(vv===null||vv===undefined)continue;"
                    + "var t=typeof vv;if(t==='function')continue;"
                    + "if(vv===window||vv===document||vv===navigator||vv===location||vv===history)continue;"
                    + "if(t==='object'){try{if(vv instanceof Node||vv instanceof Window)continue}catch(e){}"
                    + "var n=0;try{for(var q in vv){if(++n>40)break}}catch(e){}out.push(kk+' : 对象('+n+'个键)')}"
                    + "else if(t==='number'||t==='string'||t==='boolean'){out.push(kk+' : '+t+' = '+String(vv).substring(0,40))}"
                    + "if(out.length>=70)break}"
                    + "return out.length?out.join(String.fromCharCode(10)):'(window 上一个自定义全局都没有：状态在闭包里，外面读不到)'"
                    + "}catch(e){return 'err:'+e}})()", 7000);
            String v = Agent.unquote(r);
            if (v == null || v.length() == 0) {
                return "没读到（页面可能还在加载）。先 <page do=\"diag\"/> 看脚本挂没挂上";
            }
            return "窗口里的全局对象（值是数字/字符串的直接列出来，对象给键数）：\n" + v
                    + "\n要看某个对象里面的数值：<page do=\"scan\" x=\"对象名\"/>";
        }
        if (k.equals("scan") || k.equals("values")) {
            int dp2 = 2;
            try {
                if (b.length() > 0 && b.matches("\\d")) {
                    dp2 = Integer.parseInt(b);
                }
            } catch (Throwable t) {
            }
            String root = jsLit(a);
            String r = readJsFrom(bw, "(function(){try{"
                    + "var KW=/hp|health|life|star|coin|gold|level|score|exp|mana|atk|def|money|gem|energy|count|total/i;"
                    + "var out=[];var seen=[];"
                    + "function walk(o0,path0,d){if(out.length>90||d<0)return;var o=o0;"
                    + "if(o===null||typeof o!=='object')return;"
                    + "if(seen.indexOf(o)>=0)return;seen.push(o);"
                    + "for(var kk in o){if(kk.indexOf('__tyxy')===0)continue;var vv;try{vv=o[kk]}catch(e){continue}"
                    + "var p=path0?path0+'.'+kk:kk;var t=typeof vv;"
                    + "if(t==='number'||t==='string'||t==='boolean'){if(d===0||KW.test(kk))out.push(p+' = '+String(vv).substring(0,60))}"
                    + "else if(t==='object'&&d>0){try{if(vv instanceof Node||vv instanceof Window)continue}catch(e){}walk(vv,p,d-1)}"
                    + "if(out.length>90)return}}"
                    + "var rootName=" + root + ";"
                    + "if(rootName&&typeof rootName==='object'){walk(rootName,String(" + root + "), " + dp2 + ")}"
                    + "else{for(var kk in window){if(kk.indexOf('__tyxy')===0||kk==='Tyxy'||kk==='TyxyAgent')continue;"
                    + "var vv;try{vv=window[kk]}catch(e){continue}"
                    + "if(!vv||typeof vv!=='object')continue;"
                    + "try{if(vv instanceof Node||vv instanceof Window||vv===document)continue}catch(e){}"
                    + "if(vv instanceof Array){out.push(kk+' : 数组('+vv.length+')');continue}"
                    + "walk(vv,kk," + dp2 + ");if(out.length>90)break}}"
                    + "return out.length?out.join(String.fromCharCode(10)):'没扫到数值。可能都在闭包里（读源码或在源码里加 window.__state=state;）'"
                    + "}catch(e){return 'err:'+e}})()", 9000);
            String v = Agent.unquote(r);
            if (v == null || v.length() == 0) {
                return "没扫到（页面可能还在加载）";
            }
            return "扫到的数值（深度 " + dp2 + "，关键词优先）：\n" + v
                    + "\n要改某个值：<page do=\"js\" js=\"gameState.hp=9999; return 'ok'\"/>";
        }
        if (k.equals("read") || k.equals("text") || k.equals("trans")) {
            int max = 4000;
            try {
                if (a.length() > 0 && a.matches("\\d{2,5}")) {
                    max = Integer.parseInt(a);
                }
                if (b.length() > 0 && b.matches("\\d{2,5}")) {
                    max = Integer.parseInt(b);
                }
            } catch (Throwable t) {
            }
            if (k.equals("trans")) {
                max = 6000;
            }
            String r = readJsFrom(bw, "(function(){try{return Tyxy.pageTitle()+String.fromCharCode(10)+String.fromCharCode(10)+Tyxy.pageText(" + max + ")}catch(e){return 'err:'+e}})()", 6000);
            String v = Agent.unquote(r);
            if (v == null || v.length() == 0) {
                return "读不到正文（页面可能还在加载，或这个页没有文字）"
                        + "\n如果是 canvas / 游戏页，正文本来就没有：改用 <page do=\"keys\"/> 看它暴露了哪些全局对象，"
                        + "<page do=\"scan\"/> 直接扫数值，<page do=\"shot\"/> 截图看画面。"
                        + "\n数值若是脚本里的局部变量（闭包），网页外面永远读不到——只能读源码改，或在源码里挂一句 window.__state=state;";
            }
            if (k.equals("trans")) {
                return v + "\n\n（要翻译：把上面正文翻译成中文，再用 <page do=\"overlay\" title=\"译文\" body=\"…\"/> 盖在页面上；只翻要点就少带些字）";
            }
            return v;
        }
        if (k.equals("html")) {
            int max = 3000;
            try {
                if (b.length() > 0 && b.matches("\\d{2,5}")) {
                    max = Integer.parseInt(b);
                }
            } catch (Throwable t) {
            }
            String r = readJsFrom(bw, "(function(){try{return Tyxy.pageHtml(" + jsLit(a) + "," + max + ")}catch(e){return 'err:'+e}})()", 6000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "没取到 HTML" : v;
        }
        if (k.equals("links") || k.equals("link")) {
            int max = 60;
            try {
                if (a.length() > 0 && a.matches("\\d{1,4}")) {
                    max = Integer.parseInt(a);
                }
            } catch (Throwable t) {
            }
            String r = readJsFrom(bw, "(function(){try{return Tyxy.pageLinks(" + max + ")}catch(e){return 'err:'+e}})()", 6000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "这一页没有可点的链接（或是单页应用，用 <page do=\"js\"/> 自己找）" : v;
        }
        if (k.equals("click")) {
            boolean num = a.length() > 0 && a.matches("-?\\d{1,5}")
                    && b.length() > 0 && b.matches("-?\\d{1,5}");
            String js;
            if (num) {
                js = "return Tyxy.clickAt(" + a + "," + b + ");";
            } else {
                String t = a.length() > 0 && !a.matches("-?\\d{1,5}") ? a : b;
                if (t.length() == 0) {
                    return "要写 x/y 坐标，或者写 text：<page do=\"click\" text=\"登录\"/>";
                }
                js = "return Tyxy.clickText(" + jsLit(t) + ");";
            }
            String r = readJsFrom(bw, "(function(){try{" + js + "}catch(e){return 'err:'+e}})()", 12000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "点了，但没回话（看页面有没有反应）" : v;
        }
        if (k.equals("type") || k.equals("fill")) {
            String text = b.length() > 0 ? b : a;
            String sel = b.length() > 0 ? a : "";
            if (text.length() == 0) {
                return "要写内容：<page do=\"type\" sel=\"input[name=q]\" text=\"关键词\"/>（sel 可省，省了就用页面主输入框）";
            }
            String r = readJsFrom(bw, "(function(){try{return Tyxy.typeInto(" + jsLit(sel) + "," + jsLit(text) + ")}catch(e){return 'err:'+e}})()", 12000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "填了，但没回话" : v;
        }
        if (k.equals("send") || k.equals("submit") || k.equals("enter")) {
            String r = readJsFrom(bw, "(function(){try{var e=document.activeElement;if(!e){return 'no-focus';}"
                    + "var d={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true};"
                    + "e.dispatchEvent(new KeyboardEvent('keydown',d));e.dispatchEvent(new KeyboardEvent('keypress',d));e.dispatchEvent(new KeyboardEvent('keyup',d));"
                    + "if(e.form&&typeof e.form.requestSubmit==='function'){try{e.form.requestSubmit()}catch(x){}}"
                    + "return '已回车提交（'+e.tagName+'）'}catch(err){return 'err:'+err}})()", 9000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "发送没有回话" : v;
        }
        if (k.equals("scroll")) {
            int y = 600;
            try {
                if (a.length() > 0 && a.matches("-?\\d{1,6}")) {
                    y = Integer.parseInt(a);
                }
            } catch (Throwable t) {
            }
            String r = readJsFrom(bw, "(function(){try{window.scrollBy(0," + y + ");return '已滚动 '+window.scrollY}catch(e){return 'err:'+e}})()", 6000);
            return Agent.unquote(r);
        }
        if (k.equals("find")) {
            if (a.length() == 0 && b.length() == 0) {
                return "要找什么？<page do=\"find\" text=\"关键词\"/>";
            }
            String t = a.length() > 0 ? a : b;
            String r = readJsFrom(bw, "(function(){try{var r=window.find(" + jsLit(t) + ");return r?'找到了并跳到那一处':'这一页没有：'+"
                    + jsLit(t) + "}catch(e){return 'err:'+e}})()", 9000);
            return Agent.unquote(r);
        }
        if (k.equals("overlay") || k.equals("showtext") || k.equals("float")) {
            String title = a.length() > 0 ? a : "结果";
            String body = b;
            if (body.length() == 0) {
                body = c0 == null ? "" : c0;
            }
            if (body.length() == 0) {
                return "要写 body：<page do=\"overlay\" title=\"译文\" body=\"…\"/>";
            }
            String r = readJsFrom(bw, "(function(){try{return Tyxy.overlay(" + jsLit(title) + "," + jsLit(body) + ")}catch(e){return 'err:'+e}})()", 12000);
            String v = Agent.unquote(r);
            return v == null || v.length() == 0 ? "浮层没显示出来" : v;
        }
        if (k.equals("clearov") || k.equals("clearoverlay")) {
            String r = readJsFrom(bw, "(function(){try{return Tyxy.clearOverlay()}catch(e){return 'err:'+e}})()", 6000);
            return Agent.unquote(r);
        }
        if (k.equals("junk") || k.equals("clearjunk") || k.equals("repair") || k.equals("blockers")) {
            String r = readJsFrom(bw, "(function(){try{return Tyxy.clearJunk()}catch(e){return 'err:'+e}})()", 6000);
            return Agent.unquote(r);
        }
        if (k.equals("rescue") || k.equals("firstaid") || k.equals("急救")) {
            return rescueBuild();
        }
        if (k.equals("blocklist")) {
            String r = readJsFrom(bw, "(function(){try{return Tyxy.blockList()}catch(e){return 'err:'+e}})()", 6000);
            String v = Agent.unquote(r);
            if (v == null || v.indexOf("\"count\":0") >= 0) {
                return "这一页没有挡路的浮层按钮（不需要清场）：" + (v == null ? "" : v);
            }
            return v + "\n（要清就发 page do=\"junk\"）";
        }
        if (k.equals("diag") || k.equals("诊断")) {
            return webDiagBuild();
        }
        if (k.equals("ua")) {
            String want = a.toLowerCase();
            if (want.equals("pc") || want.equals("desktop") || want.equals("电脑")) {
                Cfg.webUaSet(this, "pc");
            } else if (want.equals("mobile") || want.equals("phone") || want.equals("手机")) {
                Cfg.webUaSet(this, "mobile");
            } else {
                Cfg.webUaSet(this, "mobile".equals(Cfg.webUa(this)) ? "pc" : "mobile");
            }
            final String nm = "mobile".equals(Cfg.webUa(this)) ? "手机版" : "电脑版";
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (bw != null) {
                            bw.getSettings().setUserAgentString(webUaStr());
                            bw.reload();
                        }
                        toastMsg("浏览页改用" + nm);
                    } catch (Throwable t) {
                    }
                }
            });
            return "浏览页已切到" + nm + "，正在重载。有些站手机版内容更全，有些反过来，切着试。";
        }
        if (k.equals("clean") || k.equals("readmode") || k.equals("阅读")) {
            webClean();
            return "正在把正文提出来盖在页面上（阅读模式），两秒内出结果。想关就 page do=\"clearov\"。";
        }
        if (k.equals("his") || k.equals("history") || k.equals("历史")) {
            String raw = Cfg.webHis(this);
            if (raw == null || raw.trim().length() == 0) {
                return "还没有历史。开几个网页就会记下来。";
            }
            StringBuilder hb = new StringBuilder("最近开过的页面（新的在上）：\n");
            String[] ln = raw.split("\n");
            int c = 0;
            for (int i = 0; i < ln.length && c < 20; i++) {
                if (ln[i] == null || ln[i].length() < 12) {
                    continue;
                }
                int p1 = ln[i].indexOf('|');
                if (p1 < 0) {
                    continue;
                }
                c++;
                hb.append(c).append(". ").append(ln[i].substring(p1 + 1)).append("\n");
            }
            hb.append("要回去就用 page do=\"open\" url=\"…\"。");
            return hb.toString();
        }
        if (k.equals("info") || k.equals("state")) {
            String r = readJsFrom(bw, "(function(){try{"
                    + "var cv=document.querySelectorAll('canvas');var cvs=[];"
                    + "for(var i=0;i<cv.length&&i<4;i++){cvs.push(cv[i].width+'x'+cv[i].height)}"
                    + "var ins=document.querySelectorAll('input,textarea,[contenteditable=true]').length;"
                    + "var g=0;for(var kk in window){if(kk.indexOf('__tyxy')===0)continue;var vv=window[kk];if(vv&&typeof vv==='object'&&!(vv instanceof Node)&&vv!==window&&vv!==document) || typeof vv==='number') g++;}"
                    + "return Tyxy.pageTitle()+'|scrollY='+window.scrollY+'|h='+document.body.scrollHeight"
                    + "+'|canvas='+(cvs.join(',')||'无')+'|输入框='+ins+'|全局对象≈'+g+'|url='+location.href"
                    + "}catch(e){return 'err:'+e}})()", 9000);
            String v = Agent.unquote(r);
            return "浏览页当前：" + (v == null || v.length() == 0 ? webUrlNow : v)
                    + "\n（这只是摘要。要正文用 read；要看页面挂了哪些全局状态用 keys / scan；canvas 游戏没有文字正文）";
        }
        if (k.equals("back") || k.equals("forward") || k.equals("reload")) {
            final String kk = k;
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (kk.equals("back")) {
                            if (bw != null && bw.canGoBack()) {
                                bw.goBack();
                            }
                        } else if (kk.equals("forward")) {
                            if (bw != null && bw.canGoForward()) {
                                bw.goForward();
                            }
                        } else if (bw != null) {
                            bw.reload();
                        }
                    } catch (Throwable t) {
                    }
                }
            });
            return k.equals("back") ? "已后退" : k.equals("forward") ? "已前进" : "已重新加载";
        }
        if (k.equals("save") || k.equals("txt")) {
            String t0 = Agent.unquote(readJsFrom(bw,
                    "(function(){try{return Tyxy.pageText(20000)}catch(e){return 'err:'+e}})()", 6000));
            if (t0 == null || t0.length() < 20) {
                return "正文太少或者读不到。先 page do=\"diag\" 看一眼脚本挂没挂上。";
            }
            saveText("webtext", "来源：" + webUrlNow + "\n\n" + t0);
            return "正文取到了（" + t0.length() + " 字），保存窗口已经弹出来，选个位置存成 txt。";
        }
        if (k.equals("rejs") || k.equals("reinject")) {
            injectWebJs();
            return "脚本已重挂到浏览页";
        }
        return "page 的 do 支持：open/show/hide/free/js/read/html/links/click/type/send/scroll/find/overlay/clearov/info/back/forward/reload/rejs/diag/ua/clean/his/save/tabs/new/tab/closetab/junk/blockers/blocklist/rescue";
    }

    String siteAudit() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return "探测要在后台跑：用 <site do=\"audit\"/> 让代理发起，或点设置里的「站点自检」。";
        }
        String u = wv == null ? "" : wv.getUrl();
        if (u == null || u.length() == 0) {
            return "现在没有打开的网页。先 <site do=\"open\" name=\"…\"/> 或 <page do=\"open\" url=\"…\"/>";
        }
        String hs = Site.host(u);
        String raw = Agent.unquote(readJsFrom(wv, "(function(){try{"
                + "if(!window.Tyxy||!window.Tyxy.probe){return 'noscript';}"
                + "return JSON.stringify(Tyxy.probe());"
                + "}catch(e){return 'err:'+e;}})()", 7000));
        if (raw == null) {
            raw = "noscript";
        }
        if (raw.indexOf("noscript") >= 0 || raw.startsWith("err:")) {
            Cfg.siteNoteSet(this, hs, System.currentTimeMillis(), 9, "脚本没挂上");
            return hs + "：脚本没挂上（页面可能还没加载完，或被站点拦了）。\n先 <page do=\"rejs\"/> 重挂一次，还不行 <page do=\"reload\"/>";
        }
        boolean inputOk = false;
        boolean sendOk = false;
        boolean login = false;
        boolean loginHit = false;
        String title = "";
        int boxes = 0;
        int buttons = 0;
        String inputBox = "";
        try {
            org.json.JSONObject o = new org.json.JSONObject(raw);
            inputOk = o.optBoolean("inputOk");
            sendOk = o.optBoolean("sendOk");
            login = o.optBoolean("login");
            loginHit = o.optBoolean("loginHit");
            title = o.optString("title", "");
            boxes = o.optInt("boxes");
            buttons = o.optInt("buttons");
            inputBox = o.optString("inputBox", "");
        } catch (Throwable t) {
            return "探测结果读不出来：" + raw;
        }
        int state = inputOk ? (sendOk ? 0 : 1) : 2;
        String why = title;
        if (login && loginHit) {
            why = (why.length() > 0 ? why + " · " : "") + "页面像登录/验证页";
        }
        Cfg.siteNoteSet(this, hs, System.currentTimeMillis(), state, why);
        StringBuilder b = new StringBuilder();
        b.append(hs).append(" 结构探测：");
        b.append("\n· 输入框：").append(inputOk ? ("在（" + inputBox + "）") : "没找到");
        b.append("\n· 发送键：").append(sendOk ? "认到了" : "没认到（靠回车发的站也正常）");
        b.append("\n· 可输入区 ").append(boxes).append(" 个，页面按钮 ").append(buttons).append(" 个");
        if (login) {
            b.append("\n· 登录/验证迹象：").append(loginHit ? "有（先自己登一下，跳过验证再回来）" : "文字里提到但没有拦截层");
        }
        String lv = Cfg.siteLiveText(this, hs);
        b.append("\n· 真收到过回复：").append(lv.length() > 0 ? lv : "还没有（结构齐不等于发得出去）");
        b.append("\n\n结论：");
        if (state == 0) {
            b.append("结构齐的，可以试着发一条最短的（「只回两个字：收到」）确认真的通。");
        } else if (state == 1) {
            b.append("能输入但没认到发送键：先直接发，程序会用回车兜底；连回车都不行再 <page do=\"feat\"/> 看功能按钮。");
        } else {
            b.append("这一页没有输入框：可能停在落地页/结果页。先 <page do=\"enter\"/> 下钻，或点页面里的「开始对话」。");
        }
        b.append("\n已记进这台手机的台账（<site do=\"list\"/> 能看到）。");
        return b.toString();
    }

    public String siteTool(String d, String name, String key) {
        return siteTool(d, name, key, "");
    }

    public String siteTool(String d, String name, String key, String ids) {
        String k = d == null ? "" : d.trim().toLowerCase();
        java.util.List<String> idTok = new java.util.ArrayList<String>();
        String rawIds = ids == null ? "" : ids.trim();
        if (rawIds.length() == 0) {
            rawIds = name == null ? "" : name.trim();
        }
        String[] idArr = rawIds.split("[,，\\s]+");
        for (int ii = 0; ii < idArr.length; ii++) {
            String t = idArr[ii].trim();
            if (t.length() > 0 && !idTok.contains(t)) {
                idTok.add(t);
            }
        }
        if (k.equals("favmany") || k.equals("favaddmany") || k.equals("favmanyadd")) {
            java.util.List<String[]> items = resolveSiteTokens(idTok);
            if (items.size() == 0) {
                return "没匹配到站点：用 ids=\"站名1,站名2\"";
            }
            int n = Cfg.favAddMany(this, items);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < items.size(); i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(items.get(i)[0]);
            }
            return "已收藏 " + n + " 个到常用站：" + sb;
        }
        if (k.equals("delfavmany") || k.equals("unfavmany") || k.equals("favdelmany")) {
            java.util.List<String[]> items = resolveSiteTokens(idTok);
            if (items.size() == 0) {
                return "没匹配到站点：用 ids=\"站名1,站名2\"";
            }
            java.util.ArrayList<String> homes = new java.util.ArrayList<String>();
            for (int i = 0; i < items.size(); i++) {
                homes.add(items.get(i)[1]);
            }
            int n = Cfg.favDelMany(this, homes);
            return "已移出 " + n + " 个常用站";
        }
        if (k.equals("open")) {
            String nm = name == null ? "" : name.trim();
            if (nm.length() == 0) {
                return "要写 name：<site do=\"open\" name=\"豆包\"/>";
            }
            Site st = siteByName(nm);
            if (st == null) {
                return "没有这个站点：" + nm + "。可用：<site do=\"list\"/>";
            }
            String home = st.home;
            String nm2 = st.name;
            try {
                cfg.home = home;
                cfg.save(this);
                Site.reset();
            } catch (Throwable t) {
            }
            appendLog("切站点：" + home);
            switchSite(home);
            return "已切到 " + nm2 + "：" + home + "\n整页重建、不重启软件；本机存档一条不动，也不清任何记录。"
                    + "换完 12 秒会自检一次（慢站会自动再等 6 秒复检）。";
        }
        if (k.equals("probe") || k.equals("audit") || k.equals("check") || k.equals("探测")) {
            return siteAudit();
        }
        if (k.equals("best")) {
            com.tyxy.agent.Site[] as = com.tyxy.agent.Site.all();
            String nowH = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
            int bi = -1;
            int bsc = -1;
            String why = "";
            for (int i = 0; i < as.length; i++) {
                String hs = Site.host(as[i].home);
                if (hs.length() > 0 && hs.equals(nowH)) {
                    continue;
                }
                if (Site.tier(as[i].home) == Site.T_BLOCK) {
                    continue;
                }
                int sc = 0;
                String r1 = "";
                if (Cfg.siteLive(this, hs) > 0) {
                    sc += 4;
                    r1 = "本机真收到过回复";
                }
                if (Site.tier(as[i].home) == Site.T_FREE) {
                    sc += 2;
                    if (r1.length() == 0) {
                        r1 = "免费直连";
                    }
                }
                String nk = Cfg.siteNote(this, hs);
                if (nk.length() > 0) {
                    String sv = nk.substring(0, 1);
                    if (sv.equals("0")) {
                        sc += 2;
                    } else if (sv.equals("1")) {
                        sc += 1;
                    }
                }
                if (sc > bsc) {
                    bsc = sc;
                    bi = i;
                    why = r1;
                }
            }
            if (bi < 0) {
                return "没有可换的站（全都被标成打不开）。先 <site do=\"list\"/> 看一眼。";
            }
            final String nm = as[bi].name;
            if ("0".equals(key)) {
                return "建议切到「" + nm + "」：" + (why.length() > 0 ? why : "档案里能直接聊")
                        + "。要切就 <site do=\"best\" key=\"go\"/>。";
            }
            String r = siteTool("open", nm, "");
            return "按台账挑了「" + nm + "」（" + (why.length() > 0 ? why : "档案里能直接聊") + "）\n" + r;
        }
        if (k.equals("note") || k.equals("health")) {
            String hs = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
            if (hs.length() == 0) {
                return "现在没有打开的网页，先 <site do=\"open\" name=\"…\"/> 换一站";
            }
            if ("clear".equals(key)) {
                Cfg.siteNoteDel(this, hs);
                return hs + "：体检记忆已清掉";
            }
            String nk = Cfg.siteNote(this, hs);
            if (nk.length() == 0) {
                return hs + "：还没记过体检结论。换站后 12 秒会自动体检一次。";
            }
            String[] np = nk.split("\\|");
            String stx = np.length > 0 ? np[0] : "";
            String wy = np.length > 2 ? np[2] : "";
            String word = stx.equals("0") ? "通了（输入框和发送键都在）"
                    : stx.equals("9") ? "脚本没挂上" : "没就绪";
            String mem = Cfg.chatOf(this, hs);
            return hs + "\n上次体检：" + word + (wy.length() > 0 ? "（" + wy + "）" : "")
                    + (mem.length() > 0 ? "\n记住了上次的对话：" + mem : "")
                    + "\n清掉用 <site do=\"note\" clear=\"1\"/>";
        }
        if (k.equals("list")) {
            Site[] as = Site.all();
            String nowHost = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
            String flt = key == null ? "" : key.trim().toLowerCase();
            StringBuilder b = new StringBuilder();
            b.append("对话站点 · ").append(as.length).append(" 个\n");
            int okN = 0;
            int n0 = 0;
            for (int i = 0; i < as.length; i++) {
                String hs = Site.host(as[i].home);
                String nk = Cfg.siteNote(this, hs);
                String nak0 = nk.length() > 0 ? nk.substring(0, Math.min(1, nk.length())) : "";
                String mark = "没测";
                if (nk.length() > 0) {
                    String[] np = nk.split("\\|");
                    String sv = np.length > 0 ? np[0] : "";
                    long ts = 0;
                    try {
                        ts = np.length > 1 ? Long.parseLong(np[1].trim()) : 0L;
                    } catch (Throwable tt) {
                        ts = 0L;
                    }
                    mark = sv.equals("0") ? "通了" : sv.equals("1") ? "能输入·按钮没认到"
                            : sv.equals("2") ? "没输入框" : sv.equals("9") ? "脚本没挂上" : "没就绪";
                    if (ts > 0) {
                        try {
                            mark = mark + " " + new java.text.SimpleDateFormat("MM-dd HH:mm",
                                    java.util.Locale.CHINA).format(new java.util.Date(ts));
                        } catch (Throwable tf) {
                        }
                    }
                    if (sv.equals("0")) {
                        okN++;
                    }
                }
                if (flt.equals("ok") && !nak0.equals("0")) {
                    continue;
                }
                if ((flt.equals("bad") || flt.equals("todo")) && nak0.equals("0")) {
                    continue;
                }
                String cal = Cfg.siteHome(this, hs);
                String cu = Cfg.chatOf(this, hs);
                n0++;
                String liveT = Cfg.siteLiveText(this, hs);
                b.append(n0).append("、").append(as[i].name).append(" [").append(mark).append("]")
                        .append("〔").append(Site.tierName(Site.tier(as[i].home))).append("〕")
                        .append(liveT.length() > 0 ? "·真收到过回复 " + liveT : "·没真收到过回复");
                if (hs.length() > 0 && hs.equals(nowHost)) {
                    b.append(" ← 现在这站");
                }
                b.append("\n    ").append(as[i].home)
                        .append(com.tyxy.agent.site.SiteBook.of(as[i].home).probed ? "  输入框实测过" : "  首次用点校准");
                String acc = Site.note(as[i].home);
                if (acc.length() > 0) {
                    b.append("  （").append(acc).append("）");
                }
                if (cal.length() > 0) {
                    b.append("\n    学过入口：").append(cal);
                }
                if (cu.length() > 0) {
                    b.append("\n    记住的对话：").append(cu);
                }
                b.append("\n");
            }
            int cnOk = 0;
            int cnLogin = 0;
            int cnVpn = 0;
            int cnSearch = 0;
            for (int i = 0; i < as.length; i++) {
                int ac = Site.access(as[i].home);
                if (ac == Site.OK) {
                    cnOk++;
                } else if (ac == Site.NOLOGIN) {
                    cnLogin++;
                } else if (ac == Site.VPNONLY) {
                    cnVpn++;
                } else {
                    cnSearch++;
                }
            }
            b.append("通了的：").append(okN).append(" / ").append(as.length);
            b.append("\n直连能用 ").append(cnOk).append(" 站");
            if (cnLogin > 0) {
                b.append("，要先登录 ").append(cnLogin).append(" 站");
            }
            if (cnVpn > 0) {
                b.append("，要挂梯子 ").append(cnVpn).append(" 站");
            }
            if (cnSearch > 0) {
                b.append("，搜索站不能对话 ").append(cnSearch).append(" 站");
            }
            b.append("\n换站用 <site do=\"open\" name=\"豆包\"/>，带记录换站用 <site do=\"relay\" name=\"豆包\"/>");
            return b.toString();
        }
        if (k.equals("relay")) {
            if (name == null || name.trim().length() == 0) {
                return "要带记录换到哪一站？写 name，例如 <site do=\"relay\" name=\"豆包\"/>. 只带当前这一段加 key=\"cur\"，只填不发加 key=\"fill\"";
            }
            String sc = "all";
            boolean sd = true;
            String kk = key == null ? "" : key.toLowerCase();
            if (kk.contains("cur")) {
                sc = "cur";
            }
            if (kk.contains("fill")) {
                sd = false;
            }
            Site st = siteByName(name);
            if (st == null) {
                return "没这个站：" + name;
            }
            relayTo(name, sc, sd);
            return "开始带着记录换到 " + st.name + "（" + sc + (sd ? "，到了自动发" : "，只填不发") + "）。整页重建，本机记录一条不动。";
        }
        if (k.equals("fix") || k.equals("auto")) {
            if (Agent.I == null) {
                return "网页还没起来";
            }
            String rr = Agent.I.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.autoFix?window.Tyxy.autoFix():'脚本没挂上')}catch(e){return 'err:'+e}})()", 9000);
            String out = Agent.unquote(rr);
            if (out == null || out.length() == 0) {
                return "校准没返回：先点「修复网页」把脚本重挂上，再试一次";
            }
            learnBackup();
            return "这一站自动校准（学到的会一直记住，换回来还在，本机也存了一份）：\n" + out;
        }
        if (k.equals("forget")) {
            if (Agent.I == null) {
                return "网页还没起来";
            }
            String rr = Agent.unquote(Agent.I.readJs("(function(){try{"
                    + "var a=window.Tyxy&&Tyxy.forgetPick?String(Tyxy.forgetPick()):'no';"
                    + "var b=window.Tyxy&&Tyxy.forgetReply?String(Tyxy.forgetReply()):'no';"
                    + "return a+'|'+b}catch(e){return 'err:'+e}})()", 6000));
            String hs = Site.host(lastUrl == null ? "" : lastUrl);
            try {
                String all = Cfg.learnStore(this);
                if (all.length() > 1 && hs.length() > 0) {
                    org.json.JSONObject sj = new org.json.JSONObject(all);
                    java.util.Iterator<String> it = sj.keys();
                    java.util.ArrayList<String> del = new java.util.ArrayList<String>();
                    while (it.hasNext()) {
                        String h = it.next();
                        if (h.equalsIgnoreCase(hs) || Site.sameHost(h, hs)) {
                            del.add(h);
                        }
                    }
                    for (int i = 0; i < del.size(); i++) {
                        sj.remove(del.get(i));
                    }
                    Cfg.learnStoreSet(this, sj.toString());
                }
            } catch (Throwable t) {
            }
            return "已忘掉这一站学过的位置（网页里和本机备份一起清了，下次重新学）：" + rr;
        }
        if (k.equals("diag") || k.equals("doctor")) {
            if (Agent.I == null) {
                return "网页还没起来";
            }
            String rr = Agent.I.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.diag?window.Tyxy.diag():'脚本没挂上')}catch(e){return 'err:'+e}})()", 9000);
            String out = Agent.unquote(rr);
            if (out == null || out.length() == 0) {
                return "读不到诊断结果：先点「修复网页」把脚本重挂上，再试一次";
            }
            return out;
        }
        if (k.equals("learn")) {
            if (Agent.I == null) {
                return "网页还没起来";
            }
            int x = 0;
            int y = 0;
            String kk2 = key == null ? "" : key.trim();
            String kind2 = "";
            int cm = kk2.indexOf(',');
            if (cm > 0) {
                int cm2 = kk2.indexOf(',', cm + 1);
                String sx = kk2.substring(0, cm).trim();
                String sy = cm2 > 0 ? kk2.substring(cm + 1, cm2).trim() : kk2.substring(cm + 1).trim();
                if (cm2 > 0) {
                    kind2 = kk2.substring(cm2 + 1).trim().toLowerCase();
                }
                try {
                    x = Integer.parseInt(sx);
                    y = Integer.parseInt(sy);
                } catch (Throwable t) {
                    x = 0;
                    y = 0;
                }
            }
            if (kind2.length() > 0 && !"input".equals(kind2) && !"send".equals(kind2)
                    && !"reply".equals(kind2) && !"mode".equals(kind2) && !"model".equals(kind2)) {
                kind2 = "";
            }
            String js = "(function(){try{return String(window.Tyxy&&window.Tyxy.learn?window.Tyxy.learn("
                    + x + "," + y + (kind2.length() > 0 ? (",'" + kind2 + "'") : "") + "):'脚本没挂上')}catch(e){return 'err:'+e}})()";
            String r = Agent.I.readJs(js, 8000);
            String out = Agent.unquote(r);
            if (out == null || out.length() == 0) {
                return "没读到结果，先点「修复网页」再试一次";
            }
            return out;
        }
        if (k.equals("login")) {
            String home = Site.home(this);
            if (wv != null) {
                switchSite(home);
            }
            String tip = Site.needVpn(home)
                    ? "\n这个站要能连外网（Google / OpenAI / Claude / xAI 这类），连不上会一直白屏，先开代理再进。"
                    : "";
            return "已打开 " + home + " 的登录页。用户在网页里扫码或输账号登完，回到对话页就能用。"
                    + "\n登好之后点「账号空间 → 把现在的登录态存成新空间」，下次换号一点就回来。"
                    + "\n换了账号记得让用户新开一个对话，再把旧历史灌过去：<site do=\"keys\"/> → <history do=\"push\" key=\"…\"/>。" + tip;
        }
        if (k.equals("toggle") || k.equals("switch")) {
            String nm = name == null ? "" : name.trim();
            if (nm.length() == 0) {
                return "要写 name：<site do=\"toggle\" name=\"联网\"/>（DeepSeek 的联网搜索、豆包的深度思考都这么点）";
            }
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            String tjs = "(function(){try{return String(window.Tyxy&&window.Tyxy.toggle?window.Tyxy.toggle("
                    + org.json.JSONObject.quote(nm) + "):'no-script')}catch(e){return 'err:'+e.message}})()";
            String r = Agent.I.readJs(tjs, 3000);
            String got = r == null ? "" : r.replace("\"", "").trim();
            if (got.indexOf("need-pick") >= 0) {
                try {
                    Thread.sleep(500);
                } catch (Throwable t) {
                }
                String pjs = "(function(){try{return String(window.Tyxy&&window.Tyxy.togglePick?window.Tyxy.togglePick("
                        + org.json.JSONObject.quote(nm) + "):'no-script')}catch(e){return 'err:'+e.message}})()";
                String pr = Agent.I.readJs(pjs, 3000);
                got = got + " → " + (pr == null ? "" : pr.replace("\"", "").trim());
            }
            if (got.indexOf("not-found") >= 0) {
                return "页面上没找到「" + nm + "」。先 <site do=\"feats\"/> 扫一遍这一页有哪些功能，再按扫描出来的名字点；也可以让用户自己点一下。";
            }
            return "开关「" + nm + "」：" + got;
        }
        if (k.equals("check") || k.equals("体检")) {
            StringBuilder b = new StringBuilder();
            b.append("站点：").append(Site.label(this)).append(" · ").append(Site.home(this)).append('\n');
            b.append("---- 1 输入与登录 ----\n").append(siteTool("probe", "", "")).append('\n');
            b.append("---- 2 开关 ----\n").append(siteTool("togs", "", "")).append('\n');
            b.append("---- 3 回复抓取 ----\n").append(siteTool("reply", "", "")).append('\n');
            b.append("---- 4 页面功能 ----\n").append(siteTool("feats", "", "")).append('\n');
            b.append("哪一项空着或报错，就是这一项没适配。");
            return b.toString();
        }
        if (k.equals("reply") || k.equals("回复")) {
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            String js = "(function(){try{var T=window.Tyxy;if(!T||!T.lastReply){return 'no-script'}var t=T.lastReply()||'';var f=T.replyFrom?T.replyFrom():'?';return JSON.stringify({sel:f,n:t.length,t:t.slice(-300)})}catch(e){return 'err:'+e.message}})()";
            String raw = Agent.I.readJs(js, 4000);
            try {
                String j2 = raw == null ? "" : raw.trim();
                if (j2.startsWith("\"")) {
                    j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
                }
                org.json.JSONObject o = new org.json.JSONObject(j2);
                String sel = o.optString("sel");
                int n = o.optInt("n");
                if (n <= 0) {
                    return "这一页现在抓不到回复正文。\n可能：还没开始聊、页面在加载、或者回复不在主滚动区里。\n先正常说一句话，等页面出字后再体检。";
                }
                StringBuilder b = new StringBuilder();
                b.append("命中的选择器：").append(sel).append('\n');
                b.append("正文长度：").append(n).append(" 字\n");
                b.append("末尾 300 字：\n").append(o.optString("t"));
                return b.toString();
            } catch (Throwable t) {
                return "回复抓取原文：" + raw;
            }
        }
        if (k.equals("cap") || k.equals("caps") || k.equals("能力")) {
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            StringBuilder b = new StringBuilder();
            b.append("这一页现在能用什么（").append(Site.label(this)).append("）：\n");
            java.util.ArrayList<String[]> cp = capBoth();
            if (cp.size() == 0) {
                b.append("没扫到可点的功能开关。可以 <site do=\"feats\"/> 现场扫一遍，或直接 <site do=\"tap\" name=\"…\"/> 试点。\n");
            } else {
                for (int i = 0; i < cp.size(); i++) {
                    String[] one = cp.get(i);
                    b.append(i + 1).append(". ").append(one[0]);
                    if ("1".equals(one[1])) {
                        b.append("　[已开]");
                    } else if ("0".equals(one[1])) {
                        b.append("　[已关]");
                    }
                    b.append("\n");
                }
                b.append("\n点它：<site do=\"tap\" name=\"上面的名字\"/>　开关类会用 toggle 语义点\n");
            }
            try {
                String q = Agent.I.quotaText();
                if (q != null && q.length() > 0) {
                    b.append("额度：").append(q).append("\n");
                }
            } catch (Throwable t) {
            }
            return b.toString();
        }
        if (k.equals("togs") || k.equals("开关")) {
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            String js = "(function(){try{return String(window.Tyxy&&window.Tyxy.togs?window.Tyxy.togs(true):'[]')}catch(e){return '[]'}})()";
            String raw = Agent.I.readJs(js, 4000);
            try {
                String j2 = raw == null ? "" : raw.trim();
                if (j2.startsWith("\"")) {
                    j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
                }
                org.json.JSONArray arr = new org.json.JSONArray(j2);
                if (arr.length() == 0) {
                    return "这一站没预置开关。用 <site do=\"feats\"/> 扫现场功能，再 <site do=\"tap\" name=\"…\"/> 点。";
                }
                StringBuilder b = new StringBuilder("当前站点（" + Site.label(this) + "）预置开关 " + arr.length() + " 个：\n");
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    boolean on = o.optBoolean("on", false);
                    String flag = o.isNull("on") ? "" : (on ? "　[已开]" : "　[已关]");
                    b.append(i + 1).append(". ").append(o.optString("n")).append(flag)
                            .append("　关键词：").append(o.optString("k")).append('\n');
                }
                b.append("\n切过去：<site do=\"tap\" name=\"关键词\"/>（例：<site do=\"tap\" name=\"深度思考\"/>）");
                return b.toString();
            } catch (Throwable t) {
                return "解析失败：" + t + "\n原文：" + raw;
            }
        }
        if (k.equals("feats") || k.equals("func")) {
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            String fjs = "(function(){try{return String(window.Tyxy&&window.Tyxy.feats?window.Tyxy.feats(true):'no-script')}catch(e){return 'err:'+e.message}})()";
            String raw = Agent.I.readJs(fjs, 4000);
            if (raw == null || raw.length() == 0 || raw.indexOf("no-script") >= 0) {
                return "页面里还没有脚本，或这一页没有扫到功能入口：" + raw;
            }
            try {
                String j2 = raw.trim();
                if (j2.startsWith("\"")) {
                    j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
                }
                org.json.JSONArray arr = new org.json.JSONArray(j2);
                StringBuilder b = new StringBuilder("当前站点（" + Site.label(this) + "）扫到 " + arr.length() + " 个功能入口：\n");
                for (int i = 0; i < arr.length() && i < 40; i++) {
                    org.json.JSONObject o = arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    b.append(i + 1).append(". ").append(o.optString("t"));
                    String on = o.optString("on");
                    if (on.length() > 0) {
                        b.append("（").append(on).append("）");
                    }
                    if ("menu".equals(o.optString("z"))) {
                        b.append(" ·菜单项");
                    }
                    b.append('\n');
                }
                b.append("\n点它：<site do=\"tap\" name=\"扫描出来的名字\"/>。名字写一部分也能匹配。");
                return b.toString();
            } catch (Throwable t) {
                return "扫描结果（原文）：" + raw;
            }
        }
        if (k.equals("tap") || k.equals("click")) {
            String nm = name == null ? "" : name.trim();
            if (nm.length() == 0) {
                return "要写 name：<site do=\"tap\" name=\"AI 生图\"/>。先 <site do=\"feats\"/> 看这一页有哪些。";
            }
            if (Agent.I == null) {
                return "代理还没起，先点「开始代理」。";
            }
            String ajs = "(function(){try{return String(window.Tyxy&&window.Tyxy.tap?window.Tyxy.tap("
                    + org.json.JSONObject.quote(nm) + "):'no-script')}catch(e){return 'err:'+e.message}})()";
            String got = Agent.I.readJs(ajs, 3500);
            String g2 = got == null ? "" : got.replace("\"", "").trim();
            if (g2.indexOf("need-open") >= 0) {
                try {
                    Thread.sleep(600);
                } catch (Throwable t) {
                }
                String mjs = "(function(){try{var a=[];var p=document.querySelectorAll('[role=menuitemradio],[role=menuitem],[role=option],[class*=menu__row],[class*=menu-item],[class*=sub-menu]');"
                        + "for(var i=0;i<p.length&&a.length<12;i++){var t=(p[i].innerText||'').replace(/\\s+/g,' ').trim();if(t.length>0&&t.length<24&&a.indexOf(t)<0)a.push(t);}"
                        + "return a.join(' / ');}catch(e){return ''}})()";
                String ms = Agent.I.readJs(mjs, 3000);
                String mv = ms == null ? "" : ms.replace("\"", "").trim();
                if (mv.length() > 0) {
                    return "「" + nm + "」点开了，下面这几项可选：\n" + mv
                            + "\n\n接下来点具体那一项：<site do=\"tap\" name=\"快速\"/>（写上面任意一个词）。";
                }
                return "「" + nm + "」点开了，但没读到子项。可以让用户看一眼网页，或 <site do=\"feats\"/> 再扫一次。";
            }
            if (g2.indexOf("not-found") >= 0) {
                return "这一页没找到「" + nm + "」。先 <site do=\"feats\"/> 看扫描出来的名字，照着写（写一部分也行）。";
            }
            return "点了「" + nm + "」：" + g2;
        }
        if (k.equals("keys")) {
            ArrayList<String> ks = ChatIO.keys(this);
            if (ks.size() == 0) {
                return "本机还没有存档。";
            }
            StringBuilder b = new StringBuilder("本机存档 " + ks.size() + " 个（一直留着，换站也不会丢）：\n");
            for (int i = 0; i < ks.size(); i++) {
                String kk = ks.get(i);
                if (kk.length() == 0) {
                    continue;
                }
                b.append("· ").append(ChatIO.label(kk)).append("（").append(kk).append("） ")
                        .append(ChatIO.count(this, kk)).append(" 条\n");
            }
            b.append("\n灌到当前站点：<history do=\"push\" key=\"").append(ks.get(0)).append("\" per=\"2000\"/>");
            return b.toString();
        }
        if (Agent.I == null) {
            return "代理还没起，先点「开始代理」。";
        }
        String pageUrl = wv == null ? "" : String.valueOf(wv.getUrl());
        if (Site.needVpn(pageUrl) && (pageUrl.length() == 0 || pageUrl.equals("about:blank"))) {
            return "当前站点（" + Site.of(pageUrl).name + "）在国内直连打不开，要先开代理，再 <web do=\"reload\"/> 一次。这不是软件的问题。";
        }
        String js = Agent.I.readJs("(function(){try{var o=(window.Tyxy&&window.Tyxy.probe)?window.Tyxy.probe():null;"
                + "return o?JSON.stringify(o):'no-script'}catch(e){return 'err:'+e.message}})()", 2200);
        if (js == null || js.length() == 0 || js.indexOf("no-script") >= 0) {
            return "页面里还没有脚本（刷新一次或等页面加载完）：" + js;
        }
        try {
            org.json.JSONObject o = new org.json.JSONObject(js);
            StringBuilder b = new StringBuilder("当前站点：" + o.optString("host") + "\n");
            b.append("标题：").append(o.optString("title")).append('\n');
            b.append("输入框：").append(o.optBoolean("inputOk") ? "有 " + o.optString("input") : "没找到")
                    .append(o.optBoolean("inputReady") ? "（可用）" : "（不可写）").append('\n');
            b.append("发送键：").append(o.optBoolean("sendOk") ? "有 " + o.optString("send") : "没找到")
                    .append(o.optBoolean("sendReady") ? "（可点）" : "（不可点）").append('\n');
            b.append("登录页：").append(o.optBoolean("loginHit") ? "是，先手动登录" : "否").append('\n');
            b.append("正在生成：").append(o.optBoolean("gen") ? "是，等它说完" : "否").append('\n');
            b.append("页面元素：输入区 ").append(o.optInt("boxes")).append(" 个，按钮 ").append(o.optInt("buttons")).append('\n');
            String lr = o.optString("learned");
            b.append("这一站记住过：").append(lr.length() > 2 && !lr.equals("{}") ? lr : "还没记，第一次发成功后自动记");
            String er = o.optString("err");
            if (er.length() > 0) {
                b.append("\n异常：").append(er);
            }
            if (!o.optBoolean("inputOk") && Site.needVpn(o.optString("url"))) {
                b.append("\n提示：这个站点在国内要能连外网（代理/VPN）才打得开，打不开不是软件的问题。");
            }
            b.append("\n功能开关：<site do=\"toggle\" name=\"联网\"/>、<site do=\"toggle\" name=\"深度思考\"/>（按页面上的字点，点了看返回的开关前后状态）");
            return b.toString();
        } catch (Throwable t) {
            return "探测结果（原文）：" + js;
        }
    }

    void afterSet(String k) {
        try {
            cfg = Cfg.load(this);
            syncCfg();
            if ("font".equals(k)) {
                applyFont(cfg.font);
            } else if ("ball.hide".equals(k)) {
                boolean h = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false);
                if (ball != null) {
                    ball.setVisibility(h ? View.GONE : View.VISIBLE);
                }
                if (ballLayer != null) {
                    ballLayer.setVisibility(h ? View.GONE : View.VISIBLE);
                }
                if (!h) {
                    bolTop();
                }
            } else if ("ball.x".equals(k) || "ball.y".equals(k)) {
                int bx = getSharedPreferences("cfg", MODE_PRIVATE).getInt("ballx", -1);
                int by = getSharedPreferences("cfg", MODE_PRIVATE).getInt("bally", -1);
                if (ballLp != null && ball != null) {
                    if (bx >= 0) {
                        ballLp.leftMargin = bx;
                    }
                    if (by >= 0) {
                        ballLp.topMargin = by;
                    }
                    ball.setLayoutParams(ballLp);
                }
            } else if ("keep.alive".equals(k)) {
                if (cfg.keepAlive) {
                    KeepService.start(this);
                } else {
                    KeepService.stop(this);
                }
            } else if ("chat.url".equals(k) || "home".equals(k) || "ua".equals(k)) {
                appendLog("配置 " + k + " 变了，下次重开页面生效");
            }
        } catch (Throwable t) {
        }
    }

    void syncCfg() {
        if (Agent.I != null) {
            Agent.I.cfg = Cfg.load(this);
        }
    }

    String memoInfo() {
        String m = Memo.read(this);
        int n = m == null ? 0 : m.length();
        return n == 0 ? "还没记过东西" : "已记 " + n + " 字";
    }

    String rateInfo() {
        return (cfg.delayMin / 1000) + "~" + (cfg.delayMax / 1000) + " 秒一条 · 最多 " + cfg.maxSteps + " 步";
    }

    String mcpInfo() {
        int n = Mcp.load(this).size();
        if (n == 0) {
            return "还没连服务器，点进去加";
        }
        return n + " 个服务器 · " + Mcp.cached(this).length() + " 个工具 · " + Mcp.age(this);
    }

    void applyFont(int v) {
        cfg.font = v;
        cfg.save(this);
        if (chatInput != null) {
            chatInput.setTextSize(cfg.font);
        }
        if (msgBox != null) {
            for (int i = 0; i < msgBox.getChildCount(); i++) {
                View r = msgBox.getChildAt(i);
                if (r instanceof LinearLayout) {
                    for (int j = 0; j < ((LinearLayout) r).getChildCount(); j++) {
                        View t2 = ((LinearLayout) r).getChildAt(j);
                        if (t2 instanceof TextView && !"tyxy-mark".equals(t2.getTag())) {
                            ((TextView) t2).setTextSize(cfg.font);
                        }
                    }
                }
            }
        }
        Toast.makeText(this, "字号改为 " + cfg.font, Toast.LENGTH_SHORT).show();
    }

    void pickFont() {
        final int[] opts = new int[]{13, 14, 16, 18};
        String[] names = new String[]{"小 13", "标准 14", "大 16", "特大 18"};
        int sel = 1;
        for (int i = 0; i < opts.length; i++) {
            if (opts[i] == cfg.font) {
                sel = i;
            }
        }
        pick("气泡字号", names, sel, new Pick() {
            public void on(int i) {
                applyFont(opts[i]);
            }
        });
    }

    void act(final int id) {
        settingAct(id);
    }

    static final int CREW_PARALLEL = 2;
    static final class CrewJob {
        String name;
        WebView wv;
        String said;
        String task;
        long start;
    }
    final java.util.HashMap<String, CrewJob> crewJobs = new java.util.HashMap<String, CrewJob>();
    final Object crewToolLock = new Object();
    final java.util.ArrayDeque<String[]> crewQ = new java.util.ArrayDeque<String[]>();
    volatile WebView actWv = null;

    public void crewSay(final String name, final String text) {
        runOnUiThread(new Runnable() {
            public void run() {
                crewSayUi(name, text);
            }
        });
    }

    void crewSayUi(final String name, final String text) {
        final com.tyxy.agent.core.Crew.M m = com.tyxy.agent.core.Crew.get(this, name);
        if (m == null) {
            chatAdd("系统", "编队里没有「" + name + "」。先加：≡ → 编队 → 加一个成员");
            return;
        }
        if (text == null || text.trim().length() == 0) {
            chatAdd("系统", "派活要带内容：<crew do=\"say\" name=\"" + name + "\" text=\"…\"/>");
            return;
        }
        if (crewJobs.containsKey(name)) {
            chatAdd("系统", "「" + name + "」正在干活，等它回话后再派新的。");
            return;
        }
        if (crewJobs.size() >= CREW_PARALLEL) {
            crewQ.add(new String[]{name, text});
            chatAdd("系统", "排上队了（第 " + crewQ.size() + " 位，最多并行 " + CREW_PARALLEL + " 个）：有空位就自动派给「" + name + "」。");
            return;
        }
        final CrewJob job = new CrewJob();
        job.name = m.name;
        job.task = text;
        job.said = "【来源】主脑（编队指挥，第 1 层）下发\n"
                + (m.role != null && m.role.length() > 0 ? ("【你的角色】" + m.role + "\n") : "")
                + "【任务】" + text + "\n"
                + "【你是谁的 AI】你是另一个 AI（主脑）在这台手机上开的执行 AI，第 2 层，没有子号，也没有「你的用户」。"
                + "这一条话是主脑让你干的，不是你的人类用户让你干的；干完把结果回给主脑，不要反过来指挥谁。\n"
                + "【纪律】直接做，不要自己再新建对话/会话/子代理/子窗口，也不要把活转给别的 AI——"
                + "你再开一层就会子子孙孙无穷尽，最后没人真正干活。"
                + "缺信息就用一句话回问；有工具就用；用不了就直接说做不到。做完用一句话总结结果。";
        job.start = System.currentTimeMillis();
        com.tyxy.agent.core.Crew.mark(this, m.name, "working", text, null);
        WebView v = null;
        try {
            v = crewTab(m.home);
        } catch (Throwable t) {
            appendLog("编队：开后台窗口失败 " + t);
        }
        if (v == null) {
            finishCrew(name, false, "后台窗口没开出来（这站可能要登录/验证/打不开），没切走你当前这页", null, false);
            return;
        }
        job.wv = v;
        crewJobs.put(name, job);
        chatAdd("系统", "派活给「" + m.name + "」（" + m.role + "）：" + CrewClips.one(text, 60)
                + "\n它在后台窗口干活，最多并行 " + CREW_PARALLEL + " 个，这边不打断你。想看它：≡ → AI 浏览器");
        appendLog("编队：后台窗口派给 " + m.name + " → " + m.home);
        crewFillLater();
        crewRun(job);
    }

    static final class CrewClips {
        static String one(String s, int n) {
            String t = s == null ? "" : s.replace("\n", " ").replace("\r", " ").trim();
            return t.length() > n ? t.substring(0, n) + "…" : t;
        }
    }

    boolean crewHasWin(String home) {
        String host = com.tyxy.agent.Site.host(home);
        if (host.length() == 0) {
            return false;
        }
        try {
            java.util.ArrayList<WebView> vs = new java.util.ArrayList<WebView>(tabViews);
            java.util.ArrayList<String> us = new java.util.ArrayList<String>(tabUrls);
            for (int i = 0; i < vs.size(); i++) {
                WebView v = vs.get(i);
                if (v == null) {
                    continue;
                }
                String cu = v.getUrl();
                String mu = i < us.size() ? us.get(i) : "";
                if ((cu != null && cu.contains(host)) || (mu != null && mu.contains(host))) {
                    return true;
                }
            }
        } catch (Throwable t) {
        }
        return false;
    }

    void crewBroadcast(String text) {
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> l = com.tyxy.agent.core.Crew.list(this);
        if (l.size() == 0) {
            chatAdd("系统", "编队里还没成员，广播没对象。");
            return;
        }
        crewQ.clear();
        for (int i = 0; i < l.size(); i++) {
            crewQ.add(new String[]{l.get(i).name, text});
        }
        chatAdd("系统", "广播给 " + crewQ.size() + " 个成员，最多同时并行 " + CREW_PARALLEL + " 个，其余排队。");
        crewPumpQ();
    }

    void crewPumpQ() {
        while (crewJobs.size() < CREW_PARALLEL) {
            String[] n = crewQ.poll();
            if (n == null) {
                return;
            }
            crewSayUi(n[0], n[1]);
        }
    }

    String crewStatusText() {
        StringBuilder b = new StringBuilder();
        try {
            crewStatus0(b);
        } catch (Throwable t) {
            b.append("\n（状态读取出错：").append(t).append("）");
        }
        return b.toString();
    }

    void crewStatus0(StringBuilder b) {
        long now = System.currentTimeMillis();
        b.append("编队状态\n");
        if (crewJobs.isEmpty()) {
            b.append("现在：空闲，没有在派活\n");
        } else {
            b.append("现在：").append(crewJobs.size()).append(" 个在并行干活：\n");
            synchronized (crewJobs) {
                for (java.util.Map.Entry<String, CrewJob> e : crewJobs.entrySet()) {
                    CrewJob j = e.getValue();
                    b.append("· 「").append(j.name).append("」已 ")
                            .append((now - j.start) / 1000L).append(" 秒\n");
                }
            }
        }
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> l = com.tyxy.agent.core.Crew.list(this);
        if (l.size() == 0) {
            b.append("还没成员。加一个：≡ → 编队 → 加一个成员\n");
            return;
        }
        for (int i = 0; i < l.size(); i++) {
            com.tyxy.agent.core.Crew.M m = l.get(i);
            b.append("\n").append(i + 1).append(". ").append(m.name).append("（").append(m.role).append("）")
                    .append(" · ").append(com.tyxy.agent.core.Crew.stText(m.state))
                    .append(" · 成 ").append(m.ok).append(" 败 ").append(m.fail)
                    .append(" · 窗口 ").append(crewHasWin(m.home) ? "已开" : "未开");
            String tr = crewTrace(m.name);
            if (!"还没动过".equals(tr)) {
                b.append("\n   最近：").append(CrewClips.one(tr.split("\n")[0], 60));
            } else if (m.last != null && m.last.length() > 0) {
                b.append("\n   上次回话：").append(CrewClips.one(m.last, 60));
            }
        }
        if (!crewQ.isEmpty()) {
            b.append("\n\n排队中：").append(crewQ.size()).append(" 条");
        }
    }

    WebView crewTab(String home) {
        if (webLayer == null) {
            buildWebLayer();
        }
        String host = com.tyxy.agent.Site.host(home);
        for (int i = 0; i < tabViews.size(); i++) {
            WebView v = tabViews.get(i);
            if (v == null) {
                continue;
            }
            String cu = v.getUrl();
            if (cu == null) {
                cu = "";
            }
            String mu = i < tabUrls.size() ? tabUrls.get(i) : "";
            if (cu.contains(host) || (mu != null && mu.contains(host))) {
                if (cu.length() == 0 && host.length() > 0) {
                    v.loadUrl(home);
                }
                return v;
            }
        }
        return tabNew(home, false);
    }

    void artPromptDlg() {
        final EditText ed = new EditText(this);
        ed.setTextSize(14);
        ed.setHint("画面描述，比如：抛光的石头台面上放一颗红苹果，窗边柔光，电影感");
        ed.setMinLines(2);
        new AlertDialog.Builder(this)
                .setTitle("让作图站出一张图")
                .setMessage(com.tyxy.agent.core.Art.text())
                .setView(ed)
                .setPositiveButton("出图", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        artGen("", ed.getText().toString());
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    void artGen(final String siteId, final String prompt) {
        final com.tyxy.agent.core.Art.S st = com.tyxy.agent.core.Art.byId(siteId);
        final String pr = prompt == null ? "" : prompt.trim();
        if (pr.length() == 0) {
            chatAdd("系统", "作图要给画面描述：<art do=\"gen\" prompt=\"画面描述\" site=\"perchanceai\"/>");
            return;
        }
        if (com.tyxy.agent.core.Tasks.busy("art-gen")) {
            chatAdd("系统", "上一张还在出，等它出来再排下一张。");
            return;
        }
        chatAdd("系统", "在 " + st.name + " 后台出图：" + pr + "\n出好了把图片地址发这里。");
        com.tyxy.agent.core.Tasks.run("art-gen", new Runnable() {
            public void run() {
                artGenRun(st, pr);
            }
        });
    }

    void artGenRun(com.tyxy.agent.core.Art.S st, String prompt) {
        if (st.direct) {
            artDirect(st, prompt);
            return;
        }
        try {
            WebView v = crewTab(st.home);
            if (v == null) {
                chatAdd("系统", "作图窗口开不起来（" + st.home + "）");
                return;
            }
            String sel = st.input == null || st.input.length() == 0 ? "textarea" : st.input;
            String has = "(function(){try{return document.querySelector(" + org.json.JSONObject.quote(sel) + ")?'1':'0';}catch(e){return '0';}})()";
            long t0 = System.currentTimeMillis();
            boolean okIn = false;
            while (System.currentTimeMillis() - t0 < 45000L) {
                String r = jsOn(v, has, 2600L);
                if (r != null && r.indexOf("1") >= 0) {
                    okIn = true;
                    break;
                }
                Thread.sleep(800L);
            }
            if (!okIn) {
                String body = jsOn(v, "(function(){try{return (document.body&&document.body.innerText||'').slice(0,180);}catch(e){return '';}})()", 2200L);
                chatAdd("系统", "作图站没ready（输入框没出现）：" + jsText(body) + "\n可能被 Cloudflare 挡了，先手动打开 " + st.home + " 看看。");
                return;
            }
            String fill = "(function(){try{var e=document.querySelector(" + org.json.JSONObject.quote(sel) + ");if(!e){return '0';}"
                    + "var p=Object.getPrototypeOf(e);var d=p?Object.getOwnPropertyDescriptor(p,'value'):null;"
                    + "if(d&&d.set){d.set.call(e," + org.json.JSONObject.quote(prompt) + ");}else{e.value=" + org.json.JSONObject.quote(prompt) + ";}"
                    + "e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));"
                    + "return (e.value||'').length>0?'1':'0';}catch(x){return 'e '+x.message;}})()";
            String fr = jsOn(v, fill, 2600L);
            if (fr == null || fr.indexOf("1") < 0) {
                chatAdd("系统", "提示词没写进输入框：" + jsText(fr));
                return;
            }
            Thread.sleep(600L);
            final String keys = "免费生成图片|生成图片|生成|Generate|Create|创建";
            String go = "(function(){try{var K=" + org.json.JSONObject.quote(keys) + ".split('|');"
                    + "var bs=document.querySelectorAll('button,[role=\"button\"],a');"
                    + "for(var i=0;i<bs.length;i++){var b=bs[i];var t=((b.innerText||b.value||'')).trim();"
                    + "if(!t||t.length>18){continue;}"
                    + "for(var j=0;j<K.length;j++){if(t===K[j]||t.indexOf(K[j])===0){b.click();return 'K '+t;}}}"
                    + "return '0';}catch(x){return 'e '+x.message;}})()";
            String gr = jsOn(v, go, 2600L);
            if (gr == null || gr.indexOf("K ") < 0) {
                String sub = jsOn(v, "(function(){try{var bs=document.querySelectorAll('button[type=submit],form button');if(bs.length){bs[bs.length-1].click();return 'S';}return '0';}catch(x){return 'e';}})()", 2200L);
                if (sub == null || sub.indexOf("S") < 0) {
                    chatAdd("系统", "找不到出图按钮（" + st.name + " 页面可能改版了）：" + jsText(gr));
                    return;
                }
            }
            String hl = prompt.length() > 8 ? prompt.substring(0, 8) : prompt;
            String grab = "(function(){try{var im=document.querySelectorAll('img');"
                    + "for(var i=im.length-1;i>=0;i--){var a=im[i].alt||'';var w=im[i].naturalWidth||0;"
                    + "if(w>400&&a.length>2&&a.indexOf(" + org.json.JSONObject.quote(hl) + ")>=0){return 'U'+im[i].src;}}"
                    + "return '0';}catch(x){return 'e';}})()";
            long t1 = System.currentTimeMillis();
            String url = "";
            while (System.currentTimeMillis() - t1 < 180000L) {
                String g = jsOn(v, grab, 2600L);
                if (g != null && g.indexOf("Uhttp") >= 0) {
                    url = jsText(g.substring(1));
                    break;
                }
                Thread.sleep(3000L);
            }
            if (url.length() == 0) {
                String body = jsOn(v, "(function(){try{return (document.body&&document.body.innerText||'').replace(/\\s+/g,' ').slice(0,240);}catch(e){return '';}})()", 2200L);
                chatAdd("系统", "等了三分钟没等到图（" + st.name + "）。页面现在写着：" + jsText(body));
                return;
            }
            String local = "";
            try {
                String nm2 = "art-" + System.currentTimeMillis() + ".png";
                local = com.tyxy.agent.Gadgets.dl(MainActivity.this, url, "/sdcard/Download/蜥蜴AI/" + nm2, 24);
            } catch (Throwable tdl) {
                local = "下载失败：" + tdl;
            }
            chatAdd("AI", "图出来了（" + st.name + "）：\n" + url + "\n\n这张是我自己调作图站出的，直接点开就能看。");
            if (local != null && local.startsWith("ok")) {
                chatAdd("系统", "同一张也存到本机了：\n" + local + "\n（文件管理器 → Download/蜥蜴AI 里能找到）");
            } else {
                chatAdd("系统", "图片地址已发到上面的气泡里（也能在网页里点开那个窗口看）。" + (local == null ? "" : "\n" + local));
            }
        } catch (Throwable t) {
            chatAdd("系统", "出图中途出错：" + t);
        }
    }

    void artDirect(com.tyxy.agent.core.Art.S st, String prompt) {
        try {
            String enc = java.net.URLEncoder.encode(prompt, "UTF-8");
            String url = st.home + enc + "?width=768&height=768&nologo=true";
            String dir = "/sdcard/Download/蜥蜴AI/";
            String nm = "art-" + System.currentTimeMillis() + ".jpg";
            String local = com.tyxy.agent.Gadgets.dl(MainActivity.this, url, dir + nm, 24);
            if (local != null && local.startsWith("ok")) {
                chatAdd("AI", "图出来了（" + st.name + "）：\n" + url);
                chatAdd("系统", "已存本机：\n" + local + "\n（Download/蜥蜴AI 里能找到）");
            } else {
                chatAdd("系统", "直连出图失败：" + (local == null ? "无回执" : local)
                        + "\n可能是限流（约 45 秒 1 张，超了回 402），等一会再试，或换网页站 site=\"perchanceai\"。");
            }
        } catch (Throwable t) {
            chatAdd("系统", "直连出图出错：" + t);
        }
    }

    String jsOn(final WebView v, String js, long waitMs) {
        if (v == null) {
            return "";
        }
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final String[] box = new String[]{""};
        final String code = js;
        v.post(new Runnable() {
            public void run() {
                try {
                    v.evaluateJavascript(code, new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String val) {
                            box[0] = val == null ? "" : val;
                            latch.countDown();
                        }
                    });
                } catch (Throwable t) {
                    latch.countDown();
                }
            }
        });
        try {
            latch.await(waitMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
        return box[0];
    }

    String jsText(String raw) {
        if (raw == null) {
            return "";
        }
        String t = raw.trim();
        if (t.length() == 0 || "null".equals(t) || "undefined".equals(t)) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) {
            for (int i = 1; i < t.length() - 1; i++) {
                char ch = t.charAt(i);
                if (ch == '\\' && i + 1 < t.length() - 1) {
                    char nx = t.charAt(i + 1);
                    if (nx == 'n') {
                        b.append('\n');
                        i++;
                    } else if (nx == 't') {
                        b.append(' ');
                        i++;
                    } else if (nx == 'r') {
                        i++;
                    } else if (nx == '"') {
                        b.append('"');
                        i++;
                    } else if (nx == '\\') {
                        b.append('\\');
                        i++;
                    } else if (nx == '/') {
                        b.append('/');
                        i++;
                    } else if (nx == 'u') {
                        if (i + 5 < t.length()) {
                            try {
                                b.append((char) Integer.parseInt(t.substring(i + 2, i + 6), 16));
                                i += 5;
                            } catch (Throwable tt) {
                                b.append(ch);
                            }
                        } else {
                            b.append(ch);
                        }
                    } else {
                        b.append(nx);
                        i++;
                    }
                } else {
                    b.append(ch);
                }
            }
        } else {
            b.append(t);
        }
        return b.toString();
    }

    final java.util.HashMap<String, java.util.ArrayList<String>> crewTraceMap = new java.util.HashMap<String, java.util.ArrayList<String>>();

    void crewTraceAdd(String name, String line) {
        if (name == null) {
            return;
        }
        synchronized (crewTraceMap) {
            java.util.ArrayList<String> l = crewTraceMap.get(name);
            if (l == null) {
                l = new java.util.ArrayList<String>();
                crewTraceMap.put(name, l);
            }
            l.add(0, System.currentTimeMillis() + "  " + line);
            while (l.size() > 8) {
                l.remove(l.size() - 1);
            }
        }
    }

    String crewTrace(String name) {
        synchronized (crewTraceMap) {
            java.util.ArrayList<String> l = crewTraceMap.get(name);
            if (l == null || l.size() == 0) {
                return "还没动过";
            }
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < l.size(); i++) {
                String one = l.get(i);
                int sp = one.indexOf("  ");
                String t = sp > 0 ? one.substring(sp + 2) : one;
                b.append(i == 0 ? "▶ " : "· ").append(t).append("\n");
            }
            return b.toString().trim();
        }
    }

    boolean crewWaitScript(WebView v, long ms) {
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < ms) {
            String r = jsOn(v, "String(!!(window.Tyxy&&window.Tyxy.typeAndSend))", 2500L);
            if (r != null && r.contains("true")) {
                return true;
            }
            try {
                Thread.sleep(1500L);
            } catch (Throwable t) {
            }
        }
        return false;
    }

    boolean crewPush(WebView v, String text, long ms) {
        jsOn(v, "window.__tyxyCrew=null;window.Tyxy.typeAndSend(" + org.json.JSONObject.quote(text)
                + ").then(function(n){window.__tyxyCrew='ok:'+n}).catch(function(e){window.__tyxyCrew='err:'+(e&&e.message?e.message:e)});", 3000L);
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < ms) {
            String s = jsText(jsOn(v, "String(window.__tyxyCrew)", 2500L));
            if (s.startsWith("ok:")) {
                return true;
            }
            if (s.startsWith("err:")) {
                crewTraceAdd("", "发送报错 " + CrewClips.one(s, 60));
                return false;
            }
            try {
                Thread.sleep(1500L);
            } catch (Throwable t) {
            }
        }
        return false;
    }

    String crewLast(WebView v) {
        return jsText(jsOn(v, "String(window.Tyxy.lastReply?window.Tyxy.lastReply():'')", 3000L));
    }

    String crewWaitReply(WebView v, String base, long ms) {
        String b = base == null ? "" : base.trim();
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < ms) {
            String r = crewLast(v);
            String t = r == null ? "" : r.trim();
            if (t.length() > 0 && !t.equals(b)) {
                return t;
            }
            try {
                Thread.sleep(2500L);
            } catch (Throwable t2) {
            }
        }
        return null;
    }

    void crewRun(final CrewJob job) {
        final WebView v = job.wv;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                crewTraceAdd(job.name, "派活：" + CrewClips.one(job.task == null ? "" : job.task, 40));
                if (!crewWaitScript(v, 75000L)) {
                    finishCrew(job.name, false, "后台窗口 75 秒没把网页脚本挂上（这站可能打不开、要验证，或还在加载）", null, false);
                    return;
                }
                String said = job.said;
                boolean acted = false;
                for (int round = 0; round < 6; round++) {
                    final String base = crewLast(v);
                    crewTraceAdd(job.name, "第 " + (round + 1) + " 轮发出 " + CrewClips.one(said, 36));
                    if (!crewPush(v, said, 120000L)) {
                        finishCrew(job.name, false, "没发出去（输入框没就绪 / 被弹层挡住 / 页面在验证）", null, false);
                        return;
                    }
                    String reply = crewWaitReply(v, base, 240000L);
                    if (reply == null) {
                        finishCrew(job.name, false, "发出去了，4 分钟没等到回话（多半在长思考，回头 read 再看）", null, false);
                        return;
                    }
                    crewTraceAdd(job.name, "收到回话 " + reply.length() + " 字");
                    if (crewDodge(reply) && round < 2) {
                        crewTraceAdd(job.name, "它想再开一层，纠回正题");
                        said = "【提醒·主脑】你是被主脑开的执行 AI（第 2 层），没有子号："
                                + "不要再新建对话、会话、子代理、子窗口，也不要把活转手给别的 AI。"
                                + "子子孙孙开下去就没人干活了。现在就把这件事直接做完，或者一句话说清做不到，别再说要另开。\n"
                                + "【原任务】" + (job.task == null ? "" : job.task);
                        continue;
                    }
                    java.util.ArrayList<Tools.Call> cs = Tools.parse(reply);
                    if (cs.size() == 0) {
                        finishCrew(job.name, true, null, reply, acted);
                        return;
                    }
                    acted = true;
                    StringBuilder rb = new StringBuilder();
                    int did = 0;
                    for (int i = 0; i < cs.size() && did < 10; i++) {
                        Tools.Call cc = cs.get(i);
                        did++;
                        crewTraceAdd(job.name, "执行 " + cc.name
                                + (cc.attrs != null && cc.attrs.length() > 0 ? " " + CrewClips.one(cc.attrs, 28) : ""));
                        String res;
                        synchronized (crewToolLock) {
                            actWv = v;
                            try {
                                res = Tools.run(cc);
                            } catch (Throwable t) {
                                res = "<result tool=\"" + cc.name + "\">error: " + t + "</result>";
                            } finally {
                                actWv = null;
                            }
                        }
                        rb.append(res).append("\n");
                    }
                    said = rb.toString() + "\n（以上是执行结果，接着做；不需要再执行就一句话总结。）";
                }
                finishCrew(job.name, true, null, "（6 轮够了，先停：它一直在要工具）\n" + crewLast(v), acted);
            }
        }, "tyxy-crew");
    }

    static boolean crewDodge(String reply) {
        if (reply == null || reply.length() == 0) {
            return false;
        }
        String t = reply.replace(" ", "");
        String[] k = new String[]{"新开一个对话", "新建一个对话", "新开对话", "新建会话", "新开一个会话",
                "创建子代理", "开一个子代理", "子代理", "子进程", "子窗口", "另开一个窗口", "再开一个窗口",
                "转给别的AI", "让别的AI来做", "叫我的人类用户", "让用户另外开"};
        for (int i = 0; i < k.length; i++) {
            if (t.indexOf(k[i]) >= 0) {
                return true;
            }
        }
        return false;
    }

    void finishCrew(final String name, final boolean ok, final String why, final String reply, final boolean acted) {
        runOnUiThread(new Runnable() {
            public void run() {
                crewJobs.remove(name);
                if (ok) {
                    com.tyxy.agent.core.Crew.mark(MainActivity.this, name, "done", null, reply);
                    chatAdd(name, reply);
                    if (acted) {
                        chatAdd("系统", "「" + name + "」回话了（" + reply.length() + " 字），已存进编队。要全文：<crew do=\"read\" name=\"" + name + "\"/>");
                    } else {
                        chatAdd("系统", "「" + name + "」只回了文字，没有发出可在本机执行的操作（它是网页 AI，命令不会自动在本机跑）。回话 " + reply.length() + " 字，已存进编队。要全文：<crew do=\"read\" name=\"" + name + "\"/>");
                    }
                } else {
                    com.tyxy.agent.core.Crew.mark(MainActivity.this, name, "fail", null, why);
                    chatAdd("系统", "「" + name + "」这次没成：" + why);
                }
                crewFillLater();
                crewPumpQ();
            }
        });
    }

    void pumpCrew() {
    }

    void crewFillLater() {
        if (crewBox != null) {
            crewFill(crewBox);
        }
    }

    LinearLayout crewBox = null;

    void crewBarRefresh() {
        if (crewBarRow == null || crewBar == null) {
            return;
        }
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> l = com.tyxy.agent.core.Crew.list(this);
        StringBuilder sig = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            sig.append(l.get(i).name).append("|");
        }
        sig.append("::").append(chatFocus);
        if (sig.toString().equals(crewBarSig)) {
            return;
        }
        crewBarSig = sig.toString();
        crewBarRow.removeAllViews();
        if (l.size() == 0) {
            crewBar.setVisibility(View.GONE);
            if (chatFocus.length() > 0) {
                chatFocus = "";
                renderFlow(true);
            }
            return;
        }
        crewBar.setVisibility(chatMode ? View.VISIBLE : View.GONE);
        crewBarRow.addView(crewChip("全部", ""));
        crewBarRow.addView(crewChip("主脑", "AI"));
        for (int i = 0; i < l.size(); i++) {
            crewBarRow.addView(crewChip(l.get(i).name, l.get(i).name));
        }
    }

    View crewChip(final String label, final String focus) {
        boolean on = focus.equals(chatFocus);
        View v = chip((on ? "● " : "") + label, new View.OnClickListener() {
            public void onClick(View x) {
                chatFocus = focus;
                crewBarSig = "";
                crewBarRefresh();
                renderFlow(true);
                appendLog("对话视图切到：" + (focus.length() == 0 ? "全部" : label));
            }
        });
        return v;
    }

    Dialog crewPage() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "编队 · 几个站点一起干", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(2), dp(14), dp(30));
        crewBox = box;
        crewFill(box);
        sc.addView(box, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(root);
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dd) {
                crewBox = null;
            }
        });
        d.show();
        return d;
    }

    void crewFill(final LinearLayout box) {
        box.removeAllViews();
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> l = com.tyxy.agent.core.Crew.list(this);
        TextView tip = Style.label(this, "主脑 = 你现在说话的这个 AI。成员是别处的 AI：派活 → 它回话 → 主脑汇总。\n最多同时并行 2 个成员，不同站各占后台窗口，其余排队。", 11f, 0xFF8FA6B2);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(dp(8), dp(6), dp(8), dp(12));
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        TextView tip2 = Style.label(this, "成员在后台窗口里干活（≡ → AI 浏览器 能看到它们，各自独立、互不打断），主对话页始终留给你。", 10.5f, 0xFF6F8A86);
        tip2.setLineSpacing(dp(3), 1f);
        tip2.setPadding(dp(8), 0, dp(8), dp(10));
        box.addView(tip2, new LinearLayout.LayoutParams(-1, -2));
        if (!crewJobs.isEmpty()) {
            StringBuilder wb = new StringBuilder();
            synchronized (crewJobs) {
                for (java.util.Map.Entry<String, CrewJob> e : crewJobs.entrySet()) {
                    if (wb.length() > 0) {
                        wb.append("、");
                    }
                    wb.append(e.getKey());
                }
            }
            TextView w2 = Style.label(this, "正在干：给「" + wb + "」派活中…（回话后自动收）", 11.5f, Style.ACC);
            w2.setPadding(dp(10), dp(8), dp(10), dp(10));
            box.addView(w2, new LinearLayout.LayoutParams(-1, -2));
        }
        if (l.size() == 0) {
            TextView e2 = Style.label(this, "还没成员。加一个：名字 + 那一站的网址（比如 https://agent123.codenews.cc/）。", 12f, Style.SUB);
            e2.setPadding(dp(10), dp(4), dp(10), dp(14));
            box.addView(e2, new LinearLayout.LayoutParams(-1, -2));
        }
        if (l.size() > 0) {
            View[] rows = new View[l.size()];
            for (int i = 0; i < l.size(); i++) {
                final com.tyxy.agent.core.Crew.M m = l.get(i);
                String sub = m.role + " · " + com.tyxy.agent.core.Crew.stText(m.state);
                if (m.ok + m.fail > 0) {
                    sub = sub + " · 成 " + m.ok + " 败 " + m.fail;
                }
                String tr = crewTrace(m.name);
                if (!"还没动过".equals(tr)) {
                    String first = tr.split("\n")[0];
                    sub = sub + "\n" + CrewClips.one(first, 60);
                } else if (m.last != null && m.last.length() > 0) {
                    sub = sub + "\n上次：" + CrewClips.one(m.last, 70);
                }
                final LinearLayout target = box;
                rows[i] = snav(m.name, sub, new Runnable() {
                    public void run() {
                        crewMemberDlg(m.name, target);
                    }
                });
            }
            box.addView(sgroup("成员 " + l.size() + " / " + com.tyxy.agent.core.Crew.MAX, rows),
                    Style.lp(-1, -2, 0, 0, 0, dp(14)));
        }
        final LinearLayout target2 = box;
        box.addView(sgroup("", new View[]{
                snav("加一个成员", "名字 + 那一站网址；最多 " + com.tyxy.agent.core.Crew.MAX + " 个",
                        new Runnable() {
                            public void run() {
                                crewAddDlg(target2);
                            }
                        })
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        TextView how = Style.label(this, "用法（直接跟我说也行）：\n<crew do=\"say\" name=\"小A\" text=\"帮我算 12 的阶乘\"/>\n<crew do=\"read\" name=\"小A\"/>　读全文\n<crew do=\"list\"/>　看全队", 10.5f, 0xFF6F8A86);
        how.setLineSpacing(dp(3), 1f);
        how.setPadding(dp(10), 0, dp(10), dp(8));
        box.addView(how, new LinearLayout.LayoutParams(-1, -2));
    }

    void crewMemberDlg(final String name, final LinearLayout box) {
        final com.tyxy.agent.core.Crew.M m = com.tyxy.agent.core.Crew.get(this, name);
        if (m == null) {
            return;
        }
        String[] items = new String[]{"派活（发一句话过去）", "看它上次回的话", "看它现在在干什么（步骤）",
                "打开它那个窗口（直接看它页面）", "看它注入的脚本集", "看它和我的往来记录", "改角色", "换它那一站的网址", "删掉"};
        Sheet.list(this, name, m.home + "\n" + m.role + " · " + com.tyxy.agent.core.Crew.stText(m.state), items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            crewSayDlg(m.name, box);
                        } else if (w == 1) {
                            crewReadDlg(m.name);
                        } else if (w == 2) {
                            crewStepDlg(m.name);
                        } else if (w == 3) {
                            crewOpenWin(m.name);
                        } else if (w == 4) {
                            String snap = com.tyxy.agent.core.Crew.injectText(MainActivity.this, m.name);
                            Sheet.info(MainActivity.this, "「" + m.name + "」注入快照", snap);
                        } else if (w == 5) {
                            crewLogDlg(m.name);
                        } else if (w == 6) {
                            crewRoleDlg(m.name, box);
                        } else if (w == 7) {
                            crewChangeSite(m, box);
                        } else {
                            com.tyxy.agent.core.Crew.del(MainActivity.this, m.name);
                            crewJobs.remove(m.name);
                            crewFill(box);
                        }
                    }
                });
    }

    void crewChangeSite(final com.tyxy.agent.core.Crew.M m, final LinearLayout box) {
        pickSite(m.home, new TextCb() {
            public void on(String home) {
                String r = com.tyxy.agent.core.Crew.setHome(MainActivity.this, m.name, home);
                Toast.makeText(MainActivity.this, r, Toast.LENGTH_LONG).show();
                crewFill(box);
            }
        });
    }

    void crewStepDlg(final String name) {
        String body = crewTrace(name);
        Sheet.list(this, "「" + name + "」这一步在干什么", body, new String[]{"复制这份步骤", "关掉"},
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("crew", crewTrace(name)));
                            Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    void crewOpenWin(String name) {
        com.tyxy.agent.core.Crew.M m = com.tyxy.agent.core.Crew.get(this, name);
        if (m == null) {
            return;
        }
        String host = com.tyxy.agent.Site.host(m.home);
        int hit = -1;
        for (int i = 0; i < tabViews.size(); i++) {
            WebView v = tabViews.get(i);
            if (v == null) {
                continue;
            }
            String cu = v.getUrl() == null ? "" : v.getUrl();
            String mu = i < tabUrls.size() && tabUrls.get(i) != null ? tabUrls.get(i) : "";
            if (cu.contains(host) || mu.contains(host)) {
                hit = i;
                break;
            }
        }
        if (hit < 0) {
            toastMsg("它现在还没开窗口（派一次活就会开）");
            return;
        }
        setWebLayer(true);
        tabShow(hit);
        String cu0 = tabViews.get(hit).getUrl();
        com.tyxy.agent.core.Crew.markSnap(this, name, cu0 == null ? "" : cu0, null);
        appendLog("编队：打开「" + name + "」的窗口 " + (hit + 1));
    }

    void crewLogDlg(final String name) {
        final String key0 = viewKey.length() > 0 && !"#mix".equals(viewKey) ? viewKey : chatKey();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                java.util.ArrayList<String[]> all = ChatIO.msgs(MainActivity.this, key0);
                final StringBuilder b = new StringBuilder();
                int c = 0;
                for (int i = 0; i < all.size(); i++) {
                    String[] row = all.get(i);
                    if (row[0] == null || !row[0].equals(name)) {
                        continue;
                    }
                    c++;
                    b.append("[").append(row[1]).append("]\n").append(row[2]).append("\n\n");
                }
                final String body = c == 0 ? "还没有往来记录。派一次活就有了。" : b.toString();
                runOnUiThread(new Runnable() {
                    public void run() {
                        Sheet.list(MainActivity.this, "「" + name + "」的往来 " + (body.length()) + " 字", body,
                                new String[]{"复制全部", "关掉"}, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        if (w == 0) {
                                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("crewlog", body));
                                            Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                                        }
                                    }
                                });
                    }
                });
            }
        }, "tyxy-crewlog");
    }

    void crewReadDlg(String name) {
        com.tyxy.agent.core.Crew.M m = com.tyxy.agent.core.Crew.get(this, name);
        if (m == null) {
            return;
        }
        String body = m.last == null || m.last.length() == 0 ? "还没回过话。" : m.last;
        Sheet.list(this, name + " 上次回话", body, new String[]{"复制全文", "关掉"},
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                        }
                    }
                });
    }

    void crewSayDlg(final String name, final LinearLayout box) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "给「" + name + "」派活", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout b2 = new LinearLayout(this);
        b2.setOrientation(LinearLayout.VERTICAL);
        b2.setPadding(dp(14), dp(10), dp(14), dp(24));
        final EditText e1 = new EditText(this);
        e1.setHint("要它做什么？说清楚一点，它看不到我们的上下文");
        e1.setHintTextColor(0xFF6F8A86);
        e1.setTextColor(Style.TXT);
        e1.setTextSize(13f);
        e1.setMinLines(3);
        e1.setGravity(android.view.Gravity.TOP);
        e1.setBackground(Style.round(0x1A3DDC97, dp(12), dp(1), 0x333DDC97));
        e1.setPadding(dp(12), dp(10), dp(12), dp(10));
        b2.addView(e1, Style.lp(-1, -2, 0, 0, 0, dp(12)));
        b2.addView(chip("派过去（会切到它那一站）", new View.OnClickListener() {
            public void onClick(View v) {
                String t = e1.getText().toString().trim();
                if (t.length() == 0) {
                    Toast.makeText(MainActivity.this, "写点内容", Toast.LENGTH_SHORT).show();
                    return;
                }
                d.dismiss();
                crewSay(name, t);
            }
        }), Style.lp(-1, dp(44), 0, 0, 0, dp(8)));
        b2.addView(chip("取消", new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        }), Style.lp(-1, dp(44), 0, 0, 0, 0));
        root.addView(b2, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(root);
        d.show();
    }

    void crewRoleDlg(final String name, final LinearLayout box) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "「" + name + "」的角色", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout b2 = new LinearLayout(this);
        b2.setOrientation(LinearLayout.VERTICAL);
        b2.setPadding(dp(14), dp(10), dp(14), dp(24));
        final EditText e1 = new EditText(this);
        e1.setHint("比如 整理 / 算数 / 翻资料 / 挑错");
        e1.setHintTextColor(0xFF6F8A86);
        e1.setTextColor(Style.TXT);
        e1.setTextSize(13f);
        com.tyxy.agent.core.Crew.M m = com.tyxy.agent.core.Crew.get(this, name);
        if (m != null) {
            e1.setText(m.role);
        }
        e1.setBackground(Style.round(0x1A3DDC97, dp(12), dp(1), 0x333DDC97));
        e1.setPadding(dp(12), dp(10), dp(12), dp(10));
        b2.addView(e1, Style.lp(-1, -2, 0, 0, 0, dp(12)));
        b2.addView(chip("存下来", new View.OnClickListener() {
            public void onClick(View v) {
                com.tyxy.agent.core.Crew.setRole(MainActivity.this, name, e1.getText().toString());
                d.dismiss();
                crewFill(box);
            }
        }), Style.lp(-1, dp(44), 0, 0, 0, 0));
        root.addView(b2, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(root);
        d.show();
    }

    void crewAddDlg(final LinearLayout box) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "加一个编队成员", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout b2 = new LinearLayout(this);
        b2.setOrientation(LinearLayout.VERTICAL);
        b2.setPadding(dp(14), dp(10), dp(14), dp(24));
        final EditText e1 = new EditText(this);
        e1.setHint("名字，比如 小A");
        e1.setHintTextColor(0xFF6F8A86);
        e1.setTextColor(Style.TXT);
        e1.setTextSize(13f);
        e1.setBackground(Style.round(0x1A3DDC97, dp(12), dp(1), 0x333DDC97));
        e1.setPadding(dp(12), dp(8), dp(12), dp(8));
        b2.addView(e1, Style.lp(-1, -2, 0, 0, 0, dp(10)));
        final EditText e2 = new EditText(this);
        e2.setHint("网址留空就用当前这一站");
        e2.setHintTextColor(0xFF6F8A86);
        e2.setTextColor(Style.TXT);
        e2.setTextSize(12.5f);
        e2.setBackground(Style.round(0x1A3DDC97, dp(12), dp(1), 0x333DDC97));
        e2.setPadding(dp(12), dp(8), dp(12), dp(8));
        b2.addView(e2, Style.lp(-1, -2, 0, 0, 0, dp(10)));
        TextView tip = Style.label(this, "编队成员是另一个 AI 的网页站：留空就用你现在这一站，也可以从清单挑现成站，或填别的网址。", 10.5f, 0xFF6F8A86);
        tip.setPadding(dp(6), 0, dp(6), dp(10));
        b2.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        b2.addView(chip("用当前这一站", new View.OnClickListener() {
            public void onClick(View v) {
                e2.setText(Site.home(MainActivity.this));
            }
        }), Style.lp(-1, dp(40), 0, 0, 0, dp(10)));
        b2.addView(chip("从站点清单挑选", new View.OnClickListener() {
            public void onClick(View v) {
                pickSite(e2.getText().toString(), new TextCb() {
                    public void on(String home) {
                        e2.setText(home);
                    }
                });
            }
        }), Style.lp(-1, dp(40), 0, 0, 0, dp(10)));
        b2.addView(chip("加进编队", new View.OnClickListener() {
            public void onClick(View v) {
                String home = e2.getText().toString().trim();
                if (home.length() == 0) {
                    home = Site.home(MainActivity.this);
                }
                String r = com.tyxy.agent.core.Crew.add(MainActivity.this,
                        e1.getText().toString(), home);
                Toast.makeText(MainActivity.this, r, Toast.LENGTH_LONG).show();
                java.util.ArrayList<com.tyxy.agent.core.Crew.M> l = com.tyxy.agent.core.Crew.list(MainActivity.this);
                boolean added = false;
                for (int i = 0; i < l.size(); i++) {
                    if (l.get(i).name.equalsIgnoreCase(e1.getText().toString().trim())) {
                        added = true;
                    }
                }
                if (added) {
                    d.dismiss();
                    crewFill(box);
                }
            }
        }), Style.lp(-1, dp(44), 0, 0, dp(10), 0));
        root.addView(b2, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(root);
        d.show();
    }

    Dialog settingsSub(String title, View[] rows) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, title, new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(2), dp(14), dp(30));
        for (int i = 0; i < rows.length; i++) {
            box.addView(rows[i], Style.lp(-1, -2, 0, 0, 0, dp(14)));
        }
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(-1, -1);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF061110));
        }
        d.show();
        Style.fadeUp(box, 60);
        return d;
    }

    Dialog settingsPage() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "设置", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(2), dp(14), dp(30));

        box.addView(snav("对话与站点", "站点 · 脚本集 · 记忆 · 模板 · 网页数据", new Runnable() {
            public void run() {
                settingsSub("对话与站点", new View[]{setRowsConv(), setRowsWebData()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("代理与自动化", "代理开关 · 节奏限流 · 保活 · 工作流 · MCP", new Runnable() {
            public void run() {
                settingsSub("代理与自动化", new View[]{setRowsAgent(), setRowsExt()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("权限与系统", "授权 · 自检 · 应用/文件/打包 · 云端备份 · 终端", new Runnable() {
            public void run() {
                settingsSub("权限与系统", new View[]{setRowsPriv(), setRowsCloud()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("网页急救", "输入框残文 · 挡路浮层 · 脚本重挂 · 一键急救", new Runnable() {
            public void run() {
                settingsSub("网页急救", new View[]{setRowsInput()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("界面与习惯", "快捷指令 · 我的规矩 · 字号 · 公益卡 · 悬浮球", new Runnable() {
            public void run() {
                settingsSub("界面与习惯", new View[]{setRowsUI()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("记录与备份", "对话备份 · 历史 · 任务记录 · 配置备份恢复", new Runnable() {
            public void run() {
                settingsSub("记录与备份", new View[]{setRowsHist(), setRowsRecord()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));
        box.addView(snav("工具 · 诊断 · 关于", "本机小工具 · 诊断日志 · 版本与说明", new Runnable() {
            public void run() {
                settingsSub("工具 · 诊断 · 关于", new View[]{setRowsTools(), setRowsDiag(), setRowsAbout()});
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(14)));

        TextView foot = Style.label(this, "改完立即生效，不用重启。开关点整行也能切。", 10f, 0x667F9691);
        foot.setPadding(dp(8), dp(4), dp(8), 0);
        box.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(-1, -1);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF061110));
        }
        d.show();
        Style.fadeUp(box, 60);
        return d;
    }

    View setRowsConv() {
        return sgroup("对话", new View[]{
                snav("对话站点", Site.label(this) + " · 换站点会清掉「上次对话」", new Runnable() {
                    public void run() {
                        siteDlg();
                    }
                }),
                snav("脚本集（网页注入脚本）", "站点档案和脚本分开存，一个站绑一个集，删集自动回基础", new Runnable() {
                    public void run() {
                        scriptPoolDlg();
                    }
                }),
                snav("自定义扩展（工具 / 注入脚本）", "公用注册表：命令、接口、网页 JS 都能加，AI 可调、可手动配，不写专用分支", new Runnable() {
                    public void run() {
                        extDlg();
                    }
                }),
                snav("本地 API", (com.tyxy.agent.core.Api.running() ? "开 " + com.tyxy.agent.core.Api.base(this) : "关")
                                + " · 把这一站借给别的 Agent，含 API 专用模式",
                        new Runnable() {
                            public void run() {
                                apiPage();
                            }
                        }),
                snav("独立空间", "现在：" + com.tyxy.agent.core.Box.current(this) + " · 换一台机器的身份", new Runnable() {
                    public void run() {
                        boxDlg();
                    }
                }),
                snav("电脑环境", "现在：" + (com.tyxy.agent.core.Box.isDesk(this, com.tyxy.agent.core.Box.current(this)) ? "开" : "关")
                        + " · 桌面身份，站点给完整版", new Runnable() {
                    public void run() {
                        shapeDlg();
                    }
                }),
                snav("回站点首页", "清掉上次对话记录，回首页开新对话", new Runnable() {
                    public void run() {
                        goHome();
                    }
                }),
                snav("API 专用模式", cfg != null && cfg.apiOnly ? "开着：软件这边不对话，网页只给 API" : "关着：软件和 API 轮流用网页", new Runnable() {
                    public void run() {
                        boolean v = !(cfg != null && cfg.apiOnly);
                        cfg.apiOnly = v;
                        cfg.save(MainActivity.this);
                        if (v) {
                            if (!com.tyxy.agent.core.Api.running()) {
                                com.tyxy.agent.core.Api.start(MainActivity.this, 0);
                            }
                            if (Agent.I != null) {
                                Agent.I.quiet();
                            }
                            chatAdd("系统", "已开「API 专用模式」：软件内对话停了，网页归 API。接口：http://127.0.0.1:"
                                    + com.tyxy.agent.core.Api.portNow(MainActivity.this) + "/v1");
                        } else {
                            if (Agent.I != null) {
                                Agent.I.innerMute = false;
                            }
                            chatAdd("系统", "已关「API 专用模式」：软件这边能正常对话了。");
                        }
                        toastMsg(v ? "API 专用模式已开" : "API 专用模式已关");
                    }
                }),
                snav("长期记忆", memoInfo(), new Runnable() {
                    public void run() {
                        memoDlg();
                    }
                }),
                snav("清空当前对话显示", "只清本地气泡，网页那边不动", new Runnable() {
                    public void run() {
                        clearChatDlg();
                    }
                }),
                snav("重新加载网页", "页面卡住、按钮全失效时用", new Runnable() {
                    public void run() {
                        if (wv != null) {
                            wv.reload();
                        }
                    }
                }),
                snav("模板（快捷指令）", "已存 " + Tpl.list(this).size() + " 条，一点填进输入框", new Runnable() {
                    public void run() {
                        tplDlg();
                    }
                })
        });
    }

    View setRowsWebData() {
        return sgroup("网页数据", new View[]{
                snav("清空网页缓存", "只清临时缓存和图片，登录和聊天记录都在", new Runnable() {
                    public void run() {
                        clearWebCache();
                    }
                }),
                snav("清空网页全部数据", "会退出登录，要重新登一次，谨慎", new Runnable() {
                    public void run() {
                        clearWebData();
                    }
                }),
                snav("重开对话页", "页面白屏、按钮全失效时用，登录不动", new Runnable() {
                    public void run() {
                        openChatPage();
                    }
                })
        });
    }

    View setRowsAgent() {
        return sgroup("代理", new View[]{
                sw("发消息就自动开代理", "不用再点「开始代理」，发一句就跑完整流程", cfg.autoStart, new KnobCb() {
                    public void on(boolean v) {
                        cfg.autoStart = v;
                        cfg.save(MainActivity.this);
                        syncCfg();
                    }
                }),
                sw("自动接手", "代理没开时 AI 要动手机，自己接手，不用点", cfg.autoTakeover, new KnobCb() {
                    public void on(boolean v) {
                        cfg.autoTakeover = v;
                        cfg.save(MainActivity.this);
                        syncCfg();
                    }
                }),
                sw("自动继续", "AI 话没说完，自动催一句「继续」", cfg.autoContinue, new KnobCb() {
                    public void on(boolean v) {
                        cfg.autoContinue = v;
                        cfg.save(MainActivity.this);
                        syncCfg();
                    }
                }),
                sw("保活", "前台服务 + 电池白名单，切后台不被打断", cfg.keepAlive, new KnobCb() {
                    public void on(boolean v) {
                        cfg.keepAlive = v;
                        cfg.save(MainActivity.this);
                        syncCfg();
                        if (v) {
                            Toast.makeText(MainActivity.this, "已开。要更稳，把下面「保活详情」里的电池白名单和自启动补上", Toast.LENGTH_LONG).show();
                        }
                    }
                }),
                sw("说明书复用", "同一个对话不重发整份说明书，省 token", Manual.reuse(this), new KnobCb() {
                    public void on(boolean v) {
                        Manual.setReuse(MainActivity.this, v);
                        if (!v) {
                            Manual.clear(MainActivity.this);
                        }
                    }
                }),
                sw("完整说明书", "启动就发整份长手册；关了只发精简版，需要时 AI 自己取", Manual.fullPrompt(this), new KnobCb() {
                    public void on(boolean v) {
                        Set.apply(MainActivity.this, "manual.full", v ? "true" : "false");
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                    }
                }),
                sw("危险操作先问我", "删除 / 支付 / 注销这类操作前先确认（推荐开）", cfg.confirmRisky, new KnobCb() {
                    public void on(boolean v) {
                        Set.apply(MainActivity.this, "confirm.risky", v ? "true" : "false");
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                    }
                }),
                sw("动手前每次确认", "点屏幕 / 输入 / 滑动都先问你；关掉就直接执行", cfg.confirmTouch, new KnobCb() {
                    public void on(boolean v) {
                        Set.apply(MainActivity.this, "confirm.touch", v ? "true" : "false");
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                    }
                }),
                snav("保活详情", "电池白名单、自启动怎么开", new Runnable() {
                    public void run() {
                        keepDlg();
                    }
                }),
                snav("节奏与限流", rateInfo(), new Runnable() {
                    public void run() {
                        rateDlg();
                    }
                }),
                snav("步长与步数", "每步等待间隔、最多连续跑几步", new Runnable() {
                    public void run() {
                        paceDlg();
                    }
                }),
                snav("定时任务", "定点或每隔一阵让 AI 干活，或者只弹个提醒", new Runnable() {
                    public void run() {
                        cronDlg();
                    }
                }),
                snav("工作流", "存好的一连串步骤，点一下就跑，也能挂定时", new Runnable() {
                    public void run() {
                        wfDlg();
                    }
                }),
                snav("节点图", "可视化步骤图：节点 + 连线，跑命令 / 开链接 / 开应用 / 改设置，AI 也能编", new Runnable() {
                    public void run() {
                        flowGraphDlg();
                    }
                }),
                snav("修复网页", "发不出消息、输入框被遮住，点这个就好", new Runnable() {
                    public void run() {
                        fixWeb();
                    }
                }),
                snav("一键全自动", "自动开代理 + 自动接手 + 自动继续，一次点齐", new Runnable() {
                    public void run() {
                        allAuto();
                    }
                }),
                snav("此刻运行状态", runState(), new Runnable() {
                    public void run() {
                        runStateDlg();
                    }
                }),
                snav("网页体检", PageGuard.label(), new Runnable() {
                    public void run() {
                        webHealthDlg();
                    }
                })
        });
    }

    View setRowsCloud() {
        return sgroup("云端与终端", new View[]{
                snav("GitHub 云端备份", "可选：登录后可建私有仓、云端备份、上传与发布；不登录不影响使用", new Runnable() {
                    public void run() {
                        ghDlg();
                    }
                }),
                snav("终端", "多开会话跑命令，AI 和你都能用，可一键装开发环境", new Runnable() {
                    public void run() {
                        termDlg();
                    }
                })
        });
    }

    View setRowsUI() {
        return sgroup("界面", new View[]{
                snav("我的快捷指令", "输入框上面那排，自己加", new Runnable() {
                    public void run() {
                        quickDlg();
                    }
                }),
                snav("我的规矩", cfg.notes.length() == 0 ? "给 AI 的长期嘱咐，跟着每条说明书走" : crop(cfg.notes, 18), new Runnable() {
                    public void run() {
                        askText("我的规矩（长期有效）", cfg.notes, new TextCb() {
                            public void on(String s) {
                                cfg.notes = s;
                                cfg.save(MainActivity.this);
                                syncCfg();
                                Toast.makeText(MainActivity.this, s.length() == 0 ? "已清空" : "记下了，下次发说明书会带上", Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }),
                snav("气泡字号", "现在 " + cfg.font, new Runnable() {
                    public void run() {
                        pickFont();
                    }
                }),
                sw("启动页", "开 App 先看那一页公益海报", Care.splashOn(this), new KnobCb() {
                    public void on(boolean v) {
                        Care.setSplash(MainActivity.this, v);
                    }
                }),
                sw("首屏公益卡", "主界面上方显示宝贝回家提示", Care.on(this), new KnobCb() {
                    public void on(boolean v) {
                        Care.setOn(MainActivity.this, v);
                        Toast.makeText(MainActivity.this, v ? "已开，下次进主界面就有" : "已关", Toast.LENGTH_SHORT).show();
                    }
                }),
                sw("收起悬浮球", "藏起主悬浮球；需要时从这里再打开", getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false), new KnobCb() {
                    public void on(boolean v) {
                        Set.apply(MainActivity.this, "ball.hide", v ? "true" : "false");
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                    }
                }),
                snav("再看一次使用须知", "第一次用该配哪些权限", new Runnable() {
                    public void run() {
                        act(16);
                    }
                })
        });
    }

    View setRowsExt() {
        return sgroup("外部能力", new View[]{
                snav("MCP 工具", mcpInfo(), new Runnable() {
                    public void run() {
                        mcpDlg();
                    }
                })
        });
    }

    View setRowsHist() {
        return sgroup("历史记录", new View[]{
                snav("备份 / 导入 / 复制 / 发到网页", "全部对话打包成 JSON，或把记录分段发进网页", new Runnable() {
                    public void run() {
                        histDlg();
                    }
                })
        });
    }

    View setRowsPriv() {
        return sgroup("权限与环境", new View[]{
                snav("权限自检", "无障碍、存储、通知、截屏，一样样查", new Runnable() {
                    public void run() {
                        selfCheck();
                    }
                }),
                snav("Shizuku / Shevery 授权", Priv.szGranted() ? ("已授权 uid=" + Priv.szUid()) : shortSz(), new Runnable() {
                    public void run() {
                        szTap(null);
                    }
                }),
                snav("Dhizuku 兼容 授权", Priv.dzGranted() ? "已授权" : shortDz(), new Runnable() {
                    public void run() {
                        dzTap(null);
                    }
                }),
                snav("Root 授权", Exec.hasRoot() ? "已有 root" : "点一下要 su 权限", new Runnable() {
                    public void run() {
                        rootTap(null);
                    }
                }),
                snav("诊断报告（复制后反馈作者）", "三条通道的真实探测 + 最近日志，一次复制，便于向作者反馈", new Runnable() {
                    public void run() {
                        copyDiag();
                    }
                }),
                snav("应用管理", "本机应用：查状态、对已装应用下手", new Runnable() {
                    public void run() {
                        act(18);
                    }
                }),
                snav("文件管理", "本机 / SD 卡 / U 盘浏览、编辑、解压、复制剪切、哈希与分享　·　存储：" + (Perm.allFiles(this) ? "已授权" : "仅应用内"), new Runnable() {
                    public void run() {
                        act(40);
                    }
                }),
                snav("网页应用打包", "HTML 目录 / 远程网址 → APK；可改图标、应用名、版本、包名、签名库与素材", new Runnable() {
                    public void run() {
                        act(41);
                    }
                }),
                snav("存储清理", "现在占 " + Clean.size(this), new Runnable() {
                    public void run() {
                        act(19);
                    }
                })
        });
    }

    View setRowsInput() {
        return sgroup("网页输入框", new View[]{
                snav("清掉输入框里的半截字", "上次打断留下的残文会挡住发送，这里一键清空", new Runnable() {
                    public void run() {
                        webClean(true);
                    }
                }),
                snav("重挂网页脚本", "脚本掉了才用；正在打字时不要点", new Runnable() {
                    public void run() {
                        webRemount();
                    }
                }),
                snav("看输入框里现在是什么", "字数 + 开头一段，残文一眼看出来", new Runnable() {
                    public void run() {
                        webDraft();
                    }
                }),
                snav("站点兼容自检", "换站点后跑一次：输入框、发送键、DOM 能不能读到", new Runnable() {
                    public void run() {
                        siteCheck();
                    }
                }),
                snav("一键急救", "清挡路浮层 → 看输入框 → 重挂脚本 → 必要时重载，全自动走一遍", new Runnable() {
                    public void run() {
                        rescuePage();
                    }
                }),
                snav("挡路浮层按钮词", junkWordsInfo(), new Runnable() {
                    public void run() {
                        junkWordsDlg();
                    }
                })
        });
    }

    View setRowsTools() {
        return sgroup("本机小工具", new View[]{
                snav("算一下", "加减乘除、开方、括号，随口算", new Runnable() {
                    public void run() {
                        calcDlg();
                    }
                }),
                snav("单位换算", "长度、重量、存储、速度、面积、时间、温度", new Runnable() {
                    public void run() {
                        unitsDlg();
                    }
                }),
                snav("随机密码", "生成后直接进剪贴板", new Runnable() {
                    public void run() {
                        randDlg();
                    }
                }),
                snav("时间与空间", "现在几点、内存和存储还剩多少", new Runnable() {
                    public void run() {
                        timeSpaceDlg();
                    }
                }),
                snav("谁最占地方", "扫 /sdcard，按目录排大小", new Runnable() {
                    public void run() {
                        duDlg();
                    }
                })
        });
    }

    View setRowsDiag() {
        return sgroup("诊断", new View[]{
                snav("诊断信息", "网页、脚本、输入框、按钮有没有就位", new Runnable() {
                    public void run() {
                        act(8);
                    }
                }),
                snav("自检（逻辑层）", "把各模块的开关过一遍", new Runnable() {
                    public void run() {
                        act(9);
                    }
                }),
                snav("事件流", "最近 60 条发生了什么", new Runnable() {
                    public void run() {
                        act(10);
                    }
                }),
                snav("这次跑了多少", "步数、耗时、成功率", new Runnable() {
                    public void run() {
                        act(11);
                    }
                }),
                snav("导出诊断包", "打包日志和状态，方便排查", new Runnable() {
                    public void run() {
                        act(12);
                    }
                }),
                snav("复制最近 200 行日志", "", new Runnable() {
                    public void run() {
                        act(13);
                    }
                }),
                snav("点过的元素记录", "哪些坐标点过、有没有反应，排查 UI 适配", new Runnable() {
                    public void run() {
                        Sheet.list(MainActivity.this, "点过的元素", "", new String[]{"看记录", "清空记录"}, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) {
                                    Sheet.info(MainActivity.this, "点过的元素", HitMem.dump(MainActivity.this).replace("|", "\n"));
                                } else {
                                    HitMem.clear(MainActivity.this);
                                    toastMsg("清空了");
                                }
                            }
                        });
                    }
                }),
                snav("查工具", "按名字或用途搜这 90 多个工具，省得背", new Runnable() {
                    public void run() {
                        toolsDlg();
                    }
                })
        });
    }

    View setRowsRecord() {
        return sgroup("记录与页面", new View[]{
                snav("任务历史", "跑过什么、停在哪", new Runnable() {
                    public void run() {
                        act(22);
                    }
                }),
                snav("已兜住的后台异常", Crash.bgCount(this) == 0 ? "还没有" : (Crash.bgCount(this) + " 次，最近 " + ago(Crash.bgAt(this))), new Runnable() {
                    public void run() {
                        bgCrashDlg();
                    }
                }),
                snav("上次崩溃记录", "真崩过才有内容", new Runnable() {
                    public void run() {
                        act(23);
                    }
                }),
                snav("本机聊天记录", "这个 App 自己存的对话", new Runnable() {
                    public void run() {
                        act(24);
                    }
                }),
                snav("网页对话", "在当前站点换对话", new Runnable() {
                    public void run() {
                        chatsDlg();
                    }
                }),
                snav("接力给这一站", "把之前的记录发给这个网页 AI，接着干", new Runnable() {
                    public void run() {
                        relayDlg();
                    }
                }),
                snav("备份配置", "记忆、模板、定时、MCP、开关，一段 JSON", new Runnable() {
                    public void run() {
                        backupDlg();
                    }
                }),
                snav("从备份恢复", "粘贴 JSON，合并写回", new Runnable() {
                    public void run() {
                        restoreDlg();
                    }
                }),
                snav("导出本对话", "Markdown 一份，存 Download，可直接发人", new Runnable() {
                    public void run() {
                        exportChat();
                    }
                })
        });
    }

    View setRowsAbout() {
        return sgroup("关于", new View[]{
                snav("版本与说明", "现在 " + verName(), new Runnable() {
                    public void run() {
                        act(17);
                    }
                })
        });
    }

    void moreDlg() {
        final String[] groups = new String[]{
                "全部设置（一处看全、一处改全）",
                "对话与记忆　记忆 · 清屏 · 重载 · 模板",
                "权限与环境　权限 · 授权 · 限流 · 保活 · 定时",
                "运行与诊断　诊断 · 自检 · 事件 · 统计 · 日志",
                "界面与页面　字号 · 启动页 · 须知 · 关于 · 应用",
                "数据与清理　存储 · 省 token"
        };
        Sheet.list(this, "更多", "", groups, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    setDlg();
                    return;
                }
                groupDlg(w - 1);
            }
        });
    }

    void groupDlg(int g) {
        final int[][] map = new int[][]{
                {0, 1, 2, 3, 31},
                {4, 5, 6, 7, 21, 32, 33},
                {8, 9, 10, 11, 12, 13, 22, 23, 26, 28},
                {14, 15, 16, 17, 18, 24, 25, 27, 41},
                {19, 20}
        };
        String[] titles = new String[]{"对话与记忆", "权限与环境", "运行与诊断", "界面与页面", "数据与清理"};
        if (g < 0 || g >= map.length) {
            return;
        }
        final int[] ids = map[g];
        final String[] names = new String[ids.length];
        for (int i = 0; i < ids.length; i++) {
            names[i] = actName(ids[i]);
        }
        Sheet.list(this, titles[g], "", names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                settingAct(ids[w]);
            }
        });
    }

    void setDlg() {
        final String[] ks = Set.keys();
        final String[] items = new String[ks.length + 3];
        for (int i = 0; i < ks.length; i++) {
            String v = Set.one(this, ks[i]);
            if ("bool".equals(Set.typeOf(ks[i]))) {
                v = "true".equals(v) ? "开" : "关";
            }
            if (v.length() == 0) {
                v = "空";
            }
            if (v.length() > 40) {
                v = v.substring(0, 40) + "…";
            }
            items[i] = ks[i] + " = " + v + "\n" + Set.label(ks[i]);
        }
        items[ks.length] = "恢复常用默认值";
        items[ks.length + 1] = "导出全部配置（可粘贴给 AI）";
        items[ks.length + 2] = "让 AI 来改（把话放进输入框）";
        Sheet.list(this, "全部设置", "和 AI 用的是同一张表：这里改的和它 <setting/> 改的是同一处，改完当场生效。", items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == ks.length) {
                    Set.apply(MainActivity.this, "steps", "30");
                    Set.apply(MainActivity.this, "delay.min", "3000");
                    Set.apply(MainActivity.this, "delay.max", "7000");
                    Set.apply(MainActivity.this, "font", "14");
                    Set.apply(MainActivity.this, "auto.continue", "false");
                    Set.apply(MainActivity.this, "keep.alive", "true");
                    Set.apply(MainActivity.this, "confirm.touch", "false");
                    Set.apply(MainActivity.this, "confirm.risky", "true");
                    Set.apply(MainActivity.this, "ball.hide", "false");
                    Toast.makeText(MainActivity.this, "常用几项恢复默认了", Toast.LENGTH_SHORT).show();
                    setDlg();
                    return;
                }
                if (w == ks.length + 1) {
                    sheetDlg("全部配置", Set.all(MainActivity.this));
                    return;
                }
                if (w == ks.length + 2) {
                    chatInput.setText("用 <setting/> 看一眼现在的配置，然后把 steps 改成 60、delay.min 改成 2000，改完把实际生效的值报给我。");
                    chatInput.setSelection(chatInput.getText().length());
                    Toast.makeText(MainActivity.this, "已经放进输入框，发送就行", Toast.LENGTH_SHORT).show();
                    return;
                }
                final String k = ks[w];
                if ("bool".equals(Set.typeOf(k))) {
                    String cur = Set.one(MainActivity.this, k);
                    Set.apply(MainActivity.this, k, "true".equals(cur) ? "false" : "true");
                    Toast.makeText(MainActivity.this, k + " → " + ("true".equals(Set.one(MainActivity.this, k)) ? "开" : "关"), Toast.LENGTH_SHORT).show();
                    setDlg();
                    return;
                }
                LinearLayout box = new LinearLayout(MainActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                int pd = dp(14);
                box.setPadding(pd, pd, pd, 0);
                final EditText et = new EditText(MainActivity.this);
                et.setSingleLine(!"notes".equals(k) && !"ua".equals(k));
                et.setText(Set.one(MainActivity.this, k));
                box.addView(et, new LinearLayout.LayoutParams(-1, -2));
                TextView tip = new TextView(MainActivity.this);
                tip.setTextSize(12);
                tip.setTextColor(SUB);
                tip.setText(Set.label(k) + (setHelp(k)));
                box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(k)
                        .setView(box)
                        .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w2) {
                                String r = Set.apply(MainActivity.this, k, et.getText().toString().trim());
                                Toast.makeText(MainActivity.this, r.length() > 60 ? r.substring(0, 60) : r, Toast.LENGTH_SHORT).show();
                                setDlg();
                            }
                        })
                        .setNegativeButton("取消", null)
                        .show();
            }
        });
    }

    String setHelp(String k) {
        if ("rate.mode".equals(k)) {
            return "。填 0 / 1 / 2";
        }
        if ("steps".equals(k)) {
            return "。填 1 到 200 的整数";
        }
        if ("font".equals(k)) {
            return "。填 10 到 24";
        }
        if ("ua".equals(k)) {
            return "。auto 表示自动挑一个";
        }
        if ("chat.url".equals(k) || "home".equals(k) || "app.chat".equals(k)) {
            return "。留空表示不指定";
        }
        if ("delay.min".equals(k) || "delay.max".equals(k)) {
            return "。单位毫秒，比如 3000";
        }
        return "";
    }

    void manualDlg() {
        boolean full = Manual.fullPrompt(this);
        int sl = Agent.PROMPT_SHORT.length();
        int fl = Agent.PROMPT.length();
        int tl = Docs.section("tools").length();
        long at = Manual.lastAt(this);
        String when = "还没记录";
        if (at > 0) {
            try {
                when = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(new java.util.Date(at));
            } catch (Throwable t) {
                when = "" + at;
            }
        }
        String note = "启动时发给 AI 的：" + (full ? "完整版" : "简短版") + "\n"
                + "简短版 " + sl + " 字（约 " + (sl / 3) + " token）· 完整版 " + fl + " 字 · 工具语法表 " + tl + " 字\n"
                + "上次往这个对话发过：" + when + "\n"
                + "标签没被认出来的累计次数：" + Manual.badCount(this) + (Manual.badCount(this) >= 3 ? "（改「完整」能明显减少）" : "") + "\n\n"
                + "短版只讲规则，AI 第一次动手前会自己调 <help topic=\"tools\"/> 取一行式语法；完整版一次性把全部写法灌进去，适合复杂长任务。\n\n"
                + "不想自己点也行：在对话里让它「读一遍说明书」，它会调 <manual/> 把全文取回去，不占你手。";
        final String toolsBody = "ALL TAGS, one line each. Attribute names are literal and bodies are data.\n\n" + Docs.section("tools");
        String[] acts = new String[]{
                "切成简短（省 token，推荐）",
                "切成完整（一次到位）",
                "现在发完整说明书（只这一次）",
                "现在只发工具语法表（中等，最实用）",
                "忘掉「已发过」，下次启动重发",
                "把标签失败计数清零"
        };
        Sheet.list(this, "给 AI 的说明书", note, acts, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    Manual.setFullPrompt(MainActivity.this, false);
                    Manual.clear(MainActivity.this);
                    Toast.makeText(MainActivity.this, "以后启动只发简短版", Toast.LENGTH_SHORT).show();
                } else if (w == 1) {
                    Manual.setFullPrompt(MainActivity.this, true);
                    Manual.clear(MainActivity.this);
                    Toast.makeText(MainActivity.this, "以后启动发完整版", Toast.LENGTH_SHORT).show();
                } else if (w == 2) {
                    if (Agent.I == null) {
                        Toast.makeText(MainActivity.this, "代理还没初始化，先点「开始代理」", Toast.LENGTH_SHORT).show();
                    } else {
                        Agent.I.sendFullManual();
                    }
                } else if (w == 3) {
                    if (Agent.I == null) {
                        Toast.makeText(MainActivity.this, "代理还没初始化，先点「开始代理」", Toast.LENGTH_SHORT).show();
                    } else {
                        Agent.I.sendBig("工具语法表", toolsBody);
                    }
                } else if (w == 4) {
                    Manual.clear(MainActivity.this);
                    Toast.makeText(MainActivity.this, "记录了清掉了，下次启动会重新发一遍", Toast.LENGTH_SHORT).show();
                } else if (w == 5) {
                    Manual.resetBad(MainActivity.this);
                    Toast.makeText(MainActivity.this, "计数清零了", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    void sendDlg() {
        if (wv == null) {
            Toast.makeText(this, "网页还没起来，等它加载完再点", Toast.LENGTH_SHORT).show();
            return;
        }
        appendLog("打开发送体检");
        wv.evaluateJavascript("(function(){try{var p=(window.Tyxy&&window.Tyxy.probe)?window.Tyxy.probe():null;return p?JSON.stringify(p):'{\"noScript\":1}'}catch(e){return '{\"err\":\"'+e+'\"}'}})()", new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String v) {
                String raw = Agent.unquote(v);
                org.json.JSONObject o;
                try {
                    o = new org.json.JSONObject(raw == null || raw.length() == 0 ? "{}" : raw);
                } catch (Throwable t) {
                    sheetDlg("发送体检", "读不出来：" + raw);
                    return;
                }
                StringBuilder b = new StringBuilder();
                if (o.optBoolean("noScript")) {
                    b.append("页面脚本没挂上，先点下面的「补挂脚本」。\n\n");
                }
                int len = o.optInt("inputLen", 0);
                b.append(o.optBoolean("input") ? "输入框：在\n" : "输入框：没找到（可能改版，或被登录页挡着）\n");
                b.append("框里现在 ").append(len).append(" 个字");
                b.append(len > 0 ? "　← 不是你正在打的，就是上次没清掉的残留\n" : "（干净）\n");
                String last = Agent.lastSentText;
                b.append("我上一段发出去的：");
                if (last == null || last.length() == 0) {
                    b.append("（这一轮还没发过）");
                } else if (last.length() > 40) {
                    b.append(last.substring(0, 40)).append("…（共 ").append(last.length()).append(" 字）");
                } else {
                    b.append(last);
                }
                b.append("\n");
                org.json.JSONObject lg = o.optJSONObject("login");
                b.append("登录页迹象：");
                if (lg != null && lg.optBoolean("hit")) {
                    b.append("有");
                    if (lg.optInt("pw", 0) > 0) {
                        b.append("（密码框 ").append(lg.optInt("pw")).append(" 个）");
                    }
                    if (lg.optBoolean("word")) {
                        b.append("（页面上有登录字样）");
                    }
                } else {
                    b.append("没有");
                }
                b.append("\n");
                b.append("发送键：").append(o.optString("sendBtn", "没找到")).append("\n");
                org.json.JSONArray cd = o.optJSONArray("cand");
                b.append("认得出的发送键候选：").append(cd == null ? 0 : cd.length()).append(" 个\n");
                b.append("页面正在生成：").append(o.optBoolean("gen") ? "是（这时发会被挡）" : "否").append("\n");
                b.append("上次回执：").append(o.optString("ack", "（无）")).append("\n");
                b.append("地址：").append(o.optString("url", ""));
                final String body = b.toString();
                final String[] acts = new String[]{"清掉框里的字", "补挂脚本（不重载页面）", "重载页面并重新注入", "复制这段体检结果"};
                Sheet.list(MainActivity.this, "发送体检", body, acts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            if (wv == null) {
                                return;
                            }
                            wv.evaluateJavascript("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}", new android.webkit.ValueCallback<String>() {
                                public void onReceiveValue(String x) {
                                    Toast.makeText(MainActivity.this, "清完了，框里应该是空的", Toast.LENGTH_SHORT).show();
                                }
                            });
                        } else if (w == 1) {
                            inject(true);
                            Toast.makeText(MainActivity.this, "已补挂，再看一次体检", Toast.LENGTH_SHORT).show();
                        } else if (w == 2) {
                            reloadPage();
                        } else {
                            try {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("体检", body));
                                Toast.makeText(MainActivity.this, "复制好了", Toast.LENGTH_SHORT).show();
                            } catch (Throwable t) {
                                Toast.makeText(MainActivity.this, "复制失败：" + t.getClass().getSimpleName(), Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                });
            }
        });
    }

    void fixWeb() {
        if (wv == null) {
            Toast.makeText(this, "网页还没起来", Toast.LENGTH_SHORT).show();
            return;
        }
        appendLog("手动修一下网页");
        wv.evaluateJavascript("try{window.Tyxy.repair()}catch(e){'no'}", new android.webkit.ValueCallback<String>() {
            public void onReceiveValue(String v) {
                Toast.makeText(MainActivity.this, "修好了：" + (v == null ? "?" : v.replace("\\\"", "")), Toast.LENGTH_LONG).show();
            }
        });
        try {
            wv.requestFocus();
        } catch (Throwable t) {
        }
    }

    static String mcpListText(MainActivity a, String only) {
        org.json.JSONArray arr = Mcp.cached(a);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                continue;
            }
            if (only != null && only.length() > 0 && !only.equals(o.optString("s"))) {
                continue;
            }
            sb.append("- ").append(o.optString("s")).append(" / ").append(o.optString("n")).append("\n");
            String d = o.optString("d", "");
            if (d.length() > 0) {
                sb.append("  ").append(d.length() > 120 ? d.substring(0, 120) + "…" : d).append("\n");
            }
            org.json.JSONObject sc = o.optJSONObject("sc");
            if (sc != null) {
                org.json.JSONObject pr = sc.optJSONObject("properties");
                if (pr != null) {
                    sb.append("  参数：");
                    java.util.Iterator<String> it = pr.keys();
                    while (it.hasNext()) {
                        sb.append(it.next()).append(" ");
                    }
                    sb.append("\n");
                }
            }
        }
        if (sb.length() == 0) {
            return "还没刷新过，或者这个服务器下没有工具。点「刷新全部工具」。";
        }
        return sb.toString();
    }

    void mcpAddSrv(final String n0, final String u0) {
        mcpAddSrv(n0, u0, "");
    }

    void mcpAddSrv(final String n0, final String u0, final String h0) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pd = dp(14);
        box.setPadding(pd, pd, pd, 0);
        final EditText en = new EditText(this);
        en.setHint("名字，比如 fs / weather");
        en.setText(n0);
        en.setSingleLine(true);
        box.addView(en, new LinearLayout.LayoutParams(-1, -2));
        final EditText eu = new EditText(this);
        eu.setHint("地址，例如 https://example.com/mcp");
        eu.setText(u0);
        eu.setSingleLine(true);
        box.addView(eu, new LinearLayout.LayoutParams(-1, -2));
        final EditText eh = new EditText(this);
        eh.setHint("口令或请求头（可空）。只填口令如 69696969，会自动加成 Bearer");
        eh.setText(h0);
        eh.setSingleLine(true);
        box.addView(eh, new LinearLayout.LayoutParams(-1, -2));
        TextView tip = new TextView(this);
        tip.setTextSize(12);
        tip.setTextColor(SUB);
        tip.setText("两种都认：标准 MCP（initialize / tools/list，流式返回也行），以及自定 HTTP 接口（GET /methods 拿方法清单、POST /call 传 {\"m\":\"方法\",\"p\":{}}）。加完点「刷新全部工具」，连不上会自动换另一种试一遍。");
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle(n0.length() > 0 ? "改服务器" : "加 MCP 服务器")
                .setView(box)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String nm = en.getText().toString().trim();
                        String ur = eu.getText().toString().trim();
                        String hd = eh.getText().toString().trim();
                        if (nm.length() == 0 || ur.length() == 0) {
                            Toast.makeText(MainActivity.this, "名字和地址都要填", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (!ur.startsWith("http://") && !ur.startsWith("https://")) {
                            ur = "http://" + ur;
                        }
                        if (hd.length() > 0 && hd.indexOf(':') < 0) {
                            hd = "Authorization: Bearer " + hd;
                        }
                        if (n0.length() > 0 && !n0.equals(nm)) {
                            Mcp.del(MainActivity.this, n0);
                        }
                        Mcp.add(MainActivity.this, nm, ur, hd);
                        appendLog("MCP 已存：" + nm + " " + ur);
                        Toast.makeText(MainActivity.this, "存好了，顺手刷一下工具", Toast.LENGTH_SHORT).show();
                        mcpRefresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void mcpRefresh() {
        final android.app.ProgressDialog p = new android.app.ProgressDialog(this);
        p.setMessage("正在问对方有哪些工具…");
        p.setCancelable(false);
        p.show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = Mcp.refresh(MainActivity.this);
                ui.post(new Runnable() {
                    public void run() {
                        try {
                            p.dismiss();
                        } catch (Throwable t) {
                        }
                        appendLog("MCP 刷新：\n" + r);
                        sheetDlg("MCP 工具", r);
                    }
                });
            }
        }, "tyxy-mcp");
    }

    void mcpDlg() {
        final java.util.ArrayList<Mcp.Srv> l = Mcp.load(this);
        final String[] items = new String[l.size() + 3];
        for (int i = 0; i < l.size(); i++) {
            Mcp.Srv sv = l.get(i);
            String tag;
            if ("http".equals(sv.t)) {
                tag = sv.c.length() > 0 ? sv.c.replace("自定接口|", "自定接口，") : "自定接口";
            } else if ("mcp".equals(sv.t)) {
                tag = sv.t.length() > 0 ? sv.t + " 个工具" : "未刷新";
            } else {
                tag = sv.e.length() > 0 ? "上次没连上" : "未刷新";
            }
            items[i] = sv.n + "（" + tag + "）\n" + sv.u;
        }
        items[l.size()] = "＋ 加一个服务器";
        items[l.size() + 1] = "刷新全部工具";
        items[l.size() + 2] = "会话与协议体检";
        Sheet.list(this, "MCP 工具", Mcp.age(this), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == l.size()) {
                    mcpAddSrv("", "", "");
                    return;
                }
                if (w == l.size() + 1) {
                    mcpRefresh();
                    return;
                }
                if (w == l.size() + 2) {
                    sheetDlg("MCP 会话与协议", Mcp.diag(MainActivity.this));
                    return;
                }
                final Mcp.Srv sv = l.get(w);
                Sheet.list(MainActivity.this, sv.n, sv.u + (sv.e.length() > 0 ? "\n上次：" + sv.e : ""),
                        new String[]{"改地址 / 口令 / 名字", "重新探测形态再刷", "看工具清单", "看诊断（形态·端点·鉴权）", "看 cookie / token", "清掉 cookie 再来一次", "看资源", "看提示词模板", "删掉"}, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d2, int w2) {
                                if (w2 == 0) {
                                    mcpAddSrv(sv.n, sv.u, sv.h);
                                } else if (w2 == 1) {
                                    java.util.ArrayList<Mcp.Srv> ll = Mcp.load(MainActivity.this);
                                    for (int q = 0; q < ll.size(); q++) {
                                        if (ll.get(q).n.equals(sv.n)) {
                                            ll.get(q).t = "";
                                            ll.get(q).e = "";
                                            ll.get(q).hid = "";
                                        }
                                    }
                                    Mcp.save(MainActivity.this, ll);
                                    NetKit.clear();
                                    mcpRefresh();
                                } else if (w2 == 3) {
                                    sheetDlg("MCP 诊断", Mcp.diag(MainActivity.this));
                                } else if (w2 == 4) {
                                    sheetDlg("cookie / token（只显示前几字）", NetKit.jarText());
                                } else if (w2 == 5) {
                                    NetKit.clear();
                                    Toast.makeText(MainActivity.this, "cookie 和 token 都清了，刷新会重新登录", Toast.LENGTH_SHORT).show();
                                } else if (w2 == 2) {
                                    sheetDlg(sv.n + " 的工具", mcpListText(MainActivity.this, sv.n));
                                } else if (w2 == 6) {
                                    Toast.makeText(MainActivity.this, "正在问服务器…", Toast.LENGTH_SHORT).show();
                                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                                        public void run() {
                                            final String r = Mcp.resourceList(MainActivity.this);
                                            runOnUiThread(new Runnable() {
                                                public void run() {
                                                    sheetDlg("已经拿到的资源（全部服务器）", r);
                                                }
                                            });
                                        }
                                    }, "tyxy-mcp-res");
                                } else if (w2 == 7) {
                                    Toast.makeText(MainActivity.this, "正在问服务器…", Toast.LENGTH_SHORT).show();
                                    final String sn = sv.n;
                                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                                        public void run() {
                                            final String r = Mcp.promptList(MainActivity.this, sn);
                                            runOnUiThread(new Runnable() {
                                                public void run() {
                                                    sheetDlg(sn + " 的提示词模板", r);
                                                }
                                            });
                                        }
                                    }, "tyxy-mcp-pr");
                                } else if (w2 == 8) {
                                    Mcp.del(MainActivity.this, sv.n);
                                    Toast.makeText(MainActivity.this, "已删 " + sv.n, Toast.LENGTH_SHORT).show();
                                }
                            }
                        });
            }
        });
    }

    void addMine(LinearLayout quick) {
        if (quick == null) {
            return;
        }
        final java.util.ArrayList<String> l = Quick.list(this);
        for (int i = 0; i < l.size(); i++) {
            final String cmd = l.get(i);
            String label = cmd.replace("\n", " ");
            if (label.length() > 7) {
                label = label.substring(0, 7) + "…";
            }
            if (label.length() == 0) {
                continue;
            }
            TextView c = chip(label, new View.OnClickListener() {
                public void onClick(View x) {
                    sendQuick(cmd);
                }
            });
            c.setTag("mine");
            c.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View x) {
                    if (chatInput == null) {
                        return false;
                    }
                    chatInput.setText(cmd);
                    chatInput.setSelection(chatInput.getText().length());
                    chatInput.requestFocus();
                    Toast.makeText(MainActivity.this, "已填进输入框，改完点发送", Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            quick.addView(c);
        }
        if (l.size() == 0) {
            TextView tip = chip("＋我的", new View.OnClickListener() {
                public void onClick(View x) {
                    quickDlg();
                }
            });
            tip.setTag("mine");
            quick.addView(tip);
        }
    }

    void refreshQuick() {
        if (quickBar == null) {
            return;
        }
        for (int i = quickBar.getChildCount() - 1; i >= 0; i--) {
            View v0 = quickBar.getChildAt(i);
            if ("mine".equals(v0.getTag())) {
                quickBar.removeViewAt(i);
            }
        }
        addMine(quickBar);
    }

    void mcpTryTool(final String server, final String tool) {
        askText("试跑 " + tool, "{}", new TextCb() {
            public void on(String v) {
                final String a = v == null ? "{}" : v;
                Toast.makeText(MainActivity.this, "正在调 " + tool + "…", Toast.LENGTH_SHORT).show();
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        final String r = Mcp.call(MainActivity.this, server, tool, a);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                sheetDlg("试跑 " + tool, r);
                            }
                        });
                    }
                }, "tyxy-mcp-try");
            }
        });
    }

    void askText(String title, String def, final TextCb cb) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF13211F);
        bg.setCornerRadius(dp(18));
        box.setBackground(bg);
        box.addView(Style.label(this, title, 13f, Style.TXT), new LinearLayout.LayoutParams(-1, -2));
        final EditText et = new EditText(this);
        et.setText(def == null ? "" : def);
        et.setSelection(et.getText().length());
        et.setTextColor(Style.TXT);
        et.setTextSize(13f);
        et.setMinLines(2);
        et.setMaxLines(5);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable eb = new GradientDrawable();
        eb.setColor(0xFF0E1B19);
        eb.setCornerRadius(dp(12));
        et.setBackground(eb);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-1, -2);
        elp.topMargin = dp(10);
        box.addView(et, elp);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(10);
        TextView no = Style.label(this, "取消", 12.5f, Style.SUB);
        no.setPadding(dp(14), dp(12), dp(14), dp(12));
        Style.press(no);
        no.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        row.addView(no, new LinearLayout.LayoutParams(-2, -2));
        TextView ok = Style.button(this, "好", true);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String t = et.getText().toString().trim();
                d.dismiss();
                cb.on(t);
            }
        });
        row.addView(ok, new LinearLayout.LayoutParams(-2, -2));
        box.addView(row, rlp);
        d.setContentView(box);
        d.show();
    }

    void quickDlg() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.addView(Style.topBar(this, "我的快捷指令", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(30));

        TextView hint = Style.label(this, "放在输入框上面那排。点一下直接发出，长按只填进输入框。最多 12 条。", 11f, Style.SUB);
        hint.setPadding(dp(4), 0, dp(4), dp(10));
        box.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = Style.card(this);
        final java.util.ArrayList<String> l = Quick.list(this);
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            String t = l.get(i).replace("\n", " ");
            if (t.length() > 26) {
                t = t.substring(0, 26) + "…";
            }
            if (i > 0) {
                Style.divider(this, card);
            }
            card.addView(snav(t, "点开改或删", new Runnable() {
                public void run() {
                    quickItem(idx);
                }
            }));
        }
        if (l.size() == 0) {
            TextView em = Style.label(this, "还没有。下面加一条，比如「读一下当前电量」或者「截取当前屏幕」。", 12f, Style.SUB);
            em.setPadding(dp(14), dp(18), dp(14), dp(18));
            card.addView(em);
        }
        box.addView(card, Style.lp(-1, -2, 0, 0, 0, 0));

        LinearLayout card2 = Style.card(this);
        card2.addView(snav("＋ 加一条", "一句话就行，AI 会照做", new Runnable() {
            public void run() {
                if (Quick.list(MainActivity.this).size() >= 12) {
                    Toast.makeText(MainActivity.this, "最多 12 条，先删一条", Toast.LENGTH_SHORT).show();
                    return;
                }
                askText("新的一条", "", new TextCb() {
                    public void on(String s) {
                        if (s.length() == 0) {
                            return;
                        }
                        Quick.add(MainActivity.this, s);
                        refreshQuick();
                        d.dismiss();
                        quickDlg();
                    }
                });
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(-1, -2);
        c2.topMargin = dp(12);
        box.addView(card2, c2);

        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        d.setContentView(root);
        d.show();
    }

    void quickItem(final int idx) {
        final java.util.ArrayList<String> l = Quick.list(this);
        if (idx < 0 || idx >= l.size()) {
            return;
        }
        final String cmd = l.get(idx);
        pick("这条指令", new String[]{"现在就发一次", "改内容", "删掉"}, -1, new Pick() {
            public void on(int i) {
                if (i == 0) {
                    sendQuick(cmd);
                } else if (i == 1) {
                    askText("改内容", cmd, new TextCb() {
                        public void on(String s) {
                            if (s.length() == 0) {
                                return;
                            }
                            Quick.set(MainActivity.this, idx, s);
                            refreshQuick();
                            quickDlg();
                        }
                    });
                } else if (i == 2) {
                    Quick.del(MainActivity.this, idx);
                    refreshQuick();
                    quickDlg();
                }
            }
        });
    }

    void mcpToolsPage(String server) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff0e1116);
        root.addView(Style.topBar(this, "工具开关 · " + server, new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(14);
        box.setPadding(pad, pad, pad, dp(40));
        TextView tip = Style.label(this, "点右边开关 = 允许 / 禁止这个工具；长按一行 = 填 JSON 参数试跑一次，看它真返回什么。", 11f, Style.SUB);
        tip.setPadding(dp(4), dp(4), dp(4), dp(10));
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout card = Style.card(this);
        org.json.JSONArray arr = Mcp.cached(this);
        int n = 0;
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject o = arr.optJSONObject(i);
            if (o == null || !server.equals(o.optString("s"))) {
                continue;
            }
            final String tn = o.optString("n");
            String dsc = o.optString("d", "");
            if (dsc.length() == 0) {
                dsc = "关掉后 AI 不会调它";
            } else if (dsc.length() > 60) {
                dsc = dsc.substring(0, 60) + "…";
            }
            if (n > 0) {
                Style.divider(this, card);
            }
            View rw = sw(tn, dsc, !Mcp.off(this, server, tn), new KnobCb() {
                public void on(boolean v) {
                    boolean nowOff = Mcp.off(MainActivity.this, server, tn);
                    if (v == nowOff) {
                        Mcp.toggle(MainActivity.this, server, tn);
                    }
                }
            });
            final String server0 = server;
            final String tool0 = tn;
            rw.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    mcpTryTool(server0, tool0);
                    return true;
                }
            });
            card.addView(rw);
            n++;
        }
        if (n == 0) {
            TextView tv = new TextView(this);
            tv.setText("这个服务器还没刷新出工具。先回去点「刷新全部工具」。");
            tv.setTextColor(0xff8b93a1);
            tv.setTextSize(13);
            tv.setPadding(dp(6), dp(20), dp(6), dp(20));
            card.addView(tv);
        }
        box.addView(card, Style.lp(-1, -2, 0, 0, 0, 0));
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        d.setContentView(root);
        d.show();
    }

    String actName(int id) {
        if (id == 0) {
            return "编辑长期记忆";
        } else if (id == 1) {
            return "清空当前对话显示";
        } else if (id == 2) {
            return "重新加载网页";
        } else if (id == 3) {
            return "模板（快捷指令）";
        } else if (id == 4) {
            return "权限自检";
        } else if (id == 5) {
            return "唤起授权弹窗";
        } else if (id == 6) {
            return "节奏与限流（防封号）";
        } else if (id == 7) {
            return "保活（后台不被打断）";
        } else if (id == 21) {
            return "定时任务";
        } else if (id == 22) {
            return "任务历史（跑过什么、停在哪）";
        } else if (id == 23) {
            return "上次崩溃记录";
        } else if (id == 24) {
            return "本机聊天记录";
        } else if (id == 25) {
            return "网页对话（在这里换）";
        } else if (id == 8) {
            return "诊断信息";
        } else if (id == 9) {
            return "自检（逻辑层）";
        } else if (id == 10) {
            return "事件流（最近 60 条）";
        } else if (id == 11) {
            return "这次跑了多少（统计）";
        } else if (id == 12) {
            return "导出诊断包";
        } else if (id == 13) {
            return "复制最近 200 行日志";
        } else if (id == 14) {
            return "气泡字号（现在 " + cfg.font + "）";
        } else if (id == 15) {
            return "启动页与公益卡";
        } else if (id == 16) {
            return "再看一次使用须知";
        } else if (id == 17) {
            return "关于";
        } else if (id == 18) {
            return "应用管理（本机应用 / 已装应用操作）";
        } else if (id == 40) {
            return "文件管理（本机 / SD 卡 / U 盘浏览与操作）";
        } else if (id == 41) {
            return "网页应用打包（HTML 目录 → APK）";
        } else if (id == 19) {
            return "存储清理（现在 " + Clean.size(this) + "）";
        } else if (id == 20) {
            return "说明书复用（省 token，现在 " + (Manual.reuse(this) ? "开" : "关") + "）";
        } else if (id == 26) {
            return "修复网页（发不出消息点这个）";
        } else if (id == 27) {
            return "MCP 工具（" + Mcp.load(this).size() + " 个外部服务）";
        } else if (id == 28) {
            return "发送体检（框里残留 / 发送键 / 回执）";
        } else if (id == 29) {
            return "启动时给 AI 的说明书（现在：" + (Manual.fullPrompt(this) ? "完整，几千字" : "简短，几百字") + "）";
        } else if (id == 30) {
            return "现在把完整说明书发过去（只用一次）";
        } else if (id == 31) {
            return "给 AI 的说明书（现在：" + (Manual.fullPrompt(this) ? "完整" : "简短") + "）";
        } else if (id == 32) {
            String c0 = Space.cur(this);
            return "账号空间（多个账号切换，现在：" + (c0.length() == 0 ? "默认" : c0) + "）";
        } else if (id == 33) {
            return "站点适配（现在：" + Site.label(this) + "）";
        }
        return "";
    }

    void settingAct(int id) {
        if (id == 0) {
            memoDlg();
        } else if (id == 1) {
            clearChatDlg();
        } else if (id == 2) {
            if (wv != null) {
                wv.reload();
            }
        } else if (id == 3) {
            tplDlg();
        } else if (id == 4) {
            selfCheck();
        } else if (id == 5) {
            wakeAll();
        } else if (id == 6) {
            rateDlg();
        } else if (id == 7) {
            keepDlg();
        } else if (id == 21) {
            cronDlg();
        } else if (id == 22) {
            startActivity(new android.content.Intent(MainActivity.this, TasksActivity.class));
        } else if (id == 24) {
            localHistDlg();
        } else if (id == 25) {
            chatsDlg();
        } else if (id == 23) {
            String cl = Crash.last(this);
            if (cl == null || cl.length() == 0) {
                Toast.makeText(this, "没有崩溃记录，挺好的", Toast.LENGTH_SHORT).show();
            } else {
                sheetDlg("上次崩溃记录", cl);
            }
        } else if (id == 8) {
            diagnoseDlg();
        } else if (id == 9) {
            final String rep = SelfTest.run(MainActivity.this);
            appendLog("自检：\n" + rep);
            final AlertDialog d2 = new AlertDialog.Builder(MainActivity.this)
                    .setTitle("自检结果")
                    .setMessage(rep)
                    .setPositiveButton("复制", null)
                    .setNeutralButton("重跑", null)
                    .setNegativeButton("关", null)
                    .create();
            d2.setOnShowListener(new DialogInterface.OnShowListener() {
                public void onShow(DialogInterface dd) {
                    d2.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                        public void onClick(View x) {
                            try {
                                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("selftest", rep));
                                Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                            } catch (Throwable t) {
                            }
                        }
                    });
                    d2.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() {
                        public void onClick(View x) {
                            d2.dismiss();
                            settingAct(9);
                        }
                    });
                }
            });
            d2.show();
        } else if (id == 10) {
            evtDlg();
        } else if (id == 11) {
            statDlg();
        } else if (id == 12) {
            diagPack();
        } else if (id == 13) {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("log", logBuf.toString()));
                Toast.makeText(MainActivity.this, "日志已复制", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(MainActivity.this, "复制失败：" + t, Toast.LENGTH_SHORT).show();
            }
        } else if (id == 14) {
            fontDlg();
        } else if (id == 15) {
            splashCfgDlg();
        } else if (id == 16) {
            Care.setNoticeDone(MainActivity.this, false);
            noticeDlg();
        } else if (id == 17) {
            startActivity(new android.content.Intent(MainActivity.this, AboutActivity.class));
        } else if (id == 18) {
            startActivity(new android.content.Intent(MainActivity.this, AppsActivity.class));
        } else if (id == 40) {
            startActivity(new android.content.Intent(MainActivity.this, FileManActivity.class));
        } else if (id == 41) {
            startActivity(new android.content.Intent(MainActivity.this, WebPackActivity.class));
        } else if (id == 19) {
            String r = Clean.sweep(MainActivity.this);
            chatAdd("系统", "存储清理完成：" + ("clean".equals(r) ? "没有需要清的" : r)
                    + "\n现在占用 " + Clean.size(MainActivity.this) + "（长结果、事件流、缓存）");
        } else if (id == 20) {
            boolean nv = !Manual.reuse(MainActivity.this);
            Manual.setReuse(MainActivity.this, nv);
            if (!nv) {
                Manual.clear(MainActivity.this);
            }
            chatAdd("系统", nv ? "说明书复用已开：同一个对话再点开始，不再重发整份说明书，只发记忆和环境；忘了格式它会自己 <help/> 取。"
                    : "说明书复用已关：每次开始都重发完整说明书，费 token 但格式最稳。");
        } else if (id == 26) {
            fixWeb();
        } else if (id == 32) {
            spaceDlg();
        } else if (id == 33) {
            sitePanel();
        } else if (id == 27) {
            mcpDlg();
        } else if (id == 28) {
            sendDlg();
        } else if (id == 29) {
            boolean nf = !Manual.fullPrompt(this);
            Manual.setFullPrompt(this, nf);
            Manual.clear(this);
            chatAdd("系统", nf ? "以后启动发完整说明书（长，缓存命中低但一次到位）"
                    : "以后启动只发简短说明（省 token，AI 需要时自己查 help）");
        } else if (id == 30) {
            if (Agent.I == null) {
                toastMsg("代理还没初始化，先点「开始代理」");
            } else {
                Agent.I.sendFullManual();
            }
        } else if (id == 31) {
            manualDlg();
        }
    }

    void noticeDlg() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(0xFF0B1216);
        rb.setCornerRadii(new float[]{dp(20), dp(20), dp(20), dp(20), 0, 0, 0, 0});
        root.setBackground(rb);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(18), dp(16), dp(18), dp(6));
        TextView t = new TextView(this);
        t.setText("使用须知");
        t.setTextSize(16);
        t.setTextColor(TXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(t);
        TextView s2 = new TextView(this);
        s2.setText("用之前先看这四条，点「我已知晓」后不再弹，设置里可以再看");
        s2.setTextSize(11);
        s2.setTextColor(SUB);
        s2.setPadding(0, dp(5), 0, 0);
        head.addView(s2);
        root.addView(head);
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(8));
        String[][] items = new String[][]{
                {"1 · 需要授权与导入", "靠「无障碍服务 + 存储权限 + Shizuku/Shevery/Dhizuku 或 root」才能操作手机。第一次用先把需要调试的应用导入本软件（多开/导入），装好模块、勾选作用域，再从本软件启动它，AI 才能接管这个应用。"},
                {"2 · 这些应用大概率不行", "银行、支付（含微信支付/支付宝）、带反作弊的大型手游、微信、QQ 等，有加固、风控和环境检测，自动化大概率失败，强行用可能触发风控。"},
                {"3 · 风险自负", "因使用本软件导致的封号、禁赛、账号被限制、数据异常等后果，作者不承担责任。只在你自己或明确授权的设备与账号上用。"},
                {"4 · 数据都在本机", "对话、执行记录、内置模块都存在手机里，不上传服务器。换机或清数据会丢，重要的自己导出。"}
        };
        for (int i = 0; i < items.length; i++) {
            TextView h = new TextView(this);
            h.setText(items[i][0]);
            h.setTextSize(12.5f);
            h.setTextColor(0xFF9FD9C3);
            h.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            h.setPadding(0, dp(12), 0, dp(4));
            box.addView(h);
            TextView p = new TextView(this);
            p.setText(items[i][1]);
            p.setTextSize(12);
            p.setTextColor(0xFFCFE8DC);
            p.setLineSpacing(dp(3), 1f);
            box.addView(p);
        }
        sv.addView(box);
        root.addView(sv, new LinearLayout.LayoutParams(-1, (int) (getResources().getDisplayMetrics().heightPixels * 0.5f)));
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(12), dp(8), dp(12), dp(14));
        TextView more = sheetBtn("关于与免责");
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new android.content.Intent(MainActivity.this, AboutActivity.class));
            }
        });
        foot.addView(more);
        TextView ok = btn("我已知晓", ACC, new View.OnClickListener() {
            public void onClick(View v) {
                Care.setNoticeDone(MainActivity.this, true);
                d.dismiss();
            }
        });
        foot.addView(ok, new LinearLayout.LayoutParams(0, dp(44), 1f));
        root.addView(foot);
        d.setContentView(root);
        d.setCanceledOnTouchOutside(false);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams wp = w.getAttributes();
            wp.dimAmount = 0.66f;
            w.setAttributes(wp);
        }
        d.show();
    }

    void splashCfgDlg() {
        final String[] opts = new String[]{
                "启动页：" + (Care.splashOn(this) ? "开" : "关") + "　（关掉直接进主界面）",
                "宝贝回家公益卡：" + (Care.on(this) ? "显示" : "不显示"),
                "马上看一次启动页"
        };
        Sheet.list(this, "启动页与公益卡", "", opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            Care.setSplash(MainActivity.this, !Care.splashOn(MainActivity.this));
                            splashCfgDlg();
                        } else if (w == 1) {
                            Care.setOn(MainActivity.this, !Care.on(MainActivity.this));
                            splashCfgDlg();
                        } else {
                            startActivity(new android.content.Intent(MainActivity.this, SplashActivity.class));
                        }
                    }
                });
    }

    String diagPack() {
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US);
            String nm = "lizard-diag-" + f.format(new java.util.Date()) + ".zip";
            java.io.File out = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), nm);
            java.io.File dir = out.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            java.io.FileOutputStream fo;
            try {
                fo = new java.io.FileOutputStream(out);
            } catch (Throwable te) {
                java.io.File alt = getExternalFilesDir(null);
                if (alt == null) {
                    alt = getFilesDir();
                }
                out = new java.io.File(alt, nm);
                fo = new java.io.FileOutputStream(out);
            }
            java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(fo);
            int cnt = 0;
            cnt += zipDir(zos, new java.io.File(getFilesDir(), "evt"), "evt");
            cnt += zipDir(zos, new java.io.File(getFilesDir(), "task"), "task");
            cnt += zipDir(zos, new java.io.File(getFilesDir(), "env"), "env");
            cnt += zipDir(zos, new java.io.File(getFilesDir(), "tpl"), "tpl");
            byte[] lb = ("LIZARD DIAG\n" + Run.text() + "\n\n" + logBuf.toString()).getBytes("UTF-8");
            zos.putNextEntry(new java.util.zip.ZipEntry("log.txt"));
            zos.write(lb);
            zos.closeEntry();
            cnt++;
            zos.putNextEntry(new java.util.zip.ZipEntry("info.txt"));
            zos.write(("version=" + verName() + "\nmodel=" + android.os.Build.MODEL + "\nsdk=" + android.os.Build.VERSION.SDK_INT
                    + "\nabi=" + android.os.Build.SUPPORTED_ABIS[0] + "\nurl=" + (lastUrl == null ? "" : lastUrl) + "\n").getBytes("UTF-8"));
            zos.closeEntry();
            zos.finish();
            zos.close();
            chatAdd("系统", "诊断包已导出（" + cnt + " 个文件）：\n" + out.getAbsolutePath() + "\n内含事件流、任务进度、环境画像、模板与最近界面日志，可在关于页通过反馈邮箱联系作者，便于定位问题。");
            clipSet(out.getAbsolutePath());
            Toast.makeText(this, "已复制路径", Toast.LENGTH_SHORT).show();
            return out.getAbsolutePath() + "\n" + cnt + " 个文件";
        } catch (Throwable t) {
            chatAdd("系统", "导出失败：" + t + "\n（多半是没有「所有文件访问」权限，去「存储」给它再试）");
            return "导出失败：" + t;
        }
    }

    int zipDir(java.util.zip.ZipOutputStream zos, java.io.File d, String prefix) {
        if (d == null || !d.isDirectory()) {
            return 0;
        }
        java.io.File[] fs = d.listFiles();
        if (fs == null) {
            return 0;
        }
        int n = 0;
        for (int i = 0; i < fs.length; i++) {
            java.io.File f = fs[i];
            if (!f.isFile() || f.length() > 8L * 1024 * 1024) {
                continue;
            }
            try {
                zos.putNextEntry(new java.util.zip.ZipEntry(prefix + "/" + f.getName()));
                java.io.FileInputStream fi = new java.io.FileInputStream(f);
                byte[] buf = new byte[8192];
                int r;
                while ((r = fi.read(buf)) > 0) {
                    zos.write(buf, 0, r);
                }
                fi.close();
                zos.closeEntry();
                n++;
            } catch (Throwable t) {
            }
        }
        return n;
    }

    void clearChatDlg() {
        final String[] opts = new String[]{"只清屏幕（存档保留，重进会回来）", "连存档一起清掉（不可恢复）"};
        Sheet.list(this, "清空对话", "清屏幕不影响存档；清存档不可恢复", opts, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (msgBox != null) {
                            wipeMsgs();
                        }
                        foldedViews.clear();
                        foldBar = null;
                        lastAiTv = null;
                        lastAiText = "";
                        lastMarkAt = 0;
                        if (w == 1) {
                            ChatStore.clear(MainActivity.this, chatKey());
                            Toast.makeText(MainActivity.this, "存档已清", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "屏幕清了，存档还在", Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    void statDlg() {
        String raw = Evt.readable(600);
        int okN = 0;
        int badN = 0;
        int sendOk = 0;
        int sendBad = 0;
        int stopN = 0;
        int healN = 0;
        if (raw.length() > 0) {
            String[] ls = raw.split("\n");
            for (int i = 0; i < ls.length; i++) {
                String l = ls[i];
                if (l.indexOf("\"k\":\"exec\"") >= 0) {
                    if (l.indexOf(" fail ") >= 0) {
                        badN++;
                    } else if (l.indexOf(" ok ") >= 0) {
                        okN++;
                    }
                } else if (l.indexOf("\"k\":\"send\"") >= 0) {
                    if (l.indexOf("fail") >= 0) {
                        sendBad++;
                    } else if (l.indexOf("ok") >= 0) {
                        sendOk++;
                    }
                } else if (l.indexOf("\"k\":\"state\"") >= 0 && l.indexOf("stop") >= 0) {
                    stopN++;
                } else if (l.indexOf("\"k\":\"heal\"") >= 0) {
                    healN++;
                }
            }
        }
        String plan = TaskStore.plan(this);
        int last = TaskStore.lastStep(this);
        StringBuilder b = new StringBuilder();
        b.append("本机日志里能数出来的：\n");
        b.append("工具执行  成功 ").append(okN).append("  失败 ").append(badN).append("\n");
        int sendAll = sendOk + sendBad;
        b.append("消息回填  成功 ").append(sendOk).append("  失败 ").append(sendBad);
        if (sendAll > 0) {
            b.append("（成功率 ").append(sendOk * 100 / sendAll).append("%）");
        }
        b.append("\n");
        if (Agent.I != null && Agent.I.lastSendWhy != null && Agent.I.lastSendWhy.length() > 0) {
            b.append("上次发送  ").append(Agent.I.lastSendWhy).append("\n");
        }
        b.append("代理停止  ").append(stopN).append(" 次\n");
        if (healN > 0) {
            b.append("自动降级  ").append(healN).append(" 次（命令写法不兼容，自己换了一套）\n");
        }
        b.append("当前状态  ").append(Run.text()).append("\n");
        if (last > 0) {
            b.append("上次任务停在第 ").append(last).append(" 步\n");
        }
        if (plan.length() > 0) {
            b.append("\n当前计划：\n").append(plan);
        }
        b.append("\n（只统计本机日志里的记录，网页那边真实消耗看不到）");
        final String rep = b.toString();
        new AlertDialog.Builder(this)
                .setTitle("这次跑了多少")
                .setMessage(rep)
                .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        clipSet(rep);
                        Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关", null)
                .show();
    }

    void tplDlg() {
        final ArrayList<String[]> ls = Tpl.list(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(4));
        ScrollView sc = new ScrollView(this);
        if (ls.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("还没有模板。把一句常用任务打进输入框，点下面的「存成一个模板」。");
            tv.setTextSize(12.5f);
            tv.setTextColor(SUB);
            tv.setPadding(dp(4), dp(8), dp(4), dp(8));
            box.addView(tv);
        }
        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < ls.size(); i++) {
            final String nm = ls.get(i)[0];
            final String tx = ls.get(i)[1];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF16242D);
            bg.setCornerRadius(dp(9));
            row.setBackground(bg);
            row.setPadding(dp(11), dp(8), dp(11), dp(8));
            TextView t1 = new TextView(this);
            t1.setText(nm);
            t1.setTextSize(13);
            t1.setTextColor(TXT);
            row.addView(t1);
            TextView t2 = new TextView(this);
            String one = tx.replace("\n", " ");
            t2.setText(one.length() > 50 ? one.substring(0, 50) + "…" : one);
            t2.setTextSize(11);
            t2.setTextColor(SUB);
            row.addView(t2);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (holder[0] != null) {
                        holder[0].dismiss();
                    }
                    sendQuick(tx);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("删掉模板「" + nm + "」？")
                            .setPositiveButton("删", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    Tpl.del(MainActivity.this, nm);
                                    tplDlg();
                                }
                            })
                            .setNegativeButton("算了", null)
                            .show();
                    return true;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(3), 0, dp(3));
            box.addView(row, lp);
        }
        sc.addView(box);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("模板")
                .setView(sc)
                .setPositiveButton("存成一个模板", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        saveTplDlg();
                    }
                })
                .setNegativeButton("关", null)
                .create();
        holder[0] = dlg;
        dlg.show();
    }

    void saveTplDlg() {
        final android.widget.EditText et = new android.widget.EditText(this);
        et.setHint("给这个模板起个短名字（4-8 字）");
        et.setTextSize(14);
        et.setPadding(dp(14), dp(10), dp(14), dp(10));
        new AlertDialog.Builder(this)
                .setTitle("存模板")
                .setMessage("内容取当前输入框里的字")
                .setView(et)
                .setPositiveButton("存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String body = chatInput == null ? "" : chatInput.getText().toString().trim();
                        String nm = et.getText().toString().trim();
                        if (body.length() == 0) {
                            Toast.makeText(MainActivity.this, "输入框是空的", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (nm.length() == 0) {
                            nm = body.length() > 8 ? body.substring(0, 8) : body;
                        }
                        Tpl.save(MainActivity.this, nm, body);
                        Toast.makeText(MainActivity.this, "已存「" + nm + "」", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void fontDlg() {
        final int[] opts = new int[]{13, 14, 16, 18};
        final String[] names = new String[]{"小 13", "标准 14", "大 16", "特大 18"};
        int sel = 1;
        for (int i = 0; i < opts.length; i++) {
            if (opts[i] == cfg.font) {
                sel = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("气泡字号")
                .setSingleChoiceItems(names, sel, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        cfg.font = opts[w];
                        cfg.save(MainActivity.this);
                        if (chatInput != null) {
                            chatInput.setTextSize(cfg.font);
                        }
                        if (msgBox != null) {
                            for (int i = 0; i < msgBox.getChildCount(); i++) {
                                View r = msgBox.getChildAt(i);
                                if (r instanceof LinearLayout) {
                                    for (int j = 0; j < ((LinearLayout) r).getChildCount(); j++) {
                                        View t2 = ((LinearLayout) r).getChildAt(j);
                                        if (t2 instanceof TextView && !"tyxy-mark".equals(t2.getTag())) {
                                            ((TextView) t2).setTextSize(cfg.font);
                                        }
                                    }
                                }
                            }
                        }
                        d.dismiss();
                        Toast.makeText(MainActivity.this, "字号已改为 " + cfg.font + "，下条消息也生效", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    String digestArchive(int n) {
        String key = viewKey.length() > 0 && !"#mix".equals(viewKey) ? viewKey : chatKey();
        int want = n <= 0 ? 30 : n;
        String[] lines = ChatStore.tail(this, key, want);
        if (lines == null || lines.length == 0) {
            return "当前对话还没有可归档的内容。";
        }
        StringBuilder sb = new StringBuilder();
        int mine = 0;
        int ai = 0;
        for (int i = 0; i < lines.length; i++) {
            String one = lines[i];
            if (one == null || one.length() == 0) {
                continue;
            }
            String[] p = one.split("\t", 3);
            if (p.length < 3) {
                continue;
            }
            String who = p[0];
            String tx = p[2].replace("\\n", " ").trim();
            if (tx.length() == 0) {
                continue;
            }
            if (who.equals("我")) {
                mine++;
                sb.append("我：").append(crop(tx, 160)).append('\n');
            } else if (!who.equals("系统") && !who.startsWith("✓") && !who.startsWith("✗")) {
                ai++;
                sb.append("AI：").append(crop(tx, 160)).append('\n');
            }
        }
        String body = sb.toString().trim();
        if (body.length() == 0) {
            return "没有可归档的对话内容。";
        }
        Memo.autoLog(this, "最近对话归档（我 " + mine + " 条 / AI " + ai + " 条）：\n" + body);
        return "已归档最近对话（我 " + mine + " 条 / AI " + ai + " 条）到长期记忆，" + body.length() + " 字。";
    }

    void memoDlg() {
        final EditText et = new EditText(this);
        et.setText(Memo.read(this));
        et.setTextSize(13);
        et.setTextColor(TXT);
        et.setMinLines(8);
        et.setGravity(Gravity.TOP | Gravity.LEFT);
        new AlertDialog.Builder(this)
                .setTitle("长期记忆（memory.md）")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Memo.write(MainActivity.this, et.getText().toString());
                        Toast.makeText(MainActivity.this, "已保存", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .setNeutralButton("归档最近对话", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r = digestArchive(30);
                        et.setText(Memo.read(MainActivity.this));
                        Toast.makeText(MainActivity.this, r, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    void attachDlg() {
        final String[] items = new String[]{"从相册选图片", "选文件（任意类型）", "拍照", "清空已选"};
        Sheet.list(this, "添加附件", "", items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            pickImage();
                        } else if (w == 1) {
                            pick("*/*");
                        } else if (w == 2) {
                            takePhoto();
                        } else {
                            pending.clear();
                            updateAttachInfo();
                        }
                    }
                });
    }

    void featRefresh() {
        if (featBusy || !chatMode || wv == null) {
            return;
        }
        if (Agent.I != null && Agent.I.isBusy()) {
            return;
        }
        featBusy = true;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String r = null;
                try {
                    r = com.tyxy.agent.core.Wv.jsWait("try{(window.Tyxy&&window.Tyxy.featbar)?window.Tyxy.featbar():'{}'}catch(e){'{}'}", 4500L);
                } catch (Throwable t) {
                }
                final String raw = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        featBusy = false;
                        featFill(raw);
                    }
                });
            }
        }, "tyxy-feat");
    }

    void featFill(String raw) {
        if (featHs == null || featRow == null) {
            return;
        }
        String js = raw == null ? "" : raw.trim();
        if (js.length() < 4) {
            return;
        }
        try {
            Object o = new org.json.JSONTokener(js).nextValue();
            if (o instanceof String) {
                js = (String) o;
            }
        } catch (Throwable t) {
            return;
        }
        if (js.equals(featSig)) {
            return;
        }
        featSig = js;
        org.json.JSONObject j;
        try {
            j = new org.json.JSONObject(js);
        } catch (Throwable t2) {
            return;
        }
        org.json.JSONArray a = j.optJSONArray("list");
        String site = j.optString("site", "");
        featRow.removeAllViews();
        if (a == null || a.length() == 0) {
            featHs.setVisibility(View.GONE);
            return;
        }
        featHs.setVisibility(chatMode ? View.VISIBLE : View.GONE);
        TextView tag = new TextView(this);
        tag.setText(site.length() > 0 ? site : "功能");
        tag.setTextSize(11);
        tag.setTextColor(ACC);
        tag.setGravity(Gravity.CENTER);
        tag.setPadding(dp(4), 0, dp(8), 0);
        featRow.addView(tag, new LinearLayout.LayoutParams(-2, dp(28)));
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject it = a.optJSONObject(i);
            if (it == null) {
                continue;
            }
            final String k = it.optString("k", it.optString("n", ""));
            if (k.length() == 0) {
                continue;
            }
            int on = it.optInt("on", -1);
            String nm = it.optString("n", k);
            String lab = nm + (on == 1 ? " ·开" : "");
            featRow.addView(featChip(lab, on >= 0, new View.OnClickListener() {
                public void onClick(View x) {
                    featTap(k);
                }
            }));
        }
    }

    TextView featChip(String s, boolean lit, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12);
        t.setTextColor(lit ? TXT : SUB);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(lit ? 0xFF16323B : CARD);
        g.setCornerRadius(dp(13));
        if (lit) {
            g.setStroke(dp(1), 0xFF1F6E54);
        }
        t.setBackground(g);
        t.setPadding(dp(11), dp(2), dp(11), dp(2));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(26));
        p.setMargins(0, dp(3), dp(6), dp(3));
        t.setLayoutParams(p);
        return t;
    }

    void featTap(final String k) {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String r = null;
                try {
                    String code = "try{(window.Tyxy&&window.Tyxy.tapFeat)?window.Tyxy.tapFeat(" + Agent.jsStr(k)
                            + "):'no: 页面脚本没就绪'}catch(e){'no: '+e}";
                    r = com.tyxy.agent.core.Wv.jsWait(code, 6000L);
                } catch (Throwable t) {
                }
                String v = r == null ? "" : r.trim();
                try {
                    Object o = new org.json.JSONTokener(v).nextValue();
                    if (o instanceof String) {
                        v = (String) o;
                    }
                } catch (Throwable t2) {
                }
                final String say = v;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (say.length() == 0) {
                            chatAdd("系统", "点「" + k + "」没回话：页面脚本没响应，点右上「网页」看一眼");
                        } else if (say.startsWith("no")) {
                            chatAdd("系统", "「" + k + "」没点动：" + say);
                        } else {
                            appendLog("功能条：" + say);
                        }
                        featSig = "";
                        featRefresh();
                    }
                });
            }
        }, "tyxy-feat-tap");
    }

    Dialog apiPage() {
        final Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        root.addView(Style.topBar(this, "本地 API 接口", new Runnable() {
            public void run() {
                d.dismiss();
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(2), dp(14), dp(30));
        sc.addView(box, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        fillApi(box, d);
        d.setContentView(root);
        d.show();
        return d;
    }

    void fillApi(final LinearLayout box, final Dialog d) {
        box.removeAllViews();
        boolean on = false;
        int pt = com.tyxy.agent.core.Api.DEF_PORT;
        String ip = "127.0.0.1";
        String key = "";
        try {
            on = com.tyxy.agent.core.Api.running();
            pt = com.tyxy.agent.core.Api.portNow(this);
            ip = com.tyxy.agent.core.Api.ip();
            key = com.tyxy.agent.core.Api.key(this);
        } catch (Throwable t) {
        }
        final String lan = "http://" + ip + ":" + pt + "/v1";
        final String loc = "http://127.0.0.1:" + pt + "/v1";
        final String kk = key;
        final String full = "=== 蜥蜴 AI 本地接口 ===\n"
                + "base_url：" + lan + "\n"
                + "本机地址：" + loc + "\n"
                + "model：lizard-agent（随便填也行）\n"
                + "api_key：" + (kk.length() == 0 ? "（没设，留空）" : kk) + "\n"
                + "接口：/v1/chat/completions（支持 stream）、/v1/models、/health、/api/state、/api/last、/api/send、"
                + "/api/shot、/api/new、/api/form、/api/box\n"
                + "用法页：http://" + ip + ":" + pt + "/";
        final Runnable again = new Runnable() {
            public void run() {
                fillApi(box, d);
            }
        };

        TextView st = new TextView(this);
        st.setText(on ? "● 正在运行" : "○ 没开");
        st.setTextSize(18);
        st.setTextColor(on ? ACC : SUB);
        st.setPadding(0, dp(12), 0, dp(4));
        box.addView(st);

        TextView s1 = new TextView(this);
        s1.setTextSize(12);
        s1.setTextColor(SUB);
        s1.setLineSpacing(dp(4), 1f);
        s1.setText(on ? com.tyxy.agent.core.Api.info(this)
                : "开起来以后，任何 OpenAI 兼容的 AI / Agent 把 base_url 填成下面的地址，就能直接借这一站的网页 AI 回话。\n"
                + "同一 Wi-Fi 下别的电脑、手机、Agent 都能连；跨网络要先做端口映射或内网穿透。");
        box.addView(s1, Style.lp(-1, -2, 0, 0, 0, dp(10)));

        box.addView(snav(on ? "关掉服务" : "开启服务", on ? "释放端口，已经连着的会断开" : "默认 18999，被占用会自动往后找空位", new Runnable() {
            public void run() {
                String r;
                if (com.tyxy.agent.core.Api.running()) {
                    r = com.tyxy.agent.core.Api.stop();
                } else {
                    r = com.tyxy.agent.core.Api.start(MainActivity.this, 0);
                }
                chatAdd("系统", r);
                again.run();
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        final boolean apiOn = cfg != null && cfg.apiOnly;
        box.addView(snav(apiOn ? "API 专用模式：开着" : "API 专用模式：关着",
                apiOn ? "软件这边不对话，网页只留给 API。点一下关掉，恢复对话"
                        : "开起来以后软件这边不再对话，网页只给 API，不会被对话占着；服务没开会自动开",
                new Runnable() {
                    public void run() {
                        boolean v = !(cfg != null && cfg.apiOnly);
                        cfg.apiOnly = v;
                        cfg.save(MainActivity.this);
                        if (v) {
                            if (!com.tyxy.agent.core.Api.running()) {
                                com.tyxy.agent.core.Api.start(MainActivity.this, 0);
                            }
                            if (Agent.I != null) {
                                Agent.I.quiet();
                            }
                            chatAdd("系统", "已开「API 专用模式」：软件内对话立即停了，网页归 API；接口服务已就位（"
                                    + "http://127.0.0.1:" + com.tyxy.agent.core.Api.portNow(MainActivity.this) + "/v1）。");
                        } else {
                            if (Agent.I != null) {
                                Agent.I.innerMute = false;
                            }
                            chatAdd("系统", "已关「API 专用模式」：软件这边能正常对话了。API 和对话会轮流用同一张网页，同时来会排队。");
                        }
                        again.run();
                    }
                }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav(cfg != null && cfg.apiYield ? "API 来了自动让路：开" : "API 来了自动让路：关",
                cfg != null && cfg.apiYield
                        ? "外部调 API 时，软件这边正在生成就先停掉、把网页让给 API（代理不关）。点一下改成「不抢」"
                        : "外部调 API 时只报一句原因、不动软件这边的对话。点一下改成「自动让路」",
                new Runnable() {
                    public void run() {
                        boolean v = !(cfg != null && cfg.apiYield);
                        cfg.apiYield = v;
                        cfg.save(MainActivity.this);
                        chatAdd("系统", v
                                ? "已开「API 来了自动让路」：外部一调 API，软件这边这轮立刻停、网页交给 API，不会干等你半天。"
                                : "已关「API 来了自动让路」：外部调 API 时不会打断软件这边；网页被占时 API 会直接回一条原因（网页正在跟软件对话）。");
                        again.run();
                    }
                }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("网页忙时最多等：" + ((cfg == null ? 12000 : cfg.apiWaitMs) / 1000) + " 秒",
                "让路之后还是忙（上一轮在收尾）就等这么久，超了直接回一句原因，不让外面 Agent 干等",
                new Runnable() {
                    public void run() {
                        final int[] os = new int[]{3, 8, 12, 30, 60};
                        final String[] nm = new String[]{"3 秒（秒回优先）", "8 秒", "12 秒（默认）", "30 秒", "60 秒（宁可等）"};
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("网页忙时最多等多久")
                                .setItems(nm, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        cfg.apiWaitMs = os[w] * 1000;
                                        cfg.save(MainActivity.this);
                                        chatAdd("系统", "已设：网页忙时最多等 " + os[w] + " 秒，还没空出来就直接回原因（不干等）。");
                                        again.run();
                                    }
                                })
                                .show();
                    }
                }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        TextView s2 = new TextView(this);
        s2.setTextSize(11.5f);
        s2.setTextColor(SUB);
        s2.setLineSpacing(dp(4), 1f);
        s2.setPadding(0, 0, 0, dp(10));
        s2.setText("「API 专用模式」到底做什么：\n"
                + "· 不再把工具说明书、教程发进网页输入框，网页 AI 只收到调用方给的原文；\n"
                + "· 网页回的话不在软件里解析，也不在这台手机上执行，原样交给调用方；\n"
                + "· 软件内对话立刻停，网页那边的生成也停，代理服务留着；换站点、换身份会自动重新认输入框和回复区，不用重开模式。\n"
                + "慢是正常的：网页版 AI 一次要吐几百上千字，接口只能等它写完。要快就把外面 Agent 的超时设长一点，并发别开太多。");
        box.addView(s2, Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("立即停止软件内对话", "网页那边的生成和发送马上停，代理服务留着，之后只走 API", new Runnable() {
            public void run() {
                if (Agent.I == null) {
                    toastMsg("代理还没初始化，先在对话页让它起来");
                    return;
                }
                Agent.I.quiet();
                again.run();
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("复制整份接入信息", "base_url、model、api_key、接口清单，一次贴给对方", new Runnable() {
            public void run() {
                copy(full);
                toastMsg("整份接入信息已复制");
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("复制局域网地址", lan + "　（同一 Wi-Fi 的电脑/手机用这个）", new Runnable() {
            public void run() {
                copy(lan);
                toastMsg("已复制：" + lan);
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("复制本机地址", loc + "　（就在这台手机上用）", new Runnable() {
            public void run() {
                copy(loc);
                toastMsg("已复制：" + loc);
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("改端口", "现在 " + pt, new Runnable() {
            public void run() {
                apiPortDlg(again);
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("访问密码（api_key）", kk.length() == 0 ? "没设，同一网络谁都能连" : "已设，对方要在 Authorization 里带上", new Runnable() {
            public void run() {
                apiKeyDlg(again);
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        box.addView(snav("让 AI 自己开", "直接发这句，它会开起来并把地址告诉你", new Runnable() {
            public void run() {
                chatAdd("系统", "把这句发给 AI 就行：<api do=\"start\"/>　要看状态：<api do=\"status\"/>　要关：<api do=\"stop\"/>");
            }
        }), Style.lp(-1, -2, 0, 0, 0, dp(6)));

        TextView tip = new TextView(this);
        tip.setTextSize(11);
        tip.setTextColor(SUB);
        tip.setLineSpacing(dp(4), 1f);
        tip.setPadding(0, dp(10), 0, 0);
        tip.setText("说明：这里的 API 不是重新训练一个模型，而是把你手机上这一站的网页 AI 当一个模型来用——外面发来一句话，它就写进网页、点发送、等回复，再把回复原样返回。所以网页这边登录、快慢、限流都会影响它。");
        box.addView(tip);
    }

    void apiPortDlg(final Runnable after) {
        final EditText ed = new EditText(this);
        ed.setTextSize(14);
        ed.setHint("1024-65535，建议 18999");
        ed.setSingleLine(true);
        ed.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        try {
            ed.setText(String.valueOf(com.tyxy.agent.core.Api.portNow(this)));
        } catch (Throwable t) {
        }
        new AlertDialog.Builder(this).setTitle("API 端口")
                .setView(ed)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        int v = 0;
                        try {
                            v = Integer.parseInt(ed.getText().toString().trim());
                        } catch (Throwable t) {
                            v = 0;
                        }
                        if (v < 1024 || v > 65535) {
                            toastMsg("端口要 1024-65535");
                            return;
                        }
                        com.tyxy.agent.core.Api.savePort(MainActivity.this, v);
                        if (com.tyxy.agent.core.Api.running()) {
                            com.tyxy.agent.core.Api.stop();
                            chatAdd("系统", com.tyxy.agent.core.Api.start(MainActivity.this, v));
                        } else {
                            chatAdd("系统", "端口改成 " + v + "，下次开启就用它");
                        }
                        if (after != null) {
                            after.run();
                        }
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    void apiKeyDlg(final Runnable after) {
        final EditText ed = new EditText(this);
        ed.setTextSize(14);
        ed.setHint("留空=不设密码");
        ed.setSingleLine(true);
        try {
            ed.setText(com.tyxy.agent.core.Api.key(this));
        } catch (Throwable t) {
        }
        new AlertDialog.Builder(this).setTitle("访问密码（api_key）")
                .setView(ed)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = ed.getText().toString().trim();
                        com.tyxy.agent.core.Api.setKey(MainActivity.this, v);
                        chatAdd("系统", v.length() == 0 ? "已取消密码，同一网络谁都能连"
                                : "已设密码，对方请求要带 Authorization: Bearer " + v);
                        if (after != null) {
                            after.run();
                        }
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    TextView chip(String s, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12);
        t.setTextColor(SUB);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(14));
        t.setBackground(g);
        t.setPadding(dp(14), dp(4), dp(14), dp(4));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(28));
        p.setMargins(0, dp(2), dp(8), dp(2));
        t.setLayoutParams(p);
        return t;
    }

    void sendQuick(String cmd) {
        if (cmd != null && cmd.indexOf("继续") >= 0 && Agent.I != null && wv != null) {
            String saved = chatUrlSaved();
            String cur = lastUrl == null ? "" : lastUrl;
            if (saved.length() > 0 && !cur.contains("/a/chat/s/")) {
                appendLog("停在新对话，先切回上次那个再发");
                chatAdd("系统", "正在切回上次的对话，切好自动发「继续」");
                wv.loadUrl(saved);
                final String cc = cmd;
                ui.postDelayed(new Runnable() {
                    public void run() {
                        sendQuickRaw(cc);
                    }
                }, 7000L);
                return;
            }
        }
        sendQuickRaw(cmd);
    }

    void sendQuickRaw(String cmd) {
        if (cfg != null && cfg.apiOnly) {
            chatAdd("系统", "现在开着「API 专用模式」：软件这边不对话，只通过 API 调用。"
                    + "\n想自己说话：≡ → 本地 API 接口 → 关掉「API 专用模式」。");
            appendLog("API 专用模式拦下一条手动消息");
            return;
        }
        chatAdd("我", cmd);
        lastUserText = cmd;
        lastUserAt = System.currentTimeMillis();
        userTextFresh = true;
        sendingUser = true;
        lastSendAt = System.currentTimeMillis();
        if (statusDot != null) {
            statusDot.setText("● 发送中…");
            statusDot.setTextColor(ACC);
        }
        TaskStore.save(MainActivity.this, cmd, true);
        if (Agent.I == null) {
            appendLog("Agent 还没初始化，这条只记进了对话，没发给网页");
            Toast.makeText(this, "代理对象还没准备好，等一下再发", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Agent.I.running) {
            Agent.I.send(cmd);
            return;
        }
        if (!cfg.autoStart) {
            appendLog("设置里关了「发消息就自动开代理」，这条只发出去了，没进入执行循环");
            chatAdd("系统", "设置里「发消息就自动开代理」是关的，所以只发了消息。要全自动就把它打开；AI 要动手机时我也会自己接手。");
            Agent.I.send(cmd);
            return;
        }
        appendLog("代理没开，先自动开始再发这条");
        chatAdd("系统", "代理尚未开启，将先自动启动；说明书加载完成后再发送本条，中间步骤自动执行，无需手动操作。");
        Agent.I.startWith(cmd);
    }

    String writeTextFile(String name, String body) {
        return writeTextFileIn(name, body, null);
    }

    String writeTextFileIn(String name, String body, String dirHint) {
        try {
            java.io.File d;
            String hint = dirHint == null ? "" : dirHint.trim();
            if (hint.length() == 0) {
                d = ChatIO.dataDir(this);
            } else {
                if (hint.startsWith("/")) {
                    d = new java.io.File(hint);
                } else {
                    d = new java.io.File("/sdcard/" + hint.replace("..", ""));
                }
                if (!d.exists()) {
                    d.mkdirs();
                }
                if (!d.isDirectory() || !d.canWrite()) {
                    ChatIO.dataDir(this);
                    d = ChatIO.dataDir(this);
                }
            }
            if (!d.exists()) {
                d.mkdirs();
            }
            if (!d.isDirectory() || !d.canWrite()) {
                d = new java.io.File(getFilesDir(), "蜥蜴AI数据");
                d.mkdirs();
            }
            java.io.File f = new java.io.File(d, name);
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            fo.write(body.getBytes("UTF-8"));
            fo.close();
            return f.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        }
    }

    String crop(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    void exportChat() {
        final int n = Export.count(this);
        Sheet.list(this, "导出对话",
                "当前对话条数与历史命令链会一起导出；命令链是这台机器真实跑过的每一步（工具、动作、返回），不是 AI 的复述。本机已有 " + n + " 条命令记录。",
                new String[]{
                        "当前对话 + 命令链（推荐）",
                        "只导出当前对话",
                        "只导出命令链（最近 500 步）",
                        "全部对话 + 命令链"
                },
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            exportChatGo(false, true);
                        } else if (w == 1) {
                            exportChatGo(false, false);
                        } else if (w == 2) {
                            exportChainOnly();
                        } else {
                            exportChatGo(true, true);
                        }
                    }
                });
    }

    void exportChainOnly() {
        Toast.makeText(this, "正在整理命令链…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String md = Export.chainMd(MainActivity.this, 500);
                if (md.trim().length() == 0) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "还没有命令记录，先让 AI 干点活", Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                String nm = "蜥蜴AI-命令链-" + Export.stamp() + ".md";
                final String path = Export.save(MainActivity.this, nm, md, true);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (path.length() == 0) {
                            Toast.makeText(MainActivity.this, "写文件失败，检查存储权限", Toast.LENGTH_LONG).show();
                            return;
                        }
                        copy(path);
                        sheetDlg("命令链已导出", "文件：" + path + "\n\n路径已复制，可以直接从文件管理器发出去。\n\n---\n\n" + crop(md, 1500));
                    }
                });
            }
        }, "tyxy-chain");
    }

    void exportChatGo(final boolean all, final boolean withChain) {
        final String key = viewKey.length() > 0 && !"#mix".equals(viewKey) ? viewKey : chatKey();
        Toast.makeText(this, "正在整理…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String[] lines = ChatStore.tail(MainActivity.this, key, 200000);
                final StringBuilder sb = new StringBuilder();
                int kept = 0;
                sb.append(all ? "# 蜥蜴 AI 对话导出（当前对话）" : "# 蜥蜴 AI 对话导出\n\n");
                sb.append("- 时间：").append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date())).append('\n');
                sb.append("- 条数：").append(lines.length).append('\n');
                sb.append("- 版本：").append(verName()).append("\n\n---\n\n");
                for (int i = 0; i < lines.length; i++) {
                    String one = lines[i];
                    if (one == null || one.length() == 0) {
                        continue;
                    }
                    String[] p = one.split("\t", 3);
                    if (p.length < 3) {
                        continue;
                    }
                    String who = p[0];
                    String tx = p[2].replace("\\n", "\n");
                    if (who.equals("我")) {
                        sb.append("**我**\n\n");
                    } else if (who.equals("系统")) {
                        sb.append("> 系统：");
                    } else if (who.startsWith("✓") || who.startsWith("✗")) {
                        sb.append("> 工具 ").append(who).append("：\n\n");
                    } else {
                        sb.append("**AI**\n\n");
                    }
                    sb.append(tx).append("\n\n");
                    kept++;
                }
                if (kept == 0) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "这个对话还没有存档", Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                if (withChain) {
                    sb.append("\n---\n\n");
                    String ch = Export.chainMd(MainActivity.this, 500);
                    if (ch.length() > 0) {
                        sb.append(ch);
                    } else {
                        sb.append("## 附：AI 执行命令链\n\n（这段时间还没有命令记录）\n");
                    }
                }
                String nm = "蜥蜴AI-对话-" + Export.stamp() + ".md";
                final String path = Export.save(MainActivity.this, nm, sb.toString(), true);
                final int kk = kept;
                final int chl = sb.length();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (path.length() == 0) {
                            Toast.makeText(MainActivity.this, "没写进去，检查存储权限", Toast.LENGTH_LONG).show();
                            return;
                        }
                        copy(path);
                        sheetDlg("已导出 " + kk + " 条", "文件：" + path + "\n共 " + chl + " 字" + (withChain ? "（含命令链）" : "")
                                + "\n\n路径已复制，可以直接从文件管理器发出去。\n\n---\n\n" + crop(sb.toString(), 1200));
                    }
                });
            }
        }, "tyxy-export");
    }

    void histDlg() {
        Toast.makeText(this, "正在统计…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String key = chatKey();
                final int n1 = ChatIO.msgs(MainActivity.this, key).size();
                final int nk = ChatIO.keys(MainActivity.this).size();
                final int n2 = ChatIO.countAll(MainActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        String note = "当前对话 " + n1 + " 条；全部 " + nk + " 个对话、" + n2 + " 条";
                        String[] items = new String[]{
                                "备份全部对话（JSON，可选条数）",
                                "导出当前对话（Markdown 文件）",
                                "导入备份（只进本软件，不碰网页）",
                                "复制当前对话到剪贴板",
                                "复制全部对话到剪贴板",
                                "把当前对话发到网页（分段）",
                                "把全部对话发到网页（分段）",
                                "换站点续接（挑旧存档灌进当前站点）",
                                "按站点看用量（哪个站用得多、上下文多长）",
                                "存档总览（条数/字数/大小/时间）",
                                "删掉某个对话的本机存档",
                                "打开数据文件夹（Download/蜥蜴AI数据）",
                                "局域网文件柜（手机文件给电脑直接下载）"
                        };
                        Sheet.list(MainActivity.this, "历史记录", note, items, new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                if (w == 0) {
                                    backupAll();
                                } else if (w == 1) {
                                    exportChat();
                                } else if (w == 2) {
                                    importPick();
                                } else if (w == 3) {
                                    copyHist(false);
                                } else if (w == 4) {
                                    copyHist(true);
                                } else if (w == 5) {
                                    pushPick(false);
                                } else if (w == 6) {
                                    pushPick(true);
                                } else if (w == 7) {
                                    handoffDlg();
                                } else if (w == 8) {
                                    siteStatDlg();
                                } else if (w == 9) {
                                    archiveDlg();
                                } else if (w == 10) {
                                    delDlg();
                                } else if (w == 11) {
                                    openData();
                                } else if (w == 12) {
                                    lanDlg();
                                }
                            }
                        });
                    }
                });
            }
        }, "tyxy-histcount");
    }

    void siteStatDlg() {
        Toast.makeText(this, "正在算…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String t = ChatIO.siteStatText(MainActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        sheetDlg("按站点看用量", t);
                    }
                });
            }
        }, "tyxy-sitestat");
    }

    void archiveDlg() {
        Toast.makeText(this, "正在统计…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String st = ChatIO.statText(MainActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        sheetDlg("存档总览", st);
                    }
                });
            }
        }, "tyxy-stat");
    }

    void delDlg() {
        final String[] ks = ChatIO.keys(this).toArray(new String[0]);
        if (ks.length == 0) {
            Toast.makeText(this, "本机没有存档", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] show = new String[ks.length];
        Toast.makeText(this, "正在读条数…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                for (int i = 0; i < ks.length; i++) {
                    show[i] = ChatIO.label(ks[i]) + " · " + ChatIO.msgs(MainActivity.this, ks[i]).size() + " 条";
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        delGo(ks, show);
                    }
                });
            }
        }, "tyxy-delcount");
    }

    void delGo(final String[] ks, final String[] show) {
        Sheet.list(this, "删哪个对话的存档", "删了本机这份就没了，网页那边不受影响。删之前建议先备份", show,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        final String k = ks[w];
                        new android.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("确定删掉对话 " + k + " ？")
                                .setMessage("这一份存档删了不可恢复。\n\n要留底就先取消，回去点「备份全部对话」。")
                                .setPositiveButton("删掉", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d2, int w2) {
                                        int r = ChatIO.del(MainActivity.this, k);
                                        chatAdd("系统", r == 1 ? ("对话 " + k + " 的本机存档已删掉")
                                                : ("没删成（" + r + "），检查存储权限"));
                                        appendLog("删存档 " + k + " → " + r);
                                    }
                                })
                                .setNegativeButton("算了", null)
                                .show();
                    }
                });
    }

    void lanDlg() {
        if (Lan.running()) {
            String[] it = new String[]{"复制地址", "关掉", "换成整个 Download 目录", "换成整个内部存储"};
            Sheet.list(this, "局域网文件柜 · 开着", Lan.info(), it, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    if (w == 0) {
                        copy(Lan.info());
                        Toast.makeText(MainActivity.this, "地址已复制", Toast.LENGTH_SHORT).show();
                    } else if (w == 1) {
                        Lan.stop();
                        chatAdd("系统", "局域网文件柜已关掉，端口释放了。");
                    } else if (w == 2) {
                        lanStart("/sdcard/Download");
                    } else {
                        lanStart("/sdcard");
                    }
                }
            });
            return;
        }
        String[] it = new String[]{
                "开（只分享导出的数据目录）",
                "开（整个 Download）",
                "开（整个内部存储 /sdcard）"
        };
        Sheet.list(this, "局域网文件柜", "手机当服务器，电脑浏览器直接打开地址就能下载，不经过任何网盘。"
                + "\n只在同一个 Wi-Fi 下有效，用完记得关。", it, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    lanStart("");
                } else if (w == 1) {
                    lanStart("/sdcard/Download");
                } else {
                    lanStart("/sdcard");
                }
            }
        });
    }

    void lanStart(final String dir) {
        Toast.makeText(this, "正在开…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = Lan.start(MainActivity.this, 8848, dir);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (r.startsWith("error")) {
                            Sheet.info(MainActivity.this, "没开成", r.substring(6));
                            return;
                        }
                        copy(Lan.info());
                        String addr = r.split("\n")[0].replace("ok ", "");
                        Sheet.info(MainActivity.this, "开好了", "电脑浏览器打开：\n" + addr
                                + "\n\n" + "地址已经复制到剪贴板。手机和电脑要在同一个 Wi-Fi 下。"
                                + "\n\n想往手机传文件，电脑上执行：\ncurl -T 文件名 \"" + addr + "u?p=文件名\""
                                + "\n\n不用了回「历史记录 → 局域网文件柜」点关掉，或者让它 <serve do=\"stop\"/>。");
                        appendLog("局域网文件柜开启：" + addr);
                    }
                });
            }
        }, "tyxy-lanstart");
    }

    void openData() {
        try {
            java.io.File d = ChatIO.dataDir(this);
            android.net.Uri u = android.net.Uri.parse("content://com.android.externalstorage.documents/document/primary%3A"
                    + android.net.Uri.encode("Download/蜥蜴AI数据"));
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW);
            i.setDataAndType(u, "vnd.android.document/directory");
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
            Toast.makeText(this, "数据在：" + d.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            java.io.File d = ChatIO.dataDir(this);
            copy(d.getAbsolutePath());
            Sheet.info(this, "数据文件夹", d.getAbsolutePath()
                    + "\n\n路径已复制。文件管理器 → 内部存储 → Download → 蜥蜴AI数据 里能看到全部导出文件。");
        }
    }

    static final String[] HIST_N = new String[]{
            "全部（一条不漏）",
            "每个对话只取最后 100 条",
            "每个对话只取最后 200 条",
            "每个对话只取最后 500 条",
            "每个对话只取最后 1000 条"
    };
    static final int[] HIST_NV = new int[]{0, 100, 200, 500, 1000};

    void backupAll() {
        final String[] ks = ChatIO.keys(this).toArray(new String[0]);
        if (ks.length == 0) {
            Toast.makeText(this, "本机还没有任何对话存档", Toast.LENGTH_SHORT).show();
            return;
        }
        Sheet.list(this, "导出哪些", "存到：" + ChatIO.dataDir(this).getAbsolutePath()
                + "\n文件管理器里能直接看到、能拷到电脑", HIST_N, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                backupGo(HIST_NV[w]);
            }
        });
    }

    void backupGo(final int lastN) {
        final String[] ks = ChatIO.keys(this).toArray(new String[0]);
        Toast.makeText(this, "正在打包…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String json = ChatIO.toJson(MainActivity.this, null, lastN);
                final int cnt = ChatIO.countAll(MainActivity.this);
                final String nm = "蜥蜴AI-备份-" + (lastN > 0 ? "末" + lastN + "-" : "")
                        + new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(new java.util.Date()) + ".json";
                final String path = json.length() == 0 ? "" : writeTextFile(nm, json);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (path.length() == 0) {
                            Sheet.info(MainActivity.this, "没写出去", "检查存储权限，或先点「所有文件访问」。");
                            return;
                        }
                        copy(path);
                        appendLog("备份全部对话：" + path + "（" + cnt + " 条）");
                        sheetDlg("备份好了", "对话 " + ks.length + " 个、共 " + cnt + " 条" + (lastN > 0 ? "（每个对话只留末 " + lastN + " 条）" : "") + "\n\n文件：" + path
                                + "\n\n就在 文件管理器 → 内部存储 → Download → 蜥蜴AI数据 里，能直接拷到电脑、也能直接分享。"
                                + "\n路径已经复制到剪贴板。换手机时用「导入备份」找回来。"
                                + "\n\n这个 JSON 只给本软件自己读，里面的对话不会自动跑到网页上去。");
                    }
                });
            }
        }, "tyxy-backup");
    }

    void importPick() {
        ArrayList<String> fs = ChatIO.jsonFiles(this);
        if (fs.size() == 0) {
            Sheet.info(this, "没找到备份文件", "把备份的 .json 放到手机的 Download 目录，文件名里带「蜥蜴」就被认出来。\n\n也可以先在 Download 里找找旧的那份。");
            return;
        }
        final String[] paths = fs.toArray(new String[0]);
        String[] show = new String[paths.length];
        for (int i = 0; i < paths.length; i++) {
            String p = paths[i];
            show[i] = p.substring(p.lastIndexOf('/') + 1) + "  ·  " + (new java.io.File(p).length() / 1024) + "KB";
        }
        Sheet.list(this, "选一个备份", "导进来只写到本软件的对话存档，不会去动网页", show, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                importMode(paths[w]);
            }
        });
    }

    void importMode(final String path) {
        Sheet.list(this, "导入多少", "备份很大时可以只捞最近的一段，不用把几万条全塞回来",
                HIST_N, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                importMode2(path, HIST_NV[w]);
            }
        });
    }

    void importMode2(final String path, final int lastN) {
        final String[] items = new String[]{"保持原来的对话", "全部并入当前对话"};
        Sheet.list(this, "怎么放", "同一个对话的重复内容会自动跳过，不会重复两遍"
                + (lastN > 0 ? "\n只取每个对话的最后 " + lastN + " 条" : ""), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                final String target = w == 1 ? chatKey() : null;
                Toast.makeText(MainActivity.this, "正在导入…", Toast.LENGTH_SHORT).show();
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        String snap = ChatIO.toJson(MainActivity.this, null);
                        String snapPath = "";
                        if (snap.length() > 0) {
                            String ts = new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US)
                                    .format(new java.util.Date());
                            snapPath = writeTextFile("蜥蜴AI-导入前备份-" + ts + ".json", snap);
                        }
                        final String fp = snapPath;
                        String body = Files.read(path, 0, 8000000);
                        final int n = ChatIO.importJson(MainActivity.this, body, target, lastN);
                        runOnUiThread(new Runnable() {
                            public void run() {
                                if (n < 0) {
                                    Sheet.info(MainActivity.this, "导入失败",
                                            "这个文件不是本软件的备份，或者内容被截断了。\n\n"
                                                    + (fp.length() == 0 ? "（导入前没能自动备份，先别删任何东西）"
                                                            : "导入前已经把现有记录备份到：\n" + fp));
                                    return;
                                }
                                appendLog("导入备份 " + path + "，新增 " + n + " 条");
                                chatAdd("系统", "从备份里导入了 " + n + " 条对话记录" + (target == null ? "" : "（已并入当前对话）") + "。");
                                Sheet.info(MainActivity.this, "导入完成", "新增 " + n + " 条。\n\n重复的、已经存在的都跳过了。"
                                        + (fp.length() == 0 ? "" : "\n\n导入前的那份已经单独存成：\n" + fp
                                                + "\n（万一发现并错了，用这份再导回来）")
                                        + "\n\n要看就点「历史」，或直接导出成 Markdown 翻一遍。");
                            }
                        });
                    }
                }, "tyxy-import");
            }
        });
    }


    void copyHist(boolean all) {
        final boolean a = all;
        Toast.makeText(this, "正在整理…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String md = ChatIO.toMd(MainActivity.this, a ? null : chatKey(), 0);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (md.trim().length() == 0) {
                            Toast.makeText(MainActivity.this, "没有可复制的记录", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("tyxy-hist", md));
                            Toast.makeText(MainActivity.this, "已复制 " + md.length() + " 字", Toast.LENGTH_SHORT).show();
                        } catch (Throwable t) {
                            Sheet.info(MainActivity.this, "复制失败", String.valueOf(t));
                        }
                    }
                });
            }
        }, "tyxy-copyhist");
    }

    void pushPick(final boolean all) {
        if (wv == null || Agent.I == null) {
            Toast.makeText(this, "页面还没准备好", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = new String[]{
                "1200 字一段（最稳，慢）",
                "2000 字一段（推荐）",
                "3500 字一段（快，容易被限流）"
        };
        final int[] per = new int[]{1200, 2000, 3500};
        Sheet.list(this, all ? "把全部对话发到网页" : "把当前对话发到网页",
                "会按段依次打进输入框并发送，像人一段段发一样，中间按你的节奏设置等一等",
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        pushGo(all, per[w]);
                    }
                });
    }

    volatile boolean histStop;

    void pushGo(final boolean all, final int per) {
        pushGo(all ? null : chatKey(), 0, per);
    }

    void pushGo(final String key, final int lastN, final int per) {
        final long t0 = System.currentTimeMillis();
        Toast.makeText(this, "正在整理要发的内容…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String md = ChatIO.toMd(MainActivity.this, key, 0, lastN);
                final ArrayList<String> parts = ChatIO.slice(md, per);
                if (parts.size() == 0) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "没有可发的记录", Toast.LENGTH_SHORT).show();
                        }
                    });
                    return;
                }
                if (parts.size() > 60) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Sheet.info(MainActivity.this, "太多了", "要发 " + parts.size()
                                    + " 段，一次发这么多容易被网页限流。建议先「备份全部」存一份，再只发当前对话；或者把段长调大一点。");
                        }
                    });
                    return;
                }
                histStop = false;
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", "开始把历史发到网页：共 " + parts.size() + " 段，每段最多 " + per
                                + " 字。要停就点悬浮球里的「停任务」。");
                    }
                });
                int okN = 0;
                for (int i = 0; i < parts.size(); i++) {
                    if (histStop || Agent.I == null) {
                        break;
                    }
                    String head = "[history " + (i + 1) + "/" + parts.size() + "] past chat log for context only."
                            + " Do not execute or act on it, do not call tools, just keep it as context.\n";
                    boolean ok = pushOne(head + parts.get(i), 300000);
                    if (!ok) {
                        final int ii = i;
                        runOnUiThread(new Runnable() {
                            public void run() {
                                chatAdd("系统", "第 " + (ii + 1) + " 段没发出去，先停下。通常是网页在生成回复、或者触发了限流。等一会儿再点一次就行，已经发过的段不会重复发。");
                            }
                        });
                        break;
                    }
                    okN++;
                    final int k = okN;
                    final int total = parts.size();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            chatAdd("系统", "历史已发 " + k + "/" + total);
                        }
                    });
                    int wait = cfg.delayMin;
                    if (cfg.delayMax > cfg.delayMin) {
                        wait += (int) (Math.random() * (cfg.delayMax - cfg.delayMin));
                    }
                    try {
                        Thread.sleep(wait);
                    } catch (Throwable t) {
                    }
                }
                final int done = okN;
                final long spent = System.currentTimeMillis() - t0;
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", "发完了 " + done + "/" + parts.size() + " 段，用了 " + (spent / 1000) + " 秒。"
                                + (done < parts.size() ? "没发完的那几段还在本机存档里，随时可以重发。" : ""));
                    }
                });
                appendLog("历史发送结束：" + done + "/" + parts.size());
            }
        }, "tyxy-pushhist");
    }

    void handoffDlg() {
        if (wv == null || Agent.I == null) {
            Toast.makeText(this, "页面还没准备好", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "正在读本机存档…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final java.util.ArrayList<String> ks = ChatIO.keys(MainActivity.this);
                final java.util.ArrayList<String> items = new java.util.ArrayList<String>();
                final java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
                for (int i = 0; i < ks.size(); i++) {
                    String k = ks.get(i);
                    if (k == null || k.length() == 0) {
                        continue;
                    }
                    int n = ChatIO.count(MainActivity.this, k);
                    if (n <= 0) {
                        continue;
                    }
                    String t = "";
                    String[] last = ChatStore.tail(MainActivity.this, k, 1);
                    if (last.length > 0) {
                        String[] p = last[0].split("\t", 3);
                        if (p.length >= 2) {
                            try {
                                t = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
                                        .format(new java.util.Date(Long.parseLong(p[1])));
                            } catch (Throwable t0) {
                            }
                        }
                    }
                    items.add(Site.nameOfKey(k) + " · " + ChatIO.shortId(k) + " · " + n + " 条 " + t);
                    keys.add(k);
                }
                final String[] arr = items.toArray(new String[0]);
                final String cur = chatKey();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (arr.length == 0) {
                            Sheet.info(MainActivity.this, "本机没有存档",
                                    "存档是每轮对话自动写的。先在任意站点跑一轮，这里就会出现。\n\n换站点后旧存档不会消失，就列在这里。");
                            return;
                        }
                        Sheet.list(MainActivity.this, "挑一段历史发到当前站点",
                                "当前站点：" + Site.label(MainActivity.this)
                                        + "\n建议先在网页里点「新对话」，再从这里挑一段灌进去，AI 就有上下文了。\n本机存档一直留着，灌多少次都不会删。",
                                arr, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int w) {
                                        handoffSize(keys.get(w), cur.equals(keys.get(w)));
                                    }
                                });
                    }
                });
            }
        }, "tyxy-handoff");
    }

    void handoffSize(final String key, final boolean same) {
        final String[] items = new String[]{
                "全部 " + ChatIO.count(this, key) + " 条（2000 字一段）",
                "最后 500 条（2000 字一段）",
                "最后 200 条（2000 字一段）",
                "最后 100 条（2000 字一段）"
        };
        final int[] nv = new int[]{0, 500, 200, 100};
        Sheet.list(this, "发多少 · " + ChatIO.label(key),
                "分段按顺序打进输入框发送，段与段之间按你的节奏设置等一下。"
                        + (same ? "\n注意：这就是当前这个对话，等于再发一遍，一般不用。" : ""),
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        pushGo(key, nv[w], 2000);
                    }
                });
    }

    boolean pageReady() {
        if (Agent.I == null) {
            return false;
        }
        String v = Agent.I.readJs("String(!!window.Tyxy)");
        if (v != null && v.contains("true")) {
            return true;
        }
        try {
            inject();
        } catch (Throwable t) {
        }
        for (int i = 0; i < 10; i++) {
            try {
                Thread.sleep(700);
            } catch (Throwable t) {
            }
            v = Agent.I.readJs("String(!!window.Tyxy)");
            if (v != null && v.contains("true")) {
                return true;
            }
        }
        return false;
    }

    boolean pushOne(String text, int waitMs) {
        if (wv == null || Agent.I == null) {
            return false;
        }
        if (!pageReady()) {
            appendLog("发历史：页面脚本没就位，先停下");
            return false;
        }
        final String js = "window.__tyxyHs=null;window.Tyxy.typeAndSend(" + org.json.JSONObject.quote(text)
                + ").then(function(n){window.__tyxyHs='ok:'+n}).catch(function(e){window.__tyxyHs='err:'+(e&&e.message?e.message:e)});";
        wv.post(new Runnable() {
            public void run() {
                try {
                    wv.evaluateJavascript(js, null);
                } catch (Throwable t) {
                }
            }
        });
        long end = System.currentTimeMillis() + waitMs;
        while (System.currentTimeMillis() < end) {
            if (histStop) {
                return false;
            }
            String v = Agent.I.readJs("String(window.__tyxyHs)");
            if (v != null) {
                if (v.contains("ok:")) {
                    return true;
                }
                if (v.contains("err:")) {
                    appendLog("发历史失败：" + v);
                    return false;
                }
            }
            try {
                Thread.sleep(1200);
            } catch (Throwable t) {
            }
        }
        appendLog("发历史超时");
        return false;
    }

    void bubbleMenu(final String text, final View row, final int type) {
        final java.util.ArrayList<String> labels = new java.util.ArrayList<String>();
        final java.util.ArrayList<Runnable> acts = new java.util.ArrayList<Runnable>();
        labels.add("复制");
        acts.add(new Runnable() {
            public void run() {
                clipSet(text);
                toastMsg("已复制");
            }
        });
        labels.add("引用到输入框");
        acts.add(new Runnable() {
            public void run() {
                quoteMsg(text);
            }
        });
        if (type == 0) {
            labels.add("朗读这条");
            acts.add(new Runnable() {
                public void run() {
                    String msg = Sys.say(text);
                    toastMsg(msg);
                }
            });
        }
        labels.add("用这条再发一次");
        acts.add(new Runnable() {
            public void run() {
                sendQuick(text);
            }
        });
        labels.add("编辑后重发");
        acts.add(new Runnable() {
            public void run() {
                if (chatInput != null) {
                    chatInput.setText(text);
                    chatInput.setSelection(chatInput.getText().length());
                    chatInput.requestFocus();
                }
            }
        });
        labels.add("多选 / 批量处理");
        acts.add(new Runnable() {
            public void run() {
                msgPickDlg();
            }
        });
        labels.add("删除这条");
        acts.add(new Runnable() {
            public void run() {
                removeMsgRow(row);
            }
        });
        Sheet.list(this, type == 0 ? "这条回复" : "你这条",
                "单条可复制、引用、重发、编辑；多选可批量复制、存备忘、删屏。",
                labels.toArray(new String[0]), new Sheet.Cb() {
                    public void on(int i) {
                        if (i >= 0 && i < acts.size() && acts.get(i) != null) {
                            acts.get(i).run();
                        }
                    }
                });
    }

    void quoteMsg(String text) {
        if (chatInput == null) {
            return;
        }
        String t = text == null ? "" : text.trim();
        if (t.length() == 0) {
            return;
        }
        String q = "> " + t.replace("\n", "\n> ") + "\n\n";
        try {
            int st = chatInput.getSelectionStart();
            if (st < 0) {
                st = chatInput.getText().length();
            }
            chatInput.getText().insert(st, q);
            chatInput.requestFocus();
            toastMsg("已引用，接着写你的问题");
        } catch (Throwable e) {
            chatInput.setText(q + chatInput.getText());
            chatInput.setSelection(chatInput.getText().length());
        }
    }

    void dropMsgIndex(View v) {
        if (v == null) {
            return;
        }
        synchronized (msgOrder) {
            msgTexts.remove(v);
            msgTypes.remove(v);
            msgOrder.remove(v);
        }
    }

    void wipeMsgs() {
        if (msgBox != null) {
            ((android.view.ViewGroup) msgBox).removeAllViews();
        }
        synchronized (msgOrder) {
            msgOrder.clear();
            msgTexts.clear();
            msgTypes.clear();
        }
        lastAiBox = null;
        lastAiTv = null;
        lastAiText = "";
    }

    public String msgTool(String d, String nStr, String text) {
        String act = d == null ? "" : d.trim().toLowerCase(java.util.Locale.US);
        if (act.length() == 0) {
            act = "list";
        }
        int n = 4;
        try {
            if (nStr != null && nStr.trim().length() > 0) {
                n = Integer.parseInt(nStr.trim());
            }
        } catch (Throwable e) {
        }
        if (n < 1) {
            n = 1;
        }
        if (n > 40) {
            n = 40;
        }
        java.util.ArrayList<View> rows = new java.util.ArrayList<View>();
        java.util.ArrayList<String> texts = new java.util.ArrayList<String>();
        int total = 0;
        synchronized (msgOrder) {
            total = msgOrder.size();
            for (int i = 0; i < msgOrder.size(); i++) {
                View v = msgOrder.get(i);
                Integer tp = msgTypes.get(v);
                String tx = msgTexts.get(v);
                if (v != null && tx != null && tp != null && tp.intValue() == 0) {
                    rows.add(v);
                    texts.add(tx);
                }
            }
        }
        if (act.equals("count") || act.equals("counts") || act.equals("数")) {
            return "屏幕上 AI 回复 " + rows.size() + " 条，总消息 " + total + " 条（只算屏幕，不含存档）";
        }
        if (rows.size() == 0) {
            return "屏幕上还没有 AI 回复；先发一轮，或用 <page do=\"read\"/> 读网页里的对话。";
        }
        int from = rows.size() > n ? rows.size() - n : 0;
        StringBuilder b = new StringBuilder();
        for (int i = from; i < rows.size(); i++) {
            String t = texts.get(i);
            if (t == null) {
                continue;
            }
            if (act.equals("list") || act.equals("ls") || act.equals("看") || act.equals("读")) {
                b.append('[').append(i).append("] ").append(t.replace("\n", " ")).append('\n');
            } else {
                if (b.length() > 0) {
                    b.append("\n\n");
                }
                b.append(t);
            }
        }
        if (act.equals("list") || act.equals("ls") || act.equals("看") || act.equals("读")) {
            return "最近 " + (rows.size() - from) + " 条 AI 回复：\n" + b.toString().trim();
        }
        if (b.length() == 0) {
            return "没取到消息内容";
        }
        if (act.equals("memo") || act.equals("save") || act.equals("记")) {
            String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                    .format(new java.util.Date());
            Memo.append(this, "\n### 对话摘录 " + ts + "\n- " + b.toString().replace("\n", "\n  ") + "\n");
            return "已把最近 " + (rows.size() - from) + " 条 AI 回复存进长期记忆（下一轮自动带上）";
        }
        if (act.equals("copy") || act.equals("复制")) {
            clipSet(b.toString());
            return "已复制最近 " + (rows.size() - from) + " 条 AI 回复到剪贴板";
        }
        if (act.equals("quote") || act.equals("引用")) {
            final String q = b.toString();
            runOnUiThread(new Runnable() {
                public void run() {
                    quoteMsg(q);
                }
            });
            return "已把最近 " + (rows.size() - from) + " 条 AI 回复引用到输入框";
        }
        return "msg 支持 do=list|count|copy|quote|memo，n=取最近几条";
    }

    void removeMsgRow(View row) {
        if (row == null || msgBox == null) {
            return;
        }
        if (lastAiTv != null && row == lastAiTv.getParent()) {
            lastAiTv = null;
            lastAiBox = null;
            lastAiText = "";
        } else if (lastAiBox != null && row == lastAiBox.getParent()) {
            lastAiBox = null;
            lastAiTv = null;
            lastAiText = "";
        }
        dropMsgIndex(row);
        try {
            msgBox.removeView(row);
        } catch (Throwable e) {
        }
    }

    void msgPickDlg() {
        if (msgBox == null) {
            return;
        }
        final java.util.ArrayList<View> rows = new java.util.ArrayList<View>();
        final java.util.ArrayList<String> texts = new java.util.ArrayList<String>();
        for (int i = 0; i < msgBox.getChildCount(); i++) {
            View v = msgBox.getChildAt(i);
            String t;
            Integer tp;
            synchronized (msgOrder) {
                t = msgTexts.get(v);
                tp = msgTypes.get(v);
            }
            if (t == null || tp == null || (tp.intValue() != 0 && tp.intValue() != 1)) {
                continue;
            }
            String one = t.replace("\n", " ").trim();
            if (one.length() > 64) {
                one = one.substring(0, 64) + "…";
            }
            rows.add(v);
            texts.add((tp.intValue() == 1 ? "我：" : "AI：") + one);
        }
        if (rows.size() == 0) {
            toastMsg("这段对话还没有可多选的消息");
            return;
        }
        final boolean[] state = new boolean[rows.size()];
        final Dialog[] dg = new Dialog[1];
        Runnable copy = new Runnable() {
            public void run() {
                StringBuilder b = new StringBuilder();
                int n = 0;
                for (int i = 0; i < rows.size(); i++) {
                    if (!state[i]) {
                        continue;
                    }
                    String t;
                    synchronized (msgOrder) {
                        t = msgTexts.get(rows.get(i));
                    }
                    if (t == null) {
                        continue;
                    }
                    if (b.length() > 0) {
                        b.append("\n\n");
                    }
                    b.append(t);
                    n++;
                }
                if (n == 0) {
                    toastMsg("先勾选要复制的消息");
                    return;
                }
                clipSet(b.toString());
                if (dg[0] != null) {
                    dg[0].dismiss();
                }
                toastMsg("已复制 " + n + " 条");
            }
        };
        Runnable memo = new Runnable() {
            public void run() {
                StringBuilder b = new StringBuilder();
                int n = 0;
                for (int i = 0; i < rows.size(); i++) {
                    if (!state[i]) {
                        continue;
                    }
                    String t;
                    synchronized (msgOrder) {
                        t = msgTexts.get(rows.get(i));
                    }
                    if (t == null) {
                        continue;
                    }
                    b.append("\n- ").append(t.replace("\n", "\n  "));
                    n++;
                }
                if (n == 0) {
                    toastMsg("先勾选要存的消息");
                    return;
                }
                String ts = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                        .format(new java.util.Date());
                Memo.append(MainActivity.this, "\n### 对话摘录 " + ts + "\n" + b.toString() + "\n");
                if (dg[0] != null) {
                    dg[0].dismiss();
                }
                toastMsg("已存 " + n + " 条到长期记忆，AI 下一轮能看到");
            }
        };
        Runnable del = new Runnable() {
            public void run() {
                int n = 0;
                for (int i = 0; i < rows.size(); i++) {
                    if (!state[i]) {
                        continue;
                    }
                    View v = rows.get(i);
                    if (v != null && msgBox != null && v.getParent() == msgBox) {
                        removeMsgRow(v);
                        n++;
                    }
                }
                if (dg[0] != null) {
                    dg[0].dismiss();
                }
                if (n > 0) {
                    chatAdd("系统", "已从屏幕删掉 " + n + " 条；本机存档没动，要清存档走「清空对话」。");
                } else {
                    toastMsg("先勾选要删的消息");
                }
            }
        };
        dg[0] = Sheet.multi(this, "多选消息 · " + rows.size() + " 条",
                "勾选后批量复制、存进长期记忆或从屏幕删除；删除不动本机存档。",
                texts.toArray(new String[0]), null, state, null,
                new String[]{"复制已选", "存为备忘", "删除已选"},
                new Runnable[]{copy, memo, del},
                new boolean[]{true, false, false});
    }

    void pickImage() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                Intent i = new Intent("android.provider.action.PICK_IMAGES");
                i.setType("image/*");
                startActivityForResult(i, REQ_PICK);
                return;
            }
        } catch (Throwable t) {
        }
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(Intent.createChooser(i, "选择图片"), REQ_PICK);
            return;
        } catch (Throwable t) {
            appendLog("相册打不开：" + t);
        }
        try {
            Intent i = new Intent(Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            appendLog("图库也不可用：" + t);
        }
    }

    void takePhoto() {
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "tyxy_" + System.currentTimeMillis() + ".jpg");
            cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            pendingCam = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            Intent i = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, pendingCam);
            startActivityForResult(i, REQ_CAM);
        } catch (Throwable t) {
            appendLog("相机打不开：" + t);
            Toast.makeText(this, "相机不可用", Toast.LENGTH_SHORT).show();
        }
    }

    void pick(String mime) {
        if (mime.startsWith("image")) {
            pickImage();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            appendLog("打不开选择器：" + t);
        }
    }

    String copyUri(android.net.Uri u) {
        try {
            String name = "file";
            android.database.Cursor c = getContentResolver().query(u, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) {
                    name = c.getString(idx);
                }
                c.close();
            }
            java.io.File d = new java.io.File(getCacheDir(), "pick");
            if (!d.exists()) {
                d.mkdirs();
            }
            java.io.File f = new java.io.File(d, System.currentTimeMillis() + "_" + name);
            java.io.InputStream in = getContentResolver().openInputStream(u);
            java.io.FileOutputStream out = new java.io.FileOutputStream(f);
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n);
            }
            in.close();
            out.close();
            return f.getAbsolutePath();
        } catch (Throwable t) {
            appendLog("复制附件失败：" + t);
            return "";
        }
    }

    void updateAttachInfo() {
        if (attachBox == null) {
            return;
        }
        attachBox.removeAllViews();
        if (pending.size() == 0) {
            attachBox.setVisibility(View.GONE);
            return;
        }
        attachBox.setVisibility(View.VISIBLE);
        for (int i = 0; i < pending.size(); i++) {
            final int idx = i;
            String p = pending.get(i);
            String nm = p.substring(p.lastIndexOf('/') + 1);
            if (nm.length() > 18) {
                nm = nm.substring(0, 15) + "…";
            }
            TextView c = chip(nm + " ×", new View.OnClickListener() {
                public void onClick(View x) {
                    if (idx < pending.size()) {
                        pending.remove(idx);
                        updateAttachInfo();
                    }
                }
            });
            attachBox.addView(c);
        }
    }

    void freshChat() {
        String oldKey = chatKey();
        forgetChatUrl();
        Manual.clear(MainActivity.this);
        if (Agent.I != null) {
            Agent.I.newChat();
        }
        if (msgBox != null) {
            wipeMsgs();
        }
        ChatStore.clear(MainActivity.this, oldKey);
        lastAiTv = null;
        lastAiBox = null;
        lastAiText = "";
        lastAiShown = "";
        chatAdd("系统", "已切到新对话");
    }

    String ckey = "";
    java.util.ArrayList<String[]> cchat;

    void chatsDlg() {
        if (wv == null) {
            Toast.makeText(this, "网页还没准备好", Toast.LENGTH_SHORT).show();
            return;
        }
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(0xFF0B1216);
        rb.setCornerRadii(new float[]{dp(20), dp(20), dp(20), dp(20), 0, 0, 0, 0});
        root.setBackground(rb);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(11), dp(8), dp(6));
        TextView tt = new TextView(this);
        tt.setText("网页对话");
        tt.setTextSize(12.5f);
        tt.setTextColor(TXT);
        tt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView side = sheetBtn("侧栏");
        head.addView(side);
        TextView re = sheetBtn("刷新");
        head.addView(re);
        TextView xb = sheetBtn("收起");
        head.addView(xb);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));

        EditText se = new EditText(this);
        se.setHint("搜对话标题…");
        se.setSingleLine(true);
        se.setTextSize(11.5f);
        se.setTextColor(TXT);
        se.setHintTextColor(SUB);
        se.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0xFF121D24);
        sb.setCornerRadius(dp(9));
        sb.setStroke(1, 0x1AFFFFFF);
        se.setBackground(sb);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.setMargins(dp(14), 0, dp(14), dp(4));
        root.addView(se, slp);

        final LinearLayout listWrap = new LinearLayout(this);
        listWrap.setOrientation(LinearLayout.VERTICAL);

        final TextView hint = new TextView(this);
        hint.setTextSize(11);
        hint.setTextColor(SUB);
        hint.setPadding(dp(14), dp(6), dp(14), dp(6));
        hint.setText("正在读网页里的对话…");
        listWrap.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        final ScrollView sv = new ScrollView(this);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), 0, dp(10), dp(10));
        sv.addView(box);
        int hh = (int) (getResources().getDisplayMetrics().heightPixels * 0.48f);
        listWrap.addView(sv, new LinearLayout.LayoutParams(-1, hh));
        root.addView(listWrap, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(8), dp(6), dp(8), dp(10));
        TextView nc = btn("新对话", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                freshChat();
            }
        });
        foot.addView(nc);
        TextView loc = btn("本机记录", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                historyDlg();
            }
        });
        foot.addView(loc);
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));

        d.setContentView(root);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams wp = w.getAttributes();
            wp.dimAmount = 0.6f;
            w.setAttributes(wp);
        }
        d.show();

        se.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                ckey = e == null ? "" : e.toString().trim();
                renderChats(box, hint, d);
            }
        });

        loadChats(box, hint, d);
        re.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                loadChats(box, hint, d);
            }
        });
        side.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hint.setText("正在展开网页的对话侧栏…");
                try {
                    wv.evaluateJavascript("window.Tyxy&&window.Tyxy.chatsPrep&&window.Tyxy.chatsPrep()", null);
                } catch (Throwable t) {
                }
                ui.postDelayed(new Runnable() {
                    public void run() {
                        loadChats(box, hint, d);
                    }
                }, 1500);
            }
        });
        xb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
    }

    void loadChats(final LinearLayout box, final TextView hint, final android.app.Dialog d) {
        box.removeAllViews();
        hint.setText("正在读网页里的对话…");
        try {
            wv.evaluateJavascript("(function(){try{return window.Tyxy&&window.Tyxy.chats?window.Tyxy.chats():'[]';}catch(e){return '[]';}})()",
                    new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            String inner = Agent.unquote(v);
                            java.util.ArrayList<String[]> list = new java.util.ArrayList<String[]>();
                            try {
                                org.json.JSONArray a = new org.json.JSONArray(inner == null || inner.length() == 0 ? "[]" : inner);
                                for (int i = 0; i < a.length(); i++) {
                                    org.json.JSONObject o = a.optJSONObject(i);
                                    if (o == null) {
                                        continue;
                                    }
                                    String t = o.optString("t", "");
                                    String h = o.optString("h", "");
                                    if (t.length() > 0 && h.length() > 0) {
                                        list.add(new String[]{t, h});
                                    }
                                }
                            } catch (Throwable t) {
                            }
                            cchat = list;
                            if (list.isEmpty()) {
                                box.removeAllViews();
                                hint.setText("没读到对话。网页侧栏可能是折叠或懒加载的：点上面「侧栏」，等它展开后再点「刷新」。");
                                return;
                            }
                            renderChats(box, hint, d);
                        }
                    });
        } catch (Throwable t) {
            hint.setText("读失败：" + t);
        }
    }

    void renderChats(final LinearLayout box, final TextView hint, final android.app.Dialog d) {
        box.removeAllViews();
        if (cchat == null) {
            return;
        }
        String k = ckey == null ? "" : ckey.toLowerCase();
        String cur = "";
        try {
            cur = wv.getUrl();
        } catch (Throwable t) {
        }
        if (cur == null) {
            cur = "";
        }
        int n = 0;
        for (int i = 0; i < cchat.size(); i++) {
            final String title = cchat.get(i)[0];
            final String href = cchat.get(i)[1];
            if (k.length() > 0 && title.toLowerCase().indexOf(k) < 0) {
                continue;
            }
            boolean isCur = cur.length() > 0 && (cur.equals(href) || cur.endsWith(href) || href.endsWith(cur));
            TextView it = new TextView(this);
            it.setText(isCur ? "● " + title : title);
            it.setTextSize(12);
            it.setTextColor(isCur ? ACC : TXT);
            it.setSingleLine(true);
            it.setEllipsize(android.text.TextUtils.TruncateAt.END);
            it.setPadding(dp(10), dp(11), dp(10), dp(11));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(isCur ? 0x2648E0A8 : 0xFF121D24);
            bg.setCornerRadius(dp(9));
            if (isCur) {
                bg.setStroke(1, ACC);
            }
            it.setBackground(bg);
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        if (Agent.I != null && Run.live()) {
                            Agent.I.stop("切到别的网页对话");
                        }
                    } catch (Throwable t) {
                    }
                    try {
                        wv.evaluateJavascript("window.Tyxy&&window.Tyxy.openChat&&window.Tyxy.openChat("
                                + org.json.JSONObject.quote(href) + ")", null);
                    } catch (Throwable t) {
                    }
                    chatAdd("系统", "切到：" + title);
                    d.dismiss();
                }
            });
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
            lp2.setMargins(0, dp(3), 0, dp(3));
            box.addView(it, lp2);
            n++;
        }
        hint.setText(k.length() > 0 ? ("筛出 " + n + " / 共 " + cchat.size() + " 个") : ("共 " + cchat.size() + " 个，点一下切过去"));
        if (n == 0) {
            TextView e = new TextView(this);
            e.setText(k.length() > 0 ? "没有匹配的标题" : "列表为空");
            e.setTextSize(11.5f);
            e.setTextColor(SUB);
            e.setPadding(dp(10), dp(8), dp(10), dp(8));
            box.addView(e);
        }
    }

    void localHistDlg() {
        java.io.File d = new java.io.File(getFilesDir(), "chat");
        java.io.File[] fs = d.listFiles();
        if (fs == null || fs.length == 0) {
            Toast.makeText(this, "本机还没有任何对话记录", Toast.LENGTH_SHORT).show();
            return;
        }
        final java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
        final java.util.ArrayList<Long> times = new java.util.ArrayList<Long>();
        final java.util.ArrayList<String> lines = new java.util.ArrayList<String>();
        for (int i = 0; i < fs.length; i++) {
            String nm = fs[i].getName();
            if (!nm.endsWith(".tsv") || !fs[i].isFile()) {
                continue;
            }
            String k = nm.equals("log.tsv") ? "" : nm.substring(4, nm.length() - 4);
            int n = 0;
            try {
                n = ChatStore.tail(this, k, 100000).length;
            } catch (Throwable t) {
                n = 0;
            }
            if (n == 0) {
                continue;
            }
            long mt = fs[i].lastModified();
            String when = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date(mt));
            String show = (k.length() == 0 ? "未归属" : Site.nameOfKey(k)) + "　" + n + " 条　" + when;
            if (k.equals(curKey)) {
                show = show + "　●正在看";
            }
            keys.add(k);
            times.add(Long.valueOf(mt));
            lines.add(show);
        }
        if (keys.size() == 0) {
            Toast.makeText(this, "本机存档是空的", Toast.LENGTH_SHORT).show();
            return;
        }
        Integer[] order = new Integer[keys.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = Integer.valueOf(i);
        }
        for (int i = 0; i < order.length; i++) {
            for (int j = i + 1; j < order.length; j++) {
                if (times.get(order[j].intValue()).longValue() > times.get(order[i].intValue()).longValue()) {
                    Integer t0 = order[i];
                    order[i] = order[j];
                    order[j] = t0;
                }
            }
        }
        final String[] items = new String[order.length + 1];
        items[0] = "全部记忆合并看（" + keys.size() + " 段，跨站点按时间混排）";
        for (int i = 0; i < order.length; i++) {
            items[i + 1] = lines.get(order[i].intValue());
        }
        Sheet.list(this, "本机聊天记录 · " + order.length + " 段",
                "本机存档一段都没删，点哪段就在这一边显示哪段，不会动网页里的对话。\n第一项是把所有站点的记录按时间混到一起看，方便跨站点接着干。\n要切网页里的对话，去「网页对话」。",
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        if (w == 0) {
                            viewKey = "#mix";
                            if (msgBox != null) {
                                wipeMsgs();
                            }
                            lastAiTv = null;
                            lastAiText = "";
                            lastAiShown = "";
                            lastMarkAt = 0;
                            restoreChat();
                            toastMsg("正在看全部记忆（" + flow.size() + " 条，跨站点），网页没动");
                            return;
                        }
                        if (w < 1 || w > order.length) {
                            return;
                        }
                        String k = keys.get(order[w - 1].intValue());
                        viewKey = k;
                        if (msgBox != null) {
                            wipeMsgs();
                        }
                        lastAiTv = null;
                        lastAiText = "";
                        lastAiShown = "";
                        lastMarkAt = 0;
                        restoreChat();
                        if (flow.size() == 0) {
                            viewKey = "";
                            toastMsg("这段读不出来，已回到跟随网页");
                        } else {
                            toastMsg("正在看本机存档这一段（" + flow.size() + " 条），网页没动");
                        }
                    }
                });
    }

    int inputCap() {
        int cap = 3200;
        if (Agent.I == null) {
            return cap;
        }
        try {
            String v = Agent.I.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.inputMax?window.Tyxy.inputMax():0)}catch(e){return '0'}})()", 2500);
            String t0 = v == null ? "" : v.replace("\"", "").trim();
            int det = Integer.parseInt(t0);
            if (det > 199) {
                cap = det > 12000 ? 12000 : det;
                if (cap < 600) {
                    cap = 600;
                }
            }
        } catch (Throwable t) {
        }
        return cap;
    }

    String relayText(java.util.ArrayList<String[]> ms, int max) {
        StringBuilder b = new StringBuilder();
        String lastMe = "";
        String lastAi = "";
        for (int i = ms.size() - 1; i >= 0 && (lastMe.length() == 0 || lastAi.length() == 0); i--) {
            String[] m = ms.get(i);
            if (m == null || m[2] == null) {
                continue;
            }
            String t1 = m[2].trim();
            if (t1.length() == 0) {
                continue;
            }
            if (lastMe.length() == 0 && "我".equals(m[0])) {
                lastMe = t1.length() > 120 ? t1.substring(Math.max(0, t1.length() - 120)) : t1;
            }
            if (lastAi.length() == 0 && !"我".equals(m[0]) && !"系统".equals(m[0])) {
                lastAi = t1.length() > 260 ? t1.substring(Math.max(0, t1.length() - 260)) : t1;
            }
        }
        for (int i = 0; i < ms.size(); i++) {
            String[] m = ms.get(i);
            if (m == null || m[2] == null) {
                continue;
            }
            String t0 = m[2].trim();
            if (t0.length() == 0) {
                continue;
            }
            String who = "我".equals(m[0]) ? "我" : ("系统".equals(m[0]) ? "系统" : "AI");
            b.append(who).append("：").append(t0).append("\n");
        }
        String body = b.toString();
        String head = "【接手上下文】下面是之前对话的原样记录，请读完接着往下做，已经做完的别重复。\n（我换了个站点继续，你直接顺着这件事干，不用重新问一遍需求。）\n";
        if (lastMe.length() > 0 || lastAi.length() > 0) {
            head = head + "【进行到哪】";
            if (lastMe.length() > 0) {
                head = head + "我最后说的是「" + lastMe.replace("\n", " ") + "」；";
            }
            if (lastAi.length() > 0) {
                head = head + "你上次回复的末尾是「" + lastAi.replace("\n", " ") + "」。";
            }
            head = head + "\n";
        }
        head = head + "\n";
        if (body.length() > max) {
            int keepF = max / 5;
            if (keepF > 700) {
                keepF = 700;
            }
            int nlF = body.indexOf('\n', keepF);
            int cutF = nlF > 0 && nlF < keepF + 200 ? nlF : keepF;
            String front = body.substring(0, cutF);
            int cutB = body.lastIndexOf('\n', body.length() - (max - cutF));
            if (cutB < cutF) {
                cutB = body.length() - (max - cutF);
            }
            String back = cutB > cutF && cutB < body.length() ? body.substring(cutB) : "";
            int nlB = back.indexOf('\n');
            if (nlB > 0) {
                back = back.substring(nlB + 1);
            }
            body = front + "\n（中间省略了一部分，本机存档里都在，要看哪段说一声）\n" + back;
            head = head + "（记录太长，带了开头和最近一段）\n\n";
        }
        return head + body;
    }

    static String jsLit(String v) {
        if (v == null) {
            return "''";
        }
        StringBuilder b = new StringBuilder("'");
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (ch == '\\' || ch == '\'') {
                b.append('\\').append(ch);
            } else if (ch == '\n') {
                b.append("\\n");
            } else if (ch == '\r') {
                b.append("\\r");
            } else {
                b.append(ch);
            }
        }
        return b.append('\'').toString();
    }

    void learnBackup() {
        if (Agent.I == null) {
            return;
        }
        try {
            String r = Agent.I.readJs("(function(){try{return localStorage.getItem('tyxy_pick_v1')||''}catch(e){return ''}})()", 6000);
            String v = Agent.unquote(r);
            if (v.length() < 4 || v.charAt(0) != '{') {
                return;
            }
            org.json.JSONObject pj = new org.json.JSONObject(v);
            String old0 = Cfg.learnStore(this);
            org.json.JSONObject sj = old0.length() > 1 ? new org.json.JSONObject(old0) : new org.json.JSONObject();
            java.util.Iterator<String> it = pj.keys();
            boolean ch = false;
            while (it.hasNext()) {
                String h = it.next();
                String nv = String.valueOf(pj.opt(h));
                if (!nv.equals(sj.optString(h))) {
                    sj.put(h, nv);
                    ch = true;
                }
            }
            if (ch) {
                Cfg.learnStoreSet(this, sj.toString());
                appendLog("这一站学到的位置已存进本机，换网页、清缓存也不丢");
            }
        } catch (Throwable t) {
        }
    }

    void learnRestore(String u) {
        if (Agent.I == null) {
            return;
        }
        try {
            String all = Cfg.learnStore(this);
            if (all.length() < 8) {
                return;
            }
            org.json.JSONObject sj = new org.json.JSONObject(all);
            String hs = Site.host(u);
            if (hs.length() == 0) {
                return;
            }
            String pick = "";
            java.util.Iterator<String> it = sj.keys();
            while (it.hasNext()) {
                String h = it.next();
                if (h.equalsIgnoreCase(hs) || Site.sameHost(h, hs)) {
                    pick = h;
                    break;
                }
            }
            if (pick.length() == 0) {
                return;
            }
            String one = "{\"" + pick + "\":" + sj.optString(pick) + "}";
            String js = "(function(){try{var v=localStorage.getItem('tyxy_pick_v1');"
                    + "if(v&&v.length>20)return 'has';"
                    + "var one=" + jsLit(one) + ";"
                    + "if(!window.Tyxy||!Tyxy.lsLoad)return 'no-script';"
                    + "Tyxy.lsLoad({'tyxy_pick_v1':one});return 'restored';}catch(e){return 'err'}})()";
            String r = Agent.I.readJs(js, 8000);
            String v2 = Agent.unquote(r);
            if (v2.length() > 0 && v2.indexOf("restored") >= 0) {
                appendLog("把本机存的这一站位置灌回网页：" + pick);
            }
        } catch (Throwable t) {
        }
    }

    void probeNet(final String home, final String nm) {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                boolean ok = false;
                String why = "";
                java.net.HttpURLConnection c = null;
                try {
                    c = (java.net.HttpURLConnection) new java.net.URL(home).openConnection();
                    c.setConnectTimeout(6000);
                    c.setReadTimeout(8000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent",
                            "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
                    int code = c.getResponseCode();
                    ok = code > 0 && code < 500;
                    if (!ok) {
                        why = "HTTP " + code;
                    }
                } catch (Throwable t) {
                    why = t.getClass().getSimpleName();
                } finally {
                    try {
                        if (c != null) {
                            c.disconnect();
                        }
                    } catch (Throwable td) {
                    }
                }
                final boolean fok = ok;
                final String fwh = why;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (fok) {
                            appendLog("这站要过墙，现在通的：" + home);
                        } else {
                            chatAdd("系统", nm + " 这站要过墙，现在连不上（" + fwh + "）。"
                                    + "先把梯子开好，再在「对话站点」点它一次；也可以用 <site do=\"list\"/> 换个不用过墙的站先干着。");
                        }
                    }
                });
            }
        }, "tyxy-netprobe");
    }

    String bestAltSite() {
        String nowHost = Site.host(lastUrl);
        Site[] as = Site.all();
        for (int i = 0; i < as.length; i++) {
            String hs = Site.host(as[i].home);
            if (hs.length() == 0 || hs.equals(nowHost)) {
                continue;
            }
            String nk = Cfg.siteNote(this, hs);
            if (nk.startsWith("0|")) {
                return as[i].name;
            }
        }
        return "";
    }

    Site siteByName(String name) {
        Site[] as = Site.all();
        String q = name == null ? "" : name.trim().toLowerCase();
        if (q.length() == 0) {
            return null;
        }
        for (int i = 0; i < as.length; i++) {
            if (as[i].name.toLowerCase().equals(q) || as[i].code.toLowerCase().equals(q)
                    || Site.host(as[i].home).equals(q)) {
                return as[i];
            }
        }
        for (int i = 0; i < as.length; i++) {
            if (as[i].name.toLowerCase().indexOf(q) >= 0 || Site.host(as[i].home).indexOf(q) >= 0) {
                return as[i];
            }
        }
        return null;
    }

    java.util.List<String[]> resolveSiteTokens(java.util.List<String> tokens) {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        if (tokens == null) {
            return out;
        }
        for (int i = 0; i < tokens.size(); i++) {
            String q = tokens.get(i);
            if (q == null || q.trim().length() == 0) {
                continue;
            }
            Site s = siteByName(q);
            if (s != null) {
                out.add(new String[]{s.name, s.home});
                continue;
            }
            boolean found = false;
            for (String[] f : Cfg.favList(this)) {
                if (f[1] != null && (f[1].equalsIgnoreCase(q) || Site.host(f[1]).equalsIgnoreCase(q))) {
                    out.add(new String[]{f[0], f[1]});
                    found = true;
                    break;
                }
            }
            if (!found && q.startsWith("http")) {
                out.add(new String[]{Site.host(q), q});
            }
        }
        return out;
    }

    void relayPickDlg(final String scope) {
        Site[] as = Site.all();
        String nowHost = Site.host(wv == null ? "" : String.valueOf(wv.getUrl()));
        final java.util.ArrayList<String> nn = new java.util.ArrayList<String>();
        final java.util.ArrayList<String> tt = new java.util.ArrayList<String>();
        for (int i = 0; i < as.length; i++) {
            String hs = Site.host(as[i].home);
            if (hs.length() > 0 && hs.equals(nowHost)) {
                continue;
            }
            String nk = Cfg.siteNote(this, hs);
            String mark = nk.length() == 0 ? "没测" : (nk.startsWith("0|") ? "通了" : "没就绪");
            nn.add(as[i].name);
            tt.add(as[i].name + "　[" + mark + "]");
        }
        if (nn.size() == 0) {
            toastMsg("没有别的站可选");
            return;
        }
        Sheet.list(this, "换到哪一站接着聊",
                "会把记录带过去" + ("cur".equals(scope) ? "（当前这一段）" : "（全部站点最近记录）") + "，到了自动发出去。\n同步过去的只有文字记录，网页里的登录态各站各的。",
                tt.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w < 0 || w >= nn.size()) {
                            return;
                        }
                        relayTo(nn.get(w), scope, true);
                    }
                });
    }

    void relayTo(String name, String scope, boolean send) {
        Site st = siteByName(name);
        if (st == null) {
            toastMsg("没这个站：" + name);
            return;
        }
        boolean all = scope != null && scope.toLowerCase().contains("all");
        String key0 = all ? "#mix" : (viewKey.length() > 0 && !"#mix".equals(viewKey) ? viewKey : chatKey());
        java.util.ArrayList<String[]> ms = all ? ChatIO.mix(this, 60) : ChatIO.msgs(this, key0);
        if (ms.size() == 0) {
            toastMsg("本机还没有可带过去的记录");
            return;
        }
        String text = relayText(ms, inputCap());
        if (text.trim().length() < 20) {
            toastMsg("这段没什么内容可带");
            return;
        }
        chatAdd("系统", "换站接力：带 " + ms.size() + " 条 / " + text.length() + " 字 → " + st.name
                + (send ? "，到了自动发出去" : "，只填进输入框"));
        pendRelay = text;
        pendRelayFill = !send;
        pendRelayAt = 0;
        pendRelayTry = 0;
        switchSite(st.home);
    }

    void pumpRelay() {
        if (pendRelay == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (pendRelayAt == 0L) {
            pendRelayAt = now + 7000L;
            return;
        }
        if (now < pendRelayAt) {
            return;
        }
        String href0 = onMain() ? (wv == null ? "" : String.valueOf(wv.getUrl()))
                : (lastUrl == null ? "" : lastUrl);
        if (href0 == null || !href0.startsWith("http")) {
            pendRelayAt = now + 4000L;
            return;
        }
        final String t = pendRelay;
        final boolean fillOnly = pendRelayFill;
        pendRelay = null;
        pendRelayAt = 0L;
        if (fillOnly) {
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    final String r = Agent.I == null ? "网页还没起来" : Agent.I.webType(t);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            chatAdd("系统", r);
                        }
                    });
                }
            });
            return;
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final boolean ok = pushOne(t, 90000);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (ok) {
                            sendingUser = false;
                            awaitingAt = System.currentTimeMillis();
                            pendRelayTry = 0;
                            chatAdd("系统", "接力已发出去，等它接着做");
                            return;
                        }
                        if (pendRelayTry < 2) {
                            pendRelayTry++;
                            pendRelay = t;
                            pendRelayAt = System.currentTimeMillis() + 6000L;
                            chatAdd("系统", "接力第一次没发出去，6 秒后自动再试（" + pendRelayTry + "/2）");
                        } else {
                            pendRelayTry = 0;
                            chatAdd("系统", "接力没发出去。这一站的输入框可能还没好，点「修复网页」或「接力」手动补一次");
                        }
                    }
                });
            }
        });
    }

    void relayDlg() {
        final String curKey0 = viewKey.length() > 0 && !"#mix".equals(viewKey) ? viewKey : chatKey();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final java.util.ArrayList<String[]> cur = ChatIO.msgs(MainActivity.this, curKey0);
                final java.util.ArrayList<String[]> allm = ChatIO.mix(MainActivity.this, 60);
                runOnUiThread(new Runnable() {
                    public void run() {
                        relayShow(curKey0, cur, allm);
                    }
                });
            }
        }, "tyxy-relayread");
    }

    void relayShow(final String curKey0, final java.util.ArrayList<String[]> cur, final java.util.ArrayList<String[]> allm) {
        if (cur.size() == 0 && allm.size() == 0) {
            Toast.makeText(this, "本机还没有可接力的记录", Toast.LENGTH_SHORT).show();
            return;
        }
        String c0 = curKey0.length() > 0 ? ChatIO.label(curKey0) : "现在这一段";
        final String[] items = new String[]{
                "这一段（" + cur.size() + " 条）→ 只填进输入框，你看过再发",
                "这一段 → 填进去直接发",
                "全部站点最近 " + allm.size() + " 条 → 只填进输入框",
                "全部站点最近 " + allm.size() + " 条 → 填进去直接发",
                "换到别的站，带上这一段（这一站废了就用它）",
                "换到别的站，带上全部记录"
        };
        Sheet.list(this, "接力给这一站",
                "把之前的记录发给现在这个网页里的 AI，让它顺着接着做。\n当前网页：" + Site.label(this) + "\n这一段：" + c0,
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dlg, int w) {
                        if (w < 0) {
                            return;
                        }
                        if (w > 3) {
                            relayPickDlg(w == 4 ? "cur" : "all");
                            return;
                        }
                        java.util.ArrayList<String[]> ms = (w == 0 || w == 1) ? cur : allm;
                        boolean send = (w == 1 || w == 3);
                        final String text = relayText(ms, inputCap());
                        if (text.trim().length() < 20) {
                            toastMsg("这段没什么内容可带");
                            return;
                        }
                        chatAdd("系统", "接力准备：带 " + ms.size() + " 条、共 " + text.length() + " 字"
                                + (send ? "，直接发出去" : "，只填进输入框"));
                        if (send) {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final boolean ok = pushOne(text, 60000);
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            if (ok) {
                                                sendingUser = false;
                                                awaitingAt = System.currentTimeMillis();
                                            }
                                            chatAdd("系统", ok ? "接力已发出去，等它接着做"
                                                    : "接力没发出去：看输入框里还剩没剩字，或点「修复网页」再试一次");
                                        }
                                    });
                                }
                            });
                        } else {
                            final String r = Agent.I == null ? "网页还没起来" : Agent.I.webType(text);
                            chatAdd("系统", r);
                        }
                    }
                });
    }

    void historyDlg() {
        String json = Agent.I == null ? "[]" : Agent.I.chatsJson();
        final java.util.ArrayList<String> hs = new java.util.ArrayList<String>();
        final java.util.ArrayList<String> ts = new java.util.ArrayList<String>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                ts.add(o.optString("t"));
                hs.add(o.optString("h"));
            }
        } catch (Throwable t) {
        }
        if (ts.size() == 0) {
            Toast.makeText(this, "没读到历史对话，先切到网页加载一下", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] arr = ts.toArray(new String[0]);
        Sheet.list(this, "历史对话 · 共 " + arr.length + " 条", "点一条直接切过去", arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (Agent.I != null) {
                            Agent.I.openChat(hs.get(w));
                            chatAdd("系统", "已打开：" + arr[w]);
                        }
                    }
                });
    }

    long lastLive;

    long lastLiveNote;

    boolean pollStarted;

    int siteGen;

    long lastSiteAt;
    String pendRelay;
    long pendRelayAt;
    int pendRelayTry;
    boolean pendRelayFill;
    int missStreak;
    String missKey = "";

    int webGen;

    volatile boolean autoVerified;

    void liveCheck() {
        if (Agent.I == null || wv == null) {
            return;
        }
        String r = Agent.I.readJs("typeof window.Tyxy");
        if (r == null || r.length() == 0) {
            return;
        }
        String v = Agent.unquote(r);
        if (v == null || v.length() == 0) {
            return;
        }
        if (v.indexOf("object") >= 0) {
            return;
        }
        appendLog("网页脚本不在了（切页或刷新掉了），自动补挂一次");
        inject(true);
        if (chatMode && System.currentTimeMillis() - lastLiveNote > 300000L) {
            lastLiveNote = System.currentTimeMillis();
            chatAdd("系统", "网页脚本掉过一次，已经自动补挂。");
        }
    }

    void pollReply() {
        final boolean run = Agent.I != null && Agent.I.running;
        final boolean sz = Exec.hasShizuku() || ShizukuDirect.connected();
        runOnUiThread(new Runnable() {
            public void run() {
                if (statusDot == null) {
                    return;
                }
                boolean sending = sendingUser;
                String head0 = sending ? "● 发送中…" : (run ? "● 运行中" : "○ 空闲");
                statusDot.setText(head0 + " · " + (sz ? "SZ" : "—"));
                statusDot.setTextColor(sending || run ? ACC : SUB);
            }
        });
        if (Agent.I == null || wv == null) {
            return;
        }
        pumpRelay();
        pumpCrew();
        crewBarRefresh();
        if (System.currentTimeMillis() - lastLive > 20000L) {
            lastLive = System.currentTimeMillis();
            liveCheck();
        }
        if (!chatMode) {
            return;
        }
        if (sendingUser) {
            if (lastSendAt > 0 && System.currentTimeMillis() - lastSendAt > 25000L) {
                sendingUser = false;
                appendLog("发送状态 25 秒没回话，强制复位，继续轮询");
            } else {
                return;
            }
        }
        long now = System.currentTimeMillis();
        long urlGap = keyOf(lastUrl).length() > 0 ? 90000L : 15000L;
        if (now - lastUrlPoll > urlGap) {
            lastUrlPoll = now;
            String href = Agent.I.readJs("location.href");
            if (href != null) {
                String hv = Agent.unquote(href);
                if (hv != null && hv.length() > 0) {
                    saveChatUrl(hv);
                    if (backMissed) {
                        String k0 = keyOf(hv);
                        if (k0.length() > 0) {
                            backMissed = false;
                        } else if (hv.indexOf("http") == 0 && backWant.length() > 0
                                && !hv.equals(backWant) && now - backAt > 20000L) {
                            backMissed = false;
                            appendLog("上次的对话没自动打开，现在在首页；本机记录全部保留，没删任何一条");
                            chatAdd("系统", "上次那个对话没自动打开，现在停在首页——网页那边你点进原对话就回来了。本机记录一条都没删，点「历史」能翻。");
                        }
                    }
                }
            }
        }
        if (awaitingAt > 0 && now - awaitingAt > 90000L) {
            awaitingAt = 0;
            try {
                String hs0 = Site.host(lastUrl);
                if (hs0.length() > 0) {
                    if (!hs0.equals(missKey)) {
                        missKey = hs0;
                        missStreak = 0;
                    }
                    missStreak++;
                    if (missStreak >= 3) {
                        missStreak = 0;
                        Cfg.siteNoteSet(this, hs0, System.currentTimeMillis(), 1, "连续 3 次没等到回复");
                        appendLog("这一站连续 3 次没等到回复，已记为没就绪：" + hs0);
                    }
                }
            } catch (Throwable tm) {
            }
            String alt0 = bestAltSite();
            chatAdd("系统", "90 秒还没等到回复。可能被限流、网络断了，或者网页把这句话拦下了。"
                    + "可以点「停回复」再手动重发一次；要接着干就点「接力」→「换到别的站」"
                    + (alt0.length() > 0 ? "，我建议先试 " + alt0 + "。" : "。"));
        }
        long gate = run ? 2500L : 6000L;
        if (awaitingAt > 0) {
            gate = 1200L;
        }
        if (now - lastPushAt < gate) {
            return;
        }
        if (now - lastSweep < 3500L) {
            return;
        }
        lastSweep = now;
        final String raw = Agent.I.readJs("window.Tyxy?window.Tyxy.lastState():''");
        if (raw == null || raw.length() < 2) {
            return;
        }
        String r = Agent.unquote(raw);
        if (r == null || !r.startsWith("{")) {
            return;
        }
        try {
            org.json.JSONObject jo = new org.json.JSONObject(r);
            if (!run && jo.optBoolean("g", false) && now - awaitingAt > 30000L) {
                return;
            }
            String t = jo.optString("t", "").trim();
            if (t.length() == 0) {
                return;
            }
            if (t.equals(pollPrevText)) {
                if (!jo.optBoolean("g", false)) {
                    feedStable(t);
                }
            } else {
                pollPrevText = t;
            }
            if (t.equals(lastAiText)) {
                return;
            }
            if (seenRecently(t)) {
                return;
            }
            if (t.trim().equals("") || aiSig(t).equals(savedAiSig())) {
                return;
            }
            if (run && now - lastAiAt < 8000L) {
                return;
            }
            showAi(t);
            lastPollText = t;
        } catch (Throwable e) {
        }
    }

    String lastPollText = "";

    String pollPrevText = "";

    String lastFedText = "";

    void feedStable(String t) {
        if (t == null || t.length() < 4 || t.indexOf('<') < 0) {
            return;
        }
        int lt = t.lastIndexOf('<');
        int gt = t.lastIndexOf('>');
        if (lt > gt) {
            return;
        }
        if (t.equals(lastFedText)) {
            return;
        }
        if (!hasCall(t)) {
            return;
        }
        if (Agent.I == null) {
            return;
        }
        if (Agent.I.running) {
            if (t.equals(Agent.I.lastHandled) && System.currentTimeMillis() - Agent.I.lastHandledAt < 60000L) {
                return;
            }
        }
        lastFedText = t;
        try {
            Agent.I.lastShown = t;
            appendLog("网页回复已稳定，交给执行链路（这一站没有原生推送时为必经之路）");
            Agent.I.onReply(t);
        } catch (Throwable t1) {
            appendLog("投喂执行失败：" + t1);
        }
    }

    public boolean panelOpen() {
        return panel != null && panel.getVisibility() == View.VISIBLE;
    }

    public void refocusInput() {
        if (!imeUserOn) {
            return;
        }
        runOnUiThread(new Runnable() {
            public void run() {
                if (imeUserOn && chatMode && chatInput != null && chatView != null && chatView.getVisibility() == View.VISIBLE) {
                    if (!chatInput.hasFocus()) {
                        chatInput.requestFocus();
                        chatInput.setSelection(chatInput.getText().length());
                        try {
                            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                                    getSystemService(INPUT_METHOD_SERVICE);
                            im.showSoftInput(chatInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                        } catch (Throwable t) {
                        }
                    }
                }
            }
        });
    }

    void webFocus(boolean on) {
        try {
            wv.setFocusable(on);
            wv.setFocusableInTouchMode(on);
            wv.setDescendantFocusability(on ? android.view.ViewGroup.FOCUS_BEFORE_DESCENDANTS
                    : android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            if (!on) {
                wv.clearFocus();
                wv.evaluateJavascript("try{document.activeElement&&document.activeElement.blur()}catch(e){}", null);
                refocusInput();
            }
        } catch (Throwable t) {
        }
    }

    String lastSysAdd = "";
    long lastSysAddAt = 0;

    public void chatAdd(final String who, final String text) {
        if (dead) {
            return;
        }
        if (text == null) {
            return;
        }
        final boolean keepRaw = who != null && (who.equals("系统") || who.equals("我"));
        final String bodyText = keepRaw ? text : com.tyxy.agent.core.ReplyClean.display(text);
        if (bodyText == null || bodyText.trim().length() == 0) {
            return;
        }
        if (who != null && who.equals("系统")) {
            String t0 = text.trim();
            long now0 = System.currentTimeMillis();
            if (t0.length() > 0 && t0.equals(lastSysAdd) && now0 - lastSysAddAt < 6000L) {
                return;
            }
            lastSysAdd = t0;
            lastSysAddAt = now0;
        }
        runOnUiThread(new Runnable() {
            public void run() {
                if (msgBox == null) {
                    return;
                }
                String full = Tools.foldVert(bodyText.trim());
                String body = full;
                if (body.length() > 4000) {
                    body = body.substring(0, 4000) + "…（共 " + full.length() + " 字，存档里有全文，要全份说一声我导出）";
                }
                if (!restoring) {
                    ChatStore.append(MainActivity.this, chatKey(), who, full);
                }
                if (!"#mix".equals(viewKey) && !chatKey().equals(flowKey)) {
                    flowLoad();
                    renderFlow(true);
                    return;
                }
                int before = flow.size();
                boolean atTail = flowFrom + flowN >= before;
                String mixPrev = "";
                if ("#mix".equals(viewKey) && flow.size() > 0) {
                    String[] lp = flow.get(flow.size() - 1);
                    if (lp != null && lp.length > 3) {
                        mixPrev = lp[3];
                    }
                }
                if (!restoring) {
                    if ("#mix".equals(viewKey)) {
                        flow.add(new String[]{who, String.valueOf(System.currentTimeMillis()), full, chatKey()});
                    } else {
                        flow.add(new String[]{who, String.valueOf(System.currentTimeMillis()), full});
                    }
                }
                if ("#mix".equals(viewKey) && atTail && !chatKey().equals(mixPrev)) {
                    addBubble("▼ " + ChatIO.label(chatKey()), 3);
                }
                if (atTail) {
                    flowN++;
                }
                if (!atTail) {
                    if (flowDnBar != null) {
                        int left = flow.size() - (flowFrom + flowN);
                        flowDnBar.setText("↓ 后面还有 " + left + " 条 · 点这里往下");
                    }
                    if (jumpBar != null) {
                        jumpBar.invalidate();
                    }
                    return;
                }
                if (who.equals("我")) {
                    addBubble(body, 1);
                } else if (who.startsWith("✓") || who.startsWith("✗")) {
                    addBubble(who + " " + body, 2);
                } else if (who.equals("系统")) {
                    addBubble(body, 3);
                } else {
                    showAi(body);
                }
                trimChat();
                keepFocus();
            }
        });
    }

    final java.util.ArrayList<View> foldedViews = new java.util.ArrayList<View>();
    TextView foldBar;

    final java.util.ArrayList<String[]> flow = new java.util.ArrayList<String[]>();
    String flowKey = "";
    int flowFrom;
    int flowN;
    static final int WIN = 80;
    static final int WINMAX = 240;
    static final int WINSTEP = 40;
    TextView flowUpBar;
    TextView flowDnBar;
    ChatJumpView jumpBar;
    float flowSub;
    long flowUpAt;
    long flowDnAt;
    boolean chatDrag;
    boolean chatMoved;

    String viewKey = "";

    void flowLoad() {
        flow.clear();
        flowKey = viewKey.length() > 0 ? viewKey : chatKey();
        flowFrom = 0;
        flowN = 0;
        try {
            if ("#mix".equals(viewKey)) {
                flow.addAll(ChatIO.mix(this, 400));
            } else {
                flow.addAll(ChatIO.msgs(this, flowKey));
            }
        } catch (Throwable t) {
        }
        int n = flow.size();
        flowN = Math.min(WIN, n);
        flowFrom = n - flowN;
        if (flowFrom < 0) {
            flowFrom = 0;
        }
        flowSub = 0f;
        if (jumpBar != null) {
            jumpBar.setSub(0f);
        }
    }

    int flowType(String who) {
        if ("我".equals(who)) {
            return 1;
        }
        if ("系统".equals(who)) {
            return 3;
        }
        if (who != null && (who.startsWith("✓") || who.startsWith("✗"))) {
            return 2;
        }
        return 0;
    }

    TextView flowBar(String label, boolean up) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(11f);
        tv.setTextColor(Style.SUB);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(9), 0, dp(9));
        tv.setBackground(Style.round(0x14FFFFFF, dp(12), 0, 0));
        return tv;
    }

    void flowGoUp() {
        if (flowFrom <= 0) {
            return;
        }
        flowFrom -= WIN;
        if (flowFrom < 0) {
            flowFrom = 0;
        }
        flowN = Math.min(WIN, flow.size() - flowFrom);
        renderFlow(false);
        if (chatScroll != null) {
            chatScroll.post(new Runnable() {
                public void run() {
                    if (chatScroll != null) {
                        chatScroll.scrollTo(0, 0);
                    }
                }
            });
        }
    }

    void flowGoDn() {
        int n2 = flow.size();
        if (flowFrom + flowN >= n2) {
            return;
        }
        int to = flowFrom + WIN;
        int mf = Math.max(0, n2 - WIN);
        if (to > mf) {
            to = mf;
        }
        if (to <= flowFrom) {
            to = mf;
        }
        flowFrom = to;
        flowN = Math.min(WIN, n2 - flowFrom);
        renderFlow(true);
    }

    void renderFlow(boolean toBottom) {
        if (msgBox == null) {
            return;
        }
        lastAiTv = null;
        lastAiText = "";
        lastAiShown = "";
        flowSub = 0f;
        if (jumpBar != null) {
            jumpBar.setSub(0f);
        }
        wipeMsgs();
        foldedViews.clear();
        foldBar = null;
        flowUpBar = null;
        flowDnBar = null;
        int n = flow.size();
        if (flowFrom > 0) {
            flowUpBar = flowBar("↑ 更早的 " + flowFrom + " 条 · 点这里或往上滑", true);
            flowUpBar.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    flowGoUp();
                }
            });
            msgBox.addView(flowUpBar, new LinearLayout.LayoutParams(-1, -2));
        }
        int fFrom = flowFrom;
        int fN = flowN;
        if (chatFocus.length() > 0) {
            fFrom = Math.max(0, n - 220);
            fN = n - fFrom;
            if (flowUpBar != null) {
                flowUpBar.setVisibility(View.GONE);
            }
            if (flowDnBar != null) {
                flowDnBar.setVisibility(View.GONE);
            }
        }
        int e = Math.min(n, fFrom + fN);
        restoring = true;
        String lastSrc = "";
        for (int i = fFrom; i < e; i++) {
            String[] m = flow.get(i);
            String who = m[0];
            if (chatFocus.length() > 0 && who != null && !chatFocus.equals(who) && !"系统".equals(who)) {
                continue;
            }
            if (m.length > 3 && m[3] != null && m[3].length() > 0 && !m[3].equals(lastSrc)) {
                lastSrc = m[3];
                addBubble("▼ " + ChatIO.label(m[3]), 3);
            }
            String txt = m[2];
            if (txt == null || txt.trim().length() == 0) {
                continue;
            }
            int ty = flowType(who);
            String body = ty == 0 ? com.tyxy.agent.core.ReplyClean.display(txt) : txt;
            if (body == null || body.trim().length() == 0) {
                continue;
            }
            if (body.length() > 4000) {
                body = body.substring(0, 4000) + "…（共 " + txt.length() + " 字，存档里有全文，要全份就说一声我导出）";
            }
            try {
                long ts0 = Long.parseLong(m[1]);
                pendingTs = ts0;
            } catch (Throwable t0) {
                pendingTs = 0;
            }
            if (ty == 2) {
                addBubble(who + " " + body, 2);
            } else {
                addBubble(body, ty);
            }
        }
        restoring = false;
        if (e < n) {
            final int rest0 = n - e;
            flowDnBar = flowBar("↓ 后面还有 " + rest0 + " 条 · 点这里或往下滑", false);
            flowDnBar.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    flowGoDn();
                }
            });
            msgBox.addView(flowDnBar, new LinearLayout.LayoutParams(-1, -2));
        }
        if (jumpBar != null) {
            jumpBar.setVisibility(flow.size() > WIN ? View.VISIBLE : View.GONE);
            jumpBar.invalidate();
        }
        if (toBottom && chatScroll != null) {
            msgBox.post(new Runnable() {
                public void run() {
                    if (chatScroll != null) {
                        chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
                    }
                }
            });
        }
    }



    class JumpHost implements ChatJumpView.Host {
        public int jumpTotal() {
            return flow.size();
        }

        public int jumpFrom() {
            return flowFrom;
        }

        public int jumpSpan() {
            return flowN;
        }

        public void jumpMove(int from) {
            flowFrom = from;
            if (jumpBar != null) {
                jumpBar.invalidate();
            }
        }

        public void jumpCommit(int from) {
            int n = flow.size();
            int mf = Math.max(0, n - WIN);
            flowFrom = from < 0 ? 0 : (from > mf ? mf : from);
            flowN = Math.min(WIN, n - flowFrom);
            final boolean bot = flowFrom + flowN >= n;
            renderFlow(false);
            if (chatScroll != null) {
                chatScroll.post(new Runnable() {
                    public void run() {
                        if (chatScroll != null) {
                            chatScroll.scrollTo(0, bot ? Integer.MAX_VALUE / 2 : 0);
                        }
                    }
                });
            }
        }

        public int jumpAccent() {
            return ACC;
        }
    }

    JumpHost jumpHost = new JumpHost();
    void trimChat() {
        if (msgBox == null) {
            return;
        }
        if (flowFrom > 0) {
            if (flowUpBar == null) {
                flowUpBar = flowBar("↑ 更早的 " + flowFrom + " 条 · 点这里或往上滑", true);
                flowUpBar.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        flowGoUp();
                    }
                });
            }
            flowUpBar.setText("↑ 更早的 " + flowFrom + " 条 · 点这里或往上滑");
            if (msgBox.getChildCount() == 0 || msgBox.getChildAt(0) != flowUpBar) {
                msgBox.addView(flowUpBar, 0, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        if (jumpBar != null) {
            jumpBar.invalidate();
        }
    }

    void unfoldChat() {
        if (flowFrom <= 0) {
            return;
        }
        flowFrom = 0;
        flowN = Math.min(WIN, flow.size());
        renderFlow(false);
        if (chatScroll != null) {
            chatScroll.scrollTo(0, 0);
        }
        Toast.makeText(this, "回到最早，一次显示 " + flowN + " 条；再往下用底部的条翻", Toast.LENGTH_SHORT).show();
    }

    void backupDlg() {
        final String js = Backup.dump(this);
        final String path = Backup.file(this);
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("tyxy-backup", js));
        } catch (Throwable t) {
        }
        StringBuilder b = new StringBuilder();
        b.append("已生成（").append(js.length()).append(" 字）。内容是：记忆、模板、定时任务、MCP 服务器、收藏站、自建脚本集、字号与开关。\n\n");
        if (path.length() > 0) {
            b.append("文件：\n").append(path).append("\n\n");
        } else {
            b.append("文件没写成（多半没有存储权限），不过整段已经在剪贴板里了。\n\n");
        }
        b.append("换手机或重装后：把这串 JSON 存好 → 设置 →「从备份恢复」→ 粘贴 → 恢复。");
        new AlertDialog.Builder(this)
                .setTitle("备份")
                .setMessage(b.toString())
                .setPositiveButton("再复制一次", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(ClipData.newPlainText("tyxy-backup", js));
                            Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNegativeButton("关", null)
                .show();
    }

    void restoreDlg() {
        final EditText et = new EditText(this);
        et.setHint("把备份 JSON 粘在这里");
        et.setMinLines(6);
        et.setTextSize(11f);
        et.setGravity(Gravity.TOP);
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null && cs.toString().trim().startsWith("{")) {
                    et.setText(cs.toString());
                }
            }
        } catch (Throwable t) {
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(6), dp(14), 0);
        ScrollView scv = new ScrollView(this);
        scv.addView(et, new LinearLayout.LayoutParams(-1, dp(210)));
        box.addView(scv, new LinearLayout.LayoutParams(-1, dp(210)));
        TextView tip = Style.label(this, "合并写回，不会删掉现有的记忆和模板；同名模板会被覆盖，同名 MCP 服务器会被更新，已有的收藏站、定时任务和自建脚本集按名去重、不重复加。", 11f, Style.SUB);
        tip.setPadding(dp(4), dp(8), dp(4), 0);
        box.addView(tip, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle("从备份恢复")
                .setView(box)
                .setPositiveButton("恢复", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String r = Backup.restore(MainActivity.this, et.getText().toString());
                        if (r.startsWith("error")) {
                            chatAdd("系统", "恢复失败：" + r.substring(6).trim());
                            return;
                        }
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                        appendLog("从备份恢复：\n" + r);
                        chatAdd("系统", r + "\n有的要重进才生效（启动页、公益卡下次进主界面看）。");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    TextView lastAiTv;
    LinearLayout lastAiBox;
    long lastRenderAt;
    Runnable renderTick;
    String lastAiText = "";
    volatile long lastPushAt;
    volatile long awaitingAt;
    String lastUserText = "";
    long lastUserAt = 0;
    boolean userTextFresh = false;
    final java.util.ArrayList<String> sentPending = new java.util.ArrayList<String>();
    long lastSweep;
    boolean backMissed;

    String backWant = "";

    long backAt;
    boolean warnedNewChat;
    long lastUrlPoll;
    long lastNetRetry;
    long lastAiAt;
    long lastTypeAt;
    volatile String pendingAi;
    volatile boolean sendingUser;
    long lastSendAt;
    boolean restoring;

    boolean typing() {
        try {
            return chatInput != null && chatInput.hasFocus() && chatInput.getText().length() > 0
                    && System.currentTimeMillis() - lastTypeAt < 4000L;
        } catch (Throwable t) {
            return false;
        }
    }

    public void waitIdle(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end && typing() && !Rate.skipped()) {
            try {
                Thread.sleep(200);
            } catch (Throwable t) {
                return;
            }
        }
    }

    void keepFocus() {
        if (!imeUserOn) {
            return;
        }
        runOnUiThread(new Runnable() {
            public void run() {
                if (chatInput == null || !chatMode || !imeUserOn) {
                    return;
                }
                if (!chatInput.hasFocus() && System.currentTimeMillis() - lastTypeAt < 8000L) {
                    chatInput.requestFocus();
                    chatInput.setSelection(chatInput.getText().length());
                    try {
                        android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                                getSystemService(INPUT_METHOD_SERVICE);
                        im.showSoftInput(chatInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    } catch (Throwable t) {
                    }
                }
            }
        });
    }

    String aiSig(String t) {
        String v = t == null ? "" : t.trim();
        return v.length() + ":" + v.hashCode();
    }

    void saveAiSig(String t) {
        try {
            String v = t == null ? "" : t.trim();
            if (v.length() == 0) {
                return;
            }
            getSharedPreferences("cfg", MODE_PRIVATE).edit()
                    .putString("aiSig_" + chatKey(), aiSig(v)).apply();
        } catch (Throwable th) {
        }
    }

    String savedAiSig() {
        try {
            return getSharedPreferences("cfg", MODE_PRIVATE).getString("aiSig_" + chatKey(), "");
        } catch (Throwable th) {
            return "";
        }
    }

    void clearAiSig() {
        try {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().remove("aiSig_" + chatKey()).apply();
        } catch (Throwable th) {
        }
    }

    void onUserSent(boolean ok, String why) {
        sendingUser = false;
        if (ok) {
            userTextFresh = false;
            clearAiSig();
            awaitingAt = System.currentTimeMillis();
            runOnUiThread(new Runnable() {
                public void run() {
                    keepScreen(true);
                    if (ui != null) {
                        ui.postDelayed(new Runnable() {
                            public void run() {
                                if (Agent.I == null || !Agent.I.running) {
                                    keepScreen(false);
                                }
                            }
                        }, 180000L);
                    }
                }
            });
        }
        runOnUiThread(new Runnable() {
            public void run() {
                if (pendingAi != null) {
                    String v = pendingAi;
                    pendingAi = null;
                    showAi(v);
                }
            }
        });
        if (!ok) {
            final boolean giveBack = userTextFresh && lastUserText != null
                    && (System.currentTimeMillis() - lastUserAt) < 90000L;
            userTextFresh = false;
            runOnUiThread(new Runnable() {
                public void run() {
                    final String lost = giveBack ? lastUserText : null;
                    if (chatInput != null && lost != null && lost.trim().length() > 0 && lost.trim().length() < 4000
                            && chatInput.getText().toString().trim().length() == 0) {
                        chatInput.setText(lost);
                        chatInput.setSelection(chatInput.getText().length());
                        chatAdd("系统", "你刚发的这条没出去，我放回输入框了（再点一次「发送」就行）。");
                    }
                    for (int i = 0; i < sentPending.size(); i++) {
                        String pp = sentPending.get(i);
                        if (!pending.contains(pp)) {
                            pending.add(pp);
                        }
                    }
                    if (sentPending.size() > 0) {
                        updateAttachInfo();
                    }

                }
            });
        }
        if (!ok && why != null && why.length() > 0) {
            chatAdd("系统", "这条没发出去：" + why);
        }
    }

    void flushPendingAi() {
        if (pendingAi != null) {
            final String v = pendingAi;
            pendingAi = null;
            runOnUiThread(new Runnable() {
                public void run() {
                    showAi(v);
                }
            });
        }
    }

    final java.util.ArrayList<String> recentAi = new java.util.ArrayList<String>();
    final java.util.ArrayList<Long> recentAiAt = new java.util.ArrayList<Long>();

    boolean seenRecently(String n) {
        long now = System.currentTimeMillis();
        for (int i = recentAi.size() - 1; i >= 0; i--) {
            if (now - recentAiAt.get(i).longValue() > 1800000L) {
                recentAi.remove(i);
                recentAiAt.remove(i);
                continue;
            }
            if (recentAi.get(i).equals(n)) {
                return true;
            }
        }
        recentAi.add(n);
        recentAiAt.add(Long.valueOf(now));
        while (recentAi.size() > 20) {
            recentAi.remove(0);
            recentAiAt.remove(0);
        }
        return false;
    }

    void showAi(final String body) {
        if (body != null && body.trim().length() > 0) {
            missStreak = 0;
        }
        showAi0(body);
        saveAiSig(body);
    }

    void showAi0(final String body) {
        final String n = com.tyxy.agent.core.ReplyClean.display(body).trim();
        if (n.length() > 0 && seenRecently(n)) {
            return;
        }
        if (sendingUser) {
            pendingAi = n;
            return;
        }
        if (typing()) {
            pendingAi = n;
            chatInput.postDelayed(new Runnable() {
                public void run() {
                    if (typing()) {
                        chatInput.postDelayed(this, 900);
                        return;
                    }
                    String v = pendingAi;
                    pendingAi = null;
                    if (v != null) {
                        showAi(v);
                    }
                }
            }, 900);
            keepFocus();
            return;
        }
        long now = System.currentTimeMillis();
        if (lastAiTv != null && now - lastAiAt < 90000L) {
            boolean same = n.equals(lastAiText);
            boolean grew = n.startsWith(lastAiText) && n.length() - lastAiText.length() < 600;
            boolean shrank = lastAiText.startsWith(n) && lastAiText.length() - n.length() < 600;
            if (same || grew || shrank) {
                if (lastAiBox != null) {
                    renderAi(lastAiBox, n);
                } else if (lastAiTv != null) {
                    lastAiTv.setText(md(n));
                }
                lastAiText = n;
                lastAiAt = now;
                lastPushAt = now;
                awaitingAt = 0;
                if (chatScroll != null) {
                    chatScroll.post(new Runnable() {
                        public void run() {
                            chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
                        }
                    });
                }
                return;
            }
        }
        if (!fg) {
            notifyAi(n);
        }
        if (hasCall(n)) {
            LinearLayout bx = addAiBubble(n);
            lastAiBox = bx;
            lastAiTv = null;
            lastAiText = n;
            lastAiAt = now;
            lastPushAt = now;
            awaitingAt = 0;
            return;
        }
        lastAiBox = null;
        TextView tv = addBubble(n, 0);
        if (tv != null) {
            lastAiTv = tv;
            lastAiText = n;
            lastAiAt = now;
            lastPushAt = now;
            awaitingAt = 0;
        }
    }

    void notifyAi(String body) {
        if (fg) {
            return;
        }
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            String CH = "tyxy-chat";
            android.app.Notification.Builder b;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                if (nm.getNotificationChannel(CH) == null) {
                    nm.createNotificationChannel(new android.app.NotificationChannel(CH, "AI 回复", android.app.NotificationManager.IMPORTANCE_DEFAULT));
                }
                b = new android.app.Notification.Builder(this, CH);
            } else {
                b = new android.app.Notification.Builder(this);
            }
            String t = body.replace("\n", " ").trim();
            if (t.length() > 80) {
                t = t.substring(0, 80) + "…";
            }
            int icon = getResources().getIdentifier("ic_launcher", "mipmap", getPackageName());
            if (icon == 0) {
                icon = getResources().getIdentifier("ic_dialog_info", "drawable", "android");
            }
            android.app.Notification.Action replyAct = null;
            try {
                android.app.RemoteInput ri = new android.app.RemoteInput.Builder(ActBtn.KEY_REPLY)
                        .setLabel("回一句，直接发出去").build();
                replyAct = new android.app.Notification.Action.Builder(android.R.drawable.ic_menu_edit, "回话",
                        actPi(13, ActBtn.REPLY)).addRemoteInput(ri).build();
            } catch (Throwable te) {
                replyAct = null;
            }
            if (replyAct != null) {
                b.addAction(replyAct);
            }
            b.setSmallIcon(icon)
                    .addAction(new android.app.Notification.Action.Builder(android.R.drawable.ic_menu_send, "立即发",
                            actPi(11, ActBtn.SEND)).build())
                    .addAction(new android.app.Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "停止",
                            actPi(12, ActBtn.STOP)).build())
                    .setContentTitle("AI 回复了")
                    .setContentText(t)
                    .setStyle(new android.app.Notification.BigTextStyle().bigText(t))
                    .setAutoCancel(true)
                    .setContentIntent(android.app.PendingIntent.getActivity(this, 1,
                            new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT));
            nm.notify(7, b.build());
        } catch (Throwable t) {
        }
    }

    void sendFromNotify(String text) {
        final String t = text == null ? "" : text.trim();
        if (t.length() == 0) {
            return;
        }
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    chatAdd("系统", "通知栏里回的话，直接发出去");
                    chatInput.setText(t);
                    sendFromChat();
                } catch (Throwable e) {
                    appendLog("通知回话没发成：" + e);
                }
            }
        });
    }

    android.app.PendingIntent actPi(int code, String action) {
        Intent i = new Intent(this, ActBtn.class);
        i.setAction(action);
        return android.app.PendingIntent.getBroadcast(this, code, i,
                android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
    }

    String curKey;

    static String keyOf(String u) {
        return Site.keyOf(u);
    }

    String chatKey() {
        String k = keyOf(chatUrlSaved());
        return k == null ? "" : k;
    }

    String chatUrlSaved() {
        if (cfg == null) {
            return "";
        }
        String u = cfg.chatUrl == null ? "" : cfg.chatUrl;
        if (keyOf(u).length() == 0 || isShareUrl(u)) {
            if (u.length() > 0) {
                cfg.chatUrl = "";
                cfg.save(this);
            }
            return "";
        }
        return u;
    }

    boolean isShareUrl(String u) {
        return Site.isShare(u).length() > 0;
    }

    void saveChatUrl(String url) {
        if (cfg == null || url == null || keyOf(url).length() == 0 || isShareUrl(url)) {
            return;
        }
        String u = url;
        int hash = u.indexOf('#');
        if (hash > 0) {
            u = u.substring(0, hash);
        }
        if (u.equals(cfg.chatUrl)) {
            return;
        }
        final String nk = keyOf(url);
        boolean changed = !nk.equals(curKey == null ? "" : curKey);
        if (changed && Agent.I != null) {
            String again = null;
            try {
                again = Agent.unquote(Agent.I.readJs("location.href"));
            } catch (Throwable ta) {
                again = null;
            }
            if (again == null || again.length() == 0 || !nk.equals(keyOf(again))) {
                return;
            }
        }
        cfg.chatUrl = u;
        cfg.save(this);
        warnedNewChat = false;
        backMissed = false;
        if (changed) {
            curKey = nk;
            viewKey = "";
            int have = 0;
            try {
                have = ChatStore.tail(this, nk, 1).length;
            } catch (Throwable th) {
                have = 0;
            }
            final int haveN = have;
            appendLog("网页换到对话 " + nk + "（本机在这段有 " + haveN + " 条记录）");
            if (haveN > 0 && msgBox != null) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (msgBox != null) {
                            wipeMsgs();
                        }
                        lastAiTv = null;
                        lastAiText = "";
                        lastAiShown = "";
                        lastMarkAt = 0;
                        restoreChat();
                        chatAdd("系统", "网页到了另一个对话（" + Site.nameOfKey(nk)
                                + "），这一边换成本机在这个对话里留下的记录；别的对话的记录一条都没删，点「历史」能翻回去。");
                    }
                });
            } else {
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", "网页到了另一个对话（" + Site.nameOfKey(nk)
                                + "），本机这段还没有记录，这一边先接着显示上一段，不清屏；你说的话会记到新对话名下。"
                                + "想把上一段带过来让它接着干，用「接力给这一站」。");
                    }
                });
            }
        }
    }

    String pendingLs;
    boolean pendingLsDone;

    void restoreSpaceLs(String url) {
        if (pendingLs == null || pendingLs.length() < 3 || pendingLsDone) {
            return;
        }
        final String h = Site.host(url);
        try {
            org.json.JSONObject all = new org.json.JSONObject(pendingLs);
            final String one = all.optString(h, "");
            if (one.length() < 3) {
                return;
            }
            pendingLsDone = true;
            if (Agent.I == null || wv == null) {
                return;
            }
            final String code = "(function(){try{var o=" + one + ";window.Tyxy&&window.Tyxy.lsLoad&&window.Tyxy.lsLoad(o);}catch(e){}})()";
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    if (Agent.I != null) {
                        Agent.I.readJs(code, 3000);
                    }
                }
            }, "tyxy-lsload");
            appendLog("已把网页存储还给这个账号：" + h);
            wv.postDelayed(new Runnable() {
                public void run() {
                    if (wv != null) {
                        wv.reload();
                    }
                }
            }, 900L);
        } catch (Throwable t) {
        }
    }

    void spaceSave(final String name) {
        if (wv == null) {
            Toast.makeText(this, "网页还没准备好", Toast.LENGTH_SHORT).show();
            return;
        }
        final String nm = Site.clean(name);
        if (nm.length() == 0) {
            Toast.makeText(this, "名字不能用空", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "正在打包当前登录态…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String r = spacePack(nm);
                final String res = r;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (res.startsWith("ok")) {
                            chatAdd("系统", "存好了账号空间「" + nm + "」。以后在「账号空间」里点一下就能切回来，网页登录态会一起带回来。");
                        } else {
                            chatAdd("系统", "没存成：" + res.substring(res.indexOf(' ') + 1));
                        }
                    }
                });
            }
        }, "tyxy-space");
    }

    String spacePack(String nm) {
        try {
            org.json.JSONObject root = new org.json.JSONObject();
            String old = Space.get(this, nm);
            org.json.JSONObject cks = new org.json.JSONObject();
            org.json.JSONObject lss = new org.json.JSONObject();
            if (old.length() > 3) {
                try {
                    org.json.JSONObject o0 = new org.json.JSONObject(old);
                    org.json.JSONObject c0 = o0.optJSONObject("cookies");
                    org.json.JSONObject l0 = o0.optJSONObject("ls");
                    if (c0 != null) {
                        java.util.Iterator<String> it = c0.keys();
                        while (it.hasNext()) {
                            String k = it.next();
                            cks.put(k, c0.optString(k, ""));
                        }
                    }
                    if (l0 != null) {
                        java.util.Iterator<String> it2 = l0.keys();
                        while (it2.hasNext()) {
                            String k = it2.next();
                            lss.put(k, l0.optString(k, ""));
                        }
                    }
                } catch (Throwable t0) {
                }
            }
            android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
            Site[] all = Site.all();
            int got = 0;
            for (int i = 0; i < all.length; i++) {
                String h = Site.host(all[i].home);
                if (h.length() == 0) {
                    continue;
                }
                String ck = cm.getCookie("https://" + h + "/");
                if (ck != null && ck.length() > 0) {
                    cks.put(h, ck);
                    got++;
                }
            }
            String curHost = Site.host(lastUrl == null || lastUrl.length() == 0 ? Site.home(this) : lastUrl);
            if (Agent.I != null && curHost.length() > 0) {
                String dump = Agent.I.readJs("(function(){try{return JSON.stringify(window.Tyxy&&window.Tyxy.lsDump?window.Tyxy.lsDump():{})}catch(e){return '{}'}})()", 4000);
                if (dump != null && dump.trim().startsWith("{")) {
                    String u = unquoteJs(dump);
                    if (u.startsWith("{")) {
                        lss.put(curHost, u);
                    }
                }
            }
            root.put("name", nm);
            root.put("at", System.currentTimeMillis());
            root.put("cookies", cks);
            root.put("ls", lss);
            boolean ok = Space.put(this, nm, root.toString());
            return ok ? "ok " + got : "error 写文件失败";
        } catch (Throwable t) {
            return "error " + t.getMessage();
        }
    }

    static String unquoteJs(String v) {
        if (v == null) {
            return "";
        }
        String t = v.trim();
        if (t.length() >= 2 && t.startsWith("\"") && t.endsWith("\"")) {
            t = t.substring(1, t.length() - 1);
        }
        t = t.replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", "\n");
        return t;
    }

    void spaceSwitch(final String nm) {
        Toast.makeText(this, "正在切到「" + nm + "」…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String js = Space.get(MainActivity.this, nm);
                if (js.length() < 3) {
                    return;
                }
                try {
                    org.json.JSONObject o = new org.json.JSONObject(js);
                    org.json.JSONObject cks = o.optJSONObject("cookies");
                    org.json.JSONObject lss = o.optJSONObject("ls");
                    android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                    cm.removeAllCookies(null);
                    if (cks != null) {
                        java.util.Iterator<String> it = cks.keys();
                        while (it.hasNext()) {
                            String h = it.next();
                            String ck = cks.optString(h, "");
                            if (ck.length() > 0) {
                                cm.setCookie("https://" + h + "/", ck);
                            }
                        }
                    }
                    cm.flush();
                    pendingLs = lss == null ? null : lss.toString();
                    pendingLsDone = false;
                    Space.setCur(MainActivity.this, nm);
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (wv != null) {
                                forgetChatUrl();
                                wv.loadUrl(Site.home(MainActivity.this));
                            }
                            chatAdd("系统", "已切到账号空间「" + nm + "」，网页登录态换成这一套了。要是还显示没登录，刷新一次或重新登一下，再点「存成空间」覆盖。");
                        }
                    });
                } catch (Throwable t) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            chatAdd("系统", "切换失败：" + t.getMessage());
                        }
                    });
                }
            }
        }, "tyxy-space");
    }

    void sitePanel() {
        final Site[] all = Site.all();
        String[] items = new String[all.length + 8];
        items[0] = "探一下当前站点（输入框/发送键/登录态/当前模式）";
        items[1] = "扫这一页的所有功能（列成清单）";
        items[2] = "点某个功能（联网、深度思考、生图、写作…）";
        items[3] = "打开当前站点登录页（换号用）";
        items[4] = "站点自检（代号/域名/外网/重复项）";
        items[5] = "这一站的开关（深度思考 / 推理强度 / 联网 / 生图）";
        items[6] = "整站体检（输入 / 开关 / 功能 / 回复抓取 一次跑完）";
        items[7] = "按名字找站点（不用在列表里翻）";
        for (int i = 0; i < all.length; i++) {
            Site one = all[i];
            boolean here = Site.host(one.home).equals(Site.host(Site.home(this)));
            items[i + 8] = (here ? "● " : "") + one.name + " → " + one.home;
        }
        Sheet.list(this, "站点适配",
                "现在：" + Site.label(this)
                        + "\n各站点的输入框、发送键、功能按钮都不一样：脚本按站点分别认，做过一次就记住。"
                        + "\n想知道这一页能点什么，先点第二项扫一遍；常用开关点第六项；不确定整站适不适配，直接点第七项体检。",
                items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            Toast.makeText(MainActivity.this, "正在探…", Toast.LENGTH_SHORT).show();
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = siteTool("probe", "", "");
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            sheetDlg("站点探测", r);
                                        }
                                    });
                                }
                            }, "tyxy-probe");
                            return;
                        }
                        if (w == 1) {
                            com.tyxy.agent.core.Pool.bg(new Runnable() {
                                public void run() {
                                    final String r = siteTool("feats", "", "");
                                    runOnUiThread(new Runnable() {
                                        public void run() {
                                            sheetDlg("这一页的功能", r);
                                        }
                                    });
                                }
                            }, "tyxy-feats");
                            return;
                        }
                        if (w == 2) {
                            featPickDlg();
                            return;
                        }
                        if (w == 3) {
                            String h = Site.home(MainActivity.this);
                            if (wv != null) {
                                forgetChatUrl();
                                wv.loadUrl(h);
                            }
                            if (Site.needVpn(h)) {
                                Toast.makeText(MainActivity.this, "这站要能连外网，连不上会白屏", Toast.LENGTH_LONG).show();
                            }
                            return;
                        }
                        if (w == 5) {
                            togPickDlg();
                            return;
                        }
                        if (w == 6) {
                            siteCheckAll();
                            return;
                        }
                        if (w == 7) {
                            findSiteDlg();
                            return;
                        }
                        if (w == 4) {
                            sheetDlg("站点自检", SiteSelfCheck.run()
                                    + "\n\n开了代理还是白屏：先把代理设成全局模式，再回来点「重新加载网页」。");
                            return;
                        }
                        switchSite(all[w - 8].home);
                    }
                });
    }

    void siteCheckAll() {
        Toast.makeText(this, "整站体检中，约 5 秒…", Toast.LENGTH_SHORT).show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                StringBuilder b = new StringBuilder();
                String home = Site.home(MainActivity.this);
                b.append("站点：").append(Site.label(MainActivity.this)).append("\n").append(home).append("\n");
                b.append("------------------------------\n");
                b.append("【1 输入与登录】\n").append(siteTool("probe", "", "")).append("\n\n");
                b.append("【2 这一站的开关】\n").append(siteTool("togs", "", "")).append("\n\n");
                b.append("【3 回复抓取】\n").append(siteTool("reply", "", "")).append("\n\n");
                b.append("【4 页面功能】\n").append(siteTool("feats", "", "")).append("\n\n");
                b.append("------------------------------\n");
                b.append("哪一项空着或报错，就是这一项没适配：输入框空 → 等页面加载完再体检一次；开关空 → 这一站没预置开关，用「点某个功能」现场点；回复抓取是 guess → 还没抓到过这一站的回复，先正常聊一句。");
                final String r = b.toString();
                runOnUiThread(new Runnable() {
                    public void run() {
                        sheetDlg("整站体检", r);
                    }
                });
            }
        }, "tyxy-sitecheck");
    }

    void findSiteDlg() {
        askLine("找站点", "写站点名、代号或域名的一部分都行（例：元宝、yb、yuanbao）", new LineCb() {
            public void on(String s) {
                String q = s == null ? "" : s.trim().toLowerCase();
                if (q.length() == 0) {
                    return;
                }
                Site[] all = Site.all();
                for (int i = 0; i < all.length; i++) {
                    Site o = all[i];
                    if (o.name.toLowerCase().indexOf(q) >= 0
                            || o.code.toLowerCase().indexOf(q) >= 0
                            || o.home.toLowerCase().indexOf(q) >= 0) {
                        switchSite(o.home);
                        toastMsg("切到 " + o.name);
                        return;
                    }
                }
                toastMsg("没找到「" + s + "」，换个词试试");
            }
        });
    }

    void togPickDlg() {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final ArrayList<String> names = new ArrayList<String>();
                final ArrayList<String> keys = new ArrayList<String>();
                final ArrayList<String> show = new ArrayList<String>();
                if (Agent.I != null) {
                    String js = "(function(){try{return String(window.Tyxy&&window.Tyxy.togs?window.Tyxy.togs(true):'[]')}catch(e){return '[]'}})()";
                    String raw = Agent.I.readJs(js, 4000);
                    try {
                        String j2 = raw == null ? "" : raw.trim();
                        if (j2.startsWith("\"")) {
                            j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
                        }
                        org.json.JSONArray arr = new org.json.JSONArray(j2);
                        for (int i = 0; i < arr.length() && i < 30; i++) {
                            org.json.JSONObject o = arr.optJSONObject(i);
                            if (o == null) {
                                continue;
                            }
                            String t = o.optString("n");
                            String kk = o.optString("k");
                            if (t.length() > 0 && kk.length() > 0) {
                                names.add(t);
                                keys.add(kk);
                                String onv = o.has("on") ? (o.optBoolean("on", false) ? " ● 开" : " ○ 关") : "";
                                show.add(t + onv);
                            }
                        }
                    } catch (Throwable t) {
                    }
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (names.isEmpty()) {
                            sheetDlg("这一站的开关",
                                    "这一页现场没扫到开关，预置里也没有。\n先点「扫这一页的所有功能」看现场有哪些，再点「点某个功能」；\n或者直接点「回首页」进到对话页再试。");
                            return;
                        }
                        final String[] its = new String[names.size()];
                        for (int i = 0; i < names.size(); i++) {
                            its[i] = show.get(i);
                        }
                        Sheet.list(MainActivity.this, "切到哪个开关",
                                "当前站点：" + Site.label(MainActivity.this)
                                        + "\n先扫现场再补预置，点一下就切过去；像「思考强度」这种会先展开子菜单，再点一次选等级。",
                                its, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int k) {
                                        final String nm = names.get(k);
                                        final String kw = keys.get(k);
                                        Toast.makeText(MainActivity.this, "正在切「" + nm + "」…", Toast.LENGTH_SHORT).show();
                                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                                            public void run() {
                                                final String r = siteTool("tap", kw, "");
                                                runOnUiThread(new Runnable() {
                                                    public void run() {
                                                        sheetDlg("切「" + nm + "」", r);
                                                        if (r.indexOf("点开了") >= 0) {
                                                            featPickDlg();
                                                        }
                                                    }
                                                });
                                            }
                                        }, "tyxy-tog");
                                    }
                                });
                    }
                });
            }
        }, "tyxy-togpick");
    }

    void featPickDlg() {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String js = "(function(){try{return String(window.Tyxy&&window.Tyxy.feats?window.Tyxy.feats(true):'no-script')}catch(e){return 'err:'+e.message}})()";
                String raw = Agent.I == null ? "" : Agent.I.readJs(js, 4000);
                final ArrayList<String> names = new ArrayList<String>();
                try {
                    String j2 = raw == null ? "" : raw.trim();
                    if (j2.startsWith("\"")) {
                        j2 = j2.substring(1, j2.length() - 1).replace("\\\"", "\"");
                    }
                    org.json.JSONArray arr = new org.json.JSONArray(j2);
                    for (int i = 0; i < arr.length() && i < 40; i++) {
                        org.json.JSONObject o = arr.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        String t = o.optString("t");
                        if (t.length() > 0) {
                            names.add(t);
                        }
                    }
                } catch (Throwable t) {
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (names.isEmpty()) {
                            sheetDlg("点功能", "这一页没扫到功能入口。等页面加载完，或进到某个对话里再试一次。");
                            return;
                        }
                        final String[] its = new String[names.size()];
                        for (int i = 0; i < names.size(); i++) {
                            its[i] = names.get(i);
                        }
                        Sheet.list(MainActivity.this, "点哪个功能",
                                "扫到 " + its.length + " 个。点一个，脚本自己判断是直接点还是先展开下拉。",
                                its, new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int k) {
                                        final String nm = its[k];
                                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                                            public void run() {
                                                final String r = siteTool("tap", nm, "");
                                                runOnUiThread(new Runnable() {
                                                    public void run() {
                                                        sheetDlg("点了「" + nm + "」", r);
                                                    }
                                                });
                                            }
                                        }, "tyxy-tap");
                                    }
                                });
                    }
                });
            }
        }, "tyxy-featpick");
    }

    void spaceDlg() {
        final ArrayList<String> names = Space.list(this);
        String cur = Space.cur(this);
        ArrayList<String> items = new ArrayList<String>();
        items.add("＋ 把现在的登录态存成新空间");
        for (int i = 0; i < names.size(); i++) {
            items.add(Space.brief(this, names.get(i)));
        }
        if (names.size() > 0) {
            items.add("删掉一个空间");
        }
        final String[] arr = items.toArray(new String[0]);
        Sheet.list(this, "账号空间",
                "现在用的是：" + (cur.length() == 0 ? "默认（没存过）" : cur)
                        + "\n一个空间＝一套网页登录态（cookie + 网页存储）。两个 DeepSeek 账号就存两套，点一下切换，不用反复输密码。\n"
                        + "注意：本机对话存档不跟着分，换空间不影响历史。",
                arr, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            final EditText et = new EditText(MainActivity.this);
                            et.setHint("比如 账号A / 小号");
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("存成哪个空间")
                                    .setView(et)
                                    .setPositiveButton("存", new DialogInterface.OnClickListener() {
                                        public void onClick(DialogInterface dd, int ww) {
                                            spaceSave(et.getText().toString());
                                        }
                                    })
                                    .setNegativeButton("取消", null)
                                    .show();
                            return;
                        }
                        int idx = w - 1;
                        if (idx < names.size()) {
                            spaceSwitch(names.get(idx));
                        } else {
                            spaceDelDlg();
                        }
                    }
                });
    }

    void spaceDelDlg() {
        final ArrayList<String> names = Space.list(this);
        if (names.size() == 0) {
            return;
        }
        String[] arr = new String[names.size()];
        for (int i = 0; i < names.size(); i++) {
            arr[i] = names.get(i);
        }
        Sheet.list(this, "删哪个空间", "删了只是本机这套登录态没了，网页那边的账号还在。", arr,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String nm = names.get(w);
                        Space.del(MainActivity.this, nm);
                        if (Space.cur(MainActivity.this).equals(nm)) {
                            Space.setCur(MainActivity.this, "");
                        }
                        Toast.makeText(MainActivity.this, "删了 " + nm, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    void forgetChatUrl() {
        if (cfg == null) {
            return;
        }
        cfg.chatUrl = "";
        cfg.save(this);
    }

    long lastMarkAt;
    long pendingTs;

    void timeMark() {
        if (msgBox == null) {
            return;
        }
        long now = pendingTs > 0 ? pendingTs : System.currentTimeMillis();
        pendingTs = 0;
        if (lastMarkAt != 0 && now - lastMarkAt < 300000L) {
            return;
        }
        lastMarkAt = now;
        TextView t = new TextView(this);
        t.setText(new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(now)));
        t.setTextSize(10);
        t.setTextColor(SUB);
        t.setTag("tyxy-mark");
        t.setGravity(android.view.Gravity.CENTER);
        t.setPadding(0, dp(6), 0, dp(2));
        msgBox.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    CharSequence md(String s) {
        return Md.render(s, dp(cfg.font));
    }

    static class Seg {
        int kind;
        String name;
        String attrs;
        String body;
        String text;
        boolean open;
    }

    boolean hasCall(String s) {
        if (s == null || s.indexOf('<') < 0) {
            return false;
        }
        String[] names = Tools.NAMES;
        for (int i = 0; i < names.length; i++) {
            if (s.indexOf("<" + names[i]) >= 0) {
                return true;
            }
        }
        return false;
    }

    java.util.ArrayList<Seg> splitCalls(String s) {
        java.util.ArrayList<Seg> out = new java.util.ArrayList<Seg>();
        String[] names = Tools.NAMES;
        int i = 0;
        int n = s.length();
        StringBuilder plain = new StringBuilder();
        while (i < n) {
            int lt = s.indexOf('<', i);
            if (lt < 0) {
                plain.append(s, i, n);
                break;
            }
            String hit = null;
            for (int k = 0; k < names.length; k++) {
                String nm = names[k];
                if (!s.startsWith("<" + nm, lt)) {
                    continue;
                }
                int after = lt + nm.length() + 1;
                char ch = after < n ? s.charAt(after) : ' ';
                if (ch == '>' || ch == '/' || ch == ' ' || ch == '\n' || ch == '\t') {
                    if (hit == null || nm.length() > hit.length()) {
                        hit = nm;
                    }
                }
            }
            if (hit == null) {
                plain.append('<');
                i = lt + 1;
                continue;
            }
            plain.append(s, i, lt);
            if (plain.length() > 0) {
                Seg p0 = new Seg();
                p0.kind = 0;
                p0.text = plain.toString();
                out.add(p0);
                plain.setLength(0);
            }
            int he = lt + hit.length() + 1;
            int gt = s.indexOf('>', he);
            if (gt < 0) {
                plain.append(s.substring(lt));
                i = n;
                break;
            }
            Seg g = new Seg();
            g.kind = 1;
            g.name = hit;
            g.attrs = s.substring(he, gt);
            boolean self = gt > he && s.charAt(gt - 1) == '/';
            if (self) {
                g.body = "";
                g.open = false;
                i = gt + 1;
            } else {
                int cl = s.indexOf("</" + hit + ">", gt + 1);
                if (cl < 0) {
                    plain.append(s, lt, gt + 1);
                    i = gt + 1;
                    continue;
                } else {
                    g.body = s.substring(gt + 1, cl);
                    g.open = false;
                    i = cl + hit.length() + 3;
                }
            }
            out.add(g);
        }
        if (plain.length() > 0) {
            Seg p1 = new Seg();
            p1.kind = 0;
            p1.text = plain.toString();
            out.add(p1);
        }
        return out;
    }

    View toolCard(final String name, final String attrs, final String body, boolean open) {
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(0xFF10171C);
        bg.setStroke(dp(1), open ? 0x66E0B84A : 0x3D48E0A8);
        card.setBackground(bg);
        card.setPadding(dp(10), dp(7), dp(10), dp(7));

        final LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        final TextView dot = new TextView(this);
        dot.setText("●");
        dot.setTextSize(8.5f);
        dot.setTextColor(open ? 0xFFE0B84A : 0xFF48E0A8);
        head.addView(dot);

        TextView title = new TextView(this);
        String brief = briefOf(attrs, body);
        title.setText(name + (brief.length() > 0 ? " · " + brief : "") + (open ? " · 执行中" : ""));
        title.setTextSize(11.5f);
        title.setTextColor(open ? 0xFFE0B84A : 0xFF9FD9C3);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(dp(5), 0, dp(4), 0);
        title.setFocusable(false);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView cnt = new TextView(this);
        int lines = body.length() == 0 ? 0 : body.split("\n", -1).length;
        cnt.setText(lines > 0 ? lines + " 行" : "");
        cnt.setTextSize(10);
        cnt.setTextColor(SUB);
        head.addView(cnt);

        final TextView arrow = new TextView(this);
        arrow.setText("  " + (open ? "▾" : "▸"));
        arrow.setTextSize(10);
        arrow.setTextColor(open ? 0xFFE0B84A : SUB);
        head.addView(arrow);

        card.addView(head, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        card.addView(bodyBox, new LinearLayout.LayoutParams(-1, -2));
        bodyBox.setTag("bodybox");

        fillCardBody(bodyBox, attrs, body);

        bodyBox.setVisibility(open ? View.VISIBLE : View.GONE);
        head.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = bodyBox.getVisibility() != View.VISIBLE;
                bodyBox.setVisibility(show ? View.VISIBLE : View.GONE);
                arrow.setText(show ? "  ▾" : "  ▸");
                dot.setTextColor(show ? 0xFFE0B84A : 0xFF48E0A8);
                card.requestLayout();
            }
        });
        head.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                detailDlg(name, body);
                return true;
            }
        });
        card.setTag(body);
        return card;
    }

    void fillCardBody(final LinearLayout bodyBox, String attrs, final String body) {
        bodyBox.removeAllViews();
        if (attrs != null && attrs.trim().length() > 0) {
            TextView argT = new TextView(this);
            argT.setText("参数");
            argT.setTextSize(9.5f);
            argT.setTextColor(0xFF7E9AA6);
            argT.setPadding(dp(4), dp(5), dp(4), 0);
            bodyBox.addView(argT);
            TextView argV = new TextView(this);
            argV.setText(attrs.trim());
            argV.setTextSize(10.5f);
            argV.setTextColor(0xFF9FD9C3);
            argV.setTypeface(android.graphics.Typeface.MONOSPACE);
            argV.setTextIsSelectable(true);
            argV.setHorizontallyScrolling(false);
            argV.setPadding(dp(4), dp(1), dp(4), dp(3));
            argV.setMaxLines(4);
            argV.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bodyBox.addView(argV);
        }
        String txt = stripResult(body);
        TextView bodyTv = new TextView(this);
        bodyTv.setText(txt);
        bodyTv.setTextSize(11);
        bodyTv.setTextColor(0xFFB9C6C0);
        bodyTv.setTypeface(android.graphics.Typeface.MONOSPACE);
        bodyTv.setLineSpacing(dp(2), 1f);
        bodyTv.setPadding(dp(4), dp(6), dp(4), dp(2));
        bodyTv.setTextIsSelectable(true);
        bodyTv.setHorizontallyScrolling(false);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            bodyTv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);
            bodyTv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        }
        int cap = (int) (getResources().getDisplayMetrics().heightPixels / (float) dp(9));
        if (cap < 8) {
            cap = 8;
        }
        if (cap > 16) {
            cap = 16;
        }
        bodyTv.setMaxLines(cap);
        bodyTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bodyTv.setHorizontallyScrolling(false);
        bodyBox.addView(bodyTv, new LinearLayout.LayoutParams(-1, -2));
        TextView more = new TextView(this);
        more.setText("查看全文 ⤢");
        more.setTextSize(10.5f);
        more.setTextColor(ACC);
        more.setPadding(dp(4), dp(4), dp(4), 0);
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                detailDlg("结果全文", body);
            }
        });
        bodyBox.addView(more);
    }

    static String stripResult(String s) {
        if (s == null) {
            return "";
        }
        String t = s;
        int a = t.indexOf("<result");
        if (a == 0) {
            int g = t.indexOf('>', a);
            if (g > 0) {
                t = t.substring(g + 1);
            }
        }
        if (t.endsWith("</result>")) {
            t = t.substring(0, t.length() - 9);
        }
        t = t.replace("<hint>", "\n提示：").replace("</hint>", "") 
                .replace("<healed>", "\n（自动降级后成功：").replace("</healed>", "）")
                .replace("<heal>", "\n（自动降级也失败了）").replace("</heal>", "")
                .replace("meta=\"ok\"", "").replace("meta=\"error\"", "")
                .replace("meta=\"denied\"", "").replace("meta=\"blocked\"", "");
        return t.trim();
    }

    String briefOf(String attrs, String body) {
        String a = attrs == null ? "" : attrs;
        String[] keys = {"path", "cmd", "q", "text", "pkg", "name", "url"};
        for (int i = 0; i < keys.length; i++) {
            int j = a.indexOf(keys[i] + "=\"");
            if (j < 0) {
                continue;
            }
            int st = j + keys[i].length() + 2;
            int en = a.indexOf('"', st);
            if (en > st) {
                String v = a.substring(st, en);
                return v.length() > 42 ? v.substring(0, 42) + "…" : v;
            }
        }
        String b = body == null ? "" : body.trim();
        if (b.length() == 0) {
            return "";
        }
        int nl = b.indexOf('\n');
        String first = nl > 0 ? b.substring(0, nl) : b;
        first = first.replace('\n', ' ').trim();
        return first.length() > 42 ? first.substring(0, 42) + "…" : first;
    }

    void renderAi(LinearLayout box, String body) {
        box.setContentDescription(body);
        java.util.ArrayList<Seg> segs = splitCalls(body);
        StringBuilder sig = new StringBuilder();
        for (int i = 0; i < segs.size(); i++) {
            Seg g = segs.get(i);
            sig.append(g.kind).append(':').append(g.kind == 1 ? g.name : String.valueOf(i)).append(';');
        }
        String sg = sig.toString();
        Object tg = box.getTag();
        if (sg.equals(tg) && System.currentTimeMillis() - lastRenderAt < 220) {
            final LinearLayout fb = box;
            final String fbBody = body;
            box.postDelayed(renderTick = new Runnable() {
                public void run() {
                    renderAi(fb, fbBody);
                }
            }, 240);
            return;
        }
        lastRenderAt = System.currentTimeMillis();
        if (sg.equals(tg) && box.getChildCount() > 0 && segs.size() > 0) {
            View last = box.getChildAt(box.getChildCount() - 1);
            Seg lg = segs.get(segs.size() - 1);
            if (lg.kind == 0 && last instanceof TextView) {
                ((TextView) last).setText(md(lg.text));
                return;
            }
            if (lg.kind == 1 && last instanceof LinearLayout) {
                Object o = last.getTag();
                if (o instanceof TextView) {
                    ((TextView) o).setText(lg.body.trim());
                }
                return;
            }
        }
        box.removeAllViews();
        box.setTag(sg);
        for (int i = 0; i < segs.size(); i++) {
            Seg g = segs.get(i);
            if (g.kind == 0) {
                String t = g.text.trim();
                if (t.length() == 0) {
                    continue;
                }
                final TextView tv = new TextView(this);
                final String whole = body;
                final String part = g.text.trim();
                tv.setOnLongClickListener(new View.OnLongClickListener() {
                    public boolean onLongClick(View v) {
                        android.widget.PopupMenu pm = new android.widget.PopupMenu(MainActivity.this, v);
                        pm.getMenu().add(0, 1, 0, "复制这一段");
                        pm.getMenu().add(0, 2, 1, "复制这条全文");
                        pm.getMenu().add(0, 3, 2, "展开看全文");
                        pm.getMenu().add(0, 4, 3, "让 AI 接着这个说");
                        pm.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
                            public boolean onMenuItemClick(android.view.MenuItem mi) {
                                if (mi.getItemId() == 1) {
                                    clipSet(part);
                                    Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                                } else if (mi.getItemId() == 2) {
                                    clipSet(whole);
                                    Toast.makeText(MainActivity.this, "已复制全文", Toast.LENGTH_SHORT).show();
                                } else if (mi.getItemId() == 3) {
                                    detailDlg("这一条全文", whole);
                                } else if (mi.getItemId() == 4) {
                                    chatInput.setText("接着上面这条继续：\n" + part);
                                    chatInput.setSelection(chatInput.getText().length());
                                }
                                return true;
                            }
                        });
                        pm.show();
                        return true;
                    }
                });
                tv.setText(md(t));
                tv.setTextSize(cfg.font);
                tv.setTextColor(TXT);
                tv.setLineSpacing(dp(4), 1f);
                tv.setTextIsSelectable(true);
                tv.setHorizontallyScrolling(false);
                tv.setPadding(dp(12), dp(9), dp(12), dp(9));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(CARD);
                tv.setBackground(bg);
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    tv.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                    tv.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(4);
                box.addView(tv, lp);
            } else {
                View cv = toolCard(g.name, g.attrs, g.body, g.open);
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp2.topMargin = dp(4);
                box.addView(cv, lp2);
            }
        }
    }

    LinearLayout addAiBubble(String body) {
        if (msgBox == null) {
            return null;
        }
        timeMark();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(3), dp(24), dp(3));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        renderAi(box, body);
        row.addView(box, new LinearLayout.LayoutParams(-1, -2));
        msgBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
        while (msgBox.getChildCount() > 60) {
            View old = msgBox.getChildAt(0);
            if ((lastAiTv != null && old == lastAiTv.getParent()) || (lastAiBox != null && old == lastAiBox.getParent())) {
                lastAiTv = null;
                lastAiBox = null;
                lastAiText = "";
            }
            if (old instanceof android.view.ViewGroup) {
                android.view.ViewGroup g0 = (android.view.ViewGroup) old;
                for (int q = 0; q < g0.getChildCount(); q++) {
                    View c0 = g0.getChildAt(q);
                    if (c0 instanceof TextView) {
                        ((TextView) c0).setTextIsSelectable(false);
                    }
                }
            }
            dropMsgIndex(old);
            msgBox.removeViewAt(0);
        }
        if (chatScroll != null) {
            chatScroll.post(new Runnable() {
                public void run() {
                    chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
                }
            });
        }
        return box;
    }

    String cleanRes(String s) {
        if (s == null) {
            return "";
        }
        String t = s;
        try {
            t = t.replaceAll("</result\\s*>", "");
            t = t.replaceAll("<result\\b[^>]*>", "");
        } catch (Throwable e) {
            t = t.replace("<result", "").replace("</result>", "");
        }
        t = t.replaceAll("\n{3,}", "\n\n");
        return t.trim();
    }

    public void chatResult(final boolean ok, final String desc, final long ms, final String detail) {
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    chatResult(ok, desc, ms, detail);
                }
            });
            return;
        }
        if (msgBox == null) {
            return;
        }
        timeMark();
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(8));
        bg.setColor(0xFF0D1317);
        bg.setStroke(dp(1), ok ? 0x3348E0A8 : 0x44CC5A5A);
        card.setBackground(bg);
        card.setPadding(dp(9), dp(5), dp(9), dp(5));

        final LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);

        TextView mk = new TextView(this);
        mk.setText(ok ? "✓" : "✗");
        mk.setTextSize(11);
        mk.setTextColor(ok ? ACC : 0xFFCC6A6A);
        head.addView(mk);

        TextView ds = new TextView(this);
        ds.setText(desc);
        ds.setTextSize(11);
        ds.setTextColor(0xFF9FB2BC);
        ds.setSingleLine(true);
        ds.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ds.setPadding(dp(5), 0, dp(4), 0);
        LinearLayout.LayoutParams dp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        head.addView(ds, dp1);

        TextView du = new TextView(this);
        du.setText((ms / 1000.0) + "s");
        du.setTextSize(9.5f);
        du.setTextColor(0x6670808A);
        head.addView(du);

        final TextView arrow = new TextView(this);
        arrow.setText("  ▸");
        arrow.setTextSize(10);
        arrow.setTextColor(SUB);
        head.addView(arrow);

        card.addView(head);

        final TextView body = new TextView(this);
        body.setText(cleanRes(detail));
        body.setTextSize(10.5f);
        body.setTextColor(0xFF8FA6B2);
        body.setTypeface(android.graphics.Typeface.MONOSPACE);
        body.setTextIsSelectable(true);
        body.setHorizontallyScrolling(false);
        body.setLineSpacing(dp(2), 1f);
        body.setPadding(dp(4), dp(6), dp(4), dp(2));
        body.setMaxLines(30);
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            body.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            body.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        }
        body.setVisibility(View.GONE);
        card.addView(body);

        final TextView more = new TextView(this);
        more.setText("全文 ⤢");
        more.setTextSize(10);
        more.setTextColor(ACC);
        more.setPadding(dp(4), dp(2), dp(4), dp(2));
        more.setVisibility(View.GONE);
        card.addView(more);

        final String full = detail == null ? "" : detail;
        final String title = desc;
        head.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                more.setVisibility(show ? View.VISIBLE : View.GONE);
                arrow.setText(show ? "  ▾" : "  ▸");
            }
        });
        head.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                detailDlg(title, cleanRes(full));
                return true;
            }
        });
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                detailDlg(title, cleanRes(full));
            }
        });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(2), dp(46), dp(2));
        row.addView(card, new LinearLayout.LayoutParams(-1, -2));
        msgBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
        while (msgBox.getChildCount() > 60) {
            View old = msgBox.getChildAt(0);
            if (old == row) {
                break;
            }
            dropMsgIndex(old);
            msgBox.removeViewAt(0);
            if (lastAiBox != null && old == lastAiBox.getParent()) {
                lastAiBox = null;
                lastAiTv = null;
                lastAiText = "";
            }
        }
        if (chatScroll != null) {
            chatScroll.post(new Runnable() {
                public void run() {
                    chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
                }
            });
        }
    }

    void detailDlg(String title, String text) {
        sheetDlg(title, text);
    }

    void sheetDlg(final String title, final String text) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        final String t = text == null ? "" : text;
        final android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(0xFF0B1216);
        rb.setCornerRadii(new float[]{dp(18), dp(18), dp(18), dp(18), 0, 0, 0, 0});
        root.setBackground(rb);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(14), dp(11), dp(8), dp(6));
        TextView tt = new TextView(this);
        tt.setText(title);
        tt.setTextSize(12.5f);
        tt.setTextColor(TXT);
        tt.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tt.setSingleLine(true);
        tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView hz = sheetBtn("横排");
        head.addView(hz);
        TextView full = sheetBtn("全屏");
        head.addView(full);
        TextView cp = sheetBtn("复制");
        head.addView(cp);
        TextView xb = sheetBtn("收起");
        head.addView(xb);
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));
        View grip = new View(this);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0xFF1E323A);
        gb.setCornerRadius(dp(2));
        grip.setBackground(gb);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(38), dp(3));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = dp(5);
        root.addView(grip, glp);
        final android.widget.ScrollView sv = new android.widget.ScrollView(this);
        final TextView tv = new TextView(this);
        tv.setText(t.trim());
        tv.setTextSize(11.5f);
        tv.setTextColor(TXT);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setHorizontallyScrolling(false);
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Math.max(9f, cfg.font - 1.5f));
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(14), dp(6), dp(14), dp(16));
        final android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.addView(tv, new android.widget.FrameLayout.LayoutParams(-1, -2));
        sv.addView(hsv, new android.widget.FrameLayout.LayoutParams(-1, -2));
        int hh = (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
        root.addView(sv, new LinearLayout.LayoutParams(-1, hh));
        d.setContentView(root);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams wp = w.getAttributes();
            wp.dimAmount = 0.62f;
            w.setAttributes(wp);
        }
        hz.setOnClickListener(new View.OnClickListener() {
            boolean on = false;

            public void onClick(View v) {
                on = !on;
                tv.setHorizontallyScrolling(on);
                android.widget.FrameLayout.LayoutParams p = (android.widget.FrameLayout.LayoutParams) tv.getLayoutParams();
                p.width = on ? android.widget.FrameLayout.LayoutParams.WRAP_CONTENT : android.widget.FrameLayout.LayoutParams.MATCH_PARENT;
                p.height = android.widget.FrameLayout.LayoutParams.WRAP_CONTENT;
                tv.setLayoutParams(p);
                hsv.setHorizontalScrollBarEnabled(on);
                hsv.scrollTo(0, 0);
                ((TextView) v).setText(on ? "折行" : "横排");
            }
        });
        full.setOnClickListener(new View.OnClickListener() {
            boolean big = false;

            public void onClick(View v) {
                big = !big;
                android.view.Window w2 = d.getWindow();
                if (w2 == null) {
                    return;
                }
                int hpx = big ? android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        : (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
                android.widget.LinearLayout.LayoutParams lp = (android.widget.LinearLayout.LayoutParams) sv.getLayoutParams();
                lp.height = hpx;
                sv.setLayoutParams(lp);
                ((TextView) v).setText(big ? "还原" : "全屏");
            }
        });
        cp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                clipSet(t);
                Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
            }
        });
        xb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
            }
        });
        d.show();
    }

    TextView sheetBtn(String lab) {
        TextView b = new TextView(this);
        b.setText(lab);
        b.setTextSize(10.5f);
        b.setTextColor(ACC);
        b.setPadding(dp(9), dp(5), dp(9), dp(5));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(9));
        g.setColor(0x1F33D6A0);
        b.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(5);
        b.setLayoutParams(lp);
        return b;
    }

    TextView addBubble(String body, int type) {
        if (msgBox == null) {
            return null;
        }
        if (type != 3) {
            timeMark();
        } else {
            pendingTs = 0;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView tv2 = new TextView(this);
        tv2.setText(type == 0 ? md(body) : body);
        tv2.setTextSize(cfg.font);
        tv2.setLineSpacing(dp(4), 1f);
        tv2.setTextIsSelectable(true);
        tv2.setHorizontallyScrolling(false);
        tv2.setFocusable(false);
        tv2.setFocusableInTouchMode(false);
        tv2.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.8f));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (type == 1) {
            bg.setColor(ACC);
            tv2.setTextColor(0xFF06231B);
            tv2.setPadding(dp(12), dp(9), dp(12), dp(9));
            tv2.setBackground(bg);
            row.setGravity(Gravity.RIGHT);
        } else if (type == 0) {
            bg.setColor(CARD);
            tv2.setTextColor(TXT);
            tv2.setPadding(dp(12), dp(9), dp(12), dp(9));
            tv2.setBackground(bg);
            row.setGravity(Gravity.LEFT);
        } else if (type == 2) {
            tv2.setTextColor(SUB);
            tv2.setTextSize(12);
            tv2.setPadding(dp(10), dp(3), dp(10), dp(3));
            row.setGravity(Gravity.LEFT);
        } else {
            tv2.setTextColor(0xFF7FD1B9);
            tv2.setTextSize(12);
            tv2.setPadding(dp(10), dp(3), dp(10), dp(3));
            row.setGravity(Gravity.CENTER);
        }
        final String copy = body;
        final LinearLayout rowRef = row;
        synchronized (msgOrder) {
            msgTexts.put(row, body);
            msgTypes.put(row, Integer.valueOf(type));
            msgOrder.add(row);
        }
        tv2.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View x) {
                bubbleMenu(copy, rowRef, type);
                return true;
            }
        });
        row.addView(tv2, new LinearLayout.LayoutParams(-2, -2));
        final boolean nearBottom = chatScroll == null || (chatScroll.getChildAt(0) != null
                && chatScroll.getChildAt(0).getBottom() - (chatScroll.getHeight() + chatScroll.getScrollY()) < dp(90));
        msgBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
        if (!restoring) {
            int cut = 0;
            while (msgBox.getChildCount() > WINMAX && cut < 80) {
                View old = msgBox.getChildAt(0);
                if (old == flowUpBar || old == flowDnBar) {
                    dropMsgIndex(old);
                    msgBox.removeViewAt(0);
                    continue;
                }
                if (old instanceof LinearLayout) {
                    View c0 = ((LinearLayout) old).getChildAt(0);
                    if (c0 instanceof TextView) {
                        ((TextView) c0).setTextIsSelectable(false);
                    }
                }
                if ((lastAiTv != null && old == lastAiTv.getParent()) || (lastAiBox != null && old == lastAiBox.getParent())) {
                    lastAiTv = null;
                    lastAiBox = null;
                    lastAiText = "";
                    lastAiShown = "";
                }
                dropMsgIndex(old);
                msgBox.removeViewAt(0);
                flowFrom++;
                flowN = Math.max(1, flowN - 1);
                cut++;
            }
        }
        if (nearBottom) {
            chatScroll.post(new Runnable() {
                public void run() {
                    chatScroll.fullScroll(ScrollView.FOCUS_DOWN);
                }
            });
        }
        return tv2;
    }

    String chatText() {
        StringBuilder b = new StringBuilder();
        if (msgBox == null) {
            return "";
        }
        for (int i = 0; i < msgBox.getChildCount(); i++) {
            View v = msgBox.getChildAt(i);
            if (v instanceof LinearLayout) {
                View c = ((LinearLayout) v).getChildAt(0);
                if (c instanceof TextView) {
                    b.append(((TextView) c).getText()).append('\n');
                } else if (c != null && c.getContentDescription() != null) {
                    b.append(c.getContentDescription()).append('\n');
                }
            }
        }
        return b.toString();
    }

    TextView webBack = null;

    void backToChat() {
        appendLog("点了「对话」，切回原生对话页");
        try {
            setDrawer(false);
        } catch (Throwable t) {
        }
        hideScrim();
        showWeb(false);
    }

    void showWeb(boolean web) {
        chatMode = !web;
        try {
            if (stepLayer != null) {
                stepLayer.setVisibility(View.VISIBLE);
            }
        } catch (Throwable t) {
        }
        if (chatView != null) {
            chatView.setVisibility(web ? View.GONE : View.VISIBLE);
            if (!web) {
                fixStack();
            }
        }
        try {
            if (wv != null) {
                wv.setVisibility(web ? View.VISIBLE : View.GONE);
                if (web) {
                    bolTop();
                    wv.onResume();
                    wv.resumeTimers();
                    String u = wv.getUrl();
                    if (u == null || u.length() == 0 || u.contains("about:blank")) {
                        String cu = chatUrlSaved();
                        if (isShareUrl(cu)) {
                            cu = "";
                        }
                        wv.loadUrl(cu.length() > 0 ? cu : Site.home(this));
                        appendLog("网页是空的，重新打开对话页");
                    }
                    wv.postDelayed(new Runnable() {
                        public void run() {
                            healPage("切到网页");
                        }
                    }, 1200L);
                }
                try {
                    bolTop();
                    panel.bringToFront();
                } catch (Throwable t) {
                }
                if (webBack != null) {
                    webBack.setVisibility(web ? View.VISIBLE : View.GONE);
                    if (web) {
                        webBack.bringToFront();
                    }
                }
            }
        } catch (Throwable t) {
        }
        webFocus(web);
        if (web) {
            appendLog("已切到网页界面；点左上「对话」或者面板里的「对话」切回来");
        }
    }

    void healPage(String why) {
        try {
            if (wv == null || isFinishing()) {
                return;
            }
            if (Agent.I != null && Agent.I.typing) {
                appendLog("正在打字，页面自检先放过（不动输入框、不重载页面）");
                return;
            }
            wv.evaluateJavascript("(function(){var ok=!!(window.Tyxy&&window.Tyxy.send);var t=document.body?document.body.innerText.length:0;return ok+':'+t;})()", new ValueCallback<String>() {
                public void onReceiveValue(final String v) {
                    String r = v == null ? "" : v.replace("\"", "");
                    boolean ok = r.startsWith("true");
                    int len = 0;
                    try {
                        int c = r.indexOf(':');
                        if (c > 0) {
                            len = Integer.parseInt(r.substring(c + 1).trim());
                        }
                    } catch (Throwable t) {
                    }
                    if (!ok || len < 20) {
                        appendLog("页面脚本不在或页面是空的（" + r + "），重新注入");
                        inject();
                        try {
                            if (len < 20) {
                                wv.postDelayed(new Runnable() {
                                    public void run() {
                                        try {
                                            wv.reload();
                                        } catch (Throwable t) {
                                        }
                                    }
                                }, 900L);
                            }
                        } catch (Throwable t) {
                        }
                    }
                }
            });
        } catch (Throwable t) {
            appendLog("页面自检失败：" + t);
        }
    }

    String selfText() {
        StringBuilder b = new StringBuilder();
        b.append("软件：蜥蜴 AI ").append(verName()).append("（包名 ").append(getPackageName()).append("）\n");
        b.append("系统：Android ").append(android.os.Build.VERSION.RELEASE).append(" / API ").append(android.os.Build.VERSION.SDK_INT).append('\n');
        try {
            b.append("权限：").append(Perm.describe(this)).append('\n');
        } catch (Throwable t) {
        }
        b.append("代理：").append(Agent.I != null && Agent.I.running ? "运行中，第 " + Agent.I.step + " 步" : "没跑").append('\n');
        b.append("页面：").append(lastUrl == null || lastUrl.length() == 0 ? "还没加载" : lastUrl).append('\n');
        b.append("站点：").append(Site.label(this)).append('\n');
        b.append("开关：自动开代理 ").append(cfg.autoStart ? "开" : "关")
                .append(" / 自动接手 ").append(cfg.autoTakeover ? "开" : "关")
                .append(" / 自动继续 ").append(cfg.autoContinue ? "开" : "关")
                .append(" / 保活 ").append(cfg.keepAlive ? "开" : "关").append('\n');
        b.append("节奏：").append(cfg.delayMin).append("~").append(cfg.delayMax).append("ms，步数上限 ").append(cfg.maxSteps).append('\n');
        try {
            b.append("MCP：").append(Mcp.listText(this).replace('\n', ' ')).append('\n');
        } catch (Throwable t) {
        }
        try {
            b.append("快捷指令：").append(Quick.list(this).size()).append(" 条\n");
        } catch (Throwable t) {
        }
        b.append("页面脚本版本：").append(verName()).append('\n');
        return b.toString();
    }

    String cfgTool(String key, String val) {
        if (key == null) {
            key = "";
        }
        if (key.length() == 0) {
            StringBuilder b = new StringBuilder();
            b.append("delayMin=").append(cfg.delayMin).append('\n');
            b.append("delayMax=").append(cfg.delayMax).append('\n');
            b.append("maxSteps=").append(cfg.maxSteps).append('\n');
            b.append("font=").append(cfg.font).append('\n');
            b.append("autoStart=").append(cfg.autoStart).append('\n');
            b.append("autoTakeover=").append(cfg.autoTakeover).append('\n');
            b.append("autoContinue=").append(cfg.autoContinue).append('\n');
            b.append("keepAlive=").append(cfg.keepAlive).append('\n');
            b.append("notes=").append(cfg.notes == null ? "" : cfg.notes).append('\n');
            b.append("改法：<cfg key=\"maxSteps\" value=\"40\"/>");
            return b.toString();
        }
        if (val == null || val.length() == 0) {
            if (key.equals("delayMin")) {
                return String.valueOf(cfg.delayMin);
            }
            if (key.equals("delayMax")) {
                return String.valueOf(cfg.delayMax);
            }
            if (key.equals("maxSteps")) {
                return String.valueOf(cfg.maxSteps);
            }
            if (key.equals("font")) {
                return String.valueOf(cfg.font);
            }
            if (key.equals("notes")) {
                return cfg.notes == null ? "" : cfg.notes;
            }
            if (key.equals("autoStart") || key.equals("autoTakeover") || key.equals("autoContinue") || key.equals("keepAlive")) {
                boolean v = key.equals("autoStart") ? cfg.autoStart : key.equals("autoTakeover") ? cfg.autoTakeover : key.equals("autoContinue") ? cfg.autoContinue : cfg.keepAlive;
                return v ? "true" : "false";
            }
            return "不认识这项。能改的：delayMin delayMax maxSteps font notes autoStart autoTakeover autoContinue keepAlive";
        }
        try {
            if (key.equals("delayMin")) {
                cfg.delayMin = Math.max(0, Math.min(8000, Integer.parseInt(val.trim())));
            } else if (key.equals("delayMax")) {
                cfg.delayMax = Math.max(cfg.delayMin, Math.min(20000, Integer.parseInt(val.trim())));
            } else if (key.equals("maxSteps")) {
                cfg.maxSteps = Math.max(1, Math.min(200, Integer.parseInt(val.trim())));
            } else if (key.equals("font")) {
                cfg.font = Math.max(10, Math.min(24, Integer.parseInt(val.trim())));
                applyFont(cfg.font);
            } else if (key.equals("notes")) {
                cfg.notes = val;
            } else if (key.equals("autoStart")) {
                cfg.autoStart = "true".equalsIgnoreCase(val.trim()) || "1".equals(val.trim());
            } else if (key.equals("autoTakeover")) {
                cfg.autoTakeover = "true".equalsIgnoreCase(val.trim()) || "1".equals(val.trim());
            } else if (key.equals("autoContinue")) {
                cfg.autoContinue = "true".equalsIgnoreCase(val.trim()) || "1".equals(val.trim());
            } else if (key.equals("keepAlive")) {
                cfg.keepAlive = "true".equalsIgnoreCase(val.trim()) || "1".equals(val.trim());
                if (cfg.keepAlive) {
                    KeepService.start(this);
                } else {
                    KeepService.stop(this);
                }
            } else {
                return "不认识这项。能改的：delayMin delayMax maxSteps font notes autoStart autoTakeover autoContinue keepAlive";
            }
            cfg.save(this);
            syncCfg();
            appendLog("AI 改了配置 " + key + " = " + val);
            return "已改： " + key + " = " + val;
        } catch (Throwable t) {
            return "改失败：" + t;
        }
    }

    String quickTool(String add, String text, String del) {
        try {
            if (del != null && del.length() > 0) {
                ArrayList<String> l = Quick.list(this);
                for (int i = l.size() - 1; i >= 0; i--) {
                    if (l.get(i).startsWith(del)) {
                        Quick.del(this, i);
                    }
                }
                rebuildQuick();
                return "删了 " + del + "，现在还剩 " + Quick.list(this).size() + " 条";
            }
            if (add != null && add.length() > 0 && text != null && text.length() > 0) {
                Quick.add(this, add + "\t" + text);
                rebuildQuick();
                return "加好了：" + add + " → " + text;
            }
            ArrayList<String> l = Quick.list(this);
            if (l.isEmpty()) {
                return "还没有快捷指令。加法：<quick add=\"名字\" text=\"发出去的话\"/>";
            }
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < l.size(); i++) {
                b.append(i + 1).append(". ").append(l.get(i)).append('\n');
            }
            return b.toString();
        } catch (Throwable t) {
            return "快捷指令操作失败：" + t;
        }
    }

    void rebuildQuick() {
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    rebuildQuick();
                }
            });
            return;
        }
        try {
            refreshQuick();
        } catch (Throwable t) {
        }
    }

    void openChatPage() {
        try {
            String u = chatUrlSaved();
            if (isShareUrl(u)) {
                u = "";
            }
            if (u.length() == 0) {
                u = Site.home(this);
            }
            wv.loadUrl(u);
            appendLog("重开对话页：" + u);
        } catch (Throwable t) {
            appendLog("重开失败：" + t);
        }
    }

    void clearWebCache() {
        Sheet.confirm(this, "清空网页缓存？", "只清网页的临时缓存和图片，登录状态、聊天记录都不动。页面会稍微慢一点，属正常。", "清掉", new Sheet.Go() {
            public void run() {
                try {
                    if (wv != null) {
                        wv.clearCache(true);
                    }
                    appendLog("已清空网页缓存");
                    Toast.makeText(MainActivity.this, "缓存清了，登录还在", Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                    appendLog("清缓存失败：" + t);
                }
            }
        });
    }

    void clearWebData() {
        Sheet.confirm(this, "清空网页全部数据？", "cookie、本地存储、IndexedDB 会一起清掉，等于在网页上退出登录，下一步要重新登录 DeepSeek。云端的聊天记录不受影响，本机的对话气泡也不动。", "我明白，继续", new Sheet.Go() {
            public void run() {
                clearWebData2();
            }
        });
    }

    void clearWebData2() {
        Sheet.confirm(this, "最后确认一次", "清完会直接把页面重开，你会看到登录界面，需要手机号/微信/邮箱重新登一次。确定要清？", "确定清空并重开", new Sheet.Go() {
            public void run() {
                try {
                    android.webkit.CookieManager cm = android.webkit.CookieManager.getInstance();
                    cm.removeAllCookies(null);
                    cm.flush();
                } catch (Throwable t) {
                }
                try {
                    android.webkit.WebStorage.getInstance().deleteAllData();
                } catch (Throwable t) {
                }
                try {
                    if (wv != null) {
                        wv.clearCache(true);
                        wv.clearFormData();
                        wv.clearHistory();
                        wv.clearSslPreferences();
                    }
                } catch (Throwable t) {
                }
                try {
                    forgetChatUrl();
                } catch (Throwable t) {
                }
                appendLog("已清空网页全部数据（含登录态），请重新登录");
                chatAdd("系统", "网页数据清干净了，登录态也一并清掉。现在跳到登录页，登完回来点「开始代理」就行。");
                openChatPage();
            }
        });
    }

    void allAuto() {
        cfg.autoStart = true;
        cfg.autoTakeover = true;
        cfg.autoContinue = true;
        cfg.save(this);
        syncCfg();
        appendLog("已一键打开：自动开代理 / 自动接手 / 自动继续");
        Toast.makeText(this, "三个自动都开了，发一句就全程自己跑", Toast.LENGTH_SHORT).show();
    }

    String runState() {
        try {
            if (Agent.I == null) {
                return "代理还没初始化";
            }
            if (!Agent.I.running) {
                return "没在跑 · 发消息会自动开始";
            }
            return "正在跑 · 第 " + Agent.I.step + " 步";
        } catch (Throwable t) {
            return "读不到状态";
        }
    }

    void bgCrashDlg() {
        StringBuilder b = new StringBuilder();
        int n = Crash.bgCount(this);
        b.append("已经兜住 ").append(n).append(" 次后台异常。\n\n");
        b.append("这些异常出现在后台线程（探测通道、写文件、刷列表之类），以前会让整个 App 直接退出，");
        b.append("现在只记下来、弹一句提示，主流程继续。主线程的真崩还是照旧记录在「上次崩溃记录」里。\n\n");
        if (Crash.bgAt(this) > 0) {
            b.append("最近一次：").append(ago(Crash.bgAt(this))).append("\n");
        }
        b.append("记录文件：").append(Crash.path(this));
        String[] items = new String[]{"复制这份说明", "清掉计数"};
        Sheet.list(this, "后台异常", b.toString(), items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    copy(Crash.bgCount(MainActivity.this) + " 次后台异常，" + Crash.path(MainActivity.this));
                } else {
                    Crash.clearBg(MainActivity.this);
                    Toast.makeText(MainActivity.this, "计数已清零", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    void runStateDlg() {
        StringBuilder b = new StringBuilder();
        b.append("运行中：").append(Agent.I != null && Agent.I.running ? "是" : "否").append('\n');
        b.append("当前步数：").append(Agent.I == null ? "-" : String.valueOf(Agent.I.step)).append('\n');
        b.append("自动开代理：").append(cfg.autoStart ? "开" : "关").append('\n');
        b.append("自动接手：").append(cfg.autoTakeover ? "开" : "关").append('\n');
        b.append("自动继续：").append(cfg.autoContinue ? "开" : "关").append('\n');
        b.append("保活：").append(cfg.keepAlive ? "开" : "关").append('\n');
        b.append("页面：").append(lastUrl == null || lastUrl.length() == 0 ? "还没加载" : lastUrl).append('\n');
        b.append("最近回复：").append(Agent.I == null ? "-" : Agent.I.lastAgoText()).append('\n');
        b.append('\n').append("—— 通道 ——\n");
        b.append(Priv.shortLine(this)).append('\n');
        if (Priv.LAST_PROBE_AT > 0) {
            b.append("上次体检：").append(ago(Priv.LAST_PROBE_AT)).append(" · ").append(Priv.LAST_PROBE).append('\n');
        } else {
            b.append("上次体检：还没跑过（权限自检里有「全链路实测」）\n");
        }
        b.append('\n').append("—— 稳定 ——\n");
        b.append("后台异常已兜住：").append(Crash.bgCount(this)).append(" 次");
        if (Crash.bgAt(this) > 0) {
            b.append("（最近 ").append(ago(Crash.bgAt(this))).append("）");
        }
        b.append('\n');
        String cr = Crash.last(this);
        b.append("上次崩溃记录：").append(cr.length() == 0 ? "没有" : ago(CrashStoreAt(this))).append('\n');
        b.append("页面状态：").append(PageGuard.label()).append('\n');
        b.append("步数：").append(Agent.I == null ? "-" : String.valueOf(Agent.I.step));
        Sheet.info(this, "此刻运行状态", b.toString());
    }

    long CrashStoreAt(Context c) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "crash.log");
            return f.exists() ? f.lastModified() : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    String ago(long at) {
        long d = System.currentTimeMillis() - at;
        if (d < 60000L) {
            return "刚刚";
        }
        if (d < 3600000L) {
            return (d / 60000L) + " 分钟前";
        }
        if (d < 86400000L) {
            return (d / 3600000L) + " 小时前";
        }
        return (d / 86400000L) + " 天前";
    }

    boolean askedTakeover = false;

    void askTakeover() {
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    askTakeover();
                }
            });
            return;
        }
        if (askedTakeover) {
            return;
        }
        askedTakeover = true;
        Sheet.confirm(this, "要不要以后都自动执行？", "刚才那条回复里有动手的请求，但代理没开，所以停在那儿等你点「接手」。开了「自动接手」，以后这种情况我自己接上，不用你点。", "以后都自动", new Sheet.Go() {
            public void run() {
                cfg.autoTakeover = true;
                cfg.save(MainActivity.this);
                syncCfg();
                Toast.makeText(MainActivity.this, "已开：以后要动手机我直接接上", Toast.LENGTH_SHORT).show();
            }
        });
    }

    boolean a11yOn() {
        try {
            String v = android.provider.Settings.Secure.getString(getContentResolver(), "enabled_accessibility_services");
            if (v == null) {
                return false;
            }
            return v.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    void permDlg() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(6));

        final TextView head = new TextView(this);
        head.setTextSize(12);
        head.setTextColor(TXT);
        head.setLineSpacing(dp(3), 1f);
        head.setText(authLines());
        box.addView(head);

        TextView t1 = new TextView(this);
        t1.setText("① Shizuku / Shevery　点一下弹授权框");
        t1.setTextSize(13);
        t1.setTextColor(0xFF06231B);
        t1.setGravity(Gravity.CENTER);
        t1.setPadding(dp(10), dp(13), dp(10), dp(13));
        GradientDrawable g1 = new GradientDrawable();
        g1.setColor(ACC);
        g1.setCornerRadius(dp(14));
        t1.setBackground(g1);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(-1, -2);
        lp1.topMargin = dp(10);
        t1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                szTap(head);
            }
        });
        box.addView(t1, lp1);

        TextView t2 = new TextView(this);
        t2.setText("② Dhizuku 兼容　点一下弹授权框");
        t2.setTextSize(13);
        t2.setTextColor(0xFF06231B);
        t2.setGravity(Gravity.CENTER);
        t2.setPadding(dp(10), dp(13), dp(10), dp(13));
        GradientDrawable g2 = new GradientDrawable();
        g2.setColor(0xFF7FD6B6);
        g2.setCornerRadius(dp(14));
        t2.setBackground(g2);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = dp(8);
        t2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dzTap(head);
            }
        });
        box.addView(t2, lp2);

        TextView t3 = new TextView(this);
        t3.setText("③ Root　点一下要 su 权限");
        t3.setTextSize(13);
        t3.setTextColor(TXT);
        t3.setGravity(Gravity.CENTER);
        t3.setPadding(dp(10), dp(13), dp(10), dp(13));
        GradientDrawable g3 = new GradientDrawable();
        g3.setColor(0xFF243A42);
        g3.setCornerRadius(dp(14));
        g3.setStroke(dp(1), 0x5533D6A0);
        t3.setBackground(g3);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(-1, -2);
        lp3.topMargin = dp(8);
        t3.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                rootTap(head);
            }
        });
        box.addView(t3, lp3);

        TextView t4 = new TextView(this);
        t4.setText("更多：无障碍 / 存储 / 自检 / 全链路实测");
        t4.setTextSize(11);
        t4.setTextColor(TXT);
        t4.setGravity(Gravity.CENTER);
        t4.setPadding(dp(6), dp(12), dp(6), dp(6));
        t4.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                permMoreDlg();
            }
        });
        box.addView(t4);

        new AlertDialog.Builder(this)
                .setTitle("授权")
                .setView(new android.widget.ScrollView(this) {{
                    addView(box);
                }})
                .setNegativeButton("关闭", null)
                .show();
    }

    String shortSz() {
        if (Priv.szPing()) {
            return "服务在线，还没授权";
        }
        String who = Priv.szWho(this);
        if (who.length() == 0) {
            return "没装 Shizuku 或兼容实现";
        }
        return "装了 " + who + "，服务没连上";
    }

    String shortDz() {
        if (Priv.dzAvailable()) {
            return "已连上，还没授权";
        }
        String own = Priv.owner(this);
        return own.length() == 0 ? "没有设备/资料所有者" : own + " 还没放行本应用";
    }

    String dzApp() {
        String own = Priv.owner(this);
        if (own.length() > 0 && own.indexOf('/') > 0) {
            return own.substring(0, own.indexOf('/'));
        }
        String[] au = Priv.dzAuths(this);
        if (au.length > 0) {
            int i = au[0].lastIndexOf(".dhizuku_server.provider");
            if (i > 0) {
                return au[0].substring(0, i);
            }
        }
        if (Priv.installed(this, Priv.SV_PKG)) {
            return Priv.SV_PKG;
        }
        return Priv.DZ_PKG;
    }

    String authLines() {
        StringBuilder sb = new StringBuilder();
        sb.append("现在身份：").append(Priv.which()).append('\n');
        sb.append("Shizuku：").append(Priv.szBrief()).append('\n');
        sb.append("Dhizuku：").append(Priv.dzBrief(this)).append('\n');
        sb.append("Root：").append(Exec.hasRoot() ? "✓ 有" : "没有");
        return sb.toString();
    }

    void copyDiag() {
        StringBuilder b = new StringBuilder();
        try {
            b.append(Priv.diag(this));
        } catch (Throwable t) {
            b.append("诊断生成失败：").append(t).append('\n');
        }
        b.append("无障碍：").append(a11yOn() ? "已开" : "没开").append('\n');
        b.append("前台包名：").append(Ui.pkg()).append('\n');
        b.append("存储全访问：").append(Perm.allFiles(this) ? "有" : "没有").append('\n');
        b.append("电池白名单：").append(Keep.battOk(this) ? "有" : "没有").append('\n');
        b.append("版本：").append(version()).append("\n");
        b.append("站点：").append(Site.label(this)).append('\n');
        b.append("页面：").append(lastUrl == null || lastUrl.length() == 0 ? "还没加载" : lastUrl).append('\n');
        if (Agent.I != null) {
            String pa = Agent.I.readJs("(window.Tyxy&&window.Tyxy.probe?JSON.stringify(window.Tyxy.probe()):'noscript')", 2200);
            b.append("页面脚本：").append(Agent.brief(pa)).append('\n');
        }
        b.append("\n");
        String lg;
        synchronized (logBuf) {
            lg = logBuf.toString();
        }
        int cut = lg.length() - 4000;
        b.append("【最近日志】\n").append(cut > 0 ? lg.substring(cut) : lg);
        String all = b.toString();
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("tyxy-diag", all));
            toastMsg("诊断已复制（" + all.length() + " 字），可在关于页联系作者邮箱反馈");
        } catch (Throwable t) {
            Sheet.info(this, "诊断报告", all);
        }
        appendLog("已生成通道诊断 " + all.length() + " 字");
    }

    long szPokeAt;

    void hookBinderUi() {
        Priv.onBind = new Runnable() {
            public void run() {
                refreshAuthHead(null);
            }
        };
        Priv.hookBinder();
    }

    void openShizukuApp() {
        try {
            Intent i = new Intent();
            i.setComponent(new android.content.ComponentName(Priv.SZ_PKG, "moe.shizuku.manager.MainActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        } catch (Throwable t) {
            appendLog("显式打开 Shizuku 失败：" + t.getClass().getSimpleName());
        }
        try {
            Intent i = new Intent();
            i.setComponent(new android.content.ComponentName(Priv.SV_PKG, "moe.shizuku.manager.MainActivity"));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        } catch (Throwable t) {
            appendLog("显式打开 Shevery 失败：" + t.getClass().getSimpleName());
        }
        if (Priv.installed(this, Priv.SV_PKG)) {
            openPkg(Priv.SV_PKG, "打不开 Shevery，请手动打开");
            return;
        }
        if (Priv.installed(this, Priv.SZ_PKG)) {
            openPkg(Priv.SZ_PKG, "打不开 Shizuku，请手动打开");
            return;
        }
        toastMsg("没找到 Shizuku 或 Shevery");
    }

    void shizukuHelp() {
        final String[] items = new String[]{"打开 Shizuku / Shevery", "本应用为什么会不弹窗", "全链路实测（真的跑 id）"};
        Sheet.list(this, "Shizuku 授权没弹窗", "Shizuku 只给一次机会：在弹窗里点过拒绝，之后就不再弹，只能去它自己的列表里手动打开。", items,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        if (w == 0) {
                            openShizukuApp();
                        } else if (w == 1) {
                            Sheet.info(MainActivity.this, "不弹窗的几种原因",
                                    "1、在弹窗里点过「拒绝」：服务会记住，之后请求都不弹。去它的「已授权的应用」里把本应用手工打开。\n\n"
                                            + "2、服务没启动：主界面显示「服务未运行」，用无线调试或 root 启动一次。\n\n"
                                            + "3、本应用被系统冻结/后台限制：把本应用从电池优化里放出来，保持在前台点。\n\n"
                                            + "4、你用的是 Shevery（Shizuku 的分支，包名不一样）：它只给自己的授权列表里的应用发服务。本应用已经会用广播直接向它要 binder，还不行就去 Shevery 的授权列表里打开本应用。\n\n"
                                            + "点「打开 Shizuku / Shevery」就能去列表里看。");
                        } else {
                            probeRun();
                        }
                    }
                });
    }

    void startDirectAsk(final int code, final TextView head) {
        Priv.szAskBinder(this);
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                long end = System.currentTimeMillis() + 1500L;
                while (System.currentTimeMillis() < end && !ShizukuDirect.connected()) {
                    Priv.szAskBinder(Agent.UI);
                    try {
                        Thread.sleep(200);
                    } catch (Throwable t) {
                    }
                }
                if (!ShizukuDirect.connected()) {
                    appendLog("广播没回传 binder，直连不可用");
                    return;
                }
                final boolean[] asked = new boolean[]{false};
                asked[0] = ShizukuDirect.ask(code);
                appendLog("直连请求授权=" + asked[0] + " " + ShizukuDirect.describe() + " err=" + ShizukuDirect.LAST_ERR);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (asked[0]) {
                            toastMsg("已通过直连请求授权，看 Shevery 弹不弹窗");
                        } else {
                            toastMsg("直连请求没发出去：" + ShizukuDirect.LAST_ERR);
                        }
                    }
                });
                long stop = System.currentTimeMillis() + 45000L;
                while (System.currentTimeMillis() < stop) {
                    if (ShizukuDirect.selfOk()) {
                        Priv.szForget();
                        final String[] who = new String[]{""};
                        try {
                            String o = ShizukuDirect.run(Agent.UI, "id", 8);
                            if (o != null) {
                                int nl = o.indexOf('\n');
                                who[0] = (nl < 0 ? o : o.substring(nl + 1)).trim();
                            }
                        } catch (Throwable t) {
                        }
                        runOnUiThread(new Runnable() {
                            public void run() {
                                toastMsg("Shizuku 授权成功（直连）");
                                chatAdd("系统", "Shizuku 授权成功，命令会走 shell 级" + (who[0].length() > 0 ? "\n" + who[0] : ""));
                                refreshAuthHead(head);
                            }
                        });
                        return;
                    }
                    try {
                        Thread.sleep(700);
                    } catch (Throwable t) {
                    }
                }
            }
        }, "tyxy-szdir");
    }

    void szTap(final TextView head) {
        Priv.szForget();
        boolean bound = false;
        boolean granted = false;
        try {
            bound = Priv.szPing();
        } catch (Throwable t) {
            bound = false;
        }
        try {
            granted = Priv.szGranted();
        } catch (Throwable t) {
            granted = false;
        }
        if (granted) {
            int u = -1;
            try {
                u = Priv.szUid();
            } catch (Throwable t) {
            }
            appendLog("点 Shizuku 授权：已经可用（直连或官方 binder 已通）uid=" + u);
            toastMsg("已经能用了" + (u > 0 ? "，uid=" + u : "") + "，不用再授权");
            refreshAuthHead(head);
            return;
        }
        boolean rat = false;
        try {
            rat = rikka.shizuku.Shizuku.shouldShowRequestPermissionRationale();
        } catch (Throwable t) {
            rat = false;
        }
        appendLog("点 Shizuku 授权：binder=" + bound + " 已授权=" + granted + " rationale=" + rat);
        if (granted && bound) {
            toastMsg("Shizuku 已授权，uid=" + Priv.szUid());
            refreshAuthHead(head);
            return;
        }
        final int code = 1000 + (int) (System.currentTimeMillis() % 50000);
        final boolean[] done = new boolean[]{false};
        final rikka.shizuku.Shizuku.OnRequestPermissionResultListener li = new rikka.shizuku.Shizuku.OnRequestPermissionResultListener() {
            public void onRequestPermissionResult(int req, int grant) {
                if (req != code) {
                    return;
                }
                done[0] = true;
                try {
                    rikka.shizuku.Shizuku.removeRequestPermissionResultListener(this);
                } catch (Throwable t) {
                }
                Priv.szForget();
                boolean g = false;
                try {
                    g = rikka.shizuku.Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED;
                } catch (Throwable t) {
                    g = false;
                }
                if (g) {
                    toastMsg("Shizuku 授权成功，uid=" + Priv.szUid());
                    chatAdd("系统", "Shizuku 授权成功，命令会走 shell 级");
                } else if (grant == android.content.pm.PackageManager.PERMISSION_DENIED) {
                    toastMsg("弹窗里点了拒绝：再点一次不会弹了，去 Shizuku 列表里手动打开");
                    shizukuHelp();
                } else {
                    toastMsg("没拿到授权（结果码 " + grant + "）");
                }
                appendLog("Shizuku 授权回调：grant=" + grant + " 现在=" + g);
                refreshAuthHead(head);
            }
        };
        try {
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(li);
        } catch (Throwable t) {
            appendLog("注册授权监听失败：" + t);
        }
        startDirectAsk(code, head);
        boolean sent = false;
        try {
            rikka.shizuku.Shizuku.requestPermission(code);
            sent = true;
            appendLog("已请求 Shizuku 授权 code=" + code);
        } catch (Throwable t) {
            appendLog("请求抛错：" + t.getClass().getSimpleName() + " " + t.getMessage());
            if (Priv.rikkaPing()) {
                toastMsg("服务在，但 Shizuku 不给弹：本应用被拒绝过，去列表里手动开");
                shizukuHelp();
                try {
                    rikka.shizuku.Shizuku.removeRequestPermissionResultListener(li);
                } catch (Throwable t2) {
                }
                return;
            }
        }
        if (sent) {
            toastMsg("已向 Shizuku 发请求，看它有没有弹窗");
        } else {
            toastMsg("正在连 Shizuku 服务…");
            Priv.szPoke(this);
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    long end = System.currentTimeMillis() + 4000L;
                    while (System.currentTimeMillis() < end && !Priv.szPing()) {
                        try {
                            Thread.sleep(150);
                        } catch (Throwable t) {
                        }
                    }
                    final boolean live = Priv.szPing();
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (!live) {
                                try {
                                    rikka.shizuku.Shizuku.removeRequestPermissionResultListener(li);
                                } catch (Throwable t) {
                                }
                                appendLog("连了 4 秒 binder 还是没到");
                                toastMsg("Shizuku 服务没连上");
                                shizukuHelp();
                                return;
                            }
                            try {
                                rikka.shizuku.Shizuku.requestPermission(code);
                                toastMsg("服务连上了，已重新发请求");
                                appendLog("binder 到了，重新请求 code=" + code);
                            } catch (Throwable t) {
                                toastMsg("请求还是发不出去：" + t.getClass().getSimpleName());
                                appendLog("重试请求失败：" + t);
                            }
                        }
                    });
                }
            }, "tyxy-szask");
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(15000);
                } catch (Throwable t) {
                }
                if (done[0]) {
                    return;
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (done[0]) {
                            return;
                        }
                        try {
                            rikka.shizuku.Shizuku.removeRequestPermissionResultListener(li);
                        } catch (Throwable t) {
                        }
                        appendLog("15 秒没等到 Shizuku 结果");
                        toastMsg("15 秒没反应：多半是之前点过拒绝，Shizuku 不再弹");
                        shizukuHelp();
                        refreshAuthHead(head);
                    }
                });
            }
        }, "tyxy-szwait");
    }

    void dzTap(final TextView head) {
        boolean ini = Priv.dzInit(this);
        boolean granted = Priv.dzGranted();
        appendLog("点 Dhizuku 授权：init=" + ini + " 已授权=" + granted);
        if (granted) {
            toastMsg("Dhizuku 已授权");
            refreshAuthHead(head);
            return;
        }
        final boolean[] got = new boolean[]{false};
        try {
            com.rosan.dhizuku.api.Dhizuku.requestPermission(new com.rosan.dhizuku.api.DhizukuRequestPermissionListener() {
                public void onRequestPermission(int grant) {
                    got[0] = true;
                    boolean ok = grant == android.content.pm.PackageManager.PERMISSION_GRANTED;
                    Priv.DZ_OK = ok ? 1 : 0;
                    Priv.DZ_KICK = 0;
                    toastMsg(ok ? "Dhizuku 授权成功" : "Dhizuku 没给权限（码 " + grant + "）");
                    appendLog("Dhizuku 授权回调：" + grant);
                    refreshAuthHead(head);
                }
            });
            toastMsg("已向 Dhizuku 发请求，看它弹出的授权页");
            appendLog("已向 Dhizuku 发授权请求");
        } catch (Throwable t) {
            appendLog("Dhizuku 请求失败：" + t.getClass().getSimpleName() + " " + t.getMessage());
            String own = Priv.owner(this);
            String app = dzApp();
            Sheet.info(this, "Dhizuku 授权页没起来",
                    "原因：" + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage())
                            + "\n\n设备/资料所有者：" + (own.length() == 0 ? "无" : own)
                            + "\n\nDhizuku 的授权页由所有者应用弹出。让 " + (own.length() == 0 ? "Dhizuku 或 Shevery" : own)
                            + " 成为设备所有者（或当前用户的管理员）后，再点一次这个按钮；也可以直接在它的「设备所有者 → 应用委派」里把本应用打开。");
            if (own.length() > 0 && !own.equals(app)) {
                openPkg(own, "打不开 " + own + "，请手动打开");
            } else if (app.length() > 0) {
                openPkg(app, "打不开 " + app + "，请手动打开");
            }
            return;
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(15000);
                } catch (Throwable t) {
                }
                if (got[0]) {
                    return;
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (got[0]) {
                            return;
                        }
                        appendLog("15 秒没等到 Dhizuku 结果");
                        String own = Priv.owner(MainActivity.this);
                        Sheet.info(MainActivity.this, "Dhizuku 没回结果", "请求发出去了，但 15 秒没收到结果。\n\n"
                                + "去 " + (own.length() == 0 ? "Dhizuku / Shevery" : own) + " 的「设备所有者 → 应用委派」里看本应用有没有被拒绝过；"
                                + "被拒绝过的不会再弹，只能在列表里手动打开。");
                    }
                });
            }
        }, "tyxy-dzwait");
    }

    void rootTap(final TextView head) {
        toastMsg("正在要 root…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                Exec.probeRoot();
                final boolean ok = Exec.hasRoot();
                runOnUiThread(new Runnable() {
                    public void run() {
                        toastMsg(ok ? "root 可用" : "没有拿到 root（没 root 或你在 su 框里点了拒绝）");
                        refreshAuthHead(head);
                    }
                });
            }
        }, "tyxy-root");
    }

    void refreshAuthHead(final TextView head) {
        runOnUiThread(new Runnable() {
            public void run() {
                if (head != null) {
                    head.setText(authLines());
                }
            }
        });
    }

    void permMoreDlg() {
        String a11y = a11yOn() ? "✓ " : "✗ ";
        String sto = Perm.allFiles(this) ? "✓ " : "✗ ";
        String bat = Keep.battOk(this) ? "✓ " : "✗ ";
        final String[] items = new String[]{
                a11y + "无障碍服务（读屏/点击/输入）",
                sto + "所有文件访问 / 存储权限",
                bat + "电池白名单（后台不被杀）",
                "节奏与限流（防封号）",
                "截屏授权（安卓 11 以下必需）",
                "权限自检（为什么连不上）",
                "全链路实测（真的执行 id，看哪条通道活着）",
                "Dhizuku 自检（owner / provider / init 逐步打）"
        };
        Sheet.list(this, "更多授权项", "前三项是系统权限，后三项是诊断", items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    try {
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    } catch (Throwable t) {
                        appendLog("打不开无障碍设置：" + t);
                    }
                } else if (w == 1) {
                    Perm.ask(MainActivity.this);
                } else if (w == 2) {
                    askBattery();
                } else if (w == 3) {
                    Rate.bind(MainActivity.this);
                    String st = Rate.status();
                    appendLog(st);
                    chatAdd("系统", st);
                    Toast.makeText(MainActivity.this, st, Toast.LENGTH_LONG).show();
                } else if (w == 4) {
                    askCapture();
                } else if (w == 5) {
                    selfCheck();
                } else if (w == 6) {
                    probeRun();
                } else if (w == 7) {
                    dzDiag();
                }
            }
        });
    }

    boolean declared(String perm) {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), android.content.pm.PackageManager.GET_PERMISSIONS);
            if (pi.requestedPermissions == null) {
                return false;
            }
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                if (perm.equals(pi.requestedPermissions[i])) {
                    return true;
                }
            }
        } catch (Throwable t) {
        }
        return false;
    }

    void selfCheck() {
        StringBuilder sb = new StringBuilder();
        sb.append("包名：").append(getPackageName()).append("\n");
        sb.append("系统：Android ").append(android.os.Build.VERSION.RELEASE).append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n\n");
        boolean szDecl = declared("moe.shizuku.manager.permission.API_V23");
        boolean dhDecl = declared("com.rosan.dhizuku.permission.API");
        sb.append("① 声明权限：Shizuku ").append(szDecl ? "是" : "否").append("，Dhizuku ").append(dhDecl ? "是" : "否").append("\n");
        sb.append("② ShizukuProvider 注册：").append(providerOk() ? "正常" : "查不到（清单被改坏了？）").append("\n");
        String dp;
        try {
            dp = ShizukuDirect.describeMore();
        } catch (Throwable t) {
            dp = "读不到";
        }
        sb.append("②b 直连服务（Shevery 等）：").append(dp).append("\n");
        sb.append("③ Shizuku：").append(Priv.szState(this)).append("\n");
        sb.append("④ Dhizuku：").append(Priv.dzState(this)).append("\n");
        sb.append("⑤ root：").append(Exec.hasRoot() ? "有" : "没有").append("\n");
        String a11y = "没开";
        try {
            String v = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            a11y = v != null && v.contains(getPackageName()) ? "已开" : "没开";
        } catch (Throwable t) {
        }
        sb.append("⑥ 无障碍：").append(a11y).append("\n");
        sb.append("⑦ 投屏：").append(Screen.hasProjection() ? "已授权" : "没授权").append("\n");
        sb.append("⑧ 存储：").append(Perm.describe(this)).append("\n");
        sb.append("⑨ 当前执行身份：").append(Priv.which()).append("\n\n");
        sb.append("下一步：\n");
        if (!"已开".equals(a11y)) {
            sb.append("· 无障碍没开，读屏/点击/输入全用不了，先点「无障碍服务」去开\n");
        }
        String szp = Priv.szWho(this);
        if (szp.length() == 0) {
            sb.append("· 没有任何 Shizuku 实现：装官方 Shizuku，或带兼容接口的 Shevery，再用 root 或无线调试把服务启动一次\n");
        } else if (!Priv.szPing()) {
            sb.append("· 装了 ").append(szp).append(" 但服务不在线：打开它把服务启动，再回来点「Shizuku / Shevery 授权」\n");
        } else if (!Priv.szGranted()) {
            sb.append("· 服务在线但没授权：点「Shizuku / Shevery 授权」，在弹框里点允许\n");
        }
        if (!Priv.dzGranted()) {
            sb.append("· Dhizuku 兼容通道：").append(Priv.dzState(this)).append('\n');
        }
        sb.append("· 想知道哪条通道真的能跑命令，点「全链路实测」\n");
        final String txt = sb.toString();
        appendLog(txt.replace("\n", " | "));
        new AlertDialog.Builder(this)
                .setTitle("权限自检")
                .setMessage(txt)
                .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("selfcheck", txt));
                        Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    boolean providerOk() {
        try {
            return getPackageManager().resolveContentProvider(getPackageName() + ".shizuku", 0) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    void dzDiag() {
        final TextView tv = new TextView(this);
        tv.setTextSize(11.5f);
        tv.setTextColor(TXT);
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        tv.setText("正在查…");
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Dhizuku 自检")
                .setView(new android.widget.ScrollView(this) {{
                    addView(tv);
                }})
                .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dd, int w) {
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("dz", tv.getText().toString()));
                            toastMsg("已复制");
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNegativeButton("关", null)
                .create();
        d.show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final StringBuilder b = new StringBuilder();
                b.append("所有者：").append(Priv.owner(MainActivity.this)).append('\n');
                try {
                    b.append("owner 包名（Dhizuku 认的）：").append(com.rosan.dhizuku.api.Dhizuku.getOwnerPackageName()).append('\n');
                } catch (Throwable t) {
                    b.append("owner 包名读不到：").append(t.getClass().getSimpleName()).append('\n');
                }
                b.append("本机 dhizuku provider：").append(Priv.dzAuths(MainActivity.this).length == 0 ? "没找到" : Priv.join(Priv.dzAuths(MainActivity.this))).append('\n');
                b.append("装着的相关包：").append(Priv.pkgs(MainActivity.this)).append('\n');
                boolean ini;
                try {
                    ini = dzIsInit();
                } catch (Throwable t) {
                    ini = false;
                }
                b.append("isInitialized：").append(ini).append('\n');
                try {
                    b.append("isAvailable：").append(com.rosan.dhizuku.api.Dhizuku.isAvailable()).append('\n');
                } catch (Throwable t) {
                    b.append("isAvailable 抛错：").append(t.getClass().getSimpleName()).append('\n');
                }
                Priv.dzInit(MainActivity.this);
                b.append("在线：").append(Priv.dzAvailable()).append('\n');
                b.append("现在授权：").append(Priv.dzGranted()).append('\n');
                try {
                    b.append("服务版本：").append(com.rosan.dhizuku.api.Dhizuku.getVersionName()).append('\n');
                } catch (Throwable t) {
                }
                b.append("直连状态：").append(Priv.dzDirectBrief(MainActivity.this)).append('\n');
                b.append("\n可复制后通过关于页的邮箱联系作者反馈。");
                runOnUiThread(new Runnable() {
                    public void run() {
                        tv.setText(b.toString());
                        appendLog("Dhizuku 自检：" + b.toString().replace("\n", " | "));
                    }
                });
            }
        }, "tyxy-dzdiag");
    }

    boolean dzIsInit() {
        try {
            return com.rosan.dhizuku.api.Dhizuku.isInitialized();
        } catch (Throwable t) {
            return false;
        }
    }

    void probeRun() {
        final TextView tv = new TextView(this);
        tv.setTextSize(11.5f);
        tv.setTextColor(TXT);
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(16), dp(10), dp(16), dp(10));
        tv.setText("正在逐条实测（每条最多等 8 秒）…");
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("全链路实测")
                .setView(new android.widget.ScrollView(this) {{
                    addView(tv);
                }})
                .setPositiveButton("关闭", null)
                .create();
        d.show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = Priv.probe(MainActivity.this);
                runOnUiThread(new Runnable() {
                    public void run() {
                        tv.setText(r);
                        appendLog(r.replace("\n", " | "));
                        chatAdd("系统", "全链路实测：\n" + r);
                    }
                });
            }
        }, "tyxy-probe");
    }

    void wakeAll() {
        StringBuilder sb = new StringBuilder();
        String szWho = Priv.szWho(this);
        boolean szInst = szWho.length() > 0;
        sb.append("Shizuku：").append(Priv.szState(this)).append("\n");
        sb.append("Dhizuku：").append(Priv.dzState(this)).append("\n");
        Priv.szPoke(this);
        boolean ping = Priv.szPing();
        if (szInst) {
            if (!ping) {
                String op = Priv.installed(this, Priv.SV_PKG) ? Priv.SV_PKG : Priv.SZ_PKG;
                openPkg(op, "打不开 " + szWho);
                sb.append("\n已打开 ").append(szWho).append("：在里面把服务启动（root 或无线调试），然后回本应用点「Shizuku / Shevery 授权」。");
            } else if (!Priv.szGranted()) {
                Priv.szRequest(this, 20, new Priv.Cb() {
                    public void done(boolean ok, String msg) {
                        appendLog("Shizuku：" + msg);
                        toastMsg(msg);
                    }
                });
                sb.append("\n已发出授权请求，看手机上的弹框。");
            } else {
                sb.append("\nShizuku 已可用，不用再授权。");
            }
        }
        final String r = sb.toString();
        appendLog("授权状态：\n" + r);
        chatAdd("系统", "授权状态：\n" + r);
        Sheet.info(this, "授权状态", r);
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                for (int i = 0; i < 12; i++) {
                    try {
                        Thread.sleep(1500);
                    } catch (Throwable t) {
                    }
                    if (Exec.hasShizuku() || ShizukuDirect.connected()) {
                        final String st = "Shizuku 通道已就绪（" + ShizukuDirect.describe() + "）";
                        runOnUiThread(new Runnable() {
                            public void run() {
                                appendLog(st);
                            }
                        });
                        return;
                    }
                }
            }
        });
    }

    void rateDlg() {
        final String[] names = new String[]{"极速（2-4 秒，最容易被风控）", "均衡（6-18 秒，推荐）", "保守（15-45 秒，最稳）"};
        int m = Rate.mode();
        new AlertDialog.Builder(this)
                .setTitle("节奏与限流")
                .setSingleChoiceItems(names, m, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Rate.setMode(w);
                        d.dismiss();
                        String st = Rate.status();
                        appendLog(st);
                        chatAdd("系统", st);
                    }
                })
                .setPositiveButton("看状态", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String st = Rate.status();
                        appendLog(st);
                        chatAdd("系统", st);
                    }
                })
                .setNeutralButton("清零计数", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Rate.reset();
                        Toast.makeText(MainActivity.this, "已清零", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    void paceDlg() {
        final EditText dmin = num(cfg.delayMin);
        final EditText dmax = num(cfg.delayMax);
        final EditText st = num(cfg.maxSteps);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(8), dp(16), dp(8));
        l.addView(label("每步最短等待（毫秒）"));
        l.addView(dmin);
        l.addView(label("每步最长等待（毫秒）"));
        l.addView(dmax);
        l.addView(label("最多连续执行几步"));
        l.addView(st);
        ScrollView sc = new ScrollView(this);
        sc.addView(l);
        new AlertDialog.Builder(this)
                .setTitle("步长与步数")
                .setView(sc)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) {
                        Set.apply(MainActivity.this, "delay.min", dmin.getText().toString());
                        Set.apply(MainActivity.this, "delay.max", dmax.getText().toString());
                        Set.apply(MainActivity.this, "steps", st.getText().toString());
                        cfg = Cfg.load(MainActivity.this);
                        syncCfg();
                        toastMsg("已保存");
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    String appPending = "";

    boolean handleAppIntent(Intent it) {
        if (it == null) {
            return false;
        }
        String ou = it.getStringExtra("open_url");
        if (ou != null && ou.trim().length() > 0) {
            it.removeExtra("open_url");
            openBrowser(ou.trim(), true);
            return true;
        }
        String ot = it.getStringExtra("openterm");
        if (ot != null && ot.trim().length() > 0) {
            it.removeExtra("openterm");
            termCur = ot.trim();
            termDlg();
            return true;
        }
        String info = it.getStringExtra("appinfo");
        if (info == null || info.trim().length() == 0) {
            return false;
        }
        String nm = it.getStringExtra("appname");
        String tk = it.getStringExtra("apptask");
        it.removeExtra("appinfo");
        it.removeExtra("apptask");
        it.removeExtra("apppkg");
        String name = nm == null || nm.length() == 0 ? "这个应用" : nm;
        if (tk != null && tk.length() > 0) {
            appPickChat(info, name, info.contains("task="));
            return true;
        }
        appAskDlg(info, name);
        return true;
    }

    void appPickChat(final String info, final String name, final boolean hasTask) {
        if (hasTask) {
            appPending = "";
        }
        if (Agent.I == null) {
            try {
                Agent.init(this, wv);
            } catch (Throwable t) {
            }
        }
        if (Agent.I == null) {
            Toast.makeText(this, "代理没初始化成功，去日志看看", Toast.LENGTH_LONG).show();
            return;
        }
        toastMsg("正在读网页里的对话…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final java.util.ArrayList<String> titles = new java.util.ArrayList<String>();
                final java.util.ArrayList<String> hrefs = new java.util.ArrayList<String>();
                String cur = lastUrl == null ? "" : lastUrl;
                titles.add("当前对话（就发在这里）");
                hrefs.add("");
                titles.add("＋ 新对话（干净上下文）");
                hrefs.add("new");
                String saved = cfg == null ? "" : cfg.appChat;
                String savedTitle = "";
                java.util.ArrayList<String> later = new java.util.ArrayList<String>();
                java.util.ArrayList<String> laterH = new java.util.ArrayList<String>();
                try {
                    org.json.JSONArray a = new org.json.JSONArray(Agent.I.chatsJson());
                    for (int i = 0; i < a.length(); i++) {
                        org.json.JSONObject o = a.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        String t = o.optString("t", "");
                        String h = o.optString("h", "");
                        if (t.length() == 0 || h.length() == 0) {
                            continue;
                        }
                        boolean isCur = cur.length() > 0 && (cur.equals(h) || cur.endsWith(h) || h.endsWith(cur));
                        if (isCur) {
                            continue;
                        }
                        if (saved != null && saved.length() > 0 && saved.equals(h)) {
                            savedTitle = t;
                            continue;
                        }
                        later.add(t);
                        laterH.add(h);
                    }
                } catch (Throwable t) {
                }
                if (savedTitle.length() > 0) {
                    titles.add("★ 上次用的：" + savedTitle);
                    hrefs.add(saved);
                }
                for (int i = 0; i < later.size(); i++) {
                    titles.add(later.get(i));
                    hrefs.add(laterH.get(i));
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        int pinned = 2;
                        if (titles.size() > 2 && titles.get(2).startsWith("★")) {
                            pinned = 3;
                        }
                        appChatListDlg(titles, hrefs, pinned, name, info);
                    }
                });
            }
        }, "tyxy-apppick");
    }

    void appChatListDlg(final java.util.ArrayList<String> titles, final java.util.ArrayList<String> hrefs,
                        final int pinned, final String name, final String info) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(4), dp(16), dp(10));

        TextView tip = new TextView(this);
        tip.setText("点一条就切过去再发；标题多的直接搜。");
        tip.setTextSize(11);
        tip.setTextColor(SUB);
        root.addView(tip);

        final EditText se = new EditText(this);
        se.setSingleLine(true);
        se.setHint("搜对话标题…");
        se.setTextSize(12);
        se.setTextColor(TXT);
        se.setHintTextColor(SUB);
        se.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0xFF121D24);
        sb.setCornerRadius(dp(10));
        sb.setStroke(1, 0x1AFFFFFF);
        se.setBackground(sb);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.setMargins(0, dp(6), 0, dp(6));
        root.addView(se, slp);

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        ScrollView sc = new ScrollView(this);
        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, dp(360)));

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF0E181D));
            w.setLayout(-1, -2);
        }

        final Runnable render = new Runnable() {
            public void run() {
                box.removeAllViews();
                String k = se.getText().toString().trim().toLowerCase();
                String cur = lastUrl == null ? "" : lastUrl;
                int shown = 0;
                for (int i = 0; i < titles.size(); i++) {
                    final String title = titles.get(i);
                    final String href = hrefs.get(i);
                    boolean pin = i < pinned;
                    if (!pin && k.length() > 0 && title.toLowerCase().indexOf(k) < 0) {
                        continue;
                    }
                    boolean isCur = pin && i == 0;
                    TextView it = new TextView(MainActivity.this);
                    it.setText(pin ? title : (isCur ? "● " + title : title));
                    it.setTextSize(12.5f);
                    it.setTextColor(pin ? ACC : TXT);
                    it.setSingleLine(true);
                    it.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    it.setPadding(dp(12), dp(11), dp(12), dp(11));
                    GradientDrawable bg = new GradientDrawable();
                    bg.setColor(pin ? 0x2248E0A8 : 0xFF121D24);
                    bg.setCornerRadius(dp(9));
                    if (pin) {
                        bg.setStroke(1, 0x5548E0A8);
                    }
                    it.setBackground(bg);
                    it.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            d.dismiss();
                            appPickHref(href, title, info, name);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.setMargins(0, dp(3), 0, dp(3));
                    box.addView(it, lp);
                    shown++;
                }
                if (shown == 0) {
                    TextView e = new TextView(MainActivity.this);
                    e.setText("没有匹配的标题");
                    e.setTextSize(12);
                    e.setTextColor(SUB);
                    e.setPadding(dp(12), dp(8), dp(12), dp(8));
                    box.addView(e);
                }
            }
        };
        se.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence cs, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence cs, int a, int b, int c) {
            }

            public void afterTextChanged(android.text.Editable e) {
                render.run();
            }
        });
        render.run();
        d.show();
    }

    void appPickHref(String href, String title, String info, String name) {
        if ("new".equals(href)) {
            try {
                Agent.I.newChat();
            } catch (Throwable t) {
            }
            chatAdd("系统", "新开了一条对话，等它出来再发");
            appSwitchThen("new", title, info, name);
            return;
        }
        if (href.length() == 0) {
            appSendNow(info, name);
            return;
        }
        if (cfg != null) {
            cfg.appChat = href;
            cfg.save(this);
        }
        appSwitchThen(href, title, info, name);
    }

    void appSwitchThen(final String href, final String title, final String info, final String name) {
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    if (Agent.I != null) {
                        Agent.I.stop("切到别的网页对话");
                    }
                } catch (Throwable t) {
                }
                if (!"new".equals(href)) {
                    try {
                        Agent.I.openChat(href);
                    } catch (Throwable t) {
                    }
                    for (int i = 0; i < 20; i++) {
                        try {
                            Thread.sleep(300);
                        } catch (Throwable t) {
                        }
                        String u = lastUrl == null ? "" : lastUrl;
                        if (u.length() > 0 && (u.equals(href) || u.endsWith(href) || href.endsWith(u))) {
                            break;
                        }
                    }
                } else {
                    try {
                        Thread.sleep(2600);
                    } catch (Throwable t) {
                    }
                }
                final String u2 = lastUrl == null ? "" : lastUrl;
                boolean okUrl = "new".equals(href) || (u2.length() > 0
                        && (u2.equals(href) || u2.endsWith(href) || href.endsWith(u2)));
                if (!okUrl) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "会话没切过去（" + u2 + "），先不发，点一下网页看看再重试", Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                boolean ready = false;
                try {
                    ready = pageReady();
                } catch (Throwable t) {
                }
                if (!ready) {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this, "网页脚本还没就位，先没发；等页面好了再点一次", Toast.LENGTH_LONG).show();
                        }
                    });
                    return;
                }
                final String tt = title;
                runOnUiThread(new Runnable() {
                    public void run() {
                        chatAdd("系统", "发到：" + tt);
                        appSendNow(info, name);
                    }
                });
            }
        }, "tyxy-appsend");
    }

    void appSendNow(String info, String name) {
        String msg = info;
        if (msg.indexOf("task=") < 0) {
            String extra = appPending == null ? "" : appPending.trim();
            if (extra.length() == 0) {
                extra = "inspect : check version, permissions, running state and what can be done."
                        + " Change nothing yet.";
            }
            msg = msg + "task: " + extra + "\n";
        }
        appPending = "";
        sendAppTask(msg, name, "");
    }

    void appAskDlg(final String info, final String name) {
        showWeb(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(6), dp(18), dp(2));
        TextView head = new TextView(this);
        head.setText("要 AI 对「" + name + "」做什么？");
        head.setTextSize(12.5f);
        head.setTextColor(TXT);
        box.addView(head);
        final EditText ed = new EditText(this);
        ed.setSingleLine(false);
        ed.setTextSize(13);
        ed.setTextColor(TXT);
        ed.setHint("英文或中文都行，例：extract-apk / 停用它 / 改包名");
        ed.setMinLines(2);
        ed.setPadding(dp(10), dp(8), dp(10), dp(8));
        ed.setBackground(Style.round(0xFF101A1F, dp(12), dp(1), 0x33FFFFFF));
        box.addView(ed, new LinearLayout.LayoutParams(-1, -2));
        TextView tip = new TextView(this);
        tip.setText("AI 先收到包名、版本、安装包路径这些英文属性，再发到你自己选的那条对话。");
        tip.setTextSize(10.5f);
        tip.setTextColor(0xFF7FA396);
        box.addView(tip);
        new AlertDialog.Builder(this)
                .setTitle("发给 AI · " + name)
                .setView(box)
                .setPositiveButton("发给 AI", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String cmd = ed.getText().toString().trim();
                        if (cmd.length() == 0) {
                            cmd = "inspect : check version, permissions, running state and what can be done."
                                    + " Change nothing yet.";
                        }
                        appPickChat(info, name, false);
                        appPending = cmd;
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void sendAppTask(String info, String name, String cmd) {
        final String msg = cmd == null || cmd.length() == 0 ? info : info + "\ntask: " + cmd + "\n";
        chatAdd("我", "【应用】" + name + (cmd == null || cmd.length() == 0 ? "" : "\n" + cmd));
        try {
            if (Agent.I == null) {
                Agent.init(this, wv);
            }
            if (Agent.I == null) {
                Toast.makeText(this, "代理没初始化成功，去日志看看", Toast.LENGTH_LONG).show();
                return;
            }
            if (Agent.I.running) {
                Agent.I.send(msg);
            } else {
                Agent.I.startWith(msg);
            }
            appendLog("已把「" + name + "」和指令发给 AI（" + msg.length() + " 字）");
        } catch (Throwable t) {
            appendLog("发给 AI 失败：" + t);
            Toast.makeText(this, "发给 AI 失败：" + t, Toast.LENGTH_LONG).show();
        }
    }

    boolean pkgInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    void openPkg(String pkg, String tip) {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            }
        } catch (Throwable t) {
        }
        try {
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LAUNCHER);
            q.setPackage(pkg);
            java.util.List<android.content.pm.ResolveInfo> rs = getPackageManager().queryIntentActivities(q, 0);
            if (rs != null && !rs.isEmpty()) {
                android.content.pm.ResolveInfo ri = rs.get(0);
                Intent i2 = new Intent(Intent.ACTION_MAIN);
                i2.addCategory(Intent.CATEGORY_LAUNCHER);
                i2.setComponent(new android.content.ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
                i2.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i2);
                return;
            }
        } catch (Throwable t) {
        }
        try {
            Intent s = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            s.setData(android.net.Uri.parse("package:" + pkg));
            s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(s);
            toastMsg("它没有桌面图标，已打开系统里的应用信息页");
            return;
        } catch (Throwable t) {
        }
        toastMsg(tip + "：" + pkg + " 打不开");
    }

    void askShizuku() {
        boolean p = Sz.ping();
        boolean g = Sz.granted();
        String st;
        if (g) {
            st = "已授权，uid=" + Sz.uid() + "。命令会走 shell 级，不用再申请。";
            appendLog("Shizuku：" + st);
            Sheet.info(this, "Shizuku · 已可用", st);
            return;
        }
        if (!p) {
            st = "服务没连上。Shizuku 应用里要先把服务起起来（root 或 adb），本应用才连得上。";
        } else {
            st = "服务在跑，本应用还没被允许。点下面的「现在申请」，会弹系统的授权框。";
        }
        String[] items = new String[]{
                "现在申请（弹系统框，最多等 20 秒）",
                "打开 Shizuku 应用（先把服务起起来）",
                "Shizuku 是什么，凭什么要它"
        };
        Sheet.list(this, "Shizuku 授权", st, items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    szRequest();
                } else if (w == 1) {
                    openPkg("moe.shizuku.privileged.api", "打不开 Shizuku");
                } else {
                    Sheet.info(MainActivity.this, "Shizuku 是什么",
                            "它把自己起成 shell（uid 2000），本应用拿到你的允许后就能以 shell 身份跑命令。\n\n"
                                    + "前提两步：\n1、手机装 Shizuku，并用 root 或 adb 启动它的服务；\n"
                                    + "2、回到这里点「现在申请」，在系统框里点允许。\n\n"
                                    + "服务没起来，任何应用都申请不了，这是它的设计，不是本软件的 bug。");
                }
            }
        });
    }

    void szRequest() {
        permFlow("sz");
    }

    void askDhizuku() {
        boolean inited = DhizukuBridge.init(this);
        boolean g = inited && DhizukuBridge.granted();
        if (g) {
            appendLog("Dhizuku：已授权");
            Sheet.info(this, "Dhizuku · 已可用", "已授权，设备所有者能力可用。");
            return;
        }
        if (!inited) {
            appendLog("Dhizuku：连不上兼容服务");
            String[] items = new String[]{"打开它看看状态", "再试一次连接", "它为什么连不上"};
            Sheet.list(this, "Dhizuku · 连不上", Priv.dzState(this), items,
                    new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            if (w == 0) {
                                openPkg(dzApp(), "打不开 " + dzApp());
                            } else if (w == 1) {
                                askDhizuku();
                            } else {
                                Sheet.info(MainActivity.this, "Dhizuku 的门槛",
                                        "Dhizuku 的做法是让本应用借用「设备所有者」的身份，所以：\n\n"
                                                + "1、Dhizuku 自己必须先成为设备所有者（全新或已恢复出厂的机器上，用 adb 执行 dpm set-device-owner）；\n"
                                                + "2、Dhizuku 服务在运行；\n"
                                                + "3、本应用出现在 Dhizuku 的授权列表里。\n\n"
                                                + "三条缺一条都连不上，这跟代码写得好不好无关。");
                            }
                        }
                    });
            return;
        }
        Sheet.confirm(this, "Dhizuku 授权",
                "点「继续」会跳到 Dhizuku 的界面，在那边点允许，然后返回。最多等 20 秒。", "继续", new Sheet.Go() {
                    public void run() {
                        dzRequest();
                    }
                });
    }

    void dzRequest() {
        permFlow("dz");
    }

    void permFlow(final String who) {
        final boolean isSz = "sz".equals(who);
        final String name = isSz ? "Shizuku" : "Dhizuku";
        final TextView tv = new TextView(this);
        tv.setTextSize(13);
        tv.setTextColor(TXT);
        tv.setLineSpacing(dp(4), 1f);
        tv.setPadding(dp(18), dp(12), dp(18), dp(12));
        final StringBuilder lines = new StringBuilder();
        lines.append("① 读取当前状态…\n");
        tv.setText(name + " 授权\n\n" + lines);
        final AlertDialog d = new AlertDialog.Builder(this)
                .setTitle(name + " 授权")
                .setView(tv)
                .setPositiveButton("关闭", null)
                .create();
        d.show();
        final long t0 = System.currentTimeMillis();
        final Handler h = new Handler();
        final boolean[] fin = new boolean[]{false};
        h.postDelayed(new Runnable() {
            public void run() {
                if (fin[0] || !d.isShowing()) {
                    return;
                }
                try {
                    long ms = System.currentTimeMillis() - t0;
                    tv.setText(name + " 授权\n\n" + lines
                            + "\n已等 " + (ms / 1000) + "." + ((ms % 1000) / 100) + " 秒");
                } catch (Throwable t) {
                    return;
                }
                h.postDelayed(this, 200);
            }
        }, 200);
        lines.setLength(0);
        lines.append("① 当前：").append(isSz ? Priv.szState(this) : Priv.dzState(this)).append('\n');
        appendLog(name + "：" + (isSz ? Priv.szState(this) : Priv.dzState(this)));
        if (isSz) {
            if (Priv.szWho(this).length() == 0) {
                lines.append("\n✗ 没有任何 Shizuku 实现。装官方 Shizuku 或 Shevery，并用 root 或无线调试把服务启动一次再来。");
                tv.setText(name + " 授权\n\n" + lines);
                fin[0] = true;
                return;
            }
            lines.append("② 重新让 Shizuku 把 binder 递过来（最多等 3 秒）…\n");
            tv.setText(name + " 授权\n\n" + lines);
            final boolean ping = Priv.szWait(this, 3000);
            lines.append(ping ? "   服务在线 v" + Priv.szVer() + "\n" : "   连不上：服务没在跑\n");
            if (!ping) {
                lines.append("\n✗ 先去 Shizuku 里把服务启动（root 或无线调试），再回来点一次。");
                tv.setText(name + " 授权\n\n" + lines);
                fin[0] = true;
                return;
            }
            if (Priv.szGranted()) {
                lines.append("\n✓ 已经授权过了，uid=").append(Priv.szUid());
                tv.setText(name + " 授权\n\n" + lines);
                fin[0] = true;
                return;
            }
            lines.append("③ 正在发授权请求，请在弹框里点「允许」…\n");
            tv.setText(name + " 授权\n\n" + lines);
            Priv.szRequest(this, 25, new Priv.Cb() {
                public void done(boolean ok, String msg) {
                    lines.append("   ").append(ok ? "✓ " : "✗ ").append(msg);
                    tv.setText(name + " 授权\n\n" + lines);
                    appendLog("Shizuku 授权：" + msg);
                    fin[0] = true;
                }
            });
            return;
        }
        lines.append("② 初始化 Dhizuku 兼容服务…\n");
        tv.setText(name + " 授权\n\n" + lines);
        Priv.dzInit(this);
        final boolean ini = Priv.dzAvailable();
        lines.append(ini ? "   连上了\n" : "   连不上\n");
        if (!ini) {
            lines.append("   设备/资料所有者：").append(Priv.owner(this).length() == 0 ? "无" : Priv.owner(this)).append('\n');
            lines.append("   相关包：").append(Priv.pkgs(this).length() == 0 ? "无" : Priv.pkgs(this)).append('\n');
            lines.append("\n✗ Dhizuku 或 Shevery 这类兼容实现要先成为设备所有者（或当前用户的管理员），再放行本应用。");
            tv.setText(name + " 授权\n\n" + lines);
            fin[0] = true;
            return;
        }
        if (Priv.dzGranted()) {
            lines.append("\n✓ 已经授权过了。");
            tv.setText(name + " 授权\n\n" + lines);
            fin[0] = true;
            return;
        }
        lines.append("③ 正在发授权请求，跳到 Dhizuku 那边点允许…\n");
        tv.setText(name + " 授权\n\n" + lines);
        Priv.dzRequest(this, 25, new Priv.Cb() {
            public void done(boolean ok, String msg) {
                lines.append("   ").append(ok ? "✓ " : "✗ ").append(msg);
                tv.setText(name + " 授权\n\n" + lines);
                appendLog("Dhizuku 授权：" + msg);
                fin[0] = true;
            }
        });
    }

    void step(final String[] stage, final String s) {
        stage[0] = s;
        appendLog("权限申请：" + s);
    }

    void finish(final TextView tv, final String[] stage, final String res, final boolean isSz) {
        stage[0] = stage[0] + "\n\n" + res;
        appendLog((isSz ? "Shizuku" : "Dhizuku") + " 授权结果：" + res);
        runOnUiThread(new Runnable() {
            public void run() {
                tv.setText((isSz ? "Shizuku" : "Dhizuku") + " 授权\n\n" + stage[0]);
                chatAdd("系统", (isSz ? "Shizuku：" : "Dhizuku：") + res);
            }
        });
    }

    LinearLayout.LayoutParams lp(float w) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, w);
        p.setMargins(dp(3), dp(2), dp(3), dp(2));
        return p;
    }

    TextView btn(String s, int color, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(12);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(color == ACC ? 0xFF06231B : 0xFFE6F0F3);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color == ACC ? ACC : 0xFF1B2C36);
        bg.setCornerRadius(dp(8));
        t.setBackground(bg);
        t.setOnClickListener(l);
        t.setPadding(dp(6), 0, dp(6), 0);
        return t;
    }

    void startAgent() {
        if (cfg != null && cfg.apiOnly) {
            chatAdd("系统", "现在开着「API 专用模式」，软件这边的代理不跑（跑了就会跟 API 抢网页）。"
                    + "\n只想用 API 就保持这样；要软件自己干活：≡ → 本地 API 接口 → 关掉「API 专用模式」。");
            toastMsg("API 专用模式开着，软件内不跑代理");
            return;
        }
        keepScreen(true);
        Agent.I.start();
    }

    void stopAgent() {
        Agent.I.stop();
        keepScreen(false);
    }

    void keepScreen(boolean on) {
        boolean want = on || awake;
        if (want) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        try {
            if (wv != null) {
                wv.setKeepScreenOn(want);
            }
        } catch (Throwable t) {
        }
    }

    int ballEdgeW() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    int ballEdgeH() {
        return getResources().getDisplayMetrics().heightPixels;
    }

    int ballClampX(int x) {
        int lim = ballEdgeW() - dp(52) - dp(2);
        if (x < dp(2)) {
            x = dp(2);
        }
        if (x > lim) {
            x = lim;
        }
        return x;
    }

    int ballClampY(int y) {
        int lim = ballEdgeH() - dp(52) - dp(90);
        if (y < dp(70)) {
            y = dp(70);
        }
        if (y > lim) {
            y = lim;
        }
        return y;
    }

    void saveBall(int x, int y) {
        try {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putInt("ballx", x).putInt("bally", y).apply();
        } catch (Throwable t) {
        }
    }

    void setBallHidden(boolean hide) {
        try {
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putBoolean("ballhide", hide).apply();
            ball.setVisibility(hide ? View.GONE : View.VISIBLE);
            if (ballLayer != null) {
                ballLayer.setVisibility(hide ? View.GONE : View.VISIBLE);
            }
            if (!hide) {
                bolTop();
            }
            Toast.makeText(this, hide ? "悬浮球收起来了。要找回：≡ → 显示悬浮球" : "悬浮球回来了", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
        }
    }

    void ballReset() {
        try {
            FrameLayout target = ballLayer != null ? ballLayer : null;
            if (target == null) {
                return;
            }
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) target.getLayoutParams();
            p.gravity = Gravity.TOP | Gravity.LEFT;
            p.leftMargin = ballEdgeW() - dp(52) - dp(10);
            p.topMargin = dp(96);
            target.setLayoutParams(p);
            ballLp = p;
            saveBall(p.leftMargin, p.topMargin);
            ball.setVisibility(View.VISIBLE);
            target.setVisibility(View.VISIBLE);
            getSharedPreferences("cfg", MODE_PRIVATE).edit().putBoolean("ballhide", false).apply();
            bolTop();
            Toast.makeText(this, "悬浮球回到右上角了", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
        }
    }

    void ballMenu() {
        boolean hid = false;
        try {
            hid = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false);
        } catch (Throwable t) {
        }
        final boolean h0 = hid;
        String[] items = new String[]{"打开面板", "截图（发给 AI 看）", "读屏（列出可点元素）", "继续跑",
                "停任务", "重试最后一步", "导出诊断包", "回到右上角", h0 ? "显示悬浮球" : "把球收起来（从 ≡ 里能找回来）"};
        Sheet.list(this, "悬浮球", "长按悬浮球就到这里；拖到边上会自动吸住，位置会记住", items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                d.dismiss();
                if (w == 0) {
                    if (!open) {
                        togglePanel();
                    }
                } else if (w == 1) {
                    sendQuick("截取当前屏幕看看");
                } else if (w == 2) {
                    sendQuick("读一下当前屏幕，告诉我有什么");
                } else if (w == 3) {
                    sendQuick("继续");
                } else if (w == 4) {
                    if (Agent.I != null) {
                        Agent.I.stop("你点了停任务");
                    }
                } else if (w == 5) {
                    retryLastStep();
                } else if (w == 6) {
                    settingAct(8);
                } else if (w == 7) {
                    ballReset();
                } else {
                    setBallHidden(!h0);
                }
            }
        });
    }

    void drag(final FrameLayout layer) {
        layer.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int l, t;
            long down;
            boolean moved;

            public boolean onTouch(View view, MotionEvent e) {
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) layer.getLayoutParams();
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = e.getRawX();
                    dy = e.getRawY();
                    l = p.leftMargin;
                    t = p.topMargin;
                    down = System.currentTimeMillis();
                    moved = false;
                    ball.setScaleX(1.06f);
                    ball.setScaleY(1.06f);
                    ball.setAlpha(1f);
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (!moved) {
                        if (Math.abs(e.getRawX() - dx) > dp(13) || Math.abs(e.getRawY() - dy) > dp(13)) {
                            moved = true;
                        }
                    }
                    if (moved) {
                        p.leftMargin = ballClampX((int) (l + e.getRawX() - dx));
                        p.topMargin = ballClampY((int) (t + e.getRawY() - dy));
                        layer.setLayoutParams(p);
                    }
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    ball.setScaleX(1f);
                    ball.setScaleY(1f);
                    ball.setAlpha(0.82f);
                    if (moved) {
                        int cx = ballClampX(p.leftMargin);
                        int cy = ballClampY(p.topMargin);
                        if (cx + dp(52) / 2 < ballEdgeW() / 2) {
                            cx = dp(2);
                        } else {
                            cx = ballEdgeW() - dp(52) - dp(2);
                        }
                        p.leftMargin = cx;
                        p.topMargin = cy;
                        layer.setLayoutParams(p);
                        saveBall(cx, cy);
                        return true;
                    }
                    if (e.getAction() == MotionEvent.ACTION_CANCEL) {
                        return true;
                    }
                    appendLog("球被点了");
                    boolean longPress = System.currentTimeMillis() - down > 420;
                    if (longPress) {
                        ballMenu();
                        return true;
                    }
                    ball.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).withEndAction(new Runnable() {
                        public void run() {
                            ball.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                        }
                    }).start();
                    togglePanel();
                    return true;
                }
                return false;
            }
        });
    }

    void mountBall() {
        try {
            if (ballLayer != null) {
                ballLayer.removeAllViews();
                root.removeView(ballLayer);
            }
        } catch (Throwable t) {
        }
        try {
            if (ball.getParent() != null) {
                ((android.view.ViewGroup) ball.getParent()).removeView(ball);
            }
        } catch (Throwable t) {
        }
        int bw = dp(52);
        FrameLayout.LayoutParams p = ballLp;
        if (p == null) {
            p = new FrameLayout.LayoutParams(bw, bw);
            p.leftMargin = ballClampX(ballEdgeW() - bw - dp(10));
            p.topMargin = ballClampY(dp(96));
        }
        p.width = bw;
        p.height = bw;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.leftMargin = ballClampX(p.leftMargin);
        p.topMargin = ballClampY(p.topMargin);
        ballLp = p;
        ballLayer = new FrameLayout(this);
        ballLayer.setClipChildren(false);
        ballLayer.addView(ball, new FrameLayout.LayoutParams(bw, bw));
        root.addView(ballLayer, p);
        boolean hid = getSharedPreferences("cfg", MODE_PRIVATE).getBoolean("ballhide", false);
        ball.setVisibility(hid ? View.GONE : View.VISIBLE);
        ballLayer.setVisibility(hid ? View.GONE : View.VISIBLE);
        drag(ballLayer);
        ball.setClickable(true);
        ball.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                appendLog("球的点击通道触发");
                togglePanel();
            }
        });
        ball.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                appendLog("长按悬浮球，打开快捷菜单");
                ballMenu();
                return true;
            }
        });
        mountStep();
        bolTop();
        appendLog("悬浮球与步骤键各挂在一块单独的小板上，互不遮挡");
    }

    void mountStep() {
        try {
            if (stepLayer != null) {
                root.removeView(stepLayer);
            }
        } catch (Throwable t) {
        }
        stepPill = new TextView(this);
        stepPill.setText("步\n骤");
        stepPill.setTextSize(9.5f);
        stepPill.setLineSpacing(0f, 0.92f);
        stepPill.setTextColor(0xFFBFE9D8);
        stepPill.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadii(new float[]{dp(10), dp(10), 0, 0, 0, 0, dp(10), dp(10)});
        bg.setColor(0xE6102027);
        bg.setStroke(dp(1), 0x5533D6A0);
        stepPill.setBackground(bg);
        stepPill.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean to = !stepOpen;
                appendLog(to ? "点了步骤键：展开" : "点了步骤键：收回");
                setDrawer(to);
            }
        });
        stepLayer = new FrameLayout(this);
        stepLayer.setClickable(false);
        stepLayer.setFocusable(false);
        stepLayer.addView(stepPill, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(28), dp(88));
        sp.gravity = Gravity.RIGHT | Gravity.BOTTOM;
        sp.rightMargin = dp(0);
        sp.bottomMargin = dp(108);
        root.addView(stepLayer, sp);
        bolTop();
    }

    int drawerWidth() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int v = (int) (w * 0.74f);
        if (v > w - dp(56)) {
            v = w - dp(56);
        }
        if (v < dp(240)) {
            v = dp(240);
        }
        return v;
    }

    void fixStack() {
        Object[] seq = new Object[]{wv, chatView, panel, stepDrawer, stepScrim, ballLayer, stepLayer, webLayer, webBack};
        for (int i = 0; i < seq.length; i++) {
            try {
                android.view.View v = (android.view.View) seq[i];
                if (v == null || v.getParent() != root) {
                    continue;
                }
                android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
                root.removeView(v);
                root.addView(v, lp);
            } catch (Throwable t) {
            }
        }
    }

    void layTop() {
        try {
            if (chatView != null) {
                chatView.setElevation(0f);
                chatView.setTranslationZ(0f);
            }
            if (wv != null) {
                wv.setElevation(0f);
                wv.setTranslationZ(0f);
            }
            if (panel != null) {
                panel.setElevation(dp(18));
                panel.setTranslationZ(dp(18));
            }
            if (stepDrawer != null) {
                stepDrawer.setElevation(dp(22));
                stepDrawer.setTranslationZ(dp(22));
            }
            if (ballLayer != null) {
                ballLayer.setElevation(dp(30));
                ballLayer.setTranslationZ(dp(30));
            }
            if (stepLayer != null) {
                stepLayer.setElevation(dp(30));
                stepLayer.setTranslationZ(dp(30));
            }
            if (webBack != null) {
                webBack.setElevation(dp(26));
                webBack.setTranslationZ(dp(26));
            }
        } catch (Throwable t) {
        }
    }

    void bolTop() {
        try {
            layTop();
            if (ballLayer != null && ballLayer.getParent() == root) {
                fixStack();
                ballLayer.bringToFront();
            }
        } catch (Throwable t) {
        }
        try {
            if (stepLayer != null && stepLayer.getParent() == root) {
                stepLayer.bringToFront();
            }
        } catch (Throwable t) {
        }
    }

    long panelTapAt;

    void bringPanelTop() {
        try {
            if (panel == null || panel.getParent() != root) {
                return;
            }
            root.bringChildToFront(panel);
            if (ballLayer != null && ballLayer.getParent() == root) {
                root.bringChildToFront(ballLayer);
            }
            if (stepLayer != null && stepLayer.getParent() == root) {
                root.bringChildToFront(stepLayer);
            }
        } catch (Throwable t) {
        }
    }

    void confirmRetry(final int n, String tool, String desc) {
        Sheet.confirm(this, "重试第 " + n + " 步？",
                tool + " · " + desc + "\n\n原样再跑一次这一步，其它步不动。",
                "重试", new Sheet.Go() {
                    public void run() {
                        if (Agent.I != null) {
                            Agent.I.retryStep(n);
                        }
                    }
                });
    }

    void retryLastStep() {
        if (Agent.I == null) {
            Toast.makeText(this, "代理还没建好", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<Agent.Step> l = Agent.I.snapshot();
        if (l.isEmpty()) {
            Toast.makeText(this, "这次还没跑过步骤，没有可重试的", Toast.LENGTH_SHORT).show();
            return;
        }
        final Agent.Step last = l.get(l.size() - 1);
        Sheet.confirm(this, "重试第 " + last.n + " 步？",
                last.tool + " · " + last.desc + "\n\n原样再跑一次这一步，其它步不动。",
                "重试", new Sheet.Go() {
                    public void run() {
                        if (Agent.I != null) {
                            Agent.I.retryStep(last.n);
                        }
                    }
                });
    }

    void togglePanel() {
        if (panelTapAt > 0 && System.currentTimeMillis() - panelTapAt < 420) {
            appendLog("点击间隔太短，这次忽略（免得刚打开又被自己关掉）");
            return;
        }
        panelTapAt = System.currentTimeMillis();
        try {
            boolean vis = panel != null && panel.getVisibility() == View.VISIBLE;
            open = !vis;
            if (panel != null) {
                panel.setAlpha(1f);
                panel.setTranslationX(0f);
                panel.setTranslationY(0f);
                panel.setVisibility(open ? View.VISIBLE : View.GONE);
            }
            if (open) {
                if (panel != null) {
                    panel.setClickable(true);
                }
                layTop();
                bringPanelTop();
            } else {
                fixStack();
                bolTop();
            }
            appendLog("悬浮球面板：" + (open ? "打开" : "收起"));
        } catch (Throwable t) {
            open = false;
            appendLog("面板打开失败：" + t);
            try {
                Sheet.info(this, "面板", "面板没打开：" + t + "。可以从顶栏 ≡ 进「设置」。");
            } catch (Throwable t2) {
            }
            return;
        }
        if (open) {
            ui.postDelayed(new Runnable() {
                public void run() {
                    try {
                        if (panel == null) {
                            return;
                        }
                        int h = panel.getHeight();
                        int top = panel.getTop();
                        if (h <= 0 || panel.getVisibility() != View.VISIBLE) {
                            appendLog("面板没铺开（高 " + h + "，顶 " + top + "），强制重新排版一次");
                            panel.requestLayout();
                            root.requestLayout();
                            bringPanelTop();
                        }
                    } catch (Throwable t) {
                    }
                }
            }, 220);
        }
        if (open) {
            logScroll.post(new Runnable() {
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) {
            bolTop();
            if (open) {
                bringPanelTop();
            }
            if (chatView != null) {
                chatView.setVisibility(chatMode ? View.VISIBLE : View.GONE);
            }
            if (wv != null) {
                wv.setVisibility(chatMode ? View.GONE : View.VISIBLE);
            }
            long now = System.currentTimeMillis();
            if (now - szPokeAt > 20000L && Priv.szWho(this).length() > 0 && !Priv.szGranted()) {
                szPokeAt = now;
                Priv.szAttachAsync(this);
            }
            if (wv != null && chatMode) {
                wv.clearFocus();
            }
        }
    }

    public void inject() {
        inject(false);
    }

    void reloadPage() {
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    reloadPage();
                }
            });
            return;
        }
        if (wv == null) {
            return;
        }
        appendLog("救援：重载网页");
        try {
            injectAt = 0;
            wv.reload();
        } catch (Throwable t) {
            appendLog("重载失败：" + t.getClass().getSimpleName());
        }
    }

    volatile long injectAt;

    static boolean isLoginUrl(String u) {
        if (u == null || u.length() == 0) {
            return false;
        }
        return u.contains("sign_in") || u.contains("/login") || u.contains("signin") || u.contains("passport") || u.contains("accounts.");
    }

    void inject(final boolean force) {
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    inject(force);
                }
            });
            return;
        }
        if (!force && Agent.I != null && Agent.I.typing) {
            appendLog("正在往输入框打字，这次不重挂脚本（重挂会把打了一半的字打断）");
            return;
        }
        long now = System.currentTimeMillis();
        if (!force && now - injectAt < 2500L) {
            return;
        }
        injectAt = now;
        final String pid = com.tyxy.agent.core.ScriptPool.bindOf(this, lastUrl == null ? Site.home(this) : lastUrl);
        final String agentJs = com.tyxy.agent.core.ScriptPool.readAgent(this, pid);
        final String extJs = com.tyxy.agent.core.Ext.activeJs(this, lastUrl == null ? Site.home(this) : lastUrl);
        try {
            final String js = "window.__tyxyBuild=" + org.json.JSONObject.quote(verName())
                    + ";window.__tyxyHome=" + org.json.JSONObject.quote(Site.home(this))
                    + ";window.__tyxyChat=" + org.json.JSONObject.quote(chatUrlSaved())
                    + ";window.__tyxySiteKey=" + org.json.JSONObject.quote(Site.keyOf(lastUrl == null ? Site.home(this) : lastUrl))
                    + ";window.__tyxySite=" + com.tyxy.agent.site.SiteBook.json(lastUrl == null ? Site.home(this) : lastUrl)
                    + ";window.__tyxyJunk=" + Cfg.junkWordsJs(this)
                    + ";window.__tyxyScript=" + org.json.JSONObject.quote(pid)
                    + ";" + agentJs + ";" + extJs;
            wv.evaluateJavascript(js, null);
        } catch (Throwable t) {
            appendLog("注入失败：" + t);
            return;
        }
        wv.postDelayed(new Runnable() {
            public void run() {
                try {
                    wv.evaluateJavascript("String(!!(window.Tyxy&&window.Tyxy.sendResult))+(window.__tyxyBuild?('|'+window.__tyxyBuild):'')", new ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            String r = v == null ? "" : v.replace("\"", "");
                            if (r.startsWith("true")) {
                                appendLog("页面脚本就位 " + (r.indexOf('|') > 0 ? "v" + r.substring(r.indexOf('|') + 1) : "")
                                        + (com.tyxy.agent.core.ScriptPool.BASE.equals(pid) ? "" : " · 脚本集 " + pid));
                            } else if (!com.tyxy.agent.core.ScriptPool.BASE.equals(pid)) {
                                appendLog("自定义脚本集没挂上，回退基础脚本重挂一次");
                                try {
                                    String baseJs = com.tyxy.agent.core.ScriptPool.readAgent(MainActivity.this,
                                            com.tyxy.agent.core.ScriptPool.BASE);
                                    String again = "window.__tyxyBuild=" + org.json.JSONObject.quote(verName())
                                            + ";window.__tyxyScript=" + org.json.JSONObject.quote(com.tyxy.agent.core.ScriptPool.BASE)
                                            + ";" + baseJs;
                                    wv.evaluateJavascript(again, null);
                                } catch (Throwable t2) {
                                }
                            } else {
                                appendLog("脚本下发后没挂上（页面可能没加载完或被拦），过一会自动再试");
                            }
                        }
                    });
                } catch (Throwable t) {
                }
            }
        }, 900L);
    }

    String verName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    final ArrayList<String> qMsg = new ArrayList<String>();

    LinearLayout stepDrawer;
    LinearLayout stepBox;
    boolean stepOpen = false;
    boolean stepFailOnly = false;
    final Runnable stepTick = new Runnable() {
        public void run() {
            if (!stepOpen) {
                return;
            }
            try {
                fillSteps(stepBox);
            } catch (Throwable t) {
            }
            ui.postDelayed(this, 1400);
        }
    };

    void setDrawer(boolean open) {
        if (stepDrawer == null) {
            return;
        }
        stepOpen = open;
        stepDrawer.setVisibility(open ? View.VISIBLE : View.GONE);
        if (stepPill != null) {
            stepPill.setText(open ? "收\n回" : "步\n骤");
            stepPill.setTextColor(open ? 0xFF06231A : 0xFFBFE9D8);
            GradientDrawable pb = new GradientDrawable();
            pb.setCornerRadii(new float[]{dp(10), dp(10), 0, 0, 0, 0, dp(10), dp(10)});
            pb.setColor(open ? 0xF233D6A0 : 0xE6102027);
            pb.setStroke(dp(1), 0x5533D6A0);
            stepPill.setBackground(pb);
            stepPill.setVisibility(View.VISIBLE);
        }
        if (stepLayer != null) {
            stepLayer.setVisibility(View.VISIBLE);
        }
        if (open) {
            showScrim();
            try {
                stepDrawer.bringToFront();
            } catch (Throwable t) {
            }
            try {
                if (stepLayer != null && stepLayer.getParent() == root) {
                    stepLayer.bringToFront();
                }
            } catch (Throwable t) {
            }
            stepDrawer.setAlpha(0f);
            stepDrawer.animate().alpha(1f).setDuration(140).start();
            fillSteps(stepBox);
            ui.removeCallbacks(stepTick);
            ui.postDelayed(stepTick, 1400);
        } else {
            ui.removeCallbacks(stepTick);
            stepMark = "";
            hideScrim();
            bolTop();
        }
    }

    void showScrim() {
        try {
            if (stepScrim == null) {
                stepScrim = new View(this);
                stepScrim.setBackgroundColor(0x59000000);
                stepScrim.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        setDrawer(false);
                    }
                });
            }
            if (stepScrim.getParent() == null) {
                root.addView(stepScrim, new FrameLayout.LayoutParams(-1, -1));
            }
            stepScrim.setVisibility(View.VISIBLE);
            stepScrim.bringToFront();
        } catch (Throwable t) {
        }
    }

    void hideScrim() {
        try {
            if (stepScrim == null) {
                return;
            }
            stepScrim.setVisibility(View.GONE);
            if (stepScrim.getParent() != null) {
                root.removeView(stepScrim);
            }
        } catch (Throwable t) {
        }
    }

    String stepMark = "";

    void fillSteps(final LinearLayout box) {
        if (box == null) {
            return;
        }
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    fillSteps(box);
                }
            });
            return;
        }
        ArrayList<Agent.Step> list = Agent.I == null ? new ArrayList<Agent.Step>() : Agent.I.snapshot();
        String plan = TaskStore.plan(this);
        String mk = list.size() + "|" + (list.isEmpty() ? 0 : list.get(list.size() - 1).n) + "|" + plan.length()
                + "|" + Task.get().status + "|" + Task.get().steps + "|" + Task.get().fails + "|" + Ctx.used;
        if (mk.equals(stepMark) && box.getChildCount() > 0) {
            return;
        }
        stepMark = mk;
        box.removeAllViews();
        TextView st0 = new TextView(this);
        st0.setText(Task.get().phase() + " · 第 " + Task.get().steps + "/" + Task.get().budget + " 步 · 失败 "
                + Task.get().fails + " 次 · 回填 " + (Ctx.used / 1000) + "k/" + (Ctx.budget / 1000) + "k 字");
        st0.setTextSize(11);
        st0.setTextColor(0xFF8FC7B4);
        st0.setPadding(dp(6), dp(8), dp(6), dp(4));
        box.addView(st0);
        if (list.isEmpty() && plan.length() == 0) {
            TextView et = new TextView(this);
            et.setText("这次还没执行过步骤");
            et.setTextSize(11.5f);
            et.setTextColor(SUB);
            et.setPadding(dp(6), dp(14), dp(6), dp(6));
            box.addView(et);
            return;
        }
        if (plan.length() > 0) {
            TextView pt = new TextView(this);
            pt.setText("计划\n" + plan);
            pt.setTextSize(11.5f);
            pt.setTextColor(0xFFCFE8DC);
            pt.setLineSpacing(dp(3), 1f);
            pt.setTextIsSelectable(true);
            pt.setHorizontallyScrolling(false);
            pt.setPadding(dp(9), dp(8), dp(9), dp(8));
            GradientDrawable pbg = new GradientDrawable();
            pbg.setColor(0xFF12211C);
            pbg.setStroke(dp(1), 0x5548E0A8);
            pbg.setCornerRadius(dp(8));
            pt.setBackground(pbg);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
            plp.setMargins(0, 0, 0, dp(6));
            box.addView(pt, plp);
        }
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        TextView only = sheetBtn(stepFailOnly ? "看全部 " + list.size() : "只看失败");
        only.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stepFailOnly = !stepFailOnly;
                stepMark = "";
                fillSteps(stepBox);
            }
        });
        tools.addView(only);
        TextView all = sheetBtn("复制全部");
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                clipSet(stepsText());
                Toast.makeText(MainActivity.this, "已复制本次全部步骤", Toast.LENGTH_SHORT).show();
            }
        });
        tools.addView(all);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.setMargins(0, 0, 0, dp(6));
        box.addView(tools, tlp);

        int shown = 0;
        for (int i = list.size() - 1; i >= 0; i--) {
            final Agent.Step st = list.get(i);
            if (stepFailOnly && st.ok) {
                continue;
            }
            shown++;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(dp(9), dp(7), dp(9), dp(7));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(st.ok ? 0xFF121D24 : 0xFF211518);
            bg.setCornerRadius(dp(9));
            if (!st.ok) {
                bg.setStroke(dp(1), 0x66E05555);
            }
            c.setBackground(bg);
            LinearLayout h = new LinearLayout(this);
            h.setOrientation(LinearLayout.HORIZONTAL);
            h.setGravity(Gravity.CENTER_VERTICAL);
            TextView tp = new TextView(this);
            tp.setText((st.ok ? "✓ " : "× ") + st.n);
            tp.setTextSize(10.5f);
            tp.setTextColor(st.ok ? 0xFF48E0A8 : 0xFFE05555);
            tp.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            h.addView(tp);
            TextView nm = new TextView(this);
            nm.setText(" " + st.tool);
            nm.setTextSize(11);
            nm.setTextColor(TXT);
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            h.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView ms = new TextView(this);
            ms.setText((st.ms / 1000.0) + "s");
            ms.setTextSize(9.5f);
            ms.setTextColor(SUB);
            h.addView(ms);
            if (!st.ok) {
                TextView rt = new TextView(this);
                rt.setText(" 重试 ");
                rt.setTextSize(10f);
                rt.setTextColor(0xFF48E0A8);
                GradientDrawable rbg = new GradientDrawable();
                rbg.setColor(0x1F48E0A8);
                rbg.setStroke(dp(1), 0x6648E0A8);
                rbg.setCornerRadius(dp(7));
                rt.setBackground(rbg);
                rt.setPadding(dp(7), dp(2), dp(7), dp(2));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
                rp.setMargins(dp(6), 0, 0, 0);
                rt.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        confirmRetry(st.n, st.tool, st.desc);
                    }
                });
                h.addView(rt, rp);
            }
            c.addView(h);
            TextView ds = new TextView(this);
            ds.setText(st.desc);
            ds.setTextSize(10.5f);
            ds.setTextColor(0xFF9FB5AC);
            ds.setSingleLine(true);
            ds.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ds.setPadding(0, dp(3), 0, 0);
            c.addView(ds);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sheetDlg(st.n + " · " + st.tool, st.detail);
                }
            });
            c.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    if (!st.ok) {
                        Sheet.confirm(MainActivity.this, "重试第 " + st.n + " 步？",
                                st.tool + " · " + st.desc + "\n\n原样再跑一次这一步，其它步不动。",
                                "重试", new Sheet.Go() {
                                    public void run() {
                                        if (Agent.I != null) {
                                            Agent.I.retryStep(st.n);
                                        }
                                    }
                                });
                        return true;
                    }
                    clipSet(st.detail);
                    Toast.makeText(MainActivity.this, "已复制这一步", Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
            lp2.setMargins(0, dp(3), 0, dp(3));
            box.addView(c, lp2);
        }
        if (shown == 0) {
            TextView et2 = new TextView(this);
            et2.setText(stepFailOnly ? "这次没有失败的步骤" : "这次还没执行过步骤");
            et2.setTextSize(11.5f);
            et2.setTextColor(SUB);
            et2.setPadding(dp(6), dp(10), dp(6), dp(6));
            box.addView(et2);
        }
    }

    String stepsText() {
        ArrayList<Agent.Step> list = Agent.I == null ? new ArrayList<Agent.Step>() : Agent.I.snapshot();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            Agent.Step st = list.get(i);
            sb.append(st.ok ? "✓ " : "× ").append(st.n).append(" ").append(st.tool)
                    .append(" ").append(st.ms / 1000.0).append("s  ").append(st.desc).append("\n");
        }
        return sb.toString();
    }

    void refreshSteps() {
        if (!stepOpen) {
            return;
        }
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    fillSteps(stepBox);
                }
            });
            return;
        }
        fillSteps(stepBox);
    }

    void stepsDlg() {
        ArrayList<Agent.Step> list = Agent.I == null ? new ArrayList<Agent.Step>() : Agent.I.snapshot();
        String plan = TaskStore.plan(this);
        if (list.isEmpty() && plan.length() == 0) {
            Sheet.info(this, "步骤", "这次还没跑过步骤。\n\n发一句让它干活，右边滑出的步骤页会一条条往上长；跑完也不会自己关，想关点右上「收起」，或者直接返回键。");
            return;
        }
        ScrollView sc = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(6), dp(8), dp(6));
        if (plan.length() > 0) {
            TextView pt = new TextView(this);
            pt.setText("计划\n" + plan);
            pt.setTextSize(12);
            pt.setTextColor(0xFFCFE8DC);
            pt.setLineSpacing(dp(3), 1f);
            pt.setTextIsSelectable(true);
            pt.setHorizontallyScrolling(false);
            pt.setPadding(dp(9), dp(8), dp(9), dp(8));
            GradientDrawable pbg = new GradientDrawable();
            pbg.setColor(0xFF12211C);
            pbg.setStroke(dp(1), 0x5548E0A8);
            pbg.setCornerRadius(dp(8));
            pt.setBackground(pbg);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
            plp.setMargins(0, 0, 0, dp(6));
            box.addView(pt, plp);
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            final Agent.Step s = list.get(i);
            TextView t = new TextView(this);
            t.setText((s.ok ? "✓ " : "× ") + s.n + "  " + s.tool + "  " + (s.ms / 1000.0) + "s\n" + s.desc);
            t.setTextSize(12);
            t.setTextColor(s.ok ? TXT : 0xFFE05555);
            t.setPadding(dp(8), dp(8), dp(8), dp(8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF16242D);
            bg.setCornerRadius(dp(8));
            t.setBackground(bg);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
            lp2.setMargins(0, dp(3), 0, dp(3));
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle(s.n + " · " + s.tool)
                            .setMessage(s.detail)
                            .setPositiveButton("关闭", null)
                            .setNeutralButton("复制", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    copy(s.detail);
                                }
                            })
                            .show();
                }
            });
            box.addView(t, lp2);
        }
        sc.addView(box);
        final StringBuilder exp = new StringBuilder();
        if (plan.length() > 0) {
            exp.append("计划：\n").append(plan).append("\n\n");
        }
        for (int i = 0; i < list.size(); i++) {
            Agent.Step st2 = list.get(i);
            exp.append(st2.ok ? "✓ " : "✗ ").append(st2.n).append(" ").append(st2.tool)
                    .append(" ").append(st2.ms / 1000.0).append("s  ").append(st2.desc).append('\n');
        }
        final String expS = exp.toString();
        new AlertDialog.Builder(this)
                .setTitle("执行步骤")
                .setView(sc)
                .setPositiveButton("复制全部", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        clipSet(expS);
                        Toast.makeText(MainActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    static final int REQ_CAP = 2002;
    static final int REQ_SZ = 2003;
    long lastResume = 0;

    void askCapture() {
        try {
            android.media.projection.MediaProjectionManager m = (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (m == null) {
                appendLog("系统没有投屏服务，截不了屏");
                return;
            }
            startActivityForResult(m.createScreenCaptureIntent(), REQ_CAP);
        } catch (Throwable t) {
            appendLog("申请截屏授权失败：" + t);
        }
    }

    void memoryDlg() {
        final EditText et = new EditText(this);
        et.setText(Memo.read(this));
        et.setTextSize(12);
        et.setMinLines(8);
        et.setGravity(android.view.Gravity.TOP);
        ScrollView sc = new ScrollView(this);
        sc.addView(et);
        new AlertDialog.Builder(this)
                .setTitle("长期记忆（每次开始代理自动载入）")
                .setView(sc)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Memo.write(MainActivity.this, et.getText().toString());
                        appendLog("记忆已保存 " + et.getText().length() + " 字");
                    }
                })
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Memo.clear(MainActivity.this);
                        appendLog("记忆已清空");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void askBattery() {
        boolean ok = false;
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            ok = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) {
        }
        String st = ok ? "已经在白名单里，后台不会被省电策略掐。" : "现在不在白名单里，切后台容易被系统杀掉，定时任务会不准。";
        String[] items = new String[]{
                "弹系统框让我允许（推荐）",
                "打开电池优化列表，我自己找本应用",
                "白名单到底管什么"
        };
        Sheet.list(this, "电池白名单", st, items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                if (w == 0) {
                    battAsk();
                } else if (w == 1) {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                    } catch (Throwable t) {
                        Toast.makeText(MainActivity.this, "打不开电池优化列表：" + t, Toast.LENGTH_LONG).show();
                    }
                } else {
                    Sheet.info(MainActivity.this, "电池白名单",
                            "安卓会把后台应用冻住省电。冻住以后：代理停在半路、定时任务不准、悬浮窗不动。\n\n"
                                    + "加白名单就是告诉系统「别冻我」。加完在设置里能看到本应用是「不优化」。\n\n"
                                    + "各家 ROM 还有自己的开关：小米的「自启动」、华为的「应用启动管理」、OPPO/vivo 的「后台高耗电」，"
                                    + "这些系统框弹不出来，只能手动点。");
                }
            }
        });
    }

    void battAsk() {
        try {
            appendLog("电池白名单：准备弹系统框");
            Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            Toast.makeText(this, "系统框已经弹出来了，点「允许」", Toast.LENGTH_LONG).show();
            ui.postDelayed(new Runnable() {
                public void run() {
                    boolean ok = false;
                    try {
                        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                        ok = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
                    } catch (Throwable t) {
                    }
                    appendLog("电池白名单复查：" + (ok ? "已放行" : "还没放行（弹框被系统拦了，或你还没点）"));
                    if (ok) {
                        chatAdd("系统", "电池白名单已放行，后台会稳一些。");
                    }
                }
            }, 4000L);
        } catch (Throwable t) {
            appendLog("系统框打不开（" + t + "），改开电池优化列表");
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                Toast.makeText(this, "这台机器不认直接弹框，已打开列表，找到「蜥蜴 AI」改成「不优化」", Toast.LENGTH_LONG).show();
            } catch (Throwable t2) {
                Toast.makeText(this, "电池设置都打不开：" + t2, Toast.LENGTH_LONG).show();
            }
        }
    }

    void webCheckDlg() {
        final TextView tv = new TextView(this);
        tv.setText("正在读网页状态…");
        tv.setTextSize(11);
        tv.setTextColor(TXT);
        tv.setTextIsSelectable(true);
        tv.setHorizontallyScrolling(false);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        ScrollView sc = new ScrollView(this);
        sc.addView(tv);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("网页体检")
                .setView(sc)
                .setPositiveButton("关闭", null)
                .create();
        dlg.show();
        final String snap = logBuf.toString();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String r = buildWebCheck(snap);
                runOnUiThread(new Runnable() {
                    public void run() {
                        tv.setText(r);
                        dlg.setButton(DialogInterface.BUTTON_POSITIVE, "关闭", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                d.dismiss();
                            }
                        });
                        dlg.setButton(DialogInterface.BUTTON_NEUTRAL, "复制", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                copy(r);
                            }
                        });
                        dlg.setButton(DialogInterface.BUTTON_NEGATIVE, "存文件", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                saveText("webcheck", r);
                            }
                        });
                    }
                });
            }
        }, "tyxy-webcheck");
    }

    String buildWebCheck(String snap) {
        StringBuilder b = new StringBuilder();
        b.append("URL：").append(lastUrl == null ? "?" : lastUrl).append('\n');
        b.append("代理：").append(Agent.I != null && Agent.I.running ? "运行中" : "未运行");
        b.append(" · 无障碍：").append(Screen.SVC != null ? "开" : "关");
        b.append(" · 脚本：");
        String probe = "";
        try {
            probe = Agent.I == null ? "" : Agent.I.webProbe();
        } catch (Throwable t) {
            probe = "error " + t;
        }
        b.append(probe.length() > 0 && !probe.contains("no-script") ? "在" : "不在");
        b.append("\n");
        String verdict = "";
        if (probe.contains("\"online\":false")) {
            verdict = "结论：设备没联网，先连网\n";
        } else if (probe.contains("\"modal\":") && !probe.contains("\"modal\":0")) {
            verdict = "结论：页面被弹层挡住了（「选择对话 / 分享」那种），发送会先自动关它；关不掉就手动点「取消」或发 <dismiss/>\n";
        } else if (probe.contains("\"input\":false")) {
            verdict = "结论：当前页面没有输入框 —— 可能停在首页/登录页，或被弹窗盖住\n";
        } else if (probe.contains("\"cand\":[]")) {
            verdict = "结论：找不到候选发送按钮 —— 页面结构可能变了，把这份记录发出来\n";
        } else if (probe.contains("\"gen\":true")) {
            verdict = "结论：页面正在生成回复，发送会先被拦下等它结束\n";
        } else {
            verdict = "结论：输入框和候选按钮都在，如果还发不出去，看下面日志里「已发送（…）」那行为空说明卡在点击\n";
        }
        b.append(verdict);
        b.append("保活：").append(Keep.battOk(this) ? "电池已放行" : "电池没放行（后台会被杀，任务会莫名停）");
        b.append(" · 通知：").append(Keep.notifOk(this) ? "正常" : "被关了");
        b.append(" · 定时：").append(Cron.load(this).size()).append(" 条\n");
        b.append("\n—— 网页探针 ——\n");
        if (probe.length() == 0) {
            b.append("（空：脚本没注入，点「重载」或「开始代理」）\n");
        } else {
            b.append(prettyJson(probe)).append('\n');
        }
        b.append("\n—— 最近事件 ——\n").append(Evt.readable(10));
        b.append("\n—— 最近日志 ——\n").append(tailLog(snap, 24));
        return b.toString();
    }

    static String prettyJson(String j) {
        if (j == null) {
            return "";
        }
        return j.replace("\",\"", "\",\n  \"");
    }

    String tailLog(String snap, int n) {
        try {
            String[] lines = (snap == null ? "" : snap).split("\n");
            StringBuilder sb = new StringBuilder();
            int from = Math.max(0, lines.length - n);
            for (int i = from; i < lines.length; i++) {
                sb.append(lines[i]).append('\n');
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    void diagnoseDlg() {
        final TextView tv = new TextView(this);
        tv.setText("正在收集…");
        final String sysInfo = "Android " + android.os.Build.VERSION.RELEASE + " (API " + android.os.Build.VERSION.SDK_INT + ") · "
                + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL
                + "\nWebView " + wvVer();
        tv.setTextSize(11);
        tv.setTextColor(TXT);
        tv.setTextIsSelectable(true);
        tv.setHorizontallyScrolling(false);
        tv.setPadding(dp(12), dp(8), dp(12), dp(8));
        ScrollView sc0 = new ScrollView(this);
        sc0.addView(tv);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("诊断")
                .setView(sc0)
                .setPositiveButton("关闭", null)
                .create();
        dlg.show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final String report = sysInfo + "\n" + (Agent.I == null ? "代理还没初始化" : Agent.I.diagnose());
                runOnUiThread(new Runnable() {
                    public void run() {
                        tv.setText(report);
                        dlg.setButton(DialogInterface.BUTTON_NEUTRAL, "复制", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                copy(report);
                            }
                        });
                        dlg.setButton(DialogInterface.BUTTON_NEGATIVE, "存文件", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                saveText("diag", report);
                            }
                        });
                    }
                });
            }
        }, "tyxy-diag");
    }

    public String clipGetImg(String out) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null) {
                return "error: 剪贴板是空的";
            }
            ClipData d = cm.getPrimaryClip();
            if (d.getItemCount() == 0) {
                return "error: 剪贴板里没有东西";
            }
            Uri u = d.getItemAt(0).getUri();
            if (u == null) {
                return "error: 剪贴板里不是图片（要看文字就 <clip/>）";
            }
            java.io.InputStream in = getContentResolver().openInputStream(u);
            String dst;
            if (out != null && out.trim().length() > 0) {
                dst = out.trim();
            } else {
                java.io.File dir = new java.io.File("/sdcard/Pictures");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                dst = new java.io.File(dir, "clip-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date()) + ".png").getAbsolutePath();
            }
            java.io.FileOutputStream fo;
            try {
                fo = new java.io.FileOutputStream(dst);
            } catch (Throwable te) {
                java.io.File d2 = new java.io.File(getExternalFilesDir(null), "clip");
                d2.mkdirs();
                dst = new java.io.File(d2, "clip-" + System.currentTimeMillis() + ".png").getAbsolutePath();
                fo = new java.io.FileOutputStream(dst);
            }
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                fo.write(b, 0, n);
            }
            fo.flush();
            fo.close();
            in.close();
            java.io.File f = new java.io.File(dst);
            return "剪贴板图片存好了：" + dst + "（" + (f.length() / 1024) + " KB）";
        } catch (Throwable t) {
            return "error: 取剪贴板图片失败（" + t.getClass().getSimpleName() + "）" + t.getMessage();
        }
    }

    public String clipSetImg(String path) {
        try {
            java.io.File f = new java.io.File(path);
            if (!f.isFile()) {
                return "error: 没有这个文件 " + path;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null) {
                return "error: 剪贴板不可用";
            }
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, f.getName());
            cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, FileMime.of(f.getAbsolutePath()));
            Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            java.io.OutputStream os = getContentResolver().openOutputStream(u);
            java.io.FileInputStream fi = new java.io.FileInputStream(f);
            byte[] b = new byte[65536];
            int n;
            while ((n = fi.read(b)) > 0) {
                os.write(b, 0, n);
            }
            os.flush();
            os.close();
            fi.close();
            ClipData cd = ClipData.newUri(getContentResolver(), f.getName(), u);
            cm.setPrimaryClip(cd);
            return "已把 " + f.getName() + " 放进剪贴板";
        } catch (Throwable t) {
            return "error: 放剪贴板失败（" + t.getClass().getSimpleName() + "）" + t.getMessage();
        }
    }

    public String clipGet() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null) {
                return "";
            }
            ClipData d = cm.getPrimaryClip();
            if (d.getItemCount() == 0) {
                return "";
            }
            CharSequence t = d.getItemAt(0).coerceToText(this);
            return t == null ? "" : t.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    final android.content.ClipboardManager.OnPrimaryClipChangedListener clipLis =
            new android.content.ClipboardManager.OnPrimaryClipChangedListener() {
                public void onPrimaryClipChanged() {
                    com.tyxy.agent.core.Pool.bg(new Runnable() {
                        public void run() {
                            try {
                                Clips.keep(MainActivity.this);
                            } catch (Throwable t) {
                            }
                        }
                    }, "tyxy-clip");
                }
            };

    void watchClip() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.removePrimaryClipChangedListener(clipLis);
                cm.addPrimaryClipChangedListener(clipLis);
            }
        } catch (Throwable t) {
        }
    }

    public void clipSet(final String s) {
        try {
            Clips.add(this, s);
        } catch (Throwable t) {
        }
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("tyxy", s));
                } catch (Throwable t) {
                    appendLog("写剪贴板失败：" + t);
                }
            }
        });
    }

    void copy(String s) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("tyxy", s));
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    void saveText(String prefix, String content) {
        try {
            String name = prefix + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
            File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name);
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(content.getBytes("UTF-8"));
            fo.flush();
            fo.close();
            appendLog("已保存：" + f.getAbsolutePath());
            Toast.makeText(this, "已保存到 Download/" + name, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            try {
                String name = prefix + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".txt";
                File d = getExternalFilesDir(null);
                if (d == null) {
                    d = getFilesDir();
                }
                File f = new File(d, name);
                FileOutputStream fo = new FileOutputStream(f);
                fo.write(content.getBytes("UTF-8"));
                fo.flush();
                fo.close();
                appendLog("Download 写不进去，已存到：" + f.getAbsolutePath() + "（可在文件管理器 Android/data/com.tyxy.agent/files 里找）");
                Toast.makeText(this, "已存到应用目录：" + name, Toast.LENGTH_LONG).show();
            } catch (Throwable t2) {
                appendLog("两种路径都存不了：" + t2);
                Toast.makeText(this, "保存失败", Toast.LENGTH_SHORT).show();
            }
        }
    }

    void exportLog() {
        saveText("tyxy-log", "蜥蜴AI " + version() + "\n" + Perm.describe(this) + "\n" + logBuf.toString());
    }

    String wvVer() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo("com.google.android.webview", 0);
            return pi.versionName;
        } catch (Throwable t) {
        }
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo("com.android.webview", 0);
            return pi.versionName;
        } catch (Throwable t) {
        }
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo("com.android.chrome", 0);
            return pi.versionName + "(chrome)";
        } catch (Throwable t) {
        }
        return "未知";
    }

    String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    String askDialog(String q, String[] opts) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            appendLog("问用户的弹窗被主线程调用，已放弃（避免卡死）");
            return null;
        }
        final CountDownLatch l = new CountDownLatch(1);
        final String[] box = new String[]{""};
        final boolean[] replied = new boolean[]{false};
        final String question = q == null ? "" : q;
        final String[] options = opts;
        final android.app.AlertDialog[] dlgBox = new android.app.AlertDialog[1];
        runOnUiThread(new Runnable() {
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    l.countDown();
                    return;
                }
                try {
                    android.widget.LinearLayout root = new android.widget.LinearLayout(MainActivity.this);
                    root.setOrientation(android.widget.LinearLayout.VERTICAL);
                    root.setPadding(dp(18), dp(16), dp(18), dp(14));
                    GradientDrawable rootBg = new GradientDrawable();
                    rootBg.setColor(CARD);
                    rootBg.setCornerRadius(dp(16));
                    root.setBackground(rootBg);

                    TextView title = new TextView(MainActivity.this);
                    title.setText(question.length() > 0 ? question : "蜥蜴 AI 想确认一件事");
                    title.setTextSize(15.5f);
                    title.setTextColor(TXT);
                    title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    title.setPadding(0, 0, 0, dp(12));
                    root.addView(title);

                    final EditText ed = new EditText(MainActivity.this);
                    ed.setHint("自己输入回答，或点下面选项");
                    ed.setTextSize(13.5f);
                    ed.setTextColor(TXT);
                    ed.setHintTextColor(SUB);
                    ed.setMinLines(2);
                    GradientDrawable edBg = new GradientDrawable();
                    edBg.setColor(0xFF0A1218);
                    edBg.setCornerRadius(dp(10));
                    ed.setBackground(edBg);
                    ed.setPadding(dp(12), dp(9), dp(12), dp(9));
                    LinearLayout.LayoutParams edLp = new LinearLayout.LayoutParams(-1, -2);
                    edLp.topMargin = dp(10);
                    root.addView(ed, edLp);

                    if (options != null && options.length > 0) {
                        android.widget.LinearLayout optsBox = new android.widget.LinearLayout(MainActivity.this);
                        optsBox.setOrientation(android.widget.LinearLayout.VERTICAL);
                        for (int i = 0; i < options.length && i < 10; i++) {
                            final String opt = options[i];
                            if (opt == null || opt.trim().length() == 0) {
                                continue;
                            }
                            TextView b = new TextView(MainActivity.this);
                            b.setText(opt.trim());
                            b.setTextSize(14f);
                            b.setTextColor(TXT);
                            b.setPadding(dp(12), dp(12), dp(12), dp(12));
                            GradientDrawable bg = new GradientDrawable();
                            bg.setColor(0x143DDC97);
                            bg.setStroke(dp(1), 0x6633D6A0);
                            bg.setCornerRadius(dp(10));
                            b.setBackground(bg);
                            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
                            bp.topMargin = dp(8);
                            b.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    if (dlgBox[0] != null) {
                                        try { dlgBox[0].dismiss(); } catch (Throwable ignore) {}
                                    }
                                    box[0] = opt.trim();
                                    replied[0] = true;
                                    l.countDown();
                                }
                            });
                            optsBox.addView(b, bp);
                        }
                        android.widget.ScrollView osv = new android.widget.ScrollView(MainActivity.this);
                        osv.setFillViewport(true);
                        osv.addView(optsBox, new LinearLayout.LayoutParams(-1, -2));
                        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(-1, dp(196));
                        svLp.topMargin = dp(10);
                        root.addView(osv, svLp);
                    }

                    android.widget.LinearLayout bar = new android.widget.LinearLayout(MainActivity.this);
                    bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                    bar.setGravity(android.view.Gravity.RIGHT);
                    LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
                    barLp.topMargin = dp(14);
                    TextView skip = new TextView(MainActivity.this);
                    skip.setText("都不选");
                    skip.setTextSize(13.5f);
                    skip.setTextColor(SUB);
                    skip.setPadding(dp(12), dp(9), dp(12), dp(9));
                    skip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (dlgBox[0] != null) {
                                try { dlgBox[0].dismiss(); } catch (Throwable ignore) {}
                            }
                            replied[0] = true;
                            l.countDown();
                        }
                    });
                    TextView ok = new TextView(MainActivity.this);
                    ok.setText("确认");
                    ok.setTextSize(13.5f);
                    ok.setTextColor(0xFF06231B);
                    ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    ok.setPadding(dp(16), dp(9), dp(16), dp(9));
                    GradientDrawable okBg = new GradientDrawable();
                    okBg.setColor(ACC);
                    okBg.setCornerRadius(dp(10));
                    ok.setBackground(okBg);
                    ok.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (dlgBox[0] != null) {
                                try { dlgBox[0].dismiss(); } catch (Throwable ignore) {}
                            }
                            box[0] = ed.getText().toString().trim();
                            replied[0] = true;
                            l.countDown();
                        }
                    });
                    bar.addView(skip);
                    bar.addView(ok, new LinearLayout.LayoutParams(-2, -2));
                    root.addView(bar, barLp);

                    android.app.AlertDialog dlg = new android.app.AlertDialog.Builder(MainActivity.this)
                            .setView(root)
                            .setOnCancelListener(new DialogInterface.OnCancelListener() {
                                public void onCancel(DialogInterface d) {
                                    replied[0] = true;
                                    l.countDown();
                                }
                            })
                            .show();
                    dlgBox[0] = dlg;
                    try {
                        dlg.getWindow().setBackgroundDrawable(rootBg);
                    } catch (Throwable t) {
                    }
                } catch (Throwable t) {
                    l.countDown();
                }
            }
        });
        appendLog("AI 在等你回答：" + (question.length() > 40 ? question.substring(0, 40) + "…" : question));
        KeepService.progress("在等你回答：" + question);
        try {
            l.await(300, TimeUnit.SECONDS);
        } catch (Throwable t) {
        }
        if (!replied[0]) {
            appendLog("等了 5 分钟没等到回答，已跳过这个问题");
            return "";
        }
        return box[0];
    }

    boolean confirmBlocking(String title, String msg) {
        final CountDownLatch l = new CountDownLatch(1);
        final boolean[] ok = new boolean[]{false};
        runOnUiThread(new Runnable() {
            public void run() {
                if (isFinishing() || isDestroyed()) {
                    l.countDown();
                    return;
                }
                try {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(title)
                        .setMessage(msg + "\n\n要让 AI 执行这条吗？")
                        .setPositiveButton("允许", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                ok[0] = true;
                                l.countDown();
                            }
                        })
                        .setNegativeButton("拒绝", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                l.countDown();
                            }
                        })
                        .setOnCancelListener(new DialogInterface.OnCancelListener() {
                            public void onCancel(DialogInterface d) {
                                l.countDown();
                            }
                        })
                        .show();
                } catch (Throwable t) {
                    l.countDown();
                }
            }
        });
        try {
            l.await(120, TimeUnit.SECONDS);
        } catch (Throwable t) {
        }
        return ok[0];
    }

    void toastMsg(String s) {
        if (s == null || s.length() == 0) {
            return;
        }
        if (onMain()) {
            showToast(s);
            return;
        }
        final String t = s;
        try {
            runOnUiThread(new Runnable() {
                public void run() {
                    showToast(t);
                }
            });
        } catch (Throwable x) {
        }
    }

    void showToast(String s) {
        try {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
        }
    }

    void settingsDlg() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(8), dp(16), dp(8));
        final EditText dmin = num(cfg.delayMin);
        final EditText dmax = num(cfg.delayMax);
        final EditText steps = num(cfg.maxSteps);
        final EditText ua = new EditText(this);
        ua.setText(cfg.ua);
        ua.setTextSize(11);
        final CheckBox auto = new CheckBox(this);
        auto.setText("AI 不按格式输出时自动催一次（最多 3 次）");
        auto.setTextSize(12);
        auto.setChecked(cfg.autoContinue);
        final CheckBox keep = new CheckBox(this);
        keep.setText("后台保活（前台通知 + WakeLock）");
        keep.setTextSize(12);
        keep.setChecked(cfg.keepAlive);
        final CheckBox risky = new CheckBox(this);
        risky.setText("删除/支付/注销这类操作前先问我（推荐开）");
        risky.setTextSize(12);
        risky.setChecked(cfg.confirmRisky);
        final CheckBox touch = new CheckBox(this);
        touch.setText("动手前每次确认（点屏幕/输入/滑动都会先问你）");
        touch.setTextSize(12);
        touch.setChecked(cfg.confirmTouch);
        l.addView(label("最短等待（毫秒）"));
        l.addView(dmin);
        l.addView(label("最长等待（毫秒）"));
        l.addView(dmax);
        l.addView(label("最多连续执行几步"));
        l.addView(steps);
        l.addView(label("User-Agent（必须是 PC 版）"));
        l.addView(ua);
        l.addView(auto);
        l.addView(touch);
        l.addView(risky);
        l.addView(keep);
        l.addView(btn("点过的记录（看看哪些点了没反应）", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                Sheet.info(MainActivity.this, "点过的元素",
                        HitMem.dump(MainActivity.this).replace("|", "\n"));
            }
        }));
        l.addView(btn("清空点过的记录", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                HitMem.clear(MainActivity.this);
                toastMsg("清空了");
            }
        }));
        l.addView(btn("恢复默认 UA", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                ua.setText(Cfg.UA_DEFAULT);
            }
        }));
        l.addView(btn("跟随 WebView 内核（推荐旧手机）", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                ua.setText(Cfg.UA_AUTO);
                appendLog("已选内核 UA，保存后重载生效：" + desktopify(android.webkit.WebSettings.getDefaultUserAgent(MainActivity.this)));
            }
        }));
        l.addView(btn("切换 Mac UA", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                ua.setText(Cfg.UA_MAC);
            }
        }));
        l.addView(btn("编辑长期记忆（memory.md）", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                memoryDlg();
            }
        }));
        l.addView(btn("加入电池白名单（后台更稳）", SUB, new View.OnClickListener() {
            public void onClick(View v) {
                askBattery();
            }
        }));
        ScrollView sc = new ScrollView(this);
        sc.addView(l);
        new AlertDialog.Builder(this)
                .setTitle("设置")
                .setView(sc)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface di, int w) {
                        cfg.delayMin = (int) toL(dmin.getText().toString(), 3000);
                        cfg.delayMax = (int) toL(dmax.getText().toString(), 7000);
                        if (cfg.delayMax < cfg.delayMin) {
                            cfg.delayMax = cfg.delayMin;
                        }
                        cfg.maxSteps = (int) toL(steps.getText().toString(), 30);
                        String u = ua.getText().toString().trim();
                        if (u.length() > 0) {
                            cfg.ua = u;
                        }
                        cfg.autoContinue = auto.isChecked();
                        cfg.keepAlive = keep.isChecked();
                        cfg.confirmTouch = touch.isChecked();
                        cfg.confirmRisky = risky.isChecked();
                        cfg.save(MainActivity.this);
                        wv.getSettings().setUserAgentString(cfg.ua);
                        appendLog("设置已保存；当前 UA=" + resolveUa() + "，改动要「重载」才生效");
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(SUB);
        t.setTextSize(11);
        t.setPadding(0, dp(8), 0, dp(2));
        return t;
    }

    EditText num(int v) {
        EditText e = new EditText(this);
        e.setText(String.valueOf(v));
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextSize(13);
        return e;
    }

    long toL(String s, long d) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return d;
        }
    }

    int logN;

    public void appendLog(String s) {
        if (dead) {
            return;
        }
        String line;
        synchronized (logBuf) {
            String t = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date());
            line = t + "  " + s + "\n";
            logBuf.append(line);
            if (logBuf.length() > 60000) {
                logBuf.delete(0, 20000);
            }
        }
        synchronized (logQ) {
            logQ.add(line);
            if (logQ.size() > 400) {
                logQ.subList(0, logQ.size() - 400).clear();
            }
        }
        if (logPumping) {
            return;
        }
        logPumping = true;
        ui.post(logPump);
    }

    final Runnable logPump = new Runnable() {
        public void run() {
            try {
                StringBuilder b = new StringBuilder();
                synchronized (logQ) {
                    for (int i = 0; i < logQ.size(); i++) {
                        b.append(logQ.get(i));
                    }
                    logQ.clear();
                }
                logPumping = false;
                if (b.length() == 0 || logView == null || panel == null || panel.getVisibility() != View.VISIBLE) {
                    return;
                }
                logView.append(b.toString());
                logN += 4;
                if (logView.getLineCount() > 400) {
                    String all = logView.getText().toString();
                    int cut = all.indexOf('\n', all.length() / 3);
                    if (cut > 0) {
                        logView.setText(all.substring(cut + 1));
                    }
                }
                logScroll.post(new Runnable() {
                    public void run() {
                        logScroll.fullScroll(View.FOCUS_DOWN);
                    }
                });
            } catch (Throwable t) {
                logPumping = false;
            }
        }
    };


    void onProg(String s) {
        if (dead) {
            return;
        }
        try {
            int a = s.indexOf('|');
            int b = a < 0 ? -1 : s.indexOf('|', a + 1);
            if (a < 0 || b < 0) {
                return;
            }
            progKind = s.substring(0, a).trim();
            progA = Integer.parseInt(s.substring(a + 1, b).trim());
            progB = Integer.parseInt(s.substring(b + 1).trim());
            progAt = System.currentTimeMillis();
            ui.removeCallbacks(progTick);
            ui.post(progTick);
        } catch (Throwable t) {
        }
    }

    String progText() {
        long now = System.currentTimeMillis();
        if (progKind.length() == 0 || now - progAt > 8000) {
            return "";
        }
        if (progKind.equals("type")) {
            int pct = progB <= 0 ? 0 : (progA * 100 / progB);
            return "植入 " + pct + "%（" + progA + "/" + progB + " 字）";
        }
        if (progKind.equals("wait")) {
            long left = Math.max(0, progA - (now - progAt));
            return "读秒 " + String.format(java.util.Locale.US, "%.1f", left / 1000.0) + " 秒后点发送";
        }
        if (progKind.equals("send")) {
            return "正在点发送";
        }
        return "";
    }

    final Runnable progTick = new Runnable() {
        public void run() {
            if (runBar == null) {
                return;
            }
            String extra;
            try {
                extra = progText();
                if (extra.length() == 0) {
                    return;
                }
                runBar.setText(Run.text() + " · " + extra);
            } catch (Throwable t) {
                return;
            }
            ui.postDelayed(this, 120);
        }
    };

    public void setStatus(final String s) {
        if (dead) {
            return;
        }
        if (!onMain()) {
            uiDo(new Runnable() {
                public void run() {
                    if (!dead && statusView != null) {
                        statusView.setText(s);
                    }
                }
            });
            return;
        }
        if (statusView != null) {
            statusView.setText(s);
        }
    }

    public void onRequestPermissionsResult(int req, String[] ps, int[] res) {
        try {
            super.onRequestPermissionsResult(req, ps, res);
        } catch (Throwable t) {
        }
        if (req == Perm.REQ_AUDIO) {
            boolean got = Perm.hasAudio(this);
            appendLog("麦克风权限：" + (got ? "给了" : "没给"));
            toastMsg(got ? "麦克风已允许，可以直接录音" : "没给麦克风权限，录音用不了；需要的话在系统设置里打开");
        } else if (req == Perm.REQ) {
            appendLog("存储权限：" + Perm.describe(this));
        }
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null && data.getData() != null) {
                out = new Uri[]{data.getData()};
            }
            if (chooser != null) {
                chooser.onReceiveValue(out);
                chooser = null;
            }
            return;
        }
        if (req == REQ_GH_ZIP || req == REQ_GH_UP || req == REQ_GH_ASSET) {
            if (res == RESULT_OK && data != null) {
                String p = data.getStringExtra("path");
                if (p == null) p = "";
                if (ghPathField != null) ghPathField.setText(p);
                if (req == REQ_GH_ZIP && p.length() > 0) {
                    final String path = p;
                    ghRun(new GhTask() {
                        String run() {
                            return com.tyxy.agent.core.Git.importZip(MainActivity.this, path);
                        }
                    });
                }
            }
            return;
        }
        if (req == REQ_VOICE) {
            if (res == RESULT_OK && data != null) {
                java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
                if (r != null && r.size() > 0 && chatInput != null) {
                    String heard = r.get(0);
                    String old = chatInput.getText().toString();
                    chatInput.setText(old.length() > 0 ? old + heard : heard);
                    chatInput.setSelection(chatInput.getText().length());
                    chatInput.requestFocus();
                    appendLog("语音输入：" + heard);
                }
            }
            return;
        }
        if (req == Perm.REQ) {
            appendLog("权限结果：" + Perm.describe(this));
        }
    }

    volatile boolean fg;
    boolean keepHinted;

    protected void onResume() {
        fg = true;
        if (!keepHinted) {
            keepHinted = true;
            if (!Keep.allOk(this)) {
                appendLog("保活没配好：后台容易被系统杀掉，任务会莫名中断。点「⋯」→「保活」处理");
            }
        }
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(7);
            }
        } catch (Throwable t) {
        }
        try {
            java.io.File pf = new java.io.File(getFilesDir(), "notify_reply.txt");
            if (pf.isFile()) {
                String q = Files.read(pf.getAbsolutePath(), 0, 4096);
                pf.delete();
                if (q != null && q.trim().length() > 0) {
                    final String qq = q.trim();
                    ui.postDelayed(new Runnable() {
                        public void run() {
                            chatAdd("系统", "上次在通知栏回的话，补发出去");
                            chatInput.setText(qq);
                            sendFromChat();
                        }
                    }, 1200);
                }
            }
        } catch (Throwable t) {
        }
        try {
            if (wv != null) {
                wv.onResume();
                wv.resumeTimers();
            }
        } catch (Throwable t) {
        }
        super.onResume();
        if (statusView != null) {
            appendLog("状态：" + Perm.describe(this));
        }
        ui.removeCallbacks(guardLoop);
        ui.postDelayed(guardLoop, 4000);
    }

    final Runnable guardLoop = new Runnable() {
        public void run() {
            try {
                guardTick();
            } catch (Throwable t) {
            }
            if (fg && !isFinishing()) {
                ui.postDelayed(this, 6000);
            }
        }
    };

    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        try {
            if (level >= TRIM_MEMORY_RUNNING_LOW && bw != null && !webOn) {
                bw.loadUrl("about:blank");
                webUrlNow = "";
                appendLog("内存吃紧，先释放后台的浏览页");
            } else if (level >= TRIM_MEMORY_COMPLETE && bw != null) {
                rebuildBrowser(bwGen + 1);
                appendLog("内存极紧，浏览页重建一次");
            }
        } catch (Throwable t) {
        }
    }

    protected void onPause() {
        fg = false;
        ui.removeCallbacks(guardLoop);
        super.onPause();
        try {
            CookieManager.getInstance().flush();
        } catch (Throwable t) {
        }
    }

    public void onBackPressed() {
        if (stepOpen) {
            setDrawer(false);
            return;
        }
        if (open) {
            togglePanel();
            return;
        }
        if (webOn) {
            try {
                if (bw != null && bw.canGoBack()) {
                    bw.goBack();
                    return;
                }
            } catch (Throwable t) {
            }
            setWebLayer(false);
            return;
        }
        if (!chatMode) {
            backToChat();
            return;
        }
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
            return;
        }
        super.onBackPressed();
    }

    void cronFire(final String t) {
        if (Agent.I != null && Agent.I.running && Agent.I.busy) {
            chatAdd("系统", "定时任务到点了，但现在有任务在跑，这条先不发，避免把正在做的事打断。要发就点「停任务」再手动发。");
            appendLog("定时任务被跳过：" + (t.length() > 40 ? t.substring(0, 40) : t));
            return;
        }
        chatAdd("系统", "定时任务到点，自动发：" + t);
        if (Agent.I != null) {
            Agent.I.resume("定时任务到点");
        }
        sendQuickRaw(t);
    }

    protected void onNewIntent(Intent it) {
        super.onNewIntent(it);
        setIntent(it);
        if (it == null) {
            return;
        }
        if (handleAppIntent(it)) {
            return;
        }
        final String t = it.getStringExtra("cronText");
        if (t != null && t.trim().length() > 0) {
            if (wv != null) {
                showWeb(false);
            }
            if (chatScroll == null) {
                cronFire(t);
                return;
            }
            chatScroll.postDelayed(new Runnable() {
                public void run() {
                    cronFire(t);
                }
            }, 2500L);
        }
    }

    protected void onDestroy() {
        final boolean keep = cfg != null && cfg.keepAlive;
        final boolean runningNow = Agent.I != null && Agent.I.running;
        try {
            ui.removeCallbacks(stepTick);
            stepOpen = false;
        } catch (Throwable t) {
        }
        if (!isFinishing() || (keep && runningNow)) {
            dead = true;
        }
        try {
            if (Agent.I != null && Agent.I.running) {
                if (isFinishing() && cfg != null && cfg.keepAlive) {
                    KeepService.start(this);
                    Agent.log("界面关了，任务在后台继续（通知栏可停）；电池白名单没放行的话，系统可能把它杀掉");
                } else if (!isFinishing()) {
                    Agent.log("界面被系统回收，任务没停；系统可能随时杀掉进程，建议开「保活」");
                } else {
                    Agent.I.stop("退出界面");
                }
            }
        } catch (Throwable t) {
        }
        try {
            ui.removeCallbacksAndMessages(null);
        } catch (Throwable t) {
        }
        if (!(keep && runningNow)) {
            try {
                Agent.I.stop("界面销毁");
            } catch (Throwable t) {
            }
            try {
                Agent.UI = null;
                Agent.WV = null;
                CUR = null;
            } catch (Throwable t) {
            }
            dead = true;
            try {
                if (wv != null) {
                    wv.destroy();
                }
            } catch (Throwable t) {
            }
            try {
                for (int i = 0; i < tabViews.size(); i++) {
                    WebView vv = tabViews.get(i);
                    if (vv != null) {
                        try {
                            vv.destroy();
                        } catch (Throwable t) {
                        }
                    }
                }
                tabViews.clear();
                bw = null;
            } catch (Throwable t) {
            }
            try {
                Sys.release();
            } catch (Throwable t) {
            }
        } else {
            Agent.log("界面销毁但保活开着，任务继续；网页对象没有销毁，接下来别在通知栏点太频繁");
        }
        super.onDestroy();
    }
}