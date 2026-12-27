package com.tyxy.agent;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Memo {

    static final int MAX = 6000;
    static final int HEAD = 1200;

    static File f(Context c) {
        return new File(c.getFilesDir(), "memory.md");
    }

    public static String read(Context c) {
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
                return new String(bo.toByteArray(), "UTF-8");
            } finally {
                try { in.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
            return "";
        }
    }

    public static void write(Context c, String s) {
        try {
            if (s == null) {
                s = "";
            }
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
            Agent.log("记忆写入失败：" + t);
        }
    }

    public static void append(Context c, String s) {
        if (s == null || s.length() == 0) {
            return;
        }
        write(c, read(c) + s);
        tidy(c);
    }

    public static void tidy(Context c) {
        String s = read(c);
        if (s.length() <= 4200) {
            return;
        }
        int first = s.indexOf("### ");
        String head = first > 0 ? s.substring(0, first) : "";
        if (head.length() > 1200) {
            head = head.substring(0, 1200);
        }
        String rest = first >= 0 ? s.substring(first) : s;
        String[] blocks = rest.split("(?=### )");
        StringBuilder keep = new StringBuilder();
        for (int i = blocks.length - 1; i >= 0; i--) {
            if (keep.length() + blocks[i].length() > 2800) {
                break;
            }
            keep.insert(0, blocks[i]);
        }
        write(c, head + (head.length() > 0 ? "\n" : "") + keep.toString());
        Agent.log("长期记忆太长，已按任务块裁掉最旧的部分（手写部分保留）");
    }

    public static void clear(Context c) {
        try {
            f(c).delete();
        } catch (Throwable t) {
        }
    }

    public static String promptBlock(Context c) {
        String m = read(c).trim();
        if (m.length() > 2600) {
            m = m.substring(m.length() - 2600);
        }
        StringBuilder b = new StringBuilder();
        b.append("\n\n## LONG-TERM MEMORY (auto-loaded every session, persists across chats)\n");
        if (m.length() == 0) {
            b.append("(empty)\n");
        } else {
            b.append(m).append('\n');
        }
        b.append("Write with <memo mode=\"add\">fact</memo>, rewrite with <memo mode=\"set\">full text</memo>, read with <memo/>."
                + " Store user preferences, device facts, where you left off. Keep it short, no logs, max 6000 chars.\n");
        return b.toString();
    }

    public static void autoLog(Context c, String summary) {
        if (summary == null || summary.trim().length() == 0) {
            return;
        }
        String t = new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());
        String block = "\n### " + t + " 任务\n" + summary.trim() + "\n";
        append(c, block);
    }
}