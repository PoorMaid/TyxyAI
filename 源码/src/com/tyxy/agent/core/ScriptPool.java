package com.tyxy.agent.core;

import android.content.Context;

import org.json.JSONObject;
import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ScriptPool {

    public static final String BASE = "base";

    public static final class Meta {
        public String id = "";
        public String name = "";
        public String desc = "";
        public String version = "";
        public String author = "";
        public String upUrl = "";
        public java.util.List<String> sites = new ArrayList<String>();
        public long at = 0L;
        public int agentLines = 0;
        public int webcoreLines = 0;
        public int bound = 0;
        public boolean base = false;
    }

    private static byte[] baseAgent;
    private static byte[] baseWebcore;
    private static byte[] baseMini;

    private static File rootDir(Context c) {
        File f = new File(c.getFilesDir(), "scripts");
        if (!f.exists()) {
            f.mkdirs();
        }
        return f;
    }

    public static boolean exists(Context c, String id) {
        if (c == null || id == null || id.length() == 0) {
            return false;
        }
        if (BASE.equals(id)) {
            return true;
        }
        return new File(rootDir(c), id).isDirectory();
    }

    public static synchronized String readAsset(Context c, String asset) {
        try {
            byte[] cached = null;
            if ("agent.js".equals(asset)) {
                cached = baseAgent;
            } else if ("webcore.js".equals(asset)) {
                cached = baseWebcore;
            } else if ("webmini.js".equals(asset)) {
                cached = baseMini;
            }
            if (cached != null) {
                return new String(cached, "UTF-8");
            }
            InputStream in = c.getAssets().open(asset);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            in.close();
            byte[] all = bo.toByteArray();
            if ("agent.js".equals(asset)) {
                baseAgent = all;
            } else if ("webcore.js".equals(asset)) {
                baseWebcore = all;
            } else if ("webmini.js".equals(asset)) {
                baseMini = all;
            }
            return new String(all, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static File partFile(Context c, String id, String part) {
        return new File(new File(rootDir(c), id), part + ".js");
    }

    private static File partDir(Context c, String id, String part) {
        return new File(new File(rootDir(c), id), part);
    }

    static String safePartFile(String raw) {
        if (raw == null) {
            return "";
        }
        String r = raw.trim();
        if (r.length() == 0 || r.length() > 60) {
            return "";
        }
        if (r.indexOf('/') >= 0 || r.indexOf('\\') >= 0 || r.startsWith(".") || ".".equals(r)) {
            return "";
        }
        if (!r.matches("[A-Za-z0-9_.-]+")) {
            return "";
        }
        return r;
    }

    public static List<String> listParts(Context c, String id, String part) {
        List<String> out = new ArrayList<String>();
        if (c == null || id == null || BASE.equals(id) || !exists(c, id)) {
            return out;
        }
        File d = partDir(c, id, part);
        File[] fs = d.listFiles();
        if (fs != null) {
            java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].isFile() && fs[i].getName().endsWith(".js")) {
                    out.add(fs[i].getName());
                }
            }
        }
        File legacy = partFile(c, id, part);
        if (legacy.exists() && legacy.length() > 0) {
            out.add(0, part + ".js");
        }
        return out;
    }

    public static String readPartFile(Context c, String id, String part, String file) {
        String fn = safePartFile(file);
        if (fn.length() == 0) {
            return "";
        }
        if (fn.equals(part + ".js")) {
            return readLegacy(c, id, part);
        }
        File f = new File(partDir(c, id, part), fn);
        if (!f.exists()) {
            return "";
        }
        return readText(f);
    }

    private static String readLegacy(Context c, String id, String part) {
        File f = partFile(c, id, part);
        if (!f.exists() || f.length() == 0) {
            return readAsset(c, "agent.js".equals(part + ".js") ? "agent.js" : "webcore.js");
        }
        String t = readText(f);
        return t.length() == 0 ? readAsset(c, "agent.js".equals(part + ".js") ? "agent.js" : "webcore.js") : t;
    }

    private static String readText(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            in.close();
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String readMerged(Context c, String id, String part, String asset) {
        if (BASE.equals(id) || !exists(c, id)) {
            return readAsset(c, asset);
        }
        File d = partDir(c, id, part);
        File[] fs = d.listFiles();
        boolean hasDir = d.exists();
        if (fs != null) {
            java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getName().compareTo(b.getName());
                }
            });
            StringBuilder b = new StringBuilder();
            boolean any = false;
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].isFile() && fs[i].getName().endsWith(".js")) {
                    String t = readText(fs[i]);
                    if (t.length() > 0) {
                        b.append(t).append("\n;\n");
                        any = true;
                    }
                }
            }
            if (any) {
                return b.toString();
            }
        }
        String legacy = readLegacy(c, id, part);
        return legacy.length() == 0 ? readAsset(c, asset) : legacy;
    }

    private static String readPart(Context c, String id, String part, String asset) {
        return readMerged(c, id, part, asset);
    }

    public static String readAgent(Context c, String id) {
        return readPart(c, id, "agent", "agent.js");
    }

    public static String readWebcore(Context c, String id) {
        return readPart(c, id, "webcore", "webcore.js");
    }

    public static String readMini(Context c) {
        return readAsset(c, "webmini.js");
    }

    public static String newId() {
        return "s" + Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1296), 36);
    }

    public static synchronized Meta create(Context c, String name, String desc) {
        if (c == null) {
            return null;
        }
        String id = newId();
        File d = new File(rootDir(c), id);
        if (!d.mkdirs()) {
            return null;
        }
        String nm = name == null || name.trim().length() == 0 ? "新脚本池" : name.trim();
        Meta m = new Meta();
        m.id = id;
        m.name = nm.length() > 30 ? nm.substring(0, 30) : nm;
        m.desc = desc == null ? "" : desc.trim();
        m.at = System.currentTimeMillis();
        writePartFile(c, id, "agent", "01-base.js", readAsset(c, "agent.js"));
        writePartFile(c, id, "webcore", "01-base.js", readAsset(c, "webcore.js"));
        saveMeta(c, m);
        return m;
    }

    private static void saveMeta(Context c, Meta m) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", m.id);
            o.put("name", m.name);
            o.put("desc", m.desc);
            o.put("version", m.version);
            o.put("author", m.author);
            o.put("upUrl", m.upUrl);
            JSONArray arr = new JSONArray();
            if (m.sites != null) {
                for (int i = 0; i < m.sites.size(); i++) {
                    String s = m.sites.get(i);
                    if (s != null && s.trim().length() > 0) {
                        arr.put(s.trim());
                    }
                }
            }
            o.put("sites", arr);
            o.put("at", m.at);
            File dir = new File(rootDir(c), m.id);
            File old = new File(dir, "meta.json");
            FileOutputStream fo = new FileOutputStream(new File(dir, "config.json"));
            fo.write(o.toString().getBytes("UTF-8"));
            fo.flush();
            fo.close();
            if (old.exists()) {
                old.delete();
            }
        } catch (Throwable t) {
        }
    }

    public static void rename(Context c, String id, String name) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id)) {
            return;
        }
        String nm = name == null || name.trim().length() == 0 ? m.name : name.trim();
        m.name = nm.length() > 30 ? nm.substring(0, 30) : nm;
        m.at = System.currentTimeMillis();
        saveMeta(c, m);
    }

    public static void setDesc(Context c, String id, String desc) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id)) {
            return;
        }
        m.desc = desc == null ? "" : desc.trim();
        m.at = System.currentTimeMillis();
        saveMeta(c, m);
    }

    public static void setMeta(Context c, String id, String name, String desc, String version,
            String author, String upUrl, String sitesCsv) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id)) {
            return;
        }
        if (name != null && name.trim().length() > 0) {
            m.name = name.trim().length() > 30 ? name.trim().substring(0, 30) : name.trim();
        }
        if (desc != null) {
            m.desc = desc.trim();
        }
        if (version != null) {
            m.version = version.trim();
        }
        if (author != null) {
            m.author = author.trim();
        }
        if (upUrl != null) {
            m.upUrl = upUrl.trim();
        }
        m.sites = new ArrayList<String>();
        if (sitesCsv != null) {
            String[] ps = sitesCsv.split("[,，\\n]");
            for (int i = 0; i < ps.length; i++) {
                String s = ps[i] == null ? "" : ps[i].trim();
                if (s.length() > 0) {
                    m.sites.add(s);
                }
            }
        }
        m.at = System.currentTimeMillis();
        saveMeta(c, m);
    }

    public static java.util.List<String> matchHosts(Context c, String id) {
        java.util.List<String> out = new ArrayList<String>();
        Meta m = meta(c, id);
        if (m == null || m.sites == null) {
            return out;
        }
        com.tyxy.agent.Site[] all = com.tyxy.agent.Site.all();
        for (int i = 0; i < m.sites.size(); i++) {
            String want = m.sites.get(i) == null ? "" : m.sites.get(i).trim().toLowerCase(Locale.ROOT);
            if (want.length() == 0) {
                continue;
            }
            String host = com.tyxy.agent.Site.host(want.startsWith("http") ? want : "https://" + want);
            boolean hit = false;
            for (int k = 0; k < all.length; k++) {
                com.tyxy.agent.Site s = all[k];
                if (com.tyxy.agent.Site.host(s.home).equals(host) || sameAlt(host, s.alt)) {
                    hit = true;
                    break;
                }
            }
            if (!hit && !out.contains(host)) {
                out.add(host);
            }
        }
        return out;
    }

    static boolean sameAlt(String host, String[] alt) {
        if (alt == null) {
            return false;
        }
        for (int i = 0; i < alt.length; i++) {
            String a = com.tyxy.agent.Site.host(alt[i]);
            if (host.equals(a) || host.endsWith("." + a) || a.endsWith("." + host)) {
                return true;
            }
        }
        return false;
    }

    public static String bindAll(Context c, String id) {
        Meta m = meta(c, id);
        if (m == null) {
            return "没有这个脚本集：" + id;
        }
        java.util.List<String> hosts = matchHosts(c, id);
        if (hosts.size() == 0) {
            return "这个集没登记适用站点，先在说明里写站点域名。";
        }
        StringBuilder bound = new StringBuilder();
        int n = 0;
        for (int i = 0; i < hosts.size(); i++) {
            String h = hosts.get(i);
            String prev = bindOf(c, h);
            if (!BASE.equals(prev) && !prev.equals(id)) {
                continue;
            }
            bind(c, h, id);
            if (bound.length() > 0) {
                bound.append(", ");
            }
            bound.append(h);
            n++;
        }
        return "已挂载 " + n + " 站：" + bound.toString();
    }

    public static String unbind(Context c, String host) {
        String h = com.tyxy.agent.Site.host(host == null ? "" : host);
        if (h.length() == 0) {
            return "要给站点";
        }
        String prev = bindOf(c, h);
        if (BASE.equals(prev)) {
            return "这站本来就用基础脚本，不用卸。";
        }
        bind(c, h, BASE);
        return "已卸下 " + h + " 的脚本集，回到基础脚本。";
    }

    public static boolean writePart(Context c, String id, String part, String text) {
        return writePartFile(c, id, part, "01-custom.js", text);
    }

    public static boolean writePartFile(Context c, String id, String part, String file, String text) {
        if (c == null || !exists(c, id) || BASE.equals(id)) {
            return false;
        }
        if (!"agent".equals(part) && !"webcore".equals(part)) {
            return false;
        }
        String fn = safePartFile(file);
        if (fn.length() == 0) {
            return false;
        }
        if (text == null) {
            text = "";
        }
        if (text.length() > 300000) {
            text = text.substring(0, 300000);
        }
        try {
            File d = partDir(c, id, part);
            if (!d.exists()) {
                d.mkdirs();
            }
            FileOutputStream fo = new FileOutputStream(new File(d, fn));
            fo.write(text.getBytes("UTF-8"));
            fo.flush();
            fo.close();
            Meta m = meta(c, id);
            if (m != null) {
                m.at = System.currentTimeMillis();
                saveMeta(c, m);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean delPartFile(Context c, String id, String part, String file) {
        if (c == null || !exists(c, id) || BASE.equals(id)) {
            return false;
        }
        String fn = safePartFile(file);
        if (fn.length() == 0) {
            return false;
        }
        if (fn.equals(part + ".js")) {
            return false;
        }
        File f = new File(partDir(c, id, part), fn);
        if (!f.exists()) {
            return false;
        }
        return f.delete();
    }

    public static boolean appendPart(Context c, String id, String part, String text) {
        if (c == null || !exists(c, id) || BASE.equals(id) || text == null) {
            return false;
        }
        if (!"agent".equals(part) && !"webcore".equals(part)) {
            return false;
        }
        String old = readPartFile(c, id, part, "01-custom.js");
        if (old.length() == 0) {
            old = readLegacy(c, id, part);
        }
        return writePartFile(c, id, part, "01-custom.js", old + "\n" + text);
    }

    public static synchronized void remove(Context c, String id) {
        if (c == null || id == null || BASE.equals(id) || !exists(c, id)) {
            return;
        }
        File d = new File(rootDir(c), id);
        File[] fs = d.listFiles();
        if (fs != null) {
            for (int i = 0; i < fs.length; i++) {
                fs[i].delete();
            }
        }
        d.delete();
        try {
            JSONObject o = new JSONObject(com.tyxy.agent.Cfg.scriptBindJson(c));
            JSONArray keys = o.names();
            JSONArray del = new JSONArray();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String k = keys.getString(i);
                    if (id.equals(o.optString(k, ""))) {
                        del.put(k);
                    }
                }
            }
            for (int i = 0; i < del.length(); i++) {
                o.remove(del.getString(i));
            }
            com.tyxy.agent.Cfg.scriptBindSet(c, o.toString());
        } catch (Throwable t) {
        }
    }

    private static JSONObject bindObj(Context c) {
        try {
            return new JSONObject(com.tyxy.agent.Cfg.scriptBindJson(c));
        } catch (Throwable t) {
            return new JSONObject();
        }
    }

    public static String bindOf(Context c, String host) {
        if (c == null || host == null || host.trim().length() == 0) {
            return BASE;
        }
        String id = "";
        try {
            JSONObject o = bindObj(c);
            id = o.optString(com.tyxy.agent.Site.host(host), "");
        } catch (Throwable t) {
            id = "";
        }
        if (id.length() == 0 || !exists(c, id)) {
            return BASE;
        }
        return id;
    }

    public static void bind(Context c, String host, String id) {
        if (c == null || host == null || host.trim().length() == 0) {
            return;
        }
        String h = com.tyxy.agent.Site.host(host);
        if (h.length() == 0) {
            return;
        }
        try {
            JSONObject o = bindObj(c);
            if (id == null || id.length() == 0 || BASE.equals(id)) {
                o.remove(h);
            } else {
                if (!exists(c, id)) {
                    return;
                }
                o.put(h, id);
            }
            com.tyxy.agent.Cfg.scriptBindSet(c, o.toString());
        } catch (Throwable t) {
        }
    }

    public static List<String> boundHosts(Context c, String id) {
        List<String> out = new ArrayList<String>();
        if (c == null || id == null) {
            return out;
        }
        try {
            JSONObject o = bindObj(c);
            JSONArray keys = o.names();
            if (keys != null) {
                for (int i = 0; i < keys.length(); i++) {
                    String k = keys.getString(i);
                    if (id.equals(o.optString(k, ""))) {
                        out.add(k);
                    }
                }
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static String updateFromUrl(Context c, String id) {
        Meta m = meta(c, id);
        if (m == null) {
            return "没有这个脚本集：" + id;
        }
        if (BASE.equals(id)) {
            return "基础集随安装包下发，不能联网更新。";
        }
        if (m.upUrl == null || m.upUrl.trim().length() == 0) {
            return "这个集没填更新链接，先在说明里登记 upUrl。";
        }
        String url = m.upUrl.trim();
        byte[] bytes = downloadBytes(url, 3);
        if (bytes == null) {
            return "更新链接下载失败（已重试多次）：" + url;
        }
        File tmp = new File(c.getFilesDir(), "dl_" + id + ".tmp");
        String result;
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(tmp);
            fo.write(bytes);
            fo.flush();
            fo.close();
            boolean isZip = url.toLowerCase(Locale.ROOT).endsWith(".zip") || bytes.length > 4
                    && (bytes[0] == 0x50 && bytes[1] == 0x4b);
            if (isZip) {
                result = applyZip(c, id, tmp, m);
            } else {
                String text = new String(bytes, "UTF-8");
                String fn = url.toLowerCase(Locale.ROOT).endsWith("webcore.js") ? "webcore" : "agent";
                String file = "01-update.js";
                writePartFile(c, id, fn, file, text);
                result = "已按更新链接覆盖脚本（" + fn + "）。";
            }
            tmp.delete();
            return result;
        } catch (Throwable t) {
            return "解析更新内容失败：" + t;
        }
    }

    static String applyZip(Context c, String id, File zip, Meta local) {
        ZipFile zf = null;
        try {
            zf = new ZipFile(zip);
            JSONObject remoteCfg = null;
            java.util.ArrayList<ZipEntry> entries = new java.util.ArrayList<ZipEntry>();
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) {
                    entries.add(e);
                }
            }
            for (int i = 0; i < entries.size(); i++) {
                ZipEntry e = entries.get(i);
                String nm = e.getName().toLowerCase(Locale.ROOT);
                if (nm.endsWith("config.json") || nm.endsWith("meta.json")) {
                    InputStream in = zf.getInputStream(e);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                    in.close();
                    try {
                        remoteCfg = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
                    } catch (Throwable t) {
                    }
                    break;
                }
            }
            String rv = remoteCfg == null ? "" : remoteCfg.optString("version", "");
            if (rv.length() > 0 && rv.equals(local.version)) {
                return "已是最新 v" + rv + "，不用覆盖。";
            }
            int wrote = 0;
            for (int i = 0; i < entries.size(); i++) {
                ZipEntry e = entries.get(i);
                String nm = e.getName();
                int slash = nm.lastIndexOf('/');
                String fn = slash >= 0 ? nm.substring(slash + 1) : nm;
                if (fn.length() == 0) {
                    continue;
                }
                if (fn.equals("config.json") || fn.equals("meta.json")) {
                    continue;
                }
                InputStream in = zf.getInputStream(e);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) > 0) {
                    bo.write(b, 0, n);
                }
                in.close();
                String part = nm.toLowerCase(Locale.ROOT).contains("webcore") ? "webcore" : "agent";
                writePartFile(c, id, part, fn, new String(bo.toByteArray(), "UTF-8"));
                wrote++;
            }
            if (remoteCfg != null) {
                local.version = remoteCfg.optString("version", local.version);
                if (remoteCfg.has("name")) {
                    local.name = remoteCfg.optString("name", local.name);
                }
                if (remoteCfg.has("author")) {
                    local.author = remoteCfg.optString("author", local.author);
                }
                JSONArray sa = remoteCfg.optJSONArray("sites");
                if (sa != null) {
                    local.sites = new ArrayList<String>();
                    for (int i = 0; i < sa.length(); i++) {
                        String s = sa.optString(i, "").trim();
                        if (s.length() > 0) {
                            local.sites.add(s);
                        }
                    }
                }
                saveMeta(c, local);
            }
            return "已更新 " + wrote + " 个脚本文件" + (rv.length() > 0 ? "，新版本 v" + rv : "") + "。";
        } catch (Throwable t) {
            return "解压更新包失败：" + t;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    static byte[] downloadBytes(String url, int retry) {
        java.net.URL u;
        try {
            u = new java.net.URL(url);
        } catch (Throwable t) {
            return null;
        }
        for (int attempt = 0; attempt < retry; attempt++) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(20000);
                conn.setRequestProperty("User-Agent", "tyxy-agent");
                int code = conn.getResponseCode();
                if (code == 200) {
                    InputStream in = conn.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                    in.close();
                    return bo.toByteArray();
                }
            } catch (Throwable t) {
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable t) {
                    }
                }
            }
        }
        return null;
    }

    public static String updateAll(Context c) {
        java.util.List<Meta> l = list(c);
        StringBuilder b = new StringBuilder();
        int ok = 0, skip = 0;
        for (int i = 0; i < l.size(); i++) {
            Meta m = l.get(i);
            if (m.base || m.upUrl == null || m.upUrl.trim().length() == 0) {
                continue;
            }
            String r = updateFromUrl(c, m.id);
            if (r.startsWith("已更新") || r.startsWith("已按")) {
                ok++;
            } else {
                skip++;
            }
            b.append("· ").append(m.name).append("：").append(r).append("\n");
        }
        if (ok == 0 && skip == 0) {
            return "没有带更新链接的脚本集。";
        }
        return "全部更新完成：成功 " + ok + "，未更新 " + skip + "\n" + b.toString();
    }


    public static List<Meta> list(Context c) {
        List<Meta> out = new ArrayList<Meta>();
        if (c == null) {
            return out;
        }
        Meta b = new Meta();
        b.id = BASE;
        b.name = "基础脚本（内置）";
        b.desc = "随安装包下发的对话页与浏览页脚本，删不掉；任何站点没单独绑池时就用它";
        b.at = 0L;
        b.base = true;
        b.agentLines = lines(readAsset(c, "agent.js"));
        b.webcoreLines = lines(readAsset(c, "webcore.js"));
        out.add(b);
        File d = rootDir(c);
        File[] fs = d.listFiles();
        if (fs != null) {
            for (int i = 0; i < fs.length; i++) {
                if (!fs[i].isDirectory()) {
                    continue;
                }
                Meta m = meta(c, fs[i].getName());
                if (m != null) {
                    out.add(m);
                }
            }
        }
        try {
            JSONObject o = bindObj(c);
            for (int i = 0; i < out.size(); i++) {
                String id = out.get(i).id;
                out.get(i).bound = boundHosts(c, id).size();
            }
        } catch (Throwable t) {
        }
        return out;
    }

    public static Meta meta(Context c, String id) {
        if (c == null || id == null || id.length() == 0) {
            return null;
        }
        if (BASE.equals(id)) {
            return list(c).get(0);
        }
        File mf = new File(new File(rootDir(c), id), "config.json");
        if (!mf.exists()) {
            mf = new File(new File(rootDir(c), id), "meta.json");
        }
        if (!mf.exists()) {
            return null;
        }
        Meta m = new Meta();
        m.id = id;
        m.name = id;
        m.desc = "";
        m.at = 0L;
        try {
            FileInputStream in = new FileInputStream(mf);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            in.close();
            JSONObject o = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
            m.name = o.optString("name", id);
            m.desc = o.optString("desc", "");
            m.version = o.optString("version", "");
            m.author = o.optString("author", "");
            m.upUrl = o.optString("upUrl", "");
            JSONArray sa = o.optJSONArray("sites");
            if (sa != null) {
                for (int i = 0; i < sa.length(); i++) {
                    String s = sa.optString(i, "").trim();
                    if (s.length() > 0) {
                        m.sites.add(s);
                    }
                }
            }
            m.at = o.optLong("at", 0L);
        } catch (Throwable t) {
        }
        m.agentLines = lines(readPart(c, id, "agent", "agent.js"));
        m.webcoreLines = lines(readPart(c, id, "webcore", "webcore.js"));
        return m;
    }

    private static int lines(String s) {
        if (s == null || s.length() == 0) {
            return 0;
        }
        int n = 1;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    public static String safeId(String raw) {
        if (raw == null) {
            return BASE;
        }
        String r = raw.trim().toLowerCase(Locale.ROOT);
        if (r.length() == 0 || BASE.equals(r)) {
            return BASE;
        }
        if (!r.matches("[a-z0-9]{4,40}")) {
            return BASE;
        }
        return r;
    }
}
