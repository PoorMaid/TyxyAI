package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;

public class Space {

    static final String P = "space";
    static final String K_CUR = "cur";

    static File root(Context c) {
        File d = new File(c.getFilesDir(), "spaces");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File file(Context c, String name) {
        String n = Site.clean(name == null ? "" : name.trim());
        if (n.length() == 0) {
            return null;
        }
        if (n.length() > 24) {
            n = n.substring(0, 24);
        }
        return new File(root(c), n + ".json");
    }

    public static ArrayList<String> list(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        File[] fs = root(c).listFiles();
        if (fs == null) {
            return out;
        }
        for (int i = 0; i < fs.length; i++) {
            String n = fs[i].getName();
            if (fs[i].isFile() && n.endsWith(".json")) {
                out.add(n.substring(0, n.length() - 5));
            }
        }
        Collections.sort(out);
        return out;
    }

    public static String cur(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
            return sp.getString(K_CUR, "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static void setCur(Context c, String name) {
        try {
            SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
            sp.edit().putString(K_CUR, name == null ? "" : name).apply();
        } catch (Throwable t) {
        }
    }

    public static boolean put(Context c, String name, String body) {
        File f = file(c, name);
        if (f == null || body == null) {
            return false;
        }
        java.io.FileOutputStream fo = null;
        try {
            fo = new java.io.FileOutputStream(f, false);
            fo.write(body.getBytes("UTF-8"));
            fo.getFD().sync();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
        }
    }

    public static String get(Context c, String name) {
        File f = file(c, name);
        if (f == null || !f.exists()) {
            return "";
        }
        try {
            return Files.read(f.getAbsolutePath(), 0, 4000000);
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean del(Context c, String name) {
        File f = file(c, name);
        if (f == null || !f.exists()) {
            return false;
        }
        try {
            return f.delete();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String brief(Context c, String name) {
        String js = get(c, name);
        if (js.length() == 0) {
            return name + "（空）";
        }
        try {
            org.json.JSONObject o = new org.json.JSONObject(js);
            int ck = o.optJSONObject("cookies") == null ? 0 : o.optJSONObject("cookies").length();
            int ls = o.optJSONObject("ls") == null ? 0 : o.optJSONObject("ls").length();
            String at = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
                    .format(new java.util.Date(o.optLong("at", 0)));
            String nm = cur(c);
            return (nm.equals(name) ? "● " : "") + name + " · " + ck + " 个站点登录态 · " + ls + " 份网页存储 · " + at;
        } catch (Throwable t) {
            return name;
        }
    }
}
