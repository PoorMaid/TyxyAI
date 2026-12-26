package com.tyxy.agent;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;

public class Evt {

    static final LinkedBlockingQueue<String> Q = new LinkedBlockingQueue<String>();
    static volatile boolean started;
    static Context ctx;

    public static void init(Context c) {
        try {
            ctx = c.getApplicationContext();
        } catch (Throwable t) {
            return;
        }
        if (started) {
            return;
        }
        started = true;
        Thread t = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try {
                        String line = Q.take();
                        write(line);
                    } catch (Throwable e) {
                    }
                }
            }
        }, "tyxy-evt");
        t.setDaemon(true);
        t.start();
        prune();
    }

    static File dir() {
        File d = new File(ctx.getFilesDir(), "evt");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File today() {
        String n = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return new File(dir(), "e-" + n + ".jsonl");
    }

    public static void add(String k, String d) {
        try {
            if (ctx == null || Q.size() > 3000) {
                return;
            }
            String t = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
            Q.offer("{\"t\":\"" + t + "\",\"k\":\"" + esc(k) + "\",\"d\":\"" + esc(cut(d, 400)) + "\"}");
        } catch (Throwable e) {
        }
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "/").replace("\"", "'").replace("\n", " ").replace("\r", " ").replace("\t", " ");
    }

    static String cut(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }

    static void write(String line) {
        FileOutputStream fo = null;
        try {
            fo = new FileOutputStream(today(), true);
            fo.write((line + "\n").getBytes("UTF-8"));
        } catch (Throwable t) {
        } finally {
            if (fo != null) {
                try {
                    fo.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    static void prune() {
        try {
            File[] fs = dir().listFiles();
            if (fs == null) {
                return;
            }
            long now = System.currentTimeMillis();
            for (int i = 0; i < fs.length; i++) {
                if (now - fs[i].lastModified() > 7 * 24 * 3600 * 1000L) {
                    fs[i].delete();
                }
            }
        } catch (Throwable t) {
        }
    }

    public static String tail(int n) {
        FileInputStream fi = null;
        try {
            File f = today();
            if (!f.exists()) {
                return "";
            }
            long len = f.length();
            int want = (int) Math.min(len, 80000L);
            fi = new FileInputStream(f);
            fi.skip(len - want);
            byte[] b = new byte[want];
            int r = fi.read(b);
            String s = new String(b, 0, Math.max(r, 0), "UTF-8");
            String[] lines = s.split("\n");
            int from = Math.max(0, lines.length - n);
            StringBuilder sb = new StringBuilder();
            for (int i = from; i < lines.length; i++) {
                if (lines[i].trim().length() > 0) {
                    sb.append(lines[i]).append('\n');
                }
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) {
                try {
                    fi.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    public static String readable(int n) {
        String raw = tail(n);
        if (raw.length() == 0) {
            return "（还没有事件记录）";
        }
        StringBuilder b = new StringBuilder();
        String[] lines = raw.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i];
            if (ln.length() < 10) {
                continue;
            }
            String t = field(ln, "t");
            String k = field(ln, "k");
            String d = field(ln, "d");
            b.append(t).append("  ").append(pad(k)).append("  ").append(d).append('\n');
        }
        return b.toString();
    }

    static String pad(String k) {
        String s = k == null ? "" : k;
        while (s.length() < 6) {
            s = s + " ";
        }
        return s;
    }

    static String field(String line, String key) {
        String pat = "\"" + key + "\":\"";
        int i = line.indexOf(pat);
        if (i < 0) {
            return "";
        }
        int from = i + pat.length();
        int to = line.indexOf('"', from);
        if (to < 0) {
            return "";
        }
        return line.substring(from, to);
    }

    public static String export() {
        FileOutputStream fo = null;
        FileInputStream fi = null;
        try {
            File d = dir();
            File[] fs = d.listFiles();
            if (fs == null || fs.length == 0) {
                return "";
            }
            Arrays.sort(fs, new Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            File out = new File(d, "event-export.txt");
            fo = new FileOutputStream(out, false);
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].getName().startsWith("event-export")) {
                    continue;
                }
                fo.write(("### " + fs[i].getName() + "\n").getBytes("UTF-8"));
                byte[] b = new byte[(int) Math.min(fs[i].length(), 2000000L)];
                fi = new FileInputStream(fs[i]);
                int r = fi.read(b);
                fi.close();
                fo.write(b, 0, Math.max(r, 0));
                fo.write("\n".getBytes("UTF-8"));
            }
            fo.close();
            return out.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) {
                try { fi.close(); } catch (Throwable t) { }
            }
            if (fo != null) {
                try { fo.close(); } catch (Throwable t) { }
            }
        }
    }

    public static int count() {
        try {
            return (int) (today().length() / 120);
        } catch (Throwable t) {
            return 0;
        }
    }
}