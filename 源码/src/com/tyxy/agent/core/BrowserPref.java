package com.tyxy.agent.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;

public final class BrowserPref {

    private static final String K_TZ = "bz_tz";
    private static final String K_IMG = "bz_img";
    private static final String K_NIGHT = "bz_night";
    private static final String K_BOOK = "bz_book";
    private static final String K_ENGINE = "bz_engine";
    private static final String K_HOME = "bz_home";
    private static final String K_C3 = "bz_c3";
    private static final String K_AD = "bz_ad";
    private static final String K_BTN_BACK = "bz_btn_back";
    private static final String K_BTN_FWD = "bz_btn_fwd";
    private static final String K_BTN_GO = "bz_btn_go";
    private static final String K_BTN_TABS = "bz_btn_tabs";

    private static final int[] ZOOM = new int[]{100, 125, 150};
    private static final String SEP = "\u0001";
    private static final String NL = "\n";

    private static final String[][] ENGINES = new String[][]{
            {"bing", "Bing", "https://www.bing.com/search?q=%s"},
            {"baidu", "百度", "https://www.baidu.com/s?wd=%s"},
            {"ddg", "DuckDuckGo", "https://duckduckgo.com/?q=%s"},
            {"sogou", "搜狗", "https://www.sogou.com/web?query=%s"}
    };
    private static final String DEF_ENGINE = "bing";
    private static final String DEF_HOME = "https://www.bing.com/";

    private BrowserPref() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static int zoomCount() {
        return ZOOM.length;
    }

    public static int zoomPct(Context c) {
        int i = sp(c).getInt(K_TZ, 0);
        if (i < 0 || i >= ZOOM.length) {
            i = 0;
        }
        return ZOOM[i];
    }

    public static int zoomIdx(Context c) {
        int i = sp(c).getInt(K_TZ, 0);
        return i < 0 || i >= ZOOM.length ? 0 : i;
    }

    public static int cycleZoom(Context c) {
        int n = (zoomIdx(c) + 1) % ZOOM.length;
        sp(c).edit().putInt(K_TZ, n).apply();
        return n;
    }

    public static String zoomLabel(Context c) {
        return zoomPct(c) + "%";
    }

    private static boolean hasEngine(String k) {
        for (int i = 0; i < ENGINES.length; i++) {
            if (ENGINES[i][0].equals(k)) {
                return true;
            }
        }
        return false;
    }

    public static String[][] engines() {
        return ENGINES;
    }

    public static String engineKey(Context c) {
        String k = sp(c).getString(K_ENGINE, DEF_ENGINE);
        return hasEngine(k) ? k : DEF_ENGINE;
    }

    public static String engineLabel(Context c) {
        String k = engineKey(c);
        for (int i = 0; i < ENGINES.length; i++) {
            if (ENGINES[i][0].equals(k)) {
                return ENGINES[i][1];
            }
        }
        return k;
    }

    public static String engineUrl(Context c, String query) {
        String k = engineKey(c);
        String tpl = ENGINES[0][2];
        for (int i = 0; i < ENGINES.length; i++) {
            if (ENGINES[i][0].equals(k)) {
                tpl = ENGINES[i][2];
                break;
            }
        }
        String q = query == null ? "" : query.trim();
        return tpl.replace("%s", android.net.Uri.encode(q));
    }

    public static void setEngine(Context c, String k) {
        if (hasEngine(k)) {
            sp(c).edit().putString(K_ENGINE, k).apply();
        }
    }

    public static String home(Context c) {
        String h = sp(c).getString(K_HOME, DEF_HOME);
        return h == null || h.length() == 0 ? DEF_HOME : h;
    }

    public static void setHome(Context c, String u) {
        String h = u == null ? "" : u.trim();
        if (h.length() == 0) {
            h = DEF_HOME;
        }
        sp(c).edit().putString(K_HOME, h).apply();
    }

    public static boolean blockImage(Context c) {
        return sp(c).getBoolean(K_IMG, false);
    }

    public static void setBlockImage(Context c, boolean v) {
        sp(c).edit().putBoolean(K_IMG, v).apply();
    }

    public static boolean night(Context c) {
        return sp(c).getBoolean(K_NIGHT, false);
    }

    public static void setNight(Context c, boolean v) {
        sp(c).edit().putBoolean(K_NIGHT, v).apply();
    }

    public static boolean thirdPartyCookie(Context c) {
        return sp(c).getBoolean(K_C3, true);
    }

    public static void setThirdPartyCookie(Context c, boolean v) {
        sp(c).edit().putBoolean(K_C3, v).apply();
    }

    public static boolean blockAd(Context c) {
        return sp(c).getBoolean(K_AD, true);
    }

    public static void setBlockAd(Context c, boolean v) {
        sp(c).edit().putBoolean(K_AD, v).apply();
    }

    public static boolean btnBack(Context c) {
        return sp(c).getBoolean(K_BTN_BACK, true);
    }

    public static boolean btnFwd(Context c) {
        return sp(c).getBoolean(K_BTN_FWD, true);
    }

    public static boolean btnGo(Context c) {
        return sp(c).getBoolean(K_BTN_GO, true);
    }

    public static boolean btnTabs(Context c) {
        return sp(c).getBoolean(K_BTN_TABS, true);
    }

    public static void setBtnBack(Context c, boolean v) {
        sp(c).edit().putBoolean(K_BTN_BACK, v).apply();
    }

    public static void setBtnFwd(Context c, boolean v) {
        sp(c).edit().putBoolean(K_BTN_FWD, v).apply();
    }

    public static void setBtnGo(Context c, boolean v) {
        sp(c).edit().putBoolean(K_BTN_GO, v).apply();
    }

    public static void setBtnTabs(Context c, boolean v) {
        sp(c).edit().putBoolean(K_BTN_TABS, v).apply();
    }

    public static final String GROUP_RAW = "未分组";

    public static ArrayList<String[]> books(Context c) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        String v = sp(c).getString(K_BOOK, "");
        if (v == null || v.length() == 0) {
            return out;
        }
        String[] lines = v.split(NL);
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i];
            if (ln == null || ln.length() == 0) {
                continue;
            }
            String[] p = ln.split(SEP, -1);
            String g;
            String t;
            String u;
            if (p.length >= 3) {
                g = p[0];
                t = p[1];
                u = p[2];
            } else if (p.length == 2) {
                g = GROUP_RAW;
                t = p[0];
                u = p[1];
            } else {
                continue;
            }
            if (u.length() > 0) {
                out.add(new String[]{g, t, u});
            }
        }
        return out;
    }

    public static boolean hasBook(Context c, String url) {
        if (url == null || url.length() == 0) {
            return false;
        }
        ArrayList<String[]> bs = books(c);
        for (int i = 0; i < bs.size(); i++) {
            if (url.equals(bs.get(i)[2])) {
                return true;
            }
        }
        return false;
    }

    public static boolean addBook(Context c, String group, String title, String url) {
        if (url == null || url.trim().length() == 0) {
            return false;
        }
        String u = url.trim();
        if (hasBook(c, u)) {
            return false;
        }
        String g = group == null || group.trim().length() == 0 ? GROUP_RAW : group.trim();
        String t = title == null ? "" : title.trim();
        if (t.length() == 0) {
            t = u;
        }
        g = g.replace(SEP, " ").replace(NL, " ");
        t = t.replace(SEP, " ").replace(NL, " ");
        u = u.replace(SEP, " ").replace(NL, " ");
        ArrayList<String[]> bs = books(c);
        bs.add(0, new String[]{g, t, u});
        save(c, bs);
        return true;
    }

    public static void delBook(Context c, String url) {
        if (url == null || url.length() == 0) {
            return;
        }
        ArrayList<String[]> bs = books(c);
        ArrayList<String[]> out = new ArrayList<String[]>();
        for (int i = 0; i < bs.size(); i++) {
            if (!url.equals(bs.get(i)[2])) {
                out.add(bs.get(i));
            }
        }
        save(c, out);
    }

    public static void renameBook(Context c, String url, String newTitle) {
        if (url == null || url.length() == 0) {
            return;
        }
        String t = newTitle == null ? "" : newTitle.trim();
        if (t.length() == 0) {
            t = url;
        }
        t = t.replace(SEP, " ").replace(NL, " ");
        ArrayList<String[]> bs = books(c);
        for (int i = 0; i < bs.size(); i++) {
            if (url.equals(bs.get(i)[2])) {
                bs.get(i)[1] = t;
            }
        }
        save(c, bs);
    }

    public static void setBookGroup(Context c, String url, String group) {
        if (url == null || url.length() == 0) {
            return;
        }
        String g = group == null || group.trim().length() == 0 ? GROUP_RAW : group.trim();
        g = g.replace(SEP, " ").replace(NL, " ");
        ArrayList<String[]> bs = books(c);
        for (int i = 0; i < bs.size(); i++) {
            if (url.equals(bs.get(i)[2])) {
                bs.get(i)[0] = g;
            }
        }
        save(c, bs);
    }

    private static void save(Context c, ArrayList<String[]> bs) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < bs.size(); i++) {
            String[] one = bs.get(i);
            if (one[2].length() == 0) {
                continue;
            }
            if (b.length() > 0) {
                b.append(NL);
            }
            b.append(one[0]).append(SEP).append(one[1]).append(SEP).append(one[2]);
        }
        String v = b.toString();
        if (v.length() > 60000) {
            v = v.substring(0, 60000);
        }
        sp(c).edit().putString(K_BOOK, v).apply();
    }
}
