package com.tyxy.agent;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class Export {

    public static File ledger(Context c) {
        return new File(c.getFilesDir(), "ledger.jsonl");
    }

    public static int count(Context c) {
        try {
            RandomAccessFile f = new RandomAccessFile(ledger(c), "r");
            int n = 0;
            while (f.readLine() != null) {
                n++;
            }
            f.close();
            return n;
        } catch (Throwable t) {
            return 0;
        }
    }

    static ArrayList<JSONObject> rows(Context c, int limit) {
        ArrayList<JSONObject> out = new ArrayList<JSONObject>();
        try {
            RandomAccessFile f = new RandomAccessFile(ledger(c), "r");
            String line;
            while ((line = f.readLine()) != null) {
                if (line.trim().length() == 0) {
                    continue;
                }
                try {
                    out.add(new JSONObject(line));
                } catch (Throwable t) {
                }
            }
            f.close();
        } catch (Throwable t) {
        }
        if (limit > 0 && out.size() > limit) {
            ArrayList<JSONObject> cut = new ArrayList<JSONObject>();
            for (int i = out.size() - limit; i < out.size(); i++) {
                cut.add(out.get(i));
            }
            return cut;
        }
        return out;
    }

    public static String chainMd(Context c, int limit) {
        ArrayList<JSONObject> rs = rows(c, limit);
        if (rs.isEmpty()) {
            return "";
        }
        int ok = 0;
        long ms = 0;
        for (int i = 0; i < rs.size(); i++) {
            if (rs.get(i).optBoolean("ok", false)) {
                ok++;
            }
            ms += rs.get(i).optLong("ms", 0);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("## 附：AI 执行命令链\n\n");
        sb.append("- 条数：").append(rs.size()).append("　成功：").append(ok)
                .append("　失败：").append(rs.size() - ok)
                .append("　累计耗时：").append(ms / 1000).append(" 秒\n");
        sb.append("- 说明：下面按执行顺序列出每一步用到的工具、动作、结果。这是这台机器真实跑过的东西，不是 AI 的复述。\n\n");
        sb.append("| # | 时间 | 工具 | 动作 | 结果 | 耗时 |\n|---|---|---|---|---|---|\n");
        for (int i = 0; i < rs.size(); i++) {
            JSONObject o = rs.get(i);
            sb.append("| ").append(i + 1).append(" | ").append(esc(o.optString("t", "")))
                    .append(" | ").append(esc(o.optString("tool", "")))
                    .append(" | ").append(esc(cut(o.optString("desc", ""), 60)))
                    .append(" | ").append(o.optBoolean("ok", false) ? "✓" : "✗")
                    .append(" | ").append((o.optLong("ms", 0) / 1000.0)).append("s |\n");
        }
        sb.append("\n### 每一步的实际返回\n\n");
        for (int i = 0; i < rs.size(); i++) {
            JSONObject o = rs.get(i);
            sb.append(i + 1).append(". **").append(esc(o.optString("tool", ""))).append("** ")
                    .append(o.optBoolean("ok", false) ? "✓" : "✗").append("　")
                    .append(esc(o.optString("t", ""))).append("\n");
            String d = o.optString("desc", "");
            if (d.length() > 0) {
                sb.append("   - 动作：").append(esc(d)).append("\n");
            }
            String dt = o.optString("detail", "");
            if (dt.length() > 0) {
                sb.append("   - 返回：`").append(esc(cut(dt, 300))).append("`\n");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    public static String chainTxt(Context c, int limit) {
        ArrayList<JSONObject> rs = rows(c, limit);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rs.size(); i++) {
            JSONObject o = rs.get(i);
            sb.append(o.optString("t", "")).append('\t')
                    .append(o.optBoolean("ok", false) ? "OK" : "FAIL").append('\t')
                    .append(o.optString("tool", "")).append('\t')
                    .append(o.optString("desc", "")).append('\t')
                    .append(o.optString("detail", "")).append('\n');
        }
        return sb.toString();
    }

    public static String stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
    }

    public static String save(Context c, String name, String text, boolean toSd) {
        try {
            File dir;
            if (toSd) {
                File ext = c.getExternalFilesDir(null);
                dir = new File(ext == null ? "/sdcard" : ext.getAbsolutePath(), "导出");
            } else {
                dir = new File(c.getFilesDir(), "导出");
            }
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File f = new File(dir, name);
            FileOutputStream o = null;
            try {
                o = new FileOutputStream(f);
                o.write(text.getBytes("UTF-8"));
                o.flush();
                return f.getAbsolutePath();
            } finally {
                if (o != null) try { o.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return "";
        }
    }

    public static String listSaved(Context c) {
        StringBuilder sb = new StringBuilder();
        File[] ds = new File[]{new File(c.getFilesDir(), "导出")};
        File ext = c.getExternalFilesDir(null);
        if (ext != null) {
            ds = new File[]{new File(ext.getAbsolutePath(), "导出"), new File(c.getFilesDir(), "导出")};
        }
        for (int i = 0; i < ds.length; i++) {
            File[] fs = ds[i].listFiles();
            if (fs == null || fs.length == 0) {
                continue;
            }
            for (int k = 0; k < fs.length; k++) {
                if (fs[k].isFile()) {
                    sb.append(fs[k].getAbsolutePath()).append("　").append(fs[k].length() / 1024).append("KB\n");
                }
            }
        }
        return sb.length() == 0 ? "还没导出过东西。" : sb.toString();
    }

    static String cut(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > n ? t.substring(0, n) + "…" : t;
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("|", "\\|").replace("\n", " ");
    }
}
