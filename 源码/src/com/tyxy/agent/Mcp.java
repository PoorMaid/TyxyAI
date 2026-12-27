package com.tyxy.agent;

import com.tyxy.agent.core.Pool;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class Mcp {

    public static class Srv {
        public String n = "";
        public String u = "";
        public String t = "";
        public String h = "";
        public String c = "";
        public String e = "";
        public String hid = "";
    }

    static class Conn {
        volatile String sid = "";
        volatile String ver = "2025-06-18";
        volatile long at = 0;
        volatile JSONObject caps = null;
        volatile String srvName = "";
        volatile String srvVer = "";
    }

    static class Resp {
        int code = 0;
        String body = "";
        String err = "";
        int stage = 0;
        String sid = "";
        String ctype = "";
    }

    static final String KEY = "mcp_srv";
    static final String CACHE = "mcp_tools";
    static final String CACHE_AT = "mcp_tools_at";
    static final String OFF = "mcp_off";
    static final String DEF_VER = "2025-06-18";

    static final java.util.concurrent.ConcurrentHashMap<String, Conn> CONNS = new java.util.concurrent.ConcurrentHashMap<String, Conn>();
    static long IDS = 100;

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static synchronized long nextId() {
        IDS++;
        return IDS;
    }

    public static ArrayList<Srv> load(Context c) {
        ArrayList<Srv> out = new ArrayList<Srv>();
        try {
            JSONArray a = new JSONArray(sp(c).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Srv s = new Srv();
                s.n = o.optString("n", "");
                s.u = o.optString("u", "");
                s.t = o.optString("t", "");
                s.h = o.optString("h", "");
                s.c = o.optString("c", "");
                s.e = o.optString("e", "");
                s.hid = o.optString("hid", "");
                if (s.n.length() > 0 && s.u.length() > 0) {
                    out.add(s);
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static void save(Context c, ArrayList<Srv> l) {
        JSONArray a = new JSONArray();
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            JSONObject o = new JSONObject();
            try {
                o.put("n", s.n);
                o.put("u", s.u);
                o.put("t", s.t);
                o.put("h", s.h == null ? "" : s.h);
                o.put("c", s.c == null ? "" : s.c);
                o.put("e", s.e == null ? "" : s.e);
                o.put("hid", s.hid == null ? "" : s.hid);
            } catch (Throwable t) {
            }
            a.put(o);
        }
        sp(c).edit().putString(KEY, a.toString()).apply();
    }

    public static void add(Context c, String n, String u) {
        add(c, n, u, "");
    }

    public static void add(Context c, String n, String u, String h) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).n.equals(n)) {
                l.get(i).u = u;
                l.get(i).h = h == null ? "" : h;
                l.get(i).e = "";
                save(c, l);
                CONNS.remove(u);
                return;
            }
        }
        Srv s = new Srv();
        s.n = n;
        s.u = u;
        s.h = h == null ? "" : h;
        l.add(s);
        save(c, l);
    }

    public static void del(Context c, String n) {
        ArrayList<Srv> l = load(c);
        for (int i = l.size() - 1; i >= 0; i--) {
            if (l.get(i).n.equals(n)) {
                CONNS.remove(l.get(i).u);
                l.remove(i);
            }
        }
        save(c, l);
    }

    public static Map<String, String> headsOf(Context c, String url) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        ArrayList<Srv> l = load(c);
        String hs = "";
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).u.equals(url)) {
                hs = l.get(i).h == null ? "" : l.get(i).h;
                break;
            }
        }
        if (hs.trim().length() == 0) {
            return m;
        }
        String[] parts = hs.split(";");
        for (int k = 0; k < parts.length; k++) {
            String one = parts[k].trim();
            int c2 = one.indexOf(':');
            if (c2 > 0) {
                m.put(one.substring(0, c2).trim(), one.substring(c2 + 1).trim());
            }
        }
        return m;
    }

    static String clip(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        if (t.length() > n) {
            t = t.substring(0, n) + "…";
        }
        return t;
    }

    static String head(String raw) {
        return clip(raw, 200);
    }

    static Resp post(String url, String body, Map<String, String> extra, String sid, String ver, int readMs) {
        Resp r = new Resp();
        HttpURLConnection c = null;
        OutputStream o = null;
        InputStream in = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(12000);
            c.setReadTimeout(readMs);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json, text/event-stream");
            String ck0 = NetKit.cookie(url);
            if (ck0.length() > 0) {
                c.setRequestProperty("Cookie", ck0);
            }
            if (ver != null && ver.length() > 0) {
                c.setRequestProperty("MCP-Protocol-Version", ver);
            }
            if (sid != null && sid.length() > 0) {
                c.setRequestProperty("Mcp-Session-Id", sid);
            }
            if (extra != null && !extra.isEmpty()) {
                Iterator<String> it = extra.keySet().iterator();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = extra.get(k);
                    if (k != null && v != null && k.length() > 0) {
                        c.setRequestProperty(k, v);
                    }
                }
            }
            byte[] bd = body.getBytes("UTF-8");
            c.setFixedLengthStreamingMode(bd.length);
            r.stage = 1;
            o = c.getOutputStream();
            o.write(bd);
            o.flush();
            o.close();
            r.stage = 2;
            r.code = c.getResponseCode();
            NetKit.eat(url, c);
            String hs = c.getHeaderField("Mcp-Session-Id");
            if (hs == null || hs.length() == 0) {
                hs = c.getHeaderField("mcp-session-id");
            }
            if (hs != null && hs.length() > 0) {
                r.sid = hs;
            }
            String ct = c.getHeaderField("Content-Type");
            r.ctype = ct == null ? "" : ct;
            in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) {
                r.err = "HTTP " + r.code + " 没有回应内容";
                return r;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int tot = 0;
            while ((n = in.read(buf)) > 0) {
                tot += n;
                if (tot <= 524288) {
                    bo.write(buf, 0, n);
                }
            }
            in.close();
            String t = new String(bo.toByteArray(), "UTF-8");
            if (tot > 524288) {
                t = t + "\n[超 512KB，截断]";
            }
            r.body = t;
            if (r.code >= 400) {
                r.err = "HTTP " + r.code;
            }
            return r;
        } catch (Throwable t) {
            if (r.stage == 0) {
                r.err = "连不上：" + t.getClass().getSimpleName();
            } else if (r.stage == 1) {
                r.err = "请求没发完：" + t.getClass().getSimpleName();
            } else {
                r.err = "等回应超时或中断：" + t.getClass().getSimpleName();
            }
            return r;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable t) { }
            }
            if (o != null) {
                try { o.close(); } catch (Throwable t) { }
            }
            if (c != null) {
                try {
                    c.disconnect();
                } catch (Throwable t) {
                }
            }
        }
    }

    static JSONObject parseOne(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.length() == 0) {
            return null;
        }
        int a = t.indexOf('{');
        int b = t.lastIndexOf('}');
        if (a < 0 || b <= a) {
            return null;
        }
        try {
            return new JSONObject(t.substring(a, b + 1));
        } catch (Throwable e) {
            return null;
        }
    }

    static JSONObject pick(String body, long id) {
        if (body == null) {
            return null;
        }
        String s = body.trim();
        if (s.length() == 0) {
            return null;
        }
        if (s.charAt(0) == '{') {
            return parseOne(s);
        }
        JSONObject first = null;
        String[] lines = s.split("\n");
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i];
            if (ln.startsWith("data:")) {
                String d = ln.substring(5);
                if (d.startsWith(" ")) {
                    d = d.substring(1);
                }
                if (cur.length() > 0) {
                    cur.append('\n');
                }
                cur.append(d);
            } else if (ln.trim().length() == 0 && cur.length() > 0) {
                JSONObject o1 = parseOne(cur.toString());
                cur.setLength(0);
                if (o1 != null) {
                    if (o1.optLong("id", -1) == id) {
                        return o1;
                    }
                    if (first == null && (o1.has("result") || o1.has("error"))) {
                        first = o1;
                    }
                }
            }
        }
        if (cur.length() > 0) {
            JSONObject o2 = parseOne(cur.toString());
            if (o2 != null) {
                if (o2.optLong("id", -1) == id) {
                    return o2;
                }
                if (first == null && (o2.has("result") || o2.has("error"))) {
                    first = o2;
                }
            }
        }
        if (first != null) {
            return first;
        }
        return parseOne(s);
    }

    static JSONObject req(String method, JSONObject params, long id) {
        JSONObject b = new JSONObject();
        try {
            b.put("jsonrpc", "2.0");
            b.put("id", id);
            b.put("method", method);
            if (params != null) {
                b.put("params", params);
            }
        } catch (Throwable t) {
        }
        return b;
    }

    static JSONObject errObj(int code, String msg) {
        JSONObject o = new JSONObject();
        JSONObject e = new JSONObject();
        try {
            e.put("code", code);
            e.put("message", msg);
            o.put("error", e);
        } catch (Throwable t) {
        }
        return o;
    }

    static String msgOf(JSONObject err) {
        if (err == null) {
            return "对方报错";
        }
        String m = err.optString("message", "");
        int code = err.optInt("code", 0);
        if (m.length() == 0) {
            m = "错误码 " + code;
        }
        if (code == -32601) {
            return "这个服务器不支持这个功能（" + m + "）";
        }
        if (code == -32602) {
            return "参数不对（" + m + "）";
        }
        if (code == -32603) {
            return "服务器内部出错（" + m + "）";
        }
        if (code == -32700 || code == -32600) {
            return "请求格式被拒绝（" + m + "）";
        }
        return m;
    }

    static boolean isHttp(Srv s) {
        return s != null && "http".equals(s.t);
    }

    static String base(String url) {
        String u = url == null ? "" : url.trim();
        if (u.indexOf('|') > 0) {
            u = u.substring(0, u.indexOf('|'));
        }
        while (u.endsWith("/")) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    static String[] ends(String url) {
        String b = base(url);
        java.util.ArrayList<String> l = new java.util.ArrayList<String>();
        l.add(b);
        int i = b.lastIndexOf('/');
        if (i > 8) {
            String p = b.substring(i);
            if (p.length() > 1 && !p.equals("/mcp") && !p.equals("/sse") && !p.equals("/api")) {
                l.add(b.substring(0, i));
            }
        }
        return l.toArray(new String[0]);
    }

    static String bearer(String h) {
        if (h == null) {
            return "";
        }
        String s = h.trim();
        if (s.length() == 0) {
            return "";
        }
        if (s.indexOf(':') >= 0) {
            return "";
        }
        return "Bearer " + s;
    }

    public static Map<String, String> headsOf2(Context c, String url) {
        Map<String, String> m = headsOf(c, url);
        if (!m.containsKey("Authorization") && !m.containsKey("authorization")) {
            String hs = "";
            ArrayList<Srv> l = load(c);
            for (int i = 0; i < l.size(); i++) {
                if (l.get(i).u.equals(url)) {
                    hs = l.get(i).h == null ? "" : l.get(i).h;
                    break;
                }
            }
            String b = bearer(hs);
            if (b.length() > 0) {
                m.put("Authorization", b);
            }
        }
        return m;
    }

    static String getText(String url, Map<String, String> heads, int readMs) {
        NetKit.Res r = NetKit.req(url, "GET", null, null, heads, readMs, false);
        if (r.code <= 0) {
            return "code=0\n" + r.err;
        }
        return "code=" + r.code + "\n" + r.body;
    }

    static int codeOf(String r) {
        try {
            if (r == null || !r.startsWith("code=")) {
                return 0;
            }
            int i = r.indexOf('\n');
            return Integer.parseInt((i < 0 ? r.substring(5) : r.substring(5, i)).trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    static String bodyOf(String r) {
        if (r == null) {
            return "";
        }
        int i = r.indexOf('\n');
        return i < 0 ? "" : r.substring(i + 1);
    }

    static String nameOf(JSONObject o) {
        if (o == null) {
            return "";
        }
        String[] ks = {"name", "m", "method", "tool", "id", "key", "cmd"};
        for (int i = 0; i < ks.length; i++) {
            String v = o.optString(ks[i], "");
            if (v.length() > 0) {
                return v;
            }
        }
        return "";
    }

    static String descOf(JSONObject o) {
        if (o == null) {
            return "";
        }
        String[] ks = {"description", "desc", "d", "summary", "title", "info", "doc"};
        for (int i = 0; i < ks.length; i++) {
            String v = o.optString(ks[i], "");
            if (v.length() > 0) {
                return v;
            }
        }
        return "";
    }

    static JSONArray deepArray(Object o, int depth) {
        if (depth > 4 || o == null) {
            return null;
        }
        if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) {
                Object e = a.opt(i);
                if (e instanceof String) {
                    return a;
                }
                if (e instanceof JSONObject && nameOf((JSONObject) e).length() > 0) {
                    return a;
                }
            }
            for (int i = 0; i < a.length(); i++) {
                JSONArray d = deepArray(a.opt(i), depth + 1);
                if (d != null) {
                    return d;
                }
            }
            return a.length() == 0 ? a : null;
        }
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            if (nameOf(j).length() > 0) {
                return null;
            }
            Iterator<String> it = j.keys();
            while (it.hasNext()) {
                JSONArray d = deepArray(j.opt(it.next()), depth + 1);
                if (d != null) {
                    return d;
                }
            }
        }
        return null;
    }

    static JSONArray methodsOf(String body) {
        if (body == null || body.trim().length() == 0) {
            return null;
        }
        Object o = null;
        try {
            o = new JSONTokener(body.trim()).nextValue();
        } catch (Throwable t) {
            return null;
        }
        JSONArray a = deepArray(o, 0);
        if (a != null) {
            return a;
        }
        return null;
    }

    static String pwOf(Context c, String url) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            if (!l.get(i).u.equals(url)) {
                continue;
            }
            String h = l.get(i).h == null ? "" : l.get(i).h.trim();
            if (h.length() == 0) {
                return "";
            }
            if (h.indexOf(':') >= 0) {
                String v = h.substring(h.indexOf(':') + 1).trim();
                if (v.startsWith("Bearer ")) {
                    v = v.substring(7).trim();
                }
                return v;
            }
            return h;
        }
        return "";
    }

    static JSONArray httpProbe(Context c, String url, String[] hit) {
        JSONArray a = httpProbe0(c, url, hit);
        if (a != null) {
            return a;
        }
        String pw = pwOf(c, url);
        if (pw.length() == 0) {
            return null;
        }
        String t = NetKit.touch(base(url), pw);
        if (hit != null && hit.length > 1) {
            hit[1] = hit[1] + "\n  自动登录：" + t.replace('\n', ' ');
        }
        return httpProbe0(c, url, hit);
    }

    static final String[] MP = {"/methods", "/api/methods", "/list", "/api/list", "/tools", "/api/tools", "/rpc/methods"};

    static String callPathOf(String methodsPath) {
        if (methodsPath.endsWith("/methods")) {
            return methodsPath.substring(0, methodsPath.length() - 8) + "/call";
        }
        if (methodsPath.endsWith("/list")) {
            return methodsPath.substring(0, methodsPath.length() - 5) + "/call";
        }
        if (methodsPath.endsWith("/tools")) {
            return methodsPath.substring(0, methodsPath.length() - 6) + "/call";
        }
        return "/call";
    }

    static JSONArray httpProbe0(Context c, String url, String[] hit) {
        Map<String, String> hd = headsOf2(c, url);
        String[] bs = ends(url);
        String last = "";
        for (int b = 0; b < bs.length; b++) {
        for (int mi = 0; mi < MP.length; mi++) {
            String u = bs[b] + MP[mi];
            String r = getText(u, hd, 12000);
            int code = codeOf(r);
            String body = bodyOf(r);
            if (code == 200) {
                JSONArray a = methodsOf(body);
                if (a != null) {
                    if (hit != null && hit.length > 0) {
                        hit[0] = bs[b] + "|" + callPathOf(MP[mi]);
                    }
                    return a;
                }
                if (NetKit.looksLogin(body) && NetKit.cookie(u).length() == 0) {
                    last = u + " 被登录页挡住了（这个入口要 cookie/token 才给数据）";
                } else {
                    last = u + " 返回了 200 但不是方法清单：" + clip(body, 120);
                }
            } else if (code == 401 || code == 403) {
                last = u + " " + httpMsg(code, body);
            } else if (code == 302 || code == 303) {
                last = u + " 被跳到登录页（HTTP " + code + "）";
            } else if (code != 404) {
                last = u + " " + httpMsg(code, body);
            } else if (code != 404) {
                last = u + " " + httpMsg(code, body);
            } else if (last.length() == 0) {
                last = u + " 404";
            }
        }
        }
        if (hit != null && hit.length > 1) {
            hit[1] = last;
        }
        return null;
    }

    static volatile String lastLogin = "";

    static boolean htmlish(String body) {
        if (body == null) {
            return false;
        }
        String t = body.trim();
        if (t.length() < 8) {
            return false;
        }
        if (t.length() > 4096) {
            t = t.substring(0, 4096);
        }
        String lo = t.toLowerCase(java.util.Locale.US);
        if (lo.charAt(0) == '{' || lo.charAt(0) == '[') {
            return false;
        }
        return lo.startsWith("<!doctype") || lo.indexOf("<html") >= 0 || lo.indexOf("<meta charset") >= 0
                || lo.indexOf("<body") >= 0 || lo.indexOf("<form") >= 0 || lo.indexOf("<title") >= 0;
    }

    static boolean localish(String url) {
        String h = NetKit.host(url);
        if (h.length() == 0) {
            return false;
        }
        if (h.equals("127.0.0.1") || h.equals("localhost") || h.equals("::1")) {
            return true;
        }
        if (h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("172.16.")
                || h.startsWith("172.17.") || h.startsWith("172.18.") || h.startsWith("172.19.")
                || h.startsWith("172.20.") || h.startsWith("172.21.") || h.startsWith("172.22.")
                || h.startsWith("172.23.") || h.startsWith("172.24.") || h.startsWith("172.25.")
                || h.startsWith("172.26.") || h.startsWith("172.27.") || h.startsWith("172.28.")
                || h.startsWith("172.29.") || h.startsWith("172.30.") || h.startsWith("172.31.")) {
            return true;
        }
        return h.endsWith(".local") || h.endsWith(".lan");
    }

    static String htmlMsg(String url, boolean tried) {
        StringBuilder b = new StringBuilder();
        b.append("对方回的是网页（HTTP 200，正文是 HTML），不是数据。多半是：这个地址要登录/口令，或者这个路径根本不是数据接口。\n");
        b.append("按顺序试，别重复发同一个请求：\n");
        b.append("1) 有口令就 <mcp login=\"/login?p=口令\" server=\"服务器名\"/> —— 它真的去登录一次并把 cookie 存到本机（重启也在）\n");
        b.append("2) 服务器要 Bearer 就 <mcp pw=\"口令\" server=\"服务器名\"/>\n");
        b.append("3) 地址可能缺路径，<mcp diag=\"1\"/> 看它被识别成什么形态\n");
        if (tried) {
            b.append("（我刚按口令自动试过登录，cookie 没拿到，别再重复这一步）");
        }
        return b.toString();
    }

    static boolean autoLogin(Context c, String url) {
        if (!localish(url)) {
            return false;
        }
        String pw = pwOf(c, url);
        if (pw.length() == 0) {
            return false;
        }
        String before = NetKit.cookie(url);
        String tkBefore = NetKit.token();
        try {
            NetKit.touch(base(url), pw);
        } catch (Throwable t) {
        }
        String now = NetKit.cookie(url);
        String tkNow = NetKit.token();
        if (now.length() > 0 && !now.equals(before)) {
            lastLogin = "cookie";
            return true;
        }
        if (tkNow.length() > 0 && !tkNow.equals(tkBefore)) {
            lastLogin = "token";
            return true;
        }
        return false;
    }

    public static String login(Context c, String name, String path) {
        String url = urlOf(c, name);
        if (url.length() == 0) {
            return "error: 没有叫「" + name + "」的服务器。先 <mcp list=\"1\"/> 看名字。";
        }
        String p = path == null ? "" : path.trim();
        if (p.length() == 0) {
            return "error: 要写登录地址：<mcp login=\"/login?p=口令\" server=\"" + name + "\"/>";
        }
        String u;
        if (p.indexOf("http") == 0) {
            u = p;
        } else if (p.charAt(0) == '/') {
            u = base(url) + p;
        } else {
            u = base(url) + "/" + p;
        }
        String before = NetKit.cookie(url);
        NetKit.Res r = NetKit.req(u, "GET", null, null, headsOf2(c, url), 15000, false);
        String after = NetKit.cookie(url);
        boolean got = after.length() > 0 && !after.equals(before);
        StringBuilder b = new StringBuilder();
        b.append("登录请求 GET ").append(u).append(" → HTTP ").append(r.code).append('\n');
        b.append("正文前 240 字：").append(clip(r.body, 240)).append('\n');
        b.append(got ? "cookie 已拿到并存到本机：\n" + clip(after, 160) : "cookie 没有变化（这次登录没生效）");
        if (got) {
            String rf = refreshOne(c, name);
            b.append("\n\n[已用新 cookie 重新列工具]\n").append(rf);
        } else {
            b.append("\n\n下一步：① 看一眼上面正文是不是说口令错、② 登录地址可能不是 /login，试试服务器首页 / 或 /auth；"
                    + "③ 服务器要 Bearer 头就 <mcp pw=\"口令\" server=\"" + name + "\"/>。");
        }
        return b.toString();
    }

    static String httpMsg(int code, String body) {
        String h = head(body);
        if (code == 0) {
            return "根本没连上（不是对方拒绝）：检查服务开着没、端口对不对、局域网两台是不是同一网段" + (h.length() > 0 ? "；" + h : "");
        }
        if (code == 401 || code == 403) {
            return "HTTP " + code + "：要鉴权。两条路按顺序试：<mcp login=\"/login?p=口令\" server=\"名\"/>（很多自建服务是 GET 登录接口，会把 cookie 存到本机），或 <mcp pw=\"口令\" server=\"名\"/>（服务器要 Bearer 头）";
        }
        if (code == 404) {
            return "HTTP 404：地址不对，或者会话过期了（已经自动重连过一次）";
        }
        if (code == 405) {
            return "HTTP 405：这个地址不收 POST，可能只支持老的 SSE 端点";
        }
        if (code == 406) {
            return "HTTP 406：对方不接受我们给的 Accept 头";
        }
        if (code == 429) {
            return "HTTP 429：被对方限流了，等一会儿再试";
        }
        if (code >= 500) {
            return "HTTP " + code + "：对方服务器出错了 " + h;
        }
        return "HTTP " + code + "：" + h;
    }

    static Conn conn(String url) {
        return CONNS.computeIfAbsent(url, k -> new Conn());
    }

    static JSONObject capsOut() {
        JSONObject c = new JSONObject();
        try {
            JSONObject roots = new JSONObject();
            roots.put("listChanged", false);
            c.put("roots", roots);
            c.put("sampling", new JSONObject());
        } catch (Throwable t) {
        }
        return c;
    }

    static String handshake(Context ctx, String url, Conn c) {
        c.at = 0;
        c.sid = "";
        JSONObject p = new JSONObject();
        try {
            p.put("protocolVersion", DEF_VER);
            p.put("capabilities", capsOut());
            JSONObject ci = new JSONObject();
            ci.put("name", "tyxy-agent");
            ci.put("version", "1.0");
            p.put("clientInfo", ci);
        } catch (Throwable t) {
        }
        long id = nextId();
        Resp r = post(url, req("initialize", p, id).toString(), headsOf(ctx, url), "", DEF_VER, 20000);
        if (r.sid.length() > 0) {
            c.sid = r.sid;
        }
        JSONObject o = pick(r.body, id);
        if (o == null && htmlish(r.body)) {
            boolean tried = autoLogin(ctx, url);
            if (tried) {
                Resp r2 = post(url, req("initialize", p, id).toString(), headsOf(ctx, url), "", DEF_VER, 20000);
                o = pick(r2.body, id);
                if (o != null && r2.sid.length() > 0) {
                    c.sid = r2.sid;
                }
            }
            if (o == null) {
                return "这台服务器回的是网页（HTTP " + r.code + "，正文是 HTML），不是 MCP 数据。\n" + htmlMsg(url, tried);
            }
        }
        if (o == null) {
            if (r.err.length() > 0) {
                if (r.code == 0) {
                    return "连不上 " + url + "：" + r.err
                            + "（服务没开、端口不对、或局域网不同网段；本机地址要先在那个软件里把服务开着）";
                }
                return httpMsg(r.code, r.body);
            }
            return "握手回应看不懂（可能不是标准 MCP）：" + head(r.body);
        }
        JSONObject er = o.optJSONObject("error");
        if (er != null) {
            return "握手被拒：" + msgOf(er);
        }
        JSONObject res = o.optJSONObject("result");
        if (res == null) {
            return "握手没给 result：" + head(r.body);
        }
        c.ver = res.optString("protocolVersion", DEF_VER);
        c.caps = res.optJSONObject("capabilities");
        JSONObject si = res.optJSONObject("serverInfo");
        if (si != null) {
            c.srvName = si.optString("name", "");
            c.srvVer = si.optString("version", "");
        }
        c.at = System.currentTimeMillis();
        try {
            JSONObject n = new JSONObject();
            n.put("jsonrpc", "2.0");
            n.put("method", "notifications/initialized");
            post(url, n.toString(), headsOf(ctx, url), c.sid, c.ver, 8000);
        } catch (Throwable t) {
        }
        return "";
    }

    static String ensure(Context ctx, String url) {
        Conn c = conn(url);
        if (c.at > 0 && System.currentTimeMillis() - c.at < 1200000L) {
            return "";
        }
        return handshake(ctx, url, c);
    }

    static JSONObject callRpc(Context ctx, String url, String method, JSONObject params, boolean safe, int readMs) {
        String e = ensure(ctx, url);
        if (e.length() > 0) {
            return errObj(-1, "连不上 " + url + "：" + e);
        }
        Conn c = conn(url);
        long id = nextId();
        String body = req(method, params, id).toString();
        Resp r = post(url, body, headsOf(ctx, url), c.sid, c.ver, readMs);
        if (r.err.length() > 0 && r.stage == 0) {
            r = post(url, body, headsOf(ctx, url), c.sid, c.ver, readMs);
        }
        if (r.err.length() > 0 && r.stage == 0) {
            return errObj(-2, r.err + "（检查地址、网络、证书）");
        }
        if (r.err.length() > 0 && r.stage == 1) {
            return errObj(-3, "请求发出去但没送回结果（" + r.err + "），对方可能已经执行，先别自动重试");
        }
        if (r.err.length() > 0 && r.stage == 2) {
            return errObj(-4, r.err + "，对方可能已经执行，先别自动重试");
        }
        if (r.sid.length() > 0) {
            c.sid = r.sid;
        }
        if (r.code == 404 || r.code == 400 || r.code == 406) {
            if (safe) {
                CONNS.remove(url);
                String e2 = ensure(ctx, url);
                if (e2.length() == 0) {
                    long id2 = nextId();
                    Conn c2 = conn(url);
                    Resp r2 = post(url, req(method, params, id2).toString(), headsOf(ctx, url), c2.sid, c2.ver, readMs);
                    if (r2.err.length() == 0 && r2.code < 400) {
                        JSONObject o2 = pick(r2.body, id2);
                        if (o2 != null) {
                            return o2;
                        }
                    }
                }
            }
            return errObj(-5, httpMsg(r.code, r.body));
        }
        if (r.code >= 400) {
            return errObj(-6, httpMsg(r.code, r.body));
        }
        if (htmlish(r.body)) {
            boolean tried = autoLogin(ctx, url);
            if (tried) {
                Resp r2 = post(url, body, headsOf(ctx, url), c.sid, c.ver, readMs);
                if (r2.code > 0 && r2.code < 400) {
                    JSONObject o2 = pick(r2.body, id);
                    if (o2 != null) {
                        return o2;
                    }
                }
            }
            return errObj(-10, htmlMsg(url, tried));
        }
        JSONObject o = pick(r.body, id);
        if (o == null) {
            return errObj(-7, "回应不是 JSON：" + head(r.body));
        }
        return o;
    }

    static JSONObject resultOf(Context ctx, String url, String method, JSONObject params, boolean safe, int readMs) {
        JSONObject o = callRpc(ctx, url, method, params, safe, readMs);
        if (o == null) {
            return errObj(-8, "没有回应");
        }
        JSONObject er = o.optJSONObject("error");
        if (er != null) {
            return errObj(er.optInt("code", -1), msgOf(er));
        }
        JSONObject r = o.optJSONObject("result");
        if (r == null) {
            return errObj(-9, "回应里没有 result");
        }
        return r;
    }

    static boolean capOf(String url, String key) {
        Conn c = conn(url);
        JSONObject cp = c.caps;
        if (cp == null) {
            return true;
        }
        return cp.optJSONObject(key) != null || cp.optBoolean(key, false);
    }

    static String capsBrief(String url) {
        Conn c = conn(url);
        StringBuilder sb = new StringBuilder();
        JSONObject cp = c.caps;
        if (cp != null) {
            Iterator<String> it = cp.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (sb.length() > 0) {
                    sb.append('+');
                }
                sb.append(k);
            }
        }
        return sb.toString();
    }

    public static String refresh(Context c) {
        return refresh(c, "");
    }

    public static String health(Context c) {
        ArrayList<Srv> l = load(c);
        if (l.isEmpty()) {
            return "还没有服务器。先加一台：" + "<mcp add=\"名\" url=\"http://host:port/\" password=\"口令\"/>";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("逐台真测（会真的连一次，不是读缓存）：\n");
        int okN = 0;
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            int before = -1;
            try {
                before = toolsOf(c, s.n).size();
            } catch (Throwable t) {
            }
            long t0 = System.currentTimeMillis();
            String r = refresh(c, s.n);
            long ms = System.currentTimeMillis() - t0;
            int after = -1;
            try {
                after = toolsOf(c, s.n).size();
            } catch (Throwable t) {
            }
            boolean good = r != null && (r.indexOf("个工具") >= 0 || r.indexOf("工具数") >= 0
                    || (after >= 0 && (after > 0 || before > 0)));
            if (good) {
                okN++;
            }
            sb.append(i + 1).append(") ").append(s.n).append(" - ").append(good ? "通" : "不通")
                    .append("，").append(ms).append(" 毫秒，工具 ").append(before < 0 ? "?" : String.valueOf(before))
                    .append(" -> ").append(after < 0 ? "?" : String.valueOf(after)).append("\n");
            sb.append("   ").append(r == null ? "（无返回）" : r.replace("\n", "\n   ")).append("\n");
        }
        sb.append("\n合计 ").append(l.size()).append(" 台，通 ").append(okN).append(" 台。");
        if (okN == 0) {
            sb.append("\n全不通的处理顺序：1) 确认服务进程在跑（<exec>ps -ef|grep 端口</exec>，或用 <http url=\"http://127.0.0.1:端口/\" heads=\"1\"/> 看状态行）；"
                    + "2) 口令用 <mcp pw=\"新口令\" server=\"名\"/>；3) 地址换局域网 IP 再试；4) <mcp diag=\"1\"/> 看形态识别对不对。");
        } else if (okN < l.size()) {
            sb.append("\n不通的那几台先 <mcp diag=\"名\"/> 看它把地址识别成什么形态。");
        }
        return sb.toString();
    }

    static ArrayList<String> toolsOf(Context c, String name) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            org.json.JSONArray all = cached(c);
            String pfx = name == null || name.length() == 0 ? "" : name + "/";
            for (int i = 0; i < all.length(); i++) {
                String t = all.optString(i, "");
                if (pfx.length() == 0 || t.indexOf(pfx) == 0) {
                    out.add(t);
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static String refreshOne(Context c, String name) {
        return refresh(c, name == null ? "" : name.trim());
    }

    public static String refresh(Context c, String only) {
        ArrayList<Srv> l = load(c);
        if (l.isEmpty()) {
            return "还没加服务器。点「＋ 加一个服务器」填名称和地址。";
        }
        boolean single = only != null && only.length() > 0;
        JSONArray keep = new JSONArray();
        if (single) {
            JSONArray old = cached(c);
            for (int i = 0; i < old.length(); i++) {
                JSONObject o = old.optJSONObject(i);
                if (o == null || !only.equals(o.optString("s", ""))) {
                    if (o != null) {
                        keep.put(o);
                    }
                }
            }
        }
        JSONArray all = new JSONArray();
        StringBuilder sb = new StringBuilder();
        int hitN = 0;
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            if (single && !only.equals(s.n)) {
                continue;
            }
            hitN++;
            CONNS.remove(s.u);
            long t0 = System.currentTimeMillis();
            if (!"http".equals(s.t)) {
                String e = handshake(c, s.u, conn(s.u));
                if (e.length() > 0) {
                    String[] hit = new String[]{"", ""};
                    JSONArray ha = httpProbe(c, s.u, hit);
                    if (ha != null) {
                        s.t = "http";
                        s.hid = hit[0];
                        s.e = "";
                        String r2 = fillHttp(s, ha, all);
                        s.c = "自定接口|" + ha.length() + " 个方法";
                        sb.append("· ").append(s.n).append("：").append(ha.length())
                                .append(" 个方法（不是标准 MCP，按自定 HTTP 接口接上了）　")
                                .append(System.currentTimeMillis() - t0).append("ms\n");
                        if (r2.length() > 0) {
                            sb.append("  ").append(r2).append("\n");
                        }
                        continue;
                    }
                    s.t = "";
                    s.c = "";
                    s.e = e + (hit[1].length() > 0 ? "\n  自定接口也试了：" + hit[1] : "");
                    sb.append("· ").append(s.n).append("：连不上\n  ").append(s.e).append("\n");
                    continue;
                }
                s.t = "mcp";
            } else {
                String[] hit = new String[]{"", ""};
                JSONArray ha = httpProbe(c, s.u, hit);
                if (ha == null) {
                    s.t = "";
                    s.e = "自定接口读不到方法清单：" + hit[1];
                    sb.append("· ").append(s.n).append("：").append(s.e).append("\n");
                    continue;
                }
                s.hid = hit[0];
                String r2 = fillHttp(s, ha, all);
                s.c = "自定接口|" + ha.length() + " 个方法";
                s.e = "";
                sb.append("· ").append(s.n).append("：").append(ha.length()).append(" 个方法　")
                        .append(System.currentTimeMillis() - t0).append("ms\n");
                if (r2.length() > 0) {
                    sb.append("  ").append(r2).append("\n");
                }
                continue;
            }
            long ms = System.currentTimeMillis() - t0;
            JSONArray ts = fetchTools(c, s.u);
            if (ts == null) {
                s.t = "";
                s.e = "握手成功但读不到工具列表";
                sb.append("· ").append(s.n).append("：握手成功但读不到工具\n");
                continue;
            }
            int cnt = 0;
            for (int k = 0; k < ts.length(); k++) {
                JSONObject t = ts.optJSONObject(k);
                if (t == null) {
                    continue;
                }
                JSONObject en = new JSONObject();
                try {
                    en.put("s", s.n);
                    en.put("n", t.optString("name", ""));
                    en.put("d", t.optString("description", ""));
                    JSONObject sc = t.optJSONObject("inputSchema");
                    en.put("sc", sc == null ? new JSONObject() : sc);
                } catch (Throwable t2) {
                }
                all.put(en);
                cnt++;
            }
            s.t = String.valueOf(cnt);
            s.e = "";
            int rn = -1;
            int pn = -1;
            if (capOf(s.u, "resources")) {
                JSONArray rs = fetchList(c, s.u, "resources/list", "resources");
                rn = rs == null ? -1 : rs.length();
            }
            if (capOf(s.u, "prompts")) {
                JSONArray ps = fetchList(c, s.u, "prompts/list", "prompts");
                pn = ps == null ? -1 : ps.length();
            }
            s.c = capsBrief(s.u) + (rn >= 0 ? "|res:" + rn : "") + (pn >= 0 ? "|pr:" + pn : "");
            Conn cc = conn(s.u);
            sb.append("· ").append(s.n).append("：").append(cnt).append(" 个工具");
            if (rn >= 0) {
                sb.append("，").append(rn).append(" 个资源");
            }
            if (pn >= 0) {
                sb.append("，").append(pn).append(" 个模板");
            }
            sb.append("　").append(ms).append("ms　协议 ").append(cc.ver);
            if (cc.srvName.length() > 0) {
                sb.append("　服务端 ").append(cc.srvName).append(" ").append(cc.srvVer);
            }
            sb.append("\n");
        }
        save(c, l);
        JSONArray merged;
        if (single) {
            merged = keep;
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.optJSONObject(i);
                if (o != null) {
                    merged.put(o);
                }
            }
        } else {
            merged = all;
        }
        sp(c).edit().putString(CACHE, merged.toString()).putLong(CACHE_AT, System.currentTimeMillis()).apply();
        if (single && hitN == 0) {
            return "没有叫 " + only + " 的服务器。现在有：\n" + listText(c);
        }
        sb.append("\n共 ").append(merged.length()).append(" 个外部工具。AI 用 <mcp server=\"名\" tool=\"工具名\">{参数}</mcp> 调。");
        if (single) {
            sb.append("\n[这次只刷了 ").append(only).append("，其他服务器的缓存没动]");
        }
        return sb.toString();
    }

    static String fillHttp(Srv s, JSONArray ha, JSONArray all) {
        int bad = 0;
        for (int k = 0; k < ha.length(); k++) {
            String nm = "";
            String ds = "";
            Object e = ha.opt(k);
            if (e instanceof String) {
                nm = String.valueOf(e);
            } else if (e instanceof JSONObject) {
                nm = nameOf((JSONObject) e);
                ds = descOf((JSONObject) e);
            }
            if (nm.length() == 0) {
                bad++;
                continue;
            }
            JSONObject en = new JSONObject();
            try {
                en.put("s", s.n);
                en.put("n", nm);
                en.put("d", ds.length() == 0 ? ("自定接口方法 " + nm) : ds);
                en.put("sc", new JSONObject("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":true}"));
            } catch (Throwable t) {
            }
            all.put(en);
        }
        return bad > 0 ? "有 " + bad + " 项读不出方法名，已跳过" : "";
    }

    static JSONArray fetchTools(Context c, String url) {
        JSONArray out = new JSONArray();
        String cursor = "";
        for (int page = 0; page < 6; page++) {
            JSONObject p = new JSONObject();
            try {
                if (cursor.length() > 0) {
                    p.put("cursor", cursor);
                }
            } catch (Throwable t) {
            }
            JSONObject r = resultOf(c, url, "tools/list", p, true, 25000);
            if (r.has("error")) {
                return page == 0 ? null : out;
            }
            JSONArray ts = r.optJSONArray("tools");
            for (int i = 0; ts != null && i < ts.length(); i++) {
                JSONObject o = ts.optJSONObject(i);
                if (o != null) {
                    out.put(o);
                }
            }
            cursor = r.optString("nextCursor", "");
            if (cursor.length() == 0) {
                break;
            }
        }
        return out;
    }

    static JSONArray fetchList(Context c, String url, String method, String key) {
        JSONArray out = new JSONArray();
        String cursor = "";
        for (int page = 0; page < 4; page++) {
            JSONObject p = new JSONObject();
            try {
                if (cursor.length() > 0) {
                    p.put("cursor", cursor);
                }
            } catch (Throwable t) {
            }
            JSONObject r = resultOf(c, url, method, p, true, 25000);
            if (r.has("error")) {
                return page == 0 ? null : out;
            }
            JSONArray arr = r.optJSONArray(key);
            for (int i = 0; arr != null && i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    out.put(o);
                }
            }
            cursor = r.optString("nextCursor", "");
            if (cursor.length() == 0) {
                break;
            }
        }
        return out;
    }

    public static void clearCache(Context c) {
        try {
            sp(c).edit().remove(CACHE).putLong(CACHE_AT, 0L).apply();
        } catch (Throwable t) {
        }
    }

    public static void clearCache(Context c, String name) {
        try {
            JSONArray all = cached(c);
            JSONArray keep = new JSONArray();
            String pfx = name == null ? "" : name;
            for (int i = 0; i < all.length(); i++) {
                String t = all.optString(i, "");
                if (pfx.length() > 0 && t.startsWith(pfx + "/")) {
                    continue;
                }
                keep.put(t);
            }
            sp(c).edit().putString(CACHE, keep.toString()).apply();
        } catch (Throwable t) {
        }
    }

    public static String healthOf(Context c, String name) {
        ArrayList<Srv> l = load(c);
        Srv hit = null;
        for (int i = 0; i < l.size(); i++) {
            if (name != null && name.length() > 0
                    && (l.get(i).n.equals(name) || l.get(i).u.indexOf(name) >= 0)) {
                hit = l.get(i);
                break;
            }
        }
        if (hit == null) {
            return "没有叫「" + name + "」的服务器。先 <mcp list=\"1\"/> 看真名。";
        }
        int n = 0;
        try {
            n = toolsOf(c, hit.n).size();
        } catch (Throwable t) {
            n = -1;
        }
        StringBuilder b = new StringBuilder();
        b.append("「").append(hit.n).append("」地址 ").append(hit.u)
                .append("，工具 ").append(n < 0 ? "?" : String.valueOf(n)).append(" 个");
        String ck = NetKit.cookie(hit.u);
        b.append(ck != null && ck.length() > 0 ? "，cookie 已存" : "，没有 cookie");
        if (hit.e != null && hit.e.length() > 0) {
            b.append("，上次错误：").append(hit.e);
        }
        if (n == 0) {
            b.append("\n一个工具都没有：先 <mcp refresh=\"").append(hit.n).append("\"/> 重扫；还是 0 就 <mcp diag=\"")
                    .append(hit.n).append("\"/> 看地址形态，或 <mcp login=\"/login?p=口令\" server=\"").append(hit.n).append("\"/> 登录。");
        }
        return b.toString();
    }

    public static JSONArray cached(Context c) {
        try {
            return new JSONArray(sp(c).getString(CACHE, "[]"));
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    public static String offKey(String server, String tool) {
        return server + "/" + tool;
    }

    public static boolean off(Context c, String server, String tool) {
        String s = sp(c).getString(OFF, "");
        return s.length() > 0 && ("," + s + ",").indexOf("," + offKey(server, tool) + ",") >= 0;
    }

    public static void toggle(Context c, String server, String tool) {
        String key = offKey(server, tool);
        String s = sp(c).getString(OFF, "");
        String all = "," + s + ",";
        if (all.indexOf("," + key + ",") >= 0) {
            all = all.replace("," + key + ",", ",");
        } else {
            all = all + key + ",";
        }
        while (all.indexOf(",,") >= 0) {
            all = all.replace(",,", ",");
        }
        if (all.startsWith(",")) {
            all = all.substring(1);
        }
        if (all.endsWith(",")) {
            all = all.substring(0, all.length() - 1);
        }
        sp(c).edit().putString(OFF, all).apply();
    }

    public static String autoRefresh(final Context c) {
        ArrayList<Srv> l = load(c);
        if (l.isEmpty()) {
            return "none";
        }
        long t = cachedAt(c);
        if (t > 0 && System.currentTimeMillis() - t < 21600000L) {
            return "fresh";
        }
        Pool.bg(new Runnable() {
            public void run() {
                try {
                    refresh(c);
                } catch (Throwable t2) {
                }
            }
        }, "tyxy-mcp-auto").start();
        return "started";
    }

    public static long cachedAt(Context c) {
        return sp(c).getLong(CACHE_AT, 0);
    }

    public static String age(Context c) {
        long t = cachedAt(c);
        if (t == 0) {
            return "还没刷新过";
        }
        long d = System.currentTimeMillis() - t;
        if (d < 60000) {
            return "刚刚刷新";
        }
        if (d < 3600000) {
            return (d / 60000) + " 分钟前刷新";
        }
        if (d < 86400000L) {
            return (d / 3600000) + " 小时前刷新";
        }
        return (d / 86400000L) + " 天前刷新";
    }

    public static String cacheText(Context c) {
        JSONArray a = cached(c);
        StringBuilder sb = new StringBuilder();
        sb.append("工具缓存 ").append(a.length()).append(" 个，").append(age(c)).append("\n");
        java.util.LinkedHashMap<String, Integer> m = new java.util.LinkedHashMap<String, Integer>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String sn = o.optString("s", "?");
            Integer n = m.get(sn);
            m.put(sn, Integer.valueOf(n == null ? 1 : n.intValue() + 1));
        }
        for (java.util.Map.Entry<String, Integer> e : m.entrySet()) {
            sb.append("· ").append(e.getKey()).append("：").append(e.getValue()).append(" 个\n");
        }
        sb.append("\n刷新全部：<mcp refresh=\"1\"/>　只刷一台：<mcp refresh=\"服务器名\"/>　停用某工具：<mcp off=\"工具名\" server=\"服务器名\"/>");
        return sb.toString();
    }

    public static String offList(Context c) {
        String s = sp(c).getString(OFF, "");
        if (s.length() == 0) {
            return "没有停用的工具。停用：<mcp off=\"工具名\" server=\"服务器名\"/>；恢复：<mcp on=\"工具名\" server=\"服务器名\"/>";
        }
        return "已停用的工具：\n" + s.replace(",", "\n");
    }

    public static String setPw(Context c, String name, String pw) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            if (s.n.equals(name)) {
                String h9 = pw == null ? "" : pw.trim();
                if (h9.length() > 0 && h9.indexOf(':') < 0) {
                    h9 = "Authorization: Bearer " + h9;
                }
                s.h = h9;
                s.e = "";
                save(c, l);
                CONNS.remove(s.u);
                return "改了 " + name + " 的口令，缓存已清，正在重连。\n" + refreshOne(c, name);
            }
        }
        return "没有叫 " + name + " 的服务器。现在有：\n" + listText(c);
    }

    public static String diag(Context c) {
        ArrayList<Srv> l = load(c);
        StringBuilder sb = new StringBuilder();
        sb.append("缓存的工具清单：").append(cached(c).length()).append(" 个，").append(age(c)).append("\n\n");
        if (l.isEmpty()) {
            sb.append("还没有服务器。\n");
            return sb.toString();
        }
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            Conn cn = CONNS.get(s.u);
            sb.append("[").append(s.n).append("]\n");
            sb.append("地址：").append(s.u).append("\n");
            String form = "http".equals(s.t) ? "自定 HTTP 接口（/methods + /call）"
                    : ("mcp".equals(s.t) ? "标准 MCP" : "未探测");
            sb.append("形态：").append(form).append("\n");
            if (s.hid != null && s.hid.length() > 0) {
                sb.append("实际端点：").append(s.hid).append("/methods 与 ").append(s.hid).append("/call\n");
            }
            String cnt3 = s.t.length() == 0 ? "未刷新"
                    : ("http".equals(s.t) ? s.c.replace("自定接口|", "") : s.t);
            sb.append("工具数：").append(cnt3).append("\n");
            String hh = s.h == null ? "" : s.h.trim();
            sb.append("鉴权：").append(hh.length() == 0 ? "没填（对方要口令会回 401）"
                    : (hh.indexOf(':') > 0 ? "自定义请求头 " + (hh.indexOf("Bearer") >= 0 ? "Bearer ***" : "***")
                    : "口令（自动加成 Bearer ***）")).append("\n");
            if (cn == null) {
                sb.append("会话：这个进程里还没握手过\n");
            } else {
                sb.append("会话：").append(cn.sid.length() == 0 ? "对方不要求" : "有");
                sb.append("　协议：").append(cn.ver);
                sb.append("\n服务端：").append(cn.srvName.length() == 0 ? "没报" : cn.srvName + " " + cn.srvVer);
                long d = cn.at == 0 ? 0 : (System.currentTimeMillis() - cn.at) / 1000;
                sb.append("　上次握手：").append(d == 0 ? "从未" : d + " 秒前").append("\n");
            }
            if (s.e.length() > 0) {
                sb.append("上次错误：").append(s.e).append("\n");
            }
            if (i == 0) {
                Map<String, String> hd = headsOf2(c, s.u);
                String g0 = base(s.u) + "/methods";
                String r0 = getText(g0, hd, 6000);
                int c0 = codeOf(r0);
                sb.append("自检 GET ").append(g0).append(" → ").append(c0 == 0 ? "没连上（" + clip(bodyOf(r0), 100) + "）" : ("HTTP " + c0));
                sb.append("\n");
            }
            sb.append("\n");
        }
        sb.append("握手 20 分钟自动重来；HTTP 404/400/406 会自动重连再试一次；工具调用不自动重试，怕重复执行。");
        return sb.toString();
    }

    public static String resourceList(Context c) {
        ArrayList<Srv> l = load(c);
        if (l.isEmpty()) {
            return "还没加服务器。";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            sb.append("[").append(s.n).append("] ");
            if (!capOf(s.u, "resources")) {
                sb.append("这个服务器没声明支持资源\n");
                continue;
            }
            JSONArray rs = fetchList(c, s.u, "resources/list", "resources");
            if (rs == null) {
                sb.append("读不到资源列表\n");
                continue;
            }
            if (rs.length() == 0) {
                sb.append("没有资源\n");
                continue;
            }
            sb.append(rs.length()).append(" 个\n");
            for (int k = 0; k < rs.length() && k < 60; k++) {
                JSONObject r = rs.optJSONObject(k);
                if (r == null) {
                    continue;
                }
                sb.append("- ").append(r.optString("uri")).append("  ").append(r.optString("name", ""));
                String d = r.optString("description", "");
                if (d.length() > 0) {
                    sb.append("：").append(clip(d, 40));
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    public static String resourceRead(Context c, String server, String uri) {
        String url = urlOf(c, server);
        if (url.length() == 0) {
            return "error: 没有叫「" + server + "」的服务器";
        }
        JSONObject p = new JSONObject();
        try {
            p.put("uri", uri);
        } catch (Throwable t) {
        }
        JSONObject r = resultOf(c, url, "resources/read", p, true, 40000);
        if (r.has("error")) {
            return "error: " + r.optJSONObject("error").optString("message", "对方报错");
        }
        JSONArray cs = r.optJSONArray("contents");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; cs != null && i < cs.length(); i++) {
            JSONObject it = cs.optJSONObject(i);
            if (it == null) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            String tx = it.optString("text", "");
            if (tx.length() == 0) {
                String bl = it.optString("blob", "");
                if (bl.length() > 0) {
                    tx = "[二进制 " + it.optString("mimeType", "未知类型") + "，" + bl.length() + " 字符 base64]";
                }
            }
            sb.append("uri=").append(it.optString("uri")).append('\n').append(tx);
        }
        if (sb.length() == 0) {
            return "error: 这个地址没有内容";
        }
        return clip(sb.toString(), 6000);
    }

    public static String promptList(Context c, String server) {
        ArrayList<Srv> l = load(c);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Srv s = l.get(i);
            if (server != null && server.length() > 0 && !s.n.equals(server)) {
                continue;
            }
            sb.append("[").append(s.n).append("] ");
            if (!capOf(s.u, "prompts")) {
                sb.append("这个服务器没声明支持提示词模板\n");
                continue;
            }
            JSONArray ps = fetchList(c, s.u, "prompts/list", "prompts");
            if (ps == null) {
                sb.append("读不到模板列表\n");
                continue;
            }
            if (ps.length() == 0) {
                sb.append("没有模板\n");
                continue;
            }
            sb.append(ps.length()).append(" 个\n");
            for (int k = 0; k < ps.length() && k < 40; k++) {
                JSONObject r = ps.optJSONObject(k);
                if (r == null) {
                    continue;
                }
                sb.append("- ").append(r.optString("name")).append("  ").append(clip(r.optString("description", ""), 50));
                JSONArray ar = r.optJSONArray("arguments");
                if (ar != null && ar.length() > 0) {
                    sb.append("  参数：");
                    for (int j = 0; j < ar.length(); j++) {
                        JSONObject a = ar.optJSONObject(j);
                        if (a != null) {
                            sb.append(a.optString("name"));
                            if (a.optBoolean("required", false)) {
                                sb.append("(必填)");
                            }
                            sb.append(' ');
                        }
                    }
                }
                sb.append('\n');
            }
        }
        if (sb.length() == 0) {
            return "没有叫「" + server + "」的服务器";
        }
        return sb.toString();
    }

    public static String promptGet(Context c, String server, String name, String args) {
        String url = urlOf(c, server);
        if (url.length() == 0) {
            return "error: 没有叫「" + server + "」的服务器";
        }
        JSONObject p = new JSONObject();
        try {
            p.put("name", name);
            JSONObject a = null;
            if (args != null && args.trim().length() > 0) {
                try {
                    a = new JSONObject(args.trim());
                } catch (Throwable t) {
                    a = new JSONObject();
                }
            }
            p.put("arguments", a == null ? new JSONObject() : a);
        } catch (Throwable t) {
        }
        JSONObject r = resultOf(c, url, "prompts/get", p, true, 40000);
        if (r.has("error")) {
            return "error: " + r.optJSONObject("error").optString("message", "对方报错");
        }
        JSONArray ms = r.optJSONArray("messages");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; ms != null && i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            if (m == null) {
                continue;
            }
            JSONObject ct = m.optJSONObject("content");
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append("[").append(m.optString("role", "?")).append("] ");
            sb.append(ct == null ? "" : ct.optString("text", ""));
        }
        if (sb.length() == 0) {
            return "error: 这个模板没有内容";
        }
        return clip(sb.toString(), 6000);
    }

    static String urlOf(Context c, String server) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).n.equals(server)) {
                return l.get(i).u;
            }
        }
        return "";
    }

    static JSONObject schemaOf(Context c, String server, String tool) {
        JSONArray a = cached(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && o.optString("s").equals(server) && o.optString("n").equals(tool)) {
                return o.optJSONObject("sc");
            }
        }
        return null;
    }

    static String similar(Context c, String server, String tool) {
        JSONArray a = cached(c);
        String best = "";
        int bs = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || !o.optString("s").equals(server)) {
                continue;
            }
            String n = o.optString("n");
            int s = 0;
            if (n.equalsIgnoreCase(tool)) {
                s = 100;
            } else if (n.toLowerCase(java.util.Locale.US).indexOf(tool.toLowerCase(java.util.Locale.US)) >= 0 || tool.toLowerCase(java.util.Locale.US).indexOf(n.toLowerCase(java.util.Locale.US)) >= 0) {
                s = 60;
            } else {
                int m = 0;
                int lim = Math.min(n.length(), tool.length());
                for (int k = 0; k < lim; k++) {
                    if (n.charAt(k) == tool.charAt(k)) {
                        m++;
                    }
                }
                if (lim > 0 && m * 10 / lim >= 6) {
                    s = m;
                }
            }
            if (s > bs) {
                bs = s;
                best = n;
            }
        }
        return best;
    }

    public static String listText(Context c) {
        return listText(c, false);
    }

    public static String listText(Context c, boolean full) {
        ArrayList<Srv> l = load(c);
        JSONArray a = cached(c);
        StringBuilder sb = new StringBuilder();
        if (l.isEmpty()) {
            return "还没加服务器。到设置里「MCP 工具」加名称和地址。";
        }
        if (!full) {
            sb.append("tools ").append(a.length()).append(" on ").append(l.size()).append(" server(s), ").append(age(c)).append(". Copy these names exactly, never guess one:\n");
            int shown = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                if (off(c, o.optString("s"), o.optString("n"))) {
                    continue;
                }
                sb.append(o.optString("s")).append('/').append(o.optString("n")).append('\n');
                shown++;
            }
            sb.append("--\nCall one: ‹mcp server=\"NAME\" tool=\"TOOL\"›{json args}‹/mcp›. Missing args are reported back, so you can call first and refine. Full schema with descriptions: mcp list=\"full\".");
            if (shown == 0) {
                sb.append("\n清单是空的：去「MCP 工具」点「刷新全部工具」，或者 <mcp diag=\"1\"/> 看为什么连不上。");
            }
            return sb.toString();
        }
        sb.append("服务器 ").append(l.size()).append(" 个，工具 ").append(a.length()).append(" 个（").append(age(c)).append("）：\n");
        String cur = "";
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String sn = o.optString("s", "");
            if (off(c, sn, o.optString("n"))) {
                continue;
            }
            if (!sn.equals(cur)) {
                cur = sn;
                sb.append("\n[").append(sn).append("]\n");
            }
            sb.append("- ").append(o.optString("n"));
            String d = o.optString("d", "");
            if (d.length() > 0) {
                sb.append("：").append(clip(d, 50));
            }
            JSONObject sc = o.optJSONObject("sc");
            JSONObject pr = sc == null ? null : sc.optJSONObject("properties");
            JSONArray rq = sc == null ? null : sc.optJSONArray("required");
            if (pr != null) {
                sb.append("  参数：");
                Iterator<String> it = pr.keys();
                while (it.hasNext()) {
                    String pn = it.next();
                    boolean need = false;
                    for (int j = 0; rq != null && j < rq.length(); j++) {
                        if (pn.equals(rq.optString(j))) {
                            need = true;
                        }
                    }
                    sb.append(pn).append(need ? "(必填) " : " ");
                }
            }
            sb.append('\n');
        }
        if (a.length() == 0) {
            sb.append("\n还没有工具清单，去「MCP 工具」点「刷新全部工具」。");
        }
        return sb.toString();
    }

    public static String text(Context c) {
        JSONArray a = cached(c);
        if (a.length() == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) {
                continue;
            }
            if (off(c, o.optString("s"), o.optString("n"))) {
                continue;
            }
            if (n >= 70) {
                continue;
            }
            sb.append("- ").append(o.optString("s")).append('/').append(o.optString("n")).append('\n');
            n++;
        }
        if (a.length() > 70) {
            sb.append("… and ").append(a.length() - 70).append(" more, see mcp list=\"full\"");
        }
        return sb.toString();
    }

    static String argHint(Context c, String server, String tool, JSONObject args) {
        JSONObject sc = schemaOf(c, server, tool);
        if (sc == null) {
            return "";
        }
        JSONArray rq = sc.optJSONArray("required");
        if (rq == null || rq.length() == 0) {
            return "";
        }
        StringBuilder miss = new StringBuilder();
        for (int i = 0; i < rq.length(); i++) {
            String k = rq.optString(i);
            if (k.length() == 0) {
                continue;
            }
            if (args == null || !args.has(k)) {
                if (miss.length() > 0) {
                    miss.append('、');
                }
                miss.append(k);
            }
        }
        if (miss.length() == 0) {
            return "";
        }
        return "error: 少必填参数 " + miss + "。这个工具要的参数：\n" + clip(sc.toString(), 1200);
    }

    static String render(JSONObject r) {
        StringBuilder sb = new StringBuilder();
        JSONArray cs = r.optJSONArray("content");
        for (int i = 0; cs != null && i < cs.length(); i++) {
            JSONObject it = cs.optJSONObject(i);
            if (it == null) {
                continue;
            }
            String ty = it.optString("type", "");
            if (sb.length() > 0) {
                sb.append('\n');
            }
            if ("text".equals(ty)) {
                sb.append(it.optString("text", ""));
            } else if ("image".equals(ty) || "audio".equals(ty)) {
                String d = it.optString("data", "");
                sb.append("image".equals(ty) ? "[图片 " : "[音频 ")
                        .append(it.optString("mimeType", "未知类型")).append("，约 ")
                        .append((d.length() * 3) / 4).append(" 字节]");
            } else if ("resource".equals(ty)) {
                JSONObject rs = it.optJSONObject("resource");
                if (rs == null) {
                    sb.append("[资源]");
                } else {
                    String tx = rs.optString("text", "");
                    sb.append("资源 ").append(rs.optString("uri"));
                    if (tx.length() > 0) {
                        sb.append("：\n").append(tx);
                    } else {
                        sb.append("（").append(rs.optString("mimeType", "二进制")).append("）");
                    }
                }
            } else if ("resource_link".equals(ty)) {
                sb.append("资源链接 ").append(it.optString("name", "")).append(" ").append(it.optString("uri", ""));
            } else {
                sb.append("[").append(ty).append("] ").append(clip(it.toString(), 300));
            }
        }
        if (sb.length() == 0) {
            JSONObject st = r.optJSONObject("structuredContent");
            if (st != null) {
                sb.append(st.toString());
            } else {
                sb.append(r.toString());
            }
        }
        return sb.toString();
    }

    static String tOf(Context c, String server) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).n.equals(server)) {
                return l.get(i).t == null ? "" : l.get(i).t;
            }
        }
        return "";
    }

    static String hidOf(Context c, String server) {
        ArrayList<Srv> l = load(c);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).n.equals(server)) {
                return l.get(i).hid == null ? "" : l.get(i).hid;
            }
        }
        return "";
    }

    static String httpCall(Context c, String server, String url, String tool, JSONObject a) {
        String b = hidOf(c, server);
        String cp = "/call";
        if (b.indexOf('|') > 0) {
            int bar = b.indexOf('|');
            cp = b.substring(bar + 1);
            b = b.substring(0, bar);
        }
        if (b.length() == 0) {
            b = base(url);
        }
        Map<String, String> hd = headsOf2(c, b);
        if (hd.isEmpty()) {
            hd = headsOf2(c, url);
        }
        JSONObject p = new JSONObject();
        try {
            p.put("m", tool);
            p.put("p", a == null ? new JSONObject() : a);
        } catch (Throwable t) {
        }
        String ep = b + cp;
        Resp r = post(ep, p.toString(), hd, "", "", 180000);
        if (r.code >= 400) {
            return "error: " + httpMsg(r.code, r.body) + "\n  刚才 POST 的是 " + ep
                    + "，正文 " + clip(p.toString(), 160) + "；口令在设置里那个服务器的高级请求头写 Authorization: Bearer 口令";
        }
        if (r.code == 0) {
            return "error: 连不上 " + ep + "：" + r.err + "（手机本机服务要先把它开着；局域网地址要两台在同一网段）";
        }
        String t = r.body == null ? "" : r.body.trim();
        if (t.length() == 0) {
            return "error: 对方回了 HTTP " + r.code + "，正文是空的\n  刚才 POST 的是 " + ep;
        }
        if (htmlish(t)) {
            boolean tried = autoLogin(c, ep);
            if (tried) {
                Resp r2 = post(ep, p.toString(), hd, "", "", 180000);
                String t2 = r2.body == null ? "" : r2.body.trim();
                if (r2.code > 0 && r2.code < 400 && t2.length() > 0 && !htmlish(t2)) {
                    return t2;
                }
            }
            return "error: " + htmlMsg(ep, tried) + "\n  刚才 POST 的是 " + ep + "，正文 " + clip(p.toString(), 160);
        }
        String low = t.toLowerCase(java.util.Locale.US);
        boolean maybeKey = (low.indexOf("unknown method") >= 0 || low.indexOf("no such method") >= 0
                || t.indexOf("方法不存在") >= 0 || t.indexOf("未知方法") >= 0 || t.indexOf("缺少") >= 0)
                && r.code < 400;
        if (maybeKey) {
            JSONObject p2 = new JSONObject();
            try {
                p2.put("method", tool);
                p2.put("params", a == null ? new JSONObject() : a);
            } catch (Throwable t3) {
            }
            Resp r2 = post(ep, p2.toString(), hd, "", "", 60000);
            if (r2.code > 0 && r2.code < 400 && r2.body != null && r2.body.trim().length() > 0
                    && r2.body.indexOf("unknown") < 0) {
                return clip(r2.body.trim(), 6000);
            }
        }
        if (r.code == 401 || r.code == 403) {
            return "error: " + httpMsg(r.code, t);
        }
        Object o = null;
        try {
            o = new JSONTokener(t).nextValue();
        } catch (Throwable t2) {
            return clip(t, 6000);
        }
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            Object ok = j.opt("ok");
            if (ok != null && !Boolean.valueOf(String.valueOf(ok)).booleanValue() && !"1".equals(String.valueOf(ok))) {
                String m = j.optString("msg", "");
                if (m.length() == 0) {
                    m = j.optString("error", "");
                }
                if (m.length() == 0) {
                    m = j.optString("message", "");
                }
                return "error(对方说失败): " + (m.length() > 0 ? m : clip(t, 800));
            }
        }
        return clip(t, 6000);
    }

    public static String call(Context c, String server, String tool, String args) {
        if (off(c, server, tool)) {
            return "error: " + server + "/" + tool + " 被你在设置里关掉了，要用先在「MCP 工具 → 管理单个工具」里打开";
        }
        String url = urlOf(c, server);
        if (url.length() == 0) {
            return "error: 没有叫「" + server + "」的 MCP 服务器。先到设置里加，或者去「MCP 工具」刷新。";
        }
        if (cached(c).length() > 0 && schemaOf(c, server, tool) == null) {
            String sim = similar(c, server, tool);
            return "error: 「" + server + "」没有叫 " + tool + " 的工具。" + (sim.length() > 0 ? "是不是 " + sim + "？" : "")
                    + "\n现有：\n" + text(c);
        }
        JSONObject a = new JSONObject();
        if (args != null && args.trim().length() > 0) {
            try {
                a = new JSONObject(args.trim());
            } catch (Throwable t) {
                return "error: 参数不是合法 JSON：" + clip(args, 120);
            }
        }
        String miss = argHint(c, server, tool, a);
        if (miss.length() > 0) {
            return miss;
        }
        if ("http".equals(tOf(c, server))) {
            return httpCall(c, server, url, tool, a);
        }
        JSONObject p = new JSONObject();
        try {
            p.put("name", tool);
            p.put("arguments", a);
        } catch (Throwable t) {
        }
        JSONObject o = callRpc(c, url, "tools/call", p, false, 180000);
        JSONObject er = o.optJSONObject("error");
        if (er != null) {
            return "error: " + msgOf(er);
        }
        JSONObject r = o.optJSONObject("result");
        if (r == null) {
            return "error: 回应里没有 result";
        }
        boolean bad = r.optBoolean("isError", false);
        String out = render(r);
        if (out.length() == 0) {
            out = "（对方没有返回内容）";
        }
        return (bad ? "error(对方说失败): " : "") + clip(out, 6000);
    }
}
