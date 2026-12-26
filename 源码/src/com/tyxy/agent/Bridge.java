package com.tyxy.agent;

import android.webkit.JavascriptInterface;

public class Bridge {

    final String mode;

    public Bridge() {
        this.mode = "main";
    }

    public Bridge(String m) {
        this.mode = m == null ? "main" : m;
    }

    @JavascriptInterface
    public void onReply(String text) {
        try {
            if ("main".equals(mode)) {
                if (Agent.I != null) {
                    Agent.I.onReply(text);
                }
            } else {
                MainActivity m = MainActivity.CUR;
                if (m != null) {
                    m.onWebReply(text);
                }
            }
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public void log(String s) {
        try {
            Agent.log("JS：" + s);
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public boolean running() {
        return Agent.I != null && Agent.I.running;
    }

    @JavascriptInterface
    public void onRescue(String json) {
        try {
            if (Agent.I != null) {
                Agent.I.onRescue(json);
            }
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public void progress(String s) {
        try {
            Agent.progAt = System.currentTimeMillis();
            if (s != null) {
                int q = s.indexOf('|');
                Agent.progKind = q < 0 ? s.trim() : s.substring(0, q).trim();
            }
            MainActivity m = MainActivity.CUR;
            if (m != null) {
                m.onProg(s);
            }
        } catch (Throwable t) {
        }
    }

    @JavascriptInterface
    public String cfg() {
        if (Agent.I == null || Agent.I.cfg == null) {
            return "3000,7000";
        }
        return Agent.I.cfg.delayMin + "," + Agent.I.cfg.delayMax;
    }
}