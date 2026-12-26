package com.tyxy.agent;

import com.tyxy.agent.core.Pool;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class CronReceiver extends BroadcastReceiver {

    static final String CH = "tyxy-cron";

    public void onReceive(Context c, Intent i) {
        if (i == null) {
            return;
        }
        String act = i.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(act) || "android.intent.action.QUICKBOOT_POWERON".equals(act)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(act)) {
            try {
                Cron.rearmAll(c);
            } catch (Throwable t) {
            }
            return;
        }
        long id = i.getLongExtra("id", 0);
        String text = i.getStringExtra("text");
        Cron.Item it = null;
        try {
            it = Cron.find(c, id);
        } catch (Throwable t) {
        }
        if (it == null) {
            return;
        }
        if (it.text != null && it.text.trim().length() > 0) {
            text = it.text;
        }
        boolean onlyNotify = it.notifyOnly;
        int code = it.code;
        try {
            Cron.onFired(c, id);
        } catch (Throwable t) {
        }
        if (text == null || text.trim().length() == 0) {
            return;
        }
        if (onlyNotify) {
            notify(c, id, code, text, true);
            return;
        }
        String tt = text.trim();
        if (tt.startsWith("sh:")) {
            final Context fc = c.getApplicationContext();
            final String cmd = tt.substring(3).trim();
            final long fid = id;
            final int fcode = code;
            if (cmd.length() == 0) {
                return;
            }
            final PendingResult pres = goAsync();
            Pool.bg(new Runnable() {
                public void run() {
                    String o = "";
                    try {
                        Exec.R r = Exec.run(cmd, 60, "");
                        o = r.out == null ? "" : r.out.trim();
                        if (o.length() > 600) {
                            o = o.substring(0, 600) + "…";
                        }
                        if (r.code != 0) {
                            o = "exit=" + r.code + " " + o;
                        }
                        try {
                            Hist.add(fc, "cron", "定时命令：" + cmd + "\n" + o, null, "");
                        } catch (Throwable t) {
                        }
                        CronReceiver.notify(fc, fid, fcode, "定时命令跑完：" + (o.length() == 0 ? "没输出" : o), false);
                    } catch (Throwable t) {
                        o = "出错：" + t;
                    } finally {
                        try {
                            pres.finish();
                        } catch (Throwable t) {
                        }
                    }
                }
            });
            return;
        }
        if (tt.startsWith("wf:")) {
            String nm = tt.substring(3).trim();
            if (nm.length() == 0) {
                return;
            }
            try {
                if (Agent.UI != null && Agent.UI.fg) {
                    Agent.UI.cronFire("跑工作流「" + nm + "」：<wf do=\"run\" name=\"" + nm + "\"/>，跑完一句话把结果告诉我");
                    return;
                }
            } catch (Throwable t) {
            }
            notify(c, id, code, "工作流「" + nm + "」到点了，但 App 不在前台。打开 App 后跑一次 <wf do=\"run\" name=\"" + nm + "\"/>", false);
            return;
        }
        try {
            Hist.add(c, "cron", "定时：" + text, null, "");
        } catch (Throwable t) {
        }
        try {
            if (Agent.UI != null && Agent.UI.fg) {
                Agent.UI.cronFire(text);
                return;
            }
        } catch (Throwable t) {
        }
        notify(c, id, code, text, false);
    }

    static void notify(Context c, long id, int code, String text, boolean plain) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, "定时任务", NotificationManager.IMPORTANCE_HIGH);
                ch.setShowBadge(true);
                nm.createNotificationChannel(ch);
            }
            Intent m = new Intent(c, MainActivity.class);
            m.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            m.putExtra("cronText", text);
            m.putExtra("cronId", id);
            PendingIntent pi = PendingIntent.getActivity(c, code, m,
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(plain ? "提醒" : "定时任务到点了")
                    .setContentText(plain ? Cron.brief(text) : (Cron.brief(text) + "　（点开就发）"))
                    .setAutoCancel(true)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(pi);
            nm.notify(100 + Math.abs(code) % 900, b.build());
        } catch (Throwable t) {
        }
    }
}