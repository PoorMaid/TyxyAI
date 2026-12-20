package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

public class Cfg {

    public static final String UA_DEFAULT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    public static final String UA_AUTO = "auto";
    public static final String UA_MAC = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    public int delayMin;
    public int delayMax;
    public int maxSteps;
    public int font = 14;
    public String chatUrl = "";
    public String appChat = "";
    public String ua;
    public boolean autoContinue;
    public boolean keepAlive;
    public boolean confirmTouch;
    public boolean confirmRisky;
    public boolean autoStart = true;
    public boolean autoTakeover = true;
    public String notes = "";
    public String home = "";

    public static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static Cfg load(Context c) {
        Cfg s = new Cfg();
        SharedPreferences sp = p(c);
        s.delayMin = sp.getInt("dmin", 3000);
        s.delayMax = sp.getInt("dmax", 7000);
        s.maxSteps = sp.getInt("steps", 30);
        s.ua = sp.getString("ua", UA_AUTO);
        s.autoContinue = sp.getBoolean("auto", false);
        s.keepAlive = sp.getBoolean("keep", true);
        s.confirmTouch = sp.getBoolean("touch", false);
        s.confirmRisky = sp.getBoolean("risky", true);
        s.autoStart = sp.getBoolean("autostart", true);
        s.autoTakeover = sp.getBoolean("autotake", true);
        s.notes = sp.getString("notes", "");
        s.font = sp.getInt("font", 14);
        s.chatUrl = sp.getString("chatUrl", "");
        s.appChat = sp.getString("appChat", "");
        s.home = sp.getString("home", "");
        return s;
    }

    static String key(String host) {
        String h = host == null ? "" : host.trim().toLowerCase();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < h.length() && i < 48; i++) {
            char ch = h.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                b.append(ch);
            } else {
                b.append('_');
            }
        }
        return "sh_" + b.toString();
    }

    public static String chatOf(Context c, String host) {
        if (host == null || host.trim().length() == 0) {
            return "";
        }
        return p(c).getString("cu_" + key(host), "");
    }

    public static void chatOfSet(Context c, String host, String url) {
        if (host == null || host.trim().length() == 0 || url == null || url.length() < 8) {
            return;
        }
        p(c).edit().putString("cu_" + key(host), url).apply();
    }

    public static void siteNoteDel(Context c, String host) {
        if (host == null || host.trim().length() == 0) {
            return;
        }
        p(c).edit().remove("sh_" + key(host)).apply();
    }

    public static String siteHome(Context c, String host) {
        if (host == null || host.trim().length() == 0) {
            return "";
        }
        return p(c).getString("hm_" + key(host), "");
    }

    public static void siteHomeSet(Context c, String host, String url) {
        if (host == null || host.trim().length() == 0 || url == null || url.length() < 8) {
            return;
        }
        p(c).edit().putString("hm_" + key(host), url).apply();
    }

    public static void siteHomeDel(Context c, String host) {
        if (host == null || host.trim().length() == 0) {
            return;
        }
        p(c).edit().remove("hm_" + key(host)).apply();
    }

    public static String learnStore(Context c) {
        return p(c).getString("learnAll", "");
    }

    public static void learnStoreSet(Context c, String json) {
        if (json == null || json.length() < 4 || json.length() > 300000) {
            return;
        }
        p(c).edit().putString("learnAll", json).apply();
    }

    public static String webHis(Context c) {
        return p(c).getString("webHis", "");
    }

    public static void webHisSet(Context c, String v) {
        if (v == null) {
            v = "";
        }
        if (v.length() > 60000) {
            v = v.substring(0, 60000);
        }
        p(c).edit().putString("webHis", v).apply();
    }

    public static String webUa(Context c) {
        String v = p(c).getString("webUa", "pc");
        return v == null || v.length() == 0 ? "pc" : v;
    }

    public static void webUaSet(Context c, String v) {
        String s1 = "mobile".equals(v) ? "mobile" : "pc";
        p(c).edit().putString("webUa", s1).apply();
    }

    public static String siteNote(Context c, String host) {
        if (host == null || host.trim().length() == 0) {
            return "";
        }
        return p(c).getString(key(host), "");
    }

    public static void siteNoteSet(Context c, String host, long at, int state, String why) {
        if (host == null || host.trim().length() == 0) {
            return;
        }
        String w = why == null ? "" : why.replace("|", "/").replace("\n", " ");
        if (w.length() > 90) {
            w = w.substring(0, 90);
        }
        p(c).edit().putString(key(host), state + "|" + at + "|" + w).apply();
    }

    public void save(Context c) {
        p(c).edit()
                .putInt("dmin", delayMin)
                .putInt("dmax", delayMax)
                .putInt("steps", maxSteps)
                .putString("ua", ua)
                .putBoolean("auto", autoContinue)
                .putBoolean("keep", keepAlive)
                .putBoolean("touch", confirmTouch)
                .putBoolean("risky", confirmRisky)
                .putBoolean("autostart", autoStart)
                .putBoolean("autotake", autoTakeover)
                .putString("notes", notes)
                .putInt("font", font)
                .putString("chatUrl", chatUrl)
                .putString("appChat", appChat)
                .putString("home", home)
                .apply();
    }
}