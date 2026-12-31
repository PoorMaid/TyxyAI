package com.tyxy.agent;

import com.tyxy.agent.core.Pool;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import com.rosan.dhizuku.api.Dhizuku;
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener;


import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuProvider;

public class Priv {

    public static final String SZ_PKG = "moe.shizuku.privileged.api";
    public static final String DZ_PKG = "com.rosan.dhizuku";
    public static final String SV_PKG = "com.hamondev.shevery";

    public interface Cb {
        void done(boolean ok, String msg);
    }

    public static boolean onMain() {
        return Looper.myLooper() == Looper.getMainLooper();
    }

    public static final int HAS = 1;
    public static final int NOT = 0;
    public static final int MAYBE = 2;

    static final java.util.HashMap<String, int[]> KNOWN = new java.util.HashMap<String, int[]>();

    static int probeKnown(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return HAS;
        } catch (Throwable t) {
        }
        java.util.List<android.content.pm.PackageInfo> all = com.tyxy.agent.core.Apps.packages(c);
        for (int i = 0; i < all.size(); i++) {
            if (pkg.equals(all.get(i).packageName)) {
                return HAS;
            }
        }
        if (!com.tyxy.agent.core.Apps.limited(c)) {
            return NOT;
        }
        try {
            Exec.R r = Exec.run("pm list packages " + pkg, 3);
            if (r != null && r.out != null && r.out.indexOf("package:" + pkg) >= 0) {
                return HAS;
            }
            if (r != null && r.via != null && r.via.length() > 0) {
                return MAYBE;
            }
        } catch (Throwable t) {
        }
        return MAYBE;
    }

    public static int known(Context c, String pkg) {
        if (c == null || pkg == null || pkg.length() == 0) {
            return NOT;
        }
        long now = System.currentTimeMillis();
        synchronized (KNOWN) {
            int[] v = KNOWN.get(pkg);
            if (v != null && now - v[1] < 30000L) {
                return v[0];
            }
        }
        int r = probeKnown(c, pkg);
        synchronized (KNOWN) {
            if (KNOWN.size() > 400) {
                KNOWN.clear();
            }
            KNOWN.put(pkg, new int[]{r, (int) (now & 0x7fffffff)});
        }
        return r;
    }

    public static boolean installed(Context c, String pkg) {
        return known(c, pkg) == HAS;
    }

    public static String verName(Context c, String pkg) {
        try {
            return String.valueOf(c.getPackageManager().getPackageInfo(pkg, 0).versionName);
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean rikkaPing() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean szPing() {
        if (rikkaPing()) {
            return true;
        }
        try {
            return ShizukuDirect.connected();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int szVer() {
        try {
            if (Shizuku.pingBinder()) {
                return Shizuku.getVersion();
            }
        } catch (Throwable t) {
        }
        try {
            return ShizukuDirect.connected() ? ShizukuDirect.version() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static int szUid() {
        try {
            if (Shizuku.pingBinder()) {
                return Shizuku.getUid();
            }
        } catch (Throwable t) {
        }
        try {
            return ShizukuDirect.connected() ? ShizukuDirect.uid() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    static volatile boolean SZ_G;
    static volatile long SZ_G_AT;

    public static void szForget() {
        SZ_G_AT = 0;
    }

    public static String szBrief() {
        boolean b = false;
        boolean g = false;
        int uid = -1;
        try {
            b = Shizuku.pingBinder();
        } catch (Throwable t) {
            b = false;
        }
        try {
            g = b && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            g = false;
        }
        if (g) {
            try {
                uid = Shizuku.getUid();
            } catch (Throwable t) {
            }
        }
        if (!b) {
            boolean dc = false;
            boolean dg = false;
            try {
                dc = ShizukuDirect.connected();
                dg = dc && ShizukuDirect.selfOk();
                if (dg) {
                    uid = ShizukuDirect.uid();
                }
            } catch (Throwable t) {
                dc = false;
            }
            if (dc) {
                String d = "直连" + (dg ? "✓" : "✗");
                if (dg) {
                    d += " uid=" + uid;
                }
                return d + "（广播通道）";
            }
        }
        String s = "服务" + (b ? "✓" : "✗") + " 授权" + (g ? "✓" : "✗");
        if (g) {
            s += " uid=" + uid;
        }
        return s;
    }

    public static String dzBrief(Context c) {
        boolean ini = false;
        boolean g = false;
        try {
            ini = Dhizuku.isInitialized();
        } catch (Throwable t) {
            ini = false;
        }
        try {
            g = ini && Dhizuku.isPermissionGranted();
        } catch (Throwable t) {
            g = false;
        }
        if (!ini) {
            try {
                ini = DzDirect.ok();
                g = ini && DzDirect.granted();
            } catch (Throwable t) {
            }
        }
        String own = owner(c);
        return "服务" + (ini ? "✓" : "✗") + " 授权" + (g ? "✓" : "✗") + " 所有者=" + (own.length() == 0 ? "无" : own);
    }

    public static boolean szGranted() {
        long now = System.currentTimeMillis();
        if (now - SZ_G_AT < 1500L) {
            return SZ_G;
        }
        boolean r = false;
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                r = true;
            }
        } catch (Throwable t) {
        }
        if (!r) {
            try {
                if (ShizukuDirect.connected()) {
                    r = ShizukuDirect.selfOk();
                }
            } catch (Throwable t) {
                r = false;
            }
        }
        SZ_G = r;
        SZ_G_AT = now;
        return r;
    }

    static void szDirect(final Context c) {
        if (c == null) {
            return;
        }
        try {
            if (ShizukuDirect.connected()) {
                return;
            }
        } catch (Throwable t) {
        }
        try {
            if (POOL == null) {
                POOL = privPool();
            }
            POOL.execute(new Runnable() {
                public void run() {
                    try {
                        ShizukuDirect.connect(c);
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    public static void boot(final Context c) {
        if (c == null) {
            return;
        }
        try {
            Pool.bg(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(1500);
                    } catch (Throwable t) {
                    }
                    try {
                        ShizukuDirect.connect(c);
                    } catch (Throwable t) {
                    }
                    try {
                        dzInit(c);
                    } catch (Throwable t) {
                    }
                    Runnable r = onBind;
                    if (r != null) {
                        try {
                            r.run();
                        } catch (Throwable t) {
                        }
                    }
                }
            }, "tyxy-boot");
        } catch (Throwable t) {
        }
    }

    public static void szPoke(Context c) {
        if (c == null) {
            return;
        }
        try {
            ShizukuProvider.requestBinderForNonProviderProcess(c);
        } catch (Throwable t) {
        }
        szAskBinder(c);
        szDirect(c);
    }

    static volatile long szAskAt;

    public static void szAskBinder(Context c) {
        if (c == null) {
            return;
        }
        if (System.currentTimeMillis() - szAskAt < 800L) {
            return;
        }
        szAskAt = System.currentTimeMillis();
        try {
            final android.os.Binder reply = new android.os.Binder() {
                public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel rep, int flags) {
                    try {
                        android.os.IBinder b = data.readStrongBinder();
                        if (b != null && ShizukuDirect.adopt(b)) {
                            Agent.log("Shevery 回传 Shizuku binder，直连就绪");
                        }
                    } catch (Throwable t) {
                    }
                    return true;
                }
            };
            android.os.Bundle extra = new android.os.Bundle();
            extra.putBinder("binder", reply);
            String[] ps = new String[]{"com.hamondev.shevery", "moe.shizuku.privileged.api", "moe.shizuku.manager"};
            for (int i = 0; i < ps.length; i++) {
                try {
                    android.content.Intent it = new android.content.Intent("rikka.shizuku.intent.action.REQUEST_BINDER");
                    it.putExtra("data", extra);
                    it.setPackage(ps[i]);
                    c.sendBroadcast(it);
                } catch (Throwable t) {
                }
            }
            try {
                android.content.Intent it = new android.content.Intent("rikka.shizuku.intent.action.REQUEST_BINDER");
                it.putExtra("data", extra);
                c.sendBroadcast(it);
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
        }
    }

    public static boolean szWait(Context c, int ms) {
        if (szPing()) {
            return true;
        }
        szPoke(c);
        szDirect(c);
        long end = System.currentTimeMillis() + ms;
        int round = 0;
        while (System.currentTimeMillis() < end) {
            if (szPing()) {
                return true;
            }
            if (round % 6 == 5) {
                szPoke(c);
            }
            round++;
            try {
                Thread.sleep(150);
            } catch (Throwable t) {
            }
        }
        return szPing();
    }

    static boolean related(String p) {
        String l = p == null ? "" : p.toLowerCase(java.util.Locale.US);
        return l.contains("shizuku") || l.contains("shevery") || l.contains("dhizuku");
    }

    static String PK_CACHE = "";
    static long PK_AT;

    public static synchronized String pkgs(Context c) {
        long now = System.currentTimeMillis();
        if (now - PK_AT < 30000L) {
            return PK_CACHE;
        }
        StringBuilder b = new StringBuilder();
        try {
            java.util.List<android.content.pm.PackageInfo> all = com.tyxy.agent.core.Apps.packages(c);
            for (int i = 0; i < all.size(); i++) {
                android.content.pm.PackageInfo pi = all.get(i);
                if (!related(pi.packageName)) {
                    continue;
                }
                if (b.length() > 0) {
                    b.append("、");
                }
                b.append(pi.packageName).append(" v").append(pi.versionName);
            }
        } catch (Throwable t) {
        }
        PK_CACHE = b.toString();
        PK_AT = now;
        return PK_CACHE;
    }

    static String szWho(Context c) {
        if (c == null) {
            return "";
        }
        if (installed(c, SZ_PKG)) {
            return SZ_PKG + " v" + verName(c, SZ_PKG);
        }
        if (installed(c, SV_PKG)) {
            return SV_PKG + " v" + verName(c, SV_PKG);
        }
        try {
            java.util.List<android.content.pm.PackageInfo> all = com.tyxy.agent.core.Apps.packages(c);
            for (int i = 0; i < all.size(); i++) {
                String p = all.get(i).packageName;
                String l = p.toLowerCase(java.util.Locale.US);
                if (l.contains("shevery") || l.contains("shizuku")) {
                    return p + " v" + all.get(i).versionName;
                }
            }
        } catch (Throwable t) {
        }
        return "";
    }

    static String[] AU_CACHE = new String[0];
    static long AU_AT;

    public static synchronized String[] dzAuths(Context c) {
        long now = System.currentTimeMillis();
        if (now - AU_AT < 30000L) {
            return AU_CACHE;
        }
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        try {
            java.util.List<android.content.pm.PackageInfo> all = com.tyxy.agent.core.Apps
                    .packages(c, android.content.pm.PackageManager.GET_PROVIDERS);
            for (int i = 0; i < all.size(); i++) {
                android.content.pm.ProviderInfo[] ps = all.get(i).providers;
                if (ps == null) {
                    continue;
                }
                for (int j = 0; j < ps.length; j++) {
                    String au = ps[j].authority;
                    if (au == null) {
                        continue;
                    }
                    String[] parts = au.split(";");
                    for (int k = 0; k < parts.length; k++) {
                        String s1 = parts[k].trim();
                        if (s1.length() == 0) {
                            continue;
                        }
                        if (s1.endsWith(".dhizuku_server.provider") || s1.contains("dhizuku")) {
                            if (!out.contains(s1)) {
                                out.add(s1);
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
        }
        AU_CACHE = out.toArray(new String[0]);
        AU_AT = now;
        return AU_CACHE;
    }

    public static String owner(Context c) {
        try {
            android.content.ComponentName cn = Dhizuku.getOwnerComponent(c);
            if (cn != null && cn.getPackageName() != null) {
                return cn.getPackageName() + "/" + cn.getClassName();
            }
        } catch (Throwable t) {
        }
        try {
            android.app.admin.DevicePolicyManager dpm = (android.app.admin.DevicePolicyManager)
                    c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            java.util.List<android.content.ComponentName> as = dpm == null ? null : dpm.getActiveAdmins();
            if (as != null) {
                StringBuilder b = new StringBuilder();
                for (int i = 0; i < as.size(); i++) {
                    String p = as.get(i).getPackageName();
                    if (b.indexOf(p) >= 0) {
                        continue;
                    }
                    if (b.length() > 0) {
                        b.append("、");
                    }
                    b.append(p);
                    try {
                        if (dpm.isDeviceOwnerApp(p)) {
                            b.append("(设备所有者)");
                        } else if (dpm.isProfileOwnerApp(p)) {
                            b.append("(资料所有者)");
                        }
                    } catch (Throwable t) {
                    }
                }
                return b.toString();
            }
        } catch (Throwable t) {
        }
        return "";
    }

    public static String dzProbe(Context c) {
        String[] au = dzAuths(c);
        if (au.length == 0) {
            return "没找到 *.dhizuku_server.provider";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < au.length; i++) {
            String r = "没给 binder";
            String[] ms = new String[]{"client", "getBinder"};
            for (int m = 0; m < ms.length; m++) {
                android.os.IBinder bd = DzDirect.call(c, au[i], ms[m]);
                if (bd != null) {
                    r = "方法 " + ms[m] + " 拿到 binder，alive=" + bd.isBinderAlive();
                    break;
                }
            }
            b.append("  - ").append(au[i]).append(" → ").append(r).append('\n');
        }
        return b.toString();
    }

    public static String szState(Context c) {
        if (c == null) {
            return "没有上下文";
        }
        String who = szWho(c);
        boolean onMain = android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
        boolean up = onMain ? (rikkaPing() || (ShizukuDirect.SVC != null && ShizukuDirect.alive())) : szPing();
        if (up) {
            String how = rikkaPing() ? "binder" : ("直连 " + (ShizukuDirect.VIA == null ? "" : ShizukuDirect.VIA));
            if (!szGranted()) {
                return "服务在线 v" + szVer() + (who.length() > 0 ? "（" + who + "，" + how + "）" : "（" + how + "）")
                        + "，本应用还没被允许（当前 uid=" + android.os.Process.myUid() + "）";
            }
            return "可用：服务 v" + szVer() + (who.length() > 0 ? "（" + who + "，" + how + "）" : "（" + how + "）")
                    + "，拿到 uid=" + szUid() + "（shell 级）";
        }
        if (who.length() == 0) {
            return "没装 Shizuku，也没有兼容实现（Shevery 等）";
        }
        return "装了 " + who + "，现在没连上。它的服务如果是开着的，点一次授权按钮会重新握手；如果确实没开，再去它里面启动服务";
    }

    static long lastAskAt = 0;

    public static void szRequest(final Context c, final int waitSec, final Cb cb) {
        Pool.bg(new Runnable() {
            public void run() {
                String r;
                boolean ok = false;
                try {
                    if (System.currentTimeMillis() - lastAskAt < 30000L && !szGranted()) {
                        cb.done(false, "30 秒内刚拉过一次授权，不重复拉（重复拉只会闪一下就被关掉）。"
                                + "去 Shizuku/Shevery 的授权列表里把本应用勾上，勾完回来说一声就行。");
                        return;
                    }
                    lastAskAt = System.currentTimeMillis();
                    if (!szWait(c, 3000)) {
                        r = "3 秒内没连上服务。先看 Shizuku/Shevery 里服务是不是“运行中”：是的话，多半是它的授权列表里没勾本应用，去勾一下；确实没启动，再用 root 或 adb 起一次。";
                    } else if (szGranted()) {
                        ok = true;
                        r = "已经授权过了，uid=" + szUid();
                    } else if (!rikkaPing() && ShizukuDirect.connected()) {
                        String t = "";
                        try {
                            t = ShizukuDirect.run(c, "id", 6);
                        } catch (Throwable t1) {
                        }
                        if (t != null && t.indexOf("uid=") >= 0) {
                            ok = true;
                            lastAskAt = 0;
                            r = "已经能用了，不用再授权：" + t.replace("\n", " ").trim();
                        } else {
                            boolean sv = installed(c, SV_PKG);
                            if (sv) {
                                r = "服务连上了，但命令跑不动（" + Exec.oneLine(t) + "）。"
                                        + "Shevery 没有「应用内弹窗授权」这个接口，它的授权页只认自己服务端发的 token，"
                                        + "别的应用拉起来会被立刻关掉。去 Shevery 的「应用管理」里给本应用打勾最快。";
                                try {
                                    android.content.Intent si = c.getPackageManager().getLaunchIntentForPackage(SV_PKG);
                                    if (si != null) {
                                        si.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                                        c.startActivity(si);
                                    }
                                } catch (Throwable t3) {
                                }
                            } else {
                                ShizukuDirect.requestPermission(c);
                                r = "直连服务不给发请求，已打开授权页，请手动勾选本应用。";
                            }
                        }
                    } else {
                        final int code = 9527;
                        final Object lock = new Object();
                        final int[] res = new int[]{Integer.MIN_VALUE};
                        Shizuku.OnRequestPermissionResultListener li = new Shizuku.OnRequestPermissionResultListener() {
                            public void onRequestPermissionResult(int req, int grant) {
                                if (req != code) {
                                    return;
                                }
                                synchronized (lock) {
                                    res[0] = grant;
                                    lock.notifyAll();
                                }
                            }
                        };
                        try {
                            Shizuku.addRequestPermissionResultListener(li);
                        } catch (Throwable t) {
                        }
                        final String[] thrown = new String[]{""};
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            public void run() {
                                try {
                                    Shizuku.requestPermission(code);
                                } catch (Throwable t) {
                                    thrown[0] = t.getClass().getSimpleName() + " " + t.getMessage();
                                    synchronized (lock) {
                                        lock.notifyAll();
                                    }
                                }
                            }
                        });
                        synchronized (lock) {
                            if (res[0] == Integer.MIN_VALUE) {
                                lock.wait(waitSec * 1000L);
                            }
                        }
                        try {
                            Shizuku.removeRequestPermissionResultListener(li);
                        } catch (Throwable t) {
                        }
                        if (szGranted()) {
                            ok = true;
                            r = "授权成功，uid=" + szUid();
                        } else if (res[0] == PackageManager.PERMISSION_DENIED) {
                            r = "你在弹框里点了拒绝。要再弹一次：Shizuku 里删掉本应用的授权记录，再回来点。";
                        } else if (thrown[0].length() > 0) {
                            r = "请求发不出去：" + thrown[0];
                        } else {
                            r = "等了 " + waitSec + " 秒没结果。确认 Shizuku 服务在跑、屏蔽了后台限制；也可以在 Shizuku 里手动给本应用打勾。";
                        }
                    }
                } catch (Throwable t) {
                    r = "出错：" + t.getClass().getSimpleName() + " " + t.getMessage();
                }
                final boolean fok = ok;
                final String fm = r;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        try {
                            if (cb != null) {
                                cb.done(fok, fm);
                            }
                        } catch (Throwable t) {
                        }
                    }
                });
            }
        }, "tyxy-sz");
    }

    public static volatile int DZ_OK = -1;
    static volatile long DZ_KICK;

    static void kickDz(final Context c) {
        if (c == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - DZ_KICK < 15000L) {
            return;
        }
        DZ_KICK = now;
        try {
            Pool.bg(new Runnable() {
                public void run() {
                    try {
                        dzInit(c);
                    } catch (Throwable t) {
                    }
                    Runnable r = onBind;
                    if (r != null) {
                        try {
                            r.run();
                        } catch (Throwable t) {
                        }
                    }
                }
            }, "tyxy-dzkick");
        } catch (Throwable t) {
        }
    }

    static long dzLogAt;

    static int dzInitMark = -1;

    static void dzLogInit(boolean ok) {
        int v = ok ? 1 : 0;
        if (v == dzInitMark) {
            return;
        }
        dzInitMark = v;
        Agent.log("Dhizuku.init=" + ok);
    }

    static void dzLog(String s) {
        long now = System.currentTimeMillis();
        if (now - dzLogAt < 60000L) {
            return;
        }
        dzLogAt = now;
        Agent.log(s);
    }

    public static boolean dzInit(Context c) {
        try {
            if (Dhizuku.isInitialized()) {
                DZ_OK = 1;
                return true;
            }
        } catch (Throwable t) {
        }
        if (c != null) {
            try {
                boolean ok = Dhizuku.init(c);
                dzLogInit(ok);
                if (ok) {
                    DZ_OK = 1;
                    DZ_KICK = 0;
                    return true;
                }
            } catch (Throwable t) {
                Agent.log("Dhizuku.init 抛错：" + t.getClass().getSimpleName() + " " + t.getMessage());
            }
        }
        try {
            boolean ok2 = Dhizuku.init();
            dzLogInit(ok2);
            if (ok2) {
                DZ_OK = 1;
                DZ_KICK = 0;
                return true;
            }
        } catch (Throwable t) {
        }
        try {
            if (DzDirect.connect(c)) {
                DZ_OK = 1;
                return true;
            }
        } catch (Throwable t) {
        }
        DZ_OK = 0;
        return false;
    }

    public static Runnable onBind;
    static volatile boolean bindHooked;
    static volatile boolean bindSeen;

    public static void hookBinder() {
        if (bindHooked) {
            return;
        }
        bindHooked = true;
        try {
            Shizuku.addBinderReceivedListenerSticky(new Shizuku.OnBinderReceivedListener() {
                public void onBinderReceived() {
                    bindSeen = true;
                    final Runnable r = onBind;
                    if (r != null) {
                        try {
                            Agent.UI.runOnUiThread(r);
                        } catch (Throwable t2) {
                        }
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    static java.util.concurrent.ExecutorService POOL = privPool();

    static java.util.concurrent.ExecutorService privPool() {
        final java.util.concurrent.atomic.AtomicInteger seq = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.ThreadFactory tf = new java.util.concurrent.ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "tyxy-priv-" + seq.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        };
        return new java.util.concurrent.ThreadPoolExecutor(
                1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                new java.util.concurrent.LinkedBlockingQueue<Runnable>(64),
                tf,
                new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
    }

    public static void szAttachAsync(final Context c) {
        if (c == null) {
            return;
        }
        try {
            if (POOL == null) {
                POOL = privPool();
            }
            POOL.execute(new Runnable() {
                public void run() {
                    try {
                        szAttach(c);
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    public static void szAttach(Context c) {
        if (c == null) {
            return;
        }
        try {
            rikka.sui.Sui.init(c.getPackageName());
        } catch (Throwable t) {
        }
        hookBinder();
        if (szPing()) {
            return;
        }
        szPoke(c);
    }

    public static boolean dzAvailable() {
        try {
            if (Dhizuku.isAvailable()) {
                return true;
            }
        } catch (Throwable t) {
        }
        try {
            return DzDirect.ok();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean dzGranted() {
        try {
            if (Dhizuku.isPermissionGranted()) {
                return true;
            }
        } catch (Throwable t) {
        }
        try {
            return DzDirect.granted();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String dzDirectBrief(Context c) {
        try {
            boolean ok = DzDirect.ok();
            if (!ok) {
                DzDirect.connect(c);
                ok = DzDirect.ok();
            }
            if (!ok) {
                return "直连没连上";
            }
            return "已连 " + DzDirect.AUTH + " 授权=" + DzDirect.granted();
        } catch (Throwable t) {
            return "直连抛错 " + t.getClass().getSimpleName() + " " + t.getMessage();
        }
    }

    public static String dzState(Context c) {
        if (c == null) {
            return "没有上下文";
        }
        if (dzAvailable()) {
            String via = DzDirect.ok() ? ("直连 " + DzDirect.AUTH) : ownShort(c);
            if (!dzGranted()) {
                return "服务已连上（" + via + "），本应用还没被允许，去它的授权列表里给本应用打勾";
            }
            String v = "";
            try {
                v = Dhizuku.getVersionName();
            } catch (Throwable t) {
                v = "";
            }
            if (v.length() == 0) {
                v = DzDirect.versionName();
            }
            return "可用：" + (v.length() == 0 ? "" : ("v" + v + " ")) + "（" + via + "），管理员能力已开放";
        }
        String own = owner(c);
        String au = dzAuths(c).length == 0 ? "没找到" : join(dzAuths(c));
        String can = pkgs(c);
        if (can.length() == 0) {
            return "没装 Dhizuku / Shevery 这类兼容实现（设备/资料所有者=" + (own.length() == 0 ? "无" : own) + "）。";
        }
        String err = DzDirect.ERR == null ? "" : DzDirect.ERR;
        return "Dhizuku 兼容服务装了但没连上。所有者=" + (own.length() == 0 ? "无" : own)
                + "；provider=" + au + "；直连=" + (err.length() == 0 ? "无记录" : err)
                + "。先确认它的服务在运行，再点一次授权重新握手；仍不行就去它里面把本应用加进允许列表。";
    }

    static String ownShort(Context c) {
        try {
            String p = Dhizuku.getOwnerPackageName();
            if (p != null && p.length() > 0) {
                return p;
            }
        } catch (Throwable t) {
        }
        String o = owner(c);
        return o.length() == 0 ? "owner 未知" : o;
    }

    static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) {
                b.append("、");
            }
            b.append(a[i]);
        }
        return b.toString();
    }

    public static String dzPkg(Context c) {
        String own = owner(c);
        if (own.length() > 0 && own.indexOf('/') > 0) {
            return own.substring(0, own.indexOf('/'));
        }
        String a = DzDirect.AUTH;
        int i = a.indexOf(".dhizuku_server.provider");
        if (i > 0) {
            return a.substring(0, i);
        }
        if (installed(c, SV_PKG)) {
            return SV_PKG;
        }
        return DZ_PKG;
    }

    public static boolean openDz(Context c) {
        try {
            String p = dzPkg(c);
            android.content.Intent it = c.getPackageManager().getLaunchIntentForPackage(p);
            if (it == null) {
                it = new android.content.Intent(android.content.Intent.ACTION_MAIN);
                it.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
                it.setPackage(p);
            }
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void dzRequest(final Context c, final int waitSec, final Cb cb) {
        Pool.bg(new Runnable() {
            public void run() {
                String r;
                boolean ok = false;
                try {
                    boolean official = false;
                    try {
                        official = Dhizuku.init(c) || Dhizuku.isInitialized();
                    } catch (Throwable t) {
                        official = false;
                    }
                    if (!official && dzInit(c)) {
                        boolean opened = openDz(c);
                        long end = System.currentTimeMillis() + waitSec * 1000L;
                        while (System.currentTimeMillis() < end && !dzGranted()) {
                            Thread.sleep(300);
                        }
                        ok = dzGranted();
                        r = ok ? "授权成功。" : ("直连上了，但它不接受程序发请求" + (opened ? "，已打开它的界面" : "") + "：手动把本应用加进允许列表。");
                    } else if (!official) {
                        openDz(c);
                        r = "连不上 Dhizuku 兼容服务：" + dzState(c);
                    } else if (Dhizuku.isPermissionGranted()) {
                        ok = true;
                        r = "已经授权过了。";
                    } else {
                        final Object lock = new Object();
                        final int[] res = new int[]{Integer.MIN_VALUE};
                        DhizukuRequestPermissionListener li = new DhizukuRequestPermissionListener() {
                            public void onRequestPermission(int grant) {
                                synchronized (lock) {
                                    res[0] = grant;
                                    lock.notifyAll();
                                }
                            }
                        };
                        final String[] thrown = new String[]{""};
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            public void run() {
                                try {
                                    Dhizuku.requestPermission(li);
                                } catch (Throwable t) {
                                    thrown[0] = t.getClass().getSimpleName() + " " + t.getMessage();
                                    synchronized (lock) {
                                        lock.notifyAll();
                                    }
                                }
                            }
                        });
                        synchronized (lock) {
                            if (res[0] == Integer.MIN_VALUE) {
                                lock.wait(waitSec * 1000L);
                            }
                        }
                        if (Dhizuku.isPermissionGranted()) {
                            ok = true;
                            r = "授权成功。";
                        } else if (thrown[0].length() > 0) {
                            r = "请求发不出去：" + thrown[0];
                        } else if (res[0] == PackageManager.PERMISSION_DENIED) {
                            r = "你点了拒绝。去 Dhizuku 里删掉本应用的记录再点一次。";
                        } else {
                            r = "等了 " + waitSec + " 秒没结果。去 Dhizuku 的授权列表里手动给本应用打勾。";
                        }
                    }
                } catch (Throwable t) {
                    r = "出错：" + t.getClass().getSimpleName() + " " + t.getMessage();
                }
                final boolean fok = ok;
                final String fm = r;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        try {
                            if (cb != null) {
                                cb.done(fok, fm);
                            }
                        } catch (Throwable t) {
                        }
                    }
                });
            }
        }, "tyxy-dz");
    }

    static final String[] ENV = {
            "PATH=/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin:/data/adb/magisk:/data/adb/ksu/bin:/data/adb/ap/bin",
            "HOME=/",
            "TMPDIR=/data/local/tmp",
            "ANDROID_DATA=/data",
            "ANDROID_ROOT=/system",
            "ANDROID_STORAGE=/storage",
            "LANG=en_US.UTF-8"
    };

    static java.lang.reflect.Method M_SZ;
    static java.lang.reflect.Method M_DZ;

    static java.lang.reflect.Method szMethod() throws Exception {
        if (M_SZ != null) {
            return M_SZ;
        }
        java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
        m.setAccessible(true);
        M_SZ = m;
        return m;
    }

    static java.lang.reflect.Method dzMethod() throws Exception {
        if (M_DZ != null) {
            return M_DZ;
        }
        java.lang.reflect.Method m = Dhizuku.class.getMethod("newProcess", String[].class, String[].class, java.io.File.class);
        M_DZ = m;
        return m;
    }

    static Process szProcess(String cmd) throws Exception {
        Object r = szMethod().invoke(null, new String[]{"/system/bin/sh", "-c", cmd}, ENV, "/");
        if (r == null) {
            throw new IllegalStateException("Shizuku 返回空进程");
        }
        return (Process) r;
    }

    static Process dzProcess(String cmd) throws Exception {
        String why = "";
        try {
            java.lang.reflect.Method m = dzMethod();
            try {
                Object r = m.invoke(null, new String[]{"/system/bin/sh", "-c", cmd}, ENV, new java.io.File("/"));
                if (r != null) {
                    return (Process) r;
                }
                why = "返回空进程";
            } catch (java.lang.reflect.InvocationTargetException it) {
                Throwable ca = it.getCause();
                why = ca == null ? it.toString() : (ca.getClass().getSimpleName() + (ca.getMessage() == null ? "" : ":" + ca.getMessage()));
            } catch (Throwable t) {
                why = t.getClass().getSimpleName();
            }
        } catch (Throwable t) {
            why = "取不到 newProcess：" + t.getClass().getSimpleName();
        }
        try {
            return DzDirect.process(cmd);
        } catch (Throwable t) {
            throw new IllegalStateException("官方接口 " + why + "；直连：" + DzDirect.ERR);
        }
    }

    static String suiNote(Context c) {
        try {
            rikka.sui.Sui.init(c.getPackageName());
            return "成功";
        } catch (Throwable t) {
            return "失败 " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : "：" + t.getMessage());
        }
    }

    static String pokeNote(Context c) {
        try {
            ShizukuProvider.requestBinderForNonProviderProcess(c);
            return szPing() ? "已重新请求，binder 已到" : "请求已发出，binder 还没到";
        } catch (Throwable t) {
            return "失败 " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : "：" + t.getMessage());
        }
    }

    public static String diag(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("【蜥蜴AI 通道诊断】").append(com.tyxy.agent.core.Clock.stampSec()).append('\n');
        try {
            b.append("包名：").append(c.getPackageName()).append("  uid=").append(android.os.Process.myUid()).append('\n');
            b.append("机型：").append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
                    .append("  SDK=").append(android.os.Build.VERSION.SDK_INT).append("  ABI=")
                    .append(android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "?").append('\n');
        } catch (Throwable t) {
        }
        try {
            b.append("root：").append(Exec.hasRoot() ? "有" : "没有").append('\n');
        } catch (Throwable t) {
            b.append("root：读不到\n");
        }
        b.append("—— 相关包 ——\n");
        String can = pkgs(c);
        b.append(can.length() == 0 ? "没装任何 Shizuku / Shevery / Dhizuku\n" : can + "\n");
        b.append("—— Shizuku ——\n");
        String who = szWho(c);
        b.append("提供者：").append(who.length() == 0 ? "无" : who).append('\n');
        b.append("binder：").append(rikkaPing() ? "已连接" : "未连接").append("（后台监听 ")
                .append(bindHooked ? "已挂" : "没挂").append("，曾经收到过 ").append(bindSeen ? "是" : "否").append("）\n");
        String dz1;
        try {
            dz1 = ShizukuDirect.describeMore();
        } catch (Throwable t) {
            dz1 = "读不到";
        }
        b.append("直连服务（Shevery 等）：").append(dz1).append('\n');
        boolean ping = szPing();
        if (ping) {
            b.append("服务版本：").append(szVer()).append("  调用身份 uid=").append(szUid()).append('\n');
            b.append("本应用是否被允许：").append(szGranted() ? "是" : "否").append('\n');
        } else {
            b.append("Sui 初始化：").append(suiNote(c)).append('\n');
            b.append("重新请求 binder：").append(pokeNote(c)).append('\n');
        }
        b.append("—— Dhizuku ——\n");
        String own = owner(c);
        b.append("设备/资料所有者：").append(own.length() == 0 ? "无（没人是设备所有者，也没有资料所有者）" : own).append('\n');
        String[] au = dzAuths(c);
        b.append("provider：").append(au.length == 0 ? "没找到 *.dhizuku_server.provider" : join(au)).append('\n');
        boolean ini = dzInit(c);
        boolean online = dzAvailable();
        boolean granted = dzGranted();
        b.append("init：").append(ini ? "成功" : "失败").append('\n');
        try {
            b.append("isInitialized：").append(Dhizuku.isInitialized()).append('\n');
        } catch (Throwable t) {
            b.append("isInitialized：读不到\n");
        }
        try {
            b.append("isAvailable：").append(Dhizuku.isAvailable()).append('\n');
        } catch (Throwable t) {
            b.append("isAvailable：读不到\n");
        }
        b.append("在线：").append(online ? "是" : "否").append('\n');
        b.append("已授权：").append(granted ? "是" : "否").append('\n');
        String ver = "";
        try {
            ver = Dhizuku.getVersionName();
        } catch (Throwable t) {
            ver = "";
        }
        if (ver.length() == 0) {
            ver = DzDirect.versionName();
        }
        b.append("服务版本：").append(ver.length() == 0 ? "读不到" : ver).append('\n');
        try {
            b.append("owner 包名：").append(Dhizuku.getOwnerPackageName()).append('\n');
        } catch (Throwable t) {
            b.append("owner 包名：读不到\n");
        }
        String dd;
        try {
            dd = DzDirect.describe();
        } catch (Throwable t) {
            dd = "读不到";
        }
        b.append("客户端直连结果：").append(dd).append('\n');
        b.append("候选 authority：").append(join(DzDirect.candidates(c))).append('\n');
        if (!online) {
            b.append("provider 直连探测：\n").append(dzProbe(c));
        }
        return b.toString();
    }

    public static String brief(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("app uid=").append(android.os.Process.myUid());
        try {
            b.append("、root=").append(Exec.hasRoot() ? "有" : "无");
        } catch (Throwable t) {
            b.append("、root=未知");
        }
        try {
            String who = szWho(c);
            if (szGranted()) {
                b.append("、Shizuku=已授权 uid=").append(szUid());
            } else if (szPing()) {
                b.append("、Shizuku=服务在线但未授权");
            } else if (who.length() > 0) {
                b.append("、Shizuku=装了 ").append(who).append(" 但 binder 还没到");
            } else {
                b.append("、Shizuku=没装");
            }
        } catch (Throwable t) {
            b.append("、Shizuku=读不到");
        }
        try {
            if (dzGranted()) {
                b.append("、Dhizuku=已授权");
            } else if (dzAvailable()) {
                b.append("、Dhizuku=已连上但未授权");
            } else {
                b.append("、Dhizuku=没连上");
            }
        } catch (Throwable t) {
            b.append("、Dhizuku=读不到");
        }
        try {
            b.append("、exec 会走=").append(which());
        } catch (Throwable t) {
        }
        return b.toString();
    }

    public static String which() {
        try {
            if (Exec.hasRoot()) {
                return "root";
            }
        } catch (Throwable t) {
        }
        if (szGranted()) {
            return "shizuku";
        }
        if (dzGranted()) {
            return "dhizuku";
        }
        return "app";
    }

    public static volatile String LAST_PROBE = "";
    public static volatile long LAST_PROBE_AT;
    public static volatile String LAST_DIAG = "";
    public static volatile long LAST_DIAG_AT;

    public static String shortLine(Context c) {
        StringBuilder b = new StringBuilder();
        try {
            b.append("身份=").append(which());
        } catch (Throwable t) {
            b.append("身份=?");
        }
        try {
            String who = szWho(c);
            if (szGranted()) {
                b.append(" · Shizuku=已授权 uid=").append(szUid());
            } else if (szPing()) {
                b.append(" · Shizuku=在线未授权");
            } else if (who.length() > 0) {
                b.append(" · Shizuku=装了没连上");
            } else {
                b.append(" · Shizuku=没装");
            }
        } catch (Throwable t) {
            b.append(" · Shizuku=?");
        }
        try {
            if (dzGranted()) {
                b.append(" · Dhizuku=已授权");
            } else if (dzAvailable()) {
                b.append(" · Dhizuku=已连未授权");
            } else {
                b.append(" · Dhizuku=没连上");
            }
        } catch (Throwable t) {
            b.append(" · Dhizuku=?");
        }
        return b.toString();
    }

    public static String probe(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("① root：").append(safeRoot()).append("\n");
        sb.append("② Shizuku：").append(szState(c)).append("\n");
        sb.append("③ Dhizuku：").append(dzState(c)).append("\n");
        String a11y = "没开";
        try {
            String v = android.provider.Settings.Secure.getString(c.getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            a11y = v != null && v.contains(c.getPackageName()) ? "已开" : "没开";
        } catch (Throwable t) {
        }
        sb.append("④ 无障碍：").append(a11y).append("\n");
        sb.append("\n实际执行 id：\n");
        final Context cc = c;
        final String[] rr = new String[]{"[root] 未测", "[shizuku] 未测", "[dhizuku] 未测"};
        final String[] kn = new String[]{"root", "shizuku", "dhizuku"};
        Thread[] ts = new Thread[3];
        for (int i = 0; i < 3; i++) {
            final int k = i;
            ts[i] = com.tyxy.agent.core.Pool.raw("probe-" + kn[i], new Runnable() {
                public void run() {
                    try {
                        rr[k] = runOne(cc, kn[k]);
                    } catch (Throwable t) {
                        rr[k] = "[" + kn[k] + "] 异常：" + t.getClass().getSimpleName();
                    }
                }
            });
        }
        for (int i = 0; i < 3; i++) {
            try {
                ts[i].join(11000L);
            } catch (Throwable t) {
            }
        }
        String r1 = rr[0];
        String r2 = rr[1];
        String r3 = rr[2];
        sb.append(r1).append("\n").append(r2).append("\n").append(r3).append("\n");
        StringBuilder use = new StringBuilder();
        if (r1.indexOf("uid=0") >= 0) {
            use.append("root ");
        }
        if (r2.indexOf("uid=2000") >= 0) {
            use.append("Shizuku ");
        }
        if (r3.indexOf("uid=") >= 0 && r3.indexOf("空输出") < 0) {
            use.append("Dhizuku ");
        }
        String concl;
        if (use.length() == 0) {
            concl = "三条通道现在都不能执行，只能按普通应用身份做事。";
            sb.append("\n结论：").append(concl);
        } else {
            concl = "能执行的通道 = " + use.toString().trim() + "。";
            sb.append("\n结论：").append(concl);
        }
        boolean hasSz = r2.indexOf("uid=") >= 0;
        boolean hasDz = r3.indexOf("uid=") >= 0 && r3.indexOf("空输出") < 0;
        if (hasSz && !hasDz) {
            sb.append("\n\nDhizuku 是备选通道，和 Shizuku 一样只是 shell 身份，Shizuku 已经能用就不必管它。")
              .append("\n真要开：Shevery 的「应用管理」勾选只对 Shizuku 生效，Dhizuku 是另一套白名单，")
              .append("得去 Shevery 设置里的「设备所有者 / 委托」给本应用勾一项 scope。")
              .append("\n现在这套服务把 Dhizuku 的 remoteProcess 按 device owner 白名单校验，没勾就会回 ")
              .append("Unauthorized remoteProcess from UID，不是程序坏了。");
        }
        try {
            String st = Stats.brief();
            if (st.length() > 0) {
                sb.append("\n\n本机执行记录：").append(st).append("（<stats/> 看每条通道的明细）");
            }
        } catch (Throwable t) {
        }
        LAST_PROBE = concl;
        LAST_PROBE_AT = System.currentTimeMillis();
        return sb.toString();
    }

    static String safeRoot() {
        try {
            return Exec.hasRoot() ? "有" : "没有";
        } catch (Throwable t) {
            return "未知";
        }
    }

    static String runOne(Context c, String kind) {
        Process p = null;
        try {
            if (kind.equals("root")) {
                if (!Exec.hasRoot()) {
                    return "[root] 跳过：这台机器没有 root";
                }
                p = new ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start();
            } else if (kind.equals("shizuku")) {
                if (!rikkaPing()) {
                    try {
                        if (!ShizukuDirect.connected()) {
                            ShizukuDirect.connect(c);
                        }
                        if (ShizukuDirect.connected()) {
                            Exec.R r = ShizukuDirect.runR(c, "id", 8);
                            String o = r.out == null ? "" : r.out.trim();
                            if (o.length() == 0) {
                                return "[Shizuku] 空输出（退出码 " + r.code + "）——直连服务起不了进程";
                            }
                            return "[Shizuku] exit=" + r.code + "  " + o;
                        }
                    } catch (Throwable t) {
                    }
                    return "[Shizuku] 跳过：binder 和直连都没连上（" + szState(c) + "）";
                }
                p = szProcess("id");
            } else {
                if (!dzAvailable()) {
                    String e = DzDirect.ERR;
                    return "[Dhizuku] 连不上：没拿到服务" + (e.length() > 0 ? "（" + e + "）" : "");
                }
                p = dzProcess("id");
            }
            try {
                p.getOutputStream().close();
            } catch (Throwable t) {
            }
            final StringBuilder ob = new StringBuilder();
            final StringBuilder eb = new StringBuilder();
            Thread t1 = Exec.drain(p, ob);
            Thread t2 = Exec.drainErr(p, eb);
            boolean done = true;
            try {
                t1.join(8000L);
                done = !t1.isAlive();
            } catch (Throwable t) {
                done = true;
            }
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable t) {
                }
                try {
                    t1.join(700);
                } catch (Throwable t) {
                }
            }
            try {
                t2.join(400);
            } catch (Throwable t) {
            }
            int code = -1;
            try {
                code = p.exitValue();
            } catch (Throwable t) {
                code = done ? 0 : -1;
            }
            String out;
            synchronized (ob) {
                out = ob.toString().trim();
            }
            String err;
            synchronized (eb) {
                err = eb.toString().trim();
            }
            if (out.length() == 0) {
                StringBuilder m = new StringBuilder();
                m.append("空输出（退出码 ").append(code).append("）——这条通道起不了进程，不能算能用");
                if (err.length() > 0) {
                    m.append("，stderr：").append(err.length() > 300 ? err.substring(0, 300) + "…" : err);
                }
                return "[" + kind + "] " + m;
            }
            return "[" + kind + "] exit=" + code + "  " + out;
        } catch (Throwable t) {
            String msg = t.getMessage();
            return "[" + kind + "] 失败：" + t.getClass().getSimpleName() + (msg == null ? "" : "：" + msg);
        } finally {
            try {
                if (p != null) {
                    p.destroy();
                }
            } catch (Throwable t) {
            }
        }
    }
}
