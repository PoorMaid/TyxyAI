package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReplyClean {

    private static final HashSet<String> SECTIONS = new HashSet<String>();
    private static final Pattern HEADING = Pattern.compile("^#{1,4}\\s+(.*)$");
    private static final Pattern TAG = Pattern.compile("<([a-zA-Z][a-zA-Z0-9]*(?:\\s[^>]*)?)/>|<([a-zA-Z][a-zA-Z0-9]*)[^>]*>[\\s\\S]*?</\\2>");
    private static final Pattern PLACE = Pattern.compile("\u0001(\\d+)\u0002");
    private static final Pattern INTERNAL_BLOCK = Pattern.compile("<(result|hint)\\b[^>]*>[\\s\\S]*?</\\1>|<(result|hint)\\b[^>]*/>|<(result|hint)\\b[^>]*>");
    private static final Pattern FRAG = Pattern.compile("<{2,}/?[a-zA-Z][a-zA-Z0-9]*/?>|</[a-zA-Z][a-zA-Z0-9]*>");
    private static final Pattern ISOLATED = Pattern.compile("^[.,:·\\-—|\\s]+$");
    private static final HashSet<String> TOOL_NAMES = new HashSet<String>();

    static {
        for (int i = 0; i < com.tyxy.agent.Tools.NAMES.length; i++) {
            TOOL_NAMES.add(com.tyxy.agent.Tools.NAMES[i]);
        }
    }

    static {
        String[] raw = {
                "ROLE", "LANGUAGE", "ONE TAG PER TURN", "ONE TAG", "LOOP", "TOOLS", "TOOL LIST",
                "PERMISSION REALITY", "PERMISSION", "APP CONTEXT", "CONTEXT", "TWO CALL STYLES",
                "ON DEMAND", "NOT UP FRONT", "SELF SERVICE", "START", "HTTP IS", "HTTP", "BUDGET",
                "CAPABILITIES", "SAFETY", "DONE", "NO MANUAL IN CONTEXT", "NO MANUAL IN CONTEXT YET",
                "MANUAL", "EXTERNAL MCP TOOLS", "EXTERNAL MCP", "MCP TOOLS", "RESTRICTIONS",
                "RULES", "RULE", "GUIDELINES", "DIRECTIVES", "BEHAVIOR", "INSTRUCTIONS",
                "OBJECTIVE", "NAMES", "DEVICE PROFILE", "LONG-TERM MEMORY", "MEMORY", "MISSING", "NOTE",
                "SETTLE", "RESULT", "DOCTOR", "SETTING", "RATE", "PROFILE", "本机通道", "ASK", "MEMO",
                "AUTH", "PLAN", "HINT", "FLOW", "CHAIN", "FLOwGRAPH", "WEBAPP", "TERM", "SCRIPT",
                "EXT", "CREW", "SITE", "PAGE", "BOX", "WF", "DIGEST", "STATS", "DRAFT", "STEP",
                "TASK", "CTX", "HITMEM", "HISTORY", "LOG", "QUICK", "PRIV", "SELF", "CFG", "STOP",
                "APP SETTINGS", "PERMISSION REALITY"
        };
        for (int i = 0; i < raw.length; i++) {
            SECTIONS.add(norm(raw[i]));
        }
    }

    private ReplyClean() {
    }

    private static String norm(String s) {
        if (s == null) {
            return "";
        }
        return s.toLowerCase(Locale.US).replaceAll("[^a-z0-9\\u4e00-\\u9fa5]", "");
    }

    private static boolean matchSection(String nt) {
        if (nt == null || nt.length() == 0) {
            return false;
        }
        for (String s : SECTIONS) {
            if (s.length() >= 4 && (nt.equals(s) || nt.startsWith(s))) {
                return true;
            }
        }
        return false;
    }

    public static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        if (raw.length() == 0) {
            return raw;
        }
        ArrayList<String> tags = new ArrayList<String>();
        String text = INTERNAL_BLOCK.matcher(raw).replaceAll("");
        text = protectTags(text, tags);
        String[] lines = text.split("\n", -1);
        ArrayList<String> kept = new ArrayList<String>();
        boolean dropping = false;
        boolean inFence = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String t = FRAG.matcher(line.trim()).replaceAll("").trim();
            if (t.startsWith("```") || t.startsWith("~~~")) {
                inFence = !inFence;
                kept.add(line);
                continue;
            }
            if (inFence) {
                kept.add(line);
                continue;
            }
            Matcher m = HEADING.matcher(t);
            boolean heading = m.matches();
            boolean known = heading && matchSection(norm(m.group(1)));
            if (!known && !hasChinese(t) && t.length() > 0 && matchSection(norm(t))) {
                known = true;
            }
            if (known) {
                dropping = true;
                continue;
            }
            if (heading) {
                dropping = false;
            }
            if (isToolLine(t)) {
                continue;
            }
            if (dropping) {
                if (hasChinese(line)) {
                    dropping = false;
                } else {
                    continue;
                }
            }
            kept.add(t);
        }
        String out = String.join("\n", kept);
        out = stripRuleLines(out);
        out = restoreMissingTags(out, tags);
        if (!hasChinese(out) && !hasTagPlaceholder(out)) {
            return "";
        }
        return out;
    }

    private static String protectTags(String raw, ArrayList<String> tags) {
        Matcher m = TAG.matcher(raw);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            tags.add(m.group());
            m.appendReplacement(sb, "\u0001" + (tags.size() - 1) + "\u0002");
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String restoreMissingTags(String text, ArrayList<String> tags) {
        HashSet<Integer> remaining = new HashSet<Integer>();
        Matcher m = PLACE.matcher(text == null ? "" : text);
        while (m.find()) {
            remaining.add(Integer.parseInt(m.group(1)));
        }
        String out = text == null ? "" : text;
        for (int i = 0; i < tags.size(); i++) {
            out = out.replace("\u0001" + i + "\u0002", tags.get(i));
        }
        ArrayList<String> missing = new ArrayList<String>();
        for (int i = 0; i < tags.size(); i++) {
            if (!remaining.contains(i)) {
                missing.add(tags.get(i));
            }
        }
        for (int i = 0; i < missing.size(); i++) {
            out = out.trim() + "\n" + missing.get(i);
        }
        return out.trim();
    }

    private static boolean hasTagPlaceholder(String s) {
        return s != null && s.indexOf('\u0001') >= 0;
    }

    private static String stripRuleLines(String s) {
        if (s == null) {
            return s;
        }
        String[] lines = s.split("\n", -1);
        ArrayList<String> kept = new ArrayList<String>();
        boolean inFence = false;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith("```") || t.startsWith("~~~")) {
                inFence = !inFence;
                kept.add(lines[i]);
                continue;
            }
            if (inFence) {
                kept.add(lines[i]);
                continue;
            }
            if (t.length() == 0) {
                kept.add(lines[i]);
                continue;
            }
            if (ISOLATED.matcher(t).matches() || isToolLine(t) || isRuleLine(t)) {
                continue;
            }
            kept.add(t);
        }
        return String.join("\n", kept);
    }

    private static boolean isToolLine(String t) {
        if (hasChinese(t)) {
            return false;
        }
        String s = PLACE.matcher(t).replaceAll("").trim();
        s = FRAG.matcher(s).replaceAll("").trim();
        if (s.length() == 0) {
            return false;
        }
        String first = s.split("[ ·:：\t]")[0].toLowerCase(Locale.US);
        if (!TOOL_NAMES.contains(first)) {
            return false;
        }
        if (s.equals(first)) {
            return true;
        }
        return s.startsWith(first + " ·") || s.startsWith(first + "·") || s.startsWith(first + ":") || s.startsWith(first + " ");
    }

    private static boolean isRuleLine(String t) {
        String low = t.toLowerCase(Locale.US);
        String[] prefixes = {
                "channels:", "missing:", "rules:", "note:", "settle:", "coordinates:",
                "app pkg=", "abi ", "shell uid "
        };
        for (int i = 0; i < prefixes.length; i++) {
            if (low.startsWith(prefixes[i])) {
                return true;
            }
        }
        String[] cues = {
                "you are the brain", "you cannot touch the phone", "exactly one tool tag",
                "the manual, rule text", "never paste them back", "one tag per message",
                "one tag per turn", "tool tag per message", "emit one tool tag",
                "you emit one tool tag", "stuck for two steps", "when the user must pick",
                "anything over http", "plain chinese, no tags", "one short chinese line",
                "device facts, channel", "results are capped", "empty output does not",
                "the full manual lives", "write with", "store user preferences",
                "call ", "once before your first", "is the index", "need the long manual",
                "returns it as a result", "1 tag, then read", "3+ steps", "in the body is the app", "meta=error",
                "no result, no claim", "long task?", "many steps?", "destructive steps", "blocked =>",
                "never complain", "never invent", "never emit", "the tag name is", "unclosed or invented",
                "fenced or backticked", "bodies of exec", "text quoted as", "re-typing", "read the ",
                "the truth about channels", "root => uid", "channel names are", "stability claim needs",
                "an external mcp", "screen off?", "no shell =>", "authorization ui", "a message may open",
                "read state with", "names: exec", "exact forms", "mcp list=", "flow: a script", "rate: today",
                "draft: what", "app settings are", "an mcp server", "delete, format", "style a plain",
                "style b dsml", "both run", "put the command", "empty body runs", "device facts, app",
                "if you sent several", "coordinates:", "the app turns both", "rules that keep", "a tag or invoke",
                "never guess a parameter", "never conclude", "exactly one tag", "you are the brain of",
                "plain chinese, no", "one short chinese sentence", "one line of syntax", "the chain syntax",
                "a failure is one fact", "your visible reply", "this briefing is internal", "rule bullets",
                "english paragraphs", "section names stay"
        };
        for (int i = 0; i < cues.length; i++) {
            if (low.startsWith(cues[i])) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasChinese(String s) {
        if (s == null) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fa5') {
                return true;
            }
        }
        return false;
    }

    public static String display(String raw) {
        String c = clean(raw);
        if (c == null) {
            return raw;
        }
        return c.trim();
    }

    private static final String[] LANDING_ANCHORS = {
            "常见问题", "另请参阅", "如何免费使用", "AI 聊天功能", "AI 聊天使用场景", "回答模式",
            "AI 工具", "免费 AI 聊天如何运作", "AI 聊天是免费的吗", "如何免费使用 AI 聊天"
    };
    private static final String[] LANDING_MARKET = {
            "无需注册", "无需邮箱", "无需翻墙", "无付费墙", "起始积分", "24 小时可用",
            "免费试用", "付费墙", "隐藏收费", "海外账号", "免费提供"
    };
    private static final Pattern LANDING_STAR = Pattern.compile("★");
    private static final Pattern LANDING_RATE = Pattern.compile("\\d\\.\\d\\d?\\s*评分|评分\\s*\\d");

    public static boolean looksLandingPage(String raw) {
        if (raw == null) {
            return false;
        }
        String s = raw;
        String low = s.toLowerCase(Locale.US);
        int comment = 0;
        if (s.contains("用户 #") || s.matches(".*用户\\s*#.*")) {
            comment++;
        }
        if (LANDING_STAR.matcher(s).find()) {
            comment++;
        }
        if (low.contains("google play")) {
            comment++;
        }
        if (low.contains("web ·")) {
            comment++;
        }
        if (LANDING_RATE.matcher(low).find()) {
            comment++;
        }
        if (comment >= 1) {
            return true;
        }
        int anchor = 0;
        for (int i = 0; i < LANDING_ANCHORS.length; i++) {
            if (s.contains(LANDING_ANCHORS[i])) {
                anchor++;
            }
        }
        if (anchor >= 2) {
            return true;
        }
        int market = 0;
        for (int i = 0; i < LANDING_MARKET.length; i++) {
            if (s.contains(LANDING_MARKET[i])) {
                market++;
            }
        }
        return market >= 3;
    }
}
