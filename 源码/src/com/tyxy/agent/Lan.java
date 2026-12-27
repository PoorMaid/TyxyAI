package com.tyxy.agent;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.Locale;

public class Lan {
    static volatile boolean on;
    static volatile int port;
    static volatile String root = "";
    static volatile ServerSocket ss;
    static volatile Thread th;
    static volatile long hits;
    static volatile String lastPath = "";

    public static synchronized String start(Context c, int p, String dir) {
        stop();
        String d = dir == null ? "" : dir.trim();
        if (d.length() == 0) {
            d = ChatIO.dataDir(c).getAbsolutePath();
        }
        File f = new File(d);
        if (!f.exists()) {
            f.mkdirs();
        }
        if (!f.isDirectory()) {
            return "error 目录不存在：" + d;
        }
        String canon;
        try {
            canon = f.getCanonicalPath();
        } catch (Throwable t) {
            canon = f.getAbsolutePath();
        }
        ServerSocket s0 = null;
        int real = p;
        for (int i = 0; i < 12 && s0 == null; i++) {
            try {
                ServerSocket t0 = new ServerSocket(p + i, 20, InetAddress.getByName("0.0.0.0"));
                t0.setReuseAddress(true);
                s0 = t0;
                real = p + i;
            } catch (Throwable t) {
            }
        }
        if (s0 == null) {
            return "error 端口 " + p + " 往后 12 个都被占了，换个端口试";
        }
        ss = s0;
        port = real;
        root = canon;
        on = true;
        hits = 0;
        lastPath = "";
        th = new Thread(new Runnable() {
            public void run() {
                try {
                    loop();
                } catch (Throwable t) {
                }
            }
        }, "tyxy-lan");
        th.setDaemon(true);
        th.start();
        String ip = ip();
        return "ok http://" + ip + ":" + real + "/  目录=" + canon
                + "\n电脑和手机连同一个 Wi-Fi，浏览器直接打开这个地址就能看文件、点着下载。"
                + "\n要传文件上来：curl -T 文件名 \"http://" + ip + ":" + real + "/u?p=文件名\"";
    }

    public static synchronized String stop() {
        on = false;
        try {
            if (ss != null) {
                ss.close();
            }
        } catch (Throwable t) {
        }
        ss = null;
        try {
            if (th != null) {
                th.interrupt();
            }
        } catch (Throwable t) {
        }
        th = null;
        port = 0;
        root = "";
        return "ok";
    }

    public static String info() {
        if (!on) {
            return "没开。要开：<serve do=\"start\"/>（默认开在 8848，目录是 蜥蜴AI数据）";
        }
        return "http://" + ip() + ":" + port + "/  目录=" + root + "  已处理 " + hits + " 个请求"
                + (lastPath.length() == 0 ? "" : "，最后：" + lastPath);
    }

    public static boolean running() {
        return on;
    }

    static void loop() {
        while (on) {
            ServerSocket s1 = ss;
            if (s1 == null) {
                break;
            }
            try {
                final Socket so = s1.accept();
                Thread rt = new Thread(new Runnable() {
                    public void run() {
                        try {
                            handle(so);
                        } catch (Throwable t) {
                        } finally {
                            try {
                                so.close();
                            } catch (Throwable t) {
                            }
                        }
                    }
                }, "tyxy-lan-req");
                rt.setDaemon(true);
                rt.start();
            } catch (Throwable t) {
                if (!on) {
                    break;
                }
                try {
                    Thread.sleep(200);
                } catch (Throwable t2) {
                }
            }
        }
    }

    static String ip() {
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) {
                    continue;
                }
                Enumeration<InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    InetAddress a = ad.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        String s = a.getHostAddress();
                        if (s != null && s.indexOf(':') < 0 && !s.startsWith("169.254.")) {
                            return s;
                        }
                    }
                }
            }
        } catch (Throwable t) {
        }
        return "127.0.0.1";
    }

    static void handle(Socket so) throws Exception {
        so.setSoTimeout(20000);
        BufferedInputStream in = new BufferedInputStream(so.getInputStream());
        String headText = readHead(in);
        if (headText == null || headText.length() == 0) {
            return;
        }
        String[] hs = headText.split("\r\n");
        String line = hs.length > 0 ? hs[0] : "";
        if (line.length() == 0) {
            return;
        }
        String[] p1 = line.split(" ");
        if (p1.length < 2) {
            return;
        }
        String method = p1[0].toUpperCase(Locale.US);
        String url = p1[1];
        long len = -1;
        boolean chunky = false;
        for (int i = 1; i < hs.length; i++) {
            int c = hs[i].indexOf(':');
            if (c <= 0) {
                continue;
            }
            String kk = hs[i].substring(0, c).trim();
            String vv = hs[i].substring(c + 1).trim();
            if (kk.equalsIgnoreCase("Content-Length")) {
                try {
                    len = Long.parseLong(vv);
                } catch (Throwable t) {
                }
            } else if (kk.equalsIgnoreCase("Transfer-Encoding") && vv.toLowerCase(Locale.US).indexOf("chunked") >= 0) {
                chunky = true;
            }
        }
        hits++;
        lastPath = method + " " + url;
        String path = url;
        String query = "";
        int q = url.indexOf('?');
        if (q >= 0) {
            path = url.substring(0, q);
            query = url.substring(q + 1);
        }
        String rel = arg(query, "p");
        if ("/u".equals(path) || "/upload".equals(path)) {
            if (!"PUT".equals(method) && !"POST".equals(method)) {
                head(so, 405, "text/plain; charset=utf-8");
                return;
            }
            String nm = rel.length() == 0 ? ("upload-" + System.currentTimeMillis() + ".bin") : rel;
            File t = safe(nm);
            if (t == null) {
                say(so, 403, "这个路径不让写：" + nm);
                return;
            }
            long put = 0;
            FileOutputStream fo = new FileOutputStream(t);
            byte[] buf = new byte[8192];
            try {
                if (chunky) {
                    while (true) {
                        String sl = readLine(in);
                        if (sl == null) {
                            break;
                        }
                        int semi = sl.indexOf(';');
                        if (semi >= 0) {
                            sl = sl.substring(0, semi);
                        }
                        int sz;
                        try {
                            sz = Integer.parseInt(sl.trim(), 16);
                        } catch (Throwable t2) {
                            break;
                        }
                        if (sz <= 0) {
                            readLine(in);
                            break;
                        }
                        int got = 0;
                        while (got < sz) {
                            int n = in.read(buf, 0, Math.min(buf.length, sz - got));
                            if (n <= 0) {
                                break;
                            }
                            fo.write(buf, 0, n);
                            got += n;
                            put += n;
                        }
                        readLine(in);
                    }
                } else if (len >= 0) {
                    long left = len;
                    while (left > 0) {
                        int n = in.read(buf, 0, (int) Math.min(buf.length, left));
                        if (n <= 0) {
                            break;
                        }
                        fo.write(buf, 0, n);
                        put += n;
                        left -= n;
                    }
                } else {
                    int miss = 0;
                    while (miss < 3) {
                        int n = in.read(buf);
                        if (n <= 0) {
                            miss++;
                            Thread.sleep(60);
                            continue;
                        }
                        miss = 0;
                        fo.write(buf, 0, n);
                        put += n;
                    }
                }
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
            say(so, 200, "收到 " + put + " 字节 → " + t.getAbsolutePath());
            return;
        }
        if ("/status".equals(path)) {
            head(so, 200, "application/json; charset=utf-8");
            write(so, "{\"on\":" + on + ",\"port\":" + port + ",\"dir\":\"" + esc(root)
                    + "\",\"hits\":" + hits + "}");
            return;
        }
        if ("/f".equals(path) || "/get".equals(path)) {
            File f = safe(rel);
            if (f == null || !f.isFile()) {
                say(so, 404, "没有这个文件：" + rel);
                return;
            }
            OutputStream o = so.getOutputStream();
            String nm = f.getName();
            String hd = "HTTP/1.1 200 OK\r\n"
                    + "Content-Type: application/octet-stream\r\n"
                    + "Content-Length: " + f.length() + "\r\n"
                    + "Content-Disposition: attachment; filename=\"" + asciiName(nm) + "\"; filename*=UTF-8''"
                    + URLEncoder.encode(nm, "UTF-8").replace("+", "%20") + "\r\n"
                    + "Connection: close\r\n\r\n";
            o.write(hd.getBytes("UTF-8"));
            FileInputStream fi = new FileInputStream(f);
            byte[] b2 = new byte[16384];
            try {
                while (true) {
                    int n = fi.read(b2);
                    if (n <= 0) {
                        break;
                    }
                    o.write(b2, 0, n);
                }
            } finally {
                try { fi.close(); } catch (Throwable x) { }
            }
            o.flush();
            return;
        }
        File dir = safe(rel);
        if (dir == null) {
            say(so, 403, "越界路径，不给看");
            return;
        }
        if (dir.isFile()) {
            head(so, 302, "text/plain; charset=utf-8");
            write(so, "");
            return;
        }
        byte[] page = pageHtml(dir, rel).getBytes("UTF-8");
        head(so, 200, "text/html; charset=utf-8", page.length);
        OutputStream o2 = so.getOutputStream();
        o2.write(page);
        o2.flush();
    }

    static String readHead(BufferedInputStream in) {
        try {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            int n1 = 0;
            int n2 = 0;
            int n3 = 0;
            while (b.size() < 65536) {
                int ch = in.read();
                if (ch < 0) {
                    break;
                }
                b.write(ch);
                if (n3 == '\r' && n2 == '\n' && n1 == '\r' && ch == '\n') {
                    break;
                }
                n3 = n2;
                n2 = n1;
                n1 = ch;
            }
            String t = new String(b.toByteArray(), "UTF-8");
            int e = t.indexOf("\r\n\r\n");
            return e < 0 ? t : t.substring(0, e);
        } catch (Throwable t) {
            return null;
        }
    }

    static String readLine(BufferedInputStream in) {
        try {
            StringBuilder b = new StringBuilder();
            while (b.length() < 4096) {
                int ch = in.read();
                if (ch < 0) {
                    return b.length() == 0 ? null : b.toString();
                }
                if (ch == '\n') {
                    int L = b.length();
                    if (L > 0 && b.charAt(L - 1) == '\r') {
                        b.setLength(L - 1);
                    }
                    return b.toString();
                }
                b.append((char) ch);
            }
            return b.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    static String asciiName(String n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            b.append(ch < 128 && ch != '"' && ch != '\\' ? ch : '_');
        }
        return b.toString();
    }

    static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static String arg(String q, String k) {
        if (q == null || q.length() == 0) {
            return "";
        }
        String[] ps = q.split("&");
        for (int i = 0; i < ps.length; i++) {
            int e = ps[i].indexOf('=');
            String kk = e < 0 ? ps[i] : ps[i].substring(0, e);
            if (!kk.equals(k)) {
                continue;
            }
            String vv = e < 0 ? "" : ps[i].substring(e + 1);
            try {
                return URLDecoder.decode(vv, "UTF-8");
            } catch (Throwable t) {
                return vv;
            }
        }
        return "";
    }

    static File safe(String rel) {
        String r = rel == null ? "" : rel.trim();
        while (r.startsWith("/")) {
            r = r.substring(1);
        }
        try {
            File f = r.length() == 0 ? new File(root) : new File(root, r);
            String can = f.getCanonicalPath();
            if (!can.equals(root) && !can.startsWith(root + File.separator)) {
                return null;
            }
            return f;
        } catch (Throwable t) {
            return null;
        }
    }

    static String pageHtml(File dir, String rel) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><html><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>蜥蜴 AI 文件柜</title><style>")
                .append("body{margin:0;background:#0b1216;color:#dbe6ec;font:14px/1.6 -apple-system,Segoe UI,Roboto,sans-serif}")
                .append("header{padding:16px 18px;border-bottom:1px solid #1d2a33;position:sticky;top:0;background:#0b1216}")
                .append("h1{margin:0;font-size:15px;font-weight:600;letter-spacing:.4px}")
                .append("p.m{margin:4px 0 0;color:#7d909b;font-size:12px;word-break:break-all}")
                .append("table{width:100%;border-collapse:collapse}")
                .append("td{padding:11px 16px;border-bottom:1px solid #14202a;vertical-align:middle}")
                .append("a{color:#48e0a8;text-decoration:none}")
                .append("a:hover{text-decoration:underline}")
                .append(".n{font-size:13px}.s{color:#7d909b;font-size:11.5px;white-space:nowrap}")
                .append(".d{color:#8fb0c4}")
                .append("footer{padding:14px 18px;color:#5d7079;font-size:11.5px}")
                .append("</style></head><body>");
        b.append("<header><h1>蜥蜴 AI 文件柜</h1><p class=\"m\">").append(h2(rel.length() == 0 ? "/" : rel))
                .append("　·　").append(h2(dir.getAbsolutePath())).append("</p></header><table>");
        if (rel.length() > 0) {
            int s = rel.lastIndexOf('/');
            String up = s <= 0 ? "" : rel.substring(0, s);
            b.append("<tr><td class=\"n\"><a class=\"d\" href=\"/?p=").append(u(up)).append("\">↑ 上一级</a></td><td></td></tr>");
        }
        File[] fs = dir.listFiles();
        ArrayList<File> ds = new ArrayList<File>();
        ArrayList<File> fl = new ArrayList<File>();
        if (fs != null) {
            for (int i = 0; i < fs.length; i++) {
                if (fs[i].isDirectory()) {
                    ds.add(fs[i]);
                } else {
                    fl.add(fs[i]);
                }
            }
        }
        Collections.sort(ds);
        Collections.sort(fl);
        SimpleDateFormat df = new SimpleDateFormat("MM-dd HH:mm", Locale.US);
        for (int i = 0; i < ds.size(); i++) {
            String nm = ds.get(i).getName();
            String nr = rel.length() == 0 ? nm : rel + "/" + nm;
            b.append("<tr><td class=\"n\"><a class=\"d\" href=\"/?p=").append(u(nr)).append("\">")
                    .append(h2(nm)).append("/</a></td><td class=\"s\">目录</td></tr>");
        }
        long tot = 0;
        for (int i = 0; i < fl.size(); i++) {
            File f = fl.get(i);
            tot += f.length();
            String nm = f.getName();
            String nr = rel.length() == 0 ? nm : rel + "/" + nm;
            b.append("<tr><td class=\"n\"><a href=\"/f?p=").append(u(nr)).append("\">")
                    .append(h2(nm)).append("</a></td><td class=\"s\">")
                    .append(size(f.length())).append("　").append(df.format(new Date(f.lastModified())))
                    .append("</td></tr>");
        }
        if (ds.size() == 0 && fl.size() == 0) {
            b.append("<tr><td class=\"s\" colspan=\"2\">这个目录是空的。导出的备份会落在 蜥蜴AI数据 里。</td></tr>");
        }
        b.append("</table><footer>共 ").append(ds.size()).append(" 个目录、").append(fl.size())
                .append(" 个文件，合计 ").append(size(tot))
                .append("　·　上传：curl -T 文件名 \"http://").append(ip()).append(':').append(port)
                .append("/u?p=文件名\"</footer></body></html>");
        return b.toString();
    }

    static String h2(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String u(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Throwable t) {
            return "";
        }
    }

    static String size(long n) {
        if (n < 1024) {
            return n + "B";
        }
        if (n < 1024 * 1024) {
            return (n / 1024) + "KB";
        }
        if (n < 1024L * 1024 * 1024) {
            return String.format(Locale.US, "%.1fMB", n / 1048576.0);
        }
        return String.format(Locale.US, "%.2fGB", n / 1073741824.0);
    }

    static void head(Socket so, int code, String type) throws Exception {
        head(so, code, type, -1);
    }

    static void head(Socket so, int code, String type, long len) throws Exception {
        String st = code == 200 ? "OK" : (code == 302 ? "Found" : (code == 403 ? "Forbidden"
                : (code == 404 ? "Not Found" : (code == 405 ? "Method Not Allowed" : "OK"))));
        StringBuilder h = new StringBuilder();
        h.append("HTTP/1.1 ").append(code).append(' ').append(st).append("\r\n");
        h.append("Content-Type: ").append(type).append("\r\n");
        if (len >= 0) {
            h.append("Content-Length: ").append(len).append("\r\n");
        }
        h.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n");
        so.getOutputStream().write(h.toString().getBytes("UTF-8"));
    }

    static void write(Socket so, String s) throws Exception {
        so.getOutputStream().write(s.getBytes("UTF-8"));
        so.getOutputStream().flush();
    }

    static void say(Socket so, int code, String msg) throws Exception {
        byte[] b = h2(msg).getBytes("UTF-8");
        head(so, code, "text/html; charset=utf-8", b.length);
        OutputStream o = so.getOutputStream();
        o.write(("<html><head><meta charset=\"utf-8\"><style>body{background:#0b1216;color:#dbe6ec;"
                + "font:14px/1.7 -apple-system,Segoe UI,sans-serif;padding:28px}</style></head><body>")
                .getBytes("UTF-8"));
        o.write(b);
        o.write("</body></html>".getBytes("UTF-8"));
        o.flush();
    }
}
