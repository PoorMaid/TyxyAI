package com.tyxy.agent;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class Bak {

    static final long MAX = 4L * 1024L * 1024L;
    static final int KEEP = 40;

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "bak");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File idx(Context c) {
        return new File(dir(c), "index.txt");
    }

    public static String save(Context c, String path) {
        if (c == null || path == null) {
            return "";
        }
        try {
            File src = new File(path);
            if (!src.exists() || !src.isFile()) {
                return "";
            }
            if (src.length() > MAX) {
                return "";
            }
            String stamp = new SimpleDateFormat("MMdd-HHmmss", Locale.US).format(new Date());
            String base = src.getName().replaceAll("[^A-Za-z0-9._-]", "_");
            if (base.length() > 40) {
                base = base.substring(0, 40);
            }
            String name = base + "__" + stamp + "__" + System.nanoTime() % 10000;
            File dst = new File(dir(c), name);
            if (!copy(src, dst)) {
                String cmd = "cp -f '" + path.replace("'", "'\\''") + "' '" + dst.getAbsolutePath() + "'";
                Exec.R r = Exec.run(cmd, 20);
                if (r == null || r.code != 0) {
                    return "";
                }
            }
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(idx(c), true);
                fo.write((name + "\t" + src.length() + "\t" + path + "\n").getBytes("UTF-8"));
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
            trim(c);
            Evt.add("bak", "备份 " + path + " -> " + name);
            return dst.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        }
    }

    static boolean copy(File a, File b) {
        FileInputStream fi = null;
        FileOutputStream fo = null;
        try {
            fi = new FileInputStream(a);
            fo = new FileOutputStream(b);
            byte[] buf = new byte[8192];
            int n;
            while ((n = fi.read(buf)) > 0) {
                fo.write(buf, 0, n);
            }
            return b.length() == a.length();
        } catch (Throwable t) {
            return false;
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable x) { }
            if (fi != null) try { fi.close(); } catch (Throwable x) { }
        }
    }

    static final long TOTAL = 24L * 1024L * 1024L;

    static void trim(Context c) {
        try {
            String s = read(idx(c));
            String[] ls = s.length() == 0 ? new String[0] : s.split("\n");
            java.util.ArrayList<String> keep = new java.util.ArrayList<String>();
            for (int i = 0; i < ls.length; i++) {
                if (ls[i].trim().length() > 0) {
                    keep.add(ls[i]);
                }
            }
            while (keep.size() > KEEP) {
                dropOldest(c, keep);
            }
            long total = 0;
            for (int i = 0; i < keep.size(); i++) {
                total += sizeOf(keep.get(i));
            }
            while (keep.size() > 1 && total > TOTAL) {
                total -= sizeOf(keep.get(0));
                dropOldest(c, keep);
            }
            StringBuilder nb = new StringBuilder();
            for (int i = 0; i < keep.size(); i++) {
                nb.append(keep.get(i)).append('\n');
            }
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(idx(c), false);
                fo.write(nb.toString().getBytes("UTF-8"));
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
        }
    }

    static long sizeOf(String line) {
        try {
            String[] p = line.split("\t");
            return p.length > 1 ? Long.parseLong(p[1].trim()) : 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    static void dropOldest(Context c, java.util.ArrayList<String> keep) {
        if (keep.isEmpty()) {
            return;
        }
        String one = keep.remove(0);
        try {
            String[] p = one.split("\t");
            File x = new File(dir(c), p[0]);
            if (x.exists()) {
                x.delete();
            }
        } catch (Throwable t) {
        }
    }

    public static String list(Context c) {
        if (c == null) {
            return "没有备份目录";
        }
        String s = read(idx(c));
        if (s.length() == 0) {
            return "还没有备份。覆盖写已有文件时会自动备份。";
        }
        String[] ls = s.trim().split("\n");
        StringBuilder b = new StringBuilder("最近备份（最多 20 条）：\n");
        int from = ls.length > 20 ? ls.length - 20 : 0;
        for (int i = ls.length - 1; i >= from; i--) {
            String[] p = ls[i].split("\t");
            if (p.length < 3) {
                continue;
            }
            b.append(p[0]).append("  ").append(p[2]).append("  ").append(p[1]).append("B\n");
        }
        b.append("恢复：<bak restore=\"/原/路径\"/>");
        return b.toString();
    }

    public static String restore(Context c, String path) {
        if (c == null || path == null || path.length() == 0) {
            return "要指定 restore 路径";
        }
        String s = read(idx(c));
        if (s.length() == 0) {
            return "没有备份记录";
        }
        String[] ls = s.trim().split("\n");
        String pick = null;
        for (int i = ls.length - 1; i >= 0; i--) {
            String[] p = ls[i].split("\t");
            if (p.length >= 3 && p[2].equals(path)) {
                pick = p[0];
                break;
            }
        }
        if (pick == null) {
            return "这个路径没有备份过：" + path;
        }
        File src = new File(dir(c), pick);
        if (!src.exists()) {
            return "备份文件不见了：" + pick;
        }
        try {
            File dst = new File(path);
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            if (copy(src, dst)) {
                Evt.add("bak", "恢复 " + path + " <- " + pick);
                return "已用 " + pick + " 覆盖回 " + path + "（" + dst.length() + " 字节）";
            }
            String cmd = "cp -f '" + src.getAbsolutePath() + "' '" + path.replace("'", "'\\''") + "'";
            Exec.R r = Exec.run(cmd, 20);
            if (r != null && r.code == 0) {
                Evt.add("bak", "恢复(root) " + path + " <- " + pick);
                return "已用 " + pick + " 覆盖回 " + path + "（走 root/Shizuku）";
            }
            return "写不回去，可能没权限：" + (r == null ? "?" : r.out.trim());
        } catch (Throwable t) {
            return "恢复失败：" + t;
        }
    }

    static String read(File f) {
        FileInputStream fi = null;
        try {
            if (!f.exists()) {
                return "";
            }
            fi = new FileInputStream(f);
            byte[] b = new byte[(int) Math.min(fi.available(), 40000)];
            int n = fi.read(b);
            return n <= 0 ? "" : new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) try { fi.close(); } catch (Throwable x) { }
        }
    }

    public static ArrayList<String> paths(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        String s = read(idx(c));
        if (s.length() == 0) {
            return out;
        }
        String[] ls = s.trim().split("\n");
        for (int i = 0; i < ls.length; i++) {
            String[] p = ls[i].split("\t");
            if (p.length >= 3) {
                out.add(p[2]);
            }
        }
        return out;
    }
}