package com.tyxy.agent;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;

public class Clips {
    static final int MAX = 60;
    static final String F = "clips.txt";
    static final Object LOCK = new Object();

    static File file(Context c) {
        return new File(c.getFilesDir(), F);
    }

    public static void keep(Context c) {
        if (c == null) {
            return;
        }
        try {
            String t = read(c);
            if (t == null || t.length() == 0) {
                return;
            }
            String last = "";
            String[] ls = t.split("\u0001");
            for (int i = ls.length - 1; i >= 0; i--) {
                if (ls[i].trim().length() > 0) {
                    last = ls[i];
                    break;
                }
            }
            String now = "";
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                        && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence s = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
                    now = s == null ? "" : s.toString();
                }
            } catch (Throwable t2) {
                return;
            }
            now = now == null ? "" : now.trim();
            if (now.length() == 0 || now.equals(last)) {
                return;
            }
            add(c, now);
        } catch (Throwable t) {
        }
    }

    public static void add(Context c, String s) {
        if (c == null || s == null) {
            return;
        }
        String v = s.trim();
        if (v.length() == 0) {
            return;
        }
        if (v.length() > 20000) {
            v = v.substring(0, 20000);
        }
        v = v.replace("\u0001", " ").replace("\r", "");
        synchronized (LOCK) {
            ArrayList<String> ls = items(c);
            if (ls.size() > 0 && ls.get(0).equals(v)) {
                return;
            }
            for (int i = 0; i < ls.size(); i++) {
                if (ls.get(i).equals(v)) {
                    ls.remove(i);
                    break;
                }
            }
            ls.add(0, v);
            while (ls.size() > MAX) {
                ls.remove(ls.size() - 1);
            }
            save(c, ls);
        }
    }

    public static ArrayList<String> items(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            String t = read(c);
            if (t == null || t.length() == 0) {
                return out;
            }
            String[] ls = t.split("\u0001");
            for (int i = 0; i < ls.length; i++) {
                if (ls[i].length() > 0) {
                    out.add(ls[i]);
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static String get(Context c, int idx) {
        ArrayList<String> ls = items(c);
        if (idx < 1 || idx > ls.size()) {
            return "";
        }
        return ls.get(idx - 1);
    }

    public static String list(Context c, int n) {
        ArrayList<String> ls = items(c);
        if (ls.size() == 0) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        int lim = Math.min(n, ls.size());
        for (int i = 0; i < lim; i++) {
            String one = ls.get(i);
            String flat = one.replace("\n", " ⏎ ");
            if (flat.length() > 120) {
                flat = flat.substring(0, 120) + "…";
            }
            b.append(i + 1).append(". ").append("（").append(one.length()).append(" 字）").append(flat).append('\n');
        }
        if (ls.size() > lim) {
            b.append("… 还有 ").append(ls.size() - lim).append(" 条，最多留 ").append(MAX).append(" 条");
        }
        return b.toString();
    }

    public static void clear(Context c) {
        synchronized (LOCK) {
            try {
                File f = file(c);
                if (f.exists()) {
                    f.delete();
                }
            } catch (Throwable t) {
            }
        }
    }

    static String read(Context c) {
        FileInputStream fi = null;
        try {
            File f = file(c);
            if (!f.exists()) {
                return "";
            }
            fi = new FileInputStream(f);
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fi.read(buf)) > 0) {
                b.write(buf, 0, n);
            }
            return new String(b.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) try { fi.close(); } catch (Throwable x) { }
        }
    }

    static void save(Context c, ArrayList<String> ls) {
        FileOutputStream fo = null;
        try {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < ls.size(); i++) {
                if (i > 0) {
                    b.append('\u0001');
                }
                b.append(ls.get(i));
            }
            fo = new FileOutputStream(file(c));
            fo.write(b.toString().getBytes("UTF-8"));
        } catch (Throwable t) {
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable x) { }
        }
    }
}
