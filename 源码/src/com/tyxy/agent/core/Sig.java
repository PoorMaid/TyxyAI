package com.tyxy.agent.core;

public final class Sig {

    public static final long SEED = 5381L;

    private Sig() {
    }

    public static long step(long h, String s) {
        if (s == null) {
            return h;
        }
        String n = Find.norm(s);
        if (n.length() == 0) {
            return h;
        }
        long r = h;
        for (int i = 0; i < n.length(); i++) {
            r = r * 33L + n.charAt(i);
        }
        return r;
    }

    public static long of(String[] texts) {
        if (texts == null || texts.length == 0) {
            return 0L;
        }
        long h = SEED;
        boolean any = false;
        for (int i = 0; i < texts.length; i++) {
            long nx = step(h, texts[i]);
            if (nx != h) {
                any = true;
            }
            h = nx;
        }
        return any ? h : 0L;
    }

    public static long of(java.util.List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return 0L;
        }
        long h = SEED;
        boolean any = false;
        for (int i = 0; i < texts.size(); i++) {
            long nx = step(h, texts.get(i));
            if (nx != h) {
                any = true;
            }
            h = nx;
        }
        return any ? h : 0L;
    }

    public static boolean same(long a, long b) {
        return a != 0L && a == b;
    }

    public static String hex(long h) {
        return Long.toHexString(h);
    }

    public static String text() {
        return "界面签名：把当前能读到的文字按顺序累成一个数，滚前滚后一样就说明这一下没滚动（到底了或被挡住）";
    }
}
