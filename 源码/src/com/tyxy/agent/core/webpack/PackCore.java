package com.tyxy.agent.core.webpack;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PackCore {

    static final String AND = "http://schemas.android.com/apk/res/android";
    static final int ICON_ID = 0x7f020000;

    public static byte[] manifest(String pkg, String label, int vc, String vn) {
        Axml a = new Axml();
        a.ns("android", AND);
        Axml.E m = a.start("manifest");
        a.aStr(m, null, "package", pkg);
        a.aIntR(m, AND, "versionCode", vc, String.valueOf(vc));
        a.aStr(m, AND, "versionName", vn);
        a.open(m);

        Axml.E sd = a.start("uses-sdk");
        a.aInt(sd, AND, "minSdkVersion", 21);
        a.aInt(sd, AND, "targetSdkVersion", 27);
        a.open(sd);
        a.close(sd);

        String[] ps = { "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.READ_EXTERNAL_STORAGE", "android.permission.WRITE_EXTERNAL_STORAGE" };
        for (int i = 0; i < ps.length; i++) {
            Axml.E p = a.start("uses-permission");
            a.aStr(p, AND, "name", ps[i]);
            a.open(p);
            a.close(p);
        }

        Axml.E app = a.start("application");
        a.aStr(app, AND, "label", label);
        a.aRef(app, AND, "icon", ICON_ID);
        a.aBool(app, AND, "allowBackup", false);
        a.aBool(app, AND, "hardwareAccelerated", true);
        a.open(app);

        Axml.E act = a.start("activity");
        a.aStr(act, AND, "name", "com.tyxy.webapp.ChildMain");
        a.aBool(act, AND, "exported", true);
        a.aInt(act, AND, "screenOrientation", 1);
        a.open(act);

        Axml.E f = a.start("intent-filter");
        a.open(f);
        Axml.E ac = a.start("action");
        a.aStr(ac, AND, "name", "android.intent.action.MAIN");
        a.open(ac);
        a.close(ac);
        Axml.E cg = a.start("category");
        a.aStr(cg, AND, "name", "android.intent.category.LAUNCHER");
        a.open(cg);
        a.close(cg);
        a.close(f);
        a.close(act);
        a.close(app);
        a.close(m);
        a.ens("android", AND);
        return a.build();
    }

    public static byte[] build(byte[] tpl, Map<String, byte[]> www, String entry, byte[] icon,
                               String pkg, String label, int vc, String vn, boolean showTitle,
                               boolean saveData, boolean dlAllowed,
                               String webUrl, boolean urlBar, boolean lockHost,
                               byte[] splash, byte[] bg, boolean bgHtml, byte[] bgm,
                               KeyStore ks, String alias, char[] pass) throws Exception {

        ZipBuild z = new ZipBuild();

        com.tyxy.agent.core.Unzip.Items tplIt = com.tyxy.agent.core.Unzip.openBytes(tpl, 8000, 64L * 1024L * 1024L);
        if (!tplIt.ok()) {
            throw new Exception("模板包读不了：" + tplIt.info.err);
        }

        z.add("AndroidManifest.xml", manifest(pkg, label, vc, vn));

        for (int i = 0; i < tplIt.ents.size(); i++) {
            com.tyxy.agent.core.Unzip.Ent te = tplIt.ents.get(i);
            String nm = te.name;
            if (te.dir || nm.length() == 0) continue;
            if (nm.equals("AndroidManifest.xml")) continue;
            if (nm.endsWith("/")) continue;
            if (nm.startsWith("assets/www/")) continue;
            if (nm.equals("res/drawable/icon.png")) continue;
            if (nm.equals("assets/manifest.bin")) continue;
            com.tyxy.agent.core.Unzip.Bytes tb = tplIt.read(te, 48L * 1024L * 1024L);
            if (tb.data == null) continue;
            if (nm.equals("resources.arsc")) z.add(nm, tb.data, true, 4);
            else z.add(nm, tb.data);
        }

        z.add("res/drawable/icon.png", icon, true, 0);

        boolean web = webUrl != null && webUrl.trim().length() > 0;
        if (!web) {
            if (www != null) {
                for (Map.Entry<String, byte[]> e : www.entrySet()) {
                    z.add("assets/www/" + e.getKey(), e.getValue());
                }
                String en2 = entry;
                if (en2 == null || en2.length() == 0 || !www.containsKey(en2)) en2 = "index.html";
                z.add("assets/entry.txt", Axml.utf8(en2), true, 0);
            }
        }

        String ui = (showTitle ? "1" : "0") + "\n" + (label == null ? "" : label) + "\n";
        z.add("assets/ui.txt", Axml.utf8(ui), true, 0);
        String wcfg = (web ? "1" : "0") + "\n" + (web ? webUrl.trim() : "") + "\n"
                + (urlBar ? "1" : "0") + "\n" + (lockHost ? "1" : "0") + "\n";
        z.add("assets/web.txt", Axml.utf8(wcfg), true, 0);
        z.add("assets/mode.txt", Axml.utf8(web ? "web\n" : "file\n"), true, 0);
        z.add("assets/data.txt", Axml.utf8(saveData ? "1\n" : "0\n"), true, 0);
        z.add("assets/dl.txt", Axml.utf8(dlAllowed ? "1\n" : "0\n"), true, 0);

        if (splash != null && splash.length > 0) {
            z.add("assets/splash.png", splash, true, 0);
        }
        if (bg != null && bg.length > 0) {
            z.add("assets/bg.txt", Axml.utf8("1\n"), true, 0);
            z.add(bgHtml ? "assets/bg.html" : "assets/bg.png", bg, true, 0);
        } else {
            z.add("assets/bg.txt", Axml.utf8("0\n"), true, 0);
        }
        if (bgm != null && bgm.length > 0) {
            z.add("assets/bgm.mp3", bgm, true, 0);
        }

        String al = alias;
        if (al == null || al.length() == 0) {
            al = KeyUtil.firstAlias(ks);
        }
        SignV1.sign(z, ks, al, pass);
        return z.build();
    }
}
