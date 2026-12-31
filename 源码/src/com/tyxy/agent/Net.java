package com.tyxy.agent;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Map;
import java.util.zip.ZipEntry;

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
        return zip(src, out, false);
    }

    public static String zip(String src, String out, boolean dry) {
        if (src == null || src.length() == 0) {
            return "error: 要 path=\"源\" out=\"/sdcard/x.zip\"";
        }
        File s = new File(src);
        if (!s.exists()) {
            return "error: 源不存在 " + src;
        }
        if (dry) {
            long[] by = new long[1];
            int[] fn = new int[1];
            Fs.sizeOf(s, null, by, fn);
            return "将打包 " + fn[0] + " 个文件，共 " + com.tyxy.agent.core.Size.human(by[0])
                    + (s.isDirectory() ? "（含子目录）" : "") + "\n确认后给 out=\"/sdcard/x.zip\" 再打";
        }
        if (out == null || out.length() == 0) {
            return "error: 打包要 out=\"/sdcard/x.zip\"；只想先看体积可加 dry=\"1\"";
        }
        java.util.ArrayList<File> one = new java.util.ArrayList<File>();
        one.add(s);
        File o = new File(out);
        int[] cnt = new int[1];
        long[] by = new long[1];
        String r = Fs.zipMany(one, o, null, cnt, by);
        if (r.startsWith("error")) {
            return "error: 打包失败 " + r;
        }
        return "已打包 " + out + "（" + cnt[0] + " 个文件，" + com.tyxy.agent.core.Size.human(o.length()) + "）";
    }

    static String unzipDry(File zf, String path) {
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(zf);
        try {
            if (!it.ok()) {
                String e = it.info == null || it.info.err == null ? "" : it.info.err;
                return "error: 这个包读不了 " + (e.length() > 0 ? e : path);
            }
            return com.tyxy.agent.core.Unzip.listing(it, 60) + "确认后给 out=\"/sdcard/dir\" 再解一次";
        } catch (Throwable t) {
            return "error: 列清单失败 " + t;
        } finally {
            it.close();
        }
    }

    public static String unzip(String path, String out) {
        return unzip(path, out, false);
    }

    public static String unzip(String path, String out, boolean dry) {
        return unzip(path, out, dry, false);
    }

    public static String unzip(String path, String out, boolean dry, boolean sub) {
        if (path == null || path.length() == 0) {
            return "error: 要 path=\"/sdcard/x.zip\" out=\"/sdcard/dir\"";
        }
        if (!dry && (out == null || out.length() == 0)) {
            return "error: 解压要 out=\"/sdcard/dir\"；只想先看包内可加 dry=\"1\"";
        }
        File zf = new File(path);
        if (!zf.exists()) {
            return "error: 压缩包不存在 " + path;
        }
        File sub0 = (sub && out != null && out.length() > 0)
                ? com.tyxy.agent.core.Unzip.target(zf, new File(out), true) : null;
        if (sub0 != null) {
            out = sub0.getAbsolutePath();
        }
        if (dry) {
            String dr = unzipDry(zf, path);
            return sub && out != null && out.length() > 0 ? dr + ";按包名会解到 " + out : dr;
        }
        com.tyxy.agent.core.Unzip.Info in = com.tyxy.agent.core.Unzip.probe(zf);
        String why = com.tyxy.agent.core.Unzip.why(in, 0L, 0);
        if (why.length() > 0) {
            return "error: 这个包解不了 " + why;
        }
        File od = new File(out);
        if (com.tyxy.agent.core.Unzip.tight(in, od)) {
            return "error: 空间可能不够：解开要 " + com.tyxy.agent.core.Size.human(in.unpacked)
                    + "，这个位置只剩 " + com.tyxy.agent.core.Size.human(com.tyxy.agent.core.Unzip.room(od))
                    + "。先清理或换个 out 目录";
        }
        com.tyxy.agent.core.Unzip.Res rs = com.tyxy.agent.core.Unzip.run(zf, od, null, null, null);
        if (rs.err.length() > 0) {
            return "error: 解压失败 " + rs.err;
        }
        StringBuilder m1 = new StringBuilder("已解压 ").append(rs.files).append(" 个文件到 ").append(out);
        if (rs.skipped > 0) {
            m1.append("（跳过 ").append(rs.skipped).append(" 项）");
        }
        if (rs.failed > 0) {
            m1.append("（失败 ").append(rs.failed).append(" 项）");
        }
        int ln = Math.min(4, rs.notes.size());
        for (int i = 0; i < ln; i++) {
            m1.append("\n· ").append(rs.notes.get(i));
        }
        if (rs.notes.size() > ln) {
            m1.append("\n· 另有 ").append(rs.notes.size() - ln).append(" 条同类");
        }
        if (rs.charset != null && rs.charset.length() > 0 && !"UTF-8".equals(rs.charset)) {
            m1.append("\n文件名按 ").append(rs.charset).append(" 解出");
        }
        if (rs.truncated) {
            m1.append("\n到上限停了，剩下的没解");
        }
        return m1.toString();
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
            return "已输出 " + dst + "（" + tw + "×" + th + "，" + com.tyxy.agent.core.Size.human(new File(dst).length()) + "，原图 " + w0 + "×" + h0 + "）";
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