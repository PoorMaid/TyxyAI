package com.tyxy.agent.core;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Resume {

    static final int MAX = 2000;
    static final int HEAD = 400;

    private Resume() {
    }

    static File f(Context c) {
        return new File(c.getFilesDir(), "resume.md");
    }

    public static String read(Context c) {
        if (c == null) {
            return "";
        }
        try {
            File file = f(c);
            if (!file.exists()) {
                return "";
            }
            FileInputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int r;
                while ((r = in.read(b)) > 0) {
                    bo.write(b, 0, r);
                }
                return new String(bo.toByteArray(), "UTF-8").trim();
            } finally {
                try { in.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return "";
        }
    }

    public static void save(Context c, String goal, String plan, String stepLines, String why) {
        if (c == null) {
            return;
        }
        try {
            String g = goal == null ? "" : goal.trim();
            if (g.length() > 300) {
                g = g.substring(0, 300) + "…";
            }
            String p = plan == null ? "" : plan.trim();
            if (p.length() > 500) {
                p = p.substring(0, 500) + "…";
            }
            String sl = stepLines == null ? "" : stepLines.trim();
            String w = why == null ? "" : why.trim();
            if (w.length() > 120) {
                w = w.substring(0, 120) + "…";
            }
            String t = new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());
            StringBuilder b = new StringBuilder();
            b.append("时间：").append(t).append('\n');
            b.append("目标：").append(g.length() > 0 ? g : "（未记录）").append('\n');
            if (p.length() > 0) {
                b.append("计划：\n").append(p).append('\n');
            }
            if (sl.length() > 0) {
                b.append("已做步骤：\n").append(sl).append('\n');
            }
            if (w.length() > 0) {
                b.append("停下原因：").append(w).append('\n');
            }
            String s = b.toString();
            if (s.length() > MAX) {
                s = s.substring(0, HEAD) + "\n…（中间省略）…\n" + s.substring(s.length() - (MAX - HEAD));
            }
            FileOutputStream fo = new FileOutputStream(f(c), false);
            try {
                fo.write(s.getBytes("UTF-8"));
                fo.flush();
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
        }
    }

    public static void clear(Context c) {
        if (c == null) {
            return;
        }
        try {
            File x = f(c);
            if (x.exists()) {
                x.delete();
            }
        } catch (Throwable t) {
        }
    }

    public static String block(Context c) {
        String m = read(c);
        if (m.length() == 0) {
            return "";
        }
        return "\n\n## RESUME (last interrupted task, still kept here; continue from this point, do not restart from scratch)\n"
                + m + "\n"
                + "先对照上面的目标、计划和已做步骤接着推进；已经完成的步骤不要重做，缺什么再补什么。\n";
    }
}
