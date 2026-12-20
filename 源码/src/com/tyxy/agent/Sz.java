package com.tyxy.agent;

import android.content.Context;

import java.util.concurrent.CountDownLatch;

public class Sz {

    static volatile boolean prepped;

    public static void prep(Context c) {
        if (prepped || c == null) {
            return;
        }
        prepped = true;
        Priv.szPoke(c);
    }

    public static boolean ping() {
        return Priv.szPing();
    }

    public static boolean binderWait(int ms) {
        return Priv.szWait(Agent.UI, ms);
    }

    public static boolean granted() {
        return Priv.szGranted();
    }

    public static int uid() {
        return Priv.szUid();
    }

    public static int version() {
        return Priv.szVer();
    }

    public static String request(int waitSec) {
        if (Priv.onMain()) {
            Priv.szRequest(Agent.UI, waitSec, null);
            return "正在申请，留意手机上的弹框。";
        }
        final CountDownLatch latch = new CountDownLatch(1);
        final String[] out = new String[]{""};
        final boolean[] ok = new boolean[]{false};
        Priv.szRequest(Agent.UI, waitSec, new Priv.Cb() {
            public void done(boolean o, String m) {
                ok[0] = o;
                out[0] = m;
                latch.countDown();
            }
        });
        try {
            latch.await(waitSec + 5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable t) {
        }
        if (out[0].length() == 0) {
            return "没等到结果";
        }
        return (ok[0] ? "✓ " : "✗ ") + out[0];
    }
}
