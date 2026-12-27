package com.tyxy.agent.core;

public final class Art {

    public static final class S {
        public String id = "";
        public String name = "";
        public String home = "";
        public String input = "";
        public String go = "";
        public String note = "";
        public boolean direct = false;
    }

    static S mk(String id, String name, String home, String input, String go, String note) {
        S s = new S();
        s.id = id;
        s.name = name;
        s.home = home;
        s.input = input;
        s.go = go;
        s.note = note;
        return s;
    }

    public static S[] all() {
        S direct = mk("pollinations", "Pollinations 直连", "https://image.pollinations.ai/prompt/", "", "",
                "免密直连 GET，Flux 模型，不开浏览器；约 45 秒限 1 张，超了会 402");
        direct.direct = true;
        return new S[]{
                direct,
                mk("perchanceai", "PerchanceAI", "https://perchanceai.art/zh", "#imagein-prompt",
                        "免费生成图片|生成图片|Generate|生成", "免登录，实测可用；结果图 alt 带提示词"),
                mk("image25", "Image25", "https://image25.app/zh", "textarea",
                        "生成|Generate|创建", "免登录 GPT Image 站，未逐项实测"),
                mk("freegen", "FreeGen", "https://freegen.art/zh", "textarea",
                        "生成|Generate|Create", "常被 Cloudflare 挡，挡了只能人工过"),
                mk("clotheschange", "ClothesChange", "https://clotheschange.ai/ai-video-face-swap", "textarea",
                        "Generate|生成|Swap", "换装/换脸类，用途窄，常有 Cloudflare")
        };
    }

    public static S byId(String id) {
        String k = id == null ? "" : id.trim().toLowerCase(java.util.Locale.US);
        S[] l = all();
        for (int i = 0; i < l.length; i++) {
            if (l[i].id.equals(k) || l[i].name.toLowerCase(java.util.Locale.US).contains(k) || l[i].home.toLowerCase(java.util.Locale.US).contains(k)) {
                return l[i];
            }
        }
        return l[0];
    }

    public static String text() {
        S[] l = all();
        StringBuilder b = new StringBuilder();
        b.append("能做图的站（AI 可以直接调它们出图，结果给图片地址）：\n");
        for (int i = 0; i < l.length; i++) {
            b.append(i + 1).append(". ").append(l[i].name).append(" ").append(l[i].home).append("\n");
            b.append("   ").append(l[i].note).append("\n");
        }
        b.append("\n用：<art do=\"gen\" prompt=\"画面描述\" site=\"perchanceai\"/>（不给 site 就用第一个）\n");
        b.append("它在后台窗口跑，出图了会把图片地址发到对话里；你自己也能点开那个窗口看进度。");
        return b.toString();
    }
}
