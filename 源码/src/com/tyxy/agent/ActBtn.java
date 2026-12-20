package com.tyxy.agent;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ActBtn extends BroadcastReceiver {

    static final String SEND = "tyxy.act.send";
    static final String STOP = "tyxy.act.stop";
    static final String REPLY = "tyxy.act.reply";
    static final String KEY_REPLY = "tyxy.reply";

    public void onReceive(Context c, Intent it) {
        try {
            String a = it == null ? "" : it.getAction();
            if (a == null || a.length() == 0) {
                return;
            }
            if (SEND.equals(a)) {
                MainActivity m = MainActivity.CUR;
                if (m == null) {
                    return;
                }
                m.runOnUiThread(new Runnable() {
                    public void run() {
                        MainActivity.CUR.nowSend();
                    }
                });
            } else if (REPLY.equals(a)) {
                CharSequence cs = null;
                try {
                    android.os.Bundle bd = android.app.RemoteInput.getResultsFromIntent(it);
                    if (bd != null) {
                        cs = bd.getCharSequence(KEY_REPLY);
                    }
                } catch (Throwable t) {
                    cs = null;
                }
                String txt = cs == null ? "" : cs.toString().trim();
                if (txt.length() == 0) {
                    return;
                }
                MainActivity m0 = MainActivity.CUR;
                if (m0 != null) {
                    m0.sendFromNotify(txt);
                } else {
                    try {
                        java.io.File p = new java.io.File(c.getFilesDir(), "notify_reply.txt");
                        Files.write(p.getAbsolutePath(), txt, false);
                        Agent.log("通知回话先存着，等下次打开再发：" + txt);
                    } catch (Throwable t) {
                        Agent.log("通知回话存不下：" + t);
                    }
                }
            } else if (STOP.equals(a)) {
                if (Agent.I != null) {
                    Agent.I.stop("通知栏里点了停止");
                }
                MainActivity m2 = MainActivity.CUR;
                if (m2 != null) {
                    m2.runOnUiThread(new Runnable() {
                        public void run() {
                            if (MainActivity.CUR != null) {
                                MainActivity.CUR.afterNotifyStop();
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Agent.log("通知按钮没处理成：" + t);
        }
    }
}
