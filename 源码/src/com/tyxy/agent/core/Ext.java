package com.tyxy.agent.core;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Ext {

    public static final String KIND_TOOL = "tool";
    public static final String KIND_JS = "js";

    public static final class Item {
        public String id = "";
        public String name = "";
        public String desc = "";
        public String kind = KIND_TOOL;
        public String target = "shell";
        public String host = "";
        public boolean enabled = true;
        public JSONObject cfg = new JSONObject();
        public long at = 0L;
    }

    private static File file(Context c) {
        File d = new File(c.getFilesDir(), "ext");
        if (!d.exists()) {
            d.mkdirs();
        }
        return new File(d, "items.json");
    }

    public static synchronized List<Item> list(Context c) {
        List<Item> out = new ArrayList<Item>();
        FileInputStream in = null;
        try {
            File f = file(c);
            if (!f.exists()) {
                return out;
            }
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            JSONArray a = new JSONArray(new String(bo.toByteArray(), "UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.id = o.optString("id");
                it.name = o.optString("name");
                it.desc = o.optString("desc");
                it.kind = o.optString("kind", KIND_TOOL);
                it.target = o.optString("target", "shell");
                it.host = o.optString("host");
                it.enabled = o.optBoolean("enabled", true);
                it.at = o.optLong("at", 0L);
                JSONObject cc = o.optJSONObject("cfg");
                it.cfg = cc == null ? new JSONObject() : cc;
                out.add(it);
            }
        } catch (Throwable t) {
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        return out;
    }

    private static synchronized void save(Context c, List<Item> l) {
        FileOutputStream fo = null;
        try {
            JSONArray a = new JSONArray();
            for (Item it : l) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("desc", it.desc);
                o.put("kind", it.kind);
                o.put("target", it.target);
                o.put("host", it.host);
                o.put("enabled", it.enabled);
                o.put("at", it.at);
                o.put("cfg", it.cfg);
                a.put(o);
            }
            fo = new FileOutputStream(file(c));
            fo.write(a.toString().getBytes("UTF-8"));
            fo.flush();
        } catch (Throwable t) {
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
    }

    public static Item get(Context c, String key) {
        if (key == null) {
            return null;
        }
        String k = key.trim();
        if (k.length() == 0) {
            return null;
        }
        for (Item it : list(c)) {
            if (it.id.equals(k) || it.name.equalsIgnoreCase(k)) {
                return it;
            }
        }
        return null;
    }

    public static Item toolByName(Context c, String name) {
        if (name == null) {
            return null;
        }
        String k = name.trim();
        for (Item it : list(c)) {
            if (KIND_TOOL.equals(it.kind) && it.enabled && it.name.equalsIgnoreCase(k)) {
                return it;
            }
        }
        return null;
    }

    public static List<Item> activeTools(Context c) {
        List<Item> out = new ArrayList<Item>();
        for (Item it : list(c)) {
            if (KIND_TOOL.equals(it.kind) && it.enabled) {
                out.add(it);
            }
        }
        return out;
    }

    public static String newId() {
        return "e" + Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1296), 36);
    }

    public static Item add(Context c, String name, String desc, String kind, String target, String host, JSONObject cfg) {
        List<Item> l = list(c);
        String nm = name == null ? "" : name.trim();
        for (Item old : l) {
            if (old.name.equalsIgnoreCase(nm)) {
                old.desc = desc == null ? "" : desc.trim();
                old.kind = kind == null ? KIND_TOOL : kind;
                old.target = target == null ? "shell" : target;
                old.host = host == null ? "" : host.trim();
                old.cfg = cfg == null ? new JSONObject() : cfg;
                old.at = System.currentTimeMillis();
                save(c, l);
                return old;
            }
        }
        Item it = new Item();
        it.id = newId();
        it.name = nm;
        it.desc = desc == null ? "" : desc.trim();
        it.kind = kind == null ? KIND_TOOL : kind;
        it.target = target == null ? "shell" : target;
        it.host = host == null ? "" : host.trim();
        it.enabled = true;
        it.cfg = cfg == null ? new JSONObject() : cfg;
        it.at = System.currentTimeMillis();
        l.add(it);
        save(c, l);
        return it;
    }

    public static void update(Context c, String id, String name, String desc, JSONObject cfg) {
        List<Item> l = list(c);
        for (Item it : l) {
            if (it.id.equals(id)) {
                if (name != null && name.trim().length() > 0) {
                    it.name = name.trim();
                }
                if (desc != null) {
                    it.desc = desc.trim();
                }
                if (cfg != null) {
                    it.cfg = cfg;
                }
                it.at = System.currentTimeMillis();
                save(c, l);
                return;
            }
        }
    }

    public static void remove(Context c, String id) {
        List<Item> l = list(c);
        List<Item> keep = new ArrayList<Item>();
        for (Item it : l) {
            if (!it.id.equals(id)) {
                keep.add(it);
            }
        }
        save(c, keep);
    }

    public static void setEnabled(Context c, String id, boolean on) {
        List<Item> l = list(c);
        for (Item it : l) {
            if (it.id.equals(id)) {
                it.enabled = on;
                save(c, l);
                return;
            }
        }
    }

    public static String activeJs(Context c, String host) {
        StringBuilder b = new StringBuilder();
        for (Item it : list(c)) {
            if (!KIND_JS.equals(it.kind) || !it.enabled) {
                continue;
            }
            if ("global".equals(it.target) || it.host.equalsIgnoreCase(host)) {
                String code = it.cfg.optString("code", "");
                if (code.length() > 0) {
                    b.append(code).append("\n;\n");
                }
            }
        }
        return b.toString();
    }

    public static String runTool(Context c, Item it, String body, Map<String, String> attrs) {
        if ("http".equals(it.target)) {
            return runHttp(it, body, attrs);
        }
        if ("js".equals(it.target)) {
            return runJs(it, body);
        }
        return runShell(it, body, attrs);
    }

    private static String runShell(Item it, String body, Map<String, String> attrs) {
        String cmd = body != null && body.trim().length() > 0 ? body.trim() : it.cfg.optString("cmd", "");
        if (attrs != null) {
            String a = attrs.get("cmd");
            if (a == null) {
                a = attrs.get("command");
            }
            if (a != null && a.trim().length() > 0) {
                cmd = a.trim();
            }
        }
        if (cmd.length() == 0) {
            return "这条自定义工具没有命令：在配置里填 cmd，或调用时把命令放标签正文。";
        }
        String via = attrs == null ? "" : attrs.get("via");
        com.tyxy.agent.Exec.R r = com.tyxy.agent.Exec.run(cmd, 25, via == null ? "" : via);
        String out = r.out == null ? "" : r.out.trim();
        if (out.length() > 6000) {
            out = out.substring(0, 6000) + "\n[输出过长已截断]";
        }
        return "exit=" + r.code + " via=" + r.via + "\n" + out;
    }

    private static String runHttp(Item it, String body, Map<String, String> attrs) {
        String url = it.cfg.optString("url", "");
        String method = it.cfg.optString("method", "GET");
        String hbody = it.cfg.optString("body", "");
        String type = it.cfg.optString("type", "application/json");
        Map<String, String> heads = new HashMap<String, String>();
        JSONObject hc = it.cfg.optJSONObject("heads");
        if (hc != null) {
            for (java.util.Iterator<String> k = hc.keys(); k.hasNext(); ) {
                String key = k.next();
                heads.put(key, hc.optString(key, ""));
            }
        }
        if (attrs != null) {
            String u = attrs.get("url");
            if (u != null && u.trim().length() > 0) {
                url = u.trim();
            }
            String m = attrs.get("method");
            if (m != null && m.trim().length() > 0) {
                method = m.trim();
            }
            String b = attrs.get("body");
            if (b != null && b.trim().length() > 0) {
                hbody = b;
            }
            String t = attrs.get("type");
            if (t != null && t.trim().length() > 0) {
                type = t.trim();
            }
        }
        if (body != null && body.trim().length() > 0) {
            hbody = body.trim();
        }
        return com.tyxy.agent.Net.http(url, method, hbody, type, heads);
    }

    private static String runJs(Item it, String body) {
        String code = body != null && body.trim().length() > 0 ? body.trim() : it.cfg.optString("code", "");
        if (code.length() == 0) {
            return "这条自定义工具没有脚本：在配置里填 code，或调用时把 JS 放标签正文。";
        }
        if (com.tyxy.agent.Agent.I == null) {
            return "代理还没初始化，网页还没起来，跑不了 JS。";
        }
        return com.tyxy.agent.Agent.I.readJs(code, 2000);
    }
}
