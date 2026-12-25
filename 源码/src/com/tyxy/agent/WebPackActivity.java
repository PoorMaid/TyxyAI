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

import com.tyxy.agent.core.WebPack;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class WebPackActivity extends Activity {

    private static final int REQ_DIR = 101;
    private static final int REQ_ICON = 102;

    private static final int[] ICON_COLORS = {
            0xFF3DDC97, 0xFF4C8DFF, 0xFFA06BFF, 0xFFFF8A4C
    };

    private EditText nameEdit, pkgEdit, vcEdit, vnEdit, entryEdit;
    private TextView dirPath;
    private TextView status;
    private LinearLayout iconRow;
    private LinearLayout productList;
    private TextView packBtn;

    private String sourceDir = "";
    private int iconChoice = 0;
    private File importedIcon;
    private TextView titleBtn, dataBtn, dlBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Style.page(this);
        root.addView(Style.topBar(this, "网页应用打包", new Runnable() {
            @Override
            public void run() {
                finish();
            }
        }));

        ScrollView scroll = new ScrollView(this);
        root.addView(scroll, Style.lpw(-1, -1, 0, 0, 0, 0, 1f));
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
                Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                i.putExtra("pick", "dir");
                startActivityForResult(i, REQ_DIR);
            }
        });
        dirPath = Style.label(this, "未选择（需含 index.html 的整个 HTML 工程目录）", 12f, Style.SUB);
        dirPath.setSingleLine(false);
        dirRow.addView(pickDir, Style.lpw(-2, -2, 0, 0, 10, 0, 0f));
        dirRow.addView(dirPath, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));
        card.addView(dirRow);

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
                Intent i = new Intent(WebPackActivity.this, FileManActivity.class);
                i.putExtra("pick", "file");
                i.putExtra("filter", "png,jpg,jpeg,webp");
                startActivityForResult(i, REQ_ICON);
            }
        });
        card.addView(importIcon, Style.lpw(-2, -2, 0, 10, 0, 0, 0f));

        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setPadding(0, Style.dp(this, 12), 0, 0);
        titleBtn = toggleBtn("标题栏", true);
        dataBtn = toggleBtn("数据持久化", true);
        dlBtn = toggleBtn("允许下载", true);
        for (TextView t : new TextView[]{titleBtn, dataBtn, dlBtn}) {
            optRow.addView(t, Style.lpw(-2, -2, 0, 0, 8, 0, 0f));
        }
        card.addView(optRow);

        packBtn = Style.button(this, "开始打包", true);
        packBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startPack();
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
                boolean now = !(Boolean) b.getTag();
                b.setTag(now);
                b.setText(label + "：" + (now ? "开" : "关"));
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
            Bitmap bp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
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
                    iconChoice = idx;
                    importedIcon = null;
                    refreshIcons();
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
        if (sourceDir.length() == 0) {
            toast("先选择网页目录");
            return;
        }
        WebPack.Opts o = new WebPack.Opts();
        o.sourceDir = sourceDir;
        o.label = nameEdit.getText().toString();
        o.pkg = pkgEdit.getText().toString();
        o.vn = vnEdit.getText().toString();
        o.entry = entryEdit.getText().toString();
        o.icon = resolveIcon(o.label);
        o.showTitle = (Boolean) titleBtn.getTag();
        o.saveData = (Boolean) dataBtn.getTag();
        o.dlAllowed = (Boolean) dlBtn.getTag();
        String vcs = vcEdit.getText().toString().trim();
        try {
            o.vc = Integer.parseInt(vcs);
        } catch (Throwable t) {
            o.vc = 1;
        }

        packBtn.setEnabled(false);
        status.setText("正在打包…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String path = WebPack.pack(WebPackActivity.this, o);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            packBtn.setEnabled(true);
                            status.setText("打包完成：" + path);
                            refreshProducts();
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            packBtn.setEnabled(true);
                            status.setText("打包失败：" + (t.getMessage() == null ? t : t.getMessage()));
                        }
                    });
                }
            }
        }).start();
    }

    private String resolveIcon(String name) {
        if (importedIcon != null && importedIcon.isFile()) {
            return importedIcon.getAbsolutePath();
        }
        try {
            File dir = new File(getFilesDir(), "webpack/icons");
            dir.mkdirs();
            File f = new File(dir, "choice_" + iconChoice + ".png");
            int size = 192;
            Bitmap bp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(ICON_COLORS[iconChoice]);
            c.drawRoundRect(new RectF(0, 0, size, size), 36, 36, p);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextSize(96);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf(firstChar(name)), size / 2f, size / 2f - (tp.descent() + tp.ascent()) / 2, tp);
            FileOutputStream out = new FileOutputStream(f);
            bp.compress(Bitmap.CompressFormat.PNG, 100, out);
            out.close();
            return f.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        }
    }

    private void refreshProducts() {
        productList.removeAllViews();
        File dir = new File(getExternalFilesDir(null), "WebApp");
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
            if (!f.getName().toLowerCase().endsWith(".apk")) continue;
            LinearLayout row = Style.card(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView info = Style.label(this, f.getName() + "\n" + sizeText(f.length()), 12.5f, Style.TXT);
            info.setSingleLine(false);
            TextView install = Style.button(this, "安装", true);
            install.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    installApk(f);
                }
            });
            TextView del = Style.button(this, "删除", false);
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    f.delete();
                    refreshProducts();
                }
            });
            row.addView(info, Style.lpw(-1, -2, 0, 0, 10, 0, 1f));
            row.addView(install, Style.lpw(-2, -2, 0, 0, 8, 0, 0f));
            row.addView(del, Style.lpw(-2, -2, 0, 0, 0, 0, 0f));
            productList.addView(row, Style.lpw(-1, -2, 0, 0, 0, 10, 0f));
        }
    }

    private void installApk(File f) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(FileProv.uriOf(f.getAbsolutePath()), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toast("没有安装器可打开：" + t);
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
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        String path = data.getStringExtra("path");
        if (path == null) return;
        if (req == REQ_DIR) {
            sourceDir = path;
            dirPath.setText(path);
            return;
        }
        if (req == REQ_ICON) {
            try {
                File src = new File(path);
                File dir = new File(getFilesDir(), "webpack/icons");
                dir.mkdirs();
                File dst = new File(dir, "import.png");
                FileInputStream in = new FileInputStream(src);
                FileOutputStream out = new FileOutputStream(dst);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.close();
                in.close();
                importedIcon = dst;
                iconChoice = -1;
                toast("图标已导入");
            } catch (Throwable t) {
                toast("图标导入失败：" + t);
            }
        }
    }
}
