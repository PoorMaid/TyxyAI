package com.tyxy.agent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Tools {

    public static final int RESULT_MAX = 3000;
    public static final int WRITE_MAX = 40000;

    public static class Call {
        public String name;
        public String body;
        public String attrs;
        public int at;
    }

    public static final ArrayList<String> errors = new ArrayList<String>();

    public static final ArrayList<String> unknown = new ArrayList<String>();

    static int dist(String a, String b) {
        int n = a.length();
        int m = b.length();
        if (n == 0) {
            return m;
        }
        if (m == 0) {
            return n;
        }
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = prev[j] + 1;
                if (cur[j - 1] + 1 < v) {
                    v = cur[j - 1] + 1;
                }
                if (prev[j - 1] + cost < v) {
                    v = prev[j - 1] + cost;
                }
                cur[j] = v;
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[m];
    }

    static String suggest(String name) {
        String n = name.toLowerCase(java.util.Locale.US);
        String best = null;
        int bd = 99;
        for (int i = 0; i < NAMES.length; i++) {
            String k = NAMES[i];
            if (n.length() >= 3 && (k.indexOf(n) >= 0 || n.indexOf(k) >= 0) && !k.equals(n)) {
                return "，是不是想用 <" + k + ">？";
            }
            int d = dist(n, k);
            if (d < bd) {
                bd = d;
                best = k;
            }
        }
        if (best != null && bd <= 2) {
            return "，是不是想用 <" + best + ">？";
        }
        return "，工具名全表用 <help topic=\"tools\"/> 查一次";
    }

    static void noteUnknown(String name) {
        if (name == null || name.length() == 0) {
            return;
        }
        String n = name.toLowerCase(java.util.Locale.US);
        if (n.equals("result") || n.equals("hint") || n.equals("healed") || n.equals("heal")
                || n.equals("details") || n.equals("summary") || n.equals("br") || n.equals("p")
                || n.equals("b") || n.equals("i") || n.equals("code") || n.equals("pre")
                || n.equals("span") || n.equals("div") || n.equals("a") || n.equals("think")
                || n.equals("status") || n.equals("plan") || n.equals("mem") || n.equals("img")) {
            return;
        }
        for (int i = 0; i < unknown.size(); i++) {
            if (unknown.get(i).equals(n)) {
                return;
            }
        }
        if (unknown.size() < 6) {
            unknown.add(n);
        }
    }
    static final Pattern ATTR = Pattern.compile("([\\w-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s/>]+))");
    static final Pattern TAG = Pattern.compile("<([A-Za-z][\\w-]*)([^<>]*)>");
    static boolean dsmlUsed = false;

    static int curlBad = 0;

    static final String[] HTML = {"div", "span", "p", "b", "i", "u", "br", "hr", "img", "a", "ul", "ol", "li",
            "h1", "h2", "h3", "h4", "h5", "h6", "table", "tr", "td", "th", "pre", "code", "em", "strong",
            "blockquote", "details", "summary", "sup", "sub", "font", "center", "input", "button", "textarea"};

    static final String QSEG = "(?:\"[^\"]*\"|'[^']*'|[^>])";
    static final Pattern SELF = Pattern.compile("<(\\w+)(" + QSEG + "*?)/>", Pattern.DOTALL);
    static final Pattern PAIR = Pattern.compile("<(\\w+)(" + QSEG + "*)>([\\s\\S]*?)</\\1>", Pattern.DOTALL);
    static final Pattern FENCE = Pattern.compile("```[\\s\\S]*?```");
    public static final String[] NAMES = {"exec", "read", "ls", "ocr", "tap", "pixel", "wait", "write",
            "screen", "shot", "image", "clip", "click", "swipe", "key", "open", "type", "waitfor",
            "longpress", "scroll", "memo", "msg", "file", "fileread", "help", "ui", "auth", "mode", "apps",
            "sysinfo", "find", "vol", "sleep", "wake", "appinfo", "intent", "http", "zip", "unzip", "shrink",
            "say", "shutup", "rm", "rmdir", "mkdir", "cp", "mv", "grep", "replace", "alarm", "cap",
            "torch", "notify", "settings", "regen", "copy", "cron", "loc", "ask", "dismiss", "env", "plan", "bak",
            "mcp", "stop", "self", "cfg", "quick", "priv", "steps", "history", "task", "ctx", "battery", "net", "scrollto", "log", "fails", "hitmem", "pm", "act", "hash", "calc", "time", "du", "mem", "img", "dl", "diff", "count", "csv", "b64", "regex", "json", "sort", "webtext", "units", "rand", "hashdir", "md", "view", "share", "rec", "pdf", "stats", "flow", "rate", "draft", "manual", "setting", "web", "panel", "doctor", "serve", "api", "site", "page", "run", "wf", "replay", "resend", "box", "crew", "art", "script", "ext", "digest", "gh", "term", "toolchain", "flowgraph", "webapp", "mail", "sms", "findtext"};

    static final Pattern TAGISH = buildTagish();

    static Pattern buildTagish() {
        StringBuilder b = new StringBuilder("<\\s*(");
        for (int i = 0; i < NAMES.length; i++) {
            if (i > 0) {
                b.append('|');
            }
            b.append(NAMES[i]);
        }
        b.append(")\\b");
        return Pattern.compile(b.toString(), Pattern.CASE_INSENSITIVE);
    }
    static final Pattern TICK = Pattern.compile("`[^`\\n]*`");

    static String backAngle(String v) {
        if (v == null) {
            return "";
        }
        return v;
    }

    static void scan(String src, ArrayList<Call> out) {
        Matcher m = PAIR.matcher(src);
        while (m.find()) {
            String name = m.group(1);
            if (!known(name)) {
                noteUnknown(name);
                continue;
            }
            Call c = new Call();
            c.name = name.toLowerCase(java.util.Locale.US);
            c.attrs = m.group(2) == null ? "" : m.group(2);
            c.body = m.group(3) == null ? "" : m.group(3);
            c.at = m.start();
            out.add(c);
        }
        Matcher s = SELF.matcher(src);
        while (s.find()) {
            String name = s.group(1);
            if (!known(name)) {
                noteUnknown(name);
                continue;
            }
            Call c = new Call();
            c.name = name.toLowerCase(java.util.Locale.US);
            c.attrs = s.group(2) == null ? "" : s.group(2);
            c.body = "";
            c.at = s.start();
            out.add(c);
        }
    }

    static String foldVert(String s) {
        if (s == null || s.length() < 24) {
            return s;
        }
        String[] ls = s.split("\n", -1);
        if (ls.length < 9) {
            return s;
        }
        boolean any = false;
        int run = 0;
        for (int i = 0; i < ls.length; i++) {
            int L = ls[i].trim().length();
            if (L <= 2) {
                run++;
                if (run >= 8) {
                    any = true;
                    break;
                }
            } else {
                run = 0;
            }
        }
        if (!any) {
            return s;
        }
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (i < ls.length) {
            int j = i;
            while (j < ls.length && ls[j].trim().length() <= 2) {
                j++;
            }
            if (j - i >= 8) {
                for (int k = i; k < j; k++) {
                    String t = ls[k].trim();
                    if (t.length() == 0) {
                        b.append(' ');
                    } else {
                        b.append(t);
                    }
                }
                b.append('\n');
                i = j;
            } else {
                b.append(ls[i]).append('\n');
                i++;
            }
        }
        String out = b.toString();
        if (out.endsWith("\n") && !s.endsWith("\n")) {
            out = out.substring(0, out.length() - 1);
        }
        return out;
    }

    static String angleAlt(String clean) {
        if (clean.indexOf('\u2039') < 0 && clean.indexOf('\u00ab') < 0) {
            return null;
        }
        String z = clean.replace('\u2039', '<').replace('\u203a', '>')
                .replace('\u00ab', '<').replace('\u00bb', '>');
        String rest = z.replaceAll("<[^<>]{0,400}>", " ").replaceAll("\\s+", " ").trim();
        if (rest.length() > 200) {
            return null;
        }
        return z;
    }

    public static ArrayList<Call> parse(String text) {
        ArrayList<Call> out = new ArrayList<Call>();
        unknown.clear();
        if (text == null) {
            return out;
        }
        errors.clear();
        String clean = dsml(normAi(text));
        clean = stripFences(clean);
        clean = stripTicks(clean);
        clean = tightenLt(clean);
        if (manualEcho(clean)) {
            return out;
        }
        scan(clean, out);
        if (out.isEmpty()) {
            String alt = angleAlt(clean);
            if (alt != null) {
                ArrayList<Call> o2 = new ArrayList<Call>();
                unknown.clear();
                errors.clear();
                scan(alt, o2);
                if (o2.isEmpty()) {
                    unknown.clear();
                    errors.clear();
                    scan(clean, out);
                } else {
                    out = o2;
                    for (int i = 0; i < out.size(); i++) {
                        out.get(i).body = backAngle(out.get(i).body);
                        out.get(i).attrs = backAngle(out.get(i).attrs);
                    }
                }
            }
        }
        Collections.sort(out, new Comparator<Call>() {
            public int compare(Call a, Call b) {
                return a.at - b.at;
            }
        });
        if (out.isEmpty()) {
            Matcher t = TAG.matcher(clean);
            int n = 0;
            while (t.find() && n < 3) {
                String name = t.group(1).toLowerCase(java.util.Locale.US);
                boolean html = false;
                for (int i = 0; i < HTML.length; i++) {
                    if (HTML[i].equals(name)) {
                        html = true;
                        break;
                    }
                }
                if (html || name.equals("result")) {
                    continue;
                }
                if (known(name)) {
                    errors.add("<" + name + "> 没写完整：要么自闭合 <" + name + " .../>，要么有 </" + name + "> 收尾，属性值要用引号");
                } else {
                    errors.add("不认识的工具名 <" + name + ">" + suggest(name));
                }
                n++;
            }
        }
        return out;
    }

    static boolean manualEcho(String src) {
        if (src == null) {
            return false;
        }
        String low = src.toLowerCase(java.util.Locale.US);
        String prose = TAG.matcher(low).replaceAll(" ");
        prose = prose.replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
        int letters = prose.replace(" ", "").length();
        if (letters < 150) {
            return false;
        }
        String[] sig = {"tag name", "tool name", "never emit", "never write", "no manual in context",
                "capabilities", "budget", "http is", "next message", "not a lament", "re-logs in",
                "never repeat", "attribute values", "self-closed", "never guess", "dead mcp", "lost its script",
                "reload a page", "says what it did", "meta=error", "follow it", "different action",
                "self-hosted", "bearer", "header guessing", "cooldown", "night silence", "specify a name",
                "tool tag", "different action", "your last message", "cannot do x"};
        int hit = 0;
        for (int i = 0; i < sig.length; i++) {
            if (prose.indexOf(sig[i]) >= 0) {
                hit++;
            }
        }
        return hit >= 3;
    }

    static String normAi(String t) {
        if (t == null) {
            return "";
        }
        String s2 = t;
        s2 = s2.replace('\u201c', '"').replace('\u201d', '"').replace('\u201e', '"').replace('\u2033', '"');
        s2 = s2.replace('\u2018', '\'').replace('\u2019', '\'').replace('\u2032', '\'');
        s2 = s2.replace('\uff1c', '<').replace('\uff1e', '>').replace('\uff1d', '=')
                .replace('\uff0f', '/').replace('\uff5c', '|').replace('\uff02', '"').replace('\uff07', '\'');
        s2 = s2.replace("\u200b", "").replace("\u200c", "").replace("\u200d", "").replace("\ufeff", "");
        return s2;
    }

    static final java.util.regex.Pattern DSML_MARK = java.util.regex.Pattern
            .compile("<\\|{1,2}\\s*DSML\\s*\\|{1,2}");
    static final java.util.regex.Pattern ARGKV = java.util.regex.Pattern
            .compile("([\\w.-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");

    static final java.util.regex.Pattern DSML_OPEN = java.util.regex.Pattern
            .compile("<\\|{1,2}\\s*DSML\\s*\\|{1,2}\\s*(?:tool_)?calls\\s*>");
    static final java.util.regex.Pattern DSML_CLOSE = java.util.regex.Pattern
            .compile("<\\s*/\\s*\\|{1,2}\\s*DSML\\s*\\|{1,2}\\s*(?:tool_)?calls\\s*>");
    static final java.util.regex.Pattern DSML_INV = java.util.regex.Pattern
            .compile("<\\s*/?\\s*\\|{1,2}\\s*DSML\\s*\\|{1,2}\\s*invoke");
    static final java.util.regex.Pattern DSML_CLOSEINV = java.util.regex.Pattern
            .compile("<\\s*/\\s*\\|{1,2}\\s*DSML\\s*\\|{1,2}\\s*invoke\\s*>");

    static final java.util.regex.Pattern DSML_ANY_CLOSE = java.util.regex.Pattern
            .compile("<\\s*/\\s*\\|{1,3}\\s*DSML\\s*\\|{1,3}\\s*");
    static final java.util.regex.Pattern DSML_ANY_OPEN = java.util.regex.Pattern
            .compile("<\\s*\\|{1,3}\\s*DSML\\s*\\|{1,3}\\s*");

    static String normDsml(String t) {
        if (t == null || t.indexOf("DSML") < 0) {
            return t;
        }
        String s = DSML_ANY_CLOSE.matcher(t).replaceAll(java.util.regex.Matcher.quoteReplacement("<||DSML||/"));
        s = DSML_ANY_OPEN.matcher(s).replaceAll(java.util.regex.Matcher.quoteReplacement("<||DSML||"));
        return s;
    }

    static String dsml(String t) {
        if (t == null) {
            return "";
        }
        if (t.indexOf("DSML") < 0) {
            return t;
        }
        String out = wrapDsml(normDsml(t));
        if (out == null) {
            return t;
        }
        dsmlUsed = true;
        return out;
    }

    static String wrapDsml(String t) {
        java.util.regex.Matcher mo = DSML_OPEN.matcher(t);
        java.util.regex.Matcher mc = DSML_CLOSE.matcher(t);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        boolean hit = false;
        while (true) {
            if (!mo.find(last)) {
                break;
            }
            int os = mo.start();
            int oe = mo.end();
            int cs;
            int ce;
            mc.region(oe, t.length());
            if (mc.find()) {
                cs = mc.start();
                ce = mc.end();
            } else {
                cs = t.length();
                ce = t.length();
            }
            String conv = bodyDsml(t.substring(oe, Math.min(cs, t.length())));
            sb.append(t.substring(last, os));
            if (conv != null) {
                sb.append("\n").append(conv).append("\n");
                hit = true;
            } else {
                sb.append(t.substring(os, ce));
            }
            last = ce;
            if (ce >= t.length()) {
                break;
            }
        }
        sb.append(t.substring(Math.min(last, t.length())));
        if (!hit) {
            java.util.regex.Matcher mi = DSML_INV.matcher(t);
            if (!mi.find()) {
                return null;
            }
            int a = mi.start();
            java.util.regex.Matcher mx = DSML_CLOSEINV.matcher(t);
            int b = t.length();
            while (mx.find()) {
                b = mx.end();
            }
            String conv2 = bodyDsml(t.substring(a, Math.min(b, t.length())));
            if (conv2 == null) {
                return null;
            }
            return (t.substring(0, a) + "\n" + conv2 + "\n" + t.substring(Math.min(b, t.length()))).trim();
        }
        String r0 = sb.toString().trim();
        return r0.length() == 0 ? null : r0;
    }

    static String bodyDsml(String t) {
        if (t == null || t.indexOf("DSML") < 0) {
            return null;
        }
        String s2 = t.replace("</||DSML||", "<||DSML||").replace("</||DSML|", "<||DSML|")
                .replace("</|DSML|", "<|DSML|").replace("</|DSML||", "<|DSML||");
        java.util.regex.Matcher mk = DSML_MARK.matcher(s2);
        java.util.List<String> frag = new java.util.ArrayList<String>();
        int pos = 0;
        while (mk.find()) {
            frag.add(s2.substring(pos, mk.start()));
            pos = mk.end();
            int gt = s2.indexOf('>', pos);
            if (gt < 0) {
                break;
            }
            frag.add("\u0002" + s2.substring(pos, gt).trim());
            pos = gt + 1;
        }
        if (pos < s2.length()) {
            frag.add(s2.substring(pos));
        }
        StringBuilder out = new StringBuilder();
        String curTool = null;
        int nCall = 0;
        StringBuilder curAttrs = new StringBuilder();
        StringBuilder curBody = new StringBuilder();
        StringBuilder pending = null;
        String pendingName = null;
        for (int i = 0; i < frag.size(); i++) {
            String f = frag.get(i);
            if (f.startsWith("\u0002")) {
                String h = f.substring(1);
                if (pendingName != null) {
                    putParam(pendingName, pending == null ? "" : pending.toString().trim(), curAttrs, curBody);
                    pendingName = null;
                    pending = null;
                }
                if (h.startsWith("invoke")) {
                    if (curTool != null) {
                        out.append(renderCall(curTool, curAttrs, curBody));
                        nCall++;
                        curAttrs = new StringBuilder();
                        curBody = new StringBuilder();
                    }
                    String nm = paramOf(h, "name");
                    if (nm.length() == 0) {
                        nm = paramOf(h, "tool");
                    }
                    curTool = nm;
                } else if (h.startsWith("parameter") || h.startsWith("param")) {
                    pendingName = paramOf(h, "name");
                } else if (h.startsWith("calls") || h.startsWith("tool_calls")) {
                    continue;
                } else if (h.length() > 0 && curTool == null) {
                    curTool = h;
                }
            } else if (pendingName != null) {
                if (pending == null) {
                    pending = new StringBuilder();
                }
                pending.append(f);
            }
        }
        if (pendingName != null) {
            putParam(pendingName, pending == null ? "" : pending.toString().trim(), curAttrs, curBody);
        }
        if (curTool != null) {
            out.append(renderCall(curTool, curAttrs, curBody));
            nCall++;
        }
        return nCall == 0 ? null : out.toString();
    }

    static String paramOf(String head, String key) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile(key + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").matcher(head);
            if (m.find()) {
                if (m.group(1) != null) {
                    return m.group(1);
                }
                if (m.group(2) != null) {
                    return m.group(2);
                }
                if (m.group(3) != null) {
                    return m.group(3);
                }
            }
        } catch (Throwable t) {
        }
        return "";
    }

    static boolean contentParam(String n) {
        return n.equals("body") || n.equals("arguments") || n.equals("args") || n.equals("content")
                || n.equals("command") || n.equals("cmd") || n.equals("script") || n.equals("code")
                || n.equals("input") || n.equals("stdin");
    }

    static void putParam(String name, String val, StringBuilder attrs, StringBuilder body) {
        if (name == null || name.length() == 0) {
            return;
        }
        if (val == null) {
            val = "";
        }
        String n = name.toLowerCase(java.util.Locale.US);
        if (contentParam(n)) {
            if (body.length() > 0) {
                body.append('\n');
            }
            body.append(val);
            return;
        }
        String v = val.replace("\"", "'").replace("\n", " ").trim();
        attrs.append(' ').append(name).append("=\"").append(v).append('"');
    }

    static Pattern LTS;

    static Pattern buildLts() {
        StringBuilder b = new StringBuilder("<(\\s*/?\\s*)(");
        for (int i = 0; i < NAMES.length; i++) {
            if (i > 0) {
                b.append('|');
            }
            b.append(NAMES[i]);
        }
        b.append(")(?=[\\s/>])");
        return Pattern.compile(b.toString(), Pattern.CASE_INSENSITIVE);
    }

    static String tightenLt(String s) {
        if (s == null || s.indexOf('<') < 0) {
            return s;
        }
        if (LTS == null) {
            LTS = buildLts();
        }
        try {
            Matcher m = LTS.matcher(s);
            StringBuffer sb = new StringBuffer();
            boolean any = false;
            while (m.find()) {
                String mid = m.group(1).replace(" ", "");
                if (mid.equals(m.group(1))) {
                    continue;
                }
                any = true;
                m.appendReplacement(sb, Matcher.quoteReplacement("<" + mid + m.group(2)));
            }
            if (!any) {
                return s;
            }
            m.appendTail(sb);
            return sb.toString();
        } catch (Throwable t) {
            return s;
        }
    }

    static String metaOf(String res) {
        return com.tyxy.agent.core.Meta.of(res);
    }

    static boolean metaBad(String res) {
        return com.tyxy.agent.core.Meta.isBad(res);
    }

    static boolean metaOk(String res) {
        return com.tyxy.agent.core.Meta.isOk(res);
    }

    static String attrArgs(String attrs) {
        StringBuilder sb = new StringBuilder();
        try {
            java.util.regex.Matcher m = ARGKV.matcher(attrs);
            while (m.find()) {
                String k = m.group(1);
                String v = m.group(2) != null ? m.group(2) : m.group(3);
                if (v == null) {
                    v = "";
                }
                String kl = k.toLowerCase(java.util.Locale.US);
                if (kl.equals("server") || kl.equals("s") || kl.equals("tool") || kl.equals("t")
                        || kl.equals("name") || kl.equals("type") || kl.equals("uri")) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(",");
                }
                sb.append("\"").append(k).append("\":");
                if (v.matches("-?\\d+(\\.\\d+)?")) {
                    sb.append(v);
                } else if (v.equals("true") || v.equals("false")) {
                    sb.append(v);
                } else {
                    sb.append("\"").append(v.replace("\\", "\\\\").replace("\"", "'")).append("\"");
                }
            }
        } catch (Throwable t) {
        }
        return sb.length() == 0 ? "" : "{" + sb.toString() + "}";
    }

    static String renderCall(String tool, StringBuilder attrs, StringBuilder body) {
        String nm = tool.trim();
        int sl = nm.indexOf('/');
        if (sl > 0 && !known(nm)) {
            String sv = nm.substring(0, sl).trim();
            String tl = nm.substring(sl + 1).trim();
            if (sv.length() > 0 && tl.length() > 0) {
                String at = attrs.toString();
                if (at.indexOf("server=") < 0) {
                    attrs.append(" server=\"").append(sv.replace("\"", "")).append("\"");
                }
                if (at.indexOf("tool=") < 0) {
                    attrs.append(" tool=\"").append(tl.replace("\"", "")).append("\"");
                }
                nm = "mcp";
            }
        }
        if (!known(nm) && nm.indexOf('.') > 0) {
            String at2 = attrs.toString();
            if (at2.indexOf("tool=") < 0) {
                attrs.append(" tool=\"").append(nm.replace("\"", "")).append("\"");
            }
            nm = "mcp";
        }
        if (!known(nm) && nm.indexOf('/') < 0) {
            int dot = nm.lastIndexOf('.');
            String simple = dot > 0 ? nm.substring(dot + 1) : nm;
            if (known(simple)) {
                nm = simple;
            }
        }
        String bt = body.toString().trim();
        if ("mcp".equals(nm) && bt.length() == 0) {
            bt = attrArgs(attrs.toString());
        }
        if (bt.length() > 0) {
            return "\n<" + nm + attrs.toString() + ">" + bt + "</" + nm + ">\n";
        }
        return "\n<" + nm + attrs.toString() + "/>\n";
    }

    static String stripFences(String text) {
        String outer = FENCE.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
        boolean keep = outer.length() <= 30;
        Matcher m = FENCE.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String block = m.group();
            String inner = block;
            if (inner.startsWith("```")) {
                inner = inner.substring(3);
            }
            int nl = inner.indexOf('\n');
            if (nl >= 0 && nl < 20) {
                inner = inner.substring(nl + 1);
            }
            if (inner.endsWith("```")) {
                inner = inner.substring(0, inner.length() - 3);
            }
            if (keep && TAGISH.matcher(inner).find()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(" " + inner + " "));
            } else {
                m.appendReplacement(sb, " ");
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static String stripTicks(String text) {
        String outer = TICK.matcher(text).replaceAll(" ").replaceAll("\\s+", " ").trim();
        boolean keep = outer.length() <= 30;
        Matcher m = TICK.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String block = m.group();
            String inner = block.length() > 2 ? block.substring(1, block.length() - 1) : "";
            if (keep && TAGISH.matcher(inner).find()) {
                m.appendReplacement(sb, Matcher.quoteReplacement(" " + inner + " "));
            } else {
                m.appendReplacement(sb, " ");
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    static boolean looksProse(String s) {
        if (s.indexOf('\n') >= 0) {
            return false;
        }
        boolean cjkPunct = false;
        String p = "。，、；：！？…—“”‘’《》";
        for (int i = 0; i < p.length(); i++) {
            if (s.indexOf(p.charAt(i)) >= 0) {
                cjkPunct = true;
                break;
            }
        }
        if (!cjkPunct) {
            return false;
        }
        String[] cmds = {"echo", "printf", "sh", "bash", "ls", "cat", "cd", "cp", "mv", "rm",
                "mkdir", "pm", "am", "cmd", "settings", "dumpsys", "input", "screencap", "getprop",
                "setprop", "id", "ps", "top", "logcat", "svc", "wm", "ip", "ifconfig", "ping",
                "curl", "wget", "monkey", "appops", "content", "sqlite3", "date", "df", "du",
                "find", "grep", "sed", "awk", "tar", "unzip", "chmod", "mount", "reboot", "su"};
        String t = s.trim();
        for (int i = 0; i < cmds.length; i++) {
            if (t.startsWith(cmds[i] + " ") || t.equals(cmds[i])) {
                return false;
            }
        }
        return true;
    }

    static boolean known(String n) {
        if (n == null) {
            return false;
        }
        for (int i = 0; i < NAMES.length; i++) {
            if (NAMES[i].equalsIgnoreCase(n)) {
                return true;
            }
        }
        return false;
    }

    static String findPkgByName(String name) {
        android.content.Context ctx = Agent.UI;
        if (ctx == null) {
            return "";
        }
        String k = name == null ? "" : name.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "";
        }
        try {
            java.util.List<android.content.pm.PackageInfo> all =
                    com.tyxy.agent.core.Apps.packages(ctx);
            String soft = "";
            String best = "";
            int bs = 0;
            for (int i = 0; i < all.size(); i++) {
                android.content.pm.PackageInfo pi = all.get(i);
                android.content.pm.ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) {
                    continue;
                }
                String label = String.valueOf(ai.loadLabel(ctx.getPackageManager()));
                String low = label.toLowerCase(java.util.Locale.US);
                if (low.equals(k) || com.tyxy.agent.core.Find.same(k, label)) {
                    return pi.packageName;
                }
                if (soft.length() == 0 && com.tyxy.agent.core.Find.level(k, label) != com.tyxy.agent.core.Find.NONE) {
                    soft = pi.packageName;
                } else if (soft.length() == 0
                        && pi.packageName.toLowerCase(java.util.Locale.US).contains(k)) {
                    soft = pi.packageName;
                }
                int v = com.tyxy.agent.core.Find.sim(k, label);
                if (v > bs) {
                    bs = v;
                    best = pi.packageName;
                }
            }
            if (soft.length() > 0) {
                return soft;
            }
            return bs >= 62 ? best : "";
        } catch (Throwable t) {
            return "";
        }
    }

    static String appLookAlike(String name) {
        android.content.Context ctx = Agent.UI;
        if (ctx == null) {
            return "";
        }
        try {
            java.util.List<android.content.pm.PackageInfo> all =
                    com.tyxy.agent.core.Apps.packages(ctx);
            java.util.ArrayList<String> cand = new java.util.ArrayList<String>();
            for (int i = 0; i < all.size(); i++) {
                android.content.pm.PackageInfo pi = all.get(i);
                android.content.pm.ApplicationInfo ai = pi.applicationInfo;
                if (ai == null) {
                    continue;
                }
                cand.add(String.valueOf(ai.loadLabel(ctx.getPackageManager())));
            }
            String[] arr = new String[cand.size()];
            for (int i = 0; i < cand.size(); i++) {
                arr[i] = cand.get(i);
            }
            java.util.ArrayList<String> top = com.tyxy.agent.core.Find.top(arr, name, 4);
            if (top.size() == 0) {
                return "没找到叫「" + name + "」的应用，也没相近的；用 <apps q=\"关键词\"/> 按关键词查一遍（系统只给本应用看得见的清单时结果会不全）。";
            }
            StringBuilder b = new StringBuilder();
            b.append("没找到叫「").append(name).append("」的应用。最像的是：");
            for (int i = 0; i < top.size(); i++) {
                b.append(i == 0 ? "" : " / ").append(top.get(i));
            }
            b.append("；照抄其中一个再 open 一次，或 <apps q=\"关键词\"/> 查。");
            return b.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    static String openDirect(String pkg) {
        android.content.Context ctx = Agent.UI;
        if (ctx == null) {
            return "error: 没有上下文";
        }
        try {
            android.content.Intent it = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (it == null) {
                return "error: 这个包没有启动入口";
            }
            it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(it);
            return "ok: 用系统接口启动了 " + pkg + "（不需要 shell）";
        } catch (Throwable t) {
            return "error: " + t.getClass().getSimpleName();
        }
    }

    static String attr(String attrs, String key) {
        if (attrs == null || attrs.length() == 0) {
            return "";
        }
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) {
            if (key.equalsIgnoreCase(m.group(1))) {
                if (m.group(2) != null) {
                    return m.group(2);
                }
                if (m.group(3) != null) {
                    return m.group(3);
                }
                if (m.group(4) != null) {
                    return m.group(4);
                }
                return "";
            }
        }
        return "";
    }

    static String firstAttr(String attrs) {
        if (attrs == null || attrs.length() == 0) {
            return "";
        }
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) {
            String v = m.group(2) != null ? m.group(2) : (m.group(3) != null ? m.group(3) : (m.group(4) != null ? m.group(4) : ""));
            if (v != null && v.trim().length() > 0) {
                return v.trim();
            }
        }
        return "";
    }

    static String cleanOption(String s) {
        if (s == null) {
            return "";
        }
        String x = s.trim();
        x = x.replaceAll("^['\"`]+|['\"`]+$", "");
        int eq = x.indexOf('=');
        if (eq > 0 && eq < 12) {
            x = x.substring(eq + 1);
        }
        int colon = x.indexOf(':');
        if (colon > 0 && colon < 12) {
            x = x.substring(colon + 1);
        }
        x = x.trim().replaceAll("^['\"`]+|['\"`]+$", "");
        x = x.replaceAll("^(\\d{1,2}[.、)）:]|[（(]\\d{1,2}[)）]|[①②③④⑤⑥⑦⑧⑨⑩]|[-*·•–—])\\s*", "");
        x = x.trim().replaceAll("^['\"`]+|['\"`]+$", "");
        return x;
    }

    static java.util.ArrayList<String> parseOptions(String raw) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        if (raw == null) {
            return out;
        }
        String t = raw.trim();
        if (t.length() == 0) {
            return out;
        }
        t = t.replaceAll("[\\[\\]{}]", " ");
        String[] segs = t.split("\\||,|、|；|;|·|•|\\n|\\r");
        for (String s : segs) {
            String one = cleanOption(s);
            if (one.length() > 0 && !out.contains(one)) {
                out.add(one);
            }
        }
        if (out.size() <= 1) {
            String[] sp = t.split("\\s+");
            java.util.ArrayList<String> space = new java.util.ArrayList<String>();
            for (String s : sp) {
                String one = cleanOption(s);
                if (one.length() > 0 && one.length() <= 20 && !space.contains(one)) {
                    space.add(one);
                }
            }
            if (space.size() >= 2) {
                out = space;
            }
        }
        while (out.size() > 10) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    static String mailSite(String s) {
        String k = s == null ? "" : s.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "";
        }
        if (k.contains("outlook") || k.contains("hotmail") || k.contains("live") || k.contains("微软")) {
            return "https://outlook.live.com";
        }
        if (k.contains("gmail") || k.contains("google") || k.contains("谷歌")) {
            return "https://mail.google.com";
        }
        if (k.contains("qq")) {
            return "https://mail.qq.com";
        }
        if (k.contains("163") || k.contains("netease")) {
            return "https://mail.163.com";
        }
        if (k.contains("icloud") || k.contains("apple")) {
            return "https://mail.icloud.com";
        }
        if (k.contains("proton")) {
            return "https://mail.proton.me";
        }
        return "";
    }

    static boolean onOff(String v) {
        if (v == null) {
            return false;
        }
        String t = v.trim().toLowerCase(java.util.Locale.US);
        if (t.length() == 0) {
            return false;
        }
        return !(t.equals("0") || t.equals("false") || t.equals("no") || t.equals("off")
                || t.equals("否") || t.equals("关") || t.equals("不"));
    }

    static boolean has(String attrs, String key) {
        if (attrs == null || attrs.length() == 0) {
            return false;
        }
        Matcher m = ATTR.matcher(attrs);
        while (m.find()) {
            if (key.equals(m.group(1))) {
                return true;
            }
        }
        return false;
    }

    static long num(String s, long def) {
        if (s == null) {
            return def;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    static int num(String s, int def) {
        if (s == null) {
            return def;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    static String waitFile(String path, boolean gone, int to) {
        if (path == null) {
            return "error: 路径为空";
        }
        java.io.File f = new java.io.File(path.trim());
        long end = System.currentTimeMillis() + Math.max(600, to);
        int n = 0;
        while (System.currentTimeMillis() < end) {
            boolean hit = f.exists();
            if (gone ? !hit : hit) {
                return (gone ? "已消失：" : "已出现：") + path + "（" + n + " 次轮询）";
            }
            n++;
            try {
                Thread.sleep(350);
            } catch (Throwable e) {
                break;
            }
        }
        return "等超时（" + to + "ms）：" + path + (gone ? " 还在" : " 没出现")
                + "。路径写错了、或者还没生成；先用 <ls 上级目录> 看实际文件名。";
    }

    static boolean portAlive(String hp) {
        String host = "127.0.0.1";
        int port = 0;
        try {
            String v = hp.trim();
            if (v.indexOf(':') > 0) {
                host = v.substring(0, v.indexOf(':')).trim();
                port = Integer.parseInt(v.substring(v.indexOf(':') + 1).trim());
            } else {
                port = Integer.parseInt(v);
            }
        } catch (Throwable t) {
            return false;
        }
        if (port <= 0 || port > 65535) {
            return false;
        }
        java.net.Socket so = new java.net.Socket();
        try {
            so.connect(new java.net.InetSocketAddress(host, port), 700);
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            try {
                so.close();
            } catch (Throwable t) {
            }
        }
    }

    static String waitPort(String hp, boolean gone, int to) {
        long end = System.currentTimeMillis() + Math.max(600, to);
        int n = 0;
        while (System.currentTimeMillis() < end) {
            boolean hit = portAlive(hp);
            if (gone ? !hit : hit) {
                return (gone ? "已断开：" : "已可连：") + hp + "（" + n + " 次轮询）";
            }
            n++;
            try {
                Thread.sleep(350);
            } catch (Throwable e) {
                break;
            }
        }
        return "等超时（" + to + "ms）：" + hp + (gone ? " 还能连" : " 连不上")
                + "。服务没起来或端口写错了；先用 <exec>ss -ltn</exec> 看真在听哪些端口。";
    }

    static String waitProc(String kw, boolean gone, int to) {
        String k = kw.trim();
        long end = System.currentTimeMillis() + Math.max(600, to);
        int n = 0;
        while (System.currentTimeMillis() < end) {
            boolean hit = false;
            try {
                Exec.R r = Exec.run("pidof " + k, 6, "");
                hit = r != null && r.code == 0 && r.out != null && r.out.trim().length() > 0;
                if (!hit) {
                    Exec.R r2 = Exec.run("ps -A | grep -c " + k, 6, "");
                    hit = r2 != null && r2.out != null && r2.out.trim().length() > 0
                            && !"0".equals(r2.out.trim());
                }
            } catch (Throwable e) {
                hit = false;
            }
            if (gone ? !hit : hit) {
                return (gone ? "进程已退出：" : "进程已在跑：") + k + "（" + n + " 次轮询）";
            }
            n++;
            try {
                Thread.sleep(350);
            } catch (Throwable e) {
                break;
            }
        }
        return "等超时（" + to + "ms）：进程 " + k + (gone ? " 还在" : " 没出现")
                + "。名字要用包名或进程名本体，不是应用显示名。";
    }

    static String waitHttp(String url, boolean gone, int to) {
        String u = url.trim();
        long end = System.currentTimeMillis() + Math.max(600, to);
        int n = 0;
        String last = "";
        while (System.currentTimeMillis() < end) {
            int code = 0;
            java.net.HttpURLConnection hc = null;
            try {
                hc = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                hc.setConnectTimeout(1500);
                hc.setReadTimeout(2500);
                hc.setInstanceFollowRedirects(false);
                hc.setRequestMethod("GET");
                code = hc.getResponseCode();
            } catch (Throwable e) {
                code = 0;
            } finally {
                try {
                    if (hc != null) {
                        hc.disconnect();
                    }
                } catch (Throwable e) {
                }
            }
            last = code == 0 ? "连不上" : ("HTTP " + code);
            boolean hit = code > 0 && code < 400;
            if (gone ? !hit : hit) {
                return (gone ? "已不可用：" : "已就绪：") + u + "（" + last + "，" + n + " 次轮询）";
            }
            n++;
            try {
                Thread.sleep(400);
            } catch (Throwable e) {
                break;
            }
        }
        return "等超时（" + to + "ms）：" + u + " 最后一次是 " + last
                + "。3xx 也算连上了但会被判未就绪；要跟登录页打交道用 <http> 带 password=。";
    }

    public static String run(Call c) {
        long t0 = com.tyxy.agent.core.Spend.now();
        String out = run0(c);
        return spend(t0, c == null ? "" : c.name, out);
    }

    static boolean waiting(String tool) {
        return "wait".equals(tool) || "waitfor".equals(tool) || "sleep".equals(tool);
    }

    static String spend(long t0, String tool, String out) {
        long ms = com.tyxy.agent.core.Spend.take(t0);
        if (waiting(tool)) {
            return out == null ? "" : out;
        }
        com.tyxy.agent.core.Spend.mark(ms);
        if (out == null) {
            return "";
        }
        if (ms < com.tyxy.agent.core.Spend.SLOW_MS) {
            return out;
        }
        String tag = "（这一步用了 " + com.tyxy.agent.core.Spend.sec(ms) + "）";
        int i = out.lastIndexOf("\n</result>");
        if (i < 0) {
            return out + tag;
        }
        return out.substring(0, i) + "\n" + tag + out.substring(i);
    }

    static String run0(Call c) {
        try {
            if (c.name.equals("ext")) {
                return extRun(c);
            }
            if (c.name.equals("webapp")) {
                return webappRun(c);
            }
            if (c.name.equals("rate")) {
                return wrap("rate", "ok", Rate.status());
            }
            if (c.name.equals("manual")) {
                String part = attr(c.attrs, "part");
                if ("short".equals(part)) {
                    return wrapBig("manual", "part=short", Agent.PROMPT_SHORT
                            + "\n[这份是启动时用的简短版。要看完整版就 <manual/>。]");
                }
                if ("grains".equals(part) || "len".equals(part)) {
                    return wrap("manual", "part=grains", "完整版 " + Agent.PROMPT.length() + " 字，简短版 "
                            + Agent.PROMPT_SHORT.length() + " 字。完整版含 ROLE/LANGUAGE/ONE TAG PER TURN/LOOP/TOOLS/"
                            + "PERMISSION REALITY/APP CONTEXT/ON DEMAND/SELF SERVICE/START 全部章节。");
                }
                return wrapBig("manual", "part=full", Agent.PROMPT
                        + "\n[以上是完整说明书全文，本轮对话后续都按这个来。工具语法不确定就 <help topic=\"tools\"/>。]");
            }
            if (c.name.equals("draft")) {
                if (has(c.attrs, "clear")) {
                    if (Agent.I == null) {
                        return wrap("draft", "fail", "agent not ready");
                    }
                    Agent.I.readJs("(function(){try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput();return 'cleared'}catch(e){return 'err'}})()", 1500);
                    return wrap("draft", "ok", "cleared");
                }
                if (Agent.I == null) {
                    return wrap("draft", "fail", "agent not ready");
                }
                String st = Agent.I.readJs("(function(){try{var p=(window.Tyxy&&window.Tyxy.probe)?window.Tyxy.probe():null;if(!p)return 'no-script';var s='input='+(p.input?'yes':'no')+' len='+p.inputLen;if(p.login&&p.login.hit)s+=' login-page=yes';if(p.gen)s+=' generating=yes';return s}catch(e){return 'err:'+e}})()", 1600);
                return wrap("draft", "ok", st);
            }
            if (c.name.equals("flow")) {
                return Flow.run(Agent.UI, c);
            }
            if (c.name.equals("battery")) {
                return wrap("battery", "ok", Sys.battery(Agent.UI));
            }
            if (c.name.equals("net")) {
                return wrap("net", "ok", Sys.net(Agent.UI));
            }
            if (c.name.equals("task")) {
                return wrap("task", "ok", Task.get().text() + "\n" + Ctx.text());
            }
            if (c.name.equals("ctx")) {
                String bd = attr(c.attrs, "budget");
                if (bd != null && bd.trim().length() > 0) {
                    try {
                        int nb = Integer.parseInt(bd.trim());
                        if (nb < Ctx.MIN_BUDGET) {
                            nb = Ctx.MIN_BUDGET;
                        }
                        if (nb > Ctx.MAX_BUDGET) {
                            nb = Ctx.MAX_BUDGET;
                        }
                        Ctx.budget = nb;
                        if (Agent.UI != null) {
                            Cfg.p(Agent.UI).edit().putInt("ctxBudget", nb).apply();
                        }
                    } catch (Throwable t) {
                    }
                }
                return wrap("ctx", "ok", Ctx.text());
            }
            if (c.name.equals("hitmem")) {
                if ("1".equals(attr(c.attrs, "clear"))) {
                    HitMem.clear(Agent.UI);
                    return wrap("hitmem", "cleared", "点过的记录清空了");
                }
                String bd = attr(c.attrs, "bad");
                if (bd.length() > 0) {
                    int nb = (int) num(bd, 2);
                    return wrap("hitmem", "bad>=" + (nb < 1 ? 2 : nb), HitMem.stuck(Agent.UI, nb));
                }
                String hq = attr(c.attrs, "q");
                if (hq.length() == 0) {
                    hq = c.body == null ? "" : c.body.trim();
                }
                if (hq.length() > 0) {
                    return wrap("hitmem", "q=" + hq, HitMem.only(Agent.UI, hq));
                }
                return wrap("hitmem", "dump", HitMem.dump(Agent.UI));
            }
            if (c.name.equals("log")) {
                int ln = (int) num(attr(c.attrs, "n"), 30);
                if (Agent.UI == null) {
                    return wrap("log", "none", "还没有界面");
                }
                return wrap("log", "n=" + ln, Agent.UI.logTail(ln));
            }
            if (c.name.equals("fails")) {
                if ("1".equals(attr(c.attrs, "clear"))) {
                    com.tyxy.agent.core.Fails.clear();
                    return wrap("fails", "cleared", "兜住的异常记录清空了");
                }
                String only = attr(c.attrs, "only").trim();
                int max = num(attr(c.attrs, "n"), 0);
                int n = only.length() == 0 ? com.tyxy.agent.core.Fails.count()
                        : com.tyxy.agent.core.Fails.count(only);
                if (n == 0) {
                    return wrap("fails", "none", only.length() == 0 ? "没有兜住的异常"
                            : "来源「" + only + "」没有兜住的异常");
                }
                return wrap("fails", "n=" + n, com.tyxy.agent.core.Fails.text(only, max));
            }
            if (c.name.equals("history")) {
                String hd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (hd.length() > 0) {
                    return histDo(c, hd);
                }
                int n = 20;
                try {
                    String a = attr(c.attrs, "n");
                    if (a != null && a.length() > 0) {
                        n = Integer.parseInt(a.trim());
                    }
                } catch (Throwable t) {
                }
                if (n < 1) {
                    n = 1;
                }
                if (n > 120) {
                    n = 120;
                }
                String key = Agent.UI instanceof MainActivity ? ((MainActivity) Agent.UI).chatKey() : "";
                String hq = attr(c.attrs, "q");
                if (hq.trim().length() > 0) {
                    String[] hit = ChatStore.grep(Agent.UI, key, hq, n);
                    if (hit.length == 0) {
                        String all0 = attr(c.attrs, "all");
                        if ("1".equals(all0) || "true".equals(all0)) {
                            java.util.ArrayList<String> mk = ChatIO.keys(Agent.UI);
                            StringBuilder sb0 = new StringBuilder();
                            for (int i = 0; i < mk.size(); i++) {
                                String[] h2 = ChatStore.grep(Agent.UI, mk.get(i), hq, n);
                                for (int j = 0; j < h2.length; j++) {
                                    sb0.append("[").append(mk.get(i)).append("] ").append(h2[j]).append('\n');
                                }
                            }
                            if (sb0.length() > 0) {
                                return wrap("history", "所有对话里含「" + hq + "」的 " + sb0.toString().split("\n").length + " 条", sb0.toString().trim());
                            }
                        }
                        return wrap("history", "ok", "本机存档里没有含「" + hq + "」的记录；要看最近的就用 <history n=\"20\"/>，想翻别的对话加 all=\"1\"");
                    }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < hit.length; i++) {
                        sb.append(hit[i]).append('\n');
                    }
                    return wrap("history", "含「" + hq + "」的 " + hit.length + " 条", sb.toString().trim());
                }
                String[] ls = ChatStore.tail(Agent.UI, key, n);
                if (ls == null || ls.length == 0) {
                    return wrap("history", "ok", "本机存档里没有聊天记录");
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < ls.length; i++) {
                    sb.append(ls[i]).append('\n');
                }
                return wrap("history", "本机存档最近 " + ls.length + " 条", sb.toString().trim());
            }
            if (c.name.equals("run")) {
                if (Agent.UI == null) {
                    return wrap("run", "error", "界面还没起来");
                }
                String rd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String rb = c.body == null ? "" : c.body;
                if (rd.equals("help") || rd.equals("语法")) {
                    return wrap("run", "do=help", Agent.UI.runHelp());
                }
                if (rb.trim().length() == 0) {
                    return wrap("run", "error", "剧本是空的。格式：<run>sh ls /sdcard\nif $out 包含 xxx\nsay 命中\nend</run>\n" + Agent.UI.runHelp());
                }
                return wrap("run", "剧本", Agent.UI.runScript(rb));
            }
            if (c.name.equals("wf")) {
                if (Agent.UI == null) {
                    return wrap("wf", "error", "界面还没起来");
                }
                String wd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String wn = attr(c.attrs, "name").trim();
                if (wd.length() == 0) {
                    wd = wn.length() > 0 ? "run" : "list";
                }
                if (wd.equals("list") || wd.equals("列")) {
                    return wrap("wf", "do=list", Agent.UI.wfList());
                }
                if (wn.length() == 0) {
                    return wrap("wf", "error", "要写工作流名字：name=\"巡检\"");
                }
                if (wd.equals("save") || wd.equals("存")) {
                    String wb = c.body == null ? "" : c.body;
                    return wrap("wf", "do=save name=" + wn, Agent.UI.wfSave(wn, wb));
                }
                if (wd.equals("run") || wd.equals("跑")) {
                    return wrap("wf", "do=run name=" + wn, Agent.UI.wfRun(wn));
                }
                if (wd.equals("del") || wd.equals("删")) {
                    return wrap("wf", "do=del name=" + wn, Agent.UI.wfDel(wn));
                }
                if (wd.equals("show") || wd.equals("看")) {
                    return wrap("wf", "do=show name=" + wn, Agent.UI.wfShow(wn));
                }
                if (wd.equals("cron") || wd.equals("定时")) {
                    int ev = (int) num(attr(c.attrs, "every"), 0);
                    return wrap("wf", "do=cron name=" + wn + " every=" + ev, Agent.UI.wfCron(wn, ev));
                }
                return wrap("wf", "error", "do 支持 save/run/list/show/del/cron");
            }
            if (c.name.equals("flowgraph")) {
                if (Agent.UI == null) {
                    return wrap("flowgraph", "error", "界面还没起来");
                }
                String gd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String gn = attr(c.attrs, "name").trim();
                if (gd.length() == 0) {
                    gd = "list";
                }
                if (gd.equals("list") || gd.equals("列")) {
                    java.util.ArrayList<String> l = com.tyxy.agent.core.FlowGraph.list(Agent.UI);
                    StringBuilder sb = new StringBuilder("工作流图 " + l.size() + " 个：\n");
                    for (int i = 0; i < l.size(); i++) {
                        sb.append("· ").append(l.get(i)).append("\n");
                    }
                    sb.append("看节点：<flowgraph do=\"show\" name=\"…\"/>");
                    return wrap("flowgraph", "do=list", sb.toString());
                }
                if (gn.length() == 0) {
                    return wrap("flowgraph", "error", "要带 name=\"图名\"");
                }
                if (gd.equals("new") || gd.equals("create") || gd.equals("新建")) {
                    com.tyxy.agent.core.FlowGraph exist = com.tyxy.agent.core.FlowGraph.load(Agent.UI, gn);
                    if (!exist.nodes.isEmpty() || !exist.edges.isEmpty()) {
                        return wrap("flowgraph", "error", "图「" + gn + "」已存在，先 show 看现有节点；要另建请换名。");
                    }
                    com.tyxy.agent.core.FlowGraph ng = new com.tyxy.agent.core.FlowGraph(gn);
                    ng.save(Agent.UI);
                    return wrap("flowgraph", "do=new name=" + gn, "已建空图「" + gn + "」，再用 node 加节点、edge 连线");
                }
                if (gd.equals("del") || gd.equals("delete") || gd.equals("删图")) {
                    String dr = com.tyxy.agent.core.FlowGraph.del(Agent.UI, gn);
                    return wrap("flowgraph", "do=del name=" + gn, dr);
                }
                com.tyxy.agent.core.FlowGraph g = com.tyxy.agent.core.FlowGraph.load(Agent.UI, gn);
                String id = attr(c.attrs, "id").trim();
                String title = attr(c.attrs, "title");
                String body = c.body == null ? "" : c.body;
                String kind = attr(c.attrs, "kind");
                String arg = attr(c.attrs, "arg");
                String state = attr(c.attrs, "state");
                String r;
                if (gd.equals("node") || gd.equals("addnode")) {
                    r = g.addNode(id, title, body, kind, arg, state);
                } else if (gd.equals("nodeup") || gd.equals("updnode") || gd.equals("edit")) {
                    r = g.updNode(id, title, body, kind, arg, state);
                } else if (gd.equals("nodedel") || gd.equals("delnode")) {
                    r = g.delNode(id);
                } else if (gd.equals("edge") || gd.equals("link")) {
                    r = g.addEdge(id, attr(c.attrs, "to").trim(), attr(c.attrs, "dir"), attr(c.attrs, "label"));
                } else if (gd.equals("edgedel") || gd.equals("deledge")) {
                    r = g.delEdge(id, attr(c.attrs, "to").trim());
                } else if (gd.equals("show") || gd.equals("describe") || gd.equals("get")) {
                    return wrap("flowgraph", "do=show name=" + gn, g.describe());
                } else if (gd.equals("run") || gd.equals("跑")) {
                    g.save(Agent.UI);
                    Tools.Call cc = new Tools.Call();
                    cc.name = "flow";
                    cc.attrs = "";
                    cc.body = g.toText();
                    return wrap("flowgraph", "do=run name=" + gn, Flow.run(Agent.UI, cc));
                } else {
                    return wrap("flowgraph", "error", "do 支持 list/new/del/show/node/nodeup/nodedel/edge/edgedel/run");
                }
                g.save(Agent.UI);
                return wrap("flowgraph", "do=" + gd + " name=" + gn, r);
            }
            if (c.name.equals("steps")) {
                if (Agent.I == null) {
                    return wrap("steps", "error", "代理还没初始化");
                }
                ArrayList<Agent.Step> ls = Agent.I.snapshot();
                if (ls.isEmpty()) {
                    return wrap("steps", "ok", "这次还没执行过步骤");
                }
                StringBuilder sb = new StringBuilder();
                int from = ls.size() > 12 ? ls.size() - 12 : 0;
                for (int i = from; i < ls.size(); i++) {
                    Agent.Step st = ls.get(i);
                    sb.append(st.ok ? "OK " : "FAIL ").append(st.n).append(' ').append(st.tool)
                            .append(' ').append(st.ms / 1000.0).append("s ").append(st.desc).append('\n');
                }
                return wrap("steps", "共 " + ls.size() + " 步，最近 " + (ls.size() - from) + " 步", sb.toString().trim());
            }
            if (c.name.equals("stats")) {
                String rs = attr(c.attrs, "reset");
                if ("1".equals(rs) || "true".equals(rs)) {
                    Stats.reset();
                    return wrap("stats", "reset=1", "统计已清零。");
                }
                int top = (int) num(attr(c.attrs, "top"), 6);
                if (top < 1) {
                    top = 1;
                }
                if (top > 7) {
                    top = 7;
                }
                String t2 = Stats.text(top);
                String br = Stats.brief();
                return wrap("stats", br.length() > 0 ? "top=" + top + " " + br : "top=" + top, t2);
            }
            if (c.name.equals("wake")) {
                if (Agent.UI == null) {
                    return wrap("wake", "error", "还没有界面上下文");
                }
                int sec = (int) num(attr(c.attrs, "sec"), 30);
                if (sec < 1) {
                    sec = 1;
                }
                if (sec > 600) {
                    sec = 600;
                }
                StringBuilder wb = new StringBuilder();
                try {
                    android.os.PowerManager pm2 = (android.os.PowerManager) Agent.UI.getSystemService(android.content.Context.POWER_SERVICE);
                    android.os.PowerManager.WakeLock wl = pm2.newWakeLock(
                            android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                                    | android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP
                                    | android.os.PowerManager.ON_AFTER_RELEASE, "tyxy:wake");
                    wl.acquire(sec * 1000L);
                    wb.append("已申请亮屏锁 ").append(sec).append(" 秒");
                } catch (Throwable t) {
                    wb.append("亮屏锁没申请上（").append(t.getClass().getSimpleName()).append("）");
                }
                try {
                    Thread.sleep(180L);
                } catch (Throwable t) {
                }
                boolean lit = false;
                try {
                    android.os.PowerManager pm3 = (android.os.PowerManager) Agent.UI.getSystemService(android.content.Context.POWER_SERVICE);
                    lit = pm3.isInteractive();
                } catch (Throwable t) {
                }
                if (!lit) {
                    String r = Exec.quick("input keyevent 224 2>&1");
                    try {
                        Thread.sleep(180L);
                    } catch (Throwable t) {
                    }
                    try {
                        android.os.PowerManager pm4 = (android.os.PowerManager) Agent.UI.getSystemService(android.content.Context.POWER_SERVICE);
                        lit = pm4.isInteractive();
                    } catch (Throwable t) {
                    }
                    wb.append(lit ? "，改用 input keyevent 224 点亮了" : "，input keyevent 224 也没点亮");
                    if (r.length() > 0 && r.length() < 200) {
                        wb.append("（").append(r.trim()).append("）");
                    }
                }
                if (lit) {
                    wb.append("\n现在是亮的。锁屏有密码的话只能亮屏，解不了锁，得用户自己按。");
                } else {
                    wb.append("\n屏幕还是黑的：可能是没 shell 权限、或者系统省电策略挡着。让用户按一下电源键最稳。");
                }
                return wrap("wake", "sec=" + sec, wb.toString());
            }
            if (c.name.equals("priv")) {
                String who = attr(c.attrs, "who").trim().toLowerCase(java.util.Locale.US);
                if (who.length() == 0) {
                    who = "all";
                }
                android.content.Context cx = Agent.UI;
                if (cx == null) {
                    return wrap("priv", "error", "还没有界面上下文");
                }
                if ("1".equals(attr(c.attrs, "diag")) || "true".equals(attr(c.attrs, "diag"))) {
                    return wrap("priv", "诊断", Priv.diag(cx));
                }
                boolean probe = "1".equals(attr(c.attrs, "probe")) || "true".equals(attr(c.attrs, "probe"));
                if (probe) {
                    return wrap("priv", "实测", Priv.probe(cx));
                }
                StringBuilder sb = new StringBuilder();
                boolean wantSz = who.equals("all") || who.startsWith("s");
                boolean wantDz = who.equals("all") || who.startsWith("d");
                sb.append("当前身份：").append(Priv.which()).append('\n');
                if (wantSz) {
                    sb.append("Shizuku：").append(Priv.szState(cx)).append('\n');
                    if (!who.equals("all") && !Priv.szGranted()) {
                        Priv.szRequest(cx, 12, null);
                        sb.append("  已发出授权请求，12 秒内看手机上有没有弹框\n");
                    }
                }
                if (wantDz) {
                    sb.append("Dhizuku：").append(Priv.dzState(cx)).append('\n');
                    if (!who.equals("all") && Priv.dzInit(cx) && !Priv.dzGranted()) {
                        Priv.dzRequest(cx, 12, null);
                        sb.append("  已发出授权请求，12 秒内看手机上有没有弹框\n");
                    }
                }
                sb.append("root：").append(Exec.hasRoot() ? "有" : "没有");
                if (who.equals("all")) {
                    sb.append("\n想看某条通道能不能真跑命令：<priv probe=\"1\"/>（实测，约 8 秒）。"
                            + "要它去申请授权：<priv who=\"sz\"/> 或 <priv who=\"dz\"/>。");
                }
                return wrap("priv", "who=" + who, sb.toString());
            }
            if (c.name.equals("act")) {
                if (Agent.UI == null) {
                    return wrap("act", "error", "界面还没准备好");
                }
                String pkg = attr(c.attrs, "pkg").trim();
                String cls = attr(c.attrs, "cls").trim();
                String action = attr(c.attrs, "action").trim();
                String uri = attr(c.attrs, "uri").trim();
                if (pkg.length() == 0 && action.length() == 0) {
                    return wrap("act", "error", "至少给 pkg 或 action");
                }
                try {
                    android.content.Intent it;
                    if (cls.length() > 0 && pkg.length() > 0) {
                        it = new android.content.Intent();
                        if (cls.startsWith(".")) {
                            cls = pkg + cls;
                        }
                        it.setClassName(pkg, cls);
                    } else if (action.length() > 0) {
                        it = new android.content.Intent(action);
                        if (pkg.length() > 0) {
                            it.setPackage(pkg);
                        }
                    } else {
                        android.content.Intent base = Agent.UI.getPackageManager().getLaunchIntentForPackage(pkg);
                        if (base == null) {
                            return wrap("act", "error", pkg + " 没有启动入口，也没有给 cls/action");
                        }
                        base.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                        Agent.UI.startActivity(base);
                        return wrap("act", "pkg=" + pkg, "已打开 " + pkg);
                    }
                    if (uri.length() > 0) {
                        it.setData(android.net.Uri.parse(uri));
                    }
                    it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    Agent.UI.startActivity(it);
                    return wrap("act", (pkg + " " + cls + " " + action).trim(), "已发出：" + it);
                } catch (Throwable t) {
                    String m = t.getMessage();
                    return wrap("act", "error", "打不开：" + t.getClass().getSimpleName() + (m == null ? "" : "：" + m));
                }
            }
            if (c.name.equals("pm")) {
                String op = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (op.length() == 0) {
                    op = attr(c.attrs, "op").trim().toLowerCase(java.util.Locale.US);
                }
                String pkg = attr(c.attrs, "pkg").trim();
                String perm = attr(c.attrs, "perm").trim();
                String path = attr(c.attrs, "path").trim();
                String q = attr(c.attrs, "q").trim();
                if (pkg.length() == 0) {
                    pkg = c.body.trim();
                }
                if (op.length() == 0) {
                    return wrap("pm", "error", "写法：<pm do=\"list\" q=\"kw\"/> 或 <pm do=\"forcestop\" pkg=\"com.x\"/>；do 可以是 list/install/uninstall/forcestop/grant/revoke/enable/disable/clear/path");
                }
                if (!Priv.szGranted() && !Priv.dzGranted() && !Exec.hasRoot()) {
                    return wrap("pm", "no-shell", "现在没有 root / Shizuku / Dhizuku，pm 这类命令跑不了。要装/停/授权应用，先把 Shizuku 服务启动并在「授权」里点①，或用 <open>/<tap> 走界面。");
                }
                String cmd;
                if (op.equals("list")) {
                    cmd = "pm list packages" + (q.length() > 0 ? " | grep -i " + q : "");
                } else if (op.equals("install")) {
                    if (path.length() == 0) {
                        path = attr(c.attrs, "apk").trim();
                    }
                    if (path.length() == 0) {
                        return wrap("pm", "error", "install 要给 path=\"/sdcard/x.apk\"");
                    }
                    cmd = "pm install -r -d -g " + path;
                } else if (op.equals("uninstall")) {
                    if (pkg.length() == 0) {
                        return wrap("pm", "error", "uninstall 要给 pkg");
                    }
                    cmd = "pm uninstall " + ("1".equals(attr(c.attrs, "keep")) ? "-k " : "") + pkg;
                } else if (op.equals("forcestop") || op.equals("stop")) {
                    if (pkg.length() == 0) {
                        return wrap("pm", "error", "forcestop 要给 pkg");
                    }
                    cmd = "am force-stop " + pkg;
                } else if (op.equals("grant") || op.equals("revoke")) {
                    if (pkg.length() == 0 || perm.length() == 0) {
                        return wrap("pm", "error", "grant/revoke 要给 pkg 和 perm");
                    }
                    cmd = "pm " + op + " " + pkg + " " + perm;
                } else if (op.equals("enable") || op.equals("disable")) {
                    if (pkg.length() == 0) {
                        return wrap("pm", "error", op + " 要给 pkg");
                    }
                    cmd = op.equals("disable") ? "pm disable-user --user 0 " + pkg : "pm enable " + pkg;
                } else if (op.equals("clear")) {
                    if (pkg.length() == 0) {
                        return wrap("pm", "error", "clear 要给 pkg");
                    }
                    cmd = "pm clear " + pkg;
                } else if (op.equals("path")) {
                    if (pkg.length() == 0) {
                        return wrap("pm", "error", "path 要给 pkg");
                    }
                    cmd = "pm path " + pkg;
                } else {
                    return wrap("pm", "error", "不认识的 do=" + op);
                }
                int to = (int) num(attr(c.attrs, "timeout"), 60);
                if (to < 10) {
                    to = 10;
                }
                Exec.R r = Exec.run(cmd, to);
                String body = r.out == null ? "" : r.out.trim();
                if (r.code != 0) {
                    body = body + "\n[exit=" + r.code + " via=" + r.via + "]";
                }
                return wrap("pm", (r.code < 0 ? "error " : "") + op + " via=" + r.via,
                        body.length() == 0 ? "（没有输出）" : body);
            }
            if (c.name.equals("exec")) {
                String cmd0 = c.body == null ? "" : c.body.trim();
                if (cmd0.length() == 0) {
                    String alt = attr(c.attrs, "cmd");
                    if (alt.length() == 0) {
                        alt = attr(c.attrs, "command");
                    }
                    if (alt.length() == 0) {
                        alt = attr(c.attrs, "args");
                    }
                    if (alt.length() == 0) {
                        alt = attr(c.attrs, "script");
                    }
                    if (alt.length() == 0) {
                        alt = attr(c.attrs, "code");
                    }
                    if (alt.length() > 0) {
                        cmd0 = alt.trim();
                        c.body = cmd0;
                    }
                }
                if (cmd0.length() == 0) {
                    String extra = attr(c.attrs, "tool");
                    String tip = "exec 里没有命令。命令写在标签正文里：<exec>ls /sdcard</exec>";
                    if (extra.length() > 0) {
                        tip = tip + "\n你这条写的是 tool=\"" + extra + "\"，这个是多余的：标签名已经是 exec，正文才是命令。";
                    }
                    return wrap("exec", "error", tip);
                }
                if (looksProse(cmd0)) {
                    return wrap("exec", "error", "这段像说明文字，不像命令，没有执行。要跑命令就把命令行单独放进 <exec>…</exec>，一句话一条，别夹中文解释。");
                }
                if (onOff(attr(c.attrs, "bg")) || onOff(attr(c.attrs, "background"))) {
                    String inner = "(" + cmd0 + ") >/dev/null 2>&1 & echo started_pid=$!";
                    Exec.R rb = Exec.run(inner, 8, attr(c.attrs, "via"));
                    String bgOut = rb.out == null ? "" : rb.out.trim();
                    if (bgOut.length() > 400) {
                        bgOut = bgOut.substring(0, 400);
                    }
                    return wrap("exec", "bg via=" + rb.via + " exit=" + rb.code,
                            "已在后台启动，不占这一步的时间。\n" + bgOut
                                    + "\n[后台输出没有留档（丢到 /dev/null 了）。要看结果，让它先把日志写进文件再读；要停就 <exec>pkill -f 关键字</exec>。"
                                    + "这条返回只代表进程起来了，不代表它跑成功了。]");
                }
                int to = (int) num(attr(c.attrs, "timeout"), 25);
                if (to < 5) {
                    to = 5;
                }
                if (to > 300) {
                    to = 300;
                }
                java.util.List<String> sinks = sinkPaths(c.body);
                String sinkState = sinkSnapshot(sinks);
                Exec.R r = Exec.run(c.body.trim(), to, attr(c.attrs, "via"));
                String meta = "exit=" + r.code + " via=" + r.via + " t=" + to + "s";
                if (r.code < 0) {
                    meta = "error " + meta;
                }
                if ("app".equals(r.via)) {
                    meta = meta + " 身份=普通应用(非shell)";
                }
                String hint = "";
                if ("app".equals(r.via)) {
                    String b = c.body;
                    if (b.contains("pm list") || b.contains("pm grant") || b.contains("pm dump")) {
                        hint = "\n[提示] 列包/改权限要 shell，现在没有。改用 <ui/> 看界面，或 <open pkg=\"...\"/>";
                    } else if (b.contains("am start") || b.contains("monkey")) {
                        hint = "\n[提示] 启动应用改用 <open pkg=\"...\"/>，不需要 shell";
                    } else if (b.contains("input tap") || b.contains("input keyevent") || b.contains("input text")) {
                        hint = "\n[提示] 点击/按键/输入改用 <tap>/<key>/<type>，走无障碍，不需要 shell";
                    } else if (b.contains("screencap")) {
                        hint = "\n[提示] 截图改用 <shot/>，不需要 shell";
                    }
                    if (!Exec.hasShizuku() && !Exec.hasDhizuku()) {
                        hint = hint + "\n[提示] 现在没有 root / Shizuku / Dhizuku，只有普通应用权限。真要 shell 就先 <priv who=\"sz\"/> 申请一次。";
                    }
                    hint = hint + "\n[提示] 想强制某条通道：<exec via=\"shizuku|dhizuku|root|app\">…</exec>，它会告诉你那条通道当前到底能不能用。";
                }
                String bb = c.body == null ? "" : c.body;
                String sinkWarn = sinkCheck(sinks, sinkState, r.code);
                if (sinkWarn.length() > 0) {
                    hint = hint + sinkWarn;
                }
                if (bb.indexOf(".json") >= 0 && (bb.indexOf("grep -o") >= 0 || bb.indexOf("sed ") >= 0
                        || bb.indexOf("awk ") >= 0 || bb.indexOf("cut -") >= 0)) {
                    hint = hint + "\n[提示] 解析 json 别用 shell 正则，引号很容易被拆："
                            + "<json path=\"/sdcard/x.json\" q=\"a.b[0].name\"/> 直接取字段，"
                            + "或者 <read path=\"/sdcard/x.json\" start=0 len=4000/> 分段读原文。";
                }
                boolean localCurl = (bb.indexOf("curl ") >= 0 || bb.indexOf("wget ") >= 0)
                        && (bb.indexOf("127.0.0.1") >= 0 || bb.indexOf("localhost") >= 0 || bb.indexOf("192.168.") >= 0);
                if (localCurl) {
                    curlBad++;
                } else {
                    curlBad = 0;
                }
                if (localCurl && curlBad >= 2) {
                    return wrap("exec", "error", "这条我没执行：本机/局域网的 HTTP 服务不要用 curl，shell 里可能根本没有 curl，"
                            + "输出去向还容易被旧文件污染。第二次了，换工具：\n"
                            + "<http url=\"http://127.0.0.1:端口/路径\" method=\"POST\" password=\"服务口令\">{JSON}</http>\n"
                            + "它会自己试 /login?p= 与表单登录，把 cookie/token 存下来给后续请求复用；"
                            + "看现在手里有什么凭据 <http jar=\"1\"/>；看真实状态行 <http url=\"…\" heads=\"1\"/>。\n"
                            + "（确实要用 curl 本身，加 via=\"root\" 走 root 通道。）");
                }
                if ((bb.indexOf("curl ") >= 0 || bb.indexOf("wget ") >= 0)
                        && (bb.indexOf("127.0.0.1") >= 0 || bb.indexOf("localhost") >= 0 || bb.indexOf("192.168.") >= 0)) {
                    hint = hint + "\n[提示] 打本机/局域网服务不用 curl："
                            + "<http url=\"http://127.0.0.1:47830/call\" method=\"POST\" password=\"口令\">{\"m\":\"x\"}</http> "
                            + "会自动试登录、把 cookie/token 存下来给后面几次请求用；"
                            + "自建服务多数只认登录后的 cookie，不认 Authorization 头。";
                    if (bb.indexOf("Authorization") >= 0) {
                        hint = hint + "\n[提示] 已经带了 Authorization 还被踢回登录页，就说明它不认这个头，换 password= 那条路。";
                    }
                }
                if (hint.length() > 0) {
                    r.out = r.out + hint;
                }
                if (r.code != 0) {
                    String tp = Stats.tip(r.via);
                    if (tp.length() > 0) {
                        r.out = r.out + "\n[提示] " + tp;
                    }
                }
                return wrap(c.name, meta, r.out, RESULT_MAX, false);
            }
            if (c.name.equals("ls")) {
                String p = attr(c.attrs, "path");
                if (p.length() == 0) {
                    p = c.body.trim();
                }
                if (p.length() == 0) {
                    p = "/sdcard";
                }
                return wrap(c.name, "path=" + p, Files.ls(p));
            }
            if (c.name.equals("read") || c.name.equals("fileread")) {
                String p = attr(c.attrs, "path");
                if (p.length() == 0) {
                    p = c.body.trim();
                }
                if (p.length() == 0) {
                    return wrap(c.name, "error", "要指定 path");
                }
                String fs = attr(c.attrs, "from");
                String ts = attr(c.attrs, "to");
                if (fs.length() > 0) {
                    int from = num(fs, 1);
                    int to = num(ts, 0);
                    String rd = Files.readLines(p, from, to);
                    String age = staleNote(p);
                    if (age.length() > 0) {
                        rd = rd + age;
                    }
                    return wrap(c.name, "path=" + p, rd);
                }
                long start = num(attr(c.attrs, "start"), 0);
                long len = num(attr(c.attrs, "len"), 8192);
                String rd = Files.read(p, start, (int) len);
                String age = staleNote(p);
                if (age.length() > 0) {
                    rd = rd + age;
                }
                return wrap(c.name, "path=" + p, rd);
            }
            if (c.name.equals("write")) {
                String p = attr(c.attrs, "path");
                if (p.length() == 0) {
                    return wrap(c.name, "error", "要指定 path");
                }
                String body = c.body;
                if (body.length() > WRITE_MAX) {
                    return wrap(c.name, "error", "内容超过 " + WRITE_MAX + " 字符，分几次写，用 append=\"1\" 追加");
                }
                String op = attr(c.attrs, "op").trim().toLowerCase(java.util.Locale.US);
                String fs = attr(c.attrs, "from");
                String ts = attr(c.attrs, "to");
                if (fs.length() > 0 || op.equals("replace") || op.equals("insert") || op.equals("delete")) {
                    int from = num(fs, 1);
                    int to = num(ts, 0);
                    String r;
                    if (op.equals("insert")) {
                        int after = num(attr(c.attrs, "after"), from);
                        r = Files.insertAfter(p, after, body);
                    } else if (op.equals("delete")) {
                        r = Files.deleteLines(p, from, to);
                    } else {
                        r = Files.replaceLines(p, from, to, body);
                    }
                    return wrap(c.name, "path=" + p, r);
                }
                boolean app = "1".equals(attr(c.attrs, "append"));
                String bk = "";
                if (!app) {
                    bk = Bak.save(Agent.UI, p);
                }
                String r = Files.write(p, body, app);
                if (r.indexOf("写入失败") < 0) {
                    r = r + "（" + Files.verifyWritten(p, body, app) + "）";
                }
                if (bk.length() > 0) {
                    r = r + "（原内容已备份，不对劲就 <bak restore=\"" + p + "\"/>）";
                }
                return wrap(c.name, "path=" + p, r);
            }
            if (c.name.equals("ocr") || c.name.equals("screen")) {
                if (c.name.equals("screen") && c.attrs != null && c.attrs.trim().length() == 0) {
                    return wrap(c.name, "", Screen.size());
                }
                int start = (int) num(attr(c.attrs, "start"), 0);
                int len = (int) num(attr(c.attrs, "len"), 3000);
                return wrap(c.name, "", Screen.dump(start, len));
            }
            if (c.name.equals("tap")) {
                int x = (int) num(attr(c.attrs, "x"), -1);
                int y = (int) num(attr(c.attrs, "y"), -1);
                String tt = attr(c.attrs, "text");
                if (tt.length() == 0) {
                    tt = attr(c.attrs, "label");
                }
                int ix = (int) num(attr(c.attrs, "idx"), -1);
                if (ix < 0) {
                    ix = (int) num(attr(c.attrs, "index"), -1);
                }
                if (x < 0 || y < 0) {
                    if (ix >= 0) {
                        return wrap(c.name, "idx=" + ix, Ui.clickIndex(ix));
                    }
                    int tnth = (int) num(attr(c.attrs, "nth"), -1);
                    if (tt.length() > 0 && tnth >= 0) {
                        return wrap(c.name, "text=" + tt + " nth=" + tnth,
                                Ui.clickTextNth(tt, tnth, "1".equals(attr(c.attrs, "exact"))));
                    }
                    if (tt.length() > 0) {
                        String r = Screen.clickText(tt, "1".equals(attr(c.attrs, "exact")));
                        String tw = "文字";
                        if (r.indexOf("没找到") >= 0 || r.indexOf("找不到") >= 0) {
                            String r3 = Screen.clickDesc(tt, "1".equals(attr(c.attrs, "exact")));
                            if (r3.indexOf("没找到") < 0) {
                                r = r3;
                                tw = "描述";
                            } else {
                                String r2 = Ui.clickText(tt);
                                if (r2.indexOf("error") != 0) {
                                    r = r2;
                                    tw = "元素表";
                                } else {
                                    tw = "都没中";
                                    r = r3 + "\n" + Ui.nearHint(tt);
                                }
                            }
                        }
                        return wrap(c.name, "text=" + tt + " 走=" + tw, r);
                    }
                    return wrap(c.name, "error", "要 x 和 y，或者 text / idx");
                }
                return wrap(c.name, x + "," + y, Screen.tap(x, y));
            }
            if (c.name.equals("pixel")) {
                int x = (int) num(attr(c.attrs, "x"), -1);
                int y = (int) num(attr(c.attrs, "y"), -1);
                if (x < 0 || y < 0) {
                    return wrap(c.name, "error", "要 x 和 y");
                }
                return wrap(c.name, x + "," + y, Screen.pixel(x, y));
            }
            if (c.name.equals("swipe")) {
                int x1 = (int) num(attr(c.attrs, "x1"), -1);
                int y1 = (int) num(attr(c.attrs, "y1"), -1);
                int x2 = (int) num(attr(c.attrs, "x2"), -1);
                int y2 = (int) num(attr(c.attrs, "y2"), -1);
                int ms = (int) num(attr(c.attrs, "ms"), 300);
                if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0) {
                    return wrap(c.name, "error", "要 x1 y1 x2 y2");
                }
                return wrap(c.name, "", Screen.swipe(x1, y1, x2, y2, ms));
            }
            if (c.name.equals("click")) {
                String cdesc = attr(c.attrs, "desc");
                if (cdesc.length() > 0) {
                    return wrap(c.name, "desc=" + cdesc,
                            Screen.clickDesc(cdesc, "1".equals(attr(c.attrs, "exact"))));
                }
                int ci = (int) num(attr(c.attrs, "idx"), -1);
                if (ci < 0) {
                    ci = (int) num(attr(c.attrs, "index"), -1);
                }
                if (ci >= 0) {
                    return wrap(c.name, "idx=" + ci, Ui.clickIndex(ci));
                }
                int nth = (int) num(attr(c.attrs, "nth"), -1);
                String idv = attr(c.attrs, "id");
                if (idv.length() == 0) {
                    idv = attr(c.attrs, "res");
                }
                if (idv.length() == 0) {
                    idv = attr(c.attrs, "rid");
                }
                if (idv.length() > 0) {
                    return wrap(c.name, "id=" + idv + (nth >= 0 ? " nth=" + nth : ""),
                            Ui.clickId(idv, nth));
                }
                String t = attr(c.attrs, "text");
                if (t.length() == 0) {
                    t = c.body.trim();
                }
                if (nth >= 0) {
                    return wrap(c.name, "text=" + t + " nth=" + nth,
                            Ui.clickTextNth(t, nth, "1".equals(attr(c.attrs, "exact"))));
                }
                String rr = Screen.clickText(t, "1".equals(attr(c.attrs, "exact")));
                String way = "无障碍按文字";
                if (rr.contains("没找到")) {
                    String r3 = Screen.clickDesc(t, "1".equals(attr(c.attrs, "exact")));
                    if (!r3.contains("没找到")) {
                        rr = r3;
                        way = "无障碍按描述";
                    } else {
                        String r2 = Ui.clickText(t);
                        if (!r2.startsWith("error")) {
                            rr = r2;
                            way = "元素表(含描述)";
                        } else {
                            way = "都没中";
                            rr = r3 + "\n" + Ui.nearHint(t);
                        }
                    }
                }
                return wrap(c.name, "text=" + t + " 走=" + way, rr);
            }
            if (c.name.equals("key")) {
                String n = attr(c.attrs, "name");
                if (n.length() == 0) {
                    n = c.body.trim();
                }
                return wrap(c.name, "key=" + n, Screen.key(n));
            }
            if (c.name.equals("type")) {
                String t = attr(c.attrs, "text");
                if (t.length() == 0) {
                    t = c.body;
                }
                if ("web".equals(attr(c.attrs, "into"))) {
                    return wrap(c.name, "len=" + t.length() + " 进网页",
                            Agent.I == null ? "代理还没起来，写不进网页" : Agent.I.webType(t));
                }
                String tr2 = Screen.typeText(t);
                if (tr2 != null && tr2.startsWith("输入失败") && Agent.I != null) {
                    String wv2 = Agent.I.webType(t);
                    return wrap(c.name, "len=" + t.length() + " 改走网页", tr2 + "\n" + wv2);
                }
                return wrap(c.name, "len=" + t.length(), tr2);
            }
            if (c.name.equals("waitfor")) {
                String t = attr(c.attrs, "text");
                if (t.length() == 0) {
                    t = c.body.trim();
                }
                int to = (int) num(attr(c.attrs, "timeout"), 8000);
                if (to > 120000) {
                    to = 120000;
                }
                boolean gone = onOff(attr(c.attrs, "gone"));
                String pt = attr(c.attrs, "port");
                if (pt.length() > 0) {
                    return wrap(c.name, "port=" + pt + (gone ? " gone" : ""), waitPort(pt, gone, to));
                }
                String fl = attr(c.attrs, "file");
                if (fl.length() == 0) {
                    fl = attr(c.attrs, "path");
                }
                if (fl.length() > 0) {
                    return wrap(c.name, "file=" + fl + (gone ? " gone" : ""), waitFile(fl, gone, to));
                }
                String pc = attr(c.attrs, "proc");
                if (pc.length() > 0) {
                    return wrap(c.name, "proc=" + pc + (gone ? " gone" : ""), waitProc(pc, gone, to));
                }
                String hu = attr(c.attrs, "http");
                if (hu.length() > 0) {
                    return wrap(c.name, "http=" + hu + (gone ? " gone" : ""), waitHttp(hu, gone, to));
                }
                String app = attr(c.attrs, "app");
                if (app.length() > 0) {
                    return wrap(c.name, "app=" + app, Screen.waitForPkg(app, t, to));
                }
                if (gone) {
                    if (t.length() == 0) {
                        return wrap(c.name, "error", "gone=\"1\" 要配合 text 或其它条件用");
                    }
                    return wrap(c.name, "gone=" + t, Screen.waitForGone(t, to));
                }
                if (t.length() == 0) {
                    return wrap(c.name, "error", "waitfor 要一个条件：text / app / file / port / proc / http 任选一个");
                }
                String wr = Screen.waitForText(t, to);
                if (wr.indexOf("没等到") >= 0) {
                    wr = wr + "\n" + Ui.nearHint(t);
                }
                return wrap(c.name, "text=" + t, wr);
            }
        if (c.name.equals("help")) {
                String sk = attr(c.attrs, "search");
                if (sk.length() > 0) {
                    return wrap(c.name, "search=" + sk, Docs.search(sk));
                }
                String topic = attr(c.attrs, "topic");
                if (topic.length() == 0) {
                    topic = c.body.trim();
                }
                if (topic.length() == 0) {
                    return wrap(c.name, "index", Docs.INDEX, 9000, false);
                }
                return wrap(c.name, "topic=" + topic, Docs.section(topic), 9000, false);
            }
            if (c.name.equals("memo")) {
                String mode = attr(c.attrs, "mode");
                if (mode.length() == 0) {
                    mode = "read";
                }
                if (mode.equals("clear")) {
                    Memo.clear(Agent.UI);
                    return wrap(c.name, "cleared", "记忆已清空");
                }
                if (mode.equals("set")) {
                    if (c.body.trim().length() == 0) {
                        return wrap(c.name, "error", "set 要带正文");
                    }
                    Memo.write(Agent.UI, c.body.trim());
                    return wrap(c.name, "len=" + c.body.trim().length(), "记忆已整体重写");
                }
                if (mode.equals("add")) {
                    if (c.body.trim().length() == 0) {
                        return wrap(c.name, "error", "add 要带正文");
                    }
                    Memo.append(Agent.UI, "\n- " + c.body.trim());
                    return wrap(c.name, "len=" + c.body.trim().length(), "已写入记忆，下次开始代理会自动载入");
                }
                String m = Memo.read(Agent.UI);
                return wrap(c.name, "len=" + m.length(), m.length() == 0 ? "（记忆是空的）" : m);
            }
            if (c.name.equals("digest")) {
                int n = (int) num(attr(c.attrs, "n"), 30);
                return wrap(c.name, "archive", Agent.UI.digestArchive(n));
            }
            if (c.name.equals("gh")) {
                String gd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String r;
                if (gd.equals("login") || gd.equals("token")) {
                    com.tyxy.agent.core.Git.setToken(Agent.UI, attr(c.attrs, "token"));
                    r = com.tyxy.agent.core.Git.status(Agent.UI);
                } else if (gd.equals("repos") || gd.equals("list")) {
                    r = com.tyxy.agent.core.Git.repos(Agent.UI);
                } else if (gd.equals("new")) {
                    String priv = attr(c.attrs, "private");
                    r = com.tyxy.agent.core.Git.newRepo(Agent.UI, attr(c.attrs, "name"),
                            "1".equals(priv) || "priv".equals(priv) || "true".equals(priv));
                } else if (gd.equals("upload") || gd.equals("push")) {
                    r = com.tyxy.agent.core.Git.uploadLocalFile(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "path"), attr(c.attrs, "remote"), attr(c.attrs, "msg"));
                } else if (gd.equals("releases") || gd.equals("release")) {
                    r = com.tyxy.agent.core.Git.releases(Agent.UI, attr(c.attrs, "repo"));
                } else if (gd.equals("asset") || gd.equals("uploadasset")) {
                    r = com.tyxy.agent.core.Git.uploadAsset(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "path"), attr(c.attrs, "tag"), attr(c.attrs, "asset"), attr(c.attrs, "msg"));
                } else if (gd.equals("delfile") || gd.equals("delcontent") || gd.equals("rmfile")) {
                    r = com.tyxy.agent.core.Git.deleteFile(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "path"), attr(c.attrs, "msg"));
                } else if (gd.equals("delasset") || gd.equals("rmasset")) {
                    r = com.tyxy.agent.core.Git.deleteAsset(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "tag"), attr(c.attrs, "asset"));
                } else if (gd.equals("delrelease") || gd.equals("rmrelease")) {
                    r = com.tyxy.agent.core.Git.deleteRelease(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "tag"));
                } else if (gd.equals("importzip") || gd.equals("credential") || gd.equals("loginzip")) {
                    r = com.tyxy.agent.core.Git.importZip(Agent.UI, attr(c.attrs, "path"));
                } else if (gd.equals("workflows") || gd.equals("wf")) {
                    r = com.tyxy.agent.core.Git.workflows(Agent.UI, attr(c.attrs, "repo"));
                } else if (gd.equals("dispatch") || gd.equals("trigger")) {
                    r = com.tyxy.agent.core.Git.actionsDispatch(Agent.UI, attr(c.attrs, "repo"),
                            attr(c.attrs, "workflow"), attr(c.attrs, "ref"));
                } else if (gd.equals("runs") || gd.equals("history")) {
                    r = com.tyxy.agent.core.Git.runs(Agent.UI, attr(c.attrs, "repo"));
                } else {
                    r = com.tyxy.agent.core.Git.status(Agent.UI);
                }
                return wrap(c.name, "do=" + gd, r);
            }
            if (c.name.equals("term")) {
                String td = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String tr;
                if (td.equals("list")) {
                    StringBuilder sb = new StringBuilder("终端会话：\n");
                    for (com.tyxy.agent.core.Term.T t : com.tyxy.agent.core.Term.list()) {
                        sb.append("· ").append(t.id).append(" ").append(t.name).append("\n");
                    }
                    tr = sb.toString();
                } else if (td.equals("new")) {
                    com.tyxy.agent.core.Term.T t = com.tyxy.agent.core.Term.newSess(attr(c.attrs, "name"));
                    tr = "已开终端 " + t.id + " " + t.name;
                } else if (td.equals("del")) {
                    tr = com.tyxy.agent.core.Term.del(attr(c.attrs, "id"));
                } else if (td.equals("clear")) {
                    tr = com.tyxy.agent.core.Term.clear(attr(c.attrs, "id"));
                } else if (td.equals("history")) {
                    tr = com.tyxy.agent.core.Term.history(attr(c.attrs, "id"));
                } else {
                    int sec = (int) num(attr(c.attrs, "sec"), 30);
                    tr = com.tyxy.agent.core.Term.run(attr(c.attrs, "id"), c.body.trim(), sec);
                }
                return wrap(c.name, "do=" + td, tr);
            }
            if (c.name.equals("toolchain")) {
                String ed = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String er;
                if (ed.equals("install")) {
                    er = com.tyxy.agent.core.EnvKit.install();
                } else if (ed.equals("guide")) {
                    er = com.tyxy.agent.core.EnvKit.guide();
                } else if (ed.equals("route")) {
                    er = com.tyxy.agent.core.EnvKit.route();
                } else if (ed.equals("chain")) {
                    er = com.tyxy.agent.core.EnvKit.chain();
                } else {
                    er = com.tyxy.agent.core.EnvKit.probe();
                }
                return wrap(c.name, "do=" + ed, er);
            }
            if (c.name.equals("scroll")) {
                String dir = attr(c.attrs, "dir");
                if (dir.length() == 0) {
                    dir = "down";
                }
                int times = (int) num(attr(c.attrs, "times"), 1);
                if (times < 1) {
                    times = 1;
                }
                if (times > 10) {
                    times = 10;
                }
                return wrap(c.name, "dir=" + dir + " times=" + times, Screen.scroll(dir, times));
            }
            if (c.name.equals("scrollto")) {
                String st2 = attr(c.attrs, "text");
                if (st2.length() == 0) {
                    st2 = c.body.trim();
                }
                String sd = attr(c.attrs, "dir");
                if (sd.length() == 0) {
                    sd = "down";
                }
                int sm = (int) num(attr(c.attrs, "max"), 6);
                boolean tapIt = !"0".equals(attr(c.attrs, "tap"));
                String sid2 = attr(c.attrs, "id");
                if (sid2.length() == 0) {
                    sid2 = attr(c.attrs, "res");
                }
                if (sid2.length() > 0) {
                    if (Ui.hasId(sid2)) {
                        return wrap(c.name, "id=" + sid2 + " dir=" + sd,
                                tapIt ? ("当前屏就找到了：" + Ui.clickId(sid2, -1)) : ("当前屏就找到了 id 含『" + sid2 + "』"));
                    }
                    if (sm < 1) {
                        sm = 4;
                    }
                    if (sm > 12) {
                        sm = 12;
                    }
                    for (int k2 = 0; k2 < sm; k2++) {
                        String sc2 = Screen.scroll(sd, 1);
                        if (sc2.indexOf("失败") >= 0) {
                            return wrap(c.name, "id=" + sid2, "滚动失败：" + sc2);
                        }
                        Thread.sleep(300);
                        if (Ui.hasId(sid2)) {
                            return wrap(c.name, "id=" + sid2 + " dir=" + sd,
                                    "滚了 " + (k2 + 1) + " 屏找到并" + (tapIt ? ("点了：" + Ui.clickId(sid2, -1)) : "停在上面"));
                        }
                    }
                    return wrap(c.name, "id=" + sid2, "往" + sd + "滚了 " + sm + " 屏还是没找到 id 含『" + sid2
                            + "』；先 <ui/> 看当前界面，或者用 <scroll dir=\"" + sd + "\" times=\"3\"/> 再 <ui/>");
                }
                return wrap(c.name, "text=" + st2 + " dir=" + sd, Screen.scrollToText(st2, sd, sm, tapIt));
            }
            if (c.name.equals("longpress")) {
                int x = (int) num(attr(c.attrs, "x"), -1);
                int y = (int) num(attr(c.attrs, "y"), -1);
                int ms = (int) num(attr(c.attrs, "ms"), 800);
                String lt = attr(c.attrs, "text");
                int lix = (int) num(attr(c.attrs, "idx"), -1);
                if (lix < 0) {
                    lix = (int) num(attr(c.attrs, "index"), -1);
                }
                int lnth = (int) num(attr(c.attrs, "nth"), -1);
                String lid = attr(c.attrs, "id");
                if (lid.length() == 0) {
                    lid = attr(c.attrs, "res");
                }
                if (lid.length() == 0) {
                    lid = attr(c.attrs, "rid");
                }
                if (x < 0 || y < 0) {
                    if (lix >= 0) {
                        return wrap(c.name, "idx=" + lix, Ui.longPressIndex(lix, ms));
                    }
                    if (lid.length() > 0) {
                        return wrap(c.name, "id=" + lid + (lnth >= 0 ? " nth=" + lnth : ""),
                                Ui.longPressId(lid, lnth, ms));
                    }
                    if (lt.length() > 0) {
                        if (lnth >= 0) {
                            return wrap(c.name, "text=" + lt + " nth=" + lnth,
                                    Ui.longPressNth(lt, lnth, "1".equals(attr(c.attrs, "exact")), ms));
                        }
                        return wrap(c.name, "text=" + lt, Ui.longPressText(lt, ms));
                    }
                    return wrap(c.name, "error", "要 x 和 y，或者 text / id / idx");
                }
                return wrap(c.name, x + "," + y, Screen.longPress(x, y, ms));
            }
            if (c.name.equals("clip")) {
                if (Agent.UI == null) {
                    return wrap(c.name, "error", "界面还没准备好");
                }
                String img = attr(c.attrs, "img");
                if ("1".equals(img) || "get".equals(img) || "true".equals(img)) {
                    return wrap(c.name, "img", Agent.UI.clipGetImg(attr(c.attrs, "out")));
                }
                if (img.length() > 1 && !"set".equals(img)) {
                    return wrap(c.name, "img=" + img, Agent.UI.clipSetImg(img));
                }
                String set = attr(c.attrs, "set");
                if (set.length() == 0) {
                    set = c.body;
                }
                if (set.length() > 0) {
                    Agent.UI.clipSet(set);
                    return wrap(c.name, "set", "已写入剪贴板（" + set.length() + " 字符）");
                }
                String got = Agent.UI.clipGet();
                if (got == null) {
                    return wrap(c.name, "error", "读不到剪贴板（系统限制或为空）");
                }
                return wrap(c.name, "len=" + got.length(), got.length() == 0 ? "（剪贴板是空的）" : got);
            }
            if (c.name.equals("open")) {
                String pkg = attr(c.attrs, "pkg");
                if (pkg.length() == 0) {
                    pkg = c.body.trim();
                }
                if (pkg.length() == 0) {
                    return wrap(c.name, "error", "要 pkg，例如 com.tencent.mm");
                }
                if (pkg.indexOf('.') < 0) {
                    String hit = findPkgByName(pkg);
                    if (hit.length() > 0) {
                        String d0 = openDirect(hit);
                        if (d0.startsWith("ok")) {
                            return wrap(c.name, "pkg=" + hit, "（按名字「" + pkg + "」找到 " + hit + "）" + d0);
                        }
                    } else {
                        String la = appLookAlike(pkg);
                        if (la.length() > 0) {
                            return wrap(c.name, "error", la);
                        }
                    }
                }
                String direct = openDirect(pkg);
                if (direct.startsWith("ok")) {
                    return wrap(c.name, "pkg=" + pkg, direct);
                }
                String out = Exec.quick("monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1 2>&1");
                if (out.contains("No activities found") || out.contains("aborted") || out.contains("monkey aborted")) {
                    String comp = Exec.quick("cmd package resolve-activity --brief " + pkg + " 2>/dev/null | tail -1");
                    if (comp.indexOf('/') > 0) {
                        out = Exec.quick("am start -n " + comp.trim() + " 2>&1");
                    } else {
                        out = out + "\n也解析不到启动 Activity";
                    }
                }
                if (out.contains("Error") || out.contains("Exception")) {
                    return wrap(c.name, "error", "没打开：" + out);
                }
                return wrap(c.name, "pkg=" + pkg, out);
            }
            if (c.name.equals("ui")) {
                String q = attr(c.attrs, "q");
                if (q.length() == 0) {
                    q = attr(c.attrs, "find");
                }
                String only = attr(c.attrs, "only");
                if (only.length() == 0) {
                    only = attr(c.attrs, "type");
                }
                int uf = (int) num(attr(c.attrs, "from"), 0);
                int um = (int) num(attr(c.attrs, "max"), 0);
                StringBuilder tag = new StringBuilder();
                if (q.length() > 0) {
                    tag.append("q=").append(q);
                }
                if (only.length() > 0) {
                    tag.append(tag.length() > 0 ? " " : "").append("only=").append(only);
                }
                if (uf > 0) {
                    tag.append(tag.length() > 0 ? " " : "").append("from=").append(uf);
                }
                if (um > 0) {
                    tag.append(tag.length() > 0 ? " " : "").append("max=").append(um);
                }
                boolean fresh = "1".equals(attr(c.attrs, "fresh"));
                if (fresh) {
                    tag.append(tag.length() > 0 ? " " : "").append("fresh=1");
                }
                return wrap("ui", tag.toString(), Ui.list(q, only, uf, um, fresh));
            }
            if (c.name.equals("findtext")) {
                int fx = (int) num(attr(c.attrs, "index"), -1);
                if (fx < 0) {
                    fx = (int) num(attr(c.attrs, "idx"), -1);
                }
                if (fx >= 0) {
                    return wrap("findtext", "index=" + fx, Ui.spotIndex(fx));
                }
                String ft = attr(c.attrs, "text");
                if (ft.length() == 0) {
                    ft = attr(c.attrs, "desc");
                }
                if (ft.length() == 0) {
                    ft = c.body == null ? "" : c.body.trim();
                }
                if (ft.length() == 0) {
                    return wrap("findtext", "error", "要 text=\"找的文字\"（也会按描述匹配）");
                }
                return wrap("findtext", "text=" + ft, Screen.findText(ft, "1".equals(attr(c.attrs, "exact"))));
            }
            if (c.name.equals("auth")) {
                String r = Agent.UI == null ? "没有界面" : Auth.wakeBoth(Agent.UI);
                return wrap("auth", "已请求", r + "\n（要看真实能不能跑命令，用 <priv probe=\"1\"/>）");
            }
            if (c.name.equals("mode")) {
                String w = attr(c.attrs, "web");
                String t = attr(c.attrs, "think");
                if (w.length() == 0) {
                    w = attr(c.attrs, "search");
                }
                if (w.length() == 0 && t.length() == 0) {
                    String st = Agent.I == null ? "没有代理" : Agent.I.readJs("JSON.stringify(window.Tyxy?window.Tyxy.modeState():{})");
                    return wrap("mode", "state", Agent.unquote(st));
                }
                String js = "window.Tyxy?window.Tyxy.setMode(" + org.json.JSONObject.quote(w) + ","
                        + org.json.JSONObject.quote(t) + "):'脚本没在'";
                String r = Agent.I == null ? "没有代理" : Agent.I.readJs(js);
                return wrap("mode", "web=" + w + " think=" + t, Agent.unquote(r));
            }
            if (c.name.equals("apps")) {
                String q = attr(c.attrs, "q");
                if (q.length() == 0) {
                    q = attr(c.attrs, "name");
                }
                if (q.length() == 0) {
                    q = c.body.trim();
                }
                return wrap("apps", "q=" + q, Sys.apps(q));
            }
            if (c.name.equals("sysinfo")) {
                return wrap("sysinfo", "", Sys.info());
            }
            if (c.name.equals("find")) {
                String p2 = attr(c.attrs, "path");
                if (p2.length() == 0) {
                    p2 = "/sdcard";
                }
                String nm = attr(c.attrs, "name");
                if (nm.length() == 0) {
                    nm = attr(c.attrs, "q");
                }
                int mx = (int) num(attr(c.attrs, "max"), 40);
                int dp2 = (int) num(attr(c.attrs, "depth"), 6);
                return wrap("find", p2 + " name=" + nm, Sys.find(p2, nm, mx, dp2));
            }
            if (c.name.equals("vol")) {
                String st = attr(c.attrs, "set");
                if (st.length() == 0) {
                    st = c.body.trim();
                }
                return wrap("vol", "set=" + st, Sys.vol(st));
            }
            if (c.name.equals("hash")) {
                String pa = attr(c.attrs, "path");
                String tx = attr(c.attrs, "text");
                if (pa.length() == 0 && tx.length() == 0) {
                    String bd = c.body.trim();
                    if (bd.indexOf('/') == 0) {
                        pa = bd;
                    } else {
                        tx = bd;
                    }
                }
                String alg = attr(c.attrs, "alg");
                return wrap("hash", (pa.length() > 0 ? pa : "text") + " " + (alg.length() > 0 ? alg : "md5"),
                        Fs.hash(pa, tx, alg));
            }
            if (c.name.equals("calc")) {
                String ex = attr(c.attrs, "expr");
                if (ex.length() == 0) {
                    ex = c.body.trim();
                }
                return wrap("calc", ex, Gadgets.calc(ex));
            }
            if (c.name.equals("time")) {
                String at = attr(c.attrs, "at");
                String r = Gadgets.timeCall(at, attr(c.attrs, "fmt"), attr(c.attrs, "a"), attr(c.attrs, "b"),
                        attr(c.attrs, "add"));
                return wrap("time", at.length() > 0 ? at : "now", r);
            }
            if (c.name.equals("du")) {
                String dp = attr(c.attrs, "path");
                if (dp.length() == 0) {
                    dp = c.body.trim();
                }
                int top = (int) num(attr(c.attrs, "top"), 0);
                int dep = (int) num(attr(c.attrs, "depth"), 0);
                return wrap("du", dp.length() > 0 ? dp : "/sdcard", Gadgets.du(dp, top, dep));
            }
            if (c.name.equals("mem")) {
                return wrap("mem", "运行内存/存储/负载", Gadgets.mem(Agent.UI));
            }
            if (c.name.equals("img")) {
                String ip = attr(c.attrs, "path");
                if (ip.length() == 0) {
                    ip = c.body.trim();
                }
                return wrap("img", ip.length() > 0 ? ip : "error",
                        Gadgets.img(ip, attr(c.attrs, "out"), (int) num(attr(c.attrs, "w"), 0),
                                (int) num(attr(c.attrs, "h"), 0), (int) num(attr(c.attrs, "rotate"), 0),
                                attr(c.attrs, "crop"), (int) num(attr(c.attrs, "q"), 0), attr(c.attrs, "fmt"),
                                attr(c.attrs, "wm")));
            }
            if (c.name.equals("dl")) {
                String du = attr(c.attrs, "url");
                if (du.length() == 0) {
                    du = c.body.trim();
                }
                int mb = (int) num(attr(c.attrs, "max"), 0);
                return wrap("dl", du.length() > 0 ? du : "error", Gadgets.dl(Agent.UI, du, attr(c.attrs, "path"), mb));
            }
            if (c.name.equals("diff")) {
                String da = attr(c.attrs, "a");
                String db = attr(c.attrs, "b");
                if (da.length() == 0) {
                    da = c.body;
                }
                return wrap("diff", "a/b", Gadgets.diff(da, db));
            }
            if (c.name.equals("count")) {
                String ct = attr(c.attrs, "text");
                String cp = attr(c.attrs, "path");
                String body = ct;
                if (cp.length() > 0) {
                    body = Files.read(cp, 0, 4000000);
                } else if (ct.length() == 0) {
                    body = c.body;
                }
                return wrap("count", cp.length() > 0 ? cp : "text", Gadgets.count(body, (int) num(attr(c.attrs, "top"), 0)));
            }
            if (c.name.equals("csv")) {
                String cp2 = attr(c.attrs, "path");
                if (cp2.length() == 0) {
                    cp2 = c.body.trim();
                }
                return wrap("csv", cp2, Gadgets.csv(cp2, attr(c.attrs, "where"), attr(c.attrs, "sum"),
                        (int) num(attr(c.attrs, "head"), 0), attr(c.attrs, "sort"), attr(c.attrs, "cols")));
            }
            if (c.name.equals("b64")) {
                String bt = attr(c.attrs, "text");
                String bp = attr(c.attrs, "path");
                if (bt.length() == 0 && bp.length() == 0) {
                    bt = c.body;
                }
                return wrap("b64", attr(c.attrs, "mode").length() > 0 ? attr(c.attrs, "mode") : "enc",
                        Gadgets.b64(attr(c.attrs, "mode"), bt, bp, attr(c.attrs, "out")));
            }
            if (c.name.equals("regex")) {
                String rp = attr(c.attrs, "pattern");
                String rt = attr(c.attrs, "text");
                String rpath = attr(c.attrs, "path");
                if (rpath.length() > 0) {
                    rt = Files.read(rpath, 0, 2000000);
                }
                if (rt.length() == 0) {
                    rt = c.body;
                }
                return wrap("regex", rp, Gadgets.regex(rp, rt, (int) num(attr(c.attrs, "max"), 0)));
            }
            if (c.name.equals("json")) {
                String jt = attr(c.attrs, "text");
                String jp = attr(c.attrs, "path");
                if (jp.length() > 0) {
                    jt = Files.read(jp, 0, 4000000);
                }
                if (jt.length() == 0) {
                    jt = c.body;
                }
                String jq = attr(c.attrs, "q");
                return wrap("json", jq.length() > 0 ? jq : (jp.length() > 0 ? jp : "text"), Gadgets.json(jt, jq));
            }
            if (c.name.equals("sort")) {
                String st2 = attr(c.attrs, "text");
                String sp = attr(c.attrs, "path");
                if (sp.length() > 0) {
                    st2 = Files.read(sp, 0, 4000000);
                }
                if (st2 == null || st2.length() == 0) {
                    st2 = c.body;
                }
                boolean uni = "1".equals(attr(c.attrs, "uniq")) || "true".equals(attr(c.attrs, "uniq"));
                boolean rev = "1".equals(attr(c.attrs, "rev")) || "true".equals(attr(c.attrs, "rev"));
                boolean nm = "1".equals(attr(c.attrs, "num")) || "true".equals(attr(c.attrs, "num"));
                return wrap("sort", sp.length() > 0 ? sp : "text",
                        Gadgets.sortText(st2, uni, rev, nm, (int) num(attr(c.attrs, "limit"), 0)));
            }
            if (c.name.equals("webtext")) {
                String wu = attr(c.attrs, "url");
                if (wu.length() == 0) {
                    wu = c.body.trim();
                }
                return wrap("webtext", wu.length() > 0 ? wu : "error",
                        Gadgets.webtext(wu, (int) num(attr(c.attrs, "max"), 0)));
            }
            if (c.name.equals("units")) {
                String uv = attr(c.attrs, "v");
                if (uv.length() == 0) {
                    uv = c.body.trim();
                }
                return wrap("units", uv + " " + attr(c.attrs, "from"),
                        Gadgets.units(uv, attr(c.attrs, "from"), attr(c.attrs, "to")));
            }
            if (c.name.equals("rand")) {
                String rk = attr(c.attrs, "pick");
                return wrap("rand", rk.length() > 0 ? "抽签" : "随机",
                        Gadgets.rand((int) num(attr(c.attrs, "n"), 0), (int) num(attr(c.attrs, "min"), 0),
                                (int) num(attr(c.attrs, "max"), 0), (int) num(attr(c.attrs, "len"), 0), rk));
            }
            if (c.name.equals("hashdir")) {
                String hp2 = attr(c.attrs, "path");
                if (hp2.length() == 0) {
                    hp2 = c.body.trim();
                }
                return wrap("hashdir", hp2.length() > 0 ? hp2 : "/sdcard",
                        Gadgets.hashdir(hp2, (int) num(attr(c.attrs, "max"), 0)));
            }
            if (c.name.equals("md")) {
                String mt = attr(c.attrs, "text");
                String mp = attr(c.attrs, "path");
                if (mt.length() == 0 && mp.length() == 0) {
                    mt = c.body;
                }
                boolean mo = "1".equals(attr(c.attrs, "open")) || "true".equals(attr(c.attrs, "open"));
                return wrap("md", mp.length() > 0 ? mp : "text",
                        Gadgets.markdown(Agent.UI, mt, mp, attr(c.attrs, "out"), mo));
            }
            if (c.name.equals("view")) {
                String vp = attr(c.attrs, "path");
                if (vp.length() == 0) {
                    vp = c.body.trim();
                }
                if (vp.length() == 0) {
                    return wrap("view", "error", "要 path=\"文件路径\"");
                }
                return wrap("view", vp, Share.view(Agent.UI, vp));
            }
            if (c.name.equals("share")) {
                String sp = attr(c.attrs, "path");
                String st = attr(c.attrs, "text");
                if (st.length() == 0) {
                    st = c.body;
                }
                return wrap("share", sp.length() > 0 ? sp : "text",
                        Share.share(Agent.UI, sp, st, attr(c.attrs, "to"), attr(c.attrs, "title")));
            }
            if (c.name.equals("mail")) {
                String doWhat = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (doWhat.length() == 0) doWhat = attr(c.attrs, "mode").trim().toLowerCase(java.util.Locale.US);
                if (doWhat.equals("web") || doWhat.equals("browser") || doWhat.equals("网页") || doWhat.equals("网页登录")) {
                    String site = attr(c.attrs, "site");
                    if (site.length() == 0) site = attr(c.attrs, "provider");
                    String url = attr(c.attrs, "url");
                    if (url.length() == 0) url = mailSite(site);
                    if (url.length() == 0) {
                        return wrap("mail", "web", "网页模式要给 site=\"outlook|gmail|qq|163|icloud|proton\" 或 url=\"邮箱网页地址\"");
                    }
                    if (Agent.UI == null) {
                        return wrap("mail", "web", "还没有界面上下文，开不了浏览层");
                    }
                    String pr = Agent.UI.webTool("open", url, "", "");
                    String hint = "已在内置浏览层打开邮箱网页：" + url
                            + "\n先让用户在这个页面登录一次；登录态会保留在浏览层，之后用 <page do=\"read\"/>、<page do=\"click\" text=\"…\"/>、<page do=\"type\" …/> 直接在页面上收发邮件，不用再退到外部邮件软件。";
                    return wrap("mail", "web", hint + (pr == null || pr.length() == 0 ? "" : "\n浏览层回执：" + pr));
                }
                String mt = attr(c.attrs, "to");
                if (mt.length() == 0) {
                    mt = attr(c.attrs, "addr");
                }
                String mb = attr(c.attrs, "body");
                if (mb.length() == 0) {
                    mb = c.body;
                }
                return wrap("mail", mt, Sys.mail(mt, attr(c.attrs, "cc"), attr(c.attrs, "subject"), mb));
            }
            if (c.name.equals("sms")) {
                String st2 = attr(c.attrs, "to");
                if (st2.length() == 0) {
                    st2 = attr(c.attrs, "addr");
                }
                String sb2 = attr(c.attrs, "body");
                if (sb2.length() == 0) {
                    sb2 = c.body;
                }
                return wrap("sms", st2, Sys.sms(st2, sb2));
            }
            if (c.name.equals("rec")) {
                boolean rs = "1".equals(attr(c.attrs, "stop")) || "true".equals(attr(c.attrs, "stop"));
                if (rs) {
                    return wrap("rec", "stop", Rec.stop("你让停的"));
                }
                if (Rec.on()) {
                    return wrap("rec", "已经在录", "正在录音，要停就 <rec stop=\"1\"/>");
                }
                int sec = (int) num(attr(c.attrs, "sec"), 0);
                return wrap("rec", sec > 0 ? ("最多 " + sec + " 秒") : "一直录",
                        Rec.start(Agent.UI, attr(c.attrs, "out"), sec));
            }
            if (c.name.equals("pdf")) {
                String ps = attr(c.attrs, "path");
                if (ps.length() == 0) {
                    ps = attr(c.attrs, "src");
                }
                String pt = attr(c.attrs, "text");
                if (pt.length() == 0 && ps.length() == 0) {
                    pt = c.body.trim();
                }
                int psz = (int) num(attr(c.attrs, "size"), 0);
                String po = attr(c.attrs, "out");
                if (ps.length() == 0 && pt.length() == 0) {
                    return wrap("pdf", "error", "要 path=\"图1,图2\" 或 text=\"文字\"，可选 out=\"x.pdf\"");
                }
                return wrap("pdf", "out=" + po, Pdf.make(ps, po, pt, psz));
            }
            if (c.name.equals("sleep")) {
                double sec = num(attr(c.attrs, "sec"), 0);
                if (sec <= 0 && c.body != null && c.body.trim().length() > 0) {
                    sec = num(c.body.trim(), 0);
                }
                if (sec <= 0) {
                    sec = 1;
                }
                if (sec < 0) {
                    sec = 0;
                }
                if (sec > 60) {
                    sec = 60;
                }
                try {
                    Thread.sleep((long) (sec * 1000));
                } catch (Throwable t) {
                }
                return wrap("sleep", sec + "s", "等了 " + sec + " 秒");
            }
            if (c.name.equals("appinfo")) {
                String p3 = attr(c.attrs, "pkg");
                if (p3.length() == 0) {
                    p3 = c.body.trim();
                }
                return wrap("appinfo", "pkg=" + p3, Sys.appinfo(p3));
            }
            if (c.name.equals("intent")) {
                String u = attr(c.attrs, "uri");
                if (u.length() == 0) {
                    u = c.body.trim();
                }
                return wrap("intent", "uri=" + u, Sys.intent(u));
            }
            if (c.name.equals("say")) {
                String tx = attr(c.attrs, "text");
                if (tx.length() == 0) {
                    tx = c.body;
                }
                return wrap("say", "", Sys.say(tx));
            }
            if (c.name.equals("shutup")) {
                return wrap("shutup", "", Sys.shutup());
            }
            if (c.name.equals("self")) {
                if (Agent.UI == null) {
                    return wrap("self", "error", "代理还没初始化");
                }
                return wrap("self", "ok", Agent.UI.selfText());
            }
            if (c.name.equals("msg")) {
                if (Agent.UI == null) {
                    return wrap("msg", "error", "代理还没初始化");
                }
                String md = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String mn = attr(c.attrs, "n").trim();
                return wrap("msg", "do=" + (md.length() == 0 ? "list" : md),
                        Agent.UI.msgTool(md, mn, attr(c.attrs, "text")));
            }
            if (c.name.equals("site")) {
                if (Agent.UI == null) {
                    return wrap("site", "error", "代理还没初始化");
                }
                String sd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (sd.length() == 0) {
                    sd = "probe";
                }
                String sk = attr(c.attrs, "key");
                if ((sd.equals("note") || sd.equals("health")) && onOff(attr(c.attrs, "clear"))) {
                    sk = "clear";
                }
                if (sd.equals("relay")) {
                    String sp = attr(c.attrs, "scope").trim().toLowerCase(java.util.Locale.US);
                    boolean send = !attr(c.attrs, "send").trim().equals("0");
                    String kk = sp.length() > 0 ? sp : "all";
                    if (!send) {
                        kk = kk + ",fill";
                    }
                    sk = kk;
                }
                if (sd.equals("learn")) {
                    String xs = attr(c.attrs, "x").trim();
                    String ys = attr(c.attrs, "y").trim();
                    String kd = attr(c.attrs, "kind").trim().toLowerCase(java.util.Locale.US);
                    if (xs.length() > 0 && ys.length() > 0) {
                        sk = xs + "," + ys + (kd.length() > 0 ? ("," + kd) : "");
                    }
                }
                return wrap("site", "do=" + sd, Agent.UI.siteTool(sd, attr(c.attrs, "name"), sk, attr(c.attrs, "ids")));
            }
            if (c.name.equals("script")) {
                if (Agent.UI == null) {
                    return wrap("script", "error", "代理还没初始化");
                }
                String sd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (sd.length() == 0) {
                    sd = "list";
                }
                String tx = c.body == null ? "" : c.body;
                String r = Agent.UI.scriptTool(sd,
                        attr(c.attrs, "id"), attr(c.attrs, "part"), tx,
                        attr(c.attrs, "host"), attr(c.attrs, "name"), attr(c.attrs, "desc"),
                        attr(c.attrs, "start"), attr(c.attrs, "len"), attr(c.attrs, "file"),
                        attr(c.attrs, "version"), attr(c.attrs, "author"), attr(c.attrs, "upurl"), attr(c.attrs, "sites"),
                        attr(c.attrs, "ids"));
                return wrap("script", "do=" + sd, r);
            }
            if (c.name.equals("box")) {
                if (Agent.UI == null) {
                    return wrap("box", "error", "代理还没初始化");
                }
                android.content.Context bc = Agent.UI;
                String bd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String bn = attr(c.attrs, "name");
                if (bd.length() == 0) {
                    bd = "list";
                }
                if (bd.equals("list")) {
                    return wrap("box", "do=list", com.tyxy.agent.core.Box.list(bc));
                }
                if (bd.equals("new")) {
                    int bq = Agent.I == null ? -1 : Agent.I.quotaProbe();
                    String r0 = com.tyxy.agent.core.Box.newBox(bc, bn);
                    String r1 = com.tyxy.agent.core.Box.probeQuota(bc, bq, true);
                    return wrap("box", "do=new", r0 + "\n" + r1);
                }
                if (bd.equals("switch") || bd.equals("use")) {
                    String r0 = com.tyxy.agent.core.Box.switchTo(bc, bn);
                    com.tyxy.agent.core.Wv.wide(com.tyxy.agent.core.Box.isDesk(bc, com.tyxy.agent.core.Box.current(bc)));
                    String r1 = com.tyxy.agent.core.Box.probeQuota(bc, -1, false);
                    return wrap("box", "do=switch", r0 + "\n" + r1);
                }
                if (bd.equals("del") || bd.equals("rm")) {
                    return wrap("box", "do=del", com.tyxy.agent.core.Box.del(bc, bn));
                }
                if (bd.equals("persona") || bd.equals("who")) {
                    return wrap("box", "do=persona", com.tyxy.agent.core.Box.personaText(bc));
                }
                if (bd.equals("set") || bd.equals("改")) {
                    String kk = attr(c.attrs, "key").trim();
                    if (kk.length() == 0) {
                        kk = attr(c.attrs, "k").trim();
                    }
                    String vv = attr(c.attrs, "value").trim();
                    if (vv.length() == 0) {
                        vv = attr(c.attrs, "v").trim();
                    }
                    if (kk.length() == 0) {
                        return wrap("box", "do=set", "要给 key 和 value。例：<box do=\"set\" key=\"ua\" value=\"Mozilla/5.0 …\"/>\n"
                                + "能改：ua / model / android / chrome / sw / sh / dpr / cores / mem / plat / touch / mobile / uap / uapv / gpu / desk\n"
                                + "看现在这套：<box do=\"persona\"/>");
                    }
                    return wrap("box", "do=set", com.tyxy.agent.core.Box.setField(bc, com.tyxy.agent.core.Box.current(bc), kk, vv));
                }
                if (bd.equals("reset") || bd.equals("clearov")) {
                    return wrap("box", "do=reset", com.tyxy.agent.core.Box.ovClear(bc, com.tyxy.agent.core.Box.current(bc)));
                }
                if (bd.equals("form") || bd.equals("shape") || bd.equals("desk") || bd.equals("phone")) {
                    String box = bd.equals("form") || bd.equals("shape") ? com.tyxy.agent.core.Box.current(bc) : com.tyxy.agent.core.Box.current(bc);
                    String want = bd.equals("desk") ? "desk" : (bd.equals("phone") ? "phone" : bn);
                    if (want.length() == 0) {
                        boolean d0 = com.tyxy.agent.core.Box.isDesk(bc, box);
                        return wrap("box", "do=" + bd, "空间「" + box + "」现在是" + (d0 ? "桌面身份（电脑环境）" : "手机身份")
                                + "\n" + com.tyxy.agent.core.Box.now(bc).brief()
                                + "\n切：<box do=\"form\" value=\"desk\"/> 或 <box do=\"form\" value=\"phone\"/>");
                    }
                    boolean w = want.equalsIgnoreCase("desk") || want.equals("pc") || want.equals("电脑");
                    boolean cur = com.tyxy.agent.core.Box.isDesk(bc, box);
                    if (w == cur) {
                        return wrap("box", "do=" + bd, "空间「" + box + "」已经是" + (cur ? "桌面身份" : "手机身份") + "，没动。");
                    }
                    com.tyxy.agent.core.Box.setDesk(bc, box, w);
                    com.tyxy.agent.core.Wv.wide(w);
                    com.tyxy.agent.core.Box.applyUa(bc, box);
                    com.tyxy.agent.core.Box.reload();
                    return wrap("box", "do=" + bd, "已切到" + (w ? "桌面身份（电脑环境）" : "手机身份") + "：空间「" + box + "」\n"
                            + com.tyxy.agent.core.Box.now(bc).brief() + "\n页面已重开，登录态不变。");
                }
                if (bd.equals("quota") || bd.equals("test")) {
                    int bq = Agent.I == null ? -1 : Agent.I.quotaProbe();
                    return wrap("box", "do=" + bd, "当前空间：" + com.tyxy.agent.core.Box.current(bc)
                            + "\n额度原文：" + (Agent.I == null ? "" : Agent.I.quotaText())
                            + "\n判定：" + com.tyxy.agent.core.Box.quotaAfter(bc, bq));
                }
                return wrap("box", "do=" + bd, "能用的 do：list / new / switch / del / test / persona / form（value=desk|phone） / set（key=… value=…） / reset");
            }
            if (c.name.equals("resend")) {
                if (Agent.I == null) {
                    return wrap("resend", "error", "代理还没初始化");
                }
                String pend = Agent.I.pendTake();
                if (pend == null || pend.length() == 0) {
                    return wrap("resend", "ok", "没有待补发的文字（上一次已经发出去了，或者这一站从没失败过）。要重跑上一条 AI 的命令用 <replay/>。");
                }
                boolean r = Agent.I.sendBlock(pend, true);
                return wrap("resend", r ? "ok" : "retry", (r ? "补发成功，共 " : "补发没成功，文字还留着，共 ")
                        + pend.length() + " 字。开头：" + (pend.length() > 60 ? pend.substring(0, 60) + "…" : pend));
            }
            if (c.name.equals("replay")) {
                if (Agent.UI == null) {
                    return wrap("replay", "error", "代理还没初始化");
                }
                String do0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                String[] rows = ChatStore.tail(Agent.UI, Agent.UI.chatKey(), 60);
                String txt = "";
                if (rows != null) {
                    for (int i = rows.length - 1; i >= 0 && txt.length() == 0; i--) {
                        String line = rows[i];
                        if (line == null) {
                            continue;
                        }
                        int t1 = line.indexOf('\t');
                        int t2 = t1 < 0 ? -1 : line.indexOf('\t', t1 + 1);
                        if (t1 <= 0 || t2 <= t1) {
                            continue;
                        }
                        String who = line.substring(0, t1);
                        if (who.equals("我") || who.equals("系统") || who.equals("剧本") || who.equals("工具") || who.equals("日志")) {
                            continue;
                        }
                        String body = line.substring(t2 + 1).trim();
                        if (body.length() > 0) {
                            txt = body;
                        }
                    }
                }
                if (txt.length() == 0) {
                    return wrap("replay", "ok", "本机记录里没找到上一条 AI 消息");
                }
                ArrayList<Call> cs = parse(txt);
                if (cs.isEmpty()) {
                    return wrap("replay", "ok", "上一条 AI 消息里没有能执行的命令（只有文字）。内容开头：" + (txt.length() > 80 ? txt.substring(0, 80) + "…" : txt));
                }
                String pick = attr(c.attrs, "n").trim();
                boolean run = do0.startsWith("run") || do0.startsWith("exec") || pick.length() > 0;
                if (!run) {
                    StringBuilder sb = new StringBuilder("上一条 AI 消息里找到 " + cs.size() + " 条命令：\n");
                    for (int i = 0; i < cs.size(); i++) {
                        sb.append(i + 1).append(". ").append(cs.get(i).name).append(" — ").append(describe(cs.get(i))).append("\n");
                    }
                    sb.append("执行全部：<replay do=\"run\" n=\"all\"/>；只跑第 2 条：<replay do=\"run\" n=\"2\"/>");
                    return wrap("replay", "list", sb.toString());
                }
                ArrayList<Integer> sel = new ArrayList<Integer>();
                if (pick.length() == 0 || pick.equals("all") || pick.equals("*")) {
                    for (int i = 0; i < cs.size(); i++) {
                        sel.add(Integer.valueOf(i));
                    }
                } else {
                    String[] ps = pick.split(",");
                    for (int i = 0; i < ps.length; i++) {
                        int k = -1;
                        try {
                            k = Integer.parseInt(ps[i].trim()) - 1;
                        } catch (Throwable t) {
                        }
                        if (k >= 0 && k < cs.size()) {
                            sel.add(Integer.valueOf(k));
                        }
                    }
                }
                if (sel.isEmpty()) {
                    return wrap("replay", "error", "编号不对，最多 " + cs.size() + " 条");
                }
                StringBuilder out = new StringBuilder("重放 " + sel.size() + " 条：\n");
                for (int i = 0; i < sel.size(); i++) {
                    Call rc = cs.get(sel.get(i).intValue());
                    String r = "";
                    try {
                        r = run(rc);
                    } catch (Throwable t) {
                        r = "error: " + t;
                    }
                    String rs = r == null ? "" : r.replace("\n", " ");
                    if (rs.length() > 160) {
                        rs = rs.substring(0, 160) + "…";
                    }
                    out.append(sel.get(i).intValue() + 1).append(". ").append(rc.name).append(" → ").append(rs).append("\n");
                }
                return wrap("replay", "run", out.toString());
            }
            if (c.name.equals("page")) {
                if (Agent.UI == null) {
                    return wrap("page", "error", "代理还没初始化");
                }
                String pdRaw = attr(c.attrs, "do");
                if (pdRaw.length() == 0) {
                    pdRaw = attr(c.attrs, "method");
                }
                if (pdRaw.length() == 0) {
                    pdRaw = attr(c.attrs, "action");
                }
                if (pdRaw.length() == 0) {
                    pdRaw = attr(c.attrs, "act");
                }
                pdRaw = pdRaw.trim().toLowerCase(java.util.Locale.US);
                String fmt0 = attr(c.attrs, "format").trim().toLowerCase(java.util.Locale.US);
                String jsAttr0 = attr(c.attrs, "js");
                if (jsAttr0.length() == 0) {
                    jsAttr0 = attr(c.attrs, "code");
                }
                if (jsAttr0.length() == 0) {
                    jsAttr0 = attr(c.attrs, "expr");
                }
                String pd = pdRaw;
                if (pd.length() == 0 || pd.equals("info") || pd.equals("state")) {
                    if (jsAttr0.length() > 0) {
                        pd = "js";
                    } else if (fmt0.length() > 0) {
                        if (fmt0.equals("html")) {
                            pd = "html";
                        } else if (fmt0.equals("links") || fmt0.equals("link")) {
                            pd = "links";
                        } else if (fmt0.equals("text") || fmt0.equals("plain") || fmt0.equals("markdown") || fmt0.equals("md")) {
                            pd = "read";
                        } else if (fmt0.equals("json") || fmt0.equals("state") || fmt0.equals("globals")) {
                            pd = "keys";
                        } else {
                            pd = "read";
                        }
                    } else if (pd.length() == 0) {
                        pd = "info";
                    }
                }
                String pa = attr(c.attrs, "url");
                if (pa.length() == 0) {
                    pa = jsAttr0;
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "sel");
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "path");
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "name");
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "x");
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "text");
                }
                if (pa.length() == 0) {
                    pa = attr(c.attrs, "title");
                }
                if ((pd.equals("js") || pd.equals("eval") || pd.equals("run"))
                        && pa.length() == 0 && c.body != null && c.body.trim().length() > 0) {
                    pa = c.body.trim();
                }
                String pb = attr(c.attrs, "body");
                if (pb.length() == 0) {
                    pb = attr(c.attrs, "y");
                }
                if (pb.length() == 0) {
                    pb = attr(c.attrs, "max");
                }
                if (pb.length() == 0) {
                    pb = attr(c.attrs, "n");
                }
                if (pb.length() == 0) {
                    pb = attr(c.attrs, "op");
                }
                String pc = attr(c.attrs, "val");
                if (pc.length() == 0) {
                    pc = attr(c.attrs, "at");
                }
                String psec = attr(c.attrs, "sec").trim();
                if (psec.length() > 0 && pd.equals("wait")) {
                    pb = (pb.length() == 0 ? "变化" : pb) + "|" + psec;
                }
                String pr = Agent.UI.webTool(pd, pa, pb, pc);
                String tw = Agent.UI.tabTag();
                if (tw.length() > 0 && pr != null) {
                    pr = tw + pr;
                }
                String pz = pr == null ? "" : pr.replace("\n", " ");
                if (pz.length() > 90) {
                    pz = pz.substring(0, 90) + "…";
                }
                String pu = pa.length() > 70 ? pa.substring(0, 70) + "…" : pa;
                Agent.UI.webNote(pd + (pu.length() > 0 ? " " + pu : "") + " → " + pz);
                return wrap("page", "do=" + pd, pr);
            }
            if (c.name.equals("web")) {
                if (Agent.UI == null) {
                    return wrap("web", "error", "代理还没初始化");
                }
                String d = attr(c.attrs, "do");
                if (d.length() == 0) {
                    d = attr(c.attrs, "act");
                }
                String u = attr(c.attrs, "url");
                if (u.length() == 0) {
                    u = c.body == null ? "" : c.body.trim();
                }
                String dl = d.trim().toLowerCase(java.util.Locale.US);
                if (dl.equals("cleardata") || dl.equals("reset")) {
                    if (!"1".equals(attr(c.attrs, "confirm"))) {
                        return wrap("web", "need-confirm", "清网页数据会把登录态一起清掉，之后要重新登录 DeepSeek。"
                                + "确实要清就重发：<web do=\"cleardata\" confirm=\"1\"/>；只想清缓存用 <web do=\"clearcache\"/>。");
                    }
                }
                return wrap("web", "do=" + (d.length() == 0 ? "state" : d), Agent.UI.webTool(d, u));
            }
            if (c.name.equals("crew")) {
                android.content.Context cw = Agent.ctx;
                if (cw == null) {
                    return wrap("crew", "error", "还没有界面上下文");
                }
                String d3 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (d3.length() == 0 || d3.equals("list") || d3.equals("show")) {
                    return wrap("crew", "list", com.tyxy.agent.core.Crew.text(cw));
                }
                if (d3.equals("add") || d3.equals("new")) {
                    String ch = attr(c.attrs, "home");
                    if (ch == null || ch.trim().length() == 0) {
                        ch = Site.home(cw);
                    }
                    return wrap("crew", "add", com.tyxy.agent.core.Crew.add(cw, attr(c.attrs, "name"), ch));
                }
                if (d3.equals("del") || d3.equals("remove")) {
                    return wrap("crew", "del", com.tyxy.agent.core.Crew.del(cw, attr(c.attrs, "name")));
                }
                if (d3.equals("role")) {
                    return wrap("crew", "role", com.tyxy.agent.core.Crew.setRole(cw, attr(c.attrs, "name"), attr(c.attrs, "value")));
                }
                if (d3.equals("digest") || d3.equals("sum")) {
                    return wrap("crew", "digest", com.tyxy.agent.core.Crew.digest(cw));
                }
                if (d3.equals("read")) {
                    com.tyxy.agent.core.Crew.M cm = com.tyxy.agent.core.Crew.get(cw, attr(c.attrs, "name"));
                    if (cm == null) {
                        return wrap("crew", "error", "没这个成员：" + attr(c.attrs, "name"));
                    }
                    if (cm.last.length() == 0) {
                        return wrap("crew", "read", "「" + cm.name + "」还没回过话。派活：<crew do=\"say\" name=\"" + cm.name + "\" text=\"…\"/>");
                    }
                    return wrap("crew", "read", "「" + cm.name + "」（" + cm.role + "）上次回话：\n" + cm.last);
                }
                if (d3.equals("status") || d3.equals("now") || d3.equals("状态")) {
                    return wrap("crew", "status", Agent.UI.crewStatusText());
                }
                if (d3.equals("inject") || d3.equals("js") || d3.equals("script")) {
                    return wrap("crew", "inject", com.tyxy.agent.core.Crew.injectText(cw, attr(c.attrs, "name")));
                }
                if (d3.equals("step") || d3.equals("trace") || d3.equals("steps")) {
                    final String nm4 = attr(c.attrs, "name");
                    Agent.UI.runOnUiThread(new Runnable() {
                        public void run() {
                            Agent.UI.crewStepDlg(nm4);
                        }
                    });
                    return wrap("crew", "step", "已打开「" + (nm4.length() == 0 ? "全队" : nm4) + "」的步骤面板");
                }
                if (d3.equals("open") || d3.equals("win")) {
                    final String nm5 = attr(c.attrs, "name");
                    Agent.UI.runOnUiThread(new Runnable() {
                        public void run() {
                            Agent.UI.crewOpenWin(nm5);
                        }
                    });
                    return wrap("crew", "open", "已把「" + nm5 + "」那个窗口打开");
                }
                if (d3.equals("say") || d3.equals("ask")) {
                    boolean all = "1".equals(attr(c.attrs, "all")) || "all".equals(attr(c.attrs, "to"));
                    if (all) {
                        java.util.ArrayList<com.tyxy.agent.core.Crew.M> ls = com.tyxy.agent.core.Crew.list(Agent.UI);
                        String tx = attr(c.attrs, "text");
                        if (tx.length() == 0) {
                            return wrap("crew", "error", "广播要给 text：<crew do=\"say\" all=\"1\" text=\"…\"/>");
                        }
                        Agent.UI.crewBroadcast(tx);
                        return wrap("crew", "say", "广播已排队：" + ls.size() + " 个成员最多并行 2 个，其余排队。\n"
                                + "用 <crew do=\"status\"/> 看进度，全跑完用 <crew do=\"digest\"/> 收汇总。");
                    }

                    String nm = attr(c.attrs, "name");
                    String tx = attr(c.attrs, "text");
                    if (tx.length() == 0) {
                        tx = attr(c.attrs, "t");
                    }
                    if (tx.length() == 0 && c.body != null) {
                        tx = c.body.trim();
                    }
                    if (nm.length() == 0 || tx.length() == 0) {
                        return wrap("crew", "error", "要 name 和 text：<crew do=\"say\" name=\"小A\" text=\"…\"/>");
                    }
                    if (Agent.UI == null) {
                        return wrap("crew", "error", "还没有界面");
                    }
                    Agent.UI.crewSay(nm, tx);
                    return wrap("crew", "say", "已提交给「" + nm + "」：切过去、发出去、等回话（前面还有活就自动排队）。"
                            + "回来后你自己 <crew do=\"read\" name=\"" + nm + "\"/> 读全文，"
                            + "或用 <crew do=\"status\"/> 看谁在干、谁在排。");
                }
                return wrap("crew", "error", "不认识的 do=" + d3);
            }
            if (c.name.equals("art")) {
                if (Agent.UI == null) {
                    return wrap("art", "error", "还没有界面上下文");
                }
                String adr = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (adr.length() == 0) {
                    adr = attr(c.attrs, "method").trim().toLowerCase(java.util.Locale.US);
                }
                if (adr.equals("list") || adr.equals("sites") || adr.equals("站")) {
                    return wrap("art", "list", com.tyxy.agent.core.Art.text());
                }
                String pr = attr(c.attrs, "prompt");
                if (pr.length() == 0) {
                    pr = attr(c.attrs, "text");
                }
                if (pr.length() == 0) {
                    pr = attr(c.attrs, "q");
                }
                if (pr.length() == 0) {
                    return wrap("art", "error", "要给 prompt：<art do=\"gen\" prompt=\"画面描述\" site=\"perchanceai\"/>");
                }
                String sid = attr(c.attrs, "site");
                if (sid.length() == 0) {
                    sid = attr(c.attrs, "id");
                }
                Agent.UI.artGen(sid, pr);
                return wrap("art", "gen", "已经在后台出了：" + pr + "（站：" + com.tyxy.agent.core.Art.byId(sid).name + "）\n"
                        + "出好会把图片地址发到对话里，你接着干别的；想看进度就点开那个站的后台窗口。");
            }
            if (c.name.equals("api")) {
                if (Agent.UI == null) {
                    return wrap("api", "error", "还没有界面上下文");
                }
                String ad = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                android.content.Context ac = Agent.ctx;
                if (ac == null) {
                    return wrap("api", "error", "还没有界面上下文");
                }
                if (ad.equals("stop") || ad.equals("off") || ad.equals("关闭") || ad.equals("关")) {
                    return wrap("api", "off", com.tyxy.agent.core.Api.stop());
                }
                if (ad.equals("status") || ad.equals("state") || ad.equals("状态") || ad.length() == 0) {
                    return wrap("api", com.tyxy.agent.core.Api.running() ? "on" : "off", com.tyxy.agent.core.Api.info(ac));
                }
                if (ad.equals("port")) {
                    int pv = 0;
                    try {
                        pv = Integer.parseInt(attr(c.attrs, "value").trim());
                    } catch (Throwable tp) {
                        pv = 0;
                    }
                    if (pv < 1024 || pv > 65500) {
                        return wrap("api", "error", "端口要给 1024~65500 之间，现在是 " + com.tyxy.agent.core.Api.savedPort(ac) + "。用法：<api do=\"port\" value=\"19050\"/>");
                    }
                    com.tyxy.agent.core.Api.savePort(ac, pv);
                    return wrap("api", "do=port", "端口记成 " + pv + "。下次 <api do=\"start\"/> 用它"
                            + (com.tyxy.agent.core.Api.running() ? "（现在正跑着，得先 stop 再 start 才换）" : ""));
                }
                if (ad.equals("idle") || ad.equals("空闲")) {
                    int iv = 0;
                    try {
                        iv = Integer.parseInt(attr(c.attrs, "value").trim());
                    } catch (Throwable ti) {
                        iv = -1;
                    }
                    if (iv < 0) {
                        return wrap("api", "error", "现在空闲自动关：" + (com.tyxy.agent.core.Api.idleMin(ac) == 0 ? "没开" : com.tyxy.agent.core.Api.idleMin(ac) + " 分钟")
                                + "。要开写成 <api do=\"idle\" value=\"30\"/>，要关 value=\"0\"。");
                    }
                    com.tyxy.agent.core.Api.setIdle(ac, iv);
                    return wrap("api", "do=idle", iv == 0 ? "空闲自动关关掉了" : "空闲 " + iv + " 分钟没请求就自动关服务（省电，也防忘关）");
                }
                if (ad.equals("key")) {
                    String kv = attr(c.attrs, "value").trim();
                    com.tyxy.agent.core.Api.setKey(ac, kv);
                    return wrap("api", "do=key", kv.length() == 0 ? "密码清掉了，现在谁都能连（局域网内）"
                            : "密码设成 " + kv + "，调用方要带 Authorization: Bearer " + kv);
                }
                if (ad.equals("start") || ad.equals("on") || ad.equals("开")) {
                    int sp = 0;
                    try {
                        sp = Integer.parseInt(attr(c.attrs, "port").trim());
                    } catch (Throwable tq) {
                        sp = 0;
                    }
                    return wrap("api", "on", com.tyxy.agent.core.Api.start(ac, sp));
                }
                return wrap("api", "do=" + ad, "能用的 do：start / stop / status / port value=… / key value=…");
            }
            if (c.name.equals("serve")) {
                if (Agent.UI == null) {
                    return wrap("serve", "error", "还没有界面上下文");
                }
                String sd = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
                if (sd.equals("stop") || sd.equals("关闭") || sd.equals("停")) {
                    Lan.stop();
                    return wrap("serve", "stop", "局域网文件服务已经关了（端口释放）。");
                }
                if (sd.equals("status") || sd.equals("状态")) {
                    return wrap("serve", Lan.running() ? "on" : "off", Lan.info());
                }
                int sp = 8848;
                try {
                    String ps = attr(c.attrs, "port");
                    if (ps.length() == 0) {
                        ps = attr(c.attrs, "p");
                    }
                    if (ps.length() > 0) {
                        sp = Integer.parseInt(ps.trim());
                    }
                } catch (Throwable t) {
                }
                if (sp < 1024) {
                    sp = 8848;
                }
                if (sp > 65000) {
                    sp = 8848;
                }
                String dir = attr(c.attrs, "dir");
                if (dir.length() == 0) {
                    dir = attr(c.attrs, "path");
                }
                String r = Lan.start(Agent.UI, sp, dir);
                if (r.startsWith("error")) {
                    return wrap("serve", "error", r.substring(6));
                }
                return wrap("serve", "on", r
                        + "\n\n这个地址给用户念一遍：同一个 Wi-Fi 下电脑浏览器直接打开。"
                        + "\n别再开第二个；不用了 <serve do=\"stop\"/>。");
            }
            if (c.name.equals("clip")) {
                String hc = attr(c.attrs, "hist");
                if (hc.length() == 0) {
                    hc = attr(c.attrs, "history");
                }
                if (hc.length() == 0 && onOff(attr(c.attrs, "list"))) {
                    hc = "20";
                }
                if (hc.length() > 0) {
                    int hn = 20;
                    try {
                        hn = Integer.parseInt(hc.trim());
                    } catch (Throwable t) {
                    }
                    if (hn < 1) {
                        hn = 1;
                    }
                    if (hn > 200) {
                        hn = 200;
                    }
                    Clips.keep(Agent.UI);
                    String lh = Clips.list(Agent.UI, hn);
                    if (lh.length() == 0) {
                        return wrap("clip", "hist 空", "剪贴板还没有记录。我每复制一次东西（clip set、复制对话、复制路径）都会记一条，最多留 60 条。");
                    }
                    return wrap("clip", "hist", lh + "\n\n要拿回某一条：<clip get=\"3\"/>（编号见行首）");
                }
                String gc = attr(c.attrs, "get");
                if (gc.length() == 0) {
                    gc = attr(c.attrs, "item");
                }
                if (gc.length() > 0) {
                    int gi = 0;
                    try {
                        gi = Integer.parseInt(gc.trim());
                    } catch (Throwable t) {
                    }
                    if (gi < 1) {
                        return wrap("clip", "error", "get 要给编号，1 是最新的一条。先 <clip hist=\"20\"/> 看有哪几条。");
                    }
                    String one = Clips.get(Agent.UI, gi);
                    if (one.length() == 0) {
                        return wrap("clip", "error", "没有第 " + gi + " 条，先 <clip hist=\"20\"/> 看看");
                    }
                    if (Agent.UI instanceof MainActivity) {
                        ((MainActivity) Agent.UI).clipSet(one);
                    }
                    return wrap("clip", "get " + gi, "已把第 " + gi + " 条放回剪贴板（" + one.length() + " 字）：\n"
                            + (one.length() > 600 ? one.substring(0, 600) + "…" : one));
                }
            }
            if (c.name.equals("doctor")) {
                if (Agent.UI == null) {
                    return wrap("doctor", "error", "代理还没初始化");
                }
                String fx = attr(c.attrs, "fix");
                if (fx.length() == 0) {
                    fx = attr(c.attrs, "repair");
                }
                String wa = attr(c.attrs, "what").trim().toLowerCase(java.util.Locale.US);
                if (wa.equals("doc") || wa.equals("docs") || wa.equals("manual")) {
                    return wrap("doctor", "what=doc", Doctor.docAudit());
                }
                return wrap("doctor", onOff(fx) ? "ok fix" : "ok", Doctor.run(Agent.UI, fx), 20000, false);
            }
            if (c.name.equals("panel")) {
                if (Agent.UI == null) {
                    return wrap("panel", "error", "代理还没初始化");
                }
                String d = attr(c.attrs, "do");
                if (d.length() == 0) {
                    d = attr(c.attrs, "act");
                }
                String x = attr(c.attrs, "n");
                if ("1".equals(attr(c.attrs, "confirm"))) {
                    x = "1";
                }
                if (x.length() == 0) {
                    x = attr(c.attrs, "h");
                }
                if (x.length() == 0) {
                    x = attr(c.attrs, "what");
                }
                if (x.length() == 0) {
                    x = c.body == null ? "" : c.body.trim();
                }
                if (d.trim().length() == 0 && x.trim().length() > 0) {
                    d = x;
                    x = "";
                }
                String k2 = d.trim().toLowerCase(java.util.Locale.US);
                if (k2.equals("clearall") || k2.equals("purge")) {
                    String cf = attr(c.attrs, "confirm");
                    String pass = "1".equals(cf) ? "1" : (k2.equals("purge") ? x : "");
                    if (!"1".equals(pass)) {
                        return wrap("panel", "need-confirm", Agent.UI.panelTool(d, ""));
                    }
                    return wrap("panel", "do=" + k2, Agent.UI.panelTool(d, "1"));
                }
                return wrap("panel", "do=" + (d.trim().length() == 0 ? "list" : d), Agent.UI.panelTool(d, x));
            }
            if (c.name.equals("setting")) {
                if (Agent.UI == null) {
                    return wrap("setting", "error", "代理还没初始化");
                }
                if ("1".equals(attr(c.attrs, "reset"))) {
                    String[] dk = {"steps", "delay.min", "delay.max", "font", "auto.continue",
                            "keep.alive", "confirm.touch", "confirm.risky", "ball.hide"};
                    String[] dv = {"30", "3000", "7000", "14", "false", "true", "false", "true", "false"};
                    StringBuilder rb = new StringBuilder();
                    for (int di = 0; di < dk.length; di++) {
                        rb.append(Set.apply(Agent.UI, dk[di], dv[di])).append('\n');
                    }
                    return wrap("setting", "reset=1", rb.toString().trim()
                            + "\n（只恢复这几项常用的：步数、两段等待、字号、自动续跑、保活、两个确认、悬浮球。其余按你原来的留着）");
                }
                String key = attr(c.attrs, "key");
                if (key.length() == 0) {
                    key = attr(c.attrs, "k");
                }
                if (key.length() == 0) {
                    key = attr(c.attrs, "name");
                }
                String val = attr(c.attrs, "value");
                boolean hasVal = has(c.attrs, "value");
                if (!hasVal && has(c.attrs, "v")) {
                    val = attr(c.attrs, "v");
                    hasVal = true;
                }
                if (key.length() == 0) {
                    String ks = c.body == null ? "" : c.body.trim();
                    if (ks.indexOf('\n') > 0) {
                        String[] lns = ks.split("\n");
                        StringBuilder rb = new StringBuilder();
                        int okN = 0;
                        for (int li = 0; li < lns.length && li < 30; li++) {
                            String ln = lns[li].trim();
                            if (ln.length() == 0 || ln.startsWith("#")) {
                                continue;
                            }
                            int eq2 = ln.indexOf('=');
                            if (eq2 <= 0) {
                                rb.append("跳过（不是 key=value）：").append(ln).append('\n');
                                continue;
                            }
                            String kk = ln.substring(0, eq2).trim();
                            String vv = ln.substring(eq2 + 1).trim();
                            String rr = Set.apply(Agent.UI, kk, vv);
                            rb.append(rr).append('\n');
                            if (rr.startsWith("已改")) {
                                okN++;
                            }
                        }
                        return wrap("setting", "batch=" + okN, rb.toString().trim()
                                + "\n[一次改多条就这格式：一行一条 key=value]");
                    }
                    if (ks.indexOf('=') > 0) {
                        int eq = ks.indexOf('=');
                        key = ks.substring(0, eq).trim();
                        val = ks.substring(eq + 1).trim();
                    } else if (ks.length() > 0 && ks.indexOf(' ') < 0) {
                        key = ks;
                    }
                }
                if (!hasVal) {
                    return wrap("setting", "key=" + key, Set.one(Agent.UI, key));
                }
                return wrap("setting", "key=" + key, Set.apply(Agent.UI, key, val));
            }
            if (c.name.equals("cfg")) {
                if (Agent.UI == null) {
                    return wrap("cfg", "error", "代理还没初始化");
                }
                String key = attr(c.attrs, "key");
                String val = attr(c.attrs, "value");
                if (key.length() == 0) {
                    key = attr(c.attrs, "k");
                }
                boolean hv = has(c.attrs, "value") || has(c.attrs, "v");
                if (val.length() == 0) {
                    val = attr(c.attrs, "v");
                }
                if (key.length() == 0) {
                    return wrap("cfg", "", Set.all(Agent.UI));
                }
                if (!hv) {
                    return wrap("cfg", key, Set.one(Agent.UI, key));
                }
                return wrap("cfg", key, Set.apply(Agent.UI, key, val));
            }
            if (c.name.equals("quick")) {
                if (Agent.UI == null) {
                    return wrap("quick", "error", "代理还没初始化");
                }
                String add = attr(c.attrs, "add");
                String tx = attr(c.attrs, "text");
                String del = attr(c.attrs, "del");
                if (tx.length() == 0) {
                    tx = c.body == null ? "" : c.body.trim();
                }
                return wrap("quick", "ok", Agent.UI.quickTool(add, tx, del));
            }
            if (c.name.equals("stop")) {
                if (Agent.UI instanceof MainActivity) {
                    ((MainActivity) Agent.UI).histStop = true;
                }
                if (Agent.I == null) {
                    return wrap("stop", "error", "代理还没初始化");
                }
                String why = attr(c.attrs, "why");
                if (why.length() == 0) {
                    why = c.body == null ? "" : c.body.trim();
                }
                Agent.I.stop(why.length() == 0 ? "AI 自己叫停" : why);
                return wrap("stop", "ok", "已停止自动化，后面不会再往网页发东西。要重新开工点「开始代理」。");
            }
            if (c.name.equals("http")) {
                String u = attr(c.attrs, "url");
                String bd = attr(c.attrs, "body");
                if (u.length() == 0) {
                    u = c.body.trim();
                } else if (bd.length() == 0 && c.body != null && c.body.trim().length() > 0) {
                    bd = c.body;
                }
                if (u.length() == 0) {
                    return wrap("http", "error", "要 url=\"站点地址\"，body 放请求体，method 可选 GET/POST/PUT/DELETE；cookie/token 用 token 或 cookie 带上。");
                }
                String m = attr(c.attrs, "method");
                String tp = attr(c.attrs, "type");
                java.util.HashMap<String, String> hd = new java.util.HashMap<String, String>();
                String h1 = attr(c.attrs, "header");
                if (h1.length() > 0) {
                    String[] parts = h1.split(";");
                    for (int i = 0; i < parts.length; i++) {
                        int co = parts[i].indexOf(':');
                        if (co > 0) {
                            hd.put(parts[i].substring(0, co).trim(), parts[i].substring(co + 1).trim());
                        }
                    }
                }
                String tok = attr(c.attrs, "token");
                if (tok.length() > 0) {
                    hd.put("Authorization", tok.startsWith("Bearer ") || tok.startsWith("Basic ") ? tok : "Bearer " + tok);
                }
                String ck = attr(c.attrs, "cookie");
                if (ck.length() > 0 && ck.indexOf('=') > 0) {
                    hd.put("Cookie", ck);
                }
                if ("1".equals(attr(c.attrs, "clear"))) {
                    NetKit.clear();
                    return wrap("http", "clear=1", "cookie 和 token 都清了，下一次请求从头开始。");
                }
                if ("1".equals(attr(c.attrs, "jar")) || "show".equals(ck)) {
                    return wrap("http", "jar", NetKit.jarText());
                }
                String pw = attr(c.attrs, "password");
                if (pw.length() == 0) {
                    pw = attr(c.attrs, "pw");
                }
                if (attr(c.attrs, "login").length() > 0 && pw.length() == 0) {
                    pw = attr(c.attrs, "login");
                }
                String pre = "";
                if (pw.length() > 0 && u.length() > 0) {
                    pre = NetKit.touch(u, pw) + "\n---\n";
                }
                boolean wh = "1".equals(attr(c.attrs, "heads")) || "1".equals(attr(c.attrs, "header"));
                String out = attr(c.attrs, "out");
                String r2;
                if (out.length() > 0) {
                    r2 = Net.httpSave(u == null || u.length() == 0 ? c.body.trim() : u, m, bd, tp, hd, out);
                } else {
                    r2 = Net.http2(u == null || u.length() == 0 ? c.body.trim() : u, m, bd, tp, hd, wh);
                }
                return wrap("http", m + " " + u, pre + r2);
            }
            if (c.name.equals("zip")) {
                String pz = attr(c.attrs, "path");
                if (pz.length() == 0) {
                    pz = c.body.trim();
                }
                boolean zdry = onOff(attr(c.attrs, "dry")) || onOff(attr(c.attrs, "list"));
                return wrap("zip", "path=" + pz + (zdry ? "（只看体积）" : ""),
                        Net.zip(pz, attr(c.attrs, "out"), zdry));
            }
            if (c.name.equals("unzip")) {
                String pz = attr(c.attrs, "path");
                if (pz.length() == 0) {
                    pz = c.body.trim();
                }
                boolean udry = onOff(attr(c.attrs, "dry")) || onOff(attr(c.attrs, "list"));
                boolean usub = onOff(attr(c.attrs, "into")) || onOff(attr(c.attrs, "sub"));
                return wrap("unzip", "path=" + pz + (udry ? "（只看包内）" : (usub ? "（按包名建子目录）" : "")),
                        Net.unzip(pz, attr(c.attrs, "out"), udry, usub));
            }
            if (c.name.equals("shrink")) {
                String ps = attr(c.attrs, "path");
                if (ps.length() == 0) {
                    ps = c.body.trim();
                }
                int w2 = (int) num(attr(c.attrs, "width"), 1280);
                return wrap("shrink", "path=" + ps, Net.shrink(ps, w2, attr(c.attrs, "out")));
            }
            if (c.name.equals("cap")) {
                String pt = attr(c.attrs, "path");
                if (pt.length() == 0) {
                    pt = "/sdcard/tyxy-" + System.currentTimeMillis() + ".jpg";
                }
                int q = (int) num(attr(c.attrs, "q"), 90);
                return wrap("cap", "path=" + pt, Screen.cap(pt, q));
            }
            if (c.name.equals("regen")) {
                if (Agent.I == null) {
                    return wrap("regen", "error", "代理还没初始化");
                }
                return wrap("regen", "", Agent.I.regen());
            }
            if (c.name.equals("bak")) {
                String rp = attr(c.attrs, "restore");
                if (rp.length() == 0) {
                    return wrap("bak", "ok", Bak.list(Agent.UI));
                }
                return wrap("bak", "restore=" + rp, Bak.restore(Agent.UI, rp));
            }
            if (c.name.equals("env")) {
                if (c.body.trim().length() > 0) {
                    Env.refresh(Agent.UI);
                }
                String pv = Env.get(Agent.UI);
                if (pv.length() == 0) {
                    return wrap("env", "empty", "还没探测完。等一两秒，或者带个任意内容再发 <env>x</env> 强制重测。");
                }
                return wrap("env", "ok", pv);
            }
            if (c.name.equals("plan")) {
                String pb = c.body.trim();
                if (pb.length() == 0) {
                    String now = TaskStore.plan(Agent.UI);
                    if (now.length() == 0) {
                        return wrap("plan", "empty", "还没记过计划。第一次动手前先 <plan>1. …\n2. …</plan> 写下来。");
                    }
                    return wrap("plan", "ok", "当前计划：\n" + now);
                }
                TaskStore.savePlan(Agent.UI, pb);
                return wrap("plan", "ok", "计划已存（" + pb.split("\n").length + " 行）。跑偏时我会提醒你，重启也能接着用。");
            }
            if (c.name.equals("mcp")) {
                if (Agent.UI == null) {
                    return wrap("mcp", "error", "代理还没初始化");
                }
                String body = c.body == null ? "" : c.body.trim();
                String ty = attr(c.attrs, "type");
                if (ty.length() == 0) {
                    ty = "tool";
                }
                if (attr(c.attrs, "add").length() > 0 || attr(c.attrs, "new").length() > 0) {
                    ty = "add";
                    if (attr(c.attrs, "name").length() == 0) {
                        String an = attr(c.attrs, "add");
                        if (an.length() == 0) {
                            an = attr(c.attrs, "new");
                        }
                        if (an.length() > 0) {
                            c.attrs = c.attrs + " name=\"" + an.replace("\"", "") + "\"";
                        }
                    }
                }
                if (attr(c.attrs, "del").length() > 0) {
                    ty = "del";
                    if (attr(c.attrs, "name").length() == 0) {
                        c.attrs = c.attrs + " name=\"" + attr(c.attrs, "del").replace("\"", "") + "\"";
                    }
                }
                if (attr(c.attrs, "diag").length() > 0) {
                    ty = "diag";
                }
                String lf = attr(c.attrs, "list");
                if (lf.length() > 0 && !"0".equals(lf) && !"false".equalsIgnoreCase(lf) && !"no".equalsIgnoreCase(lf)) {
                    ty = "list";
                }
                String rf = attr(c.attrs, "refresh");
                if (rf.length() == 0) {
                    rf = attr(c.attrs, "reload");
                }
                if (rf.length() == 0) {
                    rf = attr(c.attrs, "reconnect");
                }
                if (rf.length() > 0) {
                    ty = "refresh";
                }
                String rs = attr(c.attrs, "restart");
                if (rs.length() == 0) {
                    rs = attr(c.attrs, "reboot");
                }
                if (rs.length() > 0) {
                    ty = "restart";
                }
                if (attr(c.attrs, "health").length() > 0 || attr(c.attrs, "probe").length() > 0) {
                    ty = "health";
                }
                if (attr(c.attrs, "cache").length() > 0) {
                    ty = "cache";
                }
                if (attr(c.attrs, "off").length() > 0) {
                    ty = "off";
                }
                if (attr(c.attrs, "on").length() > 0) {
                    ty = "on";
                }
                if (attr(c.attrs, "offlist").length() > 0) {
                    ty = "offlist";
                }
                if (attr(c.attrs, "login").length() > 0 || attr(c.attrs, "signin").length() > 0) {
                    ty = "login";
                }
                if (attr(c.attrs, "pw").length() > 0
                        || (attr(c.attrs, "password").length() > 0 && attr(c.attrs, "add").length() == 0
                        && attr(c.attrs, "new").length() == 0)) {
                    ty = "pw";
                }
                String srv = attr(c.attrs, "server");
                if (srv.length() == 0) {
                    srv = attr(c.attrs, "s");
                }
                String tl = attr(c.attrs, "tool");
                if (tl.length() == 0) {
                    tl = attr(c.attrs, "t");
                }
                String nm = attr(c.attrs, "name");
                String uri = attr(c.attrs, "uri");
                String args = body;
                if (body.length() > 0 && body.charAt(0) == '{' && (srv.length() == 0 || (tl.length() == 0 && nm.length() == 0))) {
                    try {
                        org.json.JSONObject o = new org.json.JSONObject(body);
                        if (srv.length() == 0) {
                            srv = o.optString("server", o.optString("s", ""));
                        }
                        if (tl.length() == 0) {
                            tl = o.optString("tool", o.optString("t", ""));
                        }
                        if (nm.length() == 0) {
                            nm = o.optString("name", "");
                        }
                        if (uri.length() == 0) {
                            uri = o.optString("uri", "");
                        }
                        if (ty.length() == 0 || "tool".equals(ty)) {
                            String t2 = o.optString("type", "");
                            if (t2.length() > 0) {
                                ty = t2;
                            }
                        }
                        org.json.JSONObject ar = o.optJSONObject("args");
                        if (ar == null) {
                            ar = o.optJSONObject("arguments");
                        }
                        args = ar == null ? "{}" : ar.toString();
                    } catch (Throwable t) {
                    }
                }
                if ("tool".equals(ty) && srv.length() == 0) {
                    String dft = "?";
                    try {
                        dft = Agent.UI.getSharedPreferences("cfg", 0).getString("mcpDefault", "");
                    } catch (Throwable t) {
                    }
                    if (dft != null && dft.length() > 0 && !"?".equals(dft)) {
                        srv = dft;
                    }
                }
                if ("tool".equals(ty) && srv.length() == 0 && tl.length() > 0 && nm.length() == 0 && uri.length() == 0) {
                    try {
                        java.util.ArrayList<Mcp.Srv> one = Mcp.load(Agent.UI);
                        if (one != null && one.size() == 1) {
                            srv = one.get(0).n;
                        }
                    } catch (Throwable t) {
                    }
                }
                if ("res".equals(ty) || "resource".equals(ty) || "resources".equals(ty)) {
                    if ((srv.length() == 0 || uri.length() == 0) && (body.length() == 0 || "list".equals(body))) {
                        return wrap("mcp", "list", Mcp.resourceList(Agent.UI));
                    }
                    String u2 = uri.length() > 0 ? uri : body;
                    if (srv.length() == 0 || u2.length() == 0) {
                        return wrap("mcp", "error", "要写 <mcp type=\"res\" server=\"名\" uri=\"...\"/>；什么都别写就是列全部资源。");
                    }
                    return wrap("mcp", "ok", Mcp.resourceRead(Agent.UI, srv, u2));
                }
                if ("prompt".equals(ty) || "prompts".equals(ty)) {
                    if ((srv.length() == 0 || nm.length() == 0) && (body.length() == 0 || "list".equals(body))) {
                        return wrap("mcp", "list", Mcp.promptList(Agent.UI, srv));
                    }
                    if (srv.length() == 0 || nm.length() == 0) {
                        return wrap("mcp", "error", "要写 <mcp type=\"prompt\" server=\"名\" name=\"模板名\">{参数JSON}</mcp>");
                    }
                    return wrap("mcp", "ok", Mcp.promptGet(Agent.UI, srv, nm, args));
                }
                if ("add".equals(ty) || "new".equals(ty)) {
                    String u3 = attr(c.attrs, "url");
                    if (u3.length() == 0) {
                        u3 = uri;
                    }
                    if (u3.length() == 0) {
                        u3 = body;
                    }
                    u3 = u3.trim();
                    if (u3.length() == 0 || u3.indexOf("http") != 0) {
                        return wrap("mcp", "error", "MCP add needs a full URL starting with http. Canonical tag (angle brackets omitted here on purpose): "
                                + "mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"  (in a tag: ‹mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"/›)");
                    }
                    String n3 = srv.length() > 0 ? srv : nm;
                    if (n3.length() == 0) {
                        try {
                            java.net.URL uu = new java.net.URL(u3);
                            n3 = uu.getHost();
                        } catch (Throwable t) {
                            n3 = "mcp" + (System.currentTimeMillis() % 1000);
                        }
                    }
                    String hd3 = attr(c.attrs, "headers");
                    if (hd3.length() == 0) {
                        hd3 = attr(c.attrs, "password");
                    }
                    if (hd3.length() == 0) {
                        hd3 = attr(c.attrs, "token");
                    }
                    if (hd3.length() > 0 && hd3.indexOf(':') < 0) {
                        hd3 = "Authorization: Bearer " + hd3;
                    }
                    Mcp.add(Agent.UI, n3, u3, hd3);
                    Mcp.autoRefresh(Agent.UI);
                    String dl = Mcp.diag(Agent.UI);
                    return wrap("mcp", "add=" + n3, "已保存并尝试连接。\n" + dl + "\n\n要工具清单就 <mcp type=\"tools\" server=\"" + n3 + "\"/>");
                }
                if ("del".equals(ty) || "rm".equals(ty)) {
                    String n4 = srv.length() > 0 ? srv : nm;
                    if (n4.length() == 0) {
                        return wrap("mcp", "error", "MCP del needs a server name: mcp del=\"NAME\"  (as a tag: ‹mcp del=\"NAME\"/›)");
                    }
                    Mcp.del(Agent.UI, n4);
                    return wrap("mcp", "del=" + n4, "删了。现在还剩：\n" + Mcp.listText(Agent.UI));
                }
                if ("diag".equals(ty) || "check".equals(ty)) {
                    return wrap("mcp", "diag", Mcp.diag(Agent.UI));
                }
                if ("refresh".equals(ty)) {
                    String tg = rf;
                    if ("1".equals(tg) || "all".equals(tg) || "*".equals(tg) || "全部".equals(tg)) {
                        tg = "";
                    }
                    if (tg.length() == 0 && (srv.length() > 0)) {
                        tg = srv;
                    }
                    long t0 = System.currentTimeMillis();
                    String out = tg.length() > 0 ? Mcp.refreshOne(Agent.UI, tg) : Mcp.refresh(Agent.UI);
                    return wrap("mcp", "refresh=" + (tg.length() == 0 ? "all" : tg), out
                            + "\n（这次重连花了 " + (System.currentTimeMillis() - t0) + " 毫秒。"
                            + "服务端改了工具、换了地址、或者你重启过它，都用这条重连。）");
                }
                if ("restart".equals(ty)) {
                    String tg = rs;
                    if ("1".equals(tg) || "all".equals(tg) || "*".equals(tg) || "全部".equals(tg)) {
                        tg = "";
                    }
                    if (tg.length() == 0 && srv.length() > 0) {
                        tg = srv;
                    }
                    long t0 = System.currentTimeMillis();
                    StringBuilder b = new StringBuilder();
                    if (tg.length() == 0) {
                        b.append("重启全部：先摘掉缓存，再逐台重连。\n");
                        Mcp.clearCache(Agent.UI);
                        b.append(Mcp.refresh(Agent.UI));
                    } else {
                        b.append("重启「").append(tg).append("」：先摘缓存再握手。\n");
                        Mcp.clearCache(Agent.UI, tg);
                        b.append(Mcp.refreshOne(Agent.UI, tg));
                        b.append("\n").append(Mcp.healthOf(Agent.UI, tg));
                    }
                    b.append("\n（重启花了 ").append(System.currentTimeMillis() - t0).append(" 毫秒。");
                    b.append("服务端换了工具、改了地址、或你手动重启过它，用这条。只是想在原会话里重扫工具表就 <mcp refresh=\"名\"/>，不需要 restart。）");
                    return wrap("mcp", "restart=" + (tg.length() == 0 ? "all" : tg), b.toString());
                }
                if ("health".equals(ty)) {
                    return wrap("mcp", "health", Mcp.health(Agent.UI));
                }
                if ("cache".equals(ty)) {
                    return wrap("mcp", "cache", Mcp.cacheText(Agent.UI));
                }
                if ("offlist".equals(ty)) {
                    return wrap("mcp", "offlist", Mcp.offList(Agent.UI));
                }
                if ("off".equals(ty) || "on".equals(ty)) {
                    String toolName = "off".equals(ty) ? attr(c.attrs, "off") : attr(c.attrs, "on");
                    if (srv.length() == 0) {
                        String have = Mcp.text(Agent.UI);
                        return wrap("mcp", "error", "要写清是哪台服务器的哪个工具：<mcp " + ty
                                + "=\"工具名\" server=\"服务器名\"/>。现有：\n" + have);
                    }
                    boolean isOff = Mcp.off(Agent.UI, srv, toolName);
                    if (("off".equals(ty) && !isOff) || ("on".equals(ty) && isOff)) {
                        Mcp.toggle(Agent.UI, srv, toolName);
                    }
                    boolean now = Mcp.off(Agent.UI, srv, toolName);
                    return wrap("mcp", "ok", srv + "/" + toolName + " 现在" + (now ? "停用（不会出现在清单里）" : "启用")
                            + "。看全部停用项：<mcp offlist=\"1\"/>");
                }
                if ("pw".equals(ty)) {
                    String pwv = attr(c.attrs, "pw");
                    if (pwv.length() == 0) {
                        pwv = attr(c.attrs, "password");
                    }
                    if (srv.length() == 0) {
                        return wrap("mcp", "error", "要写服务器名：<mcp pw=\"新口令\" server=\"服务器名\"/>");
                    }
                    return wrap("mcp", "pw=" + srv, Mcp.setPw(Agent.UI, srv, pwv));
                }
                if ("login".equals(ty) || "signin".equals(ty)) {
                    String lg = attr(c.attrs, "login");
                    if (lg.length() == 0) {
                        lg = attr(c.attrs, "signin");
                    }
                    if (lg.length() == 0) {
                        lg = attr(c.attrs, "l");
                    }
                    if (lg.length() == 0) {
                        lg = body;
                    }
                    if (srv.length() == 0) {
                        return wrap("mcp", "error", "要写服务器名：<mcp login=\"/login?p=口令\" server=\"服务器名\"/>。现有服务器：\n" + Mcp.text(Agent.UI));
                    }
                    return wrap("mcp", "login=" + srv, Mcp.login(Agent.UI, srv, lg));
                }
                if ("list".equals(ty) || "tools".equals(ty)) {
                    return wrap("mcp", "list", Mcp.listText(Agent.UI, "full".equals(attr(c.attrs, "list"))), 12000, false);
                }
                if ((srv.length() == 0 || tl.length() == 0) && (body.equals("list") || body.equals("tools") || body.equals("?"))) {
                    return wrap("mcp", "list", Mcp.listText(Agent.UI));
                }
                if ("tool".equals(ty) && srv.length() == 0 && tl.length() == 0 && nm.length() == 0
                        && uri.length() == 0 && body.length() == 0 && c.attrs.trim().length() == 0) {
                    return wrap("mcp", "list", Mcp.listText(Agent.UI) + "\n（你什么都没写，所以我把清单给你了）");
                }
                if (srv.length() == 0 || tl.length() == 0) {
                    String have = Mcp.text(Agent.UI);
                    if (have.length() == 0) {
                        return wrap("mcp", "error", "No MCP server is connected yet. Add one first: "
                                + "mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"  (tag: ‹mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"/›), "
                                + "then mcp list=\"1\". Do not retry the failed call before a server exists.");
                    }
                    return wrap("mcp", "error", "Calling an MCP tool needs BOTH server and tool. Canonical: "
                            + "mcp server=\"NAME\" tool=\"TOOL\" with a JSON body {..args..}  (tag: ‹mcp server=\"NAME\" tool=\"TOOL\"›{..args..}‹/mcp›). "
                            + "To see exact names: mcp list=\"1\". Connected:\n" + have);
                }
                String r3 = Mcp.call(Agent.UI, srv, tl, args);
                String lo = r3.toLowerCase(java.util.Locale.US);
                if (r3.startsWith("error") && (r3.contains("没有叫") || lo.contains("not found")
                        || lo.contains("unknown tool") || lo.contains("no such tool"))) {
                    r3 = r3 + "\n[提示] 这个名字不在清单里。用 <mcp list=\"1\"/> 看准确名字照抄，别猜；"
                            + "参数不确定就先带 {} 调一次，它会告诉你缺哪个。";
                }
                return wrap("mcp", r3.startsWith("error") ? "error" : "ok", r3);
            }
            if (c.name.equals("dismiss")) {
                if (Agent.I == null) {
                    return wrap("dismiss", "error", "代理还没初始化");
                }
                return wrap("dismiss", "", Agent.I.dismiss());
            }
            if (c.name.equals("ask")) {
                Run.set(Run.WAIT);
                if (Agent.UI == null) {
                    return wrap("ask", "error", "没有界面，问不了");
                }
                if (Agent.UI != null) {
                    Agent.UI.appendLog("ask 原始 attrs=" + c.attrs + " body=" + (c.body == null ? "" : c.body.trim()));
                }
                String q = attr(c.attrs, "q");
                if (q.length() == 0) q = attr(c.attrs, "text");
                if (q.length() == 0) q = attr(c.attrs, "question");
                if (q.length() == 0) q = attr(c.attrs, "title");
                if (q.length() == 0) q = attr(c.attrs, "ask");
                if (q.length() == 0) q = attr(c.attrs, "body");
                if (q.length() == 0) q = attr(c.attrs, "prompt");
                if (q.length() == 0) q = attr(c.attrs, "message");
                if (q.length() == 0) q = attr(c.attrs, "content");
                if (q.length() == 0) q = attr(c.attrs, "desc");
                if (q.length() == 0) q = attr(c.attrs, "ask_q");
                if (q.length() == 0) q = attr(c.attrs, "question_text");
                if (q.length() == 0) q = attr(c.attrs, "label");
                if (q.length() == 0) q = attr(c.attrs, "subject");
                String op = attr(c.attrs, "opts");
                if (op.length() == 0) op = attr(c.attrs, "options");
                if (op.length() == 0) op = attr(c.attrs, "choose");
                if (op.length() == 0) op = attr(c.attrs, "choices");
                if (op.length() == 0) op = attr(c.attrs, "items");
                if (op.length() == 0) op = attr(c.attrs, "answers");
                if (op.length() == 0) op = attr(c.attrs, "answer");
                if (op.length() == 0) op = attr(c.attrs, "buttons");
                if (op.length() == 0) op = attr(c.attrs, "prompts");
                if (op.length() == 0) op = attr(c.attrs, "menu");
                if (op.length() == 0) op = attr(c.attrs, "actions");
                String bodyText = c.body == null ? "" : c.body.trim();
                java.util.ArrayList<String> keep = parseOptions(op);
                if (keep.size() == 0) {
                    if (bodyText.length() > 0) {
                        int nl = bodyText.indexOf('\n');
                        if (nl > 0) {
                            if (q.length() == 0) {
                                q = bodyText.substring(0, nl).trim();
                            }
                            keep = parseOptions(bodyText.substring(nl + 1));
                        } else {
                            keep = parseOptions(bodyText);
                        }
                    }
                }
                if (q.length() == 0) {
                    q = firstAttr(c.attrs);
                }
                if (q.length() == 0) {
                    return wrap("ask", "error", "没写要问什么");
                }
                String ans;
                ans = Agent.UI.askDialog(q, keep.toArray(new String[0]));
                if (ans == null || ans.trim().length() == 0) {
                    return wrap("ask", "skipped", "用户没回答（跳过、取消或超时）。别重复问同一个问题：用最保守、可撤销的做法继续；如果实在没法继续，就停下来直接告诉用户你在等什么。");
                }
                return wrap("ask", "", "用户回答：" + ans);
            }
            if (c.name.equals("loc")) {
                if (Agent.UI == null) {
                    return wrap("loc", "error", "界面还没准备好");
                }
                return wrap("loc", "", Sys.loc(Agent.UI));
            }
            if (c.name.equals("cron")) {
                if (Agent.UI == null) {
                    return wrap("cron", "error", "没有界面");
                }
                String dl = attr(c.attrs, "del");
                if (dl.length() > 0) {
                    return wrap("cron", "del=" + dl, Cron.del(Agent.UI, dl));
                }
                String lv = attr(c.attrs, "list");
                String md = attr(c.attrs, "mode");
                if (lv.length() > 0 || "list".equals(md) || "list".equals(c.body.trim())
                        || (c.attrs.trim().length() == 0 && c.body.trim().length() == 0)) {
                    return wrap("cron", "list", Cron.list(Agent.UI));
                }
                String tm = attr(c.attrs, "time");
                if (tm.length() == 0) {
                    tm = attr(c.attrs, "at");
                }
                if (tm.length() == 0) {
                    tm = c.body.trim();
                }
                String tx = attr(c.attrs, "text");
                if (tx.length() == 0) {
                    tx = attr(c.attrs, "say");
                }
                if (tx.length() == 0) {
                    tx = c.body.trim();
                }
                String ev = attr(c.attrs, "every");
                String once = attr(c.attrs, "once");
                boolean daily = !("once".equals(ev) || "1".equals(ev) || "1".equals(once) || "true".equals(once));
                String nv = attr(c.attrs, "notify");
                boolean onlyNotify = "1".equals(nv) || "true".equals(nv) || "only".equals(nv);
                int evMin = Cron.everyOf(ev);
                if (evMin > 0) {
                    if (tx.length() == 0 || tx.equals(tm)) {
                        return wrap("cron", "error", "间隔模式也要 text=\"到点发给 AI 的话\"");
                    }
                    return wrap("cron", "every=" + evMin + "m", Cron.addEvery(Agent.UI, evMin, tx, onlyNotify));
                }
                if (tx.equals(tm)) {
                    return wrap("cron", "error", "要写清楚时间：time=\"08:30\" 和 text=\"内容\"，或者 every=\"30m\"");
                }
                return wrap("cron", "time=" + tm, Cron.add(Agent.UI, tm, daily, tx, onlyNotify));
            }
            if (c.name.equals("copy")) {
                if (Agent.UI == null) {
                    return wrap("copy", "error", "没有界面");
                }
                String what = attr(c.attrs, "what");
                if (what.length() == 0) {
                    what = c.body.trim();
                }
                if (what.length() == 0) {
                    what = "last";
                }
                String txt = "all".equals(what) || "chat".equals(what) ? Agent.UI.chatText() : Agent.UI.lastAiText;
                if (txt == null || txt.trim().length() == 0) {
                    return wrap("copy", "what=" + what, "error: 没有可复制的内容");
                }
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager)
                            Agent.UI.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("tyxy", txt));
                    return wrap("copy", "what=" + what, "已复制 " + txt.length() + " 字到剪贴板");
                } catch (Throwable t) {
                    return wrap("copy", "error", "剪贴板不给用：" + t);
                }
            }
            if (c.name.equals("settings")) {
                String w = attr(c.attrs, "name");
                if (w.length() == 0) {
                    w = attr(c.attrs, "page");
                }
                if (w.length() == 0) {
                    w = c.body.trim();
                }
                return wrap("settings", "name=" + w, Sys.settingsPage(w));
            }
            if (c.name.equals("torch")) {
                String onv = attr(c.attrs, "on");
                if (onv.length() == 0) {
                    onv = attr(c.attrs, "state");
                }
                boolean on = !("0".equals(onv) || "off".equalsIgnoreCase(onv) || "false".equalsIgnoreCase(onv)
                        || "\u5173".equals(onv) || c.body.trim().equals("0") || c.body.trim().equalsIgnoreCase("off"));
                return wrap("torch", on ? "on" : "off", Sys.torch(on));
            }
            if (c.name.equals("notify")) {
                String tt = attr(c.attrs, "title");
                String tx = attr(c.attrs, "text");
                if (tx.length() == 0) {
                    tx = c.body.trim();
                }
                if (tt.length() == 0 && tx.length() == 0) {
                    return wrap("notify", "error", "要 title 或正文");
                }
                return wrap("notify", "title=" + tt, Sys.notify(tt, tx));
            }
            if (c.name.equals("alarm")) {
                int hh = (int) num(attr(c.attrs, "hour"), -1);
                int mm = (int) num(attr(c.attrs, "min"), 0);
                String lb = attr(c.attrs, "label");
                if (lb.length() == 0) {
                    lb = c.body.trim();
                }
                return wrap("alarm", hh + ":" + mm, Sys.alarm(hh, mm, lb));
            }
            if (c.name.equals("rm")) {
                String pt = attr(c.attrs, "path");
                if (pt.length() == 0) {
                    pt = c.body.trim();
                }
                if ("1".equals(attr(c.attrs, "dir"))) {
                    return wrap("rm", "dir=" + pt, Fs.rmdir(pt, "1".equals(attr(c.attrs, "force"))));
                }
                return wrap("rm", "path=" + pt, Fs.rm(pt, "1".equals(attr(c.attrs, "force"))));
            }
            if (c.name.equals("rmdir")) {
                String pt = attr(c.attrs, "path");
                if (pt.length() == 0) {
                    pt = c.body.trim();
                }
                return wrap("rmdir", "path=" + pt, Fs.rmdir(pt));
            }
            if (c.name.equals("mkdir")) {
                String pt = attr(c.attrs, "path");
                if (pt.length() == 0) {
                    pt = c.body.trim();
                }
                return wrap("mkdir", "path=" + pt, Fs.mkdir(pt));
            }
            if (c.name.equals("cp")) {
                return wrap("cp", attr(c.attrs, "from") + " → " + attr(c.attrs, "to"),
                        Fs.cp(attr(c.attrs, "from"), attr(c.attrs, "to")));
            }
            if (c.name.equals("mv")) {
                return wrap("mv", attr(c.attrs, "from") + " → " + attr(c.attrs, "to"),
                        Fs.mv(attr(c.attrs, "from"), attr(c.attrs, "to")));
            }
            if (c.name.equals("grep")) {
                String pt = attr(c.attrs, "path");
                String kw = attr(c.attrs, "pattern");
                if (kw.length() == 0) {
                    kw = attr(c.attrs, "q");
                }
                int mx2 = (int) num(attr(c.attrs, "max"), 40);
                return wrap("grep", pt + " /" + kw + "/", Fs.grep(pt, kw, mx2));
            }
            if (c.name.equals("replace")) {
                String pt = attr(c.attrs, "path");
                String fd = attr(c.attrs, "find");
                String rp = attr(c.attrs, "repl");
                int mx3 = (int) num(attr(c.attrs, "max"), 50);
                return wrap("replace", pt + " " + fd + " → " + rp, Fs.replace(pt, fd, rp, mx3));
            }
            if (c.name.equals("wait")) {
                long ms = num(attr(c.attrs, "ms"), 1000);
                if (ms > 60000) {
                    ms = 60000;
                }
                Thread.sleep(ms);
                return wrap(c.name, "ms=" + ms, "等完了");
            }
        } catch (Throwable t) {
            return wrap(c.name, "error", "工具执行抛异常：" + t);
        }
        return wrap(c.name, "error", "不认识这个工具");
    }

    private static java.util.Map<String, String> attrMap(String attrs) {
        java.util.Map<String, String> m = new java.util.HashMap<String, String>();
        Matcher mm = ARGKV.matcher(attrs == null ? "" : attrs);
        while (mm.find()) {
            String k = mm.group(1);
            String v = mm.group(2) != null ? mm.group(2) : (mm.group(3) != null ? mm.group(3) : "");
            m.put(k == null ? "" : k.toLowerCase(java.util.Locale.US), v);
        }
        return m;
    }

    private static String webappRun(Call c) {
        if (Agent.UI == null) {
            return wrap("webapp", "error", "代理还没初始化");
        }
        android.content.Context ctx = Agent.UI;
        com.tyxy.agent.core.WebPack.Opts o = new com.tyxy.agent.core.WebPack.Opts();
        o.sourceDir = attr(c.attrs, "dir");
        o.webUrl = attr(c.attrs, "url");
        o.label = attr(c.attrs, "name");
        o.pkg = attr(c.attrs, "pkg");
        o.vn = attr(c.attrs, "vn");
        o.entry = attr(c.attrs, "entry");
        o.icon = attr(c.attrs, "icon");
        o.outName = attr(c.attrs, "out");
        o.ksPath = attr(c.attrs, "ks");
        o.ksPass = attr(c.attrs, "kspass");
        o.ksAlias = attr(c.attrs, "ksalias");
        o.splashPath = attr(c.attrs, "splash");
        o.bgPath = attr(c.attrs, "bg");
        o.bgmPath = attr(c.attrs, "bgm");
        o.showTitle = !"off".equals(attr(c.attrs, "title"));
        o.saveData = !"off".equals(attr(c.attrs, "data"));
        o.dlAllowed = !"off".equals(attr(c.attrs, "dl"));
        o.urlBar = !"off".equals(attr(c.attrs, "urlbar"));
        o.lockHost = "on".equals(attr(c.attrs, "lock"));
        String vcs = attr(c.attrs, "vc");
        if (vcs.length() > 0) {
            try {
                o.vc = Integer.parseInt(vcs.trim());
            } catch (Throwable ignore) {
                o.vc = 1;
            }
        }
        if (o.sourceDir.length() == 0 && o.webUrl.length() == 0) {
            return wrap("webapp", "error", "缺少 dir=本地网页目录 或 url=远程网址，二选一");
        }
        try {
            String path = com.tyxy.agent.core.WebPack.pack(ctx, o);
            return wrap("webapp", "ok", "打包完成：" + path + "\n" + Files.verifyArtifact(path)
                    + "\n可在文件管理器或打包面板里安装。");
        } catch (Throwable t) {
            return wrap("webapp", "error", t.getMessage() == null ? String.valueOf(t) : t.getMessage());
        }
    }

    private static String extRun(Call c) {
        if (Agent.UI == null) {
            return wrap("ext", "error", "代理还没初始化");
        }
        android.content.Context ctx = Agent.UI;
        String d = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
        if (d.length() == 0) {
            d = "call";
        }
        if (d.equals("list")) {
            StringBuilder b = new StringBuilder();
            java.util.List<com.tyxy.agent.core.Ext.Item> l = com.tyxy.agent.core.Ext.list(ctx);
            b.append("自定义扩展 · ").append(l.size()).append(" 个");
            for (com.tyxy.agent.core.Ext.Item it : l) {
                b.append("\n· [").append(it.kind).append("/").append(it.target).append("] ")
                        .append(it.name).append(it.enabled ? "" : "（停用）")
                        .append(" · ").append(it.id);
                if (it.desc.length() > 0) {
                    b.append("\n  ").append(it.desc);
                }
            }
            if (l.size() == 0) {
                b.append("\n还没有自定义扩展。加一个：<ext do=\"add\" kind=\"tool\" target=\"shell\" name=\"名字\" desc=\"说明\">命令</ext>");
            }
            return wrap("ext", "list", b.toString());
        }
        if (d.equals("get")) {
            com.tyxy.agent.core.Ext.Item it = com.tyxy.agent.core.Ext.get(ctx, attr(c.attrs, "name"));
            if (it == null) {
                it = com.tyxy.agent.core.Ext.get(ctx, attr(c.attrs, "id"));
            }
            if (it == null) {
                return wrap("ext", "error", "没找到这个扩展");
            }
            return wrap("ext", it.name,
                    "id=" + it.id + "\nkind=" + it.kind + "\ntarget=" + it.target + "\nhost=" + it.host
                            + "\nenabled=" + it.enabled + "\n说明：" + it.desc + "\n配置：" + it.cfg.toString());
        }
        if (d.equals("add") || d.equals("new")) {
            String kind = attr(c.attrs, "kind");
            if (kind.length() == 0) {
                kind = com.tyxy.agent.core.Ext.KIND_TOOL;
            }
            String target = attr(c.attrs, "target");
            if (target.length() == 0) {
                target = "tool".equals(kind) ? "shell" : "global";
            }
            String name = attr(c.attrs, "name");
            if (name.length() == 0) {
                return wrap("ext", "error", "要给扩展起个 name，例如 <ext do=\"add\" kind=\"tool\" target=\"shell\" name=\"备份\"/>");
            }
            String desc = attr(c.attrs, "desc");
            String host = attr(c.attrs, "host");
            org.json.JSONObject cfg = new org.json.JSONObject();
            String body = c.body == null ? "" : c.body.trim();
            try {
                if ("http".equals(target)) {
                    String u = attr(c.attrs, "url");
                    if (u.length() > 0) {
                        cfg.put("url", u);
                    }
                    String m = attr(c.attrs, "method");
                    cfg.put("method", m.length() > 0 ? m : "GET");
                    cfg.put("body", body);
                    String t = attr(c.attrs, "type");
                    cfg.put("type", t.length() > 0 ? t : "application/json");
                } else if ("js".equals(target) || com.tyxy.agent.core.Ext.KIND_JS.equals(kind)) {
                    cfg.put("code", body);
                } else {
                    cfg.put("cmd", body);
                }
            } catch (Throwable je) {
            }
            com.tyxy.agent.core.Ext.Item it = com.tyxy.agent.core.Ext.add(ctx, name, desc, kind, target, host, cfg);
            return wrap("ext", "add", "已加自定义扩展 " + it.id + "（" + it.name + "，" + it.kind + "/" + it.target + "）；调用：<ext name=\"" + it.name + "\"/>");
        }
        if (d.equals("del") || d.equals("remove")) {
            String id = attr(c.attrs, "id");
            if (id.length() == 0) {
                id = attr(c.attrs, "name");
            }
            com.tyxy.agent.core.Ext.remove(ctx, id);
            return wrap("ext", "del", "已删 " + id);
        }
        if (d.equals("enable") || d.equals("disable")) {
            String id = attr(c.attrs, "id");
            if (id.length() == 0) {
                id = attr(c.attrs, "name");
            }
            com.tyxy.agent.core.Ext.setEnabled(ctx, id, d.equals("enable"));
            return wrap("ext", d, (d.equals("enable") ? "已启用 " : "已停用 ") + id);
        }
        String tn = attr(c.attrs, "name");
        com.tyxy.agent.core.Ext.Item it = com.tyxy.agent.core.Ext.toolByName(ctx, tn);
        if (it == null) {
            return wrap("ext", "error", "没有启用的自定义工具「" + tn + "」；<ext do=\"list\"/> 看现有，没启用先 enable");
        }
        return wrap("ext", it.name, com.tyxy.agent.core.Ext.runTool(ctx, it, c.body, attrMap(c.attrs)));
    }

    static String clean(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("</result>", "<\\/result>").replace("<result", "&lt;result");
    }

    static String foldRepeats(String s) {
        if (s == null || s.length() < 400) {
            return s;
        }
        String[] ls = s.split("\n", -1);
        if (ls.length < 12) {
            return s;
        }
        StringBuilder b = new StringBuilder(s.length());
        int i = 0;
        int saved = 0;
        int blanks = 0;
        while (i < ls.length) {
            if (ls[i].trim().length() == 0) {
                blanks++;
                if (blanks <= 1) {
                    b.append('\n');
                }
                i++;
                continue;
            }
            blanks = 0;
            int j = i + 1;
            while (j < ls.length && ls[j].equals(ls[i]) && j - i < 5000) {
                j++;
            }
            int c = j - i;
            if (c >= 4) {
                b.append(ls[i]).append("   [同 ").append(c).append(" 行]\n");
                saved += c - 1;
            } else {
                for (int k = i; k < j; k++) {
                    b.append(ls[k]).append('\n');
                }
            }
            i = j;
        }
        String r = b.toString();
        if (r.length() >= s.length() * 0.95) {
            return s;
        }
        return r + "[重复行已合并 " + saved + " 行]";
    }

    public static int batchNo;
    public static int batchTotal;

    static String wrap(String tool, String meta, String out) {
        return wrap(tool, meta, out, RESULT_MAX, true);
    }

    static String wrapBig(String tool, String meta, String out) {
        return wrap(tool, meta, out, 20000, false);
    }

    static String spillFold(String out, int cap) {
        if (out == null) {
            out = "";
        }
        if (out.length() <= cap) {
            return out;
        }
        int total = out.length();
        String path = spill(out);
        int head = cap * 5 / 10;
        int tail = cap * 3 / 10;
        return out.substring(0, head) + "\n……\n" + out.substring(total - tail)
                + "\n[结果过长，共 " + total + " 字符]"
                + (path.length() > 0 ? ("，全文已存到 " + path + "，需要就 <read path=\"" + path + "\"/>") : "，已截断");
    }

    static String wrap(String tool, String meta, String out, int cap, boolean fold) {
        if (out == null) {
            out = "";
        }
        if (fold) {
            out = foldRepeats(out);
        }
        out = spillFold(out, cap);
        StringBuilder b = new StringBuilder();
        b.append("<result tool=\"").append(tool).append('"');
        if (batchTotal > 1 && batchNo > 0) {
            b.append(" n=\"").append(batchNo).append('/').append(batchTotal).append('"');
        }
        if (meta != null && meta.length() > 0) {
            b.append(" meta=\"").append(meta.replace("\"", "'")).append('"');
        }
        b.append(">\n").append(clean(out)).append("\n</result>");
        return b.toString();
    }

    static String spill(String out) {
        try {
            if (Agent.UI == null) {
                return "";
            }
            java.io.File d = new java.io.File(Agent.UI.getFilesDir(), "out");
            if (!d.exists()) {
                d.mkdirs();
            }
            java.io.File[] old = d.listFiles();
            if (old != null) {
                for (int i = 0; i < old.length; i++) {
                    if (old.length > 40 && System.currentTimeMillis() - old[i].lastModified() > 600000L) {
                        old[i].delete();
                    }
                }
            }
            java.io.File f = new java.io.File(d, "out-" + System.currentTimeMillis() + ".txt");
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(f);
                fo.write(out.getBytes("UTF-8"));
            } finally {
                if (fo != null) {
                    try { fo.close(); } catch (Throwable t2) { }
                }
            }
            return f.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        }
    }

    static String histDo(Call c, String hd) {
        android.content.Context cx = Agent.UI;
        if (cx == null) {
            return wrap("history", "error", "还没有界面上下文");
        }
        String key = cx instanceof MainActivity ? ((MainActivity) cx).chatKey() : "";
        int lastN = 0;
        try {
            String ln0 = attr(c.attrs, "last");
            if (ln0.length() == 0) {
                ln0 = attr(c.attrs, "lastn");
            }
            if (ln0.length() > 0) {
                lastN = Integer.parseInt(ln0.trim());
            }
        } catch (Throwable t) {
        }
        if (lastN < 0) {
            lastN = 0;
        }
        if (hd.equals("backup")) {
            String bk = attr(c.attrs, "key");
            if (bk.length() == 0) {
                bk = attr(c.attrs, "k");
            }
            String json = ChatIO.toJson(cx, bk.length() > 0 ? bk : null, lastN);
            if (json.length() == 0) {
                return wrap("history", "error", "本机没有可备份的记录");
            }
            String nm = "蜥蜴AI-备份-" + (lastN > 0 ? "末" + lastN + "-" : "")
                    + com.tyxy.agent.core.Clock.tag() + ".json";
            java.io.File d = ChatIO.dataDir(cx);
            String path = new java.io.File(d, nm).getAbsolutePath();
            String w = Files.write(path, json, false);
            return wrap("history", "backup " + ChatIO.countAll(cx) + " 条" + (lastN > 0 ? "（每个对话只留末 " + lastN + " 条）" : ""),
                    "备份已写到 " + path + "\n写盘结果：" + w
                    + "\n这个目录是「蜥蜴AI数据」，文件管理器里直接能看到，能拷到电脑。要导回来用 <history do=\"import\" path=\"…\"/>。");
        }
        if (hd.equals("md")) {
            int mmax = 20000;
            try {
                String mx = attr(c.attrs, "max");
                if (mx.length() > 0) {
                    mmax = Integer.parseInt(mx.trim());
                }
            } catch (Throwable t) {
            }
            if (mmax < 1000) {
                mmax = 1000;
            }
            if (mmax > 2000000) {
                mmax = 2000000;
            }
            String mk = attr(c.attrs, "key");
            if (mk.length() == 0) {
                mk = attr(c.attrs, "k");
            }
            String md = ChatIO.toMd(cx, mk.length() > 0 ? mk : null, mmax, lastN);
            String saveMd = attr(c.attrs, "save");
            if ("1".equals(saveMd) || "true".equals(saveMd)) {
                String nm2 = "蜥蜴AI-存档-" + (lastN > 0 ? "末" + lastN + "-" : "") + Export.stamp() + ".md";
                java.io.File f2 = new java.io.File(ChatIO.dataDir(cx), nm2);
                String w2 = Files.write(f2.getAbsolutePath(), md, false);
                return wrap("history", "md 已存", md.length() == 0 ? "本机没有记录"
                        : ("导到 " + f2.getAbsolutePath() + "（" + md.length() + " 字，写盘：" + w2 + "）。路径在这个目录：蜥蜴AI数据。"));
            }
            String ch = attr(c.attrs, "chain");
            if ("1".equals(ch) || "true".equals(ch)) {
                String c2 = Export.chainMd(cx, 200);
                if (c2.length() > 0) {
                    md = md + "\n---\n\n" + c2;
                }
            }
            return wrap("history", "md " + md.length() + " 字", md.length() == 0 ? "本机没有记录" : md);
        }
        if (hd.equals("chain")) {
            int lim = 500;
            try {
                String ln = attr(c.attrs, "n");
                if (ln != null && ln.length() > 0) {
                    lim = Integer.parseInt(ln.trim());
                }
            } catch (Throwable t) {
            }
            if (lim < 1) {
                lim = 1;
            }
            if (lim > 5000) {
                lim = 5000;
            }
            String md = Export.chainMd(cx, lim);
            if (md.trim().length() == 0) {
                return wrap("history", "chain", "还没有命令记录。跑几步再说。");
            }
            String save = attr(c.attrs, "save");
            if ("1".equals(save) || "true".equals(save)) {
                String nm = "蜥蜴AI-命令链-" + Export.stamp() + ".md";
                String path = Export.save(cx, nm, md, true);
                return wrap("history", "chain 已存", path.length() == 0
                        ? "写文件失败，检查存储权限" : ("命令链已写到 " + path + "（" + md.length() + " 字），把路径告诉用户。"));
            }
            return wrap("history", "chain " + Export.count(cx) + " 条", md);
        }
        if (hd.equals("mix")) {
            int lim = 120;
            try {
                String ln = attr(c.attrs, "n");
                if (ln.length() > 0) {
                    lim = Integer.parseInt(ln.trim());
                }
            } catch (Throwable t) {
            }
            if (lim < 2) {
                lim = 2;
            }
            if (lim > 600) {
                lim = 600;
            }
            java.util.ArrayList<String[]> ms = ChatIO.mix(cx, lim);
            if (ms.isEmpty()) {
                return wrap("history", "error", "本机还没有任何站点的记录");
            }
            StringBuilder sb = new StringBuilder();
            String lastK = "";
            for (int i = 0; i < ms.size(); i++) {
                String[] one = ms.get(i);
                String k0 = one.length > 3 ? one[3] : "";
                if (!k0.equals(lastK)) {
                    lastK = k0;
                    sb.append("【").append(ChatIO.label(k0)).append("】\n");
                }
                String who0 = "我".equals(one[0]) ? "我" : ("系统".equals(one[0]) ? "系统" : "AI");
                sb.append(who0).append("：").append(one[2].trim()).append("\n");
            }
            return wrap("history", "mix " + ms.size() + " 条（跨站点按时间）", sb.toString().trim()
                    + "\n\n要把这些发给现在这个站点接着干：<history do=\"relay\" scope=\"all\" n=\"40\"/>（只填进输入框），加 send=\"1\" 直接发。");
        }
        if (hd.equals("relay")) {
            if (!(cx instanceof MainActivity)) {
                return wrap("history", "error", "还没有界面上下文");
            }
            final MainActivity m = (MainActivity) cx;
            int lim = 40;
            try {
                String ln = attr(c.attrs, "n");
                if (ln.length() > 0) {
                    lim = Integer.parseInt(ln.trim());
                }
            } catch (Throwable t) {
            }
            if (lim < 2) {
                lim = 2;
            }
            if (lim > 400) {
                lim = 400;
            }
            String scope = attr(c.attrs, "scope").trim().toLowerCase(java.util.Locale.US);
            boolean allS = "all".equals(scope) || "1".equals(attr(c.attrs, "all"));
            java.util.ArrayList<String[]> ms = allS ? ChatIO.mix(cx, lim) : ChatIO.msgs(cx, m.chatKey());
            if (ms.isEmpty()) {
                return wrap("history", "error", "这段还没记录，没东西可接力");
            }
            int max = m.inputCap();
            try {
                String mx = attr(c.attrs, "max");
                if (mx.length() > 0) {
                    max = Integer.parseInt(mx.trim());
                }
            } catch (Throwable t) {
            }
            if (max < 500) {
                max = 500;
            }
            if (max > 20000) {
                max = 20000;
            }
            String text = m.relayText(ms, max);
            String send = attr(c.attrs, "send").trim();
            if ("1".equals(send) || "true".equals(send)) {
                boolean ok = m.pushOne(text, 60000);
                if (ok) {
                    m.sendingUser = false;
                    m.awaitingAt = System.currentTimeMillis();
                }
                return wrap("history", ok ? "relay 已发" : "relay 没发出去",
                        ok ? ("已把 " + ms.size() + " 条、共 " + text.length() + " 字的接手上下文发到网页，等它接着做。")
                                : "没发出去：先 <site do=\"diag\"/> 看这一站，或点「修复网页」再试。");
            }
            String r = Agent.I == null ? "网页还没起来" : Agent.I.webType(text);
            return wrap("history", "relay 填字 " + text.length() + " 字",
                    r + (r.indexOf("已经打到") >= 0 ? "。要立刻发就再调一次加 send=\"1\"，或让用户在软件里点发送。" : ""));
        }
        if (hd.equals("stat")) {
            return wrap("history", "stat " + ChatIO.countAll(cx) + " 条", ChatIO.statText(cx)
                    + "\n\n要看某一对话的原文：<history do=\"md\" key=\"1\" last=\"50\"/>");
        }
        if (hd.equals("del")) {
            String dk = attr(c.attrs, "key");
            if (dk.length() == 0) {
                dk = attr(c.attrs, "k");
            }
            if (dk.length() == 0) {
                return wrap("history", "error", "要删哪个对话？先 <history do=\"stat\"/> 看 key，再 <history do=\"del\" key=\"1\" confirm=\"1\"/>。没写 key 我不删任何东西。");
            }
            if (!"1".equals(attr(c.attrs, "confirm"))) {
                return wrap("history", "error", "删存档不可恢复。确实要删：<history do=\"del\" key=\"" + dk + "\" confirm=\"1\"/>；"
                        + "怕丢就先 <history do=\"backup\"/> 备份一份再删。");
            }
            int rr = ChatIO.del(cx, dk);
            if (rr == 1) {
                return wrap("history", "del ok", "对话 " + dk + " 的存档已删掉（网页那边不受影响，只是本机这份没了）。");
            }
            if (rr == -2) {
                return wrap("history", "error", "文件删不掉，检查存储权限");
            }
            return wrap("history", "error", "没找到对话 " + dk + " 的存档，先 <history do=\"stat\"/> 看看有哪些");
        }
        if (hd.equals("copy")) {
            String all = attr(c.attrs, "all");
            String md = ChatIO.toMd(cx, "1".equals(all) ? null : key, 0, lastN);
            if (md.trim().length() == 0) {
                return wrap("history", "copy", "没有可复制的记录");
            }
            if (cx instanceof MainActivity) {
                ((MainActivity) cx).clipSet(md);
            }
            return wrap("history", "copy " + md.length() + " 字", "已复制到剪贴板（" + md.length() + " 字）");
        }
        if (hd.equals("push")) {
            if (!(cx instanceof MainActivity)) {
                return wrap("history", "error", "要在主界面里才能发到网页");
            }
            int n = 2000;
            String per = attr(c.attrs, "per");
            try {
                if (per.length() > 0) {
                    n = Integer.parseInt(per.trim());
                }
            } catch (Throwable t) {
            }
            if (n < 600) {
                n = 600;
            }
            if (n > 6000) {
                n = 6000;
            }
            boolean all = "1".equals(attr(c.attrs, "all")) || "true".equals(attr(c.attrs, "all"));
            String pk = attr(c.attrs, "key").trim();
            if (pk.length() == 0) {
                pk = attr(c.attrs, "from").trim();
            }
            String target = all ? null : (pk.length() > 0 ? pk : key);
            ((MainActivity) cx).pushGo(target, lastN, n);
            return wrap("history", "push per=" + n + (all ? " 全部" : " " + (pk.length() > 0 ? pk : "当前")),
                    "已经在后台按 " + n + " 字一段往网页里发" + (lastN > 0 ? "（每个对话只取最后 " + lastN + " 条）" : "")
                            + "，进度写在对话里。发完之前别同时让它做别的事，会抢同一个输入框。");
        }
        if (hd.equals("import")) {
            String path = attr(c.attrs, "path").trim();
            String body = path.length() == 0 ? "" : Files.read(path, 0, 8000000);
            int n = ChatIO.importJson(cx, body, null, lastN);
            if (n < 0) {
                return wrap("history", "error", "读不出这份备份，或它不是本软件的备份格式");
            }
            return wrap("history", "import " + n + " 条", "已导入 " + n + " 条（重复的跳过），只写在本机存档里");
        }
        return wrap("history", "error", "不认识 " + hd + "，可用：backup / md / chain / copy / push / import");
    }

    public static String find(String kw) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        StringBuilder sb = new StringBuilder();
        int hit = 0;
        for (int i = 0; i < NAMES.length; i++) {
            Call c = new Call();
            c.name = NAMES[i];
            c.attrs = "";
            c.body = "";
            String d = "";
            try {
                d = describe(c);
            } catch (Throwable t) {
                d = "";
            }
            if (d == null) {
                d = "";
            }
            if (k.length() > 0 && NAMES[i].indexOf(k) < 0 && d.toLowerCase(java.util.Locale.US).indexOf(k) < 0) {
                continue;
            }
            hit++;
            sb.append(k.length() == 0 ? NAMES[i] : ("<" + NAMES[i] + ">  " + d)).append('\n');
        }
        if (hit == 0) {
            return "没有叫「" + kw + "」的工具，换个词（比如 截图 / 文件 / 网页 / 算 / 时间）";
        }
        return "共 " + hit + " 个：\n" + sb;
    }

    static String staleNote(String path) {
        try {
            java.io.File f = new java.io.File(path);
            if (!f.exists() || f.length() == 0) {
                return "";
            }
            long mins = (System.currentTimeMillis() - f.lastModified()) / 60000L;
            if (mins < 8) {
                return "";
            }
            String ago = mins < 60 ? (mins + " 分钟") : (mins < 1440 ? (mins / 60 + " 小时") : (mins / 1440 + " 天"));
            return "\n[这份文件 " + ago + "没变过（" + f.length() + " 字节）。如果它是刚跑的命令写出来的，那就是没写成，"
                    + "现在看到的是旧内容；要新结果就重跑命令，或先 rm 掉再写]";
        } catch (Throwable t) {
            return "";
        }
    }

    static java.util.List<String> sinkPaths(String body) {
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (body == null || body.length() == 0) {
            return out;
        }
        String[] marks = {" --output=", " --output ", " -o ", " >> ", " > "};
        for (int i = 0; i < marks.length; i++) {
            int at = 0;
            while (true) {
                int p0 = body.indexOf(marks[i], at);
                if (p0 < 0) {
                    break;
                }
                at = p0 + marks[i].length();
                String rest = body.substring(at);
                String tok = "";
                if (rest.startsWith("\"") || rest.startsWith("'")) {
                    char quote = rest.charAt(0);
                    int e = rest.indexOf(quote, 1);
                    if (e > 0) {
                        tok = rest.substring(1, e);
                    }
                } else {
                    int e = 0;
                    while (e < rest.length()) {
                        char ch = rest.charAt(e);
                        if (ch == ' ' || ch == ';' || ch == '\n' || ch == '|' || ch == '&' || ch == ')') {
                            break;
                        }
                        e++;
                    }
                    tok = rest.substring(0, e);
                }
                tok = tok.trim();
                if (tok.length() > 1 && (tok.startsWith("/") || tok.startsWith("~/"))
                        && !tok.equals("/dev/null") && tok.indexOf('*') < 0 && tok.indexOf('$') < 0
                        && !out.contains(tok)) {
                    out.add(tok);
                }
                if (out.size() >= 4) {
                    return out;
                }
            }
        }
        return out;
    }

    static String sinkSnapshot(java.util.List<String> paths) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < paths.size(); i++) {
            try {
                java.io.File f = new java.io.File(paths.get(i));
                if (f.exists()) {
                    sb.append(f.length()).append(':').append(f.lastModified());
                } else {
                    sb.append("none");
                }
            } catch (Throwable t) {
                sb.append("?");
            }
            sb.append('|');
        }
        return sb.toString();
    }

    static String sinkCheck(java.util.List<String> paths, String before, int code) {
        if (paths.size() == 0 || before == null || before.length() == 0) {
            return "";
        }
        String after = sinkSnapshot(paths);
        if (before.equals(after)) {
            StringBuilder sb = new StringBuilder();
            sb.append("\n[警告] 这条命令要写的文件没有变化：");
            for (int i = 0; i < paths.size(); i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(paths.get(i));
            }
            sb.append("。说明这次没写进去（命令没真跑成，或路径没权限），"
                    + "你现在去读它只会读到上一次留下的旧内容——别把旧内容当成本次结果。"
                    + "要么先 <exec>rm -f 那个文件</exec> 再重跑，要么直接用 <http>/<mcp> 在应用内拿返回，不落文件。");
            if (code < 0) {
                sb.append("（本次退出码 ").append(code).append("，本身就没成功）");
            }
            return sb.toString();
        }
        return "";
    }

    public static String describe(Call c) {
        if (c.name.equals("resend")) {
            return "补发上一次没发出去的那段文字（发送失败会自动留着，成功才清）";
        }
        if (c.name.equals("replay")) {
            String dn0 = attr(c.attrs, "do").trim();
            String nn0 = attr(c.attrs, "n").trim();
            return "重放上一条 AI 消息里的命令（上次中断没跑完的直接补跑）：不写 do 先列清单，do=\"run\" n=\"all\" 全跑，n=\"2\" 只跑第 2 条"
                    + (dn0.length() > 0 ? "；本次 do=" + dn0 : "") + (nn0.length() > 0 ? " n=" + nn0 : "");
        }
        if (c.name.equals("run")) {
            return "剧本：一次跑多步脚本（sh/page/web/site/open/say/log/set/wait/if-elif-else-end/repeat/call/stop），正文一行一条，page 用 ;; 隔参数，变量 $out/$ok/$step/$i";
        }
        if (c.name.equals("wf")) {
            return "工作流：把剧本存起来反复用并定时，do=save/run/list/show/del/cron";
        }
        if (c.name.equals("clip")) {
            if (attr(c.attrs, "hist").length() > 0 || attr(c.attrs, "history").length() > 0
                    || onOff(attr(c.attrs, "list"))) {
                return "看剪贴板历史（最近复制过什么）";
            }
            if (attr(c.attrs, "get").length() > 0 || attr(c.attrs, "item").length() > 0) {
                return "把剪贴板历史里的某一条放回去";
            }
            return "写剪贴板";
        }
        if (c.name.equals("art")) {
            String d4 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d4.equals("list") || d4.equals("sites") || d4.equals("站")) {
                return "能做图的站清单";
            }
            return "让作图站出图：" + attr(c.attrs, "prompt") + "（自动开后台窗口，出好把图片地址发到对话里）";
        }
        if (c.name.equals("script")) {
            String d4 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d4.equals("list") || d4.length() == 0) {
                return "列脚本池：每个池的对话/浏览脚本行数、绑了几个站";
            }
            if (d4.equals("read")) {
                return "读池里的脚本：part=agent/webcore，start/len 分页";
            }
            if (d4.equals("write") || d4.equals("append")) {
                return (d4.equals("write") ? "覆盖写" : "追加") + "池里的脚本：id、part=agent/webcore，正文在标签里";
            }
            if (d4.equals("bind")) {
                return "把站点绑到指定脚本集（host 缺省当前站，id 留空回基础）";
            }
            if (d4.equals("bindall")) {
                return "把这个脚本集一键挂到它配置里写的全部适用站点（缺站点会自动加）";
            }
            if (d4.equals("unbind")) {
                return "卸下这一站挂的脚本集，回到基础脚本";
            }
            if (d4.equals("update")) {
                return "按脚本集配置里的更新链接下载新版本，比对不一致就覆盖";
            }
            if (d4.equals("updateall")) {
                return "逐个检查全部脚本集，有更新链接的全部更新一遍";
            }
            if (d4.equals("meta")) {
                return "登记/修改脚本集元信息：name/desc/version/author/upurl/sites";
            }
            if (d4.equals("new")) {
                return "新建脚本集，内容从基础脚本复制起步";
            }
            if (d4.equals("del") || d4.equals("remove")) {
                return "删脚本集；绑它的站点自动回基础脚本，基础集不能删";
            }
            if (d4.equals("clone") || d4.equals("copy")) {
                return "把已有集整集复制成一份自建副本，name 给副本名";
            }
            if (d4.equals("delmany") || d4.equals("rmany")) {
                return "批量删除：ids=\"集1,集2\"，只读基础/专用集自动跳过";
            }
            if (d4.equals("bindmany") || d4.equals("mountmany")) {
                return "批量挂载：ids=\"集1,集2\"，每个集挂到它配置的全部适用站";
            }
            if (d4.equals("copypart") || d4.equals("pastepart")) {
                return "片段跨集复制：id=源集，ids=目标集，part=agent/webcore，file=片段名";
            }
            return "脚本集管理（站点档案和注入脚本分开存，一个站绑一个集，集内多个脚本文件 + config.json）";
        }
        if (c.name.equals("webapp")) {
            return "把本地 HTML 工程目录或远程网址打包成可安装 APK：dir=本地目录 或 url=远程网址(二选一)，name=应用名，pkg=包名(形如 com.example.app)，vc=版本码(整数)，vn=版本名，entry=首页(本地包默认 index.html)，icon=图标路径，out=产物文件名，title/data/dl=off 可关标题栏/持久化/下载，urlbar=off 关地址栏，lock=on 锁定域名不跳转；splash=启动图(png)，bg=背景图(png)或背景页(html)，bgm=背景音乐(mp3)；ks=自有签名库路径，kspass=库密码，ksalias=别名(缺省取首个密钥)。未提供签名库时运行时生成自签密钥。";
        }
        if (c.name.equals("ext")) {
            String d5 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d5.equals("list")) {
                return "列自定义扩展（工具/注入脚本）";
            }
            if (d5.equals("add") || d5.equals("new")) {
                return "加自定义扩展：kind=tool|js，target=shell|http|js|global|host，name/desc/host，正文按 target 存";
            }
            if (d5.equals("del") || d5.equals("remove")) {
                return "删自定义扩展";
            }
            if (d5.equals("enable") || d5.equals("disable")) {
                return "启用/停用自定义扩展";
            }
            return "调用自定义工具：<ext name=\"工具名\"/>，配置好的命令/接口/脚本在注册表统一执行";
        }
        if (c.name.equals("crew")) {
            String d3 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d3.length() == 0 || d3.equals("list")) {
                return "编队概览：几个成员、各自角色、上次回了什么";
            }
            if (d3.equals("add")) {
                return "加成员：" + attr(c.attrs, "name") + " → " + attr(c.attrs, "home");
            }
            if (d3.equals("del") || d3.equals("remove")) {
                return "删成员：" + attr(c.attrs, "name");
            }
            if (d3.equals("role")) {
                return "改角色：" + attr(c.attrs, "name") + " = " + attr(c.attrs, "value");
            }
            if (d3.equals("say") || d3.equals("ask")) {
                return "派活给 " + attr(c.attrs, "name") + "：" + attr(c.attrs, "text");
            }
            if (d3.equals("read")) {
                return "读 " + attr(c.attrs, "name") + " 上次的回话全文";
            }
            if (d3.equals("digest") || d3.equals("sum")) {
                return "汇总全队：每人角色、派了什么、回了什么";
            }
            if (d3.equals("inject") || d3.equals("js") || d3.equals("script")) {
                return "看 " + attr(c.attrs, "name") + " 成员当前网页注入的脚本快照，有问题可直接改";
            }
            return "编队：多个站点的 AI 一起干活，主脑汇总；成员各占独立窗口并行，主脑可查看成员注入情况并协助修正";
        }
        if (c.name.equals("api")) {
            String d2 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d2.equals("start") || d2.equals("on")) {
                return "把这一站的网页 AI 变成 OpenAI 兼容的本地接口（局域网里别的 Agent 能直接调）";
            }
            if (d2.equals("stop") || d2.equals("off")) {
                return "关掉本地 API 服务";
            }
            if (d2.equals("port")) {
                return "改 API 端口，value=端口号";
            }
            if (d2.equals("key")) {
                return "设访问密码，value=密码；留空就是不设密码";
            }
            return "本地 API 的状态、地址、请求计数";
        }
        if (c.name.equals("serve")) {
            String d1 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d1.equals("stop") || d1.equals("关闭") || d1.equals("停")) {
                return "关掉局域网文件服务";
            }
            if (d1.equals("status") || d1.equals("状态")) {
                return "局域网文件服务现在的地址和状态";
            }
            return "开一个局域网文件柜（手机当服务器，电脑浏览器直接下载）";
        }
        if (c.name.equals("doctor")) {
            return "全链路体检";
        }
        if (c.name.equals("panel")) {
            String d0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d0.equals("stopgen") || d0.equals("halt") || d0.equals("停止生成")) {
                return "让网页立刻停止生成（不是停我自己）";
            }
            if (d0.length() == 0) {
                return "面板能做的事";
            }
            if (d0.equals("clear")) {
                return "清对话显示";
            }
            if (d0.equals("clearall")) {
                return "清显示与存档";
            }
            if (d0.equals("selftest")) {
                return "逻辑自检";
            }
            if (d0.equals("events")) {
                return "读事件流";
            }
            if (d0.equals("pack")) {
                return "导出诊断包";
            }
            if (d0.equals("clean")) {
                return "看存储占用";
            }
            if (d0.equals("purge")) {
                return "清理旧文件";
            }
            if (d0.equals("crash")) {
                return "读崩溃记录";
            }
            if (d0.equals("repair")) {
                return "修复网页发送";
            }
            if (d0.equals("sendcheck")) {
                return "发送体检";
            }
            if (d0.equals("chats")) {
                return "列网页对话";
            }
            if (d0.equals("switch")) {
                return "切网页对话";
            }
            if (d0.equals("open")) {
                return "打开面板给用户：" + attr(c.attrs, "what");
            }
            if (d0.equals("watch")) {
                return "看门狗状态";
            }
            return "面板：" + d0;
        }
        if (c.name.equals("box")) {
            String b0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (b0.equals("new")) {
                return "新建独立空间：cookie、缓存、表单、本地存储全清空，设备指纹换成另一台机器的样子，然后重开默认站并读额度";
            }
            if (b0.equals("switch") || b0.equals("use")) {
                return "切到某个独立空间，恢复那个空间的登录凭据和指纹";
            }
            if (b0.equals("del") || b0.equals("rm")) {
                return "删掉一个独立空间及其存档凭据";
            }
            if (b0.equals("persona") || b0.equals("who")) {
                return "看当前空间的整套机器身份：机型、Android 版、Chrome 版、屏幕、dpr、核数、内存、GPU、画布/WebGL/音频种子、UA，以及注入了哪些字段";
            }
            if (b0.equals("test") || b0.equals("quota")) {
                return "读当前空间的额度，并判断次数是记在本机还是按 IP 算的";
            }
            return "列出现有独立空间：名称、当前所在、创建时间、设备指纹";
        }
        if (c.name.equals("msg")) {
            String d0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d0.equals("count")) {
                return "数屏幕上现在有多少条 AI 回复（只算屏幕，不含存档）";
            }
            if (d0.equals("copy")) {
                return "把最近 n 条 AI 回复拼起来复制到剪贴板";
            }
            if (d0.equals("quote")) {
                return "把最近 n 条 AI 回复作为引用塞进输入框，接着追问";
            }
            if (d0.equals("memo")) {
                return "把最近 n 条 AI 回复存进长期记忆，下一轮自动带上";
            }
            return "读屏幕上最近的 AI 回复：list/count/copy/quote/memo，n=取最近几条（默认 4）";
        }
        if (c.name.equals("site")) {
            String d0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d0.equals("probe") || d0.equals("audit") || d0.equals("check") || d0.length() == 0) {
                return "探当前站点结构并记进台账：输入框（带盒子）、发送键、可输入区/按钮数量、登录迹象、结论，以及本机真收到过回复没有";
            }
            if (d0.equals("feats")) {
                return "扫这一页全部功能入口（附件、语音、插件、分组、生图、深度研究等）";
            }
            if (d0.equals("tap") || d0.equals("click")) {
                return "按名字点某个功能，找不到会自动展开它的下拉再点";
            }
            if (d0.equals("toggle") || d0.equals("switch")) {
                return "点某个开关，返回点前点后状态";
            }
            if (d0.equals("login")) {
                return "打开这站的首页让用户登录";
            }
            if (d0.equals("list")) {
                return "站点台账：每站体检等级 + 时间 + 真收到过回复没有 + 学到的入口 + 记住的对话";
            }
            if (d0.equals("open")) {
                return "切到某个站点";
            }
            if (d0.equals("fix") || d0.equals("auto")) {
                return "这一站一键校准：自动把输入框、发送键、回复区认下来并记住（换回来还在）。站点结构变了、或刚换新站，先跑它";
            }
            if (d0.equals("forget")) {
                return "忘掉这一站学过的回复位置（读错回复、读到侧栏时用），下一次按通用规则重找";
            }
            if (d0.equals("diag") || d0.equals("doctor")) {
                return "这一站的读取诊断：输入框、页面判定、是否生成中、回复选择器命中情况、整页兜底与差集各读到多少字、页面最长三块。读不到回复时先跑这个";
            }
            if (d0.equals("note") || d0.equals("health")) {
                return "看这一站上次自动体检的结论（通 / 没挂上脚本 / 没就绪 + 原因 + 时间），clear=\"1\" 清掉";
            }
            if (d0.equals("best")) {
                return "按台账挑一个最能用的站并切过去（优先本机真收到过回复、其次免费直连、再次体检通过）；key=\"0\" 只给建议不切";
            }
            if (d0.equals("favmany") || d0.equals("favaddmany")) {
                return "批量收藏常用站：ids=\"站名1,站名2\"，已收藏的不重复加";
            }
            if (d0.equals("delfavmany") || d0.equals("unfavmany")) {
                return "批量移出常用站：ids=\"站名1,站名2\"";
            }
            if (d0.equals("keys")) {
                return "按站点列本机存档";
            }
            return "站点适配";
        }
        if (c.name.equals("page")) {
            String d0 = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (d0.length() == 0 || d0.equals("info") || d0.equals("state")) {
                return "AI 浏览器当前状态（地址、标题、滚动位置、canvas 尺寸、输入框数、全局对象个数）";
            }
            if (d0.equals("keys") || d0.equals("globals")) {
                return "列出这一页 window 上的自定义全局对象（数字/字符串给值，对象给键数）——查游戏/应用状态挂在哪";
            }
            if (d0.equals("scan") || d0.equals("values")) {
                return "扫这一页能拿到的数值：" + (attr(c.attrs, "x").length() > 0 ? attr(c.attrs, "x") : "全 window") + "，深度 " + attr(c.attrs, "n");
            }
            if (d0.equals("open") || d0.equals("nav") || d0.equals("go")) {
                return "在 AI 浏览器打开网址（和对话站点并存，互不影响）：" + attr(c.attrs, "url");
            }
            if (d0.equals("js") || d0.equals("eval") || d0.equals("run")) {
                return "在浏览页执行脚本，最后自己 return";
            }
            if (d0.equals("each") || d0.equals("list")) {
                return "遍历页面元素：" + attr(c.attrs, "sel") + " 最多 " + attr(c.attrs, "max") + " 条";
            }
            if (d0.equals("pick")) {
                return "取第 " + attr(c.attrs, "n") + " 个 " + attr(c.attrs, "sel") + " 的 " + attr(c.attrs, "at");
            }
            if (d0.equals("enter") || d0.equals("enterchat")) {
                return "入口下钻：停在这一站的落地页（比如某站的介绍页只有一个「免费开始对话」）时，自动点进去并等输入框出现";
            }
            if (d0.equals("site")) {
                return "读这一站登记在案的适配档案：单条建议字数、附件上限、新会话 URL 规则，以及页面上实际生效的那份";
            }
            if (d0.equals("deliverprobe")) {
                return "读上一次发送的现场：用户气泡数、会话标识、是否限流/未登录/验证、是否在生成、输入框剩几个字";
            }
            if (d0.equals("probechat")) {
                return "读当前页结构：输入框类型/上限/字数、可见按钮、文件框数、附件块数、回复块数、地址";
            }
            if (d0.equals("recover") || d0.equals("heal")) {
                return "页面乱了/发到一半跑偏：关弹层、清附件、清输入框，不行就回原对话，再不行刷新原对话";
            }
            if (d0.equals("anchor")) {
                return "看/设原对话地址（recover 就靠它回来）";
            }
            if (d0.equals("pre") || d0.equals("precheck")) {
                return "发送前预检：框里多少字、挂了几个附件、额度剩几条、是否在生成、发送键可不可点、有没有限流/登录拦截，最后给一句「现在能不能发」";
            }
            if (d0.equals("thr") || d0.equals("threads") || d0.equals("mem")) {
                return "线程与内存：活着多少线程、都是什么名字、堆用了多少/上限多少";
            }
            if (d0.equals("tasks") || d0.equals("jobs")) {
                return "后台任务清单：哪些后台任务在跑、登记过哪些任务名";
            }
            if (d0.equals("audit")) {
                return "站点档案审计：每一站有没有专用档案、确认窗口多长、本机成功发过几次、哪些还没实测过";
            }
            if (d0.equals("gc") || d0.equals("tidy")) {
                return "清理：删掉过期的临时截图、回收一次内存，并给出前后对比";
            }
            if (d0.equals("check") || d0.equals("health")) {
                return "这一站体检：档案、会话地址、成败统计，再加技术面（地址/输入框/发送键/生成中/气泡/额度）和一句能不用用的结论";
            }
            if (d0.equals("quota")) {
                return "读这一页的免费额度提示（比如「今日还剩 N 条」），没有就直说没有";
            }
            if (d0.equals("sess") || d0.equals("session")) {
                return "看会话地址：当前是不是会话页、上次记住的随机会话地址、最近用过哪几个（像 gpt.me 的 #xxx、nokeep 的 /chat/xxx 这种随机地址就靠它记住）";
            }
            if (d0.equals("resume") || d0.equals("lastsess")) {
                return "回到上次那个对话：用记下来的随机会话地址直达，回不来就自动改成开新会话";
            }
            if (d0.equals("newsess") || d0.equals("newchat")) {
                return "开一个新的空对话：先点这一站登记的「新对话」按钮，点不着就回站点首页，并把新地址记下来";
            }
            if (d0.equals("attachstate") || d0.equals("attachoff")) {
                return "看这一站附件通道状态（连续失败几次、是否已降级成纯分片）";
            }
            if (d0.equals("attachreset")) {
                return "清掉这一站的附件失败计数，恢复先试附件";
            }
            if (d0.equals("attachtest")) {
                return "上传通道一键自检：自动开附件入口、传一个测试 txt、回报每步结果";
            }
            if (d0.equals("file") || d0.equals("upload") || d0.equals("attach")) {
                return "上传文件到这一页：" + attr(c.attrs, "path");
            }
            if (d0.equals("jsfile")) {
                return "执行 js 文件：" + attr(c.attrs, "path");
            }
            if (d0.equals("jssave")) {
                return "存脚本：" + attr(c.attrs, "name");
            }
            if (d0.equals("limit")) {
                return "看输入框有没有硬上限、现在多少字";
            }
            if (d0.equals("lock")) {
                return "锁定值：" + attr(c.attrs, "js");
            }
            if (d0.equals("chk") || d0.equals("diff")) {
                return "比对已锁定的值有没有变";
            }
            if (d0.equals("unlock")) {
                return "清空全部锁定值";
            }
            if (d0.equals("wait")) {
                return "等 " + attr(c.attrs, "js") + " " + attr(c.attrs, "op") + " " + attr(c.attrs, "val") + "（最多 " + attr(c.attrs, "sec") + " 秒）";
            }
            if (d0.equals("read") || d0.equals("text")) {
                return "读浏览页正文";
            }
            if (d0.equals("trans")) {
                return "读浏览页正文供翻译（6000 字），翻完用 overlay 贴回页面";
            }
            if (d0.equals("overlay") || d0.equals("float")) {
                return "在浏览页盖一个浮层显示译文/结论";
            }
            if (d0.equals("clearov")) {
                return "关掉浏览页上的浮层";
            }
            if (d0.equals("click")) {
                return "点浏览页里的东西（按文字或坐标）";
            }
            if (d0.equals("type") || d0.equals("fill")) {
                return "往浏览页输入框填字";
            }
            if (d0.equals("send") || d0.equals("submit")) {
                return "提交浏览页的表单";
            }
            if (d0.equals("links")) {
                return "列浏览页可点链接";
            }
            if (d0.equals("find")) {
                return "浏览页内查找并跳过去";
            }
            if (d0.equals("html")) {
                return "取浏览页某块 HTML";
            }
            if (d0.equals("scroll")) {
                return "滚动浏览页";
            }
            if (d0.equals("show")) {
                return "显示浏览页";
            }
            if (d0.equals("hide") || d0.equals("close")) {
                return "收起浏览页（页面留在后台）";
            }
            if (d0.equals("free")) {
                return "释放浏览页内容内存";
            }
            if (d0.equals("back") || d0.equals("forward") || d0.equals("reload")) {
                return "浏览页后退 / 前进 / 重载";
            }
            if (d0.equals("diag")) {
                return "浏览页全项诊断（脚本/正文/入口/输入框/内存）";
            }
            if (d0.equals("ua")) {
                return "浏览页切手机版 / 电脑版";
            }
            if (d0.equals("clean")) {
                return "浏览页阅读模式（正文盖在页面上）";
            }
            if (d0.equals("his")) {
                return "浏览页最近开过的地址";
            }
            if (d0.equals("save")) {
                return "浏览页正文存成 txt";
            }
            if (d0.equals("tabs")) {
                return "列浏览页的所有窗口（第几个、在哪个网址）";
            }
            if (d0.equals("new")) {
                return "开一个新窗口并加载网址（用户说另开一个时才用）";
            }
            if (d0.equals("tab")) {
                return "切到第几个窗口（a 是序号，从 1 开始）";
            }
            if (d0.equals("closetab")) {
                return "关掉某个窗口（a 是序号，不写就关当前）";
            }
            if (d0.equals("feat") || d0.equals("feats") || d0.equals("funcs")) {
                return "这一站有哪些功能按钮（深度思考 / 联网搜索 / 快速回答 / 专家模式 / 生图 / 模型选择…），带开或关，页面没找到的也会列出来";
            }
            if (d0.equals("tap") || d0.equals("feattap")) {
                return "替你按页面上的某个功能开关：name 写功能名，如 深度思考、联网搜索（同义词自动试）";
            }
            if (d0.equals("junk") || d0.equals("blockers")) {
                return "清掉页面里的残留浮层、锁滚动、被吃掉的点击，回执里会写清点了哪几个词";
            }
            if (d0.equals("blocklist")) {
                return "只看不清：列出这一页有哪些挡路的浮层按钮（Cookie 条、引导、贴纸面板、广告）。发不出去先查这个";
            }
            if (d0.equals("rescue") || d0.equals("firstaid")) {
                return "一键急救：清浮层 → 看输入框 → 重挂脚本 → 必要时重载页面，几步连做并给回执。用户说发不出去先调这个";
            }
            if (d0.equals("bookmark") || d0.equals("book") || d0.equals("fav")) {
                return "收藏夹：name=list 列书签 / add 收藏当前页 / del 删 / rename 改名 / group 移分组；body 传网址，val 传新名或分组";
            }
            if (d0.equals("pref") || d0.equals("setting") || d0.equals("外观")) {
                return "外观与隐私：无参汇总状态；name=night/image/c3/ad，body=on/off；name=zoom 循环字号档位";
            }
            if (d0.equals("engine") || d0.equals("search")) {
                return "查看或切换搜索引擎（bing/baidu/ddg/sogou），body 传引擎名或 key";
            }
            if (d0.equals("home")) {
                return "查看或设置主页地址，body 传网址";
            }
            if (d0.equals("readaloud") || d0.equals("speak")) {
                return "朗读本页正文（TTS，最多 4000 字）";
            }
            if (d0.equals("silent") || d0.equals("stopread")) {
                return "停止朗读";
            }
            if (d0.equals("media") || d0.equals("video")) {
                return "扫描本页视频 / 音频可下载地址（blob/data 地址不抓）";
            }
            if (d0.equals("downloads") || d0.equals("dls")) {
                return "列出本机下载记录：标题、完成/失败状态、来源地址";
            }
            return "AI 浏览器操作";
        }
        if (c.name.equals("web")) {
            String d0 = attr(c.attrs, "do");
            if (d0.length() == 0) {
                return "看网页当前状态";
            }
            if (d0.equals("reload")) {
                return "重载对话页";
            }
            if (d0.equals("clearcache")) {
                return "清网页缓存（不动登录）";
            }
            if (d0.equals("cleardata")) {
                return "清网页全部数据（会退登录）";
            }
            if (d0.equals("nav")) {
                return "打开网页：" + attr(c.attrs, "url");
            }
            return "网页操作：" + d0;
        }
        if (c.name.equals("setting")) {
            if ("1".equals(attr(c.attrs, "reset"))) {
                return "恢复常用默认值";
            }
            String k2 = attr(c.attrs, "key");
            if (k2.length() == 0) {
                k2 = attr(c.attrs, "k");
            }
            if (k2.length() == 0) {
                return "列出本软件所有可改的配置";
            }
            if (!has(c.attrs, "value") && !has(c.attrs, "v")) {
                return "看配置 " + k2;
            }
            return "改配置 " + k2 + " = " + attr(c.attrs, "value");
        }
        if (c.name.equals("manual")) {
            if ("short".equals(attr(c.attrs, "part"))) {
                return "取回启动时用的简短说明";
            }
            return "取回完整说明书全文";
        }
        if (c.name.equals("rate")) {
            return "看发送节奏、今日与本小时用量、还剩多少";
        }
        if (c.name.equals("draft")) {
            if (has(c.attrs, "clear")) {
                return "清空网页输入框里残留的字";
            }
            return "看网页输入框里有没有上次没发出去的残字";
        }
        if (c.name.equals("flow")) {
            String d = attr(c.attrs, "do");
            if ("list".equals(d)) {
                return "列出存过的流";
            }
            String r = attr(c.attrs, "run");
            if (r != null) {
                return "跑存好的流：" + r;
            }
            return "按脚本一次跑多个工具";
        }
        if (c.name.equals("battery")) {
            return "看电量与是否在充电";
        }
        if (c.name.equals("net")) {
            return "看现在有没有网、WiFi 还是流量";
        }
        if (c.name.equals("task")) {
            return "看当前任务的目标、步数、预算、失败次数、耗时";
        }
        if (c.name.equals("ctx")) {
            return "看本轮上下文预算用了多少字";
        }
        if (c.name.equals("hitmem")) {
            return "点过的元素记录（成/败次数，含上次走通的招式与总成功率）；bad=\"2\" 只看反复点不动的那些";
        }
        if (c.name.equals("findtext")) {
            return "只找不点：按文字或描述定位元素，回坐标与是否在屏内；index=\"3\" 按元素表编号定位";
        }
        if (c.name.equals("log")) {
            return "读本机运行日志：" + attr(c.attrs, "n") + " 行";
        }
        if (c.name.equals("fails")) {
            if ("1".equals(attr(c.attrs, "clear"))) {
                return "清空兜住的异常记录";
            }
            String only = attr(c.attrs, "only").trim();
            int max = num(attr(c.attrs, "n"), 0);
            return "看兜住的异常（按来源分类，含最近一次原因）"
                    + (only.length() > 0 ? "，只看来源 " + only : "")
                    + (max > 0 ? "，最多 " + max + " 类" : "");
        }
        if (c.name.equals("history")) {
            String hd = attr(c.attrs, "do");
            if (hd.length() > 0) {
                return "历史记录：" + hd;
            }
            String hq = attr(c.attrs, "q");
            if (hq.length() > 0) {
                return "翻存档找含『" + hq + "』的";
            }
            return "读本机存档的最近聊天记录";
        }
        if (c.name.equals("steps")) {
            return "读这次执行过的步骤";
        }
        if (c.name.equals("stats")) {
            return "reset".equals(attr(c.attrs, "reset")) || "1".equals(attr(c.attrs, "reset"))
                    ? "清零执行统计" : "看通道统计：每个通道多少次、成功率、平均耗时、最近失败";
        }
        if (c.name.equals("wake")) {
            String sc = attr(c.attrs, "sec");
            return "点亮屏幕并保持" + (sc.length() > 0 ? " " + sc + " 秒" : " 30 秒");
        }
        if (c.name.equals("priv")) {
            if ("1".equals(attr(c.attrs, "diag"))) {
                return "通道诊断：把 Shizuku/Dhizuku/root 的真实探测结果整段打印出来";
            }
            String w = attr(c.attrs, "who");
            return "特权状态/申请：" + (w.length() == 0 ? "全部" : w);
        }
        if (c.name.equals("act")) {
            String p2 = attr(c.attrs, "pkg");
            String cl2 = attr(c.attrs, "cls");
            String ac2 = attr(c.attrs, "action");
            return "直达界面：" + (p2 + " " + cl2 + " " + ac2).trim();
        }
        if (c.name.equals("pm")) {
            String op = attr(c.attrs, "do").length() > 0 ? attr(c.attrs, "do") : attr(c.attrs, "op");
            return "系统级操作（走 root/Shizuku/Dhizuku）：" + (op.length() > 0 ? op : "没写 do");
        }
        if (c.name.equals("exec")) {
            String s = c.body.trim();
            String ts = attr(c.attrs, "timeout");
            return "执行命令" + (ts.length() > 0 ? "（限时 " + ts + " 秒）" : "") + "：" + (s.length() > 60 ? s.substring(0, 60) + "…" : s);
        }
        if (c.name.equals("read") || c.name.equals("fileread")) {
            return "读文件：" + attr(c.attrs, "path") + " @" + attr(c.attrs, "start") + " 长 " + attr(c.attrs, "len");
        }
        if (c.name.equals("ls")) {
            return "列目录：" + (attr(c.attrs, "path").length() > 0 ? attr(c.attrs, "path") : c.body.trim());
        }
        if (c.name.equals("write")) {
            return "写文件：" + attr(c.attrs, "path");
        }
        if (c.name.equals("ocr")) {
            return "读屏幕文字 @" + attr(c.attrs, "start");
        }
        if (c.name.equals("screen")) {
            return "屏幕尺寸";
        }
        if (c.name.equals("shot")) {
            return "截屏发给 AI" + ("".equals(attr(c.attrs, "q")) ? "" : "：" + attr(c.attrs, "q"));
        }
        if (c.name.equals("image")) {
            return "发图片给 AI：" + attr(c.attrs, "path");
        }
        if (c.name.equals("file")) {
            String p2 = attr(c.attrs, "paths");
            return "发文件给 AI：" + (p2.length() > 0 ? p2 : attr(c.attrs, "path"));
        }
        if (c.name.equals("tap")) {
            String tt = attr(c.attrs, "text");
            if (tt.length() > 0) {
                return "按文字点：" + (tt.length() > 20 ? tt.substring(0, 20) + "…" : tt);
            }
            String ix = attr(c.attrs, "idx");
            if (ix.length() > 0) {
                return "点编号：" + ix;
            }
            return "点击：" + attr(c.attrs, "x") + "," + attr(c.attrs, "y");
        }
        if (c.name.equals("swipe")) {
            return "滑动：" + attr(c.attrs, "x1") + "," + attr(c.attrs, "y1") + " → " + attr(c.attrs, "x2") + "," + attr(c.attrs, "y2");
        }
        if (c.name.equals("click")) {
            String cid = attr(c.attrs, "id");
            if (cid.length() == 0) {
                cid = attr(c.attrs, "res");
            }
            if (cid.length() > 0) {
                return "按 id 点：" + cid;
            }
            String ct = attr(c.attrs, "text").length() > 0 ? attr(c.attrs, "text") : c.body.trim();
            String cn = attr(c.attrs, "nth");
            return "点文字：" + ct + (cn.length() > 0 ? "（第 " + cn + " 个）" : "");
        }
        if (c.name.equals("key")) {
            return "按键：" + attr(c.attrs, "name");
        }
        if (c.name.equals("clip")) {
            String set = attr(c.attrs, "set");
            return set.length() > 0 ? "写剪贴板：" + (set.length() > 20 ? set.substring(0, 20) + "…" : set) : "读剪贴板";
        }
        if (c.name.equals("open")) {
            return "打开应用：" + attr(c.attrs, "pkg");
        }
        if (c.name.equals("type")) {
            String t = attr(c.attrs, "text");
            return "输入文字：" + (t.length() > 30 ? t.substring(0, 30) + "…" : t);
        }
        if (c.name.equals("waitfor")) {
            if (attr(c.attrs, "app").length() > 0) {
                return "等到应用界面：" + attr(c.attrs, "app") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            if (attr(c.attrs, "port").length() > 0) {
                return "等端口可连：" + attr(c.attrs, "port") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            if (attr(c.attrs, "file").length() > 0 || attr(c.attrs, "path").length() > 0) {
                return "等文件出现：" + attr(c.attrs, "file") + attr(c.attrs, "path") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            if (attr(c.attrs, "proc").length() > 0) {
                return "等进程出现：" + attr(c.attrs, "proc") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            if (attr(c.attrs, "http").length() > 0) {
                return "等 HTTP 就绪：" + attr(c.attrs, "http") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            String gn = attr(c.attrs, "gone");
            if (gn.length() > 0 && !"0".equals(gn)) {
                return "等文字消失：" + attr(c.attrs, "text") + " 最多 " + attr(c.attrs, "timeout") + "ms";
            }
            return "等文字出现：" + attr(c.attrs, "text") + " 最多 " + attr(c.attrs, "timeout") + "ms";
        }
        if (c.name.equals("longpress")) {
            String lt = attr(c.attrs, "text");
            if (lt.length() > 0) {
                return "长按文字：" + (lt.length() > 20 ? lt.substring(0, 20) + "…" : lt);
            }
            return "长按：" + attr(c.attrs, "x") + "," + attr(c.attrs, "y");
        }
        if (c.name.equals("scroll")) {
            return "滚动屏幕：" + attr(c.attrs, "dir") + " x" + attr(c.attrs, "times");
        }
        if (c.name.equals("scrollto")) {
            String si = attr(c.attrs, "id");
            return "滚动找" + (si.length() > 0 ? (" id：" + si) : "文字并点：" + attr(c.attrs, "text"));
        }
        if (c.name.equals("memo")) {
            String mode = attr(c.attrs, "mode");
            return "记忆：" + (mode.length() == 0 ? "读取" : mode);
        }
        if (c.name.equals("digest")) {
            return "归档最近对话进长期记忆：" + attr(c.attrs, "n") + " 条";
        }
        if (c.name.equals("gh")) {
            String gd = attr(c.attrs, "do");
            return "GitHub：do=" + (gd.length() > 0 ? gd : "status")
                    + "（登录/列仓/新建私有仓/传文件/列 Release/传资产/删仓库文件/删 Release 资产/删 Release/导入凭证包/列工作流/触发云端编译/看运行记录）"
                    + (attr(c.attrs, "repo").length() > 0 ? " 仓=" + attr(c.attrs, "repo") : "");
        }
        if (c.name.equals("flowgraph")) {
            return "工作流节点图：do=new/del/list/show/node/nodeup/nodedel/edge/edgedel/run；节点带标题/内容/状态/类型（note/exec/link/app/path/settings），连线单向或双向、可带注释";
        }
        if (c.name.equals("term")) {
            return "终端多开：" + attr(c.attrs, "do") + " " + attr(c.attrs, "id");
        }
        if (c.name.equals("toolchain")) {
            return "开发工具链：" + attr(c.attrs, "do");
        }
        if (c.name.equals("help")) {
            return "查手册：" + attr(c.attrs, "topic");
        }
        if (c.name.equals("ui")) {
            String q = attr(c.attrs, "q");
            if (q.length() == 0) {
                q = attr(c.attrs, "find");
            }
            return q.length() > 0 ? "读界面里含『" + q + "』的元素（带编号）" : "读界面元素（带编号）";
        }
        if (c.name.equals("auth")) {
            return "看授权状态并请求 Shizuku/Dhizuku 授权";
        }
        if (c.name.equals("wait")) {
            return "等 " + attr(c.attrs, "ms") + " 毫秒";
        }
        if (c.name.equals("cap")) {
            return "截图存成文件：" + attr(c.attrs, "path");
        }
        if (c.name.equals("regen")) {
            return "让网页重新生成上一条回复";
        }
        if (c.name.equals("copy")) {
            return "复制到剪贴板：" + (attr(c.attrs, "what").length() > 0 ? attr(c.attrs, "what") : "last");
        }
        if (c.name.equals("bak")) {
            return attr(c.attrs, "restore").length() > 0 ? ("恢复备份：" + attr(c.attrs, "restore")) : "看文件备份";
        }
        if (c.name.equals("env")) {
            return "读/重测本机环境画像";
        }
        if (c.name.equals("plan")) {
            return c.body.trim().length() == 0 ? "读当前计划" : "记下任务计划";
        }
        if (c.name.equals("dismiss")) {
            return "关掉页面上的弹层（选择对话/分享之类）";
        }
        if (c.name.equals("mcp")) {
            if (attr(c.attrs, "restart").length() > 0 || attr(c.attrs, "reboot").length() > 0) {
                String rs0 = attr(c.attrs, "restart");
                if (rs0.length() == 0) {
                    rs0 = attr(c.attrs, "reboot");
                }
                return "重启 MCP（清缓存再重连）：" + rs0;
            }
            if (attr(c.attrs, "refresh").length() > 0 || attr(c.attrs, "reload").length() > 0
                    || attr(c.attrs, "reconnect").length() > 0) {
                String rg = attr(c.attrs, "refresh");
                if (rg.length() == 0) {
                    rg = attr(c.attrs, "reload");
                }
                if (rg.length() == 0) {
                    rg = attr(c.attrs, "reconnect");
                }
                return "重连 MCP：" + ("1".equals(rg) || "all".equals(rg) ? "全部服务器" : rg);
            }
            if (attr(c.attrs, "cache").length() > 0) {
                return "看 MCP 工具缓存";
            }
            if (attr(c.attrs, "off").length() > 0 || attr(c.attrs, "on").length() > 0) {
                return "停用/启用 MCP 工具：" + attr(c.attrs, "off") + attr(c.attrs, "on");
            }
            if (attr(c.attrs, "offlist").length() > 0) {
                return "列出停用的 MCP 工具";
            }
            if (attr(c.attrs, "pw").length() > 0 || attr(c.attrs, "password").length() > 0) {
                return "改 MCP 服务器口令：" + attr(c.attrs, "server");
            }
            String ty5 = attr(c.attrs, "type");
            String s5 = attr(c.attrs, "server");
            String t5 = attr(c.attrs, "tool");
            if (attr(c.attrs, "add").length() > 0) {
                return "加 MCP 服务器：" + attr(c.attrs, "url");
            }
            if (attr(c.attrs, "del").length() > 0) {
                return "删 MCP 服务器：" + attr(c.attrs, "del");
            }
            if (attr(c.attrs, "list").length() > 0) {
                return "列 MCP 服务器与工具";
            }
            if (attr(c.attrs, "diag").length() > 0) {
                return "诊断 MCP 连接";
            }
            if ("add".equals(ty5) || "new".equals(ty5)) {
                return "加 MCP 服务器：" + attr(c.attrs, "url");
            }
            if ("res".equals(ty5)) {
                return s5.length() == 0 || attr(c.attrs, "uri").length() == 0
                        ? "列 MCP 资源" : "读 MCP 资源：" + s5;
            }
            if ("prompt".equals(ty5)) {
                return "MCP 提示词模板";
            }
            if (attr(c.attrs, "health").length() > 0 || attr(c.attrs, "probe").length() > 0) {
                return "逐台真测 MCP 服务器";
            }
            if (s5.length() == 0 && t5.length() == 0 && c.attrs.trim().length() == 0) {
                return "列 MCP 服务器与工具";
            }
            if (s5.length() == 0 && t5.length() == 0 && "list".equals(c.body.trim())) {
                return "列 MCP 服务器与工具";
            }
            if (t5.length() == 0) {
                return "调外部 MCP 工具（缺工具名）：先用 <mcp list=\"1\"/> 看清单";
            }
            if (s5.length() == 0) {
                return "调外部 MCP 工具（缺服务器名）：先用 <mcp list=\"1\"/> 看清单";
            }
            return "调 MCP：" + s5 + "/" + t5;
        }
        if (c.name.equals("ask")) {
            String o2 = attr(c.attrs, "opts");
            if (o2.length() == 0) o2 = attr(c.attrs, "options");
            if (o2.length() == 0) o2 = attr(c.attrs, "choose");
            if (o2.length() == 0) o2 = attr(c.attrs, "choices");
            if (o2.length() == 0) o2 = attr(c.attrs, "items");
            if (o2.length() == 0) o2 = attr(c.attrs, "answers");
            if (o2.length() == 0) o2 = attr(c.attrs, "buttons");
            if (o2.length() == 0) o2 = attr(c.attrs, "prompts");
            if (o2.length() == 0) o2 = attr(c.attrs, "menu");
            if (o2.length() == 0) o2 = attr(c.attrs, "actions");
            java.util.ArrayList<String> opt2 = parseOptions(o2);
            String q2 = attr(c.attrs, "q");
            if (q2.length() == 0) q2 = attr(c.attrs, "text");
            if (q2.length() == 0) q2 = attr(c.attrs, "question");
            if (q2.length() == 0) q2 = attr(c.attrs, "title");
            if (q2.length() == 0) q2 = attr(c.attrs, "ask");
            if (q2.length() == 0) q2 = attr(c.attrs, "body");
            if (q2.length() == 0) q2 = attr(c.attrs, "prompt");
            if (q2.length() == 0) q2 = attr(c.attrs, "message");
            if (q2.length() == 0) q2 = attr(c.attrs, "content");
            if (q2.length() == 0) q2 = c.body.trim();
            if (q2.length() == 0) q2 = firstAttr(c.attrs);
            String show = "问用户：" + (q2.length() > 40 ? q2.substring(0, 40) + "…" : q2);
            if (opt2.size() >= 2) {
                show += "；选项：" + java.util.Arrays.toString(opt2.toArray(new String[0]));
            }
            return show;
        }
        if (c.name.equals("loc")) {
            return "读最近一次定位坐标";
        }
        if (c.name.equals("cron")) {
            String dl2 = attr(c.attrs, "del");
            if (dl2.length() == 0 && Cron.everyOf(attr(c.attrs, "every")) > 0) {
                return "建间隔定时任务：每 " + Cron.everyOf(attr(c.attrs, "every")) + " 分钟";
            }
            if (dl2.length() > 0) {
                return "删定时任务：" + dl2;
            }
            String tm2 = attr(c.attrs, "time");
            if (tm2.length() == 0) {
                return "看定时任务列表";
            }
            return "加定时任务：" + tm2 + " " + Cron.brief(attr(c.attrs, "text"));
        }
        if (c.name.equals("settings")) {
            return "打开设置页：" + attr(c.attrs, "name");
        }
        if (c.name.equals("torch")) {
            return "手电筒：" + ("0".equals(attr(c.attrs, "on")) ? "关" : "开");
        }
        if (c.name.equals("notify")) {
            return "发通知：" + attr(c.attrs, "title");
        }
        if (c.name.equals("alarm")) {
            return "设闹钟：" + attr(c.attrs, "hour") + ":" + attr(c.attrs, "min");
        }
        if (c.name.equals("rm")) {
            return "删除：" + attr(c.attrs, "path");
        }
        if (c.name.equals("rmdir")) {
            return "删除目录：" + attr(c.attrs, "path");
        }
        if (c.name.equals("mkdir")) {
            return "建目录：" + attr(c.attrs, "path");
        }
        if (c.name.equals("cp")) {
            return "复制：" + attr(c.attrs, "from") + " → " + attr(c.attrs, "to");
        }
        if (c.name.equals("mv")) {
            return "移动：" + attr(c.attrs, "from") + " → " + attr(c.attrs, "to");
        }
        if (c.name.equals("grep")) {
            return "搜内容：" + attr(c.attrs, "path") + " 里 " + attr(c.attrs, "pattern");
        }
        if (c.name.equals("replace")) {
            return "改内容：" + attr(c.attrs, "path") + " 的 " + attr(c.attrs, "find");
        }
        if (c.name.equals("say")) {
            String tx = c.body.trim();
            return "朗读：" + (tx.length() > 30 ? tx.substring(0, 30) + "…" : tx);
        }
        if (c.name.equals("shutup")) {
            return "停止朗读";
        }
        if (c.name.equals("stop")) {
            return "自己叫停自动化：<stop/>，可带 why=\"原因\"";
        }
        if (c.name.equals("self")) {
            return "看本软件自己的状态：版本、权限、代理、页面、MCP、快捷指令、兜住的异常";
        }
        if (c.name.equals("cfg")) {
            return "读/改本软件配置：<cfg/> 看全部，<cfg key=\"delayMin\" value=\"900\"/> 改一项";
        }
        if (c.name.equals("quick")) {
            return "管快捷指令：<quick/> 列，<quick add=\"名字\" text=\"发的话\"/>，<quick del=\"名字\"/>";
        }
        if (c.name.equals("http")) {
            return "HTTP 请求：" + (attr(c.attrs, "method").length() > 0 ? attr(c.attrs, "method") : "GET") + " " + attr(c.attrs, "url");
        }
        if (c.name.equals("zip")) {
            return onOff(attr(c.attrs, "dry")) || onOff(attr(c.attrs, "list"))
                    ? ("看打包体积：" + attr(c.attrs, "path"))
                    : ("打包：" + attr(c.attrs, "path") + " → " + attr(c.attrs, "out"));
        }
        if (c.name.equals("unzip")) {
            String uo = attr(c.attrs, "out");
            return onOff(attr(c.attrs, "dry")) || onOff(attr(c.attrs, "list"))
                    ? ("看包内：" + attr(c.attrs, "path"))
                    : ("解压：" + attr(c.attrs, "path") + " → " + uo);
        }
        if (c.name.equals("shrink")) {
            return "图片缩放：" + attr(c.attrs, "path") + " 宽 " + attr(c.attrs, "width");
        }
        if (c.name.equals("apps")) {
            String q = attr(c.attrs, "q");
            return "列应用" + (q.length() > 0 ? "：" + q : "（全部）");
        }
        if (c.name.equals("appinfo")) {
            return "应用详情：" + attr(c.attrs, "pkg");
        }
        if (c.name.equals("intent")) {
            return "打开链接/深链：" + attr(c.attrs, "uri");
        }
        if (c.name.equals("sysinfo")) {
            return "设备信息（机型/系统/电量/存储/内存/网络/音量）";
        }
        if (c.name.equals("find")) {
            String p2 = attr(c.attrs, "path");
            return "找文件：" + (p2.length() > 0 ? p2 : "/sdcard") + " 里 " + attr(c.attrs, "name");
        }
        if (c.name.equals("vol")) {
            return "音量：" + (attr(c.attrs, "set").length() > 0 ? attr(c.attrs, "set") : "读当前");
        }
        if (c.name.equals("hash")) {
            String hp = attr(c.attrs, "path");
            return "算摘要：" + (hp.length() > 0 ? hp : "一段文字");
        }
        if (c.name.equals("calc")) {
            String ce = attr(c.attrs, "expr");
            return "算数：" + (ce.length() > 0 ? ce : "一段表达式");
        }
        if (c.name.equals("time")) {
            String tt = attr(c.attrs, "at");
            if (tt.length() > 0) {
                return "时间换算：" + tt;
            }
            if (attr(c.attrs, "a").length() > 0) {
                return "算两个时间差";
            }
            return "看现在几点（可带 fmt 换格式）";
        }
        if (c.name.equals("du")) {
            String dp = attr(c.attrs, "path");
            return "看目录谁占地方：" + (dp.length() > 0 ? dp : "/sdcard");
        }
        if (c.name.equals("mem")) {
            return "看内存、存储、负载、开机时长";
        }
        if (c.name.equals("img")) {
            return "改图：缩放/旋转/裁剪/转格式/压缩 " + attr(c.attrs, "path");
        }
        if (c.name.equals("dl")) {
            return "下载文件：" + attr(c.attrs, "url");
        }
        if (c.name.equals("diff")) {
            return "比两段文字或两个文件的差别";
        }
        if (c.name.equals("count")) {
            return "数行数字数字节" + (attr(c.attrs, "top").length() > 0 ? "，并给词频" : "");
        }
        if (c.name.equals("csv")) {
            return "看表格：行数、前几行、按列筛、按列求和 " + attr(c.attrs, "path");
        }
        if (c.name.equals("b64")) {
            return "base64 / URL 编解码：" + attr(c.attrs, "mode");
        }
        if (c.name.equals("regex")) {
            return "正则提取：" + attr(c.attrs, "pattern");
        }
        if (c.name.equals("json")) {
            String jq = attr(c.attrs, "q");
            return "看 JSON" + (jq.length() > 0 ? "：" + jq : "：格式化");
        }
        if (c.name.equals("sort")) {
            return "排序去重" + (attr(c.attrs, "rev").length() > 0 ? "（倒序）" : "") + (attr(c.attrs, "num").length() > 0 ? "（按数字）" : "") + " " + attr(c.attrs, "path");
        }
        if (c.name.equals("webtext")) {
            return "抓网页正文：" + attr(c.attrs, "url");
        }
        if (c.name.equals("units")) {
            return "换单位：" + attr(c.attrs, "v") + attr(c.attrs, "from") + " → " + attr(c.attrs, "to");
        }
        if (c.name.equals("rand")) {
            return "随机数/抽签/密码";
        }
        if (c.name.equals("hashdir")) {
            String hp3 = attr(c.attrs, "path");
            return "找重复文件：" + (hp3.length() > 0 ? hp3 : "/sdcard");
        }
        if (c.name.equals("md")) {
            return "Markdown 转网页 " + attr(c.attrs, "path");
        }
        if (c.name.equals("view")) {
            return "用系统应用打开文件：" + attr(c.attrs, "path");
        }
        if (c.name.equals("share")) {
            String sp2 = attr(c.attrs, "path");
            return "分享" + (sp2.length() > 0 ? "文件：" + sp2 : "一段文字");
        }
        if (c.name.equals("mail")) {
            String dw = attr(c.attrs, "do").trim().toLowerCase(java.util.Locale.US);
            if (dw.length() == 0) dw = attr(c.attrs, "mode").trim().toLowerCase(java.util.Locale.US);
            if (dw.equals("web") || dw.equals("browser")) {
                return "内置浏览层打开邮箱网页登录：" + (attr(c.attrs, "site") + attr(c.attrs, "url"));
            }
            return "发邮件给 " + attr(c.attrs, "to") + (attr(c.attrs, "subject").length() > 0 ? "（主题：" + attr(c.attrs, "subject") + "）" : "");
        }
        if (c.name.equals("sms")) {
            return "发短信给 " + attr(c.attrs, "to");
        }
        if (c.name.equals("rec")) {
            if ("1".equals(attr(c.attrs, "stop"))) {
                return "停止录音";
            }
            String sec2 = attr(c.attrs, "sec");
            return "录音" + (sec2.length() > 0 ? " " + sec2 + " 秒" : "（等到叫停）");
        }
        if (c.name.equals("pdf")) {
            String pp = attr(c.attrs, "path");
            String ptx = attr(c.attrs, "text");
            if (pp.length() > 0) {
                return "图片做成 PDF：" + pp;
            }
            if (ptx.length() > 0) {
                return "文字做成 PDF（" + ptx.length() + " 字）";
            }
            return "做 PDF：图片或文字都行";
        }
        if (c.name.equals("sleep")) {
            return "等 " + attr(c.attrs, "sec") + " 秒";
        }
        if (c.name.equals("mode")) {
            return "切联网/深度思考：" + attr(c.attrs, "web") + "/" + attr(c.attrs, "think");
        }
        if (c.name.equals("pixel")) {
            return "取色：" + attr(c.attrs, "x") + "," + attr(c.attrs, "y");
        }
        return "等待 " + attr(c.attrs, "ms") + "ms";
    }
}