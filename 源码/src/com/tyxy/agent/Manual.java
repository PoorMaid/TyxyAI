package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

public class Manual {

    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    public static String lastUrl(Context c) {
        if (c == null) {
            return "";
        }
        return p(c).getString("manUrl", "");
    }

    public static long lastAt(Context c) {
        if (c == null) {
            return 0L;
        }
        return p(c).getLong("manAt", 0L);
    }

    public static boolean reuse(Context c) {
        if (c == null) {
            return true;
        }
        return p(c).getBoolean("manReuse", true);
    }

    public static boolean fullPrompt(Context c) {
        if (c == null) {
            return false;
        }
        return p(c).getBoolean("manFull", false);
    }

    public static void setFullPrompt(Context c, boolean v) {
        if (c == null) {
            return;
        }
        p(c).edit().putBoolean("manFull", v).apply();
    }

    public static void setReuse(Context c, boolean v) {
        if (c == null) {
            return;
        }
        p(c).edit().putBoolean("manReuse", v).apply();
    }

    public static boolean fresh(Context c, String url) {
        if (c == null || url == null || url.length() == 0) {
            return false;
        }
        if (!reuse(c)) {
            return false;
        }
        String u = lastUrl(c);
        long at = lastAt(c);
        if (!u.equals(url)) {
            return false;
        }
        return System.currentTimeMillis() - at < 6L * 3600 * 1000;
    }

    public static void mark(Context c, String url) {
        if (c == null || url == null || url.length() == 0) {
            return;
        }
        p(c).edit().putString("manUrl", url).putLong("manAt", System.currentTimeMillis()).apply();
    }

    public static int badCount(Context c) {
        if (c == null) {
            return 0;
        }
        return p(c).getInt("manBad", 0);
    }

    public static void bumpBad(Context c) {
        if (c == null) {
            return;
        }
        p(c).edit().putInt("manBad", p(c).getInt("manBad", 0) + 1).apply();
    }

    public static void resetBad(Context c) {
        if (c == null) {
            return;
        }
        p(c).edit().remove("manBad").apply();
    }

    public static void clear(Context c) {
        if (c == null) {
            return;
        }
        p(c).edit().remove("manUrl").putLong("manAt", 0L).apply();
    }
}
