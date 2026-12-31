package com.tyxy.agent.core;

import java.util.Arrays;
import java.util.Locale;

public final class Spend {

    public static final long SLOW_MS = 800L;
    public static final long WARN_AVG = 1200L;
    public static final int KEEP = 20;

    private static final long[] RING = new long[KEEP];
    private static int at;
    private static int n;
    private static long total;
    private static long peak;

    private Spend() {
    }

    public static long now() {
        return System.currentTimeMillis();
    }

    public static long take(long t0) {
        long d = System.currentTimeMillis() - t0;
        return d < 0 ? 0 : d;
    }

    public static synchronized void mark(long ms) {
        if (ms <= 0) {
            return;
        }
        if (n == KEEP) {
            total -= RING[at];
        }
        RING[at] = ms;
        at = (at + 1) % KEEP;
        if (n < KEEP) {
            n++;
        }
        total += ms;
        if (ms > peak) {
            peak = ms;
        }
    }

    public static String sec(long ms) {
        if (ms < 1000L) {
            return ms + " 毫秒";
        }
        return String.format(Locale.ROOT, "%.1f 秒", ms / 1000.0);
    }

    public static String note(long t0) {
        return note(t0, SLOW_MS);
    }

    public static String note(long t0, long slow) {
        long ms = take(t0);
        mark(ms);
        if (ms < slow) {
            return "";
        }
        return "（这一步用了 " + sec(ms) + "）";
    }

    public static String mark(long t0, String body) {
        return body + note(t0);
    }

    public static synchronized int samples() {
        return n;
    }

    public static synchronized long avg() {
        return n == 0 ? 0L : total / n;
    }

    public static synchronized long peak() {
        return peak;
    }

    public static synchronized long[] recent() {
        long[] out = new long[n];
        int start = n == KEEP ? at : 0;
        for (int i = 0; i < n; i++) {
            out[i] = RING[(start + i) % KEEP];
        }
        return out;
    }

    public static synchronized String text() {
        if (n == 0) {
            return "还没有交互耗时样本";
        }
        StringBuilder b = new StringBuilder();
        b.append("最近 ").append(n).append(" 次交互：平均 ").append(sec(avg()))
                .append("，最慢 ").append(sec(peak));
        long[] rs = recent();
        if (rs.length > 0) {
            b.append("\n逐次：");
            for (int i = 0; i < rs.length; i++) {
                if (i > 0) {
                    b.append(" / ");
                }
                b.append(sec(rs[i]));
            }
        }
        return b.toString();
    }

    public static synchronized String line() {
        if (n == 0) {
            return "";
        }
        return "交互耗时 平均 " + sec(avg()) + " / 最慢 " + sec(peak) + "（" + n + " 次）";
    }

    public static synchronized void clear() {
        Arrays.fill(RING, 0L);
        at = 0;
        n = 0;
        total = 0;
        peak = 0;
    }
}
