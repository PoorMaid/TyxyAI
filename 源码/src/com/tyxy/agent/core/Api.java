package com.tyxy.agent.core;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

import org.json.JSONArray;
import org.json.JSONObject;

public final class Api {

    public static final int DEF_PORT = 18999;

    static volatile ServerSocket ss;
    static volatile Thread th;
    static volatile boolean on;
    static volatile int port;
    static volatile long hits;
    static volatile long okN;
    static volatile long badN;
    static volatile String lastReq = "";
    static volatile String lastErr = "";
    static volatile long slowMs = 0;
    static volatile long lastMs = 0;
    static volatile long lastHit = System.currentTimeMillis();
    static final ReentrantLock ASK = new ReentrantLock();
    static final java.util.concurrent.atomic.AtomicInteger LIVE = new java.util.concurrent.atomic.AtomicInteger();
    static final int MAXLIVE = 8;
    static final int MAXBODY = 524288;
    static final java.util.HashMap<String, long[]> RATE = new java.util.HashMap<String, long[]>();

    static boolean rateOk(String ip) {
        synchronized (RATE) {
            long now = System.currentTimeMillis();
            long[] v = RATE.get(ip);
            if (v == null || now - v[1] > 60000L) {
                v = new long[]{1L, now};
                if (RATE.size() > 64) {
                    RATE.clear();
                }
                RATE.put(ip, v);
                return true;
            }
            v[0] = v[0] + 1;
            return v[0] <= 120L;
        }
    }

    public static int idleMin(Context c) {
        int v = 0;
        try {
            v = com.tyxy.agent.Cfg.p(c).getInt("api.idle", 0);
        } catch (Throwable t) {
            v = 0;
        }
        return v < 0 ? 0 : v;
    }

    public static void setIdle(Context c, int m) {
        try {
            com.tyxy.agent.Cfg.p(c).edit().putInt("api.idle", m < 0 ? 0 : m).apply();
        } catch (Throwable t) {
        }
    }

    static void checkIdle() {
        Context c = com.tyxy.agent.Agent.ctx;
        if (c == null) {
            return;
        }
        int m = idleMin(c);
        if (m <= 0) {
            return;
        }
        if (System.currentTimeMillis() - lastHit > m * 60000L) {
            lastErr = "空闲 " + m + " 分钟，自动关了";
            stop();
        }
    }

    public static int savedPort(Context c) {
        int p = DEF_PORT;
        try {
            p = com.tyxy.agent.Cfg.p(c).getInt("api.port", DEF_PORT);
        } catch (Throwable t) {
            p = DEF_PORT;
        }
        if (p < 1024 || p > 65500) {
            p = DEF_PORT;
        }
        return p;
    }

    public static void savePort(Context c, int p) {
        try {
            com.tyxy.agent.Cfg.p(c).edit().putInt("api.port", p).apply();
        } catch (Throwable t) {
        }
    }

    public static String key(Context c) {
        String v = "";
        try {
            v = com.tyxy.agent.Cfg.p(c).getString("api.key", "");
        } catch (Throwable t) {
            v = "";
        }
        return v == null ? "" : v.trim();
    }

    public static void setKey(Context c, String k) {
        try {
            com.tyxy.agent.Cfg.p(c).edit().putString("api.key", k == null ? "" : k.trim()).apply();
        } catch (Throwable t) {
        }
    }

    public static boolean running() {
        return on;
    }

    public static String ip() {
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

    public static int portNow(Context c) {
        return port > 0 ? port : savedPort(c);
    }

    public static String base(Context c) {
        return "http://" + ip() + ":" + (port > 0 ? port : savedPort(c)) + "/v1";
    }

    public static synchronized String start(Context c, int want) {
        if (on) {
            return "已经在跑了：" + base(c) + "\n要改端口先 <api do=\"stop\"/> 再开。";
        }
        int p = want > 0 ? want : savedPort(c);
        ServerSocket s0 = null;
        int real = p;
        for (int i = 0; i < 12 && s0 == null; i++) {
            try {
                ServerSocket t0 = new ServerSocket(p + i, 24, InetAddress.getByName("0.0.0.0"));
                t0.setReuseAddress(true);
                t0.setSoTimeout(60000);
                s0 = t0;
                real = p + i;
            } catch (Throwable t) {
            }
        }
        if (s0 == null) {
            return "端口 " + p + " 往后 12 个都被占了，换个端口：<api do=\"start\" port=\"19050\"/>";
        }
        ss = s0;
        port = real;
        on = true;
        hits = 0;
        okN = 0;
        badN = 0;
        lastReq = "";
        lastErr = "";
        savePort(c, real);
        th = new Thread(new Runnable() {
            public void run() {
                try {
                    loop();
                } catch (Throwable t) {
                }
            }
        }, "tyxy-api");
        th.setDaemon(true);
        th.start();
        return "API 已开：" + base(c) + "\n"
                + "OpenAI 兼容：base_url 填 " + base(c) + "，model 随便填或 lizard-agent，key 填" + (key(c).length() == 0 ? "空（没设密码）" : "你在面板里设的那个") + "\n"
                + "浏览器直接打开 http://" + ip() + ":" + port + "/ 能看到用法和实时状态。\n"
                + "同一 Wi-Fi 下别的电脑/手机/Agent 都能连；跨网络要先做端口映射或内网穿透。";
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
        return "API 服务已关，端口释放。";
    }

    public static String info(Context c) {
        if (!on) {
            return "没开。开：<api do=\"start\"/>（默认 18999）\n"
                    + "开起来以后 base_url = " + "http://" + ip() + ":" + savedPort(c) + "/v1";
        }
        return base(c) + "\n请求 " + hits + " 次，成功 " + okN + "，失败 " + badN
                + (lastReq.length() == 0 ? "" : "\n最后一次：" + lastReq)
                + (lastErr.length() == 0 ? "" : "\n最近一次错误：" + lastErr);
    }

    static void loop() {
        while (on) {
            ServerSocket s1 = ss;
            if (s1 == null) {
                break;
            }
            try {
                final Socket so = s1.accept();
                if (LIVE.get() >= MAXLIVE) {
                    try {
                        send(so, 503, "application/json", err("本机同时在处理 " + MAXLIVE + " 个请求了，等一下再试", "busy"));
                    } catch (Throwable tq) {
                    }
                    try {
                        so.close();
                    } catch (Throwable tq2) {
                    }
                    continue;
                }
                lastHit = System.currentTimeMillis();
                LIVE.incrementAndGet();
                Thread t = new Thread(new Runnable() {
                    public void run() {
                        try {
                            handle(so);
                        } catch (Throwable t) {
                            lastErr = String.valueOf(t);
                        } finally {
                            LIVE.decrementAndGet();
                            try {
                                so.close();
                            } catch (Throwable t) {
                            }
                        }
                    }
                }, "tyxy-api-req");
                t.setPriority(Thread.NORM_PRIORITY - 1);
                t.setDaemon(true);
                t.start();
            } catch (java.net.SocketTimeoutException ste) {
                if (!on) {
                    break;
                }
                checkIdle();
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

    static String readHead(BufferedInputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int m1 = -1;
        int m2 = -1;
        int m3 = -1;
        int c;
        while ((c = in.read()) != -1) {
            b.write(c);
            if (m1 == 13 && m2 == 10 && m3 == 13 && c == 10) {
                break;
            }
            m1 = m2;
            m2 = m3;
            m3 = c;
            if (b.size() > 65536) {
                break;
            }
        }
        return new String(b.toByteArray(), "UTF-8");
    }

    static byte[] readN(BufferedInputStream in, int n) throws Exception {
        byte[] buf = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(buf, got, n - got);
            if (r <= 0) {
                break;
            }
            got += r;
        }
        return buf;
    }

    static String readChunked(BufferedInputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (true) {
            StringBuilder ln = new StringBuilder();
            int c;
            while ((c = in.read()) != -1) {
                if (c == 10) {
                    break;
                }
                if (c != 13) {
                    ln.append((char) c);
                }
            }
            String h = ln.toString().trim();
            int semi = h.indexOf(';');
            if (semi > 0) {
                h = h.substring(0, semi);
            }
            int n = 0;
            try {
                n = Integer.parseInt(h, 16);
            } catch (Throwable t) {
                break;
            }
            if (n <= 0) {
                readN(in, 2);
                break;
            }
            b.write(readN(in, n));
            readN(in, 2);
        }
        return new String(b.toByteArray(), "UTF-8");
    }

    static void cors(OutputStream o) throws Exception {
        o.write("Access-Control-Allow-Origin: *\r\n".getBytes("UTF-8"));
        o.write("Access-Control-Allow-Headers: *\r\n".getBytes("UTF-8"));
        o.write("Access-Control-Allow-Methods: GET,POST,OPTIONS\r\n".getBytes("UTF-8"));
    }

    static void send(Socket so, int code, String type, String body) throws Exception {
        byte[] bd = (body == null ? "" : body).getBytes("UTF-8");
        OutputStream o = so.getOutputStream();
        String hd = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : (code == 204 ? "No Content" : "ERR")) + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + bd.length + "\r\n"
                + "Connection: close\r\n"
                + "Cache-Control: no-store\r\n";
        o.write(hd.getBytes("UTF-8"));
        cors(o);
        o.write("\r\n".getBytes("UTF-8"));
        o.write(bd);
        o.flush();
    }

    static void sendBin(Socket so, int code, String type, byte[] bd) throws Exception {
        byte[] b = bd == null ? new byte[0] : bd;
        OutputStream o = so.getOutputStream();
        String hd = "HTTP/1.1 " + code + " OK\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Connection: close\r\n"
                + "Cache-Control: no-store\r\n";
        o.write(hd.getBytes("UTF-8"));
        cors(o);
        o.write("\r\n".getBytes("UTF-8"));
        o.write(b);
        o.flush();
    }

    static String shotFile(Context c) {
        final com.tyxy.agent.MainActivity a = com.tyxy.agent.Agent.UI;
        if (a == null) {
            return "";
        }
        final String[] box = new String[]{""};
        final java.util.concurrent.CountDownLatch lt = new java.util.concurrent.CountDownLatch(1);
        try {
            a.runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        box[0] = com.tyxy.agent.Screen.saveJpeg(a, 1080, 82, 0);
                    } catch (Throwable t) {
                        lastErr = "截图失败：" + t;
                        box[0] = "";
                    }
                    lt.countDown();
                }
            });
        } catch (Throwable t2) {
            return "";
        }
        try {
            lt.await(9, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Throwable t3) {
        }
        String info = box[0];
        if (info == null || info.length() == 0) {
            return "";
        }
        return info.split("\\|")[0];
    }

    static void sseHead(Socket so) throws Exception {
        OutputStream o = so.getOutputStream();
        String hd = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: text/event-stream; charset=utf-8\r\n"
                + "Transfer-Encoding: chunked\r\n"
                + "Connection: close\r\n"
                + "Cache-Control: no-store\r\n";
        o.write(hd.getBytes("UTF-8"));
        cors(o);
        o.write("\r\n".getBytes("UTF-8"));
        o.flush();
    }

    static void sseChunk(Socket so, String s) throws Exception {
        byte[] b = s.getBytes("UTF-8");
        OutputStream o = so.getOutputStream();
        o.write((Integer.toHexString(b.length) + "\r\n").getBytes("UTF-8"));
        o.write(b);
        o.write("\r\n".getBytes("UTF-8"));
        o.flush();
    }

    static void sseEnd(Socket so) throws Exception {
        OutputStream o = so.getOutputStream();
        o.write("0\r\n\r\n".getBytes("UTF-8"));
        o.flush();
    }

    static String err(String msg, String type) {
        try {
            JSONObject o = new JSONObject();
            JSONObject e = new JSONObject();
            e.put("message", msg == null ? "" : msg);
            e.put("type", type == null ? "error" : type);
            o.put("error", e);
            return o.toString();
        } catch (Throwable t) {
            return "{\"error\":{\"message\":\"error\"}}";
        }
    }

    static String roleText(String role, String content) {
        if ("system".equals(role)) {
            return "【系统要求】" + content;
        }
        if ("assistant".equals(role)) {
            return "【你上次的回答】" + content;
        }
        return content;
    }

    static String buildPrompt(JSONArray msgs, int keep) {
        if (msgs == null || msgs.length() == 0) {
            return "";
        }
        List<String> parts = new ArrayList<String>();
        int from = 0;
        if (keep > 0 && msgs.length() > keep) {
            from = msgs.length() - keep;
        }
        String lastUser = "";
        for (int i = from; i < msgs.length(); i++) {
            JSONObject m = msgs.optJSONObject(i);
            if (m == null) {
                continue;
            }
            String role = m.optString("role", "user");
            String ct = "";
            Object cv = m.opt("content");
            if (cv instanceof JSONArray) {
                ct = contentText((JSONArray) cv);
            } else {
                ct = m.optString("content", "");
            }
            if (ct.length() == 0) {
                continue;
            }
            if ("user".equals(role) && i == msgs.length() - 1) {
                lastUser = ct;
            }
            parts.add(roleText(role, ct));
        }
        if (parts.size() == 1) {
            return lastUser.length() > 0 ? lastUser : parts.get(0);
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                b.append("\n");
            }
            b.append(parts.get(i));
        }
        if (lastUser.length() > 0) {
            b.append("\n请只回答最后这一条，上面的内容是上下文。");
        }
        return b.toString();
    }

    static String contentText(JSONArray arr) {
        if (arr == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject p = arr.optJSONObject(i);
            if (p == null) {
                String raw = arr.optString(i, "");
                if (raw.length() > 0) {
                    if (b.length() > 0) {
                        b.append("\n");
                    }
                    b.append(raw);
                }
                continue;
            }
            String ty = p.optString("type", "");
            if (ty.equals("text") || ty.equals("input_text")) {
                String tx = p.optString("text", "");
                if (tx.length() > 0) {
                    if (b.length() > 0) {
                        b.append("\n");
                    }
                    b.append(tx);
                }
            } else if (ty.equals("image_url") || ty.equals("input_image")) {
                if (b.length() > 0) {
                    b.append("\n");
                }
                b.append("[这条带了图片一张，已转成附件]");
            }
        }
        return b.toString();
    }

    static java.util.List<String> collectImages(JSONArray msgs) {
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        if (msgs == null) {
            return out;
        }
        for (int i = 0; i < msgs.length() && out.size() < 3; i++) {
            JSONObject m = msgs.optJSONObject(i);
            if (m == null) {
                continue;
            }
            if (!(m.opt("content") instanceof JSONArray)) {
                continue;
            }
            JSONArray a = (JSONArray) m.opt("content");
            for (int j = 0; j < a.length() && out.size() < 3; j++) {
                JSONObject p = a.optJSONObject(j);
                if (p == null) {
                    continue;
                }
                String ty = p.optString("type", "");
                String u = "";
                if (ty.equals("image_url")) {
                    Object iu = p.opt("image_url");
                    if (iu instanceof JSONObject) {
                        u = ((JSONObject) iu).optString("url", "");
                    } else {
                        u = p.optString("image_url", "");
                    }
                } else if (ty.equals("input_image")) {
                    u = p.optString("image_url", "");
                }
                if (u.length() > 0) {
                    out.add(u);
                }
            }
        }
        return out;
    }

    static java.util.List<String> saveImages(Context c, java.util.List<String> urls) {
        java.util.ArrayList<String> files = new java.util.ArrayList<String>();
        if (urls == null || urls.size() == 0 || c == null) {
            return files;
        }
        for (int i = 0; i < urls.size(); i++) {
            String u = urls.get(i);
            if (u == null) {
                continue;
            }
            u = u.trim();
            byte[] data = null;
            String ext = "png";
            try {
                if (u.startsWith("data:")) {
                    int cm = u.indexOf(',');
                    if (cm < 0) {
                        continue;
                    }
                    String head = u.substring(0, cm);
                    if (head.indexOf("jpeg") >= 0 || head.indexOf("jpg") >= 0) {
                        ext = "jpg";
                    } else if (head.indexOf("webp") >= 0) {
                        ext = "webp";
                    } else if (head.indexOf("gif") >= 0) {
                        ext = "gif";
                    }
                    String b64 = u.substring(cm + 1).replace(" ", "").replace("\n", "");
                    data = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
                } else if (u.startsWith("http://") || u.startsWith("https://")) {
                    java.io.InputStream in = null;
                    java.net.HttpURLConnection hc = null;
                    try {
                        java.net.URL uu = new java.net.URL(u);
                        hc = (java.net.HttpURLConnection) uu.openConnection();
                        hc.setConnectTimeout(9000);
                        hc.setReadTimeout(12000);
                        hc.setInstanceFollowRedirects(true);
                        hc.setRequestProperty("User-Agent", "Mozilla/5.0");
                        in = hc.getInputStream();
                        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bo.write(buf, 0, n);
                            if (bo.size() > 1900000) {
                                break;
                            }
                        }
                        data = bo.toByteArray();
                        String ct0 = hc.getContentType();
                        if (ct0 != null) {
                            if (ct0.indexOf("jpeg") >= 0) {
                                ext = "jpg";
                            } else if (ct0.indexOf("webp") >= 0) {
                                ext = "webp";
                            } else if (ct0.indexOf("gif") >= 0) {
                                ext = "gif";
                            }
                        }
                    } finally {
                        try {
                            if (in != null) {
                                in.close();
                            }
                        } catch (Throwable t) {
                        }
                        try {
                            if (hc != null) {
                                hc.disconnect();
                            }
                        } catch (Throwable t2) {
                        }
                    }
                } else {
                    continue;
                }
            } catch (Throwable t) {
                data = null;
            }
            if (data == null || data.length < 64) {
                continue;
            }
            try {
                java.io.File d = new java.io.File(c.getCacheDir(), "apiimg");
                if (!d.exists()) {
                    d.mkdirs();
                }
                java.io.File f = new java.io.File(d, "i" + System.currentTimeMillis() + "_" + i + "." + ext);
                java.io.FileOutputStream fo = null;
                try {
                    fo = new java.io.FileOutputStream(f);
                    fo.write(data);
                    fo.flush();
                    files.add(f.getAbsolutePath());
                } catch (Throwable t3) {
                } finally {
                    try {
                        if (fo != null) {
                            fo.close();
                        }
                    } catch (Throwable t) {
                    }
                }
            } catch (Throwable t3) {
            }
        }
        return files;
    }

    static String attachImages(Context c, java.util.List<String> urls) {
        java.util.List<String> fs = saveImages(c, urls);
        if (fs.size() == 0) {
            return "（调用方这条带了 " + urls.size() + " 张图片，但这次一张也没取下来：地址过期、不是 data: 格式、或超过 1.8MB（网页附件框只收 2MB 以内）。请把图片压小，或转成 base64 的 data URL 再发。）";
        }
        final com.tyxy.agent.MainActivity u = com.tyxy.agent.Agent.UI;
        if (u == null) {
            return "（这条带了 " + fs.size() + " 张图片，但软件界面没开，没法塞进网页附件。）";
        }
        StringBuilder b = new StringBuilder();
        int okI = 0;
        for (int i = 0; i < fs.size(); i++) {
            String r = "";
            try {
                r = u.uploadToPage(fs.get(i));
            } catch (Throwable t) {
                r = "传的时候出错：" + t;
            }
            if (r != null && r.indexOf("已把") >= 0) {
                okI++;
            } else {
                b.append("\n图").append(i + 1).append(" 没塞进去：").append(r == null ? "脚本没回" : r);
            }
            try {
                Thread.sleep(400L);
            } catch (Throwable t2) {
            }
        }
        String head = "（调用方随这条给了 " + fs.size() + " 张图片，"
                + (okI > 0 ? "其中 " + okI + " 张已作为附件放进网页输入框，回答时请结合附件里的图。" : "但都没塞进网页附件，这次只能按文字答。")
                + "）";
        return head + b.toString();
    }

    static void waitPageReady(com.tyxy.agent.Agent a) throws Exception {
        String probe = "(function(){try{"
                + "var t=document.querySelector('textarea,input[type=text],[contenteditable=\"true\"],div[role=\"textbox\"]');"
                + "if(!t){return 'n';}"
                + "var r=t.getBoundingClientRect();"
                + "if(r.width<12||r.height<8){return 's';}"
                + "return 'y';"
                + "}catch(e){return 'e';}})()";
        long t0 = System.currentTimeMillis();
        String st = "";
        int kick = 0;
        while (System.currentTimeMillis() - t0 < 25000L) {
            st = com.tyxy.agent.core.Wv.jsWait(probe, 2600L);
            if (st != null && st.indexOf("y") >= 0) {
                return;
            }
            long el = System.currentTimeMillis() - t0;
            if (kick < 2 && el > 4000L + kick * 6500L) {
                kick++;
                final com.tyxy.agent.MainActivity u = com.tyxy.agent.Agent.UI;
                if (u != null) {
                    try {
                        u.runOnUiThread(new Runnable() {
                            public void run() {
                                u.inject();
                            }
                        });
                    } catch (Throwable t) {
                    }
                }
            }
            Thread.sleep(450L);
        }
        if (st == null || st.indexOf("n") >= 0) {
            throw new RuntimeException("当前网页还没就绪（刚切站还在加载，或者这一站登录掉了），API 这次没发。先把网页打开等输入框出来再调。");
        }
        throw new RuntimeException("网页的输入框还没露出来（可能被弹窗或广告盖着，或者这一站要点人机验证），API 这次没发。先在软件里点一下那个站看看。");
    }

    static String ask(Context c, String prompt, long timeoutMs, Socket so, boolean stream, String model, long created) throws Exception {
        return ask(c, prompt, timeoutMs, so, stream, model, created, null);
    }

    static String ask(Context c, String prompt, long timeoutMs, Socket so, boolean stream, String model, long created,
            java.util.List<String> imgs) throws Exception {
        long askT0 = System.currentTimeMillis();
        com.tyxy.agent.Agent a = com.tyxy.agent.Agent.I;
        if (a == null) {
            throw new RuntimeException("代理没初始化：先把对话页打开，让网页起来");
        }
        if (a.isBusy()) {
            com.tyxy.agent.Cfg cf = com.tyxy.agent.Cfg.load(c);
            boolean apiOnly = cf.apiOnly;
            boolean yield = cf.apiYield;
            long waitMs = cf.apiWaitMs <= 0 ? 12000L : cf.apiWaitMs;
            final com.tyxy.agent.MainActivity u = com.tyxy.agent.Agent.UI;
            boolean softwareTalk = !apiOnly && !a.passive;
            if (softwareTalk && yield) {
                if (u != null) {
                    final com.tyxy.agent.Agent fa = a;
                    final boolean[] qd = new boolean[1];
                    try {
                        u.runOnUiThread(new Runnable() {
                            public void run() {
                                try {
                                    fa.quiet();
                                } catch (Throwable t) {
                                }
                                qd[0] = true;
                            }
                        });
                        long qw = System.currentTimeMillis();
                        while (!qd[0] && System.currentTimeMillis() - qw < 2000L) {
                            Thread.sleep(60L);
                        }
                    } catch (Throwable t) {
                    }
                } else {
                    try {
                        a.quiet();
                    } catch (Throwable t) {
                    }
                }
                if (u != null) {
                    try {
                        u.runOnUiThread(new Runnable() {
                            public void run() {
                                u.chatAdd("系统", "API 那边要说话，先把软件这边这轮停了，把网页让给它（代理没关，它说完了你再说一句就接上）。"
                                        + "\n不想被抢：≡ → 本地 API 接口 → 关掉「API 来了自动让路」。");
                            }
                        });
                    } catch (Throwable t) {
                    }
                }
                long yt = System.currentTimeMillis();
                while (a.isBusy() && System.currentTimeMillis() - yt < 6000L) {
                    Thread.sleep(300L);
                }
            } else if (softwareTalk) {
                if (u != null) {
                    try {
                        u.runOnUiThread(new Runnable() {
                            public void run() {
                                u.chatAdd("系统", "刚有个 API 请求进来，网页正跟软件这边说话。"
                                        + "\n这一条 API 没给结果，原因就是网页被软件这边的对话占着（不是接口坏了）。"
                                        + "\n要让它自己抢：≡ → 本地 API 接口 → 开「API 来了自动让路」；要彻底不冲突：开「API 专用模式」。");
                            }
                        });
                    } catch (Throwable t) {
                    }
                }
            }
            long busyUntil = System.currentTimeMillis() + waitMs;
            while (a.isBusy() && System.currentTimeMillis() < busyUntil) {
                Thread.sleep(300L);
            }
            if (a.isBusy()) {
                long el = (System.currentTimeMillis() - (busyUntil - waitMs)) / 1000L;
                throw new RuntimeException("网页还在忙，排队 " + el + " 秒没腾出来，这条 API 先没给："
                        + (softwareTalk ? "软件这边的对话占着网页（已按设置等 " + (waitMs / 1000L) + " 秒）"
                        : "上一轮的回复还在出字")
                        + "。要秒回不排：开「API 专用模式」，或在软件里点「停止软件内对话」。");
            }
        }
        boolean locked = false;
        long lockUntil = System.currentTimeMillis() + 120000L;
        while (System.currentTimeMillis() < lockUntil) {
            if (ASK.tryLock()) {
                locked = true;
                break;
            }
            Thread.sleep(400L);
        }
        if (!locked) {
            throw new RuntimeException("前面还有 API 请求在等网页回话，这一条排了 2 分钟还没轮到。"
                    + "网页输入框只有一个，只能一条一条来；把外面 Agent 的超时设长一点，或者少并发。");
        }
        final boolean oldPassive = a.passive;
        a.passive = true;
        try {
            if (model != null && model.startsWith("site:")) {
                String want = model.substring(5).trim();
                if (want.length() > 0) {
                    String cur = com.tyxy.agent.Site.label(c);
                    if (!want.equalsIgnoreCase(cur)) {
                        final com.tyxy.agent.MainActivity u2 = com.tyxy.agent.Agent.UI;
                        if (u2 == null) {
                            throw new RuntimeException("这条要换到「" + want + "」，得先把软件界面开着（换站要重建网页）");
                        }
                        final String wn = want;
                        u2.runOnUiThread(new Runnable() {
                            public void run() {
                                u2.siteTool("open", wn, "");
                            }
                        });
                        Thread.sleep(2600L);
                    }
                }
            }
            waitPageReady(a);
            if (imgs != null && imgs.size() > 0) {
                String note = attachImages(c, imgs);
                if (note.length() > 0) {
                    prompt = prompt + "\n\n" + note;
                }
            }
            String before = a.lastReply();
            if (before == null) {
                before = "";
            }
            boolean ok;
            com.tyxy.agent.Rate.skipAll = true;
            try {
                ok = a.sendBlock(prompt, true);
            } finally {
                com.tyxy.agent.Rate.skipAll = false;
            }
            if (!ok) {
                Thread.sleep(1200L);
                try {
                    com.tyxy.agent.Rate.skipAll = true;
                    ok = a.sendBlock(prompt, true);
                } finally {
                    com.tyxy.agent.Rate.skipAll = false;
                }
            }
            if (!ok) {
                throw new RuntimeException("没发出去：" + (a.lastSendWhy == null ? "网页输入框没找到（可能刚切站还没加载完）" : a.lastSendWhy)
                        + "。API 已重试一次；还是不行就先把网页手动打开、等输入框出来再调。");
            }
            long t0 = System.currentTimeMillis();
            String prev = "";
            String got = "";
            int same = 0;
            boolean began = false;
            if (stream && so != null) {
                sseHead(so);
            }
            String sid = "chatcmpl-" + t0;
            while (System.currentTimeMillis() - t0 < timeoutMs) {
                try {
                    Thread.sleep(300);
                } catch (Throwable t) {
                }
                String cur = a.lastReply();
                if (cur == null) {
                    cur = "";
                }
                if (cur.length() == 0 || cur.equals(before)) {
                    if (began && same < 40) {
                        same++;
                        if (same >= 3) {
                            break;
                        }
                    }
                    continue;
                }
                began = true;
                if (stream && so != null) {
                    String add = "";
                    if (cur.startsWith(prev)) {
                        add = cur.substring(prev.length());
                    } else if (!cur.equals(prev)) {
                        add = cur;
                    }
                    if (add.length() > 0) {
                        JSONObject d = new JSONObject();
                        d.put("id", sid);
                        d.put("object", "chat.completion.chunk");
                        d.put("created", created);
                        d.put("model", model);
                        JSONArray ch = new JSONArray();
                        JSONObject c0 = new JSONObject();
                        c0.put("index", 0);
                        JSONObject dl = new JSONObject();
                        dl.put("content", add);
                        c0.put("delta", dl);
                        ch.put(c0);
                        d.put("choices", ch);
                        sseChunk(so, "data: " + d.toString() + "\n\n");
                    }
                }
                if (cur.equals(prev)) {
                    same++;
                } else {
                    same = 0;
                }
                prev = cur;
                got = cur;
                if (same >= 3) {
                    break;
                }
            }
            if (got.length() == 0) {
                boolean running = a.isBusy();
                String why = "等了 " + (timeoutMs / 1000) + " 秒没拿到新回复。"
                        + (running
                        ? "网页那边还在生成，不是接口坏了：点「停止软件内对话」能立刻收尾，或者把外面 Agent 的超时调长一点。"
                        : "网页没在生成，多半是弹层/广告挡住发送、这一站要登录、或者选择器对不上。先在软件里点「清理挡路浮层」（page junk）再试，还不行就 <shot/> 看一眼页面。");
                if (stream && so != null) {
                    JSONObject d = new JSONObject();
                    d.put("error", why);
                    sseChunk(so, "data: " + d.toString() + "\n\n");
                    sseChunk(so, "data: [DONE]\n\n");
                    sseEnd(so);
                    return "";
                }
                throw new RuntimeException(why);
            }
            if (stream && so != null) {
                JSONObject d = new JSONObject();
                d.put("id", sid);
                d.put("object", "chat.completion.chunk");
                d.put("created", created);
                d.put("model", model);
                JSONArray ch = new JSONArray();
                JSONObject c0 = new JSONObject();
                c0.put("index", 0);
                JSONObject dl = new JSONObject();
                dl.put("content", "");
                c0.put("delta", dl);
                c0.put("finish_reason", "stop");
                ch.put(c0);
                d.put("choices", ch);
                sseChunk(so, "data: " + d.toString() + "\n\n");
                sseChunk(so, "data: [DONE]\n\n");
                sseEnd(so);
            }
            long cost = System.currentTimeMillis() - askT0;
            lastMs = cost;
            if (cost > slowMs) {
                slowMs = cost;
            }
            return got;
        } finally {
            a.passive = oldPassive;
            com.tyxy.agent.Rate.skipAll = false;
            ASK.unlock();
        }
    }

    static String page(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("<!doctype html><meta charset=utf-8><title>蜥蜴AI API</title>");
        b.append("<style>body{background:#101614;color:#dfeee7;font:14px/1.7 -apple-system,Segoe UI,Roboto,sans-serif;margin:0;padding:24px}");
        b.append("h1{font-size:19px;margin:0 0 6px}h2{font-size:14px;color:#8fd0b0;margin:22px 0 6px}");
        b.append("code,pre{background:#1a2320;border:1px solid #27332e;border-radius:8px;padding:2px 6px;font-family:ui-monospace,Consolas,monospace}");
        b.append("pre{padding:12px;overflow:auto;white-space:pre-wrap}i{color:#7d938a}</style>");
        b.append("<h1>蜥蜴 AI · 本地 API</h1>");
        b.append("<i>把手机上这个网页版 AI 变成 OpenAI 兼容接口，局域网里的任何 Agent 都能调。</i>");
        b.append("<h2>填到别的 Agent 里</h2><pre>base_url: ").append(base(c)).append("\napi_key:  ").append(key(c).length() == 0 ? "(没设，随便填)" : key(c)).append("\nmodel:    lizard-agent</pre>");
        b.append("<h2>试一下</h2><pre>curl ").append(base(c)).append("/chat/completions \\\n  -H \"Content-Type: application/json\" \\\n  -d '{\"model\":\"lizard-agent\",\"messages\":[{\"role\":\"user\",\"content\":\"你好\"}]}'</pre>");
        b.append("<h2>接口</h2>");
        b.append("<pre>GET  /v1/models             可用模型（其实就是这一站的 AI）\n");
        b.append("POST /v1/chat/completions   OpenAI 兼容，messages 进、content 出；stream=true 走增量推送\n");
        b.append("GET  /api/state             现在哪个站、哪个空间、什么形态、还剩多少额度\n");
        b.append("GET  /api/last              网页上最后一条回复原文\n");
        b.append("POST /api/send              只发不等（{\"text\":\"...\"}）\n");
        b.append("GET  /api/shot              当前页截图，直接是 image/jpeg；?b64=1 返回 JSON 里的 base64\n");
        b.append("POST /api/new               新开一个对话\n");
        b.append("POST /api/form              {\"value\":\"desk\"} 切电脑环境 / \"phone\" 切回手机\n");
        b.append("GET  /api/box               看所有独立空间；POST {\"do\":\"new|switch|del|test\",\"name\":\"…\"}\n");
        b.append("GET  /health                活着没</pre>");
        b.append("<h2>现在</h2><pre>").append(escapeJson(info(c))).append("</pre>");
        return b.toString();
    }

    static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String state(Context c) {
        try {
            JSONObject o = new JSONObject();
            o.put("site", com.tyxy.agent.Site.label(c));
            o.put("home", com.tyxy.agent.Site.DEFAULT);
            o.put("box", Box.current(c));
            o.put("desk", Box.isDesk(c, Box.current(c)));
            o.put("persona", Box.now(c).brief());
            o.put("api", "http://" + ip() + ":" + port);
            o.put("hits", hits);
            o.put("ok", okN);
            o.put("bad", badN);
            String qt = "";
            try {
                qt = com.tyxy.agent.Agent.I == null ? "" : com.tyxy.agent.Agent.I.quotaText();
            } catch (Throwable t) {
                qt = "";
            }
            o.put("quota", qt);
            String url = "";
            try {
                url = Wv.url();
            } catch (Throwable t2) {
                url = "";
            }
            o.put("url", url);
            boolean bs = com.tyxy.agent.Agent.I != null && com.tyxy.agent.Agent.I.isBusy();
            o.put("busy", bs);
            String adv = "可以直接调用";
            if (com.tyxy.agent.Agent.I == null) {
                adv = "代理没起来：先把对话页打开";
            } else if (bs) {
                boolean ay2 = true;
                try {
                    ay2 = com.tyxy.agent.Cfg.load(c).apiYield;
                } catch (Throwable t3) {
                }
                adv = ay2 ? "本机 AI 正在跑循环；开着自动让路，现在调会先把它这轮停掉再转发"
                        : "本机 AI 正在跑循环，而且自动让路关着：现在调只会回一条原因（网页被软件对话占着）";
            } else if (url.length() < 8) {
                adv = "网页还没加载完，等一下或 <page do=\"recover\"/>";
            } else if (qt.indexOf("还剩 0") >= 0 || qt.startsWith("0")) {
                adv = "额度用完了：切个独立空间 <box do=\"new\"/>，或者换网络（换 Wi-Fi / 切流量 / 上代理）";
            } else {
                String hu2 = "";
                try {
                    hu2 = com.tyxy.agent.Site.host(url);
                } catch (Throwable t4) {
                    hu2 = "";
                }
                if (hu2.length() > 0 && com.tyxy.agent.Cfg.siteLive(c, hu2) <= 0) {
                    adv = "当前这站本机还没真收到过回复：先用 <site do=\"best\"/> 挑一个实测过的站，或者按 <site do=\"audit\"/> 探一下结构再试";
                }
            }
            o.put("advice", adv);
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    static void handle(Socket so) throws Exception {
        so.setSoTimeout(20000);
        BufferedInputStream in = new BufferedInputStream(so.getInputStream());
        String head = readHead(in);
        if (head.length() == 0) {
            return;
        }
        String[] lines = head.split("\r\n");
        String reqLine = lines.length > 0 ? lines[0] : "";
        String[] rp = reqLine.split(" ");
        String method = rp.length > 0 ? rp[0].toUpperCase(java.util.Locale.US) : "GET";
        String path = rp.length > 1 ? rp[1] : "/";
        String query = "";
        int qi = path.indexOf('?');
        if (qi >= 0) {
            query = path.substring(qi + 1);
            path = path.substring(0, qi);
        }
        int clen = -1;
        boolean chunked = false;
        String auth = "";
        for (int i = 1; i < lines.length; i++) {
            String ln = lines[i];
            int ci = ln.indexOf(':');
            if (ci <= 0) {
                continue;
            }
            String k = ln.substring(0, ci).trim().toLowerCase(java.util.Locale.US);
            String v = ln.substring(ci + 1).trim();
            if (k.equals("content-length")) {
                try {
                    clen = Integer.parseInt(v);
                } catch (Throwable t) {
                    clen = -1;
                }
            }
            if (k.equals("transfer-encoding") && v.toLowerCase(java.util.Locale.US).indexOf("chunked") >= 0) {
                chunked = true;
            }
            if (k.equals("authorization")) {
                auth = v;
            }
        }
        if (clen > MAXBODY) {
            badN++;
            try {
                send(so, 413, "application/json", err("请求体超过 " + (MAXBODY / 1024) + "KB。要发长文本请分条，或者传文件路径让本机自己读。", "too_large"));
            } catch (Throwable t) {
            }
            return;
        }
        String body = "";
        try {
            if (chunked) {
                body = readChunked(in);
            } else if (clen > 0) {
                body = new String(readN(in, clen), "UTF-8");
            }
        } catch (Throwable t) {
            body = "";
        }
        hits++;
        lastHit = System.currentTimeMillis();
        String peer = "?";
        try {
            peer = so.getInetAddress() == null ? "?" : so.getInetAddress().getHostAddress();
        } catch (Throwable tp) {
            peer = "?";
        }
        if (!rateOk(peer)) {
            badN++;
            try {
                send(so, 429, "application/json", err("这个地址一分钟内请求超过 120 次了，缓一下", "rate"));
            } catch (Throwable tr) {
            }
            return;
        }
        lastReq = method + " " + path + (body.length() > 0 ? " (" + body.length() + "B)" : "");
        Context c = com.tyxy.agent.Agent.ctx;
        if (method.equals("OPTIONS")) {
            send(so, 204, "text/plain", "");
            return;
        }
        String need = c == null ? "" : key(c);
        if (need.length() > 0) {
            String got = "";
            if (auth.toLowerCase(java.util.Locale.US).startsWith("bearer ")) {
                got = auth.substring(7).trim();
            }
            if (got.length() == 0 && query.length() > 0) {
                int ki = query.indexOf("key=");
                if (ki >= 0) {
                    got = query.substring(ki + 4);
                    int amp = got.indexOf('&');
                    if (amp >= 0) {
                        got = got.substring(0, amp);
                    }
                }
            }
            if (!need.equals(got)) {
                badN++;
                send(so, 401, "application/json", err("key 不对。请求头加 Authorization: Bearer <你在面板里设的 key>，或 ?key=…", "auth"));
                return;
            }
        }
        try {
            if (path.equals("/") || path.equals("/index.html")) {
                send(so, 200, "text/html; charset=utf-8", page(c));
                okN++;
                return;
            }
            if (path.equals("/health") || path.endsWith("/health")) {
                JSONObject o = new JSONObject();
                o.put("ok", true);
                o.put("api", "tyxy-agent");
                o.put("site", c == null ? "" : com.tyxy.agent.Site.label(c));
                boolean ao = false;
                try {
                    ao = com.tyxy.agent.Cfg.load(c).apiOnly;
                } catch (Throwable t) {
                }
                o.put("api_only", ao);
                String hu = "";
                try {
                    hu = com.tyxy.agent.Site.home(c);
                } catch (Throwable t) {
                }
                o.put("site_tier", com.tyxy.agent.Site.tierName(com.tyxy.agent.Site.tier(hu)));
                o.put("site_tip", com.tyxy.agent.Site.tip(hu));
                com.tyxy.agent.site.SiteBook.P bk = com.tyxy.agent.site.SiteBook.of(hu);
                o.put("book", bk.key);
                o.put("book_probed", bk.probed);
                o.put("book_sites", com.tyxy.agent.site.SiteBook.count());
                com.tyxy.agent.Agent ag = com.tyxy.agent.Agent.I;
                o.put("busy", ag != null && ag.isBusy());
                o.put("busy_reason", ag != null && ag.isBusy()
                        ? "网页正在和软件端的对话说话，这一轮占着输入框" : "");
                o.put("api_only", ao);
                o.put("queued", ASK.isLocked());
                o.put("last_error", lastErr);
                o.put("ok_count", okN);
                o.put("bad_count", badN);
                o.put("slowest_ms", slowMs);
                o.put("last_ms", lastMs);
                boolean ay = true;
                try {
                    ay = com.tyxy.agent.Cfg.load(c).apiYield;
                } catch (Throwable t) {
                }
                o.put("yield", ay);
                o.put("hint", ag == null ? "网页还没起来，先回软件里打开对话页"
                        : (ao ? "API 专用模式已开，软件端不占输入框，外部调用直接转发"
                        : (ay ? "API 专用模式没开，但开着「自动让路」：外部一调 API 就停掉软件这轮、把网页让出去"
                        : "API 专用模式没开、自动让路也关着：网页被软件对话占着时，API 只会回一条原因，不会打断对话")));
                send(so, 200, "application/json", o.toString());
                okN++;
                return;
            }
            if (path.endsWith("/models")) {
                JSONObject o = new JSONObject();
                JSONArray arr = new JSONArray();
                JSONObject m1 = new JSONObject();
                m1.put("id", "lizard-agent");
                m1.put("object", "model");
                m1.put("owned_by", "tyxy");
                arr.put(m1);
                JSONObject m2 = new JSONObject();
                String lbl = c == null ? "web" : com.tyxy.agent.Site.label(c);
                m2.put("id", lbl);
                m2.put("object", "model");
                m2.put("owned_by", "web");
                m2.put("active_site", lbl);
                boolean ao2 = false;
                try {
                    ao2 = com.tyxy.agent.Cfg.load(c).apiOnly;
                } catch (Throwable t) {
                }
                m2.put("api_only", ao2);
                arr.put(m2);
                com.tyxy.agent.Site[] sit = com.tyxy.agent.Site.all();
                for (int i = 0; i < sit.length; i++) {
                    String sh = com.tyxy.agent.Site.host(sit[i].home);
                    JSONObject ms = new JSONObject();
                    ms.put("id", "site:" + sit[i].name);
                    ms.put("object", "model");
                    ms.put("owned_by", "web");
                    ms.put("tier", com.tyxy.agent.Site.tierName(com.tyxy.agent.Site.tier(sit[i].home)));
                    ms.put("tip", com.tyxy.agent.Site.tip(sit[i].home));
                    ms.put("live", com.tyxy.agent.Cfg.siteLive(c, sh) > 0);
                    ms.put("note", com.tyxy.agent.Cfg.siteNote(c, sh));
                    arr.put(ms);
                }
                o.put("object", "list");
                o.put("data", arr);
                send(so, 200, "application/json", o.toString());
                okN++;
                return;
            }
            if (path.endsWith("/api/state")) {
                send(so, 200, "application/json", state(c));
                okN++;
                return;
            }
            if (path.endsWith("/api/last")) {
                JSONObject o = new JSONObject();
                String r0 = "";
                try {
                    r0 = com.tyxy.agent.Agent.I == null ? "" : com.tyxy.agent.Agent.I.lastReply();
                } catch (Throwable t) {
                    r0 = "";
                }
                o.put("reply", r0 == null ? "" : r0);
                send(so, 200, "application/json", o.toString());
                okN++;
                return;
            }
            if (path.endsWith("/api/shot") || path.endsWith("/api/screenshot")) {
                String f = shotFile(c);
                if (f.length() == 0) {
                    badN++;
                    send(so, 502, "application/json", err("截不到屏：" + com.tyxy.agent.Screen.lastChannel + "。" + com.tyxy.agent.Screen.shotHint(), "shot"));
                    return;
                }
                byte[] jpg;
                java.io.FileInputStream fi = null;
                try {
                    fi = new java.io.FileInputStream(f);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    int r;
                    while ((r = fi.read(buf)) > 0) {
                        bo.write(buf, 0, r);
                    }
                    jpg = bo.toByteArray();
                } catch (Throwable t) {
                    jpg = new byte[0];
                } finally {
                    try {
                        if (fi != null) {
                            fi.close();
                        }
                    } catch (Throwable t) {
                    }
                }
                try {
                    new java.io.File(f).delete();
                } catch (Throwable t2) {
                }
                if (jpg.length == 0) {
                    badN++;
                    send(so, 502, "application/json", err("截图文件读不出来", "shot"));
                    return;
                }
                if (query.indexOf("b64=1") >= 0) {
                    JSONObject o = new JSONObject();
                    o.put("jpg_base64", android.util.Base64.encodeToString(jpg, android.util.Base64.NO_WRAP));
                    o.put("bytes", jpg.length);
                    send(so, 200, "application/json", o.toString());
                } else {
                    sendBin(so, 200, "image/jpeg", jpg);
                }
                okN++;
                return;
            }
            if (path.endsWith("/api/new")) {
                boolean okn = false;
                try {
                    if (com.tyxy.agent.Agent.I != null) {
                        com.tyxy.agent.Agent.I.newChat();
                        okn = true;
                    }
                } catch (Throwable t) {
                    okn = false;
                }
                JSONObject o = new JSONObject();
                o.put("ok", okn);
                send(so, 200, "application/json", o.toString());
                if (okn) {
                    okN++;
                } else {
                    badN++;
                }
                return;
            }
            if (path.endsWith("/api/form")) {
                String v = "";
                try {
                    JSONObject bj = new JSONObject(body);
                    v = bj.optString("value", bj.optString("form", ""));
                } catch (Throwable t) {
                    v = "";
                }
                if (v.length() == 0 && query.indexOf("value=") >= 0) {
                    v = query.substring(query.indexOf("value=") + 6).split("&")[0];
                }
                if (v.length() == 0) {
                    badN++;
                    send(so, 400, "application/json", err("value 要给 desk 或 phone", "bad_request"));
                    return;
                }
                String bx = Box.current(c);
                boolean want = v.equalsIgnoreCase("desk") || v.equals("pc") || v.equals("1") || v.equals("电脑");
                Box.setDesk(c, bx, want);
                Wv.wide(want);
                Box.reload();
                JSONObject o = new JSONObject();
                o.put("ok", true);
                o.put("box", bx);
                o.put("desk", want);
                o.put("persona", Box.now(c).brief());
                send(so, 200, "application/json", o.toString());
                okN++;
                return;
            }
            if (path.endsWith("/api/box")) {
                if (method.equals("POST")) {
                    JSONObject bj = null;
                    try {
                        bj = new JSONObject(body);
                    } catch (Throwable t) {
                        bj = null;
                    }
                    if (bj == null) {
                        badN++;
                        send(so, 400, "application/json", err("请求体不是合法 JSON", "bad_request"));
                        return;
                    }
                    String d0 = bj.optString("do", "list").toLowerCase(java.util.Locale.US);
                    String nm = bj.optString("name", "");
                    String r0 = "";
                    if (d0.equals("new")) {
                        r0 = Box.newBox(c, nm);
                    } else if (d0.equals("switch")) {
                        r0 = Box.switchTo(c, nm);
                    } else if (d0.equals("del")) {
                        r0 = Box.del(c, nm);
                    } else if (d0.equals("test") || d0.equals("quota")) {
                        int bq = com.tyxy.agent.Agent.I == null ? -1 : com.tyxy.agent.Agent.I.quotaProbe();
                        r0 = Box.quotaAfter(c, bq);
                    } else {
                        r0 = Box.list(c);
                    }
                    JSONObject o = new JSONObject();
                    o.put("ok", true);
                    o.put("result", r0);
                    o.put("now", Box.current(c));
                    o.put("desk", Box.isDesk(c, Box.current(c)));
                    send(so, 200, "application/json", o.toString());
                    okN++;
                    return;
                }
                JSONObject o = new JSONObject();
                o.put("names", new JSONArray());
                o.put("now", Box.current(c));
                o.put("desk", Box.isDesk(c, Box.current(c)));
                o.put("result", Box.list(c));
                send(so, 200, "application/json", o.toString());
                okN++;
                return;
            }
            if (path.endsWith("/api/send")) {
                String txt = "";
                try {
                    JSONObject bj = new JSONObject(body);
                    txt = bj.optString("text", "");
                } catch (Throwable t) {
                    txt = body;
                }
                if (txt.trim().length() == 0) {
                    badN++;
                    send(so, 400, "application/json", err("text 是空的", "bad_request"));
                    return;
                }
                boolean ok2 = com.tyxy.agent.Agent.I != null && com.tyxy.agent.Agent.I.sendBlock(txt, true);
                JSONObject o = new JSONObject();
                o.put("ok", ok2);
                send(so, 200, "application/json", o.toString());
                if (ok2) {
                    okN++;
                } else {
                    badN++;
                }
                return;
            }
            if (path.endsWith("/chat/completions") || path.endsWith("/completions")) {
                JSONObject bj = null;
                try {
                    bj = new JSONObject(body);
                } catch (Throwable t) {
                    bj = null;
                }
                if (bj == null) {
                    badN++;
                    send(so, 400, "application/json", err("请求体不是合法 JSON", "bad_request"));
                    return;
                }
                String model = bj.optString("model", "lizard-agent");
                boolean stream = bj.optBoolean("stream", false);
                long timeout = 180000L;
                int tsec = bj.optInt("timeout", 0);
                if (tsec > 0) {
                    timeout = tsec * 1000L;
                }
                if (query.length() > 0) {
                    int ti = query.indexOf("timeout=");
                    if (ti >= 0) {
                        try {
                            timeout = Long.parseLong(query.substring(ti + 8).split("&")[0]) * 1000L;
                        } catch (Throwable t) {
                        }
                    }
                }
                String prompt = "";
                JSONArray msgs = bj.optJSONArray("messages");
                if (msgs != null && msgs.length() > 0) {
                    prompt = buildPrompt(msgs, 8);
                } else {
                    prompt = bj.optString("prompt", "");
                }
                if (prompt.trim().length() == 0) {
                    badN++;
                    send(so, 400, "application/json", err("messages 是空的", "bad_request"));
                    return;
                }
                long created = System.currentTimeMillis() / 1000L;
                String reply;
                try {
                    java.util.List<String> imgIn = msgs == null ? null : collectImages(msgs);
                    reply = ask(c, prompt, timeout, so, stream, model, created, imgIn);
                } catch (Throwable t) {
                    badN++;
                    String m0 = String.valueOf(t.getMessage());
                    lastErr = m0;
                    int code = 502;
                    if (m0.indexOf("没拿到") >= 0 || m0.indexOf("没发出去") >= 0 || m0.indexOf("超时") >= 0
                            || m0.indexOf("还没就绪") >= 0 || m0.indexOf("还没露出来") >= 0) {
                        code = 504;
                    } else if (m0.indexOf("排") >= 0 || m0.indexOf("排队") >= 0 || m0.indexOf("只能等") >= 0) {
                        code = 429;
                    }
                    send(so, code, "application/json", err(m0, code == 504 ? "timeout" : (code == 429 ? "busy" : "upstream")));
                    return;
                }
                if (stream) {
                    if (reply != null && reply.length() > 0) {
                        okN++;
                    } else {
                        badN++;
                    }
                    return;
                }
                okN++;
                JSONObject o = new JSONObject();
                o.put("id", "chatcmpl-" + System.currentTimeMillis());
                o.put("object", "chat.completion");
                o.put("created", created);
                o.put("model", model);
                JSONArray chs = new JSONArray();
                JSONObject c0 = new JSONObject();
                c0.put("index", 0);
                JSONObject msg = new JSONObject();
                msg.put("role", "assistant");
                msg.put("content", reply);
                c0.put("message", msg);
                c0.put("finish_reason", "stop");
                chs.put(c0);
                o.put("choices", chs);
                JSONObject us = new JSONObject();
                us.put("prompt_tokens", prompt.length());
                us.put("completion_tokens", reply.length());
                us.put("total_tokens", prompt.length() + reply.length());
                o.put("usage", us);
                send(so, 200, "application/json", o.toString());
                return;
            }
            badN++;
            send(so, 404, "application/json", err("没有这个接口：" + path + "。能用的：/v1/models、/v1/chat/completions、/api/state、/api/last、/api/send、/health", "not_found"));
        } catch (Throwable t) {
            badN++;
            lastErr = String.valueOf(t);
            try {
                send(so, 500, "application/json", err(String.valueOf(t), "internal"));
            } catch (Throwable t2) {
            }
        }
    }
}
