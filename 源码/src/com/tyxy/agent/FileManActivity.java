package com.tyxy.agent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import com.tyxy.agent.core.Busy;
import com.tyxy.agent.core.Fails;
import com.tyxy.agent.core.Installer;

public class FileManActivity extends Activity {

    static final class Item {
        File f;
        boolean dir;
        Item(File f, boolean dir) { this.f = f; this.dir = dir; }
    }

    static final int SORT_NAME_ASC = 0;
    static final int SORT_NAME_DESC = 1;
    static final int SORT_TIME_DESC = 2;
    static final int SORT_TIME_ASC = 3;
    static final int SORT_SIZE_DESC = 4;
    static final int SORT_SIZE_ASC = 5;
    static final String[] SORT_NAMES = {"名称 A→Z", "名称 Z→A", "时间 新→旧", "时间 旧→新", "大小 大→小", "大小 小→大"};
    static final String[] SORT_SHORT = {"名称↓", "名称↑", "新→旧", "旧→新", "大→小", "小→大"};

    String cur;
    String key = "";
    final ArrayList<String> favs = new ArrayList<String>();
    final ArrayList<String> safUris = new ArrayList<String>();
    boolean multi = false;
    final HashSet<String> checked = new HashSet<String>();
    final ArrayList<String> clip = new ArrayList<String>();
    String clipMode = "";
    String pick = "";
    String pickFilter = "";
    boolean allowMulti = false;
    boolean showHidden = true;
    int sortMode = SORT_NAME_ASC;
    boolean deepMode = false;
    String deepKey = "";
    String deepFrom = "";
    final ArrayList<Item> deepResult = new ArrayList<Item>();
    volatile int deepGen;
    volatile int deepShown;
    volatile long deepPushAt;
    TextView deepHead;
    volatile boolean deepRunning;
    int deepMiss;
    final java.util.HashMap<String, TextView> ckViews = new java.util.HashMap<String, TextView>();
    volatile int renderGen;
    static final int ROW_STEP = 20;
    static final int ROW_MAX = 600;
    static final int DEEP_MAX = 400;
    static final int DEEP_DEPTH = 12;
    static final long DEEP_GAP = 220L;
    volatile List<Item> lastItems;
    TextView pickTip;

    LinearLayout list;
    TextView crumb;
    TextView title;
    TextView upBtn;
    TextView exitBtn;
    TextView sortBtn;
    EditText search;
    LinearLayout topBar;
    LinearLayout multiBar;
    LinearLayout pickBar;
    LinearLayout searchBar;
    ScrollView scroll;
    boolean storedDenied = false;

    static final String[] TEXT_EXT = {
        "txt", "md", "json", "js", "webmini", "yml", "yaml", "xml", "csv", "log",
        "ini", "conf", "properties", "sh", "bash", "css", "py", "java", "kt", "c",
        "h", "go", "rs", "toml", "cfg", "env", "sql", "bat", "lua"
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent it = getIntent();
        pick = it.getStringExtra("pick");
        if (pick == null) pick = "";
        pickFilter = it.getStringExtra("filter");
        if (pickFilter == null) pickFilter = "";
        String mime = it.getType();
        if (pickFilter.length() == 0 && mime != null && !mime.equals("*/*")) {
            pickFilter = FileMime.mimeExt(mime);
        }
        String act = it.getAction();
        if (Intent.ACTION_GET_CONTENT.equals(act) || Intent.ACTION_OPEN_DOCUMENT.equals(act)
                || Intent.ACTION_PICK.equals(act)) {
            if (pick.length() == 0) pick = "file";
        }
        if (Intent.ACTION_OPEN_DOCUMENT_TREE.equals(act)) {
            if (pick.length() == 0) pick = "dir";
        }
        allowMulti = it.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false);

        if (!Perm.allFiles(this)) {
            storedDenied = true;
        }

        showHidden = sp().getBoolean("fmHidden", true);
        sortMode = sp().getInt("fmSort", SORT_NAME_ASC);
        if (sortMode < 0 || sortMode >= SORT_NAMES.length) sortMode = SORT_NAME_ASC;

        String last = sp().getString("fmLast", "");
        File lf = last == null ? null : new File(last);
        if (lf != null && last.length() > 0 && lf.isDirectory() && lf.canRead()) {
            cur = lf.getAbsolutePath();
        } else {
            File start = Environment.getExternalStorageDirectory();
            if (start == null || !start.isDirectory()) {
                File alt = new File("/storage/emulated/0");
                cur = alt.isDirectory() ? alt.getAbsolutePath() : "/storage";
            } else {
                cur = start.getAbsolutePath();
            }
        }
        loadFavs();
        build();
        load();
    }

    void build() {
        LinearLayout page = Style.page(this);
        topBar = Style.topBar(this, "文件管理", new Runnable() {
            public void run() {
                try {
                    onBack();
                } catch (Throwable x) {
                }
            }
        });
        title = (TextView) topBar.getChildAt(1);
        page.addView(topBar, Style.lp(-1, -2, 0, 0, 0, 0));

        if (storedDenied) {
            LinearLayout permBar = new LinearLayout(this);
            permBar.setOrientation(LinearLayout.HORIZONTAL);
            permBar.setGravity(Gravity.CENTER_VERTICAL);
            permBar.setPadding(Style.dp(this, 16), Style.dp(this, 10), Style.dp(this, 16), Style.dp(this, 10));
            TextView msg = Style.label(this, "仅应用内可访问：未授予全部存储权限，外置存储 / SD 卡 / U 盘读不到。", 12f, Style.SUB);
            msg.setSingleLine(false);
            TextView ask = Style.button(this, "去授权", true);
            ask.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        Perm.ask(FileManActivity.this);
                    } catch (Throwable t) {
                    }
                }
            });
            permBar.addView(msg, Style.lpw(-1, -2, 0, 0, Style.dp(this, 10), 0, 1f));
            permBar.addView(ask, Style.lp(-2, -2, 0, 0, 0, 0));
            page.addView(permBar, Style.lp(-1, -2, 0, 0, 0, 0));
        }

        LinearLayout crumbRow = new LinearLayout(this);
        crumbRow.setOrientation(LinearLayout.HORIZONTAL);
        crumb = Style.label(this, "", 11.5f, Style.SUB);
        crumb.setPadding(Style.dp(this, 16), Style.dp(this, 4), 0, Style.dp(this, 6));
        crumb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    navDlg();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(crumb);
        crumbRow.addView(crumb, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));
        upBtn = Style.button(this, "⬆ 上级", false);
        upBtn.setTextSize(12f);
        Style.press(upBtn);
        upBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    goParent();
                } catch (Throwable t) {
                }
            }
        });
        crumbRow.addView(upBtn, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        exitBtn = Style.button(this, "✕ 退出", false);
        exitBtn.setTextSize(12f);
        Style.press(exitBtn);
        exitBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    finish();
                } catch (Throwable t) {
                }
            }
        });
        crumbRow.addView(exitBtn, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        page.addView(crumbRow, Style.lp(-1, -2, 0, 0, 0, 0));

        LinearLayout opRow = new LinearLayout(this);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        opRow.setPadding(Style.dp(this, 16), 0, Style.dp(this, 16), Style.dp(this, 6));
        TextView nav = Style.button(this, "目录", false);
        nav.setTextSize(12f);
        Style.press(nav);
        nav.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    navDlg();
                } catch (Throwable t) {
                }
            }
        });
        TextView nb = Style.button(this, "新建", false);
        nb.setTextSize(12f);
        Style.press(nb);
        nb.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    newHere();
                } catch (Throwable t) {
                }
            }
        });
        sortBtn = Style.button(this, "排序", false);
        sortBtn.setTextSize(12f);
        Style.press(sortBtn);
        sortBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    sortDlg();
                } catch (Throwable t) {
                }
            }
        });
        TextView more = Style.button(this, "更多 ⋯", false);
        more.setTextSize(12f);
        Style.press(more);
        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    moreDlg();
                } catch (Throwable t) {
                }
            }
        });
        opRow.addView(nav, Style.lp(-2, -2, 0, 0, 0, 0));
        opRow.addView(nb, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        opRow.addView(sortBtn, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        opRow.addView(more, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        page.addView(opRow, Style.lp(-1, -2, 0, 0, 0, 0));

        searchBar = new LinearLayout(this);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setPadding(Style.dp(this, 16), 0, Style.dp(this, 16), Style.dp(this, 6));
        search = new EditText(this);
        search.setHint("按文件名过滤当前目录");
        search.setTextSize(13);
        search.setSingleLine(true);
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int a, android.view.KeyEvent e) {
                try {
                    key = v.getText().toString().trim();
                    deepMode = false;
                    load();
                    return false;
                } catch (Throwable t) {
                    return false;
                }
            }
        });
        searchBar.addView(search, Style.lpw(-1, -2, 0, 0, Style.dp(this, 8), 0, 1f));
        TextView sbOk = Style.button(this, "过滤", false);
        Style.press(sbOk);
        sbOk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    key = search.getText().toString().trim();
                    deepMode = false;
                    load();
                } catch (Throwable t) {
                }
            }
        });
        searchBar.addView(sbOk, Style.lp(-2, -2, 0, 0, 0, 0));
        TextView sbDeep = Style.button(this, "搜下级", false);
        Style.press(sbDeep);
        sbDeep.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    deepSearch();
                } catch (Throwable t) {
                }
            }
        });
        searchBar.addView(sbDeep, Style.lp(-2, -2, 0, 0, Style.dp(this, 8), 0));
        searchBar.setVisibility(View.VISIBLE);
        page.addView(searchBar, Style.lp(-1, -2, 0, 0, 0, 0));

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, Style.lp(-1, -2, 0, 0, 0, 0));
        page.addView(scroll, Style.lp(-1, -1, 0, 0, 0, 0));

        pickBar = new LinearLayout(this);
        pickBar.setOrientation(LinearLayout.HORIZONTAL);
        pickBar.setPadding(Style.dp(this, 10), Style.dp(this, 8), Style.dp(this, 10), Style.dp(this, 8));
        pickBar.setBackgroundColor(Style.BG2);
        String[] pacts = pick.equals("dir")
                ? new String[]{"选当前目录", "上级", "退出"}
                : new String[]{"全选", "清空", "选好", "退出"};
        for (int i = 0; i < pacts.length; i++) {
            final int fi = i;
            TextView b = Style.button(this, pacts[i], pick.equals("dir") ? i == 0 : i == 2);
            b.setTextSize(12f);
            Style.press(b);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        pickAct(fi);
                    } catch (Throwable t) {
                    }
                }
            });
            pickBar.addView(b, Style.lpw(-2, -2, 0, 0, Style.dp(this, 8), 0, 1f));
        }
        pickBar.setVisibility(pick.equals("dir") || (pick.length() > 0 && allowMulti) ? View.VISIBLE : View.GONE);
        page.addView(pickBar, Style.lp(-1, -2, 0, 0, 0, 0));

        multiBar = new LinearLayout(this);
        multiBar.setOrientation(LinearLayout.HORIZONTAL);
        multiBar.setPadding(Style.dp(this, 10), Style.dp(this, 8), Style.dp(this, 10), Style.dp(this, 8));
        multiBar.setBackgroundColor(Style.BG2);
        String[] acts = {"全选", "复制", "剪切", "粘贴", "删除", "压缩", "更多"};
        for (int i = 0; i < acts.length; i++) {
            final int fi = i;
            TextView b = Style.button(this, acts[i], i == 0);
            b.setTextSize(11.5f);
            Style.press(b);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        multiAct(fi);
                    } catch (Throwable t) {
                    }
                }
            });
            multiBar.addView(b, Style.lpw(-2, -2, 0, 0, Style.dp(this, 8), 0, 1f));
        }
        multiBar.setVisibility(View.GONE);
        page.addView(multiBar, Style.lp(-1, -2, 0, 0, 0, 0));

        setContentView(page);
    }

    List<File> roots() {
        List<File> out = new ArrayList<File>();
        File ext = Environment.getExternalStorageDirectory();
        if (ext != null && ext.isDirectory()) out.add(ext);
        File stor = new File("/storage");
        if (stor.isDirectory()) {
            File[] ss = stor.listFiles();
            if (ss != null) {
                for (File s : ss) {
                    if (s.isDirectory() && !out.contains(s)) out.add(s);
                }
            }
        }
        return out;
    }

    List<File> commonDirs() {
        List<File> out = new ArrayList<File>();
        String[] names = {"DIRECTORY_DOWNLOADS", "DIRECTORY_DCIM", "DIRECTORY_PICTURES",
                "DIRECTORY_MOVIES", "DIRECTORY_MUSIC", "DIRECTORY_DOCUMENTS"};
        for (String n : names) {
            try {
                File f = null;
                if (n.equals("DIRECTORY_DOWNLOADS")) f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                else if (n.equals("DIRECTORY_DCIM")) f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM);
                else if (n.equals("DIRECTORY_PICTURES")) f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
                else if (n.equals("DIRECTORY_MOVIES")) f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
                else if (n.equals("DIRECTORY_MUSIC")) f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
                else f = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
                if (f != null && f.isDirectory() && !out.contains(f)) out.add(f);
            } catch (Throwable t) {
            }
        }
        File own = getExternalFilesDir(null);
        if (own != null && own.isDirectory() && !out.contains(own)) out.add(own);
        return out;
    }

    SharedPreferences sp() {
        return getSharedPreferences("cfg", MODE_PRIVATE);
    }

    void loadFavs() {
        favs.clear();
        String v = sp().getString("fmFavs", "");
        if (v != null && v.length() > 0) {
            String[] ps = v.split(",");
            for (String p : ps) {
                if (p.trim().length() > 0 && !favs.contains(p.trim())) favs.add(p.trim());
            }
        }
        safUris.clear();
        String s = sp().getString("fmSafUris", "");
        if (s != null && s.length() > 0) {
            String[] ps = s.split(",");
            for (String p : ps) {
                if (p.trim().length() > 0 && !safUris.contains(p.trim())) safUris.add(p.trim());
            }
        }
    }

    void saveSaf() {
        StringBuilder sb = new StringBuilder();
        for (String p : safUris) {
            if (sb.length() > 0) sb.append(",");
            sb.append(p);
        }
        sp().edit().putString("fmSafUris", sb.toString()).apply();
    }

    void saveFavs() {
        StringBuilder sb = new StringBuilder();
        for (String p : favs) {
            if (sb.length() > 0) sb.append(",");
            sb.append(p);
        }
        sp().edit().putString("fmFavs", sb.toString()).apply();
    }

    void remember() {
        try {
            sp().edit().putString("fmLast", cur).apply();
        } catch (Throwable t) {
        }
    }

    boolean isFav(String path) {
        return favs.contains(path);
    }

    void toggleFav(String path) {
        if (isFav(path)) favs.remove(path);
        else favs.add(path);
        saveFavs();
    }

    void goDir(String path) {
        if (path == null) return;
        File f = new File(path);
        if (!f.isDirectory()) { toast("不是目录：" + path); return; }
        if (!f.canRead()) { toast("这个目录读不了（权限或已删除）"); return; }
        cur = f.getAbsolutePath();
        key = "";
        deepMode = false;
        if (search != null) search.setText("");
        remember();
        load();
    }

    boolean isAtRoot() {
        File curF = new File(cur);
        for (File r : roots()) {
            if (cur.equals(r.getAbsolutePath())) return true;
        }
        File parent = curF.getParentFile();
        return parent == null || parent.getAbsolutePath().equals(cur);
    }

    void goParent() {
        if (deepMode) { deepMode = false; load(); return; }
        if (isAtRoot()) { toast("已经在最上层"); return; }
        File parent = new File(cur).getParentFile();
        if (parent == null) { finish(); return; }
        cur = parent.getAbsolutePath();
        key = "";
        if (search != null) search.setText("");
        remember();
        load();
    }

    void refreshNavState() {
        if (upBtn == null) return;
        boolean root = isAtRoot() && !deepMode;
        upBtn.setEnabled(true);
        upBtn.setAlpha(root && !deepMode ? 0.4f : 1f);
        if (sortBtn != null) sortBtn.setText(SORT_SHORT[sortMode]);
    }

    static final int REQ_SAF = 107;
    static final int REQ_SAF_DOC = 108;
    static final int REQ_INSTALL_AUTH = 109;

    private File pendingInstall;

    Intent safTreeIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            i.putExtra("android.provider.extra.SHOW_ADVANCED", true);
        } catch (Throwable t) { }
        return i;
    }

    Intent safDocIntent() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        return i;
    }

    boolean resolvable(Intent i) {
        try {
            return i.resolveActivity(getPackageManager()) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    void pickSafTree() {
        try {
            startActivityForResult(safTreeIntent(), REQ_SAF);
            return;
        } catch (Throwable t) { }
        try {
            startActivityForResult(safDocIntent(), REQ_SAF_DOC);
            return;
        } catch (Throwable t) { }
        safFailDlg();
    }

    void safFailDlg() {
        StringBuilder diag = new StringBuilder();
        diag.append("系统没有可处理目录授权的应用。\n");
        diag.append("安卓版本：").append(android.os.Build.VERSION.SDK_INT).append('\n');
        diag.append("目录选择器：").append(resolvable(safTreeIntent()) ? "可用" : "无匹配")
                .append(" · 文件选择器：").append(resolvable(safDocIntent()) ? "可用" : "无匹配").append('\n');
        try {
            Intent q = new Intent(Intent.ACTION_GET_CONTENT);
            q.setType("*/*");
            java.util.List<android.content.pm.ResolveInfo> ri = getPackageManager().queryIntentActivities(q, 0);
            String self = getPackageName();
            int shown = 0;
            for (int i = 0; i < ri.size(); i++) {
                android.content.pm.ResolveInfo r = ri.get(i);
                String p = r.activityInfo != null ? r.activityInfo.packageName : "";
                if (p.length() == 0 || p.equals(self)) continue;
                if (shown == 0) diag.append("可处理文件的应用：\n");
                diag.append("· ").append(p).append('\n');
                shown++;
            }
            if (shown == 0) diag.append("系统里也没有其它文件类应用。\n");
        } catch (Throwable t) { }
        diag.append("\n可改走「全文件访问」授权，无需系统选择器。");
        new AlertDialog.Builder(this)
                .setTitle("授权目录打不开")
                .setMessage(diag.toString())
                .setPositiveButton("申请全文件访问", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            Perm.ask(FileManActivity.this);
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNeutralButton("再试一次", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            pickSafTree();
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    String uriToPath(String uriStr) {
        try {
            Uri u = Uri.parse(uriStr);
            String last = u.getLastPathSegment();
            if (last == null) last = "";
            String[] seg = last.split(":", 2);
            String dev = seg[0];
            String rel = seg.length > 1 ? seg[1] : "";
            String base;
            if ("primary".equals(dev) || "emulated".equals(dev)) {
                base = "/storage/emulated/0";
            } else {
                base = "/storage/" + dev;
            }
            return rel.length() == 0 ? base : base + "/" + rel;
        } catch (Throwable t) {
            return "";
        }
    }

    String safLabel(String uriStr) {
        String p = uriToPath(uriStr);
        if (p.length() > 0) return p;
        return uriStr;
    }

    void safMgrDlg() {
        if (safUris.isEmpty()) {
            toast("还没有授权目录，点「更多 → 授权目录」选一个");
            return;
        }
        final ArrayList<String> list = new ArrayList<String>(safUris);
        final String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) labels[i] = "📁 " + safLabel(list.get(i));
        new AlertDialog.Builder(this)
            .setTitle("已授权目录（" + list.size() + "）")
            .setItems(labels, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        safItemDlg(list.get(w));
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    void safItemDlg(final String uriStr) {
        final String p = uriToPath(uriStr);
        boolean reachable = p.length() > 0 && new File(p).isDirectory();
        final String[] ops = reachable ? new String[]{"进入目录", "复制授权地址", "撤销授权"}
                : new String[]{"复制授权地址", "撤销授权"};
        new AlertDialog.Builder(this)
            .setTitle(safLabel(uriStr))
            .setItems(ops, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        if (reachable && w == 0) { goDir(p); return; }
                        if ((reachable && w == 1) || (!reachable && w == 0)) { copyText(uriStr); return; }
                        releaseSaf(uriStr);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void releaseSaf(String uriStr) {
        try {
            Uri u = Uri.parse(uriStr);
            getContentResolver().releasePersistableUriPermission(u,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Throwable t) { }
        safUris.remove(uriStr);
        saveSaf();
        toast("已撤销授权");
    }

    void onSafResult(Intent data, boolean tree) {
        if (data == null || data.getData() == null) { toast("已取消授权"); return; }
        Uri u = data.getData();
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        boolean persisted = false;
        try {
            getContentResolver().takePersistableUriPermission(u, flags);
            persisted = true;
        } catch (Throwable t) { }
        String s = u.toString();
        if (!safUris.contains(s)) safUris.add(s);
        saveSaf();
        String p = uriToPath(s);
        toast("已授权：" + (p.length() > 0 ? p : s) + (persisted ? "" : "（未持久化，重启后可能失效）"));
    }

    void navDlg() {
        final ArrayList<String> paths = new ArrayList<String>();
        final ArrayList<String> labels = new ArrayList<String>();
        List<File> rs = roots();
        for (File r : rs) {
            paths.add(r.getAbsolutePath());
            labels.add("📂 " + r.getName());
        }
        for (File r : commonDirs()) {
            if (!paths.contains(r.getAbsolutePath())) {
                paths.add(r.getAbsolutePath());
                labels.add("📌 " + r.getAbsolutePath().replace("/storage/emulated/0/", "内部存储/"));
            }
        }
        for (String f : favs) {
            if (!paths.contains(f)) {
                paths.add(f);
                labels.add("⭐ " + f);
            }
        }
        for (String u : safUris) {
            String p = uriToPath(u);
            if (p.length() > 0 && !paths.contains(p)) {
                paths.add("__saf__" + u);
                labels.add("🔒 " + p);
            }
        }
        paths.add("__manual__");
        labels.add("✏️ 手动输入路径");
        paths.add("__favcur__");
        labels.add(isFav(cur) ? "⭐ 取消收藏当前目录" : "☆ 收藏当前目录");
        new AlertDialog.Builder(this)
            .setTitle("跳转目录")
            .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        String sel = paths.get(w);
                        if ("__manual__".equals(sel)) { manualPath(); return; }
                        if ("__favcur__".equals(sel)) { toggleFav(cur); toast(isFav(cur) ? "已收藏" : "已取消收藏"); return; }
                        if (sel.startsWith("__saf__")) {
                            String uu = sel.substring(7);
                            String pp = uriToPath(uu);
                            if (pp.length() > 0 && new File(pp).isDirectory()) { goDir(pp); }
                            else { toast("该授权目录无法按路径进入，去「更多 → 授权管理」复制地址"); }
                            return;
                        }
                        goDir(sel);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    void sortDlg() {
        new AlertDialog.Builder(this)
            .setTitle("排序方式")
            .setItems(SORT_NAMES, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        sortMode = w;
                        sp().edit().putInt("fmSort", sortMode).apply();
                        load();
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void moreDlg() {
        final String[] ops = {
                "授权目录",
                "授权管理",
                showHidden ? "隐藏以 . 开头的隐藏文件" : "显示隐藏文件",
                "刷新当前目录",
                isFav(cur) ? "取消收藏当前目录" : "收藏当前目录",
                "复制当前路径",
                "在本目录查找大文件",
                "把当前目录打包成 zip",
                "清掉没写完的临时文件（.part）"
        };
        new AlertDialog.Builder(this)
            .setTitle("更多")
            .setItems(ops, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        if (w == 0) pickSafTree();
                        else if (w == 1) safMgrDlg();
                        else if (w == 2) {
                            showHidden = !showHidden;
                            sp().edit().putBoolean("fmHidden", showHidden).apply();
                            toast(showHidden ? "已显示隐藏文件" : "已隐藏 . 开头的文件");
                            load();
                        } else if (w == 3) load();
                        else if (w == 4) {
                            toggleFav(cur);
                            toast(isFav(cur) ? "已收藏" : "已取消收藏");
                        } else if (w == 5) copyText(cur);
                        else if (w == 6) bigFiles();
                        else if (w == 7) zipHere();
                        else if (w == 8) partDlg();
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    void partDlg() {
        final File d = new File(cur);
        if (!d.isDirectory()) {
            toast("当前不是目录");
            return;
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                final ArrayList<File> hit = new ArrayList<File>();
                collectPart(d, hit, 0);
                runOnUiThread(new Runnable() {
                    public void run() {
                        try {
                            if (hit.isEmpty()) {
                                toast("这个目录里没有没写完的临时文件");
                                return;
                            }
                            long sz = 0L;
                            for (int i = 0; i < hit.size(); i++) {
                                sz += hit.get(i).length();
                            }
                            new AlertDialog.Builder(FileManActivity.this)
                                .setTitle("清掉没写完的临时文件")
                                .setMessage("找到 " + hit.size() + " 个 .part，共 "
                                        + com.tyxy.agent.core.Size.human(sz)
                                        + "。\n\n这些是打包、解压或诊断包被中断时留下的半成品，删掉不影响已经完成的文件。")
                                .setPositiveButton("清掉", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface dd, int w) {
                                        com.tyxy.agent.core.Pool.bg(new Runnable() {
                                            public void run() {
                                                int n = 0;
                                                for (int i = 0; i < hit.size(); i++) {
                                                    File f = hit.get(i);
                                                    if (f.delete()) {
                                                        n++;
                                                    }
                                                }
                                                final int done = n;
                                                runOnUiThread(new Runnable() {
                                                    public void run() {
                                                        toast("清掉 " + done + " 个");
                                                        load();
                                                    }
                                                });
                                            }
                                        });
                                    }
                                })
                                .setNegativeButton("留着", null)
                                .show();
                        } catch (Throwable t) {
                        }
                    }
                });
            }
        });
    }

    void collectPart(File d, ArrayList<File> out, int depth) {
        if (d == null || depth > 6) {
            return;
        }
        File[] fs = d.listFiles();
        if (fs == null) {
            return;
        }
        long lim = System.currentTimeMillis() - 1800000L;
        for (int i = 0; i < fs.length; i++) {
            File f = fs[i];
            if (f == null) {
                continue;
            }
            if (f.isDirectory()) {
                collectPart(f, out, depth + 1);
                continue;
            }
            if (!f.getName().endsWith(".part")) {
                continue;
            }
            if (f.lastModified() > lim) {
                continue;
            }
            out.add(f);
        }
    }

    void manualPath() {
        final EditText ed = new EditText(this);
        ed.setText(cur);
        ed.setSingleLine(true);
        new AlertDialog.Builder(this)
            .setTitle("输入目录路径")
            .setView(ed)
            .setPositiveButton("前往", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        String p = ed.getText().toString().trim();
                        goDir(p);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    List<Item> collect(boolean byKey) {
        File dir = new File(cur);
        List<Item> items = new ArrayList<Item>();
        File[] all = dir.isDirectory() ? dir.listFiles() : null;
        if (all == null) return items;
        String k = key == null ? "" : key.toLowerCase(Locale.ROOT);
        for (File f : all) {
            if (f == null) continue;
            boolean isDir = f.isDirectory();
            String nm = f.getName();
            if (!showHidden && nm.startsWith(".")) continue;
            if (!isDir && pickFilter.length() > 0 && !extOk(nm, pickFilter)) continue;
            if (byKey && k.length() > 0 && !nm.toLowerCase(Locale.ROOT).contains(k)) continue;
            items.add(new Item(f, isDir));
        }
        return items;
    }

    void sortItems(List<Item> items) {
        final int mode = sortMode;
        Collections.sort(items, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                if (a.dir != b.dir) return a.dir ? -1 : 1;
                if (mode == SORT_NAME_DESC) return b.f.getName().compareToIgnoreCase(a.f.getName());
                if (mode == SORT_TIME_DESC || mode == SORT_TIME_ASC) {
                    long ta = a.f.lastModified();
                    long tb = b.f.lastModified();
                    if (ta != tb) return mode == SORT_TIME_DESC ? (ta > tb ? -1 : 1) : (ta < tb ? -1 : 1);
                    return a.f.getName().compareToIgnoreCase(b.f.getName());
                }
                if (mode == SORT_SIZE_DESC || mode == SORT_SIZE_ASC) {
                    long sa = a.dir ? 0 : a.f.length();
                    long sb = b.dir ? 0 : b.f.length();
                    if (sa != sb) return mode == SORT_SIZE_DESC ? (sa > sb ? -1 : 1) : (sa < sb ? -1 : 1);
                    return a.f.getName().compareToIgnoreCase(b.f.getName());
                }
                return a.f.getName().compareToIgnoreCase(b.f.getName());
            }
        });
    }

    void load() {
        if (title != null) title.setText("文件管理");
        if (deepMode) {
            renderDeep();
            crumb.setText("搜索「" + deepKey + "」· " + deepResult.size() + " 项");
            refreshNavState();
            return;
        }
        final String dir = cur;
        final String kk = key == null ? "" : key;
        final boolean hid = showHidden;
        final String filt = pickFilter;
        final int mode = sortMode;
        final int g = ++renderGen;
        crumb.setText(crumbText());
        refreshNavState();
        showBusy("正在读 " + (kk.length() > 0 ? "「" + kk + "」" : "目录") + " …");
        com.tyxy.agent.core.Pool.raw("fileman:list", new Runnable() {
            public void run() {
                List<Item> items;
                try {
                    items = collectAt(dir, true, hid, kk, filt);
                    if (items != null) sortIn(items, mode);
                } catch (Throwable t) {
                    items = new ArrayList<Item>();
                    com.tyxy.agent.core.Fails.add("fileman:list", t);
                }
                final List<Item> out = items;
                runOnUiThread(new Runnable() {
                    public void run() {
                        try {
                            if (g != renderGen || isFinishing() || !dir.equals(cur)) return;
                            render(out);
                        } catch (Throwable t) {
                            com.tyxy.agent.core.Fails.add("fileman:render", t);
                        }
                    }
                });
            }
        });
    }

    void showBusy(String msg) {
        try {
            list.removeAllViews();
            ckViews.clear();
            TextView b = Style.label(this, msg, 13f, Style.SUB);
            b.setPadding(Style.dp(this, 16), Style.dp(this, 28), Style.dp(this, 16), 0);
            list.addView(b, Style.lp(-1, -2, 0, 0, 0, 0));
        } catch (Throwable t) {
        }
    }

    List<Item> collectAt(String dir, boolean byKey, boolean hid, String k0, String filt0) {
        File d = new File(dir);
        List<Item> items = new ArrayList<Item>();
        File[] all = d.listFiles();
        if (all == null) {
            return d.isDirectory() ? null : items;
        }
        String k = k0 == null ? "" : k0.toLowerCase(Locale.ROOT);
        String f0 = filt0 == null ? "" : filt0;
        for (File f : all) {
            if (f == null) continue;
            boolean isDir = f.isDirectory();
            String nm = f.getName();
            if (!hid && nm.startsWith(".")) continue;
            if (!isDir && f0.length() > 0 && !extOk(nm, f0)) continue;
            if (byKey && k.length() > 0 && !nm.toLowerCase(Locale.ROOT).contains(k)) continue;
            items.add(new Item(f, isDir));
        }
        return items;
    }

    void sortIn(List<Item> items, final int mode) {
        Collections.sort(items, new Comparator<Item>() {
            public int compare(Item a, Item b) {
                if (a.dir != b.dir) return a.dir ? -1 : 1;
                if (mode == SORT_NAME_DESC) return b.f.getName().compareToIgnoreCase(a.f.getName());
                if (mode == SORT_TIME_DESC || mode == SORT_TIME_ASC) {
                    long ta = a.f.lastModified();
                    long tb = b.f.lastModified();
                    if (ta != tb) return mode == SORT_TIME_DESC ? (ta > tb ? -1 : 1) : (ta < tb ? -1 : 1);
                    return a.f.getName().compareToIgnoreCase(b.f.getName());
                }
                if (mode == SORT_SIZE_DESC || mode == SORT_SIZE_ASC) {
                    long sa = a.dir ? 0 : a.f.length();
                    long sb = b.dir ? 0 : b.f.length();
                    if (sa != sb) return mode == SORT_SIZE_DESC ? (sa > sb ? -1 : 1) : (sa < sb ? -1 : 1);
                    return a.f.getName().compareToIgnoreCase(b.f.getName());
                }
                return a.f.getName().compareToIgnoreCase(b.f.getName());
            }
        });
    }

    boolean extOk(String name, String filters) {
        String e = ext(name);
        for (String s : filters.split(",")) {
            if (e.equals(s.trim().toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    String ext(String name) {
        int d = name == null ? -1 : name.lastIndexOf('.');
        return d >= 0 ? name.substring(d + 1).toLowerCase(Locale.ROOT) : "";
    }

    String crumbText() {
        List<File> rs = roots();
        for (File r : rs) {
            if (cur.startsWith(r.getAbsolutePath())) {
                String rel = cur.substring(r.getAbsolutePath().length());
                return r.getName() + (rel.length() > 0 ? rel : "");
            }
        }
        return cur;
    }

    void render(List<Item> items) {
        lastItems = items;
        list.removeAllViews();
        ckViews.clear();
        pickTip = null;
        if (pick.length() > 0 && !(allowMulti && pick.equals("file"))) {
            TextView tip = Style.label(this, pick.equals("dir") ? "点目录进入，底部可选择当前目录" : "点一个文件即可选中", 11.5f, Style.SUB);
            tip.setPadding(Style.dp(this, 16), Style.dp(this, 8), Style.dp(this, 16), 0);
            list.addView(tip, Style.lp(-1, -2, 0, 0, 0, 0));
        }
        if (allowMulti && pick.equals("file")) {
            pickTip = Style.label(this, pickTipText(), 11.5f, Style.SUB);
            pickTip.setPadding(Style.dp(this, 16), Style.dp(this, 8), Style.dp(this, 16), 0);
            list.addView(pickTip, Style.lp(-1, -2, 0, 0, 0, 0));
        }
        if (items == null) {
            boolean denied = !Perm.allFiles(this);
            String hint = denied ? "这个目录读不进来：还没授予全部存储权限，点此去授权"
                    : "这个目录读不进来：系统不允许访问，换个目录试试";
            TextView e = Style.label(this, hint, 13f, Style.SUB);
            e.setPadding(Style.dp(this, 16), Style.dp(this, 24), Style.dp(this, 16), 0);
            e.setSingleLine(false);
            if (denied) {
                e.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        try { Perm.ask(FileManActivity.this); } catch (Throwable t) {}
                    }
                });
            }
            list.addView(e, Style.lp(-1, -2, 0, 0, 0, 0));
            return;
        }
        if (items.isEmpty()) {
            boolean denied = !Perm.allFiles(this);
            String hint = denied ? "未授予全部存储权限，目录与文件可能读不到，点此去授权" : "这里是空的";
            if (key != null && key.length() > 0) hint = "当前目录没有匹配「" + key + "」的项，可点「搜下级」递归找";
            TextView e = Style.label(this, hint, 13f, Style.SUB);
            e.setPadding(Style.dp(this, 16), Style.dp(this, 24), Style.dp(this, 16), 0);
            e.setSingleLine(false);
            if (denied) {
                e.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        try { Perm.ask(FileManActivity.this); } catch (Throwable t) {}
                    }
                });
            }
            list.addView(e, Style.lp(-1, -2, 0, 0, 0, 0));
            return;
        }
        if (!showHidden) {
            TextView tip = Style.label(this, "已隐藏 . 开头的文件，可在「更多」里切换", 11f, Style.SUB);
            tip.setPadding(Style.dp(this, 16), Style.dp(this, 4), Style.dp(this, 16), 0);
            list.addView(tip, Style.lp(-1, -2, 0, 0, 0, 0));
        }
        final int g = ++renderGen;
        int head = Math.min(items.size(), ROW_MAX);
        if (items.size() > ROW_MAX) {
            TextView tip = Style.label(this, "共 " + items.size() + " 项，先显示前 " + ROW_MAX
                    + " 项，可点「搜下级」或换目录缩小范围", 11f, Style.SUB);
            tip.setPadding(Style.dp(this, 16), Style.dp(this, 4), Style.dp(this, 16), 0);
            list.addView(tip, Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 4)));
        }
        renderRows(items, head, 0, g);
    }

    void renderRows(final List<Item> items, final int head, final int from, final int g) {
        if (g != renderGen || list == null || isFinishing()) {
            return;
        }
        int to = Math.min(head, from + ROW_STEP);
        for (int i = from; i < to; i++) {
            try {
                list.addView(row(items.get(i), i), Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
            } catch (Throwable t) {
                break;
            }
        }
        if (to < head) {
            list.post(new Runnable() {
                public void run() {
                    try {
                        renderRows(items, head, to, g);
                    } catch (Throwable t) {
                        Fails.add("fileman:rows", t);
                    }
                }
            });
        }
    }

    void renderDeep() {
        list.removeAllViews();
        ckViews.clear();
        pickTip = null;
        deepHead = null;
        TextView back = Style.label(this, "← 返回 " + deepFrom + "（共 " + deepResult.size() + " 项结果）", 12f, Style.ACC);
        deepHead = back;
        back.setPadding(Style.dp(this, 16), Style.dp(this, 10), Style.dp(this, 16), Style.dp(this, 6));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    deepMode = false;
                    load();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(back);
        list.addView(back, Style.lp(-1, -2, 0, 0, 0, 0));
        if (deepResult.isEmpty()) {
            TextView e = Style.label(this, deepRunning ? "正在搜索「" + deepKey + "」…（找到就立刻显示）"
                    : (deepMiss > 0 ? "没有找到名字包含「" + deepKey + "」的文件或目录（另有 " + deepMiss
                            + " 个目录没有读取权限，已跳过）"
                            : "没有找到名字包含「" + deepKey + "」的文件或目录"), 13f, Style.SUB);
            e.setPadding(Style.dp(this, 16), Style.dp(this, 20), Style.dp(this, 16), 0);
            e.setSingleLine(false);
            list.addView(e, Style.lp(-1, -2, 0, 0, 0, 0));
            return;
        }
        final int g = ++renderGen;
        deepShown = 0;
        int head = Math.min(deepResult.size(), ROW_MAX);
        if (deepResult.size() > ROW_MAX) {
            TextView tip = Style.label(this, "结果 " + deepResult.size() + " 项，先显示前 " + ROW_MAX
                    + " 项，换更长的关键词能缩小范围", 11f, Style.SUB);
            tip.setPadding(Style.dp(this, 16), Style.dp(this, 4), Style.dp(this, 16), 0);
            list.addView(tip, Style.lp(-1, -2, 0, 0, 0, 0));
        }
        renderRows(deepResult, head, 0, g);
    }

    View row(final Item it, int idx) {
        LinearLayout card = Style.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        String icon = it.dir ? "📁" : iconFor(it.f.getName());
        TextView ic = Style.label(this, icon, 18f, Style.ACC);
        ic.setGravity(Gravity.CENTER);
        ic.setPadding(Style.dp(this, 10), Style.dp(this, 12), Style.dp(this, 6), Style.dp(this, 12));
        card.addView(ic, Style.lp(-2, -2, 0, 0, 0, 0));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        String nm = it.f.getName();
        TextView t = Style.label(this, nm, 14f, checked.contains(it.f.getAbsolutePath()) ? Style.ACC : Style.TXT);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(t, Style.lp(-1, -2, 0, 0, 0, 0));
        String sub;
        if (it.dir) {
            sub = dirSub(it.f);
        } else {
            sub = sizeText(it.f.length()) + " · " + timeText(it.f.lastModified());
        }
        if (deepMode) {
            File p = it.f.getParentFile();
            sub = (p == null ? "" : p.getAbsolutePath()) + " · " + sub;
        }
        TextView s = Style.label(this, sub, 11f, Style.SUB);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        mid.addView(s, Style.lp(-1, -2, 0, Style.dp(this, 3), 0, 0));
        card.addView(mid, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));

        boolean picking = allowMulti && pick.equals("file") && !multi;
        if (multi || picking) {
            final String path = it.f.getAbsolutePath();
            TextView ck = Style.label(this, checked.contains(path) ? "☑" : "☐", 16f, Style.ACC);
            ck.setPadding(Style.dp(this, 8), Style.dp(this, 12), Style.dp(this, 12), Style.dp(this, 12));
            ckViews.put(path, ck);
            card.addView(ck, Style.lp(-2, -2, 0, 0, 0, 0));
        } else {
            TextView more = Style.label(this, "⋯", 18f, Style.SUB);
            more.setPadding(Style.dp(this, 10), Style.dp(this, 12), Style.dp(this, 12), Style.dp(this, 12));
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        fileMenu(it.f);
                    } catch (Throwable t) {
                    }
                }
            });
            Style.press(more);
            card.addView(more, Style.lp(-2, -2, 0, 0, 0, 0));
        }

        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    rowClick(it);
                } catch (Throwable t) {
                }
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View x) {
                try {
                    rowLong(it);
                } catch (Throwable t) {
                }
                return true;
            }
        });
        Style.press(card);
        return card;
    }

    String iconFor(String name) {
        String e = ext(name);
        if (e.equals("zip") || e.equals("jar") || e.equals("apk")) return "📦";
        if (e.equals("sh") || e.equals("bash")) return "⚙";
        if (e.equals("html") || e.equals("htm")) return "🌐";
        if (e.equals("png") || e.equals("jpg") || e.equals("jpeg") || e.equals("webp") || e.equals("gif")) return "🖼";
        if (e.equals("mp4") || e.equals("mkv") || e.equals("avi")) return "🎬";
        if (e.equals("mp3") || e.equals("m4a") || e.equals("wav")) return "🎵";
        if (e.equals("pdf")) return "📕";
        if (isTextExt(name)) return "📄";
        return "📄";
    }

    boolean isTextExt(String name) {
        String e = ext(name);
        for (int i = 0; i < TEXT_EXT.length; i++) if (e.equals(TEXT_EXT[i])) return true;
        return false;
    }

    String dirSub(File d) {
        File[] ch = d.listFiles();
        int n = ch == null ? 0 : ch.length;
        if (!d.canRead()) return "读不了（权限）";
        return n + " 项";
    }

    String sizeText(long len) {
        return com.tyxy.agent.core.Size.human(len);
    }

    String timeText(long t) {
        return com.tyxy.agent.core.Clock.stamp(t);
    }

    void rowClick(Item it) {
        boolean picking = allowMulti && pick.equals("file") && !multi;
        if (multi || (picking && !it.dir)) {
            toggle(it.f.getAbsolutePath());
            return;
        }
        if (it.f == null || !it.f.exists()) { toast("该项已不存在"); return; }
        if (it.dir) {
            if (!it.f.isDirectory()) { toast("不是目录：" + it.f.getName()); return; }
            if (deepMode) { goDir(it.f.getAbsolutePath()); return; }
            if (pick.equals("dir")) {
                askPickDir(it.f);
                return;
            }
            cur = it.f.getAbsolutePath();
            key = "";
            deepMode = false;
            if (search != null) search.setText("");
            remember();
            load();
            return;
        }
        if (pick.equals("file")) {
            deliverFile(it.f);
            return;
        }
        openFile(it.f);
    }

    void rowLong(Item it) {
        if (pick.length() > 0) return;
        if (!multi) enterMulti();
        toggle(it.f.getAbsolutePath());
    }

    String pickTipText() {
        if (checked.isEmpty()) return "点文件勾选，可多选；选好点底部「选好」交出去";
        return "已勾选 " + checked.size() + " 项，点底部「选好」交出去";
    }

    void toggle(String path) {
        boolean on;
        if (checked.contains(path)) {
            checked.remove(path);
            on = false;
        } else {
            checked.add(path);
            on = true;
        }
        TextView ck = ckViews.get(path);
        if (ck != null) {
            try {
                ck.setText(on ? "☑" : "☐");
            } catch (Throwable t) {
            }
        }
        if (pickTip != null) {
            try {
                pickTip.setText(pickTipText());
            } catch (Throwable t) {
            }
        }
    }

    void enterMulti() {
        multi = true;
        checked.clear();
        multiBar.setVisibility(View.VISIBLE);
        if (pickBar != null) pickBar.setVisibility(View.GONE);
    }

    void exitMulti() {
        multi = false;
        checked.clear();
        multiBar.setVisibility(View.GONE);
        if (pickBar != null && (pick.equals("dir") || (allowMulti && pick.length() > 0))) {
            pickBar.setVisibility(View.VISIBLE);
        }
        refresh();
    }

    void refresh() {
        load();
    }

    void pickAct(int which) {
        if (pick.equals("dir")) {
            if (which == 0) deliverDir(new File(cur));
            else if (which == 1) goParent();
            else finish();
            return;
        }
        if (which == 0) {
            List<Item> base = lastItems != null ? lastItems
                    : collectAt(cur, true, showHidden, key == null ? "" : key, pickFilter);
            if (base == null) {
                toast("这个目录现在读不进来，先授予存储权限或换个目录");
                return;
            }
            for (Item it : base) {
                if (!it.dir) checked.add(it.f.getAbsolutePath());
            }
            render(base);
            return;
        }
        if (which == 1) {
            checked.clear();
            render(lastItems != null ? lastItems
                    : collectAt(cur, true, showHidden, key == null ? "" : key, pickFilter));
            return;
        }
        if (which == 2) { deliverSelected(); return; }
        finish();
    }

    void deliverSelected() {
        ArrayList<Uri> uris = new ArrayList<Uri>();
        ArrayList<String> paths = new ArrayList<String>();
        for (String p : checked) {
            File f = new File(p);
            if (f.isFile() && f.canRead()) {
                uris.add(FileProv.uriOf(p));
                paths.add(p);
            }
        }
        if (uris.isEmpty()) { toast("先勾选要交出去的文件"); return; }
        Intent data = new Intent();
        data.setData(uris.get(0));
        try {
            ClipData cd = ClipData.newUri(getContentResolver(), "files", uris.get(0));
            for (int i = 1; i < uris.size(); i++) cd.addItem(new ClipData.Item(uris.get(i)));
            data.setClipData(cd);
        } catch (Throwable t) {
        }
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String type = FileMime.of(paths.get(0));
        for (int i = 1; i < paths.size(); i++) {
            if (!FileMime.of(paths.get(i)).equals(type)) { type = "*/*"; break; }
        }
        data.setType(type);
        data.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        StringBuilder sb = new StringBuilder();
        for (String p : paths) {
            if (sb.length() > 0) sb.append(",");
            sb.append(p);
        }
        data.putExtra("path", sb.toString());
        data.putExtra("paths", new ArrayList<String>(paths));
        data.putExtra("count", paths.size());
        setResult(RESULT_OK, data);
        finish();
    }

    List<Item> currentItems() {
        return collect(false);
    }

    void openFile(File f) {
        String e = ext(f.getName());
        if (e.equals("html") || e.equals("htm")) {
            openInBrowser("file://" + f.getAbsolutePath());
            return;
        }
        if (e.equals("sh") || e.equals("bash")) {
            confirmRunSh(f);
            return;
        }
        if (e.equals("zip")) {
            unzip(f);
            return;
        }
        if (e.equals("apk")) {
            installApk(f);
            return;
        }
        if (isTextExt(f.getName())) {
            editText(f);
            return;
        }
        Share.view(this, f.getAbsolutePath());
    }

    void openInBrowser(String url) {
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra("open_url", url);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    void confirmRunSh(final File f) {
        new AlertDialog.Builder(this)
            .setTitle("执行脚本")
            .setMessage("将在终端新会话中执行：\n" + f.getName() + "\n脚本会直接在本机运行，确认继续？")
            .setPositiveButton("执行", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        runSh(f);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void runSh(File f) {
        try {
            com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(f.getName());
            com.tyxy.agent.core.Term.run(t.id, "cd '" + f.getParentFile().getAbsolutePath().replace("'", "'\\''") + "'");
            com.tyxy.agent.core.Term.run(t.id, "sh '" + f.getAbsolutePath().replace("'", "'\\''") + "'", 120);
            Toast.makeText(this, "已在终端执行：" + f.getName(), Toast.LENGTH_LONG).show();
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("openterm", t.id);
            startActivity(i);
        } catch (Throwable t) {
            toast("执行失败：" + t);
        }
    }

    void installApk(File f) {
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

    void editText(final File f) {
        long len = f.length();
        if (len > 500 * 1024) {
            toast("文件较大（" + sizeText(len) + "），先看内容，不在编辑器内保存");
        }
        String text = "";
        com.tyxy.agent.core.Text.Res tr = new com.tyxy.agent.core.Text.Res();
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            tr = com.tyxy.agent.core.Text.read(readAll(in));
            text = tr.text;
        } catch (Throwable t) {
            toast("读不了：" + t);
            return;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
        if (tr.binary) {
            toast("这不是文本文件，按二进制打开了可能是一堆乱码");
        } else if (tr.enc.length() > 0 && !"UTF-8".equals(tr.enc)) {
            toast("这个文件不是 UTF-8，按 " + tr.enc + " 解出来了；保存会写成 UTF-8");
        }
        final EditText ed = new EditText(this);
        ed.setText(text);
        ed.setTextSize(13);
        ed.setSingleLine(false);
        ed.setHorizontallyScrolling(false);
        final boolean readonly = len > 500 * 1024;
        AlertDialog.Builder b = new AlertDialog.Builder(this)
            .setTitle(f.getName())
            .setView(ed);
        if (!readonly) {
            b.setPositiveButton("保存", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        saveText(f, ed.getText().toString());
                    } catch (Throwable t) {
                    }
                }
            });
        }
        b.setNegativeButton("关闭", null);
        b.show();
    }

    byte[] readAll(FileInputStream in) throws Throwable {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Throwable x) { }
        }
        return bo.toByteArray();
    }

    void saveText(File f, String text) {
        String r = Fs.atomicWrite(f.getAbsolutePath(), text);
        if (r.startsWith("ok")) {
            toast("已保存（原文件备份为 " + f.getName() + ".bak）");
            load();
        } else {
            toast("写不回：" + r);
        }
    }

    void unzip(final File f) {
        final File target = new File(f.getParentFile(), f.getName().replaceAll("\\.zip$", ""));
        com.tyxy.agent.core.Unzip.Info info = com.tyxy.agent.core.Unzip.probe(f);
        if (!info.ok()) {
            toast("打不开：" + info.err + "（文件可能没下载完，或者不是 zip）");
            return;
        }
        if (info.encrypted) {
            new AlertDialog.Builder(this)
                    .setTitle("这个包有密码")
                    .setMessage("里面是加密条目，本版不解密。\n\n可以先用别的解压工具输密码解开，再回来管理文件。")
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        if (info.unpacked > 0L && info.unpacked > com.tyxy.agent.core.Unzip.DEF_MAX_BYTES) {
            new AlertDialog.Builder(this)
                    .setTitle("包太大")
                    .setMessage("解开要 " + com.tyxy.agent.core.Size.human(info.unpacked)
                            + "，超过单次上限 " + com.tyxy.agent.core.Size.human(com.tyxy.agent.core.Unzip.DEF_MAX_BYTES)
                            + "，怕把存储写满。")
                    .setPositiveButton("知道了", null)
                    .show();
            return;
        }
        long free = com.tyxy.agent.core.Unzip.room(target);
        if (com.tyxy.agent.core.Unzip.tight(info, target)) {
            final File tt = target;
            new AlertDialog.Builder(this)
                    .setTitle("空间可能不够")
                    .setMessage("解开要 " + com.tyxy.agent.core.Size.human(info.unpacked)
                            + "，这个位置只剩 " + com.tyxy.agent.core.Size.human(free) + "。\n\n"
                            + "可以清点东西再来，或者先解到别的目录；硬解也可能写到一半失败。")
                    .setPositiveButton("还是解压", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            try {
                                unzipGo(f, tt, info);
                            } catch (Throwable t) {
                            }
                        }
                    })
                    .setNegativeButton("算了", null)
                    .show();
            return;
        }
        unzipGo(f, target, info);
    }

    void unzipGo(File f, File target, com.tyxy.agent.core.Unzip.Info info) {
        boolean clash = target.isDirectory() && !emptyDir(target);
        if (clash) {
            new AlertDialog.Builder(this)
                    .setTitle("解到「" + target.getName() + "」")
                    .setMessage(info.brief() + "\n这个目录里已经有东西，同名文件怎么处理？")
                    .setItems(new String[]{"覆盖同名文件", "跳过同名文件", "都留着（自动改名）", "取消"}, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            try {
                                if (w == 0) {
                                    doUnzip(f, target, Fs.CLASH_OVER, info);
                                } else if (w == 1) {
                                    doUnzip(f, target, Fs.CLASH_SKIP, info);
                                } else if (w == 2) {
                                    doUnzip(f, target, Fs.CLASH_RENAME, info);
                                }
                            } catch (Throwable t) {
                                toast("出错了：" + t.getClass().getSimpleName());
                            }
                        }
                    })
                    .show();
            return;
        }
        doUnzip(f, target, Fs.CLASH_OVER, info);
    }

    boolean emptyDir(File d) {
        if (d == null || !d.isDirectory()) {
            return true;
        }
        File[] fs = d.listFiles();
        return fs == null || fs.length == 0;
    }

    void doUnzip(final File f, final File target, final int clash, final com.tyxy.agent.core.Unzip.Info info) {
        final com.tyxy.agent.core.Unzip.Res[] rp = new com.tyxy.agent.core.Unzip.Res[1];
        Busy.run(this, "解压 " + f.getName() + "…", new com.tyxy.agent.core.Busy.Job() {
            public void run(com.tyxy.agent.core.Busy.Handle h) {
                com.tyxy.agent.core.Unzip.Opts o = new com.tyxy.agent.core.Unzip.Opts();
                o.clash = clash;
                o.charset = info.charset == null ? "" : info.charset;
                com.tyxy.agent.core.Unzip.Res r = com.tyxy.agent.core.Unzip.run(f, target, o, new Fs.Stop() {
                    public boolean cancelled() {
                        return h.cancelled();
                    }
                }, new com.tyxy.agent.core.Unzip.P() {
                    public void at(String name, int done, int total) {
                        h.note(Busy.progress("解压中", done, total) + " · " + name);
                    }
                });
                rp[0] = r;
                StringBuilder m = new StringBuilder(r.brief());
                m.append("\n到 ").append(target.getName());
                if (r.charset != null && r.charset.length() > 0 && !"UTF-8".equals(r.charset)) {
                    m.append("\n文件名按 ").append(r.charset).append(" 解出（原包不是 UTF-8）");
                }
                if (r.root != null && r.root.length() > 0) {
                    m.append("\n包里自带顶层目录「").append(r.root).append("」，所以多套了一层，进去就到");
                }
                if (r.notes.size() > 0) {
                    m.append("\n没解的部分：");
                    int lim = Math.min(6, r.notes.size());
                    for (int i = 0; i < lim; i++) {
                        m.append("\n· ").append(r.notes.get(i));
                    }
                    if (r.notes.size() > lim) {
                        m.append("\n· 还有 ").append(r.notes.size() - lim).append(" 条同类");
                    }
                }
                if (r.err.length() > 0) {
                    h.fail(r.err);
                }
                h.note(m.toString());
            }
        }, new com.tyxy.agent.core.Busy.Done() {
            public void done(com.tyxy.agent.core.Busy.Outcome o) {
                afterBusy(o);
            }
        }, "停止");
    }

    void bigFiles() {
        final String base = cur;
        final String[] body = new String[]{""};
        Busy.run(this, "扫描大文件…", new Busy.Job() {
            public void run(Busy.Handle h) {
                ArrayList<File> big = new ArrayList<File>();
                scanBig(new File(base), big, h, 60);
                StringBuilder sb = new StringBuilder();
                if (big.isEmpty()) sb.append("本目录及下级没有超过 20MB 的文件");
                for (int i = 0; i < big.size(); i++) {
                    File f = big.get(i);
                    sb.append(sizeText(f.length())).append("  ").append(f.getAbsolutePath()).append('\n');
                }
                body[0] = sb.toString();
                h.note(big.isEmpty() ? "没有发现大文件" : "找到 " + big.size() + " 个大文件");
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                if (o.cancelled) { toast("已取消扫描"); return; }
                if (!o.ok) { toast(o.msg); return; }
                final String text = body[0];
                try {
                    new AlertDialog.Builder(FileManActivity.this)
                        .setTitle("大文件（前 60 项）")
                        .setMessage(text)
                        .setPositiveButton("复制清单", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                try { copyText(text); } catch (Throwable t) {}
                            }
                        })
                        .setNegativeButton("关闭", null)
                        .show();
                } catch (Throwable t) {
                }
            }
        }, "停止");
    }

    void scanBig(File d, ArrayList<File> out, Busy.Handle h, int cap) {
        if (d == null || out.size() >= cap || h.cancelled()) return;
        File[] ch = d.listFiles();
        if (ch == null) return;
        for (int i = 0; i < ch.length; i++) {
            if (out.size() >= cap || h.cancelled()) return;
            File f = ch[i];
            if (f == null) continue;
            if (f.isDirectory()) {
                if (f.getName().equals("Android") && d.getName().equals("0")) continue;
                scanBig(f, out, h, cap);
            } else if (f.length() > 20L * 1024 * 1024) {
                out.add(f);
            }
        }
    }

    void deepSearch() {
        final String k = search == null ? "" : search.getText().toString().trim();
        if (k.length() == 0) { toast("先在上面输入要搜的名字，再点「搜下级」"); return; }
        final String base = cur;
        deepKey = k;
        deepFrom = base;
        deepResult.clear();
        deepMode = true;
        final int dg = ++deepGen;
        deepRunning = true;
        deepMiss = 0;
        renderDeep();
        final ArrayList<Item> all = new ArrayList<Item>();
        final int[] miss = new int[] {0};
        Busy.run(this, "在 " + new File(base).getName() + " 下搜索「" + k + "」…", new Busy.Job() {
            public void run(Busy.Handle h) {
                walk(new File(base), k.toLowerCase(Locale.ROOT), all, h, 0, DEEP_MAX, dg, miss);
                String msg = all.size() >= DEEP_MAX ? "结果已到上限 " + DEEP_MAX + " 项，缩小目录或换个关键词" : "";
                if (msg.length() > 0) h.note(msg);
            }
        }, new Runnable() {
            public void run() {
                try {
                    deepRunning = false;
                    deepResult.clear();
                    deepResult.addAll(all);
                    deepMiss = miss[0];
                    int need = Math.min(deepResult.size(), ROW_MAX);
                    String tail = miss[0] > 0 ? "，" + miss[0] + " 个目录没权限已跳过" : "";
                    if (deepShown >= need && deepHead != null) {
                        deepHead.setText("← 返回 " + deepFrom + "（共 " + deepResult.size() + " 项结果" + tail + "）");
                    } else {
                        renderDeep();
                    }
                    if (miss[0] > 0) toast("另有 " + miss[0] + " 个目录没有读取权限，已跳过");
                } catch (Throwable t) {
                    Fails.add("fileman:deepdone", t);
                }
            }
        }, "停止");
    }

    void publishDeep(final int dg, final ArrayList<Item> found) {
        long now = System.currentTimeMillis();
        if (now - deepPushAt < DEEP_GAP) {
            return;
        }
        deepPushAt = now;
        final int n = Math.min(found.size(), ROW_MAX);
        runOnUiThread(new Runnable() {
            public void run() {
                try {
                    if (dg != deepGen || !deepMode || list == null || isFinishing()) return;
                    if (deepHead != null) {
                        deepHead.setText("← 返回 " + deepFrom + "（已找到 " + n + " 项，还在搜…）");
                    }
                    for (int i = deepShown; i < n; i++) {
                        list.addView(row(found.get(i), i), Style.lp(-1, -2, 0, 0, 0, Style.dp(FileManActivity.this, 8)));
                    }
                    if (n > deepShown) {
                        deepShown = n;
                    }
                } catch (Throwable t) {
                    Fails.add("fileman:deep", t);
                }
            }
        });
    }

    void walk(File d, String k, ArrayList<Item> out, Busy.Handle h, int depth, int cap, int dg, int[] miss) {
        if (d == null || depth > DEEP_DEPTH || out.size() >= cap || h.cancelled()) return;
        File[] ch = d.listFiles();
        if (ch == null) {
            if (d.isDirectory()) miss[0]++;
            return;
        }
        for (int i = 0; i < ch.length; i++) {
            if (out.size() >= cap || h.cancelled()) return;
            File f = ch[i];
            if (f == null) continue;
            String nm = f.getName();
            if (!showHidden && nm.startsWith(".")) continue;
            boolean isDir = f.isDirectory();
            if (nm.toLowerCase(Locale.ROOT).contains(k)) {
                if (isDir || pickFilter.length() == 0 || extOk(nm, pickFilter)) {
                    out.add(new Item(f, isDir));
                    publishDeep(dg, out);
                }
            }
            if (isDir) walk(f, k, out, h, depth + 1, cap, dg, miss);
        }
    }

    void askPickDir(File d) {
        new AlertDialog.Builder(this)
            .setTitle("选择目录")
            .setMessage("选择 " + d.getAbsolutePath() + " 作为目录？")
            .setPositiveButton("选这个", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) {
                    try {
                        deliverDir(d);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("进入", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) {
                    try {
                        cur = d.getAbsolutePath();
                        remember();
                        load();
                    } catch (Throwable t) {
                    }
                }
            })
            .show();
    }

    void deliverFile(File f) {
        if (f == null || !f.exists() || !f.canRead()) { toast("文件不可读：" + (f == null ? "" : f.getName())); return; }
        Uri u = FileProv.uriOf(f.getAbsolutePath());
        Intent data = new Intent();
        data.setData(u);
        data.setType(FileMime.of(f.getAbsolutePath()));
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            ClipData cd = ClipData.newUri(getContentResolver(), "file", u);
            data.setClipData(cd);
        } catch (Throwable t) {
        }
        data.putExtra(Intent.EXTRA_STREAM, u);
        data.putExtra("path", f.getAbsolutePath());
        data.putExtra("uri", u.toString());
        setResult(RESULT_OK, data);
        finish();
    }

    void deliverDir(File d) {
        if (d == null || !d.exists() || !d.isDirectory()) { toast("目录不可用"); return; }
        Uri u = FileProv.uriOf(d.getAbsolutePath());
        Intent data = new Intent();
        data.setData(u);
        data.setType("vnd.android.document/directory");
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        data.putExtra("path", d.getAbsolutePath());
        data.putExtra("uri", u.toString());
        setResult(RESULT_OK, data);
        finish();
    }

    void multiAct(int which) {
        List<String> sel = new ArrayList<String>(checked);
        if (which == 0) {
            for (Item it : currentItems()) checked.add(it.f.getAbsolutePath());
            refresh();
            return;
        }
        if (which == 1) {
            if (sel.isEmpty()) { toast("先勾选要操作的项"); return; }
            clipMode = "copy";
            clip.clear();
            clip.addAll(sel);
            toast("已复制 " + sel.size() + " 项，进到目标目录点「粘贴」");
            return;
        }
        if (which == 2) {
            if (sel.isEmpty()) { toast("先勾选要操作的项"); return; }
            clipMode = "cut";
            clip.clear();
            clip.addAll(sel);
            toast("已剪切 " + sel.size() + " 项，进到目标目录点「粘贴」");
            return;
        }
        if (which == 3) { pasteHere(); return; }
        if (which == 4) {
            if (sel.isEmpty()) { toast("先勾选要操作的项"); return; }
            confirmDelete(sel);
            return;
        }
        if (which == 5) {
            if (sel.isEmpty()) { toast("先勾选要打包的项"); return; }
            zipSel(sel);
            return;
        }
        if (sel.isEmpty()) { toast("先勾选要操作的项"); return; }
        String[] ops = {"批量重命名", "分享", "退出多选"};
        new AlertDialog.Builder(this)
            .setTitle("勾选了 " + sel.size() + " 项")
            .setItems(ops, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        List<String> now = new ArrayList<String>(checked);
                        if (w == 0) batchRename(now);
                        else if (w == 1) sharePaths(now);
                        else exitMulti();
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    void pasteHere() {
        if (clip.isEmpty()) { toast("还没有复制或剪切任何东西"); return; }
        int clash = 0;
        for (String p : clip) {
            File src = new File(p);
            if (src.exists() && new File(cur, src.getName()).exists()) clash++;
        }
        if (clash > 0) {
            String[] ops = {"跳过同名", "覆盖同名", "自动改名保留两份"};
            new AlertDialog.Builder(this)
                .setTitle(clash + " 项同名，怎么处理")
                .setItems(ops, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            doPaste(w == 0 ? Fs.CLASH_SKIP : (w == 1 ? Fs.CLASH_OVER : Fs.CLASH_RENAME));
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
            return;
        }
        doPaste(Fs.CLASH_RENAME);
    }

    void doPaste(final int clash) {
        final ArrayList<String> items = new ArrayList<String>(clip);
        final String mode = clipMode;
        final String onto = cur;
        final int[] cutDone = new int[1];
        Busy.run(this, "准备粘贴 " + items.size() + " 项", new Busy.Job() {
            public void run(Busy.Handle h) {
                int[] cnt = new int[]{0, 0, 0};
                long[] bytes = new long[1];
                Fs.Stop st = new Fs.Stop() {
                    public boolean cancelled() {
                        return h.cancelled();
                    }
                };
                for (int i = 0; i < items.size(); i++) {
                    if (h.cancelled()) break;
                    String p = items.get(i);
                    File src = new File(p);
                    h.note(Busy.progress("粘贴中", i + 1, items.size()) + " · " + src.getName());
                    if (!src.exists()) { cnt[2]++; continue; }
                    if ("cut".equals(mode)) {
                        File dst = new File(onto, src.getName());
                        if (dst.exists()) {
                            if (clash == Fs.CLASH_SKIP) { cnt[1]++; continue; }
                            if (clash == Fs.CLASH_OVER) Fs.wipe(dst);
                            else dst = new File(onto, Fs.unique(new File(onto), src.getName()));
                        }
                        String r = Fs.mv(src.getAbsolutePath(), dst.getAbsolutePath());
                        if (r != null && r.startsWith("error")) cnt[2]++;
                        else { cnt[0]++; cutDone[0]++; }
                    } else {
                        Fs.cpInto(src, new File(onto), clash, cnt, st, bytes);
                    }
                }
                String msg = "粘贴完成：成功 " + cnt[0] + " 项"
                        + (cnt[1] > 0 ? " · 跳过 " + cnt[1] : "")
                        + (cnt[2] > 0 ? " · 失败 " + cnt[2] : "")
                        + (bytes[0] > 0 ? " · " + sizeText(bytes[0]) : "");
                h.note(msg);
                if (cnt[2] > 0) h.fail(msg);
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                if (cutDone[0] > 0) { clip.clear(); clipMode = ""; }
                afterBusy(o);
            }
        }, "停止");
    }

    void confirmDelete(final List<String> sel) {
        int dirs = 0;
        for (String p : sel) if (new File(p).isDirectory()) dirs++;
        new AlertDialog.Builder(this)
            .setTitle("删除")
            .setMessage("删除选中的 " + sel.size() + " 项" + (dirs > 0 ? "（其中 " + dirs + " 个目录会连子项一起删）" : "") + "？不可恢复。")
            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        doDelete(sel);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void doDelete(final List<String> sel) {
        Busy.run(this, "删除 " + sel.size() + " 项", new Busy.Job() {
            public void run(Busy.Handle h) {
                int ok = 0;
                int fail = 0;
                for (int i = 0; i < sel.size(); i++) {
                    if (h.cancelled()) break;
                    String p = sel.get(i);
                    h.note(Busy.progress("删除中", i + 1, sel.size()) + " · " + new File(p).getName());
                    File f = new File(p);
                    if (!f.exists()) { fail++; continue; }
                    boolean good;
                    if (f.isDirectory()) {
                        String r = Fs.rmdir(p, true);
                        good = r == null || !r.startsWith("error");
                    } else {
                        good = f.delete();
                    }
                    if (good) ok++;
                    else fail++;
                }
                String msg = "已删除 " + ok + " 项" + (fail > 0 ? " · 失败 " + fail : "");
                h.note(msg);
                if (fail > 0) h.fail(msg);
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                afterBusy(o);
            }
        }, "停止");
    }

    void sharePaths(List<String> sel) {
        StringBuilder sb = new StringBuilder();
        for (String p : sel) sb.append(p).append(",");
        String paths = sb.toString();
        String r = Share.share(this, paths, "", "", "发给谁");
        toast(r);
    }

    void newHere() {
        String[] ops = {"新建文件", "新建目录"};
        new AlertDialog.Builder(this)
            .setTitle("新建到当前目录")
            .setItems(ops, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, final int w) {
                    try {
                        final boolean isDir = w == 1;
                        final EditText ed = new EditText(FileManActivity.this);
                        new AlertDialog.Builder(FileManActivity.this)
                            .setTitle(isDir ? "新建目录" : "新建文件")
                            .setView(ed)
                            .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int z) {
                                    try {
                                        String nm = ed.getText().toString().trim();
                                        if (nm.length() == 0 || nm.contains("/")) { toast("名字不合法"); return; }
                                        File f = new File(cur, nm);
                                        if (f.exists()) { toast("同名已存在"); return; }
                                        boolean ok = isDir ? f.mkdirs() : touch(f);
                                        toast(ok ? "已新建 " + nm : "创建失败");
                                        load();
                                    } catch (Throwable t) {
                                    }
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                    } catch (Throwable t) {
                    }
                }
            })
            .show();
    }

    boolean touch(File f) {
        try {
            new FileOutputStream(f).close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    void fileMenu(File f) {
        final File ff = f;
        final boolean dir = ff.isDirectory();
        final String[] ops = dir
                ? new String[]{"进入", "复制完整路径", "查看信息", "改名", "复制", "剪切", "删除", "分享"}
                : new String[]{"打开", "复制完整路径", "查看信息 / 哈希", "改名", "复制", "剪切", "删除", "分享", "复制到别的目录", "查看压缩包内容"};
        new AlertDialog.Builder(this)
            .setTitle(ff.getName())
            .setItems(ops, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        if (w == 0) {
                            if (dir) cur = ff.getAbsolutePath();
                            else openFile(ff);
                            if (dir) { remember(); load(); }
                        } else if (w == 1) copyText(ff.getAbsolutePath());
                        else if (w == 2) infoDlg(ff);
                        else if (w == 3) renameDlg(ff);
                        else if (w == 4) { clipMode = "copy"; clip.clear(); clip.add(ff.getAbsolutePath()); toast("已复制，进目标目录点「粘贴」"); }
                        else if (w == 5) { clipMode = "cut"; clip.clear(); clip.add(ff.getAbsolutePath()); toast("已剪切，进目标目录点「粘贴」"); }
                        else if (w == 6) confirmDelete(java.util.Collections.singletonList(ff.getAbsolutePath()));
                        else if (w == 7) toast(Share.share(FileManActivity.this, ff.getAbsolutePath(), "", "", "发给谁"));
                        else if (w == 8) copyHere(ff);
                        else if (w == 9) zipView(ff);
                    } catch (Throwable t) {
                    }
                }
            })
            .show();
    }

    void zipView(final File f) {
        if (f == null || !f.isFile()) {
            toast("这个不是文件");
            return;
        }
        final String[] body = new String[]{""};
        Busy.run(this, "读 " + f.getName() + " 的目录…", new Busy.Job() {
            public void run(Busy.Handle h) {
                com.tyxy.agent.core.Unzip.Info in = com.tyxy.agent.core.Unzip.probe(f);
                if (!in.ok()) {
                    h.note("打不开：" + in.err + "（可能没下载完，或者不是 zip 系的包）");
                    h.fail("打不开：" + in.err);
                    return;
                }
                com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(f);
                if (!it.ok()) {
                    h.note("打不开：" + it.info.err);
                    h.fail("打不开：" + it.info.err);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try {
                    sb.append(com.tyxy.agent.core.Unzip.listing(it, 200));
                } catch (Throwable t) {
                } finally {
                    it.close();
                }
                body[0] = sb.toString();
                h.note(body[0]);
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                if (o.cancelled) {
                    toast("已取消");
                    return;
                }
                if (!o.ok) {
                    toast(o.msg);
                    return;
                }
                try {
                    new AlertDialog.Builder(FileManActivity.this)
                        .setTitle("包里有什么 · " + f.getName())
                        .setMessage(body[0])
                        .setPositiveButton("复制清单", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                try {
                                    copyText(body[0]);
                                } catch (Throwable t) {
                                }
                            }
                        })
                        .setNegativeButton("关闭", null)
                        .show();
                } catch (Throwable t) {
                }
            }
        }, "停止");
    }

    void copyHere(final File src) {
        final EditText ed = new EditText(this);
        ed.setText(cur);
        ed.setSingleLine(true);
        new AlertDialog.Builder(this)
            .setTitle("把 " + src.getName() + " 复制到")
            .setView(ed)
            .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        final String dst = ed.getText().toString().trim();
                        File dir = new File(dst);
                        if (!dir.isDirectory()) { toast("目标不是目录：" + dst); return; }
                        Busy.run(FileManActivity.this, "复制中…", new Busy.Job() {
                            public void run(Busy.Handle h) {
                                int[] cnt = new int[]{0, 0, 0};
                                long[] bytes = new long[1];
                                Fs.cpInto(src, new File(dst), Fs.CLASH_RENAME, cnt, new Fs.Stop() {
                                    public boolean cancelled() {
                                        return h.cancelled();
                                    }
                                }, bytes);
                                String msg = cnt[0] > 0
                                        ? "已复制到 " + dst + "（" + sizeText(bytes[0]) + "）"
                                        : "复制失败（目标不可写或空间不足）";
                                h.note(msg);
                                if (cnt[0] == 0) h.fail(msg);
                            }
                        }, new Busy.Done() {
                            public void done(Busy.Outcome o) {
                                afterBusy(o);
                            }
                        }, "停止");
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void infoDlg(final File f) {
        final boolean dir = f.isDirectory();
        final int[] files = new int[1];
        final long[] bytes = new long[1];
        final long sizeNow = dir ? 0 : f.length();
        Busy.run(this, "读 " + f.getName() + " 的信息…", new Busy.Job() {
            public void run(Busy.Handle h) {
                Fs.Stop st = new Fs.Stop() {
                    public boolean cancelled() {
                        return h.cancelled();
                    }
                };
                String md = "";
                String sha = "";
                if (dir) {
                    h.note("统计目录大小…");
                    bytes[0] = 0;
                    Fs.sizeOf(f, st, bytes, files);
                    if (h.cancelled()) return;
                } else {
                    h.note("算 md5…");
                    md = Fs.hash(f.getAbsolutePath(), "md5", st);
                    if (h.cancelled()) return;
                    if (md.startsWith("error")) { h.fail(md.substring(7)); return; }
                    h.note("算 sha1…");
                    sha = Fs.hash(f.getAbsolutePath(), "sha1", st);
                    if (h.cancelled()) return;
                }
                String kids = dir ? "\n子项：" + files[0] + " 个文件" : "";
                String perm = (f.canRead() ? "可读 " : "不可读 ") + (f.canWrite() ? "可写" : "只读");
                String body = "路径：" + f.getAbsolutePath()
                        + "\n大小：" + (dir ? sizeText(bytes[0]) + "（含下级）" : sizeText(sizeNow))
                        + "\n修改：" + timeText(f.lastModified())
                        + "\n权限：" + perm + kids
                        + (md.length() > 0 ? "\n\n" + md : "")
                        + (sha.length() > 0 ? "\n" + sha : "");
                h.note(body);
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                if (o.cancelled) { toast("已取消"); return; }
                if (!o.ok) { toast(o.msg); return; }
                final String body = o.msg;
                try {
                    new AlertDialog.Builder(FileManActivity.this)
                        .setTitle("文件信息")
                        .setMessage(body)
                        .setPositiveButton("复制信息", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) {
                                try {
                                    copyText(body);
                                } catch (Throwable t) {
                                }
                            }
                        })
                        .setNegativeButton("关闭", null)
                        .show();
                } catch (Throwable t) {
                }
            }
        }, "停止");
    }

    void renameDlg(final File f) {
        final EditText ed = new EditText(this);
        ed.setText(f.getName());
        new AlertDialog.Builder(this)
            .setTitle("改名")
            .setView(ed)
            .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        String nm = ed.getText().toString().trim();
                        if (nm.length() == 0 || nm.contains("/")) { toast("名字不合法"); return; }
                        File dst = new File(f.getParentFile(), nm);
                        if (dst.exists()) { toast("同名已存在"); return; }
                        if (f.renameTo(dst)) toast("已改名"); else toast("改名失败");
                        refresh();
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void copyText(String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("file", s));
        toast("已复制");
    }

    void say(Busy.Outcome o) {
        if (o == null) {
            return;
        }
        if (o.cancelled) {
            toast("已取消，已处理的项保留");
            return;
        }
        String m = o.msg == null ? "" : o.msg.trim();
        if (o.ok) toast(m.length() > 0 ? m : "完成");
        else toast(m.length() > 0 ? m : "操作失败");
    }

    void afterBusy(Busy.Outcome o) {
        say(o);
        if (multi) exitMulti();
        else load();
    }

    void zipSel(final List<String> sel) {
        if (sel == null || sel.isEmpty()) {
            toast("先勾选要打包的项");
            return;
        }
        String base = sel.size() == 1 ? new File(sel.get(0)).getName() : new File(cur).getName();
        final File out = new File(cur, Fs.unique(new File(cur), base + ".zip"));
        new AlertDialog.Builder(this)
            .setTitle("打包成 zip")
            .setMessage("把勾选的 " + sel.size() + " 项打包到\n" + out.getAbsolutePath() + "？")
            .setPositiveButton("开始", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        doZip(sel, out);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void zipHere() {
        File d = new File(cur);
        File up = d.getParentFile();
        if (!d.isDirectory()) {
            toast("当前不是目录");
            return;
        }
        if (up == null || !up.exists()) {
            toast("已在存储根目录，没有上级可放压缩包");
            return;
        }
        final File out = new File(up, Fs.unique(up, d.getName() + ".zip"));
        final ArrayList<String> one = new ArrayList<String>();
        one.add(d.getAbsolutePath());
        new AlertDialog.Builder(this)
            .setTitle("打包当前目录")
            .setMessage("把整个「" + d.getName() + "」打包到\n" + out.getAbsolutePath() + "？")
            .setPositiveButton("开始", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dd, int w) {
                    try {
                        doZip(one, out);
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void doZip(final List<String> sel, final File out) {
        final ArrayList<File> srcs = new ArrayList<File>();
        for (String p : sel) {
            File f = new File(p);
            if (f.exists()) srcs.add(f);
        }
        if (srcs.isEmpty()) {
            toast("要打包的项都不存在了");
            return;
        }
        Busy.run(this, "打包 " + srcs.size() + " 项", new Busy.Job() {
            public void run(Busy.Handle h) {
                int[] cnt = new int[]{0};
                long[] bytes = new long[1];
                Fs.Stop st = new Fs.Stop() {
                    public boolean cancelled() {
                        return h.cancelled();
                    }
                };
                String r = Fs.zipMany(srcs, out, st, cnt, bytes);
                if (r.startsWith("error")) {
                    String why = r.substring(7);
                    h.note(why);
                    h.fail(why);
                    return;
                }
                h.note(r);
            }
        }, new Busy.Done() {
            public void done(Busy.Outcome o) {
                afterBusy(o);
            }
        }, "停止");
    }

    String renameTarget(String pattern, String name, int idx, int total) {
        String nm = name == null ? "" : name;
        String stem = nm;
        String ext = "";
        int d = nm.lastIndexOf('.');
        if (d > 0 && d < nm.length() - 1) {
            stem = nm.substring(0, d);
            ext = nm.substring(d);
        }
        String num = String.valueOf(idx);
        int w = String.valueOf(total).length();
        while (num.length() < w) {
            num = "0" + num;
        }
        String p = pattern == null ? "" : pattern;
        String out = p.replace("{n}", num).replace("{name}", stem).replace("{ext}", ext.length() > 1 ? ext.substring(1) : "");
        if (out.trim().length() == 0) out = stem;
        if (ext.length() > 0 && !out.toLowerCase(Locale.ROOT).endsWith(ext.toLowerCase(Locale.ROOT))) {
            out = out + ext;
        }
        return out.trim();
    }

    void previewRename(List<String> list, String pattern, TextView pv) {
        StringBuilder sb = new StringBuilder();
        int show = Math.min(list.size(), 4);
        for (int i = 0; i < show; i++) {
            String nm = new File(list.get(i)).getName();
            sb.append(nm).append("  →  ").append(renameTarget(pattern, nm, i + 1, list.size())).append('\n');
        }
        if (list.size() > show) sb.append("… 共 ").append(list.size()).append(" 项\n");
        sb.append("{name}=原名  {n}=序号  {ext}=扩展名");
        pv.setText(sb.toString());
    }

    void batchRename(final List<String> sel) {
        if (sel == null || sel.isEmpty()) {
            toast("先勾选要改名的项");
            return;
        }
        final ArrayList<String> list = new ArrayList<String>(sel);
        Collections.sort(list, new Comparator<String>() {
            public int compare(String a, String b) {
                return new File(a).getName().compareToIgnoreCase(new File(b).getName());
            }
        });
        final EditText ed = new EditText(this);
        ed.setSingleLine(true);
        ed.setText("新名字{n}");
        final TextView pv = new TextView(this);
        pv.setTextSize(12f);
        pv.setTextColor(0xFFB9C4CF);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(ed, Style.lp(-1, -2, 18, 8, 18, 0));
        box.addView(pv, Style.lp(-1, -2, 18, 4, 18, 10));
        ed.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable e) {
                try {
                    previewRename(list, ed.getText().toString(), pv);
                } catch (Throwable t) {
                }
            }
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {
            }
            public void onTextChanged(CharSequence c, int a, int b, int d) {
            }
        });
        new AlertDialog.Builder(this)
            .setTitle("批量重命名 " + list.size() + " 项")
            .setView(box)
            .setPositiveButton("执行", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        doRename(list, ed.getText().toString());
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
        previewRename(list, ed.getText().toString(), pv);
    }

    void doRename(final List<String> list, final String pattern) {
        if (pattern == null || pattern.trim().length() == 0) {
            toast("模板不能为空");
            return;
        }
        final ArrayList<File> src = new ArrayList<File>();
        final ArrayList<File> dst = new ArrayList<File>();
        final HashSet<String> used = new HashSet<String>();
        for (int i = 0; i < list.size(); i++) {
            File f = new File(list.get(i));
            String t = renameTarget(pattern, f.getName(), i + 1, list.size());
            if (t.length() == 0 || t.contains("/")) {
                toast("第 " + (i + 1) + " 项名字不合法：" + t);
                return;
            }
            File to = new File(f.getParentFile(), t);
            if (to.getAbsolutePath().equals(f.getAbsolutePath())) continue;
            if (to.exists() || used.contains(to.getAbsolutePath())) {
                toast("名字撞车：" + t + "，换模板或先挪走同名项");
                return;
            }
            used.add(to.getAbsolutePath());
            src.add(f);
            dst.add(to);
        }
        if (src.isEmpty()) {
            toast("新名字和原名一样，没有可改的");
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("确认改名")
            .setMessage("将改名 " + src.size() + " 项，确定？")
            .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        Busy.run(FileManActivity.this, "批量重命名 " + src.size() + " 项", new Busy.Job() {
                            public void run(Busy.Handle h) {
                                int ok = 0;
                                int fail = 0;
                                for (int i = 0; i < src.size(); i++) {
                                    if (h.cancelled()) break;
                                    File a = src.get(i);
                                    File b = dst.get(i);
                                    h.note(Busy.progress("改名中", i + 1, src.size()) + " · " + a.getName());
                                    if (a.renameTo(b)) ok++;
                                    else fail++;
                                }
                                String msg = "改名完成：成功 " + ok + " 项" + (fail > 0 ? " · 失败 " + fail : "");
                                h.note(msg);
                                if (fail > 0) h.fail(msg);
                            }
                        }, new Busy.Done() {
                            public void done(Busy.Outcome o) {
                                afterBusy(o);
                            }
                        }, "停止");
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    void onBack() {
        if (multi) { exitMulti(); return; }
        if (deepMode) { deepMode = false; load(); return; }
        if (searchBar.getVisibility() == View.VISIBLE && key != null && key.length() > 0) {
            key = "";
            search.setText("");
            load();
            return;
        }
        File curF = new File(cur);
        List<File> rs = roots();
        for (File r : rs) {
            if (cur.equals(r.getAbsolutePath())) { finish(); return; }
        }
        File parent = curF.getParentFile();
        if (parent != null) {
            cur = parent.getAbsolutePath();
            remember();
            load();
        } else finish();
    }

    @Override
    public void onBackPressed() {
        onBack();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingInstall != null && Installer.canInstall(this)) {
            File f = pendingInstall;
            pendingInstall = null;
            launchInstaller(f);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        try {
            super.onActivityResult(req, res, data);
            if (req == REQ_INSTALL_AUTH) {
                File f = pendingInstall;
                pendingInstall = null;
                if (f == null) return;
                if (Installer.canInstall(this)) {
                    launchInstaller(f);
                } else {
                    toast("仍未授权，安装已取消");
                }
                return;
            }
            if (res != RESULT_OK) return;
            if (req == REQ_SAF) { onSafResult(data, true); return; }
            if (req == REQ_SAF_DOC) { onSafResult(data, false); }
        } catch (Throwable t) {
        }
    }
}
