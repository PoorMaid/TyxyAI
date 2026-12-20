package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

public class Stats {

    static final String PREF = "stats";
    static final String[] NAME = {"root", "shizuku", "dhizuku", "app", "guard", "none", "other"};
    static final String[] KEY = {"r", "s", "d", "a", "g", "n", "o"};

    static final int[] N = new int[7];
    static final int[] OK = new int[7];
    static final long[] MS = new long[7];
    static final String[] LAST = new String[5];
    static int lastAt;
    static long saveAt;
    static boolean loaded;

    static Context ctx() {
        return Agent.UI;
    }

    static SharedPreferences p() {
        Context c = ctx();
        if (c == null) {
            return null;
        }
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        SharedPreferences sp = p();
        if (sp == null) {
            return;
        }
        for (int i = 0; i < 7; i++) {
            N[i] = sp.getInt("n" + KEY[i], 0);
            OK[i] = sp.getInt("k" + KEY[i], 0);
            MS[i] = sp.getLong("m" + KEY[i], 0L);
        }
    }

    static synchronized void save() {
        long now = System.currentTimeMillis();
        if (now - saveAt < 4000L) {
            return;
        }
        saveAt = now;
        SharedPreferences sp = p();
        if (sp == null) {
            return;
        }
        SharedPreferences.Editor e = sp.edit();
        for (int i = 0; i < 7; i++) {
            e.putInt("n" + KEY[i], N[i]);
            e.putInt("k" + KEY[i], OK[i]);
            e.putLong("m" + KEY[i], MS[i]);
        }
        e.apply();
    }

    static int idx(String via) {
        if (via == null || via.length() == 0) {
            return 6;
        }
        if (via.startsWith("root")) {
            return 0;
        }
        if (via.startsWith("shizuku")) {
            return 1;
        }
        if (via.startsWith("dhizuku")) {
            return 2;
        }
        if (via.startsWith("app")) {
            return 3;
        }
        if (via.startsWith("guard")) {
            return 4;
        }
        if (via.startsWith("none")) {
            return 5;
        }
        return 6;
    }

    static String oneLine(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ').replace('\r', ' ').trim();
        if (t.length() > 90) {
            t = t.substring(0, 90) + "…";
        }
        return t;
    }

    public static synchronized void hit(String via, int code, long ms, String out) {
        load();
        int k = idx(via);
        N[k]++;
        if (code >= 0) {
            OK[k]++;
        }
        MS[k] += ms < 0 ? 0 : ms;
        if (code < 0) {
            LAST[lastAt % LAST.length] = via + "  " + oneLine(out);
            lastAt++;
        }
        save();
    }

    public static synchronized void reset() {
        for (int i = 0; i < 7; i++) {
            N[i] = 0;
            OK[i] = 0;
            MS[i] = 0L;
        }
        for (int i = 0; i < LAST.length; i++) {
            LAST[i] = null;
        }
        lastAt = 0;
        loaded = true;
        saveAt = 0L;
        SharedPreferences sp = p();
        if (sp != null) {
            sp.edit().clear().apply();
        }
    }

    public static synchronized String text(int topN) {
        load();
        int all = 0;
        int allOk = 0;
        for (int i = 0; i < 7; i++) {
            all += N[i];
            allOk += OK[i];
        }
        StringBuilder sb = new StringBuilder();
        if (all == 0) {
            return "还没有执行记录。跑几条 <exec/> 再看，这里会按通道统计成功率和耗时。";
        }
        sb.append("通道统计（本机累计 ").append(all).append(" 次，成功 ").append(allOk)
                .append("，成功率 ").append(allOk * 100 / all).append("%）\n");
        int[] order = new int[7];
        for (int i = 0; i < 7; i++) {
            order[i] = i;
        }
        for (int i = 0; i < 6; i++) {
            for (int j = i + 1; j < 7; j++) {
                if (N[order[j]] > N[order[i]]) {
                    int t = order[i];
                    order[i] = order[j];
                    order[j] = t;
                }
            }
        }
        int shown = 0;
        for (int i = 0; i < 7; i++) {
            int k = order[i];
            if (N[k] == 0) {
                continue;
            }
            if (shown >= topN) {
                break;
            }
            shown++;
            long avg = N[k] == 0 ? 0 : MS[k] / N[k];
            sb.append(NAME[k]).append("：").append(N[k]).append(" 次")
                    .append("，成功 ").append(OK[k])
                    .append("，失败 ").append(N[k] - OK[k])
                    .append("，平均 ").append(avg >= 1000 ? (avg / 1000 + "s") : (avg + "ms"))
                    .append('\n');
        }
        int failShown = 0;
        for (int i = 0; i < LAST.length; i++) {
            if (LAST[i] == null) {
                continue;
            }
            if (failShown == 0) {
                sb.append("最近失败：\n");
            }
            sb.append("  · ").append(LAST[i]).append('\n');
            failShown++;
        }
        if (failShown == 0) {
            sb.append("最近没有失败记录。");
        } else {
            sb.append("要清零就 <stats reset=\"1\"/>。");
        }
        return sb.toString().trim();
    }

    public static synchronized String tip(String via) {
        load();
        int k = idx(via);
        if (N[k] >= 3 && N[k] - OK[k] >= 3 && (N[k] - OK[k]) * 2 >= N[k]) {
            return "通道 " + NAME[k] + " 累计 " + N[k] + " 次里有 " + (N[k] - OK[k])
                    + " 次失败，是这条通道本身不稳，不是这条命令写错。换通道再试，或 <stats/> 看最近失败原因。";
        }
        return "";
    }

    public static synchronized String brief() {
        load();
        int all = 0;
        int allOk = 0;
        for (int i = 0; i < 7; i++) {
            all += N[i];
            allOk += OK[i];
        }
        if (all == 0) {
            return "";
        }
        return "累计 " + all + " 次，成功率 " + (all == 0 ? 0 : (allOk * 100 / all)) + "%";
    }
}
