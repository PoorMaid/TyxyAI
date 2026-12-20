package com.tyxy.agent;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;

public class Care {

    public static final String SITE = "https://www.baobeihuijia.com/";
    public static final String HOTLINE = "110";

    public static final String TITLE = "宝贝回家 · 让爱回家";

    public static final String[] LINES = new String[]{
            "孩子失踪不用等 24 小时，立刻打 110。报警越早，找回越快。",
            "公安部「团圆」系统由打拐民警统一发布信息，按失踪时长把寻人信息推送到失踪地 100～500 公里范围内的人群。",
            "截至 2026 年 5 月，「团圆」系统累计发布 5213 条儿童失踪信息，找回 5137 名，找回率 98.5%。",
            "宝贝回家志愿者协会：0435-3338090（工作日）、13039194000（节假日），全国接待 QQ 群 1840533。",
            "看到疑似走失儿童，请拍照记录位置并拨打 110，不要私自带走或围观拍摄。"
    };

    public static boolean on(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("care", true);
    }

    public static void setOn(Context c, boolean v) {
        c.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putBoolean("care", v).apply();
    }

    public static boolean splashOn(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("splash", true);
    }

    public static void setSplash(Context c, boolean v) {
        c.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putBoolean("splash", v).apply();
    }

    public static boolean noticeDone(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE).getBoolean("notice", false);
    }

    public static void setNoticeDone(Context c, boolean v) {
        c.getSharedPreferences("cfg", Context.MODE_PRIVATE).edit().putBoolean("notice", v).apply();
    }

    public static void openSite(Context c) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(SITE));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + HOTLINE));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Throwable t2) {
            }
        }
    }

    public static String brief() {
        return "孩子失踪不用等 24 小时，立刻拨 110。\n公安部「团圆」系统十年来发布 5213 条信息，找回 5137 名，找回率 98.5%。";
    }
}
