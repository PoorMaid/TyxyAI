package com.tyxy.agent.core;

import com.tyxy.agent.Exec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Term {

    public static final class T {
        public String id;
        public String name;
        public String cwd = "";
        public final Map<String, String> env = new HashMap<String, String>();
        public final List<String> history = new ArrayList<String>();
        public final StringBuilder buf = new StringBuilder();
        public long at;
    }

    static final List<T> SESS = new ArrayList<T>();
    static int seq = 0;
    static final int MAX = 24000;
    static final int MAX_SESS = 32;
    public static final String DEFAULT_ID = "default";

    public static synchronized List<T> list() {
        ArrayList<T> out = new ArrayList<T>();
        for (T t : SESS) {
            out.add(t);
        }
        return out;
    }

    public static synchronized T newSess(String name) {
        T t = new T();
        seq++;
        t.id = "t" + seq;
        t.name = name == null || name.trim().length() == 0 ? "终端 " + seq : name.trim();
        t.at = System.currentTimeMillis();
        SESS.add(t);
        while (SESS.size() > MAX_SESS) {
            T oldest = SESS.get(0);
            long at = oldest.at;
            int idx = 0;
            for (int i = 1; i < SESS.size(); i++) {
                if (SESS.get(i).at < at) { at = SESS.get(i).at; idx = i; }
            }
            SESS.remove(idx);
        }
        append(t, "蜥蜴 AI 终端 · " + t.name + "（会话 " + t.id + "）\n命令在本机直接执行，输出在下面。输入 exit 关闭本会话。\n\n");
        return t;
    }

    public static synchronized T get(String id) {
        if (id == null) {
            return null;
        }
        for (T t : SESS) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }

    public static synchronized String del(String id) {
        T t = get(id);
        if (t == null) {
            return "没有这个会话：" + id;
        }
        SESS.remove(t);
        return "已关闭 " + t.name;
    }

    public static synchronized T ensure(String id) {
        T t = get(id);
        if (t == null) {
            boolean def = DEFAULT_ID.equals(id);
            t = newSess(def ? "默认终端" : null);
            if (def) {
                t.id = DEFAULT_ID;
            }
        }
        return t;
    }

    public static synchronized String history(String id) {
        T t = get(id);
        if (t == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < t.history.size(); i++) {
            b.append(i).append(" ").append(t.history.get(i)).append("\n");
        }
        return b.toString();
    }

    public static String run(String id, String cmd) {
        return run(id, cmd, 30);
    }

    public static String run(String id, String cmd, int timeoutSec) {
        if (cmd == null || cmd.trim().length() == 0) {
            return "";
        }
        if (id == null || id.trim().length() == 0) {
            id = DEFAULT_ID;
        }
        final T t = ensure(id);
        String line = cmd.trim();
        if (line.equals("exit") || line.equals("quit")) {
            return del(t.id);
        }
        if (line.startsWith("cd ")) {
            return cd(t, line.substring(3).trim());
        }
        if (line.equals("env") || line.equals("env -0") || line.equals("printenv")) {
            return envList(t);
        }
        if (line.startsWith("unset ")) {
            return unset(t, line.substring(6).trim());
        }
        if (line.equals("pwd")) {
            return t.cwd.length() == 0 ? "当前目录（继承登录 shell）" : t.cwd;
        }
        if (line.startsWith("export ")) {
            return export(t, line.substring(6).trim());
        }
        final String cwd;
        final Map<String, String> env;
        synchronized (t) {
            cwd = t.cwd;
            env = new HashMap<String, String>(t.env);
            t.history.add(line);
            if (t.history.size() > 200) {
                t.history.remove(0);
            }
        }
        String prefix = buildPrefix(cwd, env);
        append(t, "$ " + line + "\n");
        int to = timeoutSec <= 0 ? 30 : Math.min(timeoutSec, 300);
        Exec.R r = Exec.run(prefix + line, to, "");
        String out = r == null ? "（无返回）" : (r.out == null ? "" : r.out);
        append(t, out);
        if (out.length() == 0) {
            append(t, "（无输出，退出码 " + (r == null ? -1 : r.code) + "）\n");
        } else if (!out.endsWith("\n")) {
            append(t, "\n");
        }
        return out;
    }

    static String cd(T t, String dir) {
        if (dir.length() == 0) {
            return "cd 要带目录";
        }
        String q = dir.replace("'", "'\\''");
        String base = t.cwd;
        String chain = (base.length() > 0 ? "cd '" + base.replace("'", "'\\''") + "' && " : "") + "cd '" + q + "' && pwd";
        Exec.R r = Exec.run(chain, 8, "");
        String pwd = r == null ? "" : (r.out == null ? "" : r.out.trim());
        if (r == null || r.code != 0 || pwd.length() == 0) {
            append(t, "$ cd " + dir + "\n");
            append(t, "目录进不去：" + (r == null ? "无返回" : r.out) + "\n");
            return "目录进不去：" + dir;
        }
        synchronized (t) {
            t.cwd = pwd;
            t.history.add("cd " + dir);
        }
        append(t, "$ cd " + dir + "\n" + pwd + "\n");
        return "已切到 " + pwd;
    }

    static String export(T t, String spec) {
        int eq = spec.indexOf('=');
        if (eq <= 0) {
            return "export 写法：export 名字=值";
        }
        String k = spec.substring(0, eq).trim();
        String v = spec.substring(eq + 1).trim();
        if (!isName(k)) {
            return "变量名不合法：" + k + "（只能用字母、数字、下划线，且不能以数字开头）";
        }
        synchronized (t) {
            t.env.put(k, v);
            t.history.add("export " + k + "=" + v);
        }
        append(t, "$ export " + k + "=" + v + "\n");
        return "已设 " + k + "=" + v;
    }

    static String unset(T t, String name) {
        String k = name.trim();
        if (!isName(k)) {
            return "变量名不合法：" + k;
        }
        boolean had;
        synchronized (t) {
            had = t.env.remove(k) != null;
            t.history.add("unset " + k);
        }
        append(t, "$ unset " + k + "\n");
        return had ? "已移除 " + k : "会话里没有这个变量：" + k;
    }

    static String envList(T t) {
        StringBuilder b = new StringBuilder();
        synchronized (t) {
            if (t.env.isEmpty()) {
                b.append("会话还没设自定义环境变量（登录 shell 自带的这里不显示）");
            } else {
                for (Map.Entry<String, String> e : t.env.entrySet()) {
                    b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
                }
            }
        }
        append(t, "$ env\n");
        append(t, b.toString());
        return b.toString().trim();
    }

    static boolean isName(String k) {
        if (k == null || k.length() == 0) {
            return false;
        }
        char c0 = k.charAt(0);
        if (Character.isDigit(c0) || (!Character.isLetter(c0) && c0 != '_')) {
            return false;
        }
        for (int i = 1; i < k.length(); i++) {
            char c = k.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return false;
            }
        }
        return true;
    }

    static String buildPrefix(String cwd, Map<String, String> env) {
        StringBuilder p = new StringBuilder();
        if (cwd.length() > 0) {
            p.append("cd '").append(cwd.replace("'", "'\\''")).append("' && ");
        }
        if (!env.isEmpty()) {
            for (Map.Entry<String, String> e : env.entrySet()) {
                p.append("export ").append(e.getKey()).append("='")
                        .append(e.getValue().replace("'", "'\\''")).append("'; ");
            }
        }
        return p.toString();
    }

    static void append(T t, String s) {
        if (s == null) {
            return;
        }
        synchronized (t) {
            t.buf.append(s);
            if (t.buf.length() > MAX) {
                t.buf.delete(0, t.buf.length() - MAX);
            }
        }
    }

    public static synchronized String clear(String id) {
        T t = get(id);
        if (t == null) {
            return "没有这个会话：" + id;
        }
        synchronized (t) {
            t.buf.setLength(0);
            t.env.clear();
            t.history.clear();
        }
        return "已清空 " + t.name;
    }
}
