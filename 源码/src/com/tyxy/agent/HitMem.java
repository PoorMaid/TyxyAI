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
        mark(c, pkg, label, ok, "");
    }

    public static void mark(Context c, String pkg, String label, boolean ok, String way) {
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
                if (way != null && way.trim().length() > 0 && !"都没中".equals(way)) {
                    v.put("w", way.trim());
                }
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
            publish(c);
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
            String w = v.optString("w", "");
            String wt = w.length() == 0 ? "" : "（上次走「" + w + "」）";
            if (b > 0 && g == 0) {
                return " 上次点没反应" + (b > 1 ? "×" + b : "");
            }
            if (g > 0 && b == 0) {
                return " 上次点成功" + wt;
            }
            if (g > 0 && b > 0) {
                return " 点过 " + g + " 成 " + b + " 败" + wt;
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    public static int[] tally(Context c) {
        int good = 0;
        int bad = 0;
        int keys = 0;
        try {
            JSONObject o = load(c);
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                JSONObject v = o.optJSONObject(it.next());
                if (v == null) {
                    continue;
                }
                keys++;
                good += v.optInt("g", 0);
                bad += v.optInt("b", 0);
            }
        } catch (Throwable t) {
        }
        return new int[]{keys, good, bad};
    }

    public static void publish(Context c) {
        try {
            int[] t = tally(c);
            int all = t[1] + t[2];
            com.tyxy.agent.core.Health.setTouch(t[0], t[1], t[2],
                    all <= 0 ? "还没记下点击成败" : ("点过 " + t[0] + " 个元素，成 " + t[1] + " 次 / 败 " + t[2]
                            + " 次，成功率 " + (t[1] * 100 / all) + "%"));
        } catch (Throwable t) {
        }
    }

    public static String rate(Context c) {
        int[] t = tally(c);
        int all = t[1] + t[2];
        if (all <= 0) {
            return "还没记下点击成败";
        }
        return "点过 " + t[0] + " 个元素，成 " + t[1] + " 次 / 败 " + t[2] + " 次，成功率 " + (t[1] * 100 / all) + "%";
    }

    public static String only(Context c, String kw) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return dump(c);
        }
        try {
            JSONObject o = load(c);
            if (o.length() == 0) {
                return "还没有点过东西的记录";
            }
            StringBuilder b = new StringBuilder();
            int hit = 0;
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String key = it.next();
                if (key.toLowerCase(java.util.Locale.US).indexOf(k) < 0) {
                    continue;
                }
                JSONObject v = o.optJSONObject(key);
                if (v == null) {
                    continue;
                }
                hit++;
                b.append(key).append(" 成").append(v.optInt("g", 0)).append(" 败").append(v.optInt("b", 0));
                String w = v.optString("w", "");
                if (w.length() > 0) {
                    b.append(" 上次走=").append(w);
                }
                b.append('\n');
            }
            if (hit == 0) {
                return "没有含『" + kw + "』的记录，" + rate(c);
            }
            return "含『" + kw + "』的 " + hit + " 条：" + "\n" + b.toString().trim();
        } catch (Throwable t) {
            return "读不出来：" + t;
        }
    }

    public static String stuck(Context c, int minBad) {
        int need = minBad < 1 ? 2 : minBad;
        try {
            JSONObject o = load(c);
            if (o.length() == 0) {
                return "还没有点过东西的记录";
            }
            java.util.ArrayList<String> ks = new java.util.ArrayList<String>();
            java.util.ArrayList<Integer> bs = new java.util.ArrayList<Integer>();
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject v = o.optJSONObject(k);
                if (v == null) {
                    continue;
                }
                int g = v.optInt("g", 0);
                int b = v.optInt("b", 0);
                if (b < need || b <= g) {
                    continue;
                }
                ks.add(k);
                bs.add(Integer.valueOf(b * 100 + (9 - g)));
            }
            if (ks.size() == 0) {
                return "没有反复点不动的元素（判据：败 ≥ " + need + " 次且败多于成）。" + rate(c);
            }
            for (int i = 0; i < ks.size(); i++) {
                for (int j = i + 1; j < ks.size(); j++) {
                    if (bs.get(j).intValue() > bs.get(i).intValue()) {
                        String tk = ks.get(i);
                        ks.set(i, ks.get(j));
                        ks.set(j, tk);
                        Integer tb = bs.get(i);
                        bs.set(i, bs.get(j));
                        bs.set(j, tb);
                    }
                }
            }
            StringBuilder b = new StringBuilder();
            b.append(rate(c)).append(" · 反复点不动 ").append(ks.size()).append(" 个：\n");
            int n = 0;
            for (int i = 0; i < ks.size() && n < 20; i++) {
                JSONObject v = o.optJSONObject(ks.get(i));
                b.append("· ").append(ks.get(i)).append(" 成").append(v == null ? 0 : v.optInt("g", 0))
                        .append(" 败").append(v == null ? 0 : v.optInt("b", 0));
                String w = v == null ? "" : v.optString("w", "");
                if (w.length() > 0) {
                    b.append(" 上次走=").append(w);
                }
                b.append('\n');
                n++;
            }
            b.append("这些别照原样硬点：先 <ui only=\"click\" fresh=\"1\"/> 看它在不在、描述和编号变了没，"
                    + "再用 <tap index=\"…\"/> 或 <tap x=\"…\" y=\"…\"/>，列表里滚走的用 <scrollto text=\"…\" tap=\"0\"/> 先确认位置。");
            return b.toString();
        } catch (Throwable t) {
            return "读不出来：" + t;
        }
    }

    public static String dump(Context c) {
        try {
            JSONObject o = load(c);
            if (o.length() == 0) {
                return "还没有点过东西的记录";
            }
            StringBuilder b = new StringBuilder();
            b.append(rate(c)).append('\n');
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject v = o.optJSONObject(k);
                if (v == null) {
                    continue;
                }
                b.append(k).append(" 成").append(v.optInt("g", 0)).append(" 败").append(v.optInt("b", 0));
                String w = v.optString("w", "");
                if (w.length() > 0) {
                    b.append(" 上次走=").append(w);
                }
                b.append('\n');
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
