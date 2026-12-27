package com.tyxy.agent;

import android.content.Context;

import java.io.File;

public class Clean {

    static final long OUT_MAX = 40L * 1024 * 1024;
    static final int OUT_FILES = 240;
    static final long EVT_KEEP_MS = 14L * 24 * 3600 * 1000;
    static final long CACHE_MAX = 60L * 1024 * 1024;

    public static String sweep(Context c) {
        if (c == null) {
            return "no-ctx";
        }
        StringBuilder log = new StringBuilder();
        try {
            long n1 = trimDir(new File(c.getFilesDir(), "out"), OUT_MAX, OUT_FILES);
            if (n1 > 0) {
                log.append("out 清 ").append(n1).append(" 个;");
            }
        } catch (Throwable t) {
        }
        try {
            long n2 = trimOld(new File(c.getFilesDir(), "evt"), EVT_KEEP_MS);
            if (n2 > 0) {
                log.append("evt 清 ").append(n2).append(" 个;");
            }
        } catch (Throwable t) {
        }
        try {
            File cache = c.getCacheDir();
            long n3 = trimDir(cache, CACHE_MAX, 0);
            if (n3 > 0) {
                log.append("cache 清 ").append(n3).append(" 个;");
            }
        } catch (Throwable t) {
        }
        try {
            new File(c.getFilesDir(), "out").mkdirs();
        } catch (Throwable t) {
        }
        String s = log.toString();
        if (s.length() > 0) {
            Evt.add("clean", s);
            Agent.log("存储清理：" + s);
        }
        return s.length() == 0 ? "clean" : s;
    }

    static long trimDir(File d, long maxBytes, int maxFiles) {
        if (d == null || !d.isDirectory()) {
            return 0;
        }
        File[] fs = d.listFiles();
        if (fs == null || fs.length == 0) {
            return 0;
        }
        long total = 0;
        for (int i = 0; i < fs.length; i++) {
            total += fs[i].length();
        }
        java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
            public int compare(File a, File b) {
                return a.lastModified() < b.lastModified() ? -1 : (a.lastModified() == b.lastModified() ? 0 : 1);
            }
        });
        long n = 0;
        int i = 0;
        while (i < fs.length && (total > maxBytes || (maxFiles > 0 && fs.length - n > maxFiles))) {
            File f = fs[i];
            long len = f.length();
            if (f.delete()) {
                total -= len;
                n++;
            }
            i++;
        }
        return n;
    }

    static long trimOld(File d, long keepMs) {
        if (d == null || !d.isDirectory()) {
            return 0;
        }
        File[] fs = d.listFiles();
        if (fs == null) {
            return 0;
        }
        long now = System.currentTimeMillis();
        long n = 0;
        for (int i = 0; i < fs.length; i++) {
            if (fs[i].isFile() && now - fs[i].lastModified() > keepMs && fs[i].delete()) {
                n++;
            }
        }
        return n;
    }

    public static String size(Context c) {
        if (c == null) {
            return "?";
        }
        long t = 0;
        t += dirSize(new File(c.getFilesDir(), "out"));
        t += dirSize(new File(c.getFilesDir(), "bak"));
        t += dirSize(new File(c.getFilesDir(), "evt"));
        t += dirSize(new File(c.getFilesDir(), "task"));
        t += dirSize(c.getCacheDir());
        return com.tyxy.agent.core.Size.human(t);
    }

    static long dirSize(File d) {
        if (d == null || !d.isDirectory()) {
            return 0;
        }
        File[] fs = d.listFiles();
        if (fs == null) {
            return 0;
        }
        long t = 0;
        for (int i = 0; i < fs.length; i++) {
            t += fs[i].isFile() ? fs[i].length() : dirSize(fs[i]);
        }
        return t;
    }
}
