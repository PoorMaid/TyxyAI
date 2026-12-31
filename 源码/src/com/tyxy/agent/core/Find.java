package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.Locale;

public final class Find {

    public static final int NONE = -1;
    public static final int EXACT = 0;
    public static final int CONTAINS = 1;
    public static final int LOOSE = 2;

    static final int NEAR_MIN = 34;
    static final int NEAR_MAX = 8;

    Find() {
    }

    public static String norm(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == 0x3000 || c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                continue;
            }
            if (c >= 0xFF01 && c <= 0xFF5E) {
                c = (char) (c - 0xFEE0);
            }
            b.append(c);
        }
        return b.toString().toLowerCase(Locale.US);
    }

    public static String core(String s) {
        String n = norm(s);
        StringBuilder b = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                b.append(c);
            }
        }
        return b.toString();
    }

    public static int level(String need, String hay) {
        String a = norm(need);
        if (a.length() == 0) {
            return NONE;
        }
        String b = norm(hay);
        if (b.length() == 0) {
            return NONE;
        }
        if (b.equals(a)) {
            return EXACT;
        }
        if (b.indexOf(a) >= 0) {
            return CONTAINS;
        }
        String ca = core(a);
        String cb = core(b);
        if (ca.length() > 0 && cb.indexOf(ca) >= 0) {
            return LOOSE;
        }
        return NONE;
    }

    public static String way(int lv) {
        if (lv == EXACT) {
            return "exact";
        }
        if (lv == CONTAINS) {
            return "contains";
        }
        if (lv == LOOSE) {
            return "loose";
        }
        return "none";
    }

    public static int sim(String need, String hay) {
        String a = norm(need);
        String b = norm(hay);
        if (a.length() == 0 || b.length() == 0) {
            return 0;
        }
        if (b.equals(a)) {
            return 100;
        }
        int at = b.indexOf(a);
        if (at >= 0) {
            int v = 100 - (b.length() - a.length()) * 40 / Math.max(1, b.length());
            return v < 62 ? 62 : v;
        }
        int i = 0;
        int n = b.length();
        int hit = 0;
        for (int k = 0; k < a.length(); k++) {
            char ch = a.charAt(k);
            int p = -1;
            for (int q = i; q < n; q++) {
                if (b.charAt(q) == ch) {
                    p = q;
                    break;
                }
            }
            if (p >= 0) {
                hit++;
                i = p + 1;
            }
        }
        int base = hit * 100 / a.length();
        if (b.length() > a.length() * 3) {
            base -= 15;
        }
        if (base < 0) {
            base = 0;
        }
        return base;
    }

    public static boolean same(String a, String b) {
        String x = norm(a);
        String y = norm(b);
        if (x.length() == 0 || y.length() == 0) {
            return false;
        }
        return x.equals(y) || core(x).equals(core(y));
    }

    public static ArrayList<String> top(String[] hay, String need, int n) {
        ArrayList<String> out = new ArrayList<String>();
        if (hay == null || need == null || norm(need).length() == 0) {
            return out;
        }
        int lim = n <= 0 ? NEAR_MAX : n;
        ArrayList<Integer> sc = new ArrayList<Integer>();
        for (int i = 0; i < hay.length; i++) {
            String h = hay[i];
            if (h == null || norm(h).length() == 0) {
                continue;
            }
            int v = sim(need, h);
            if (v < NEAR_MIN) {
                continue;
            }
            int pos = -1;
            for (int k = 0; k < out.size(); k++) {
                if (same(h, out.get(k))) {
                    pos = k;
                    break;
                }
            }
            if (pos >= 0) {
                if (sc.get(pos).intValue() < v) {
                    sc.set(pos, Integer.valueOf(v));
                    out.set(pos, h);
                }
                continue;
            }
            out.add(h);
            sc.add(Integer.valueOf(v));
        }
        for (int i = 0; i < out.size(); i++) {
            for (int k = i + 1; k < out.size(); k++) {
                if (sc.get(k).intValue() > sc.get(i).intValue()) {
                    String th = out.get(i);
                    out.set(i, out.get(k));
                    out.set(k, th);
                    Integer ts = sc.get(i);
                    sc.set(i, sc.get(k));
                    sc.set(k, ts);
                }
            }
        }
        while (out.size() > lim) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    public static String hint(ArrayList<String> near, String need) {
        if (near == null || near.size() == 0) {
            return "没有相近的，先 <ui/> 看全部可点元素，或用文字更短的关键词再试。";
        }
        StringBuilder b = new StringBuilder();
        b.append("你是不是想点这些？");
        for (int i = 0; i < near.size(); i++) {
            String one = near.get(i);
            if (one.length() > 24) {
                one = one.substring(0, 24) + "…";
            }
            b.append(i == 0 ? " " : " / ").append('「').append(one).append('」');
        }
        b.append("（照抄其中一个当 text）");
        return b.toString();
    }

    public static String text() {
        return "元素匹配内核：归一化（去空白、全角转半角、小写）+ 三级匹配（完全相同 / 包含 / 忽略标点后包含）+ 相似度打分与近似候选排序。"
                + " 阈值 " + NEAR_MIN + " 分、最多 " + NEAR_MAX + " 个候选。";
    }
}
