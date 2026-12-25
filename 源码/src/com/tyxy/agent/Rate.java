package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Rate {

    public static final int FAST = 0;
    public static final int BALANCE = 1;
    public static final int SAFE = 2;

    static volatile boolean stopFlag;
    static volatile String note = "";
    static Context ctx;
    static long lastSendAt;
    static long blockedUntil;
    static int penalty;

    public static void bind(Context c) {
        if (c != null) {
            ctx = c.getApplicationContext();
        }
    }

    static SharedPreferences sp() {
        return ctx.getSharedPreferences("rate", Context.MODE_PRIVATE);
    }

    public static int mode() {
        return sp().getInt("mode", BALANCE);
    }

    public static void setMode(int m) {
        sp().edit().putInt("mode", m).apply();
    }

    public static void abort() {
        stopFlag = true;
    }

    public static void resume() {
        stopFlag = false;
    }

    static long gl(long fast, long balance, long safe) {
        int m = mode();
        return m == FAST ? fast : (m == SAFE ? safe : balance);
    }

    static int g(int fast, int balance, int safe) {
        int m = mode();
        return m == FAST ? fast : (m == SAFE ? safe : balance);
    }

    static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    static int dayCount() {
        if (!today().equals(sp().getString("day", ""))) {
            return 0;
        }
        return sp().getInt("dayCount", 0);
    }

    static void bumpDay() {
        String t = today();
        int n = dayCount() + 1;
        sp().edit().putString("day", t).putInt("dayCount", n).apply();
    }

    static long[] hours() {
        String s = sp().getString("hour", "");
        if (s.length() == 0) {
            return new long[0];
        }
        String[] a = s.split(",");
        long now = System.currentTimeMillis();
        int n = 0;
        long[] tmp = new long[a.length];
        for (int i = 0; i < a.length; i++) {
            try {
                long v = Long.parseLong(a[i].trim());
                if (now - v < 3600000L) {
                    tmp[n++] = v;
                }
            } catch (Throwable t) {
            }
        }
        long[] out = new long[n];
        System.arraycopy(tmp, 0, out, 0, n);
        return out;
    }

    public static int hourCount() {
        return hours().length;
    }

    static void pushHour() {
        long[] old = hours();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < old.length; i++) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(old[i]);
        }
        if (sb.length() > 0) {
            sb.append(',');
        }
        sb.append(System.currentTimeMillis());
        sp().edit().putString("hour", sb.toString()).apply();
    }

    public static int dayMax() {
        return g(3000, 1200, 400);
    }

    public static int hourMax() {
        return g(400, 150, 70);
    }

    public static volatile String limitKind = "";

    static volatile boolean slotTold;
    static volatile boolean slotWaiting;

    static long waitForSlot(long maxWait) {
        long t0 = System.currentTimeMillis();
        slotWaiting = true;
        try {
            while (hourCount() >= hourMax()) {
                if (stopFlag) {
                    return -1;
                }
                if (skippedNow) {
                    skippedNow = false;
                    Agent.log("你点了立即发送：这次不看小时上限，直接发");
                    return -2;
                }
                long[] h = hours();
                long oldest = h.length > 0 ? h[0] : System.currentTimeMillis();
                long wait = oldest + 3600000L - System.currentTimeMillis() + 1500L;
                if (wait < 1500L) {
                    wait = 1500L;
                }
                if (System.currentTimeMillis() - t0 + wait > maxWait) {
                    return System.currentTimeMillis() - t0;
                }
                Agent.log("节奏：本小时到 " + hourMax() + " 条上限，要等 " + (wait / 1000)
                        + " 秒让最早那条过期（自动续，不是出错）");
                if (!slotTold) {
                    slotTold = true;
                    if (Agent.UI != null) {
                        Agent.UI.runOnUiThread(new Runnable() {
                            public void run() {
                                Agent.UI.chatAdd("系统", "这一小时已经发了 " + hourCount() + " 条，到上限 "
                                        + hourMax() + " 了。这不是出错：我会等到最早那条过期再自己接着发，你不用点。"
                                        + "想立刻发就点「立即发」，或把节奏改成「极速」（上限更高）。");
                            }
                        });
                    }
                }
                Agent.status("等发送窗口 " + (wait / 1000) + " 秒（不是卡住）");
                nap(wait);
                Agent.status("代理运行中");
            }
            if (slotTold) {
                slotTold = false;
                if (Agent.UI != null) {
                    Agent.UI.runOnUiThread(new Runnable() {
                        public void run() {
                            Agent.UI.chatAdd("系统", "窗口腾出来了，接着发。");
                        }
                    });
                }
            }
            return 0;
        } finally {
            slotWaiting = false;
        }
    }

    static boolean quietHour() {
        int h = Integer.parseInt(new SimpleDateFormat("HH", Locale.US).format(new Date()));
        return h >= 1 && h < 7;
    }

    static volatile boolean skipFlag;
    static volatile boolean skippedNow;

    public static void skip() {
        skipFlag = true;
    }

    public static boolean skipped() {
        return skippedNow || skipFlag;
    }

    public static void clearSkip() {
        skipFlag = false;
        skippedNow = false;
    }

    public static void nap(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (stopFlag) {
                return;
            }
            if (skipFlag) {
                skipFlag = false;
                skippedNow = true;
                return;
            }
            long left = end - System.currentTimeMillis();
            try {
                Thread.sleep(left > 200 ? 200 : (left > 0 ? left : 1));
            } catch (Throwable t) {
                return;
            }
        }
    }

    public static void penalty() {
        penalty = penalty >= 5 ? 5 : penalty + 1;
        long base = gl(30000L, 120000L, 300000L);
        long wait = base * penalty;
        if (wait > 900000L) {
            wait = 900000L;
        }
        blockedUntil = System.currentTimeMillis() + wait;
        Agent.log("节奏：触发退避，暂停 " + (wait / 1000) + " 秒（第 " + penalty + " 级）");
    }

    public static void reward() {
        penalty = 0;
    }

    public static boolean watch(String reply) {
        if (reply == null) {
            return false;
        }
        String s = reply;
        if (s.contains("请求过于频繁") || s.contains("稍后再试") || s.contains("访问频繁") || s.contains("服务繁忙") || s.contains("too many requests")) {
            penalty();
            return true;
        }
        return false;
    }

    public static String gateSend() {
        return gateSend(false);
    }

    public static volatile boolean skipAll = false;

    public static String gateSend(boolean manual) {
        limitKind = "";
        if (skipAll) {
            return "";
        }
        long now = System.currentTimeMillis();
        if (manual) {
            if (stopFlag) {
                return "已停止";
            }
            if (dayCount() >= dayMax() + 50) {
                limitKind = "day";
                return "今天已达硬上限 " + (dayMax() + 50) + " 条，明天再发";
            }
            long w = lastSendAt > 0 ? System.currentTimeMillis() - lastSendAt : 9999L;
            if (w < 900L) {
                nap(900L - w);
            }
            return "";
        }
        if (stopFlag) {
            return "已停止";
        }
        if (blockedUntil > now) {
            limitKind = "cool";
            long w = blockedUntil - now;
            Agent.log("节奏：冷却中，等 " + (w / 1000 + 1) + " 秒，不是出错");
            nap(w + 500L);
            if (stopFlag) {
                return "已停止";
            }
        }
        if (quietHour()) {
            limitKind = "night";
            return "现在是 1:00-7:00，夜间不发（防异常作息）。想继续把节奏设成「极速」，或点「立即发」手动来";
        }
        if (dayCount() >= dayMax()) {
            limitKind = "day";
            return "今天已发 " + dayCount() + " 条，到日上限 " + dayMax() + "，明天再来（不是发送坏了）";
        }
        if (hourCount() >= hourMax()) {
            long waited = waitForSlot(180000L);
            if (waited == -1) {
                return "已停止";
            }
            if (waited == -2) {
                return "";
            }
            if (hourCount() >= hourMax()) {
                limitKind = "hour";
                return "本小时排满了，已经自动等过 " + (waited / 1000) + " 秒还没空位，先停在这（不是发送坏了）";
            }
        }
        long gap = 0;
        if (lastSendAt > 0) {
            gap = Jitter.between(gl(1500L, 6000L, 15000L), gl(4000L, 18000L, 45000L));
        }
        int pct = g(0, 6, 12);
        if (pct > 0 && Math.random() * 100 < pct) {
            long pause = Jitter.between(gl(15000L, 30000L, 60000L), gl(30000L, 60000L, 120000L));
            gap += pause;
            Agent.log("节奏：停一下 " + (pause / 1000) + " 秒（模拟走开，点「立即发」可以跳过）");
        }
        if (gap > 0) {
            note = "等 " + (gap / 1000) + " 秒";
            Agent.status("等节奏 " + (gap / 1000) + " 秒");
            nap(gap);
            note = "";
            Agent.status("代理运行中");
        }
        return "";
    }

    public static boolean pausing() {
        return note.length() > 0 || blockedUntil > System.currentTimeMillis() || slotWaiting;
    }

    static volatile boolean warnedLeft;

    public static void markSend() {
        lastSendAt = System.currentTimeMillis();
        bumpDay();
        pushHour();
        int left = hourMax() - hourCount();
        if (left <= 10 && left > 0 && !warnedLeft) {
            warnedLeft = true;
            final int fl = left;
            if (Agent.UI != null) {
                Agent.UI.runOnUiThread(new Runnable() {
                    public void run() {
                        Agent.UI.chatAdd("系统", "提醒：本小时还能发 " + fl + " 条。任务还长的话，"
                                + "点「⋯」→「节奏」改成「极速」（上限 400）会宽松很多；" + fl
                                + " 条用完了我会自己等窗口滚动，不会把任务判成失败。");
                    }
                });
            }
        }
        if (left > 20) {
            warnedLeft = false;
        }
    }

    public static void stepGate() {
        int a = g(200, 900, 1800);
        int b = g(600, 2600, 4500);
        nap(Jitter.between(a, b));
    }

    public static String status() {
        int m = mode();
        String name = m == FAST ? "极速" : (m == SAFE ? "保守" : "均衡");
        StringBuilder sb = new StringBuilder();
        sb.append("节奏：").append(name);
        sb.append("（间隔 ").append(g(2, 6, 15)).append('-').append(g(4, 18, 45)).append(" 秒）");
        sb.append("\n今日 ").append(dayCount()).append('/').append(dayMax());
        sb.append("，本小时 ").append(hourCount()).append('/').append(hourMax()).append("（滑动一小时）");
        if (slotWaiting) {
            sb.append("\n正在等窗口滚动，不是卡住");
        }
        if (blockedUntil > System.currentTimeMillis()) {
            sb.append("\n冷却中：还要 ").append((blockedUntil - System.currentTimeMillis()) / 1000 + 1).append(" 秒");
        }
        if (penalty > 0) {
            sb.append("，退避等级 ").append(penalty);
        }
        if (quietHour()) {
            sb.append("\n当前处于夜间静默（1:00-7:00）");
        }
        return sb.toString();
    }

    public static void reset() {
        sp().edit().putString("day", today()).putInt("dayCount", 0).putString("hour", "").apply();
        blockedUntil = 0;
        penalty = 0;
    }
}