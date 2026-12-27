package com.tyxy.agent;

public class Guard {

    static final String[][] RULES = new String[][]{
            {"rm -rf /", "整盘递归删除"},
            {"rm -rf /*", "整盘递归删除"},
            {"rm -rf /sdcard", "删除整个存储卡"},
            {"rm -rf /storage", "删除整个存储卡"},
            {"mkfs", "格式化分区"},
            {"of=/dev/block", "写块设备"},
            {"pm uninstall", "卸载应用"},
            {"pm clear", "清空应用数据"},
            {"settings put", "改系统设置"},
            {"pm disable", "禁用系统组件"},
            {"reboot", "重启设备"},
            {"wipe", "擦除数据"},
            {"fastboot", "刷机操作"},
            {"chmod 777 /", "开放系统目录权限"},
            {"chown -R", "递归改属主"},
            {"> /system", "写系统分区"},
            {"mount -o rw", "重新挂载系统分区"}
    };

    public static String risk(String cmd) {
        if (cmd == null) {
            return "";
        }
        String c = cmd.toLowerCase(java.util.Locale.US).replaceAll("\\s+", " ");
        for (int i = 0; i < RULES.length; i++) {
            if (c.contains(RULES[i][0])) {
                return RULES[i][1];
            }
        }
        if (c.matches(".*rm\\s+-[a-z]*r[a-z]*\\s+(/|/\\*|/sdcard|/storage)\\s*$")) {
            return "递归删除关键目录";
        }
        return "";
    }
}