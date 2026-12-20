package com.tyxy.agent;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

public class KeepService extends Service {

    static final String CH = "tyxy";
    static KeepService I;
    PowerManager.WakeLock lock;

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, KeepService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Throwable t) {
            Agent.log("前台保活没起来：" + t);
        }
    }

    public static void stop(Context c) {
        try {
            c.stopService(new Intent(c, KeepService.class));
        } catch (Throwable t) {
        }
    }

    public static void progress(String s) {
        KeepService k = I;
        if (k == null || s == null || s.length() == 0) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) k.getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            Intent it = new Intent(k, MainActivity.class);
            it.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(k, 0, it,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(k, CH) : new Notification.Builder(k);
            String tx = s.length() > 60 ? s.substring(0, 60) + "…" : s;
            b.setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle("蜥蜴 AI 在跑")
                    .setContentText(tx)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(pi);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_send, "立即发",
                    PendingIntent.getBroadcast(k, 11, new Intent(ActBtn.SEND).setClass(k, ActBtn.class),
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
            Intent stop = new Intent(k, KeepService.class);
            stop.setAction("stop");
            PendingIntent sp = PendingIntent.getService(k, 1, stop,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_delete, "停止", sp).build());
            nm.notify(7, b.build());
        } catch (Throwable t) {
        }
    }

    public IBinder onBind(Intent i) {
        return null;
    }

    public int onStartCommand(Intent i, int f, int id) {
        I = this;
        if (i != null && "stop".equals(i.getAction())) {
            if (Agent.I != null) {
                Agent.I.stop("通知栏里点了停止");
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        if (Agent.I == null || !Agent.I.running) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, "代理解析中", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            Intent it = new Intent(this, MainActivity.class);
            it.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle("蜥蜴 AI在跑")
                    .setContentText("代理循环进行中，点开回到界面")
                    .setOngoing(true)
                    .setContentIntent(pi);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_send, "立即发",
                    PendingIntent.getBroadcast(this, 11, new Intent(ActBtn.SEND).setClass(this, ActBtn.class),
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
            Intent stop = new Intent(this, KeepService.class);
            stop.setAction("stop");
            PendingIntent sp = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(android.R.drawable.ic_delete, "停止", sp).build());
            startForeground(7, b.build());
        } catch (Throwable t) {
            Agent.log("前台通知失败：" + t);
        }
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tyxy:agent");
            lock.setReferenceCounted(false);
            lock.acquire(12 * 60 * 60 * 1000L);
        } catch (Throwable t) {
        }
        return START_STICKY;
    }

    public void onDestroy() {
        try {
            if (lock != null && lock.isHeld()) {
                lock.release();
            }
        } catch (Throwable t) {
        }
        I = null;
        super.onDestroy();
    }
}