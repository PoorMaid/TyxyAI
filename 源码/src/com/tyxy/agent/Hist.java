package com.tyxy.agent;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class Hist {

    public static final String KEY = "tasks";

    static String clean(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\t", " ").replace("\n", " ").replace("|", "/").trim();
        if (t.length() > max) {
            t = t.substring(0, max) + "…";
        }
        return t;
    }

    public static void add(Context c, String outcome, String why, ArrayList<Agent.Step> list, String tail) {
        if (c == null) {
            return;
        }
        try {
            int ok = 0;
            int bad = 0;
            long ms = 0;
            int n = 0;
            if (list != null) {
                n = list.size();
                for (int i = 0; i < list.size(); i++) {
                    Agent.Step s = list.get(i);
                    if (s.ok) {
                        ok++;
                    } else {
                        bad++;
                    }
                    ms += s.ms;
                }
            }
            String line = (outcome == null ? "-" : outcome) + "|" + n + "|" + ok + "|" + bad + "|" + (ms / 1000)
                    + "|" + clean(why, 60) + "|" + clean(tail, 120);
            ChatStore.append(c, KEY, "t", line);
        } catch (Throwable t) {
        }
    }

    public static String[] read(Context c, int n) {
        try {
            return ChatStore.tail(c, KEY, n);
        } catch (Throwable t) {
            return new String[0];
        }
    }

    public static void clear(Context c) {
        try {
            ChatStore.clear(c, KEY);
        } catch (Throwable t) {
        }
    }

    public static String when(long ms) {
        try {
            return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(ms));
        } catch (Throwable t) {
            return "";
        }
    }
}
