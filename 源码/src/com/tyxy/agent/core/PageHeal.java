package com.tyxy.agent.core;

import com.tyxy.agent.Agent;
import com.tyxy.agent.Cfg;
import com.tyxy.agent.Jitter;

public final class PageHeal {

    public static void anchorSave(Agent a) {
        try {
            String u = Agent.WV == null ? null : Agent.WV.getUrl();
            if (u == null || !u.startsWith("http")) {
                return;
            }
            Cfg.p(Agent.UI).edit().putString("anchor." + a.siteNow(), u).apply();
        } catch (Throwable t) {
        }
    }

    public static String anchorNow(Agent a) {
        try {
            return Cfg.p(Agent.UI).getString("anchor." + a.siteNow(), "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String snap(Agent a) {
        String r = a.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.snap?window.Tyxy.snap():'{}')}catch(e){return 'pe:'+e}})()", 4000);
        return Agent.unquote(r);
    }

    public static String clean(Agent a) {
        String r = a.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.clean?window.Tyxy.clean():'')}catch(e){return 'pe:'+e}})()", 6000);
        return Agent.unquote(r);
    }

    public static boolean taOk(String snap) {
        return snap != null && snap.length() > 0 && snap.indexOf("\"ta\":-1") < 0 && snap.indexOf("err") < 0;
    }

    public static String recover(Agent a) {
        StringBuilder b = new StringBuilder();
        String anchor = anchorNow(a);
        String now = Agent.WV == null ? "" : Agent.WV.getUrl();
        if (anchor.length() == 0) {
            anchor = now;
        }
        String s1 = snap(a);
        b.append("现场：").append(s1).append("\n");
        if (anchor.length() > 0) {
            b.append("原对话：").append(anchor).append("\n");
        }
        for (int i = 0; i < 2; i++) {
            String c = clean(a);
            b.append("清场：").append(c).append("\n");
            Jitter.sleep(350, 550);
        }
        String s2 = snap(a);
        b.append("清场后：").append(s2).append("\n");
        if (taOk(s2)) {
            b.append("页面正常，输入框还在，直接发就行。");
            return b.toString().trim();
        }
        if (anchor.length() == 0) {
            b.append("没有可回的原对话地址。先 <page do=\"open\" url=\"…\"/> 打开，再继续。");
            return b.toString().trim();
        }
        final String fa = anchor;
        if (Agent.UI != null) {
            Agent.UI.runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (Agent.WV != null) {
                            Agent.WV.loadUrl(fa);
                        }
                    } catch (Throwable t) {
                    }
                }
            });
        }
        for (int i = 0; i < 24; i++) {
            Jitter.sleep(400, 600);
            if (taOk(snap(a))) {
                b.append("已回到原对话，输入框就绪。");
                junk(a);
                return b.toString().trim();
            }
        }
        b.append("直达没回来，刷新一次这个对话\n");
        if (Agent.UI != null) {
            Agent.UI.runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        if (Agent.WV != null) {
                            Agent.WV.reload();
                        }
                    } catch (Throwable t) {
                    }
                }
            });
        }
        for (int i = 0; i < 24; i++) {
            Jitter.sleep(400, 600);
            if (taOk(snap(a))) {
                b.append("刷新后回来了，输入框就绪。");
                junk(a);
                return b.toString().trim();
            }
        }
        b.append("两次都回不来：这个对话可能已经没了。用 <page do=\"site\" do=\"open\"/> 回首页，或 <page do=\"open\" url=\"")
                .append("https://" + host(anchor)).append("/\"/> 重开一个，把要发的内容重发一遍。");
        return b.toString().trim();
    }

    public static String host(String u) {
        try {
            int i = u.indexOf("://");
            String h = i >= 0 ? u.substring(i + 3) : u;
            int s = h.indexOf('/');
            return s >= 0 ? h.substring(0, s) : h;
        } catch (Throwable t) {
            return "";
        }
    }

    public static void junk(Agent a) {
        try {
            a.readJs("(function(){try{if(window.Tyxy&&window.Tyxy.clean){window.Tyxy.clean()}return 1}catch(e){return 0}})()", 3000);
        } catch (Throwable t) {
        }
    }

}
