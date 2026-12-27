package com.tyxy.agent.core;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

public final class FlowGraph {

    public static final class Node {
        public String id = "";
        public String title = "";
        public String body = "";
        public String state = "idle";
        public String kind = "note";
        public String arg = "";
        public double x = 0;
        public double y = 0;

        public JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("title", title);
                o.put("body", body);
                o.put("state", state);
                o.put("kind", kind);
                o.put("arg", arg);
                o.put("x", x);
                o.put("y", y);
            } catch (Throwable t) {
            }
            return o;
        }

        public static Node of(JSONObject o) {
            Node n = new Node();
            if (o == null) {
                return n;
            }
            n.id = o.optString("id", "");
            n.title = o.optString("title", "");
            n.body = o.optString("body", "");
            n.state = o.optString("state", "idle");
            n.kind = o.optString("kind", "note");
            n.arg = o.optString("arg", "");
            n.x = o.optDouble("x", 0);
            n.y = o.optDouble("y", 0);
            return n;
        }

        public String stateText() {
            if ("working".equals(state)) {
                return "进行中";
            }
            if ("done".equals(state)) {
                return "已完成";
            }
            if ("paused".equals(state)) {
                return "已暂停";
            }
            if ("fail".equals(state)) {
                return "失败";
            }
            if (state != null && state.length() > 0 && !"idle".equals(state)) {
                return state;
            }
            return "待命";
        }
    }

    public static final class Edge {
        public String from = "";
        public String to = "";
        public String dir = "one";
        public String label = "";

        public JSONObject json() {
            JSONObject o = new JSONObject();
            try {
                o.put("from", from);
                o.put("to", to);
                o.put("dir", dir);
                o.put("label", label);
            } catch (Throwable t) {
            }
            return o;
        }

        public static Edge of(JSONObject o) {
            Edge e = new Edge();
            if (o == null) {
                return e;
            }
            e.from = o.optString("from", "");
            e.to = o.optString("to", "");
            e.dir = o.optString("dir", "one");
            e.label = o.optString("label", "");
            return e;
        }
    }

    public final String name;
    public final ArrayList<Node> nodes = new ArrayList<Node>();
    public final ArrayList<Edge> edges = new ArrayList<Edge>();
    public String lastError = "";

    public FlowGraph(String name) {
        this.name = name;
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "flows/graphs");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File file(Context c, String name) {
        return new File(dir(c), safe(name) + ".json");
    }

    public static FlowGraph load(Context c, String name) {
        FlowGraph g = new FlowGraph(name);
        File f = file(c, name);
        if (!f.exists()) {
            return g;
        }
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) {
                    bo.write(b, 0, n);
                }
                JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
                JSONArray na = o.optJSONArray("nodes");
                if (na != null) {
                    for (int i = 0; i < na.length(); i++) {
                        g.nodes.add(Node.of(na.optJSONObject(i)));
                    }
                }
                JSONArray ea = o.optJSONArray("edges");
                if (ea != null) {
                    for (int i = 0; i < ea.length(); i++) {
                        g.edges.add(Edge.of(ea.optJSONObject(i)));
                    }
                }
            } finally {
                try { in.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            g.lastError = t == null ? "unknown" : t.toString();
        }
        return g;
    }

    public String save(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("name", name);
            JSONArray na = new JSONArray();
            for (int i = 0; i < nodes.size(); i++) {
                na.put(nodes.get(i).json());
            }
            JSONArray ea = new JSONArray();
            for (int i = 0; i < edges.size(); i++) {
                ea.put(edges.get(i).json());
            }
            o.put("nodes", na);
            o.put("edges", ea);
            FileOutputStream fo = new FileOutputStream(file(c, name));
            try {
                fo.write(o.toString().getBytes("UTF-8"));
                fo.flush();
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
            return "已存图「" + name + "」，" + nodes.size() + " 节点 · " + edges.size() + " 连线";
        } catch (Throwable t) {
            return "保存失败：" + t;
        }
    }

    public static String del(Context c, String name) {
        File f = file(c, name);
        if (!f.exists()) {
            return "没有叫「" + name + "」的图";
        }
        return f.delete() ? "删掉了「" + name + "」" : "删不掉：" + f.getAbsolutePath();
    }

    public static ArrayList<String> list(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        File[] fs = dir(c).listFiles();
        if (fs == null) {
            return out;
        }
        for (int i = 0; i < fs.length; i++) {
            String nm = fs[i].getName();
            if (nm.endsWith(".json")) {
                out.add(nm.substring(0, nm.length() - 5));
            }
        }
        return out;
    }

    public Node node(String id) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id.equals(id)) {
                return nodes.get(i);
            }
        }
        return null;
    }

    public String resolveId(String s) {
        String q = s == null ? "" : s.trim();
        if (q.length() == 0) {
            return "";
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (n.id.equals(q)) {
                return n.id;
            }
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (n.id.equalsIgnoreCase(q)) {
                return n.id;
            }
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (n.title != null && n.title.trim().equalsIgnoreCase(q)) {
                return n.id;
            }
        }
        return q;
    }

    public String addNode(String id, String title, String body, String kind, String arg, String state) {
        return addNode(id, title, body, kind, arg, state, -1, -1);
    }

    static String normState(String s) {
        String v = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        if ("working".equals(v) || "done".equals(v) || "paused".equals(v) || "fail".equals(v)) {
            return v;
        }
        return "idle";
    }

    static String normKind(String k) {
        String v = k == null ? "" : k.trim().toLowerCase(Locale.ROOT);
        if ("exec".equals(v) || "cmd".equals(v) || "sh".equals(v)) {
            return "exec";
        }
        if ("link".equals(v) || "url".equals(v) || "open".equals(v) || "file".equals(v) || "folder".equals(v)) {
            return "link";
        }
        if ("app".equals(v) || "intent".equals(v)) {
            return "app";
        }
        if ("path".equals(v)) {
            return "path";
        }
        if ("settings".equals(v) || "config".equals(v)) {
            return "settings";
        }
        return "note";
    }

    public String addNode(String id, String title, String body, String kind, String arg, String state, double nx, double ny) {
        String nid = id == null || id.trim().length() == 0 ? "n" + Integer.toString(nodes.size() + 1) : id.trim();
        if (node(nid) != null) {
            return "编号「" + nid + "」已存在";
        }
        Node n = new Node();
        n.id = nid;
        n.title = title == null ? "" : title.trim();
        n.body = body == null ? "" : body.trim();
        n.kind = normKind(kind);
        n.arg = arg == null ? "" : arg.trim();
        n.state = normState(state);
        int idx = nodes.size();
        n.x = nx >= 0 ? nx : (idx % 3) * 190.0;
        n.y = ny >= 0 ? ny : (idx / 3) * 130.0;
        nodes.add(n);
        return "已加节点 " + nid;
    }

    public boolean allZeroPos() {
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (n.x != 0 || n.y != 0) return false;
        }
        return true;
    }

    public void layoutColumns() {
        int n = nodes.size();
        if (n == 0) {
            return;
        }
        int[] indeg = new int[n];
        int[][] adj = new int[n][0];
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            int a = indexOf(e.from);
            int b = indexOf(e.to);
            if (a < 0 || b < 0 || a == b) {
                continue;
            }
            indeg[b]++;
            int[] na = adj[a];
            int[] nb = new int[na.length + 1];
            System.arraycopy(na, 0, nb, 0, na.length);
            nb[na.length] = b;
            adj[a] = nb;
        }
        int[] level = new int[n];
        java.util.Arrays.fill(level, -1);
        java.util.LinkedList<Integer> q = new java.util.LinkedList<Integer>();
        for (int i = 0; i < n; i++) {
            if (indeg[i] == 0) {
                level[i] = 0;
                q.add(i);
            }
        }
        while (!q.isEmpty()) {
            int cur = q.removeFirst();
            for (int k = 0; k < adj[cur].length; k++) {
                int nx = adj[cur][k];
                if (level[nx] < level[cur] + 1) {
                    level[nx] = level[cur] + 1;
                }
                if (--indeg[nx] <= 0) {
                    q.add(nx);
                }
            }
        }
        int maxLv = 0;
        for (int i = 0; i < n; i++) {
            if (level[i] < 0) {
                level[i] = 0;
            }
            maxLv = Math.max(maxLv, level[i]);
        }
        int[] count = new int[maxLv + 1];
        for (int i = 0; i < n; i++) {
            count[level[i]]++;
        }
        int[] cursor = new int[maxLv + 1];
        double colGap = 190.0;
        double rowGap = 120.0;
        for (int i = 0; i < n; i++) {
            int lv = level[i];
            Node node = nodes.get(i);
            node.x = lv * colGap;
            node.y = cursor[lv] * rowGap;
            cursor[lv]++;
        }
    }

    int indexOf(String id) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id.equals(id)) {
                return i;
            }
        }
        return -1;
    }

    public String updNode(String id, String title, String body, String kind, String arg, String state) {
        Node n = node(id);
        if (n == null) {
            return "没有节点「" + id + "」";
        }
        if (title != null) {
            n.title = title.trim();
        }
        if (body != null) {
            n.body = body.trim();
        }
        if (kind != null && kind.trim().length() > 0) {
            n.kind = normKind(kind);
        }
        if (arg != null) {
            n.arg = arg.trim();
        }
        if (state != null && state.trim().length() > 0) {
            n.state = normState(state);
        }
        return "已改节点 " + id;
    }

    public String delNode(String id) {
        Node n = node(id);
        if (n == null) {
            return "没有节点「" + id + "」";
        }
        nodes.remove(n);
        ArrayList<Edge> keep = new ArrayList<Edge>();
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            if (!e.from.equals(id) && !e.to.equals(id)) {
                keep.add(e);
            }
        }
        edges.clear();
        edges.addAll(keep);
        return "已删节点 " + id + "（相关连线一并清掉）";
    }

    public String addEdge(String from, String to, String dir, String label) {
        String f = resolveId(from);
        String t = resolveId(to);
        if (node(f) == null || node(t) == null) {
            return "起点或终点节点不存在：" + (from == null ? "" : from.trim()) + " → " + (to == null ? "" : to.trim());
        }
        if (f.equals(t)) {
            return "起点和终点是同一个节点，不用连";
        }
        String d = "bi".equals(dir) ? "bi" : "one";
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            if (e.from.equals(f) && e.to.equals(t) && e.dir.equals(d)) {
                if (label != null && label.trim().length() > 0) {
                    e.label = label.trim();
                }
                return "这条连线已存在";
            }
        }
        Edge e = new Edge();
        e.from = f;
        e.to = t;
        e.dir = d;
        e.label = label == null ? "" : label.trim();
        edges.add(e);
        return "已连 " + f + (e.dir.equals("bi") ? " ⇄ " : " → ") + t;
    }

    public String delEdge(String from, String to) {
        String f = resolveId(from);
        String t = resolveId(to);
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            boolean one = e.from.equals(f) && e.to.equals(t);
            boolean bi = "bi".equals(e.dir) && e.from.equals(t) && e.to.equals(f);
            if (one || bi) {
                edges.remove(i);
                return "已删连线 " + f + " → " + t;
            }
        }
        return "没有这条连线";
    }

    public String toText() {
        LinkedHashMap<String, Node> map = new LinkedHashMap<String, Node>();
        for (int i = 0; i < nodes.size(); i++) {
            map.put(nodes.get(i).id, nodes.get(i));
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            String tool = toolOf(n);
            b.append(n.id).append(": ").append(tool);
            if (n.arg.length() > 0) {
                b.append(" p=\"").append(escape(n.arg)).append("\"");
            }
            ArrayList<String> after = new ArrayList<String>();
            for (int k = 0; k < edges.size(); k++) {
                if (edges.get(k).from.equals(n.id)) {
                    after.add(edges.get(k).to);
                }
            }
            if (after.size() > 0) {
                b.append(" | after=").append(join(after));
            }
            b.append("\n");
        }
        return b.toString();
    }

    static String toolOf(Node n) {
        if (n.kind == null) {
            return "memo";
        }
        if ("exec".equals(n.kind) || "cmd".equals(n.kind) || "sh".equals(n.kind)) {
            return "exec";
        }
        if ("link".equals(n.kind) || "url".equals(n.kind) || "open".equals(n.kind)) {
            return "open";
        }
        if ("app".equals(n.kind) || "intent".equals(n.kind)) {
            return "intent";
        }
        if ("path".equals(n.kind) || "file".equals(n.kind) || "folder".equals(n.kind)) {
            return "open";
        }
        if ("settings".equals(n.kind) || "config".equals(n.kind)) {
            return "setting";
        }
        return "memo";
    }

    public String describe() {
        StringBuilder b = new StringBuilder();
        b.append("图「").append(name).append("」：").append(nodes.size()).append(" 节点 · ").append(edges.size()).append(" 连线\n");
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            b.append("· ").append(n.id).append("｜").append(n.title.length() > 0 ? n.title : n.kind)
                    .append("｜").append(n.stateText());
            if (n.body.length() > 0) {
                b.append("\n  ").append(n.body.length() > 80 ? n.body.substring(0, 80) + "…" : n.body);
            }
            b.append('\n');
        }
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            b.append("  ").append(e.from).append(e.dir.equals("bi") ? " ⇄ " : " → ").append(e.to);
            if (e.label.length() > 0) {
                b.append("（").append(e.label).append("）");
            }
            b.append('\n');
        }
        return b.toString();
    }

    static String join(ArrayList<String> l) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) {
                b.append(",");
            }
            b.append(l.get(i));
        }
        return b.toString();
    }

    static String escape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    static String safe(String n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '_' || ch == '-') {
                b.append(ch);
            } else {
                b.append('_').append(Integer.toHexString(ch));
            }
        }
        String s = b.toString();
        return s.length() == 0 ? "graph" : s;
    }
}
