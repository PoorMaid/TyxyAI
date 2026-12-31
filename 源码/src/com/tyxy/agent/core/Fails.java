package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class Fails {

    public static final int BY_MAX = 40;
    public static final int TAIL_MAX = 120;

    static final AtomicInteger N = new AtomicInteger();
    static volatile String last = "";
    static volatile String where = "";
    static volatile long at = 0L;
    static final Map<String, Integer> BY = new LinkedHashMap<String, Integer>();
    static final Map<String, String> TAIL = new LinkedHashMap<String, String>();

    public static void add(String src, Throwable t) {
        if (t == null) {
            put(src, "未知异常");
            return;
        }
        String m = t.getMessage();
        put(src, t.getClass().getSimpleName() + (m == null || m.length() == 0 ? "" : " " + cut(m)));
    }

    public static void addText(String src, String why) {
        put(src, why == null || why.length() == 0 ? "没有原因" : cut(why));
    }

    static String cut(String s) {
        String v = s.replace('\n', ' ').trim();
        return v.length() > TAIL_MAX ? v.substring(0, TAIL_MAX) : v;
    }

    static synchronized void put(String src, String why) {
        String w = src == null || src.trim().length() == 0 ? "other" : src.trim();
        N.incrementAndGet();
        last = why;
        where = w;
        at = System.currentTimeMillis();
        Integer n = BY.get(w);
        BY.put(w, Integer.valueOf(n == null ? 1 : n.intValue() + 1));
        TAIL.put(w, why);
        while (BY.size() > BY_MAX) {
            String first = null;
            for (String k : BY.keySet()) {
                first = k;
                break;
            }
            if (first == null) {
                break;
            }
            BY.remove(first);
            TAIL.remove(first);
        }
    }

    public static int count() {
        return N.get();
    }

    public static int count(String src) {
        if (src == null) {
            return 0;
        }
        String w = src.trim();
        synchronized (Fails.class) {
            Integer n = BY.get(w);
            if (n != null) {
                return n.intValue();
            }
            int sum = 0;
            String pre = w + ":";
            for (Map.Entry<String, Integer> e : BY.entrySet()) {
                if (e.getKey().startsWith(pre)) {
                    sum += e.getValue().intValue();
                }
            }
            return sum;
        }
    }

    public static String last() {
        return last;
    }

    public static String where() {
        return where;
    }

    public static long at() {
        return at;
    }

    public static String brief() {
        int n = N.get();
        if (n == 0) {
            return "";
        }
        String w = where;
        String l = last;
        StringBuilder b = new StringBuilder();
        b.append("异常 ").append(n).append(" 次");
        if (w.length() > 0) {
            b.append("，最近在 ").append(w);
        }
        if (l.length() > 0) {
            b.append("：").append(l);
        }
        return b.toString();
    }

    public static List<String> lines(int max) {
        List<String> out = new ArrayList<String>();
        synchronized (Fails.class) {
            int lim = max <= 0 ? BY_MAX : max;
            for (Map.Entry<String, Integer> e : BY.entrySet()) {
                if (out.size() >= lim) {
                    break;
                }
                String t = TAIL.get(e.getKey());
                out.add(e.getKey() + " ×" + e.getValue() + (t == null || t.length() == 0 ? "" : "：" + t));
            }
        }
        return out;
    }

    public static String text() {
        int n = N.get();
        if (n == 0) {
            return "没有异常记录";
        }
        StringBuilder b = new StringBuilder();
        b.append(brief()).append('\n');
        List<String> ls = lines(8);
        for (int i = 0; i < ls.size(); i++) {
            b.append("· ").append(ls.get(i));
            if (i + 1 < ls.size()) {
                b.append('\n');
            }
        }
        if (BY.size() > 8) {
            b.append("\n还有 ").append(BY.size() - 8).append(" 类没列出");
        }
        return b.toString();
    }

    public static synchronized void clear() {
        N.set(0);
        last = "";
        where = "";
        at = 0L;
        BY.clear();
        TAIL.clear();
    }
}
