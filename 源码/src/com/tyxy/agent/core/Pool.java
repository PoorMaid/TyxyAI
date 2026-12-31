package com.tyxy.agent.core;

import android.os.Handler;
import android.os.Looper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class Pool {

    static final class T {
        String name = "";
        long at = 0L;
        String task = "";
    }

    static final Map<Long, T> LIVE = new ConcurrentHashMap<Long, T>();
    static final AtomicInteger SEQ = new AtomicInteger();
    static volatile int peak = 0;

    private static java.util.concurrent.ThreadFactory factory(final String prefix) {
        return new java.util.concurrent.ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, prefix + SEQ.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        };
    }

    private static final ThreadPoolExecutor BG = new ThreadPoolExecutor(
            4, 8, 30L, TimeUnit.SECONDS,
            new LinkedBlockingQueue<Runnable>(128),
            factory("tyxy-bg-"),
            new Spill());

    private static final ExecutorService SERIAL = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            new LinkedBlockingQueue<Runnable>(64),
            factory("tyxy-serial-"),
            new Spill());

    static final AtomicInteger REJECT = new AtomicInteger();
    static volatile String rejectLast = "";
    static final AtomicInteger FAIL = new AtomicInteger();

    static final class Spill implements java.util.concurrent.RejectedExecutionHandler {
        public void rejectedExecution(Runnable r, ThreadPoolExecutor p) {
            REJECT.incrementAndGet();
            rejectLast = brief(r);
            try {
                Thread t = new Thread(r, "tyxy-spill-" + SEQ.incrementAndGet());
                t.setDaemon(true);
                t.start();
            } catch (Throwable x) {
            }
        }
    }

    public static int rejects() {
        return REJECT.get();
    }

    public static String rejectLast() {
        return rejectLast;
    }

    private static final Handler UI = new Handler(Looper.getMainLooper());

    public static Thread bg(Runnable body) {
        return bg(body, null);
    }

    public static Thread bg(final Runnable body, final String name) {
        final String nm = (name == null || name.trim().length() == 0)
                ? ("pool-" + SEQ.incrementAndGet())
                : name.trim();
        final Thread[] holder = new Thread[1];
        BG.execute(track(body, nm, holder));
        return holder[0];
    }

    public static void serial(Runnable body) {
        serial(body, null);
    }

    public static void serial(final Runnable body, final String name) {
        final String nm = (name == null || name.trim().length() == 0)
                ? ("serial-" + SEQ.incrementAndGet())
                : name.trim();
        SERIAL.execute(track(body, nm, null));
    }

    static Runnable track(final Runnable body, final String nm, final Thread[] holder) {
        final String task = brief(body);
        return new Runnable() {
            public void run() {
                Thread cur = Thread.currentThread();
                if (holder != null) {
                    holder[0] = cur;
                }
                T e = new T();
                e.name = nm;
                e.at = System.currentTimeMillis();
                e.task = task;
                long id = cur.getId();
                LIVE.put(Long.valueOf(id), e);
                int n = LIVE.size();
                if (n > peak) {
                    peak = n;
                }
                try {
                    if (body != null) {
                        body.run();
                    }
                } catch (Throwable t) {
                    FAIL.incrementAndGet();
                    Fails.add("pool:" + nm, t);
                } finally {
                    LIVE.remove(Long.valueOf(id));
                }
            }
        };
    }

    public static Thread raw(final String name, final Runnable body) {
        return raw(name, body, 0);
    }

    public static Thread raw(final String name, final Runnable body, int priority) {
        final String nm = (name == null || name.trim().length() == 0)
                ? ("raw-" + SEQ.incrementAndGet())
                : name.trim();
        final Thread t = new Thread(track(body, nm, null), "tyxy-" + nm);
        t.setDaemon(true);
        if (priority >= Thread.MIN_PRIORITY && priority <= Thread.MAX_PRIORITY) {
            try {
                t.setPriority(priority);
            } catch (Throwable x) {
            }
        }
        try {
            t.start();
        } catch (Throwable x) {
            FAIL.incrementAndGet();
            Fails.addText("pool:" + nm, "起不了线程 " + x.getClass().getSimpleName());
        }
        return t;
    }

    public static int fails() {
        return FAIL.get();
    }

    public static String failLast() {
        return Fails.count("pool") == 0 ? "" : Fails.last();
    }

    public static void ui(final Runnable body) {
        UI.post(new Runnable() {
            public void run() {
                try {
                    if (body != null) {
                        body.run();
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    static String brief(Object o) {
        if (o == null) {
            return "";
        }
        String s = o.getClass().getName();
        int i = s.lastIndexOf('.');
        if (i >= 0) {
            s = s.substring(i + 1);
        }
        return s;
    }

    public static int count() {
        return LIVE.size();
    }

    public static int peak() {
        return peak;
    }

    public static String slow(int sec) {
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Long, T> en : LIVE.entrySet()) {
            T e = en.getValue();
            long d = (now - e.at) / 1000L;
            if (d < sec) {
                continue;
            }
            if (b.length() > 0) {
                b.append('\n');
            }
            b.append(e.name).append(" · 跑了 ").append(d).append(" 秒 · ").append(e.task);
        }
        return b.toString();
    }

    public static String text() {
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder();
        b.append("后台线程 ").append(LIVE.size()).append(" 个（峰值 ").append(peak).append("）");
        if (REJECT.get() > 0) {
            b.append("\n池满兜底 ").append(REJECT.get()).append(" 次（最近 ").append(rejectLast).append("）");
        }
        if (FAIL.get() > 0) {
            b.append("\n任务异常 ").append(FAIL.get()).append(" 次（最近 ").append(Fails.last()).append("）");
        }
        int shown = 0;
        for (Map.Entry<Long, T> en : LIVE.entrySet()) {
            if (shown >= 20) {
                break;
            }
            T e = en.getValue();
            b.append("\n· ").append(e.name).append("　").append((now - e.at) / 1000L).append("s　").append(e.task);
            shown++;
        }
        if (LIVE.size() > shown) {
            b.append("\n…还有 ").append(LIVE.size() - shown).append(" 个没列出");
        }
        return b.toString();
    }

    public static void stopAll() {
        for (Map.Entry<Long, T> en : LIVE.entrySet()) {
            Thread t = find(en.getKey().longValue());
            if (t != null) {
                try {
                    t.interrupt();
                } catch (Throwable x) {
                }
            }
        }
    }

    static Thread find(long id) {
        try {
            for (Thread t : Thread.getAllStackTraces().keySet()) {
                if (t.getId() == id) {
                    return t;
                }
            }
        } catch (Throwable x) {
        }
        return null;
    }
}
