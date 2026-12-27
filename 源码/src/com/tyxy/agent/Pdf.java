package com.tyxy.agent;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

public class Pdf {

    static final int W = 595;
    static final int H = 842;
    static final int PAD = 24;

    public static String make(String src, String out, String text, int size) {
        PdfDocument doc = null;
        FileOutputStream fo = null;
        try {
            ArrayList<File> imgs = new ArrayList<File>();
            if (src != null && src.trim().length() > 0) {
                String[] ps = src.split("[,;\\n]");
                for (int i = 0; i < ps.length; i++) {
                    String one = ps[i].trim();
                    if (one.length() == 0) {
                        continue;
                    }
                    File f = new File(one);
                    if (f.isDirectory()) {
                        File[] kids = f.listFiles();
                        if (kids != null) {
                            java.util.Arrays.sort(kids);
                            int take = 0;
                            for (int k = 0; k < kids.length && take < 200; k++) {
                                if (kids[k].isFile() && isImg(kids[k].getName())) {
                                    imgs.add(kids[k]);
                                    take++;
                                }
                            }
                        }
                    } else if (f.isFile()) {
                        imgs.add(f);
                    }
                }
            }
            boolean hasText = text != null && text.trim().length() > 0;
            if (imgs.isEmpty() && !hasText) {
                return "error: 要 path=\"图1,图2\" 或 text=\"文字\"（path 给目录就整目录图）";
            }
            String dst;
            if (out != null && out.trim().length() > 0) {
                dst = out.trim();
                if (!dst.toLowerCase(java.util.Locale.US).endsWith(".pdf")) {
                    dst = dst + ".pdf";
                }
            } else if (!imgs.isEmpty()) {
                File first = imgs.get(0);
                String nm = first.getName();
                int dot = nm.lastIndexOf('.');
                if (dot > 0) {
                    nm = nm.substring(0, dot);
                }
                File dir = first.getParentFile();
                dst = new File(dir == null ? new File("/sdcard") : dir, nm + "-tyxy.pdf").getAbsolutePath();
            } else {
                dst = "/sdcard/tyxy-text.pdf";
            }
            File od = new File(dst).getParentFile();
            if (od != null && !od.exists()) {
                od.mkdirs();
            }
            doc = new PdfDocument();
            int pageNo = 0;
            int fail = 0;
            for (int i = 0; i < imgs.size(); i++) {
                Bitmap bm = load(imgs.get(i));
                if (bm == null) {
                    fail++;
                    continue;
                }
                try {
                    pageNo++;
                    PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, pageNo).create();
                    PdfDocument.Page pg = doc.startPage(pi);
                    Canvas cv = pg.getCanvas();
                    cv.drawColor(Color.WHITE);
                    int uw = W - PAD * 2;
                    int uh = H - PAD * 2;
                    float sc = Math.min(uw / (float) bm.getWidth(), uh / (float) bm.getHeight());
                    int dw = Math.max(1, (int) (bm.getWidth() * sc));
                    int dh = Math.max(1, (int) (bm.getHeight() * sc));
                    Rect r = new Rect((W - dw) / 2, (H - dh) / 2, (W + dw) / 2, (H + dh) / 2);
                    cv.drawBitmap(bm, null, r, null);
                    doc.finishPage(pg);
                    if (imgs.size() > 6) {
                        Agent.status("生成 PDF " + (i + 1) + "/" + imgs.size());
                    }
                } finally {
                    bm.recycle();
                }
            }
            if (hasText) {
                TextPaint tp = new TextPaint();
                tp.setAntiAlias(true);
                tp.setColor(Color.BLACK);
                tp.setTextSize(size > 0 ? size : 12);
                int uw = W - PAD * 2;
                StaticLayout sl = StaticLayout.Builder.obtain(text, 0, text.length(), tp, uw)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(0, 1.25f)
                        .build();
                int usable = H - PAD * 2;
                int total = sl.getHeight();
                int pages = total <= 0 ? 1 : (total + usable - 1) / usable;
                for (int p = 0; p < pages; p++) {
                    pageNo++;
                    PdfDocument.PageInfo pi = new PdfDocument.PageInfo.Builder(W, H, pageNo).create();
                    PdfDocument.Page pg = doc.startPage(pi);
                    Canvas cv = pg.getCanvas();
                    cv.drawColor(Color.WHITE);
                    cv.save();
                    cv.translate(PAD, PAD - p * usable);
                    cv.clipRect(0, p * usable, uw, p * usable + usable);
                    sl.draw(cv);
                    cv.restore();
                    doc.finishPage(pg);
                }
            }
            fo = new FileOutputStream(dst);
            doc.writeTo(fo);
            fo.flush();
            File of = new File(dst);
            long sz = of.isFile() ? of.length() : 0;
            StringBuilder b = new StringBuilder();
            b.append("PDF 生成好了：").append(dst).append('\n');
            b.append("共 ").append(pageNo).append(" 页，").append(sz / 1024).append(" KB");
            if (!imgs.isEmpty()) {
                b.append("，图片 ").append(imgs.size() - fail).append(" 张");
            }
            if (fail > 0) {
                b.append("，").append(fail).append(" 张解不开被跳过");
            }
            b.append("\n想看就 <view path=\"").append(dst).append("\"/>");
            return b.toString();
        } catch (Throwable t) {
            return "error: 做 PDF 失败（" + t.getClass().getSimpleName() + "）" + t.getMessage();
        } finally {
            if (fo != null) {
                try { fo.close(); } catch (Throwable x) { }
            }
            if (doc != null) {
                try { doc.close(); } catch (Throwable x) { }
            }
        }
    }

    static boolean isImg(String n) {
        String l = n.toLowerCase(java.util.Locale.US);
        return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png") || l.endsWith(".webp") || l.endsWith(".bmp");
    }

    static Bitmap load(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int big = Math.max(o.outWidth, o.outHeight);
            int sample = 1;
            while (big / sample > 2200) {
                sample = sample * 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            o2.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
        } catch (Throwable t) {
            return null;
        }
    }
}
