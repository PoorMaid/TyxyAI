package com.tyxy.agent;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

public class TaskStore {

    static File f(Context c) {
        File d = new File(c.getFilesDir(), "task");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "last.txt");
    }

    public static void save(Context c, String task, boolean pending) {
        FileOutputStream fo = null;
        try {
            String s = (pending ? "1" : "0") + "\n" + (task == null ? "" : task.replace("\n", " "));
            fo = new FileOutputStream(f(c), false);
            fo.write(s.getBytes("UTF-8"));
        } catch (Throwable t) {
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
    }

    public static String[] read(Context c) {
        FileInputStream fi = null;
        try {
            fi = new FileInputStream(f(c));
            byte[] b = new byte[(int) Math.min(fi.available(), 4000)];
            int n = fi.read(b);
            String s = new String(b, 0, Math.max(n, 0), "UTF-8");
            int nl = s.indexOf('\n');
            if (nl < 0) {
                return new String[]{"0", ""};
            }
            return new String[]{s.substring(0, nl).trim(), s.substring(nl + 1).trim()};
        } catch (Throwable t) {
            return new String[]{"0", ""};
        } finally {
            if (fi != null) {
                try { fi.close(); } catch (Throwable x) { }
            }
        }
    }

    public static boolean stale(Context c) {
        try {
            long t = f(c).lastModified();
            return t > 0 && System.currentTimeMillis() - t > 24L * 3600L * 1000L;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean pending(Context c) {
        return "1".equals(read(c)[0]);
    }

    public static void markDone(Context c) {
        String[] r = read(c);
        save(c, r[1], false);
        clearProgress(c);
    }

    static File planf(Context c) {
        File d = new File(c.getFilesDir(), "task");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "plan.txt");
    }

    public static void savePlan(Context c, String plan) {
        if (c == null) {
            return;
        }
        FileOutputStream fo = null;
        try {
            String t = plan == null ? "" : plan;
            if (t.length() > 4000) {
                t = t.substring(0, 4000);
            }
            fo = new FileOutputStream(planf(c), false);
            fo.write(t.getBytes("UTF-8"));
        } catch (Throwable t) {
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
    }

    public static String plan(Context c) {
        if (c == null) {
            return "";
        }
        return rw(planf(c), null).trim();
    }

    static File pf(Context c) {
        File d = new File(c.getFilesDir(), "task");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "prog.txt");
    }

    public static void progress(Context c, int step, String tool, boolean ok, String desc) {
        if (c == null) {
            return;
        }
        try {
            String d = desc == null ? "" : desc.replace("\n", " ").replace("\t", " ").trim();
            if (d.length() > 120) {
                d = d.substring(0, 120);
            }
            String line = step + "\t" + tool + "\t" + (ok ? "1" : "0") + "\t" + d + "\n";
            String old = rw(pf(c), null);
            old = old + line;
            if (old.length() > 24000) {
                int cut = old.indexOf('\n', old.length() - 16000);
                old = cut > 0 ? old.substring(cut + 1) : old;
            }
            rw(pf(c), old);
        } catch (Throwable t) {
        }
    }

    public static String progressText(Context c) {
        if (c == null) {
            return "";
        }
        String s = rw(pf(c), null);
        if (s.length() == 0) {
            return "";
        }
        String[] ls = s.split("\n");
        StringBuilder b = new StringBuilder();
        int from = ls.length > 12 ? ls.length - 12 : 0;
        if (from > 0) {
            b.append("（更早的 ").append(from).append(" 步省略）\n");
        }
        for (int i = from; i < ls.length; i++) {
            String[] p = ls[i].split("\t");
            if (p.length < 4) {
                continue;
            }
            b.append("第").append(p[0]).append("步 ").append(p[1]).append(" ")
                    .append("1".equals(p[2]) ? "成功" : "失败").append(" ").append(p[3]).append("\n");
        }
        return b.toString();
    }

    public static int lastStep(Context c) {
        String s = rw(pf(c), null);
        if (s.length() == 0) {
            return 0;
        }
        String[] ls = s.split("\n");
        for (int i = ls.length - 1; i >= 0; i--) {
            String[] p = ls[i].split("\t");
            if (p.length >= 2) {
                try {
                    return Integer.parseInt(p[0]);
                } catch (Throwable t) {
                    return 0;
                }
            }
        }
        return 0;
    }

    public static void clearProgress(Context c) {
        try {
            File x = pf(c);
            if (x.exists()) {
                x.delete();
            }
        } catch (Throwable t) {
        }
    }

    static String rw(File f, String write) {
        FileInputStream fi = null;
        FileOutputStream fo = null;
        try {
            if (write == null) {
                if (!f.exists()) {
                    return "";
                }
                fi = new FileInputStream(f);
                byte[] b = new byte[(int) Math.min(fi.available(), 64000)];
                int n = fi.read(b);
                return new String(b, 0, Math.max(n, 0), "UTF-8");
            }
            fo = new FileOutputStream(f, false);
            fo.write(write.getBytes("UTF-8"));
            return write;
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) {
                try { fi.close(); } catch (Throwable x) { }
            }
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
    }

    public static void clear(Context c) {
        try {
            File x = f(c);
            if (x.exists()) {
                x.delete();
            }
        } catch (Throwable t) {
        }
        clearProgress(c);
    }
}