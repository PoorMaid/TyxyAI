package com.tyxy.agent;

import com.tyxy.agent.core.Pool;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

public class Env {

    static volatile String cached;

    static File f(Context c) {
        File d = new File(c.getFilesDir(), "env");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "profile.txt");
    }

    public static String get(Context c) {
        if (cached != null) {
            return cached;
        }
        if (c == null) {
            return "";
        }
        FileInputStream fi = null;
        try {
            File x = f(c);
            if (!x.exists()) {
                return "";
            }
            fi = new FileInputStream(x);
            byte[] b = new byte[(int) Math.min(fi.available(), 4000)];
            int n = fi.read(b);
            cached = n <= 0 ? "" : new String(b, 0, n, "UTF-8").trim();
            return cached;
        } catch (Throwable t) {
            return "";
        } finally {
            if (fi != null) try { fi.close(); } catch (Throwable x) { }
        }
    }

    public static void refresh(Context c) {
        final Context cx = c == null ? Agent.UI : c;
        if (cx == null) {
            return;
        }
        Pool.bg(new Runnable() {
            public void run() {
                try {
                    String s = probe();
                    synchronized (Env.class) {
                        cached = s;
                    }
                    FileOutputStream fo = null;
                    try {
                        fo = new FileOutputStream(f(cx), false);
                        fo.write(s.getBytes("UTF-8"));
                    } finally {
                        if (fo != null) try { fo.close(); } catch (Throwable x) { }
                    }
                    Evt.add("env", "探测完成 " + s.replace('\n', ' '));
                } catch (Throwable t) {
                    Evt.add("env", "探测失败 " + t);
                }
            }
        }, "tyxy-env");
    }

    static String probe() {
        StringBuilder b = new StringBuilder();
        b.append("V:2\n");
        b.append("ABI:").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?").append('\n');
        b.append("SDK:").append(Build.VERSION.SDK_INT).append('\n');
        b.append("REL:").append(Build.VERSION.RELEASE).append('\n');
        String script = "cd /data/local/tmp 2>/dev/null || cd /sdcard\n"
                + "echo \"UID:$(id -u 2>/dev/null)\"\n"
                + "r(){ printf \"%s:\" \"$1\"; shift; \"$@\" >/dev/null 2>&1 && echo y || echo n; }\n"
                + "printf \"TOYBOX:\"; command -v toybox >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"BUSYBOX:\"; command -v busybox >/dev/null 2>&1 && echo y || echo n\n"
                + "r STATC stat -c %s /data/local/tmp\n"
                + "r SEDI sh -c 'echo x > .tyxy_t; sed -i s/x/y/ .tyxy_t; rm -f .tyxy_t'\n"
                + "r AWK awk 'BEGIN{exit 0}'\n"
                + "r GREPP sh -c \"echo x | grep -P 'x'\"\n"
                + "r FINDPRINTF sh -c \"find /data/local/tmp -maxdepth 0 -printf x\"\n"
                + "printf \"DUMPSYS:\"; dumpsys diskstats >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"UIADUMP:\"; command -v uiautomator >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"SCREENCAP:\"; command -v screencap >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"PM:\"; pm list packages >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"AM:\"; am start -h >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"SETTINGS:\"; settings get global adb_enabled >/dev/null 2>&1 && echo y || echo n\n"
                + "printf \"SU:\"; command -v su >/dev/null 2>&1 && echo y || echo n\n";
        Exec.R r = Exec.run(script, 25);
        String out = r == null || r.out == null ? "" : r.out.trim();
        b.append(out);
        b.append('\n');
        b.append("ROOT:").append(Exec.hasRoot() ? "y" : "n");
        b.append(" SHIZUKU:").append(Exec.hasShizuku() ? "y" : "n");
        b.append(" DHIZUKU:").append(Exec.hasDhizuku() ? "y" : "n");
        b.append(" VIA:").append(r == null ? "?" : r.via);
        return b.toString();
    }

    public static String block(Context c) {
        String s = get(c);
        if (s.length() == 0) {
            return "";
        }
        java.util.HashMap<String, String> m = new java.util.HashMap<String, String>();
        String[] ls = s.split("\n");
        for (int i = 0; i < ls.length; i++) {
            String ln = ls[i].trim();
            int k = ln.indexOf(':');
            if (k > 0) {
                m.put(ln.substring(0, k).trim(), ln.substring(k + 1).trim());
            }
        }
        if (!"2".equals(m.get("V"))) {
            refresh(c);
            return "";
        }
        StringBuilder b = new StringBuilder();
        b.append("## DEVICE PROFILE (measured on this phone; trust it over guesses)\n");
        b.append(ss(m.get("ABI"), "?")).append(" · Android ").append(ss(m.get("REL"), "?")).append(" (SDK ").append(ss(m.get("SDK"), "?")).append(")");
        String uid = m.get("UID");
        b.append(uid == null ? "" : (" · shell uid " + uid));
        b.append('\n');
        b.append("channels: root ").append(yes(m.get("ROOT"))).append(" / shizuku ").append(yes(m.get("SHIZUKU")))
                .append(" / dhizuku ").append(yes(m.get("DHIZUKU"))).append('\n');
        StringBuilder miss = new StringBuilder();
        StringBuilder rule = new StringBuilder();
        if (!"y".equals(m.get("SEDI"))) {
            miss.append("sed -i, ");
            rule.append("no sed -i -> create files with `cat > path <<'EOF'`; ");
        }
        if (!"y".equals(m.get("GREPP"))) {
            miss.append("grep -P, ");
            rule.append("grep -E only; ");
        }
        if (!"y".equals(m.get("FINDPRINTF"))) {
            miss.append("find -printf, ");
            rule.append("find ... -exec stat -c '%s %n' {} +; ");
        }
        if (!"y".equals(m.get("BUSYBOX"))) {
            miss.append("busybox, ");
        }
        if (!"y".equals(m.get("STATC"))) {
            miss.append("stat -c, ");
            rule.append("use `ls -l` or `wc -c`; ");
        }
        if (miss.length() > 2) {
            b.append("MISSING: ").append(miss.substring(0, miss.length() - 2)).append('\n');
        }
        if (rule.length() > 0) {
            b.append("RULES: ").append(rule).append('\n');
        }
        if (!"y".equals(m.get("ROOT"))) {
            b.append("NOTE: shell is not root -> /data/app and /data/data need <auth/> first.\n");
        }
        b.append("SETTLE: toybox ").append(yes(m.get("TOYBOX"))).append(", awk ").append(yes(m.get("AWK")))
                .append(", dumpsys ").append(yes(m.get("DUMPSYS"))).append(", uiautomator ").append(yes(m.get("UIADUMP")))
                .append(", screencap ").append(yes(m.get("SCREENCAP")));
        return b.toString();
    }

    static String ss(String v, String d) {
        return v == null || v.length() == 0 ? d : v;
    }

    static String yes(String v) {
        return "y".equals(v) ? "yes" : "no";
    }
}