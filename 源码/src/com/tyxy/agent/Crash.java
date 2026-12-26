package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Crash {

    static File f(Context c) {
        return new File(c.getFilesDir(), "crash.log");
    }

    public static void install(final Context c) {
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String head = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                            + " 版本 " + ver(c) + " 线程 " + t.getName() + "\n"
                            + "机型 " + Build.MANUFACTURER + " " + Build.MODEL + " Android " + Build.VERSION.RELEASE + " API " + Build.VERSION.SDK_INT + "\n";
                    String old = last(c);
                    if (old.length() > 2000) {
                        old = old.substring(0, 2000);
                    }
                    String all = head + sw.toString() + (old.length() == 0 ? "" : "\n--- 更早一次 ---\n" + old);
                    FileOutputStream fo = null;
                    try {
                        fo = new FileOutputStream(f(c), false);
                        fo.write(all.getBytes("UTF-8"));
                        fo.flush();
                    } finally {
                        if (fo != null) try { fo.close(); } catch (Throwable x) { }
                    }
                    FileOutputStream fo2 = null;
                    try {
                        File dd = c.getExternalFilesDir(null);
                        if (dd != null) {
                            fo2 = new FileOutputStream(new File(dd, "蜥蜴AI崩溃.txt"), false);
                            fo2.write(all.getBytes("UTF-8"));
                        }
                    } catch (Throwable t3) {
                    } finally {
                        if (fo2 != null) try { fo2.close(); } catch (Throwable x) { }
                    }
                } catch (Throwable t2) {
                }
                try {
                    boolean main = android.os.Looper.getMainLooper() != null
                            && android.os.Looper.getMainLooper().getThread() == t;
                    if (!main) {
                        bump(c);
                        toast(c, e);
                        return;
                    }
                } catch (Throwable t4) {
                }
                if (old != null) {
                    old.uncaughtException(t, e);
                }
            }
        });
    }

    static void bump(Context c) {
        try {
            SharedPreferences p = sp(c);
            int n = p.getInt("bg_crash_n", 0) + 1;
            p.edit().putInt("bg_crash_n", n).putLong("bg_crash_at", System.currentTimeMillis()).apply();
        } catch (Throwable t) {
        }
    }

    public static int bgCount(Context c) {
        try {
            return sp(c).getInt("bg_crash_n", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static long bgAt(Context c) {
        try {
            return sp(c).getLong("bg_crash_at", 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public static void clearBg(Context c) {
        try {
            sp(c).edit().remove("bg_crash_n").remove("bg_crash_at").apply();
        } catch (Throwable t) {
        }
    }

    static long lastToast;

    static void toast(final Context c, final Throwable e) {
        long now = System.currentTimeMillis();
        if (now - lastToast < 30000L) {
            return;
        }
        lastToast = now;
        try {
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            h.post(new Runnable() {
                public void run() {
                    try {
                        String m = e == null ? "?" : e.getClass().getSimpleName();
                        android.widget.Toast.makeText(c, "后台出了个错，已经兜住没让它把 App 带走：" + m,
                                android.widget.Toast.LENGTH_LONG).show();
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static String ver(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName + "(" + pi.versionCode + ")";
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String path(Context c) {
        File d = c.getExternalFilesDir(null);
        if (d != null && new File(d, "蜥蜴AI崩溃.txt").exists()) {
            return new File(d, "蜥蜴AI崩溃.txt").getAbsolutePath();
        }
        return f(c).getAbsolutePath();
    }

    public static boolean fresh(Context c) {
        String s = last(c);
        if (s.length() == 0) {
            return false;
        }
        String tag = s.length() > 220 ? s.substring(0, 220) : s;
        String old = sp(c).getString("crash_shown", "");
        if (tag.equals(old)) {
            return false;
        }
        sp(c).edit().putString("crash_shown", tag).apply();
        return true;
    }

    public static void clearLog(Context c) {
        try {
            f(c).delete();
        } catch (Throwable t) {
        }
        sp(c).edit().remove("crash_shown").apply();
    }

    public static String last(Context c) {
        java.io.FileInputStream in = null;
        try {
            File file = f(c);
            if (!file.exists()) {
                return "";
            }
            in = new java.io.FileInputStream(file);
            byte[] b = new byte[(int) Math.min(file.length(), 4096)];
            int r = in.read(b);
            return r > 0 ? new String(b, 0, r, "UTF-8") : "";
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }
}