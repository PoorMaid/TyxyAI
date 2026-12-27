package com.tyxy.agent.core;

public final class Review {

    private Review() {
    }

    static String clip(String s, int n) {
        if (s == null) {
            return "";
        }
        s = s.trim();
        if (s.length() <= n) {
            return s;
        }
        return s.substring(0, n) + "…";
    }

    public static String anchor(String goal, int step, int okN, int badN) {
        StringBuilder b = new StringBuilder();
        b.append("[复盘锚点：目标「").append(clip(goal, 90)).append("」；第 ").append(step)
                .append(" 步，已成功 ").append(okN).append(" 步、卡点 ").append(badN).append(" 步。");
        if (badN > 0) {
            b.append("卡点步骤先 <ui/> 或 <shot/> 看清当前界面，再换工具或换写法，别重复原动作；");
        } else {
            b.append("对照目标核对还差什么；计划乱了就用 <plan> 重写一遍。");
        }
        b.append("]");
        return b.toString();
    }
}
