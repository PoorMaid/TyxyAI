package com.tyxy.agent;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Environment;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Share {

    public static String view(Context c, String path) {
        try {
            if (path == null || path.trim().length() == 0) {
                return "error: 要 path=\"文件路径\"";
            }
            File f = new File(path.trim());
            if (!f.isFile()) {
                return "error: 没有这个文件 " + f.getAbsolutePath();
            }
            String mime = FileMime.of(f.getAbsolutePath());
            Uri u = FileProv.uriOf(f.getAbsolutePath());
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(u, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (!(c instanceof Activity)) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            c.startActivity(i);
            return "已交给系统打开（" + mime + "）：" + f.getAbsolutePath();
        } catch (Throwable t) {
            return "error: 没有应用接这种文件（" + t.getClass().getSimpleName() + "），可以先 <share path=\"…\"/> 发出去";
        }
    }

    public static String share(Context c, String path, String text, String pkg, String title) {
        try {
            boolean hasFile = path != null && path.trim().length() > 0;
            boolean hasText = text != null && text.trim().length() > 0;
            if (!hasFile && !hasText) {
                return "error: 要 path=\"文件\" 或 text=\"一段字\"，或者两个都给";
            }
            Intent send = new Intent(Intent.ACTION_SEND);
            java.util.ArrayList<Uri> multi = new java.util.ArrayList<Uri>();
            if (hasFile) {
                String[] parts = path.split("[,;]");
                for (int i = 0; i < parts.length; i++) {
                    String one = parts[i].trim();
                    if (one.length() == 0) {
                        continue;
                    }
                    File f = new File(one);
                    if (!f.isFile()) {
                        return "error: 没有这个文件 " + f.getAbsolutePath();
                    }
                    multi.add(FileProv.uriOf(f.getAbsolutePath()));
                }
                if (multi.isEmpty()) {
                    return "error: path 里没有有效文件";
                }
                if (multi.size() > 1) {
                    send = new Intent(Intent.ACTION_SEND_MULTIPLE);
                    send.setType("*/*");
                    send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, multi);
                } else {
                    File f0 = new File(path.split("[,;]")[0].trim());
                    send.setType(FileMime.of(f0.getAbsolutePath()));
                    send.putExtra(Intent.EXTRA_STREAM, FileProv.uriOf(f0.getAbsolutePath()));
                }
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                send.setType("text/plain");
            }
            if (hasText) {
                send.putExtra(Intent.EXTRA_TEXT, text);
            }
            if (title != null && title.trim().length() > 0) {
                send.putExtra(Intent.EXTRA_SUBJECT, title);
            }
            if (!(c instanceof Activity)) {
                send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            if (pkg != null && pkg.trim().length() > 0) {
                send.setPackage(pkg.trim());
                c.startActivity(send);
                return "已发给 " + pkg.trim() + (hasFile ? "（带文件）" : "（纯文字）");
            }
            Intent ch = Intent.createChooser(send, "发给谁");
            if (!(c instanceof Activity)) {
                ch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            c.startActivity(ch);
            return "已弹出分享面板" + (hasFile ? "（带文件）" : "（纯文字）");
        } catch (Throwable t) {
            return "error: 分享没起来（" + t.getClass().getSimpleName() + "）" + t.getMessage();
        }
    }
}

class Rec {

    static MediaRecorder mr;
    static String cur = "";
    static long at;

    public static synchronized boolean on() {
        return mr != null;
    }

    public static synchronized String start(Context c, String out, int sec) {
        if (mr != null) {
            return "error: 正在录（" + cur + "），要停就 <rec stop=\"1\"/>";
        }
        if (!Perm.hasAudio(c)) {
            if (c instanceof Activity) {
                Perm.audio((Activity) c);
            }
            return "error: 还没给麦克风权限，我弹了授权窗，允许后再发一次 <rec sec=\"…\"/>";
        }
        File f;
        try {
            if (out != null && out.trim().length() > 0) {
                f = new File(out.trim());
                if (f.getParentFile() != null && !f.getParentFile().exists()) {
                    f.getParentFile().mkdirs();
                }
            } else {
                File dir = new File(Environment.getExternalStorageDirectory(), "Recordings");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                f = new File(dir, "rec-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".m4a");
            }
            MediaRecorder r = null;
            try {
                r = new MediaRecorder();
                r.setAudioSource(MediaRecorder.AudioSource.MIC);
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioSamplingRate(44100);
                r.setAudioEncodingBitRate(96000);
                r.setOutputFile(f.getAbsolutePath());
                r.prepare();
                r.start();
                mr = r;
                cur = f.getAbsolutePath();
                at = System.currentTimeMillis();
            } catch (Throwable t) {
                try {
                    if (r != null) {
                        r.release();
                    }
                } catch (Throwable t2) {
                }
                try {
                    if (mr != null) {
                        mr.release();
                    }
                } catch (Throwable t2) {
                }
                mr = null;
                cur = "";
                return "error: 录音没起起来（" + t.getClass().getSimpleName() + "），可能麦克风被别的应用占着";
            }
        } catch (Throwable t) {
            mr = null;
            cur = "";
            return "error: 录音准备失败：" + t.getClass().getSimpleName();
        }
        if (sec > 0) {
            final int limit = Math.min(3600, sec);
            Thread rt = new Thread(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(limit * 1000L);
                    } catch (Throwable t) {
                    }
                    String r = stop("到时自动停");
                    Agent.log("录音：" + r);
                    if (Agent.UI != null) {
                        Agent.status("录音结束 " + r);
                    }
                }
            }, "tyxy-rec-timer");
            rt.setDaemon(true);
            rt.start();
            return "开始录音，最多 " + limit + " 秒，存到 " + cur;
        }
        return "开始录音，等我 <rec stop=\"1\"/> 才停，存到 " + cur;
    }

    public static synchronized String stop(String why) {
        if (mr == null) {
            return "现在没在录";
        }
        String p = cur;
        long dur = (System.currentTimeMillis() - at) / 1000L;
        try {
            mr.stop();
        } catch (Throwable t) {
            try {
                mr.reset();
            } catch (Throwable t2) {
            }
        }
        try {
            mr.release();
        } catch (Throwable t) {
        }
        mr = null;
        cur = "";
        File f = new File(p);
        long sz = f.isFile() ? f.length() : 0;
        if (sz <= 0 && f.isFile()) {
            f.delete();
        }
        return "录了 " + dur + " 秒（" + why + "），" + (sz > 0 ? "文件 " + sz / 1024 + " KB" : "但文件是空的，可能没采到音") + "：" + p;
    }
}
