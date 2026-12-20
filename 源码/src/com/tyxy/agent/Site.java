package com.tyxy.agent;

import android.content.Context;

import java.util.Locale;

public class Site {

    public final String name;
    public final String home;
    public final String code;
    public final String[] alt;

    public Site(String name, String home, String code) {
        this(name, home, code, new String[0]);
    }

    public Site(String name, String home, String code, String[] alt) {
        this.name = name;
        this.home = home;
        this.code = code;
        this.alt = alt == null ? new String[0] : alt;
    }

    public boolean isCn() {
        return !needVpn(home);
    }

    public static final String DEFAULT = "https://chagpt.ai/zh/chat";

    public static Site[] all() {
        return new Site[]{
                new Site("GPT.me 免登录", "https://gpt.me/zh/chat", "gm", new String[]{"gpt.me", "gpt.me/zh"}),
                new Site("nokeep 免登录", "https://nokeep.ai/chat?lang=zh", "nk", new String[]{"nokeep.ai"}),
                new Site("ChaGPT 免登录", "https://chagpt.ai/zh/chat", "cg", new String[]{"chagpt.ai", "chagpt.ai/zh"}),
                new Site("DeepSeek", "https://chat.deepseek.com/", "ds"),
                new Site("豆包", "https://www.doubao.com/chat/", "db", new String[]{"doubao.com"}),
                new Site("Kimi", "https://www.kimi.com/", "km", new String[]{"kimi.com", "moonshot.cn"}),
                new Site("千问", "https://www.qianwen.com/", "ty", new String[]{"tongyi.com", "tongyi.aliyun.com", "qianwen.com"}),
                new Site("腾讯元宝", "https://yuanbao.tencent.com/", "yb"),
                new Site("智谱清言", "https://chatglm.cn/", "zp", new String[]{"chatglm.zhipuai.cn", "z.ai"}),
                new Site("文心一言", "https://wenxin.baidu.com/?enter_type=chat_site", "wx", new String[]{"wenxin.baidu.com", "yiyan.baidu.com", "chat.baidu.com"}),
                new Site("千问国际", "https://chat.qwen.ai/", "qw", new String[]{"qwen.ai"}),
                new Site("腾讯混元", "https://hunyuan.tencent.com/", "hy"),
                new Site("纳米AI", "https://work.n.cn/", "nm", new String[]{"n.cn", "work.n.cn"}),
                new Site("天工", "https://www.tiangong.cn/", "tg", new String[]{"tiangong.cn"}),
                new Site("MiniMax", "https://agent.minimax.cn/", "mx", new String[]{"minimaxi.com", "hailuoai.com"}),
                new Site("阶跃跃问", "https://yuewen.cn/", "yw", new String[]{"stepfun.com", "yuewen.cn", "stepfun.cn"}),
                new Site("知乎直答", "https://zhida.zhihu.com/", "zd", new String[]{"zhihu.com"}),
                new Site("夸克（搜索站·不可对话）", "https://quark.sm.cn/", "qk", new String[]{"quark.cn"}),
                new Site("讯飞星火", "https://xinghuo.xfyun.cn/", "xh", new String[]{"xfyun.cn"}),
                new Site("商量", "https://chat.sensetime.com/", "st", new String[]{"sensetime.com"}),
                new Site("ChatGPT", "https://chatgpt.com/", "gpt", new String[]{"chat.openai.com", "openai.com"}),
                new Site("Claude", "https://claude.com/", "cl", new String[]{"claude.ai", "anthropic.com"}),
                new Site("Gemini", "https://gemini.google.com/app", "gmi", new String[]{"bard.google.com"}),
                new Site("Grok", "https://grok.com/", "gk", new String[]{"x.ai"}),
                new Site("Perplexity", "https://www.perplexity.ai/", "px"),
                new Site("Copilot", "https://copilot.microsoft.com/", "cp", new String[]{"copilot.microsoft365.com"}),
                new Site("Poe", "https://poe.com/", "po"),
                new Site("Mistral", "https://chat.mistral.ai/", "mi", new String[]{"mistral.ai"})
        };
    }

    static String cache;

    public static void reset() {
        cache = null;
    }

    public static String home(Context c) {
        if (cache != null) {
            return cache;
        }
        try {
            String h = Cfg.load(c).home;
            if (h != null && h.length() > 4 && h.startsWith("http")) {
                cache = h;
                return h;
            }
        } catch (Throwable t) {
        }
        cache = DEFAULT;
        return DEFAULT;
    }

    public static Site of(String url) {
        String host = host(url);
        Site[] all = all();
        for (int i = 0; i < all.length; i++) {
            Site one = all[i];
            if (sameHost(host, host(one.home))) {
                return one;
            }
            for (int j = 0; j < one.alt.length; j++) {
                if (sameHost(host, one.alt[j].toLowerCase(Locale.US))) {
                    return one;
                }
            }
        }
        String u = url == null || url.length() == 0 ? DEFAULT : url;
        return new Site("自定义", u, "cus");
    }

    static boolean sameHost(String a, String b) {
        if (a == null || b == null || a.length() < 4 || b.length() < 4) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        if (a.endsWith("." + b) || b.endsWith("." + a)) {
            return true;
        }
        return false;
    }

    public static String code(String url) {
        return of(url).code;
    }

    public static String host(String url) {
        try {
            String u = url == null ? "" : url;
            int s = u.indexOf("://");
            if (s < 0) {
                return u.toLowerCase(Locale.US);
            }
            String rest = u.substring(s + 3);
            int e = rest.indexOf('/');
            int q = rest.indexOf('?');
            if (e < 0 || (q >= 0 && q < e)) {
                e = q;
            }
            String h = e < 0 ? rest : rest.substring(0, e);
            int c = h.indexOf(':');
            if (c > 0) {
                h = h.substring(0, c);
            }
            return h.toLowerCase(Locale.US);
        } catch (Throwable t) {
            return "";
        }
    }

    static final String[] QKEYS = new String[]{"sessionId", "conversationId", "conversation_id",
            "chatId", "chat_id", "talkId", "chatSessionId", "cid"};

    static final String[] NOTID = new String[]{"chat", "new", "home", "index", "main", "app",
            "c", "s", "a", "share", "login", "auth", "welcome", "explore", "discover", "chatnew"};

    public static String isShare(String url) {
        String u = url == null ? "" : url.toLowerCase(Locale.US);
        if (u.length() == 0) {
            return "";
        }
        if (u.indexOf("/share") >= 0 || u.indexOf("share=") >= 0 || u.indexOf("shared") >= 0) {
            return "share";
        }
        return "";
    }

    public static String keyOf(String url) {
        if (url == null || url.length() == 0) {
            return "";
        }
        if (isShare(url).length() > 0) {
            return "";
        }
        String host = host(url);
        if (host.length() == 0) {
            return "";
        }
        String cd = code(url);
        String u = url;
        int s = u.indexOf("://");
        String rest = s < 0 ? u : u.substring(s + 3);
        int e = rest.indexOf('/');
        String path = e < 0 ? "" : rest.substring(e);
        int qm = path.indexOf('?');
        String query = qm < 0 ? "" : path.substring(qm + 1);
        if (qm >= 0) {
            path = path.substring(0, qm);
        }
        int hm = path.indexOf('#');
        if (hm >= 0) {
            path = path.substring(0, hm);
        }
        String id = "";
        for (int i = 0; i < QKEYS.length && id.length() == 0; i++) {
            id = qv(query, QKEYS[i]);
        }
        if (id.length() == 0) {
            String[] seg = path.split("/");
            for (int i = seg.length - 1; i >= 0 && id.length() == 0; i--) {
                String one = seg[i].trim();
                if (one.length() < 4 || isNotId(one)) {
                    continue;
                }
                if (one.indexOf('.') >= 0) {
                    continue;
                }
                if (one.indexOf('=') >= 0) {
                    continue;
                }
                id = one;
            }
        }
        if (id.length() == 0) {
            return "";
        }
        String k = clean(id);
        if (k.length() < 3) {
            return "";
        }
        if (k.length() > 48) {
            k = k.substring(0, 48);
        }
        return cd + "_" + k;
    }

    static boolean isNotId(String s) {
        String t = s.toLowerCase(Locale.US);
        for (int i = 0; i < NOTID.length; i++) {
            if (t.equals(NOTID[i])) {
                return true;
            }
        }
        return false;
    }

    static String qv(String q, String k) {
        if (q == null || q.length() == 0) {
            return "";
        }
        String[] ps = q.split("&");
        for (int i = 0; i < ps.length; i++) {
            int e = ps[i].indexOf('=');
            if (e <= 0) {
                continue;
            }
            if (!ps[i].substring(0, e).equals(k)) {
                continue;
            }
            String v = ps[i].substring(e + 1);
            try {
                v = java.net.URLDecoder.decode(v, "UTF-8");
            } catch (Throwable t) {
            }
            return v.trim();
        }
        return "";
    }

    public static String clean(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_';
            b.append(ok ? c : '-');
        }
        return b.toString();
    }

    static final String[] VPN = new String[]{"chatgpt.com", "openai.com", "claude.ai", "claude.com", "anthropic.com",
            "gemini.google", "bard.google", "google.com", "x.ai", "grok.com", "perplexity.ai",
            "copilot.microsoft", "copilot.microsoft365", "poe.com", "mistral.ai", "chat.mistral.ai"};

    public static final int OK = 0;
    public static final int NOLOGIN = 1;
    public static final int VPNONLY = 2;
    public static final int ISPSEARCH = 3;

    static final String[] SEARCH_HOSTS = new String[]{"quark.sm.cn", "sm.cn", "baidu.com", "bing.com",
            "google.com", "google.com.hk", "googleusercontent.com", "so.com", "sogou.com",
            "duckduckgo.com", "yandex.com", "search.yahoo.com", "search.brave.com"};

    static final String[] LOGIN_HOSTS = new String[]{"zhida.zhihu.com", "zhihu.com", "xinghuo.xfyun.cn",
            "chat.sensetime.com"};

    public static boolean isSearch(String url) {
        String h = host(url);
        if (h.length() == 0) {
            return false;
        }
        for (int i = 0; i < SEARCH_HOSTS.length; i++) {
            String x = SEARCH_HOSTS[i];
            if (h.equals(x) || h.endsWith("." + x)) {
                return true;
            }
        }
        return false;
    }

    public static boolean needLogin(String url) {
        String h = host(url);
        if (h.length() == 0) {
            return false;
        }
        for (int i = 0; i < LOGIN_HOSTS.length; i++) {
            String x = LOGIN_HOSTS[i];
            if (h.equals(x) || h.endsWith("." + x)) {
                return true;
            }
        }
        return false;
    }

    public static int access(String url) {
        if (isSearch(url)) {
            return ISPSEARCH;
        }
        if (needVpn(url)) {
            return VPNONLY;
        }
        if (needLogin(url)) {
            return NOLOGIN;
        }
        return OK;
    }

    public static String note(String url) {
        int a = access(url);
        if (a == ISPSEARCH) {
            return "搜索站，不能对话";
        }
        if (a == VPNONLY) {
            return "需梯子";
        }
        if (a == NOLOGIN) {
            return "要先登录";
        }
        return "";
    }

    public static boolean usable(String url) {
        return access(url) == OK;
    }

    public static boolean needVpn(String url) {
        String h = host(url);
        if (h.length() == 0) {
            return false;
        }
        for (int i = 0; i < VPN.length; i++) {
            if (h.equals(VPN[i]) || h.endsWith("." + VPN[i])) {
                return true;
            }
        }
        return false;
    }

    public static String label(Context c) {
        Site s = of(home(c));
        return s.name + " · " + host(s.home);
    }

    public static String nameOfKey(String key) {
        if (key == null || key.length() == 0) {
            return "未绑定";
        }
        int i = key.indexOf('_');
        if (i <= 0) {
            return "DeepSeek";
        }
        String c = key.substring(0, i);
        Site[] all = all();
        for (int j = 0; j < all.length; j++) {
            if (all[j].code.equals(c)) {
                return all[j].name;
            }
        }
        return c.toUpperCase(Locale.US);
    }

    public static String siteOfKey(String key) {
        if (key == null || key.length() == 0) {
            return "cus";
        }
        int i = key.indexOf('_');
        return i <= 0 ? "ds" : key.substring(0, i);
    }
}
