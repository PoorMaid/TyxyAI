package com.tyxy.agent.core;

public final class Meta {

    private Meta() {
    }

    public static String of(String res) {
        if (res == null) {
            return "";
        }
        int a = res.indexOf("<result");
        if (a < 0) {
            return "";
        }
        int b = res.indexOf('>', a);
        if (b < 0) {
            return "";
        }
        String tag = res.substring(a, b + 1);
        int k = tag.indexOf("meta=\"");
        if (k < 0) {
            return "";
        }
        int st2 = k + 6;
        int en = tag.indexOf('"', st2);
        if (en < 0) {
            return "";
        }
        return tag.substring(st2, en);
    }

    public static boolean isBad(String res) {
        String m = of(res);
        if (m.length() == 0) {
            return false;
        }
        return m.startsWith("error") || m.equals("denied") || m.equals("blocked")
                || m.startsWith("exit=-") || m.equals("need-confirm");
    }

    public static boolean isOk(String res) {
        String m = of(res);
        return m.length() > 0 && m.startsWith("ok");
    }
}
