package com.tyxy.agent;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Fs {

    static boolean risky(String p) {
        String v = p == null ? "" : p.trim();
        while (v.endsWith("/") && v.length() > 1) {
            v = v.substring(0, v.length() - 1);
        }
        if (v.length() == 0 || v.equals("/")) {
            return true;
        }
        String[] bad = {"/sdcard", "/storage", "/storage/emulated", "/storage/emulated/0",
                "/data", "/system", "/vendor", "/etc", "/proc", "/dev", "/mnt"};
        for (int i = 0; i < bad.length; i++) {
            if (v.equals(bad[i])) {
                return true;
            }
        }
        if (v.startsWith("/sdcard/")) {
            String rest = v.substring(8);
            String[] seg = rest.split("/");
            if (seg.length >= 1) {
                String top = seg[0].toLowerCase(java.util.Locale.US);
                boolean hot = top.equals("dcim") || top.equals("pictures") || top.equals("android")
                        || top.equals("download") || top.equals("music") || top.equals("movies")
                        || top.equals("documents") || top.equals("tencent") || top.equals("weixin");
                if (hot && seg.length <= 2) {
                    return true;
                }
            }
        }
        if (v.startsWith("/data/data") || v.equals("/data/user")) {
            return true;
        }
        return false;
    }

    public static String hash(String path, String text, String alg) {
        try {
            String a = alg == null || alg.trim().length() == 0 ? "md5" : alg.trim().toLowerCase(java.util.Locale.US);
            java.security.MessageDigest md = java.security.MessageDigest.getInstance(a);
            if (path != null && path.trim().length() > 0) {
                File f = new File(path.trim());
                if (!f.exists()) {
                    return "error: 文件不存在 " + f.getAbsolutePath();
                }
                if (f.isDirectory()) {
                    return "error: 这是目录，先指定一个文件";
                }
                FileInputStream in = null;
                try {
                    in = new FileInputStream(f);
                    byte[] buf = new byte[65536];
                    int n;
                    long total = 0;
                    while ((n = in.read(buf)) > 0) {
                        md.update(buf, 0, n);
                        total += n;
                    }
                    return a + " " + hex(md.digest()) + "  " + total + " 字节";
                } finally {
                    if (in != null) try { in.close(); } catch (Throwable x) { }
                }
            }
            if (text == null) {
                return "error: 要 path=\"文件路径\" 或 text=\"字符串\"";
            }
            md.update(text.getBytes("UTF-8"));
            return a + " " + hex(md.digest());
        } catch (Throwable t) {
            return "error: " + t.getClass().getSimpleName() + " " + t.getMessage();
        }
    }

    static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length; i++) {
            String h = Integer.toHexString(d[i] & 0xff);
            if (h.length() == 1) {
                sb.append('0');
            }
            sb.append(h);
        }
        return sb.toString();
    }

    public static String rm(String path, boolean force) {
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists()) {
            return force ? "本来就没有 " + path : "error: 不存在 " + path;
        }
        if (f.isDirectory()) {
            return "error: 这是个目录，要删整个目录加 dir=\"1\"";
        }
        boolean ok = f.delete();
        return ok ? "已删除 " + path : "error: 删不掉（权限或只读）";
    }

    public static String rmdir(String path) {
        return rmdir(path, false);
    }

    public static String rmdir(String path, boolean force) {
        if (risky(path) && !force) {
            return "error: 这个目录太大（" + path + "），整目录删掉风险太高；确认要删就加 force=\"1\"（用户明确要求才加）";
        }
        String hard = path == null ? "" : path.trim();
        while (hard.endsWith("/") && hard.length() > 1) {
            hard = hard.substring(0, hard.length() - 1);
        }
        String[] never = {"/", "/sdcard", "/storage", "/storage/emulated/0", "/data", "/system", "/vendor", "/proc", "/dev", "/mnt"};
        for (int i = 0; i < never.length; i++) {
            if (hard.equals(never[i])) {
                return "error: " + hard + " 是整机级目录，任何情况下都不删";
            }
        }
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists()) {
            return "error: 不存在 " + path;
        }
        int[] cnt = new int[]{0};
        del(f, cnt);
        return "已删除目录 " + path + "（" + cnt[0] + " 项）";
    }

    static void del(File f, int[] cnt) {
        if (cnt[0] > 5000) {
            return;
        }
        if (f.isDirectory()) {
            File[] list = f.listFiles();
            if (list != null) {
                for (int i = 0; i < list.length; i++) {
                    del(list[i], cnt);
                }
            }
        }
        if (f.delete()) {
            cnt[0]++;
        }
    }

    public static String mkdir(String path) {
        File f = new File(path == null ? "" : path.trim());
        if (f.exists()) {
            return f.isDirectory() ? "目录已经在了 " + path : "error: 同名的文件已存在";
        }
        return f.mkdirs() ? "已建目录 " + path : "error: 建不了（权限或路径非法）";
    }

    public static String cp(String from, String to) {
        File a = new File(from == null ? "" : from.trim());
        File b = new File(to == null ? "" : to.trim());
        if (!a.exists()) {
            return "error: 源不存在 " + from;
        }
        if (b.isDirectory()) {
            b = new File(b, a.getName());
        }
        if (b.exists()) {
            return "error: 目标已存在，先删掉或者换个名字：" + b.getAbsolutePath();
        }
        long[] size = new long[]{0};
        return copy(a, b, size) ? "已复制到 " + b.getAbsolutePath() + "（" + (size[0] / 1024) + "KB）" : "error: 复制失败";
    }

    public interface Stop {
        boolean cancelled();
    }

    public static String unique(File dir, String name) {
        if (dir == null) {
            return name == null ? "" : name;
        }
        String base = name == null || name.length() == 0 ? "未命名" : name;
        if (!new File(dir, base).exists()) {
            return base;
        }
        String stem = base;
        String ext = "";
        int d = base.lastIndexOf('.');
        if (d > 0 && d < base.length() - 1) {
            stem = base.substring(0, d);
            ext = base.substring(d);
        }
        for (int i = 1; i < 9999; i++) {
            String n = stem + " (" + i + ")" + ext;
            if (!new File(dir, n).exists()) {
                return n;
            }
        }
        return stem + " (" + System.currentTimeMillis() + ")" + ext;
    }

    public static void wipe(File f) {
        try {
            if (f == null || !f.exists()) {
                return;
            }
            if (f.isDirectory()) {
                File[] ch = f.listFiles();
                if (ch != null) {
                    for (int i = 0; i < ch.length; i++) {
                        wipe(ch[i]);
                    }
                }
            }
            f.delete();
        } catch (Throwable t) {
        }
    }

    public static final int CLASH_SKIP = 0;
    public static final int CLASH_OVER = 1;
    public static final int CLASH_RENAME = 2;

    public static int cpInto(File src, File dir, int clash, int[] cnt, Stop st, long[] bytes) {
        if (src == null || dir == null || cnt == null) {
            return -1;
        }
        if (!dir.exists() && !dir.mkdirs()) {
            if (cnt.length > 2) cnt[2]++;
            return -1;
        }
        File dst = new File(dir, src.getName());
        if (dst.exists()) {
            if (clash == CLASH_SKIP) {
                if (cnt.length > 1) cnt[1]++;
                return 0;
            }
            if (clash == CLASH_OVER) {
                wipe(dst);
            } else {
                dst = new File(dir, unique(dir, src.getName()));
            }
        }
        long[] size = new long[]{0};
        boolean ok = copy(src, dst, size, st);
        if (bytes != null) bytes[0] += size[0];
        if (ok) {
            cnt[0]++;
            return 1;
        }
        if (cnt.length > 2) cnt[2]++;
        wipe(dst);
        return -1;
    }

    static boolean copy(File a, File b, long[] size) {
        return copy(a, b, size, null);
    }

    static boolean copy(File a, File b, long[] size, Stop st) {
        try {
            if (st != null && st.cancelled()) {
                return false;
            }
            if (a.isDirectory()) {
                if (!b.mkdirs() && !b.exists()) {
                    return false;
                }
                File[] list = a.listFiles();
                if (list == null) {
                    return true;
                }
                for (int i = 0; i < list.length; i++) {
                    if (st != null && st.cancelled()) {
                        return false;
                    }
                    if (!copy(list[i], new File(b, list[i].getName()), size, st)) {
                        return false;
                    }
                }
                return true;
            }
            File p = b.getParentFile();
            if (p != null && !p.exists()) {
                p.mkdirs();
            }
            FileInputStream in = null;
            FileOutputStream out = null;
            try {
                in = new FileInputStream(a);
                out = new FileOutputStream(b);
                byte[] buf = new byte[65536];
                int n;
                int tick = 0;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    size[0] += n;
                    tick++;
                    if (tick % 32 == 0) {
                        out.flush();
                        if (st != null && st.cancelled()) {
                            return false;
                        }
                    }
                }
                out.flush();
                return true;
            } finally {
                if (out != null) try { out.close(); } catch (Throwable x) { }
                if (in != null) try { in.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return false;
        }
    }

    public static String atomicWrite(String path, String text) {
        File f = new File(path == null ? "" : path.trim());
        File dir = f.getParentFile();
        if (dir == null) {
            return "error: 路径不合法";
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return "error: 目录建不了 " + dir.getAbsolutePath();
        }
        File tmp = new File(dir, f.getName() + ".writing");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp, false);
            out.write((text == null ? "" : text).getBytes("UTF-8"));
            out.flush();
        } catch (Throwable t) {
            wipe(tmp);
            return "error: 写临时文件失败 " + t;
        } finally {
            if (out != null) try { out.close(); } catch (Throwable x) { }
        }
        if (f.exists() && f.isFile()) {
            File bak = new File(dir, f.getName() + ".bak");
            try {
                if (bak.exists()) wipe(bak);
                copy(f, bak, new long[]{0});
            } catch (Throwable t) {
            }
        }
        if (tmp.renameTo(f)) {
            return "ok";
        }
        wipe(f);
        boolean moved = tmp.renameTo(f);
        if (!moved) {
            try {
                copy(tmp, f, new long[]{0});
                wipe(tmp);
                moved = f.exists();
            } catch (Throwable t) {
            }
        }
        return moved ? "ok" : "error: 落盘失败";
    }

    public static String mv(String from, String to) {
        File a = new File(from == null ? "" : from.trim());
        File b = new File(to == null ? "" : to.trim());
        if (!a.exists()) {
            return "error: 源不存在 " + from;
        }
        if (b.isDirectory()) {
            b = new File(b, a.getName());
        }
        if (b.exists()) {
            return "error: 目标已存在：" + b.getAbsolutePath();
        }
        if (a.renameTo(b)) {
            return "已移到 " + b.getAbsolutePath();
        }
        long[] size = new long[]{0};
        if (copy(a, b, size)) {
            int[] cnt = new int[]{0};
            del(a, cnt);
            return "跨分区，已复制再删源：" + b.getAbsolutePath();
        }
        return "error: 移动失败";
    }

    public static String grep(String path, String pattern, int max) {
        if (path == null || path.length() == 0 || pattern == null || pattern.length() == 0) {
            return "error: 要 path=\"文件\" pattern=\"关键词\"";
        }
        File f = new File(path);
        if (!f.exists()) {
            return "error: 不存在 " + path;
        }
        int cap = max <= 0 ? 40 : Math.min(max, 200);
        StringBuilder b = new StringBuilder();
        int hit = 0;
        int line = 0;
        BufferedReader r = null;
        try {
            r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String l;
            String up = pattern.toLowerCase(java.util.Locale.US);
            while ((l = r.readLine()) != null) {
                line++;
                if (l.toLowerCase(java.util.Locale.US).indexOf(up) >= 0) {
                    if (hit < cap) {
                        String s = l.length() > 240 ? l.substring(0, 240) + "…" : l;
                        b.append(line).append(": ").append(s).append("\n");
                    }
                    hit++;
                }
                if (line > 200000) {
                    break;
                }
            }
        } catch (Throwable t) {
            return "error: 读不了这个文件 " + t;
        } finally {
            if (r != null) {
                try { r.close(); } catch (Throwable x) { }
            }
        }
        if (hit == 0) {
            return "在 " + path + " 里没有 \"" + pattern + "\"";
        }
        return "命中 " + hit + " 行（显示前 " + Math.min(hit, cap) + " 行）：\n" + b;
    }

    public static String replace(String path, String find, String rep, int max) {
        if (path == null || find == null || find.length() == 0) {
            return "error: 要 path、find、repl";
        }
        File f = new File(path);
        if (!f.exists()) {
            return "error: 不存在 " + path;
        }
        int cap = max <= 0 ? 50 : Math.min(max, 500);
        String txt;
        try {
            txt = FilePrep.readText(path, 4000000);
        } catch (Throwable t) {
            return "error: 读不了 " + t;
        }
        String out = txt;
        int n = 0;
        if (find.startsWith("re:")) {
            try {
                Matcher m = Pattern.compile(find.substring(3)).matcher(txt);
                StringBuffer sb = new StringBuffer();
                while (m.find() && n < cap) {
                    m.appendReplacement(sb, Matcher.quoteReplacement(rep == null ? "" : rep));
                    n++;
                }
                m.appendTail(sb);
                out = sb.toString();
            } catch (Throwable t) {
                return "error: 正则写错了 " + t.getMessage();
            }
        } else {
            StringBuilder sb = new StringBuilder();
            int from = 0;
            while (n < cap) {
                int i = txt.indexOf(find, from);
                if (i < 0) {
                    break;
                }
                sb.append(txt, from, i).append(rep == null ? "" : rep);
                from = i + find.length();
                n++;
            }
            sb.append(txt, from, txt.length());
            out = sb.toString();
        }
        if (n == 0) {
            return "没找到 \"" + find + "\"，文件没动";
        }
        File dir = f.getParentFile();
        File bak = dir == null ? new File(path + ".bak") : new File(dir, f.getName() + ".bak");
        FileOutputStream bo = null;
        try {
            bo = new FileOutputStream(bak);
            bo.write(txt.getBytes("UTF-8"));
        } catch (Throwable t) {
        } finally {
            if (bo != null) {
                try { bo.close(); } catch (Throwable x) { }
            }
        }
        FileOutputStream fo = null;
        try {
            fo = new FileOutputStream(f, false);
            fo.write(out.getBytes("UTF-8"));
        } catch (Throwable t) {
            return "error: 写不回去 " + t;
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
        }
        return "替换了 " + n + " 处，原文件备份在 " + bak.getName();
    }

    public static String zipDir(File src, File out, Stop st, int[] cnt, long[] bytes) {
        java.util.List<File> one = new java.util.ArrayList<File>();
        one.add(src);
        return zipMany(one, out, st, cnt, bytes);
    }

    static java.util.zip.ZipOutputStream part(File out) throws Exception {
        File p = out.getParentFile();
        if (p != null && !p.exists() && !p.mkdirs()) {
            throw new java.io.IOException("目录建不了 " + p.getAbsolutePath());
        }
        wipe(new File(out.getAbsolutePath() + ".part"));
        java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(
                new java.io.BufferedOutputStream(new java.io.FileOutputStream(new File(out.getAbsolutePath() + ".part")), 65536));
        z.setLevel(6);
        return z;
    }

    static String seal(File out, Stop st) {
        File tmp = new File(out.getAbsolutePath() + ".part");
        if (st != null && st.cancelled()) {
            wipe(tmp);
            return "error: 已取消";
        }
        if (out.exists()) {
            wipe(out);
        }
        if (!tmp.renameTo(out) && !copy(tmp, out, new long[]{0})) {
            wipe(tmp);
            return "error: 写不进 " + out.getAbsolutePath();
        }
        wipe(tmp);
        return "";
    }

    static void putFile(java.util.zip.ZipOutputStream z, String nm, File f, Stop st, int[] cnt, long[] bytes) throws Exception {
        java.util.zip.ZipEntry e = new java.util.zip.ZipEntry(nm);
        e.setTime(f.lastModified());
        z.putNextEntry(e);
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) {
                z.write(buf, 0, r);
                if (bytes != null) {
                    bytes[0] += r;
                }
                if (st != null && st.cancelled()) {
                    throw new java.io.IOException("cancelled");
                }
            }
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
        z.closeEntry();
        if (cnt != null && cnt.length > 0) {
            cnt[0]++;
        }
    }

    static void putText(java.util.zip.ZipOutputStream z, String nm, byte[] b, int[] cnt, long[] bytes) throws Exception {
        z.putNextEntry(new java.util.zip.ZipEntry(nm));
        z.write(b, 0, b.length);
        z.closeEntry();
        if (bytes != null) {
            bytes[0] += b.length;
        }
        if (cnt != null && cnt.length > 0) {
            cnt[0]++;
        }
    }

    public static String zipWrite(File out, java.util.List<File> dirs, java.util.Map<String, byte[]> texts,
                                  long maxEach, Stop st, int[] cnt, long[] bytes) {
        if (out == null) {
            return "error: 没有目标文件";
        }
        java.util.HashSet<String> used = new java.util.HashSet<String>();
        java.util.zip.ZipOutputStream z = null;
        try {
            z = part(out);
            if (dirs != null) {
                for (int i = 0; i < dirs.size(); i++) {
                    File d = dirs.get(i);
                    if (d == null || !d.isDirectory()) {
                        continue;
                    }
                    if (st != null && st.cancelled()) {
                        throw new java.io.IOException("cancelled");
                    }
                    String pre = d.getName();
                    File[] fs = d.listFiles();
                    if (fs == null) {
                        continue;
                    }
                    java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                        public int compare(File a, File b) {
                            return a.getName().compareToIgnoreCase(b.getName());
                        }
                    });
                    for (int k = 0; k < fs.length; k++) {
                        File f = fs[k];
                        if (f == null || !f.isFile()) {
                            continue;
                        }
                        if (st != null && st.cancelled()) {
                            throw new java.io.IOException("cancelled");
                        }
                        if (maxEach > 0L && f.length() > maxEach) {
                            continue;
                        }
                        String nm = pre + "/" + f.getName();
                        if (!used.add(nm)) {
                            continue;
                        }
                        putFile(z, nm, f, st, cnt, bytes);
                    }
                }
            }
            if (texts != null) {
                for (java.util.Map.Entry<String, byte[]> e : texts.entrySet()) {
                    if (st != null && st.cancelled()) {
                        throw new java.io.IOException("cancelled");
                    }
                    String nm = e.getKey();
                    byte[] b = e.getValue();
                    if (nm == null || nm.length() == 0 || b == null || !used.add(nm)) {
                        continue;
                    }
                    putText(z, nm, b, cnt, bytes);
                }
            }
            z.finish();
            z.close();
            z = null;
            String se = seal(out, st);
            if (se.length() > 0) {
                return se;
            }
            return "ok: " + (cnt == null ? 0 : cnt[0]);
        } catch (Throwable t) {
            wipe(new File(out.getAbsolutePath() + ".part"));
            if (st != null && st.cancelled()) {
                return "error: 已取消";
            }
            return "error: " + t.getClass().getSimpleName();
        } finally {
            if (z != null) {
                try {
                    z.close();
                } catch (Throwable x) {
                }
            }
        }
    }

    public static String zipMany(java.util.List<File> srcs, File out, Stop st, int[] cnt, long[] bytes) {
        if (srcs == null || srcs.isEmpty() || out == null) {
            return "error: 没有要打包的东西";
        }
        java.util.zip.ZipOutputStream z = null;
        try {
            z = part(out);
            int n = 0;
            for (int i = 0; i < srcs.size(); i++) {
                File f = srcs.get(i);
                if (f == null || !f.exists()) {
                    continue;
                }
                if (st != null && st.cancelled()) {
                    break;
                }
                n += pack(z, f, f.getName(), st, cnt, bytes);
            }
            z.finish();
            z.close();
            z = null;
            String se = seal(out, st);
            if (se.length() > 0) {
                return se;
            }
            return "已打包 " + n + " 个文件到 " + out.getAbsolutePath() + "（" + (out.length() / 1024) + "KB）";
        } catch (Throwable t) {
            wipe(new File(out.getAbsolutePath() + ".part"));
            if (st != null && st.cancelled()) {
                return "error: 已取消";
            }
            return "error: " + t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage());
        } finally {
            if (z != null) {
                try {
                    z.close();
                } catch (Throwable x) {
                }
            }
        }
    }

    static int pack(java.util.zip.ZipOutputStream z, File f, String name, Stop st, int[] cnt, long[] bytes) throws Exception {
        if (f == null) {
            return 0;
        }
        if (st != null && st.cancelled()) {
            throw new java.io.IOException("cancelled");
        }
        String nm = name == null ? "" : name;
        if (f.isDirectory()) {
            File[] ch = f.listFiles();
            int n = 0;
            if (ch == null || ch.length == 0) {
                if (nm.length() > 0) {
                    z.putNextEntry(new java.util.zip.ZipEntry(nm + "/"));
                    z.closeEntry();
                }
                return 0;
            }
            java.util.Arrays.sort(ch, new java.util.Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            });
            for (int i = 0; i < ch.length; i++) {
                n += pack(z, ch[i], nm.length() == 0 ? ch[i].getName() : nm + "/" + ch[i].getName(), st, cnt, bytes);
            }
            return n;
        }
        if (nm.length() == 0) {
            nm = f.getName();
        }
        putFile(z, nm, f, st, cnt, bytes);
        return 1;
    }

    public static int[] sweepPart(java.util.List<File> dirs, long olderMs, Stop st) {
        int[] out = new int[]{0, 0};
        if (dirs == null) {
            return out;
        }
        long lim = olderMs > 0L ? olderMs : 30L * 60L * 1000L;
        long now = System.currentTimeMillis();
        for (int i = 0; i < dirs.size(); i++) {
            sweepPartDir(dirs.get(i), lim, now, st, out, 0);
        }
        return out;
    }

    static void sweepPartDir(File dir, long lim, long now, Stop st, int[] out, int depth) {
        if (dir == null || depth > 6) {
            return;
        }
        if (st != null && st.cancelled()) {
            return;
        }
        File[] fs = dir.listFiles();
        if (fs == null) {
            return;
        }
        for (int i = 0; i < fs.length; i++) {
            File f = fs[i];
            if (f == null) {
                continue;
            }
            if (f.isDirectory()) {
                sweepPartDir(f, lim, now, st, out, depth + 1);
                continue;
            }
            if (!f.getName().endsWith(".part")) {
                continue;
            }
            long age = now - f.lastModified();
            if (age < lim) {
                continue;
            }
            long sz = f.length();
            boolean gone = f.delete();
            if (!gone) {
                wipe(f);
                gone = !f.exists();
            }
            if (gone) {
                out[0]++;
                out[1] += sz;
            }
        }
    }

    public static boolean sizeOf(File f, Stop st, long[] bytes, int[] files) {
        if (f == null || !f.exists()) {
            return false;
        }
        if (st != null && st.cancelled()) {
            return false;
        }
        if (f.isDirectory()) {
            File[] ch = f.listFiles();
            if (ch == null) {
                return false;
            }
            for (int i = 0; i < ch.length; i++) {
                if (st != null && st.cancelled()) {
                    return false;
                }
                sizeOf(ch[i], st, bytes, files);
            }
            return true;
        }
        if (bytes != null && bytes.length > 0) {
            bytes[0] += f.length();
        }
        if (files != null && files.length > 0) {
            files[0]++;
        }
        return true;
    }

    public static String hash(String path, String alg, Stop st) {
        return hash(path, alg, st, null);
    }

    public static String hash(String path, String alg, Stop st, long[] bytes) {
        try {
            String a = alg == null || alg.trim().length() == 0 ? "md5" : alg.trim().toLowerCase(java.util.Locale.US);
            java.security.MessageDigest md = java.security.MessageDigest.getInstance(a);
            File f = new File(path == null ? "" : path.trim());
            if (!f.exists()) {
                return "error: 文件不存在 " + f.getAbsolutePath();
            }
            if (f.isDirectory()) {
                return "error: 这是目录，先指定一个文件";
            }
            FileInputStream in = null;
            try {
                in = new FileInputStream(f);
                byte[] buf = new byte[65536];
                int n;
                long total = 0;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                    total += n;
                    if (bytes != null && bytes.length > 0) {
                        bytes[0] = total;
                    }
                    if (st != null && st.cancelled()) {
                        return "error: 已取消";
                    }
                }
                return a + " " + hex(md.digest()) + "  " + total + " 字节";
            } finally {
                if (in != null) try { in.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return "error: " + t.getClass().getSimpleName() + " " + t.getMessage();
        }
    }
}
