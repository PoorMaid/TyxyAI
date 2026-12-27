package com.tyxy.agent;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

public class Keep {

    public static boolean battOk(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null || Build.VERSION.SDK_INT < 23) {
                return true;
            }
            return pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean notifOk(Context c) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return false;
            }
            if (!nm.areNotificationsEnabled()) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = nm.getNotificationChannel(KeepService.CH);
                if (ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return true;
        }
    }

    static String rom() {
        String b = (Build.BRAND + " " + Build.MANUFACTURER).toLowerCase(java.util.Locale.US);
        if (b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")) {
            return "小米";
        }
        if (b.contains("huawei") || b.contains("honor")) {
            return "华为";
        }
        if (b.contains("oppo") || b.contains("realme") || b.contains("oneplus")) {
            return "OPPO";
        }
        if (b.contains("vivo") || b.contains("iqoo")) {
            return "vivo";
        }
        if (b.contains("meizu")) {
            return "魅族";
        }
        if (b.contains("samsung")) {
            return "三星";
        }
        if (b.contains("nubia") || b.contains("zte")) {
            return "努比亚";
        }
        if (b.contains("lenovo") || b.contains("motorola")) {
            return "联想";
        }
        return "通用";
    }

    static final String[][] STARTUP = {
            {"小米", "com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
            {"小米", "com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"},
            {"华为", "com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
            {"华为", "com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"},
            {"OPPO", "com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
            {"OPPO", "com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
            {"OPPO", "com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
            {"vivo", "com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
            {"vivo", "com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
            {"魅族", "com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"},
            {"三星", "com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"},
            {"努比亚", "cn.nubia.security2", "cn.nubia.security2.activity.NubiaSecurityActivity"},
            {"联想", "com.lenovo.security", "com.lenovo.security.purebackground.PureBackgroundActivity"}
    };

    public static String autoStart(Context c) {
        String r = rom();
        boolean launched = false;
        StringBuilder tried = new StringBuilder();
        for (int i = 0; i < STARTUP.length; i++) {
            String[] s = STARTUP[i];
            Intent it = new Intent();
            it.setComponent(new ComponentName(s[1], s[2]));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                c.startActivity(it);
                launched = true;
                break;
            } catch (Throwable t) {
                tried.append(s[0]).append(' ');
            }
        }
        if (launched) {
            return "ok: 已打开自启动管理页（" + r + "）。把「蜥蜴 AI」的自启动、后台运行、锁屏后运行全部打开。";
        }
        try {
            Intent it = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            it.setData(Uri.parse("package:" + c.getPackageName()));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return "ok: 没找到本机自启动页（试过 " + tried.toString().trim() + "），已打开应用详情，请手动找「自启动 / 后台管理 / 省电策略」。";
        } catch (Throwable t) {
            return "error: 打不开设置页：" + t;
        }
    }

    public static String askBatt(Context c) {
        try {
            if (battOk(c)) {
                return "ok: 已经在电池优化白名单里，不用改";
            }
            if (Build.VERSION.SDK_INT >= 23) {
                Intent it = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                it.setData(Uri.parse("package:" + c.getPackageName()));
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(it);
                return "ok: 已弹系统框，选「允许」";
            }
            Intent it = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return "ok: 已打开电池优化列表，找到「蜥蜴 AI」改成「不优化」";
        } catch (Throwable t) {
            try {
                Intent it = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(it);
                return "ok: 系统框没弹出来，已打开电池优化列表，手动把「蜥蜴 AI」设成不优化";
            } catch (Throwable t2) {
                return "error: 打不开：" + t;
            }
        }
    }

    public static String report(Context c) {
        StringBuilder b = new StringBuilder();
        b.append(battOk(c) ? "电池优化：已放行（好）" : "电池优化：没放行（后台容易被杀）").append('\n');
        b.append(notifOk(c) ? "通知：正常" : "通知：被关了（后台回复和定时任务都收不到）").append('\n');
        b.append("机型：" ).append(Build.BRAND).append(' ').append(Build.MODEL).append("（").append(rom()).append("）").append('\n');
        b.append("后台被杀的表现：任务跑一半没声了、日志停住、回来发现代理已停。");
        return b.toString();
    }

    public static boolean allOk(Context c) {
        return battOk(c) && notifOk(c);
    }
}