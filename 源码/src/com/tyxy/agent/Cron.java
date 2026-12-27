package com.tyxy.agent;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;

public class Cron {

    static final java.util.concurrent.atomic.AtomicInteger SEQ = new java.util.concurrent.atomic.AtomicInteger(1);

    public static class Item {
        public long id;
        public int code;
        public int hour;
        public int min;
        public boolean daily = true;
        public boolean enabled = true;
        public String text = "";
        public boolean notifyOnly;
        public int everyMin;
    }

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "cron");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File f(Context c) {
        return new File(dir(c), "list.tsv");
    }

    public static synchronized ArrayList<Item> load(Context c) {
        ArrayList<Item> out = new ArrayList<Item>();
        FileInputStream fi = null;
        try {
            File x = f(c);
            if (!x.exists()) {
                return out;
            }
            fi = new FileInputStream(x);
            byte[] b = new byte[(int) Math.min(x.length(), 60000)];
            int n = fi.read(b);
            String s = n <= 0 ? "" : new String(b, 0, n, "UTF-8");
            String[] lines = s.split("\n");
            for (int i = 0; i < lines.length; i++) {
                String ln = lines[i];
                if (ln.trim().length() == 0) {
                    continue;
                }
                String[] p = ln.split("\t", -1);
                if (p.length < 5) {
                    continue;
                }
                Item it = new Item();
                try {
                    it.id = Long.parseLong(p[0].trim());
                    it.hour = Integer.parseInt(p[1].trim());
                    it.min = Integer.parseInt(p[2].trim());
                } catch (Throwable t) {
                    continue;
                }
                it.daily = "1".equals(p[3].trim());
                it.enabled = "1".equals(p[4].trim());
                it.text = p.length > 5 ? p[5] : "";
                it.notifyOnly = p.length > 6 && "1".equals(p[6].trim());
                try {
                    it.everyMin = p.length > 7 ? Integer.parseInt(p[7].trim()) : 0;
                } catch (Throwable t) {
                    it.everyMin = 0;
                }
                try {
                    it.code = p.length > 8 ? Integer.parseInt(p[8].trim()) : SEQ.getAndIncrement();
                } catch (Throwable t) {
                    it.code = SEQ.getAndIncrement();
                }
                out.add(it);
            }
        } catch (Throwable t) {
        } finally {
            if (fi != null) try { fi.close(); } catch (Throwable x) { }
        }
        return out;
    }

    static synchronized void saveAll(Context c, ArrayList<Item> list) {
        try {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                Item it = list.get(i);
                b.append(it.id).append('\t').append(it.hour).append('\t').append(it.min).append('\t')
                        .append(it.daily ? "1" : "0").append('\t').append(it.enabled ? "1" : "0").append('\t')
                        .append(it.text.replace("\t", " ").replace("\n", " ")).append('\t')
                        .append(it.notifyOnly ? "1" : "0").append('\t')
                        .append(it.everyMin).append('\t')
                        .append(it.code).append('\n');
            }
            FileOutputStream fo = new FileOutputStream(f(c), false);
            try {
                fo.write(b.toString().getBytes("UTF-8"));
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
        }
    }

    public static String hhmm(int h, int m) {
        String a = h < 10 ? "0" + h : "" + h;
        String b = m < 10 ? "0" + m : "" + m;
        return a + ":" + b;
    }

    static long nextId() {
        return System.currentTimeMillis() * 1000L + SEQ.getAndIncrement() % 1000;
    }

    static Item newItem() {
        Item it = new Item();
        it.id = nextId();
        it.code = SEQ.getAndIncrement();
        return it;
    }

    public static String add(Context c, String time, boolean daily, String text) {
        return add(c, time, daily, text, false);
    }

    public static String add(Context c, String time, boolean daily, String text, boolean notifyOnly) {
        if (time == null) {
            return "error: 没给时间";
        }
        String t = time.trim().replace("：", ":");
        int p = t.indexOf(':');
        if (p <= 0) {
            return "error: 时间要写成 08:30 这种";
        }
        int h;
        int m;
        try {
            h = Integer.parseInt(t.substring(0, p).trim());
            m = Integer.parseInt(t.substring(p + 1).trim());
        } catch (Throwable e) {
            return "error: 时间解析不了：" + time;
        }
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            return "error: 时间超范围：" + time;
        }
        if (text == null || text.trim().length() == 0) {
            return "error: 没给要发的内容";
        }
        Item it = newItem();
        it.hour = h;
        it.min = m;
        it.daily = daily;
        it.enabled = true;
        it.text = text.trim();
        it.notifyOnly = notifyOnly;
        it.everyMin = 0;
        ArrayList<Item> all = load(c);
        all.add(it);
        saveAll(c, all);
        String r = arm(c, it);
        return "已加定时 " + hhmm(h, m) + (daily ? " 每天" : " 一次")
                + (notifyOnly ? " 只提醒" : "") + "：" + brief(it.text) + "（id=" + it.id + "）" + r;
    }

    public static String del(Context c, String id) {
        long want;
        try {
            want = Long.parseLong(id.trim());
        } catch (Throwable t) {
            return "error: id 不是数字";
        }
        ArrayList<Item> all = load(c);
        ArrayList<Item> keep = new ArrayList<Item>();
        boolean hit = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id == want) {
                hit = true;
                cancel(c, all.get(i));
            } else {
                keep.add(all.get(i));
            }
        }
        if (!hit) {
            return "error: 没找到 id=" + id;
        }
        saveAll(c, keep);
        return "已删定时 id=" + id;
    }

    public static String list(Context c) {
        ArrayList<Item> all = load(c);
        if (all.isEmpty()) {
            return "还没有定时任务";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            Item it = all.get(i);
            b.append("id=").append(it.id).append(' ').append(span(it))
                    .append(it.everyMin > 0 ? "" : (it.daily ? " 每天" : " 一次"))
                    .append(it.enabled ? "" : " 已停")
                    .append(it.notifyOnly ? " 只提醒" : "")
                    .append("：").append(brief(it.text)).append('\n');
        }
        return b.toString();
    }

    public static String span(Item it) {
        if (it.everyMin > 0) {
            if (it.everyMin % 60 == 0) {
                return "每 " + (it.everyMin / 60) + " 小时";
            }
            return "每 " + it.everyMin + " 分钟";
        }
        return hhmm(it.hour, it.min);
    }

    public static int everyOf(String every) {
        if (every == null) {
            return 0;
        }
        String e = every.trim().toLowerCase(java.util.Locale.US);
        if (e.length() < 2) {
            return 0;
        }
        int n = 0;
        int i = 0;
        while (i < e.length() && e.charAt(i) >= '0' && e.charAt(i) <= '9') {
            n = n * 10 + (e.charAt(i) - '0');
            i++;
        }
        if (n <= 0) {
            return 0;
        }
        String u = e.substring(i).trim();
        if (u.startsWith("min") || u.startsWith("分") || u.equals("m")) {
            n = n;
        } else if (u.startsWith("h") || u.startsWith("时") || u.startsWith("小")) {
            n = n * 60;
        } else {
            return 0;
        }
        if (n < 5) {
            n = 5;
        }
        if (n > 1440) {
            n = 1440;
        }
        return n;
    }

    public static String addEvery(Context c, int everyMin, String text, boolean notifyOnly) {
        if (everyMin < 5) {
            return "error: 间隔最少 5 分钟";
        }
        if (text == null || text.trim().length() == 0) {
            return "error: 没给要发的内容";
        }
        Item it = newItem();
        it.everyMin = everyMin;
        it.hour = -1;
        it.min = 0;
        it.daily = true;
        it.enabled = true;
        it.text = text.trim();
        it.notifyOnly = notifyOnly;
        ArrayList<Item> all = load(c);
        all.add(it);
        saveAll(c, all);
        String r = arm(c, it);
        return "已加间隔任务 " + span(it) + (notifyOnly ? " 只提醒" : "") + "：" + brief(it.text)
                + "（id=" + it.id + "）" + r;
    }

    static String brief(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace("\n", " ");
        return t.length() > 40 ? t.substring(0, 40) + "…" : t;
    }

    static int codeOf(long id) {
        int c = (int) Math.abs(id % 2147483647L);
        return c == 0 ? 1 : c;
    }

    static PendingIntent pi(Context c, Item it) {
        Intent i = new Intent(c, CronReceiver.class);
        i.setAction("tyxy.cron.fire");
        i.putExtra("id", it.id);
        i.putExtra("text", it.text);
        int flag = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flag |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(c, codeOf(it.id), i, flag);
    }

    static long nextAt(int h, int m) {
        Calendar ca = Calendar.getInstance();
        ca.set(Calendar.HOUR_OF_DAY, h);
        ca.set(Calendar.MINUTE, m);
        ca.set(Calendar.SECOND, 0);
        ca.set(Calendar.MILLISECOND, 0);
        long t = ca.getTimeInMillis();
        if (t <= System.currentTimeMillis() + 5000) {
            ca.add(Calendar.DAY_OF_MONTH, 1);
            t = ca.getTimeInMillis();
        }
        return t;
    }

    static String arm(Context c, Item it) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) {
                return "（闹钟服务不可用）";
            }
            long at = it.everyMin > 0 ? System.currentTimeMillis() + it.everyMin * 60000L : nextAt(it.hour, it.min);
            PendingIntent p = pi(c, it);
            if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            } else if (Build.VERSION.SDK_INT >= 19) {
                am.setExact(AlarmManager.RTC_WAKEUP, at, p);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, p);
            }
            Calendar ca = Calendar.getInstance();
            ca.setTimeInMillis(at);
            return "，下次 " + (ca.get(Calendar.MONTH) + 1) + "月" + ca.get(Calendar.DAY_OF_MONTH) + "日 "
                    + hhmm(ca.get(Calendar.HOUR_OF_DAY), ca.get(Calendar.MINUTE));
        } catch (Throwable t) {
            return "（排闹钟失败：可能被系统限制精确闹钟，" + t + "）";
        }
    }

    static void cancel(Context c, Item it) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.cancel(pi(c, it));
            }
        } catch (Throwable t) {
        }
    }

    public static void rearmAll(Context c) {
        ArrayList<Item> all = load(c);
        for (int i = 0; i < all.size(); i++) {
            Item it = all.get(i);
            if (it.enabled) {
                arm(c, it);
            }
        }
    }

    public static void onFired(Context c, long id) {
        ArrayList<Item> all = load(c);
        boolean changed = false;
        ArrayList<Item> keep = new ArrayList<Item>();
        for (int i = 0; i < all.size(); i++) {
            Item it = all.get(i);
            if (it.id != id) {
                keep.add(it);
                continue;
            }
            changed = true;
            if (it.daily || it.everyMin > 0) {
                keep.add(it);
                arm(c, it);
            }
        }
        if (changed) {
            saveAll(c, keep);
        }
    }

    public static Item find(Context c, long id) {
        ArrayList<Item> all = load(c);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id == id) {
                return all.get(i);
            }
        }
        return null;
    }
}