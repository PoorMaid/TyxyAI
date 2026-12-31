package com.tyxy.agent.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.Inflater;

public final class Pdf {

    public static final long MAX_FILE = 24L * 1024L * 1024L;
    public static final long MAX_STREAM = 8L * 1024L * 1024L;
    public static final long MAX_OUT = 400L * 1024L;

    public static final class Res {

        public String text = "";
        public String err = "";
        public int streams;
        public int cmap;
        public boolean imageOnly;

        public boolean ok() {
            return err.length() == 0;
        }

        public String brief() {
            if (!ok()) {
                return err;
            }
            if (text.length() == 0) {
                return imageOnly ? "没抽到文字，可能是扫描件或图片型 PDF" : "没抽到文字";
            }
            return "抽出 " + text.length() + " 字（" + streams + " 段内容流，"
                    + (cmap > 0 ? "映射 " + cmap + " 项" : "无字表") + "）";
        }
    }

    public static Res text(File f) {
        Res r = new Res();
        if (f == null || !f.isFile()) {
            r.err = "文件不存在";
            return r;
        }
        if (f.length() > MAX_FILE) {
            r.err = "文件超过 " + Size.human(MAX_FILE) + "，不抽文字";
            return r;
        }
        byte[] all;
        try {
            all = readAll(f);
        } catch (Throwable t) {
            r.err = "读不了文件：" + t.getClass().getSimpleName();
            return r;
        }
        if (all == null || all.length == 0) {
            r.err = "空文件";
            return r;
        }
        try {
            parse(all, r);
        } catch (Throwable t) {
            r.err = "解析失败：" + t.getClass().getSimpleName();
        }
        return r;
    }

    public static Res text(byte[] all) {
        Res r = new Res();
        if (all == null || all.length == 0) {
            r.err = "空数据";
            return r;
        }
        if (all.length > MAX_FILE) {
            r.err = "数据超过 " + Size.human(MAX_FILE) + "，不抽文字";
            return r;
        }
        try {
            parse(all, r);
        } catch (Throwable t) {
            r.err = "解析失败：" + t.getClass().getSimpleName();
        }
        return r;
    }

    static byte[] readAll(File f) throws Exception {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                if (bo.size() + n > MAX_FILE) {
                    break;
                }
                bo.write(b, 0, n);
            }
            return bo.toByteArray();
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    static void parse(byte[] all, Res r) throws Exception {
        ArrayList<byte[]> bodies = new ArrayList<byte[]>();
        int imgDict = 0;
        int i = 0;
        while (true) {
            int k = indexOf(all, "stream", i);
            if (k < 0) {
                break;
            }
            int dictStart = all.length - 1;
            int ds = k - 1;
            int guard = 0;
            while (ds > 0 && guard < 4000) {
                if (all[ds] == '<' && ds + 1 < all.length && all[ds + 1] == '<') {
                    dictStart = ds;
                    break;
                }
                if (all[ds] == '>' && ds + 1 < all.length && all[ds + 1] == '>') {
                    ds--;
                }
                ds--;
                guard++;
            }
            String dict = new String(all, dictStart, Math.max(0, k - dictStart), "ISO-8859-1");
            int s = k + 6;
            if (s < all.length && all[s] == '\r') {
                s++;
            }
            if (s < all.length && all[s] == '\n') {
                s++;
            }
            int e = indexOf(all, "endstream", s);
            if (e < 0) {
                break;
            }
            int len = e - s;
            while (len > 0 && (all[s + len - 1] == '\n' || all[s + len - 1] == '\r')) {
                len--;
            }
            if (dict.indexOf("/Image") >= 0 || dict.indexOf("/DCTDecode") >= 0
                    || dict.indexOf("/JPXDecode") >= 0 || dict.indexOf("/CCITTFaxDecode") >= 0) {
                imgDict++;
            }
            if (len > 0 && len <= MAX_STREAM) {
                byte[] raw = new byte[len];
                System.arraycopy(all, s, raw, 0, len);
                byte[] body = decode(raw, dict);
                if (body != null && body.length > 0) {
                    bodies.add(body);
                }
            }
            i = e + 9;
            if (bodies.size() >= 4000) {
                break;
            }
        }
        r.streams = bodies.size();
        Map<String, String> cmap = new HashMap<String, String>();
        for (int n = 0; n < bodies.size(); n++) {
            byte[] b = bodies.get(n);
            if (has(b, "beginbfchar") || has(b, "beginbfrange")) {
                cmapInto(new String(b, "ISO-8859-1"), cmap);
            }
        }
        r.cmap = cmap.size();
        StringBuilder sb = new StringBuilder();
        int imageOnlyHint = 0;
        for (int n = 0; n < bodies.size(); n++) {
            byte[] b = bodies.get(n);
            if (has(b, "beginbfchar") || has(b, "beginbfrange")) {
                continue;
            }
            String s = new String(b, "ISO-8859-1");
            boolean maybeContent = s.indexOf("Tj") >= 0 || s.indexOf("TJ") >= 0 || s.indexOf("Td") >= 0
                    || s.indexOf("BT") >= 0;
            if (!maybeContent) {
                if (s.indexOf("/Image") >= 0 || s.indexOf("/DCTDecode") >= 0) {
                    imageOnlyHint++;
                }
                continue;
            }
            String t = extract(s, cmap);
            if (t.trim().length() > 0) {
                if (sb.length() > 0) {
                    sb.append('\n');
                }
                sb.append(t.trim());
                if (sb.length() > MAX_OUT) {
                    sb.setLength((int) MAX_OUT);
                    break;
                }
            }
        }
        r.text = tidy(sb.toString());
        if (r.text.trim().length() == 0 && (imageOnlyHint > 0 || imgDict > 0)) {
            r.imageOnly = true;
        }
    }

    static byte[] decode(byte[] raw, String dict) {
        if (dict.indexOf("FlateDecode") >= 0) {
            return inflate(raw);
        }
        if (dict.indexOf("Filter") >= 0) {
            return null;
        }
        return raw;
    }

    static byte[] inflate(byte[] raw) {
        Inflater f = new Inflater();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            f.setInput(raw);
            byte[] b = new byte[16384];
            while (!f.finished()) {
                int n = f.inflate(b);
                if (n <= 0) {
                    if (f.needsInput() || f.needsDictionary()) {
                        break;
                    }
                    break;
                }
                bo.write(b, 0, n);
                if (bo.size() > MAX_STREAM) {
                    break;
                }
            }
        } catch (Throwable t) {
            return bo.size() > 0 ? bo.toByteArray() : null;
        } finally {
            f.end();
        }
        return bo.size() > 0 ? bo.toByteArray() : null;
    }

    static void cmapInto(String s, Map<String, String> map) {
        int i = 0;
        while (true) {
            int a = s.indexOf("beginbfchar", i);
            if (a < 0) {
                break;
            }
            int b = s.indexOf("endbfchar", a);
            if (b < 0) {
                b = s.length();
            }
            int p = a + 11;
            while (p < b) {
                int lt = s.indexOf('<', p);
                if (lt < 0 || lt >= b) {
                    break;
                }
                int gt = s.indexOf('>', lt);
                if (gt < 0 || gt > b) {
                    break;
                }
                String src = s.substring(lt + 1, gt).trim();
                int lt2 = s.indexOf('<', gt);
                if (lt2 < 0 || lt2 >= b) {
                    break;
                }
                int gt2 = s.indexOf('>', lt2);
                if (gt2 < 0 || gt2 > b) {
                    break;
                }
                String dst = s.substring(lt2 + 1, gt2).trim();
                String k = hexKey(src);
                String v = hexText(dst);
                if (k.length() > 0 && v.length() > 0 && !map.containsKey(k)) {
                    map.put(k, v);
                }
                p = gt2 + 1;
            }
            i = b + 9;
        }
        i = 0;
        while (true) {
            int a = s.indexOf("beginbfrange", i);
            if (a < 0) {
                break;
            }
            int b = s.indexOf("endbfrange", a);
            if (b < 0) {
                b = s.length();
            }
            int p = a + 12;
            while (p < b) {
                int lt = s.indexOf('<', p);
                if (lt < 0 || lt >= b) {
                    break;
                }
                int gt = s.indexOf('>', lt);
                if (gt < 0 || gt > b) {
                    break;
                }
                String lo = s.substring(lt + 1, gt).trim();
                int lt2 = s.indexOf('<', gt);
                if (lt2 < 0 || lt2 >= b) {
                    break;
                }
                int gt2 = s.indexOf('>', lt2);
                if (gt2 < 0 || gt2 > b) {
                    break;
                }
                String hi = s.substring(lt2 + 1, gt2).trim();
                int lt3 = s.indexOf('<', gt2);
                if (lt3 < 0 || lt3 >= b) {
                    break;
                }
                int gt3 = s.indexOf('>', lt3);
                if (gt3 < 0 || gt3 > b) {
                    break;
                }
                String dst = s.substring(lt3 + 1, gt3).trim();
                int l = hexInt(lo);
                int h = hexInt(hi);
                int base = hexInt(dst);
                int width = lo.length() / 2;
                if (l >= 0 && h >= l && h - l <= 4096 && base >= 0) {
                    for (int v = l; v <= h; v++) {
                        String k = padHex(v, width);
                        if (k.length() > 0 && !map.containsKey(k)) {
                            map.put(k, new String(Character.toChars(base + (v - l))));
                        }
                    }
                }
                p = gt3 + 1;
            }
            i = b + 10;
        }
    }

    static String extract(String s, Map<String, String> cmap) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '(') {
                StringBuilder lit = new StringBuilder();
                int depth = 1;
                i++;
                while (i < n && depth > 0) {
                    char d = s.charAt(i);
                    if (d == '\\') {
                        i++;
                        if (i >= n) {
                            break;
                        }
                        char e = s.charAt(i);
                        if (e == 'n') {
                            lit.append('\n');
                        } else if (e == 'r') {
                            lit.append('\r');
                        } else if (e == 't') {
                            lit.append('\t');
                        } else if (e == 'b') {
                            lit.append('\b');
                        } else if (e == 'f') {
                            lit.append('\f');
                        } else if (e >= '0' && e <= '7') {
                            int v = 0;
                            int k = 0;
                            while (k < 3 && i < n && s.charAt(i) >= '0' && s.charAt(i) <= '7') {
                                v = v * 8 + (s.charAt(i) - '0');
                                i++;
                                k++;
                            }
                            i--;
                            lit.append((char) (v & 0xFF));
                        } else if (e == '\n' || e == '\r') {
                        } else {
                            lit.append(e);
                        }
                        i++;
                        continue;
                    }
                    if (d == '(') {
                        depth++;
                    } else if (d == ')') {
                        depth--;
                        if (depth == 0) {
                            i++;
                            break;
                        }
                    }
                    lit.append(d);
                    i++;
                }
                out.append(mapLit(lit.toString(), cmap));
                continue;
            }
            if (c == '<' && i + 1 < n && s.charAt(i + 1) != '<') {
                int gt = s.indexOf('>', i);
                if (gt < 0) {
                    break;
                }
                String hex = s.substring(i + 1, gt).trim();
                out.append(mapHex(hex, cmap));
                i = gt + 1;
                continue;
            }
            if (c == 'T' && i + 1 < n) {
                char d = s.charAt(i + 1);
                if (d == 'd' || d == 'D' || d == 'm' || d == '*' || (d == 'T')) {
                    out.append('\n');
                }
                i += 2;
                continue;
            }
            if (c == 'E' && i + 1 < n && s.charAt(i + 1) == 'T') {
                out.append('\n');
                i += 2;
                continue;
            }
            if (c == ']') {
                out.append(' ');
                i++;
                continue;
            }
            i++;
        }
        return out.toString();
    }

    static String mapLit(String lit, Map<String, String> cmap) {
        if (cmap.isEmpty()) {
            return lit;
        }
        if (lit.length() % 2 == 0) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i + 1 < lit.length(); i += 2) {
                String k = padHex(((lit.charAt(i) & 0xFF) << 8) | (lit.charAt(i + 1) & 0xFF), 2);
                String v = cmap.get(k);
                if (v == null) {
                    sb.append(lit.charAt(i)).append(lit.charAt(i + 1));
                } else {
                    sb.append(v);
                }
            }
            return sb.toString();
        }
        return lit;
    }

    static String mapHex(String hex, Map<String, String> cmap) {
        if (hex.length() == 0) {
            return "";
        }
        if (cmap.isEmpty()) {
            return hexText(hex);
        }
        String h = hex.replaceAll("[^0-9A-Fa-f]", "");
        if (h.length() % 2 != 0) {
            h = h + "0";
        }
        StringBuilder sb = new StringBuilder();
        int step = 2;
        for (int i = 0; i < h.length(); i += step) {
            if (i + step > h.length()) {
                break;
            }
            String k = h.substring(i, i + step).toUpperCase(java.util.Locale.ROOT);
            String v = cmap.get(k);
            if (v == null && i + 4 <= h.length()) {
                String k2 = h.substring(i, i + 4).toUpperCase(java.util.Locale.ROOT);
                String v2 = cmap.get(k2);
                if (v2 != null) {
                    sb.append(v2);
                    i += 2;
                    continue;
                }
            }
            if (v == null) {
                sb.append((char) Integer.parseInt(k, 16));
            } else {
                sb.append(v);
            }
        }
        return sb.toString();
    }

    static String tidy(String s) {
        if (s.length() == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int blank = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') {
                continue;
            }
            if (c == '\n') {
                blank++;
                if (blank > 2) {
                    continue;
                }
                sb.append('\n');
                continue;
            }
            if (c == ' ' || c == '\t') {
                if (sb.length() == 0 || sb.charAt(sb.length() - 1) == ' ') {
                    continue;
                }
            }
            if (c < 32 && c != '\n') {
                continue;
            }
            blank = 0;
            sb.append(c);
        }
        String t = sb.toString().trim();
        int bad = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= 0xE000 && c <= 0xF8FF) {
                bad++;
            }
        }
        if (t.length() > 0 && bad * 100 / t.length() > 30) {
            return "";
        }
        return t;
    }

    static boolean has(byte[] b, String s) {
        return indexOf(b, s, 0) >= 0;
    }

    static int indexOf(byte[] b, String s, int from) {
        byte[] t = s.getBytes();
        int lim = b.length - t.length;
        for (int i = Math.max(0, from); i <= lim; i++) {
            boolean m = true;
            for (int k = 0; k < t.length; k++) {
                if (b[i + k] != t[k]) {
                    m = false;
                    break;
                }
            }
            if (m) {
                return i;
            }
        }
        return -1;
    }

    static String hexKey(String hex) {
        String h = hex.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(java.util.Locale.ROOT);
        return h.length() >= 2 ? h : "";
    }

    static String hexText(String hex) {
        String h = hex.replaceAll("[^0-9A-Fa-f]", "");
        if (h.length() == 0) {
            return "";
        }
        if (h.length() % 2 != 0) {
            h = "0" + h;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i + 3 < h.length() + 1; i += 4) {
            if (i + 4 > h.length()) {
                break;
            }
            int v = Integer.parseInt(h.substring(i, i + 4), 16);
            if (v != 0) {
                sb.append((char) v);
            }
        }
        if (sb.length() == 0) {
            for (int i = 0; i + 1 < h.length(); i += 2) {
                int v = Integer.parseInt(h.substring(i, i + 2), 16);
                if (v != 0) {
                    sb.append((char) v);
                }
            }
        }
        return sb.toString();
    }

    static int hexInt(String hex) {
        String h = hex.replaceAll("[^0-9A-Fa-f]", "");
        if (h.length() == 0) {
            return -1;
        }
        try {
            return Integer.parseInt(h, 16);
        } catch (Throwable t) {
            return -1;
        }
    }

    static String padHex(int v, int width) {
        String s = Integer.toHexString(v).toUpperCase(java.util.Locale.ROOT);
        while (s.length() < width) {
            s = "0" + s;
        }
        return width > 0 && s.length() > width ? s.substring(s.length() - width) : s;
    }
}
