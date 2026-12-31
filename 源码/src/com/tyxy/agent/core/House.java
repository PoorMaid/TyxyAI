package com.tyxy.agent.core;

import android.content.Context;

import java.io.File;

public final class House {

    static final long KEEP_SHOT = 300000L;
    static final long KEEP_BULK = 3600000L;

    static long heapUsed() {
        try {
            Runtime r = Runtime.getRuntime();
            return r.totalMemory() - r.freeMemory();
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static String size(long b) {
        if (b < 1024L) {
            return b + " B";
        }
        long k = b / 1024L;
        if (k < 1024L) {
            return k + " KB";
        }
        long whole = b / (1024L * 1024L);
        long rest = (b % (1024L * 1024L)) * 10L / (1024L * 1024L);
        return whole + "." + rest + " MB";
    }

    static int[] sweepDir(File d, long keepMs, int[] acc) {
        if (d == null || !d.isDirectory()) {
            return acc;
        }
        File[] fs = d.listFiles();
        if (fs == null) {
            return acc;
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < fs.length; i++) {
            File f = fs[i];
            if (f == null) {
                continue;
            }
            if (f.isDirectory()) {
                acc = sweepDir(f, keepMs, acc);
                continue;
            }
            if (now - f.lastModified() < keepMs) {
                continue;
            }
            long len = f.length();
            if (f.delete()) {
                acc[0] = acc[0] + 1;
                acc[1] = acc[1] + (int) Math.min(len, Integer.MAX_VALUE);
            }
        }
        return acc;
    }

    public static String sweep(Context c) {
        if (c == null) {
            return "拿不到应用上下文，跳过清理";
        }
        StringBuilder b = new StringBuilder();
        long h0 = heapUsed();
        int[] acc = new int[]{0, 0};
        try {
            File dir = c.getCacheDir();
            File[] fs = dir.listFiles();
            if (fs != null) {
                long now = System.currentTimeMillis();
                for (int i = 0; i < fs.length; i++) {
                    File f = fs[i];
                    if (f == null || f.isDirectory()) {
                        continue;
                    }
                    String nm = f.getName();
                    if (!nm.startsWith("s_") || !nm.endsWith(".png")) {
                        continue;
                    }
                    if (now - f.lastModified() < KEEP_SHOT) {
                        continue;
                    }
                    long len = f.length();
                    if (f.delete()) {
                        acc[0] = acc[0] + 1;
                        acc[1] = acc[1] + (int) Math.min(len, Integer.MAX_VALUE);
                    }
                }
            }
            acc = sweepDir(new File(dir, "shots"), KEEP_BULK, acc);
            acc = sweepDir(new File(dir, "pick"), KEEP_BULK, acc);
            int[] part = sweepPart(c, KEEP_PART, null);
            acc[0] = acc[0] + part[0];
            acc[1] = acc[1] + part[1];
        } catch (Throwable t) {
            b.append("清缓存目录时出错：").append(t).append("\n");
        }
        Runtime.getRuntime().gc();
        long h1 = heapUsed();
        b.append("清掉临时文件：").append(acc[0]).append(" 个，释放磁盘 ").append(size(acc[1])).append("\n");
        b.append("堆：").append(size(h0)).append(" → ").append(size(h1));
        if (h1 < h0) {
            b.append("（回收 ").append(size(h0 - h1)).append("）");
        } else {
            b.append("（没降，说明多数内存还被页面和缓存占着，正常）");
        }
        return b.toString();
    }

    static final long KEEP_PART = 1800000L;

    public static int[] sweepPart(Context c, long olderMs, com.tyxy.agent.Fs.Stop st) {
        int[] acc = new int[]{0, 0};
        if (c == null) {
            return acc;
        }
        java.util.ArrayList<File> dirs = new java.util.ArrayList<File>();
        try {
            dirs.add(c.getCacheDir());
            dirs.add(c.getFilesDir());
            File ext = c.getExternalFilesDir(null);
            if (ext != null) {
                dirs.add(ext);
            }
        } catch (Throwable t) {
        }
        int[] one = com.tyxy.agent.Fs.sweepPart(dirs, olderMs > 0L ? olderMs : KEEP_PART, st);
        acc[0] = one[0];
        acc[1] = one[1];
        return acc;
    }

    public static String tidy(Context c) {
        StringBuilder b = new StringBuilder();
        long h0 = heapUsed();
        try {
            b.append(sweep(c)).append("\n");
        } catch (Throwable t) {
            b.append("清理出错：").append(t).append("\n");
        }
        long h1 = heapUsed();
        b.append("整理后堆：").append(size(h1)).append("（这轮总共降了 ").append(size(h0 > h1 ? h0 - h1 : 0)).append("）");
        return b.toString();
    }
}
