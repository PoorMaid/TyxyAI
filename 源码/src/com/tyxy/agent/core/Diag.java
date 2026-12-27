package com.tyxy.agent.core;

public final class Diag {

    public static final String PERM = "perm";
    public static final String SYS = "sys";
    public static final String PATH = "path";
    public static final String OPT = "opt";
    public static final String NET = "net";
    public static final String SITE = "site";
    public static final String TIMEOUT = "timeout";
    public static final String DENIED = "denied";
    public static final String ERROR = "error";
    public static final String MISSING = "missing";
    public static final String EMPTY = "empty";
    public static final String DISK = "disk";
    public static final String OK = "ok";

    private Diag() {
    }

    static boolean has(String r, String k) {
        return r.indexOf(k) >= 0;
    }

    static boolean missing(String r) {
        return has(r, "要指定") || has(r, "缺少") || has(r, "要给") || has(r, "要写") || has(r, "二选一")
                || has(r, "要一个") || has(r, "要 name") || has(r, "要 title") || has(r, "要 x1") || has(r, "要 x 和")
                || has(r, "要 path") || has(r, "要 pkg") || has(r, "要带") || has(r, "要正文") || has(r, "要编号")
                || has(r, "没写要问") || has(r, "至少给") || has(r, "要写清") || has(r, "要清是哪台");
    }

    public static String category(String res) {
        String r = res == null ? "" : res.toLowerCase(java.util.Locale.US);
        if (has(r, "permission denied") || has(r, "eacces") || has(r, "not permitted")) {
            return PERM;
        }
        if (has(r, "permission denial") || has(r, "securityexception") || has(r, "requires permission")) {
            return SYS;
        }
        if (has(r, "enospc") || has(r, "no space left") || has(r, "read-only file system")
                || has(r, "readonly file system") || has(r, "read only file system")) {
            return DISK;
        }
        if (has(r, "no such file") || has(r, "not found") || has(r, "can't find") || has(r, "cannot find")) {
            return PATH;
        }
        if (has(r, "unknown option") || has(r, "invalid option") || has(r, "unrecognized") || has(r, "bad argument")) {
            return OPT;
        }
        if (missing(r)) {
            return MISSING;
        }
        if (has(r, "unknown host") || has(r, "name or service not known") || has(r, "name resolution")
                || has(r, "connect failed") || has(r, "connection refused") || has(r, "connection reset")
                || has(r, "econnreset") || has(r, "reset by peer") || has(r, "broken pipe")
                || has(r, "network unreachable") || has(r, "host unreachable") || has(r, "ehostunreach")
                || has(r, "enetunreach") || has(r, "no network") || has(r, "dns")
                || has(r, "ssl") || has(r, "certificate") || has(r, "unknown ca") || has(r, "handshake")) {
            return NET;
        }
        if (has(r, "502 bad gateway") || has(r, "503 service unavailable") || has(r, "504 gateway timeout")
                || has(r, "500 internal") || has(r, "bad gateway") || has(r, "service unavailable")
                || has(r, "gateway timeout") || has(r, "site down") || has(r, "站点挂")) {
            return SITE;
        }
        if (has(r, "timed out") || has(r, "timeout")) {
            return TIMEOUT;
        }
        if (has(r, "denied")) {
            return DENIED;
        }
        if (has(r, "meta=\"error")) {
            return ERROR;
        }
        if (r.trim().length() == 0) {
            return EMPTY;
        }
        return OK;
    }

    public static String text(String cat) {
        if (cat == null) {
            return "";
        }
        if (PERM.equals(cat)) {
            return "权限不够。先 <auth/> 走 Shizuku/Dhizuku/root；普通权限下 /data/app 这类目录读不了是正常的，不要原地重试第三条命令。";
        }
        if (SYS.equals(cat)) {
            return "系统层拒绝了这个动作。这个能力可能需要 root，或者需要用户在系统设置里手工授权。先 <ask> 问用户，别硬试。";
        }
        if (DISK.equals(cat)) {
            return "磁盘满或分区只读。先 <exec> df -h 看占用，清出空间或换到可写目录；只读分区不要反复写，也别在上面删改。";
        }
        if (PATH.equals(cat)) {
            return "路径或命令不存在。先 <ls> 看真实名字，别猜；命令试试绝对路径 /system/bin/<名> 或 toybox <名>。";
        }
        if (OPT.equals(cat)) {
            return "这台机器的 toybox 不认这个参数。换成最朴素的写法，或 <exec> toybox <cmd> --help 先看它支持什么。";
        }
        if (NET.equals(cat)) {
            return "连不上网络或目标主机。先 <net/> 看本机联网状态，必要时 <http/> 探一下站点是否可达；不通就换站点或稍后再试，别原地反复刷；要改网络相关做法先 <ask> 用户。";
        }
        if (SITE.equals(cat)) {
            return "站点服务端报错（网关/服务暂不可用）。这不是本机命令写错，先等几秒重试一次；仍不通就 <ask> 用户换站点或稍后再试，不要反复重试压站点。";
        }
        if (TIMEOUT.equals(cat)) {
            return "超时了。命令太重（遍历全盘、长循环最常见）。改成范围更小的写法，或者用 dumpsys diskstats 这类原生统计命令。";
        }
        if (DENIED.equals(cat)) {
            return "被拒绝了。检查参数，或者换个不需要权限的做法。";
        }
        if (MISSING.equals(cat)) {
            return "这个调用缺关键参数。按提示补齐参数名和取值；格式不确定先 <help topic=\"tools\"/> 看说明书，目标本身不清就 <ask> 用户确认，别空跑。";
        }
        if (ERROR.equals(cat)) {
            return "工具报错了。核对参数名有没有写对（对照说明书里的标签格式），别改一个字就重发。";
        }
        if (EMPTY.equals(cat)) {
            return "工具没返回任何内容。参数可能缺项，或者这一步其实没执行到。";
        }
        return "";
    }

    public static String classify(String res) {
        return text(category(res));
    }
}
