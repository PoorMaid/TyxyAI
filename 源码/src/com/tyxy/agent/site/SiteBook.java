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
        public boolean probed = false;
        public String[] enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用", "Start chatting", "Open chat"};
        public String[] fresh = new String[]{"新对话", "新建对话", "新聊天", "新建聊天", "新会话", "开启新对话", "New chat", "New conversation"};
        public String[] quota = new String[0];
        public String[] junk = new String[0];
        public String[] input = new String[0];
        public String[] send = new String[0];
        public String mode = "";
        public String model = "";
        public String attach = "";
        public String newChat = "";
        public String item = "";
        public String[] feat = new String[0];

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

    static final String[] PLUS_FILE = new String[]{"上传文件", "上传文档", "上传图片", "添加附件", "附件", "文件",
            "upload", "attach", "file", "image"};

    static final String[] PLUS_DOC = new String[]{"上传文件", "上传文档", "文档", "资料", "知识库", "附件",
            "upload file", "upload document", "document", "attach"};

    static final String[] PLUS_IMG = new String[]{"添加图片", "上传图片", "图片", "image", "photo", "attach"};

    static final String[] PLUS_NONE = new String[0];

    static final P[] ALL = new P[]{
            new P("a1", "Agent123（agent123.codenews.cc）",
                    new String[]{"agent123.codenews.cc"},
                    "codenews\\.cc/chat/[0-9a-fA-F-]{8,}",
                    new String[]{".ai-content", "[class*=\"ai-content\"]", "[class*=\"markdown\"]"},
                    new String[]{".user-content", "[class*=\"user-content\"]", "[class*=\"user-msg\"]"},
                    PLUS_DOC, 20000, 10),
            new P("cw", "CodeNews（codenews.cc）",
                    new String[]{"codenews.cc"},
                    "",
                    new String[]{".ai-content", "[class*=\"chat-response\"]", "[class*=\"response-content\"]", "[class*=\"markdown\"]"},
                    new String[]{".user-content", "[class*=\"question\"]", "[class*=\"user-content\"]"},
                    PLUS_FILE, 20000, 10),
            new P("hw", "Homi（homiwork.com）",
                    new String[]{"homiwork.com"},
                    "",
                    new String[]{".markdown-content", "[class*=\"markdown-content\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"user-bubble\"]"},
                    PLUS_IMG, 20000, 8),
            new P("gm", "GPT.me（gpt.me）",
                    new String[]{"gpt.me"},
                    "gpt\\.me/zh/chat(#[a-z0-9]{4,})?",
                    new String[]{".cg-md", ".cg-msg-body", "[class*=\"cg-msg-body\"]", "[class*=\"prose\"]"},
                    new String[]{".cg-msg-user", "[class*=\"cg-msg-user\"]", "[class*=\"cg-bubble\"]"},
                    PLUS_IMG, 12000, 1),
            new P("cg", "ChaGPT（chagpt.ai）",
                    new String[]{"chagpt.ai"},
                    "",
                    new String[]{".prose-chat", "[class*=\"prose-chat\"]", "[class*=\"markdown\"]"},
                    new String[]{".bg-gpt-bubble", "[class*=\"bg-gpt-bubble\"]", ".flex.justify-end"},
                    PLUS_NONE, 20000, 0),
            new P("db", "豆包（doubao.com）",
                    new String[]{"doubao.com"},
                    "/chat/[0-9]{6,}",
                    new String[]{"[data-testid=\"message_text_content\"]", "[class*=\"flow-markdown\"]", "[class*=\"markdown\"]"},
                    new String[]{"[data-testid=\"send_message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]"},
                    PLUS_FILE, 20000, 10),
            new P("km", "Kimi（kimi.com）",
                    new String[]{"kimi.com", "moonshot.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"segment-content\"]"},
                    new String[]{"[class*=\"user-content\"]", "[class*=\"user-message\"]"},
                    PLUS_FILE, 30000, 10),
            new P("ty", "千问（qianwen.com）",
                    new String[]{"qianwen.com", "tongyi.com", "tongyi.aliyun.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"answerItem\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"questionItem\"]", "[class*=\"user-message\"]"},
                    PLUS_FILE, 20000, 10),
            new P("yb", "腾讯元宝（yuanbao.tencent.com）",
                    new String[]{"yuanbao.tencent.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"hyc-content\"]", "[class*=\"agent-chat__bubble__content\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"hyc-user\"]", "[class*=\"agent-chat__bubble--user\"]", "[class*=\"user-message\"]"},
                    PLUS_FILE, 20000, 10),
            new P("tg", "天工（tiangong.cn）",
                    new String[]{"tiangong.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", ".prose", "[class*=\"message-content\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"user-bubble\"]"},
                    PLUS_FILE, 20000, 10),
            new P("qw", "千问国际（chat.qwen.ai）",
                    new String[]{"chat.qwen.ai", "qwen.ai"},
                    "/c/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"chat-message\"]", "[class*=\"response-message-body\"]"},
                    new String[]{"[class*=\"user-message\"]", "[data-role=\"user\"]"},
                    PLUS_FILE, 30000, 10),
            new P("ds", "DeepSeek（chat.deepseek.com）",
                    new String[]{"chat.deepseek.com", "deepseek.com"},
                    "/a/chat/s/[0-9A-Za-z-]+",
                    new String[]{"[class*=\"ds-markdown\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"fbb737a4\"]", "[class*=\"user-message\"]", "[class*=\"message-user\"]"},
                    PLUS_DOC, 30000, 10),
            new P("zp", "智谱清言（chatglm.cn）",
                    new String[]{"chatglm.cn", "z.ai", "chatglm.zhipuai.cn"},
                    "/main/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", ".answer-content", "[class*=\"answer\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_DOC, 20000, 10),
            new P("wx", "文心一言（wenxin.baidu.com）",
                    new String[]{"wenxin.baidu.com", "yiyan.baidu.com", "chat.baidu.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", ".ci-article", "[class*=\"answer\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_DOC, 20000, 10),
            new P("hy", "腾讯混元（hunyuan.tencent.com）",
                    new String[]{"hunyuan.tencent.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"hyc-content\"]", "[class*=\"markdown\"]", "[class*=\"agent-chat__bubble__content\"]"},
                    new String[]{"[class*=\"hyc-user\"]", "[class*=\"user-message\"]"},
                    PLUS_DOC, 20000, 10),
            new P("nm", "纳米AI（work.n.cn）",
                    new String[]{"work.n.cn", "n.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"answer\"]", "[class*=\"message-content\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_DOC, 20000, 10),
            new P("mx", "MiniMax（agent.minimax.cn）",
                    new String[]{"agent.minimax.cn", "minimaxi.com", "hailuoai.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"message-content\"]", "[class*=\"tiptap\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"bubble-user\"]"},
                    PLUS_FILE, 20000, 10),
            new P("xh", "讯飞星火（xinghuo.xfyun.cn）",
                    new String[]{"xinghuo.xfyun.cn", "xfyun.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", ".spark-content", "[class*=\"answer\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_DOC, 20000, 10),
            new P("st", "商量（chat.sensetime.com）",
                    new String[]{"chat.sensetime.com", "sensetime.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"answer\"]", "[class*=\"message-content\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_DOC, 20000, 10),
            new P("zd", "知乎直答（zhida.zhihu.com）",
                    new String[]{"zhida.zhihu.com"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"RichText\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_NONE, 12000, 0),
            new P("nk", "nokeep（nokeep.ai）",
                    new String[]{"nokeep.ai"},
                    "nokeep\\.ai/chat(/[a-z0-9]{4,})?",
                    new String[]{".app-answer .md", ".md", "[class*=\"app-answer\"]"},
                    new String[]{".chat-bubble-user", "[class*=\"is-user\"]", "[class*=\"bubble-user\"]"},
                    new String[]{"添加到消息"},
                    20000, 6),
            new P("yw", "阶跃跃问（yuewen.cn）",
                    new String[]{"yuewen.cn", "stepfun.com", "stepfun.cn"},
                    "/chat/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"answer\"]", "[class*=\"message-content\"]"},
                    new String[]{"[class*=\"user-message\"]", "[class*=\"question\"]"},
                    PLUS_FILE, 20000, 10),
            new P("qk", "夸克搜索（quark.sm.cn）",
                    new String[]{"quark.sm.cn", "quark.cn", "sm.cn"},
                    "",
                    new String[]{"[class*=\"markdown\"]", "[class*=\"result\"]"},
                    new String[]{"[class*=\"query\"]"},
                    PLUS_NONE, 8000, 0),
            new P("gpt", "ChatGPT（chatgpt.com）",
                    new String[]{"chatgpt.com", "chat.openai.com", "openai.com"},
                    "/c/[0-9a-fA-F-]{8,}",
                    new String[]{"[data-message-author-role=\"assistant\"]", "[class*=\"markdown\"]"},
                    new String[]{"[data-message-author-role=\"user\"]", "[class*=\"whitespace-pre-wrap\"]"},
                    PLUS_FILE, 24000, 10),
            new P("cl", "Claude（claude.ai）",
                    new String[]{"claude.ai", "claude.com", "anthropic.com"},
                    "/chat/[0-9a-fA-F-]{8,}",
                    new String[]{".font-claude-message", "[class*=\"font-claude\"]", "[class*=\"markdown\"]"},
                    new String[]{"[data-testid=\"user-message\"]", "[class*=\"user-message\"]"},
                    PLUS_FILE, 24000, 10),
            new P("gmi", "Gemini（gemini.google.com）",
                    new String[]{"gemini.google.com", "bard.google.com"},
                    "/app/[0-9a-zA-Z]{6,}",
                    new String[]{"message-content", ".model-response-text", "[class*=\"markdown\"]"},
                    new String[]{"user-query", "[class*=\"query-text\"]"},
                    PLUS_FILE, 24000, 10),
            new P("gk", "Grok（grok.com）",
                    new String[]{"grok.com", "x.ai"},
                    "/c/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"message-bubble\"]", "[class*=\"response\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"items-end\"]", "[class*=\"user\"]"},
                    PLUS_FILE, 22000, 10),
            new P("px", "Perplexity（perplexity.ai）",
                    new String[]{"perplexity.ai"},
                    "/search/[0-9A-Za-z-]{6,}",
                    new String[]{"[class*=\"prose\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"group/query\"]", "[class*=\"query\"]"},
                    PLUS_FILE, 24000, 10),
            new P("cp", "Copilot（copilot.microsoft.com）",
                    new String[]{"copilot.microsoft.com", "copilot.microsoft365.com"},
                    "",
                    new String[]{"[data-content=\"ai-message\"]", "[class*=\"markdown\"]"},
                    new String[]{"[data-content=\"user-message\"]", "[class*=\"user-message\"]"},
                    PLUS_FILE, 20000, 6),
            new P("po", "Poe（poe.com）",
                    new String[]{"poe.com"},
                    "/chat/[0-9]{4,}",
                    new String[]{"[class*=\"Message_botMessageBubble\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"Message_humanMessageBubble\"]", "[class*=\"human\"]"},
                    PLUS_FILE, 22000, 10),
            new P("mi", "Mistral（chat.mistral.ai）",
                    new String[]{"chat.mistral.ai", "mistral.ai"},
                    "/chat/[0-9a-fA-F-]{8,}",
                    new String[]{"[class*=\"prose\"]", "[class*=\"markdown\"]"},
                    new String[]{"[class*=\"user\"]", "[class*=\"items-end\"]"},
                    PLUS_FILE, 24000, 10)
    };

    static {
        String[] waits = new String[]{"a1:14000", "cw:26000", "hw:16000", "gm:20000", "cg:22000", "db:16000",
                "km:18000", "ty:18000", "yb:16000", "tg:18000", "qw:18000", "ds:16000", "zp:18000",
                "wx:18000", "hy:18000", "nm:18000", "mx:18000", "xh:18000", "st:18000", "zd:18000",
                "nk:24000", "yw:18000", "qk:14000", "gpt:24000", "cl:24000", "gmi:24000", "gk:22000",
                "px:26000", "cp:24000", "po:22000", "mi:22000"};
        for (int i = 0; i < ALL.length; i++) {
            P p = ALL[i];
            SiteUi.apply(p);
            for (int j = 0; j < waits.length; j++) {
                int c = waits[j].indexOf(':');
                if (c > 0 && waits[j].substring(0, c).equals(p.key)) {
                    p.wait = Integer.parseInt(waits[j].substring(c + 1));
                }
            }
            if ("a1".equals(p.key) || "cw".equals(p.key) || "hw".equals(p.key) || "gm".equals(p.key)
                    || "cg".equals(p.key) || "db".equals(p.key) || "km".equals(p.key) || "ty".equals(p.key)
                    || "yb".equals(p.key) || "tg".equals(p.key) || "qw".equals(p.key)
                    || "nk".equals(p.key)) {
                p.probed = true;
            }
            if ("nk".equals(p.key)) {
                p.enter = new String[]{"跳过", "开始聊天", "免费开始对话", "开始对话", "进入对话"};
                p.fresh = new String[]{"新对话", "新建对话"};
                p.junk = new String[]{"跳过", "关闭", "知道了"};
                p.quota = new String[0];
            } else if ("cg".equals(p.key)) {
                p.enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用"};
                p.junk = new String[]{"知道了", "关闭"};
            } else if ("gm".equals(p.key)) {
                p.enter = new String[]{"打开对话", "开始对话", "进入对话", "开始使用", "免费开始对话"};
                p.quota = new String[]{"今日还剩", "#cg-credits-n", ".cg-credits-n", "#cg-credits"};
                p.fresh = new String[]{"开启新对话", "新对话", "新建对话", "New chat"};
                p.junk = new String[]{"知道了", "关闭", "稍后"};
            } else if ("cw".equals(p.key)) {
                p.junk = new String[]{"关闭", "×", "Close"};
            } else if ("a1".equals(p.key)) {
                p.junk = new String[]{"关闭", "×", "知道了"};
            } else if ("db".equals(p.key) || "km".equals(p.key) || "ty".equals(p.key) || "yb".equals(p.key)
                    || "tg".equals(p.key) || "qw".equals(p.key)) {
                p.enter = new String[]{"开始对话", "立即对话", "新对话", "随便问", "有什么可以帮你的", "发消息"};
                p.fresh = new String[]{"新对话", "新建对话", "开启新对话", "新建会话", "新聊天", "New chat"};
            } else if ("hw".equals(p.key)) {
                p.junk = new String[]{"仅限必要项", "全部接受", "取消", "跳过"};
                p.enter = new String[]{"开始聊天", "开始对话", "新对话", "发消息"};
            } else if ("xh".equals(p.key)) {
                p.enter = new String[]{"立即对话", "开始对话", "免费体验", "去对话"};
            } else if ("qk".equals(p.key)) {
                p.enter = new String[]{"AI 搜索", "去搜索", "开始搜索"};
            } else if ("gmi".equals(p.key) || "gpt".equals(p.key) || "cl".equals(p.key) || "gk".equals(p.key)
                    || "px".equals(p.key) || "cp".equals(p.key) || "po".equals(p.key) || "mi".equals(p.key)) {
                p.enter = new String[]{"Start chatting", "New chat", "开始对话", "Start now", "Chat now"};
            }
        }
    }

    public static final P GENERIC = new P("gen", "通用",
            new String[0], "",
            new String[]{"[class*=\"markdown\"]", "[class*=\"message-content\"]", "[class*=\"chat-message\"]", "[role=\"article\"]"},
            new String[]{"[class*=\"user-message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]"},
            PLUS_FILE, 16000, 8);

    static String hostOf(String url) {
        if (url == null) {
            return "";
        }
        String s = url.toLowerCase(java.util.Locale.US);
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
    static final int MAX_EXTRA = 64;

    static P extra(String host) {
        synchronized (EXTRA) {
            P p = EXTRA.get(host);
            if (p != null) {
                return p;
            }
            p = guess(host);
            EXTRA.put(host, p);
            if (EXTRA.size() > MAX_EXTRA) {
                java.util.Iterator<String> it = EXTRA.keySet().iterator();
                int half = MAX_EXTRA / 2;
                for (int i = 0; i < half && it.hasNext(); i++) {
                    it.next();
                    it.remove();
                }
            }
            return p;
        }
    }

    static P guess(String host) {
        String h = host.toLowerCase(java.util.Locale.US);
        P p = new P("x-" + h, host + "（自定义站·首次用点校准）",
                new String[]{h}, "",
                new String[]{"[class*=\"markdown\"]", "[class*=\"message-content\"]", "[role=\"article\"]"},
                new String[]{"[class*=\"user-message\"]", "[class*=\"message-user\"]", "[data-role=\"user\"]", "[class*=\"user-bubble\"]"},
                PLUS_FILE, 16000, 8);
        p.wait = 20000;
        p.enter = new String[]{"免费开始对话", "开始对话", "打开对话", "进入对话", "开始使用", "开始聊天",
                "Start chatting", "Open chat", "New chat"};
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

    public static P byKey(String key) {
        if (key == null || key.length() == 0) {
            return null;
        }
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].key.equals(key)) {
                return ALL[i];
            }
        }
        return null;
    }

    public static int count() {
        return ALL.length;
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
        b.append(",\"input\":").append(arr(p.input));
        b.append(",\"send\":").append(arr(p.send));
        b.append(",\"mode\":").append(org.json.JSONObject.quote(p.mode));
        b.append(",\"model\":").append(org.json.JSONObject.quote(p.model));
        b.append(",\"attach\":").append(org.json.JSONObject.quote(p.attach));
        b.append(",\"newChat\":").append(org.json.JSONObject.quote(p.newChat));
        b.append(",\"item\":").append(org.json.JSONObject.quote(p.item));
        b.append(",\"feat\":").append(arr(p.feat));
        b.append(",\"ai\":").append(arr(p.ai));
        b.append(",\"user\":").append(arr(p.user));
        b.append(",\"plus\":").append(arr(p.plus));
        b.append(",\"max\":").append(p.max);
        b.append(",\"files\":").append(p.files);
        b.append(",\"wait\":").append(p.wait);
        b.append(",\"probed\":").append(p.probed);
        b.append(",\"enter\":").append(arr(p.enter));
        b.append(",\"fresh\":").append(arr(p.fresh));
        b.append(",\"quota\":").append(arr(p.quota));
        b.append(",\"junk\":").append(arr(p.junk));
        return b.append('}').toString();
    }

    public static String jsByKey(String key) {
        P p = byKey(key);
        if (p == null || p.hosts.length == 0) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        b.append("(function(){var P=window.__tyxySite||{};var S=");
        b.append(json("https://" + p.hosts[0]));
        b.append(";for(var k in S){P[k]=S[k];}P.book=").append(org.json.JSONObject.quote(p.key));
        b.append(";window.__tyxySite=P;})();");
        return b.toString();
    }

    public static String detail(String url) {
        P p = of(url);
        StringBuilder b = new StringBuilder();
        b.append(p.name).append("（").append(p.key).append("）");
        b.append(p.probed ? " · 本机实测" : " · 按结构编写，首次用点校准");
        b.append("\n单条建议 ≤").append(p.max).append(" 字 · 附件 ").append(p.files <= 0 ? "不支持" : "≤" + p.files + " 个");
        b.append("\n发送确认窗口 ").append(p.wait).append("ms");
        b.append("\n新会话规则 ").append(p.conv.length() == 0 ? "单地址，会话存在本机" : p.conv);
        b.append("\n输入框：").append(join(p.input));
        b.append("\n发送键：").append(join(p.send));
        b.append("\n回复区：").append(join(p.ai));
        b.append("\n用户气泡：").append(join(p.user));
        b.append("\n附件入口：").append(p.attach.length() == 0 ? "无" : p.attach);
        b.append("\n模式选择：").append(p.mode.length() == 0 ? "无" : p.mode);
        b.append("\n模型选择：").append(p.model.length() == 0 ? "无" : p.model);
        b.append("\n新对话按钮：").append(p.newChat.length() == 0 ? "无" : p.newChat);
        b.append("\n历史条目：").append(p.item.length() == 0 ? "无" : p.item);
        b.append("\n进入/引导：").append(join(p.enter));
        b.append("\n遮挡清理：").append(join(p.junk));
        b.append("\n额度显示：").append(p.quota.length == 0 ? "这一站不显示" : join(p.quota));
        b.append("\n页面能力：").append(join(p.feat));
        return b.toString();
    }

    static String join(String[] a) {
        if (a == null || a.length == 0) {
            return "无";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length; i++) {
            if (i > 0) {
                b.append(" / ");
            }
            b.append(a[i]);
        }
        return b.toString();
    }

    public static String brief(String url) {
        P p = of(url);
        return p.name + "（" + p.key + "）"
                + (p.probed ? " · 输入框本机实测过" : " · 按该站结构写的，首次用点校准")
                + " · 单条建议 ≤" + p.max + " 字 · "
                + (p.files <= 0 ? "不支持附件（长文自动分片，不浪费时间去点上传）" : "附件 ≤" + p.files + " 个")
                + " · 输入框 " + p.input.length + " 组候选 · 发送键 " + p.send.length + " 组候选"
                + " · 发送确认窗口 " + p.wait + "ms"
                + " · 新会话规则 " + (p.conv.length() == 0 ? "单地址，会话存在本机" : p.conv)
                + (p.quota.length > 0 ? " · 有额度显示" : "");
    }
}
