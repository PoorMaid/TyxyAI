package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

public class HitMem {

    static SharedPreferences p(Context c) {
        if (c == null) {
            return null;
        }
        return c.getSharedPreferences("hitmem", Context.MODE_PRIVATE);
    }

    static String key(String pkg, String label) {
        String p = pkg == null ? "?" : pkg.trim();
        String l = label == null ? "" : label.trim().toLowerCase(java.util.Locale.US);
        if (l.length() > 24) {
            l = l.substring(0, 24);
        }
        return p + "|" + l;
    }

    static JSONObject cached;
    static long cachedAt;

    static JSONObject load(Context c) {
        long now = System.currentTimeMillis();
        if (cached != null && now - cachedAt < 4000L) {
            return cached;
        }
        SharedPreferences sp = p(c);
        if (sp == null) {
            return new JSONObject();
        }
        try {
            cached = new JSONObject(sp.getString("m", "{}"));
        } catch (Throwable t) {
            cached = new JSONObject();
        }
        cachedAt = now;
        return cached;
    }

    static void save(Context c, JSONObject o) {
        SharedPreferences sp = p(c);
        if (sp == null) {
            return;
        }
        try {
            sp.edit().putString("m", o.toString()).apply();
            cached = o;
            cachedAt = System.currentTimeMillis();
        } catch (Throwable t) {
        }
    }

    public static void mark(Context c, String pkg, String label, boolean ok) {
        if (label == null || label.trim().length() == 0) {
            return;
        }
        try {
            JSONObject o = load(c);
            String k = key(pkg, label);
            JSONObject v = o.optJSONObject(k);
            if (v == null) {
                v = new JSONObject();
            }
            int good = v.optInt("g", 0);
            int bad = v.optInt("b", 0);
            if (ok) {
                good++;
            } else {
                bad++;
            }
            v.put("g", Math.min(good, 9));
            v.put("b", Math.min(bad, 9));
            v.put("t", System.currentTimeMillis());
            o.put(k, v);
            if (o.length() > 120) {
                String[] ks = new String[o.length()];
                java.util.Iterator<String> it = o.keys();
                int i = 0;
                while (it.hasNext() && i < ks.length) {
                    ks[i++] = it.next();
                }
                java.util.Arrays.sort(ks);
                for (int j = 0; j < ks.length - 100; j++) {
                    if (ks[j] != null) {
                        o.remove(ks[j]);
                    }
                }
            }
            save(c, o);
        } catch (Throwable t) {
        }
    }

    public static String note(Context c, String pkg, String label) {
        if (label == null || label.trim().length() == 0) {
            return "";
        }
        try {
            JSONObject o = load(c);
            JSONObject v = o.optJSONObject(key(pkg, label));
            if (v == null) {
                return "";
            }
            int g = v.optInt("g", 0);
            int b = v.optInt("b", 0);
            if (b > 0 && g == 0) {
                return " 上次点没反应" + (b > 1 ? "×" + b : "");
            }
            if (g > 0 && b == 0) {
                return " 上次点成功";
            }
            if (g > 0 && b > 0) {
                return " 点过 " + g + " 成 " + b + " 败";
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    public static String dump(Context c) {
        try {
            JSONObject o = load(c);
            if (o.length() == 0) {
                return "还没有点过东西的记录";
            }
            StringBuilder b = new StringBuilder();
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject v = o.optJSONObject(k);
                if (v == null) {
                    continue;
                }
                b.append(k).append(" 成").append(v.optInt("g", 0)).append(" 败").append(v.optInt("b", 0)).append('\n');
            }
            return b.toString().trim();
        } catch (Throwable t) {
            return "读不出来：" + t;
        }
    }

    public static void clear(Context c) {
        SharedPreferences sp = p(c);
        if (sp != null) {
            sp.edit().remove("m").apply();
            cached = null;
            cachedAt = 0;
        }
    }
}
