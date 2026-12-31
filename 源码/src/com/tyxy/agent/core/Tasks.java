package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Tasks {

    public interface Sink {
        void log(String s);
    }

    static Sink sink;

    public static void setSink(Sink s) {
        sink = s;
    }

    static void say(String s) {
        try {
            if (sink != null) {
                sink.log(s);
            }
        } catch (Throwable t) {
        }
        try {
            android.util.Log.e("tyxy-task", s);
        } catch (Throwable t) {
        }
    }

    static final class Flag {
        volatile boolean stop;

        void halt() {
            synchronized (this) {
                stop = true;
                try {
                    notifyAll();
                } catch (Throwable t) {
                }
            }
        }

        boolean await(long ms) {
            long end = System.currentTimeMillis() + (ms <= 0L ? 0L : ms);
            synchronized (this) {
                while (!stop) {
                    long left = end - System.currentTimeMillis();
                    if (left <= 0L) {
                        return true;
                    }
                    try {
                        wait(left);
                    } catch (Throwable t) {
                        return !stop;
                    }
                }
                return false;
            }
        }
    }

    static final class Job {
        final Thread thread;
        final Flag flag;

        Job(Thread t, Flag f) {
            thread = t;
            flag = f;
        }
    }

    static final Map<String, Job> LIVE = new HashMap<String, Job>();
    static final List<String> NAMES = new ArrayList<String>();
    static final int MAX_NAMES = 32;

    static void note(String name) {
        synchronized (Tasks.class) {
            if (!NAMES.contains(name)) {
                NAMES.add(name);
            }
            while (NAMES.size() > MAX_NAMES) {
                NAMES.remove(0);
            }
        }
    }

    public static int alive() {
        int n = 0;
        synchronized (Tasks.class) {
            for (Job j : LIVE.values()) {
                if (j != null && j.thread != null && j.thread.isAlive()) {
                    n++;
                }
            }
        }
        return n;
    }

    public static int namesSize() {
        synchronized (Tasks.class) {
            return NAMES.size();
        }
    }

    public static int namesMax() {
        return MAX_NAMES;
    }

    public static boolean busy(String name) {
        synchronized (Tasks.class) {
            Job j = LIVE.get(name);
            return j != null && j.thread.isAlive();
        }
    }

    public static void stop(String name) {
        Job j;
        synchronized (Tasks.class) {
            j = LIVE.get(name);
        }
        if (j != null) {
            j.flag.halt();
        }
    }

    public static void stopAll() {
        Job[] js;
        synchronized (Tasks.class) {
            js = new Job[LIVE.size()];
            int i = 0;
            for (Job j : LIVE.values()) {
                js[i++] = j;
            }
        }
        for (int i = 0; i < js.length; i++) {
            if (js[i] != null) {
                js[i].flag.halt();
            }
        }
    }

    static Job jobOf(String name) {
        synchronized (Tasks.class) {
            return LIVE.get(name);
        }
    }

    static void retire(String name) {
        Job old = jobOf(name);
        if (old == null) {
            return;
        }
        old.flag.halt();
        try {
            old.thread.join(80L);
        } catch (Throwable t) {
        }
    }

    static Thread spawn(final String name, final Flag flag, final Runnable body) {
        note(name);
        retire(name);
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    body.run();
                } catch (Throwable e) {
                    Fails.add("task:" + name, e);
                    say("后台任务 " + name + " 出错：" + e);
                } finally {
                    Job cur = jobOf(name);
                    if (cur != null && cur.thread == Thread.currentThread()) {
                        synchronized (Tasks.class) {
                            LIVE.remove(name);
                        }
                    }
                }
            }
        }, "tyxy-" + name);
        t.setDaemon(true);
        synchronized (Tasks.class) {
            LIVE.put(name, new Job(t, flag));
        }
        try {
            t.start();
        } catch (Throwable e) {
            say("后台任务 " + name + " 起不来：" + e);
            synchronized (Tasks.class) {
                LIVE.remove(name);
            }
        }
        return t;
    }

    public static Thread run(String name, Runnable body) {
        Job j = jobOf(name);
        if (j != null && j.thread.isAlive()) {
            return j.thread;
        }
        return spawn(name, new Flag(), body);
    }

    public static Thread restart(String name, Runnable body) {
        return spawn(name, new Flag(), body);
    }

    public static Thread later(final String name, final long ms, final Runnable body) {
        final Flag f = new Flag();
        return spawn(name, f, new Runnable() {
            public void run() {
                if (!f.await(ms)) {
                    return;
                }
                body.run();
            }
        });
    }

    public static Thread every(final String name, final long ms, final Runnable body) {
        final Flag f = new Flag();
        return spawn(name, f, new Runnable() {
            public void run() {
                while (!f.stop) {
                    if (!f.await(ms)) {
                        return;
                    }
                    try {
                        body.run();
                    } catch (Throwable e) {
                        Fails.add("task:" + name, e);
                    }
                }
            }
        });
    }

    public static String memory() {
        try {
            Runtime r = Runtime.getRuntime();
            long max = r.maxMemory();
            long total = r.totalMemory();
            long free = r.freeMemory();
            long used = total - free;
            long avail = max - used;
            return "堆已用 " + mb(used) + " / 上限 " + mb(max) + "（还能用 " + mb(avail) + "，占 "
                    + (max > 0 ? (used * 100L / max) : 0) + "%）";
        } catch (Throwable t) {
            return "读不到内存";
        }
    }

    static String mb(long b) {
        if (b < 0) {
            b = 0;
        }
        long k = b / 1024L;
        if (k < 1024L) {
            return k + "KB";
        }
        long whole = b / (1024L * 1024L);
        long rest = (b % (1024L * 1024L)) * 10L / (1024L * 1024L);
        return whole + "." + rest + "MB";
    }

    public static String snapshot() {
        StringBuilder b = new StringBuilder();
        synchronized (Tasks.class) {
            int alive = 0;
            StringBuilder live = new StringBuilder();
            for (int i = 0; i < NAMES.size(); i++) {
                String n = NAMES.get(i);
                Job jb = LIVE.get(n);
                if (jb != null && jb.thread.isAlive()) {
                    alive++;
                    if (live.length() > 0) {
                        live.append("、");
                    }
                    live.append(n).append("(").append(jb.thread.getName()).append(")");
                }
            }
            b.append("在跑的任务：").append(alive == 0 ? "没有" : live.toString()).append("\n");
            b.append("登记过的任务名：").append(NAMES.size()).append(" 个\n");
        }
        b.append("JVM 线程数：").append(Thread.activeCount()).append("\n");
        if (Fails.count() > 0) {
            b.append(Fails.brief()).append("\n");
        }
        b.append(Tasks.memory());
        return b.toString();
    }

    public static String threads() {
        StringBuilder b = new StringBuilder();
        try {
            ThreadGroup g = Thread.currentThread().getThreadGroup();
            int n = g != null ? g.activeCount() : -1;
            b.append("线程组活着：").append(n).append(" 个\n");
            Thread[] ts = new Thread[n > 0 ? n + 8 : 32];
            int got = g != null ? g.enumerate(ts, true) : 0;
            StringBuilder list = new StringBuilder();
            int shown = 0;
            for (int i = 0; i < got; i++) {
                if (ts[i] == null) {
                    continue;
                }
                String nm = ts[i].getName();
                if (nm == null) {
                    nm = "?";
                }
                if (shown < 40) {
                    if (list.length() > 0) {
                        list.append("\n");
                    }
                    list.append("  ").append(nm).append(ts[i].isDaemon() ? "（守护）" : "");
                    shown++;
                }
            }
            b.append(list).append("\n");
            if (got > shown) {
                b.append("  …还有 ").append(got - shown).append(" 个\n");
            }
        } catch (Throwable t) {
            b.append("读线程列表失败：").append(t).append("\n");
        }
        b.append(Tasks.memory());
        return b.toString();
    }
}
