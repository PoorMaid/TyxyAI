package com.tyxy.agent.core;

import com.tyxy.agent.Agent;
import com.tyxy.agent.Jitter;
import com.tyxy.agent.Rate;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

public final class LongText {

    public static final int LONG_AT = 12000;
    public static final int TXT_CHARS = 16000;
    public static final int TXT_FILES = 8;

    public static int longAtNow() {
        com.tyxy.agent.site.SiteBook.P p = Agent.siteBook();
        int m = p == null || p.max <= 0 ? LONG_AT : p.max;
        int at = (int) (m * 0.7);
        if (at < 4000) {
            at = 4000;
        }
        if (at > 40000) {
            at = 40000;
        }
        return at;
    }

    public static int txtCharsNow() {
        com.tyxy.agent.site.SiteBook.P p = Agent.siteBook();
        int m = p == null || p.max <= 0 ? TXT_CHARS : p.max;
        int c = (int) (m * 0.55);
        if (c < 6000) {
            c = 6000;
        }
        if (c > 18000) {
            c = 18000;
        }
        return c;
    }

    public static int txtFilesNow() {
        com.tyxy.agent.site.SiteBook.P p = Agent.siteBook();
        int f = p == null || p.files <= 0 ? TXT_FILES : p.files;
        if (f > TXT_FILES) {
            f = TXT_FILES;
        }
        return f < 2 ? 2 : f;
    }

    static int lastIdx(String s, String sub, int from, int to) {
        int i = s.lastIndexOf(sub, to);
        if (i < from) {
            return -1;
        }
        return i;
    }

    static int lastIdxAny(String s, String chars, int from, int to) {
        for (int i = to - 1; i >= from; i--) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }

    public static ArrayList<String> split(String s, int max) {
        ArrayList<String> out = new ArrayList<String>();
        if (s == null || s.length() == 0) {
            return out;
        }
        if (max <= 0) {
            max = TXT_CHARS;
        }
        int at = 0;
        int len = s.length();
        int guard = 0;
        while (at < len && guard++ < 400) {
            int prev = at;
            int end = Math.min(len, at + max);
            if (end < len) {
                int floor = at + max / 2;
                int cut = lastIdx(s, "\n\n", at, end);
                if (cut < floor) {
                    cut = lastIdx(s, "\n", at, end);
                }
                if (cut < floor) {
                    cut = lastIdxAny(s, "。！？；.!?;", at, end);
                }
                if (cut < floor) {
                    cut = lastIdxAny(s, "，、, ", at, end);
                }
                if (cut >= floor) {
                    end = cut + 1;
                }
            }
            out.add(s.substring(at, end));
            at = end;
            if (at < len) {
                int back = Math.max(prev + 1, at - 40);
                int nl = s.lastIndexOf('\n', at - 1);
                if (nl >= back) {
                    at = nl + 1;
                } else {
                    at = back;
                }
                if (at <= prev) {
                    at = prev + 1;
                }
            }
        }
        return out;
    }

    static ArrayList<String> write(Agent a, String text) {
        ArrayList<String> out = new ArrayList<String>();
        try {
            File d = new File(Agent.UI.getFilesDir(), "longtext");
            if (!d.exists()) {
                d.mkdirs();
            }
            File[] olds = d.listFiles();
            if (olds != null) {
                for (int i = 0; i < olds.length; i++) {
                    olds[i].delete();
                }
            }
            ArrayList<String> segs = split(text, txtCharsNow());
            int n = Math.min(segs.size(), txtFilesNow());
            String stamp = new java.text.SimpleDateFormat("MMdd-HHmm", Locale.US).format(new java.util.Date());
            for (int i = 0; i < n; i++) {
                File f = new File(d, "正文" + stamp + "-" + (i + 1) + "of" + n + ".txt");
                java.io.FileOutputStream fo = null;
                String head = "【第 " + (i + 1) + "/" + n + " 段】原文共 " + text.length()
                        + " 字，这段从第 " + (i == 0 ? 1 : 0) + "字开始，结尾与下一段有一小段重叠，衔接处不用重复读。\n\n";
                try {
                    fo = new java.io.FileOutputStream(f);
                    fo.write((head + segs.get(i)).getBytes("UTF-8"));
                } finally {
                    if (fo != null) { try { fo.close(); } catch (Throwable x) { } }
                }
                out.add(f.getAbsolutePath());
            }
        } catch (Throwable t) {
            Agent.log("写长文 txt 失败：" + t);
        }
        return out;
    }

    public static String chunked(Agent a, String text, boolean manual) {
        com.tyxy.agent.site.SiteBook.P pb = Agent.siteBook();
        int cap = pb == null || pb.max <= 0 ? TXT_CHARS : pb.max;
        int step = (int) (cap * 0.3);
        if (step < 3000) {
            step = 3000;
        }
        if (step > 8000) {
            step = 8000;
        }
        ArrayList<String> segs = split(text, step);
        int n = segs.size();
        for (int i = 0; i < n; i++) {
            if (!manual && System.currentTimeMillis() - a.manualAt < 12000L) {
                Rate.nap(8000);
            }
            String head = n > 1 ? "（第 " + (i + 1) + "/" + n + " 段，末尾与下一段有一小段重叠）" : "";
            a.sendBlock(head.length() > 0 ? head + "\n" + segs.get(i) : segs.get(i), manual);
            Jitter.sleep(700, 1400);
        }
        return "分 " + n + " 段发完";
    }

    public static String send(Agent a, String text, boolean manual) {
        String site = a.siteNow();
        com.tyxy.agent.site.SiteBook.P p0 = Agent.siteBook();
        if (p0 != null && p0.files <= 0) {
            Agent.log("这一站没有附件入口（实测无文件框），长文直接按 " + txtCharsNow() + " 字一段分片发");
            return chunked(a, text, manual);
        }
        if (a.attachOff(site)) {
            Agent.log("这个站附件连续两次没成功，之后一律走分片发送（要重试用 <page do=\"attachreset\"/>）");
            return chunked(a, text, manual);
        }
        ArrayList<String> files = write(a, text);
        if (files.size() == 0) {
            Agent.log("长文没切成文件，直接分片发");
            return chunked(a, text, manual);
        }
        int ok = 0;
        for (int i = 0; i < files.size(); i++) {
            String p = files.get(i);
            String nm = p.substring(p.lastIndexOf('/') + 1);
            String r = a.attach(p, nm, "text/plain");
            Agent.log("长文附件 " + nm + "：" + r);
            boolean good = r != null && r.startsWith("ok");
            if (!good) {
                Agent.log("第 " + (i + 1) + " 个附件没挂上，剩下的不试了");
                break;
            }
            ok++;
            Jitter.sleep(600, 1200);
        }
        a.attachMark(site, ok > 0);
        if (ok > 0) {
            String head = "（这段正文太长发不进输入框，已作为 txt 附件发上来：共 " + ok + " 个文件"
                    + (files.size() > ok ? "（原本 " + files.size() + " 个，后面的没挂上，需要我再补就说一声）" : "")
                    + "。请按 1.." + ok + " 顺序全部读完再答，不要只读第一个；相邻两段结尾有一小段重叠，衔接处不用重复引用。）";
            if (Agent.UI != null) {
                Agent.UI.chatAdd("系统", "长文 " + text.length() + " 字 → " + ok + " 个 txt 附件已挂上");
            }
            a.sendBlock(head, manual);
            return head;
        }
        Agent.log("附件全挂不上，先清页面残留再改成分片发消息");
        a.cleanNow();
        if (Agent.UI != null) {
            Agent.UI.chatAdd("系统", "这个站接不了附件，长文切成多段发，每段都标了序号");
        }
        return chunked(a, text, manual);
    }

}
