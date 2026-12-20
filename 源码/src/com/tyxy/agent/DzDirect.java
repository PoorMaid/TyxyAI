package com.tyxy.agent;

import android.content.Context;
import android.os.Bundle;
import android.os.IBinder;

import com.rosan.dhizuku.aidl.IDhizuku;
import com.rosan.dhizuku.aidl.IDhizukuRemoteProcess;

public class DzDirect {

    static volatile IDhizuku SVC;
    static volatile String VIA = "";
    static volatile String ERR = "";
    static volatile String AUTH = "";
    static volatile long failAt;

    public static boolean ok() {
        return SVC != null && alive();
    }

    static boolean alive() {
        try {
            IDhizuku s = SVC;
            if (s == null) {
                return false;
            }
            android.os.IBinder b = s.asBinder();
            return b != null && b.isBinderAlive() && b.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static void drop() {
        SVC = null;
        VIA = "";
        failAt = 0L;
    }

    public static int versionCode() {
        try {
            return SVC == null ? -1 : SVC.getVersionCode();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static String versionName() {
        try {
            return SVC == null ? "" : SVC.getVersionName();
        } catch (Throwable t) {
            return "";
        }
    }

    public static boolean granted() {
        if (SVC == null) {
            return false;
        }
        try {
            return SVC.isPermissionGranted();
        } catch (Throwable t) {
            return false;
        }
    }

    public static String describe() {
        if (SVC == null) {
            return "未连接 " + ERR;
        }
        return VIA + " v" + versionName() + " granted=" + granted();
    }

    public static String[] candidates(Context c) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        String[] own = new String[0];
        try {
            own = Priv.dzAuths(c);
        } catch (Throwable t) {
        }
        for (int i = 0; i < own.length; i++) {
            if (!out.contains(own[i])) {
                out.add(own[i]);
            }
        }
        try {
            android.app.admin.DevicePolicyManager dpm = (android.app.admin.DevicePolicyManager)
                    c.getSystemService(Context.DEVICE_POLICY_SERVICE);
            java.util.List<android.content.ComponentName> as = dpm == null ? null : dpm.getActiveAdmins();
            String[] suf = new String[]{".dhizuku_server.provider", ".server.provider", ".dhizuku.provider"};
            if (as != null) {
                for (int i = 0; i < as.size(); i++) {
                    String pk = as.get(i).getPackageName();
                    for (int j = 0; j < suf.length; j++) {
                        String a = pk + suf[j];
                        if (!out.contains(a)) {
                            out.add(a);
                        }
                    }
                }
            }
            String ow = Priv.owner(c);
            if (ow != null && ow.length() > 0) {
                String pk = ow.indexOf('/') > 0 ? ow.substring(0, ow.indexOf('/')) : ow;
                for (int j = 0; j < suf.length; j++) {
                    String a = pk + suf[j];
                    if (!out.contains(a)) {
                        out.add(a);
                    }
                }
            }
        } catch (Throwable t) {
        }
        String[] fixed = new String[]{"com.hamondev.shevery.dhizuku_server.provider",
                "com.rosan.dhizuku.server.provider", "com.rosan.dhizuku.dhizuku_server.provider"};
        for (int i = 0; i < fixed.length; i++) {
            if (!out.contains(fixed[i])) {
                out.add(fixed[i]);
            }
        }
        return out.toArray(new String[0]);
    }

    static IBinder call(final Context c, final String auth, final String method) {
        final Bundle in = new Bundle();
        in.putBinder("dhizuku_binder", new android.os.Binder());
        in.putInt("uid", android.os.Process.myUid());
        final Bundle[] oh = new Bundle[1];
        final Throwable[] eh = new Throwable[1];
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    oh[0] = c.getContentResolver().call(android.net.Uri.parse("content://" + auth), method, null, in);
                } catch (Throwable e) {
                    eh[0] = e;
                }
            }
        }, "tyxy-dzcall");
        t.setDaemon(true);
        t.start();
        try {
            t.join(1500L);
        } catch (Throwable e) {
        }
        if (t.isAlive()) {
            ERR = auth + "/" + method + " 1500ms 没响应";
            return null;
        }
        if (eh[0] != null) {
            ERR = auth + "/" + method + " " + eh[0].getClass().getSimpleName()
                    + (eh[0].getMessage() == null ? "" : ":" + eh[0].getMessage());
            return null;
        }
        try {
            return pick(oh[0]);
        } catch (Throwable t2) {
            ERR = auth + "/" + method + " " + t2.getClass().getSimpleName();
            return null;
        }
    }

    static IBinder pick(Bundle out) {
        try {
            if (out == null) {
                return null;
            }
            out.setClassLoader(DzDirect.class.getClassLoader());
            IBinder b = null;
            try {
                b = out.getBinder("dhizuku_binder");
            } catch (Throwable t) {
            }
            if (b != null) {
                return b;
            }
            java.util.Set<String> ks = out.keySet();
            if (ks != null) {
                java.util.Iterator<String> it = ks.iterator();
                while (it.hasNext()) {
                    String k = it.next();
                    try {
                        IBinder b2 = out.getBinder(k);
                        if (b2 != null) {
                            return b2;
                        }
                    } catch (Throwable t) {
                    }
                }
            }
        } catch (Throwable t) {
        }
        return null;
    }

    public static synchronized boolean connect(Context c) {
        if (SVC != null) {
            if (alive()) {
                return true;
            }
            SVC = null;
            VIA = "";
            ERR = "连接已断开";
        }
        if (c == null) {
            return false;
        }
        if (System.currentTimeMillis() - failAt < 6000L) {
            return false;
        }
        long T0 = System.currentTimeMillis();
        String[] au = candidates(c);
        String[] ms = new String[]{"client", "getBinder"};
        int tries = 0;
        String last = "";
        for (int i = 0; i < au.length; i++) {
            for (int j = 0; j < ms.length; j++) {
                if (System.currentTimeMillis() - T0 > 6000L) {
                    last = last.length() > 0 ? last : "候选太多，6 秒内没试完";
                    break;
                }
                tries++;
                IBinder b = call(c, au[i], ms[j]);
                if (b == null) {
                    if (ERR.length() > 0) {
                        last = ERR;
                    }
                    continue;
                }
                IDhizuku s = IDhizuku.Stub.asInterface(b);
                boolean live = false;
                try {
                    s.getVersionCode();
                    live = true;
                } catch (SecurityException se) {
                    live = true;
                } catch (Throwable t) {
                    last = au[i] + " 拿到 binder 但调不通：" + t.getClass().getSimpleName();
                }
                if (live) {
                    SVC = s;
                    AUTH = au[i];
                    VIA = au[i] + "/" + ms[j];
                    ERR = "";
                    Agent.log("Dhizuku 直连成功：" + VIA);
                    return true;
                }
            }
        }
        ERR = "试了 " + tries + " 个地址都不通" + (last.length() > 0 ? "，最后：" + last : "");
        failAt = System.currentTimeMillis();
        return false;
    }

    public static java.lang.Process process(String cmd) throws Exception {
        if (SVC == null) {
            throw new IllegalStateException("Dhizuku 直连没连上：" + ERR);
        }
        IDhizukuRemoteProcess r = SVC.remoteProcess(new String[]{"/system/bin/sh", "-c", cmd},
                new String[]{"PATH=/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin",
                        "HOME=/", "TMPDIR=/data/local/tmp", "ANDROID_DATA=/data", "ANDROID_ROOT=/system",
                        "LANG=en_US.UTF-8"}, "/");
        if (r == null) {
            throw new IllegalStateException("Dhizuku 直连返回空进程");
        }
        return new P(r);
    }

    static final class P extends java.lang.Process {
        final IDhizukuRemoteProcess r;

        P(IDhizukuRemoteProcess x) {
            r = x;
        }

        public java.io.OutputStream getOutputStream() {
            try {
                return new android.os.ParcelFileDescriptor.AutoCloseOutputStream(r.getOutputStream());
            } catch (Throwable t) {
                return new java.io.ByteArrayOutputStream();
            }
        }

        public java.io.InputStream getInputStream() {
            try {
                return new android.os.ParcelFileDescriptor.AutoCloseInputStream(r.getInputStream());
            } catch (Throwable t) {
                return new java.io.ByteArrayInputStream(new byte[0]);
            }
        }

        public java.io.InputStream getErrorStream() {
            try {
                return new android.os.ParcelFileDescriptor.AutoCloseInputStream(r.getErrorStream());
            } catch (Throwable t) {
                return new java.io.ByteArrayInputStream(new byte[0]);
            }
        }

        public int waitFor() {
            try {
                r.waitForTimeout(600000L, null);
            } catch (Throwable t) {
            }
            try {
                return r.exitValue();
            } catch (Throwable t) {
                return -1;
            }
        }

        public boolean waitFor(long t, java.util.concurrent.TimeUnit u) {
            try {
                return r.waitForTimeout(u.toMillis(t), null);
            } catch (Throwable e) {
                return false;
            }
        }

        public int exitValue() {
            try {
                return r.exitValue();
            } catch (Throwable t) {
                throw new IllegalThreadStateException();
            }
        }

        public void destroy() {
            try {
                r.destroy();
            } catch (Throwable t) {
            }
        }
    }
}
