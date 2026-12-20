package com.tyxy.agent.site;

public final class SiteBook {

    public static final class P {
        public final String key;
        public final String name;
        public final String[] hosts;
        public final String conv;
        public final String[] ai;
        public final String[] user;
        public final String[] plus;
        public final int max;
        public final int files;
        public int wait = 12000;
        public String[] enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用", "Start chatting", "Open chat"};
        public String[] fresh = new String[]{"新对话", "新建对话", "新聊天", "新建聊天", "新会话", "开启新对话", "New chat", "New conversation"};
        public String[] quota = new String[0];

        public P(String key, String name, String[] hosts, String conv, String[] ai, String[] user, String[] plus, int max, int files) {
            this.key = key;
            this.name = name;
            this.hosts = hosts;
            this.conv = conv;
            this.ai = ai;
            this.user = user;
            this.plus = plus;
            this.max = max;
            this.files = files;
        }
    }

    static final String[] AI_STD = new String[]{
            "[class*=\"markdown\"]",
            "[class*=\"message-content\"]",
            "[class*=\"chat-message\"]",
            "[role=\"article\"]"
    };

    static final String[] PLUS_STD = new String[]{
            "上传文件", "上传文档", "上传图片", "添加附件", "附件", "文件", "图片",
            "upload", "attach", "file", "image"
    };

    static final P[] ALL = new P[]{
            new P("ds", "DeepSeek",
                    new String[]{"chat.deepseek.com", "deepseek.com"},
                    "/a/chat/s/[0-9A-Za-z-]+",
                    new String[]{"[class*=\"ds-markdown\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"fbb737a4\"]", "[class*=\"user-message\"]", "[class*=\"message-user\"]"},
                    new String[]{"上传文件", "上传文档", "文档", "附件", "图片", "upload file", "upload document", "document", "attach"},
                    30000, 10),
            new P("cg", "ChaGPT免费（chagpt.ai）",
                    new String[]{"chagpt.ai"},
                    "",
                    new String[]{".prose-chat", "[class*=\"prose-chat\"]", "[class*=\"markdown\"]"},
                    new String[]{".bg-gpt-bubble", "[class*=\"bg-gpt-bubble\"]", ".flex.justify-end"},
                    new String[0],
                    20000, 0),
            new P("gm", "GPT.me 免费（gpt.me）",
                    new String[]{"gpt.me"},
                    "gpt\\.me/zh/chat(#[a-z0-9]{4,})?",
                    new String[]{".cg-md", ".cg-msg-body", "[class*=\"cg-msg-body\"]"},
                    new String[]{".cg-msg-user", "[class*=\"cg-msg-user\"]", "[class*=\"cg-bubble\"]"},
                    new String[0],
                    20000, 0),
            new P("nk", "nokeep 免费（nokeep.ai）",
                    new String[]{"nokeep.ai"},
                    "nokeep\\.ai/chat(/[a-z0-9]{4,})?",
                    new String[]{".app-answer .md", ".md", "[class*=\"app-answer\"]"},
                    new String[]{".chat-bubble-user", "[class*=\"is-user\"]", "[class*=\"bubble-user\"]"},
                    new String[]{"添加到消息"},
                    20000, 6),
            new P("db", "豆包",
                    new String[]{"doubao.com"},
                    "/chat/[0-9]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"message-content\"]", "[data-testid*=\"message\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]"},
                    PLUS_STD, 20000, 10),
            new P("km", "Kimi",
                    new String[]{"kimi.com", "moonshot.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"segment-content\"]"},
                    new String[]{"[class*=\"user-content\"]", "[class*=\"user-message\"]"},
                    PLUS_STD, 30000, 10),
            new P("ty", "千问",
                    new String[]{"qianwen.com", "tongyi.com", "tongyi.aliyun.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_STD, 20000, 10),
            new P("qw", "千问国际",
                    new String[]{"chat.qwen.ai", "qwen.ai"},
                    "/c/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]", "[data-role=\"user\"]"},
                    PLUS_STD, 30000, 10),
            new P("yb", "腾讯元宝",
                    new String[]{"yuanbao.tencent.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"hyc-content\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"hyc-user\"]", "[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10),
            new P("hy", "腾讯混元",
                    new String[]{"hunyuan.tencent.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10),
            new P("zp", "智谱清言",
                    new String[]{"chatglm.cn", "z.ai"},
                    "/main/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_STD, 20000, 10),
            new P("wx", "文心一言",
                    new String[]{"wenxin.baidu.com", "yiyan.baidu.com", "chat.baidu.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_STD, 20000, 10),
            new P("nm", "纳米AI",
                    new String[]{"work.n.cn", "n.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10),
            new P("tg", "天工",
                    new String[]{"tiangong.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10),
            new P("mx", "MiniMax",
                    new String[]{"agent.minimax.cn", "minimaxi.com", "hailuoai.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10),
            new P("yw", "阶跃跃问",
                    new String[]{"yuewen.cn", "stepfun.com", "stepfun.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    AI_STD,
                    new String[]{"[class*=\"user-message\"]"},
                    PLUS_STD, 20000, 10)
    };

    static {
        for (int i = 0; i < ALL.length; i++) {
            P p = ALL[i];
            if ("cg".equals(p.key)) {
                p.wait = 22000;
                p.enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用"};
            } else if ("gm".equals(p.key)) {
                p.wait = 20000;
                p.enter = new String[]{"打开对话", "开始对话", "进入对话", "开始使用", "免费开始对话"};
                p.quota = new String[]{"#cg-credits-n", ".cg-credits-n", "#cg-credits"};
                p.fresh = new String[]{"开启新对话", "新对话", "新建对话", "New chat"};
            } else if ("nk".equals(p.key)) {
                p.wait = 24000;
                p.enter = new String[]{"开始聊天", "免费开始对话", "开始对话", "进入对话"};
            }
        }
    }

    public static final P GENERIC = new P("gen", "通用",
            new String[0], "", AI_STD,
            new String[]{"[class*=\"user-message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]"},
            PLUS_STD, 16000, 8);

    static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        String s = url.toLowerCase();
        int p = s.indexOf("://");
        if (p >= 0) {
            s = s.substring(p + 3);
        }
        int q = s.indexOf('/');
        if (q >= 0) {
            s = s.substring(0, q);
        }
        int c = s.indexOf(':');
        if (c >= 0) {
            s = s.substring(0, c);
        }
        return s;
    }

    static final java.util.HashMap<String, P> EXTRA = new java.util.HashMap<String, P>();

    static P extra(String host) {
        synchronized (EXTRA) {
            P p = EXTRA.get(host);
            if (p != null) {
                return p;
            }
            p = guess(host);
            EXTRA.put(host, p);
            return p;
        }
    }

    static boolean has(String hay, String[] keys) {
        for (int i = 0; i < keys.length; i++) {
            if (hay.indexOf(keys[i]) >= 0) {
                return true;
            }
        }
        return false;
    }

    static P guess(String host) {
        String h = host.toLowerCase();
        String conv = "";
        int wait = 20000;
        String name = host;
        if (has(h, new String[]{"chatgpt.com", "chat.openai.com", "openai.com", "chat.com"})) {
            name = "ChatGPT";
            conv = "/c/[0-9a-fA-F-]{8,}";
            wait = 24000;
        } else if (has(h, new String[]{"claude.ai", "anthropic.com"})) {
            name = "Claude";
            conv = "/chat/[0-9a-fA-F-]{8,}";
            wait = 24000;
        } else if (has(h, new String[]{"grok.com", "x.ai"})) {
            name = "Grok";
            conv = "/c/[0-9A-Za-z-]{6,}";
            wait = 22000;
        } else if (has(h, new String[]{"perplexity.ai"})) {
            name = "Perplexity";
            conv = "/search/[0-9A-Za-z-]{6,}";
            wait = 26000;
        } else if (has(h, new String[]{"poe.com"})) {
            name = "Poe";
            conv = "/chat/[0-9]{4,}";
            wait = 22000;
        } else if (has(h, new String[]{"copilot.microsoft.com", "bing.com"})) {
            name = "Copilot";
            wait = 24000;
        } else if (has(h, new String[]{"mistral.ai"})) {
            name = "Mistral";
            wait = 22000;
        } else if (has(h, new String[]{"gemini.google.com", "bard.google.com"})) {
            name = "Gemini";
            conv = "/app/[0-9a-zA-Z]{6,}";
            wait = 24000;
        } else if (has(h, new String[]{"zhida.zhihu.com"})) {
            name = "知乎直答";
            conv = "/chat/[0-9A-Za-z-]{6,}";
            wait = 20000;
        } else if (has(h, new String[]{"xfyun.cn", "sparkdesk"})) {
            name = "讯飞星火";
            wait = 20000;
        } else if (has(h, new String[]{"sensetime.com"})) {
            name = "商量";
            wait = 20000;
        } else if (has(h, new String[]{"quark"})) {
            name = "夸克";
            wait = 20000;
        }
        P p = new P("x-" + h, name + "（未实测，按外站兜底）",
                new String[]{h}, conv, AI_STD,
                new String[]{"[class*=\"user-message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]", "[class*=\"user-bubble\"]"},
                PLUS_STD, 20000, 8);
        p.wait = wait;
        p.enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用", "开始聊天", "Start chatting", "Open chat", "New chat"};
        return p;
    }

    public static P of(String url) {
        String h = hostOf(url);
        if (h.length() == 0) {
            return GENERIC;
        }
        for (int i = 0; i < ALL.length; i++) {
            P p = ALL[i];
            for (int j = 0; j < p.hosts.length; j++) {
                String x = p.hosts[j];
                if (h.equals(x) || h.endsWith("." + x)) {
                    return p;
                }
            }
        }
        return extra(h);
    }

    public static String arr(String[] a) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < a.length; i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(org.json.JSONObject.quote(a[i]));
        }
        return b.append(']').toString();
    }

    public static String json(String url) {
        P p = of(url);
        StringBuilder b = new StringBuilder("{");
        b.append("\"k\":").append(org.json.JSONObject.quote(p.key));
        b.append(",\"name\":").append(org.json.JSONObject.quote(p.name));
        b.append(",\"conv\":").append(org.json.JSONObject.quote(p.conv));
        b.append(",\"ai\":").append(arr(p.ai));
        b.append(",\"user\":").append(arr(p.user));
        b.append(",\"plus\":").append(arr(p.plus));
        b.append(",\"max\":").append(p.max);
        b.append(",\"files\":").append(p.files);
        b.append(",\"wait\":").append(p.wait);
        b.append(",\"enter\":").append(arr(p.enter));
        b.append(",\"fresh\":").append(arr(p.fresh));
        b.append(",\"quota\":").append(arr(p.quota));
        return b.append('}').toString();
    }

    public static String brief(String url) {
        P p = of(url);
        return p.name + "（" + p.key + "）· 单条建议 ≤" + p.max + " 字 · "
                + (p.files <= 0 ? "不支持附件（长文自动分片，不浪费时间去点上传）" : "附件 ≤" + p.files + " 个")
                + " · 发送确认窗口 " + p.wait + "ms"
                + " · 新会话规则 " + (p.conv.length() == 0 ? "无（单地址，会话存在本机）" : p.conv)
                + (p.quota.length > 0 ? " · 有额度显示" : "");
    }
}
