package com.tyxy.agent.core;

public final class Intent {

    public static final String CHAT = "chat";
    public static final String SEARCH = "search";
    public static final String FILE = "file";
    public static final String UI = "ui";
    public static final String BUILD = "build";
    public static final String CREW = "crew";
    public static final String WEB = "web";
    public static final String OTHER = "other";

    private Intent() {
    }

    static boolean has(String t, String k) {
        return t.indexOf(k) >= 0;
    }

    static boolean hasAny(String t, String[] ks) {
        for (int i = 0; i < ks.length; i++) {
            if (has(t, ks[i])) {
                return true;
            }
        }
        return false;
    }

    public static String classify(String raw) {
        String t = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.US);
        if (t.length() == 0) {
            return OTHER;
        }
        String[] build = {"打包", "编译", "构建", "安装", "发版", "release", "build", "compile", "打包成", "apk", "安装包", "签名"};
        String[] crew = {"编队", "子任务", "流程", "工作流", "批量", "分步", "一套", "全部", "逐个", "节点", "跑图", "workflow", "crew", "多步"};
        String[] web = {"网页", "网址", "浏览", "打开网站", "http://", "https://", "下载网页", "站点", "页面"};
        String[] file = {"文件", "目录", "路径", "读文件", "写文件", "改文件", "整理文件", "压缩", "解压", "删除文件", "备份", "文档", "txt", "pdf", "脚本", "配置文件", "目录里", "sdcard", "/sdcard", "文件里", "复制", "移动文件"};
        String[] ui = {"打开应用", "打开 app", "点开", "点一下", "滑动", "滑到", "截图", "界面", "设置项", "关闭应用", "应用列表", "应用信息", "按键", "返回键", "音量", "亮度", "定位", "手电筒", "通知"};
        String[] search = {"搜索", "查资料", "查一下", "了解一下", "是什么", "怎么回事", "有哪些", "推荐", "找一下", "信息", "资料", "对比"};
        if (hasAny(t, build)) {
            return BUILD;
        }
        if (hasAny(t, crew)) {
            return CREW;
        }
        if (hasAny(t, web)) {
            return WEB;
        }
        if (hasAny(t, file)) {
            return FILE;
        }
        if (hasAny(t, ui)) {
            return UI;
        }
        if (hasAny(t, search)) {
            return SEARCH;
        }
        String[] chat = {"谢谢", "你好", "在吗", "解释", "写一段", "写个", "文案", "句子", "翻译", "总结", "读后感", "笑话", "故事", "介绍一下自己", "天气", "心情"};
        if (hasAny(t, chat)) {
            return CHAT;
        }
        return OTHER;
    }

    public static String label(String key) {
        if (BUILD.equals(key)) {
            return "打包构建";
        }
        if (CREW.equals(key)) {
            return "编队多步";
        }
        if (WEB.equals(key)) {
            return "网页浏览";
        }
        if (FILE.equals(key)) {
            return "文件处理";
        }
        if (UI.equals(key)) {
            return "界面操作";
        }
        if (SEARCH.equals(key)) {
            return "查资料";
        }
        if (CHAT.equals(key)) {
            return "闲聊问答";
        }
        return "其他";
    }

    public static String ambiguity(String raw) {
        String t = raw == null ? "" : raw.trim();
        String tl = t.toLowerCase(java.util.Locale.US);
        StringBuilder sb = new StringBuilder();
        if (t.length() == 0) {
            return "空指令";
        }
        if (t.length() <= 4 && !hasAny(tl, new String[]{"打开", "截图", "返回", "刷新", "停止", "开始", "清理", "下载"})) {
            sb.append("过短，缺要做什么；");
        }
        String[] pron = {"它", "这个", "那个", "这台", "那台", "上面", "之前那个", "刚才那个", "上面那个", "那一个", "这一个"};
        boolean pro = false;
        for (int i = 0; i < pron.length; i++) {
            if (has(tl, pron[i])) {
                pro = true;
                break;
            }
        }
        if (pro && !hasAny(tl, new String[]{"文件", "应用", "网页", "页面", "目录", "站", "链接"})) {
            sb.append("指代不明，缺具体对象；");
        }
        String[] vague = {"弄一下", "搞一下", "处理一下", "帮忙弄", "帮我弄", "看看", "弄好", "搞定", "收拾一下", "优化一下", "整一下", "搞一下它"};
        if (hasAny(tl, vague)) {
            sb.append("动作空泛，缺具体目标；");
        }
        String key = classify(raw);
        boolean fileLike = FILE.equals(key) || BUILD.equals(key);
        boolean hasPath = hasAny(tl, new String[]{"/", "sdcard", "目录", "文件", ".txt", ".pdf", ".zip", ".apk", ".js", ".md", "路径", "名字叫", "名为"});
        if (fileLike && !hasPath) {
            sb.append("文件类动作但没给路径或文件名；");
        }
        String[] multi = {"还是", "哪个", "哪些", "或者", "二选一", "还是选", "挑哪个", "哪个好"};
        if (hasAny(tl, multi)) {
            sb.append("有多个候选，未指明选哪个；");
        }
        return sb.toString();
    }

    public static boolean isClear(String raw) {
        return ambiguity(raw).length() == 0;
    }
}
