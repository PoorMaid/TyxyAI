package com.tyxy.agent.core;

import java.util.ArrayList;

public final class PlanCheck {

    private PlanCheck() {
    }

    static String stripNo(String line) {
        if (line == null) {
            return "";
        }
        String s = line.trim();
        if (s.length() == 0) {
            return "";
        }
        s = s.replaceAll("^\\d+[.、)）:：]\\s*", "");
        s = s.replaceAll("^[-*·•–—]\\s*", "");
        s = s.replaceAll("^[①②③④⑤⑥⑦⑧⑨⑩]\\s*", "");
        return s.trim();
    }

    public static ArrayList<String> entries(String plan) {
        ArrayList<String> out = new ArrayList<String>();
        if (plan == null) {
            return out;
        }
        String[] ls = plan.split("\n", -1);
        for (int i = 0; i < ls.length; i++) {
            String e = stripNo(ls[i]);
            if (e.length() > 0) {
                out.add(e);
            }
        }
        return out;
    }

    public static int count(String plan) {
        return entries(plan).size();
    }

    public static String head(int planEntries, int okN, int badN) {
        StringBuilder b = new StringBuilder();
        b.append("计划 ").append(planEntries).append(" 条；本轮步骤已成功 ").append(okN)
                .append(" 步、卡点 ").append(badN).append(" 步。");
        return b.toString();
    }
}
