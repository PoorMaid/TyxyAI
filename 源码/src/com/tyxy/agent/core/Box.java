package com.tyxy.agent.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewDatabase;

import com.tyxy.agent.Agent;
import com.tyxy.agent.Cfg;
import com.tyxy.agent.Site;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Box {

    public static final String DEF = "默认";

    static SharedPreferences sp(Context c) {
        return Cfg.p(c);
    }

    public static String current(Context c) {
        String v = "";
        try {
            v = sp(c).getString("box.cur", DEF);
        } catch (Throwable t) {
            v = DEF;
        }
        return v == null || v.length() == 0 ? DEF : v;
    }

    public static String fpOf(Context c, String box) {
        String v = "";
        try {
            v = sp(c).getString("box." + box + ".fp", "");
        } catch (Throwable t) {
            v = "";
        }
        return v;
    }

    static void fpSet(Context c, String box, String fp) {
        sp(c).edit().putString("box." + box + ".fp", fp).apply();
    }

    public static ArrayList<String> names(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        out.add(DEF);
        String all = "";
        try {
            all = sp(c).getString("box.names", "");
        } catch (Throwable t) {
            all = "";
        }
        if (all != null && all.length() > 0) {
            String[] ps = all.split("\n");
            for (int i = 0; i < ps.length; i++) {
                String one = ps[i].trim();
                if (one.length() > 0 && !out.contains(one)) {
                    out.add(one);
                }
            }
        }
        String cur = current(c);
        if (!out.contains(cur)) {
            out.add(cur);
        }
        return out;
    }

    static void nameAdd(Context c, String box) {
        ArrayList<String> ns = names(c);
        if (ns.contains(box)) {
            return;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 1; i < ns.size(); i++) {
            if (b.length() > 0) {
                b.append('\n');
            }
            b.append(ns.get(i));
        }
        if (b.length() > 0) {
            b.append('\n');
        }
        b.append(box);
        sp(c).edit().putString("box.names", b.toString()).apply();
    }

    static String[] hosts(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            Site[] all = Site.all();
            for (int i = 0; i < all.length; i++) {
                String h = Site.host(all[i].home);
                if (h.length() > 0 && !out.contains(h)) {
                    out.add(h);
                }
            }
        } catch (Throwable t) {
        }
        try {
            String now = Wv.url();
            String h = Site.host(now);
            if (h.length() > 0 && !out.contains(h)) {
                out.add(h);
            }
        } catch (Throwable t2) {
        }
        return out.toArray(new String[out.size()]);
    }

    static void backup(Context c, String box) {
        try {
            CookieManager cm = CookieManager.getInstance();
            String[] hs = hosts(c);
            SharedPreferences.Editor ed = sp(c).edit();
            for (int i = 0; i < hs.length; i++) {
                String ck = "";
                try {
                    ck = cm.getCookie("https://" + hs[i] + "/");
                } catch (Throwable t) {
                    ck = "";
                }
                if (ck != null && ck.length() > 0) {
                    ed.putString("ck." + box + "." + hs[i], ck);
                }
            }
            ed.putLong("box." + box + ".bk", System.currentTimeMillis());
            ed.apply();
        } catch (Throwable t3) {
        }
    }

    static int restore(Context c, String box) {
        int got = 0;
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            String[] hs = hosts(c);
            for (int i = 0; i < hs.length; i++) {
                String ck = "";
                try {
                    ck = sp(c).getString("ck." + box + "." + hs[i], "");
                } catch (Throwable t) {
                    ck = "";
                }
                if (ck == null || ck.length() == 0) {
                    continue;
                }
                String url = "https://" + hs[i] + "/";
                String[] ps = ck.split(";");
                for (int j = 0; j < ps.length; j++) {
                    String one = ps[j].trim();
                    if (one.length() == 0) {
                        continue;
                    }
                    try {
                        cm.setCookie(url, one);
                    } catch (Throwable t2) {
                    }
                }
                got++;
            }
            cm.flush();
        } catch (Throwable t3) {
        }
        return got;
    }

    public static void purgeWeb() {
        final WebView wv = Agent.WV;
        if (wv == null) {
            return;
        }
        final CountDownLatch lt = new CountDownLatch(1);
        wv.post(new Runnable() {
            public void run() {
                try {
                    wv.evaluateJavascript("(function(){"
                            + "try{if(window.indexedDB&&indexedDB.databases){indexedDB.databases().then(function(l){for(var i=0;i<l.length;i++){try{indexedDB.deleteDatabase(l[i].name)}catch(e){}}})}}catch(e){}"
                            + "try{if(window.caches){caches.keys().then(function(k){for(var i=0;i<k.length;i++){caches.delete(k[i])}})}}catch(e){}"
                            + "try{if(navigator.serviceWorker&&navigator.serviceWorker.getRegistrations){navigator.serviceWorker.getRegistrations().then(function(r){for(var i=0;i<r.length;i++){r[i].unregister()}})}}catch(e){}"
                            + "try{localStorage.clear()}catch(e){}"
                            + "try{sessionStorage.clear()}catch(e){}"
                            + "})()", null);
                } catch (Throwable t) {
                }
                lt.countDown();
            }
        });
        try {
            lt.await(3, TimeUnit.SECONDS);
        } catch (Throwable t) {
        }
        try {
            Thread.sleep(900);
        } catch (Throwable t) {
        }
    }

    public static String personaText(Context c) {
        Persona p = now(c);
        StringBuilder b = new StringBuilder();
        b.append("空间：").append(current(c)).append("　形态：").append(p.desk ? "桌面身份（电脑环境）" : "手机身份").append("\n");
        if (p.desk) {
            b.append("系统：").append(p.uap).append(" ").append(p.uapv).append("　Chrome ").append(p.chrome).append("\n");
            b.append("platform：").append(p.plat).append("　触摸点：0　mobile：false\n");
        } else {
            b.append("机型：").append(p.model).append("　Android ").append(p.android)
                    .append("　Chrome ").append(p.chrome).append("\n");
            b.append("platform：").append(p.plat).append("　触摸点：5　mobile：true\n");
        }
        b.append("屏幕：").append(p.sw).append("×").append(p.sh).append("　dpr ").append(p.dpr)
                .append("　").append(p.cores).append(" 核　").append(p.mem).append("G\n");
        b.append("GPU：").append(p.desk ? Persona.DeskGpu.vendor(p.gpu) : Persona.Gpu.vendor(p.gpu))
                .append(" / ").append(p.desk ? Persona.DeskGpu.renderer(p.gpu) : Persona.Gpu.renderer(p.gpu)).append("\n");
        b.append("画布种子：").append(p.cs).append("　WebGL 种子：").append(p.gs).append("　音频种子：").append(p.as).append("\n");
        b.append("UA：").append(p.ua).append("\n");
        b.append("注入覆盖：UA / appVersion / platform / vendor / 核数 / 内存 / 触摸点 / 插件 / 屏幕四项 / dpr / userAgentData（含 getHighEntropyValues）/ Canvas / WebGL / WebGL2 / AudioContext / 字体 / webdriver / window.chrome");
        if (p.desk) {
            b.append("\n桌面附加：viewport 改 width=1280、触摸→hover/mouseover 桥（桌面站靠悬停展开的菜单在手机 WebView 里也能点开）");
        }
        return b.toString();
    }

    public static boolean wipe() {
        purgeWeb();
        final WebView wv = Agent.WV;
        final CountDownLatch lt = new CountDownLatch(1);
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.removeAllCookies(null);
            cm.flush();
        } catch (Throwable t) {
        }
        try {
            WebStorage.getInstance().deleteAllData();
        } catch (Throwable t2) {
        }
        if (wv == null) {
            return true;
        }
        wv.post(new Runnable() {
            public void run() {
                try {
                    wv.clearCache(true);
                    wv.clearFormData();
                    wv.clearHistory();
                    wv.clearSslPreferences();
                    try {
                        WebViewDatabase.getInstance(wv.getContext()).clearFormData();
                        WebViewDatabase.getInstance(wv.getContext()).clearHttpAuthUsernamePassword();
                    } catch (Throwable t) {
                    }
                    wv.loadUrl("about:blank");
                } catch (Throwable t2) {
                }
                lt.countDown();
            }
        });
        try {
            lt.await(4, TimeUnit.SECONDS);
        } catch (Throwable t3) {
        }
        try {
            Thread.sleep(600);
        } catch (Throwable t4) {
        }
        return true;
    }

    public static String pKey(Context c, String box) {
        String v = "";
        try {
            v = sp(c).getString("persona." + box, "");
        } catch (Throwable t) {
            v = "";
        }
        return v == null ? "" : v;
    }

    public static void pKeySet(Context c, String box, String seed) {
        sp(c).edit().putString("persona." + box, seed).apply();
    }

    public static boolean isDesk(Context c, String box) {
        String v = "";
        try {
            v = sp(c).getString("form." + box, "");
        } catch (Throwable t) {
            v = "";
        }
        return "desk".equals(v);
    }

    public static void setDesk(Context c, String box, boolean desk) {
        sp(c).edit().putString("form." + box, desk ? "desk" : "phone").apply();
        cacheClear();
        applyUa(c, box);
    }

    public static String jsOf(Context c) {
        Persona p = now(c);
        return p.desk ? (p.js() + p.deskJs()) : p.js();
    }

    public static String ovGet(Context c, String box) {
        String v = "";
        try {
            v = sp(c).getString("persona.ov." + box, "");
        } catch (Throwable t) {
            v = "";
        }
        return v == null ? "" : v;
    }

    public static String ovClear(Context c, String box) {
        sp(c).edit().remove("persona.ov." + box).apply();
        cacheClear();
        applyUa(c, box);
        return "手工改动全部清掉，回到按种子生成的那一台：" + now(c).brief();
    }

    public static String setField(Context c, String box, String k, String v) {
        String key = k == null ? "" : k.trim().toLowerCase();
        String val = v == null ? "" : v.trim();
        Persona p = now(c);
        org.json.JSONObject o = p.toJson();
        try {
            if (key.equals("ua")) {
                o.put("ua", val);
            } else if (key.equals("model") || key.equals("机型")) {
                o.put("model", val);
            } else if (key.equals("android") || key.equals("系统")) {
                o.put("android", val);
            } else if (key.equals("chrome")) {
                o.put("chrome", Integer.parseInt(val));
            } else if (key.equals("sw") || key.equals("width") || key.equals("屏宽")) {
                o.put("sw", Integer.parseInt(val));
            } else if (key.equals("sh") || key.equals("height") || key.equals("屏高")) {
                o.put("sh", Integer.parseInt(val));
            } else if (key.equals("dpr")) {
                o.put("dpr", Double.parseDouble(val));
            } else if (key.equals("cores") || key.equals("核")) {
                o.put("cores", Integer.parseInt(val));
            } else if (key.equals("mem") || key.equals("内存")) {
                o.put("mem", Integer.parseInt(val));
            } else if (key.equals("plat") || key.equals("platform")) {
                o.put("plat", val);
            } else if (key.equals("touch") || key.equals("触摸点")) {
                o.put("touch", Integer.parseInt(val));
            } else if (key.equals("mobile")) {
                o.put("mobile", val.equals("1") || val.equalsIgnoreCase("true") || val.equals("是"));
            } else if (key.equals("uap")) {
                o.put("uap", val);
            } else if (key.equals("uapv")) {
                o.put("uapv", val);
            } else if (key.equals("gpu")) {
                o.put("gpu", val);
            } else if (key.equals("desk") || key.equals("形态")) {
                boolean d = val.equals("1") || val.equalsIgnoreCase("true") || val.equals("desk") || val.equals("电脑");
                o.put("desk", d);
                setDesk(c, box, d);
            } else {
                return "不认识的字段：" + key + "。能改的有 ua / model / android / chrome / sw / sh / dpr / cores / mem / plat / touch / mobile / uap / uapv / gpu / desk；全部清掉用 <box do=\"reset\"/>";
            }
        } catch (Throwable t) {
            return "值不合法：" + t;
        }
        sp(c).edit().putString("persona.ov." + box, o.toString()).apply();
        cacheClear();
        applyUa(c, box);
        return "改好了，空间「" + box + "」现在是：" + now(c).brief() + "\n（下次打开页面时这套身份生效）";
    }

    public static Persona persona(Context c, String box) {
        Persona p = Persona.parse(pKey(c, box), isDesk(c, box));
        if (p != null) {
            return p;
        }
        String fp = fpOf(c, box);
        if (fp != null && fp.length() > 0) {
            Persona f = Persona.parse(String.valueOf(Finger.seedOf(fp)));
            if (f != null) {
                return f;
            }
        }
        return null;
    }

    static volatile Persona CACHE;
    static String CACHE_KEY = "";

    public static Persona now(Context c) {
        String box = current(c);
        String key = pKey(c, box);
        if (key.length() == 0) {
            Persona d = Persona.make(20240101L);
            key = d.key();
            pKeySet(c, box, key);
        }
        boolean desk = isDesk(c, box);
        String ov = ovGet(c, box);
        String tag = box + "/" + key + (desk ? "D" : "P") + "/" + ov.length();
        Persona hit = CACHE;
        if (hit != null && tag.equals(CACHE_KEY)) {
            return hit;
        }
        Persona p = null;
        if (ov.length() > 2) {
            try {
                p = new Persona(new org.json.JSONObject(ov));
            } catch (Throwable tv) {
                p = null;
            }
        }
        if (p == null) {
            p = Persona.parse(key, desk);
        }
        if (p == null) {
            p = Persona.make(20240101L, desk);
            pKeySet(c, box, p.key());
            key = p.key();
            tag = box + "/" + key + (desk ? "D" : "P");
        }
        CACHE = p;
        CACHE_KEY = tag;
        return p;
    }

    public static void cacheClear() {
        CACHE = null;
        CACHE_KEY = "";
    }

    public static void applyUa(Context c, String box) {
        try {
            Persona p = persona(c, box);
            if (p != null && Agent.WV != null) {
                Wv.ua(p.ua);
            }
        } catch (Throwable t) {
        }
    }

    public static String newBox(Context c, String name) {
        final String nm = norm(name);
        if (Agent.WV == null) {
            return "网页还没起来，先打开一次对话页再建独立空间";
        }
        String cur = current(c);
        backup(c, cur);
        wipe();
        nameAdd(c, nm);
        sp(c).edit().remove("persona.ov." + nm).apply();
        Persona ps = Persona.fresh(isDesk(c, cur));
        pKeySet(c, nm, ps.key());
        sp(c).edit().putString("form." + nm, isDesk(c, cur) ? "desk" : "phone").apply();
        sp(c).edit().putString("box.cur", nm).putLong("box." + nm + ".at", System.currentTimeMillis()).apply();
        cacheClear();
        applyUa(c, nm);
        reload();
        return "已新建独立空间「" + nm + "」，整套机器身份换掉：" + ps.brief()
                + "\nGPU 报 " + (ps.desk ? Persona.DeskGpu.renderer(ps.gpu) : Persona.Gpu.renderer(ps.gpu)) + "，画布/字体/音频/WebGL 指纹全部重算，cookie 与本地存储清空。\n"
                + "原来「" + cur + "」的身份与凭据已存档，切回去还是原来那台机器的样子。";
    }

    public static String switchTo(Context c, String name) {
        final String nm = norm(name);
        if (Agent.WV == null) {
            return "网页还没起来";
        }
        ArrayList<String> ns = names(c);
        if (!ns.contains(nm)) {
            return "没有叫「" + nm + "」的独立空间。现有的：" + join(ns) + "。建一个用 <box do=\"new\" name=\"...\"/>";
        }
        String cur = current(c);
        if (cur.equals(nm)) {
            return "现在就在「" + nm + "」里";
        }
        backup(c, cur);
        wipe();
        sp(c).edit().putString("box.cur", nm).apply();
        cacheClear();
        Persona ps = persona(c, nm);
        if (ps == null) {
            ps = Persona.fresh();
            pKeySet(c, nm, ps.key());
        }
        applyUa(c, nm);
        int got = restore(c, nm);
        reload();
        return "已切到独立空间「" + nm + "」：" + ps.brief()
                + "\n恢复了 " + got + " 个站的登录凭据。上一空间「" + cur + "」的身份与凭据已存档。";
    }

    public static String del(Context c, String name) {
        String nm = norm(name);
        if (DEF.equals(nm)) {
            return "「默认」空间不能删";
        }
        ArrayList<String> ns = names(c);
        if (!ns.contains(nm)) {
            return "没有「" + nm + "」";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 1; i < ns.size(); i++) {
            if (ns.get(i).equals(nm)) {
                continue;
            }
            if (b.length() > 0) {
                b.append('\n');
            }
            b.append(ns.get(i));
        }
        SharedPreferences.Editor ed = sp(c).edit();
        ed.putString("box.names", b.toString());
        ed.remove("box." + nm + ".fp");
        ed.remove("persona." + nm);
        ed.remove("box." + nm + ".at");
        ed.remove("box." + nm + ".bk");
        String[] hs = hosts(c);
        for (int i = 0; i < hs.length; i++) {
            ed.remove("ck." + nm + "." + hs[i]);
        }
        ed.apply();
        if (current(c).equals(nm)) {
            return "已删掉「" + nm + "」。它正被使用，建议切回「默认」：<box do=\"switch\" name=\"默认\"/>";
        }
        return "已删掉「" + nm + "」及其存档凭据";
    }

    public static String list(Context c) {
        ArrayList<String> ns = names(c);
        String cur = current(c);
        StringBuilder b = new StringBuilder();
        b.append("独立空间（每个空间 cookie / 缓存 / 本地存储 / 设备指纹 互相独立）：\n");
        for (int i = 0; i < ns.size(); i++) {
            String one = ns.get(i);
            String fp = fpOf(c, one);
            long at = 0;
            try {
                at = sp(c).getLong("box." + one + ".at", 0L);
            } catch (Throwable t) {
                at = 0L;
            }
            b.append(i + 1).append("、").append(one);
            if (one.equals(cur)) {
                b.append(" ← 现在这里");
            }
            if (at > 0) {
                try {
                    b.append("　建于 ").append(new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
                            .format(new java.util.Date(at)));
                } catch (Throwable t2) {
                }
            }
            Persona ps = persona(c, one);
            b.append("\n    ").append(ps == null ? "还没设身份（跟随默认）" : ps.brief());
            b.append("\n");
        }
        b.append("新建 <box do=\"new\" name=\"空间2\"/>　切过去 <box do=\"switch\" name=\"空间2\"/>　删掉 <box do=\"del\" name=\"空间2\"/>");
        return b.toString();
    }

    static String norm(String name) {
        String s = name == null ? "" : name.trim();
        if (s.length() == 0) {
            return DEF;
        }
        s = s.replace('\n', ' ').replace('\r', ' ');
        if (s.length() > 20) {
            s = s.substring(0, 20);
        }
        return s;
    }

    static String join(ArrayList<String> a) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.size(); i++) {
            if (i > 0) {
                b.append("、");
            }
            b.append(a.get(i));
        }
        return b.toString();
    }

    public static void reload() {
        try {
            final WebView wv = Agent.WV;
            if (wv == null) {
                return;
            }
            String url = Site.DEFAULT;
            wv.post(new Runnable() {
                public void run() {
                    try {
                        wv.loadUrl(url);
                    } catch (Throwable t) {
                    }
                }
            });
            Thread.sleep(1200);
        } catch (Throwable t) {
        }
    }

    public static boolean settle(int sec) {
        for (int i = 0; i < sec; i++) {
            try {
                String v = Agent.I == null ? "" : Agent.I.readJs("return (typeof Tyxy==='object')?'ok':'no'", 1200);
                if (v != null && v.indexOf("ok") >= 0) {
                    return true;
                }
            } catch (Throwable t) {
            }
            try {
                Thread.sleep(900);
            } catch (Throwable t2) {
            }
        }
        return false;
    }

    public static String probeQuota(Context c, int before, boolean fresh) {
        settle(9);
        return quotaAfter(c, before);
    }

    public static String quotaAfter(Context c, int before) {
        int now = -1;
        try {
            if (Agent.I != null) {
                now = Agent.I.quotaProbe();
            }
        } catch (Throwable t) {
            now = -1;
        }
        if (now < 0) {
            return "读不到额度（这一站没有额度显示，或不认当前页面），也就不必纠结次数问题。";
        }
        if (before >= 0 && now > before) {
            return "额度从 " + before + " 变成 " + now + "：本地计数确实被这套清掉了，这个空间可以接着用。";
        }
        if (now > 0) {
            return "这个空间还有 " + now + " 次可用。";
        }
        return "新空间里额度还是 0 —— 说明次数不是记在本机（cookie/本地存储），而是按 IP 或账号在服务端算的。\n"
                + "清本地数据没用，得换网络环境：挂代理 / 换 Wi-Fi / 切移动数据，再试一次。";
    }
}
