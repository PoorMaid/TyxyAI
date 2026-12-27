package com.tyxy.agent;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class NetKit {

    public static class Res {
        public int code;
        public String body = "";
        public String heads = "";
        public String err = "";
        public String url = "";
    }

    static final HashMap<String, String> JAR = new HashMap<String, String>();
    static volatile String TOKEN = "";
    static android.content.Context ctx;
    static boolean loaded;

    public static synchronized void bind(android.content.Context c) {
        if (c == null) {
            return;
        }
        ctx = c.getApplicationContext();
        load();
    }

    static synchronized void load() {
        if (loaded || ctx == null) {
            return;
        }
        loaded = true;
        try {
            android.content.SharedPreferences sp = Cfg.p(ctx);
            String j = sp.getString("netjar", "");
            if (j.length() > 0) {
                String[] ls = j.split("\n");
                for (int i = 0; i < ls.length; i++) {
                    int k = ls[i].indexOf('\u0001');
                    if (k > 0 && k + 1 < ls[i].length()) {
                        JAR.put(ls[i].substring(0, k), ls[i].substring(k + 1));
                    }
                }
            }
            String tk = sp.getString("nettoken", "");
            if (tk.length() > 0) {
                TOKEN = tk;
            }
        } catch (Throwable t) {
        }
    }

    static synchronized void jsave() {
        if (ctx == null) {
            return;
        }
        try {
            StringBuilder b = new StringBuilder();
            Iterator<String> it = JAR.keySet().iterator();
            while (it.hasNext()) {
                String k = it.next();
                String v = JAR.get(k);
                if (k == null || v == null) {
                    continue;
                }
                if (b.length() > 0) {
                    b.append('\n');
                }
                b.append(k).append('\u0001').append(v);
            }
            Cfg.p(ctx).edit().putString("netjar", b.toString()).putString("nettoken", TOKEN).apply();
        } catch (Throwable t) {
        }
    }

    public static synchronized void clear() {
        JAR.clear();
        TOKEN = "";
        jsave();
    }

    public static synchronized String token() {
        return TOKEN;
    }

    public static synchronized void setToken(String t) {
        TOKEN = t == null ? "" : t.trim();
        jsave();
    }

    static String host(String url) {
        try {
            String h = new URL(url).getHost();
            return h == null ? "" : h.toLowerCase(java.util.Locale.US);
        } catch (Throwable t) {
            return "";
        }
    }

    static String[] hosts(String url) {
        String h = host(url);
        if (h.length() == 0) {
            return new String[]{""};
        }
        ArrayList<String> l = new ArrayList<String>();
        String[] ps = h.split("\\.");
        for (int i = 0; i < ps.length - 1; i++) {
            StringBuilder b = new StringBuilder();
            for (int k = i; k < ps.length; k++) {
                if (b.length() > 0) {
                    b.append('.');
                }
                b.append(ps[k]);
            }
            l.add(b.toString());
        }
        l.add(h);
        if (h.equals("127.0.0.1") || h.equals("localhost") || h.equals("::1")) {
            l.add("127.0.0.1");
            l.add("localhost");
        }
        return l.toArray(new String[0]);
    }

    public static synchronized String cookie(String url) {
        load();
        StringBuilder sb = new StringBuilder();
        String[] hs = hosts(url);
        for (int i = 0; i < hs.length; i++) {
            String v = JAR.get(hs[i]);
            if (v == null || v.length() == 0) {
                continue;
            }
            String[] ps = v.split(";");
            for (int k = 0; k < ps.length; k++) {
                String one = ps[k].trim();
                if (one.length() == 0) {
                    continue;
                }
                if (sb.indexOf(one.split("=")[0] + "=") >= 0) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append("; ");
                }
                sb.append(one);
            }
        }
        return sb.toString();
    }

    public static synchronized String jarText() {
        StringBuilder sb = new StringBuilder();
        Iterator<String> it = JAR.keySet().iterator();
        while (it.hasNext()) {
            String k = it.next();
            sb.append(k).append(" = ").append(JAR.get(k)).append('\n');
        }
        if (TOKEN.length() > 0) {
            sb.append("token = ").append(TOKEN.length() > 6 ? TOKEN.substring(0, 6) + "***" : "***").append('\n');
        }
        return sb.length() == 0 ? "（还没有任何 cookie / token，先发一次请求或登录一次）" : sb.toString();
    }

    static synchronized void eat(String url, HttpURLConnection c) {
        try {
            Map<String, List<String>> all = c.getHeaderFields();
            if (all == null) {
                return;
            }
            List<String> sc = null;
            Iterator<String> it = all.keySet().iterator();
            while (it.hasNext()) {
                String k = it.next();
                if (k != null && k.equalsIgnoreCase("Set-Cookie")) {
                    sc = all.get(k);
                    break;
                }
            }
            if (sc == null) {
                return;
            }
            String h = host(url);
            if (h.length() == 0) {
                return;
            }
            boolean changed = false;
            for (int i = 0; i < sc.size(); i++) {
                String one = sc.get(i);
                if (one == null || one.length() == 0) {
                    continue;
                }
                int semi = one.indexOf(';');
                String pair = (semi > 0 ? one.substring(0, semi) : one).trim();
                if (pair.indexOf('=') <= 0) {
                    continue;
                }
                String nm = pair.substring(0, pair.indexOf('=')).trim();
                String val = pair.substring(pair.indexOf('=') + 1).trim();
                String cur = JAR.get(h);
                StringBuilder nb = new StringBuilder();
                boolean rep = false;
                if (cur != null) {
                    String[] ps = cur.split(";");
                    for (int k = 0; k < ps.length; k++) {
                        String e = ps[k].trim();
                        if (e.length() == 0) {
                            continue;
                        }
                        if (e.startsWith(nm + "=")) {
                            rep = true;
                            if (val.length() > 0) {
                                nb.append(nm).append('=').append(val);
                            }
                        } else {
                            if (nb.length() > 0) {
                                nb.append("; ");
                            }
                            nb.append(e);
                        }
                    }
                }
                if (!rep && val.length() > 0) {
                    if (nb.length() > 0) {
                        nb.append("; ");
                    }
                    nb.append(nm).append('=').append(val);
                }
                if (nb.length() == 0) {
                    JAR.remove(h);
                } else {
                    JAR.put(h, nb.toString());
                }
                changed = true;
            }
            if (changed) {
                jsave();
            }
        } catch (Throwable t) {
        }
    }

    public static Res req(String url, String method, String body, String ctype, Map<String, String> heads, int readMs, boolean wantHeads) {
        load();
        Res r = new Res();
        r.url = url == null ? "" : url;
        if (r.url.length() == 0) {
            r.err = "没有 url";
            return r;
        }
        HttpURLConnection c = null;
        OutputStream out = null;
        InputStream in = null;
        try {
            c = (HttpURLConnection) new URL(r.url).openConnection();
            String m = method == null || method.trim().length() == 0
                    ? (body != null && body.length() > 0 ? "POST" : "GET") : method.trim().toUpperCase(java.util.Locale.US);
            c.setRequestMethod(m);
            c.setConnectTimeout(9000);
            c.setReadTimeout(readMs <= 0 ? 15000 : readMs);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", Cfg.UA_DEFAULT);
            c.setRequestProperty("Accept", "*/*");
            if (ctype != null && ctype.length() > 0) {
                c.setRequestProperty("Content-Type", ctype);
            }
            String ck = cookie(r.url);
            if (ck.length() > 0) {
                c.setRequestProperty("Cookie", ck);
            }
            if (TOKEN.length() > 0 && !r.url.toLowerCase(java.util.Locale.US).contains("login")) {
                boolean has = false;
                if (heads != null) {
                    Iterator<String> it0 = heads.keySet().iterator();
                    while (it0.hasNext()) {
                        if (it0.next().equalsIgnoreCase("Authorization")) {
                            has = true;
                        }
                    }
                }
                if (!has && ck.indexOf("tk=") < 0) {
                    c.setRequestProperty("Authorization", "Bearer " + TOKEN);
                }
            }
            if (heads != null) {
                Iterator<String> it = heads.keySet().iterator();
                while (it.hasNext()) {
                    String k = it.next();
                    String v = heads.get(k);
                    if (k != null && v != null && k.length() > 0) {
                        c.setRequestProperty(k, v);
                    }
                }
            }
            if (body != null && body.length() > 0 && !m.equals("GET") && !m.equals("HEAD")) {
                c.setDoOutput(true);
                byte[] bd = body.getBytes("UTF-8");
                c.setFixedLengthStreamingMode(bd.length);
                out = c.getOutputStream();
                out.write(bd);
                out.flush();
            }
            r.code = c.getResponseCode();
            eat(r.url, c);
            if (wantHeads) {
                StringBuilder hb = new StringBuilder();
                Map<String, List<String>> all = c.getHeaderFields();
                if (all != null) {
                    Iterator<String> it = all.keySet().iterator();
                    while (it.hasNext()) {
                        String k = it.next();
                        if (k == null) {
                            continue;
                        }
                        List<String> v = all.get(k);
                        if (v == null) {
                            continue;
                        }
                        for (int i = 0; i < v.size(); i++) {
                            hb.append(k).append(": ").append(v.get(i)).append('\n');
                        }
                    }
                }
                r.heads = hb.toString();
            }
            in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                int tot = 0;
                while ((n = in.read(b)) > 0) {
                    tot += n;
                    if (tot <= 1048576) {
                        bo.write(b, 0, n);
                    }
                }
                r.body = new String(bo.toByteArray(), "UTF-8");
                if (tot > 1048576) {
                    r.body = r.body + "\n[响应超 1MB，只取了前 1MB]";
                }
            }
        } catch (Throwable t) {
            r.err = t.getClass().getSimpleName() + " " + (t.getMessage() == null ? "" : t.getMessage());
            if (r.code == 0) {
                r.code = -1;
            }
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable t) { }
            }
            if (out != null) {
                try { out.close(); } catch (Throwable t) { }
            }
            if (c != null) {
                try {
                    c.disconnect();
                } catch (Throwable t) {
                }
            }
        }
        return r;
    }

    public static boolean looksLogin(String body) {
        if (body == null) {
            return false;
        }
        String b = body.toLowerCase(java.util.Locale.US);
        if (b.length() > 200000) {
            b = b.substring(0, 200000);
        }
        if (b.indexOf("<form") >= 0 && (b.indexOf("password") >= 0 || b.indexOf("口令") >= 0 || b.indexOf("密码") >= 0)) {
            return true;
        }
        if (b.indexOf("type=\"password\"") >= 0 || b.indexOf("type='password'") >= 0) {
            return true;
        }
        if (b.indexOf("<html") >= 0 && b.indexOf("login") >= 0 && b.indexOf("<script") >= 0) {
            return true;
        }
        if (b.trim().startsWith("<!doctype html") || b.trim().startsWith("<html")) {
            return true;
        }
        return false;
    }

    static String digToken(String body) {
        if (body == null || body.length() == 0) {
            return "";
        }
        String t = body.trim();
        if (t.startsWith("{")) {
            try {
                Object o = new org.json.JSONTokener(t).nextValue();
                return deepToken(o, 0);
            } catch (Throwable th) {
            }
        }
        return "";
    }

    static String deepToken(Object o, int d) {
        if (d > 4 || o == null) {
            return "";
        }
        if (o instanceof org.json.JSONObject) {
            org.json.JSONObject j = (org.json.JSONObject) o;
            String[] ks = {"token", "access_token", "accessToken", "tk", "key", "session", "sid", "auth"};
            for (int i = 0; i < ks.length; i++) {
                String v = j.optString(ks[i], "");
                if (v.length() >= 8) {
                    return v;
                }
            }
            Iterator<String> it = j.keys();
            while (it.hasNext()) {
                String r = deepToken(j.opt(it.next()), d + 1);
                if (r.length() > 0) {
                    return r;
                }
            }
        } else if (o instanceof org.json.JSONArray) {
            org.json.JSONArray a = (org.json.JSONArray) o;
            for (int i = 0; i < a.length() && i < 8; i++) {
                String r = deepToken(a.opt(i), d + 1);
                if (r.length() > 0) {
                    return r;
                }
            }
        }
        return "";
    }

    public static String touch(String base, String pw) {
        if (base == null || base.length() == 0) {
            return "没有地址";
        }
        StringBuilder sb = new StringBuilder();
        String b = base;
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        Res probe = req(b + "/", "GET", null, null, null, 8000, false);
        sb.append("先看首页：HTTP ").append(probe.code);
        if (probe.err.length() > 0) {
            sb.append("（").append(probe.err).append("）");
        }
        sb.append('\n');
        if (pw == null || pw.trim().length() == 0) {
            if (probe.code > 0 && !looksLogin(probe.body)) {
                sb.append("这个地址直接就能读，不像要登录。");
            } else {
                sb.append("这个地址回了登录页。要口令的话命令里带 password=\"…\"，我会自己试常见登录形态。");
            }
            return sb.toString();
        }
        String p = pw.trim();
        String[] urls = {
                b + "/login?p=" + p,
                b + "/login?password=" + p,
                b + "/login?pw=" + p,
                b + "/api/login?p=" + p,
                b + "/?p=" + p,
                b + "/auth?p=" + p
        };
        for (int i = 0; i < urls.length; i++) {
            Res r = req(urls[i], "GET", null, null, null, 10000, false);
            String tk = digToken(r.body);
            if (tk.length() > 0) {
                setToken(tk);
            }
            boolean got = !looksLogin(r.body) && r.code > 0 && r.code < 400;
            String ck = cookie(b);
            if (got && (tk.length() > 0 || ck.length() > 0)) {
                sb.append("登录成功：GET ").append(urls[i].replace(p, "***")).append(" → HTTP ").append(r.code);
                if (tk.length() > 0) {
                    sb.append("，拿到 token");
                }
                if (ck.length() > 0) {
                    sb.append("，拿到 cookie（").append(ck.split(";").length).append(" 项）");
                }
                return sb.toString();
            }
        }
        String[][] forms = {
                {b + "/login", "p"},
                {b + "/login", "password"},
                {b + "/api/login", "p"}
        };
        for (int i = 0; i < forms.length; i++) {
            Res r = req(forms[i][0], "POST", forms[i][1] + "=" + p, "application/x-www-form-urlencoded", null, 10000, false);
            String tk = digToken(r.body);
            if (tk.length() > 0) {
                setToken(tk);
            }
            boolean got = !looksLogin(r.body) && r.code > 0 && r.code < 400;
            String ck = cookie(b);
            if (got && (tk.length() > 0 || ck.length() > 0)) {
                sb.append("登录成功：POST ").append(forms[i][0]).append("（表单 ").append(forms[i][1]).append("）→ HTTP ").append(r.code);
                return sb.toString();
            }
        }
        String[] jsons = {b + "/api/login", b + "/login"};
        for (int i = 0; i < jsons.length; i++) {
            Res r = req(jsons[i], "POST", "{\"p\":\"" + p + "\",\"password\":\"" + p + "\"}", "application/json", null, 10000, false);
            String tk = digToken(r.body);
            if (tk.length() > 0) {
                setToken(tk);
            }
            boolean got = !looksLogin(r.body) && r.code > 0 && r.code < 400;
            if (got && (tk.length() > 0 || cookie(b).length() > 0)) {
                sb.append("登录成功：POST ").append(jsons[i]).append("（JSON）→ HTTP ").append(r.code);
                return sb.toString();
            }
        }
        sb.append("常见几种登录形态都试了，没拿到 token 也没拿到 cookie。\n");
        sb.append("你可以在 <exec> 里用 curl -c / -b 手动跑一次登录看服务端到底认什么，或者把服务端登录那段代码/抓包发我。\n");
        sb.append("当前 jar：\n").append(jarText());
        return sb.toString();
    }
}
