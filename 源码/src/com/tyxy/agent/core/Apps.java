package com.tyxy.agent.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public final class Apps {

    public static final int FULL = 0;
    public static final int LIMITED = 1;
    public static final int UNKNOWN = 2;
    public static final int NOBODY = -1;

    public static final int FIRST = 24;
    public static final int BATCH = 32;
    public static final long KEEP_MS = 30000L;
    public static final String PERM = "android.permission.QUERY_ALL_PACKAGES";

    public static final class Info {

        public String pkg = "";
        public String label = "";
        public String ver = "";
        public String sizeText = "—";
        public long size;
        public long firstAt;
        public long lastAt;
        public boolean sys;
        public boolean enabled = true;
        public String src = "pm";
        public ApplicationInfo ai;
        public PackageInfo pi;

        public String line() {
            return label + " | " + pkg + (sys ? " | 系统" : "") + (enabled ? "" : " | 已停用");
        }

        public String brief() {
            StringBuilder b = new StringBuilder();
            b.append(label.length() == 0 ? pkg : label).append("（").append(pkg).append("）");
            if (ver != null && ver.length() > 0) {
                b.append(" v").append(ver);
            }
            b.append(" · ").append(sizeText);
            if (sys) {
                b.append(" · 系统");
            }
            if (!enabled) {
                b.append(" · 已停用");
            }
            if (src.length() > 0 && !"pm".equals(src)) {
                b.append(" · 来源 ").append(src);
            }
            return b.toString();
        }
    }

    public interface Sink {
        void chunk(List<Info> items, int done, int total, int mode);

        void finish(List<Info> items, int mode, String note);
    }

    static volatile int mode = NOBODY;
    static volatile long at;
    static volatile boolean declared;
    static volatile int lastTotal;
    static volatile String lastNote = "";

    static List<PackageInfo> PK;
    static long pkAt;
    static List<PackageInfo> PV;
    static long pvAt;
    static HashSet<String> LAUNCH;
    static long launchAt;

    public static boolean declared(Context c) {
        if (c == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - at < KEEP_MS) {
            return declared;
        }
        mode(c);
        return declared;
    }

    public static int mode(Context c) {
        if (c == null) {
            return UNKNOWN;
        }
        long now = System.currentTimeMillis();
        synchronized (Apps.class) {
            if (mode != NOBODY && now - at < KEEP_MS) {
                return mode;
            }
        }
        int m = probe(c);
        synchronized (Apps.class) {
            mode = m;
            at = now;
        }
        return m;
    }

    public static void reset() {
        synchronized (Apps.class) {
            mode = NOBODY;
            at = 0L;
            PK = null;
            PV = null;
            LAUNCH = null;
            pkAt = 0L;
            pvAt = 0L;
            launchAt = 0L;
        }
    }

    static int probe(Context c) {
        try {
            int sdk = android.os.Build.VERSION.SDK_INT;
            boolean d = hasDeclared(c);
            synchronized (Apps.class) {
                declared = d;
            }
            if (sdk < 30) {
                return FULL;
            }
            List<PackageInfo> all = c.getPackageManager().getInstalledPackages(0);
            int got = all == null ? 0 : all.size();
            int vis = launcher(c).size();
            if (d && got >= vis) {
                return FULL;
            }
            if (got > vis + 1) {
                return FULL;
            }
            return LIMITED;
        } catch (Throwable t) {
            Fails.addText("apps:probe", "读应用列表失败 " + t.getClass().getSimpleName());
            return UNKNOWN;
        }
    }

    static boolean hasDeclared(Context c) {
        try {
            String self = c.getPackageName();
            PackageInfo pi = c.getPackageManager().getPackageInfo(self, PackageManager.GET_PERMISSIONS);
            String[] ps = pi == null ? null : pi.requestedPermissions;
            if (ps == null) {
                return false;
            }
            for (int i = 0; i < ps.length; i++) {
                if (PERM.equals(ps[i])) {
                    return true;
                }
            }
        } catch (Throwable t) {
        }
        return false;
    }

    public static HashSet<String> launcher(Context c) {
        if (c == null) {
            return new HashSet<String>();
        }
        long now = System.currentTimeMillis();
        synchronized (Apps.class) {
            if (LAUNCH != null && now - launchAt < KEEP_MS) {
                return LAUNCH;
            }
        }
        HashSet<String> set = new HashSet<String>();
        try {
            Intent it = new Intent(Intent.ACTION_MAIN);
            it.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> rs = c.getPackageManager().queryIntentActivities(it, 0);
            if (rs != null) {
                for (int i = 0; i < rs.size(); i++) {
                    ResolveInfo ri = rs.get(i);
                    if (ri != null && ri.activityInfo != null && ri.activityInfo.packageName != null) {
                        set.add(ri.activityInfo.packageName);
                    }
                }
            }
        } catch (Throwable t) {
        }
        synchronized (Apps.class) {
            LAUNCH = set;
            launchAt = now;
        }
        return set;
    }

    public static List<PackageInfo> packages(Context c) {
        return packages(c, 0);
    }

    public static List<PackageInfo> packages(Context c, int flags) {
        if (c == null) {
            return new ArrayList<PackageInfo>();
        }
        long now = System.currentTimeMillis();
        synchronized (Apps.class) {
            if (flags == 0 && PK != null && now - pkAt < KEEP_MS) {
                return PK;
            }
            if (flags != 0 && PV != null && now - pvAt < KEEP_MS) {
                return PV;
            }
        }
        List<PackageInfo> out = new ArrayList<PackageInfo>();
        try {
            List<PackageInfo> all = c.getPackageManager().getInstalledPackages(flags);
            if (all != null) {
                out.addAll(all);
            }
        } catch (Throwable t) {
            Fails.addText("apps:packages", "取包清单失败 " + t.getClass().getSimpleName());
        }
        if (out.isEmpty()) {
            out.addAll(fromLauncher(c, flags));
        }
        synchronized (Apps.class) {
            if (flags == 0) {
                PK = out;
                pkAt = now;
            } else {
                PV = out;
                pvAt = now;
            }
        }
        return out;
    }

    static List<PackageInfo> fromLauncher(Context c, int flags) {
        List<PackageInfo> out = new ArrayList<PackageInfo>();
        PackageManager pm = c.getPackageManager();
        HashSet<String> pk = launcher(c);
        for (String p : pk) {
            try {
                out.add(pm.getPackageInfo(p, flags));
            } catch (Throwable t) {
            }
        }
        return out;
    }

    public static int count(Context c) {
        int n = packages(c).size();
        lastTotal = n;
        return n;
    }

    public static int lastTotal() {
        return lastTotal;
    }

    public static String lastNote() {
        return lastNote;
    }

    public static String describe(Context c) {
        int m = mode(c);
        int n = count(c);
        if (m == FULL) {
            return "应用列表可全量读取（" + n + " 个包）";
        }
        if (m == LIMITED) {
            return "系统只允许本应用看到 " + n + " 个包（Android " + android.os.Build.VERSION.RELEASE
                    + " 的全量查询声明没生效），列表里有的是系统允许看见的，用启动器可见的 App 补齐过"
                    + (declared(c) ? "；本机已带声明但仍被限制，属厂商限制" : "；新版已带全量查询声明，装上就能列全");
        }
        if (m == UNKNOWN) {
            return "读不到应用列表，可能是系统服务没响应，稍后再试或重启手机";
        }
        return "还没检测过应用列表";
    }

    public static String shortState(Context c) {
        int m = mode(c);
        if (m == FULL) {
            return "全量";
        }
        if (m == LIMITED) {
            return "受限";
        }
        if (m == UNKNOWN) {
            return "读不到";
        }
        return "未检测";
    }

    public static boolean limited(Context c) {
        return mode(c) == LIMITED || mode(c) == UNKNOWN;
    }

    public static Info build(Context c, PackageInfo pi, String src) {
        if (pi == null) {
            return null;
        }
        Info a = new Info();
        a.pi = pi;
        a.pkg = pi.packageName == null ? "" : pi.packageName;
        a.ai = pi.applicationInfo;
        a.src = src == null ? "pm" : src;
        if (a.ai != null) {
            a.sys = (a.ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            a.enabled = a.ai.enabled;
            try {
                a.label = String.valueOf(c.getPackageManager().getApplicationLabel(a.ai));
            } catch (Throwable t) {
                a.label = a.pkg;
            }
            try {
                String dir = a.ai.sourceDir;
                a.size = dir == null ? 0L : new File(dir).length();
            } catch (Throwable t) {
                a.size = 0L;
            }
        }
        if (a.label == null || a.label.length() == 0 || "null".equals(a.label)) {
            a.label = a.pkg;
        }
        a.ver = pi.versionName == null ? String.valueOf(pi.versionCode) : pi.versionName;
        a.firstAt = pi.firstInstallTime;
        a.lastAt = pi.lastUpdateTime;
        a.sizeText = a.size > 0L ? Size.human(a.size) : "—";
        return a;
    }

    public static Info byPkg(Context c, String pkg) {
        if (c == null || pkg == null || pkg.length() == 0) {
            return null;
        }
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return pi == null ? null : build(c, pi, "pm");
        } catch (Throwable t) {
            return null;
        }
    }

    public static int list(Context c, Sink sink) {
        return list(c, sink, 0);
    }

    public static int list(Context c, Sink sink, int flags) {
        lastNote = "";
        if (c == null) {
            lastNote = "没有上下文，读不了应用列表";
            if (sink != null) {
                sink.finish(new ArrayList<Info>(), UNKNOWN, lastNote);
            }
            return 0;
        }
        int m = mode(c);
        List<PackageInfo> raw = packages(c, flags);
        int total = raw.size();
        List<Info> out = new ArrayList<Info>(total + 16);
        HashSet<String> seen = new HashSet<String>();
        for (int i = 0; i < total; i++) {
            Info a = build(c, raw.get(i), "pm");
            if (a == null || a.pkg.length() == 0 || !seen.add(a.pkg)) {
                continue;
            }
            out.add(a);
            if (sink != null && (out.size() == FIRST || out.size() % BATCH == 0)) {
                push(sink, out, total, m);
            }
        }
        if (m != FULL) {
            PackageManager pm = c.getPackageManager();
            HashSet<String> lk = launcher(c);
            for (String p : lk) {
                if (seen.contains(p)) {
                    continue;
                }
                try {
                    PackageInfo pi = pm.getPackageInfo(p, flags);
                    Info a = build(c, pi, "启动器");
                    if (a != null && seen.add(a.pkg)) {
                        out.add(a);
                    }
                } catch (Throwable t) {
                }
            }
        }
        lastTotal = out.size();
        StringBuilder note = new StringBuilder();
        note.append(describe(c));
        if (m != FULL) {
            note.append("；补齐后共 ").append(out.size()).append(" 个");
        }
        if (out.isEmpty()) {
            note.append("；一个包都没读到，可能系统服务异常");
        }
        lastNote = note.toString();
        if (sink != null) {
            push(sink, out, out.size(), m);
            sink.finish(out, m, lastNote);
        }
        return out.size();
    }

    static void push(Sink sink, List<Info> out, int total, int m) {
        List<Info> snap = new ArrayList<Info>(out);
        int done = out.size();
        int t = total <= 0 ? done : total;
        try {
            sink.chunk(snap, done, t, m);
        } catch (Throwable t2) {
            Fails.add("apps:sink", t2);
        }
    }

    public static String text(Context c) {
        int m = mode(c);
        List<PackageInfo> all = packages(c);
        StringBuilder b = new StringBuilder();
        b.append(describe(c)).append('\n');
        b.append("系统版本：Android ").append(android.os.Build.VERSION.RELEASE)
                .append(" / API ").append(android.os.Build.VERSION.SDK_INT).append('\n');
        b.append("全量查询声明：").append(declared(c) ? "有" : "没有").append('\n');
        b.append("启动器可见：").append(launcher(c).size()).append(" 个\n");
        b.append("读到包：").append(all.size()).append(" 个");
        if (m != FULL) {
            b.append("（受限，数目只代表系统允许看见的部分）");
        }
        return b.toString();
    }

    public static String names(Context c) {
        List<PackageInfo> all = packages(c);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            PackageInfo pi = all.get(i);
            if (i > 0) {
                b.append('\n');
            }
            b.append(pi.packageName);
            String v = pi.versionName;
            b.append(" v").append(v == null ? String.valueOf(pi.versionCode) : v);
        }
        return b.toString();
    }

    public static String find(Context c, String q) {
        List<Info> list = new ArrayList<Info>();
        List<PackageInfo> all = packages(c);
        String k = q == null ? "" : q.trim().toLowerCase(Locale.US);
        for (int i = 0; i < all.size(); i++) {
            Info a = build(c, all.get(i), "pm");
            if (a == null) {
                continue;
            }
            if (k.length() == 0 || a.pkg.toLowerCase(Locale.US).indexOf(k) >= 0
                    || a.label.toLowerCase(Locale.US).indexOf(k) >= 0) {
                list.add(a);
            }
        }
        java.util.Collections.sort(list, new java.util.Comparator<Info>() {
            public int compare(Info x, Info y) {
                return x.label.compareToIgnoreCase(y.label);
            }
        });
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                b.append('\n');
            }
            b.append(list.get(i).line());
        }
        return b.toString();
    }
}
