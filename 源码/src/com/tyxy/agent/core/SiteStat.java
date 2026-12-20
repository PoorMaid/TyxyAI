package com.tyxy.agent.core;

import com.tyxy.agent.Agent;
import com.tyxy.agent.Cfg;
import com.tyxy.agent.site.SiteBook;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class SiteStat {

    static String k(Agent a, String f) {
        return "stat." + a.siteNow() + "." + f;
    }

    public static void ok(Agent a) {
        try {
            android.content.SharedPreferences.Editor e = Cfg.p(Agent.UI).edit();
            int n = Cfg.p(Agent.UI).getInt(k(a, "ok"), 0) + 1;
            e.putInt(k(a, "ok"), n);
            e.putInt(k(a, "badrun"), 0);
            e.putLong(k(a, "okAt"), System.currentTimeMillis());
            e.apply();
        } catch (Throwable t) {
        }
    }

    public static void bad(Agent a, String why) {
        try {
            android.content.SharedPreferences.Editor e = Cfg.p(Agent.UI).edit();
            int n = Cfg.p(Agent.UI).getInt(k(a, "bad"), 0) + 1;
            int run = Cfg.p(Agent.UI).getInt(k(a, "badrun"), 0) + 1;
            e.putInt(k(a, "bad"), n);
            e.putInt(k(a, "badrun"), run);
            e.putLong(k(a, "badAt"), System.currentTimeMillis());
            e.putString(k(a, "why"), why == null ? "" : why.length() > 60 ? why.substring(0, 60) : why);
            e.apply();
        } catch (Throwable t) {
        }
    }

    public static int okOf(String host) {
        try {
            return Cfg.p(Agent.UI).getInt("stat." + host + ".ok", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static int badOf(String host) {
        try {
            return Cfg.p(Agent.UI).getInt("stat." + host + ".bad", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String line(Agent a) {
        try {
            int ok = Cfg.p(Agent.UI).getInt(k(a, "ok"), 0);
            int bad = Cfg.p(Agent.UI).getInt(k(a, "bad"), 0);
            int run = Cfg.p(Agent.UI).getInt(k(a, "badrun"), 0);
            long okAt = Cfg.p(Agent.UI).getLong(k(a, "okAt"), 0L);
            long badAt = Cfg.p(Agent.UI).getLong(k(a, "badAt"), 0L);
            String why = Cfg.p(Agent.UI).getString(k(a, "why"), "");
            SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);
            StringBuilder b = new StringBuilder();
            b.append("这一站：成功 ").append(ok).append(" 次，失败 ").append(bad).append(" 次");
            if (run > 0) {
                b.append("（连续失败 ").append(run).append("）");
            }
            if (okAt > 0) {
                b.append("，上次成功 ").append(f.format(new Date(okAt)));
            }
            if (badAt > 0 && why.length() > 0) {
                b.append("，上次失败 ").append(f.format(new Date(badAt))).append(" 原因「").append(why).append("」");
            }
            return b.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    public static String check(Agent a) {
        StringBuilder b = new StringBuilder();
        String cur = Session.now();
        b.append(SiteBook.brief(cur)).append("\n\n");
        b.append(Session.show(a)).append("\n\n");
        b.append(line(a)).append("\n\n");
        String t = SiteBook.of(cur).key;
        String tech = Agent.unquote(a.readJs("(function(){try{return String(Tyxy&&Tyxy.tech?Tyxy.tech():'')}catch(e){return ''}})()", 5000));
        if (tech == null || tech.length() == 0) {
            b.append("技术面：读不到（脚本还没挂上或页面还没渲染完）\n");
        } else {
            b.append("技术面：").append(tech).append("\n");
        }
        if (tech != null) {
            if (tech.indexOf("input=0") >= 0) {
                b.append("结论：这一页没有可用的输入框——可能停在介绍页/登录页/加载中。先 <page do=\"enter\"/> 下钻，或 <page do=\"recover\"/>。");
            } else if (tech.indexOf("send=0") >= 0) {
                b.append("结论：输入框在，但没找到可点的发送键（可能要先在框里写字它才出来）。先发一条短消息试试。");
            } else if (tech.indexOf("quota=0") >= 0) {
                b.append("结论：能用，但今天的免费额度显示为 0，发出去也会被拒——换站或等额度恢复。");
            } else if (tech.indexOf("gen=1") >= 0) {
                b.append("结论：这一页正在生成回复，等它结束再发。");
            } else {
                b.append("结论：能用，直接发就行。");
            }
        }
        return b.toString().trim();
    }
}
