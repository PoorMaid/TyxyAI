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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ScriptPool {

    public static final String BASE = "base";
    public static final String SITE_PREFIX = "site_";

    private static final java.util.concurrent.ConcurrentHashMap<String, Meta> META_CACHE = new java.util.concurrent.ConcurrentHashMap<String, Meta>();
    private static List<Meta> BUILTIN_CACHE = null;

    public static boolean isBuiltinId(String id) {
        if (id == null) {
            return false;
        }
        String r = id.trim();
        if (!r.startsWith(SITE_PREFIX)) {
            return false;
        }
        String code = r.substring(SITE_PREFIX.length());
        com.tyxy.agent.Site[] all = com.tyxy.agent.Site.all();
        for (int i = 0; i < all.length; i++) {
            if (all[i].code.equals(code)) {
                return true;
            }
        }
        return false;
    }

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
        public boolean official = false;
        public boolean builtin = false;
        public String bookKey = "";
        public int max = 0;
        public int files = 0;
        public int wait = 0;
        public boolean probed = false;
        public int aiCount = 0;
        public int userCount = 0;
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
        if (isBuiltinId(id)) {
            return true;
        }
        return new File(rootDir(c), id).isDirectory();
    }

    public static synchronized String readAsset(Context c, String asset) {
        InputStream in = null;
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
            in = c.getAssets().open(asset);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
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
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }

    private static File partFile(Context c, String id, String part) {
        return new File(new File(rootDir(c), id), part + ".js");
    }

    private static File partDir(Context c, String id, String part) {
        return new File(new File(rootDir(c), id), part);
    }

    private static void delDir(File f) {
        if (f == null) return;
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) {
                for (int i = 0; i < fs.length; i++) delDir(fs[i]);
            }
        }
        f.delete();
    }

    private static int countJs(File d) {
        if (d == null || !d.isDirectory()) return 0;
        File[] fs = d.listFiles();
        int n = 0;
        if (fs != null) {
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].isFile() && fs[i].getName().endsWith(".js")) n++;
            }
        }
        return n;
    }

    static void commitParts(Context c, String id, Map<String, Map<String, byte[]>> parts) throws Throwable {
        File dir = new File(rootDir(c), id);
        if (!dir.exists()) dir.mkdirs();
        File tmp = new File(rootDir(c), id + ".tmp");
        delDir(tmp);
        tmp.mkdirs();
        int total = 0;
        for (Map.Entry<String, Map<String, byte[]>> pe : parts.entrySet()) {
            String part = pe.getKey();
            if (!"agent".equals(part) && !"webcore".equals(part)) continue;
            File pd = new File(tmp, part);
            pd.mkdirs();
            for (Map.Entry<String, byte[]> fe : pe.getValue().entrySet()) {
                String fn = safePartFile(fe.getKey());
                if (fn.length() == 0) continue;
                FileOutputStream fo = null;
                try {
                    fo = new FileOutputStream(new File(pd, fn));
                    fo.write(fe.getValue());
                    fo.flush();
                } finally {
                    if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
                }
                total++;
            }
        }
        if (total == 0) throw new Exception("更新包没有可写入的脚本片段");

        File oldA = new File(dir, "agent.old");
        File oldW = new File(dir, "webcore.old");
        File oldLegA = new File(dir, "agent.old.js");
        File oldLegW = new File(dir, "webcore.old.js");
        delDir(oldA);
        delDir(oldW);
        oldLegA.delete();
        oldLegW.delete();

        File curA = new File(dir, "agent");
        File curW = new File(dir, "webcore");
        File curLegA = new File(dir, "agent.js");
        File curLegW = new File(dir, "webcore.js");
        if (curA.exists()) curA.renameTo(oldA);
        if (curW.exists()) curW.renameTo(oldW);
        if (curLegA.exists()) curLegA.renameTo(oldLegA);
        if (curLegW.exists()) curLegW.renameTo(oldLegW);

        File newA = new File(dir, "agent");
        File newW = new File(dir, "webcore");
        boolean ok = false;
        try {
            File tA = new File(tmp, "agent");
            File tW = new File(tmp, "webcore");
            if (tA.exists()) {
                if (newA.exists()) delDir(newA);
                tA.renameTo(newA);
            } else if (oldA.exists()) {
                oldA.renameTo(curA);
            }
            if (tW.exists()) {
                if (newW.exists()) delDir(newW);
                tW.renameTo(newW);
            } else if (oldW.exists()) {
                oldW.renameTo(curW);
            }
            if (countJs(newA) + countJs(newW) == 0) throw new Exception("更新后片段为空，已保留旧件");
            ok = true;
        } finally {
            if (!ok) {
                delDir(newA);
                delDir(newW);
                if (oldA.exists()) oldA.renameTo(curA);
                if (oldW.exists()) oldW.renameTo(curW);
                if (oldLegA.exists()) oldLegA.renameTo(curLegA);
                if (oldLegW.exists()) oldLegW.renameTo(curLegW);
            } else {
                if (!newA.exists()) delDir(oldA);
                if (!newW.exists()) delDir(oldW);
                if (oldLegA.exists()) oldLegA.renameTo(curLegA);
                if (oldLegW.exists()) oldLegW.renameTo(curLegW);
                delDir(tmp);
                META_CACHE.remove(id);
            }
        }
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
        if (c == null || id == null || !exists(c, id)) {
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
        if (isBuiltinId(id)) {
            out.add(0, "00-engine.js");
            out.add("10-site.js");
            return out;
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
        if (isBuiltinId(id)) {
            if ("00-engine.js".equals(fn)) {
                return readAsset(c, "agent".equals(part) ? "agent.js" : "webcore.js");
            }
            if ("10-site.js".equals(fn)) {
                return com.tyxy.agent.site.SiteBook.jsByKey(id.substring(SITE_PREFIX.length()));
            }
            return "";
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
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }

    private static String readMerged(Context c, String id, String part, String asset) {
        boolean isBase = BASE.equals(id);
        File d = partDir(c, id, part);
        File[] fs = d.listFiles();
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
        if (isBase) {
            return readAsset(c, asset);
        }
        if (isBuiltinId(id)) {
            String base = readAsset(c, asset);
            String overlay = com.tyxy.agent.site.SiteBook.jsByKey(id.substring(SITE_PREFIX.length()));
            return overlay.length() == 0 ? base : base + "\n;\n" + overlay;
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

    public static synchronized Meta clone(Context c, String srcId, String newName, String newDesc) {
        if (c == null) {
            return null;
        }
        Meta src = meta(c, srcId);
        if (src == null) {
            return null;
        }
        String id = newId();
        File d = new File(rootDir(c), id);
        if (!d.mkdirs()) {
            return null;
        }
        String nm = newName == null || newName.trim().length() == 0 ? src.name + " 副本" : newName.trim();
        Meta m = new Meta();
        m.id = id;
        m.name = nm.length() > 30 ? nm.substring(0, 30) : nm;
        m.desc = newDesc == null ? "" : newDesc.trim();
        m.version = src.version;
        m.author = src.author;
        m.upUrl = "";
        m.sites = new ArrayList<String>();
        if (src.sites != null) {
            for (int i = 0; i < src.sites.size(); i++) {
                String s = src.sites.get(i);
                if (s != null && s.trim().length() > 0 && !m.sites.contains(s.trim())) {
                    m.sites.add(s.trim());
                }
            }
        }
        m.at = System.currentTimeMillis();
        String[] parts = {"agent", "webcore"};
        for (int p = 0; p < parts.length; p++) {
            java.util.List<String> pa = listParts(c, srcId, parts[p]);
            for (int i = 0; i < pa.size(); i++) {
                String fn = pa.get(i);
                String body = readPartFile(c, srcId, parts[p], fn);
                writePartFile(c, id, parts[p], fn, body);
            }
            if (pa.size() == 0) {
                String merged = "webcore".equals(parts[p]) ? readWebcore(c, srcId) : readAgent(c, srcId);
                writePartFile(c, id, parts[p], "01-base.js", merged);
            }
        }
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
            o.put("official", m.official);
            o.put("at", m.at);
            File dir = new File(rootDir(c), m.id);
            File old = new File(dir, "meta.json");
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(new File(dir, "config.json"));
                fo.write(o.toString().getBytes("UTF-8"));
                fo.flush();
            } finally {
                if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
            }
            if (old.exists()) {
                old.delete();
            }
            META_CACHE.put(m.id, m);
        } catch (Throwable t) {
        }
    }

    public static void rename(Context c, String id, String name) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id) || isBuiltinId(id)) {
            return;
        }
        String nm = name == null || name.trim().length() == 0 ? m.name : name.trim();
        m.name = nm.length() > 30 ? nm.substring(0, 30) : nm;
        m.at = System.currentTimeMillis();
        saveMeta(c, m);
    }

    public static void setDesc(Context c, String id, String desc) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id) || isBuiltinId(id)) {
            return;
        }
        m.desc = desc == null ? "" : desc.trim();
        m.at = System.currentTimeMillis();
        saveMeta(c, m);
    }

    public static void setMeta(Context c, String id, String name, String desc, String version,
            String author, String upUrl, String sitesCsv) {
        Meta m = meta(c, id);
        if (m == null || BASE.equals(id) || isBuiltinId(id)) {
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
        for (int i = 0; i < m.sites.size(); i++) {
            String want = m.sites.get(i) == null ? "" : m.sites.get(i).trim().toLowerCase(Locale.ROOT);
            if (want.length() == 0) {
                continue;
            }
            String host = com.tyxy.agent.Site.host(want.startsWith("http") ? want : "https://" + want);
            if (host.length() == 0 || out.contains(host)) {
                continue;
            }
            out.add(host);
        }
        return out;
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
        StringBuilder skip = new StringBuilder();
        int n = 0;
        for (int i = 0; i < hosts.size(); i++) {
            String h = hosts.get(i);
            String prev = bindOf(c, h);
            if (!BASE.equals(prev) && !prev.equals(id)) {
                if (skip.length() > 0) {
                    skip.append(", ");
                }
                skip.append(h);
                continue;
            }
            bind(c, h, id);
            if (bound.length() > 0) {
                bound.append(", ");
            }
            bound.append(h);
            n++;
        }
        String r = "已挂载 " + n + " 站：" + bound.toString();
        if (skip.length() > 0) {
            r += "\n被其他脚本集占用，未改：" + skip.toString();
        }
        return r;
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
        if (BASE.equals(id)) {
            return false;
        }
        return writePartFile(c, id, part, "01-custom.js", text);
    }

    public static boolean writePartFile(Context c, String id, String part, String file, String text) {
        if (c == null || !exists(c, id)) {
            return false;
        }
        if (BASE.equals(id) || isBuiltinId(id)) {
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
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(new File(d, fn));
                fo.write(text.getBytes("UTF-8"));
                fo.flush();
            } finally {
                if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
            }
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
        if (c == null || id == null || BASE.equals(id) || isBuiltinId(id) || !exists(c, id)) {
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
        META_CACHE.remove(id);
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
                o.put(del.getString(i), BASE);
            }
            com.tyxy.agent.Cfg.scriptBindSet(c, o.toString());
        } catch (Throwable t) {
        }
    }

    public static synchronized String removeMany(Context c, List<String> ids) {
        if (c == null || ids == null) {
            return "没有要删的集";
        }
        int ok = 0;
        int skip = 0;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id == null || id.trim().length() == 0) {
                continue;
            }
            if (BASE.equals(id) || isBuiltinId(id) || !exists(c, id)) {
                skip++;
                continue;
            }
            remove(c, id);
            ok++;
        }
        StringBuilder b = new StringBuilder();
        b.append("已删除 ").append(ok).append(" 个脚本集");
        if (skip > 0) {
            b.append("；基础集/专用集/不存在，跳过 ").append(skip).append(" 个");
        }
        return b.toString();
    }

    public static String bindAllMany(Context c, List<String> ids) {
        if (c == null || ids == null) {
            return "没有要挂载的集";
        }
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            if (id == null || id.trim().length() == 0 || !exists(c, id)) {
                continue;
            }
            String r = bindAll(c, id);
            if (b.length() > 0) {
                b.append("\n");
            }
            b.append(r);
            n++;
        }
        return n == 0 ? "没有可挂载的集" : b.toString();
    }

    public static synchronized String copyPart(Context c, String srcId, String part, String file, String dstId) {
        if (c == null || srcId == null || dstId == null) {
            return "源集和目标集都要给";
        }
        if (BASE.equals(dstId) || isBuiltinId(dstId) || !exists(c, dstId)) {
            return "目标集是只读基础/专用集，先复制成自建集再粘";
        }
        if (!exists(c, srcId)) {
            return "源集不存在：" + srcId;
        }
        String p = "webcore".equals(part) ? "webcore" : "agent";
        String fn = safePartFile(file);
        if (fn.length() == 0) {
            return "片段名不合法（字母数字 _.-，≤60）";
        }
        String body = readPartFile(c, srcId, p, fn);
        if (body.length() == 0) {
            return "源集里没有这个片段：" + fn;
        }
        boolean ok = writePartFile(c, dstId, p, fn, body);
        return ok ? "已把 " + fn + " 复制到目标集" : "写入失败";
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
        if (BASE.equals(id)) {
            return BASE;
        }
        if (id.length() == 0) {
            String code = com.tyxy.agent.Site.code(host);
            if (code != null && code.length() > 0 && !"cus".equals(code)) {
                String auto = SITE_PREFIX + code;
                if (exists(c, auto)) {
                    return auto;
                }
            }
            return BASE;
        }
        if (!exists(c, id)) {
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
            String want = id == null || id.length() == 0 ? BASE : id;
            if (!exists(c, want)) {
                return;
            }
            o.put(h, want);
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
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(tmp);
                fo.write(bytes);
                fo.flush();
            } finally {
                if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
            }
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
                    InputStream in = null;
                    try {
                        in = zf.getInputStream(e);
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] b = new byte[4096];
                        int n;
                        while ((n = in.read(b)) > 0) {
                            bo.write(b, 0, n);
                        }
                        try {
                            remoteCfg = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
                        } catch (Throwable t) {
                        }
                        break;
                    } finally {
                        if (in != null) {
                            try { in.close(); } catch (Throwable x) { }
                        }
                    }
                }
            }
            String rv = remoteCfg == null ? "" : remoteCfg.optString("version", "");
            if (rv.length() > 0 && rv.equals(local.version)) {
                return "已是最新 v" + rv + "，不用覆盖。";
            }
            Map<String, Map<String, byte[]>> parts = new HashMap<String, Map<String, byte[]>>();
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
                InputStream in = null;
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try {
                    in = zf.getInputStream(e);
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                } finally {
                    if (in != null) {
                        try { in.close(); } catch (Throwable x) { }
                    }
                }
                String part = nm.toLowerCase(Locale.ROOT).contains("webcore") ? "webcore" : "agent";
                String fn2 = safePartFile(fn);
                if (fn2.length() == 0) continue;
                Map<String, byte[]> g = parts.get(part);
                if (g == null) {
                    g = new HashMap<String, byte[]>();
                    parts.put(part, g);
                }
                g.put(fn2, bo.toByteArray());
                wrote++;
            }
            commitParts(c, id, parts);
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
            InputStream in = null;
            try {
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(20000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "tyxy-agent");
                int code = conn.getResponseCode();
                if (code == 200) {
                    in = conn.getInputStream();
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                    return bo.toByteArray();
                }
                if (code == 404 || code == 410) {
                    return null;
                }
            } catch (Throwable t) {
            } finally {
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Throwable t) {
                    }
                }
                if (in != null) {
                    try { in.close(); } catch (Throwable x) { }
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
            if (m.base || m.builtin || m.upUrl == null || m.upUrl.trim().length() == 0) {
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

    public static List<String> officialSources() {
        List<String> out = new ArrayList<String>();
        String base = "https://github.com/PoorMaid/TyxyAI/releases/latest/download/scripts.zip";
        out.add(base);
        out.add("https://gh-proxy.com/" + base);
        out.add("https://ghproxy.net/" + base);
        return out;
    }

    public static String refreshOfficial(Context c) {
        List<String> srcs = officialSources();
        byte[] bytes = null;
        for (int i = 0; i < srcs.size(); i++) {
            bytes = downloadBytes(srcs.get(i), 2);
            if (bytes != null && bytes.length > 4 && bytes[0] == 0x50 && bytes[1] == 0x4b) {
                break;
            }
            bytes = null;
        }
        if (bytes == null) {
            return "官方脚本包下载失败：直连与镜像均未连通，请检查网络后重试。";
        }
        File tmp = new File(c.getFilesDir(), "official_scripts.zip");
        FileOutputStream fo = null;
        try {
            fo = new FileOutputStream(tmp);
            fo.write(bytes);
            fo.flush();
        } catch (Throwable t) {
            return "写入临时脚本包失败：" + t;
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
        String r = applyOfficialPack(c, tmp);
        tmp.delete();
        return r;
    }

    static String applyOfficialPack(Context c, File zip) {
        ZipFile zf = null;
        int added = 0, updated = 0, protectedSet = 0, failed = 0;
        StringBuilder detail = new StringBuilder();
        try {
            zf = new ZipFile(zip);
            Map<String, Map<String, byte[]>> groups = new HashMap<String, Map<String, byte[]>>();
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) {
                    continue;
                }
                String nm = e.getName();
                int slash = nm.indexOf('/');
                if (slash < 0) {
                    continue;
                }
                String setId = nm.substring(0, slash).trim();
                String rel = nm.substring(slash + 1);
                if (setId.length() == 0 || rel.length() == 0 || !safeSetId(setId)) {
                    continue;
                }
                byte[] data = readEntryAll(zf, e);
                if (data == null) {
                    continue;
                }
                Map<String, byte[]> g = groups.get(setId);
                if (g == null) {
                    g = new HashMap<String, byte[]>();
                    groups.put(setId, g);
                }
                g.put(rel, data);
            }
            for (Map.Entry<String, Map<String, byte[]>> g : groups.entrySet()) {
              try {
                String setId = g.getKey();
                Map<String, byte[]> files = g.getValue();
                JSONObject cfg = null;
                for (Map.Entry<String, byte[]> fe : files.entrySet()) {
                    String low = fe.getKey().toLowerCase(Locale.ROOT);
                    if (low.endsWith("config.json") || low.endsWith("meta.json")) {
                        try {
                            cfg = new JSONObject(new String(fe.getValue(), "UTF-8"));
                        } catch (Throwable t) {
                            cfg = null;
                        }
                        break;
                    }
                }
                String cfgId = cfg != null ? cfg.optString("id", "").trim() : "";
                if (cfgId.length() > 0 && safeSetId(cfgId)) {
                    setId = cfgId;
                }
                String rname = cfg != null ? cfg.optString("name", setId) : setId;
                String rdesc = cfg != null ? cfg.optString("desc", "") : "";
                String rver = cfg != null ? cfg.optString("version", "") : "";
                String rauth = cfg != null ? cfg.optString("author", "") : "";
                String rurl = cfg != null ? cfg.optString("upUrl", "") : "";
                List<String> rsites = new ArrayList<String>();
                if (cfg != null) {
                    JSONArray sa = cfg.optJSONArray("sites");
                    if (sa != null) {
                        for (int i = 0; i < sa.length(); i++) {
                            String s = sa.optString(i, "").trim();
                            if (s.length() > 0) {
                                rsites.add(s);
                            }
                        }
                    }
                }
                Meta local = meta(c, setId);
                boolean isBase = BASE.equals(setId);
                if (!isBase && local != null && !local.official) {
                    protectedSet++;
                    detail.append("· ").append(rname).append("：本地为自建集，保留不动\n");
                    continue;
                }
                if (!isBase && local != null && local.official && rver.length() > 0 && rver.equals(local.version)) {
                    detail.append("· ").append(rname).append("：已是最新 v").append(rver).append("\n");
                    continue;
                }
                boolean isNew = local == null;
                Meta m = local != null ? local : new Meta();
                m.id = setId;
                m.name = rname;
                m.desc = rdesc;
                m.version = rver;
                m.author = rauth;
                m.upUrl = rurl;
                m.sites = rsites;
                m.official = true;
                m.base = isBase;
                m.at = System.currentTimeMillis();
                File dir = new File(rootDir(c), setId);
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                Map<String, Map<String, byte[]>> parts = new HashMap<String, Map<String, byte[]>>();
                for (Map.Entry<String, byte[]> fe : files.entrySet()) {
                    String rel = fe.getKey();
                    String low = rel.toLowerCase(Locale.ROOT);
                    if (low.endsWith("config.json") || low.endsWith("meta.json")) {
                        continue;
                    }
                    String part = low.contains("webcore") ? "webcore" : "agent";
                    int s2 = rel.lastIndexOf('/');
                    String fn = s2 >= 0 ? rel.substring(s2 + 1) : rel;
                    fn = safePartFile(fn);
                    if (fn.length() == 0) {
                        continue;
                    }
                    Map<String, byte[]> pg = parts.get(part);
                    if (pg == null) {
                        pg = new HashMap<String, byte[]>();
                        parts.put(part, pg);
                    }
                    pg.put(fn, fe.getValue());
                }
                commitParts(c, setId, parts);
                if (!isBase) {
                    saveMeta(c, m);
                }
                if (isNew) {
                    added++;
                    detail.append("· 新增 ").append(rname).append(rver.length() > 0 ? " v" + rver : "").append("\n");
                } else {
                    updated++;
                    detail.append("· 更新 ").append(rname).append(rver.length() > 0 ? " v" + rver : "").append("\n");
                }
              } catch (Throwable tOne) {
                failed++;
                detail.append("· 失败 ").append(g.getKey()).append("：").append(tOne).append("\n");
              }
            }
        } catch (Throwable t) {
            return "解析官方脚本包失败：" + t;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable t) {
                }
            }
        }
        return "官方脚本包：新增 " + added + "，更新 " + updated + "，保留自建 " + protectedSet + "，失败 " + failed + "。\n" + detail.toString();
    }

    static boolean safeSetId(String raw) {
        if (raw == null) {
            return false;
        }
        String r = raw.trim().toLowerCase(Locale.ROOT);
        return r.matches("[a-z0-9_-]{2,40}");
    }

    static byte[] readEntryAll(ZipFile zf, ZipEntry e) {
        InputStream in = null;
        try {
            in = zf.getInputStream(e);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            return bo.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }


    public static List<Meta> list(Context c) {
        List<Meta> out = new ArrayList<Meta>();
        if (c == null) {
            return out;
        }
        out.add(baseMeta(c));
        out.addAll(builtinMeta(c));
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
            for (int i = 0; i < out.size(); i++) {
                out.get(i).bound = boundHosts(c, out.get(i).id).size();
            }
        } catch (Throwable t) {
        }
        for (int i = 0; i < out.size(); i++) {
            fillLines(c, out.get(i));
        }
        return out;
    }

    static Meta baseMeta(Context c) {
        Meta b = new Meta();
        b.id = BASE;
        b.name = "基础脚本（通用兜底）";
        b.desc = "随安装包下发的通用对话页与浏览页脚本，删不掉；任何站点没单独绑集时就用它";
        b.at = 0L;
        b.base = true;
        return b;
    }

    static List<Meta> builtinMeta(Context c) {
        if (BUILTIN_CACHE != null) {
            return BUILTIN_CACHE;
        }
        List<Meta> out = new ArrayList<Meta>();
        com.tyxy.agent.Site[] all = com.tyxy.agent.Site.all();
        for (int i = 0; i < all.length; i++) {
            com.tyxy.agent.Site s = all[i];
            Meta m = new Meta();
            m.id = SITE_PREFIX + s.code;
            m.name = s.name + " 专用集";
            m.builtin = true;
            m.at = 0L;
            m.sites = new ArrayList<String>();
            String h0 = com.tyxy.agent.Site.host(s.home);
            if (h0.length() > 0) {
                m.sites.add(h0);
            }
            for (int j = 0; j < s.alt.length; j++) {
                String a = com.tyxy.agent.Site.host("https://" + s.alt[j]);
                if (a.length() > 0 && !m.sites.contains(a)) {
                    m.sites.add(a);
                }
            }
            com.tyxy.agent.site.SiteBook.P p = com.tyxy.agent.site.SiteBook.byKey(s.code);
            if (p != null) {
                m.bookKey = p.key;
                m.max = p.max;
                m.files = p.files;
                m.wait = p.wait;
                m.probed = p.probed;
                m.aiCount = p.ai == null ? 0 : p.ai.length;
                m.userCount = p.user == null ? 0 : p.user.length;
                m.desc = "默认已挂：引擎 + 本站覆盖 · 输入框 " + (p.input == null ? 0 : p.input.length) + " 组 · 发送键 "
                        + (p.send == null ? 0 : p.send.length) + " 组 · 回复区 " + m.aiCount
                        + " 组 · 用户气泡 " + m.userCount + " 组";
            } else {
                m.desc = "内置站点档案集：按本站输入框、发送键、回复结构适配，只读";
            }
            out.add(m);
        }
        BUILTIN_CACHE = out;
        return out;
    }

    public static Meta meta(Context c, String id) {
        if (c == null || id == null || id.length() == 0) {
            return null;
        }
        if (BASE.equals(id)) {
            Meta b = baseMeta(c);
            b.bound = boundHosts(c, BASE).size();
            return b;
        }
        if (isBuiltinId(id)) {
            List<Meta> bs = builtinMeta(c);
            for (int i = 0; i < bs.size(); i++) {
                if (bs.get(i).id.equals(id)) {
                    return bs.get(i);
                }
            }
            return null;
        }
        Meta cached = META_CACHE.get(id);
        if (cached != null) {
            return cached;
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
        FileInputStream in = null;
        try {
            in = new FileInputStream(mf);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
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
            m.official = o.optBoolean("official", false);
        } catch (Throwable t) {
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        META_CACHE.put(id, m);
        return m;
    }

    public static void fillLines(Context c, Meta m) {
        if (m == null) {
            return;
        }
        if (m.builtin) {
            m.agentLines = lines(readAgent(c, m.id));
            m.webcoreLines = lines(readWebcore(c, m.id));
            return;
        }
        m.agentLines = lines(readPart(c, m.id, "agent", "agent.js"));
        m.webcoreLines = lines(readPart(c, m.id, "webcore", "webcore.js"));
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
        if (isBuiltinId(r)) {
            return r;
        }
        if (!r.matches("[a-z0-9]{4,40}")) {
            return BASE;
        }
        return r;
    }
}
