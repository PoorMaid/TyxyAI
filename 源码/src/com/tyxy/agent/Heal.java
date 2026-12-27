package com.tyxy.agent;

public class Heal {

    static class Fix {
        String cmd;
        String why;
    }

    static Fix plan(String cmd, String res) {
        if (cmd == null) {
            return null;
        }
        String c = cmd.trim();
        String r = res == null ? "" : res.toLowerCase(java.util.Locale.US);
        if (c.length() == 0 || c.length() > 4000) {
            return null;
        }
        if (r.indexOf("meta=\"denied") >= 0 || r.indexOf("meta=\"blocked") >= 0) {
            return null;
        }
        boolean badOpt = r.indexOf("unknown option") >= 0 || r.indexOf("invalid option") >= 0
                || r.indexOf("unrecognized option") >= 0 || r.indexOf("bad argument") >= 0
                || r.indexOf("illegal option") >= 0;
        boolean notFound = r.indexOf("inaccessible or not found") >= 0 || r.indexOf("no such file") >= 0
                || r.indexOf("not found") >= 0 || r.indexOf("command not found") >= 0;
        boolean timedOut = r.indexOf("timed out") >= 0 || r.indexOf("timeout") >= 0 || r.indexOf("killed") >= 0;
        if (badOpt) {
            if (c.indexOf("stat -c") >= 0 && c.indexOf("toybox") < 0) {
                return fix(swap(c, "stat -c", "toybox stat -c"), "本机 stat 不认 -c，换 toybox stat");
            }
            if (c.indexOf("sed -i") >= 0 && c.indexOf("toybox") < 0) {
                return fix(swap(c, "sed -i", "toybox sed -i"), "本机 sed 不认 -i，换 toybox sed");
            }
            if (c.indexOf("grep -P") >= 0) {
                return fix(swap(c, "grep -P", "grep -E"), "grep 不支持 -P，退化成 -E");
            }
            if (c.indexOf("grep -oP") >= 0) {
                return fix(swap(c, "grep -oP", "grep -oE"), "grep 不支持 -oP，退化成 -oE");
            }
            if (c.indexOf("-printf") >= 0) {
                return fix(swap(c, "-printf '%s '", ""), "find 不支持 -printf，去掉后用 stat 补");
            }
            if (c.indexOf("du -sb") >= 0 || c.indexOf("du -s -b") >= 0) {
                return fix(swap(swap(c, "du -sb", "du -sk"), "du -s -b", "du -sk"), "du 不支持 -b，改用 -sk（单位 KB）");
            }
            if (c.indexOf("sort -h") >= 0) {
                return fix(swap(c, "sort -h", "sort -n"), "sort 不支持 -h，改用 -n");
            }
            if (c.indexOf("date -d") >= 0) {
                return fix(swap(c, "date -d", "toybox date -d"), "date 不认 -d，换 toybox date");
            }
            if (c.indexOf("--max-depth") >= 0) {
                return fix(swap(c, "--max-depth=", "-d "), "du 不支持 --max-depth，改用 -d");
            }
        }
        if (notFound) {
            if (c.indexOf("dumpsys ") >= 0) {
                return fix(swap(c, "dumpsys ", "cmd "), "dumpsys 不可用，试 cmd");
            }
            if (c.indexOf("pm list packages") >= 0) {
                return fix(swap(c, "pm list packages", "cmd package list packages"), "pm 不可用，试 cmd package");
            }
            if (c.indexOf("am start") >= 0) {
                return fix(swap(c, "am start", "cmd activity start"), "am 不可用，试 cmd activity");
            }
            String head = firstWord(c);
            if (head.length() > 0 && !head.startsWith("/") && !head.equals("toybox") && !head.equals("busybox")
                    && !head.equals("cd") && !head.equals("echo") && !head.equals("if") && !head.equals("for")
                    && !head.equals("while") && !head.equals("case") && !head.equals("true") && !head.equals("exit")) {
                if (c.indexOf("toybox ") < 0) {
                    return fix("toybox " + c, "先试 toybox 前端");
                }
            }
        }
        if (timedOut) {
            if (c.indexOf("find /") >= 0 && c.indexOf("-maxdepth") < 0) {
                return fix(swap(c, "find /", "find / -maxdepth 4"), "超时，先限深 4 层");
            }
            if (c.indexOf("du ") == 0 && c.indexOf("-d ") < 0 && c.indexOf("--max-depth") < 0) {
                return fix("du -d 2 " + c.substring(3), "超时，先只看 2 层");
            }
            if (c.indexOf("ls -R") >= 0) {
                return fix(swap(c, "ls -R", "ls -l"), "超时，别递归");
            }
        }
        return null;
    }

    static Fix fix(String cmd, String why) {
        Fix f = new Fix();
        f.cmd = cmd;
        f.why = why;
        return f;
    }

    static String swap(String s, String a, String b) {
        return s.replace(a, b);
    }

    static String firstWord(String c) {
        String t = c.trim();
        int i = 0;
        while (i < t.length() && !Character.isWhitespace(t.charAt(i))) {
            i++;
        }
        return t.substring(0, i);
    }
}
