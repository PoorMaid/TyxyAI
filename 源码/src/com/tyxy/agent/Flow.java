package com.tyxy.agent;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;

public class Flow {

    static final int MAXNODE = 200;
    static final long MAXMS = 600000L;

    static class Node {
        String id = "";
        String tool = "";
        String attrs = "";
        String body = "";
        String ifx = "";
        String until = "";
        String onfail = "";
        ArrayList<String> after = new ArrayList<String>();
        int repeat = 1;
        int retry = 0;
        long sleep = 0;
        boolean stop = false;
        boolean sync = false;
        boolean done = false;
        boolean skip = false;
        boolean fail = false;
        String out = "";
        long ms = 0;
        int n = 0;
    }

    static class Res {
        boolean ok = false;
        String out = "";
    }

    static final String[] BODY = {"exec", "sh", "write", "say", "memo", "md", "ask", "plan", "notify",
            "clip", "view", "webtext"};

    static boolean isBody(String t) {
        for (int i = 0; i < BODY.length; i++) {
            if (BODY[i].equals(t)) {
                return true;
            }
        }
        return false;
    }

    static final String[] SYNC = {"tap", "longpress", "swipe", "scroll", "scrollto", "key", "type", "open",
            "shot", "screen", "ui", "waitfor", "click", "wake", "act", "intent", "dismiss", "auth",
            "vol", "torch", "rec", "share", "ask", "view"};

    static boolean isSync(String t) {
        for (int i = 0; i < SYNC.length; i++) {
            if (SYNC[i].equals(t)) {
                return true;
            }
        }
        return false;
    }

    static final Object LOCK = new Object();

    public static String run(MainActivity ui, Tools.Call c) {
        String doIt = Tools.attr(c.attrs, "do");
        String save = Tools.attr(c.attrs, "save");
        String runName = Tools.attr(c.attrs, "run");
        String del = Tools.attr(c.attrs, "del");
        String src = Tools.attr(c.attrs, "src");
        String body = c.body == null ? "" : c.body;
        if ("list".equals(doIt)) {
            return list(ui);
        }
        if (del != null && del.trim().length() > 0) {
            return del(ui, del.trim());
        }
        if (src != null && src.trim().length() > 0 || runName != null && runName.trim().length() > 0) {
            String nm = src != null && src.trim().length() > 0 ? src.trim() : runName.trim();
            String t = load(ui, nm);
            if (t == null) {
                return "error: 没有叫「" + nm + "」的流。用 <flow do=\"list\"/> 看现有的。";
            }
            body = t;
        }
        ArrayList<Node> ns = new ArrayList<Node>();
        String err = parse(body, ns);
        if (err.length() > 0) {
            return "error: 脚本第 " + err + "\n  用 <flow check=\"1\"> 只检查不执行，能看出哪一行有问题。";
        }
        if (save != null && save.trim().length() > 0) {
            save(ui, save.trim(), body);
            if (runName != null) {
                return "已保存为「" + save.trim() + "」，共 " + ns.size() + " 个节点。";
            }
            return "已保存为「" + save.trim() + "」，共 " + ns.size() + " 个节点。\n用 <flow run=\"" + save.trim() + "\"/> 可以再跑。";
        }
        String chk = Tools.attr(c.attrs, "check");
        if (chk != null && !"0".equals(chk.trim()) && !"false".equals(chk.trim())) {
            return sketch(ns);
        }
        return exec(ui, ns);
    }

    static String sketch(ArrayList<Node> ns) {
        StringBuilder b = new StringBuilder();
        b.append("脚本没问题，共 ").append(ns.size()).append(" 个节点：\n");
        for (int i = 0; i < ns.size(); i++) {
            Node n = ns.get(i);
            b.append(n.id).append(" → ").append(n.tool);
            if (n.after.size() > 0) {
                b.append("  等 ");
                for (int j = 0; j < n.after.size(); j++) {
                    if (j > 0) {
                        b.append("+");
                    }
                    b.append(n.after.get(j));
                }
            } else {
                b.append("  起步");
            }
            if (n.ifx.length() > 0) {
                b.append("  当 ").append(n.ifx);
            }
            if (n.repeat > 1) {
                b.append("  最多 ").append(n.repeat).append(" 次");
            }
            if (n.until.length() > 0) {
                b.append("  直到 ").append(n.until);
            }
            b.append('\n');
        }
        return b.toString().trim();
    }

    static String parse(String text, ArrayList<Node> out) {
        if (text == null) {
            return "1：内容是空的";
        }
        String[] lines = text.split("\n");
        LinkedHashMap<String, Node> map = new LinkedHashMap<String, Node>();
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i].trim();
            if (ln.length() == 0 || ln.startsWith("#") || ln.startsWith("//")) {
                continue;
            }
            int co = ln.indexOf(':');
            if (co <= 0) {
                return (i + 1) + "（缺少「编号:」开头）：" + cut(ln, 40);
            }
            Node n = new Node();
            n.id = ln.substring(0, co).trim();
            if (n.id.length() == 0) {
                return (i + 1) + "：编号是空的";
            }
            if (!n.id.matches("[\\w-]+")) {
                return (i + 1) + "：编号只能用字母数字下划线短横：" + cut(n.id, 20);
            }
            if (map.containsKey(n.id)) {
                return (i + 1) + "：编号「" + n.id + "」重复了";
            }
            String rest = ln.substring(co + 1).trim();
            ArrayList<String> parts = splitBar(rest);
            String head = parts.size() > 0 ? parts.get(0) : "";
            if (head.length() == 0) {
                return (i + 1) + "：冒号后面没写工具名";
            }
            ArrayList<String> toks = tokens(head);
            if (toks.isEmpty()) {
                return (i + 1) + "：冒号后面没写工具名";
            }
            n.tool = toks.get(0).toLowerCase(java.util.Locale.US);
            if (n.tool.equals("flow")) {
                return (i + 1) + "：流里不能再套一层流，把内层节点直接摊平写";
            }
            if (!Tools.known(n.tool)) {
                return (i + 1) + "：没有叫「" + n.tool + "」的工具";
            }
            StringBuilder ab = new StringBuilder();
            boolean bodyTool = isBody(n.tool);
            for (int k = 1; k < toks.size(); k++) {
                String tk = toks.get(k);
                int eq = tk.indexOf('=');
                if (bodyTool && eq > 0) {
                    String key = tk.substring(0, eq).trim().toLowerCase(java.util.Locale.US);
                    if (key.equals("p") || key.equals("cmd") || key.equals("body") || key.equals("text")
                            || key.equals("code") || key.equals("script")) {
                        n.body = unesc(unfix(tk.substring(eq + 1).trim()));
                        continue;
                    }
                }
                ab.append(' ').append(tk);
            }
            n.attrs = ab.toString();
            n.sync = isSync(n.tool);
            for (int k = 1; k < parts.size(); k++) {
                String md = parts.get(k).trim();
                if (md.length() == 0) {
                    continue;
                }
                int eq = md.indexOf('=');
                String key = eq < 0 ? md : md.substring(0, eq).trim().toLowerCase(java.util.Locale.US);
                String val = eq < 0 ? "" : unfix(md.substring(eq + 1).trim());
                if (key.equals("after") || key.equals("dep") || key.equals("wait")) {
                    String vv = unfix(val);
                    String[] ids = vv.split("[,+\\s]+");
                    for (int q = 0; q < ids.length; q++) {
                        String id = ids[q].trim();
                        if (id.length() > 0) {
                            n.after.add(id);
                        }
                    }
                } else if (key.equals("if") || key.equals("when")) {
                    n.ifx = val;
                } else if (key.equals("unless")) {
                    n.ifx = "!(" + val + ")";
                } else if (key.equals("repeat") || key.equals("times")) {
                    n.repeat = num(val, 1, 50);
                } else if (key.equals("until")) {
                    n.until = val;
                } else if (key.equals("retry")) {
                    n.retry = num(val, 0, 5);
                } else if (key.equals("sleep") || key.equals("delay")) {
                    n.sleep = num(val, 0, 600000);
                } else if (key.equals("onfail") || key.equals("else")) {
                    n.onfail = val;
                } else if (key.equals("stop")) {
                    n.stop = !"0".equals(val) && !"false".equals(val);
                } else if (key.equals("sync")) {
                    n.sync = !"0".equals(val);
                } else if (key.equals("label") || key.equals("note")) {
                } else {
                    return (i + 1) + "：不认识的修饰「" + key + "」。能用的是 after / if / unless / repeat / until / retry / sleep / onfail / stop / sync / label";
                }
            }
            map.put(n.id, n);
        }
        if (map.isEmpty()) {
            return "1：一个有内容的节点都没有";
        }
        if (map.size() > MAXNODE) {
            return "1：节点太多了（" + map.size() + " 个），上限 " + MAXNODE;
        }
        for (Node n : map.values()) {
            if (n.after.size() == 1 && n.after.get(0).equals("*")) {
                n.after.clear();
                for (Node o : map.values()) {
                    if (!o.id.equals(n.id)) {
                        n.after.add(o.id);
                    }
                }
            }
            for (int i = 0; i < n.after.size(); i++) {
                String a = n.after.get(i);
                if (!map.containsKey(a)) {
                    return "1：节点「" + n.id + "」等的是「" + a + "」，但脚本里没有这个编号";
                }
                if (a.equals(n.id)) {
                    return "1：节点「" + n.id + "」不能等自己";
                }
            }
        }
        int guard = 0;
        java.util.HashSet<String> placed = new java.util.HashSet<String>();
        LinkedHashMap<String, Node> rest = new LinkedHashMap<String, Node>(map);
        while (!rest.isEmpty() && guard++ < 500) {
            ArrayList<Node> batch = new ArrayList<Node>();
            for (Node n : rest.values()) {
                boolean ready = true;
                for (int i = 0; i < n.after.size(); i++) {
                    if (!placed.contains(n.after.get(i))) {
                        ready = false;
                        break;
                    }
                }
                if (ready) {
                    batch.add(n);
                }
            }
            if (batch.isEmpty()) {
                StringBuilder b = new StringBuilder("发现有节点互相等成死循环：");
                for (Node n : rest.values()) {
                    b.append(' ').append(n.id);
                }
                return "1：" + b;
            }
            for (int i = 0; i < batch.size(); i++) {
                out.add(batch.get(i));
                placed.add(batch.get(i).id);
                rest.remove(batch.get(i).id);
            }
        }
        return "";
    }

    static int num(String v, int def, int max) {
        try {
            int n = Integer.parseInt(v.trim());
            if (n < 0) {
                return 0;
            }
            return n > max ? max : n;
        } catch (Throwable t) {
            return def;
        }
    }

    static long num(String v, long def, long max) {
        try {
            long n = Long.parseLong(v.trim());
            if (n < 0) {
                return 0;
            }
            return n > max ? max : n;
        } catch (Throwable t) {
            return def;
        }
    }

    static ArrayList<String> splitBar(String s) {
        ArrayList<String> out = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        boolean q = false;
        char qc = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (q) {
                if (ch == qc) {
                    q = false;
                }
                b.append(ch);
                continue;
            }
            if (ch == '"' || ch == '\'') {
                q = true;
                qc = ch;
                b.append(ch);
                continue;
            }
            if (ch == '|') {
                out.add(b.toString());
                b.setLength(0);
                continue;
            }
            b.append(ch);
        }
        out.add(b.toString());
        return out;
    }

    static ArrayList<String> tokens(String s) {
        ArrayList<String> out = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        boolean q = false;
        char qc = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (q) {
                b.append(ch);
                if (ch == qc) {
                    q = false;
                }
                continue;
            }
            if (ch == '"' || ch == '\'') {
                q = true;
                qc = ch;
                b.append(ch);
                continue;
            }
            if (ch == ' ' || ch == '\t' || ch == '\n') {
                if (b.length() > 0) {
                    out.add(b.toString());
                    b.setLength(0);
                }
                continue;
            }
            b.append(ch);
        }
        if (b.length() > 0) {
            out.add(b.toString());
        }
        return out;
    }

    static String unesc(String s) {
        if (s == null || s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char nx = s.charAt(i + 1);
                if (nx == 'n') {
                    b.append('\n');
                    i++;
                    continue;
                }
                if (nx == 't') {
                    b.append('\t');
                    i++;
                    continue;
                }
                if (nx == '"') {
                    b.append('"');
                    i++;
                    continue;
                }
                if (nx == '\\') {
                    b.append('\\');
                    i++;
                    continue;
                }
            }
            b.append(ch);
        }
        return b.toString();
    }

    static String unfix(String s) {
        if (s.length() >= 2) {
            char a = s.charAt(0);
            char z = s.charAt(s.length() - 1);
            if ((a == '"' && z == '"') || (a == '\'' && z == '\'')) {
                return s.substring(1, s.length() - 1);
            }
        }
        return s;
    }

    static String exec(MainActivity ui, ArrayList<Node> ns) {
        java.util.concurrent.ConcurrentHashMap<String, Res> res = new java.util.concurrent.ConcurrentHashMap<String, Res>();
        LinkedHashMap<String, Node> byId = new LinkedHashMap<String, Node>();
        for (int i = 0; i < ns.size(); i++) {
            byId.put(ns.get(i).id, ns.get(i));
        }
        long t0 = System.currentTimeMillis();
        int ran = 0;
        int okn = 0;
        int stopAt = -1;
        ArrayList<String> log = new ArrayList<String>();
        java.util.List<String> logSync = java.util.Collections.synchronizedList(log);
        ArrayList<Node> left = new ArrayList<Node>(ns);
        while (!left.isEmpty()) {
            if (System.currentTimeMillis() - t0 > MAXMS) {
                log.add("整条链超过 " + (MAXMS / 1000) + " 秒，剩下的先停");
                break;
            }
            ArrayList<Node> batch = new ArrayList<Node>();
            ArrayList<Node> drop = new ArrayList<Node>();
            for (int i = 0; i < left.size(); i++) {
                Node n = left.get(i);
                boolean ready = true;
                boolean dead = false;
                for (int k = 0; k < n.after.size(); k++) {
                    Node d = byId.get(n.after.get(k));
                    if (d == null) {
                        continue;
                    }
                    if (!d.done && !d.skip) {
                        ready = false;
                        break;
                    }
                    if (d.skip) {
                        dead = true;
                    }
                }
                if (!ready) {
                    continue;
                }
                if (dead) {
                    n.skip = true;
                    drop.add(n);
                    log.add("[" + n.id + "] " + n.tool + " 跳过（它等的节点被条件挡掉了）");
                    continue;
                }
                batch.add(n);
            }
            for (int i = 0; i < drop.size(); i++) {
                left.remove(drop.get(i));
            }
            if (batch.isEmpty()) {
                if (drop.isEmpty()) {
                    log.add("剩下的节点等不到前序，先停：" + restIds(left));
                    break;
                }
                continue;
            }
            ArrayList<Node> par = new ArrayList<Node>();
            ArrayList<Node> ser = new ArrayList<Node>();
            for (int i = 0; i < batch.size(); i++) {
                Node n = batch.get(i);
                left.remove(n);
                if (n.sync) {
                    ser.add(n);
                } else {
                    par.add(n);
                }
            }
            if (!par.isEmpty()) {
                runBatch(ui, par, res, byId, logSync);
            }
            for (int i = 0; i < ser.size(); i++) {
                runOne(ui, ser.get(i), res, byId, logSync);
            }
            for (int i = 0; i < batch.size(); i++) {
                Node n = batch.get(i);
                Res r = res.get(n.id);
                if (!n.skip) {
                    ran++;
                    if (r != null && r.ok) {
                        okn++;
                    }
                }
                if (n.stop && r != null && !r.ok && stopAt < 0) {
                    stopAt = 1;
                }
                if (n.onfail.length() > 0 && r != null && !r.ok) {
                    Node t = byId.get(n.onfail);
                    if (t != null && t != n) {
                        t.done = false;
                        t.skip = false;
                        if (!left.contains(t)) {
                            left.add(0, t);
                        }
                        log.add("[" + n.id + "] 没成，转去跑 " + t.id);
                    }
                }
            }
            if (stopAt > 0) {
                log.add("有节点标了 stop，整条链到此为止");
                break;
            }
        }
        StringBuilder b = new StringBuilder();
        b.append("脚本跑完：").append(ran).append(" 个执行，").append(okn).append(" 个成功，")
                .append(ran - okn).append(" 个失败，用了 ").append((System.currentTimeMillis() - t0) / 1000).append(" 秒\n");
        b.append("节点结果：\n");
        for (int i = 0; i < ns.size(); i++) {
            Node n = ns.get(i);
            Res r = res.get(n.id);
            b.append(n.id).append("  ").append(n.tool).append("  ");
            if (n.skip) {
                b.append("跳过");
            } else if (r == null) {
                b.append("没跑");
            } else {
                b.append(r.ok ? "成功" : "失败").append("  ").append(n.ms).append("ms");
            }
            b.append('\n');
        }
        if (!log.isEmpty()) {
            b.append("过程：\n");
            for (int i = 0; i < log.size(); i++) {
                b.append(log.get(i)).append('\n');
            }
        }
        b.append("详细输出：\n");
        for (int i = 0; i < ns.size(); i++) {
            Node n = ns.get(i);
            Res r = res.get(n.id);
            if (r == null || n.skip) {
                continue;
            }
            b.append("— ").append(n.id).append("（").append(n.tool).append("）\n");
            b.append(cut(r.out, 600)).append('\n');
        }
        return cut(b.toString(), 2800);
    }

    static String restIds(ArrayList<Node> l) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(l.get(i).id);
        }
        return b.toString();
    }

    static void runBatch(MainActivity ui, ArrayList<Node> batch, java.util.concurrent.ConcurrentHashMap<String, Res> res,
                         LinkedHashMap<String, Node> byId, java.util.List<String> log) {
        if (batch.size() == 1) {
            runOne(ui, batch.get(0), res, byId, log);
            return;
        }
        int cap = batch.size() > 4 ? 4 : batch.size();
        Node[] group = batch.toArray(new Node[0]);
        final int per = (group.length + cap - 1) / cap;
        Thread[] ts = new Thread[cap];
        for (int g = 0; g < cap; g++) {
            final int from = g * per;
            final int to = from + per > group.length ? group.length : from + per;
            final Node[] gg = group;
            final MainActivity u2 = ui;
            Thread t = new Thread(new Runnable() {
                public void run() {
                    for (int i = from; i < to; i++) {
                        if (i < 0 || i >= gg.length) {
                            continue;
                        }
                        Node n = gg[i];
                        try {
                            runOne(u2, n, res, byId, log);
                        } catch (Throwable t2) {
                            Res last = new Res();
                            last.ok = false;
                            last.out = "节点执行异常：" + t2.getClass().getSimpleName();
                            res.put(n.id, last);
                            synchronized (log) {
                                log.add("[" + n.id + "] 异常：" + t2.getClass().getSimpleName());
                            }
                        }
                    }
                }
            });
            t.setDaemon(true);
            t.start();
            ts[g] = t;
        }
        for (int g = 0; g < cap; g++) {
            try {
                ts[g].join();
            } catch (Throwable t) {
            }
        }
    }

    static void runOne(MainActivity ui, Node n, java.util.concurrent.ConcurrentHashMap<String, Res> res,
                       LinkedHashMap<String, Node> byId, java.util.List<String> log) {
        if (n.done || n.skip) {
            return;
        }
        String why = cond(n.ifx, res, byId);
        if (why.length() > 0) {
            n.skip = true;
            log.add("[" + n.id + "] " + n.tool + " 跳过（" + why + "）");
            return;
        }
        if (n.sleep > 0) {
            try {
                Thread.sleep(n.sleep);
            } catch (Throwable t) {
            }
        }
        int times = n.repeat < 1 ? 1 : n.repeat;
        Res last = null;
        for (int r = 0; r < times; r++) {
            if (n.retry > 0) {
                for (int k = 0; k <= n.retry; k++) {
                    last = once(n);
                    if (last.ok) {
                        break;
                    }
                    try {
                        Thread.sleep(400L * (k + 1));
                    } catch (Throwable t) {
                    }
                }
            } else {
                last = once(n);
            }
            if (last == null) {
                break;
            }
            if (n.until.length() > 0) {
                LinkedHashMap<String, Res> tmp = new LinkedHashMap<String, Res>(res);
                tmp.put(n.id, last);
                if (cond("!(" + n.until + ")", tmp, byId).length() > 0) {
                    break;
                }
                if (r + 1 < times) {
                    log.add("[" + n.id + "] 第 " + (r + 1) + " 次没到条件，再来一次");
                }
            }
        }
        if (last == null) {
            last = new Res();
        }
        res.put(n.id, last);
        n.out = last.out;
        n.fail = !last.ok;
        n.done = true;
        log.add("[" + n.id + "] " + n.tool + (last.ok ? " 成" : " 败") + " " + n.ms + "ms"
                + (last.ok ? "" : "：" + cut(oneLine(last.out), 80)));
    }

    static Res once(Node n) {
        Res r = new Res();
        long t = System.currentTimeMillis();
        String out;
        if (n.sync) {
            synchronized (LOCK) {
                out = call(n);
            }
        } else {
            out = call(n);
        }
        n.ms = System.currentTimeMillis() - t;
        String s = out == null ? "" : out;
        String low = s.trim().toLowerCase(java.util.Locale.US);
        boolean bad = low.startsWith("error") || s.indexOf("失败") >= 0 && s.indexOf("成功") < 0 && s.length() < 200;
        r.ok = !bad;
        r.out = s;
        return r;
    }

    static String call(Node n) {
        try {
            Tools.Call c = new Tools.Call();
            c.name = n.tool;
            c.attrs = n.attrs;
            c.body = n.body == null ? "" : n.body;
            return Tools.run(c);
        } catch (Throwable t) {
            return "error: " + t.getClass().getSimpleName() + " " + t.getMessage();
        }
    }

    static String cond(String expr, java.util.Map<String, Res> res, LinkedHashMap<String, Node> byId) {
        if (expr == null || expr.trim().length() == 0) {
            return "";
        }
        String e = expr.trim();
        if (e.startsWith("!(") && e.endsWith(")")) {
            String inner = cond(e.substring(2, e.length() - 1), res, byId);
            return inner.length() > 0 ? "" : "条件不成立：" + e;
        }
        int or = e.indexOf("||");
        if (or > 0) {
            String a = cond(e.substring(0, or), res, byId);
            String b = cond(e.substring(or + 2), res, byId);
            if (a.length() == 0 || b.length() == 0) {
                return "";
            }
            return "条件不成立：" + e;
        }
        int and = e.indexOf("&&");
        if (and > 0) {
            String a = cond(e.substring(0, and), res, byId);
            if (a.length() > 0) {
                return a;
            }
            return cond(e.substring(and + 2), res, byId);
        }
        String one = e.trim();
        while (one.startsWith("(") && one.endsWith(")")) {
            one = one.substring(1, one.length() - 1).trim();
        }
        boolean neg = false;
        if (one.startsWith("!")) {
            neg = true;
            one = one.substring(1).trim();
        }
        String hit = atom(one, res, byId);
        boolean v = hit.length() == 0;
        if (neg) {
            v = !v;
            hit = v ? "" : ("条件不成立：!" + one);
        }
        return v ? "" : (hit.length() > 0 ? hit : "条件不成立：" + e);
    }

    static String atom(String one, java.util.Map<String, Res> res, LinkedHashMap<String, Node> byId) {
        int dot = one.indexOf('.');
        String id = dot > 0 ? one.substring(0, dot).trim() : one;
        String f = dot > 0 ? one.substring(dot + 1).trim() : "ok";
        Node n = byId.get(id);
        if (n == null) {
            return "没有节点「" + id + "」";
        }
        Res r = res.get(id);
        if (f.equals("done")) {
            return n.done && !n.skip ? "" : id + " 还没跑";
        }
        if (f.equals("skip")) {
            return n.skip ? "" : id + " 没跳过";
        }
        if (r == null) {
            return id + " 还没结果";
        }
        if (f.equals("ok")) {
            return r.ok ? "" : id + " 失败";
        }
        if (f.equals("fail")) {
            return r.ok ? id + " 成功了" : "";
        }
        if (f.startsWith("has:")) {
            String k = f.substring(4);
            return r.out.indexOf(k) >= 0 ? "" : id + " 里没有「" + k + "」";
        }
        if (f.startsWith("nothas:")) {
            String k = f.substring(7);
            return r.out.indexOf(k) < 0 ? "" : id + " 里有「" + k + "」";
        }
        if (f.startsWith("eq:")) {
            String k = f.substring(3);
            return r.out.trim().equals(k) ? "" : id + " 不等于「" + k + "」";
        }
        if (f.startsWith("ne:")) {
            String k = f.substring(3);
            return !r.out.trim().equals(k) ? "" : id + " 等于「" + k + "」";
        }
        if (f.startsWith("len>")) {
            int k = num(f.substring(4), 0, 100000000);
            return r.out.length() > k ? "" : id + " 太短";
        }
        if (f.startsWith("len<")) {
            int k = num(f.substring(4), 0, 100000000);
            return r.out.length() < k ? "" : id + " 太长";
        }
        return "不认识的判断「" + f + "」。能用：ok / fail / done / skip / has:文字 / nothas:文字 / eq:文字 / ne:文字 / len>数 / len<数";
    }

    static String oneLine(String s) {
        if (s == null) {
            return "";
        }
        return s.replace('\n', ' ').replace('\r', ' ').trim();
    }

    static String cut(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > n ? t.substring(0, n) + "…" : t;
    }

    static File dir(MainActivity c) {
        File d = new File(c.getFilesDir(), "flows");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static void save(MainActivity c, String name, String text) {
        FileOutputStream o = null;
        try {
            File f = new File(dir(c), safe(name) + ".txt");
            o = new FileOutputStream(f);
            o.write(text.getBytes("UTF-8"));
            o.flush();
        } catch (Throwable t) {
        } finally {
            if (o != null) { try { o.close(); } catch (Throwable x) { } }
        }
    }

    static String load(MainActivity c, String name) {
        try {
            File f = new File(dir(c), safe(name) + ".txt");
            if (!f.exists()) {
                return null;
            }
            InputStream in = null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try {
                in = new FileInputStream(f);
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0) {
                    bo.write(b, 0, n);
                }
                return new String(bo.toByteArray(), "UTF-8");
            } finally {
                if (in != null) {
                    try { in.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            return null;
        }
    }

    static String safe(String n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '-') {
                b.append(ch);
            }
        }
        String s = b.toString();
        return s.length() == 0 ? "flow" : s;
    }

    static String list(MainActivity c) {
        File d = dir(c);
        File[] fs = d.listFiles();
        if (fs == null || fs.length == 0) {
            return "还没有存过的流。写一个脚本再 <flow save=\"名字\">…</flow> 就存下来了。";
        }
        StringBuilder b = new StringBuilder("存过的流：\n");
        int k = 0;
        for (int i = 0; i < fs.length; i++) {
            if (!fs[i].getName().endsWith(".txt")) {
                continue;
            }
            k++;
            String nm = fs[i].getName().substring(0, fs[i].getName().length() - 4);
            b.append(k).append("、").append(nm).append("  ").append(fs[i].length()).append(" 字节\n");
        }
        b.append("跑：<flow run=\"名字\"/>  删：<flow del=\"名字\"/>");
        return b.toString();
    }

    static String del(MainActivity c, String name) {
        File f = new File(dir(c), safe(name) + ".txt");
        if (!f.exists()) {
            return "没有叫「" + name + "」的流";
        }
        boolean ok = f.delete();
        return ok ? "删掉了「" + name + "」" : "删不掉：" + f.getAbsolutePath();
    }
}
