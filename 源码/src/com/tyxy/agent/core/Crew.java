package com.tyxy.agent.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

public final class Crew {

    public static final class M {
        public String name = "";
        public String home = "";
        public String role = "顾问";
        public String chat = "";
        public String last = "";
        public String said = "";
        public String url = "";
        public String script = "";
        public long at = 0L;
        public int ok = 0;
        public int fail = 0;
        public String state = "idle";

        public String brief() {
            String st;
            if ("working".equals(state)) {
                st = "干活中";
            } else if ("done".equals(state)) {
                st = "已回话";
            } else if ("fail".equals(state)) {
                st = "没回";
            } else {
                st = "待命";
            }
            return name + "（" + role + "）· " + st
                    + (ok + fail > 0 ? " · 成 " + ok + " 败 " + fail : "");
        }

        public JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("name", name);
                o.put("home", home);
                o.put("role", role);
                o.put("chat", chat);
                o.put("last", last);
                o.put("said", said);
                o.put("url", url);
                o.put("script", script);
                o.put("at", at);
                o.put("ok", ok);
                o.put("fail", fail);
                o.put("state", state);
            } catch (Throwable t) {
            }
            return o;
        }

        public static M of(JSONObject o) {
            M m = new M();
            if (o == null) {
                return m;
            }
            m.name = o.optString("name", "");
            m.home = o.optString("home", "");
            m.role = o.optString("role", "顾问");
            m.chat = o.optString("chat", "");
            m.last = o.optString("last", "");
            m.said = o.optString("said", "");
            m.url = o.optString("url", "");
            m.script = o.optString("script", "");
            m.at = o.optLong("at", 0L);
            m.ok = o.optInt("ok", 0);
            m.fail = o.optInt("fail", 0);
            m.state = o.optString("state", "idle");
            return m;
        }
    }

    public static final int MAX = 6;

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("crew", Context.MODE_PRIVATE);
    }

    public static ArrayList<M> list(Context c) {
        ArrayList<M> out = new ArrayList<M>();
        try {
            String s = sp(c).getString("list", "");
            if (s == null || s.length() < 3) {
                return out;
            }
            JSONArray a = new JSONArray(s);
            for (int i = 0; i < a.length(); i++) {
                out.add(M.of(a.optJSONObject(i)));
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static void save(Context c, ArrayList<M> l) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < l.size(); i++) {
            a.put(l.get(i).json());
        }
        sp(c).edit().putString("list", a.toString()).apply();
    }

    public static M get(Context c, String name) {
        String n = name == null ? "" : name.trim();
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(n)) {
                return l.get(i);
            }
        }
        return null;
    }

    public static String add(Context c, String name, String home) {
        String n = name == null ? "" : name.trim();
        String h = home == null ? "" : home.trim();
        if (n.length() == 0) {
            return "要给个名字：<crew do=\"add\" name=\"小A\" home=\"https://…\"/>";
        }
        if (!h.startsWith("http")) {
            return "home 要完整网址，比如 https://agent123.codenews.cc/";
        }
        ArrayList<M> l = list(c);
        if (l.size() >= MAX) {
            return "编队最多 " + MAX + " 个成员（手机内存有限，再多会互相拖慢）。先删一个。";
        }
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(n)) {
                return "已经有个叫「" + n + "」的成员了，换个名。";
            }
        }
        M m = new M();
        m.name = n;
        m.home = h;
        l.add(m);
        save(c, l);
        return "编队里多了「" + n + "」（" + h + "），角色默认顾问。改角色：<crew do=\"role\" name=\"" + n + "\" value=\"整理\"/>";
    }

    public static String del(Context c, String name) {
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                String n = l.get(i).name;
                l.remove(i);
                save(c, l);
                return "「" + n + "」已退出编队。";
            }
        }
        return "没这个成员：" + name;
    }

    public static String setRole(Context c, String name, String role) {
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                l.get(i).role = role == null || role.trim().length() == 0 ? "顾问" : role.trim();
                save(c, l);
                return "「" + l.get(i).name + "」的角色改成：" + l.get(i).role;
            }
        }
        return "没这个成员：" + name;
    }

    public static String setHome(Context c, String name, String home) {
        ArrayList<M> l = list(c);
        String h = home == null ? "" : home.trim();
        if (!h.startsWith("http")) {
            return "网址要 http:// 或 https:// 开头";
        }
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                l.get(i).home = h;
                l.get(i).chat = "";
                l.get(i).url = "";
                l.get(i).script = "";
                l.get(i).last = "";
                l.get(i).said = "";
                l.get(i).state = "idle";
                save(c, l);
                return "「" + l.get(i).name + "」换到：" + h;
            }
        }
        return "没这个成员：" + name;
    }

    public static void mark(Context c, String name, String state, String said, String reply) {
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            M m = l.get(i);
            if (!m.name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                continue;
            }
            m.state = state;
            if (said != null) {
                m.said = said;
            }
            if (reply != null) {
                m.last = reply;
            }
            if ("done".equals(state)) {
                m.ok++;
                m.at = System.currentTimeMillis();
            } else if ("fail".equals(state)) {
                m.fail++;
                m.at = System.currentTimeMillis();
            }
            save(c, l);
            return;
        }
    }

    public static void remember(Context c, String name, String chatUrl) {
        if (chatUrl == null || chatUrl.length() < 8) {
            return;
        }
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                l.get(i).chat = chatUrl;
                save(c, l);
                return;
            }
        }
    }

    public static void markSnap(Context c, String name, String url, String script) {
        ArrayList<M> l = list(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).name.equalsIgnoreCase(name == null ? "" : name.trim())) {
                if (url != null) {
                    l.get(i).url = url;
                }
                if (script != null) {
                    l.get(i).script = script;
                }
                save(c, l);
                return;
            }
        }
    }

    public static String injectText(Context c, String name) {
        M m = get(c, name);
        if (m == null) {
            return "没这个成员：" + name;
        }
        String url = m.url.length() > 0 ? m.url : m.home;
        String host = com.tyxy.agent.Site.host(m.home);
        String sid = ScriptPool.bindOf(c, host);
        ScriptPool.Meta sm = ScriptPool.meta(c, sid);
        String setName = sm == null ? "基础脚本" : sm.name;
        StringBuilder b = new StringBuilder();
        b.append("「").append(m.name).append("」（").append(m.role).append("）\n");
        b.append("网页：").append(url.length() > 0 ? url : "（还没记下网址）").append("\n");
        b.append("注入脚本集：").append(setName).append("\n");
        b.append("状态：").append(stText(m.state)).append("\n");
        if (m.last.length() > 0) {
            b.append("上次回：").append(one(m.last, 200));
        }
        return b.toString();
    }

    public static String text(Context c) {
        ArrayList<M> l = list(c);
        if (l.size() == 0) {
            return "编队是空的。加一个：<crew do=\"add\" name=\"小A\" home=\"https://agent123.codenews.cc/\"/>\n"
                    + "界面：≡ → 编队";
        }
        StringBuilder b = new StringBuilder();
        b.append("编队 ").append(l.size()).append("/").append(MAX).append(" 人：\n");
        for (int i = 0; i < l.size(); i++) {
            M m = l.get(i);
            b.append(i + 1).append(". ").append(m.brief()).append("\n");
            if (m.last != null && m.last.length() > 0) {
                b.append("   上次回：").append(one(m.last, 90)).append("\n");
            }
        }
        b.append("派活：<crew do=\"say\" name=\"小A\" text=\"…\"/>　读回复：<crew do=\"read\" name=\"小A\"/>");
        return b.toString();
    }

    public static String summarize(ArrayList<M> l) {
        int done = 0;
        int fail = 0;
        int working = 0;
        int idle = 0;
        java.util.ArrayList<M> fails = new java.util.ArrayList<M>();
        for (int i = 0; i < l.size(); i++) {
            M m = l.get(i);
            if ("done".equals(m.state)) {
                done++;
            } else if ("fail".equals(m.state)) {
                fail++;
                fails.add(m);
            } else if ("working".equals(m.state)) {
                working++;
            } else {
                idle++;
            }
        }
        StringBuilder b = new StringBuilder();
        b.append("编队汇总（").append(l.size()).append(" 人）：已回话 ").append(done)
                .append(" 人，卡点 ").append(fail).append(" 人，干活中 ").append(working)
                .append(" 人，待命 ").append(idle).append(" 人。");
        if (fail > 0) {
            b.append("\n卡点成员：");
            for (int i = 0; i < fails.size(); i++) {
                if (i > 0) {
                    b.append("、");
                }
                b.append(fails.get(i).name);
            }
            b.append("；这些成员未回上话，汇总结论不得把它们那份当成已完成，需重派或换成员。");
        }
        return b.toString();
    }

    public static String digest(Context c) {
        ArrayList<M> l = list(c);
        if (l.size() == 0) {
            return "编队是空的，没有可汇总的。";
        }
        StringBuilder b = new StringBuilder();
        b.append(summarize(l)).append("\n");
        for (int i = 0; i < l.size(); i++) {
            M m = l.get(i);
            b.append("\n[").append(m.name).append(" / ").append(m.role).append(" / ").append(stText(m.state)).append("]\n");
            if (m.said != null && m.said.length() > 0) {
                b.append("派给它的：").append(one(m.said, 200)).append("\n");
            }
            if (m.last != null && m.last.length() > 0) {
                b.append("它回的：").append(one(m.last, 700)).append("\n");
            } else {
                b.append("它回的：（还没有）\n");
            }
            if ("fail".equals(m.state)) {
                b.append("卡点提示：没回上话，这份结论先不算它的，需要重派或换成员。\n");
            }
        }
        return b.toString();
    }

    public static String stText(String s) {
        if ("working".equals(s)) {
            return "干活中";
        }
        if ("done".equals(s)) {
            return "已回话";
        }
        if ("fail".equals(s)) {
            return "没回";
        }
        return "待命";
    }

    static String one(String s, int n) {
        String t = s == null ? "" : s.replace("\n", " ").replace("\r", " ").trim();
        return t.length() > n ? t.substring(0, n) + "…" : t;
    }
}
