package com.tyxy.agent;

import android.app.Activity;
import android.content.Context;

public class DhizukuBridge {

    public static boolean available() {
        try {
            Class.forName("com.rosan.dhizuku.api.Dhizuku");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean init(Context c) {
        return Priv.dzInit(c);
    }

    public static boolean granted() {
        return Priv.dzGranted();
    }

    public static boolean request(Activity a) {
        Priv.dzRequest(a, 20, null);
        return true;
    }

    public static Process newProcess(String cmd) throws Exception {
        if (!Priv.dzGranted()) {
            throw new IllegalStateException("Dhizuku 还没授权");
        }
        return Priv.dzProcess(cmd);
    }

    public static String dump() {
        if (!available()) {
            return "没有 Dhizuku 类";
        }
        StringBuilder sb = new StringBuilder();
        try {
            sb.append("init=").append(Priv.dzInit(Agent.UI));
            sb.append(" granted=").append(Priv.dzGranted());
            sb.append(" ver=").append(com.rosan.dhizuku.api.Dhizuku.getVersionName());
            sb.append(" code=").append(com.rosan.dhizuku.api.Dhizuku.getVersionCode());
        } catch (Throwable t) {
            sb.append("读状态失败：").append(t.getClass().getSimpleName()).append(' ').append(t.getMessage());
        }
        return sb.toString();
    }

    public static String requestFlow(final Context c, final int waitSec) {
        if (!available()) {
            return "没装 Dhizuku。";
        }
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final String[] out = new String[]{""};
        Priv.dzRequest(c, waitSec, new Priv.Cb() {
            public void done(boolean ok, String msg) {
                out[0] = (ok ? "✓ " : "✗ ") + msg;
                latch.countDown();
            }
        });
        try {
            latch.await(waitSec + 3, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable t) {
        }
        return out[0].length() == 0 ? "没等到结果" : out[0];
    }
}
