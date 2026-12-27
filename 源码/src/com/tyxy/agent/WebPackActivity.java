package com.tyxy.agent;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.tyxy.agent.core.Installer;
import com.tyxy.agent.core.WebPack;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.Comparator;

public class WebPackActivity extends Activity {

    private static final int REQ_DIR = 101;
    private static final int REQ_ICON = 102;
    private static final int REQ_KS = 103;
    private static final int REQ_SPLASH = 104;
    private static final int REQ_BG = 105;
    private static final int REQ_BGM = 106;
    private static final int REQ_INSTALL_AUTH = 107;

    private static final int[] ICON_COLORS = {
            0xFF3DDC97, 0xFF4C8DFF, 0xFFA06BFF, 0xFFFF8A4C
    };

    private EditText nameEdit, pkgEdit, vcEdit, vnEdit, entryEdit, urlEdit, ksPassEdit, ksAliasEdit;
    private TextView dirPath;
    private TextView ksPathView;
    private TextView splashView, bgView, bgmView;
    private TextView status;
    private LinearLayout iconRow;
    private LinearLayout productList;
    private TextView packBtn;

    private String sourceDir = "";
    private int iconChoice = 0;
    private File importedIcon;
    private File importedKs;
    private File importedSplash;
    private File importedBg;
    private File importedBgm;
    private File pendingInstall;
    private TextView titleBtn, dataBtn, dlBtn, urlBarBtn, lockBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Style.page(this);
        setContentView(root);
        try {
            root.addView(Style.topBar(this, "网页应用打包", new Runnable() {
                @Override
                public void run() {
                    try {
                        finish();
                    } catch (Throwable x) {
                    }
                }
            }));

            ScrollView scroll = new ScrollView(this);
            root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(Style.dp(this, 14), Style.dp(this, 12), Style.dp(this, 14), Style.dp(this, 24));
            scroll.addView(body);

            LinearLayout card = Style.card(this);
            body.addView(card);

            card.addView(Style.label(this, "网页目录", 13f, Style.TXT));
            LinearLayout dirRow = new LinearLayout(this);
            dirRow.setOrientation(LinearLayout.HORIZONTAL);
            dirRow.setGravity(Gravity.CENTER_VERTICAL);
            dirRow.setPadding(0, Style.dp(this, 8), 0, 0);
            TextView pickDir = Style.button(this, "选择目录", false);
            pickDir.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                        i.putExtra("pick", "dir");
                        startActivityForResult(i, REQ_DIR);
                    } catch (Throwable x) {
                    }
                }
            });
            dirPath = Style.label(this, "未选择（需含 index.html 的整个 HTML 工程目录）", 12f, Style.SUB);
            dirPath.setSingleLine(false);
            dirRow.addView(pickDir, Style.lpw(-2, -2, 0, 0, 10, 0, 0f));
            dirRow.addView(dirPath, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));
            card.addView(dirRow);

            card.addView(Style.label(this, "远程网址（与本地目录二选一，留空则用本地目录）", 13f, Style.TXT));
            urlEdit = edit(card, "https://", "");

            nameEdit = edit(card, "应用名", "WebApp");
            pkgEdit = edit(card, "包名", "com.tyxy.webapp.app");
            LinearLayout verRow = new LinearLayout(this);
            verRow.setOrientation(LinearLayout.HORIZONTAL);
            vcEdit = edit(verRow, "版本码", "1");
            vnEdit = edit(verRow, "版本名", "1.0");
            card.addView(verRow, Style.lpw(-1, -2, 0, 8, 0, 0, 0f));
            entryEdit = edit(card, "首页", "index.html");

            card.addView(Style.label(this, "图标", 13f, Style.TXT));
            iconRow = new LinearLayout(this);
            iconRow.setOrientation(LinearLayout.HORIZONTAL);
            iconRow.setPadding(0, Style.dp(this, 8), 0, 0);
            refreshIcons();
            card.addView(iconRow);
            TextView importIcon = Style.button(this, "导入图片", false);
            importIcon.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                        i.putExtra("pick", "file");
                        i.putExtra("filter", "png,jpg,jpeg,webp");
                        startActivityForResult(i, REQ_ICON);
                    } catch (Throwable x) {
                    }
                }
            });
            card.addView(importIcon, Style.lpw(-2, -2, 0, 10, 0, 0, 0f));

            LinearLayout optRow = new LinearLayout(this);
            optRow.setOrientation(LinearLayout.HORIZONTAL);
            optRow.setPadding(0, Style.dp(this, 12), 0, 0);
            titleBtn = toggleBtn("标题栏", true);
            dataBtn = toggleBtn("数据持久化", true);
            dlBtn = toggleBtn("允许下载", true);
            urlBarBtn = toggleBtn("地址栏", true);
            lockBtn = toggleBtn("锁定域名", false);
            for (TextView t : new TextView[]{titleBtn, dataBtn, dlBtn, urlBarBtn, lockBtn}) {
                optRow.addView(t, Style.lpw(-2, -2, 0, 0, 8, 0, 0f));
            }
            card.addView(optRow);

            card.addView(Style.label(this, "签名库（可选，留空则运行时生成自签密钥）", 13f, Style.TXT));
            LinearLayout ksRow = new LinearLayout(this);
            ksRow.setOrientation(LinearLayout.HORIZONTAL);
            ksRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView pickKs = Style.button(this, "选择签名库", false);
            pickKs.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                        i.putExtra("pick", "file");
                        i.putExtra("filter", "p12,pfx,jks,bks,keystore");
                        startActivityForResult(i, REQ_KS);
                    } catch (Throwable x) {
                    }
                }
            });
            ksPathView = Style.label(this, "未选择", 12f, Style.SUB);
            ksPathView.setSingleLine(false);
            ksRow.addView(pickKs, Style.lpw(-2, -2, 0, 0, 10, 0, 0f));
            ksRow.addView(ksPathView, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));
            card.addView(ksRow);
            ksPassEdit = edit(card, "库密码（可空）", "");
            ksAliasEdit = edit(card, "别名（可空，取首个密钥）", "");

            card.addView(Style.label(this, "启动图 / 背景 / 背景音乐（均可空）", 13f, Style.TXT));
            splashView = materialRow(card, "启动图", REQ_SPLASH, "png,jpg,jpeg,webp");
            bgView = materialRow(card, "背景(图/网页)", REQ_BG, "png,jpg,jpeg,webp,html");
            bgmView = materialRow(card, "背景音乐", REQ_BGM, "mp3,m4a,ogg");

            packBtn = Style.button(this, "开始打包", true);
            packBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        startPack();
                    } catch (Throwable x) {
                    }
                }
            });
            card.addView(packBtn, Style.lpw(-1, -2, 0, 16, 0, 0, 0f));

            status = Style.label(this, "", 12f, Style.SUB);
            card.addView(status, Style.lpw(-1, -2, 0, 10, 0, 0, 0f));

            body.addView(Style.label(this, "已打包产物", 13f, Style.TXT));
            productList = new LinearLayout(this);
            productList.setOrientation(LinearLayout.VERTICAL);
            body.addView(productList, Style.lpw(-1, -2, 0, 10, 0, 0, 0f));
            refreshProducts();
        } catch (Throwable t) {
            TextView err = Style.label(this, "页面初始化失败：" + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " " + t.getMessage()), 13f, 0xFFFF8A4C);
            err.setPadding(Style.dp(this, 16), Style.dp(this, 24), Style.dp(this, 16), 0);
            root.addView(err);
        }
    }

    private TextView materialRow(LinearLayout parent, String title, final int req, final String filter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView btn = Style.button(this, title, false);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                    i.putExtra("pick", "file");
                    i.putExtra("filter", filter);
                    startActivityForResult(i, req);
                } catch (Throwable x) {
                }
            }
        });
        TextView view = Style.label(this, "未选择", 12f, Style.SUB);
        view.setSingleLine(false);
        row.addView(btn, Style.lpw(-2, -2, 0, 0, 10, 0, 0f));
        row.addView(view, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));
        parent.addView(row, Style.lpw(-1, -2, 0, 8, 0, 0, 0f));
        return view;
    }

    private EditText edit(LinearLayout parent, String label, String hint) {
        parent.addView(Style.label(this, label, 13f, Style.TXT));
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(13);
        e.setBackgroundColor(Style.BG2);
        e.setTextColor(Style.TXT);
        parent.addView(e, Style.lpw(-1, -2, 0, 8, 0, 0, 0f));
        return e;
    }

    private TextView toggleBtn(String label, boolean on) {
        TextView b = Style.button(this, label + "：" + (on ? "开" : "关"), false);
        b.setTag(on);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    boolean now = !(Boolean) b.getTag();
                    b.setTag(now);
                    b.setText(label + "：" + (now ? "开" : "关"));
                } catch (Throwable x) {
                }
            }
        });
        return b;
    }

    private void refreshIcons() {
        iconRow.removeAllViews();
        char ch = firstChar(nameEdit.getText().toString());
        for (int i = 0; i < ICON_COLORS.length; i++) {
            final int color = ICON_COLORS[i];
            final int idx = i;
            ImageView iv = new ImageView(this);
            int size = Style.dp(this, 52);
            if (size <= 0) size = 104;
            Bitmap bp = null;
            try {
                bp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            } catch (Throwable ignored) {
                bp = null;
            }
            if (bp == null) continue;
            Canvas c = new Canvas(bp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(color);
            c.drawRoundRect(new RectF(0, 0, size, size), 14, 14, p);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextSize(26);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(ch), size / 2f, size / 2f - (tp.descent() + tp.ascent()) / 2, tp);
            iv.setImageBitmap(bp);
            iv.setPadding(Style.dp(this, 3), Style.dp(this, 3), Style.dp(this, 3), Style.dp(this, 3));
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setCornerRadius(Style.dp(this, 16));
            gd.setStroke(Style.dp(this, 2), iconChoice == idx ? Style.ACC : Color.TRANSPARENT);
            iv.setBackground(gd);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        iconChoice = idx;
                        importedIcon = null;
                        refreshIcons();
                    } catch (Throwable x) {
                    }
                }
            });
            iconRow.addView(iv, Style.lpw(-2, -2, 0, 0, 10, 0, 0f));
        }
    }

    private char firstChar(String s) {
        if (s == null) return 'W';
        s = s.trim();
        if (s.length() == 0) return 'W';
        return s.charAt(0);
    }

    private void startPack() {
        String url = urlEdit.getText().toString().trim();
        if (sourceDir.length() == 0 && url.length() == 0) {
            toast("本地目录与远程网址至少填一个");
            return;
        }
        WebPack.Opts o = new WebPack.Opts();
        o.sourceDir = sourceDir;
        o.webUrl = url;
        o.label = nameEdit.getText().toString();
        o.pkg = pkgEdit.getText().toString();
        o.vn = vnEdit.getText().toString();
        o.entry = entryEdit.getText().toString();
        o.icon = resolveIcon(o.label);
        o.showTitle = (Boolean) titleBtn.getTag();
        o.saveData = (Boolean) dataBtn.getTag();
        o.dlAllowed = (Boolean) dlBtn.getTag();
        o.urlBar = (Boolean) urlBarBtn.getTag();
        o.lockHost = (Boolean) lockBtn.getTag();
        if (importedKs != null && importedKs.isFile()) {
            o.ksPath = importedKs.getAbsolutePath();
            o.ksPass = ksPassEdit.getText().toString();
            o.ksAlias = ksAliasEdit.getText().toString();
        }
        if (importedSplash != null && importedSplash.isFile()) o.splashPath = importedSplash.getAbsolutePath();
        if (importedBg != null && importedBg.isFile()) o.bgPath = importedBg.getAbsolutePath();
        if (importedBgm != null && importedBgm.isFile()) o.bgmPath = importedBgm.getAbsolutePath();
        String vcs = vcEdit.getText().toString().trim();
        try {
            o.vc = Integer.parseInt(vcs);
        } catch (Throwable t) {
            o.vc = 1;
        }

        packBtn.setEnabled(false);
        status.setText("正在打包…");
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            @Override
            public void run() {
                try {
                    final String path = WebPack.pack(WebPackActivity.this, o);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                packBtn.setEnabled(true);
                                status.setText("打包完成：" + path);
                                refreshProducts();
                            } catch (Throwable x) {
                            }
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                packBtn.setEnabled(true);
                                status.setText("打包失败：" + (t.getMessage() == null ? t : t.getMessage()));
                            } catch (Throwable x) {
                            }
                        }
                    });
                }
            }
        }, "tyxy-webpack");
    }

    private String resolveIcon(String name) {
        if (importedIcon != null && importedIcon.isFile()) {
            return importedIcon.getAbsolutePath();
        }
        File dir = new File(getFilesDir(), "webpack/icons");
        dir.mkdirs();
        File f = new File(dir, "choice_" + iconChoice + ".png");
        int size = 192;
        Bitmap bp = null;
        FileOutputStream out = null;
        try {
            bp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(ICON_COLORS[iconChoice]);
            c.drawRoundRect(new RectF(0, 0, size, size), 36, 36, p);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextSize(96);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(firstChar(name)), size / 2f, size / 2f - (tp.descent() + tp.ascent()) / 2, tp);
            out = new FileOutputStream(f);
            bp.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.flush();
            return f.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable x) { }
            }
            if (bp != null) {
                bp.recycle();
            }
        }
    }

    private void refreshProducts() {
        productList.removeAllViews();
        File ext = getExternalFilesDir(null);
        File base = ext != null ? ext : getFilesDir();
        File dir = new File(base, "WebApp");
        File[] fs = dir.listFiles();
        if (fs == null || fs.length == 0) {
            productList.addView(Style.label(this, "还没有产物", 12f, Style.SUB));
            return;
        }
        Arrays.sort(fs, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (File f : fs) {
            if (!f.getName().toLowerCase(java.util.Locale.US).endsWith(".apk")) continue;
            LinearLayout row = Style.card(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView info = Style.label(this, f.getName() + "\n" + sizeText(f.length()), 12.5f, Style.TXT);
            info.setSingleLine(false);
            TextView install = Style.button(this, "安装", true);
            install.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        installApk(f);
                    } catch (Throwable x) {
                    }
                }
            });
            TextView del = Style.button(this, "删除", false);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        f.delete();
                        refreshProducts();
                    } catch (Throwable x) {
                    }
                }
            });
            row.addView(info, Style.lpw(-1, -2, 0, 0, 10, 0, 1f));
            row.addView(install, Style.lpw(-2, -2, 0, 0, 8, 0, 0f));
            row.addView(del, Style.lpw(-2, -2, 0, 0, 0, 0, 0f));
            productList.addView(row, Style.lpw(-1, -2, 0, 0, 0, 10, 0f));
        }
    }

    private void installApk(File f) {
        if (f == null || !f.isFile()) {
            toast("安装包不存在或已被删除");
            return;
        }
        if (!Installer.canInstall(this)) {
            pendingInstall = f;
            try {
                startActivityForResult(Installer.authIntent(this), REQ_INSTALL_AUTH);
                toast("请先允许本应用安装未知应用，返回后自动继续安装");
            } catch (Throwable t) {
                pendingInstall = null;
                toast("当前系统无法打开安装授权页，请在系统设置中允许本应用安装未知应用后重试");
            }
            return;
        }
        launchInstaller(f);
    }

    private void launchInstaller(File f) {
        try {
            startActivity(Installer.viewIntent(f));
        } catch (Throwable t) {
            toast("没有可打开的安装器：" + t.getClass().getSimpleName());
        }
    }

    private String sizeText(long len) {
        if (len < 1024) return len + " B";
        if (len < 1024 * 1024) return String.format("%.1f KB", len / 1024f);
        return String.format("%.2f MB", len / (1024f * 1024f));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstall != null && (android.os.Build.VERSION.SDK_INT < 26
                || getPackageManager().canRequestPackageInstalls())) {
            File f = pendingInstall;
            pendingInstall = null;
            launchInstaller(f);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_INSTALL_AUTH) {
            File f = pendingInstall;
            pendingInstall = null;
            if (f == null) return;
            if (android.os.Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                launchInstaller(f);
            } else {
                toast("仍未授权，安装已取消");
            }
            return;
        }
        if (res != RESULT_OK || data == null) return;
        String path = data.getStringExtra("path");
        if (path == null) return;
        if (req == REQ_DIR) {
            sourceDir = path;
            dirPath.setText(path);
            return;
        }
        if (req == REQ_ICON) {
            FileInputStream in = null;
            FileOutputStream out = null;
            try {
                File src = new File(path);
                File dir = new File(getFilesDir(), "webpack/icons");
                dir.mkdirs();
                File dst = new File(dir, "import.png");
                in = new FileInputStream(src);
                out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                importedIcon = dst;
                iconChoice = -1;
                toast("图标已导入");
            } catch (Throwable t) {
                toast("图标导入失败：" + t);
            } finally {
                if (out != null) {
                    try { out.close(); } catch (Throwable x) { }
                }
                if (in != null) {
                    try { in.close(); } catch (Throwable x) { }
                }
            }
            return;
        }
        if (req == REQ_KS) {
            File src = new File(path);
            if (src.isFile()) {
                importedKs = src;
                ksPathView.setText(path);
                toast("签名库已选择");
            } else {
                toast("所选文件不可用");
            }
            return;
        }
        if (req == REQ_SPLASH) {
            File src = new File(path);
            if (src.isFile()) { importedSplash = src; splashView.setText(path); toast("启动图已选择"); }
            else toast("所选文件不可用");
            return;
        }
        if (req == REQ_BG) {
            File src = new File(path);
            if (src.isFile()) { importedBg = src; bgView.setText(path); toast("背景已选择"); }
            else toast("所选文件不可用");
            return;
        }
        if (req == REQ_BGM) {
            File src = new File(path);
            if (src.isFile()) { importedBgm = src; bgmView.setText(path); toast("背景音乐已选择"); }
            else toast("所选文件不可用");
        }
    }
}
