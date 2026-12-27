package com.tyxy.agent.core;

public final class ResultSum {

    public static final int SOFT = 1200;
    public static final int KEEP = 640;

    private ResultSum() {
    }

    static String meta(String res) {
        return Meta.of(res);
    }

    static boolean bad(String res) {
        return Meta.isBad(res);
    }

    static boolean ok(String res) {
        return Meta.isOk(res);
    }

    public static String compress(String res) {
        if (res == null) {
            return "";
        }
        if (res.length() <= SOFT) {
            return res;
        }
        if (bad(res)) {
            return res;
        }
        int bodyStart = res.indexOf('>') + 1;
        int bodyEnd = res.lastIndexOf("</result>");
        if (bodyEnd <= bodyStart) {
            return res;
        }
        String headTag = res.substring(0, bodyStart);
        String body = res.substring(bodyStart, bodyEnd);
        if (body.length() <= KEEP) {
            return res;
        }
        int head = KEEP * 6 / 10;
        int tail = KEEP - head;
        String headS = body.substring(0, head).trim();
        String tailS = body.substring(body.length() - tail).trim();
        StringBuilder b = new StringBuilder();
        b.append(headTag);
        b.append(headS).append("\n…（中间明细已省略，完整记录在本机步骤台账；需要细节就 <read> 对应产物或用 <grep> 精确取）\n").append(tailS);
        b.append("</result>");
        return b.toString();
    }

    public static String summarize(String res) {
        return compress(res);
    }
}
