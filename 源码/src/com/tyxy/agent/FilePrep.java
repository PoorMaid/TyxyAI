package com.tyxy.agent;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;

public class FilePrep {

    public static final int PART = 2800;
    public static final long OFFICE_ENTRY = 400L * 1024L;
    public static final int ZIP_TXT_FILES = 40;
    public static final long ZIP_TXT_EACH = 64L * 1024L;
    public static final long ZIP_TXT_TOTAL = 256L * 1024L;
    public static final long ZIP_EMBED_EACH = 8L * 1024L * 1024L;
    static final String TEXT_EXT = "txt|md|markdown|json|js|mjs|cjs|ts|jsx|tsx|vue|svelte|java|kt|kts|py|sh|bash|zsh|"
            + "html|htm|css|scss|sass|less|xml|yml|yaml|ini|conf|cfg|properties|toml|csv|log|sql|bat|cmd|ps1|gradle|pro|"
            + "go|rs|c|h|cc|cpp|cxx|hpp|cs|rb|php|lua|swift|proto|tex|rst|srt|vtt|ass|ssa|diff|patch|env|gitignore|"
            + "dockerfile|makefile|mk|pl|r|dart|scala|clj|hs|erl|ex|exs|nim|zig|sol|s|asm|v|vhd|m|mm|pas|f|f90|jl|"
            + "graphql|gql|proto3|thrift|nsi|desktop|service|conf2";

    public static String kind(String path) {
        String p = path == null ? "" : path.toLowerCase(java.util.Locale.US);
        String e = ext(p);
        if (e.matches("png|jpg|jpeg|webp|gif|bmp|heic|heif")) {
            return "image";
        }
        if (e.equals("pdf")) {
            return "pdf";
        }
        if (e.matches("docx|pptx|xlsx|odt|odp|ods")) {
            return "office";
        }
        if (e.matches(TEXT_EXT)) {
            return "text";
        }
        String base = new File(p).getName();
        if (base.equals("makefile") || base.equals("dockerfile") || base.equals("license")
                || base.equals("readme") || base.equals("changelog") || base.equals("copying")
                || base.equals("authors") || base.equals(".gitignore") || base.equals(".env")) {
            return "text";
        }
        if (e.equals("zip") || e.equals("apk")) {
            return "zip";
        }
        return "binary";
    }

    static String ext(String p) {
        int dot = p.lastIndexOf('.');
        return dot >= 0 ? p.substring(dot + 1) : "";
    }

    public static String cacheDir() {
        File d = new File(Agent.UI.getCacheDir(), "prep");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d.getAbsolutePath();
    }

    public static String toText(String path) {
        String k = kind(path);
        String name = new File(path).getName();
        String out = cacheDir() + "/" + name.replaceAll("[^A-Za-z0-9._-]", "_") + ".txt";
        try {
            String text;
            if (k.equals("office")) {
                text = officeText(path);
            } else if (k.equals("pdf")) {
                text = pdfText(path);
            } else if (k.equals("zip")) {
                text = zipText(path);
            } else if (k.equals("text")) {
                text = readText(path, 2000000);
            } else {
                text = binaryText(path);
            }
            if (text == null || text.trim().length() == 0) {
                return "";
            }
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(out);
                fo.write(text.getBytes("UTF-8"));
                return out;
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            Agent.log("转文本失败：" + t);
            return "";
        }
    }

    static String readText(String path, int max) throws Exception {
        FileInputStream in = null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            in = new FileInputStream(path);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && bo.size() < max) {
                bo.write(b, 0, n);
            }
            return com.tyxy.agent.core.Text.decode(bo.toByteArray(), max);
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    static String officeText(String path) {
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(new File(path));
        try {
            return it.ok() ? officeFrom(it) : "";
        } catch (Throwable t) {
            Agent.log("解析 office 失败：" + t);
            return "";
        } finally {
            it.close();
        }
    }

    static String officeBytes(byte[] data) {
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.openBytes(data, 4000, 64L * 1024L * 1024L);
        try {
            return it.ok() ? officeFrom(it) : "";
        } catch (Throwable t) {
            return "";
        } finally {
            it.close();
        }
    }

    static String officeFrom(com.tyxy.agent.core.Unzip.Items it) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < it.ents.size(); i++) {
            com.tyxy.agent.core.Unzip.Ent e = it.ents.get(i);
            String n = e.name;
            if (e.dir || !n.endsWith(".xml")) {
                continue;
            }
            if (!(n.startsWith("word/") || n.startsWith("ppt/slides/") || n.startsWith("xl/") || n.equals("content.xml"))) {
                continue;
            }
            if (n.contains("theme") || n.contains("styles") || n.contains("rels")) {
                continue;
            }
            com.tyxy.agent.core.Unzip.Bytes b = it.read(e, OFFICE_ENTRY);
            if (b.data == null) {
                continue;
            }
            String t = stripXml(new String(b.data, java.nio.charset.Charset.forName("UTF-8")));
            if (t.trim().length() > 0) {
                sb.append(t.trim()).append('\n');
            }
        }
        return sb.toString();
    }

    static String zipList(String path) {
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(new File(path));
        try {
            if (!it.ok()) {
                return "";
            }
            return "压缩包内容：\n" + com.tyxy.agent.core.Unzip.listing(it, 400);
        } catch (Throwable t) {
            return "";
        } finally {
            it.close();
        }
    }

    static String pdfText(String path) {
        com.tyxy.agent.core.Pdf.Res r = com.tyxy.agent.core.Pdf.text(new File(path));
        if (!r.ok()) {
            return "【PDF】" + r.err;
        }
        if (r.text.length() == 0) {
            return "【PDF】" + r.brief();
        }
        return "【PDF】" + r.brief() + "\n\n" + r.text;
    }

    static boolean zipTextName(String low) {
        return "text".equals(kind(low));
    }

    static String zipText(String path) {
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(new File(path));
        StringBuilder sb = new StringBuilder();
        int got = 0;
        long total = 0;
        String encoding = "";
        try {
            if (!it.ok()) {
                return "";
            }
            for (int i = 0; i < it.ents.size(); i++) {
                com.tyxy.agent.core.Unzip.Ent e = it.ents.get(i);
                if (e.dir) {
                    continue;
                }
                String low = e.low();
                boolean isOffice = low.endsWith(".docx") || low.endsWith(".pptx") || low.endsWith(".xlsx")
                        || low.endsWith(".odt") || low.endsWith(".odp") || low.endsWith(".ods");
                boolean isPdf = low.endsWith(".pdf");
                if (!isOffice && !isPdf && !zipTextName(low)) {
                    continue;
                }
                if (got >= ZIP_TXT_FILES || total >= ZIP_TXT_TOTAL) {
                    break;
                }
                com.tyxy.agent.core.Unzip.Bytes b = it.read(e, (isOffice || isPdf) ? ZIP_EMBED_EACH : ZIP_TXT_EACH);
                if (b.data == null || b.data.length == 0) {
                    continue;
                }
                String t;
                if (isOffice) {
                    t = officeBytes(b.data);
                } else if (isPdf) {
                    com.tyxy.agent.core.Pdf.Res pr = com.tyxy.agent.core.Pdf.text(b.data);
                    t = pr.text;
                } else {
                    com.tyxy.agent.core.Text.Res tr = com.tyxy.agent.core.Text.read(b.data, (int) ZIP_TXT_EACH);
                    if (tr.binary) {
                        continue;
                    }
                    t = tr.text;
                    if (tr.enc.length() > 0 && !"UTF-8".equals(tr.enc)) {
                        encoding = tr.enc;
                    }
                }
                if (t == null || t.trim().length() == 0 || t.indexOf('\u0000') >= 0) {
                    continue;
                }
                sb.append("===== ").append(e.name).append(" =====\n").append(t).append("\n\n");
                got++;
                total += b.data.length;
            }
            if (got == 0) {
                return zipList(path);
            }
            int skipped = it.files() - got;
            StringBuilder head = new StringBuilder(zipList(path));
            head.append("\n（下面是 ").append(got).append(" 个文本文件的内容，共 ")
                    .append(com.tyxy.agent.core.Size.human(total));
            if (skipped > 0) {
                head.append("；其余 ").append(skipped).append(" 个文件没展开");
            }
            if (encoding.length() > 0) {
                head.append("；有非 UTF-8 的文本按 ").append(encoding).append(" 解出");
            }
            if (it.notes.size() > 0) {
                int ln = Math.min(3, it.notes.size());
                for (int i = 0; i < ln; i++) {
                    head.append("；").append(it.notes.get(i));
                }
            }
            head.append("）\n\n");
            return head.toString() + sb.toString();
        } catch (Throwable t) {
            return zipList(path);
        } finally {
            it.close();
        }
    }

    static String stripXml(String x) {
        String s = x.replaceAll("<w:p[ >]", "\n<w:p ")
                .replaceAll("</w:p>", "\n")
                .replaceAll("<a:p[ >]", "\n<a:p ")
                .replaceAll("</a:p>", "\n");
        s = s.replaceAll("<[^>]+>", "");
        s = s.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\"").replace("&apos;", "'");
        s = s.replaceAll("[ \\t]+", " ").replaceAll("\n{3,}", "\n\n");
        return s;
    }

    static String binaryText(String path) {
        FileInputStream in = null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            in = new FileInputStream(path);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0 && bo.size() < 1000000) {
                bo.write(b, 0, n);
            }
            byte[] rawBytes = bo.toByteArray();
            com.tyxy.agent.core.Text.Res tr = com.tyxy.agent.core.Text.read(rawBytes, 1000000);
            if (!tr.binary && !tr.replaced && tr.text.trim().length() >= 8) {
                return tr.text;
            }
            String raw = tr.text;
            StringBuilder sb = new StringBuilder();
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                boolean okChar = (c >= 32 && c < 127) || c == '\n' || (c >= 0x4E00 && c <= 0x9FFF);
                if (okChar) {
                    run.append(c);
                } else if (run.length() > 0) {
                    if (run.length() >= 4) {
                        sb.append(run).append('\n');
                    }
                    run.setLength(0);
                }
            }
            if (run.length() >= 4) {
                sb.append(run).append('\n');
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    public static String part(String text, String which) {
        if (text == null) {
            return "";
        }
        int len = text.length();
        if (len <= PART * 3) {
            return text;
        }
        if ("head".equals(which)) {
            return text.substring(0, (int) (len * 0.3));
        }
        if ("mid".equals(which)) {
            int a = (int) (len * 0.35);
            return text.substring(a, Math.min(len, a + (int) (len * 0.3)));
        }
        if ("tail".equals(which)) {
            return text.substring(Math.max(0, (int) (len * 0.6)));
        }
        return text;
    }

    public static String label(String which) {
        if ("head".equals(which)) {
            return "开头 30%";
        }
        if ("mid".equals(which)) {
            return "中间 30%";
        }
        if ("tail".equals(which)) {
            return "最后 40%";
        }
        return "全文";
    }

    public static ArrayList<String> pdfPages(String path, int max) {
        ArrayList<String> out = new ArrayList<String>();
        android.os.ParcelFileDescriptor pfd = null;
        android.graphics.pdf.PdfRenderer r = null;
        try {
            pfd = android.os.ParcelFileDescriptor.open(new File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY);
            r = new android.graphics.pdf.PdfRenderer(pfd);
            int n = Math.min(max, r.getPageCount());
            for (int i = 0; i < n; i++) {
                android.graphics.pdf.PdfRenderer.Page pg = null;
                android.graphics.Bitmap b = null;
                FileOutputStream fo = null;
                try {
                    pg = r.openPage(i);
                    int w = 1000;
                    int h = (int) (w * (pg.getHeight() / (float) pg.getWidth()));
                    b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
                    b.eraseColor(0xFFFFFFFF);
                    pg.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    String f = cacheDir() + "/pdf_" + System.currentTimeMillis() + "_" + i + ".jpg";
                    fo = new FileOutputStream(f);
                    b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, fo);
                    out.add(f);
                } catch (Throwable pgErr) {
                } finally {
                    if (fo != null) try { fo.close(); } catch (Throwable x) { }
                    if (b != null) b.recycle();
                    if (pg != null) pg.close();
                }
            }
        } catch (Throwable t) {
            Agent.log("PDF 转图失败：" + t);
        } finally {
            try {
                if (r != null) {
                    r.close();
                }
            } catch (Throwable t) {
            }
            try {
                if (pfd != null) {
                    pfd.close();
                }
            } catch (Throwable t) {
            }
        }
        return out;
    }

    public static String toJpg(String path) {
        android.graphics.Bitmap b = null;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(path, o);
            int big = Math.max(o.outWidth, o.outHeight);
            int sample = 1;
            while (big / sample > 1600) {
                sample *= 2;
            }
            android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options();
            o2.inSampleSize = sample;
            b = android.graphics.BitmapFactory.decodeFile(path, o2);
            if (b == null) {
                return "";
            }
            String f = cacheDir() + "/img_" + System.currentTimeMillis() + ".jpg";
            FileOutputStream fo = null;
            int q = 88;
            try {
                fo = new FileOutputStream(f);
                b.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, fo);
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
            long len = new File(f).length();
            while (len > 3L * 1024 * 1024 && q > 40) {
                q -= 12;
                FileOutputStream fo2 = null;
                try {
                    fo2 = new FileOutputStream(f);
                    b.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, fo2);
                } finally {
                    if (fo2 != null) try { fo2.close(); } catch (Throwable x) { }
                }
                len = new File(f).length();
            }
            Agent.log("图片已转 jpg：" + len / 1024 + "KB");
            return f;
        } catch (Throwable t) {
            Agent.log("图片转 jpg 失败：" + t);
            return "";
        } finally {
            if (b != null) b.recycle();
        }
    }

    public static String sizeText(String path) {
        try {
            return com.tyxy.agent.core.Size.human(new File(path).length());
        } catch (Throwable t) {
            return "?";
        }
    }
}