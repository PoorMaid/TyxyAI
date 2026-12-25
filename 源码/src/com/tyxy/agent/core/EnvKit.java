package com.tyxy.agent.core;

import com.tyxy.agent.Exec;

public final class EnvKit {

    static final String[] TOOLS = {
            "sh", "bash", "python3", "python", "pip3", "pip", "node", "npm", "git",
            "java", "javac", "curl", "wget", "unzip", "tar", "sed", "grep",
            "pkg", "apt", "termux"
    };

    static final String[] NO_VERSION = {"pkg", "apt", "termux", "sh", "bash", "sed", "grep", "tar", "unzip"};

    public static String probe() {
        StringBuilder sb = new StringBuilder();
        sb.append("for t in ");
        for (String t : TOOLS) {
            sb.append(t).append(" ");
        }
        sb.append("; do p=$(command -v $t 2>/dev/null); if [ -n \"$p\" ]; then v=\"\";");
        sb.append(" case $t in ");
        for (String n : NO_VERSION) {
            sb.append(n).append(") ;; ");
        }
        sb.append(" *) v=$($t --version 2>&1 | head -1) ;; esac; echo \"$t|$p|$v\"; fi; done");

        Exec.R r = Exec.run(sb.toString(), 20, "");
        String out = r == null ? "" : (r.out == null ? "" : r.out);
        StringBuilder b = new StringBuilder("当前环境已检测到的工具：\n");
        int ok = 0;
        for (String line : out.split("\n")) {
            line = line.trim();
            if (line.length() == 0) {
                continue;
            }
            String[] parts = line.split("\\|", 3);
            if (parts.length < 2) {
                continue;
            }
            ok++;
            b.append("· ").append(parts[0]).append(" → ").append(parts[1]);
            if (parts.length == 3 && parts[2].trim().length() > 0) {
                String v = parts[2].trim();
                b.append("（").append(v.length() > 60 ? v.substring(0, 60) : v).append("）");
            }
            b.append("\n");
        }
        b.append("\n共 ").append(ok).append(" 个可用。缺的环境可以在 Termux 这类终端里装，或按下面脚本一键跑。\n");
        return b.toString();
    }

    public static String guide() {
        return "环境安装脚本（按终端类型二选一，可整段复制）：\n\n"
                + "# Termux（安卓上最常用）\n"
                + "pkg update && pkg install -y git nodejs python3 openjdk-17 unzip curl wget tar\n\n"
                + "# 有 apt 的 Linux 环境（手机 Linux 子层 / 虚拟机）\n"
                + "apt update && apt install -y git nodejs python3 default-jdk unzip curl wget tar\n\n"
                + "说明：主安卓系统一般不带包管理器，装开发环境建议先装 Termux 或 Linux 子层；软件不会替你改系统分区，检测到包管理器才会真正执行安装。";
    }

    public static String install() {
        Exec.R pkg = Exec.run("command -v pkg", 3, "");
        boolean hasPkg = pkg != null && pkg.out != null && pkg.out.trim().length() > 0;
        Exec.R apt = Exec.run("command -v apt", 3, "");
        boolean hasApt = apt != null && apt.out != null && apt.out.trim().length() > 0;
        if (!hasPkg && !hasApt) {
            return "当前主环境没有 pkg / apt 包管理器，没法直接一键安装。\n" + guide();
        }
        String cmd = hasPkg
                ? "pkg update && pkg install -y git nodejs python3 openjdk-17 unzip curl wget tar"
                : "apt update && apt install -y git nodejs python3 default-jdk unzip curl wget tar";
        Exec.R r = Exec.run(cmd, 180, "");
        return "安装命令已执行：\n" + cmd + "\n\n结果：\n" + (r == null ? "（无返回）" : r.out);
    }
}
