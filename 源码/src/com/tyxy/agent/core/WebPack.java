package com.tyxy.agent.core;

import android.content.Context;

import com.tyxy.agent.core.webpack.KeyUtil;
import com.tyxy.agent.core.webpack.PackCore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class WebPack {

    public static class Opts {
        public String label;
        public String pkg;
        public int vc = 1;
        public String vn = "1.0";
        public String entry;
        public String icon;
        public String sourceDir;
        public String outName;
        public boolean showTitle = true;
        public boolean saveData = true;
        public boolean dlAllowed = true;
        public String webUrl;
        public boolean urlBar = true;
        public boolean lockHost = false;
        public String ksPath;
        public String ksPass;
        public String ksAlias;
        public String splashPath;
        public String bgPath;
        public String bgmPath;
    }

    private static final Pattern PKG = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$");

    public static String pack(Context c, Opts o) throws Throwable {
        String webUrl = normalizeUrl(o.webUrl);
        boolean web = webUrl.length() > 0;

        File srcDir = null;
        Map<String, byte[]> www = null;
        if (!web) {
            srcDir = new File(o.sourceDir);
            if (!srcDir.isDirectory()) {
                throw new IllegalStateException("网页目录不存在：" + o.sourceDir);
            }
            www = collectDir(srcDir, "");
        }

        String label = trim(o.label, "WebApp");
        String pkg = trim(o.pkg, "com.tyxy.webapp.app");
        if (!PKG.matcher(pkg).matches()) {
            throw new IllegalStateException("包名格式不合法：" + pkg + "（形如 com.example.app）");
        }
        int vc = o.vc <= 0 ? 1 : o.vc;
        String vn = trim(o.vn, "1.0");

        byte[] tpl = readAsset(c, "webpack/template.apk");
        byte[] icon = readIcon(c, o.icon);
        String entry = normalizeEntry(o.entry, www);

        byte[] splash = readOptional(o.splashPath);
        byte[] bg = readOptional(o.bgPath);
        boolean bgHtml = o.bgPath != null && o.bgPath.trim().toLowerCase(Locale.ROOT).endsWith(".html");
        byte[] bgm = readOptional(o.bgmPath);

        char[] pass = (o.ksPass == null || o.ksPass.length() == 0) ? "webapp".toCharArray() : o.ksPass.toCharArray();
        KeyStore ks;
        String alias = trim(o.ksAlias, "webapp");
        if (o.ksPath != null && o.ksPath.length() > 0) {
            File kf = new File(o.ksPath);
            if (kf.isFile()) {
                try {
                    ks = KeyUtil.load(readFile(kf), pass, alias);
                    if (alias.trim().length() == 0) {
                        java.util.Enumeration<String> ea = ks.aliases();
                        while (ea.hasMoreElements()) {
                            String x = ea.nextElement();
                            if (ks.isKeyEntry(x)) { alias = x; break; }
                        }
                    }
                } catch (Throwable t) {
                    ks = KeyUtil.fresh("webapp", "webapp".toCharArray());
                    alias = "webapp";
                    pass = "webapp".toCharArray();
                }
            } else {
                ks = KeyUtil.fresh("webapp", "webapp".toCharArray());
                pass = "webapp".toCharArray();
            }
        } else {
            ks = KeyUtil.fresh("webapp", "webapp".toCharArray());
            pass = "webapp".toCharArray();
        }

        byte[] apk = PackCore.build(tpl, www, entry, icon, pkg, label, vc, vn,
                o.showTitle, o.saveData, o.dlAllowed, webUrl, o.urlBar, o.lockHost,
                splash, bg, bgHtml, bgm, ks, alias, pass);

        File ext = c.getExternalFilesDir(null);
        File outDir = new File(ext != null ? ext : c.getFilesDir(), "WebApp");
        outDir.mkdirs();
        String outName = trim(o.outName, "");
        if (outName.length() == 0) {
            String tail = pkg.substring(pkg.lastIndexOf('.') + 1);
            outName = tail + "-" + vc + ".apk";
        }
        if (!outName.toLowerCase(java.util.Locale.US).endsWith(".apk")) {
            outName = outName + ".apk";
        }
        File out = new File(outDir, outName);
        if (out.exists()) {
            out.delete();
        }
        java.io.FileOutputStream fo = null;
        try {
            fo = new java.io.FileOutputStream(out);
            fo.write(apk);
            fo.flush();
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
        return out.getAbsolutePath();
    }

    private static String normalizeUrl(String u) {
        if (u == null) return "";
        u = u.trim();
        if (u.length() == 0) return "";
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        return u;
    }

    private static byte[] readOptional(String path) {
        try {
            if (path == null || path.trim().length() == 0) return null;
            File f = new File(path.trim());
            return f.isFile() ? readFile(f) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Map<String, byte[]> collectDir(File dir, String rel) throws Throwable {
        Map<String, byte[]> map = new LinkedHashMap<String, byte[]>();
        File[] fs = dir.listFiles();
        if (fs == null) return map;
        for (File f : fs) {
            if (f.isHidden()) continue;
            String r = rel.length() == 0 ? f.getName() : rel + "/" + f.getName();
            if (f.isDirectory()) {
                map.putAll(collectDir(f, r));
            } else {
                map.put(r, readFile(f));
            }
        }
        return map;
    }

    private static String normalizeEntry(String entry, Map<String, byte[]> www) {
        if (www == null) return "index.html";
        if (entry != null) {
            entry = entry.trim();
            if (entry.startsWith("http://") || entry.startsWith("https://")) entry = "";
            if (entry.startsWith("www/")) entry = entry.substring(4);
            if (entry.length() > 0 && www.containsKey(entry)) return entry;
        }
        if (www.containsKey("index.html")) return "index.html";
        for (String k : www.keySet()) {
            if (k.toLowerCase(java.util.Locale.US).endsWith(".html")) return k;
        }
        return "index.html";
    }

    private static byte[] readIcon(Context c, String iconPath) throws Throwable {
        if (iconPath != null && iconPath.length() > 0) {
            File f = new File(iconPath);
            if (f.isFile()) {
                byte[] b = readFile(f);
                if (isImage(b)) {
                    return b;
                }
            }
        }
        return readAsset(c, "webpack/default_icon.png");
    }

    private static boolean isImage(byte[] b) {
        if (b == null || b.length < 12) return false;
        if (b[0] == (byte) 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47) return true;
        if (b[0] == (byte) 0xFF && b[1] == (byte) 0xD8 && b[2] == (byte) 0xFF) return true;
        if (b[0] == 0x52 && b[1] == 0x49 && b[2] == 0x46 && b[3] == 0x46
                && b[8] == 0x57 && b[9] == 0x45 && b[10] == 0x42 && b[11] == 0x50) return true;
        return false;
    }

    private static byte[] readAsset(Context c, String name) throws Throwable {
        InputStream in = null;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            in = c.getAssets().open(name);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        return o.toByteArray();
    }

    private static byte[] readFile(File f) throws Throwable {
        FileInputStream in = null;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try {
            in = new FileInputStream(f);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        return o.toByteArray();
    }

    private static String trim(String s, String def) {
        if (s == null) return def;
        s = s.trim();
        return s.length() == 0 ? def : s;
    }
}
