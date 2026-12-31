package com.tyxy.agent.core;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Tick {

    static final class R {
        String key = "";
        long ms = 500L;
        long at = 0L;
        long runs = 0L;
        boolean dead;
        long fails;
        Runnable body;
        Runnable tick;
    }

    static final Handler H = new Handler(Looper.getMainLooper());
    static final Map<String, R> LIVE = new LinkedHashMap<String, R>();
    static volatile boolean paused;

    public static synchronized boolean loop(String key, long ms, Runnable body) {
        if (key == null || key.length() == 0 || body == null) {
            return false;
        }
        R old = LIVE.get(key);
        if (old != null && !old.dead) {
            return false;
        }
        final R r = new R();
        r.key = key;
        r.ms = ms <= 0L ? 500L : ms;
        r.at = System.currentTimeMillis();
        r.body = body;
        r.tick = new Runnable() {
            public void run() {
                boolean go;
                synchronized (Tick.class) {
                    if (r.dead) {
                        return;
                    }
                    r.runs++;
                    r.at = System.currentTimeMillis();
                    go = !paused;
                }
                if (go) {
                    try {
                        r.body.run();
                    } catch (Throwable t) {
                        synchronized (Tick.class) {
                            r.fails++;
                        }
                        Fails.add("tick:" + r.key, t);
                    }
                }
                synchronized (Tick.class) {
                    if (r.dead) {
                        return;
                    }
                }
                try {
                    H.postDelayed(r.tick, r.ms);
                } catch (Throwable t) {
                }
            }
        };
        LIVE.put(key, r);
        try {
            H.postDelayed(r.tick, r.ms);
            return true;
        } catch (Throwable t) {
            LIVE.remove(key);
            return false;
        }
    }

    public static synchronized boolean once(final String key, long ms, final Runnable body) {
        if (key == null || key.length() == 0 || body == null) {
            return false;
        }
        R old = LIVE.get(key);
        if (old != null && !old.dead) {
            return false;
        }
        final R r = new R();
        r.key = key;
        r.ms = ms <= 0L ? 200L : ms;
        r.at = System.currentTimeMillis();
        r.body = body;
        r.tick = new Runnable() {
            public void run() {
                synchronized (Tick.class) {
                    if (r.dead) {
                        return;
                    }
                    r.runs++;
                    LIVE.remove(key);
                }
                try {
                    body.run();
                } catch (Throwable t) {
                    Fails.add("tick:" + key, t);
                }
            }
        };
        LIVE.put(key, r);
        try {
            H.postDelayed(r.tick, r.ms);
            return true;
        } catch (Throwable t) {
            LIVE.remove(key);
            return false;
        }
    }

    public static synchronized void every(String key, long ms) {
        R r = LIVE.get(key);
        if (r != null && ms > 0L) {
            r.ms = ms;
        }
    }

    public static synchronized boolean renew(String key, long ms, Runnable body) {
        if (key == null || key.length() == 0 || body == null) {
            return false;
        }
        R old = LIVE.remove(key);
        if (old != null) {
            old.dead = true;
            try {
                H.removeCallbacks(old.tick);
            } catch (Throwable t) {
            }
        }
        return loop(key, ms, body);
    }

    public static synchronized boolean alive(String key) {
        R r = LIVE.get(key);
        return r != null && !r.dead;
    }

    public static synchronized void cancel(String key) {
        R r = LIVE.remove(key);
        if (r == null) {
            return;
        }
        r.dead = true;
        try {
            H.removeCallbacks(r.tick);
        } catch (Throwable t) {
        }
    }

    public static synchronized void cancelAll() {
        ArrayList<R> all = new ArrayList<R>(LIVE.values());
        LIVE.clear();
        for (int i = 0; i < all.size(); i++) {
            R r = all.get(i);
            r.dead = true;
            try {
                H.removeCallbacks(r.tick);
            } catch (Throwable t) {
            }
        }
    }

    public static void pauseAll() {
        paused = true;
    }

    public static void resumeAll() {
        paused = false;
    }

    public static boolean paused() {
        return paused;
    }

    public static synchronized int count() {
        return LIVE.size();
    }

    public static synchronized String text() {
        long now = System.currentTimeMillis();
        StringBuilder b = new StringBuilder();
        b.append("界面定时器 ").append(LIVE.size()).append(" 个");
        if (paused) {
            b.append("（已挂起）");
        }
        int shown = 0;
        for (Map.Entry<String, R> en : LIVE.entrySet()) {
            if (shown >= 20) {
                break;
            }
            shown++;
            R r = en.getValue();
            b.append("\n· ").append(r.key).append("　每 ").append(r.ms).append("ms　跑了 ").append(r.runs)
                    .append(" 次　上次 ").append((now - r.at) / 1000L).append(" 秒前");
            if (r.fails > 0L) {
                b.append("　抛过 ").append(r.fails).append(" 次异常");
            }
        }
        if (LIVE.size() > shown) {
            b.append("\n…还有 ").append(LIVE.size() - shown).append(" 个没列出");
        }
        return b.toString();
    }
}
