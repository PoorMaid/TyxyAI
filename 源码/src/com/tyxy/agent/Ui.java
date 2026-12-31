package com.tyxy.agent;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;

public class Ui {

    public static class El {
        public int index;
        public String text = "";
        public String desc = "";
        public String type = "";
        public String id = "";
        public Rect rect = new Rect();
        public boolean clickable;
        public boolean editable;
        public boolean scrollable;
        public AccessibilityNodeInfo node;
    }

    static int seq = 0;
    static long listedAt;
    static ArrayList<El> lastEls;
    static long lastAt;
    static final long SNAP_MS = 600;

    public static String list() {
        return list("");
    }

    static String domList(String kw, int max) {
        if (Agent.I == null) {
            return null;
        }
        String q = kw == null ? "" : kw.trim();
        String raw = Agent.I.readJs("(window.Tyxy&&window.Tyxy.dom?window.Tyxy.dom(" + org.json.JSONObject.quote(q) + "," + max + "):'noscript')", 2600);
        if (raw == null || raw.indexOf("noscript") >= 0) {
            return null;
        }
        try {
            Object v = new org.json.JSONTokener(raw).nextValue();
            String j = v instanceof String ? (String) v : raw;
            org.json.JSONArray arr = new org.json.JSONArray(j);
            StringBuilder b = new StringBuilder();
            b.append("无障碍读不到控件，改用网页 DOM（页面里能点的元素）").append(q.length() == 0 ? "" : " · 含『" + q + "』").append("：\n");
            for (int i = 0; i < arr.length() && b.length() < 2600 && i < 80; i++) {
                org.json.JSONObject o = arr.getJSONObject(i);
                b.append('[').append(i).append("] ").append(o.optString("t"))
                        .append("  ").append(o.optString("g"))
                        .append(' ').append(o.optInt("x")).append(',').append(o.optInt("y"))
                        .append("  ").append(o.optInt("w")).append('x').append(o.optInt("h"))
                        .append('\n');
            }
            b.append("\n要按文字点：<click text=\"按钮文字\" nth=\"第几个\"/>，会直接点网页里的元素。");
            return b.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean jsClickId(String kw, int nth) {
        if (Agent.I == null) {
            return false;
        }
        String raw = Agent.I.readJs("(window.Tyxy&&window.Tyxy.clickId?window.Tyxy.clickId(" + org.json.JSONObject.quote(kw) + "," + nth + "):'no')", 3000);
        return raw != null && raw.indexOf("ok") >= 0;
    }

    static boolean jsClick(String kw, int nth, boolean exact) {
        if (Agent.I == null) {
            return false;
        }
        String raw = Agent.I.readJs("(window.Tyxy&&window.Tyxy.clickText?window.Tyxy.clickText(" + org.json.JSONObject.quote(kw) + "," + nth + "," + (exact ? "true" : "false") + "):'no')", 3000);
        return raw != null && raw.indexOf("ok") >= 0;
    }

    public static String list(String kw) {
        return list(kw, "", 0, 0);
    }

    public static final long LIST_MS = 300;

    public static String list(String kw, String only, int from, int max) {
        return list(kw, only, from, max, false);
    }

    public static String list(String kw, String only, int from, int max, boolean fresh) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        String on = only == null ? "" : only.trim().toLowerCase(java.util.Locale.US);
        String pn = fresh ? "?" : pkg();
        boolean reuse = !fresh && lastEls != null && lastEls.size() > 0
                && System.currentTimeMillis() - lastAt < LIST_MS
                && pn.length() > 0 && pn.equals(lastPkg);
        ArrayList<El> all = reuse ? lastEls : collect();
        if (all == null) {
            String d = domList(kw, 40);
            if (d != null) {
                return d;
            }
            return "无障碍没开、网页脚本也没挂上：先开无障碍，或点「重挂网页脚本」";
        }
        if (all.size() == 0) {
            return "当前界面没有可读元素（可能是游戏/canvas/纯网页），改用 <ocr/> 读文字，或者 <shot/> 看画面再按坐标点";
        }
        listedAt = System.currentTimeMillis();
        lastEls = all;
        lastAt = listedAt;
        lastPkg = reuse ? lastPkg : pkg();
        ArrayList<El> els = new ArrayList<El>();
        for (int i = 0; i < all.size(); i++) {
            El e = all.get(i);
            if ("click".equals(on) && !e.clickable) {
                continue;
            }
            if ("input".equals(on) && !e.editable) {
                continue;
            }
            if ("scroll".equals(on) && !e.scrollable) {
                continue;
            }
            if (k.length() == 0 || e.text.toLowerCase(java.util.Locale.US).contains(k) || e.id.toLowerCase(java.util.Locale.US).contains(k)
                    || e.type.toLowerCase(java.util.Locale.US).contains(k) || (e.desc != null && e.desc.toLowerCase(java.util.Locale.US).contains(k))) {
                els.add(e);
            }
        }
        if (els.size() == 0) {
            return "界面上没有含『" + kw + "』的元素（全界面可读 " + all.size() + " 个），换个词或直接 <ui/> 看全部";
        }
        java.util.HashMap<String, Integer> dup = new java.util.HashMap<String, Integer>();
        for (int i = 0; i < els.size(); i++) {
            String dt = els.get(i).text;
            if (dt.length() == 0) {
                continue;
            }
            Integer dc = dup.get(dt);
            dup.put(dt, dc == null ? Integer.valueOf(1) : Integer.valueOf(dc.intValue() + 1));
        }
        StringBuilder b = new StringBuilder();
        int readable = all.size();
        final String pkgName = pkg();
        int[] pg = com.tyxy.agent.core.Page.clip(els.size(), from, max);
        int cap = pg[1] - pg[0];
        if (cap <= 0) {
            cap = com.tyxy.agent.core.Page.cap(max);
        }
        int start = pg[0];
        b.append("包名：").append(pkgName).append(k.length() == 0 ? "" : " · 含『" + kw + "』")
                .append(reuse ? " · 界面快照 0.3 秒内（刚操作过就加 fresh=\"1\"）" : "").append(on.length() == 0 ? "" : " · 只看" + onlyName(on))
                .append(" · 可操作元素 ").append(els.size()).append(" 个")
                .append(start > 0 ? " · 从第 " + (start + 1) + " 个开始" : "").append('\n');
        int n = 0;
        int[] scr = Screen.wh();
        int scrH = scr.length > 1 ? scr[1] : 0;
        for (int i = start; i < els.size() && b.length() < 2700 && n < cap; i++) {
            El e = els.get(i);
            b.append('[').append(e.index).append("] ");
            String t = e.text.length() > 40 ? e.text.substring(0, 40) + "…" : e.text;
            b.append(t.length() == 0 ? "(" + e.type + ")" : t);
            if (e.id.length() > 0) {
                b.append(" #").append(e.id);
            }
            if (e.desc != null && e.desc.length() > 0 && !e.desc.equals(e.text)) {
                String dsc = e.desc.length() > 24 ? e.desc.substring(0, 24) + "…" : e.desc;
                b.append(" desc=").append(dsc);
            }
            b.append(e.clickable ? " 可点" : "");
            if (e.text.length() > 0) {
                Integer dc = dup.get(e.text);
                if (dc != null && dc.intValue() > 1) {
                    b.append(" 同名").append(dc.intValue()).append("个");
                }
            }
            b.append(e.editable ? " 可输入" : "");
            b.append(e.scrollable ? " 可滚" : "");
            if (e.clickable) {
                b.append(HitMem.note(Agent.UI, pkgName, e.text.length() > 0 ? e.text : e.id));
            }
            b.append(' ').append(e.rect.left).append(',').append(e.rect.top).append('-').append(e.rect.right).append(',').append(e.rect.bottom);
            if (scrH > 0 && (e.rect.bottom <= 0 || e.rect.top >= scrH || e.rect.bottom > scrH)) {
                b.append(" 在屏外");
            }
            b.append('\n');
            n++;
        }
        if (start + n < els.size()) {
            StringBuilder nx = new StringBuilder("<ui");
            if (on.length() > 0) {
                nx.append(" only=\"").append(on).append("\"");
            }
            if (max > 0) {
                nx.append(" max=\"").append(cap).append("\"");
            }
            if (k.length() > 0) {
                nx.append(" q=\"").append(kw.trim()).append("\"");
            }
            nx.append(" from=\"").append(start + n).append("\"/>");
            b.append("（这次显示第 ").append(start + 1).append("~").append(start + n).append(" 个，还有 ")
                    .append(els.size() - start - n).append(" 个没显示：接着看用 ").append(nx)
                    .append("，或换更具体的 q / only=\"click\" 再筛）\n");
        }
        if (readable < 4) {
            b.append("（这个应用没把控件暴露给无障碍，元素很少。别硬凑编号：用 <ocr/> 读文字、<shot/> 看画面，或者按文字点 <tap text=\"…\"/>）\n");
        }
        return b.toString();
    }

    public static String spotIndex(int idx) {
        if (System.currentTimeMillis() - listedAt > 45000L) {
            return "error: 这份编号超过 45 秒了，先 <ui/> 重新看一遍";
        }
        El e = byIndex(idx);
        if (e == null) {
            return "error: 没有 [" + idx + "] 号元素，先 <ui/> 重新看一遍";
        }
        String label = e.text.length() > 0 ? e.text : (e.desc != null && e.desc.length() > 0 ? e.desc : e.id);
        if (label.length() > 24) {
            label = label.substring(0, 24) + "…";
        }
        int[] scr = Screen.wh();
        int h = scr.length > 1 ? scr[1] : 0;
        boolean off = h > 0 && (e.rect.bottom <= 0 || e.rect.top >= h || e.rect.bottom > h);
        return "[" + idx + "] 「" + label + "」在 " + e.rect.centerX() + "," + e.rect.centerY()
                + (off ? "（在屏外，先 <scroll> 或 <scrollto tap=\"0\"/>）" : "（在屏内）")
                + (e.clickable ? " · 可点" : " · 不可直接点，可能要给父节点或按坐标试");
    }

    static String lastPkg = "";

    static String onlyName(String on) {
        if ("click".equals(on)) {
            return "可点";
        }
        if ("input".equals(on)) {
            return "可输入";
        }
        if ("scroll".equals(on)) {
            return "可滚";
        }
        return on;
    }

    public static String clickText(String kw) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 text=\"按钮文字\"";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            if (jsClick(kw, 0, false)) {
                return "ok: 无障碍没开，改从网页 DOM 点了含『" + kw + "』的元素";
            }
            return "error: 无障碍没开，网页里也没找到含『" + kw + "』的可点元素";
        }
        listedAt = System.currentTimeMillis();
        El exact = null;
        El soft = null;
        El unit = null;
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            String t = e.text.toLowerCase(java.util.Locale.US);
            String ds = e.desc == null ? "" : e.desc.toLowerCase(java.util.Locale.US);
            boolean m = t.contains(k) || ds.contains(k);
            boolean eq = t.equals(k) || ds.equals(k);
            if (m && e.clickable && eq) {
                exact = e;
                break;
            }
            if (m && e.clickable && soft == null) {
                soft = e;
            }
            if (m && !e.clickable && unit == null) {
                unit = e;
            }
        }
        El hit = exact != null ? exact : (soft != null ? soft : unit);
        if (hit == null) {
            return "error: 界面上找不到含『" + kw + "』的元素，先 <ui/> 看一眼";
        }
        if (hit.clickable) {
            return clickIndex(hit.index);
        }
        return clickParent(hit);
    }

    public static String nearHint(String kw) {
        ArrayList<El> els = (lastEls != null && System.currentTimeMillis() - lastAt < SNAP_MS) ? lastEls : collect();
        if (els == null) {
            return "无障碍没开、读不到元素：先开无障碍，再用 <ocr/> 或 <shot/> 看画面按坐标点。";
        }
        ArrayList<String> cand = new ArrayList<String>();
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            if (e.text != null && e.text.trim().length() > 0) {
                cand.add(e.text.trim());
            }
            if (e.desc != null && e.desc.trim().length() > 0 && !e.desc.equals(e.text)) {
                cand.add(e.desc.trim());
            }
        }
        String[] arr = new String[cand.size()];
        for (int i = 0; i < cand.size(); i++) {
            arr[i] = cand.get(i);
        }
        return com.tyxy.agent.core.Find.hint(com.tyxy.agent.core.Find.top(arr, kw, 0), kw);
    }

    static String clickParent(El e) {
        AccessibilityNodeInfo n = e.node;
        int guard = 0;
        try {
            while (n != null && guard < 6) {
                if (n.isClickable()) {
                    if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return "ok: 点了『" + e.text + "』所在的可点区域";
                    }
                    break;
                }
                n = n.getParent();
                guard++;
            }
        } catch (Throwable t) {
        }
        String r = Screen.tap(e.rect.centerX(), e.rect.centerY());
        return r.contains("失败") || r.contains("超时") ? "error: 点击失败 " + r : "ok: 按坐标点了『" + e.text + "』";
    }

    public static String clickId(String kw, int nth) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 id=\"按钮 id\"（只写最后一段，比如 btn_ok）";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            if (jsClickId(kw, nth)) {
                return "ok: 无障碍没开，改从网页 DOM 点了 id 含『" + kw + "』的元素";
            }
            return "error: 无障碍没开，网页里也没找到 id 含『" + kw + "』的元素";
        }
        listedAt = System.currentTimeMillis();
        ArrayList<El> hits = new ArrayList<El>();
        ArrayList<El> soft = new ArrayList<El>();
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            if (e.id.length() == 0) {
                continue;
            }
            if (!e.id.toLowerCase(java.util.Locale.US).contains(k)) {
                continue;
            }
            if (e.clickable) {
                hits.add(e);
            } else {
                soft.add(e);
            }
        }
        if (hits.size() == 0) {
            hits = soft;
        }
        if (hits.size() == 0) {
            return "error: 界面上没有 id 含『" + kw + "』的元素，先 <ui/> 看一眼";
        }
        int idx = nth < 0 ? 0 : nth;
        if (idx >= hits.size()) {
            return "error: id 含『" + kw + "』的只有 " + hits.size() + " 个，第 " + (idx + 1) + " 个不存在";
        }
        El hit = hits.get(idx);
        if (hit.clickable) {
            String r = clickIndex(hit.index);
            return r + (hits.size() > 1 ? "（同类 " + hits.size() + " 个，点了第 " + (idx + 1) + " 个）" : "");
        }
        return clickParent(hit);
    }

    public static String clickTextNth(String kw, int nth, boolean exact) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 text=\"按钮文字\"";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return "error: 无障碍没开或拿不到窗口";
        }
        listedAt = System.currentTimeMillis();
        ArrayList<El> hits = new ArrayList<El>();
        ArrayList<El> soft = new ArrayList<El>();
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            String t = e.text.toLowerCase(java.util.Locale.US);
            String ds = e.desc == null ? "" : e.desc.toLowerCase(java.util.Locale.US);
            boolean m = exact ? (t.equals(k) || ds.equals(k)) : (t.contains(k) || ds.contains(k));
            if (!m) {
                continue;
            }
            if (e.clickable) {
                hits.add(e);
            } else {
                soft.add(e);
            }
        }
        if (hits.size() == 0) {
            hits = soft;
        }
        if (hits.size() == 0) {
            return "error: 界面上找不到" + (exact ? "等于" : "含") + "『" + kw + "』的元素，先 <ui/> 看一眼";
        }
        int idx = nth < 0 ? 0 : nth;
        if (idx >= hits.size()) {
            return "error: 『" + kw + "』只有 " + hits.size() + " 个，第 " + (idx + 1) + " 个不存在（nth 从 0 数）";
        }
        El hit = hits.get(idx);
        if (hit.clickable) {
            String r = clickIndex(hit.index);
            return r + (hits.size() > 1 ? "（同名 " + hits.size() + " 个，点了第 " + (idx + 1) + " 个）" : "");
        }
        return clickParent(hit);
    }

    public static String pkg() {
        try {
            AgentService s = Screen.SVC;
            if (s == null) {
                return "?";
            }
            AccessibilityNodeInfo r = s.getRootInActiveWindow();
            if (r == null) {
                return "?";
            }
            String p = String.valueOf(r.getPackageName());
            r.recycle();
            return p;
        } catch (Throwable t) {
            return "?";
        }
    }

    public static ArrayList<El> collect() {
        AgentService s = Screen.SVC;
        if (s == null) {
            return null;
        }
        AccessibilityNodeInfo root = null;
        try {
            root = s.getRootInActiveWindow();
            if (root == null) {
                return null;
            }
            ArrayList<El> out = new ArrayList<El>();
            seq = 0;
            walk(root, out, 0);
            lastEls = out;
            lastAt = System.currentTimeMillis();
            return out;
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (root != null) {
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
    }

    static String textOf(AccessibilityNodeInfo n) {
        try {
            CharSequence tx = n.getText();
            String t = tx != null && tx.length() > 0 ? tx.toString().trim() : "";
            if (t.length() == 0) {
                CharSequence ds = n.getContentDescription();
                t = ds != null ? ds.toString().trim() : "";
            }
            return t.replace('\n', ' ');
        } catch (Throwable t) {
            return "";
        }
    }

    static String descOf(AccessibilityNodeInfo n) {
        try {
            CharSequence ds = n.getContentDescription();
            return ds == null ? "" : ds.toString().trim().replace('\n', ' ');
        } catch (Throwable t) {
            return "";
        }
    }

    static void walk(AccessibilityNodeInfo n, ArrayList<El> out, int depth) {
        if (n == null || depth > 30 || out.size() > 400) {
            return;
        }
        try {
            String text = textOf(n);
            String dsc = descOf(n);
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            boolean useful = (text.length() > 0 || n.isClickable() || n.isEditable() || n.isScrollable())
                    && r.width() > 0 && r.height() > 0;
            if (useful) {
                El e = new El();
                seq++;
                e.index = seq;
                e.text = text;
                e.desc = dsc;
                e.type = shortType(String.valueOf(n.getClassName()));
                String id = "";
                try {
                    id = n.getViewIdResourceName();
                } catch (Throwable t) {
                }
                e.id = id == null ? "" : id.substring(id.lastIndexOf('/') + 1);
                e.rect = r;
                e.clickable = n.isClickable();
                e.editable = n.isEditable();
                e.scrollable = n.isScrollable();
                out.add(e);
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) {
                    walk(c, out, depth + 1);
                    c.recycle();
                }
            }
        } catch (Throwable t) {
        }
    }

    static String shortType(String cls) {
        if (cls == null) {
            return "?";
        }
        int i = cls.lastIndexOf('.');
        return i >= 0 ? cls.substring(i + 1) : cls;
    }

    public static String textAt(int x, int y) {
        ArrayList<El> els = collect();
        if (els == null) {
            return "";
        }
        String best = "";
        int area = Integer.MAX_VALUE;
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            if (e.rect.contains(x, y) && e.text.length() > 0) {
                int a = e.rect.width() * e.rect.height();
                if (a > 0 && a < area) {
                    area = a;
                    best = e.text;
                }
            }
        }
        return best;
    }

    public static El byIndex(int idx) {
        ArrayList<El> els = collect();
        if (els == null) {
            return null;
        }
        for (int i = 0; i < els.size(); i++) {
            if (els.get(i).index == idx) {
                return els.get(i);
            }
        }
        return null;
    }

    public static String clickIndex(int idx) {
        if (System.currentTimeMillis() - listedAt > 45000L) {
            return "error: 这份编号超过 45 秒了，界面可能已经变了，先 <ui/> 重新读一遍";
        }
        El e = byIndex(idx);
        if (e == null) {
            return "error: 没有 [" + idx + "] 号元素，先 <ui/> 重新看一遍";
        }
        int cx = e.rect.centerX();
        int cy = e.rect.centerY();
        String label = e.text.length() > 0 ? e.text : e.id;
        if (e.clickable) {
            try {
                AccessibilityNodeInfo root = Screen.SVC.getRootInActiveWindow();
                if (root != null) {
                    ArrayList<El> els = collect();
                    for (int i = 0; i < els.size(); i++) {
                        if (els.get(i).index == idx) {
                            String r = clickNodeAt(els.get(i));
                            root.recycle();
                            return r;
                        }
                    }
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
        String r = Screen.tap(cx, cy);
        return r.contains("失败") || r.contains("超时") ? "error: 点击失败 " + r : "ok: 点了 [" + idx + "] " + label + " (" + cx + "," + cy + ")";
    }

    public static String longPressIndex(int idx, int ms) {
        El e = byIndex(idx);
        if (e == null) {
            return "error: 没有 [" + idx + "] 号元素，先 <ui/> 重新看一遍";
        }
        String label = e.text.length() > 0 ? e.text : e.id;
        String r = Screen.longPress(e.rect.centerX(), e.rect.centerY(), ms);
        return r.indexOf("失败") >= 0 || r.indexOf("超时") >= 0 ? "error: " + r
                : "ok: 长按 [" + idx + "] " + label + " (" + e.rect.centerX() + "," + e.rect.centerY() + ")";
    }

    public static boolean hasId(String kw) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return false;
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return false;
        }
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            if (e.id.length() > 0 && e.id.toLowerCase(java.util.Locale.US).contains(k)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasText(String kw, boolean exact) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return false;
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return jsHasText(kw, exact);
        }
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            String t = e.text.toLowerCase(java.util.Locale.US);
            if (exact ? t.equals(k) : t.contains(k)) {
                return true;
            }
        }
        return false;
    }

    static boolean jsHasText(String kw, boolean exact) {
        if (Agent.I == null) {
            return false;
        }
        String code = "(function(){try{var t=(document.body?document.body.innerText:'').toLowerCase();"
                + "var k=" + org.json.JSONObject.quote(kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US)) + ";"
                + "return " + (exact ? "t===k" : "t.indexOf(k)>=0") + "?1:0;}catch(e){return -1;}})()";
        String r = Agent.I.readJs(code, 2000);
        return r != null && r.indexOf("1") >= 0;
    }

    public static String longPressNth(String kw, int nth, boolean exact, int ms) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 text=\"按钮文字\"";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return "error: 无障碍没开或拿不到窗口";
        }
        ArrayList<El> hits = new ArrayList<El>();
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            String t = e.text.toLowerCase(java.util.Locale.US);
            String ds = e.desc == null ? "" : e.desc.toLowerCase(java.util.Locale.US);
            boolean m = exact ? (t.equals(k) || ds.equals(k)) : (t.contains(k) || ds.contains(k));
            if (m) {
                hits.add(e);
            }
        }
        if (hits.size() == 0) {
            return "error: 界面上找不到" + (exact ? "等于" : "含") + "『" + kw + "』的元素，先 <ui/> 看一眼";
        }
        int idx = nth < 0 ? 0 : nth;
        if (idx >= hits.size()) {
            return "error: 『" + kw + "』只有 " + hits.size() + " 个，第 " + (idx + 1) + " 个不存在（nth 从 0 数）";
        }
        El hit = hits.get(idx);
        String r = Screen.longPress(hit.rect.centerX(), hit.rect.centerY(), ms);
        boolean bad = r.indexOf("失败") >= 0 || r.indexOf("超时") >= 0;
        return (bad ? "error: " : "ok: ") + "长按『" + hit.text + "』 (" + hit.rect.centerX() + "," + hit.rect.centerY() + ")"
                + (hits.size() > 1 ? "（同名 " + hits.size() + " 个，按了第 " + (idx + 1) + " 个）" : "") + (bad ? " " + r : "");
    }

    public static String longPressId(String idKw, int nth, int ms) {
        String k = idKw == null ? "" : idKw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 id=\"控件 id\"";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return "error: 无障碍没开或拿不到窗口";
        }
        ArrayList<El> hits = new ArrayList<El>();
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            if (e.id.length() > 0 && e.id.toLowerCase(java.util.Locale.US).contains(k)) {
                hits.add(e);
            }
        }
        if (hits.size() == 0) {
            return "error: 界面上没有 id 含『" + idKw + "』的元素，先 <ui/> 看一眼";
        }
        int idx = nth < 0 ? 0 : nth;
        if (idx >= hits.size()) {
            return "error: id 含『" + idKw + "』的只有 " + hits.size() + " 个，第 " + (idx + 1) + " 个不存在";
        }
        El hit = hits.get(idx);
        String r = Screen.longPress(hit.rect.centerX(), hit.rect.centerY(), ms);
        boolean bad = r.indexOf("失败") >= 0 || r.indexOf("超时") >= 0;
        return (bad ? "error: " : "ok: ") + "长按 id=" + hit.id + " (" + hit.rect.centerX() + "," + hit.rect.centerY() + ")"
                + (hits.size() > 1 ? "（同类 " + hits.size() + " 个，按了第 " + (idx + 1) + " 个）" : "") + (bad ? " " + r : "");
    }

    public static String longPressText(String kw, int ms) {
        String k = kw == null ? "" : kw.trim().toLowerCase(java.util.Locale.US);
        if (k.length() == 0) {
            return "error: 要 text=\"按钮文字\"";
        }
        ArrayList<El> els = collect();
        if (els == null) {
            return "error: 无障碍没开或拿不到窗口";
        }
        El hit = null;
        for (int i = 0; i < els.size(); i++) {
            El e = els.get(i);
            String t = e.text.toLowerCase(java.util.Locale.US);
            String ds = e.desc == null ? "" : e.desc.toLowerCase(java.util.Locale.US);
            if (t.contains(k) || ds.contains(k)) {
                hit = e;
                if (t.equals(k) || ds.equals(k)) {
                    break;
                }
            }
        }
        if (hit == null) {
            return "error: 界面上找不到含『" + kw + "』的元素，先 <ui/> 看一眼";
        }
        String r = Screen.longPress(hit.rect.centerX(), hit.rect.centerY(), ms);
        return r.indexOf("失败") >= 0 || r.indexOf("超时") >= 0 ? "error: " + r
                : "ok: 长按『" + hit.text + "』 (" + hit.rect.centerX() + "," + hit.rect.centerY() + ")";
    }

    static String clickNodeAt(El e) {
        AccessibilityNodeInfo root = null;
        try {
            root = Screen.SVC.getRootInActiveWindow();
            if (root == null) {
                return "error: 没有窗口";
            }
            El hit = findInTree(root, e.index);
            if (hit != null && hit.node != null) {
                boolean ok = hit.node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                if (ok) {
                    return "ok: 点了 [" + e.index + "] " + (e.text.length() > 0 ? e.text : e.id);
                }
            }
        } catch (Throwable t) {
        } finally {
            try {
                if (root != null) {
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
        String r = Screen.tap(e.rect.centerX(), e.rect.centerY());
        return r.contains("失败") || r.contains("超时") ? "error: 点击失败 " + r : "ok: 按坐标点了 [" + e.index + "]";
    }

    static El findInTree(AccessibilityNodeInfo n, int idx) {
        ArrayList<El> out = new ArrayList<El>();
        seq = 0;
        walkWithNode(n, out, 0);
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).index == idx) {
                return out.get(i);
            }
        }
        return null;
    }

    static void walkWithNode(AccessibilityNodeInfo n, ArrayList<El> out, int depth) {
        if (n == null || depth > 30 || out.size() > 400) {
            return;
        }
        try {
            String text = textOf(n);
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if ((text.length() > 0 || n.isClickable() || n.isEditable() || n.isScrollable()) && r.width() > 0 && r.height() > 0) {
                seq++;
                El e = new El();
                e.index = seq;
                e.text = text;
                e.desc = descOf(n);
                e.rect = r;
                e.clickable = n.isClickable();
                e.node = n;
                out.add(e);
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) {
                    walkWithNode(c, out, depth + 1);
                }
            }
        } catch (Throwable t) {
        }
    }

    public static String signature() {
        ArrayList<El> els = collect();
        if (els == null) {
            return "";
        }
        listedAt = System.currentTimeMillis();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < els.size() && i < 60; i++) {
            b.append(els.get(i).text).append('|');
        }
        return b.toString().hashCode() + "/" + els.size();
    }
}