package com.tyxy.agent;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;

public class Tpl {

    static File f(Context c) {
        File d = new File(c.getFilesDir(), "tpl");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "list.txt");
    }

    static String esc(String s) {
        return s == null ? "" : s.replace("\r", "").replace("\n", "\u0001");
    }

    static String unesc(String s) {
        return s == null ? "" : s.replace("\u0001", "\n");
    }

    public static ArrayList<String[]> list(Context c) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        String s = read(c);
        if (s.length() == 0) {
            return out;
        }
        String[] ls = s.split("\n");
        for (int i = 0; i < ls.length; i++) {
            int t = ls[i].indexOf('\t');
            if (t <= 0) {
                continue;
            }
            out.add(new String[]{ls[i].substring(0, t), unesc(ls[i].substring(t + 1))});
        }
        return out;
    }

    public static void save(Context c, String name, String text) {
        if (c == null || name == null || name.trim().length() == 0 || text == null || text.trim().length() == 0) {
            return;
        }
        String nm = name.trim();
        if (nm.length() > 18) {
            nm = nm.substring(0, 18);
        }
        del(c, nm);
        try {
            String old = read(c);
            FileOutputStream fo = new FileOutputStream(f(c), false);
            fo.write((old + nm + "\t" + esc(text) + "\n").getBytes("UTF-8"));
            fo.close();
            Evt.add("tpl", "存模板 " + nm);
        } catch (Throwable t) {
        }
    }

    public static void del(Context c, String name) {
        if (c == null || name == null) {
            return;
        }
        try {
            ArrayList<String[]> ls = list(c);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < ls.size(); i++) {
                if (ls.get(i)[0].equals(name)) {
                    continue;
                }
                b.append(ls.get(i)[0]).append('\t').append(esc(ls.get(i)[1])).append('\n');
            }
            FileOutputStream fo = new FileOutputStream(f(c), false);
            fo.write(b.toString().getBytes("UTF-8"));
            fo.close();
            Evt.add("tpl", "删模板 " + name);
        } catch (Throwable t) {
        }
    }

    static String read(Context c) {
        try {
            File x = f(c);
            if (!x.exists()) {
                return "";
            }
            FileInputStream fi = new FileInputStream(x);
            byte[] b = new byte[(int) Math.min(fi.available(), 60000)];
            int n = fi.read(b);
            fi.close();
            return n <= 0 ? "" : new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }
}