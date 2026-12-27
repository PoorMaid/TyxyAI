package com.tyxy.agent;

public class Run {

    public static final int IDLE = 0;
    public static final int THINK = 1;
    public static final int EXEC = 2;
    public static final int WAIT = 3;
    public static final int DONE = 4;
    public static final int FAIL = 5;
    public static final int STOP = 6;

    public static volatile int phase = IDLE;
    public static volatile int steps = 0;
    public static volatile int fails = 0;
    public static volatile int lastStep = 0;
    public static volatile long t0 = 0;
    public static volatile long tEnd = 0;
    public static volatile String why = "";
    public static volatile String intent = "";
    public static volatile String goal = "";

    public static void begin() {
        phase = THINK;
        steps = 0;
        fails = 0;
        lastStep = 0;
        t0 = System.currentTimeMillis();
        tEnd = 0;
        why = "";
        intent = "";
    }

    public static void beginIfIdle() {
        if (phase == IDLE || phase == DONE || phase == FAIL || phase == STOP || t0 == 0) {
            begin();
        }
    }

    public static void set(int p) {
        phase = p;
        if (p == DONE || p == FAIL || p == STOP) {
            tEnd = System.currentTimeMillis();
        }
    }

    public static void stepDone(int n, boolean ok) {
        lastStep = n;
        if (n > steps) {
            steps = n;
        }
        if (!ok) {
            fails++;
        }
        phase = THINK;
    }

    public static void end(int p, String w) {
        phase = p;
        why = w == null ? "" : w;
        tEnd = System.currentTimeMillis();
    }

    public static boolean thinking() {
        return phase == THINK;
    }

    public static boolean live() {
        return phase == THINK || phase == EXEC || phase == WAIT;
    }

    public static long costMs() {
        long a = t0;
        if (a == 0) {
            return 0;
        }
        long b = tEnd > 0 ? tEnd : System.currentTimeMillis();
        return Math.max(0, b - a);
    }

    public static String clock() {
        long ms = costMs();
        long s = ms / 1000;
        return (s / 60 < 10 ? "0" : "") + (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
    }

    public static String name() {
        if (phase == IDLE) {
            return "空闲";
        }
        if (phase == THINK) {
            return "思考中";
        }
        if (phase == EXEC) {
            return "执行中";
        }
        if (phase == WAIT) {
            return "等回执";
        }
        if (phase == DONE) {
            return "已完成";
        }
        if (phase == FAIL) {
            return "出错";
        }
        return "已停止";
    }

    public static String goalShort() {
        if (goal == null) {
            return "";
        }
        String g = goal.replace('\n', ' ').replace('\t', ' ').trim();
        if (g.length() == 0) {
            return "";
        }
        return g.length() > 24 ? g.substring(0, 24) + "…" : g;
    }

    public static String text() {
        if (phase == IDLE) {
            return "● 空闲 · 随时可以交代任务";
        }
        StringBuilder b = new StringBuilder();
        b.append(phase == DONE ? "● " : "● ").append(name());
        String gs = goalShort();
        if (gs.length() > 0) {
            b.append(" · ").append(gs);
        }
        if (intent != null && intent.length() > 0 && phase != IDLE) {
            b.append(" · ").append(intent);
        }
        if (steps > 0) {
            b.append(" · 第 ").append(lastStep > 0 ? lastStep : steps).append(" 步");
            if (fails > 0) {
                b.append(" · 失败 ").append(fails);
            }
        }
        b.append(" · ").append(clock());
        if ((phase == FAIL || phase == STOP) && why.length() > 0) {
            b.append(" · ").append(why.length() > 18 ? why.substring(0, 18) + "…" : why);
        }
        return b.toString();
    }
}
