package com.tyxy.agent;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;

public class ShizukuDirect {

    static final String[] PKGS = new String[]{"com.hamondev.shevery", "moe.shizuku.privileged.api"};
    static final String[] ACTIONS = new String[]{"moe.shizuku.privileged.api.SERVER", "com.hamondev.shevery.SERVER", "moe.shizuku.privileged.api.intent.action.SERVER"};

    static volatile IShizukuService SVC;
    static volatile String VIA = "";
    static volatile String LAST_ERR = "";
    static volatile long failAt;

    public static int version() {
        try {
            return SVC == null ? -1 : SVC.getVersion();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean connected() {
        return SVC != null && alive();
    }

    static volatile long ALIVE_AT;
    static volatile boolean ALIVE_OK;

    static boolean alive() {
        long now = System.currentTimeMillis();
        if (now - ALIVE_AT < 800L) {
            return ALIVE_OK;
        }
        boolean r = false;
        try {
            IShizukuService s = SVC;
            if (s != null) {
                android.os.IBinder b = s.asBinder();
                r = b != null && b.isBinderAlive() && b.pingBinder();
            }
        } catch (Throwable t) {
            r = false;
        }
        ALIVE_OK = r;
        ALIVE_AT = now;
        return r;
    }

    public static void drop() {
        SVC = null;
        VIA = "";
        failAt = 0L;
    }

    public static synchronized boolean adopt(IBinder b) {
        if (b == null) {
            return false;
        }
        try {
            IShizukuService s = IShizukuService.Stub.asInterface(b);
            int v = s.getVersion();
            SVC = s;
            VIA = "broadcast";
            LAST_ERR = "";
            failAt = 0L;
            Agent.log("Shizuku 直连成功（广播回传）：v" + v);
            return true;
        } catch (Throwable t) {
            LAST_ERR = String.valueOf(t);
            return false;
        }
    }

    public static String describe() {
        if (SVC == null) {
            return "未连接 " + LAST_ERR;
        }
        return VIA + " v" + version();
    }

    public static synchronized boolean connect(Context c) {        if (SVC != null) {
            if (alive()) {
                return true;
            }
            SVC = null;
            VIA = "";
            LAST_ERR = "服务连接已断开";
        }
        if (c == null) {
            return false;
        }
        if (System.currentTimeMillis() - failAt < 6000L) {
            return false;
        }
        long t0 = System.currentTimeMillis();
        for (int i = 0; i < PKGS.length; i++) {
            for (int j = 0; j < ACTIONS.length; j++) {
                if (System.currentTimeMillis() - t0 > 4000L) {
                    break;
                }
                if (tryBind(c, PKGS[i], ACTIONS[j])) {
                    return true;
                }
            }
            if (System.currentTimeMillis() - t0 > 4000L) {
                break;
            }
            if (tryBindService(c, PKGS[i])) {
                return true;
            }
        }
        failAt = System.currentTimeMillis();
        return false;
    }

    static boolean tryBind(final Context c, final String pkg, final String action) {
        final Object lock = new Object();
        final boolean[] done = new boolean[1];
        ServiceConnection conn = new ServiceConnection() {
            public void onServiceConnected(ComponentName n, IBinder b) {
                try {
                    IShizukuService s = IShizukuService.Stub.asInterface(b);
                    int v = s.getVersion();
                    SVC = s;
                    VIA = pkg + "/" + action;
                    LAST_ERR = "";
                    Agent.log("Shizuku 直连成功：" + VIA + " v" + v);
                } catch (Throwable t) {
                    LAST_ERR = String.valueOf(t);
                }
                synchronized (lock) {
                    done[0] = true;
                    lock.notifyAll();
                }
            }

            public void onServiceDisconnected(ComponentName n) {
                SVC = null;
            }
        };
        try {
            Intent it = new Intent(action);
            it.setPackage(pkg);
            boolean ok = c.bindService(it, conn, Context.BIND_AUTO_CREATE);
            if (!ok) {
                LAST_ERR = "bindService 返回 false: " + pkg + "/" + action;
                return false;
            }
            synchronized (lock) {
                if (!done[0]) {
                    lock.wait(800);
                }
            }
            if (SVC != null) {
                return true;
            }
            try {
                c.unbindService(conn);
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
            LAST_ERR = pkg + "/" + action + " " + t;
        }
        return false;
    }

    static boolean tryBindService(Context c, String pkg) {
        android.content.pm.PackageInfo pi;
        try {
            pi = c.getPackageManager().getPackageInfo(pkg, android.content.pm.PackageManager.GET_SERVICES);
        } catch (Throwable t) {
            LAST_ERR = LAST_ERR + " 枚举服务失败:" + t.getClass().getSimpleName();
            return false;
        }
        if (pi.services == null) {
            return false;
        }
        for (int i = 0; i < pi.services.length; i++) {
            android.content.pm.ServiceInfo si = pi.services[i];
            if (!si.exported) {
                continue;
            }
            String n = si.name == null ? "" : si.name.toLowerCase(java.util.Locale.US);
            if (!(n.contains("server") || n.contains("shizuku") || n.contains("service"))) {
                continue;
            }
            if (bindComponent(c, new ComponentName(pkg, si.name))) {
                return true;
            }
        }
        return false;
    }

    static boolean bindComponent(final Context c, final ComponentName cn) {
        final Object lock = new Object();
        final boolean[] done = new boolean[1];
        ServiceConnection conn = new ServiceConnection() {
            public void onServiceConnected(ComponentName n, IBinder b) {
                try {
                    IShizukuService s = IShizukuService.Stub.asInterface(b);
                    s.getVersion();
                    SVC = s;
                    VIA = cn.flattenToShortString();
                    LAST_ERR = "";
                    Agent.log("Shizuku 显式绑定成功：" + VIA);
                } catch (Throwable t) {
                    LAST_ERR = "显式绑定 " + cn.flattenToShortString() + " " + t;
                }
                synchronized (lock) {
                    done[0] = true;
                    lock.notifyAll();
                }
            }

            public void onServiceDisconnected(ComponentName n) {
                SVC = null;
            }
        };
        try {
            Intent it = new Intent();
            it.setComponent(cn);
            boolean ok = c.bindService(it, conn, Context.BIND_AUTO_CREATE);
            if (!ok) {
                return false;
            }
            synchronized (lock) {
                if (!done[0]) {
                    lock.wait(800);
                }
            }
            if (SVC != null) {
                return true;
            }
            try {
                c.unbindService(conn);
            } catch (Throwable t) {
            }
        } catch (Throwable t) {
            LAST_ERR = LAST_ERR + " 显式绑定 " + cn.flattenToShortString() + " " + t.getClass().getSimpleName();
        }
        return false;
    }

    public static int uid() {
        try {
            return SVC == null ? -1 : SVC.getUid();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static boolean selfOk() {
        try {
            if (SVC == null || !alive()) {
                return false;
            }
            int u = SVC.getUid();
            if (u > 0) {
                return true;
            }
        } catch (Throwable t) {
        }
        try {
            return SVC != null && SVC.checkSelfPermission();
        } catch (Throwable t2) {
            return false;
        }
    }

    public static boolean ask(int code) {
        try {
            if (SVC == null) {
                return false;
            }
            SVC.requestPermission(code);
            return true;
        } catch (Throwable t) {
            LAST_ERR = String.valueOf(t);
            return false;
        }
    }

    public static Exec.R runR(Context c, String cmd, int timeoutSec) {
        Exec.R r = new Exec.R();
        r.via = "shizuku";
        String s1 = run(c, cmd, timeoutSec);
        if (s1 == null) {
            r.code = -1;
            r.out = "直连 Shizuku 跑不动：" + LAST_ERR;
            return r;
        }
        int nl = s1.indexOf('\n');
        String head = nl < 0 ? s1 : s1.substring(0, nl);
        r.code = -1;
        try {
            r.code = Integer.parseInt(head.substring("__CODE__".length()).trim());
        } catch (Throwable t) {
        }
        r.out = nl < 0 ? "" : s1.substring(nl + 1);
        return r;
    }

    public static String describeMore() {
        return describe() + "  uid=" + uid();
    }

    public static String run(Context c, String cmd, int timeoutSec) {
        String r = runOnce(c, cmd, timeoutSec);
        if (r == null) {
            drop();
            if (connect(c)) {
                r = runOnce(c, cmd, timeoutSec);
            }
        }
        return r;
    }

    static String runOnce(Context c, String cmd, int timeoutSec) {
        if (!connect(c)) {
            return null;
        }
        IRemoteProcess p = null;
        try {
            p = SVC.newProcess(new String[]{"/system/bin/sh", "-c", cmd}, Priv.ENV, "/");
            try {
                p.getOutputStream().close();
            } catch (Throwable t0) {
            }
            final InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(p.getInputStream());
            final InputStream er = new ParcelFileDescriptor.AutoCloseInputStream(p.getErrorStream());
            final ByteArrayOutputStream bo = new ByteArrayOutputStream();
            final ByteArrayOutputStream be = new ByteArrayOutputStream();
            Thread t1 = pipe(in, bo);
            Thread t2 = pipe(er, be);
            boolean fin = true;
            try {
                t1.join(timeoutSec * 1000L);
                fin = !t1.isAlive();
            } catch (Throwable t) {
                fin = true;
            }
            if (!fin) {
                try {
                    p.destroy();
                } catch (Throwable t) {
                }
                try {
                    t1.join(800);
                } catch (Throwable t) {
                }
            }
            try {
                t2.join(600);
            } catch (Throwable t) {
            }
            int code = -1;
            long end2 = System.currentTimeMillis() + 2000L;
            while (System.currentTimeMillis() < end2) {
                try {
                    code = p.exitValue();
                    break;
                } catch (Throwable t) {
                    try {
                        Thread.sleep(25);
                    } catch (Throwable t9) {
                    }
                }
            }
            if (code == -1 && fin) {
                code = 0;
            }
            String out = new String(bo.toByteArray(), "UTF-8");
            String err = new String(be.toByteArray(), "UTF-8");
            return "__CODE__" + code + "\n" + out + (err.length() > 0 ? "\n[stderr]\n" + err : "");
        } catch (Throwable t) {
            LAST_ERR = String.valueOf(t);
            return null;
        } finally {
            try {
                if (p != null) {
                    p.destroy();
                }
            } catch (Throwable t) {
            }
        }
    }

    static Thread pipe(final InputStream in, final ByteArrayOutputStream bo) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                byte[] b = new byte[8192];
                int n;
                try {
                    while ((n = in.read(b)) > 0) {
                        synchronized (bo) {
                            int room = 400000 - bo.size();
                            if (room > 0) {
                                bo.write(b, 0, n < room ? n : room);
                            }
                        }
                    }
                } catch (Throwable t) {
                } finally {
                    try {
                        in.close();
                    } catch (Throwable t) {
                    }
                }
            }
        });
        t.setDaemon(true);
        t.start();
        return t;
    }

    public static String managers(Context c) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < PKGS.length; i++) {
            String p = PKGS[i];
            String st;
            try {
                android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(p, 0);
                st = "已装 v" + pi.versionName;
            } catch (Throwable t) {
                st = "没装";
            }
            sb.append(p).append("：").append(st).append('\n');
        }
        return sb.toString();
    }

    public static boolean requestPermission(Context c) {
        String[][] cs = new String[][]{
                {"com.hamondev.shevery", "com.hamondev.shevery.intent.action.REQUEST_PERMISSION"},
                {"moe.shizuku.privileged.api", "moe.shizuku.privileged.api.intent.action.REQUEST_PERMISSION"}
        };
        for (int i = 0; i < cs.length; i++) {
            try {
                Intent it = new Intent(cs[i][1]);
                it.addCategory(Intent.CATEGORY_DEFAULT);
                it.setPackage(cs[i][0]);
                if (!(c instanceof android.app.Activity)) {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                c.startActivity(it);
                Agent.log("已拉起授权页：" + cs[i][0]);
                return true;
            } catch (Throwable t) {
                Agent.log("拉起授权页失败 " + cs[i][0] + "：" + t);
            }
        }
        return false;
    }
}