package com.tyxy.agent;

import java.io.File;
import java.io.InputStream;

public class Exec {

    public static final class R {
        public int code;
        public String out;
        public String via;
    }

    static Boolean root;
    static long rootAt;

    public static synchronized boolean hasRoot() {
        return root != null && root;
    }

    public static synchronized void probeRoot() {
        long now = System.currentTimeMillis();
        if (root != null && now - rootAt < (root.booleanValue() ? 600000L : 180000L)) {
            return;
        }
        boolean ok = false;
        try {
            Process p = new ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start();
            p.getOutputStream().close();
            final StringBuilder sb = new StringBuilder();
            Thread t = drain(p, sb);
            boolean done = p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
            }
            t.join(500);
            String s;
            synchronized (sb) {
                s = sb.toString();
            }
            ok = s.contains("uid=0");
        } catch (Throwable t) {
            ok = false;
        }
        root = ok;
        rootAt = now;
    }

    static Thread drain(final Process p, final StringBuilder sb) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                InputStream in = null;
                try {
                    in = p.getInputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        synchronized (sb) {
                            if (sb.length() < 200000) {
                                sb.append(new String(b, 0, n, "UTF-8"));
                            }
                        }
                    }
                } catch (Throwable t2) {
                } finally {
                    if (in != null) {
                        try { in.close(); } catch (Throwable x) { }
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    static final String[][] DENY = {
            {"rm\\s+-[a-zA-Z]*[rf][a-zA-Z]*\\s+/(\\s|$|\\*)", "整盘删除"},
            {"rm\\s+-[a-zA-Z]*[rf][a-zA-Z]*\\s+/(sdcard|data|system|vendor|storage|etc|proc|dev)(\\s|$|\\*)", "删系统级目录"},
            {"mkfs", "格式化分区"},
            {"dd\\s+[^|;]*of=/dev/block", "直接写块设备"},
            {">\\s*/dev/block", "直接写块设备"},
            {"chmod\\s+-R\\s+777\\s+/(\\s|$)", "整盘改权限"},
            {"pm\\s+uninstall\\s+-k\\s+com\\.android", "卸载系统包"},
            {"reboot\\s+(recovery|bootloader|fastboot)", "进刷机模式"},
            {"echo\\s+.*>\\s*/system/", "直接改系统分区"},
            {":\\(\\)\\s*\\{", "fork 炸弹"},
            {"pm\\s+(disable|disable-user|hide)\\s+[^|;]*com\\.android\\.(systemui|settings|packageinstaller|phone|launcher)", "停用系统关键组件"},
            {"(rm|mv)\\s+-[a-zA-Z]*[rf][a-zA-Z]*\\s+/storage/emulated(\\s|$|\\*)", "删整个内部存储"}
    };

    static java.util.regex.Pattern[] denyPat;

    static synchronized java.util.regex.Pattern[] deny() {
        if (denyPat == null) {
            java.util.regex.Pattern[] p = new java.util.regex.Pattern[DENY.length];
            for (int i = 0; i < DENY.length; i++) {
                p[i] = java.util.regex.Pattern.compile(DENY[i][0], java.util.regex.Pattern.CASE_INSENSITIVE);
            }
            denyPat = p;
        }
        return denyPat;
    }

    static String guard(String cmd) {
        try {
            java.util.regex.Pattern[] p = deny();
            for (int i = 0; i < p.length; i++) {
                if (p[i].matcher(cmd).find()) {
                    return "我不执行这条：它属于「" + DENY[i][1] + "」，做完很可能开不了机或丢数据，先卡住不跑。如果目标其实是某个具体目录、某个第三方应用，给准确范围我再执行。";
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    public static R run(String cmd, int timeoutSec) {
        return run(cmd, timeoutSec, "");
    }

    public static R run(String cmd, int timeoutSec, String force) {
        long t0 = System.currentTimeMillis();
        R r = run0(cmd, timeoutSec, force);
        try {
            Stats.hit(r == null ? "none" : r.via, r == null ? -1 : r.code,
                    System.currentTimeMillis() - t0, r == null ? "空结果" : r.out);
        } catch (Throwable t) {
        }
        return r;
    }

    static R run0(String cmd, int timeoutSec, String force) {
        String blocked = cmd == null ? null : guard(cmd);
        if (blocked != null) {
            R r = new R();
            r.code = -1;
            r.out = blocked;
            r.via = "guard";
            return r;
        }
        if (cmd == null || cmd.trim().length() == 0) {
            R r = new R();
            r.code = -1;
            r.out = "命令为空";
            r.via = "none";
            return r;
        }
        if (root == null) {
            probeRoot();
        }
        StringBuilder why = new StringBuilder();
        String f = force == null ? "" : force.trim().toLowerCase(java.util.Locale.US);
        if (f.length() > 0) {
            if (f.startsWith("r")) {
                if (!hasRoot()) {
                    R r0 = new R();
                    r0.code = -1;
                    r0.via = "root";
                    r0.out = "指定了 via=root，但这台机器没有 root";
                    return r0;
                }
                return exec(cmd, timeoutSec, true);
            }
            if (f.startsWith("s")) {
                R r = execRemote(cmd, timeoutSec, "shizuku");
                if (emptyish(r.out) && readonly(cmd) && !noHit(cmd, r)) {
                    StringBuilder used = new StringBuilder();
                    R alt = fallback(cmd, timeoutSec, "shizuku", used);
                    if (alt != null) {
                        alt.out = (alt.out == null ? "" : alt.out)
                                + "\n[你指定的 via=shizuku 这次没给出东西（" + Priv.szState(Agent.UI)
                                + "），我自动改用了 " + used.toString() + " 重跑一遍，上面这份结果是 "
                                + alt.via + " 的。以后可以干脆不写 via，让它自己挑。]";
                        return alt;
                    }
                }
                if (r.code < 0) {
                    r.out = (r.out == null ? "" : r.out)
                            + "\n[via=shizuku 没跑通。当前：" + Priv.szState(Agent.UI)
                            + "。装的是 Shevery 就去它的「应用管理」给本应用打勾，再 <priv who=\"sz\"/> 重试一次]"
                            + "\n[不想每次指定通道就别写 via，让 root→Shizuku→Dhizuku→普通应用 自己挑一条能跑通的]";
                }
                return r;
            }
            if (f.startsWith("d")) {
                R r = execRemote(cmd, timeoutSec, "dhizuku");
                if (emptyish(r.out) && readonly(cmd) && !noHit(cmd, r)) {
                    StringBuilder used = new StringBuilder();
                    R alt = fallback(cmd, timeoutSec, "dhizuku", used);
                    if (alt != null) {
                        alt.out = (alt.out == null ? "" : alt.out)
                                + "\n[你指定的 via=dhizuku 这次没给出东西（" + Priv.dzState(Agent.UI)
                                + "），我自动改用了 " + used.toString() + " 重跑一遍，上面这份结果是 "
                                + alt.via + " 的。]";
                        return alt;
                    }
                }
                if (r.code < 0) {
                    r.out = (r.out == null ? "" : r.out)
                            + "\n[via=dhizuku 没跑通。当前：" + Priv.dzState(Agent.UI) + "]"
                            + "\n[不想每次指定通道就别写 via，让它自己挑；Dhizuku 和 Shizuku 能力重叠，Shizuku 能用就不必非走这条]";
                }
                return r;
            }
            if (f.startsWith("a")) {
                return exec(cmd, timeoutSec, false);
            }
        }
        if (hasRoot()) {
            R r = exec(cmd, timeoutSec, true);
            if (r.code != 127 && r.code != 126 && !(r.out.contains("su: not found"))) {
                return r;
            }
            why.append("[root 失败 ").append(r.code).append("] ");
        }
        Priv.szPoke(Agent.UI);
        if (hasShizuku() || szInstalled()) {
            R r = execRemote(cmd, timeoutSec, "shizuku");
            if (r.code >= 0) {
                return r;
            }
            why.append("[Shizuku 失败] ").append(oneLine(r.out)).append(' ');
        }
        if (Priv.dzGranted() || dzInstalled()) {
            R r = execRemote(cmd, timeoutSec, "dhizuku");
            if (r.code >= 0) {
                return r;
            }
            why.append("[Dhizuku 失败] ").append(oneLine(r.out)).append(' ');
        }
        R app = exec(cmd, timeoutSec, false);
        if (why.length() > 0) {
            app.out = app.out + "\n[已尝试的高权限通道] " + why.toString().trim();
        }
        if (app.code != 0 && (app.out.contains("Permission denied") || app.out.contains("not allowed"))) {
            app.out = app.out + "\n[身份=" + Priv.which() + "，没有 shell。需要 pm/am/input/screencap 这类命令时，"
                    + "先让 Shizuku 或 Shevery 的服务跑起来并授权，或用 <ui/> <tap/> <open/> <shot/> 这些不需要 shell 的走法]";
            Auth.autoWake(Agent.UI);
        }
        return app;
    }

    static boolean noHit(String cmd, R r) {
        if (cmd == null || r == null || r.code != 1) {
            return false;
        }
        String t = cmd.trim().toLowerCase(java.util.Locale.US);
        int sp = t.indexOf(' ');
        String head = sp > 0 ? t.substring(0, sp) : t;
        if (head.indexOf('/') >= 0) {
            head = head.substring(head.lastIndexOf('/') + 1);
        }
        return head.equals("grep") || head.equals("egrep") || head.equals("fgrep") || head.equals("toybox");
    }

    static boolean emptyish(String s) {
        if (s == null) {
            return true;
        }
        String t = s.trim();
        if (t.length() == 0) {
            return true;
        }
        return t.contains("空输出") || t.contains("空返回") || t.contains("no output");
    }

    static final String[] RO_HEADS = {"ls", "cat", "grep", "egrep", "fgrep", "id", "whoami", "stat", "find",
            "head", "tail", "wc", "getprop", "ps", "df", "du", "mount", "lsmod", "uname", "date", "uptime",
            "netstat", "ss", "ifconfig", "echo", "printenv", "which", "readlink", "realpath", "md5sum",
            "sha1sum", "sha256sum", "file", "strings", "dumpsys", "logcat"};

    static boolean readonly(String cmd) {
        if (cmd == null) {
            return false;
        }
        String[] parts = cmd.toLowerCase(java.util.Locale.US).split("[;|&\n]");
        int seen = 0;
        for (int i = 0; i < parts.length; i++) {
            String t = parts[i].trim();
            if (t.length() == 0) {
                continue;
            }
            if (t.indexOf('>') >= 0) {
                return false;
            }
            int sp = t.indexOf(' ');
            String head = sp > 0 ? t.substring(0, sp) : t;
            if (head.indexOf('/') >= 0) {
                head = head.substring(head.lastIndexOf('/') + 1);
            }
            boolean ok = false;
            for (int k = 0; k < RO_HEADS.length; k++) {
                if (RO_HEADS[k].equals(head)) {
                    ok = true;
                    break;
                }
            }
            if (!ok) {
                return false;
            }
            seen++;
        }
        return seen > 0;
    }

    static R fallback(String cmd, int timeoutSec, String skip, StringBuilder used) {
        if (!"dhizuku".equals(skip) && (Priv.dzGranted() || dzInstalled())) {
            R r = execRemote(cmd, timeoutSec, "dhizuku");
            if (r.code >= 0 && (r.code == 0 || !emptyish(r.out))) {
                used.append("dhizuku");
                return r;
            }
        }
        R a = exec(cmd, timeoutSec, false);
        if (a.code == 0 || !emptyish(a.out)) {
            used.append(a.via == null ? "app" : a.via);
            return a;
        }
        return null;
    }

    static String oneLine(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ').trim();
        if (t.length() > 120) {
            t = t.substring(0, 120) + "…";
        }
        return t;
    }

    static int WHO_HIT = -1;
    static long WHO_AT;

    public static boolean szInstalled() {
        long now = System.currentTimeMillis();
        if (WHO_HIT >= 0 && now - WHO_AT < 60000L) {
            return WHO_HIT == 1;
        }
        boolean b = false;
        try {
            b = Agent.UI != null && Priv.szWho(Agent.UI).length() > 0;
        } catch (Throwable t) {
            b = false;
        }
        WHO_HIT = b ? 1 : 0;
        WHO_AT = now;
        return b;
    }

    static int DZI_HIT = -1;
    static long DZI_AT;

    public static boolean dzInstalled() {
        long now = System.currentTimeMillis();
        if (DZI_HIT >= 0 && now - DZI_AT < 60000L) {
            return DZI_HIT == 1;
        }
        boolean b = false;
        try {
            b = Agent.UI != null && Priv.installed(Agent.UI, Priv.DZ_PKG);
        } catch (Throwable t) {
            b = false;
        }
        DZI_HIT = b ? 1 : 0;
        DZI_AT = now;
        return b;
    }

    public static boolean hasShizuku() {
        try {
            if (Agent.UI != null) {
                Sz.prep(Agent.UI);
            }
            if (Priv.szGranted()) {
                return true;
            }
            if (!ShizukuDirect.connected()) {
                return false;
            }
            int u = ShizukuDirect.uid();
            return u > 0 && u != android.os.Process.myUid();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean hasDhizuku() {
        try {
            return Priv.dzGranted();
        } catch (Throwable t) {
            return false;
        }
    }

    static Process shizukuProcess(String cmd) throws Exception {
        return Priv.szProcess(cmd);
    }

    static Process dhizukuProcess(String cmd) throws Exception {
        return Priv.dzProcess(cmd);
    }

    static R execRemote(String cmd, int timeoutSec, String kind) {
        R r = new R();
        r.via = kind;
        Process p = null;
        if (kind.equals("shizuku") && !Priv.rikkaPing()) {
            try {
                if (!ShizukuDirect.connected()) {
                    Priv.szDirect(Agent.UI);
                    r.code = -1;
                    r.out = "Shizuku 直连还没就绪，已让它在后台连：" + Priv.szState(Agent.UI);
                    return r;
                }
                return ShizukuDirect.runR(Agent.UI, cmd, timeoutSec);
            } catch (Throwable t) {
                r.code = -1;
                r.out = "Shizuku 直连失败：" + t.getClass().getSimpleName();
                return r;
            }
        }
        try {
            p = kind.equals("shizuku") ? shizukuProcess(cmd) : dhizukuProcess(cmd);
            try {
                p.getOutputStream().close();
            } catch (Throwable t0) {
            }
            final StringBuilder sb = new StringBuilder();
            final StringBuilder eb = new StringBuilder();
            Thread t = drain(p, sb);
            Thread te = drainErr(p, eb);
            boolean done = true;
            try {
                t.join(timeoutSec * 1000L);
                done = !t.isAlive();
            } catch (Throwable t3) {
                done = true;
            }
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable t3) {
                }
                try {
                    t.join(800);
                } catch (Throwable t3) {
                }
                try {
                    p.destroyForcibly();
                } catch (Throwable t3) {
                }
                r.code = -2;
                synchronized (sb) {
                    r.out = sb.toString() + "\n[超时 " + timeoutSec + " 秒，已强制结束]";
                }
                return r;
            }
            try {
                te.join(500);
            } catch (Throwable t3) {
            }
            int code = -1;
            long end2 = System.currentTimeMillis() + 2000L;
            while (System.currentTimeMillis() < end2) {
                try {
                    code = p.exitValue();
                    break;
                } catch (Throwable t4) {
                    try {
                        Thread.sleep(25);
                    } catch (Throwable t5) {
                    }
                }
            }
            String out;
            synchronized (sb) {
                out = sb.toString();
            }
            String err;
            synchronized (eb) {
                err = eb.toString();
            }
            if (out.length() == 0 && err.length() > 0) {
                out = err;
            } else if (err.length() > 0) {
                out = out + "\n[stderr]\n" + err;
            }
            if (out.length() == 0) {
                r.code = -3;
                r.out = kind + " 通道返回了空输出（进程退出码 " + code + "）。这通常是它的服务端没起用户服务，或客户端与服务端版本对不上。";
                return r;
            }
            r.code = code;
            r.out = out;
            return r;
        } catch (Throwable t) {
            r.code = -1;
            r.out = kind + " 执行失败：" + t.getClass().getSimpleName() + " " + t.getMessage();
            if (p != null) {
                try {
                    p.destroyForcibly();
                } catch (Throwable t2) {
                }
            }
            return r;
        }
    }

    static Thread drainErr(final Process p, final StringBuilder sb) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                java.io.InputStream in = null;
                try {
                    in = p.getErrorStream();
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        synchronized (sb) {
                            if (sb.length() < 120000) {
                                sb.append(new String(b, 0, n, "UTF-8"));
                            }
                        }
                    }
                } catch (Throwable t) {
                } finally {
                    if (in != null) {
                        try { in.close(); } catch (Throwable x) { }
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    static R exec(String cmd, int timeoutSec, boolean useRoot) {
        R r = new R();
        r.via = useRoot ? "root" : "app";
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(useRoot ? new String[]{"su", "-c", cmd} : new String[]{"sh", "-c", cmd});
            pb.redirectErrorStream(true);
            pb.directory(new File("/"));
            p = pb.start();
            p.getOutputStream().close();
            final StringBuilder sb = new StringBuilder();
            Thread t = drain(p, sb);
            boolean done = p.waitFor(timeoutSec, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroyForcibly();
                } catch (Throwable t3) {
                }
                try {
                    java.lang.Runtime.getRuntime().exec(new String[]{"sh", "-c", "kill -9 " + pidOf(p)});
                } catch (Throwable t4) {
                }
                r.code = -2;
                synchronized (sb) {
                    r.out = sb.toString() + "\n[超时 " + timeoutSec + " 秒，已强制结束]";
                }
                return r;
            }
            t.join(800);
            r.code = p.exitValue();
            synchronized (sb) {
                r.out = sb.toString();
            }
            if (r.out.length() == 0) {
                r.out = "（没有输出）";
            }
            return r;
        } catch (Throwable t) {
            r.code = -1;
            r.out = "执行失败：" + t;
            if (p != null) {
                try {
                    p.destroyForcibly();
                } catch (Throwable t2) {
                }
            }
            return r;
        }
    }

    static String pidOf(Process p) {
        try {
            java.lang.reflect.Field f = p.getClass().getDeclaredField("pid");
            f.setAccessible(true);
            return String.valueOf(f.getInt(p));
        } catch (Throwable t) {
            return "";
        }
    }

    public static String quick(String cmd) {
        R r = run(cmd, 8);
        return r.out == null ? "" : r.out.trim();
    }
}