package com.tyxy.agent.core;

import com.tyxy.agent.Exec;

import java.util.LinkedHashMap;
import java.util.Map;

public final class EnvKit {

    static final String[] RUNTIME = {
            "java", "javac", "python3", "python", "pip3", "node", "npm", "git",
            "make", "unzip", "tar", "curl", "wget", "sed", "grep", "sh", "bash"
    };

    static final String[] NO_VERSION = {"sh", "bash", "sed", "grep", "tar", "unzip", "curl", "wget", "make"};

    static final String[] CHAIN = {"aapt2", "d8", "zipalign", "apksigner"};

    static final String[] JAR_CHAIN = {"ecj.jar", "android.jar", "apksig.jar"};

    static final String[] PKG = {"pkg", "apt", "zypper", "dnf"};

    static final String TOOLCHAIN_DIR = "/sdcard/Android/data/com.tyxy.agent/files/toolchain";

    static Map<String, String> snap() {
        StringBuilder cmd = new StringBuilder();
        for (String t : RUNTIME) {
            cmd.append("p=$(command -v ").append(t).append(" 2>/dev/null);");
            cmd.append("if [ -n \"$p\" ]; then v=\"\";");
            cmd.append("case ").append(t).append(" in ");
            for (String n : NO_VERSION) {
                cmd.append(n).append(") ;; ");
            }
            cmd.append(" *) v=$(").append(t).append(" --version 2>&1 | head -1) ;; esac;");
            cmd.append("echo \"T|").append(t).append("|$p|$v\"; fi;");
        }
        for (String c : CHAIN) {
            cmd.append("p=$(command -v ").append(c).append(" 2>/dev/null);");
            cmd.append("[ -n \"$p\" ] && echo \"C|").append(c).append("|$p\";");
        }
        for (String j : JAR_CHAIN) {
            cmd.append("[ -f \"").append(TOOLCHAIN_DIR).append("/").append(j)
                    .append("\" ] && echo \"J|").append(j).append("|").append(TOOLCHAIN_DIR).append("/").append(j).append("\";");
        }
        for (String k : PKG) {
            cmd.append("p=$(command -v ").append(k).append(" 2>/dev/null);");
            cmd.append("[ -n \"$p\" ] && echo \"P|").append(k).append("|$p\";");
        }
        cmd.append("echo \"A|$(uname -m)\";");

        Exec.R r = Exec.run(cmd.toString(), 20, "");
        String out = r == null ? "" : (r.out == null ? "" : r.out);
        Map<String, String> m = new LinkedHashMap<String, String>();
        for (String line : out.split("\n")) {
            line = line.trim();
            if (line.length() == 0) {
                continue;
            }
            String[] parts = line.split("\\|", 4);
            if (parts.length < 2) {
                continue;
            }
            if (parts[0].equals("T")) {
                m.put("t:" + parts[1], parts.length >= 3 ? parts[2] : "");
                if (parts.length >= 4 && parts[3].trim().length() > 0) {
                    m.put("v:" + parts[1], parts[3].trim());
                }
            } else if (parts[0].equals("C")) {
                m.put("c:" + parts[1], parts[2]);
            } else if (parts[0].equals("J")) {
                m.put("j:" + parts[1], parts[2]);
            } else if (parts[0].equals("P")) {
                m.put("p:" + parts[1], parts[2]);
            } else if (parts[0].equals("A")) {
                m.put("arch", parts[1]);
            }
        }
        return m;
    }

    static boolean has(Map<String, String> m, String k) {
        return m.containsKey(k);
    }

    static String envType(Map<String, String> m) {
        if (has(m, "p:pkg")) {
            return "termux";
        }
        if (has(m, "p:apt") || has(m, "p:zypper") || has(m, "p:dnf")) {
            return "linux";
        }
        return "main";
    }

    static String arch(Map<String, String> m) {
        return m.get("arch");
    }

    public static String probe() {
        Map<String, String> m = snap();
        StringBuilder b = new StringBuilder();
        b.append("环境类型：").append(typeLabel(envType(m)));
        String arch = arch(m);
        if (arch != null && arch.length() > 0) {
            b.append("（架构 ").append(arch).append("）");
        }
        b.append('\n');

        b.append("\n运行时：\n");
        int rt = 0;
        for (String t : RUNTIME) {
            if (has(m, "t:" + t)) {
                rt++;
                b.append("· ").append(t).append(" → ").append(m.get("t:" + t));
                String v = m.get("v:" + t);
                if (v != null && v.length() > 0) {
                    b.append("（").append(v.length() > 60 ? v.substring(0, 60) : v).append("）");
                }
                b.append('\n');
            }
        }
        if (rt == 0) {
            b.append("· 未检测到可用运行时\n");
        }

        b.append("\n编译链：\n");
        int cc = 0;
        for (String c : CHAIN) {
            if (has(m, "c:" + c)) {
                cc++;
                b.append("· ").append(c).append(" → ").append(m.get("c:" + c)).append('\n');
            }
        }
        for (String j : JAR_CHAIN) {
            if (has(m, "j:" + j)) {
                cc++;
                b.append("· ").append(j).append(" → ").append(m.get("j:" + j)).append('\n');
            }
        }
        if (cc == 0) {
            b.append("· 未检测到编译链（源码编译暂不可用，仅壳打包可用）\n");
        }

        b.append("\n").append(route(m));
        return b.toString();
    }

    public static String route() {
        return route(snap());
    }

    static String route(Map<String, String> m) {
        StringBuilder b = new StringBuilder("可行路线：\n");

        b.append("1. 壳打包（内置模板，随时可用）：").append("WebPack 模板替换图标/网址/素材并签名，不编译 Java 源码，不依赖外部工具链。\n");

        boolean jdk = has(m, "t:java") || has(m, "t:javac") || has(m, "j:ecj.jar");
        boolean chain = has(m, "c:aapt2") && has(m, "c:d8") && has(m, "c:zipalign")
                && has(m, "c:apksigner") && has(m, "j:android.jar");
        if (jdk && chain) {
            b.append("2. 本地源码编译：当前环境具备 Java 运行时与编译链，可在本环境走编译→打包→签名。\n");
        } else {
            b.append("2. 本地源码编译：缺项——");
            StringBuilder miss = new StringBuilder();
            if (!jdk) {
                miss.append("Java 运行时（JDK 或 ecj.jar）");
            }
            if (!has(m, "j:android.jar")) {
                appendMiss(miss, "android.jar");
            }
            if (!has(m, "c:aapt2")) {
                appendMiss(miss, "aapt2");
            }
            if (!has(m, "c:d8")) {
                appendMiss(miss, "d8");
            }
            if (!has(m, "c:zipalign")) {
                appendMiss(miss, "zipalign");
            }
            if (!has(m, "c:apksigner")) {
                appendMiss(miss, "apksigner");
            }
            b.append(miss).append("。需在 Termux 或 Linux 子层装 JDK 并放入匹配架构的编译链。\n");
        }

        b.append("3. 远程编译：源码打包上传到有完整工具链的机器编译后回传 APK；本端负责编辑/打包/上传/安装。当前未内置编译后端，需自备端点。\n");

        String a = arch(m);
        if (a != null && (a.contains("x86") || a.contains("amd64"))) {
            b.append("注意：当前为 ").append(a).append(" 架构，编译链二进制必须同为 x86_64；arm64 设备上的 x86_64 链不可执行。\n");
        }
        return b.toString();
    }

    public static String chain() {
        Map<String, String> m = snap();
        StringBuilder b = new StringBuilder("编译链就位检查（目录 ").append(TOOLCHAIN_DIR).append("）：\n");
        int ok = 0;
        for (String c : CHAIN) {
            boolean hit = has(m, "c:" + c);
            if (hit) {
                ok++;
            }
            b.append("· ").append(c).append(hit ? " ✓ " + m.get("c:" + c) : " ✗ 未在 PATH 找到").append('\n');
        }
        for (String j : JAR_CHAIN) {
            boolean hit = has(m, "j:" + j);
            if (hit) {
                ok++;
            }
            b.append("· ").append(j).append(hit ? " ✓ " + m.get("j:" + j) : " ✗ 未放入工具链目录").append('\n');
        }
        b.append("\n共 ").append(ok).append(" / ").append(CHAIN.length + JAR_CHAIN.length).append(" 项就位。\n");
        b.append("放置说明：原生工具（aapt2/d8/zipalign/apksigner）须与本设备架构一致并在 PATH 可执行；jar 工具（ecj.jar/android.jar/apksig.jar）放入上述目录；android.jar 为对应 compileSdk 的平台包。\n");
        return b.toString();
    }

    public static String guide() {
        return "环境安装脚本（按终端类型二选一，可整段复制）：\n\n"
                + "# Termux（安卓上最常用）\n"
                + "pkg update -y && pkg install -y openjdk-17 python3 git unzip curl wget tar make\n\n"
                + "# 有 apt 的 Linux 子层（proot / 虚拟机）\n"
                + "apt update && apt install -y default-jdk python3 python3-pip git unzip curl wget tar make\n\n"
                + "说明：主安卓系统一般不带包管理器，完整编译环境建议先装 Termux 或 Linux 子层；软件不会改系统分区，检测到包管理器才会真正执行安装。\n"
                + "编译链原生工具与 jar 包放入：" + TOOLCHAIN_DIR + "，架构必须与设备匹配。\n"
                + "不编译 Java 源码时，壳打包（网页应用打包）无需上述任何依赖。";
    }

    public static String install() {
        Map<String, String> m = snap();
        String type = envType(m);
        if (type.equals("main")) {
            return "当前主环境没有 pkg / apt 包管理器，没法直接一键安装。\n" + guide();
        }
        String cmd;
        if (type.equals("termux")) {
            cmd = "pkg update -y && pkg install -y openjdk-17 python3 git unzip curl wget tar make";
        } else {
            cmd = "apt update && apt install -y default-jdk python3 python3-pip git unzip curl wget tar make";
        }
        Exec.R r = Exec.run(cmd, 300, "");
        String out = r == null ? "（无返回）" : (r.out == null ? "（无返回）" : r.out);
        StringBuilder b = new StringBuilder("安装命令已执行：\n").append(cmd).append("\n\n结果：\n").append(out);
        b.append("\n\n").append(chain());
        return b.toString();
    }

    static String typeLabel(String type) {
        if (type.equals("termux")) {
            return "Termux";
        }
        if (type.equals("linux")) {
            return "Linux 子层";
        }
        return "主安卓空间";
    }

    static void appendMiss(StringBuilder miss, String item) {
        if (miss.length() > 0) {
            miss.append("、");
        }
        miss.append(item);
    }
}
