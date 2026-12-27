package com.tyxy.agent;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class Sys {

    static Context ctx() {
        return Agent.UI;
    }

    static String size(long b) {
        if (b >= 1073741824L) {
            return (b / 1073741824L) + "." + ((b % 1073741824L) * 10 / 1073741824L) + "G";
        }
        if (b >= 1048576L) {
            return (b / 1048576L) + "M";
        }
        if (b >= 1024L) {
            return (b / 1024L) + "K";
        }
        return b + "B";
    }

    public static String apps(String q) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        String key = q == null ? "" : q.trim().toLowerCase(java.util.Locale.US);
        PackageManager pm = c.getPackageManager();
        long t0 = SystemClock.elapsedRealtime();
        List<ApplicationInfo> all;
        try {
            all = pm.getInstalledApplications(0);
        } catch (Throwable t) {
            return "error: 读不到应用列表 " + t;
        }
        ArrayList<String> rows = new ArrayList<String>();
        for (int i = 0; i < all.size(); i++) {
            if (SystemClock.elapsedRealtime() - t0 > 6000L) {
                rows.add("…（应用太多，只列到这里）");
                break;
            }
            ApplicationInfo ai = all.get(i);
            String label;
            try {
                label = String.valueOf(pm.getApplicationLabel(ai));
            } catch (Throwable t) {
                label = ai.packageName;
            }
            String pkg = ai.packageName;
            if (key.length() > 0 && label.toLowerCase(java.util.Locale.US).indexOf(key) < 0 && pkg.toLowerCase(java.util.Locale.US).indexOf(key) < 0) {
                continue;
            }
            boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            rows.add(label + " | " + pkg + (sys ? " | 系统" : "") + (ai.enabled ? "" : " | 已停用"));
            if (rows.size() >= 80) {
                rows.add("…（还有更多，加 q=\"关键词\" 缩小范围）");
                break;
            }
        }
        if (rows.size() == 0) {
            return "没找到匹配 \"" + q + "\" 的应用";
        }
        String tail = "";
        if (rows.size() > 0 && rows.get(rows.size() - 1).startsWith("…")) {
            tail = rows.remove(rows.size() - 1);
        }
        Collections.sort(rows, new Comparator<String>() {
            public int compare(String a, String b) {
                return a.compareToIgnoreCase(b);
            }
        });
        if (tail.length() > 0) {
            rows.add(tail);
        }
        StringBuilder b = new StringBuilder();
        b.append("共 ").append(rows.size()).append(" 条，格式 名称 | 包名 ：\n");
        for (int i = 0; i < rows.size(); i++) {
            b.append("- ").append(rows.get(i)).append("\n");
        }
        b.append("打开用 <open pkg=\"包名\"/>");
        return b.toString();
    }

    static android.speech.tts.TextToSpeech tts;
    static boolean ttsReady;
    static String ttsPending = "";

    public static String say(final String text) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        final String t = text == null ? "" : text.trim();
        if (t.length() == 0) {
            return "error: 没有说话内容";
        }
        if (t.length() > 4000) {
            return "error: 一次最多读 4000 字，分几次";
        }
        if (tts == null) {
            final Context app = c.getApplicationContext();
            tts = new android.speech.tts.TextToSpeech(app, new android.speech.tts.TextToSpeech.OnInitListener() {
                public void onInit(int st) {
                    if (st == android.speech.tts.TextToSpeech.SUCCESS && tts != null) {
                        ttsReady = true;
                        try {
                            tts.setLanguage(java.util.Locale.CHINA);
                            tts.setSpeechRate(1.0f);
                        } catch (Throwable x) {
                        }
                        if (ttsPending.length() > 0) {
                            String p = ttsPending;
                            ttsPending = "";
                            try {
                                tts.speak(p, android.speech.tts.TextToSpeech.QUEUE_ADD, null, "tyxy");
                            } catch (Throwable x) {
                            }
                        }
                    }
                }
            });
        }
        if (!ttsReady) {
            ttsPending = t;
            return "语音引擎还在准备，这条排队了，一会儿会读出来";
        }
        try {
            tts.speak(t, android.speech.tts.TextToSpeech.QUEUE_ADD, null, "tyxy");
        } catch (Throwable t2) {
            return "error: 朗读失败 " + t2;
        }
        return "已朗读 " + t.length() + " 字";
    }

    public static String shutup() {
        if (tts != null) {
            try {
                tts.stop();
                return "已停止朗读";
            } catch (Throwable t) {
            }
        }
        return "现在没在朗读";
    }

    public static void release() {
        if (tts != null) {
            try { tts.stop(); } catch (Throwable t) { }
            try { tts.shutdown(); } catch (Throwable t) { }
            tts = null;
            ttsReady = false;
            ttsPending = "";
        }
    }

    public static String appinfo(String pkg) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        String p = pkg == null ? "" : pkg.trim();
        if (p.length() == 0) {
            return "error: 要 pkg=\"包名\"，不知道包名先用 <apps q=\"关键词\"/>";
        }
        try {
            PackageManager pm = c.getPackageManager();
            android.content.pm.PackageInfo pi = pm.getPackageInfo(p, 0);
            ApplicationInfo ai = pi.applicationInfo;
            StringBuilder b = new StringBuilder();
            b.append("包名 ").append(p).append("\n");
            b.append("版本 ").append(pi.versionName).append("（code ").append(pi.versionCode).append("）\n");
            try {
                b.append("名称 ").append(String.valueOf(pm.getApplicationLabel(ai))).append("\n");
            } catch (Throwable t) {
            }
            b.append("安装于 ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    .format(new java.util.Date(pi.firstInstallTime))).append("\n");
            b.append("更新于 ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    .format(new java.util.Date(pi.lastUpdateTime))).append("\n");
            b.append("大小 ").append(size(new File(ai.sourceDir).length())).append("\n");
            b.append("系统应用 ").append((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 ? "是" : "否").append("\n");
            b.append("已启用 ").append(ai.enabled ? "是" : "否").append("\n");
            b.append("可调试 ").append((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 ? "是" : "否").append("\n");
            b.append("apk ").append(ai.sourceDir == null ? "?" : ai.sourceDir).append("\n");
            if (ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0) {
                b.append("分片 ").append(ai.splitSourceDirs.length).append(" 个（提取要连分片一起，pm path 会给全）\n");
            }
            boolean entry = false;
            try {
                entry = pm.getLaunchIntentForPackage(p) != null;
            } catch (Throwable t) {
            }
            b.append("入口 ").append(entry ? "有" : "无（后台服务或插件类）").append("\n");
            String[] perms = null;
            try {
                perms = pm.getPackageInfo(p, PackageManager.GET_PERMISSIONS).requestedPermissions;
            } catch (Throwable t) {
            }
            b.append("申请的权限 ").append(perms == null ? 0 : perms.length).append(" 个");
            if (perms != null && perms.length > 0) {
                b.append("：\n");
                for (int i = 0; i < perms.length && i < 30; i++) {
                    b.append("- ").append(perms[i]).append("\n");
                }
            }
            return b.toString();
        } catch (Throwable t) {
            return "error: 查不到这个包（没装或包名不对）" + t;
        }
    }

    public static String intent(String uri) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        String u = uri == null ? "" : uri.trim();
        if (u.length() == 0) {
            return "error: 要 uri=\"...\"";
        }
        try {
            android.content.Intent it;
            if (u.startsWith("intent:")) {
                it = android.content.Intent.parseUri(u, android.content.Intent.URI_INTENT_SCHEME);
            } else {
                it = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u));
            }
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return "已发出：" + u;
        } catch (Throwable t) {
            return "error: 没有应用接这个链接，或者写法不对（" + t.getClass().getSimpleName() + "）";
        }
    }

    public static String battery(android.content.Context c) {
        try {
            android.os.BatteryManager bm = (android.os.BatteryManager) c.getSystemService(android.content.Context.BATTERY_SERVICE);
            int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            android.content.Intent it = c.registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            int st = it == null ? -1 : it.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
            boolean chg = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL;
            StringBuilder b = new StringBuilder();
            b.append("电量 ").append(pct).append("%，").append(chg ? "正在充电" : "没在充电");
            if (pct >= 0 && pct < 20 && !chg) {
                b.append("；电量偏低，长时间任务建议先充电，不然可能被系统限流或直接关机");
            }
            return b.toString();
        } catch (Throwable t) {
            return "读不到电量：" + t;
        }
    }

    public static String net(android.content.Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) {
                return "现在没有可用网络（离线）。发消息、连 MCP 都会失败，先连网";
            }
            String type = ni.getType() == android.net.ConnectivityManager.TYPE_WIFI ? "WiFi" : "移动数据";
            StringBuilder b = new StringBuilder();
            b.append("在线，走").append(type);
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                b.append("，计费网络：").append(cm.isActiveNetworkMetered() ? "是（流量，注意别下大文件）" : "否");
            }
            return b.toString();
        } catch (Throwable t) {
            return "读不到网络状态：" + t;
        }
    }

    public static String info() {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        StringBuilder b = new StringBuilder();
        b.append("现在 ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm EEEE", java.util.Locale.CHINA)
                .format(new java.util.Date())).append("\n");
        b.append("机型 ").append(Build.BRAND).append(" ").append(Build.MODEL).append("\n");
        b.append("系统 Android ").append(Build.VERSION.RELEASE).append("（API ").append(Build.VERSION.SDK_INT).append("）\n");
        b.append("CPU ").append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?").append("\n");
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            b.append("屏幕 ").append(dm.widthPixels).append("×").append(dm.heightPixels).append(" @").append(dm.densityDpi).append("dpi\n");
        } catch (Throwable t) {
        }
        try {
            Intent bat = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int lv = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int st = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int pct = (lv > 0 && sc > 0) ? lv * 100 / sc : -1;
                b.append("电量 ").append(pct).append("%");
                b.append(st == BatteryManager.BATTERY_STATUS_CHARGING ? "（充电中）" : (st == BatteryManager.BATTERY_STATUS_FULL ? "（已充满）" : ""));
                b.append("\n");
            }
        } catch (Throwable t) {
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            b.append("网络 ").append(ni == null || !ni.isConnected() ? "没联网" : ni.getTypeName() + " 已连").append("\n");
        } catch (Throwable t) {
        }
        try {
            StatFs sf = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long free = sf.getAvailableBlocksLong() * sf.getBlockSizeLong();
            long total = sf.getBlockCountLong() * sf.getBlockSizeLong();
            b.append("存储 可用 ").append(size(free)).append(" / 共 ").append(size(total)).append("\n");
        } catch (Throwable t) {
            try {
                StatFs sf = new StatFs(Environment.getDataDirectory().getAbsolutePath());
                long free = (long) sf.getAvailableBlocks() * sf.getBlockSize();
                long total = (long) sf.getBlockCount() * sf.getBlockSize();
                b.append("存储 可用 ").append(size(free)).append(" / 共 ").append(size(total)).append("\n");
            } catch (Throwable t2) {
            }
        }
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            if (am != null) {
                am.getMemoryInfo(mi);
                b.append("内存 可用 ").append(size(mi.availMem)).append(" / 共 ").append(size(mi.totalMem)).append("\n");
            }
        } catch (Throwable t) {
        }
        try {
            AudioManager au = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (au != null) {
                b.append("媒体音量 ").append(au.getStreamVolume(AudioManager.STREAM_MUSIC)).append("/").append(au.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).append("\n");
            }
        } catch (Throwable t) {
        }
        b.append("本应用 targetSdk 29，minSdk 23");
        return b.toString();
    }

    public static String find(String path, String name, int max, int depth) {
        if (path == null || path.length() == 0) {
            path = "/sdcard";
        }
        File root = new File(path);
        if (!root.exists()) {
            return "error: 目录不存在 " + path;
        }
        String key = name == null ? "" : name.trim().toLowerCase(java.util.Locale.US);
        int cap = max <= 0 ? 40 : Math.min(max, 200);
        int dep = depth <= 0 ? 6 : Math.min(depth, 12);
        ArrayList<String> hits = new ArrayList<String>();
        walk(root, key, cap, dep, 0, hits);
        if (hits.size() == 0) {
            return "在 " + path + " 下（最深 " + dep + " 层）没找到 " + (key.length() > 0 ? "\"" + name + "\"" : "任何文件");
        }
        StringBuilder b = new StringBuilder();
        b.append("找到 ").append(hits.size()).append(" 个：\n");
        for (int i = 0; i < hits.size(); i++) {
            b.append("- ").append(hits.get(i)).append("\n");
        }
        return b.toString();
    }

    static void walk(File dir, String key, int cap, int depth, int lv, ArrayList<String> hits) {
        if (lv > depth || hits.size() >= cap) {
            return;
        }
        File[] list;
        try {
            list = dir.listFiles();
        } catch (Throwable t) {
            return;
        }
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.length; i++) {
            if (hits.size() >= cap) {
                return;
            }
            File f = list[i];
            String nm = f.getName();
            if (nm.startsWith(".")) {
                continue;
            }
            boolean hit = key.length() == 0 || nm.toLowerCase(java.util.Locale.US).indexOf(key) >= 0;
            if (hit) {
                hits.add(f.getAbsolutePath() + (f.isDirectory() ? "/" : "  " + size(f.length())));
            }
            if (f.isDirectory()) {
                walk(f, key, cap, depth, lv + 1, hits);
            }
        }
    }

    public static String alarm(int hour, int minute, String label) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return "error: 时间不对，hour 0-23，min 0-59";
        }
        try {
            android.content.Intent i = new android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
            i.putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour);
            i.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute);
            i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label == null || label.length() == 0 ? "蜥蜴 AI" : label);
            i.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            String hh = hour < 10 ? "0" + hour : String.valueOf(hour);
            String mm = minute < 10 ? "0" + minute : String.valueOf(minute);
            return "已发出闹钟请求 " + hh + ":" + mm + "（系统会弹确认，点了才生效）";
        } catch (Throwable t) {
            return "error: 这台机器没有闹钟应用 " + t.getClass().getSimpleName();
        }
    }

    public static String mail(String to, String cc, String subject, String body) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        String t = to == null ? "" : to.trim();
        if (t.length() == 0) {
            return "error: 要收件人 to=\"邮箱\"";
        }
        try {
            StringBuilder sb = new StringBuilder("mailto:").append(t);
            boolean first = true;
            if (subject != null && subject.trim().length() > 0) {
                sb.append(first ? "?" : "&").append("subject=").append(java.net.URLEncoder.encode(subject.trim(), "UTF-8"));
                first = false;
            }
            if (cc != null && cc.trim().length() > 0) {
                sb.append(first ? "?" : "&").append("cc=").append(java.net.URLEncoder.encode(cc.trim(), "UTF-8"));
                first = false;
            }
            if (body != null && body.trim().length() > 0) {
                sb.append(first ? "?" : "&").append("body=").append(java.net.URLEncoder.encode(body.trim(), "UTF-8"));
                first = false;
            }
            Intent it = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse(sb.toString()));
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return "已调起邮件应用给 " + t + "（主题/正文已填好，确认后发出；本机没装邮件客户端会报错）";
        } catch (Throwable e) {
            return "error: 调不起邮件应用 " + e.getClass().getSimpleName() + "，可能没装邮件客户端或地址写法不对";
        }
    }

    public static String sms(String to, String body) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        String t = to == null ? "" : to.trim();
        if (t.length() == 0) {
            return "error: 要收件人 to=\"手机号\"";
        }
        try {
            Intent it = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + t));
            if (body != null && body.trim().length() > 0) {
                it.putExtra("sms_body", body.trim());
            }
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(it);
            return "已调起短信应用给 " + t + "（正文已填好，确认后发出）";
        } catch (Throwable e) {
            return "error: 调不起短信应用 " + e.getClass().getSimpleName();
        }
    }

    public static String vol(String set) {
        Context c = ctx();
        if (c == null) {
            return "error: 没有上下文";
        }
        AudioManager au = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        if (au == null) {
            return "error: 拿不到音频服务";
        }
        String s = set == null ? "" : set.trim();
        int max = au.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (s.length() == 0) {
            return "媒体音量 " + au.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + max;
        }
        int want;
        if (s.equals("up")) {
            want = Math.min(max, au.getStreamVolume(AudioManager.STREAM_MUSIC) + 1);
        } else if (s.equals("down")) {
            want = Math.max(0, au.getStreamVolume(AudioManager.STREAM_MUSIC) - 1);
        } else if (s.equals("max")) {
            want = max;
        } else if (s.equals("mute") || s.equals("0")) {
            want = 0;
        } else {
            int pct;
            try {
                pct = Integer.parseInt(s.replace("%", ""));
            } catch (Throwable t) {
                return "error: 音量要 0-100 的百分比，或者 up/down/max/mute";
            }
            if (pct < 0) {
                pct = 0;
            }
            if (pct > 100) {
                pct = 100;
            }
            want = Math.round(max * pct / 100f);
        }
        try {
            au.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0);
        } catch (Throwable t) {
            return "error: 改不了音量 " + t;
        }
        return "媒体音量已设为 " + au.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + max;
    }

    public static String loc(Context c) {
        try {
            android.location.LocationManager lm = (android.location.LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                return "这台机器没有定位服务";
            }
            android.location.Location best = null;
            java.util.List<String> ps = lm.getProviders(true);
            for (int i = 0; i < ps.size(); i++) {
                android.location.Location l = lm.getLastKnownLocation(ps.get(i));
                if (l != null && (best == null || l.getTime() > best.getTime())) {
                    best = l;
                }
            }
            if (best == null) {
                return "还没有定位记录：先打开系统定位、用地图随便定一次位，再来问";
            }
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US);
            return "纬度 " + best.getLatitude() + "，经度 " + best.getLongitude()
                    + "（精度约 " + (int) best.getAccuracy() + " 米，记录时间 " + f.format(new java.util.Date(best.getTime())) + "）";
        } catch (SecurityException e) {
            return "没有位置权限：去系统设置给「蜥蜴 AI」开位置权限（粗略定位就够）";
        } catch (Throwable t) {
            return "取位置失败：" + t;
        }
    }

    public static String torch(boolean on) {
        try {
            android.content.Context c = Agent.UI;
            if (c == null) {
                return "error: 没有上下文";
            }
            android.hardware.camera2.CameraManager cm = (android.hardware.camera2.CameraManager)
                    c.getSystemService(android.content.Context.CAMERA_SERVICE);
            if (cm == null) {
                return "error: 这台机器没有相机服务";
            }
            String[] ids = cm.getCameraIdList();
            String pick = null;
            for (int i = 0; i < ids.length; i++) {
                android.hardware.camera2.CameraCharacteristics ch = cm.getCameraCharacteristics(ids[i]);
                Boolean flash = ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                Integer lens = ch.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);
                if (flash != null && flash.booleanValue()
                        && (lens == null || lens.intValue() == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK)) {
                    pick = ids[i];
                    break;
                }
            }
            if (pick == null) {
                for (int i = 0; i < ids.length; i++) {
                    android.hardware.camera2.CameraCharacteristics ch = cm.getCameraCharacteristics(ids[i]);
                    Boolean flash = ch.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (flash != null && flash.booleanValue()) {
                        pick = ids[i];
                        break;
                    }
                }
            }
            if (pick == null) {
                return "error: 这台机器没有闪光灯";
            }
            cm.setTorchMode(pick, on);
            return on ? "手电筒已开" : "手电筒已关";
        } catch (Throwable t) {
            return "error: 手电筒没切成（可能正被相机占用）" + t;
        }
    }

    public static String notify(String title, String text) {
        try {
            android.content.Context c = Agent.UI;
            if (c == null) {
                return "error: 没有上下文";
            }
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    c.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return "error: 拿不到通知服务";
            }
            String CH = "tyxy-chat";
            android.app.Notification.Builder b;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                if (nm.getNotificationChannel(CH) == null) {
                    nm.createNotificationChannel(new android.app.NotificationChannel(CH, "AI 回复",
                            android.app.NotificationManager.IMPORTANCE_DEFAULT));
                }
                b = new android.app.Notification.Builder(c, CH);
            } else {
                b = new android.app.Notification.Builder(c);
            }
            int icon = c.getResources().getIdentifier("ic_launcher", "mipmap", c.getPackageName());
            if (icon == 0) {
                icon = c.getResources().getIdentifier("ic_dialog_info", "drawable", "android");
            }
            String ti = title == null || title.trim().length() == 0 ? "蜥蜴 AI" : title.trim();
            String tx = text == null ? "" : text.trim();
            if (tx.length() > 300) {
                tx = tx.substring(0, 300) + "…";
            }
            b.setSmallIcon(icon).setContentTitle(ti).setContentText(tx)
                    .setStyle(new android.app.Notification.BigTextStyle().bigText(tx))
                    .setAutoCancel(true);
            nm.notify((int) (System.currentTimeMillis() % 100000) + 11, b.build());
            return "已发通知：" + ti;
        } catch (Throwable t) {
            return "error: 通知发不出去（可能没给通知权限）" + t;
        }
    }

    public static String settingsPage(String what) {
        try {
            android.content.Context c = Agent.UI;
            if (c == null) {
                return "error: 没有上下文";
            }
            String k = what == null ? "" : what.trim().toLowerCase(java.util.Locale.US);
            android.content.Intent i;
            String label;
            if (k.equals("accessibility") || k.equals("\u65e0\u969c\u788d")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
                label = "无障碍设置";
            } else if (k.equals("battery") || k.equals("\u7535\u6c60")) {
                i = new android.content.Intent("android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
                        android.net.Uri.parse("package:" + c.getPackageName()));
                label = "电池优化白名单";
            } else if (k.equals("storage") || k.equals("files") || k.equals("\u6587\u4ef6")) {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    i = new android.content.Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                            android.net.Uri.parse("package:" + c.getPackageName()));
                } else {
                    i = new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + c.getPackageName()));
                }
                label = "所有文件访问";
            } else if (k.equals("app") || k.equals("\u5e94\u7528")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + c.getPackageName()));
                label = "应用详情";
            } else if (k.equals("notification") || k.equals("\u901a\u77e5")) {
                i = new android.content.Intent("android.settings.APP_NOTIFICATION_SETTINGS");
                i.putExtra("android.provider.extra.APP_PACKAGE", c.getPackageName());
                i.putExtra("app_package", c.getPackageName());
                i.putExtra("app_uid", c.getApplicationInfo().uid);
                label = "通知设置";
            } else if (k.equals("wifi")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_WIFI_SETTINGS);
                label = "WLAN 设置";
            } else if (k.equals("overlay") || k.equals("\u60ac\u6d6e")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:" + c.getPackageName()));
                label = "悬浮窗权限";
            } else if (k.equals("usage") || k.equals("\u4f7f\u7528\u60c5\u51b5")) {
                i = new android.content.Intent("android.settings.USAGE_ACCESS_SETTINGS");
                label = "使用情况访问";
            } else if (k.equals("write") || k.equals("\u5199\u5165")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        android.net.Uri.parse("package:" + c.getPackageName()));
                label = "修改系统设置";
            } else if (k.equals("dev") || k.equals("developer")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
                label = "开发者选项";
            } else if (k.equals("home")) {
                i = new android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS);
                label = "默认桌面";
            } else {
                i = new android.content.Intent(android.provider.Settings.ACTION_SETTINGS);
                label = "系统设置";
            }
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return "已打开" + label + "页面";
        } catch (Throwable t) {
            return "error: 打不开这个设置页，让用户自己到系统设置里找：" + t;
        }
    }
}
