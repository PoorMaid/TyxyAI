package com.tyxy.agent;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.RandomAccessFile;

public class Files {

    public static final int CHUNK_MAX = 65536;
    static final long LINE_FILE_MAX = 2L * 1024 * 1024;

    static String q(String p) {
        return "'" + p.replace("'", "'\\''") + "'";
    }

    public static String ls(String path) {
        String java = lsJava(path);
        if (!java.startsWith("列不出来") && !java.startsWith("列目录失败")) {
            return java;
        }
        String out = Exec.quick("ls -la " + q(path) + " 2>&1");
        if (out.length() == 0) {
            return java + "\n改用 shell 也没结果。若路径在 /sdcard，去「存储」里给「所有文件访问」权限。";
        }
        return java + "\n---- 改用 shell 列 ----\n" + out;
    }

    static String lsJava(String path) {
        try {
            File d = new File(path);
            if (!d.exists()) {
                return "路径不存在：" + path;
            }
            if (!d.isDirectory()) {
                return path + " 是文件，大小 " + d.length() + " 字节";
            }
            File[] fs = d.listFiles();
            if (fs == null) {
                return "列不出来（没权限）：" + path;
            }
            java.util.Arrays.sort(fs, new java.util.Comparator<File>() {
                public int compare(File a, File b) {
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            });
            StringBuilder b = new StringBuilder();
            b.append(path).append("  共 ").append(fs.length).append(" 项\n");
            int shown = 0;
            for (int i = 0; i < fs.length && shown < 300; i++) {
                File f = fs[i];
                b.append(f.isDirectory() ? "d " : "f ");
                b.append(String.format("%10d ", f.length()));
                b.append(f.getName());
                if (f.isDirectory()) {
                    b.append('/');
                }
                b.append('\n');
                shown++;
            }
            if (fs.length > shown) {
                b.append("…还有 ").append(fs.length - shown).append(" 项没列出\n");
            }
            return b.toString();
        } catch (Throwable t) {
            return "列目录失败：" + t;
        }
    }

    public static String read(String path, long start, int len) {
        if (start < 0) {
            start = 0;
        }
        if (len <= 0) {
            len = 8192;
        }
        if (len > CHUNK_MAX) {
            len = CHUNK_MAX;
        }
        String java = readJava(path, start, len);
        if (!java.startsWith("读文件失败") && !java.startsWith("文件不存在")) {
            return java;
        }
        String out = readShell(path, start, len);
        if (out == null) {
            return java + "\n改用 shell 也读不到。若在 /sdcard，去「存储」给「所有文件访问」；没有 root 时部分目录仍读不了。";
        }
        return out + "\n（Java 直接读失败，改用 shell 读）";
    }

    static String readShell(String path, long start, int len) {
        String cmd = "tail -c +" + (start + 1) + " " + q(path) + " 2>/dev/null | head -c " + len;
        String out = Exec.quick(cmd);
        if (out.length() == 0) {
            return null;
        }
        String size = Exec.quick("stat -c %s " + q(path) + " 2>/dev/null");
        StringBuilder b = new StringBuilder();
        b.append("路径：").append(path).append('\n');
        if (size.length() > 0) {
            try {
                long total = Long.parseLong(size.trim());
                int got = out.getBytes("UTF-8").length;
                b.append("总大小：").append(total).append(" 字节；本次读 ").append(start).append("~").append(start + got - 1).append('\n');
                if (start + got < total) {
                    b.append("还没读完，下次用 start=").append(start + got).append(" 继续\n");
                } else {
                    b.append("已到文件末尾\n");
                }
            } catch (Throwable t) {
            }
        }
        b.append("---- 内容 ----\n").append(out);
        return b.toString();
    }

    static String readJava(String path, long start, int len) {
        RandomAccessFile raf = null;
        try {
            File f = new File(path);
            if (!f.exists()) {
                return "文件不存在：" + path;
            }
            if (f.isDirectory()) {
                return "这是目录，用 ls";
            }
            long total = f.length();
            if (start >= total) {
                return "起始偏移超出文件大小（总 " + total + " 字节）";
            }
            int want = (int) Math.min(len, total - start);
            byte[] b = new byte[want];
            raf = new RandomAccessFile(f, "r");
            raf.seek(start);
            raf.readFully(b);
            boolean bin = false;
            for (int i = 0; i < b.length; i++) {
                if (b[i] == 0) {
                    bin = true;
                    break;
                }
            }
            StringBuilder head = new StringBuilder();
            head.append("路径：").append(path).append('\n');
            head.append("总大小：").append(total).append(" 字节；本次读 ").append(start).append("~").append(start + want - 1);
            head.append("（").append(want).append(" 字节）\n");
            if (start + want < total) {
                head.append("还没读完，下次用 start=").append(start + want).append(" 继续\n");
            } else {
                head.append("已到文件末尾\n");
            }
            if (bin) {
                head.append("判定为二进制，下面是十六进制（前 2048 字节）：\n");
                int n = Math.min(b.length, 2048);
                for (int i = 0; i < n; i += 16) {
                    head.append(String.format("%08x  ", start + i));
                    for (int j = 0; j < 16 && i + j < n; j++) {
                        head.append(String.format("%02x ", b[i + j]));
                    }
                    head.append('\n');
                }
                return head.toString();
            }
            head.append("---- 内容 ----\n");
            head.append(new String(b, "UTF-8"));
            return head.toString();
        } catch (Throwable t) {
            return "读文件失败：" + t;
        } finally {
            try {
                if (raf != null) {
                    raf.close();
                }
            } catch (Throwable t) {
            }
        }
    }

    public static String write(String path, String text, boolean append) {
        String java = writeJava(path, text, append);
        if (!java.startsWith("写入失败")) {
            return java;
        }
        String b64;
        try {
            b64 = android.util.Base64.encodeToString(text.getBytes("UTF-8"), android.util.Base64.NO_WRAP);
        } catch (Throwable t) {
            return java;
        }
        String cmd = "echo " + b64 + " | base64 -d " + (append ? ">> " : "> ") + q(path);
        String out = Exec.quick(cmd);
        String check = Exec.quick("stat -c %s " + q(path) + " 2>/dev/null");
        if (check.trim().length() == 0) {
            return java + "\n改用 shell 写也没成功：" + out + permHint(path);
        }
        return "已写入 " + path + "（shell 兜底），现在 " + check.trim() + " 字节";
    }

    static String permHint(String path) {
        try {
            String p = path == null ? "" : path;
            if (!p.startsWith("/sdcard") && !p.startsWith("/storage")) {
                return "";
            }
            if (Agent.UI != null && Perm.allFiles(Agent.UI)) {
                return "";
            }
            return "\n这台机还没给「所有文件访问」：去 <settings name=\"storage\"/> 打开，或写到 /sdcard/Android/data/com.tyxy.agent/files/";
        } catch (Throwable t) {
            return "";
        }
    }

    static String writeJava(String path, String text, boolean append) {
        try {
            File f = new File(path);
            if (!append && f.exists() && f.length() > 0) {
                File dir0 = f.getParentFile();
                File bak = dir0 == null ? new File(path + ".bak") : new File(dir0, f.getName() + ".bak");
                if (bak.exists()) {
                    bak.delete();
                }
                Fs.cp(path, bak.getAbsolutePath());
            }
            File p = f.getParentFile();
            if (p != null && !p.exists()) {
                p.mkdirs();
            }
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(f, append);
                fo.write(text.getBytes("UTF-8"));
                fo.flush();
                return "已写入 " + path + "，现在 " + f.length() + " 字节" + (append ? "" : "（原内容已备份成 .bak）");
            } finally {
                if (fo != null) {
                    try { fo.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            return "写入失败：" + t;
        }
    }

    public static String head(String path, int lines) {
        FileInputStream in = null;
        try {
            File f = new File(path);
            if (!f.exists()) {
                return "文件不存在：" + path;
            }
            in = new FileInputStream(f);
            byte[] b = new byte[(int) Math.min(f.length(), 16384)];
            int r = 0;
            while (r < b.length) {
                int n = in.read(b, r, b.length - r);
                if (n <= 0) {
                    break;
                }
                r += n;
            }
            String[] ls = new String(b, 0, r, "UTF-8").split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ls.length && i < lines; i++) {
                sb.append(ls[i]).append('\n');
            }
            if (ls.length > lines) {
                sb.append("…（只显示前 ").append(lines).append(" 行）");
            }
            return sb.toString();
        } catch (Throwable t) {
            return "读取失败：" + t;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
    }

    static String[] readAllLines(File f) throws Throwable {
        if (f.length() > LINE_FILE_MAX) {
            throw new Exception("文件约 " + (f.length() / 1024) + " KB，行级整读超限；请用 head/read 分段读取，或先裁剪再改");
        }
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            String txt = new String(bo.toByteArray(), "UTF-8").replace("\r\n", "\n").replace("\r", "\n");
            return txt.split("\n", -1);
        } finally {
            try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String readLines(String path, int from, int to) {
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists() || f.isDirectory()) {
            return "文件不存在：" + path;
        }
        try {
            String[] ls = readAllLines(f);
            int total = ls.length;
            if (from < 1) {
                from = 1;
            }
            if (to < from) {
                to = total;
            }
            if (to > total) {
                to = total;
            }
            StringBuilder b = new StringBuilder();
            b.append("共 ").append(total).append(" 行；本次 ").append(from).append("–").append(to).append("\n");
            for (int i = from - 1; i < to; i++) {
                b.append(i + 1).append(": ").append(ls[i]).append('\n');
            }
            return b.toString();
        } catch (Throwable t) {
            return "按行读取失败：" + t;
        }
    }

    static String writeLines(File f, java.util.List<String> lines) {
        try {
            File dir0 = f.getParentFile();
            File bak = dir0 == null ? new File(f.getAbsolutePath() + ".bak") : new File(dir0, f.getName() + ".bak");
            if (bak.exists()) {
                bak.delete();
            }
            Fs.cp(f.getAbsolutePath(), bak.getAbsolutePath());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < lines.size(); i++) {
                sb.append(lines.get(i));
                if (i < lines.size() - 1) {
                    sb.append('\n');
                }
            }
            java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
            try {
                fo.write(sb.toString().getBytes("UTF-8"));
                fo.flush();
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
            return "已写入 " + f.getAbsolutePath() + "，现在 " + lines.size() + " 行（原内容备份成 .bak）";
        } catch (Throwable t) {
            return "写行失败：" + t;
        }
    }

    public static String replaceLines(String path, int from, int to, String text) {
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists() || f.isDirectory()) {
            return "文件不存在：" + path;
        }
        try {
            String[] ls = readAllLines(f);
            int total = ls.length;
            if (from < 1) {
                from = 1;
            }
            if (to < from) {
                to = total;
            }
            if (from > total) {
                return "起始行 " + from + " 超出总行数 " + total;
            }
            if (to > total) {
                to = total;
            }
            java.util.ArrayList<String> out = new java.util.ArrayList<String>();
            for (int i = 0; i < from - 1; i++) {
                out.add(ls[i]);
            }
            String rep = text == null ? "" : text;
            String[] repLines = rep.split("\n", -1);
            for (int i = 0; i < repLines.length; i++) {
                out.add(repLines[i]);
            }
            for (int i = to; i < total; i++) {
                out.add(ls[i]);
            }
            return writeLines(f, out);
        } catch (Throwable t) {
            return "区间替换失败：" + t;
        }
    }

    public static String insertAfter(String path, int afterLine, String text) {
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists() || f.isDirectory()) {
            return "文件不存在：" + path;
        }
        try {
            String[] ls = readAllLines(f);
            int total = ls.length;
            if (afterLine < 0) {
                afterLine = 0;
            }
            if (afterLine > total) {
                afterLine = total;
            }
            java.util.ArrayList<String> out = new java.util.ArrayList<String>();
            for (int i = 0; i < afterLine; i++) {
                out.add(ls[i]);
            }
            String rep = text == null ? "" : text;
            String[] repLines = rep.split("\n", -1);
            for (int i = 0; i < repLines.length; i++) {
                out.add(repLines[i]);
            }
            for (int i = afterLine; i < total; i++) {
                out.add(ls[i]);
            }
            return writeLines(f, out);
        } catch (Throwable t) {
            return "插入行失败：" + t;
        }
    }

    public static String deleteLines(String path, int from, int to) {
        File f = new File(path == null ? "" : path.trim());
        if (!f.exists() || f.isDirectory()) {
            return "文件不存在：" + path;
        }
        try {
            String[] ls = readAllLines(f);
            int total = ls.length;
            if (from < 1) {
                from = 1;
            }
            if (to < from) {
                to = total;
            }
            if (from > total) {
                return "起始行 " + from + " 超出总行数 " + total;
            }
            if (to > total) {
                to = total;
            }
            java.util.ArrayList<String> out = new java.util.ArrayList<String>();
            for (int i = 0; i < from - 1; i++) {
                out.add(ls[i]);
            }
            for (int i = to; i < total; i++) {
                out.add(ls[i]);
            }
            return writeLines(f, out);
        } catch (Throwable t) {
            return "删行失败：" + t;
        }
    }

    public static String verifyWritten(String path, String expected, boolean append) {
        try {
            File f = new File(path);
            if (!f.exists() || f.isDirectory()) {
                return "产物未落地：写后回读文件不存在，需重写";
            }
            long size = f.length();
            String back = readJava(path, 0, 65536);
            if (back.startsWith("读文件失败") || back.startsWith("文件不存在")) {
                return "回读校验未能完成（" + size + " 字节），不影响已写入内容";
            }
            int k = back.indexOf("---- 内容 ----");
            String body = k >= 0 ? back.substring(k + "---- 内容 ----".length()) : back;
            int state = com.tyxy.agent.core.ArtifactCheck.compare(body, expected, append);
            return com.tyxy.agent.core.ArtifactCheck.describe(state, size);
        } catch (Throwable t) {
            return "回读校验未能完成，不影响已写入内容";
        }
    }

    public static String verifyArtifact(String path) {
        try {
            File f = new File(path);
            if (!f.exists() || f.isDirectory()) {
                return "产物未落地：打包后回读文件不存在，需重打包";
            }
            return "已回读：产物存在，" + f.length() + " 字节";
        } catch (Throwable t) {
            return "回读校验未能完成，不影响已生成产物";
        }
    }
}
