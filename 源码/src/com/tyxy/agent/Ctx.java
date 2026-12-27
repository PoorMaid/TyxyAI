package com.tyxy.agent;

public class Ctx {

    public static final int MIN_BUDGET = 4000;
    public static final int MAX_BUDGET = 200000;
    public static int budget = 24000;
    static final int SHORT_LEN = 1400;
    static final int HEAD_LEN = 1200;
    public static volatile int used;
    public static volatile int calls;
    public static volatile int cut;

    public static synchronized void reset() {
        used = 0;
        calls = 0;
        cut = 0;
    }

    static int tail(String s) {
        int i = s.lastIndexOf("</result>");
        return i < 0 ? -1 : i;
    }

    public static synchronized String fit(String res) {
        if (res == null) {
            return "";
        }
        calls++;
        used += res.length();
        if (res.length() <= SHORT_LEN) {
            return res;
        }
        if (used <= budget) {
            return res;
        }
        cut++;
        String note = "\n…（本轮回填已经 " + used + " 字，超过预算 " + budget
                + "。要细节用 <grep>/<fileread part=\"tail\"/> 精确取，别再整段读；这一段只给你前 " + HEAD_LEN + " 字）\n";
        int t = tail(res);
        if (t < 0) {
            return res.substring(0, HEAD_LEN) + note;
        }
        return res.substring(0, HEAD_LEN) + note + res.substring(t);
    }

    public static synchronized String text() {
        return "上下文预算：本轮已回填 " + used + " / " + budget + " 字，调用 " + calls + " 次，因超额截断 " + cut + " 次。"
                + (used > budget * 3 / 4 ? " 快到上限了，尽量用精确查询（<grep>、<fileread part>、<ls path>），别整段读文件。" : "");
    }
}
