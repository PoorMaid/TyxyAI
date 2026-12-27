package com.tyxy.agent;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.os.Environment;
import android.os.StatFs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Gadgets {

    private static final Pattern WORD_ANY = Pattern.compile("[A-Za-z0-9_']+|[\u4e00-\u9fa5]");
    private static final Pattern WORD_FREQ = Pattern.compile("[A-Za-z][A-Za-z0-9_'-]{1,}|[\u4e00-\u9fa5]{2,4}");
    private static final Pattern ENTITY_NUM = Pattern.compile("&#(x?)([0-9a-fA-F]+);");

    static String trimNum(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return String.valueOf(v);
        }
        if (Math.abs(v - Math.rint(v)) < 0.0000001 && Math.abs(v) < 1e15) {
            return String.valueOf((long) Math.rint(v));
        }
        String s = String.format(Locale.US, "%.10f", v);
        while (s.indexOf('.') >= 0 && (s.endsWith("0") || s.endsWith("."))) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    static class P {
        String s;
        int i;

        P(String s) {
            this.s = s;
            this.i = 0;
        }

        void skip() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
                i++;
            }
        }

        boolean eat(char c) {
            skip();
            if (i < s.length() && s.charAt(i) == c) {
                i++;
                return true;
            }
            return false;
        }

        double expr() {
            double v = term();
            while (true) {
                skip();
                if (eat('+')) {
                    v = v + term();
                } else if (eat('-')) {
                    v = v - term();
                } else {
                    return v;
                }
            }
        }

        double term() {
            double v = unary();
            while (true) {
                skip();
                if (eat('*')) {
                    v = v * unary();
                } else if (eat('/')) {
                    double d = unary();
                    if (d == 0) {
                        throw new RuntimeException("不能除以 0");
                    }
                    v = v / d;
                } else if (eat('%')) {
                    double d = unary();
                    if (d == 0) {
                        throw new RuntimeException("不能对 0 取余");
                    }
                    v = v % d;
                } else {
                    return v;
                }
            }
        }

        double unary() {
            skip();
            if (eat('-')) {
                return -unary();
            }
            if (eat('+')) {
                return unary();
            }
            return power();
        }

        double power() {
            double v = atom();
            skip();
            if (i < s.length() && s.charAt(i) == '^') {
                i++;
                v = Math.pow(v, unary());
            }
            return v;
        }

        double atom() {
            skip();
            if (i >= s.length()) {
                throw new RuntimeException("算式不完整");
            }
            char c = s.charAt(i);
            if (c == '(') {
                i++;
                double v = expr();
                if (!eat(')')) {
                    throw new RuntimeException("括号没闭合");
                }
                return v;
            }
            if (Character.isDigit(c) || c == '.') {
                int st = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) {
                    i++;
                }
                return Double.parseDouble(s.substring(st, i));
            }
            if (Character.isLetter(c)) {
                int st = i;
                while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) {
                    i++;
                }
                String fn = s.substring(st, i).toLowerCase(Locale.US);
                if (fn.equals("pi")) {
                    return Math.PI;
                }
                if (fn.equals("e")) {
                    return Math.E;
                }
                if (!eat('(')) {
                    throw new RuntimeException("不认识 " + fn + "，函数要写成 sqrt(9)");
                }
                double a = expr();
                double b2 = 0;
                boolean two = false;
                if (eat(',')) {
                    b2 = expr();
                    two = true;
                }
                if (!eat(')')) {
                    throw new RuntimeException(fn + " 的括号没闭合");
                }
                if (fn.equals("sqrt")) {
                    return Math.sqrt(a);
                }
                if (fn.equals("abs")) {
                    return Math.abs(a);
                }
                if (fn.equals("round")) {
                    return Math.rint(a);
                }
                if (fn.equals("floor")) {
                    return Math.floor(a);
                }
                if (fn.equals("ceil")) {
                    return Math.ceil(a);
                }
                if (fn.equals("ln")) {
                    return Math.log(a);
                }
                if (fn.equals("log")) {
                    return Math.log10(a);
                }
                if (fn.equals("sin")) {
                    return Math.sin(a);
                }
                if (fn.equals("cos")) {
                    return Math.cos(a);
                }
                if (fn.equals("tan")) {
                    return Math.tan(a);
                }
                if (fn.equals("pow") && two) {
                    return Math.pow(a, b2);
                }
                if (fn.equals("min") && two) {
                    return Math.min(a, b2);
                }
                if (fn.equals("max") && two) {
                    return Math.max(a, b2);
                }
                throw new RuntimeException("不认识函数 " + fn);
            }
            throw new RuntimeException("第 " + (i + 1) + " 个字符看不懂：" + c);
        }
    }

    public static String calc(String in) {
        String s = in == null ? "" : in.trim();
        if (s.length() == 0) {
            return "error: 要 expr=\"1+2*3\"，支持 + - * / % ^ 括号和 sqrt/abs/round/floor/ceil/pow/min/max/log/ln/pi";
        }
        try {
            P p = new P(s);
            double v = p.expr();
            p.skip();
            if (p.i < p.s.length()) {
                return "error: 第 " + (p.i + 1) + " 个字符看不懂：" + p.s.charAt(p.i);
            }
            return trimNum(v);
        } catch (Throwable t) {
            return "error: " + t.getMessage();
        }
    }

    public static String timeCall(String at, String fmt, String a, String b) {
        return timeCall(at, fmt, a, b, "");
    }

    static long addOffset(long base, String add) {
        String s = add == null ? "" : add.trim().toLowerCase(Locale.US);
        if (s.length() < 2) {
            return base;
        }
        char sign = s.charAt(0);
        if (sign != '+' && sign != '-') {
            return base;
        }
        int i = 1;
        while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) {
            i++;
        }
        double n = Double.parseDouble(s.substring(1, i));
        String u = s.substring(i).trim();
        long ms;
        if (u.startsWith("w") || u.indexOf('周') >= 0) {
            ms = (long) (n * 604800000L);
        } else if (u.startsWith("d") || u.indexOf('天') >= 0 || u.indexOf('日') >= 0) {
            ms = (long) (n * 86400000L);
        } else if (u.startsWith("h") || u.indexOf("时") >= 0) {
            ms = (long) (n * 3600000L);
        } else if (u.startsWith("m") || u.indexOf("分") >= 0) {
            ms = (long) (n * 60000L);
        } else if (u.startsWith("s") || u.indexOf("秒") >= 0) {
            ms = (long) (n * 1000L);
        } else {
            ms = (long) (n * 86400000L);
        }
        return base + (sign == '-' ? -ms : ms);
    }

    public static String timeCall(String at, String fmt, String a, String b, String add) {
        try {
            TimeZone tz = TimeZone.getDefault();
            String f = fmt == null || fmt.trim().length() == 0 ? "yyyy-MM-dd HH:mm:ss EEEE" : fmt.trim();
            StringBuilder sb = new StringBuilder();
            if (a != null && a.trim().length() > 0 && b != null && b.trim().length() > 0) {
                long t1 = parseTime(a.trim());
                long t2 = parseTime(b.trim());
                long d = t2 - t1;
                long abs = Math.abs(d);
                sb.append("相差：").append(abs / 86400000L).append(" 天 ")
                        .append((abs % 86400000L) / 3600000L).append(" 小时 ")
                        .append((abs % 3600000L) / 60000L).append(" 分 ")
                        .append((abs % 60000L) / 1000L).append(" 秒");
                if (d < 0) {
                    sb.append("（后一个更早）");
                }
                sb.append('\n');
                sb.append("a：").append(new SimpleDateFormat(f, Locale.CHINA).format(new Date(t1))).append('\n');
                sb.append("b：").append(new SimpleDateFormat(f, Locale.CHINA).format(new Date(t2))).append('\n');
                return sb.toString();
            }
            long t = at == null || at.trim().length() == 0 ? System.currentTimeMillis() : parseTime(at.trim());
            String addTxt = "";
            if (add != null && add.trim().length() > 0) {
                long t2 = addOffset(t, add);
                addTxt = "原时间 +" + add.trim() + " = " + new SimpleDateFormat(f, Locale.CHINA).format(new Date(t2)) + "\n";
                t = t2;
            }
            SimpleDateFormat sdf = new SimpleDateFormat(f, Locale.CHINA);
            sdf.setTimeZone(tz);
            sb.append("现在：").append(sdf.format(new Date(t))).append('\n');
            sb.append("时间戳：").append(t / 1000L).append(" 秒 / ").append(t).append(" 毫秒\n");
            sb.append("时区：").append(tz.getID()).append("（UTC").append(offText(tz.getOffset(t))).append("）\n");
            if (addTxt.length() > 0) {
                sb.insert(0, addTxt);
            }
            sb.append("今年第 ").append(new SimpleDateFormat("D", Locale.US).format(new Date(t))).append(" 天，第 ")
                    .append(new SimpleDateFormat("w", Locale.US).format(new Date(t))).append(" 周");
            return sb.toString();
        } catch (Throwable t) {
            return "error: " + t.getMessage();
        }
    }

    static String offText(int ms) {
        int m = ms / 60000;
        int h = m / 60;
        int r = Math.abs(m % 60);
        return (h >= 0 ? "+" : "") + h + ":" + (r < 10 ? "0" + r : String.valueOf(r));
    }

    static long parseTime(String s) {
        if (s.matches("-?\\d+")) {
            long v = Long.parseLong(s);
            if (Math.abs(v) < 100000000000L) {
                return v * 1000L;
            }
            return v;
        }
        String[] pats = new String[]{"yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd", "yyyy/MM/dd HH:mm", "yyyy/MM/dd", "MM-dd HH:mm"};
        for (int i = 0; i < pats.length; i++) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(pats[i], Locale.CHINA);
                f.setLenient(false);
                Date d = f.parse(s);
                if (d != null) {
                    if (pats[i].equals("MM-dd HH:mm")) {
                        Calendar nowC = Calendar.getInstance();
                        Calendar dc = Calendar.getInstance();
                        dc.setTime(d);
                        dc.set(Calendar.YEAR, nowC.get(Calendar.YEAR));
                        d = dc.getTime();
                    }
                    return d.getTime();
                }
            } catch (Throwable t) {
            }
        }
        throw new RuntimeException("看不懂这个时间：" + s);
    }

    public static String du(String path, int top, int depth) {
        try {
            File root = new File(path == null || path.trim().length() == 0 ? "/sdcard" : path.trim());
            if (!root.exists()) {
                return "error: 没有这个路径 " + root.getAbsolutePath();
            }
            if (root.isFile()) {
                return root.getAbsolutePath() + "  " + size(root.length());
            }
            File[] kids = root.listFiles();
            if (kids == null) {
                return "error: 读不了这个目录（权限）";
            }
            final HashMap<String, long[]> map = new HashMap<String, long[]>();
            for (int i = 0; i < kids.length; i++) {
                long[] box = new long[]{0, 0};
                walk(kids[i], box, 0, depth, 60000);
                map.put(kids[i].getName() + (kids[i].isDirectory() ? "/" : ""), box);
                if (i % 5 == 0) {
                    try {
                        Agent.status("在算目录大小 " + (i + 1) + "/" + kids.length);
                    } catch (Throwable t) {
                    }
                }
            }
            List<String> keys = new ArrayList<String>(map.keySet());
            Collections.sort(keys, new Comparator<String>() {
                public int compare(String x, String y) {
                    long a = map.get(x)[0];
                    long b = map.get(y)[0];
                    return a > b ? -1 : (a < b ? 1 : 0);
                }
            });
            StringBuilder sb = new StringBuilder();
            long total = 0;
            for (int i = 0; i < keys.size(); i++) {
                total += map.get(keys.get(i))[0];
            }
            sb.append(root.getAbsolutePath()).append("  合计 ").append(size(total)).append('\n');
            int lim = top <= 0 ? 20 : top;
            for (int i = 0; i < keys.size() && i < lim; i++) {
                long[] box = map.get(keys.get(i));
                long pct = total <= 0 ? 0 : box[0] * 100 / total;
                sb.append(pct).append("%  ").append(size(box[0])).append("  ").append(keys.get(i))
                        .append("（").append(box[1]).append(" 个文件）\n");
            }
            if (keys.size() > lim) {
                sb.append("（只列前 ").append(lim).append(" 项，共 ").append(keys.size()).append(" 项）");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    static void walk(File f, long[] box, int d, int maxDepth, int budget) {
        if (box[1] > budget) {
            return;
        }
        if (f.isFile()) {
            box[0] += f.length();
            box[1]++;
            return;
        }
        if (d >= (maxDepth <= 0 ? 12 : maxDepth)) {
            return;
        }
        File[] kids = f.listFiles();
        if (kids == null) {
            return;
        }
        for (int i = 0; i < kids.length; i++) {
            walk(kids[i], box, d + 1, maxDepth, budget);
        }
    }

    static String size(long b) {
        return com.tyxy.agent.core.Size.human(b);
    }

    public static String mem(Context c) {
        StringBuilder sb = new StringBuilder();
        try {
            Runtime r = Runtime.getRuntime();
            long max = r.maxMemory();
            long total = r.totalMemory();
            long free = r.freeMemory();
            sb.append("本应用内存：用了 ").append(size(total - free)).append(" / 上限 ").append(size(max)).append('\n');
        } catch (Throwable t) {
        }
        try {
            sb.append("系统内存：").append(meminfo()).append('\n');
        } catch (Throwable t) {
        }
        try {
            StatFs in = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long b = in.getBlockSizeLong();
            sb.append("内部存储：剩 ").append(size(in.getAvailableBlocksLong() * b))
                    .append(" / 共 ").append(size(in.getBlockCountLong() * b)).append('\n');
        } catch (Throwable t) {
        }
        try {
            File ext = Environment.getExternalStorageDirectory();
            StatFs es = new StatFs(ext.getAbsolutePath());
            long b2 = es.getBlockSizeLong();
            sb.append("外部存储：剩 ").append(size(es.getAvailableBlocksLong() * b2))
                    .append(" / 共 ").append(size(es.getBlockCountLong() * b2)).append('\n');
        } catch (Throwable t) {
        }
        try {
            String load = readSmall("/proc/loadavg", 200);
            if (load.length() > 0) {
                sb.append("负载：").append(load.trim()).append('\n');
            }
        } catch (Throwable t) {
        }
        try {
            String up = readSmall("/proc/uptime", 200);
            if (up.length() > 0) {
                String[] p = up.trim().split("\\s+");
                long sec = (long) Double.parseDouble(p[0]);
                sb.append("开机：").append(sec / 86400).append(" 天 ").append((sec % 86400) / 3600).append(" 小时 ")
                        .append((sec % 3600) / 60).append(" 分");
            }
        } catch (Throwable t) {
        }
        return sb.toString().trim();
    }

    static String meminfo() {
        try {
            String s = readSmall("/proc/meminfo", 4000);
            long tot = 0;
            long avail = 0;
            String[] ls = s.split("\n");
            for (int i = 0; i < ls.length; i++) {
                String l = ls[i];
                if (l.startsWith("MemTotal:")) {
                    tot = numKb(l);
                } else if (l.startsWith("MemAvailable:")) {
                    avail = numKb(l);
                }
            }
            if (tot <= 0) {
                return s.length() > 200 ? s.substring(0, 200) : s;
            }
            return "共 " + size(tot * 1024L) + "，可用 " + size(avail * 1024L) + "，已用 " + size((tot - avail) * 1024L);
        } catch (Throwable t) {
            return "";
        }
    }

    static long numKb(String line) {
        try {
            String[] p = line.replaceAll("[^0-9]", " ").trim().split("\\s+");
            return Long.parseLong(p[0]);
        } catch (Throwable t) {
            return 0;
        }
    }

    static String readSmall(String path, int max) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(path);
            byte[] b = new byte[max];
            int n = in.read(b);
            if (n <= 0) {
                return "";
            }
            return new String(b, 0, n, "UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String img(String path, String out, int w, int h, int rotate, String crop, int q, String fmt) {
        return img(path, out, w, h, rotate, crop, q, fmt, "");
    }

    static boolean isImage(String n) {
        String e = n.toLowerCase(Locale.US);
        return e.endsWith(".jpg") || e.endsWith(".jpeg") || e.endsWith(".png") || e.endsWith(".webp") || e.endsWith(".bmp");
    }

    public static String img(String path, String out, int w, int h, int rotate, String crop, int q, String fmt, String wm) {
        Bitmap bm = null;
        Bitmap step = null;
        try {
            if (path == null || path.trim().length() == 0) {
                return "error: 要 path=\"图片路径\"";
            }
            File src = new File(path.trim());
            if (src.isDirectory()) {
                File outDir = new File(out == null || out.trim().length() == 0
                        ? new File(src, "tyxy-out").getAbsolutePath() : out.trim());
                if (!outDir.exists()) {
                    outDir.mkdirs();
                }
                File[] ks = src.listFiles();
                if (ks == null) {
                    return "error: 读不了这个目录";
                }
                String f3 = fmt == null || fmt.trim().length() == 0 ? "jpg" : fmt.trim().toLowerCase(Locale.US);
                int ok = 0;
                int bad = 0;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < ks.length && ok < 80; i++) {
                    if (!ks[i].isFile() || !isImage(ks[i].getName())) {
                        continue;
                    }
                    String on = stripExt(ks[i].getName()) + "." + f3;
                    String r = img(ks[i].getAbsolutePath(), new File(outDir, on).getAbsolutePath(),
                            w, h, rotate, crop, q, f3, wm);
                    if (r.startsWith("error")) {
                        bad++;
                        sb.append("✗ ").append(ks[i].getName()).append(' ').append(r).append('\n');
                    } else {
                        ok++;
                    }
                    try {
                        Agent.status("批量改图 " + ok + " 张");
                    } catch (Throwable t) {
                    }
                }
                return "批量完成：成功 " + ok + " 张，失败 " + bad + " 张\n输出目录：" + outDir.getAbsolutePath()
                        + (bad > 0 ? "\n" + sb : "");
            }
            if (!src.exists() || !src.isFile()) {
                return "error: 没有这个文件 " + src.getAbsolutePath();
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(src.getAbsolutePath(), o);
            int ow = o.outWidth;
            int oh = o.outHeight;
            if (ow <= 0 || oh <= 0) {
                return "error: 这不是能打开的图片";
            }
            int wantW = w > 0 ? w : (h > 0 ? (int) (ow * (h / (double) oh)) : ow);
            int wantH = h > 0 ? h : (w > 0 ? (int) (oh * (w / (double) ow)) : oh);
            BitmapFactory.Options d = new BitmapFactory.Options();
            int sample = 1;
            while (ow / (sample * 2) >= wantW * 2 && oh / (sample * 2) >= wantH * 2) {
                sample *= 2;
            }
            d.inSampleSize = sample;
            d.inPreferredConfig = Bitmap.Config.ARGB_8888;
            bm = BitmapFactory.decodeFile(src.getAbsolutePath(), d);
            if (bm == null) {
                return "error: 解码失败";
            }
            Matrix m = new Matrix();
            if (rotate != 0) {
                m.postRotate(rotate % 360);
            }
            if (wantW > 0 && wantH > 0 && (wantW != bm.getWidth() || wantH != bm.getHeight())) {
                m.postScale(wantW / (float) bm.getWidth(), wantH / (float) bm.getHeight());
            }
            step = bm;
            if (!m.isIdentity()) {
                step = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
            }
            if (crop != null && crop.trim().length() > 0) {
                String[] ps = crop.split(",");
                if (ps.length >= 4) {
                    int cw = step.getWidth();
                    int ch = step.getHeight();
                    int l = numOr(ps[0], 0, cw);
                    int tp = numOr(ps[1], 0, ch);
                    int r = numOr(ps[2], cw, cw);
                    int b = numOr(ps[3], ch, ch);
                    if (r > l && b > tp && l >= 0 && tp >= 0 && r <= cw && b <= ch) {
                        Bitmap cropped = Bitmap.createBitmap(step, l, tp, r - l, b - tp);
                        if (step != bm) {
                            step.recycle();
                        }
                        step = cropped;
                    }
                }
            }
            if (wm != null && wm.trim().length() > 0) {
                try {
                    Bitmap cb = step.copy(Bitmap.Config.ARGB_8888, true);
                    android.graphics.Canvas cv = new android.graphics.Canvas(cb);
                    android.graphics.Paint pt = new android.graphics.Paint();
                    pt.setAntiAlias(true);
                    pt.setTextSize(Math.max(14, cb.getWidth() / 22f));
                    pt.setColor(0xF2FFFFFF);
                    float tw = pt.measureText(wm.trim());
                    android.graphics.Paint bgp = new android.graphics.Paint();
                    bgp.setColor(0x66000000);
                    float pad = Math.max(8f, cb.getWidth() / 120f);
                    float bx = cb.getWidth() - tw - pad;
                    float by = cb.getHeight() - pad;
                    cv.drawRect(cb.getWidth() - tw - pad * 2, by - pt.getTextSize(), cb.getWidth(), cb.getHeight(), bgp);
                    cv.drawText(wm.trim(), bx, by, pt);
                    if (step != bm) {
                        step.recycle();
                    }
                    step = cb;
                } catch (Throwable t) {
                }
            }
            String f2 = fmt == null || fmt.trim().length() == 0 ? "jpg" : fmt.trim().toLowerCase(Locale.US);
            String outp = out == null || out.trim().length() == 0
                    ? new File(src.getParentFile(), stripExt(src.getName()) + "-tyxy." + f2).getAbsolutePath()
                    : out.trim();
            File of = new File(outp);
            if (of.getParentFile() != null && !of.getParentFile().exists()) {
                of.getParentFile().mkdirs();
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            Bitmap.CompressFormat cf = f2.equals("png") ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG;
            int qq = q <= 0 ? 85 : Math.min(100, q);
            step.compress(cf, qq, bo);
            FileOutputStream fo = new FileOutputStream(of);
            try {
                fo.write(bo.toByteArray());
                fo.flush();
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
            String res = "原图 " + ow + "x" + oh + " " + size(src.length()) + "\n"
                    + "输出 " + step.getWidth() + "x" + step.getHeight() + " " + size(of.length()) + "\n" + of.getAbsolutePath();
            return res;
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            if (step != null && step != bm && !step.isRecycled()) {
                step.recycle();
            }
            if (bm != null && !bm.isRecycled()) {
                bm.recycle();
            }
        }
    }

    static String stripExt(String n) {
        int i = n.lastIndexOf('.');
        return i <= 0 ? n : n.substring(0, i);
    }

    static int numOr(String s, int def, int base) {
        try {
            String v = s.trim();
            if (v.endsWith("%")) {
                return (int) (base * Double.parseDouble(v.substring(0, v.length() - 1)) / 100.0);
            }
            return (int) Double.parseDouble(v);
        } catch (Throwable t) {
            return def;
        }
    }

    public static String dl(Context c, String url, String path, int maxMb) {
        HttpURLConnection conn = null;
        java.io.InputStream in = null;
        java.io.FileOutputStream fo = null;
        File of = null;
        try {
            if (url == null || url.trim().length() == 0) {
                return "error: 要 url=\"https://…\"";
            }
            String u = url.trim();
            String name = u;
            int q = name.indexOf('?');
            if (q > 0) {
                name = name.substring(0, q);
            }
            int sl = name.lastIndexOf('/');
            if (sl >= 0) {
                name = name.substring(sl + 1);
            }
            if (name.length() == 0) {
                name = "download-" + System.currentTimeMillis() + ".bin";
            }
            String dir = path;
            if (dir == null || dir.trim().length() == 0) {
                dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name).getAbsolutePath();
            } else if (dir.trim().endsWith("/")) {
                dir = dir.trim() + name;
            }
            of = new File(dir.trim());
            if (of.getParentFile() != null && !of.getParentFile().exists()) {
                of.getParentFile().mkdirs();
            }
            long cap = (maxMb <= 0 ? 200 : maxMb) * 1048576L;
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            int code = conn.getResponseCode();
            if (code >= 400) {
                return "error: 服务器回了 " + code + "（" + conn.getResponseMessage() + "）";
            }
            long len = conn.getContentLength();
            if (len > cap) {
                return "error: 文件 " + size(len) + " 超过上限 " + (cap / 1048576L) + " MB，想下就调大 max";
            }
            in = conn.getInputStream();
            fo = new FileOutputStream(of);
            byte[] buf = new byte[16384];
            long got = 0;
            long mark = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                got += n;
                if (got - mark > 524288L) {
                    mark = got;
                    try {
                        Agent.status("下载 " + size(got) + (len > 0 ? " / " + size(len) : ""));
                    } catch (Throwable t) {
                    }
                }
                if (got > cap) {
                    of.delete();
                    return "error: 超过 " + (cap / 1048576L) + " MB 上限，已中止并删掉半截文件";
                }
                fo.write(buf, 0, n);
            }
            String type = conn.getContentType();
            return "ok  " + size(got) + (len > 0 ? " / " + size(len) : "") + "\n" + of.getAbsolutePath()
                    + (type != null && type.length() > 0 ? "\n类型：" + type : "");
        } catch (Throwable t) {
            String hint = "";
            try {
                if (Perm.allFiles(Agent.UI) == false) {
                    hint = "\n（可能是没给「所有文件访问」，去 <settings name=\"storage\"/> 打开，或换个能写的目录，比如 /sdcard/Android/data/com.tyxy.agent/files/）";
                }
            } catch (Throwable t2) {
            }
            return "error: " + t + hint;
        } finally {
            try {
                if (fo != null) {
                    fo.close();
                }
            } catch (Throwable t) {
            }
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Throwable t) {
            }
            try {
                if (conn != null) {
                    conn.disconnect();
                }
            } catch (Throwable t) {
            }
        }
    }

    static String[] linesOf(String s) {
        return s.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    }

    public static String diff(String a, String b) {
        try {
            String ta = a == null ? "" : (new File(a).isFile() ? readText(new File(a), 400000) : a);
            String tb = b == null ? "" : (new File(b).isFile() ? readText(new File(b), 400000) : b);
            String[] la = linesOf(ta);
            String[] lb = linesOf(tb);
            int i = 0;
            int j = 0;
            int add = 0;
            int del = 0;
            StringBuilder sb = new StringBuilder();
            int shown = 0;
            while (i < la.length || j < lb.length) {
                if (i < la.length && j < lb.length && la[i].equals(lb[j])) {
                    i++;
                    j++;
                    continue;
                }
                int ai = findAhead(lb, j, la, i);
                int bj = findAhead(la, i, lb, j);
                if (ai >= 0 && (bj < 0 || ai - j <= bj - i)) {
                    for (int k = 0; k <= ai - j - 1; k++) {
                        add++;
                        if (shown < 40) {
                            sb.append("+ ").append(cut(lb[j + k])).append('\n');
                            shown++;
                        }
                    }
                    j = ai;
                } else if (bj >= 0) {
                    for (int k = 0; k <= bj - i - 1; k++) {
                        del++;
                        if (shown < 40) {
                            sb.append("- ").append(cut(la[i + k])).append('\n');
                            shown++;
                        }
                    }
                    i = bj;
                } else {
                    while (i < la.length) {
                        del++;
                        if (shown < 40) {
                            sb.append("- ").append(cut(la[i])).append('\n');
                            shown++;
                        }
                        i++;
                    }
                    while (j < lb.length) {
                        add++;
                        if (shown < 40) {
                            sb.append("+ ").append(cut(lb[j])).append('\n');
                            shown++;
                        }
                        j++;
                    }
                }
            }
            StringBuilder h = new StringBuilder();
            h.append("两段差：+").append(add).append(" 行  -").append(del).append(" 行（a 有 ").append(la.length)
                    .append(" 行，b 有 ").append(lb.length).append(" 行）\n");
            if (sb.length() == 0) {
                h.append("内容一样。");
            } else {
                h.append("（+ 是 b 多出来的，- 是 a 独有的，最多列 40 行）\n").append(sb);
            }
            return h.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    static int findAhead(String[] hay, int from, String[] needle, int at) {
        if (at >= needle.length) {
            return -1;
        }
        String target = needle[at];
        for (int k = from; k < hay.length && k < from + 40; k++) {
            if (hay[k].equals(target)) {
                return k;
            }
        }
        return -1;
    }

    static String cut(String s) {
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }

    static String readText(File f, int max) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(f);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && bo.size() < max) {
                bo.write(b, 0, n);
            }
            return bo.toString("UTF-8");
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String count(String text, int top) {
        try {
            String s = text == null ? "" : text;
            int lines = s.length() == 0 ? 0 : linesOf(s).length;
            int chars = s.length();
            int bytes = s.getBytes("UTF-8").length;
            int words = 0;
            Matcher wm = WORD_ANY.matcher(s);
            while (wm.find()) {
                words++;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("行 ").append(lines).append("  字 ").append(chars).append("  词 ").append(words)
                    .append("  字节 ").append(bytes);
            if (top > 0) {
                HashMap<String, Integer> freq = new HashMap<String, Integer>();
                Matcher m = WORD_FREQ.matcher(s);
                while (m.find()) {
                    String k = m.group().toLowerCase(Locale.US);
                    Integer v = freq.get(k);
                    freq.put(k, v == null ? 1 : v + 1);
                }
                final HashMap<String, Integer> fm = freq;
                List<String> sorted = new ArrayList<String>(freq.keySet());
                Collections.sort(sorted, new Comparator<String>() {
                    public int compare(String x, String y) {
                        int a = fm.get(x);
                        int b = fm.get(y);
                        return a > b ? -1 : (a < b ? 1 : x.compareTo(y));
                    }
                });
                sb.append("\n出现最多的词：\n");
                for (int i = 0; i < sorted.size() && i < top; i++) {
                    sb.append(freq.get(sorted.get(i))).append("× ").append(sorted.get(i)).append('\n');
                }
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    public static String csv(String path, String where, String sum, int head) {
        return csv(path, where, sum, head, "", "");
    }

    public static String csv(String path, String where, String sum, int head, String sortCol, String cols) {
        try {
            File f = new File(path == null ? "" : path.trim());
            if (!f.isFile()) {
                return "error: 没有这个文件 " + f.getAbsolutePath();
            }
            String s = readText(f, 2000000);
            String[] rows = linesOf(s);
            ArrayList<String[]> table = new ArrayList<String[]>();
            for (int i = 0; i < rows.length; i++) {
                String l = rows[i];
                if (l.trim().length() == 0) {
                    continue;
                }
                table.add(splitCsv(l));
            }
            if (table.size() == 0) {
                return "文件是空的";
            }
            String[] head0 = table.get(0);
            StringBuilder sb = new StringBuilder();
            sb.append("列数 ").append(head0.length).append("，数据 ").append(table.size() - 1).append(" 行\n");
            StringBuilder colLine = new StringBuilder("表头：");
            for (int i = 0; i < head0.length; i++) {
                colLine.append(i).append('=').append(head0[i]).append(i == head0.length - 1 ? "" : " | ");
            }
            sb.append(colLine).append('\n');
            ArrayList<Integer> wIdx = new ArrayList<Integer>();
            ArrayList<String> wVal = new ArrayList<String>();
            ArrayList<Boolean> wLike = new ArrayList<Boolean>();
            if (where != null && where.trim().length() > 0) {
                String[] conds = where.trim().split("&");
                for (int i = 0; i < conds.length; i++) {
                    String cd = conds[i].trim();
                    int eq = cd.indexOf('=');
                    int tl = cd.indexOf('~');
                    if (eq > 0) {
                        wIdx.add(Integer.valueOf(Integer.parseInt(cd.substring(0, eq).trim())));
                        wVal.add(cd.substring(eq + 1).trim());
                        wLike.add(Boolean.FALSE);
                    } else if (tl > 0) {
                        wIdx.add(Integer.valueOf(Integer.parseInt(cd.substring(0, tl).trim())));
                        wVal.add(cd.substring(tl + 1).trim());
                        wLike.add(Boolean.TRUE);
                    } else {
                        return "error: where 要写成 列号=值，多个条件用 & 连；包含匹配用 列号~关键词，例如 where=\"2=北京&1~2024\"";
                    }
                }
            }
            int sumIdx = sum == null || sum.trim().length() == 0 ? -1 : Integer.parseInt(sum.trim());
            int sortIdx = sortCol == null || sortCol.trim().length() == 0 ? -1 : Integer.parseInt(sortCol.trim());
            ArrayList<Integer> pick = new ArrayList<Integer>();
            if (cols != null && cols.trim().length() > 0) {
                String[] ps = cols.split(",");
                for (int i = 0; i < ps.length; i++) {
                    int ci = Integer.parseInt(ps[i].trim());
                    if (ci >= 0 && ci < head0.length) {
                        pick.add(Integer.valueOf(ci));
                    }
                }
            }
            double total = 0;
            int hit = 0;
            ArrayList<String[]> rows2 = new ArrayList<String[]>();
            for (int i = 1; i < table.size(); i++) {
                String[] r = table.get(i);
                boolean pass = true;
                for (int k = 0; k < wIdx.size(); k++) {
                    int ci = wIdx.get(k).intValue();
                    if (ci >= r.length) {
                        pass = false;
                        break;
                    }
                    String v = r[ci].trim();
                    if (wLike.get(k).booleanValue()) {
                        if (v.indexOf(wVal.get(k)) < 0) {
                            pass = false;
                            break;
                        }
                    } else if (!v.equals(wVal.get(k))) {
                        pass = false;
                        break;
                    }
                }
                if (!pass) {
                    continue;
                }
                hit++;
                if (sumIdx >= 0 && sumIdx < r.length) {
                    try {
                        total += Double.parseDouble(r[sumIdx].trim().replace(",", ""));
                    } catch (Throwable t) {
                    }
                }
                rows2.add(r);
            }
            if (sortIdx >= 0) {
                final int si = sortIdx;
                Collections.sort(rows2, new Comparator<String[]>() {
                    public int compare(String[] a, String[] b) {
                        String x = si < a.length ? a[si].trim() : "";
                        String y = si < b.length ? b[si].trim() : "";
                        double dx;
                        double dy;
                        try {
                            dx = Double.parseDouble(x.replace(",", ""));
                            dy = Double.parseDouble(y.replace(",", ""));
                        } catch (Throwable t) {
                            return x.compareTo(y);
                        }
                        return dx > dy ? 1 : (dx < dy ? -1 : 0);
                    }
                });
            }
            int want = head <= 0 ? 5 : head;
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < rows2.size() && i < want && body.length() < 1800; i++) {
                String[] r = rows2.get(i);
                if (pick.size() > 0) {
                    for (int k = 0; k < pick.size(); k++) {
                        int ci = pick.get(k).intValue();
                        body.append(ci < r.length ? r[ci].trim() : "").append(k == pick.size() - 1 ? "" : " | ");
                    }
                } else {
                    for (int k = 0; k < r.length; k++) {
                        body.append(r[k].trim()).append(k == r.length - 1 ? "" : " | ");
                    }
                }
                body.append('\n');
            }
            if (wIdx.size() > 0) {
                sb.append("命中 ").append(hit).append(" 行\n");
            }
            if (sortIdx >= 0) {
                sb.append("按第 ").append(sortIdx).append(" 列排序\n");
            }
            if (sumIdx >= 0) {
                sb.append("第 ").append(sumIdx).append(" 列合计：").append(trimNum(total)).append('\n');
            }
            if (body.length() > 0) {
                sb.append("前 ").append(Math.min(want, hit)).append(" 行：\n").append(body);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    static String[] splitCsv(String line) {
        ArrayList<String> out = new ArrayList<String>();
        StringBuilder cur = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        q = false;
                    }
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                q = true;
            } else if (c == ',' || c == '\t' || c == ';') {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    public static String b64(String mode, String text, String path) {
        return b64(mode, text, path, "");
    }

    public static String b64(String mode, String text, String path, String out) {
        FileInputStream in = null;
        try {
            String m = mode == null || mode.trim().length() == 0 ? "enc" : mode.trim().toLowerCase(Locale.US);
            byte[] data;
            if (path != null && path.trim().length() > 0) {
                File f = new File(path.trim());
                if (!f.isFile()) {
                    return "error: 没有这个文件 " + f.getAbsolutePath();
                }
                if (f.length() > 3 * 1048576L) {
                    return "error: 文件超过 3 MB，先 <shrink> 或分段处理";
                }
                data = new byte[(int) f.length()];
                in = new FileInputStream(f);
                int off = 0;
                while (off < data.length) {
                    int n = in.read(data, off, data.length - off);
                    if (n <= 0) {
                        break;
                    }
                    off += n;
                }
            } else {
                String t = text == null ? "" : text;
                if (t.length() == 0) {
                    return "error: 要 text=\"内容\" 或 path=\"文件\"";
                }
                data = t.getBytes("UTF-8");
            }
            if (m.equals("url") || m.equals("urlenc")) {
                return URLEncoder.encode(new String(data, "UTF-8"), "UTF-8");
            }
            if (m.equals("urldec")) {
                return URLDecoder.decode(new String(data, "UTF-8"), "UTF-8");
            }
            String s = new String(data, "UTF-8");
            if (m.equals("dec")) {
                try {
                    byte[] dec = android.util.Base64.decode(s.replaceAll("\\s+", ""), android.util.Base64.DEFAULT);
                    if (out != null && out.trim().length() > 0) {
                        File of = new File(out.trim());
                        if (of.getParentFile() != null && !of.getParentFile().exists()) {
                            of.getParentFile().mkdirs();
                        }
                        FileOutputStream fo = null;
                        try {
                            fo = new FileOutputStream(of);
                            fo.write(dec);
                        } finally {
                            if (fo != null) try { fo.close(); } catch (Throwable x) { }
                        }
                        return "已解开写到 " + of.getAbsolutePath() + "  " + size(of.length());
                    }
                    String r = new String(dec, "UTF-8");
                    return r.length() > 4000 ? r.substring(0, 4000) + "…（共 " + r.length() + " 字，要全的加 out=\"路径\"）" : r;
                } catch (Throwable t) {
                    return "error: 不是合法的 base64";
                }
            }
            String enc = android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP);
            return enc.length() > 4000 ? enc.substring(0, 4000) + "…（共 " + enc.length() + " 字符，要全的写进文件用 path）" : enc;
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String json(String text, String q) {
        try {
            String t = text == null ? "" : text.trim();
            if (t.length() == 0) {
                return "error: 没有内容";
            }
            Object root = new org.json.JSONTokener(t).nextValue();
            if (q == null || q.trim().length() == 0) {
                String out = root instanceof org.json.JSONObject ? ((org.json.JSONObject) root).toString(2)
                        : ((org.json.JSONArray) root).toString(2);
                return out.length() > 3500 ? out.substring(0, 3500) + "…（共 " + out.length() + " 字符）" : out;
            }
            String[] segs = q.trim().split("\\.");
            Object cur = root;
            StringBuilder shown = new StringBuilder();
            for (int i = 0; i < segs.length; i++) {
                String sg = segs[i];
                if ("*".equals(sg)) {
                    if (cur instanceof org.json.JSONObject) {
                        StringBuilder ks = new StringBuilder();
                        java.util.Iterator<String> it = ((org.json.JSONObject) cur).keys();
                        while (it.hasNext()) {
                            ks.append(it.next()).append('\n');
                        }
                        return (shown.length() == 0 ? "这一层" : shown.toString()) + " 的键（"
                                + ((org.json.JSONObject) cur).length() + " 个）：\n" + ks.toString().trim();
                    }
                    if (cur instanceof org.json.JSONArray) {
                        return (shown.length() == 0 ? "这一层" : shown.toString()) + " 是数组，" + ((org.json.JSONArray) cur).length() + " 项";
                    }
                }
                if (cur instanceof org.json.JSONObject) {
                    org.json.JSONObject o = (org.json.JSONObject) cur;
                    if (!o.has(sg)) {
                        StringBuilder ks = new StringBuilder();
                        java.util.Iterator<String> it = o.keys();
                        while (it.hasNext()) {
                            ks.append(it.next()).append(' ');
                        }
                        return "error: 没有键 " + sg + "（这一层有：" + ks.toString().trim() + "）";
                    }
                    cur = o.get(sg);
                    shown.append(sg);
                } else if (cur instanceof org.json.JSONArray) {
                    org.json.JSONArray ar = (org.json.JSONArray) cur;
                    int idx;
                    try {
                        idx = Integer.parseInt(sg);
                    } catch (Throwable e) {
                        return "error: " + shown + " 是数组（" + ar.length() + " 项），这一层要写下标数字";
                    }
                    if (idx < 0 || idx >= ar.length()) {
                        return "error: 下标超出，数组只有 " + ar.length() + " 项";
                    }
                    cur = ar.get(idx);
                    shown.append('[').append(idx).append(']');
                } else {
                    return "error: " + shown + " 已经是纯值，后面没法再取";
                }
            }
            if (cur instanceof org.json.JSONObject) {
                return shown + " =\n" + ((org.json.JSONObject) cur).toString(2);
            }
            if (cur instanceof org.json.JSONArray) {
                return shown + "（数组 " + ((org.json.JSONArray) cur).length() + " 项）=\n" + ((org.json.JSONArray) cur).toString(2);
            }
            return shown + " = " + String.valueOf(cur);
        } catch (Throwable t) {
            return "error: 不是合法 JSON 或取不到：" + t.getMessage();
        }
    }

    static class Line {
        String s;
        double n;
    }

    public static String sortText(String text, boolean uniq, boolean rev, boolean num, int limit) {
        try {
            String[] ls = linesOf(text == null ? "" : text);
            ArrayList<Line> list = new ArrayList<Line>();
            ArrayList<String> seen = new ArrayList<String>();
            for (int i = 0; i < ls.length; i++) {
                if (ls[i].trim().length() == 0) {
                    continue;
                }
                if (uniq && seen.contains(ls[i])) {
                    continue;
                }
                seen.add(ls[i]);
                Line ln = new Line();
                ln.s = ls[i];
                if (num) {
                    try {
                        ln.n = Double.parseDouble(ls[i].trim().replace(",", ""));
                    } catch (Throwable t) {
                        ln.n = 0;
                    }
                }
                list.add(ln);
            }
            final boolean byNum = num;
            Collections.sort(list, new Comparator<Line>() {
                public int compare(Line a, Line b) {
                    if (byNum) {
                        return a.n > b.n ? 1 : (a.n < b.n ? -1 : 0);
                    }
                    return a.s.compareTo(b.s);
                }
            });
            if (rev) {
                Collections.reverse(list);
            }
            int lim = limit <= 0 ? list.size() : limit;
            StringBuilder sb = new StringBuilder();
            sb.append("共 ").append(list.size()).append(" 行").append(rev ? "（倒序）" : "").append('\n');
            for (int i = 0; i < list.size() && i < lim; i++) {
                sb.append(list.get(i).s).append('\n');
            }
            if (list.size() > lim) {
                sb.append("…（只列前 ").append(lim).append(" 行）");
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    public static String regex(String pattern, String text, int max) {
        try {
            if (pattern == null || pattern.length() == 0) {
                return "error: 要 pattern=\"正则\"";
            }
            Pattern p = Pattern.compile(pattern);
            Matcher m = p.matcher(text == null ? "" : text);
            int lim = max <= 0 ? 20 : max;
            StringBuilder sb = new StringBuilder();
            int n = 0;
            while (m.find() && n < lim) {
                n++;
                sb.append('[').append(n).append("] ");
                String all = m.group();
                sb.append(all.length() > 160 ? all.substring(0, 160) + "…" : all);
                if (m.groupCount() > 0) {
                    sb.append("  (");
                    for (int g = 1; g <= m.groupCount(); g++) {
                        String gv = m.group(g);
                        sb.append(g > 1 ? " | " : "").append(gv == null ? "-" : (gv.length() > 60 ? gv.substring(0, 60) + "…" : gv));
                    }
                    sb.append(')');
                }
                sb.append('\n');
            }
            if (n == 0) {
                return "没有匹配";
            }
            return "命中 " + n + " 处" + (n >= lim ? "（只列前 " + lim + "）" : "") + "：\n" + sb;
        } catch (Throwable t) {
            return "error: " + t.getMessage();
        }
    }

    static String htmlToText(String html) {
        String s = html == null ? "" : html;
        s = s.replaceAll("(?is)<script[^>]*>.*?</script>", " ");
        s = s.replaceAll("(?is)<style[^>]*>.*?</style>", " ");
        s = s.replaceAll("(?s)<!--.*?-->", " ");
        s = s.replaceAll("(?is)</?(p|div|br|li|tr|h1|h2|h3|h4|h5|h6|section|article|header|footer|blockquote|pre|table)[^>]*>", "\n");
        s = s.replaceAll("(?is)</?(td|th)[^>]*>", "   ");
        s = s.replaceAll("(?s)<[^>]+>", "");
        s = decodeEntities(s);
        s = s.replaceAll("[ \\t\\f\\r]+", " ");
        s = s.replaceAll(" *\\n *", "\n");
        s = s.replaceAll("\\n{3,}", "\n\n");
        return s.trim();
    }

    static String decodeEntities(String s) {
        String t = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&ldquo;", "“").replace("&rdquo;", "”").replace("&mdash;", "—")
                .replace("&hellip;", "…").replace("&middot;", "·");
        Matcher m = ENTITY_NUM.matcher(t);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                int cp = Integer.parseInt(m.group(2), m.group(1).length() > 0 ? 16 : 10);
                m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
            } catch (Throwable e) {
                m.appendReplacement(sb, Matcher.quoteReplacement(""));
            }
        }
        m.appendTail(sb);
        return sb.toString();
    }

    public static String webtext(String url, int max) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            if (url == null || url.trim().length() == 0) {
                return "error: 要 url=\"https://…\"";
            }
            conn = (HttpURLConnection) new URL(url.trim()).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36");
            int code = conn.getResponseCode();
            if (code >= 400) {
                return "error: 服务器回了 " + code + "（" + conn.getResponseMessage() + "）";
            }
            String ct = conn.getContentType();
            in = conn.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int cap = 2000000;
            while ((n = in.read(buf)) > 0 && bo.size() < cap) {
                bo.write(buf, 0, n);
            }
            byte[] data = bo.toByteArray();
            String cs = "UTF-8";
            if (ct != null) {
                int i = ct.toLowerCase(Locale.US).indexOf("charset=");
                if (i > 0) {
                    cs = ct.substring(i + 8).split("[;\\s]")[0].replace("\"", "").trim();
                }
            }
            String html;
            try {
                html = new String(data, cs);
            } catch (Throwable t) {
                html = new String(data, "UTF-8");
            }
            if (html.indexOf('\ufffd') >= 0) {
                try {
                    String g = new String(data, "GBK");
                    if (g.indexOf('\ufffd') < 0) {
                        html = g;
                    }
                } catch (Throwable t) {
                }
            }
            String txt = htmlToText(html);
            int lim = max <= 0 ? 3000 : max;
            StringBuilder h = new StringBuilder();
            h.append("charset=").append(cs).append("  原始 ").append(size(data.length)).append('\n');
            if (txt.length() > lim) {
                txt = txt.substring(0, lim) + "\n…（共 " + txt.length() + " 字，要更多就调大 max）";
            }
            return h.append(txt).toString();
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            try {
                if (conn != null) {
                    conn.disconnect();
                }
            } catch (Throwable t) {
            }
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }

    static final String[][] U_LEN = {{"mm", "0.001"}, {"cm", "0.01"}, {"m", "1"}, {"km", "1000"},
            {"in", "0.0254"}, {"inch", "0.0254"}, {"ft", "0.3048"}, {"yd", "0.9144"}, {"mile", "1609.344"},
            {"里", "500"}, {"米", "1"}, {"公里", "1000"}, {"厘米", "0.01"}};
    static final String[][] U_WEI = {{"g", "1"}, {"kg", "1000"}, {"t", "1000000"}, {"mg", "0.001"},
            {"斤", "500"}, {"两", "50"}, {"lb", "453.59237"}, {"oz", "28.349523"}, {"克", "1"}, {"公斤", "1000"}};
    static final String[][] U_DATA = {{"b", "1"}, {"kb", "1024"}, {"mb", "1048576"}, {"gb", "1073741824"},
            {"tb", "1099511627776"}, {"kib", "1024"}, {"mib", "1048576"}, {"gib", "1073741824"}};
    static final String[][] U_SPEED = {{"m/s", "1"}, {"mps", "1"}, {"km/h", "0.2777778"}, {"kmh", "0.2777778"},
            {"mph", "0.44704"}, {"knot", "0.5144444"}, {"节", "0.5144444"}};
    static final String[][] U_AREA = {{"m2", "1"}, {"cm2", "0.0001"}, {"km2", "1000000"},
            {"亩", "666.6667"}, {"ha", "10000"}, {"公顷", "10000"}, {"平方米", "1"}};
    static final String[][] U_TIME = {{"ms", "0.001"}, {"s", "1"}, {"秒", "1"}, {"min", "60"}, {"分", "60"},
            {"h", "3600"}, {"小时", "3600"}, {"day", "86400"}, {"天", "86400"}, {"week", "604800"}};

    static String[][] uTable(String u) {
        String k = u == null ? "" : u.trim().toLowerCase(Locale.US);
        if (uHas(U_LEN, k)) {
            return U_LEN;
        }
        if (uHas(U_WEI, k)) {
            return U_WEI;
        }
        if (uHas(U_DATA, k)) {
            return U_DATA;
        }
        if (uHas(U_SPEED, k)) {
            return U_SPEED;
        }
        if (uHas(U_AREA, k)) {
            return U_AREA;
        }
        if (uHas(U_TIME, k)) {
            return U_TIME;
        }
        return null;
    }

    static boolean uHas(String[][] t, String k) {
        for (int i = 0; i < t.length; i++) {
            if (t[i][0].equals(k)) {
                return true;
            }
        }
        return false;
    }

    static double uFactor(String[][] t, String k) {
        for (int i = 0; i < t.length; i++) {
            if (t[i][0].equals(k)) {
                return Double.parseDouble(t[i][1]);
            }
        }
        return 0;
    }

    static boolean isTemp(String u) {
        String k = u == null ? "" : u.trim().toLowerCase(Locale.US);
        return k.equals("c") || k.equals("f") || k.equals("k") || k.equals("摄氏") || k.equals("华氏") || k.equals("开尔文");
    }

    static double toC(String u, double v) {
        String k = u.trim().toLowerCase(Locale.US);
        if (k.equals("f") || k.equals("华氏")) {
            return (v - 32) * 5 / 9;
        }
        if (k.equals("k") || k.equals("开尔文")) {
            return v - 273.15;
        }
        return v;
    }

    static double fromC(String u, double c) {
        String k = u.trim().toLowerCase(Locale.US);
        if (k.equals("f") || k.equals("华氏")) {
            return c * 9 / 5 + 32;
        }
        if (k.equals("k") || k.equals("开尔文")) {
            return c + 273.15;
        }
        return c;
    }

    public static String units(String v, String from, String to) {
        try {
            if (v == null || v.trim().length() == 0 || from == null || from.trim().length() == 0) {
                return "error: 要 v=\"100\" from=\"km\" to=\"mile\"，单位支持长度/重量/存储/速度/面积/时间/温度";
            }
            double d = Double.parseDouble(v.trim().replace(",", ""));
            String f0 = from.trim();
            String t0 = to == null ? "" : to.trim();
            if (isTemp(f0) || (t0.length() > 0 && isTemp(t0))) {
                double c = toC(f0, d);
                if (t0.length() == 0) {
                    return trimNum(d) + " " + f0 + " = " + trimNum(c) + " C = " + trimNum(fromC("f", c)) + " F = "
                            + trimNum(fromC("k", c)) + " K";
                }
                return trimNum(d) + " " + f0 + " = " + trimNum(fromC(t0, c)) + " " + t0;
            }
            String[][] tb = uTable(f0.toLowerCase(Locale.US));
            if (tb == null) {
                tb = uTable(t0.toLowerCase(Locale.US));
            }
            if (tb == null) {
                return "error: 不认识单位 " + f0 + "（试试 mm cm m km in ft mile / g kg 斤 lb / b kb mb gb / m/s km/h mph / m2 亩 ha / s min h day / c f k）";
            }
            double ff = uFactor(tb, f0.toLowerCase(Locale.US));
            if (ff == 0) {
                return "error: " + f0 + " 和 " + t0 + " 不是同一类单位";
            }
            if (t0.length() == 0) {
                StringBuilder sb = new StringBuilder();
                sb.append(trimNum(d)).append(' ').append(f0).append(" =");
                for (int i = 0; i < tb.length; i++) {
                    sb.append(' ').append(trimNum(d * ff / Double.parseDouble(tb[i][1]))).append(tb[i][0]);
                }
                return sb.toString();
            }
            double ft = uFactor(tb, t0.toLowerCase(Locale.US));
            if (ft == 0) {
                return "error: " + t0 + " 不在这一类里（这一类有 " + tb[0][0] + " … " + tb[tb.length - 1][0] + "）";
            }
            return trimNum(d) + " " + f0 + " = " + trimNum(d * ff / ft) + " " + t0;
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    public static String rand(int n, int min, int max, int len, String pick) {
        try {
            java.util.Random r = new java.util.Random();
            if (pick != null && pick.trim().length() > 0) {
                String[] ps = pick.split("[|,]");
                int cnt = n <= 0 ? 1 : n;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < cnt; i++) {
                    sb.append(ps[r.nextInt(ps.length)].trim()).append(i == cnt - 1 ? "" : "  ");
                }
                return sb.toString();
            }
            if (len > 0) {
                String pool = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
                StringBuilder sb = new StringBuilder();
                int l = Math.min(64, Math.max(4, len));
                for (int i = 0; i < l; i++) {
                    sb.append(pool.charAt(r.nextInt(pool.length())));
                }
                return sb.toString();
            }
            int lo = min;
            int hi = max;
            if (hi <= lo) {
                lo = 1;
                hi = 100;
            }
            int cnt = n <= 0 ? 1 : Math.min(200, n);
            StringBuilder sb = new StringBuilder();
            sb.append("范围 ").append(lo).append("~").append(hi).append("：");
            for (int i = 0; i < cnt; i++) {
                sb.append(lo + r.nextInt(hi - lo + 1)).append(i == cnt - 1 ? "" : "  ");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    static String md5Of(File f) {
        FileInputStream in = null;
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("md5");
            in = new FileInputStream(f);
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) {
                md.update(b, 0, n);
            }
            byte[] d = md.digest();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                String h = Integer.toHexString(d[i] & 0xff);
                if (h.length() < 2) {
                    sb.append('0');
                }
                sb.append(h);
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String hashdir(String path, int maxFiles) {
        try {
            File root = new File(path == null || path.trim().length() == 0 ? "/sdcard" : path.trim());
            if (!root.exists()) {
                return "error: 没有这个路径 " + root.getAbsolutePath();
            }
            final int cap = maxFiles <= 0 ? 1500 : Math.min(8000, maxFiles);
            ArrayList<File> files = new ArrayList<File>();
            collect(root, files, cap);
            HashMap<String, ArrayList<File>> by = new HashMap<String, ArrayList<File>>();
            long total = 0;
            int skipped = 0;
            for (int i = 0; i < files.size(); i++) {
                File f = files.get(i);
                total += f.length();
                if (f.length() > 16 * 1048576L) {
                    skipped++;
                    continue;
                }
                String h = md5Of(f);
                if (i % 50 == 0) {
                    try {
                        Agent.status("在算 md5 " + (i + 1) + "/" + files.size());
                    } catch (Throwable t) {
                    }
                }
                if (h.length() == 0) {
                    continue;
                }
                ArrayList<File> g = by.get(h);
                if (g == null) {
                    g = new ArrayList<File>();
                    by.put(h, g);
                }
                g.add(f);
            }
            int dupGroup = 0;
            long waste = 0;
            StringBuilder sb = new StringBuilder();
            for (String k : by.keySet()) {
                ArrayList<File> g = by.get(k);
                if (g.size() < 2) {
                    continue;
                }
                dupGroup++;
                waste += g.get(0).length() * (g.size() - 1);
                sb.append("同 ").append(g.size()).append(" 份（每份 ").append(size(g.get(0).length())).append("）：\n");
                for (int i = 0; i < g.size() && i < 4; i++) {
                    sb.append("  ").append(g.get(i).getAbsolutePath()).append('\n');
                }
                if (g.size() > 4) {
                    sb.append("  …还有 ").append(g.size() - 4).append(" 个\n");
                }
            }
            StringBuilder h2 = new StringBuilder();
            h2.append(root.getAbsolutePath()).append("：").append(files.size()).append(" 个文件，共 ")
                    .append(size(total)).append('\n');
            if (skipped > 0) {
                h2.append("（").append(skipped).append(" 个超过 16MB 没算）\n");
            }
            if (dupGroup == 0) {
                h2.append("没有重复文件。");
            } else {
                h2.append("重复组 ").append(dupGroup).append(" 组，白占 ").append(size(waste)).append('\n').append(sb);
            }
            return h2.toString();
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    static void collect(File f, ArrayList<File> out, int cap) {
        if (out.size() >= cap) {
            return;
        }
        if (f.isFile()) {
            out.add(f);
            return;
        }
        File[] ks = f.listFiles();
        if (ks == null) {
            return;
        }
        for (int i = 0; i < ks.length && out.size() < cap; i++) {
            collect(ks[i], out, cap);
        }
    }

    static String mdInline(String s) {
        String t = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        t = t.replaceAll("`([^`]+)`", "<code>$1</code>");
        t = t.replaceAll("\\*\\*([^*]+)\\*\\*", "<b>$1</b>");
        t = t.replaceAll("\\[([^\\]]+)\\]\\(([^)]+)\\)", "<a href=\"$2\">$1</a>");
        return t;
    }

    public static String markdown(Context c, String src, String path, String out, boolean open) {
        FileOutputStream fo = null;
        try {
            String md = src == null ? "" : src;
            if (path != null && path.trim().length() > 0) {
                File f = new File(path.trim());
                if (!f.isFile()) {
                    return "error: 没有这个文件 " + f.getAbsolutePath();
                }
                md = readText(f, 2000000);
            }
            if (md.trim().length() == 0) {
                return "error: 没有内容，给 text 或 path";
            }
            String[] ls = linesOf(md);
            StringBuilder b = new StringBuilder();
            boolean inCode = false;
            boolean inList = false;
            for (int i = 0; i < ls.length; i++) {
                String l = ls[i];
                if (l.trim().startsWith("```")) {
                    if (inList) {
                        b.append("</ul>\n");
                        inList = false;
                    }
                    b.append(inCode ? "</code></pre>\n" : "<pre><code>");
                    inCode = !inCode;
                    continue;
                }
                if (inCode) {
                    b.append(l.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append('\n');
                    continue;
                }
                String tr = l.trim();
                if (tr.length() == 0) {
                    if (inList) {
                        b.append("</ul>\n");
                        inList = false;
                    }
                    continue;
                }
                if (tr.matches("-{3,}|\\*{3,}")) {
                    if (inList) {
                        b.append("</ul>\n");
                        inList = false;
                    }
                    b.append("<hr/>\n");
                    continue;
                }
                if (tr.startsWith("#")) {
                    int lv = 0;
                    while (lv < tr.length() && tr.charAt(lv) == '#') {
                        lv++;
                    }
                    if (lv > 0 && lv < 7 && tr.length() > lv && tr.charAt(lv) == ' ') {
                        if (inList) {
                            b.append("</ul>\n");
                            inList = false;
                        }
                        String h = tr.substring(lv + 1).trim();
                        b.append("<h").append(lv).append('>').append(mdInline(h)).append("</h").append(lv).append(">\n");
                        continue;
                    }
                }
                if (tr.startsWith("- ") || tr.startsWith("* ")) {
                    if (!inList) {
                        b.append("<ul>\n");
                        inList = true;
                    }
                    b.append("<li>").append(mdInline(tr.substring(2))).append("</li>\n");
                    continue;
                }
                if (inList) {
                    b.append("</ul>\n");
                    inList = false;
                }
                if (tr.startsWith(">")) {
                    b.append("<blockquote>").append(mdInline(tr.substring(1).trim())).append("</blockquote>\n");
                    continue;
                }
                b.append("<p>").append(mdInline(tr)).append("</p>\n");
            }
            if (inList) {
                b.append("</ul>\n");
            }
            if (inCode) {
                b.append("</code></pre>\n");
            }
            String html = "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">"
                    + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                    + "<title>蜥蜴 AI 笔记</title><style>body{max-width:760px;margin:0 auto;padding:18px;"
                    + "font:16px/1.75 -apple-system,'PingFang SC','Noto Sans CJK SC',sans-serif;color:#1c1c1e;background:#fff}"
                    + "h1,h2,h3{line-height:1.35;margin:1.2em 0 .5em}h1{font-size:1.5em}h2{font-size:1.25em}"
                    + "p,li{word-break:break-word}code{background:#f2f3f5;padding:1px 5px;border-radius:4px;font-size:.92em}"
                    + "pre{background:#f6f7f9;padding:12px;border-radius:8px;overflow:auto}pre code{background:none;padding:0}"
                    + "blockquote{border-left:3px solid #c9d1d9;margin:1em 0;padding:.2em 0 .2em 12px;color:#555}"
                    + "hr{border:none;border-top:1px solid #e5e6eb;margin:1.6em 0}a{color:#0b6cff}</style></head><body>\n"
                    + b + "</body></html>";
            String outp = out == null || out.trim().length() == 0
                    ? new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "note-" + System.currentTimeMillis() + ".html").getAbsolutePath()
                    : out.trim();
            File of = new File(outp);
            if (of.getParentFile() != null && !of.getParentFile().exists()) {
                of.getParentFile().mkdirs();
            }
            fo = new FileOutputStream(of);
            fo.write(html.getBytes("UTF-8"));
            fo.flush();
            StringBuilder r = new StringBuilder();
            r.append("已写成网页：").append(of.getAbsolutePath()).append("  ").append(size(of.length()));
            if (open && c != null) {
                try {
                    File cache = new File(c.getCacheDir(), "apk");
                    if (!cache.exists()) {
                        cache.mkdirs();
                    }
                    File cp = new File(cache, "note-view.html");
                    FileInputStream in = new FileInputStream(of);
                    FileOutputStream co = new FileOutputStream(cp);
                    try {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            co.write(buf, 0, n);
                        }
                    } finally {
                        try { in.close(); } catch (Throwable x) { }
                        try { co.close(); } catch (Throwable x) { }
                    }
                    android.content.Intent it = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                    it.setDataAndType(android.net.Uri.parse("content://" + ApkProv.AUTH + "/note-view.html"), "text/html");
                    it.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(it);
                    r.append("\n已用浏览器打开");
                } catch (Throwable t) {
                    r.append("\n想打开没成功（").append(t.getClass().getSimpleName()).append("），文件已经存好了");
                }
            }
            return r.toString();
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            try { if (fo != null) fo.close(); } catch (Throwable x) { }
        }
    }
}
