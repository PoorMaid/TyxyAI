package com.tyxy.agent;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class FilePrep {

    public static final int PART = 2800;

    public static String kind(String path) {
        String p = path == null ? "" : path.toLowerCase();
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
        if (e.matches("txt|md|log|json|csv|xml|html|htm|js|java|py|sh|ini|conf|yaml|yml")) {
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
            } else if (k.equals("zip")) {
                text = zipList(path);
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
            return new String(bo.toByteArray(), "UTF-8");
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    static String officeText(String path) {
        StringBuilder sb = new StringBuilder();
        ZipFile z = null;
        try {
            z = new ZipFile(path);
            java.util.Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory() || !n.endsWith(".xml")) {
                    continue;
                }
                if (!(n.startsWith("word/") || n.startsWith("ppt/slides/") || n.startsWith("xl/") || n.equals("content.xml"))) {
                    continue;
                }
                if (n.contains("theme") || n.contains("styles") || n.contains("rels")) {
                    continue;
                }
                String x = readEntry(z, e);
                String t = stripXml(x);
                if (t.trim().length() > 0) {
                    sb.append(t.trim()).append('\n');
                }
            }
        } catch (Throwable t) {
            Agent.log("解析 office 失败：" + t);
        } finally {
            try {
                if (z != null) {
                    z.close();
                }
            } catch (Throwable t) {
            }
        }
        return sb.toString();
    }

    static String zipList(String path) {
        StringBuilder sb = new StringBuilder("压缩包内容：\n");
        ZipFile z = null;
        try {
            z = new ZipFile(path);
            java.util.Enumeration<? extends ZipEntry> en = z.entries();
            int i = 0;
            while (en.hasMoreElements() && i < 400) {
                ZipEntry e = en.nextElement();
                sb.append(e.isDirectory() ? "[目录] " : "[文件] ").append(e.getName());
                if (!e.isDirectory()) {
                    sb.append("  ").append(e.getSize()).append("B");
                }
                sb.append('\n');
                i++;
            }
        } catch (Throwable t) {
            return "";
        } finally {
            try {
                if (z != null) {
                    z.close();
                }
            } catch (Throwable t) {
            }
        }
        return sb.toString();
    }

    static String readEntry(ZipFile z, ZipEntry e) throws Exception {
        java.io.InputStream in = z.getInputStream(e);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0 && bo.size() < 400000) {
            bo.write(b, 0, n);
        }
        in.close();
        return new String(bo.toByteArray(), "UTF-8");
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
            String raw = new String(bo.toByteArray(), "UTF-8");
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
            long n = new File(path).length();
            if (n < 1024) {
                return n + "B";
            }
            if (n < 1024 * 1024) {
                return (n / 1024) + "KB";
            }
            return (n / 1024 / 1024) + "MB";
        } catch (Throwable t) {
            return "?";
        }
    }
}