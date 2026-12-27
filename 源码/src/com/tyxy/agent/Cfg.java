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
    public boolean apiOnly;
    public boolean apiYield = true;
    public int apiWaitMs = 12000;
    public String notes = "";
    public String home = "";
    public int ctxBudget = Ctx.budget;

    public static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static int clamp(int v, int lo, int hi) {
        if (v < lo) {
            return lo;
        }
        if (v > hi) {
            return hi;
        }
        return v;
    }

    public static Cfg load(Context c) {
        Cfg s = new Cfg();
        SharedPreferences sp = p(c);
        int dmin = sp.getInt("dmin", 3000);
        int dmax = sp.getInt("dmax", 7000);
        dmin = clamp(dmin, 0, 60000);
        dmax = clamp(dmax, 0, 120000);
        if (dmax < dmin) {
            dmax = dmin;
        }
        s.delayMin = dmin;
        s.delayMax = dmax;
        s.maxSteps = clamp(sp.getInt("steps", 30), 1, 500);
        s.ua = sp.getString("ua", UA_AUTO);
        s.autoContinue = sp.getBoolean("auto", false);
        s.keepAlive = sp.getBoolean("keep", true);
        s.confirmTouch = sp.getBoolean("touch", false);
        s.confirmRisky = sp.getBoolean("risky", true);
        s.autoStart = sp.getBoolean("autostart", true);
        s.autoTakeover = sp.getBoolean("autotake", true);
        s.apiOnly = sp.getBoolean("apionly", false);
        s.apiYield = sp.getBoolean("apiyield", true);
        s.apiWaitMs = clamp(sp.getInt("apiwait", 12000), 1000, 120000);
        s.notes = sp.getString("notes", "");
        s.font = clamp(sp.getInt("font", 14), 10, 24);
        s.chatUrl = sp.getString("chatUrl", "");
        s.appChat = sp.getString("appChat", "");
        s.home = sp.getString("home", "");
        int cb = sp.getInt("ctxBudget", Ctx.budget);
        if (cb < Ctx.MIN_BUDGET) {
            cb = Ctx.MIN_BUDGET;
        }
        if (cb > Ctx.MAX_BUDGET) {
            cb = Ctx.MAX_BUDGET;
        }
        s.ctxBudget = cb;
        Ctx.budget = cb;
        return s;
    }

    static String key(String host) {
        String h = host == null ? "" : host.trim().toLowerCase(java.util.Locale.US);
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

    public static String scriptBindJson(Context c) {
        return p(c).getString("scriptBind", "{}");
    }

    public static void scriptBindSet(Context c, String json) {
        if (json == null) {
            json = "{}";
        }
        p(c).edit().putString("scriptBind", json).apply();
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

    public static long siteLive(Context c, String host) {
        if (host == null || host.length() == 0) {
            return 0L;
        }
        try {
            return p(c).getLong("live_" + key(host), 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static void siteLiveSet(Context c, String host, long at) {
        if (host == null || host.length() == 0) {
            return;
        }
        p(c).edit().putLong("live_" + key(host), at).apply();
    }

    public static String siteLiveText(Context c, String host) {
        long t = siteLive(c, host);
        if (t <= 0) {
            return "";
        }
        try {
            return new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(new java.util.Date(t));
        } catch (Throwable t2) {
            return "记过";
        }
    }

    public static String junkWords(Context c) {
        String v = p(c).getString("junkWords", "");
        return v == null ? "" : v;
    }

    public static void junkWordsSet(Context c, String v) {
        if (v == null) {
            v = "";
        }
        if (v.length() > 2000) {
            v = v.substring(0, 2000);
        }
        p(c).edit().putString("junkWords", v).apply();
    }

    public static String junkWordsJs(Context c) {
        String v = junkWords(c);
        if (v.length() == 0) {
            return "[]";
        }
        String[] parts = v.split("[,\uff0c\\n]");
        StringBuilder b = new StringBuilder("[");
        int n = 0;
        for (int i = 0; i < parts.length; i++) {
            String one = parts[i] == null ? "" : parts[i].trim();
            if (one.length() == 0 || one.length() > 14) {
                continue;
            }
            if (n++ > 0) {
                b.append(',');
            }
            b.append(org.json.JSONObject.quote(one));
            if (n >= 40) {
                break;
            }
        }
        return b.append(']').toString();
    }

    public static String webUa(Context c) {
        String v = p(c).getString("webUa", "pc");
        return v == null || v.length() == 0 ? "pc" : v;
    }

    public static void webUaSet(Context c, String v) {
        String s1 = "mobile".equals(v) ? "mobile" : "pc";
        p(c).edit().putString("webUa", s1).apply();
    }

    static final int FAV_MAX = 12;

    public static java.util.ArrayList<String[]> favList(Context c) {
        java.util.ArrayList<String[]> out = new java.util.ArrayList<String[]>();
        try {
            org.json.JSONArray a = new org.json.JSONArray(p(c).getString("favs", "[]"));
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String u = o.optString("u", "");
                if (u.startsWith("http")) {
                    out.add(new String[]{o.optString("n", ""), u});
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    static String favHost(String u) {
        return com.tyxy.agent.Site.host(u == null ? "" : u).toLowerCase(java.util.Locale.US);
    }

    public static boolean favHas(Context c, String home) {
        String h = favHost(home);
        if (h.length() == 0) {
            return false;
        }
        java.util.ArrayList<String[]> l = favList(c);
        for (int i = 0; i < l.size(); i++) {
            if (favHost(l.get(i)[1]).equals(h)) {
                return true;
            }
        }
        return false;
    }

    public static void favAdd(Context c, String name, String home) {
        if (home == null || !home.startsWith("http")) {
            return;
        }
        java.util.ArrayList<String[]> l = favList(c);
        String h = favHost(home);
        for (int i = 0; i < l.size(); i++) {
            if (favHost(l.get(i)[1]).equals(h)) {
                return;
            }
        }
        String n = name == null ? "" : name.trim();
        if (n.length() == 0) {
            n = h;
        }
        if (n.length() > 30) {
            n = n.substring(0, 30);
        }
        l.add(0, new String[]{n, home.trim()});
        while (l.size() > FAV_MAX) {
            l.remove(l.size() - 1);
        }
        org.json.JSONArray a = new org.json.JSONArray();
        for (int i = 0; i < l.size(); i++) {
            org.json.JSONObject o = new org.json.JSONObject();
            try {
                o.put("n", l.get(i)[0]);
                o.put("u", l.get(i)[1]);
                a.put(o);
            } catch (Throwable t) {
            }
        }
        p(c).edit().putString("favs", a.toString()).apply();
    }

    public static void favDel(Context c, String home) {
        String h = favHost(home);
        java.util.ArrayList<String[]> l = favList(c);
        java.util.ArrayList<String[]> out = new java.util.ArrayList<String[]>();
        for (int i = 0; i < l.size(); i++) {
            if (!favHost(l.get(i)[1]).equals(h)) {
                out.add(l.get(i));
            }
        }
        org.json.JSONArray a = new org.json.JSONArray();
        for (int i = 0; i < out.size(); i++) {
            org.json.JSONObject o = new org.json.JSONObject();
            try {
                o.put("n", out.get(i)[0]);
                o.put("u", out.get(i)[1]);
                a.put(o);
            } catch (Throwable t) {
            }
        }
        p(c).edit().putString("favs", a.toString()).apply();
    }

    public static int favAddMany(Context c, java.util.List<String[]> items) {
        int n = 0;
        if (items == null) {
            return 0;
        }
        for (int i = 0; i < items.size(); i++) {
            String[] it = items.get(i);
            if (it == null || it.length < 2 || it[1] == null) {
                continue;
            }
            boolean had = favHas(c, it[1]);
            favAdd(c, it[0], it[1]);
            if (!had) {
                n++;
            }
        }
        return n;
    }

    public static int favDelMany(Context c, java.util.List<String> homes) {
        int n = 0;
        if (homes == null) {
            return 0;
        }
        for (int i = 0; i < homes.size(); i++) {
            String h = homes.get(i);
            if (h == null || h.trim().length() == 0) {
                continue;
            }
            if (favHas(c, h)) {
                favDel(c, h);
                n++;
            }
        }
        return n;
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
                .putBoolean("apionly", apiOnly)
                .putBoolean("apiyield", apiYield)
                .putInt("apiwait", apiWaitMs)
                .putString("notes", notes)
                .putInt("font", font)
                .putString("chatUrl", chatUrl)
                .putString("appChat", appChat)
                .putString("home", home)
                .putInt("ctxBudget", Ctx.budget)
                .apply();
    }
}