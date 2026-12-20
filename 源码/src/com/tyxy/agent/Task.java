package com.tyxy.agent;

public class Task {

    public static final int DRAFT = 0;
    public static final int RUN = 1;
    public static final int WAIT = 2;
    public static final int DONE = 3;
    public static final int FAIL = 4;

    public static Task I;

    public String goal = "";
    public String plan = "";
    public volatile int status = DRAFT;
    public long startAt;
    public long endAt;
    public volatile int steps;
    public volatile int fails;
    public volatile int budget = 60;
    public String why = "";
    public String lastErr = "";

    public static synchronized Task get() {
        if (I == null) {
            I = new Task();
        }
        return I;
    }

    public synchronized void begin(String g, String p) {
        goal = g == null ? "" : g;
        plan = p == null ? "" : p;
        status = RUN;
        startAt = System.currentTimeMillis();
        endAt = 0;
        steps = 0;
        fails = 0;
        why = "";
        lastErr = "";
    }

    public synchronized void tick() {
        steps++;
        if (status == DRAFT) {
            status = RUN;
            startAt = System.currentTimeMillis();
        }
    }

    public synchronized void fail(String s) {
        fails++;
        lastErr = s == null ? "" : s;
    }

    public synchronized void waitUser(String s) {
        status = WAIT;
        why = s == null ? "" : s;
    }

    public synchronized void resume() {
        if (status == WAIT) {
            status = RUN;
        }
    }

    public synchronized void finish(boolean ok, String s) {
        status = ok ? DONE : FAIL;
        why = s == null ? "" : s;
        endAt = System.currentTimeMillis();
    }

    public synchronized int pct() {
        if (budget <= 0) {
            return 0;
        }
        int p = steps * 100 / budget;
        return p > 100 ? 100 : p;
    }

    public synchronized String phase() {
        if (status == DRAFT) {
            return "还没开始";
        }
        if (status == RUN) {
            return "在做";
        }
        if (status == WAIT) {
            return "等你回话";
        }
        if (status == DONE) {
            return "做完了";
        }
        return "没做成";
    }

    public synchronized String text() {
        StringBuilder b = new StringBuilder();
        b.append("任务：").append(goal.length() == 0 ? "（没记下来）" : goal).append('\n');
        b.append("状态：").append(phase()).append("，第 ").append(steps).append(" 步 / 预算 ").append(budget)
                .append(" 步（").append(pct()).append("%），失败 ").append(fails).append(" 次\n");
        if (startAt > 0) {
            long end = endAt > 0 ? endAt : System.currentTimeMillis();
            b.append("耗时：").append((end - startAt) / 1000).append(" 秒\n");
        }
        if (plan.length() > 0) {
            b.append("计划：\n").append(plan).append('\n');
        }
        if (lastErr.length() > 0) {
            b.append("最近一次失败：").append(lastErr).append('\n');
        }
        if (why.length() > 0) {
            b.append("说明：").append(why).append('\n');
        }
        return b.toString().trim();
    }
}
