package com.tyxy.agent;

import com.tyxy.agent.core.Pool;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.util.LruCache;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class AppsActivity extends Activity {

    LinearLayout body;
    LinearLayout chips;
    EditText search;
    String key = "";
    static int mode;
    static int sortMode;
    static LruCache<String, Drawable> ICONS = new LruCache<String, Drawable>(256);

    static Drawable iconGet(String k) {
        try {
            synchronized (ICONS) {
                return ICONS.get(k);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    static void iconPut(String k, Drawable d) {
        try {
            synchronized (ICONS) {
                ICONS.put(k, d);
            }
        } catch (Throwable t) {
        }
    }
    TextView loadTip;
    TextView moreTip;
    volatile boolean scanning;
    List<App> SNAP;
    int shown;
    final java.util.HashMap<App, ImageView> holders = new java.util.HashMap<App, ImageView>();
    int gen;
    final Runnable searchRun = new Runnable() {
        public void run() {
            try {
                fill();
            } catch (Throwable x) {
            }
        }
    };

    static class App {
        String pkg;
        String label;
        String ver;
        String sizeText;
        long size;
        boolean sys;
        boolean enabled = true;
        long firstAt;
        long lastAt;
        Drawable icon;
    }

    static List<App> ALL;
    boolean loading;
    final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Style.page(this);
        root.addView(Style.topBar(this, "应用管理", new Runnable() {
            public void run() {
                try {
                    finish();
                } catch (Throwable x) {
                }
            }
        }), new LinearLayout.LayoutParams(-1, -2));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Style.dp(this, 16), Style.dp(this, 2), Style.dp(this, 16), Style.dp(this, 2));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("搜应用名或包名");
        search.setTextSize(12.5f);
        search.setTextColor(Style.TXT);
        search.setHintTextColor(0xFF6E8A80);
        search.setBackground(Style.round(0xFF101A1F, Style.dp(this, 14), Style.dp(this, 1), 0x22FFFFFF));
        search.setPadding(Style.dp(this, 14), Style.dp(this, 9), Style.dp(this, 14), Style.dp(this, 9));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable e) {
                try {
                    key = e.toString().trim();
                    ui.removeCallbacks(searchRun);
                    ui.postDelayed(searchRun, 160);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(row, new LinearLayout.LayoutParams(-1, -2));

        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips, new LinearLayout.LayoutParams(-2, -2));
        box.addView(hs, Style.lp(-1, -2, 0, Style.dp(this, 10), 0, 0));

        TextView hint = Style.label(this, "长按卡片 = 全部操作；「发给 AI ▾」= 先选做什么，再选发到哪条对话", 9.5f, 0xFF6E8A80);
        box.addView(hint, Style.lp(-1, -2, 0, Style.dp(this, 6), 0, 0));
        root.addView(box, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sc = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Style.dp(this, 16), Style.dp(this, 6), Style.dp(this, 16), Style.dp(this, 28));
        sc.addView(body);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        fill();
    }

    void fillChips() {
        chips.removeAllViews();
        String[] names = new String[]{"全部", "用户装", "系统", "已停用",
                sortName(), "刷新", "导出清单"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            boolean on = (i < 4 && mode == i) || (i == 4 && sortMode > 0);
            TextView t = Style.label(this, names[i], 11, on ? 0xFF0B1216 : 0xFFB9D4C9);
            t.setPadding(Style.dp(this, 12), Style.dp(this, 6), Style.dp(this, 12), Style.dp(this, 6));
            t.setBackground(Style.round(on ? 0xFF48E0A8 : 0x1AFFFFFF, Style.dp(this, 12), 0, 0));
            Style.press(t);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        if (idx < 4) {
                            mode = idx;
                        } else if (idx == 4) {
                            sortMode = (sortMode + 1) % 3;
                        } else if (idx == 5) {
                            reload();
                            return;
                        } else {
                            exportList();
                            return;
                        }
                        fill();
                    } catch (Throwable x) {
                    }
                }
            });
            chips.addView(t, Style.lpw(-2, -2, 0, 0, Style.dp(this, 8), 0, 0f));
        }
    }

    String sortName() {
        if (sortMode == 1) {
            return "按大小";
        }
        if (sortMode == 2) {
            return "按最近更新";
        }
        return "按名称";
    }

    void exportList() {
        if (ALL == null || ALL.isEmpty()) {
            Toast.makeText(this, "列表还没读完，稍等一下再导出", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<App> all = ALL;
        Toast.makeText(this, "正在写清单…", Toast.LENGTH_SHORT).show();
        Pool.bg(new Runnable() {
            public void run() {
                final int user = userCount(all);
                final int off = offCount(all);
                StringBuilder b = new StringBuilder();
                b.append("蜥蜴AI 应用清单\n");
                b.append("导出时间 ").append(com.tyxy.agent.core.Clock.stamp()).append('\n');
                b.append("共 ").append(all.size()).append(" 个：用户装 ").append(user)
                        .append("，系统 ").append(all.size() - user).append("，已停用 ").append(off).append('\n');
                b.append("格式：包名 | 名称 | 版本 | 类型 | 状态\n\n");
                for (int i = 0; i < all.size(); i++) {
                    App a = all.get(i);
                    b.append(a.pkg).append(" | ").append(a.label).append(" | ").append(a.ver)
                            .append(" | ").append(a.sys ? "系统" : "用户装")
                            .append(" | ").append(a.enabled ? "启用" : "已停用").append('\n');
                }
                final String path = writeTxt("应用清单-" + com.tyxy.agent.core.Clock.tag() + ".txt", b.toString());
                runOnUiThread(new Runnable() {
                    public void run() {
                        try {
                            if (path.length() == 0) {
                                Toast.makeText(AppsActivity.this, "写清单失败，存不了文件", Toast.LENGTH_LONG).show();
                                return;
                            }
                            clip(path, "已导出 " + all.size() + " 个应用，路径已复制：" + path);
                        } catch (Throwable x) {
                        }
                    }
                });
            }
        }, "tyxy-appexport");
    }

    String writeTxt(String name, String body) {
        try {
            File d = new File("/sdcard/Download");
            if (!d.exists() || !d.canWrite()) {
                d = getExternalFilesDir(null);
                if (d == null) {
                    d = new File(getFilesDir(), "导出");
                } else {
                    d = new File(d, "导出");
                }
            }
            if (!d.exists()) {
                d.mkdirs();
            }
            File f = new File(d, name);
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(f);
                fo.write(body.getBytes("UTF-8"));
                return f.getAbsolutePath();
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return "";
        }
    }

    int userCount(List<App> list) {
        int n = 0;
        for (int i = 0; i < list.size(); i++) {
            if (!list.get(i).sys) {
                n++;
            }
        }
        return n;
    }

    int offCount(List<App> list) {
        int n = 0;
        for (int i = 0; i < list.size(); i++) {
            if (!list.get(i).enabled) {
                n++;
            }
        }
        return n;
    }

    void fill() {
        if (chips != null) {
            fillChips();
        }
        if (body == null) {
            return;
        }
        gen++;
        final int g = gen;
        body.removeAllViews();
        holders.clear();
        moreTip = null;
        shown = 0;
        SNAP = null;
        if (ALL == null) {
            loadTip = Style.label(this, "正在读应用列表…读到多少先显示多少", 11.5f, Style.SUB);
            body.addView(loadTip, Style.lp(-1, -2, 0, Style.dp(this, 10), 0, 0));
            if (!loading) {
                loading = true;
                Pool.bg(new Runnable() {
                    public void run() {
                        final List<App> r = scan();
                        ui.post(new Runnable() {
                            public void run() {
                                try {
                                    loading = false;
                                    ALL = r;
                                    if (!isFinishing() && !isDestroyed()) {
                                        fill();
                                    }
                                } catch (Throwable t) {
                                }
                            }
                        });
                    }
                }, "tyxy-apps");
            }
            return;
        }
        final List<App> list = filter(ALL);
        String cnt = (key.length() > 0 ? "命中 " : "共 ") + list.size() + " 个应用";
        if (key.length() == 0) {
            int off = offCount(ALL);
            if (off > 0) {
                cnt = cnt + " · 已停用 " + off;
            }
        }
        TextView head = Style.label(this, cnt, 10.5f, Style.SUB);
        body.addView(head, Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
        if (com.tyxy.agent.core.Apps.limited(this)) {
            TextView warn = Style.label(this, com.tyxy.agent.core.Apps.describe(this), 10.5f, Style.SUB);
            body.addView(warn, Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
        }
        if (list.isEmpty()) {
            body.addView(Style.label(this, key.length() > 0 ? "没搜到，换个关键词试试。"
                    : (mode == 3 ? "没有已停用的应用。" : "一个都没列出来，切到「全部」看看。"), 11.5f, Style.SUB));
            return;
        }
        renderChunk(list, 1, g);
        loadIcons(list, g);
    }

    void renderChunk(final List<App> list, final int from, final int g) {
        if (g != gen || body == null) {
            return;
        }
        final int step = 12;
        int to = Math.min(list.size(), from + step);
        for (int i = from; i < to; i++) {
            final App a = list.get(i);
            body.addView(appCard(a), Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
        }
        if (to < list.size()) {
            ui.post(new Runnable() {
                public void run() {
                    try {
                        renderChunk(list, to, g);
                    } catch (Throwable t) {
                    }
                }
            });
        }
    }

    void loadIcons(final List<App> list, final int g) {
        Pool.bg(new Runnable() {
            public void run() {
                PackageManager pm = getPackageManager();
                for (int i = 0; i < list.size(); i++) {
                    if (g != gen) {
                        return;
                    }
                    final App a = list.get(i);
                    Drawable d = iconGet(a.pkg);
                    if (d == null) {
                        try {
                            d = pm.getApplicationIcon(a.pkg);
                        } catch (Throwable t) {
                            d = null;
                        }
                        if (d != null) {
                            iconPut(a.pkg, d);
                        }
                    }
                    if (d == null) {
                        continue;
                    }
                    final Drawable fd = d;
                    ui.post(new Runnable() {
                        public void run() {
                            try {
                                if (g != gen) {
                                    return;
                                }
                                ImageView iv = holders.get(a);
                                if (iv != null) {
                                    iv.setImageDrawable(fd);
                                    iv.setAlpha(a.enabled ? 1f : 0.45f);
                                }
                            } catch (Throwable t) {
                            }
                        }
                    });
                    try {
                        Thread.sleep(4);
                    } catch (Throwable t) {
                    }
                }
            }
        }, "tyxy-icons");
    }

    LinearLayout appCard(final App a) {
        LinearLayout c = Style.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(this);
        Drawable cached = iconGet(a.pkg);
        if (cached != null) {
            ic.setImageDrawable(cached);
        } else {
            ic.setBackground(Style.round(0xFF1B2A32, Style.dp(this, 9), 0, 0));
        }
        if (!a.enabled) {
            ic.setAlpha(0.45f);
        }
        holders.put(a, ic);
        head.addView(ic, new LinearLayout.LayoutParams(Style.dp(this, 34), Style.dp(this, 34)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Style.dp(this, 10), 0, 0, 0);
        TextView nm = Style.label(this, a.label, 13.5f, Style.TXT);
        nm.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(nm);
        String line2 = a.ver + " · " + a.sizeText;
        if (a.sys) {
            line2 = line2 + " · 系统";
        }
        if (!a.enabled) {
            line2 = line2 + " · 已停用";
        }
        col.addView(Style.label(this, line2, 10, a.enabled ? Style.SUB : 0xFFE0A848), Style.lp(-1, -2, 0, Style.dp(this, 2), 0, 0));
        col.addView(Style.label(this, a.pkg, 9.5f, 0xFF6E8A80), Style.lp(-1, -2, 0, Style.dp(this, 1), 0, 0));
        head.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(head);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView go = Style.button(this, "启动", true);
        Style.press(go);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    launch(a);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(go, Style.lpw(0, -2, 0, Style.dp(this, 10), Style.dp(this, 8), 0, 1f));
        TextView mn = Style.button(this, "菜单", false);
        Style.press(mn);
        mn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    appMenu(a);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(mn, Style.lpw(0, -2, 0, Style.dp(this, 10), Style.dp(this, 8), 0, 1f));
        TextView ai = Style.button(this, "发给 AI ▾", true);
        Style.press(ai);
        ai.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    sendToAi(a);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(ai, Style.lpw(0, -2, 0, Style.dp(this, 10), 0, 0, 1f));
        c.addView(row);
        c.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                try {
                    appMenu(a);
                } catch (Throwable x) {
                }
                return true;
            }
        });
        return c;
    }

    void launch(App a) {
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i == null) {
            Toast.makeText(this, "这个应用没有可启动的界面", Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "启动失败：" + t, Toast.LENGTH_SHORT).show();
        }
    }

    void appMenu(final App a) {
        final java.util.ArrayList<String> labels = new java.util.ArrayList<String>();
        final java.util.ArrayList<String> keys = new java.util.ArrayList<String>();
        labels.add("启动它");
        keys.add("launch");
        labels.add("应用信息（权限 · 存储 · 通知）");
        keys.add("info");
        labels.add("复制包名");
        keys.add("cp");
        labels.add("复制安装包路径");
        keys.add("cpapk");
        labels.add("复制启动命令");
        keys.add("cpact");
        labels.add("提取 APK（交给 AI 去提）");
        keys.add("extract");
        labels.add("强制停止（交给 AI）");
        keys.add("forcestop");
        if (a.enabled) {
            labels.add("停用（交给 AI，停完桌面图标会消失）");
            keys.add("disable");
        } else {
            labels.add("启用（交给 AI，让它回来）");
            keys.add("enable");
        }
        labels.add("卸载（交给 AI，会先问你）");
        keys.add("uninstall");
        labels.add("清除数据（交给 AI，会先问你）");
        keys.add("clear");
        labels.add("系统应用页（手动清数据 / 改权限）");
        keys.add("sys");
        labels.add("发给 AI（自己写要做什么）");
        keys.add("ai");
        sheet(a.label, labels.toArray(new String[0]), new int[]{}, new onPick() {
            public void pick(int w) {
                String k = keys.get(w);
                if ("launch".equals(k)) {
                    if (!a.enabled) {
                        Toast.makeText(AppsActivity.this, "它现在是停用状态，先「启用」再启动。", Toast.LENGTH_LONG).show();
                        return;
                    }
                    launch(a);
                } else if ("info".equals(k) || "sys".equals(k)) {
                    try {
                        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + a.pkg)));
                    } catch (Throwable t) {
                    }
                    if ("sys".equals(k)) {
                        Toast.makeText(AppsActivity.this, "要清数据就点「存储和缓存」→「清除数据」，清完登录状态一起没。", Toast.LENGTH_LONG).show();
                    }
                } else if ("cp".equals(k)) {
                    clip(a.pkg, "已复制 " + a.pkg);
                } else if ("cpapk".equals(k)) {
                    String pth = apkPath(a.pkg);
                    clip(pth, "已复制：" + pth);
                } else if ("cpact".equals(k)) {
                    String c2 = "<act pkg=\"" + a.pkg + "\"/>";
                    clip(c2, "已复制启动命令");
                } else if ("extract".equals(k)) {
                    sendTask(a, "extract");
                } else if ("forcestop".equals(k)) {
                    sendTask(a, "forcestop");
                } else if ("disable".equals(k)) {
                    sendTask(a, "disable");
                } else if ("enable".equals(k)) {
                    sendTask(a, "enable");
                } else if ("uninstall".equals(k)) {
                    sendTask(a, "uninstall");
                } else if ("clear".equals(k)) {
                    sendTask(a, "clear");
                } else {
                    sendToAi(a);
                }
            }
        });
    }

    void clip(String text, String tip) {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("tyxy", text));
            Toast.makeText(this, tip, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
        }
    }

    void gotoAppDetail(final App a, String hint) {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
            Toast.makeText(AppsActivity.this, hint, Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(AppsActivity.this, "打不开系统应用页：" + t, Toast.LENGTH_LONG).show();
        }
    }



    int splitCount(String pkg) {
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
            return ai.splitSourceDirs == null ? 0 : ai.splitSourceDirs.length;
        } catch (Throwable t) {
            return 0;
        }
    }

    String apkPath(String pkg) {
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
            String p = ai.sourceDir;
            return p == null ? "" : p;
        } catch (Throwable t) {
            return "";
        }
    }

    String appCtx(App a) {
        StringBuilder b = new StringBuilder();
        String apk = apkPath(a.pkg);
        boolean launchable = false;
        try {
            launchable = getPackageManager().getLaunchIntentForPackage(a.pkg) != null;
        } catch (Throwable t) {
        }
        int dbg = 0;
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(a.pkg, 0);
            dbg = (ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 ? 1 : 0;
        } catch (Throwable t) {
        }
        b.append("app pkg=").append(a.pkg);
        b.append(" name=").append(a.label.replace(' ', '_'));
        b.append(" ver=").append(a.ver);
        b.append(" sys=").append(a.sys ? 1 : 0);
        b.append(" launch=").append(launchable ? 1 : 0);
        b.append(" debug=").append(dbg);
        b.append(" size=").append(a.size);
        if (apk.length() > 0) {
            b.append(" apk=").append(apk);
        }
        int sp = splitCount(a.pkg);
        if (sp > 0) {
            b.append(" splits=").append(sp);
        }
        b.append("\n");
        return b.toString();
    }

    String taskLine(App a, String key) {
        if ("extract".equals(key)) {
            return "task=extract-apk : run <exec>pm path " + a.pkg + "</exec> (it may print base + split lines),"
                    + " copy every line to /sdcard/Download/" + a.pkg + (splitCount(a.pkg) > 0 ? "-<n>" : "")
                    + ".apk, run ls -l on them, report each final path and size."
                    + " Do not install anything, do not open the app, extract only what this pkg has.";
        }
        if ("forcestop".equals(key)) {
            return "task=forcestop : <pm do=\"forcestop\" pkg=\"" + a.pkg + "\"/> then <exec>pidof " + a.pkg
                    + "</exec> to prove it is gone. Report the channel used (via=).";
        }
        if ("disable".equals(key)) {
            return "task=disable : <pm do=\"disable\" pkg=\"" + a.pkg + "\"/>. If it is refused, say which channel is missing.";
        }
        if ("enable".equals(key)) {
            return "task=enable : <pm do=\"enable\" pkg=\"" + a.pkg + "\"/> and confirm with <exec>pm list packages -d</exec>.";
        }
        if ("uninstall".equals(key)) {
            return "task=uninstall : first ask me to confirm, then <pm do=\"uninstall\" pkg=\"" + a.pkg
                    + "\"/>; if it is a system app, say so and stop.";
        }
        if ("clear".equals(key)) {
            return "task=clear-data : <pm do=\"clear\" pkg=\"" + a.pkg + "\"/>; warn me that login state dies, then report exit code.";
        }
        if ("open".equals(key)) {
            return "task=open : <act pkg=\"" + a.pkg + "\"/> then <waitfor app=\"" + a.pkg
                    + "\" timeout=\"8000\"/>, describe the first screen and wait for my next instruction.";
        }
        return "task=inspect : check version, permissions, running state and what can be done with it."
                + " Change nothing yet.";
    }

    void sendTask(final App a, String key) {
        Intent i = new Intent(AppsActivity.this, MainActivity.class);
        i.putExtra("appinfo", appCtx(a) + taskLine(a, key) + "\n");
        i.putExtra("appname", a.label);
        i.putExtra("apppkg", a.pkg);
        i.putExtra("apptask", key);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }

    void sendToAi(final App a) {
        String[] items = new String[]{
                "看状态（什么都不动）",
                "打开它",
                "强制停止",
                "停用",
                "启用",
                "卸载（会先问你）",
                "清数据（会先问你）",
                "提取 APK（AI 去提，落到 Download）",
                "自己写指令"
        };
        final String[] keys = new String[]{"inspect", "open", "forcestop", "disable", "enable",
                "uninstall", "clear", "extract", ""};
        sheet("发给 AI · " + a.label, items, new int[]{}, new onPick() {
            public void pick(int w) {
                if (keys[w].length() > 0) {
                    sendTask(a, keys[w]);
                } else {
                    askCustom(a);
                }
            }
        });
    }

    void askCustom(final App a) {
        final EditText ed = new EditText(this);
        ed.setHint("例：extract-apk / 停用它 / 改包名 / 看它申请了哪些权限");
        ed.setTextSize(13);
        ed.setTextColor(0xFFE7F5EF);
        ed.setHintTextColor(0xFF6E8A80);
        ed.setMinLines(2);
        ed.setPadding(Style.dp(this, 12), Style.dp(this, 9), Style.dp(this, 12), Style.dp(this, 9));
        ed.setBackground(Style.round(0xFF101A1F, Style.dp(this, 12), Style.dp(this, 1), 0x33FFFFFF));
        new AlertDialog.Builder(this)
                .setTitle("要 AI 做什么 · " + a.label)
                .setView(ed)
                .setPositiveButton("下一步：选对话", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            String t = ed.getText().toString().trim();
                            if (t.length() == 0) {
                                t = "inspect : report state and what can be done. Change nothing yet.";
                            }
                            Intent i = new Intent(AppsActivity.this, MainActivity.class);
                            i.putExtra("appinfo", appCtx(a) + "task: " + t + "\n");
                            i.putExtra("appname", a.label);
                            i.putExtra("apppkg", a.pkg);
                            i.putExtra("apptask", "custom");
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            startActivity(i);
                            finish();
                        } catch (Throwable x) {
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    interface onPick {
        void pick(int w);
    }

    void sheet(String title, String[] items, int[] danger, final onPick cb) {
        final Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF101A1F);
        g.setCornerRadii(new float[]{Style.dp(this, 18), Style.dp(this, 18), Style.dp(this, 18), Style.dp(this, 18), 0, 0, 0, 0});
        root.setBackground(g);
        TextView t = Style.label(this, title, 13, Style.TXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(Style.dp(this, 16), Style.dp(this, 14), Style.dp(this, 16), Style.dp(this, 8));
        root.addView(t);
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean bad = false;
            for (int k = 0; k < danger.length; k++) {
                if (danger[k] == i) {
                    bad = true;
                }
            }
            TextView it = Style.label(this, items[i], 12.5f, bad ? 0xFFE0736B : 0xFFDDEBE4);
            it.setPadding(Style.dp(this, 16), Style.dp(this, 12), Style.dp(this, 16), Style.dp(this, 12));
            Style.press(it);
            it.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        d.dismiss();
                        cb.pick(idx);
                    } catch (Throwable x) {
                    }
                }
            });
            root.addView(it, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView cancel = Style.label(this, "取消", 12.5f, Style.SUB);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, Style.dp(this, 12), 0, Style.dp(this, 14));
        Style.press(cancel);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    d.dismiss();
                } catch (Throwable x) {
                }
            }
        });
        root.addView(cancel, new LinearLayout.LayoutParams(-1, -2));
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wp = w.getAttributes();
            wp.dimAmount = 0.5f;
            w.setAttributes(wp);
        }
        d.show();
    }

    void confirm(String title, String msg, final Runnable ok) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            ok.run();
                        } catch (Throwable x) {
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void reload() {
        ALL = null;
        fill();
    }

    List<App> scan() {
        List<App> out = new ArrayList<App>();
        scanning = true;
        try {
            PackageManager pm = getPackageManager();
            List<PackageInfo> all = com.tyxy.agent.core.Apps.packages(this);
            final int total = all.size();
            final int step = 16;
            for (int i = 0; i < all.size(); i++) {
                PackageInfo pi = all.get(i);
                ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) {
                    continue;
                }
                if (pi.packageName.equals(getPackageName())) {
                    continue;
                }
                App a = new App();
                a.pkg = pi.packageName;
                a.sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                a.enabled = ai.enabled;
                a.firstAt = pi.firstInstallTime;
                a.lastAt = pi.lastUpdateTime;
                a.ver = pi.versionName == null ? String.valueOf(pi.versionCode) : pi.versionName;
                try {
                    a.label = String.valueOf(pm.getApplicationLabel(ai));
                } catch (Throwable t) {
                    a.label = pi.packageName;
                }
                try {
                    a.size = new File(ai.sourceDir == null ? "" : ai.sourceDir).length();
                } catch (Throwable t) {
                    a.size = 0;
                }
                a.sizeText = a.size > 0 ? com.tyxy.agent.core.Size.human(a.size) : "—";
                out.add(a);
                if (out.size() % step == 0 || i + 1 == total) {
                    final List<App> snap = new ArrayList<App>(out);
                    final int done = out.size();
                    ui.post(new Runnable() {
                        public void run() {
                            try {
                                if (loadTip != null) {
                                    loadTip.setText("已读 " + done + "/" + total + " 个…");
                                }
                                appendBatch(snap);
                            } catch (Throwable t) {
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
        }
        scanning = false;
        return out;
    }

    void appendBatch(final List<App> snap) {
        if (body == null || isFinishing() || ALL != null || snap == null) {
            return;
        }
        SNAP = snap;
        boolean first = shown == 0;
        List<App> list;
        try {
            list = filter(snap);
        } catch (Throwable t) {
            return;
        }
        if (first) {
            body.removeAllViews();
            holders.clear();
            TextView head = Style.label(this, "正在读应用…先显示读到的这些，剩下的接着读", 10.5f, Style.SUB);
            body.addView(head, Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
        }
        int prev = shown;
        for (int i = prev; i < list.size(); i++) {
            body.addView(appCard(list.get(i)), Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
        }
        shown = list.size();
        if (moreTip == null) {
            moreTip = Style.label(this, "", 10.5f, Style.SUB);
            body.addView(moreTip, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, Style.dp(this, 10)));
        }
        moreTip.setText("已读到 " + snap.size() + " 个，显示 " + shown + " 个，还在继续读…");
        if (list.size() > prev) {
            loadIcons(list.subList(prev, list.size()), gen);
        }
    }

    List<App> filter(List<App> src) {
        List<App> out = new ArrayList<App>();
        String k = key.toLowerCase(java.util.Locale.US);
        for (int i = 0; i < src.size(); i++) {
            App a = src.get(i);
            if (mode == 1 && a.sys) {
                continue;
            }
            if (mode == 2 && !a.sys) {
                continue;
            }
            if (mode == 3 && a.enabled) {
                continue;
            }
            if (k.length() > 0 && !a.label.toLowerCase(java.util.Locale.US).contains(k) && !a.pkg.toLowerCase(java.util.Locale.US).contains(k)) {
                continue;
            }
            out.add(a);
        }
        if (sortMode == 1) {
            Collections.sort(out, new Comparator<App>() {
                public int compare(App x, App y) {
                    return x.size > y.size ? -1 : (x.size < y.size ? 1 : 0);
                }
            });
        } else if (sortMode == 2) {
            Collections.sort(out, new Comparator<App>() {
                public int compare(App x, App y) {
                    return x.lastAt > y.lastAt ? -1 : (x.lastAt < y.lastAt ? 1 : 0);
                }
            });
        } else {
            Collections.sort(out, new Comparator<App>() {
                public int compare(App x, App y) {
                    return x.label.compareToIgnoreCase(y.label);
                }
            });
        }
        return out;
    }

    public void onBackPressed() {
        finish();
    }

    protected void onDestroy() {
        try {
            ALL = null;
        } catch (Throwable t) {
        }
        super.onDestroy();
    }
}
