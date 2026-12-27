package com.tyxy.agent;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;

public class ChatStore {

    static final int MAX_LINES = 400;
    static final long MAXB = 8000000L;
    static final int KEEP = 40000;
    static final java.util.ArrayList<String> QUEUE = new java.util.ArrayList<String>();
    static Thread writer;

    static File file(Context c) {
        return file(c, "");
    }

    static File file(Context c, String key) {
        File d = new File(c.getFilesDir(), "chat");
        if (!d.exists()) {
            d.mkdirs();
        }
        String k = key == null ? "" : key.replaceAll("[^A-Za-z0-9_-]", "");
        if (k.length() == 0) {
            return new File(d, "log.tsv");
        }
        return new File(d, "log-" + k + ".tsv");
    }

    public static void append(Context c, final String who, final String text) {
        append(c, "", who, text);
    }

    public static void append(Context c, final String key, final String who, final String text) {
        if (c == null || text == null) {
            return;
        }
        final String k = key == null ? "" : key;
        String line = k + "\u0001" + who + "\t" + System.currentTimeMillis() + "\t"
                + text.replace("\t", " ").replace("\n", "\\n");
        synchronized (QUEUE) {
            QUEUE.add(line);
            if (QUEUE.size() > 2000) {
                QUEUE.remove(0);
            }
            if (writer == null || !writer.isAlive()) {
                final Context app = c.getApplicationContext();
                writer = new Thread(new Runnable() {
                    public void run() {
                        while (true) {
                            try {
                                java.util.LinkedHashMap<String, StringBuilder> bag = new java.util.LinkedHashMap<String, StringBuilder>();
                                synchronized (QUEUE) {
                                    if (QUEUE.isEmpty()) {
                                        writer = null;
                                        return;
                                    }
                                    int n0 = 0;
                                    while (!QUEUE.isEmpty() && n0 < 60) {
                                        String one = QUEUE.remove(0);
                                        int p = one.indexOf('\u0001');
                                        String kk = p < 0 ? "" : one.substring(0, p);
                                        String body = p < 0 ? one : one.substring(p + 1);
                                        StringBuilder b = bag.get(kk);
                                        if (b == null) {
                                            b = new StringBuilder();
                                            bag.put(kk, b);
                                        }
                                        b.append(body).append('\n');
                                        n0++;
                                    }
                                }
                                java.util.Iterator<String> it = bag.keySet().iterator();
                                while (it.hasNext()) {
                                    String kk = it.next();
                                    writeBatch(app, kk, bag.get(kk).toString());
                                }
                            } catch (Throwable t) {
                            }
                        }
                    }
                }, "tyxy-chatstore");
                writer.setDaemon(true);
                writer.start();
            }
        }
    }

    static final Object IO = new Object();

    static void ensureNl(File f) {
        try {
            if (f == null || !f.exists() || f.length() == 0) {
                return;
            }
            java.io.RandomAccessFile raf = new java.io.RandomAccessFile(f, "rw");
            try {
                raf.seek(f.length() - 1);
                int b = raf.read();
                if (b != '\n') {
                    raf.seek(f.length());
                    raf.write('\n');
                }
            } finally {
                raf.close();
            }
        } catch (Throwable t) {
        }
    }

    static void writeBatch(Context c, String key, String chunk) {
        if (chunk == null || chunk.length() == 0) {
            return;
        }
        synchronized (IO) {
            try {
                File f = file(c, key);
                if (f.length() > MAXB) {
                    trim(c, key, KEEP);
                }
                ensureNl(f);
                FileOutputStream fo = new FileOutputStream(f, true);
                try {
                    fo.write(chunk.getBytes("UTF-8"));
                    fo.getFD().sync();
                } finally {
                    try { fo.close(); } catch (Throwable x) { }
                }
            } catch (Throwable t) {
            }
        }
    }

    static void write(Context c, String key, String line) {
        synchronized (IO) {
            try {
                File f = file(c, key);
                if (f.length() > MAXB) {
                    trim(c, key, KEEP);
                }
                ensureNl(f);
                FileOutputStream fo = new FileOutputStream(f, true);
                try {
                    fo.write((line + "\n").getBytes("UTF-8"));
                } finally {
                    try { fo.close(); } catch (Throwable x) { }
                }
            } catch (Throwable t) {
            }
        }
    }

    static void appendSync(Context c, String who, String text) {
        if (c == null || text == null) {
            return;
        }
        synchronized (IO) {
            try {
                File f = file(c);
                if (f.length() > MAXB) {
                    trim(c, KEEP);
                }
                String one = who + "\t" + System.currentTimeMillis() + "\t" + text.replace("\t", " ").replace("\n", "\\n") + "\n";
                ensureNl(f);
                FileOutputStream fo = new FileOutputStream(f, true);
                try {
                    fo.write(one.getBytes("UTF-8"));
                } finally {
                    try { fo.close(); } catch (Throwable x) { }
                }
            } catch (Throwable t) {
            }
        }
    }

    static void trim(Context c, int keep) {
        trim(c, "", keep);
    }

    static void trim(Context c, String key, int keep) {
        synchronized (IO) {
            try {
                String[] lines = readAll(c, key);
                File f = file(c, key);
                File tmp = new File(f.getAbsolutePath() + ".tmp");
                FileOutputStream fo = new FileOutputStream(tmp, false);
                int from = Math.max(0, lines.length - keep);
                try {
                    for (int i = from; i < lines.length; i++) {
                        fo.write((lines[i] + "\n").getBytes("UTF-8"));
                    }
                    fo.getFD().sync();
                } finally {
                    try { fo.close(); } catch (Throwable x) { }
                }
                if (!tmp.renameTo(f)) {
                    f.delete();
                    tmp.renameTo(f);
                }
            } catch (Throwable t) {
            }
        }
    }

    static String[] readAll(Context c, String key) {
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(file(c, key)));
            StringBuilder sb = new StringBuilder();
            String l;
            while ((l = r.readLine()) != null) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(l);
            }
            String s = sb.toString();
            if (s.length() == 0) {
                return new String[0];
            }
            return s.split("\n");
        } catch (Throwable t) {
            return new String[0];
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    public static String[] grep(Context c, String key, String kw, int max) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return new String[0];
        }
        if (max < 1) {
            max = 40;
        }
        String[] all = readAll(c, key);
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (int i = 0; i < all.length; i++) {
            String l = all[i];
            if (l == null || l.length() == 0) {
                continue;
            }
            if (l.toLowerCase(java.util.Locale.US).indexOf(k) >= 0) {
                out.add(l);
            }
        }
        int from = out.size() > max ? out.size() - max : 0;
        String[] r = new String[out.size() - from];
        for (int i = from; i < out.size(); i++) {
            r[i - from] = out.get(i);
        }
        return r;
    }

    public static String[] tail(Context c, int n) {
        return tail(c, "", n);
    }

    public static String[] tail(Context c, String key, int n) {
        String[] all = readAll(c, key);
        if (all.length <= n) {
            return all;
        }
        String[] out = new String[n];
        System.arraycopy(all, all.length - n, out, 0, n);
        return out;
    }

    public static int count(Context c, String key) {
        int n = 0;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new FileReader(file(c, key)));
            while (r.readLine() != null) {
                n++;
            }
        } catch (Throwable t) {
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable t) {
                }
            }
        }
        return n;
    }

    public static void clear(Context c) {
        clear(c, "");
    }

    public static void clear(Context c, String key) {
        try {
            File f = file(c, key);
            if (f.exists()) {
                f.delete();
            }
        } catch (Throwable t) {
        }
    }
}