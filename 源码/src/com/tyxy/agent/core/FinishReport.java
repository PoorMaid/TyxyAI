package com.tyxy.agent.core;

public final class FinishReport {

    private FinishReport() {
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

    public static String report(int total, int okN, int badN, long ms, String firstBadDesc) {
        StringBuilder b = new StringBuilder();
        b.append("这轮跑了 ").append(total).append(" 步：已完成 ").append(okN)
                .append(" 步，卡点 ").append(badN).append(" 步，工具耗时 ")
                .append(ms / 1000).append(" 秒。");
        if (badN > 0) {
            b.append("未清卡点：").append(clip(firstBadDesc, 60));
            b.append("；若任务要求尚未全部达成，先核对还差什么，再决定是否继续。");
        } else {
            b.append("各步骤均成功，对照目标核对交付是否齐全。");
        }
        return b.toString();
    }
}
