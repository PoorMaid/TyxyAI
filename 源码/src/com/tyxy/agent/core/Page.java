package com.tyxy.agent.core;

public final class Page {

    public static final int DEF = 90;
    public static final int HARD = 200;

    private Page() {
    }

    public static int cap(int max) {
        if (max <= 0) {
            return DEF;
        }
        return max > HARD ? HARD : max;
    }

    public static int start(int total, int from) {
        if (from <= 0 || from >= total) {
            return 0;
        }
        return from;
    }

    public static int[] clip(int total, int from, int max) {
        int st = start(total, from);
        int c = cap(max);
        if (total <= st) {
            return new int[] {st, st};
        }
        int en = st + c;
        if (en > total) {
            en = total;
        }
        return new int[] {st, en};
    }

    public static boolean more(int end, int total) {
        return end < total;
    }

    public static String note(int total, int from, int max) {
        int[] r = clip(total, from, max);
        if (total <= 0) {
            return "共 0 项";
        }
        String s = "共 " + total + " 项，本次 " + (r[1] - r[0]) + " 项";
        if (r[0] > 0) {
            s = s + "（从第 " + r[0] + " 个开始）";
        }
        if (more(r[1], total)) {
            s = s + "，还有 " + (total - r[1]) + " 项";
        }
        return s;
    }
}
