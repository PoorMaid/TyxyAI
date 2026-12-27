package com.tyxy.agent;

import android.content.Context;

import com.tyxy.agent.core.ReplyClean;

import java.util.ArrayList;

public class SelfTest {

    public static class R {
        public int pass;
        public int fail;
        public StringBuilder bad = new StringBuilder();
    }

    static void ok(R r, String name, boolean cond, String detail) {
        if (cond) {
            r.pass++;
        } else {
            r.fail++;
            r.bad.append("✗ ").append(name).append(detail == null || detail.length() == 0 ? "" : "：" + detail).append('\n');
        }
    }

    static Tools.Call one(String s) {
        ArrayList<Tools.Call> a = Tools.parse(s);
        return a.isEmpty() ? null : a.get(0);
    }

    public static String run(Context c) {
        R r = new R();
        try {
            p1(r);
            p2(r);
            p3(r);
            p4(r);
            p5(r);
            p6(r);
            p7(r);
            p8(r);
            p9(r);
        } catch (Throwable t) {
            r.fail++;
            r.bad.append("✗ 自检自身抛异常：").append(t).append('\n');
        }
        StringBuilder b = new StringBuilder();
        b.append("通过 ").append(r.pass).append(" 项，失败 ").append(r.fail).append(" 项\n\n");
        if (r.fail == 0) {
            b.append("逻辑层没问题。剩下的（点击、截图、Shizuku、定时响铃）只有真机能验。\n");
        } else {
            b.append(r.bad);
        }
        b.append("\n工具总数 ").append(Tools.NAMES.length).append("，事件文件约 ").append(Evt.count()).append(" 行/120");
        return b.toString();
    }

    static void p1(R r) {
        Tools.Call c1 = one("<tap x=\"100\" y=\"200\"/>");
        ok(r, "自闭合标签", c1 != null && "tap".equals(c1.name), c1 == null ? "解析为空" : c1.name);
        ok(r, "自闭合属性", c1 != null && "100".equals(Tools.attr(c1.attrs, "x")), c1 == null ? "" : c1.attrs);

        Tools.Call c2 = one("<exec>ls -l /sdcard</exec>");
        ok(r, "成对标签", c2 != null && "exec".equals(c2.name), c2 == null ? "解析为空" : c2.name);
        ok(r, "标签正文", c2 != null && "ls -l /sdcard".equals(c2.body.trim()), c2 == null ? "" : c2.body);

        Tools.Call c3 = one("<read path=\"/sdcard/a b/c.txt\" len=\"200\"/>");
        ok(r, "属性含空格", c3 != null && "/sdcard/a b/c.txt".equals(Tools.attr(c3.attrs, "path")),
                c3 == null ? "" : Tools.attr(c3.attrs, "path"));

        ok(r, "代码块里的标签照样执行", Tools.parse("```\n<tap x=\"1\" y=\"2\"/>\n```").size() == 1, "");
        ok(r, "行内代码里的标签照样执行", Tools.parse("用 `<tap x=\"1\" y=\"2\"/>` 这样点").size() == 1, "");
        ok(r, "未知标签不解析", Tools.parse("<foobar a=\"1\"/>").isEmpty(), "");
        ok(r, "多个标签", Tools.parse("<tap x=\"1\" y=\"2\"/><ocr/>").size() == 2,
                "" + Tools.parse("<tap x=\"1\" y=\"2\"/><ocr/>").size());
        Tools.Call c4 = one("<notify title=\"你好\" text=\"世界\"/>");
        ok(r, "中文属性", c4 != null && "你好".equals(Tools.attr(c4.attrs, "title")),
                c4 == null ? "" : Tools.attr(c4.attrs, "title"));
        ok(r, "空文本不解析", Tools.parse("").isEmpty(), "");
        ok(r, "纯聊天不解析", Tools.parse("好的，我看到屏幕了。").isEmpty(), "");
        Tools.Call c5 = one("<MEMO mode=\"add\">事实</MEMO>");
        ok(r, "大小写不敏感", c5 != null && "memo".equalsIgnoreCase(c5.name), c5 == null ? "" : c5.name);
        Tools.Call c6 = one("<msg do=\"copy\" n=\"3\"/>");
        ok(r, "msg 标签解析", c6 != null && "msg".equals(c6.name) && "3".equals(Tools.attr(c6.attrs, "n")),
                c6 == null ? "解析为空" : c6.name + " " + c6.attrs);
    }

    static void p2(R r) {
        ok(r, "工具表有 50 个以上", Tools.NAMES.length >= 50, "" + Tools.NAMES.length);
        int dup = 0;
        for (int i = 0; i < Tools.NAMES.length; i++) {
            for (int j = i + 1; j < Tools.NAMES.length; j++) {
                if (Tools.NAMES[i].equals(Tools.NAMES[j])) {
                    dup++;
                }
            }
        }
        ok(r, "工具名不重复", dup == 0, "重复 " + dup + " 组");
        int descBad = 0;
        String firstBad = "";
        for (int i = 0; i < Tools.NAMES.length; i++) {
            Tools.Call c = new Tools.Call();
            c.name = Tools.NAMES[i];
            c.attrs = "";
            c.body = "";
            try {
                String d = Tools.describe(c);
                if (d == null || d.trim().length() == 0) {
                    descBad++;
                    if (firstBad.length() == 0) {
                        firstBad = Tools.NAMES[i];
                    }
                }
            } catch (Throwable t) {
                descBad++;
                if (firstBad.length() == 0) {
                    firstBad = Tools.NAMES[i];
                }
            }
        }
        ok(r, "每个工具都有说明", descBad == 0, "缺 " + descBad + " 个，第一个 " + firstBad);
    }

    static void p3(R r) {
        ok(r, "补零 08:05", "08:05".equals(Cron.hhmm(8, 5)), Cron.hhmm(8, 5));
        ok(r, "补零 00:00", "00:00".equals(Cron.hhmm(0, 0)), Cron.hhmm(0, 0));
        ok(r, "不补零 23:59", "23:59".equals(Cron.hhmm(23, 59)), Cron.hhmm(23, 59));
        ok(r, "下一次时间在今天之后", Cron.nextAt(23, 59) > System.currentTimeMillis(), "");
        ok(r, "下一次时间不超过 25 小时", Cron.nextAt(0, 0) - System.currentTimeMillis() < 25L * 3600 * 1000, "");
    }

    static void p4(R r) {
        ok(r, "拦 rm -rf /", Exec.guard("rm -rf /") != null, "");
        ok(r, "拦 rm -rf /*", Exec.guard("rm -rf /*") != null, "");
        ok(r, "不拦普通删除", Exec.guard("rm -rf /sdcard/Download/tmp") == null, "");
        ok(r, "拦 mkfs", Exec.guard("mkfs.ext4 /dev/block/sda1") != null, "");
        ok(r, "拦 dd 写块设备", Exec.guard("dd if=/dev/zero of=/dev/block/sda") != null, "");
        ok(r, "拦改系统分区", Exec.guard("echo x > /system/build.prop") != null, "");
        ok(r, "拦卸载系统包", Exec.guard("pm uninstall -k com.android.settings") != null, "");
        ok(r, "放行普通命令", Exec.guard("ls -l /sdcard") == null, "");
        ok(r, "放行读文件", Exec.guard("cat /sdcard/a.txt") == null, "");
        ok(r, "危险路径 /", Fs.risky("/"), "");
        ok(r, "危险路径 /system", Fs.risky("/system"), "");
        ok(r, "普通路径不算危险", !Fs.risky("/sdcard/tyxy-notes/a.txt"), "");
        ok(r, "tap 算动手", Agent.isMutating("tap"), "");
        ok(r, "ocr 不算动手", !Agent.isMutating("ocr"), "");
        ok(r, "read 不算动手", !Agent.isMutating("read"), "");
    }

    static void p5(R r) {
        ok(r, "事件转义引号", Evt.esc("a\"b").indexOf('"') < 0, Evt.esc("a\"b"));
        ok(r, "事件转义换行", Evt.esc("a\nb").indexOf('\n') < 0, "");
        ok(r, "截断不越界", Evt.cut("abcdef", 3).startsWith("abc"), Evt.cut("abcdef", 3));
        ok(r, "空内容安全", Evt.esc(null).length() == 0, "");
        ok(r, "解析字段", "v".equals(Evt.field("{\"t\":\"1\",\"k\":\"v\"}", "k")), "");
    }

    static void p7(R r) {
        ok(r, "算数 1+2*3", "7".equals(Gadgets.calc("1+2*3")), Gadgets.calc("1+2*3"));
        ok(r, "算数括号", "850".equals(Gadgets.calc("(1200-350)*1")), Gadgets.calc("(1200-350)*1"));
        ok(r, "算数开方", "12".equals(Gadgets.calc("sqrt(144)")), Gadgets.calc("sqrt(144)"));
        ok(r, "算数除零会报错", Gadgets.calc("1/0").startsWith("error"), Gadgets.calc("1/0"));
        String t1 = Gadgets.timeCall("", "yyyy", "", "", "");
        ok(r, "时间能出年份", t1.indexOf("20") >= 0, t1);
        ok(r, "时间戳转日期", Gadgets.timeCall("1735660800", "yyyy-MM-dd", "", "", "").indexOf("2025") >= 0,
                Gadgets.timeCall("1735660800", "yyyy-MM-dd", "", "", ""));
        ok(r, "时间差能算", Gadgets.timeCall("", "", "1735660800", "1735747200").indexOf("1 天") >= 0,
                Gadgets.timeCall("", "", "1735660800", "1735747200"));
        ok(r, "时间加三天", Gadgets.timeCall("1735660800", "yyyy-MM-dd", "", "", "+3d").indexOf("2025-01-04") >= 0,
                Gadgets.timeCall("1735660800", "yyyy-MM-dd", "", "", "+3d"));
        String mm = Gadgets.timeCall("12-25 10:30", "yyyy-MM-dd HH:mm", "", "", "");
        String curY = new java.text.SimpleDateFormat("yyyy", java.util.Locale.US).format(new java.util.Date());
        ok(r, "MM-dd 补当前年", mm.indexOf(curY) >= 0 && mm.indexOf("12-25") >= 0, mm);
        ok(r, "单位换 km→mile", Gadgets.units("100", "km", "mile").indexOf("62.1") >= 0, Gadgets.units("100", "km", "mile"));
        ok(r, "单位换 温度", Gadgets.units("100", "c", "f").indexOf("212") >= 0, Gadgets.units("100", "c", "f"));
        ok(r, "单位换 存储", Gadgets.units("1", "gb", "mb").indexOf("1024") >= 0, Gadgets.units("1", "gb", "mb"));
        ok(r, "随机数落在范围", Gadgets.rand(3, 5, 6, 0, "").indexOf("范围 5~6") >= 0, Gadgets.rand(3, 5, 6, 0, ""));
        ok(r, "随机密码是 16 位", Gadgets.rand(0, 0, 0, 16, "").length() == 16, Gadgets.rand(0, 0, 0, 16, ""));
        ok(r, "抽签只出候选", "A".equals(Gadgets.rand(1, 0, 0, 0, "A")), Gadgets.rand(1, 0, 0, 0, "A"));
        ok(r, "计数行数", Gadgets.count("a\nb\nc", 0).indexOf("行 3") == 0, Gadgets.count("a\nb\nc", 0));
        ok(r, "JSON 取值", Gadgets.json("{\"a\":{\"b\":[1,2]}}", "a.b.1").indexOf("= 2") >= 0,
                Gadgets.json("{\"a\":{\"b\":[1,2]}}", "a.b.1"));
        ok(r, "JSON 列键", Gadgets.json("{\"x\":1,\"y\":2}", "*").indexOf("2 个") >= 0, Gadgets.json("{\"x\":1,\"y\":2}", "*"));
        ok(r, "JSON 缺键会说有哪些", Gadgets.json("{\"x\":1}", "z").indexOf("这一层有") >= 0, Gadgets.json("{\"x\":1}", "z"));
        ok(r, "正则提取", Gadgets.regex("a(\\d+)", "a1 a22", 5).indexOf("命中 2 处") >= 0, Gadgets.regex("a(\\d+)", "a1 a22", 5));
        ok(r, "base64 往返", Gadgets.b64("dec", Gadgets.b64("enc", "hi", "", ""), "", "").equals("hi"),
                Gadgets.b64("dec", Gadgets.b64("enc", "hi", "", ""), "", ""));
        String ue = Gadgets.b64("url", "a b", "", "");
        ok(r, "URL 编码", ue.indexOf("%20") >= 0 || ue.indexOf('+') >= 0, ue);
        ok(r, "文本去重排序", Gadgets.sortText("b\na\nb", true, false, false, 0).indexOf("共 2 行") >= 0,
                Gadgets.sortText("b\na\nb", true, false, false, 0));
        ok(r, "数字排序", Gadgets.sortText("10\n2\n1", false, false, true, 2).indexOf("1\n2") >= 0,
                Gadgets.sortText("10\n2\n1", false, false, true, 2));
        ok(r, "文本差异能算", Gadgets.diff("a\nb", "a\nc").indexOf("+1 行") >= 0, Gadgets.diff("a\nb", "a\nc"));
        ok(r, "网页正文去标签", Gadgets.htmlToText("<p>hi</p><script>x</script>").indexOf("hi") >= 0,
                Gadgets.htmlToText("<p>hi</p><script>x</script>").replace('\n', ' '));
        ok(r, "工具查找能搜到", Tools.find("单位").indexOf("units") >= 0, Tools.find("单位").substring(0, Math.min(60, Tools.find("单位").length())));
        ok(r, "工具总数 >= 101", Tools.NAMES.length >= 101, String.valueOf(Tools.NAMES.length));
        boolean hasView = false;
        boolean hasShare = false;
        boolean hasRec = false;
        for (int i = 0; i < Tools.NAMES.length; i++) {
            if ("view".equals(Tools.NAMES[i])) {
                hasView = true;
            }
            if ("share".equals(Tools.NAMES[i])) {
                hasShare = true;
            }
            if ("rec".equals(Tools.NAMES[i])) {
                hasRec = true;
            }
        }
        ok(r, "有 view", hasView, "");
        ok(r, "有 share", hasShare, "");
        ok(r, "有 rec", hasRec, "");
        String p1 = "/sdcard/DCIM/a b(1).jpg";
        ok(r, "外发链接能还原路径", p1.equals(FileProv.pathOf(FileProv.uriOf(p1))), FileProv.uriOf(p1).toString());
        ok(r, "mime 认 jpg", "image/jpeg".equals(FileMime.of("a.jpg")), FileMime.of("a.jpg"));
        ok(r, "间隔 30m=30", Cron.everyOf("30m") == 30, String.valueOf(Cron.everyOf("30m")));
        ok(r, "间隔 2h=120", Cron.everyOf("2h") == 120, String.valueOf(Cron.everyOf("2h")));
        ok(r, "间隔 once 不算", Cron.everyOf("once") == 0, String.valueOf(Cron.everyOf("once")));
        ok(r, "间隔 1m 抬到 5", Cron.everyOf("1m") == 5, String.valueOf(Cron.everyOf("1m")));
        boolean hasPdf = false;
        for (int i = 0; i < Tools.NAMES.length; i++) {
            if ("pdf".equals(Tools.NAMES[i])) {
                hasPdf = true;
            }
        }
        ok(r, "有 pdf", hasPdf, "");

        String leak = "## BUDGET\n<rate/> shows today/hour sent, remaining, cooldown.\n## CAPABILITIES\nshell exec · file read ·\n我已经看完结果了。";
        String lc = ReplyClean.display(leak);
        ok(r, "泄露章节被剥离", lc.indexOf("BUDGET") < 0 && lc.indexOf("CAPABILITIES") < 0 && lc.indexOf("shows today") < 0, lc);
        ok(r, "工具标签保留", lc.indexOf("<rate/>") >= 0, lc);
        ok(r, "中文收尾保留", lc.indexOf("我已经看完结果了") >= 0, lc);
        String bare = "BUDGET\nshell exec · file read\n好了。";
        String bc = ReplyClean.display(bare);
        ok(r, "裸大写内部标题被剥离", bc.indexOf("BUDGET") < 0 && bc.indexOf("shell exec") < 0 && bc.indexOf("好了") >= 0, bc);
        ok(r, "正常中文回复不丢", "我已经把文件复制好了，在下载目录。".equals(ReplyClean.display("我已经把文件复制好了，在下载目录。")), ReplyClean.display("我已经把文件复制好了，在下载目录。"));
        ok(r, "纯英文规则句清空", ReplyClean.display("You are the brain of an AI terminal.").length() == 0, ReplyClean.display("You are the brain of an AI terminal."));
        String fence = "```\n## BUDGET\nrule line inside code\n```\n好了。";
        String fc = ReplyClean.display(fence);
        ok(r, "代码块内标题不误剥", fc.indexOf("## BUDGET") >= 0 && fc.indexOf("rule line inside code") >= 0, fc);
        ok(r, "代码块外中文收尾保留", fc.indexOf("好了") >= 0, fc);
        String dev = "## DEVICE PROFILE (measured on this phone; trust it over guesses)\narm64-v8a · Android 9 (SDK 28) · shell uid 2000\nchannels: root no / shizuku no / dhizuku no\nMISSING: sed -i, grep -P\nRULES: no sed -i -> cat > path\nNOTE: shell is not root\nSETTLE: toybox yes, awk no\n好了。";
        String dc = ReplyClean.display(dev);
        ok(r, "设备档案段剥离", dc.indexOf("DEVICE PROFILE") < 0 && dc.indexOf("channels:") < 0 && dc.indexOf("MISSING:") < 0 && dc.indexOf("SETTLE:") < 0 && dc.indexOf("好了") >= 0, dc);
        String mem = "## LONG-TERM MEMORY (auto-loaded every session, persists across chats)\n用户偏好：用极速模式。\nWrite with <memo mode=\"add\">fact</memo>.";
        String mc = ReplyClean.display(mem);
        ok(r, "长期记忆标题剥离中文保留", mc.indexOf("LONG-TERM MEMORY") < 0 && mc.indexOf("用户偏好") >= 0 && mc.indexOf("Write with") < 0, mc);
        String http = "## HTTP IS <http>\nAnything over HTTP/HTTPS goes through <http>, never curl.\n好了。";
        String hc = ReplyClean.display(http);
        ok(r, "HTTP IS 段剥离", hc.indexOf("HTTP IS") < 0 && hc.indexOf("Anything over") < 0 && hc.indexOf("好了") >= 0, hc);
        String res = "执行完了。<result tool=\"exec\" meta=\"ok\">uid 2000</result><hint>再试一次</hint>";
        String rc = ReplyClean.display(res);
        ok(r, "result/hint 内部块剔除", rc.indexOf("<result") < 0 && rc.indexOf("uid 2000") < 0 && rc.indexOf("hint") < 0 && rc.indexOf("执行完了") >= 0, rc);
        String frag = "<<<</name>\nexec · , never emit <result>\nread · /sdcard/x.txt\n<result>.\nhelp\ndoctor\n好了。";
        String fc2 = ReplyClean.display(frag);
        ok(r, "标签碎片与复述行剔除", fc2.indexOf("<<<") < 0 && fc2.indexOf("exec ·") < 0 && fc2.indexOf("read ·") < 0 && fc2.indexOf("never emit") < 0 && fc2.indexOf("doctor") < 0 && fc2.indexOf("好了") >= 0, fc2);
        String bareTag = "NO MANUAL IN CONTEXT YET\nCall <help topic=\"tools\"/> once before your first action.\nPlain Chinese, no tags: done.\n好了。";
        String bc2 = ReplyClean.display(bareTag);
        ok(r, "裸章节标题段剥离", bc2.indexOf("NO MANUAL") < 0 && bc2.indexOf("Plain Chinese") < 0 && bc2.indexOf("好了") >= 0, bc2);

        String landing = "AI 聊天功能\n常见问题\nAI 聊天是免费的吗？\n是的，完全免费，无需注册、无需邮箱、无需翻墙。\n用户 #4365351\n★★★★★ 4.92 18437 评分\n另请参阅\n拍照解题";
        ok(r, "落地页营销正文判为非对话", ReplyClean.looksLandingPage(landing), landing);
        ok(r, "正常中文回复不被拦", !ReplyClean.looksLandingPage("我已经把文件复制好了，在下载目录。"), "");
        ok(r, "单提常见问题不误伤", !ReplyClean.looksLandingPage("关于常见问题这块，我补充一点：设置里可以开关。"), "");

        com.tyxy.agent.core.Term.T tt = com.tyxy.agent.core.Term.newSess("selftest");
        String te1 = com.tyxy.agent.core.Term.run(tt.id, "export AA=hello");
        String te2 = com.tyxy.agent.core.Term.run(tt.id, "env");
        String te3 = com.tyxy.agent.core.Term.run(tt.id, "unset AA");
        String te4 = com.tyxy.agent.core.Term.run(tt.id, "env");
        String te5 = com.tyxy.agent.core.Term.run(tt.id, "export 1bad=x");
        ok(r, "终端设变量", te1.indexOf("已设") >= 0, te1);
        ok(r, "终端列出变量", te2.indexOf("AA=hello") >= 0, te2);
        ok(r, "终端移除变量", te3.indexOf("已移除") >= 0, te3);
        ok(r, "移除后变量不在列表", te4.indexOf("AA") < 0, te4);
        ok(r, "非法变量名拦截", te5.indexOf("不合法") >= 0, te5);
        com.tyxy.agent.core.Term.del(tt.id);

        String d1 = com.tyxy.agent.core.Term.run("", "export BB=world");
        String d2 = com.tyxy.agent.core.Term.run("", "env");
        boolean reused = false;
        for (com.tyxy.agent.core.Term.T t : com.tyxy.agent.core.Term.list()) {
            if (com.tyxy.agent.core.Term.DEFAULT_ID.equals(t.id)) {
                reused = true;
            }
        }
        ok(r, "默认会话跨命令复用", d2.indexOf("BB=world") >= 0, d2);
        ok(r, "默认会话已登记", reused, "");
        com.tyxy.agent.core.Term.del(com.tyxy.agent.core.Term.DEFAULT_ID);

    }

    static void p8(R r) {
        com.tyxy.agent.core.FlowGraph g = new com.tyxy.agent.core.FlowGraph("t");
        g.addNode("a", "开局", "", "note", "", "idle");
        g.addNode("b", "收尾", "", "note", "", "idle");
        ok(r, "按编号连线", g.addEdge("a", "b", "one", "").indexOf("已连") >= 0, g.describe());
        ok(r, "边已存一条", g.edges.size() == 1, String.valueOf(g.edges.size()));
        ok(r, "按标题也能命中重复", g.addEdge("开局", "收尾", "one", "").indexOf("已存在") >= 0, g.describe());
        ok(r, "标题解析到编号", "a".equals(g.edges.get(0).from) && "b".equals(g.edges.get(0).to), g.describe());
        ok(r, "编号忽略大小写", g.addEdge("A", "B", "one", "").indexOf("已存在") >= 0, g.describe());
        ok(r, "自环被拦", g.addEdge("a", "a", "one", "").indexOf("同一个") >= 0, "");
        ok(r, "不存在节点被拒", g.addEdge("a", "x", "one", "").indexOf("不存在") >= 0, "");
        ok(r, "删边按编号", g.delEdge("a", "b").indexOf("已删") >= 0 && g.edges.size() == 0, g.describe());
    }

    static void p9(R r) {
        ok(r, "Pool 计数非负", com.tyxy.agent.core.Pool.count() >= 0, "");
        ok(r, "Pool 概览非空", com.tyxy.agent.core.Pool.text().length() > 0, "");
        ok(r, "Pool 峰值非负", com.tyxy.agent.core.Pool.peak() >= 0, "");
        String sw = com.tyxy.agent.core.Pool.slow(0);
        ok(r, "Pool 慢任务查询不崩", sw != null, "");
    }

    static void p6(R r) {
        Heal.Fix f1 = Heal.plan("stat -c %s /a/b.apk", "stat: Unknown option 'c'");
        ok(r, "stat -c 失败能给出降级", f1 != null && f1.cmd.indexOf("toybox stat") >= 0, f1 == null ? "null" : f1.cmd);
        Heal.Fix f2 = Heal.plan("ls -l /sdcard", "total 12");
        ok(r, "成功结果不触发降级", f2 == null, "");
        Heal.Fix f3 = Heal.plan("grep -P 'a(?=b)' x", "grep: invalid option -- P");
        ok(r, "grep -P 退化成 -E", f3 != null && f3.cmd.indexOf("grep -E") >= 0, f3 == null ? "null" : f3.cmd);
        Heal.Fix f4 = Heal.plan("rm -rf /sdcard/x", "blocked");
        ok(r, "被拦的命令不再自愈", f4 == null, "");
        Heal.Fix f5 = Heal.plan("du -sb /sdcard", "du: Unknown option 'b'");
        ok(r, "du -sb 退化成 -sk", f5 != null && f5.cmd.indexOf("du -sk") >= 0, f5 == null ? "null" : f5.cmd);
        Run.begin();
        ok(r, "运行态开始时是思考中", Run.phase == Run.THINK, String.valueOf(Run.phase));
        Run.stepDone(3, false);
        ok(r, "步数记到 3", Run.steps == 3 && Run.fails == 1, Run.steps + "/" + Run.fails);
        Run.end(Run.DONE, "");
        ok(r, "结束后不再是运行态", !Run.live(), String.valueOf(Run.phase));
        ok(r, "概览文本非空", Run.text().length() > 4, Run.text());
        ok(r, "没有会话时说明书不复用", !Manual.fresh(null, "https://chat.deepseek.com/a/chat/s/x"), "");
        ok(r, "空 url 不复用", !Manual.fresh(null, ""), "");
        Manual.setReuse(null, true);
        Tools.parse("<shell>ls</shell><exec>ls</exec>");
        ok(r, "未知标签被记下来", Tools.unknown.contains("shell"), Tools.unknown.toString());
        ok(r, "已知标签不算未知", !Tools.unknown.contains("exec"), Tools.unknown.toString());
        Tools.parse("<b>hi</b><details>x</details>");
        ok(r, "html 类标签不误报", Tools.unknown.isEmpty(), Tools.unknown.toString());
        ok(r, "清理无上下文时安全", "no-ctx".equals(Clean.sweep(null)), "");
        ok(r, "体积统计无上下文时安全", "?".equals(Clean.size(null)), Clean.size(null));
        Run.end(Run.IDLE, "");
    }
}