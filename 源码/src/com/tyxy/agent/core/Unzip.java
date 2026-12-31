package com.tyxy.agent.core;

import com.tyxy.agent.Fs;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class Unzip {

    public static final long DEF_MAX_BYTES = 3L * 1024L * 1024L * 1024L;
    public static final long DEF_MAX_ENTRY = 512L * 1024L * 1024L;
    public static final int DEF_MAX_FILES = 20000;
    public static final long AT_GAP = 120L;

    public static final long SCRIPT_MAX_ENTRY = 4L * 1024L * 1024L;
    public static final long SCRIPT_MAX_BYTES = 64L * 1024L * 1024L;
    public static final int SCRIPT_MAX_FILES = 3000;

    public interface P {

        void at(String name, int done, int total);
    }

    public static final class Bytes {

        public byte[] data;
        public boolean tooBig;
        public boolean err;
    }

    public static final class Opts {

        public int clash = Fs.CLASH_OVER;
        public long maxBytes = DEF_MAX_BYTES;
        public long maxEntry = DEF_MAX_ENTRY;
        public int maxFiles = DEF_MAX_FILES;
        public String charset = "";
    }

    public static final class Info {

        public int entries;
        public long packed;
        public long unpacked;
        public boolean encrypted;
        public boolean utf8;
        public String charset = "";
        public String root = "";
        public String err = "";
        public final ArrayList<String> tops = new ArrayList<String>();

        public boolean ok() {
            return err.length() == 0;
        }

        public String brief() {
            if (!ok()) {
                return err;
            }
            return entries + " 项 · 解开约 " + Size.human(unpacked)
                    + (encrypted ? " · 有密码" : "")
                    + (root.length() > 0 ? " · 统一顶层目录 " + root : "");
        }
    }

    public static final class Res {

        public final ArrayList<String> notes = new ArrayList<String>();

        public void note(String s) {
            if (s == null || s.length() == 0 || notes.size() >= 20) {
                return;
            }
            notes.add(s);
        }

        public int files;
        public int dirs;
        public int skipped;
        public int renamed;
        public int failed;
        public long bytes;
        public boolean cancelled;
        public boolean truncated;
        public boolean encrypted;
        public String err = "";
        public String charset = "";
        public String root = "";

        public boolean ok() {
            return err.length() == 0 && !cancelled && failed == 0;
        }

        public String brief() {
            if (err.length() > 0) {
                return err;
            }
            StringBuilder b = new StringBuilder();
            b.append(cancelled ? "已停止，已解 " : "已解 ");
            b.append(files).append(" 个文件（").append(Size.human(bytes)).append("）");
            if (dirs > 0) {
                b.append("，").append(dirs).append(" 个目录");
            }
            if (skipped > 0) {
                b.append("，跳过 ").append(skipped);
            }
            if (renamed > 0) {
                b.append("，改名 ").append(renamed);
            }
            if (failed > 0) {
                b.append("，失败 ").append(failed);
            }
            if (truncated) {
                b.append("，到上限停了");
            }
            return b.toString();
        }
    }

    private Unzip() {
    }

    static int u16(RandomAccessFile r) throws Exception {
        int a = r.read();
        int b = r.read();
        return (b << 8) | (a & 0xFF);
    }

    static long u32(RandomAccessFile r) throws Exception {
        long a = r.read() & 0xFFL;
        long b = r.read() & 0xFFL;
        long c = r.read() & 0xFFL;
        long d = r.read() & 0xFFL;
        return d << 24 | c << 16 | b << 8 | a;
    }

    static long eocd(RandomAccessFile r, long len) throws Exception {
        long win = Math.min(len, 65557L);
        long from = len - win;
        if (from < 0L) {
            from = 0L;
        }
        byte[] buf = new byte[(int) win];
        r.seek(from);
        r.readFully(buf);
        for (int i = buf.length - 22; i >= 0; i--) {
            if (buf[i] == 0x50 && buf[i + 1] == 0x4b && buf[i + 2] == 0x05 && buf[i + 3] == 0x06) {
                return from + i;
            }
        }
        return -1L;
    }

    public static Info probe(File zip) {
        Info in = new Info();
        if (zip == null || !zip.isFile()) {
            in.err = "文件不在";
            return in;
        }
        long len = zip.length();
        RandomAccessFile r = null;
        try {
            r = new RandomAccessFile(zip, "r");
            long e = eocd(r, len);
            if (e < 0L) {
                in.err = "不是有效的 zip";
                return in;
            }
            r.seek(e + 10);
            int total = u16(r);
            u32(r);
            long cd = u32(r);
            if (total == 0xFFFF || cd == 0xFFFFFFFFL) {
                in.err = "zip64 包暂不支持（超过 4GB 或 65535 项）";
                return in;
            }
            if (total <= 0) {
                in.err = "包里没有条目";
                return in;
            }
            in.entries = total;
            long at = cd;
            HashMap<String, Integer> tops = new HashMap<String, Integer>();
            byte[] sample = null;
            int scanned = 0;
            for (int i = 0; i < total; i++) {
                r.seek(at);
                if (u32(r) != 0x02014b50L) {
                    break;
                }
                r.skipBytes(4);
                int flag = u16(r);
                r.skipBytes(10);
                long pack = u32(r);
                long open = u32(r);
                int nl = u16(r);
                int xl = u16(r);
                int cl = u16(r);
                r.skipBytes(12);
                if (nl <= 0 || nl > 4096) {
                    break;
                }
                byte[] nb = new byte[nl];
                r.readFully(nb);
                if ((flag & 1) != 0) {
                    in.encrypted = true;
                }
                if ((flag & 0x800) != 0) {
                    in.utf8 = true;
                }
                in.packed += pack;
                in.unpacked += open;
                scanned++;
                if (sample == null) {
                    for (int k = 0; k < nb.length; k++) {
                        if ((nb[k] & 0xFF) > 127) {
                            sample = nb;
                            break;
                        }
                    }
                }
                int nl2 = nb.length;
                int cut = 0;
                for (int k = 0; k < nl2; k++) {
                    if (nb[k] == '/') {
                        cut = k;
                        break;
                    }
                }
                if (cut > 0) {
                    String key = new String(nb, 0, cut, Charset.forName("ISO-8859-1"));
                    Integer c0 = tops.get(key);
                    tops.put(key, Integer.valueOf(c0 == null ? 1 : c0.intValue() + 1));
                }
                at += 46L + nl + xl + cl;
            }
            if (scanned <= 0) {
                in.err = "读不到目录区";
                return in;
            }
            if (sample != null) {
                String u = new String(sample, Charset.forName("UTF-8"));
                in.charset = "UTF-8";
                if (u.indexOf('\uFFFD') >= 0) {
                    try {
                        String g = new String(sample, Charset.forName("GBK"));
                        if (g.indexOf('\uFFFD') < 0) {
                            in.charset = "GBK";
                        }
                    } catch (Throwable t) {
                    }
                }
            } else {
                in.charset = "UTF-8";
            }
            if (tops.size() == 1) {
                String only = tops.keySet().iterator().next();
                Integer c1 = tops.get(only);
                if (c1 != null && c1.intValue() > 0) {
                    in.root = new String(only.getBytes(Charset.forName("ISO-8859-1")), Charset.forName(in.charset));
                }
            }
            for (String k : tops.keySet()) {
                in.tops.add(new String(k.getBytes(Charset.forName("ISO-8859-1")), Charset.forName(in.charset)));
            }
        } catch (Throwable t) {
            in.err = "解析失败 " + t.getClass().getSimpleName();
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (Throwable t) {
                }
            }
        }
        return in;
    }

    public static String why(Info in, long maxBytes, int maxFiles) {
        if (in == null) {
            return "读不到包";
        }
        if (!in.ok()) {
            return in.err;
        }
        if (in.encrypted) {
            return "包里有加密条目（需要密码），本版不解";
        }
        if (maxFiles > 0 && in.entries > maxFiles) {
            return "包里有 " + in.entries + " 项，超过上限 " + maxFiles + " 项";
        }
        if (maxBytes > 0 && in.unpacked > maxBytes) {
            return "包解开要 " + Size.human(in.unpacked) + "，超过上限 " + Size.human(maxBytes);
        }
        return "";
    }

    public static Bytes read(ZipFile zf, ZipEntry e, long cap) {
        Bytes b = new Bytes();
        if (zf == null || e == null) {
            b.err = true;
            return b;
        }
        long lim = cap > 0L ? cap : SCRIPT_MAX_ENTRY;
        InputStream in = null;
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        try {
            in = zf.getInputStream(e);
            byte[] buf = new byte[8192];
            int n;
            long got = 0L;
            while ((n = in.read(buf)) > 0) {
                got += n;
                if (got > lim) {
                    b.tooBig = true;
                    b.data = null;
                    return b;
                }
                bo.write(buf, 0, n);
            }
            b.data = bo.toByteArray();
            return b;
        } catch (Throwable t) {
            b.err = true;
            return b;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable x) {
                }
            }
        }
    }

    static Charset pick(String want, String guess) {
        String w = want == null ? "" : want.trim();
        if (w.length() > 0) {
            try {
                return Charset.forName(w);
            } catch (Throwable t) {
            }
        }
        String g = guess == null || guess.length() == 0 ? "UTF-8" : guess;
        try {
            return Charset.forName(g);
        } catch (Throwable t) {
            return Charset.forName("UTF-8");
        }
    }

    static ZipFile open(File f, Charset cs) throws Exception {
        java.lang.reflect.Constructor<?>[] ct = ZipFile.class.getConstructors();
        for (int i = 0; i < ct.length; i++) {
            Class<?>[] p = ct[i].getParameterTypes();
            if (p.length == 2 && p[0] == File.class && p[1] == Charset.class) {
                try {
                    return (ZipFile) ct[i].newInstance(f, cs);
                } catch (Throwable t) {
                }
            }
        }
        return new ZipFile(f);
    }

    public static String nameOf(ZipEntry e) {
        if (e == null) {
            return "";
        }
        String raw = e.getName();
        if (raw == null) {
            raw = "";
        }
        byte[] ex;
        try {
            ex = e.getExtra();
        } catch (Throwable t) {
            return raw;
        }
        if (ex == null || ex.length < 9) {
            return raw;
        }
        int i = 0;
        while (i + 4 <= ex.length) {
            int tag = (ex[i] & 0xff) | ((ex[i + 1] & 0xff) << 8);
            int len = (ex[i + 2] & 0xff) | ((ex[i + 3] & 0xff) << 8);
            int body = i + 4;
            if (len < 0 || body + len > ex.length) {
                break;
            }
            if (tag == 0x7075 && len >= 5 && (ex[body] & 0xff) == 1) {
                byte[] nb = new byte[len - 5];
                System.arraycopy(ex, body + 5, nb, 0, nb.length);
                String u = Text.strict(nb, "UTF-8");
                if (u != null && u.length() > 0) {
                    return u;
                }
            }
            i = body + len;
        }
        return raw;
    }

    public static File target(File zip, File out, boolean sub) {
        if (!sub || zip == null || out == null) {
            return out;
        }
        String bn = zip.getName();
        String low = bn.toLowerCase(java.util.Locale.US);
        if (low.endsWith(".tar.gz") || low.endsWith(".tar.bz2") || low.endsWith(".tar.xz")
                || low.endsWith(".tar.zst") || low.endsWith(".tar.lz") || low.endsWith(".tar.z")) {
            bn = bn.substring(0, bn.length() - 7);
            low = bn.toLowerCase(java.util.Locale.US);
            if (low.endsWith(".tar")) {
                bn = bn.substring(0, bn.length() - 4);
            }
        } else {
            int dot = bn.lastIndexOf('.');
            if (dot > 0) {
                bn = bn.substring(0, dot);
            }
        }
        if (bn.length() == 0 || bn.equals(".") || bn.equals("..")) {
            return out;
        }
        return new File(out, bn);
    }

    public static long room(File dir) {
        File f = dir;
        for (int i = 0; i < 16 && f != null; i++) {
            try {
                if (f.exists()) {
                    long u = f.getUsableSpace();
                    return u > 0L ? u : 0L;
                }
            } catch (Throwable t) {
            }
            f = f.getParentFile();
        }
        return 0L;
    }

    public static boolean tight(Info in, File dir) {
        long free = room(dir);
        if (in == null || in.unpacked <= 0L || free <= 0L) {
            return false;
        }
        return in.unpacked + (in.unpacked / 20L) > free;
    }

    public static String listing(Items it, int show) {
        if (it == null || !it.ok()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        Info in = it.info;
        if (in != null) {
            sb.append("包内共 ").append(in.entries).append(" 项，").append(it.files())
                    .append(" 个文件，解开约 ").append(Size.human(in.unpacked)).append('\n');
            if (in.encrypted) {
                sb.append("有密码条目，本版不解密码\n");
            }
            if (in.root != null && in.root.length() > 0) {
                sb.append("自带顶层目录 ").append(in.root).append("/，解到它的上一级即可\n");
            }
        }
        int lim = show <= 0 ? 200 : show;
        int n = 0;
        for (int i = 0; i < it.ents.size() && n < lim; i++) {
            Ent e = it.ents.get(i);
            if (e == null) {
                continue;
            }
            sb.append(e.dir ? "[目录] " : "[文件] ").append(e.name);
            if (!e.dir) {
                sb.append("  ").append(Size.human(e.size < 0L ? 0L : e.size));
            }
            sb.append('\n');
            n++;
        }
        if (it.ents.size() > n) {
            sb.append("……还有 ").append(it.ents.size() - n).append(" 项没列\n");
        }
        int ln = Math.min(4, it.notes.size());
        for (int i = 0; i < ln; i++) {
            sb.append("· ").append(it.notes.get(i)).append('\n');
        }
        if (in != null && in.charset != null && in.charset.length() > 0 && !"UTF-8".equals(in.charset)) {
            sb.append("文件名按 ").append(in.charset).append(" 识别\n");
        }
        return sb.toString();
    }

    public static final class Ent {

        public final String name;
        public final boolean dir;
        public final long size;
        final ZipEntry raw;

        Ent(ZipEntry e) {
            String n = nameOf(e);
            name = n == null ? "" : n;
            dir = e.isDirectory();
            size = e.getSize();
            raw = e;
        }

        Ent(String n, boolean d, long sz) {
            name = n == null ? "" : n;
            dir = d;
            size = sz;
            raw = null;
        }

        public String file() {
            int s = name.lastIndexOf('/');
            return s >= 0 ? name.substring(s + 1) : name;
        }

        public String low() {
            return name.toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Items {

        public Info info;
        public final ArrayList<Ent> ents = new ArrayList<Ent>();
        public final ArrayList<String> notes = new ArrayList<String>();
        private ZipFile zf;
        private HashMap<String, byte[]> mem;

        public boolean ok() {
            return (zf != null || mem != null) && info != null && info.ok();
        }

        public boolean inMemory() {
            return mem != null;
        }

        public long packed() {
            return info == null ? 0L : info.packed;
        }

        public int files() {
            int n = 0;
            for (int i = 0; i < ents.size(); i++) {
                if (!ents.get(i).dir) {
                    n++;
                }
            }
            return n;
        }

        public Ent find(String lowName) {
            for (int i = 0; i < ents.size(); i++) {
                Ent e = ents.get(i);
                if (!e.dir && e.low().equals(lowName)) {
                    return e;
                }
            }
            return null;
        }

        public Ent byEnd(String lowTail) {
            for (int i = 0; i < ents.size(); i++) {
                Ent e = ents.get(i);
                if (!e.dir && e.low().endsWith(lowTail)) {
                    return e;
                }
            }
            return null;
        }

        public Bytes read(Ent e, long cap) {
            if (e == null) {
                Bytes b = new Bytes();
                b.err = true;
                return b;
            }
            if (mem != null) {
                Bytes b = new Bytes();
                byte[] d = mem.get(e.name);
                if (d == null) {
                    b.err = true;
                    return b;
                }
                long lim = cap > 0L ? cap : SCRIPT_MAX_ENTRY;
                if (d.length > lim) {
                    b.tooBig = true;
                    notes.add(e.name + " 超过单条上限 " + Size.human(lim) + "，已跳过");
                    return b;
                }
                b.data = d;
                return b;
            }
            Bytes b = Unzip.read(zf, e.raw, cap);
            if (b.tooBig) {
                notes.add(e.name + " 超过单条上限 " + Size.human(cap > 0L ? cap : SCRIPT_MAX_ENTRY) + "，已跳过");
            }
            return b;
        }

        public void close() {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable t) {
                }
                zf = null;
            }
            mem = null;
        }
    }

    public static Items openBytes(byte[] data, int maxFiles, long maxBytes) {
        Items it = new Items();
        it.info = new Info();
        it.mem = new HashMap<String, byte[]>();
        if (data == null || data.length == 0) {
            it.info.err = "空数据";
            it.mem = null;
            return it;
        }
        it.info.packed = data.length;
        long total = 0L;
        int files = 0;
        java.util.zip.ZipInputStream zin = null;
        try {
            zin = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data));
            java.util.zip.ZipEntry e;
            byte[] buf = new byte[8192];
            while ((e = zin.getNextEntry()) != null) {
                String nm = e.getName() == null ? "" : e.getName();
                if (e.isDirectory()) {
                    it.ents.add(new Ent(nm, true, 0L));
                    continue;
                }
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                int n;
                while ((n = zin.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    total += n;
                    if (maxBytes > 0 && total > maxBytes) {
                        it.info.err = "解开要超过 " + Size.human(maxBytes) + "，不整包读进内存";
                        it.mem = null;
                        it.ents.clear();
                        return it;
                    }
                }
                byte[] body = bo.toByteArray();
                files++;
                it.info.entries++;
                it.info.unpacked += body.length;
                if (maxFiles > 0 && files > maxFiles) {
                    it.info.err = "包里有超过 " + maxFiles + " 项，不整包读进内存";
                    it.mem = null;
                    it.ents.clear();
                    return it;
                }
                it.mem.put(nm, body);
                it.ents.add(new Ent(nm, false, body.length));
            }
            if (it.info.entries == 0) {
                it.info.err = "不是压缩包或没有条目";
                it.mem = null;
                return it;
            }
            String root = "";
            boolean same = true;
            for (int i = 0; i < it.ents.size(); i++) {
                String nm = it.ents.get(i).name;
                int sl = nm.indexOf('/');
                String top = sl > 0 ? nm.substring(0, sl) : "";
                if (top.length() == 0) {
                    same = false;
                    break;
                }
                if (root.length() == 0) {
                    root = top;
                } else if (!root.equals(top)) {
                    same = false;
                    break;
                }
            }
            if (same && root.length() > 0) {
                it.info.root = root;
            }
            return it;
        } catch (Throwable t) {
            it.info.err = "读不到包：" + t.getClass().getSimpleName();
            it.mem = null;
            return it;
        } finally {
            if (zin != null) {
                try {
                    zin.close();
                } catch (Throwable x) {
                }
            }
        }
    }

    public static Items open(File zip) {
        Items it = new Items();
        it.info = probe(zip);
        if (!it.info.ok()) {
            return it;
        }
        try {
            it.zf = new ZipFile(zip);
            Enumeration<? extends ZipEntry> en = it.zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e != null) {
                    it.ents.add(new Ent(e));
                }
            }
        } catch (Throwable t) {
            it.close();
            it.info.err = "读不到包：" + t.getClass().getSimpleName();
        }
        return it;
    }

    public static Res run(File zip, File dir, Opts o, Fs.Stop st, P p) {
        Res r = new Res();
        if (zip == null || !zip.isFile() || dir == null) {
            r.err = "参数不对";
            return r;
        }
        Opts op = o == null ? new Opts() : o;
        Info in = probe(zip);
        r.root = in.root;
        r.encrypted = in.encrypted;
        String no = why(in, op.maxBytes, 0);
        if (no.length() > 0) {
            r.err = no;
            return r;
        }
        if (!dir.exists() && !dir.mkdirs()) {
            r.err = "目标目录建不了";
            return r;
        }
        Charset cs = pick(op.charset, in.charset);
        r.charset = cs.name();
        ZipFile zf = null;
        String rootCanon;
        try {
            rootCanon = dir.getCanonicalPath();
        } catch (Throwable t) {
            r.err = "路径读不了";
            return r;
        }
        long budget = op.maxBytes;
        try {
            zf = open(zip, cs);
            int total = zf.size();
            Enumeration<? extends ZipEntry> en = zf.entries();
            int seen = 0;
            long lastAt = 0L;
            while (en.hasMoreElements()) {
                if (st != null && st.cancelled()) {
                    r.cancelled = true;
                    break;
                }
                if (seen >= op.maxFiles) {
                    r.truncated = true;
                    r.note("条目数到上限 " + op.maxFiles + "，后面的没解");
                    break;
                }
                ZipEntry e = en.nextElement();
                seen++;
                String nm = nameOf(e);
                if (nm == null || nm.length() == 0) {
                    continue;
                }
                File out = new File(dir, nm);
                String op1;
                try {
                    op1 = out.getCanonicalPath();
                } catch (Throwable t) {
                    r.failed++;
                    continue;
                }
                if (!op1.equals(rootCanon) && !op1.startsWith(rootCanon + File.separator)) {
                    r.skipped++;
                    r.note("越界跳过：" + nm);
                    continue;
                }
                if (p != null) {
                    long tt = System.currentTimeMillis();
                    if (seen == 1 || tt - lastAt >= AT_GAP) {
                        lastAt = tt;
                        p.at(nm, seen, total);
                    }
                }
                if (e.isDirectory()) {
                    if (!out.exists()) {
                        out.mkdirs();
                    }
                    r.dirs++;
                    continue;
                }
                if (r.bytes >= budget) {
                    r.truncated = true;
                    r.note("总量已到上限，后面的没解");
                    break;
                }
                if (out.exists()) {
                    if (op.clash == Fs.CLASH_SKIP) {
                        r.skipped++;
                        r.note("同名跳过：" + nm);
                        continue;
                    }
                    if (op.clash == Fs.CLASH_RENAME) {
                        File pd = out.getParentFile();
                        String nn = Fs.unique(pd, out.getName());
                        out = new File(pd, nn);
                        r.renamed++;
                    }
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    r.failed++;
                    r.note("建不了目录：" + nm);
                    continue;
                }
                boolean staged = parent != null;
                File tmp = staged ? new File(parent, out.getName() + ".part") : out;
                long cap = op.maxEntry > 0L ? op.maxEntry : DEF_MAX_ENTRY;
                InputStream is = null;
                FileOutputStream os1 = null;
                long got = 0L;
                boolean bad = false;
                try {
                    is = zf.getInputStream(e);
                    os1 = new FileOutputStream(tmp);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        if (st != null && st.cancelled()) {
                            r.cancelled = true;
                            bad = true;
                            break;
                        }
                        got += n;
                        if (got > cap) {
                            r.truncated = true;
                            bad = true;
                            r.note("单条超上限：" + nm + "（限 " + Size.human(cap) + "）");
                            break;
                        }
                        if (r.bytes + got > budget) {
                            r.truncated = true;
                            bad = true;
                            r.note("总量到上限：" + nm);
                            break;
                        }
                        os1.write(buf, 0, n);
                    }
                } catch (Throwable t) {
                    bad = true;
                    r.failed++;
                    r.note("写入失败：" + nm + "（" + t.getClass().getSimpleName() + "）");
                } finally {
                    if (is != null) {
                        try {
                            is.close();
                        } catch (Throwable x) {
                        }
                    }
                    if (os1 != null) {
                        try {
                            os1.close();
                        } catch (Throwable x) {
                        }
                    }
                }
                if (bad) {
                    try {
                        tmp.delete();
                    } catch (Throwable x) {
                    }
                    if (r.cancelled || r.truncated) {
                        break;
                    }
                    continue;
                }
                if (staged) {
                    if (out.exists() && !out.delete()) {
                        r.failed++;
                        r.note("换不掉同名文件：" + nm);
                        tmp.delete();
                        continue;
                    }
                    if (!tmp.renameTo(out)) {
                        r.failed++;
                        r.note("落地改名失败：" + nm);
                        tmp.delete();
                        continue;
                    }
                }
                r.files++;
                r.bytes += got;
            }
        } catch (Throwable t) {
            r.err = "解压失败 " + t.getClass().getSimpleName()
                    + (t.getMessage() == null ? "" : " " + t.getMessage());
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable t) {
                }
            }
        }
        return r;
    }
}
