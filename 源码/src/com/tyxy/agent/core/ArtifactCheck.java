package com.tyxy.agent.core;

public final class ArtifactCheck {

    public static final int MATCH = 0;
    public static final int MISMATCH = 1;
    public static final int EMPTY = 2;

    private ArtifactCheck() {
    }

    static String norm(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\r\n", "\n").replace("\r", "\n").trim();
    }

    static String headKey(String s) {
        String[] ls = s.split("\n", -1);
        String first = ls.length > 0 ? ls[0].trim() : "";
        if (first.length() <= 24) {
            return first;
        }
        return first.substring(0, 24);
    }

    static String tailKey(String s) {
        String[] ls = s.split("\n", -1);
        String last = ls.length > 0 ? ls[ls.length - 1].trim() : "";
        if (last.length() <= 24) {
            return last;
        }
        return last.substring(last.length() - 24);
    }

    public static int compare(String backBody, String expected, boolean append) {
        String exp = norm(expected);
        if (exp.length() == 0) {
            return EMPTY;
        }
        String back = norm(backBody);
        if (back.length() == 0) {
            return MISMATCH;
        }
        String t = tailKey(exp);
        boolean tailOk = t.length() == 0 || back.indexOf(t) >= 0;
        if (append) {
            return tailOk ? MATCH : MISMATCH;
        }
        String h = headKey(exp);
        boolean headOk = h.length() == 0 || back.indexOf(h) >= 0;
        return headOk && tailOk ? MATCH : MISMATCH;
    }

    public static String describe(int state, long size) {
        switch (state) {
            case MATCH:
                return "已回读：文件存在，" + size + " 字节，首尾内容核对一致";
            case MISMATCH:
                return "回读：文件存在（" + size + " 字节），首尾内容与写入不符，可能被截断，建议 <read> 核对";
            default:
                return "已回读：文件存在，" + size + " 字节";
        }
    }
}
