package com.tyxy.agent;

import android.app.Activity;
import android.app.AlertDialog;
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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.tyxy.agent.core.Installer;

public class FileManActivity extends Activity {

    static final class Item {
        File f;
        boolean dir;
        Item(File f, boolean dir) { this.f = f; this.dir = dir; }
    }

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

    LinearLayout list;
    TextView crumb;
    TextView title;
    TextView upBtn;
    TextView exitBtn;
    EditText search;
    LinearLayout topBar;
    LinearLayout multiBar;
    LinearLayout searchBar;
    ScrollView scroll;
    boolean storedDenied = false;

    static final String[] TEXT_EXT = {
        "txt", "md", "json", "js", "webmini", "yml", "yaml", "xml", "csv", "log",
        "ini", "conf", "properties", "sh", "bash", "css", "py", "java", "kt", "c",
        "h", "go", "rs", "toml", "cfg", "env", "sql", "bat", "lua", "yml"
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

        if (!Perm.allFiles(this)) {
            storedDenied = true;
        }

        File start = Environment.getExternalStorageDirectory();
        if (start == null || !start.isDirectory()) {
            File alt = new File("/storage/emulated/0");
            cur = alt.isDirectory() ? alt.getAbsolutePath() : "/storage";
        } else {
            cur = start.getAbsolutePath();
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
            android.widget.LinearLayout permBar = new android.widget.LinearLayout(this);
            permBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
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

        android.widget.LinearLayout crumbRow = new android.widget.LinearLayout(this);
        crumbRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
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

        android.widget.LinearLayout opRow = new android.widget.LinearLayout(this);
        opRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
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
        TextView safBtn = Style.button(this, "授权目录", false);
        safBtn.setTextSize(12f);
        Style.press(safBtn);
        safBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    pickSafTree();
                } catch (Throwable t) {
                }
            }
        });
        TextView safMgr = Style.button(this, "授权管理", false);
        safMgr.setTextSize(12f);
        Style.press(safMgr);
        safMgr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) {
                try {
                    safMgrDlg();
                } catch (Throwable t) {
                }
            }
        });
        opRow.addView(nav, Style.lp(-2, -2, 0, 0, 0, 0));
        opRow.addView(nb, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        opRow.addView(safBtn, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
        opRow.addView(safMgr, Style.lp(-2, -2, 0, 0, Style.dp(this, 10), 0));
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
                    load();
                } catch (Throwable t) {
                }
            }
        });
        searchBar.addView(sbOk, Style.lp(-2, -2, 0, 0, 0, 0));
        searchBar.setVisibility(View.VISIBLE);
        page.addView(searchBar, Style.lp(-1, -2, 0, 0, 0, 0));

        scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, Style.lp(-1, -2, 0, 0, 0, 0));
        page.addView(scroll, Style.lp(-1, -1, 0, 0, 0, 0));

        multiBar = new LinearLayout(this);
        multiBar.setOrientation(LinearLayout.HORIZONTAL);
        multiBar.setPadding(Style.dp(this, 10), Style.dp(this, 8), Style.dp(this, 10), Style.dp(this, 8));
        multiBar.setBackgroundColor(Style.BG2);
        String[] acts = {"全选", "复制", "剪切", "粘贴", "删除", "分享", "退出"};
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
        cur = f.getAbsolutePath();
        key = "";
        if (search != null) search.setText("");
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
        if (isAtRoot()) { toast("已经在最上层"); return; }
        File parent = new File(cur).getParentFile();
        if (parent == null) { finish(); return; }
        cur = parent.getAbsolutePath();
        key = "";
        if (search != null) search.setText("");
        load();
    }

    void refreshNavState() {
        if (upBtn == null) return;
        boolean root = isAtRoot();
        upBtn.setEnabled(!root);
        upBtn.setAlpha(root ? 0.4f : 1f);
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
            toast("还没有授权目录，点「授权目录」选一个");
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
        if (tree) {
            try {
                getContentResolver().takePersistableUriPermission(u, flags);
                persisted = true;
            } catch (Throwable t) { }
        } else {
            try {
                getContentResolver().takePersistableUriPermission(u, flags);
                persisted = true;
            } catch (Throwable t) { }
        }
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
                        if ("__favcur__".equals(sel)) { toggleFav(cur); load(); return; }
                        if (sel.startsWith("__saf__")) {
                            String uu = sel.substring(7);
                            String pp = uriToPath(uu);
                            if (pp.length() > 0 && new File(pp).isDirectory()) { goDir(pp); }
                            else { toast("该授权目录无法按路径进入，去「授权管理」复制地址"); }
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
            if (!isDir && pickFilter.length() > 0 && !extOk(f.getName(), pickFilter)) continue;
            if (byKey && k.length() > 0 && !f.getName().toLowerCase(Locale.ROOT).contains(k)) continue;
            items.add(new Item(f, isDir));
        }
        return items;
    }

    void load() {
        if (title != null) title.setText("文件管理");
    List<Item> items = collect(true);
    Collections.sort(items, new Comparator<Item>() {
        public int compare(Item a, Item b) {
            if (a.dir != b.dir) return a.dir ? -1 : 1;
            return a.f.getName().compareToIgnoreCase(b.f.getName());
        }
    });
    render(items);
    crumb.setText(crumbText());
    refreshNavState();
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
        list.removeAllViews();
    if (pick.length() > 0) {
        TextView tip = Style.label(this, pick.equals("dir") ? "点目录进入，底部可选择当前目录" : "点一个文件即可选中", 11.5f, Style.SUB);
        tip.setPadding(Style.dp(this, 16), Style.dp(this, 8), Style.dp(this, 16), 0);
        list.addView(tip, Style.lp(-1, -2, 0, 0, 0, 0));
    }
    if (items.isEmpty()) {
        boolean denied = !Perm.allFiles(this);
        TextView e = Style.label(this, denied ? "未授予全部存储权限，目录与文件可能读不到，点此去授权" : "这里是空的", 13f, Style.SUB);
        e.setPadding(Style.dp(this, 16), Style.dp(this, 24), 0, 0);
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
    for (int i = 0; i < items.size(); i++) {
        list.addView(row(items.get(i), i), Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
    }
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
        String sub = it.dir ? dirSub(it.f) : sizeText(it.f.length()) + " · " + timeText(it.f.lastModified());
        TextView s = Style.label(this, sub, 11.5f, Style.SUB);
        mid.addView(s, Style.lp(-1, -2, 0, Style.dp(this, 3), 0, 0));
        card.addView(mid, Style.lpw(-1, -2, 0, 0, 0, 0, 1f));

        if (multi) {
            TextView ck = Style.label(this, checked.contains(it.f.getAbsolutePath()) ? "☑" : "☐", 16f, Style.ACC);
            ck.setPadding(Style.dp(this, 8), Style.dp(this, 12), Style.dp(this, 12), Style.dp(this, 12));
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
        for (String t : TEXT_EXT) if (e.equals(t)) return true;
        return false;
    }

    String dirSub(File d) {
        File[] ch = d.listFiles();
        int n = ch == null ? 0 : ch.length;
        return n + " 项";
    }

    String sizeText(long len) {
        return com.tyxy.agent.core.Size.human(len);
    }

    String timeText(long t) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(t));
    }

    void rowClick(Item it) {
        if (multi) {
            toggle(it.f.getAbsolutePath());
            return;
        }
        if (it.f == null || !it.f.exists()) { toast("该项已不存在"); return; }
        if (it.dir) {
            if (!it.f.isDirectory()) { toast("不是目录：" + it.f.getName()); return; }
            if (pick.equals("dir")) {
                askPickDir(it.f);
                return;
            }
            cur = it.f.getAbsolutePath();
            key = "";
            if (search != null) search.setText("");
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

    void toggle(String path) {
        if (checked.contains(path)) checked.remove(path);
        else checked.add(path);
    refresh();
    }

    void enterMulti() {
        multi = true;
    checked.clear();
    multiBar.setVisibility(View.VISIBLE);
    }

    void exitMulti() {
        multi = false;
    checked.clear();
    clip.clear();
    clipMode = "";
    multiBar.setVisibility(View.GONE);
    refresh();
    }

    void refresh() {
    load();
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
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            text = new String(readAll(in), "UTF-8");
        } catch (Throwable t) {
            toast("读不了：" + t);
            return;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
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
        File bak = new File(f.getParentFile(), f.getName() + ".bak");
        FileInputStream old = null;
        FileOutputStream ob = null;
        FileOutputStream out = null;
        try {
            old = new FileInputStream(f);
            ob = new FileOutputStream(bak);
            byte[] buf = new byte[8192];
            int n;
            while ((n = old.read(buf)) > 0) ob.write(buf, 0, n);
            out = new FileOutputStream(f, false);
            out.write(text.getBytes("UTF-8"));
            toast("已保存（备份 " + bak.getName() + "）");
        } catch (Throwable t) {
            toast("写不回：" + t);
        } finally {
            if (old != null) try { old.close(); } catch (Throwable x) { }
            if (ob != null) try { ob.close(); } catch (Throwable x) { }
            if (out != null) try { out.close(); } catch (Throwable x) { }
        }
    }

    void unzip(File f) {
        File target = new File(f.getParentFile(), f.getName().replaceAll("\\.zip$", ""));
        boolean existed = target.exists();
        if (!existed) target.mkdirs();
        ZipFile zf = null;
        try {
            zf = new ZipFile(f);
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            int cnt = 0;
            String root = target.getCanonicalPath();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                File out = new File(target, e.getName());
                String op = out.getCanonicalPath();
                if (!op.startsWith(root + File.separator) && !op.equals(root)) {
                    continue;
                }
                if (e.isDirectory()) { out.mkdirs(); continue; }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                java.io.InputStream in = null;
                FileOutputStream o = null;
                try {
                    in = zf.getInputStream(e);
                    o = new FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                    cnt++;
                } finally {
                    if (in != null) try { in.close(); } catch (Throwable x) { }
                    if (o != null) try { o.close(); } catch (Throwable x) { }
                }
            }
            toast("已解压 " + cnt + " 项到 " + target.getName());
        } catch (Throwable t) {
            if (!existed) deleteDir(target);
            toast("解压失败（可能是加密压缩包，内置解压不支持密码）：" + t);
        } finally {
            if (zf != null) try { zf.close(); } catch (Throwable t) { }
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
                        load();
                    } catch (Throwable t) {
                    }
                }
            })
            .show();
    }

    void deliverFile(File f) {
        if (f == null || !f.exists() || !f.canRead()) { toast("文件不可读：" + (f == null ? "" : f.getName())); return; }
        android.net.Uri u = FileProv.uriOf(f.getAbsolutePath());
        Intent data = new Intent();
        data.setData(u);
        data.putExtra(android.content.Intent.EXTRA_STREAM, u);
        data.putExtra("path", f.getAbsolutePath());
        data.putExtra("uri", u.toString());
        setResult(RESULT_OK, data);
        finish();
    }

    void deliverDir(File d) {
        if (d == null || !d.exists() || !d.isDirectory()) { toast("目录不可用"); return; }
        android.net.Uri u = FileProv.uriOf(d.getAbsolutePath());
        Intent data = new Intent();
        data.setData(u);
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
        if (sel.isEmpty()) { toast("先勾选要操作的项"); return; }
        if (which == 1) { clipMode = "copy"; clip.clear(); clip.addAll(sel); toast("已复制 " + sel.size() + " 项"); }
        else if (which == 2) { clipMode = "cut"; clip.clear(); clip.addAll(sel); toast("已剪切 " + sel.size() + " 项"); }
        else if (which == 3) pasteHere();
        else if (which == 4) confirmDelete(sel);
        else if (which == 5) sharePaths(sel);
        else if (which == 6) exitMulti();
    }

    List<Item> currentItems() {
        return collect(false);
    }

    void pasteHere() {
        if (clip.isEmpty()) { toast("剪贴板是空的"); return; }
        int ok = 0;
        for (String p : clip) {
            File src = new File(p);
            if (!src.exists()) continue;
            File dst = new File(cur, src.getName());
            if (dst.exists()) { continue; }
    if ("cut".equals(clipMode)) {
                Fs.mv(p, dst.getAbsolutePath());
            } else {
                Fs.cp(p, dst.getAbsolutePath());
            }
            ok++;
        }
        if ("cut".equals(clipMode)) { clip.clear(); clipMode = ""; }
        toast("粘贴完成 " + ok + " 项");
        refresh();
    }

    void confirmDelete(final List<String> sel) {
        new AlertDialog.Builder(this)
            .setTitle("删除")
            .setMessage("删除选中的 " + sel.size() + " 项？不可恢复。")
            .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    try {
                        int n = 0;
                        for (String p : sel) {
                            File f = new File(p);
                            if (f.isDirectory()) { Fs.rmdir(p, true); }
                            else { f.delete(); }
                            n++;
                        }
                        toast("已删除 " + n + " 项");
                        exitMulti();
                    } catch (Throwable t) {
                    }
                }
            })
            .setNegativeButton("取消", null)
            .show();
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
    String[] ops = {"打开", "复制完整路径", "查看信息 / 哈希", "改名", "复制", "剪切", "删除", "分享"};
    new AlertDialog.Builder(this)
        .setTitle(ff.getName())
        .setItems(ops, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                try {
                    if (w == 0) openFile(ff);
                    else if (w == 1) copyText(ff.getAbsolutePath());
                    else if (w == 2) infoDlg(ff);
                    else if (w == 3) renameDlg(ff);
                    else if (w == 4) { clipMode = "copy"; clip.clear(); clip.add(ff.getAbsolutePath()); }
                    else if (w == 5) { clipMode = "cut"; clip.clear(); clip.add(ff.getAbsolutePath()); }
                    else if (w == 6) confirmDelete(java.util.Collections.singletonList(ff.getAbsolutePath()));
                    else if (w == 7) toast(Share.share(FileManActivity.this, ff.getAbsolutePath(), "", "", "发给谁"));
                } catch (Throwable t) {
                }
            }
        })
        .show();
    }

    void infoDlg(final File f) {
        final boolean dir = f.isDirectory();
        final AlertDialog[] hold = new AlertDialog[1];
        AlertDialog.Builder p = new AlertDialog.Builder(this)
            .setTitle("文件信息").setMessage("正在计算哈希…").setCancelable(true);
        hold[0] = p.show();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                String md = dir ? "目录不计算哈希" : Fs.hash(f.getAbsolutePath(), null, "md5");
                String sha = dir ? "" : Fs.hash(f.getAbsolutePath(), null, "sha1");
                final String body = "路径：" + f.getAbsolutePath()
                        + "\n大小：" + (dir ? "目录" : sizeText(f.length()))
                        + "\n修改：" + timeText(f.lastModified())
                        + "\n\n" + md + (sha.length() > 0 ? "\n" + sha : "");
                com.tyxy.agent.core.Pool.ui(new Runnable() {
                    public void run() {
                        try {
                            if (hold[0] != null) { try { hold[0].dismiss(); } catch (Throwable x) { } }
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
                });
            }
        }, "fileman-hash");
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
        cm.setPrimaryClip(android.content.ClipData.newPlainText("file", s));
        toast("已复制");
    }

    void deleteDir(File f) {
    if (f.isDirectory()) {
        File[] ch = f.listFiles();
        if (ch != null) for (File c : ch) deleteDir(c);
    }
    f.delete();
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    void onBack() {
        if (multi) { exitMulti(); return; }
    if (searchBar.getVisibility() == View.VISIBLE) { searchBar.setVisibility(View.GONE); return; }
    File curF = new File(cur);
    List<File> rs = roots();
    for (File r : rs) {
        if (cur.equals(r.getAbsolutePath())) { finish(); return; }
    }
    File parent = curF.getParentFile();
    if (parent != null) { cur = parent.getAbsolutePath(); load(); }
    else finish();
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
