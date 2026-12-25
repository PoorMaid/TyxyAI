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
    }

    private static final Pattern PKG = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$");

    public static String pack(Context c, Opts o) throws Throwable {
        File srcDir = new File(o.sourceDir);
        if (!srcDir.isDirectory()) {
            throw new IllegalStateException("网页目录不存在：" + o.sourceDir);
        }

        String label = trim(o.label, "WebApp");
        String pkg = trim(o.pkg, "com.tyxy.webapp.app");
        if (!PKG.matcher(pkg).matches()) {
            throw new IllegalStateException("包名格式不合法：" + pkg + "（形如 com.example.app）");
        }
        int vc = o.vc <= 0 ? 1 : o.vc;
        String vn = trim(o.vn, "1.0");

        byte[] tpl = readAsset(c, "webpack/template.apk");
        Map<String, byte[]> www = collectDir(srcDir, "");

        byte[] icon = readIcon(c, o.icon);
        String entry = normalizeEntry(o.entry, www);

        KeyStore ks = KeyUtil.fresh("webapp", "webapp".toCharArray());
        byte[] apk = PackCore.build(tpl, www, entry, icon, pkg, label, vc, vn,
                o.showTitle, o.saveData, o.dlAllowed, ks, "webapp", "webapp".toCharArray());

        File outDir = new File(c.getExternalFilesDir(null), "WebApp");
        outDir.mkdirs();
        String outName = trim(o.outName, "");
        if (outName.length() == 0) {
            String tail = pkg.substring(pkg.lastIndexOf('.') + 1);
            outName = tail + "-" + vc + ".apk";
        }
        if (!outName.toLowerCase().endsWith(".apk")) {
            outName = outName + ".apk";
        }
        File out = new File(outDir, outName);
        if (out.exists()) {
            out.delete();
        }
        java.io.FileOutputStream fo = new java.io.FileOutputStream(out);
        fo.write(apk);
        fo.close();
        return out.getAbsolutePath();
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
        if (entry != null) {
            entry = entry.trim();
            if (entry.startsWith("http://") || entry.startsWith("https://")) entry = "";
            if (entry.startsWith("www/")) entry = entry.substring(4);
            if (entry.length() > 0 && www.containsKey(entry)) return entry;
        }
        if (www.containsKey("index.html")) return "index.html";
        for (String k : www.keySet()) {
            if (k.toLowerCase().endsWith(".html")) return k;
        }
        return "index.html";
    }

    private static byte[] readIcon(Context c, String iconPath) throws Throwable {
        if (iconPath != null && iconPath.length() > 0) {
            File f = new File(iconPath);
            if (f.isFile()) return readFile(f);
        }
        return readAsset(c, "webpack/default_icon.png");
    }

    private static byte[] readAsset(Context c, String name) throws Throwable {
        InputStream in = c.getAssets().open(name);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        in.close();
        return o.toByteArray();
    }

    private static byte[] readFile(File f) throws Throwable {
        FileInputStream in = new FileInputStream(f);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        in.close();
        return o.toByteArray();
    }

    private static String trim(String s, String def) {
        if (s == null) return def;
        s = s.trim();
        return s.length() == 0 ? def : s;
    }
}
