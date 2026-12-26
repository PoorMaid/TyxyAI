package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ReplyClean {

    private static final HashSet<String> SECTIONS = new HashSet<String>();
    private static final Pattern HEADING = Pattern.compile("^#{1,4}\\s+(.*)$");
    private static final Pattern TAG = Pattern.compile("<[a-zA-Z][a-zA-Z0-9]*(?:\\s[^>]*)?/>|<[a-zA-Z][a-zA-Z0-9]*(?:\\s[^>]*)?>[\\s\\S]*?</[a-zA-Z][a-zA-Z0-9]*>");
    private static final Pattern PLACE = Pattern.compile("\u0001(\\d+)\u0002");
    private static final Pattern INTERNAL_BLOCK = Pattern.compile("<(result|hint)\\b[^>]*>[\\s\\S]*?</(result|hint)>|<(result|hint)\\b[^>]*/>");

    static {
        String[] raw = {
                "ROLE", "LANGUAGE", "ONE TAG PER TURN", "ONE TAG", "LOOP", "TOOLS", "TOOL LIST",
                "PERMISSION REALITY", "PERMISSION", "APP CONTEXT", "CONTEXT", "TWO CALL STYLES",
                "ON DEMAND", "NOT UP FRONT", "SELF SERVICE", "START", "HTTP IS", "BUDGET",
                "CAPABILITIES", "SAFETY", "DONE", "NO MANUAL IN CONTEXT", "NO MANUAL IN CONTEXT YET",
                "MANUAL", "EXTERNAL MCP TOOLS", "EXTERNAL MCP", "MCP TOOLS", "RESTRICTIONS",
                "RULES", "RULE", "GUIDELINES", "DIRECTIVES", "BEHAVIOR", "INSTRUCTIONS",
                "OBJECTIVE", "NAMES", "DEVICE PROFILE", "LONG-TERM MEMORY", "MISSING", "NOTE",
                "SETTLE", "RESULT", "DOCTOR", "SETTING", "RATE", "PROFILE", "MEMORY", "本机通道"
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
            String t = line.trim();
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
            if (!known && !hasChinese(t) && t.length() > 0 && t.length() < 50
                    && !t.contains(".") && matchSection(norm(t))) {
                known = true;
            }
            if (known) {
                dropping = true;
                continue;
            }
            if (heading) {
                dropping = false;
            }
            if (dropping) {
                if (hasChinese(line)) {
                    dropping = false;
                } else {
                    continue;
                }
            }
            kept.add(line);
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
            if (isRuleLine(t)) {
                continue;
            }
            kept.add(lines[i]);
        }
        return String.join("\n", kept);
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
                "the full manual lives", "write with <memo", "store user preferences"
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
}
