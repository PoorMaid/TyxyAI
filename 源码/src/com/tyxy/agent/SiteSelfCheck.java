package com.tyxy.agent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

public class SiteSelfCheck {

    public static ArrayList<String> vpnNames() {
        ArrayList<String> out = new ArrayList<String>();
        Site[] all = Site.all();
        for (int i = 0; i < all.length; i++) {
            if (Site.needVpn(all[i].home)) {
                out.add(all[i].name);
            }
        }
        return out;
    }

    public static String vpnText() {
        ArrayList<String> v = vpnNames();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) {
                b.append("、");
            }
            b.append(v.get(i));
        }
        return b.toString();
    }

    public static String cnText() {
        Site[] all = Site.all();
        StringBuilder b = new StringBuilder();
        int c = 0;
        for (int i = 0; i < all.length; i++) {
            if (Site.needVpn(all[i].home)) {
                continue;
            }
            if (c > 0) {
                b.append("、");
            }
            b.append(all[i].name);
            c++;
        }
        return b.toString();
    }

    public static String run() {
        Site[] all = Site.all();
        HashSet<String> codes = new HashSet<String>();
        HashSet<String> hosts = new HashSet<String>();
        StringBuilder bad = new StringBuilder();
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            Site one = all[i];
            String h = Site.host(one.home);
            if (!one.home.startsWith("https://")) {
                bad.append("\n· ").append(one.name).append(" 首页不是 https");
                n++;
            }
            if (h.length() < 5 || h.indexOf('.') < 0) {
                bad.append("\n· ").append(one.name).append(" 域名不合法：").append(h);
                n++;
            }
            if (!codes.add(one.code)) {
                bad.append("\n· 代号重复：").append(one.code).append("（").append(one.name).append("）");
                n++;
            }
            if (!hosts.add(h)) {
                bad.append("\n· 域名重复：").append(h);
                n++;
            }
            for (int j = 0; j < one.alt.length; j++) {
                String a = String.valueOf(one.alt[j]).toLowerCase(Locale.US);
                if (a.length() < 4 || a.indexOf('.') < 0) {
                    bad.append("\n· ").append(one.name).append(" 别名不合法：").append(a);
                    n++;
                }
            }
        }
        StringBuilder b = new StringBuilder();
        b.append("站点 ").append(all.length).append(" 个，要外网的 ").append(vpnNames().size())
                .append(" 个，检查问题 ").append(n).append(" 项");
        if (n == 0) {
            b.append("\n代号、域名、别名都对得上，没有重复。");
        } else {
            b.append(bad);
        }
        b.append("\n\n要外网：").append(vpnText());
        b.append("\n国内直连：").append(cnText());
        return b.toString();
    }

    public static String brief() {
        Site[] all = Site.all();
        return all.length + " 站适配 · 要外网 " + vpnNames().size() + " 站";
    }
}
