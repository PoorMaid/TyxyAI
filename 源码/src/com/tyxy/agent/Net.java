package com.tyxy.agent;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class Net {

    static final int MAX_BODY = 4096;

    public static String http(String url, String method, String body, String type, Map<String, String> heads) {
        return http2(url, method, body, type, heads, false);
    }

    public static String http2(String url, String method, String body, String type, Map<String, String> heads, boolean wantHeads) {
        String u = url == null ? "" : url.trim();
        if (u.length() == 0) {
            return "error: 要 url=\"https://…\"";
        }
        if (!u.startsWith("http://") && !u.startsWith("https://")) {
            return "error: 只支持 http/https";
        }
        NetKit.Res r = NetKit.req(u, method, body, type, heads, 20000, wantHeads);
        if (r.err.length() > 0 && r.code <= 0) {
            return "error: 请求失败 " + r.err + "\n  连不上不代表对方拒绝：服务开着没、端口对不对、局域网是不是同一网段。";
        }
        StringBuilder b2 = new StringBuilder();
        b2.append("HTTP ").append(r.code);
        if (wantHeads && r.heads.length() > 0) {
            b2.append("\n--- 响应头 ---\n").append(r.heads.length() > 3000 ? r.heads.substring(0, 3000) + "…" : r.heads);
            b2.append("--- 正文 ---\n");
        } else {
            b2.append("\n");
        }
        String text = r.body == null ? "" : r.body;
        boolean web = !text.trim().startsWith("{") && !text.trim().startsWith("[") && Mcp.htmlish(text);
        boolean login = web && NetKit.looksLogin(text);
        if (text.length() > MAX_BODY) {
            text = text.substring(0, MAX_BODY) + "\n[正文 " + text.length() + " 字，已截断；要看全文写 out=\"/sdcard/x.txt\" 存下来再读]";
        }
        b2.append(text);
        if (web) {
            b2.append("\n\n[hint]这次拿到的是网页正文（HTML），不是数据。");
            if (login) {
                b2.append(r.code == 401 || r.code == 403
                        ? "对方要登录：带 password=\"口令\" 再发一次，我会自己试 /login?p=、?password=、?pw=、/api/login、/?p=、/auth 这几种形态并保存 cookie；"
                        : "这页看着就是登录页（有密码输入框）：带 password=\"口令\" 再发一次；");
                b2.append("还不行就看 <http jar=\"1\"/> 手上有什么，<http heads=\"1\"/> 看真实状态行。");
            } else {
                b2.append("要么路径不对（这个地址不是数据接口），要么服务端把接口挂在别的子路径下；别拿这份 HTML 当结果分析，先确认地址。");
            }
            b2.append("[/hint]");
        }
        return b2.toString();
    }

    public static String httpSave(String url, String method, String body, String type, Map<String, String> heads, String out) {
        NetKit.Res r = NetKit.req(url, method, body, type, heads, 30000, false);
        String head = "HTTP " + r.code + (r.err.length() > 0 ? "（" + r.err + "）" : "")
                + "，正文 " + (r.body == null ? 0 : r.body.length()) + " 字";
        if (out != null && out.trim().length() > 0) {
            FileOutputStream o = null;
            try {
                java.io.File f = new java.io.File(out.trim());
                java.io.File p = f.getParentFile();
                if (p != null && !p.exists()) {
                    p.mkdirs();
                }
                o = new FileOutputStream(f);
                o.write((r.body == null ? "" : r.body).getBytes("UTF-8"));
                return head + "，已存 " + out;
            } catch (Throwable t) {
                return head + "，但写文件失败：" + t.getClass().getSimpleName();
            } finally {
                if (o != null) {
                    try { o.close(); } catch (Throwable x) { }
                }
            }
        }
        return head;
    }

    public static String zip(String src, String out) {
        if (src == null || src.length() == 0 || out == null || out.length() == 0) {
            return "error: 要 path=\"源\" out=\"/sdcard/x.zip\"";
        }
        File s = new File(src);
        if (!s.exists()) {
            return "error: 源不存在 " + src;
        }
        try {
            File o = new File(out);
            File p = o.getParentFile();
            if (p != null && !p.exists()) {
                p.mkdirs();
            }
            ZipOutputStream z = null;
            try {
                z = new ZipOutputStream(new FileOutputStream(o));
                int[] cnt = new int[]{0};
                long base = s.isDirectory() ? s.getAbsolutePath().length() + 1 : s.getAbsolutePath().length() - s.getName().length();
                add(z, s, base, cnt);
                return "已打包 " + out + "（" + cnt[0] + " 个文件，" + (o.length() / 1024) + "KB）";
            } finally {
                if (z != null) {
                    try { z.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            return "error: 打包失败 " + t;
        }
    }

    static void add(ZipOutputStream z, File f, long base, int[] cnt) throws Exception {
        if (cnt[0] > 4000) {
            return;
        }
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list == null) {
                return;
            }
            for (int i = 0; i < list.length; i++) {
                add(z, list[i], base, cnt);
            }
            return;
        }
        String name = f.getAbsolutePath().substring((int) base);
        if (name.startsWith("/")) {
            name = name.substring(1);
        }
        FileInputStream in = null;
        try {
            z.putNextEntry(new ZipEntry(name));
            in = new FileInputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                z.write(b, 0, n);
            }
            z.closeEntry();
            cnt[0]++;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }

    public static String unzip(String path, String out) {
        if (path == null || path.length() == 0 || out == null || out.length() == 0) {
            return "error: 要 path=\"/sdcard/x.zip\" out=\"/sdcard/dir\"";
        }
        File zf = new File(path);
        if (!zf.exists()) {
            return "error: 压缩包不存在 " + path;
        }
        File dir = new File(out);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String base;
        try {
            base = dir.getCanonicalPath();
        } catch (Throwable tx) {
            base = dir.getAbsolutePath();
        }
        int n = 0;
        ZipInputStream z = null;
        try {
            z = new ZipInputStream(new FileInputStream(zf));
            ZipEntry e;
            byte[] b = new byte[8192];
            while ((e = z.getNextEntry()) != null) {
                if (n > 4000) {
                    break;
                }
                String nm = e.getName();
                File f = new File(dir, nm);
                String full;
                try {
                    full = f.getCanonicalPath();
                } catch (Throwable tx) {
                    full = f.getAbsolutePath();
                }
                if (!full.startsWith(base + File.separator) && !full.equals(base)) {
                    z.closeEntry();
                    continue;
                }
                if (e.isDirectory()) {
                    f.mkdirs();
                } else {
                    File p = f.getParentFile();
                    if (p != null && !p.exists()) {
                        p.mkdirs();
                    }
                    FileOutputStream o = null;
                    try {
                        o = new FileOutputStream(f);
                        int r;
                        while ((r = z.read(b)) > 0) {
                            o.write(b, 0, r);
                        }
                        n++;
                    } finally {
                        if (o != null) {
                            try { o.close(); } catch (Throwable x) { }
                        }
                    }
                }
                z.closeEntry();
            }
            return "已解压 " + n + " 个文件到 " + out;
        } catch (Throwable t) {
            return "error: 解压失败 " + t;
        } finally {
            if (z != null) {
                try { z.close(); } catch (Throwable x) { }
            }
        }
    }

    public static String shrink(String path, int width, String out) {
        if (path == null || path.length() == 0) {
            return "error: 要 path=\"图片路径\"";
        }
        File f = new File(path);
        if (!f.exists()) {
            return "error: 文件不存在 " + path;
        }
        Bitmap bm = null;
        Bitmap sc = null;
        FileOutputStream fos = null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int w0 = o.outWidth;
            int h0 = o.outHeight;
            if (w0 <= 0) {
                return "error: 这不是能识别的图片";
            }
            int want = width <= 0 ? 1280 : width;
            int sample = 1;
            while (w0 / (sample * 2) >= want) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            bm = BitmapFactory.decodeFile(path, o2);
            if (bm == null) {
                return "error: 解码失败";
            }
            int tw = bm.getWidth();
            int th = bm.getHeight();
            if (tw > want) {
                th = Math.max(1, th * want / tw);
                tw = want;
            }
            sc = Bitmap.createScaledBitmap(bm, tw, th, true);
            String dst = out == null || out.length() == 0
                    ? new File(f.getParentFile(), f.getName().replaceAll("\\.[A-Za-z0-9]+$", "") + "-" + tw + ".jpg").getAbsolutePath()
                    : out;
            fos = new FileOutputStream(dst);
            sc.compress(Bitmap.CompressFormat.JPEG, 86, fos);
            fos.flush();
            return "已输出 " + dst + "（" + tw + "×" + th + "，" + (new File(dst).length() / 1024) + "KB，原图 " + w0 + "×" + h0 + "）";
        } catch (Throwable t) {
            return "error: 处理失败 " + t;
        } finally {
            if (fos != null) {
                try { fos.close(); } catch (Throwable x) { }
            }
            if (sc != null && sc != bm) {
                sc.recycle();
            }
            if (bm != null) {
                bm.recycle();
            }
        }
    }
}