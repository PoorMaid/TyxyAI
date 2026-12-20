package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;

public class Quick {

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static java.util.ArrayList<String> list(Context c) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        String raw = sp(c).getString("quick_cmds", "");
        if (raw.length() == 0) {
            return out;
        }
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                String s = a.optString(i, "").trim();
                if (s.length() > 0) {
                    out.add(s);
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static void save(Context c, java.util.ArrayList<String> l) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < l.size(); i++) {
            String s = l.get(i);
            if (s != null && s.trim().length() > 0) {
                a.put(s.trim());
            }
        }
        sp(c).edit().putString("quick_cmds", a.toString()).apply();
    }

    public static void add(Context c, String s) {
        if (s == null || s.trim().length() == 0) {
            return;
        }
        java.util.ArrayList<String> l = list(c);
        if (l.size() >= 12) {
            return;
        }
        l.add(s.trim());
        save(c, l);
    }

    public static void set(Context c, int i, String s) {
        java.util.ArrayList<String> l = list(c);
        if (i < 0 || i >= l.size() || s == null || s.trim().length() == 0) {
            return;
        }
        l.set(i, s.trim());
        save(c, l);
    }

    public static void del(Context c, int i) {
        java.util.ArrayList<String> l = list(c);
        if (i < 0 || i >= l.size()) {
            return;
        }
        l.remove(i);
        save(c, l);
    }
}
