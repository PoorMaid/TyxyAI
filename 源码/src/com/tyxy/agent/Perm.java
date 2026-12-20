package com.tyxy.agent;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;

public class Perm {

    static final int REQ = 1001;
    static final int REQ_AUDIO = 1002;

    public static boolean allFiles(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                return Environment.isExternalStorageManager();
            }
            return c.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void ask(Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                Intent i = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION");
                i.setData(Uri.parse("package:" + a.getPackageName()));
                try {
                    a.startActivity(i);
                    return;
                } catch (Throwable t) {
                }
                a.startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
            } else {
                a.requestPermissions(new String[]{
                        "android.permission.READ_EXTERNAL_STORAGE",
                        "android.permission.WRITE_EXTERNAL_STORAGE"}, REQ);
            }
        } catch (Throwable t) {
            Agent.log("打不开存储授权页面：" + t);
        }
    }

    public static boolean hasAudio(Context c) {
        try {
            return c.checkSelfPermission("android.permission.RECORD_AUDIO") == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void audio(Activity a) {
        try {
            a.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, REQ_AUDIO);
        } catch (Throwable t) {
            Agent.log("要麦克风权限没弹出来：" + t);
        }
    }

    public static String describe(Context c) {
        String s = allFiles(c) ? "存储=全部" : "存储=仅应用内";
        try {
            if (Screen.ready()) {
                s += " · 无障碍=开";
            } else {
                s += " · 无障碍=关";
            }
        } catch (Throwable t) {
        }
        s += " · 麦克风=" + (hasAudio(c) ? "有" : "没给");
        return s + " · root=" + (Exec.hasRoot() ? "有" : "无");
    }
}