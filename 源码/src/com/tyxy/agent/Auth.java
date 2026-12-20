package com.tyxy.agent;

import android.content.Context;
import android.content.pm.PackageInfo;

public class Auth {

    public static final String SHEVERY = "com.hamondev.shevery";
    public static final String SHIZUKU = "moe.shizuku.privileged.api";
    public static final String DHIZUKU = "com.rosan.dhizuku";
    public static final int REQ = 2003;

    static long lastWake;

    public static String installed(Context c, String pkg) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0);
            return "已装 v" + pi.versionName;
        } catch (Throwable t) {
            return "没装";
        }
    }

    public static String wakeBoth(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("Shizuku：").append(wake(c, SHIZUKU)).append('\n');
        sb.append("Dhizuku：").append(wake(c, DHIZUKU));
        return sb.toString();
    }

    public static String wake(Context c, String pkg) {
        if (c == null) {
            return "没有上下文";
        }
        lastWake = System.currentTimeMillis();
        if (DHIZUKU.equals(pkg)) {
            if (Priv.dzGranted()) {
                return "已经授权过了";
            }
            if (!Priv.dzInit(c)) {
                return "没连上：" + Priv.dzState(c);
            }
            Priv.dzRequest(c, 20, null);
            return "已发出授权请求，按它自己的界面点允许";
        }
        if (Priv.szGranted()) {
            return "已经授权过了，uid=" + Priv.szUid();
        }
        Priv.szPoke(c);
        if (!Priv.szPing()) {
            String who = Priv.szWho(c);
            return "服务没连上：先打开 " + (who.length() == 0 ? "Shizuku 或 Shevery" : who) + "，用 root 或 adb 把服务启动一次";
        }
        Priv.szRequest(c, 20, null);
        return "已发出授权请求，看系统弹框";
    }

    public static boolean needWake() {
        return System.currentTimeMillis() - lastWake > 60000L;
    }

    public static void autoWake(Context c) {
        if (c == null || !needWake()) {
            return;
        }
        lastWake = System.currentTimeMillis();
        try {
            Priv.szPoke(c);
            if (!Priv.szGranted() && Priv.szPing()) {
                Priv.szRequest(c, 20, null);
                Agent.log("授权：已自动发一次 Shizuku 授权请求");
            }
        } catch (Throwable t) {
        }
    }
}
