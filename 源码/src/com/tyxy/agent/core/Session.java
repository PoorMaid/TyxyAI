package com.tyxy.agent.core;

import com.tyxy.agent.Agent;
import com.tyxy.agent.Cfg;
import com.tyxy.agent.Jitter;
import com.tyxy.agent.Site;
import com.tyxy.agent.site.SiteBook;

import org.json.JSONArray;

public final class Session {

    static final int KEEP = 6;

    public static String now() {
        try {
            String u = Agent.WV == null ? null : Agent.WV.getUrl();
            return u == null ? "" : u;
        } catch (Throwable t) {
            return "";
        }
    }

    public static String key(Agent a) {
        return "sess." + a.siteNow();
    }

    public static String listKey(Agent a) {
        return "sesslist." + a.siteNow();
    }

    public static boolean isConv(String u) {
        if (u == null || !u.startsWith("http")) {
            return false;
        }
        try {
            SiteBook.P p = SiteBook.of(u);
            if (p.conv != null && p.conv.length() > 0 && u.matches(".*" + p.conv + ".*")) {
                return true;
            }
        } catch (Throwable t) {
        }
        try {
            return u.matches(".*/chat/[0-9A-Za-z_-]{6,}.*") || u.matches(".*#[0-9A-Za-z]{6,}.*");
        } catch (Throwable t) {
            return false;
        }
    }

    static JSONArray arr(Agent a) {
        try {
            return new JSONArray(Cfg.p(Agent.UI).getString(listKey(a), "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static String remember(Agent a) {
        String u = now();
        if (!isConv(u)) {
            return "";
        }
        try {
            android.content.SharedPreferences.Editor e = Cfg.p(Agent.UI).edit();
            e.putString(key(a), u);
            JSONArray ja = arr(a);
            JSONArray nb = new JSONArray();
            nb.put(u);
            for (int i = 0; i < ja.length() && nb.length() < KEEP; i++) {
                String x = ja.optString(i, "");
                if (x.length() > 0 && !x.equals(u)) {
                    nb.put(x);
                }
            }
            e.putString(listKey(a), nb.toString());
            e.apply();
        } catch (Throwable t) {
        }
        return u;
    }

    public static String latest(Agent a) {
        try {
            return Cfg.p(Agent.UI).getString(key(a), "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String homeOf(String u) {
        String h = PageHeal.host(u);
        if (h.length() == 0) {
            return "";
        }
        try {
            Site[] all = Site.all();
            for (int i = 0; i < all.length; i++) {
                String hh = PageHeal.host(all[i].home);
                if (hh.length() > 0 && (hh.equals(h) || h.endsWith("." + hh) || hh.endsWith("." + h))) {
                    return all[i].home;
                }
            }
        } catch (Throwable t) {
        }
        return "https://" + h + "/";
    }

    public static String show(Agent a) {
        String cur = now();
        StringBuilder b = new StringBuilder();
        b.append("站点：").append(SiteBook.of(cur).name).append("\n");
        b.append("当前地址：").append(cur.length() == 0 ? "（页面还没打开）" : cur).append("\n");
        b.append(Session.isConv(cur) ? "这是会话地址（那种随机分配的）\n" : "这不是会话地址（首页或介绍页）\n");
        String last = latest(a);
        b.append("上次记下的会话：").append(last.length() == 0 ? "（还没有）" : last).append("\n");
        JSONArray ja = arr(a);
        if (ja.length() > 0) {
            b.append("最近用过的会话：\n");
            for (int i = 0; i < ja.length(); i++) {
                b.append("  ").append(i + 1).append(". ").append(ja.optString(i, "")).append("\n");
            }
        }
        b.append("回旧会话：<page do=\"open\" url=\"上面那一条\"/>　开新会话：<page do=\"newsess\"/>");
        return b.toString().trim();
    }

    static void load(final String u) {
        if (Agent.UI == null || u == null || u.length() == 0) {
            return;
        }
        Agent.UI.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    if (Agent.WV != null) {
                        Agent.WV.loadUrl(u);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static String resume(Agent a) {
        StringBuilder b = new StringBuilder();
        String last = latest(a);
        if (last.length() == 0) {
            b.append("这个站还没记下会话地址，直接开新的\n");
            return fresh(a);
        }
        String cur = now();
        b.append("上次的会话：").append(last).append("\n");
        if (last.equals(cur)) {
            b.append("现在就在这个地址上\n");
            if (PageHeal.taOk(PageHeal.snap(a))) {
                b.append("输入框在，可以直接发。");
                return b.toString().trim();
            }
        } else {
            load(last);
            for (int i = 0; i < 22; i++) {
                Jitter.sleep(400, 650);
                if (PageHeal.taOk(PageHeal.snap(a))) {
                    b.append("已经回到上次那个对话，输入框在，可以直接发。");
                    return b.toString().trim();
                }
            }
            b.append("这个地址没能回来（可能已被清掉）\n");
        }
        b.append("改走开新会话\n");
        return b.append(fresh(a)).toString();
    }

    public static String fresh(Agent a) {
        StringBuilder b = new StringBuilder();
        String before = now();
        if (before.length() == 0) {
            return "页面还没打开，先 <page do=\"open\" url=\"https://gpt.me/zh/chat\"/>";
        }
        String[] words = SiteBook.of(before).fresh;
        String r = Agent.unquote(a.readJs(jsClick(words), 8000));
        b.append("点新对话：").append(r).append("\n");
        boolean clicked = r.startsWith("click:");
        if (clicked) {
            for (int i = 0; i < 10; i++) {
                Jitter.sleep(300, 450);
                String u = now();
                if (!u.equals(before)) {
                    b.append("新会话地址：").append(u).append("\n");
                    remember(a);
                    b.append("已记下，下次可以直接用这个。");
                    return b.toString().trim();
                }
            }
            b.append("点了但地址没变\n");
            if (PageHeal.taOk(PageHeal.snap(a))) {
                remember(a);
                b.append("输入框空着，可以直接发。");
                return b.toString().trim();
            }
        }
        String home = homeOf(before);
        b.append("回站点首页：").append(home).append("\n");
        load(home);
        for (int i = 0; i < 20; i++) {
            Jitter.sleep(400, 600);
            String u = now();
            if (u.startsWith(home) || Session.isConv(u)) {
                break;
            }
        }
        tech(a, b);
        return b.toString().trim();
    }

    public static String tech(Agent a, StringBuilder b) {
        String r = Agent.unquote(a.readJs("(function(){try{return String(window.Tyxy&&window.Tyxy.tech?window.Tyxy.tech():'')}catch(e){return 'te:'+e}})()", 5000));
        if (r.length() > 0) {
            b.append("技术面：").append(r).append("\n");
        }
        return r;
    }

    static String jsClick(String[] words) {
        StringBuilder s = new StringBuilder("(function(){var w=");
        s.append(SiteBook.arr(words));
        s.append(";var els=document.querySelectorAll('button,a,[role=button]');");
        s.append("for(var i=0;i<els.length;i++){var e=els[i];if(e.offsetParent===null)continue;var r=e.getBoundingClientRect();if(r.width<2||r.height<2)continue;");
        s.append("var t=((e.innerText||'')+' '+(e.getAttribute('aria-label')||'')+' '+(e.title||'')).replace(/\\s+/g,'');");
        s.append("for(var j=0;j<w.length;j++){var k=String(w[j]).replace(/\\s+/g,'');if(k&&t.indexOf(k)>=0){e.click();return 'click:'+w[j];}}}return 'none';})()");
        return s.toString();
    }
}
