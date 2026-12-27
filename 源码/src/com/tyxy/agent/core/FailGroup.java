package com.tyxy.agent.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;

public final class FailGroup {

    private FailGroup() {
    }

    static String label(String cat) {
        if (Diag.PERM.equals(cat)) {
            return "权限不足";
        }
        if (Diag.SYS.equals(cat)) {
            return "系统拒绝";
        }
        if (Diag.PATH.equals(cat)) {
            return "路径/命令不存在";
        }
        if (Diag.OPT.equals(cat)) {
            return "参数不识别";
        }
        if (Diag.MISSING.equals(cat)) {
            return "缺参数";
        }
        if (Diag.NET.equals(cat)) {
            return "网络不可达";
        }
        if (Diag.SITE.equals(cat)) {
            return "站点服务错误";
        }
        if (Diag.TIMEOUT.equals(cat)) {
            return "超时";
        }
        if (Diag.DENIED.equals(cat)) {
            return "被拒绝";
        }
        if (Diag.ERROR.equals(cat)) {
            return "工具报错";
        }
        if (Diag.EMPTY.equals(cat)) {
            return "空返回";
        }
        if (Diag.DISK.equals(cat)) {
            return "磁盘满/只读";
        }
        return "其他";
    }

    public static String agg(ArrayList<String> badDetails) {
        if (badDetails == null || badDetails.isEmpty()) {
            return "";
        }
        LinkedHashMap<String, Integer> count = new LinkedHashMap<String, Integer>();
        LinkedHashMap<String, String> sample = new LinkedHashMap<String, String>();
        for (int i = 0; i < badDetails.size(); i++) {
            String d = badDetails.get(i);
            String cat = Diag.category(d);
            if (Diag.OK.equals(cat)) {
                continue;
            }
            Integer v = count.get(cat);
            count.put(cat, v == null ? 1 : v.intValue() + 1);
            if (!sample.containsKey(cat) && d != null && d.trim().length() > 0) {
                sample.put(cat, d.trim());
            }
        }
        StringBuilder dup = new StringBuilder();
        int dupKinds = 0;
        for (String cat : count.keySet()) {
            int n = count.get(cat).intValue();
            if (n < 2) {
                continue;
            }
            if (dup.length() > 0) {
                dup.append("；");
            }
            dup.append(label(cat)).append(" ×").append(n);
            dupKinds++;
        }
        if (dupKinds == 0) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        b.append("同类卡点：").append(dup).append("。同一类问题别重复换同一招：先按对应归类看清卡点，换工具或换写法；连续两次仍不通就 <ask> 用户。");
        return b.toString();
    }
}
