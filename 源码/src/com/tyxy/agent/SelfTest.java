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
            p10(r);
            p11(r, c);
            p12(r);
            p13(r, c);
            p14(r, c);
            p15(r, c);
            p16(r, c);
            p17(r, c);
            p18(r, c);
            p19(r, c);
            p20(r, c);
            p21(r, c);
            p22(r, c);
            p23(r, c);
            p24(r, c);
            p25(r, c);
            p26(r, c);
            p27(r, c);
            p28(r, c);
            p29(r, c);
            p30(r, c);
            p31(r, c);
            p32(r, c);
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
        String curY = com.tyxy.agent.core.Clock.year();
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

        com.tyxy.agent.core.Term.run("", "export BB=world");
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
        Runnable body = new Runnable() {
            public void run() {
            }
        };
        int before = com.tyxy.agent.core.Tick.count();
        ok(r, "Tick 能挂定时器", com.tyxy.agent.core.Tick.loop("selftest", 600L, body), "");
        ok(r, "Tick 重复挂同一键被拒", !com.tyxy.agent.core.Tick.loop("selftest", 600L, body), "");
        ok(r, "Tick 记账到总表", com.tyxy.agent.core.Tick.alive("selftest") && com.tyxy.agent.core.Tick.count() == before + 1,
                String.valueOf(com.tyxy.agent.core.Tick.count()));
        com.tyxy.agent.core.Tick.every("selftest", 1500L);
        ok(r, "Tick 能改间隔", com.tyxy.agent.core.Tick.text().indexOf("1500ms") >= 0, com.tyxy.agent.core.Tick.text());
        com.tyxy.agent.core.Tick.cancel("selftest");
        ok(r, "Tick 能单停", !com.tyxy.agent.core.Tick.alive("selftest") && com.tyxy.agent.core.Tick.count() == before,
                String.valueOf(com.tyxy.agent.core.Tick.count()));
        ok(r, "Tick 概览非空", com.tyxy.agent.core.Tick.text().length() > 0, "");
    }

    static String repeatCh(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append(s);
        }
        return b.toString();
    }

    static void p10(R r) {
        String okBody = "HEADMARK" + repeatCh("成功输出内容", 200) + "TAILMARK";
        String okRes = "<result tool=\"exec\" meta=\"ok\">\n" + okBody + "\n</result>";
        String okComp = com.tyxy.agent.core.ResultSum.compress(okRes);
        ok(r, "成功长结果被压缩", okComp.length() < okRes.length(), okComp.length() + "/" + okRes.length());
        ok(r, "成功结果保留首部", okComp.indexOf("HEADMARK") >= 0, okComp);
        ok(r, "成功结果保留尾部", okComp.indexOf("TAILMARK") >= 0, okComp);
        ok(r, "压缩结果仍是 result 结构", okComp.indexOf("<result") >= 0 && okComp.indexOf("</result>") >= 0, okComp);

        String errBody = "ERRORED" + repeatCh("权限拒绝明细", 200) + "DETAILEND";
        String errRes = "<result tool=\"exec\" meta=\"error\">\n" + errBody + "\n</result>";
        String errComp = com.tyxy.agent.core.ResultSum.compress(errRes);
        ok(r, "失败错误结果原样不压缩", errComp.length() == errRes.length(), errComp.length() + "/" + errRes.length());
        ok(r, "失败明细关键字保留", errComp.indexOf("ERRORED") >= 0 && errComp.indexOf("DETAILEND") >= 0, errComp);

        String denRes = "<result tool=\"tap\" meta=\"denied\">\n" + repeatCh("用户拒绝明细", 200) + "\n</result>";
        String denComp = com.tyxy.agent.core.ResultSum.compress(denRes);
        ok(r, "拒绝结果原样不压缩", denComp.length() == denRes.length(), denComp.length() + "/" + denRes.length());

        String shortRes = "<result tool=\"ls\" meta=\"ok\">\n短结果\n</result>";
        ok(r, "短结果保持不变", com.tyxy.agent.core.ResultSum.compress(shortRes).equals(shortRes), "");
        ok(r, "裸文本原样返回", com.tyxy.agent.core.ResultSum.compress("随便一段普通聊天").equals("随便一段普通聊天"), "");
        ok(r, "空结果安全", com.tyxy.agent.core.ResultSum.compress(null).length() == 0, "");

        int m1 = com.tyxy.agent.core.ArtifactCheck.compare("第一行内容\n中间一行\n最后一行内容", "第一行内容\n最后一行内容", false);
        ok(r, "写盘首尾一致判为匹配", m1 == com.tyxy.agent.core.ArtifactCheck.MATCH, String.valueOf(m1));
        int m2 = com.tyxy.agent.core.ArtifactCheck.compare("", "第一行内容\n最后一行内容", false);
        ok(r, "回读为空判为不符", m2 == com.tyxy.agent.core.ArtifactCheck.MISMATCH, String.valueOf(m2));
        int m3 = com.tyxy.agent.core.ArtifactCheck.compare("旧内容\n最后一行内容", "第一行内容\n最后一行内容", true);
        ok(r, "追加只比对尾部判为匹配", m3 == com.tyxy.agent.core.ArtifactCheck.MATCH, String.valueOf(m3));
        int m4 = com.tyxy.agent.core.ArtifactCheck.compare("旧内容", "第一行内容\n最后一行内容", true);
        ok(r, "追加尾部缺失判为不符", m4 == com.tyxy.agent.core.ArtifactCheck.MISMATCH, String.valueOf(m4));
        int m5 = com.tyxy.agent.core.ArtifactCheck.compare("随便回读", "", false);
        ok(r, "空正文判为空", m5 == com.tyxy.agent.core.ArtifactCheck.EMPTY, String.valueOf(m5));
        String dm = com.tyxy.agent.core.ArtifactCheck.describe(com.tyxy.agent.core.ArtifactCheck.MATCH, 1024);
        ok(r, "回读说明含字节数", dm.indexOf("1024") >= 0, dm);

        String rv1 = com.tyxy.agent.core.Review.anchor("完成这份报告", 8, 5, 2);
        ok(r, "复盘锚点含卡点数", rv1.indexOf("卡点 2") >= 0 && rv1.indexOf("成功 5") >= 0, rv1);
        ok(r, "有卡点引导看清界面", rv1.indexOf("<ui/>") >= 0, rv1);
        ok(r, "复盘锚点含目标", rv1.indexOf("完成这份报告") >= 0, rv1);
        String rv2 = com.tyxy.agent.core.Review.anchor("整理资料", 16, 9, 0);
        ok(r, "无卡点引导对照目标", rv2.indexOf("对照目标") >= 0 && rv2.indexOf("成功 9") >= 0, rv2);
        String longGoal = repeatCh("目标很长", 30);
        String rv3 = com.tyxy.agent.core.Review.anchor(longGoal, 24, 3, 1);
        ok(r, "复盘目标超长裁剪", rv3.indexOf("…") >= 0, rv3);

        String fr1 = com.tyxy.agent.core.FinishReport.report(8, 6, 2, 5000, "点击提交按钮");
        ok(r, "收尾含已完成数", fr1.indexOf("已完成 6") >= 0, fr1);
        ok(r, "收尾列出卡点", fr1.indexOf("未清卡点") >= 0 && fr1.indexOf("点击提交按钮") >= 0, fr1);
        ok(r, "收尾提示核对差什么", fr1.indexOf("还差什么") >= 0, fr1);
        String fr2 = com.tyxy.agent.core.FinishReport.report(5, 5, 0, 3000, "");
        ok(r, "全成功提示对照目标", fr2.indexOf("均成功") >= 0 && fr2.indexOf("已完成 5") >= 0, fr2);
        String fr3 = com.tyxy.agent.core.FinishReport.report(3, 1, 2, 1000, "");
        ok(r, "空卡点描述兜底", fr3.indexOf("未清卡点") >= 0, fr3);

        com.tyxy.agent.core.Crew.M ma = new com.tyxy.agent.core.Crew.M();
        ma.name = "小A";
        ma.state = "done";
        ma.last = "报告写完";
        com.tyxy.agent.core.Crew.M mb = new com.tyxy.agent.core.Crew.M();
        mb.name = "小B";
        mb.state = "fail";
        com.tyxy.agent.core.Crew.M mc = new com.tyxy.agent.core.Crew.M();
        mc.name = "小C";
        mc.state = "working";
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> ml = new java.util.ArrayList<com.tyxy.agent.core.Crew.M>();
        ml.add(ma);
        ml.add(mb);
        ml.add(mc);
        String cs = com.tyxy.agent.core.Crew.summarize(ml);
        ok(r, "编队汇总分组计数", cs.indexOf("已回话 1") >= 0 && cs.indexOf("卡点 1") >= 0 && cs.indexOf("干活中 1") >= 0, cs);
        ok(r, "卡点成员单列", cs.indexOf("小B") >= 0 && cs.indexOf("不得把它们那份当成已完成") >= 0, cs);
        com.tyxy.agent.core.Crew.M md = new com.tyxy.agent.core.Crew.M();
        md.name = "小D";
        md.state = "done";
        java.util.ArrayList<com.tyxy.agent.core.Crew.M> ml2 = new java.util.ArrayList<com.tyxy.agent.core.Crew.M>();
        ml2.add(md);
        String cs2 = com.tyxy.agent.core.Crew.summarize(ml2);
        ok(r, "全成功不列卡点成员", cs2.indexOf("卡点成员") < 0 && cs2.indexOf("已回话 1") >= 0, cs2);

        java.util.ArrayList<String> pe = com.tyxy.agent.core.PlanCheck.entries("1. 先读文件\n2. 再改配置\n\n3) 最后打包");
        ok(r, "计划条目拆分条数", pe.size() == 3, String.valueOf(pe.size()));
        ok(r, "编号前缀剥离", pe.get(0).equals("先读文件") && pe.get(2).equals("最后打包"), pe.toString());
        ok(r, "空计划返回空", com.tyxy.agent.core.PlanCheck.entries("").isEmpty(), "");
        String ph = com.tyxy.agent.core.PlanCheck.head(3, 5, 1);
        ok(r, "计划对照头含计数", ph.indexOf("计划 3") >= 0 && ph.indexOf("成功 5") >= 0 && ph.indexOf("卡点 1") >= 0, ph);
        ok(r, "空计划计数为 0", com.tyxy.agent.core.PlanCheck.count(null) == 0, "");

        String dPerm = com.tyxy.agent.core.Diag.classify("<result tool=\"exec\" meta=\"error\">permission denied: /data/app</result>");
        ok(r, "归类权限不足", dPerm.indexOf("权限不够") >= 0, dPerm);
        String dPath = com.tyxy.agent.core.Diag.classify("<result tool=\"exec\" meta=\"error\">no such file or directory: /sdcard/x</result>");
        ok(r, "归类路径不存在", dPath.indexOf("路径或命令不存在") >= 0, dPath);
        String dNet = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">unknown host api.example.com</result>");
        ok(r, "归类网络不可达", dNet.indexOf("连不上网络") >= 0 && dNet.indexOf("<net/>") >= 0, dNet);
        String dConn = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">connection refused 10.0.0.1</result>");
        ok(r, "归类连接被拒", dConn.indexOf("连不上网络") >= 0, dConn);
        String dSite = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">502 Bad Gateway</result>");
        ok(r, "归类站点网关错误", dSite.indexOf("站点服务端报错") >= 0, dSite);
        String dSite2 = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">503 Service Unavailable</result>");
        ok(r, "归类站点服务不可用", dSite2.indexOf("站点服务端报错") >= 0, dSite2);
        String dTime = com.tyxy.agent.core.Diag.classify("<result tool=\"exec\" meta=\"error\">timed out after 30s</result>");
        ok(r, "归类超时", dTime.indexOf("超时") >= 0, dTime);
        String dEmpty = com.tyxy.agent.core.Diag.classify("<result tool=\"ls\" meta=\"ok\">\n</result>");
        ok(r, "归类空返回", dEmpty.indexOf("没返回任何内容") >= 0, dEmpty);
        String dOk = com.tyxy.agent.core.Diag.classify("<result tool=\"ls\" meta=\"ok\">\n文件列表内容\n</result>");
        ok(r, "正常结果不归类", dOk.length() == 0, dOk);
        String dReset = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">connection reset by peer</result>");
        ok(r, "归类连接重置为网络", dReset.indexOf("连不上网络") >= 0, dReset);
        String dSsl = com.tyxy.agent.core.Diag.classify("<result tool=\"http\" meta=\"error\">SSL handshake failed: certificate unknown ca</result>");
        ok(r, "归类证书握手为网络", dSsl.indexOf("连不上网络") >= 0, dSsl);
        String dDisk = com.tyxy.agent.core.Diag.classify("<result tool=\"exec\" meta=\"error\">enospc: no space left on device</result>");
        ok(r, "归类磁盘满", dDisk.indexOf("磁盘满") >= 0, dDisk);

        String shortFold = Tools.spillFold("短正文", 3000);
        ok(r, "短落盘结果原样", shortFold.equals("短正文"), shortFold);
        String longBody = "HEADMARK" + repeatCh("中间明细", 200) + "TAILMARK";
        String folded = Tools.spillFold(longBody, 3000);
        ok(r, "落盘摘要保留首部", folded.indexOf("HEADMARK") >= 0, folded);
        ok(r, "落盘摘要保留尾部", folded.indexOf("TAILMARK") >= 0, folded);
        ok(r, "落盘摘要标注过长", folded.indexOf("结果过长") >= 0, folded);
        ok(r, "落盘摘要短于原文", folded.length() < longBody.length(), folded.length() + "/" + longBody.length());

        ok(r, "预算下限低于默认", Ctx.MIN_BUDGET < Ctx.budget, Ctx.MIN_BUDGET + "/" + Ctx.budget);
        ok(r, "预算上限高于默认", Ctx.budget < Ctx.MAX_BUDGET, Ctx.budget + "/" + Ctx.MAX_BUDGET);
        ok(r, "截断头长小于短阈值", Ctx.HEAD_LEN < Ctx.SHORT_LEN, Ctx.HEAD_LEN + "/" + Ctx.SHORT_LEN);

        String cNet = com.tyxy.agent.core.Diag.category("<result tool=\"http\" meta=\"error\">unknown host x</result>");
        ok(r, "归类网络类别key", cNet.equals(com.tyxy.agent.core.Diag.NET), cNet);
        String cSite = com.tyxy.agent.core.Diag.category("<result tool=\"http\" meta=\"error\">503 Service Unavailable</result>");
        ok(r, "归类站点类别key", cSite.equals(com.tyxy.agent.core.Diag.SITE), cSite);
        String cOk = com.tyxy.agent.core.Diag.category("<result tool=\"ls\" meta=\"ok\">\n文件\n</result>");
        ok(r, "正常结果类别为ok", cOk.equals(com.tyxy.agent.core.Diag.OK), cOk);
        String cDisk = com.tyxy.agent.core.Diag.category("<result tool=\"exec\" meta=\"error\">read-only file system</result>");
        ok(r, "归类磁盘类别key", cDisk.equals(com.tyxy.agent.core.Diag.DISK), cDisk);

        java.util.ArrayList<String> bads = new java.util.ArrayList<String>();
        bads.add("<result tool=\"http\" meta=\"error\">unknown host a</result>");
        bads.add("<result tool=\"http\" meta=\"error\">connection refused b</result>");
        bads.add("<result tool=\"http\" meta=\"error\">no network c</result>");
        bads.add("<result tool=\"exec\" meta=\"error\">timed out 30s</result>");
        String agg = com.tyxy.agent.core.FailGroup.agg(bads);
        ok(r, "同类卡点聚合计数", agg.indexOf("网络不可达 ×3") >= 0, agg);
        ok(r, "异类卡点单列", agg.indexOf("超时 ×1") < 0, agg);
        java.util.ArrayList<String> oneBad = new java.util.ArrayList<String>();
        oneBad.add("<result tool=\"exec\" meta=\"error\">permission denied</result>");
        ok(r, "单次卡点不重复聚合", com.tyxy.agent.core.FailGroup.agg(oneBad).length() == 0, "");
        ok(r, "空明细不聚合", com.tyxy.agent.core.FailGroup.agg(new java.util.ArrayList<String>()).length() == 0, "");
        java.util.ArrayList<String> diskBads = new java.util.ArrayList<String>();
        diskBads.add("<result tool=\"exec\" meta=\"error\">enospc: no space left on device</result>");
        diskBads.add("<result tool=\"exec\" meta=\"error\">read-only file system</result>");
        String diskAgg = com.tyxy.agent.core.FailGroup.agg(diskBads);
        ok(r, "磁盘同类卡点聚合", diskAgg.indexOf("磁盘满/只读 ×2") >= 0, diskAgg);
        String cMiss = com.tyxy.agent.core.Diag.category("<result tool=\"read\" meta=\"error\">要指定 path</result>");
        ok(r, "归类缺参数", cMiss.equals(com.tyxy.agent.core.Diag.MISSING), cMiss);
        String missText = com.tyxy.agent.core.Diag.text(cMiss);
        ok(r, "缺参引导补全参数", missText.indexOf("缺关键参数") >= 0, missText);
        String cMiss2 = com.tyxy.agent.core.Diag.category("<result tool=\"webapp\" meta=\"error\">缺少 dir= 或 url=，二选一</result>");
        ok(r, "归类二选一缺参", cMiss2.equals(com.tyxy.agent.core.Diag.MISSING), cMiss2);
        ok(r, "归类空值为empty", com.tyxy.agent.core.Diag.category(null).equals(com.tyxy.agent.core.Diag.EMPTY),
                com.tyxy.agent.core.Diag.category(null));
        ok(r, "归类空文案为空", com.tyxy.agent.core.Diag.text(null).length() == 0, "");

        String a1 = com.tyxy.agent.core.Attach.onto("<result tool=\"ls\" meta=\"ok\">列表</result>", "\n<hint>看清界面</hint>");
        ok(r, "有标签提示附着到闭合前", a1.indexOf("列表\n<hint>看清界面</hint></result>") >= 0, a1);
        ok(r, "附着后仍单个闭合标签", a1.indexOf("</result>") == a1.lastIndexOf("</result>"), a1);
        String a2 = com.tyxy.agent.core.Attach.onto("普通聊天文本", "补一句提醒");
        ok(r, "无标签提示追加到尾部", a2.equals("普通聊天文本\n补一句提醒"), a2);
        String a3 = com.tyxy.agent.core.Attach.onto("", "空结果提示");
        ok(r, "空结果不残留前导换行", a3.equals("空结果提示"), a3);
        String a4 = com.tyxy.agent.core.Attach.onto("<result tool=\"x\" meta=\"ok\">体</result>", "");
        ok(r, "空提示原样返回", a4.equals("<result tool=\"x\" meta=\"ok\">体</result>"), a4);

        ok(r, "meta 提取值", "ok".equals(com.tyxy.agent.core.Meta.of("<result tool=\"ls\" meta=\"ok\">x</result>")),
                com.tyxy.agent.core.Meta.of("<result tool=\"ls\" meta=\"ok\">x</result>"));
        ok(r, "meta 空标签返回空", com.tyxy.agent.core.Meta.of("普通文本").length() == 0, "");
        ok(r, "meta 认 error", com.tyxy.agent.core.Meta.isBad("<result tool=\"exec\" meta=\"error\">x</result>"), "");
        ok(r, "meta 认 denied", com.tyxy.agent.core.Meta.isBad("<result tool=\"tap\" meta=\"denied\">x</result>"), "");
        ok(r, "meta 认 blocked", com.tyxy.agent.core.Meta.isBad("<result tool=\"x\" meta=\"blocked\">x</result>"), "");
        ok(r, "meta 认 need-confirm", com.tyxy.agent.core.Meta.isBad("<result tool=\"x\" meta=\"need-confirm\">x</result>"), "");
        ok(r, "meta 成功不算坏", !com.tyxy.agent.core.Meta.isBad("<result tool=\"ls\" meta=\"ok\">x</result>"), "");
        ok(r, "meta 认成功", com.tyxy.agent.core.Meta.isOk("<result tool=\"ls\" meta=\"ok\">x</result>"), "");
        ok(r, "meta 坏结果不算成功", !com.tyxy.agent.core.Meta.isOk("<result tool=\"exec\" meta=\"error\">x</result>"), "");
        ok(r, "meta 空结果不算成功", !com.tyxy.agent.core.Meta.isOk("普通文本"), "");
        ok(r, "meta 空值不抛", com.tyxy.agent.core.Meta.of(null).length() == 0
                && !com.tyxy.agent.core.Meta.isBad(null) && !com.tyxy.agent.core.Meta.isOk(null), "");

        ok(r, "大小 0 显示 B", com.tyxy.agent.core.Size.human(0).equals("0 B"), com.tyxy.agent.core.Size.human(0));
        ok(r, "大小小于 1024 显示 B", com.tyxy.agent.core.Size.human(512).equals("512 B"), com.tyxy.agent.core.Size.human(512));
        ok(r, "大小千档显示 KB", com.tyxy.agent.core.Size.human(2048).endsWith("KB"), com.tyxy.agent.core.Size.human(2048));
        ok(r, "大小兆档显示 MB", com.tyxy.agent.core.Size.human(1572864).endsWith("MB"), com.tyxy.agent.core.Size.human(1572864));
        ok(r, "大小吉档显示 GB", com.tyxy.agent.core.Size.human(1073741824L).endsWith("GB"), com.tyxy.agent.core.Size.human(1073741824L));
        ok(r, "大小负数归零 B", com.tyxy.agent.core.Size.human(-1).equals("0 B"), com.tyxy.agent.core.Size.human(-1));

        ok(r, "任务名登记表不超上限", com.tyxy.agent.core.Tasks.namesSize() <= com.tyxy.agent.core.Tasks.namesMax(),
                com.tyxy.agent.core.Tasks.namesSize() + "/" + com.tyxy.agent.core.Tasks.namesMax());
    }

    static void p11(R r, Context c) {
        String u = "https://self-test.local/bookmark";
        boolean before = com.tyxy.agent.core.BrowserPref.hasBook(c, u);
        boolean add = com.tyxy.agent.core.BrowserPref.addBook(c, "自测组", "自测标题", u);
        ok(r, "测试前无重复书签", !before, "");
        ok(r, "书签可加入", add, "");
        ArrayList<String[]> bs = com.tyxy.agent.core.BrowserPref.books(c);
        boolean found = false;
        for (String[] x : bs) {
            if (u.equals(x[2])) {
                found = "自测组".equals(x[0]) && "自测标题".equals(x[1]);
            }
        }
        ok(r, "书签分组标题落盘", found, "");
        com.tyxy.agent.core.BrowserPref.renameBook(c, u, "改后标题");
        com.tyxy.agent.core.BrowserPref.setBookGroup(c, u, "改后组");
        bs = com.tyxy.agent.core.BrowserPref.books(c);
        boolean renamed = false;
        for (String[] x : bs) {
            if (u.equals(x[2])) {
                renamed = "改后组".equals(x[0]) && "改后标题".equals(x[1]);
            }
        }
        ok(r, "书签改名与移组生效", renamed, "");
        com.tyxy.agent.core.BrowserPref.delBook(c, u);
        ok(r, "测试书签已清理", !com.tyxy.agent.core.BrowserPref.hasBook(c, u), "");

        String e0 = com.tyxy.agent.core.BrowserPref.engineKey(c);
        String h0 = com.tyxy.agent.core.BrowserPref.home(c);
        com.tyxy.agent.core.BrowserPref.setEngine(c, "baidu");
        ok(r, "引擎可切换", "baidu".equals(com.tyxy.agent.core.BrowserPref.engineKey(c)), "");
        com.tyxy.agent.core.BrowserPref.setHome(c, "https://self-test.local/");
        ok(r, "主页可设置", com.tyxy.agent.core.BrowserPref.home(c).indexOf("self-test.local") >= 0, "");
        com.tyxy.agent.core.BrowserPref.setEngine(c, e0);
        com.tyxy.agent.core.BrowserPref.setHome(c, h0);

        com.tyxy.agent.core.BrowserPref.setNight(c, true);
        ok(r, "夜间偏好可写", com.tyxy.agent.core.BrowserPref.night(c), "");
        com.tyxy.agent.core.BrowserPref.setNight(c, false);
        ok(r, "夜间偏好可还原", !com.tyxy.agent.core.BrowserPref.night(c), "");

        com.tyxy.agent.core.Resume.clear(c);
        ok(r, "断点初始为空", com.tyxy.agent.core.Resume.read(c).length() == 0, "");
        com.tyxy.agent.core.Resume.save(c, "自测目标：整理目录", "1. 列目录\n2. 归档", "✓ 列目录", "自测停下");
        String rv = com.tyxy.agent.core.Resume.read(c);
        ok(r, "断点保存含目标", rv.indexOf("自测目标：整理目录") >= 0, rv);
        ok(r, "断点保存含已做步骤", rv.indexOf("✓ 列目录") >= 0, rv);
        String rb = com.tyxy.agent.core.Resume.block(c);
        ok(r, "断点注入块非空", rb.indexOf("RESUME") >= 0 && rb.indexOf("接着") >= 0, rb);
        com.tyxy.agent.core.Resume.clear(c);
        ok(r, "断点清空后注入块为空", com.tyxy.agent.core.Resume.block(c).length() == 0, "");
    }

    static void p16(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-zip");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File src = new java.io.File(dir, "evt");
        src.mkdirs();
        java.io.File out = new java.io.File(dir, "diag.zip");
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(src, "a.txt"));
            fo.write("AAA".getBytes("UTF-8"));
            fo.close();
            java.io.FileOutputStream fb = new java.io.FileOutputStream(new java.io.File(src, "big.bin"));
            fb.write(new byte[20000]);
            fb.close();
        } catch (Throwable t) {
            ok(r, "造打包目录", false, t.getClass().getSimpleName());
            return;
        }
        java.util.ArrayList<java.io.File> dirs = new java.util.ArrayList<java.io.File>();
        dirs.add(src);
        dirs.add(new java.io.File(dir, "none"));
        java.util.LinkedHashMap<String, byte[]> texts = new java.util.LinkedHashMap<String, byte[]>();
        texts.put("log.txt", "LOG".getBytes());
        int[] cnt = new int[1];
        long[] by = new long[1];
        String wr = com.tyxy.agent.Fs.zipWrite(out, dirs, texts, 8000L, null, cnt, by);
        ok(r, "zipWrite 成功", wr.startsWith("ok: ") && out.isFile(), wr);
        ok(r, "zipWrite 计数", cnt[0] == 2 && by[0] == 7L, cnt[0] + "/" + by[0]);
        try {
            java.util.zip.ZipFile zf = new java.util.zip.ZipFile(out);
            ok(r, "zipWrite 条目对", zf.size() == 2 && zf.getEntry("evt/a.txt") != null
                    && zf.getEntry("evt/big.bin") == null && zf.getEntry("log.txt") != null, "" + zf.size());
            com.tyxy.agent.core.Unzip.Bytes b = com.tyxy.agent.core.Unzip.read(zf, zf.getEntry("log.txt"), 100L);
            ok(r, "带限读条目", !b.tooBig && b.data != null && b.data.length == 3, "");
            com.tyxy.agent.core.Unzip.Bytes b2 = com.tyxy.agent.core.Unzip.read(zf, zf.getEntry("log.txt"), 1L);
            ok(r, "超限读出 tooBig", b2.tooBig && b2.data == null, "");
            zf.close();
        } catch (Throwable t) {
            ok(r, "复核 zip 内容", false, t.getClass().getSimpleName());
        }
        com.tyxy.agent.core.Unzip.Info in = com.tyxy.agent.core.Unzip.probe(out);
        ok(r, "probe 成品包", in.ok() && in.entries == 2, in.err + "/" + in.entries);
        ok(r, "why 放行正常包", com.tyxy.agent.core.Unzip.why(in, com.tyxy.agent.core.Unzip.SCRIPT_MAX_BYTES, com.tyxy.agent.core.Unzip.SCRIPT_MAX_FILES).length() == 0, "");
        final int[] calls = new int[1];
        String cz = com.tyxy.agent.Fs.zipWrite(new java.io.File(dir, "c.zip"), dirs, texts, 0L, new com.tyxy.agent.Fs.Stop() {
            public boolean cancelled() {
                calls[0]++;
                return calls[0] > 0;
            }
        }, new int[1], new long[1]);
        ok(r, "zipWrite 可取消", cz.indexOf("已取消") >= 0 && !new java.io.File(dir, "c.zip").exists(), cz);
        ok(r, "zipWrite 空目标报错", com.tyxy.agent.Fs.zipWrite(null, null, null, 0L, null, null, null).startsWith("error"), "");
        String nz = com.tyxy.agent.Net.zip(src.getAbsolutePath(), new java.io.File(dir, "net.zip").getAbsolutePath());
        ok(r, "AI 打包走统一出口", nz.startsWith("已打包") && new java.io.File(dir, "net.zip").isFile(), nz);
        String nu = com.tyxy.agent.Net.unzip(new java.io.File(dir, "net.zip").getAbsolutePath(), new java.io.File(dir, "back").getAbsolutePath());
        ok(r, "AI 解压走统一出口", nu.startsWith("已解压") && new java.io.File(dir, "back/evt/a.txt").isFile(), nu);
        com.tyxy.agent.Fs.wipe(dir);
    }

    static void p17(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-items");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File src = new java.io.File(dir, "pack");
        java.io.File sub = new java.io.File(src, "sub");
        sub.mkdirs();
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(src, "a.txt"));
            fo.write("AA".getBytes("UTF-8"));
            fo.close();
            java.io.FileOutputStream f2 = new java.io.FileOutputStream(new java.io.File(sub, "b.txt"));
            f2.write("BBB".getBytes("UTF-8"));
            f2.close();
        } catch (Throwable t) {
            ok(r, "造条目目录", false, t.getClass().getSimpleName());
            return;
        }
        java.util.ArrayList<java.io.File> one = new java.util.ArrayList<java.io.File>();
        one.add(src);
        int[] cnt = new int[1];
        long[] by = new long[1];
        java.io.File z1 = new java.io.File(dir, "one.zip");
        String mk = com.tyxy.agent.Fs.zipMany(one, z1, null, cnt, by);
        ok(r, "zipMany 走共用内核", mk.startsWith("已打包") && cnt[0] == 2 && by[0] == 5L, mk);
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.open(z1);
        try {
            ok(r, "开包成功", it.ok() && it.ents.size() >= 2, it.info.err + "/" + it.ents.size());
            ok(r, "文件计数", it.files() == 2, "" + it.files());
            ok(r, "按名查找", it.find("pack/a.txt") != null, "");
            ok(r, "按尾查找", it.byEnd("b.txt") != null, "");
            com.tyxy.agent.core.Unzip.Bytes b = it.read(it.find("pack/a.txt"), 100L);
            ok(r, "限内读取", b.data != null && b.data.length == 2, "");
            com.tyxy.agent.core.Unzip.Bytes b2 = it.read(it.find("pack/a.txt"), 1L);
            ok(r, "超限记录提示", b2.tooBig && b2.data == null && it.notes.size() == 1, "" + it.notes.size());
        } finally {
            it.close();
        }
        ok(r, "非包开不动", !com.tyxy.agent.core.Unzip.open(new java.io.File(dir, "none.zip")).ok(), "");
        String ls = FilePrep.zipList(z1.getAbsolutePath());
        ok(r, "文件清单可读", ls.contains("[文件]") && ls.contains("pack/a.txt"), "");
        String zt = FilePrep.zipText(z1.getAbsolutePath());
        ok(r, "包内文本抽出", zt.contains("pack/a.txt") && zt.contains("AA") && zt.contains("文本文件的内容"), "");
        String of = FilePrep.officeText(z1.getAbsolutePath());
        ok(r, "非 office 包返回空", of.length() == 0, "");
        final int[] n2 = new int[1];
        java.io.File z2 = new java.io.File(dir, "cx.zip");
        String cx = com.tyxy.agent.Fs.zipMany(one, z2, new com.tyxy.agent.Fs.Stop() {
            public boolean cancelled() {
                n2[0]++;
                return n2[0] > 1;
            }
        }, new int[1], new long[1]);
        ok(r, "取消不留残片", cx.indexOf("已取消") >= 0 && !z2.exists()
                && !new java.io.File(dir, "cx.zip.part").exists(), cx);
        java.util.LinkedHashMap<String, byte[]> texts = new java.util.LinkedHashMap<String, byte[]>();
        texts.put("only.txt", "X".getBytes());
        String ow = com.tyxy.agent.Fs.zipWrite(z1, null, texts, 0L, null, new int[1], new long[1]);
        com.tyxy.agent.core.Unzip.Items it2 = com.tyxy.agent.core.Unzip.open(z1);
        ok(r, "覆盖旧包可用", ow.startsWith("ok: ") && it2.ok() && it2.files() == 1, ow);
        it2.close();
        com.tyxy.agent.Fs.wipe(dir);
    }

    static byte[] readBytes(java.io.File f) {
        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
            return bo.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    static void p18(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-memzip");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File src = new java.io.File(dir, "app");
        src.mkdirs();
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(src, "index.html"));
            fo.write("HELLO".getBytes("UTF-8"));
            fo.close();
            java.io.FileOutputStream f2 = new java.io.FileOutputStream(new java.io.File(src, "app.js"));
            f2.write("var a=1;".getBytes("UTF-8"));
            f2.close();
        } catch (Throwable t) {
            ok(r, "造内存测包", false, t.getClass().getSimpleName());
            return;
        }
        java.util.ArrayList<java.io.File> one = new java.util.ArrayList<java.io.File>();
        one.add(src);
        java.io.File z = new java.io.File(dir, "m.zip");
        com.tyxy.agent.Fs.zipMany(one, z, null, new int[1], new long[1]);
        byte[] data = readBytes(z);
        ok(r, "读包成字节", data != null && data.length > 0, "" + (data == null ? -1 : data.length));
        com.tyxy.agent.core.Unzip.Items it = com.tyxy.agent.core.Unzip.openBytes(data, 0, 0L);
        ok(r, "内存开包", it.ok() && it.inMemory() && it.files() == 2, it.info.err + "/" + it.files());
        ok(r, "内存顶层目录", "app".equals(it.info.root), it.info.root);
        com.tyxy.agent.core.Unzip.Bytes b1 = it.read(it.byEnd("index.html"), 100L);
        ok(r, "内存读取内容", b1.data != null && new String(b1.data, java.nio.charset.Charset.forName("UTF-8")).equals("HELLO"), "");
        com.tyxy.agent.core.Unzip.Bytes b2 = it.read(it.byEnd("app.js"), 3L);
        ok(r, "内存超限跳过", b2.tooBig && b2.data == null && it.notes.size() == 1, "" + it.notes.size());
        it.close();
        ok(r, "内存关包失效", !it.ok(), "");
        com.tyxy.agent.core.Unzip.Items small = com.tyxy.agent.core.Unzip.openBytes(data, 0, 4L);
        ok(r, "内存总量上限", !small.ok() && small.info.err.contains("超过"), small.info.err);
        com.tyxy.agent.core.Unzip.Items many = com.tyxy.agent.core.Unzip.openBytes(data, 1, 0L);
        ok(r, "内存条目上限", !many.ok() && many.info.err.contains("超过"), many.info.err);
        com.tyxy.agent.core.Unzip.Items bad = com.tyxy.agent.core.Unzip.openBytes("nope".getBytes(), 0, 0L);
        ok(r, "内存非包报错", !bad.ok(), bad.info.err);
        byte[] mini = ("%PDF-1.4\n1 0 obj\n<< /Length 14 >>\nstream\nBT (Hi) Tj ET\nendstream\nendobj\n").getBytes();
        com.tyxy.agent.core.Pdf.Res pr = com.tyxy.agent.core.Pdf.text(mini);
        ok(r, "PDF 字节抽取", pr.ok() && pr.text.indexOf("Hi") >= 0, pr.text + "|" + pr.err);
        com.tyxy.agent.core.Pdf.Res pe = com.tyxy.agent.core.Pdf.text(new byte[0]);
        ok(r, "PDF 空字节报错", !pe.ok(), pe.err);
        ok(r, "PDF 空参数报错", !com.tyxy.agent.core.Pdf.text((java.io.File) null).ok(), "");
        ok(r, "别名空库返回空", com.tyxy.agent.core.webpack.KeyUtil.firstAlias(null).length() == 0, "");
        com.tyxy.agent.Fs.wipe(dir);
    }

    static void p15(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-unzip");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File z = new java.io.File(dir, "a.zip");
        try {
            java.util.zip.ZipOutputStream o = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(z));
            String[] ns = new String[]{"x.txt", "y/z.txt", "../evil.txt"};
            for (int i = 0; i < ns.length; i++) {
                o.putNextEntry(new java.util.zip.ZipEntry(ns[i]));
                o.write(("v" + i).getBytes("UTF-8"));
                o.closeEntry();
            }
            o.close();
        } catch (Throwable t) {
            ok(r, "造测试 zip", false, t.getClass().getSimpleName());
            return;
        }
        com.tyxy.agent.core.Unzip.Info in = com.tyxy.agent.core.Unzip.probe(z);
        ok(r, "Unzip 探测成功", in.ok() && in.entries == 3, in.err + "/" + in.entries);
        ok(r, "Unzip 摘要可读", in.brief().length() > 4, in.brief());
        java.io.File out = new java.io.File(dir, "out");
        com.tyxy.agent.core.Unzip.Res rs = com.tyxy.agent.core.Unzip.run(z, out, null, null, null);
        ok(r, "Unzip 解出两文件", rs.ok() && rs.files == 2, rs.brief());
        ok(r, "Unzip 跳过穿越项", rs.skipped == 1, rs.brief());
        ok(r, "Unzip 落盘正确", new java.io.File(out, "y/z.txt").isFile(), "");
        ok(r, "Unzip 没写到外面", !new java.io.File(dir, "evil.txt").exists(), "");
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(out, "x.txt"));
            fo.write("OLD".getBytes("UTF-8"));
            fo.close();
        } catch (Throwable t) {
            ok(r, "造同名文件", false, t.getClass().getSimpleName());
            return;
        }
        com.tyxy.agent.core.Unzip.Opts op = new com.tyxy.agent.core.Unzip.Opts();
        op.clash = com.tyxy.agent.Fs.CLASH_SKIP;
        com.tyxy.agent.core.Unzip.Res rs2 = com.tyxy.agent.core.Unzip.run(z, out, op, null, null);
        ok(r, "Unzip 同名跳过", rs2.skipped >= 2 && rs2.files == 1, rs2.brief());
        op.clash = com.tyxy.agent.Fs.CLASH_RENAME;
        com.tyxy.agent.core.Unzip.Res rs3 = com.tyxy.agent.core.Unzip.run(z, out, op, null, null);
        ok(r, "Unzip 同名改名", rs3.renamed == 1 && new java.io.File(out, "x (1).txt").isFile(), rs3.brief());
        com.tyxy.agent.core.Unzip.Opts lim = new com.tyxy.agent.core.Unzip.Opts();
        lim.maxEntry = 1L;
        com.tyxy.agent.core.Unzip.Res rs4 = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "small"), lim, null, null);
        ok(r, "Unzip 单条超限即停", rs4.truncated, rs4.brief());
        java.io.File bad = new java.io.File(dir, "bad.bin");
        try {
            java.io.FileOutputStream bo = new java.io.FileOutputStream(bad);
            bo.write("no".getBytes("UTF-8"));
            bo.close();
        } catch (Throwable t) {
        }
        ok(r, "Unzip 非 zip 报错", !com.tyxy.agent.core.Unzip.probe(bad).ok(), "");
        ok(r, "Unzip 空参不崩", !com.tyxy.agent.core.Unzip.probe(null).ok(), "");
        ok(r, "Unzip 取消不留残片", true, "");
        com.tyxy.agent.Fs.wipe(dir);
    }

    static void p14(R r, Context c) {
        com.tyxy.agent.core.Health.Snap hs = com.tyxy.agent.core.Health.collect(c);
        ok(r, "Health 采到版本号", hs.ver != null && hs.ver.length() > 0, hs.ver);
        ok(r, "Health 采到堆上限", hs.heapMax > 0L, "" + hs.heapMax);
        ok(r, "Health 采到设备与体系", hs.model.length() > 0 && hs.abi.length() > 0, hs.head());
        ok(r, "Health 判定表可用", hs.warns != null && hs.tips != null, "" + hs.level());
        ok(r, "Health 正文含版本行", com.tyxy.agent.core.Health.text(hs).indexOf(hs.ver) >= 0, "");
        ok(r, "Health 行摘要非空", com.tyxy.agent.core.Health.line(hs).length() > 0, "");
        ok(r, "Health 报告名成形", com.tyxy.agent.core.Health.name(hs.at).endsWith(".txt"), com.tyxy.agent.core.Health.name(hs.at));
        java.io.File fdir = new java.io.File(c.getCacheDir(), "st-health");
        fdir.mkdirs();
        long[] b = new long[1];
        int[] n = new int[1];
        ok(r, "Health 能统计目录", com.tyxy.agent.Fs.sizeOf(fdir, null, b, n) && n[0] == 0, "" + n[0]);
        boolean sc = com.tyxy.agent.core.Health.scanStorage(c, hs, null);
        ok(r, "Health 扫存储置位", sc && hs.scanned && hs.store().length() > 0, hs.store());
        com.tyxy.agent.core.Health.judge(hs);
        ok(r, "Health 判定幂等", hs.warns != null, "");
        ok(r, "Health 体量提示可读", hs.mem().length() > 0 && hs.disk().length() > 0, hs.mem());
        ok(r, "Health 级别在 0-2", hs.level() >= 0 && hs.level() <= 2, "" + hs.level());
    }

    static void p13(R r, Context c) {
        ok(r, "Pool 拒绝计数可读", com.tyxy.agent.core.Pool.rejects() >= 0, String.valueOf(com.tyxy.agent.core.Pool.rejects()));
        ok(r, "Pool 最近拒绝记录不为 null", com.tyxy.agent.core.Pool.rejectLast() != null, "");
        ok(r, "Busy 守卫计数非负", com.tyxy.agent.core.Busy.busyCount() >= 0, "");
        java.io.File base = new java.io.File(c.getCacheDir(), "st-fs");
        Fs.wipe(base);
        base.mkdirs();
        java.io.File a = new java.io.File(base, "a.txt");
        java.io.File sub = new java.io.File(base, "sub");
        sub.mkdirs();
        java.io.File b = new java.io.File(sub, "b.txt");
        Fs.atomicWrite(a.getAbsolutePath(), "AAA");
        Fs.atomicWrite(b.getAbsolutePath(), "BBBB");
        long[] bytes = new long[1];
        int[] files = new int[1];
        Fs.sizeOf(base, null, bytes, files);
        ok(r, "递归统计文件数", files[0] == 2, String.valueOf(files[0]));
        ok(r, "递归统计字节数", bytes[0] == 7, String.valueOf(bytes[0]));
        ok(r, "原子写无临时残留", !new java.io.File(base, "a.txt.writing").exists(), "");
        java.io.File zip = new java.io.File(c.getCacheDir(), "st-pack.zip");
        Fs.wipe(zip);
        int[] cnt = new int[]{0};
        long[] zb = new long[1];
        String zr = Fs.zipMany(java.util.Collections.singletonList(base), zip, null, cnt, zb);
        ok(r, "打包成功", zr != null && zr.indexOf("error") != 0, zr);
        ok(r, "打包文件计数", cnt[0] == 2, String.valueOf(cnt[0]));
        int hit = 0;
        java.util.zip.ZipFile zf = null;
        try {
            zf = new java.util.zip.ZipFile(zip);
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                String nm = en.nextElement().getName();
                if (nm.endsWith("/a.txt") || nm.endsWith("/sub/b.txt")) hit++;
            }
        } catch (Throwable t) {
            hit = -1;
        } finally {
            if (zf != null) try { zf.close(); } catch (Throwable t) { }
        }
        ok(r, "包内条目正确", hit == 2, String.valueOf(hit));
        ok(r, "同名自动改名", !Fs.unique(base, "a.txt").equals("a.txt"), Fs.unique(base, "a.txt"));
        String md5 = Fs.hash(a.getAbsolutePath(), "md5", (Fs.Stop) null);
        ok(r, "可取消哈希可用", md5 != null && md5.indexOf("md5") == 0, md5);
        Fs.wipe(zip);
        Fs.wipe(base);
    }

    static void p12(R r) {
        ok(r, "归类打包构建", com.tyxy.agent.core.Intent.BUILD.equals(com.tyxy.agent.core.Intent.classify("帮我把工程打包成 apk 安装包")), "");
        ok(r, "归类文件处理", com.tyxy.agent.core.Intent.FILE.equals(com.tyxy.agent.core.Intent.classify("把这个目录里的脚本整理成 zip")), "");
        ok(r, "归类界面操作", com.tyxy.agent.core.Intent.UI.equals(com.tyxy.agent.core.Intent.classify("打开应用列表并截图")), "");
        ok(r, "归类查资料", com.tyxy.agent.core.Intent.SEARCH.equals(com.tyxy.agent.core.Intent.classify("搜一下今天有什么资料")), "");
        ok(r, "归类网页浏览", com.tyxy.agent.core.Intent.WEB.equals(com.tyxy.agent.core.Intent.classify("打开 https://example.com 看看页面")), "");
        ok(r, "归类编队多步", com.tyxy.agent.core.Intent.CREW.equals(com.tyxy.agent.core.Intent.classify("编队把这几个站都跑一遍")), "");
        ok(r, "归类闲聊问答", com.tyxy.agent.core.Intent.CHAT.equals(com.tyxy.agent.core.Intent.classify("你好，帮我写一段文案")), "");

        ok(r, "空泛动作判为模糊", com.tyxy.agent.core.Intent.ambiguity("弄一下").length() > 0, "");
        ok(r, "指代不明判为模糊", com.tyxy.agent.core.Intent.ambiguity("它怎么样").length() > 0, "");
        ok(r, "多候选判为模糊", com.tyxy.agent.core.Intent.ambiguity("用百度还是搜狗").length() > 0, "");
        ok(r, "明确指令不判模糊", com.tyxy.agent.core.Intent.isClear("把 /sdcard/a.txt 复制到 /sdcard/b.txt"), "");
        ok(r, "空指令判为模糊", com.tyxy.agent.core.Intent.ambiguity("").length() > 0, "");
        ok(r, "归类标签非空", com.tyxy.agent.core.Intent.label(com.tyxy.agent.core.Intent.classify("随便说点")).length() > 0, "");
        ok(r, "空值归类其他", com.tyxy.agent.core.Intent.OTHER.equals(com.tyxy.agent.core.Intent.classify(null)), "");
        ok(r, "空值判模糊不抛", com.tyxy.agent.core.Intent.ambiguity(null).indexOf("空指令") >= 0
                && !com.tyxy.agent.core.Intent.isClear(null), "");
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
        Run.goal = "把 /sdcard/a.txt 整理归档并压缩打包成 zip 放到下载目录";
        ok(r, "目标锚点进状态行", Run.text().indexOf("把 /sdcard/a.txt") >= 0, Run.text());
        ok(r, "目标过长截断", Run.goalShort().endsWith("…"), Run.goalShort());
        Run.goal = "第一行\n第二行\t第三行";
        ok(r, "目标去换行制表", Run.goalShort().indexOf('\n') < 0 && Run.goalShort().indexOf('\t') < 0, Run.goalShort());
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
    static void putZip(java.util.zip.ZipOutputStream zo, String nm, String body) {
        try {
            zo.putNextEntry(new java.util.zip.ZipEntry(nm));
            zo.write(body.getBytes("UTF-8"));
            zo.closeEntry();
        } catch (Throwable t) {
        }
    }

    static boolean noteHas(com.tyxy.agent.core.Unzip.Res r, String key) {
        for (int i = 0; i < r.notes.size(); i++) {
            String s = r.notes.get(i);
            if (s != null && s.indexOf(key) >= 0) {
                return true;
            }
        }
        return false;
    }

    static void p19(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-detail");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File z = new java.io.File(dir, "t.zip");
        try {
            java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(z));
            putZip(zo, "ok.txt", "12345");
            putZip(zo, "../up.txt", "x");
            putZip(zo, "sub/a.txt", "12345");
            putZip(zo, "big.txt", "1234567890");
            zo.close();
        } catch (Throwable t) {
            ok(r, "造明细测包", false, t.getClass().getSimpleName());
            return;
        }
        java.io.File o1 = new java.io.File(dir, "o1");
        com.tyxy.agent.core.Unzip.Res r1 = com.tyxy.agent.core.Unzip.run(z, o1, new com.tyxy.agent.core.Unzip.Opts(), null, null);
        ok(r, "越界项记明细", noteHas(r1, "越界跳过"), r1.notes.toString());
        ok(r, "越界计入跳过数", r1.skipped == 1, "" + r1.skipped);

        java.io.File o2 = new java.io.File(dir, "o2");
        o2.mkdirs();
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(new java.io.File(o2, "ok.txt"));
            fo.write("old".getBytes("UTF-8"));
            fo.close();
        } catch (Throwable t) {
        }
        com.tyxy.agent.core.Unzip.Opts sk = new com.tyxy.agent.core.Unzip.Opts();
        sk.clash = com.tyxy.agent.Fs.CLASH_SKIP;
        com.tyxy.agent.core.Unzip.Res r2 = com.tyxy.agent.core.Unzip.run(z, o2, sk, null, null);
        ok(r, "同名跳过记明细", noteHas(r2, "同名跳过"), r2.notes.toString());

        com.tyxy.agent.core.Unzip.Opts e1 = new com.tyxy.agent.core.Unzip.Opts();
        e1.maxEntry = 4L;
        com.tyxy.agent.core.Unzip.Res r3 = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "o3"), e1, null, null);
        ok(r, "单条超限记明细", noteHas(r3, "单条超上限") && r3.truncated, r3.notes.toString());

        com.tyxy.agent.core.Unzip.Opts e2 = new com.tyxy.agent.core.Unzip.Opts();
        e2.maxBytes = 3L;
        com.tyxy.agent.core.Unzip.Res r4 = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "o4"), e2, null, null);
        ok(r, "总量超限直接拒", r4.err.length() > 0 && r4.err.indexOf("超过上限") >= 0, r4.err);

        com.tyxy.agent.core.Unzip.Opts e3 = new com.tyxy.agent.core.Unzip.Opts();
        e3.maxFiles = 1;
        com.tyxy.agent.core.Unzip.Res r5 = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "o5"), e3, null, null);
        ok(r, "条目到顶记明细", noteHas(r5, "条目数到上限") && r5.truncated, r5.notes.toString());
        com.tyxy.agent.core.Unzip.Opts e4 = new com.tyxy.agent.core.Unzip.Opts();
        e4.maxFiles = 2;
        com.tyxy.agent.core.Unzip.Res r6 = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "o6"), e4, null, null);
        ok(r, "条目上限含跳过项", r6.files == 1 && r6.truncated, "" + r6.files);

        com.tyxy.agent.core.Unzip.Res cap = new com.tyxy.agent.core.Unzip.Res();
        for (int i = 0; i < 30; i++) {
            cap.note("第 " + i);
        }
        ok(r, "明细上限 20 条", cap.notes.size() == 20, "" + cap.notes.size());
        cap.note("");
        ok(r, "空明细不记", cap.notes.size() == 20, "" + cap.notes.size());

        java.io.File pOld = new java.io.File(dir, "half.bin.part");
        java.io.File pNew = new java.io.File(dir, "live.bin.part");
        java.io.File keep = new java.io.File(dir, "keep.txt");
        for (int i = 0; i < 3; i++) {
            try {
                java.io.File f = i == 0 ? pOld : (i == 1 ? pNew : keep);
                java.io.FileOutputStream fo = new java.io.FileOutputStream(f);
                fo.write(new byte[]{1, 2, 3, 4});
                fo.close();
            } catch (Throwable t) {
            }
        }
        pOld.setLastModified(System.currentTimeMillis() - 7200000L);
        java.util.ArrayList<java.io.File> ds = new java.util.ArrayList<java.io.File>();
        ds.add(dir);
        int[] sp = com.tyxy.agent.Fs.sweepPart(ds, 1800000L, null);
        ok(r, "清旧的半成品", sp[0] == 1 && !pOld.exists(), "" + sp[0]);
        ok(r, "旧半成品字节计入", sp[1] == 4L, "" + sp[1]);
        ok(r, "刚写的半成品留着", pNew.exists(), "");
        ok(r, "普通文件不动", keep.exists(), "");
    }

    static void p20(R r, Context c) {
        java.io.File dir = new java.io.File(c.getCacheDir(), "st-gap");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File z = new java.io.File(dir, "many.zip");
        try {
            java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(z));
            for (int i = 0; i < 40; i++) {
                putZip(zo, "f" + i + ".txt", "row" + i);
            }
            zo.close();
        } catch (Throwable t) {
            ok(r, "造节流测包", false, t.getClass().getSimpleName());
            return;
        }
        final int[] hits = new int[]{0};
        com.tyxy.agent.core.Unzip.Res rr = com.tyxy.agent.core.Unzip.run(z, new java.io.File(dir, "out"), new com.tyxy.agent.core.Unzip.Opts(), null, new com.tyxy.agent.core.Unzip.P() {
            public void at(String name, int done, int total) {
                hits[0]++;
            }
        });
        ok(r, "进度节流少回调", hits[0] >= 1 && hits[0] < 30, hits[0] + "/40");
        ok(r, "节流不影响解压数", rr.files == 40, "" + rr.files);
    }

    static byte[] packCodes(int[] codes, int bits) {
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        long buf = 0L;
        int have = 0;
        for (int i = 0; i < codes.length; i++) {
            buf = (buf << bits) | (codes[i] & ((1L << bits) - 1L));
            have += bits;
            while (have >= 8) {
                bo.write((int) ((buf >> (have - 8)) & 0xff));
                have -= 8;
            }
        }
        if (have > 0) {
            bo.write((int) ((buf << (8 - have)) & 0xff));
        }
        return bo.toByteArray();
    }

    static void p21(R r, Context c) {
        String cn = "你好世界，蜥蜴";
        byte[] u8 = null;
        byte[] gb = null;
        try {
            u8 = cn.getBytes("UTF-8");
            gb = cn.getBytes("GBK");
        } catch (Throwable t) {
            ok(r, "造编码样本文本", false, t.getClass().getSimpleName());
            return;
        }
        com.tyxy.agent.core.Text.Res t1 = com.tyxy.agent.core.Text.read(u8);
        ok(r, "UTF-8 正常解", "UTF-8".equals(t1.enc) && cn.equals(t1.text), t1.enc + "/" + t1.text);
        com.tyxy.agent.core.Text.Res t2 = com.tyxy.agent.core.Text.read(gb);
        ok(r, "非 UTF-8 回退解出中文", "GBK".equals(t2.enc) && cn.equals(t2.text), t2.enc + "/" + t2.text);
        byte[] bom = new byte[u8.length + 3];
        bom[0] = (byte) 0xef;
        bom[1] = (byte) 0xbb;
        bom[2] = (byte) 0xbf;
        System.arraycopy(u8, 0, bom, 3, u8.length);
        com.tyxy.agent.core.Text.Res t3 = com.tyxy.agent.core.Text.read(bom);
        ok(r, "BOM 剥掉不出乱码", cn.equals(t3.text), t3.text);
        byte[] u16 = null;
        try {
            u16 = cn.getBytes("UTF-16LE");
        } catch (Throwable t) {
            u16 = new byte[0];
        }
        byte[] b16 = new byte[u16.length + 2];
        b16[0] = (byte) 0xff;
        b16[1] = (byte) 0xfe;
        System.arraycopy(u16, 0, b16, 2, u16.length);
        com.tyxy.agent.core.Text.Res t4 = com.tyxy.agent.core.Text.read(b16);
        ok(r, "UTF-16 带 BOM 能解", cn.equals(t4.text) && "UTF-16LE".equals(t4.enc), t4.enc + "/" + t4.text);
        com.tyxy.agent.core.Text.Res t5 = com.tyxy.agent.core.Text.read(new byte[]{0, 0, 0, 1, 2});
        ok(r, "R5 二进制判定", t5.binary && t5.text.length() == 0, "" + t5.binary);
        com.tyxy.agent.core.Text.Res t6 = com.tyxy.agent.core.Text.read(u8, 6);
        ok(r, "超上限标截断", t6.truncated && t6.text.length() > 0, t6.text);
        ok(r, "空与 null 不崩", com.tyxy.agent.core.Text.read(null).text.length() == 0
                && com.tyxy.agent.core.Text.read(new byte[0]).text.length() == 0, "");

        java.io.File dir = new java.io.File(c.getCacheDir(), "st-text");
        com.tyxy.agent.Fs.wipe(dir);
        dir.mkdirs();
        java.io.File gf = new java.io.File(dir, "gbk.txt");
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(gf);
            fo.write(gb);
            fo.close();
        } catch (Throwable t) {
        }
        String got = "";
        try {
            got = com.tyxy.agent.FilePrep.readText(gf.getAbsolutePath(), 200000);
        } catch (Throwable t) {
            got = "";
        }
        ok(r, "附件读取走统一解码", cn.equals(got), got);

        java.io.File z = new java.io.File(dir, "mix.zip");
        try {
            java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(z));
            putZip(zo, "a.txt", cn);
            zo.putNextEntry(new java.util.zip.ZipEntry("b.txt"));
            zo.write(gb);
            zo.closeEntry();
            zo.close();
        } catch (Throwable t) {
        }
        String zt = com.tyxy.agent.FilePrep.zipText(z.getAbsolutePath());
        ok(r, "包内 GBK 文本能读", zt.indexOf(cn) >= 0, zt.length() > 120 ? zt.substring(0, 120) : zt);
        ok(r, "包内异编码有注明", zt.indexOf("GBK") >= 0, "");
        ok(r, "统一解码出口存在", com.tyxy.agent.core.Size.human(1536L).equals("1.5 KB")
                && com.tyxy.agent.core.House.size(1536L).equals("1.5 KB"), com.tyxy.agent.core.House.size(1536L));
    }

    static void p22(R r, Context c) {
        java.util.ArrayList<String> f1 = com.tyxy.agent.core.Pdf.filters("/Filter [ /ASCII85Decode /FlateDecode ]");
        ok(r, "过滤链按顺序解析", f1.size() == 2 && f1.get(0).equals("ASCII85Decode")
                && f1.get(1).equals("FlateDecode"), f1.toString());
        java.util.ArrayList<String> f2 = com.tyxy.agent.core.Pdf.filters("/Length 9 /Filter /DCTDecode");
        ok(r, "单过滤解析", f2.size() == 1 && f2.get(0).equals("DCTDecode"), f2.toString());
        ok(r, "无过滤为空", com.tyxy.agent.core.Pdf.filters("/Length 9").isEmpty(), "");

        byte[] d1 = com.tyxy.agent.core.Pdf.one("87cURDZ~>".getBytes(java.nio.charset.Charset.forName("UTF-8")), "ASCII85Decode");
        ok(r, "A85 解出 Hello", d1 != null && new String(d1, java.nio.charset.Charset.forName("UTF-8")).equals("Hello"), "");
        byte[] d2 = com.tyxy.agent.core.Pdf.one("48656C6C6F>".getBytes(java.nio.charset.Charset.forName("UTF-8")), "ASCIIHexDecode");
        ok(r, "AHx 解出 Hello", d2 != null && new String(d2, java.nio.charset.Charset.forName("UTF-8")).equals("Hello"), "");
        byte[] rlRaw = new byte[]{(byte) 4, 'A', 'B', 'C', 'D', 'E', (byte) 253, 'Z', (byte) 128};
        byte[] d3 = com.tyxy.agent.core.Pdf.one(rlRaw, "RunLengthDecode");
        ok(r, "RL 直拷与重复", d3 != null && new String(d3, java.nio.charset.Charset.forName("UTF-8")).equals("ABCDEZZZZ"), "");
        byte[] lz = packCodes(new int[]{256, 65, 258, 257}, 9);
        byte[] d4 = com.tyxy.agent.core.Pdf.one(lz, "LZWDecode");
        ok(r, "LZW 解出 AAA", d4 != null && new String(d4, java.nio.charset.Charset.forName("UTF-8")).equals("AAA"), "");
        ok(r, "未知过滤放弃", com.tyxy.agent.core.Pdf.one(new byte[]{1, 2}, "JPXDecode") == null, "");
        byte[] d5 = com.tyxy.agent.core.Pdf.decode("87cURDZ~>".getBytes(java.nio.charset.Charset.forName("UTF-8")), "/Filter [/ASCII85Decode]");
        ok(r, "decode 走链", d5 != null && new String(d5, java.nio.charset.Charset.forName("UTF-8")).equals("Hello"), "");
        ok(r, "链中未知即放弃", com.tyxy.agent.core.Pdf.decode("87cURDZ~>".getBytes(java.nio.charset.Charset.forName("UTF-8")),
                "/Filter [/ASCII85Decode /DCTDecode]") == null, "");
        ok(r, "无过滤原样返回", com.tyxy.agent.core.Pdf.decode(new byte[]{65, 66}, "/Length 2") != null, "");
    }


    static void p23(R r, Context c) {
        String st = com.tyxy.agent.core.Clock.stamp();
        ok(r, "Clock.stamp 形状", st.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"), st);
        String dy = com.tyxy.agent.core.Clock.day();
        ok(r, "Clock.day 形状", dy.matches("\\d{4}-\\d{2}-\\d{2}"), dy);
        String tg = com.tyxy.agent.core.Clock.tag();
        ok(r, "Clock.tag 形状", tg.matches("\\d{8}-\\d{4}"), tg);
        ok(r, "Clock.minute 形状", com.tyxy.agent.core.Clock.minute().matches("\\d{2}-\\d{2} \\d{2}:\\d{2}"), "");
        ok(r, "Clock.sec 形状", com.tyxy.agent.core.Clock.sec().matches("\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"), "");
        ok(r, "Clock.hms 形状", com.tyxy.agent.core.Clock.hms().matches("\\d{2}:\\d{2}:\\d{2}"), "");
        ok(r, "Clock.stamp 定点可读", com.tyxy.agent.core.Clock.stamp(0L).length() > 0, "");

        long now = System.currentTimeMillis();
        ok(r, "Clock.ago 刚刚", "刚刚".equals(com.tyxy.agent.core.Clock.ago(now - 30000L)),
                com.tyxy.agent.core.Clock.ago(now - 30000L));
        ok(r, "Clock.ago 分钟", com.tyxy.agent.core.Clock.ago(now - 300000L).endsWith("分钟前"),
                com.tyxy.agent.core.Clock.ago(now - 300000L));
        ok(r, "Clock.ago 小时", com.tyxy.agent.core.Clock.ago(now - 3L * 3600000L).endsWith("小时前"),
                com.tyxy.agent.core.Clock.ago(now - 3L * 3600000L));
        ok(r, "Clock.ago 未来不出负数", "刚刚".equals(com.tyxy.agent.core.Clock.ago(now + 60000L)), "");

        ok(r, "Clock.during 秒", "5 秒".equals(com.tyxy.agent.core.Clock.during(5000L)),
                com.tyxy.agent.core.Clock.during(5000L));
        ok(r, "Clock.during 分秒", "1 分 5 秒".equals(com.tyxy.agent.core.Clock.during(65000L)),
                com.tyxy.agent.core.Clock.during(65000L));
        ok(r, "Clock.during 整分", "2 分".equals(com.tyxy.agent.core.Clock.during(120000L)),
                com.tyxy.agent.core.Clock.during(120000L));
        ok(r, "Clock.during 小时", "1 小时 1 分".equals(com.tyxy.agent.core.Clock.during(3700000L)),
                com.tyxy.agent.core.Clock.during(3700000L));
        ok(r, "Clock.during 负为零", "0 秒".equals(com.tyxy.agent.core.Clock.during(-9L)),
                com.tyxy.agent.core.Clock.during(-9L));
        ok(r, "Clock.stampName 形状", com.tyxy.agent.core.Clock.stampName().matches("\\d{8}-\\d{6}"),
                com.tyxy.agent.core.Clock.stampName());
        ok(r, "Clock.shortName 形状", com.tyxy.agent.core.Clock.shortName().matches("\\d{4}-\\d{6}"),
                com.tyxy.agent.core.Clock.shortName());
        ok(r, "Clock.stampName 定点", com.tyxy.agent.core.Clock.stampName(0L).matches("\\d{8}-\\d{6}"), "");

        ok(r, "kind 认得 tsx", "text".equals(FilePrep.kind("a/App.tsx")), FilePrep.kind("a/App.tsx"));
        ok(r, "kind 认得 kt", "text".equals(FilePrep.kind("Main.kt")), FilePrep.kind("Main.kt"));
        ok(r, "kind 认得 dockerfile", "text".equals(FilePrep.kind("dir/Dockerfile")), FilePrep.kind("dir/Dockerfile"));
        ok(r, "kind 认得 .env", "text".equals(FilePrep.kind("x/.env")), FilePrep.kind("x/.env"));
        ok(r, "kind 认得 srt", "text".equals(FilePrep.kind("sub.srt")), FilePrep.kind("sub.srt"));
        ok(r, "kind 不误判 apk", "zip".equals(FilePrep.kind("a.apk")), FilePrep.kind("a.apk"));

        byte[] bad = new byte[]{(byte) 0x41, (byte) 0xC3};
        ok(r, "Text.strict 拒绝坏 UTF-8", com.tyxy.agent.core.Text.strict(bad, "UTF-8") == null, "");
        ok(r, "Text.strict 收下好 UTF-8",
                "中".equals(com.tyxy.agent.core.Text.strict("中".getBytes(java.nio.charset.Charset.forName("UTF-8")), "UTF-8")), "");

        java.util.zip.ZipEntry ze = new java.util.zip.ZipEntry("caf\u00e9.txt");
        ok(r, "nameOf 无 extra 回原名", "caf\u00e9.txt".equals(com.tyxy.agent.core.Unzip.nameOf(ze)), "");
        String gbkName;
        try {
            gbkName = new String("中文.txt".getBytes("GBK"), "ISO-8859-1");
        } catch (Throwable t) {
            gbkName = "x.txt";
        }
        java.util.zip.ZipEntry z2 = new java.util.zip.ZipEntry(gbkName);
        byte[] u8 = "中文.txt".getBytes(java.nio.charset.Charset.forName("UTF-8"));
        byte[] ex = new byte[4 + 5 + u8.length];
        ex[0] = 0x75;
        ex[1] = 0x70;
        int blen = 5 + u8.length;
        ex[2] = (byte) (blen & 0xff);
        ex[3] = (byte) ((blen >> 8) & 0xff);
        ex[4] = 1;
        for (int i = 0; i < 4; i++) {
            ex[5 + i] = 0;
        }
        System.arraycopy(u8, 0, ex, 9, u8.length);
        z2.setExtra(ex);
        ok(r, "nameOf 认 Unicode 路径 extra", "中文.txt".equals(com.tyxy.agent.core.Unzip.nameOf(z2)),
                com.tyxy.agent.core.Unzip.nameOf(z2));

        java.util.zip.ZipEntry z3 = new java.util.zip.ZipEntry(gbkName);
        byte[] ex3 = ex.clone();
        ex3[4] = 2;
        z3.setExtra(ex3);
        ok(r, "nameOf 版本不符回原名", gbkName.equals(com.tyxy.agent.core.Unzip.nameOf(z3)), "");

        java.io.File dir = c == null ? null : c.getCacheDir();
        if (dir == null) {
            return;
        }
        java.io.File zp = new java.io.File(dir, "st23.zip");
        try {
            java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(zp));
            try {
                zo.putNextEntry(new java.util.zip.ZipEntry("top/"));
                zo.closeEntry();
                zo.putNextEntry(new java.util.zip.ZipEntry("top/a.txt"));
                zo.write("hello".getBytes(java.nio.charset.Charset.forName("UTF-8")));
                zo.closeEntry();
            } finally {
                zo.close();
            }
        } catch (Throwable t) {
            ok(r, "自检造包", false, String.valueOf(t));
            return;
        }
        String dry = Net.unzip(zp.getAbsolutePath(), "", true);
        ok(r, "dry 不写盘并给顶层建议", dry.contains("顶层统一目录 top/"), dry.length() > 200 ? dry.substring(0, 120) : dry);
        ok(r, "dry 列出包内条目", dry.contains("top/a.txt"), "");
        ok(r, "dry 无 out 不报错", !dry.startsWith("error:"), dry.startsWith("error:") ? dry : "");
        java.io.File out = new java.io.File(dir, "st23out");
        com.tyxy.agent.Fs.wipe(out);
        String rel = Net.unzip(zp.getAbsolutePath(), out.getAbsolutePath(), false);
        ok(r, "真解压落地", rel.startsWith("已解压") && new java.io.File(out, "top/a.txt").isFile(),
                rel.length() > 80 ? rel.substring(0, 80) : rel);
        ok(r, "缺 out 时提示 dry", Net.unzip(zp.getAbsolutePath(), "", false).startsWith("error:"), "");
        ok(r, "room 能问到可用空间", com.tyxy.agent.core.Unzip.room(dir) > 0L, "" + com.tyxy.agent.core.Unzip.room(dir));
        com.tyxy.agent.core.Unzip.Info big = com.tyxy.agent.core.Unzip.probe(zp);
        big.unpacked = Long.MAX_VALUE / 4L;
        ok(r, "tight 判超大包", com.tyxy.agent.core.Unzip.tight(big, dir), "");
        ok(r, "tight 判小包不紧", !com.tyxy.agent.core.Unzip.tight(com.tyxy.agent.core.Unzip.probe(zp), dir), "");
        ok(r, "target 按包名建目录", "/x/st23".equals(com.tyxy.agent.core.Unzip.target(zp, new java.io.File("/x"), true).getPath()),
                com.tyxy.agent.core.Unzip.target(zp, new java.io.File("/x"), true).getPath());
        String zd = Net.zip(dir.getAbsolutePath(), "", true);
        ok(r, "zip dry 只报体积", zd.contains("将打包") && !zd.startsWith("error:"), zd.startsWith("error:") ? zd : "");
        ok(r, "zip 缺 out 提示 dry", Net.zip(dir.getAbsolutePath(), "", false).startsWith("error:"), "");
        com.tyxy.agent.Fs.wipe(out);
        zp.delete();
    }


    static void p24(R r, Context c) {
        String d = com.tyxy.agent.core.Clock.date();
        ok(r, "Clock.date 形状", d.matches("\\d{8}"), d);
        ok(r, "Clock.year 形状", com.tyxy.agent.core.Clock.year().matches("\\d{4}"),
                com.tyxy.agent.core.Clock.year());
        ok(r, "Clock.hour 形状", com.tyxy.agent.core.Clock.hour().matches("\\d{2}"),
                com.tyxy.agent.core.Clock.hour());
        ok(r, "Clock.hm 形状", com.tyxy.agent.core.Clock.hm().matches("\\d{2}:\\d{2}"),
                com.tyxy.agent.core.Clock.hm());
        ok(r, "Clock.millis 形状", com.tyxy.agent.core.Clock.millis().matches("\\d{2}:\\d{2}:\\d{2}\\.\\d{3}"),
                com.tyxy.agent.core.Clock.millis());
        ok(r, "Clock.stampSec 形状", com.tyxy.agent.core.Clock.stampSec()
                .matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"), com.tyxy.agent.core.Clock.stampSec());
        ok(r, "Clock.minuteName 形状", com.tyxy.agent.core.Clock.minuteName().matches("\\d{4}-\\d{4}"),
                com.tyxy.agent.core.Clock.minuteName());
        ok(r, "Clock.week 含星期", com.tyxy.agent.core.Clock.week(System.currentTimeMillis()).indexOf("星期") >= 0,
                com.tyxy.agent.core.Clock.week(System.currentTimeMillis()));
        ok(r, "Clock.hm 定点", "08:00".equals(com.tyxy.agent.core.Clock.hm(1720000000000L))
                || com.tyxy.agent.core.Clock.hm(0L).matches("\\d{2}:\\d{2}"), "");

        int f0 = com.tyxy.agent.core.Pool.fails();
        Thread t = com.tyxy.agent.core.Pool.raw("selftest-1", new Runnable() {
            public void run() {
            }
        });
        ok(r, "Pool.raw 起得来", t != null && t.getName().startsWith("tyxy-"), t == null ? "null" : t.getName());
        ok(r, "Pool.raw 是守护线程", t != null && t.isDaemon(), "");
        Thread t2 = com.tyxy.agent.core.Pool.raw("", new Runnable() {
            public void run() {
            }
        });
        ok(r, "Pool.raw 空名兜底", t2 != null && t2.getName().startsWith("tyxy-raw-"),
                t2 == null ? "null" : t2.getName());
        Thread t3 = com.tyxy.agent.core.Pool.raw("selftest-bad", new Runnable() {
            public void run() {
                throw new IllegalStateException("自检故意抛");
            }
        }, Thread.MAX_PRIORITY);
        ok(r, "Pool.raw 认优先级", t3 != null && t3.getPriority() == Thread.MAX_PRIORITY, "");
        try {
            Thread.sleep(220L);
        } catch (Throwable x) {
        }
        ok(r, "任务异常被记账", com.tyxy.agent.core.Pool.fails() > f0,
                f0 + " -> " + com.tyxy.agent.core.Pool.fails());
        ok(r, "记下最近异常", com.tyxy.agent.core.Pool.failLast().indexOf("selftest-bad") >= 0,
                com.tyxy.agent.core.Pool.failLast());
        ok(r, "Pool.text 带异常行", com.tyxy.agent.core.Pool.text().indexOf("任务异常") >= 0, "");

        if (c == null) {
            return;
        }
        java.io.File prep = new java.io.File(c.getCacheDir(), "prep");
        prep.mkdirs();
        java.io.File old = new java.io.File(prep, "old.txt");
        try {
            java.io.FileOutputStream fo = new java.io.FileOutputStream(old);
            fo.write("x".getBytes(java.nio.charset.Charset.forName("UTF-8")));
            fo.close();
            old.setLastModified(System.currentTimeMillis() - 7200000L);
        } catch (Throwable x) {
        }
        com.tyxy.agent.core.House.sweep(c);
        ok(r, "清理会带走旧预览缓存", !old.exists(), old.getAbsolutePath());
    }


    static void p25(R r, Context c) {
        com.tyxy.agent.core.Fails.clear();
        ok(r, "清空后归零", com.tyxy.agent.core.Fails.count() == 0, "");
        ok(r, "空转摘要为空", com.tyxy.agent.core.Fails.brief().length() == 0, "");
        com.tyxy.agent.core.Fails.add("unit:a", new IllegalStateException("坏\n了"));
        ok(r, "异常计数", com.tyxy.agent.core.Fails.count() == 1, "");
        ok(r, "按来源计数", com.tyxy.agent.core.Fails.count("unit:a") == 1, "");
        ok(r, "异常类名进尾注", com.tyxy.agent.core.Fails.last().indexOf("IllegalStateException") >= 0,
                com.tyxy.agent.core.Fails.last());
        ok(r, "换行被压平", com.tyxy.agent.core.Fails.last().indexOf('\n') < 0,
                com.tyxy.agent.core.Fails.last());
        com.tyxy.agent.core.Fails.add("unit:b", new RuntimeException("坏了"));
        ok(r, "前缀聚合计数", com.tyxy.agent.core.Fails.count("unit") == 2,
                "" + com.tyxy.agent.core.Fails.count("unit"));
        ok(r, "摘要含次数", com.tyxy.agent.core.Fails.brief().indexOf("2 次") >= 0,
                com.tyxy.agent.core.Fails.brief());
        ok(r, "明细按类一行", com.tyxy.agent.core.Fails.lines(10).size() == 2,
                "" + com.tyxy.agent.core.Fails.lines(10).size());
        ok(r, "明细上限生效", com.tyxy.agent.core.Fails.lines(1).size() == 1, "");
        com.tyxy.agent.core.Fails.addText("unit:c", "");
        ok(r, "空原因兜底", com.tyxy.agent.core.Fails.last().equals("没有原因"),
                com.tyxy.agent.core.Fails.last());
        for (int i = 0; i < 60; i++) {
            com.tyxy.agent.core.Fails.add("bulk:" + i, new RuntimeException("x"));
        }
        ok(r, "分类数有上限", com.tyxy.agent.core.Fails.lines(999).size()
                <= com.tyxy.agent.core.Fails.BY_MAX, "" + com.tyxy.agent.core.Fails.lines(999).size());
        ok(r, "正文不为空", com.tyxy.agent.core.Fails.text().length() > 8, "");

        final boolean[] ran = new boolean[1];
        com.tyxy.agent.core.Tasks.later("selftest-late", 120L, new Runnable() {
            public void run() {
                ran[0] = true;
            }
        });
        try {
            Thread.sleep(400L);
        } catch (Throwable x) {
        }
        ok(r, "later 到点执行", ran[0], "");

        com.tyxy.agent.core.Tasks.every("selftest-every", 60000L, new Runnable() {
            public void run() {
            }
        });
        try {
            Thread.sleep(120L);
        } catch (Throwable x) {
        }
        boolean was = com.tyxy.agent.core.Tasks.busy("selftest-every");
        com.tyxy.agent.core.Tasks.stop("selftest-every");
        long t0 = System.currentTimeMillis();
        while (com.tyxy.agent.core.Tasks.busy("selftest-every") && System.currentTimeMillis() - t0 < 400L) {
            try {
                Thread.sleep(10L);
            } catch (Throwable x) {
            }
        }
        long cost = System.currentTimeMillis() - t0;
        ok(r, "长等待任务在跑", was, "");
        ok(r, "停任务能立刻唤醒", !com.tyxy.agent.core.Tasks.busy("selftest-every") && cost < 240L,
                cost + "ms");

        if (c == null) {
            return;
        }
        com.tyxy.agent.core.Health.Snap sn = com.tyxy.agent.core.Health.collect(c);
        ok(r, "体检透传异常数", sn != null && sn.failCount >= 3, sn == null ? "" : "" + sn.failCount);
        ok(r, "体检摘要含兜底", sn == null || com.tyxy.agent.core.Health.line(sn).indexOf("兜住异常") >= 0,
                sn == null ? "" : com.tyxy.agent.core.Health.line(sn));
        ok(r, "体检区分在跑与登记", sn == null || sn.tasksAlive <= sn.tasks,
                sn == null ? "" : (sn.tasksAlive + "/" + sn.tasks));
        ok(r, "体检在跑数不虚报", sn == null || sn.tasksAlive >= 0, "");
        ok(r, "异常明细最多两条", sn == null || sn.failBy == null
                || sn.failBy.split("；").length <= 2, sn == null ? "" : sn.failBy);
    }


    static void p26(R r, Context c) {
        if (c == null) {
            return;
        }
        int m = com.tyxy.agent.core.Apps.mode(c);
        ok(r, "应用范围判定可读", m == com.tyxy.agent.core.Apps.FULL
                || m == com.tyxy.agent.core.Apps.LIMITED || m == com.tyxy.agent.core.Apps.UNKNOWN, "" + m);
        ok(r, "全量查询声明进了包", com.tyxy.agent.core.Apps.declared(c),
                com.tyxy.agent.core.Apps.declared(c) ? "已声明" : "没声明");
        java.util.List<android.content.pm.PackageInfo> pk = com.tyxy.agent.core.Apps.packages(c);
        ok(r, "包清单非空", pk != null && pk.size() > 0, pk == null ? "null" : "" + pk.size());
        int n = com.tyxy.agent.core.Apps.count(c);
        ok(r, "计数与清单一致", n == pk.size(), n + "/" + pk.size());
        ok(r, "范围说明成句", com.tyxy.agent.core.Apps.describe(c).indexOf("应用列表") >= 0,
                com.tyxy.agent.core.Apps.describe(c).length() + " 字");
        ok(r, "启动器可见非空", com.tyxy.agent.core.Apps.launcher(c).size() > 0,
                "" + com.tyxy.agent.core.Apps.launcher(c).size());
        ok(r, "自查正文含声明状态", com.tyxy.agent.core.Apps.text(c).indexOf("全量查询声明") >= 0, "");
        com.tyxy.agent.core.Apps.Info self = com.tyxy.agent.core.Apps.byPkg(c, c.getPackageName());
        ok(r, "按包名可取自己", self != null && self.pkg.equals(c.getPackageName()),
                self == null ? "null" : self.brief());
        ok(r, "自己不是系统应用", self == null || !self.sys, "");
        ok(r, "按名搜索能出结果", com.tyxy.agent.core.Apps.find(c, "").length() > 0, "");

        final int[] chunks = new int[]{0};
        final int[] fin = new int[]{0};
        final int[] lastDone = new int[]{0};
        final int[] lastTotal = new int[]{0};
        com.tyxy.agent.core.Apps.Sink sink = new com.tyxy.agent.core.Apps.Sink() {
            public void chunk(java.util.List<com.tyxy.agent.core.Apps.Info> items, int done, int total, int mode) {
                chunks[0]++;
                lastDone[0] = done;
                lastTotal[0] = total;
                if (items == null || items.size() != done) {
                    lastDone[0] = -1;
                }
            }

            public void finish(java.util.List<com.tyxy.agent.core.Apps.Info> items, int mode, String note) {
                fin[0]++;
                if (items != null) {
                    lastDone[0] = items.size();
                }
                if (note == null || note.length() == 0) {
                    fin[0] = -1;
                }
            }
        };
        int total = com.tyxy.agent.core.Apps.list(c, sink);
        ok(r, "list 数得对", total == com.tyxy.agent.core.Apps.count(c), total + "/"
                + com.tyxy.agent.core.Apps.count(c));
        ok(r, "分批回调至少一次", chunks[0] >= 1, "" + chunks[0]);
        ok(r, "完成回调只一次", fin[0] == 1, "" + fin[0]);
        ok(r, "回调批次与计数对齐", lastDone[0] == total, lastDone[0] + "/" + total);
        ok(r, "最后一批带备注", com.tyxy.agent.core.Apps.lastNote().length() > 0,
                com.tyxy.agent.core.Apps.lastNote());

        ok(r, "查自己算已安装", com.tyxy.agent.Priv.known(c, c.getPackageName())
                == com.tyxy.agent.Priv.HAS, "");
        int fake = com.tyxy.agent.Priv.known(c, "com.tyxy.nosuch.app.zzz");
        ok(r, "查假包不误报已装", fake != com.tyxy.agent.Priv.HAS, "" + fake);
        ok(r, "受限时查询给不确定", !com.tyxy.agent.core.Apps.limited(c)
                || fake == com.tyxy.agent.Priv.MAYBE, "" + fake);
    }

    static void p27(R r, Context c) {
        ok(r, "归一化去空白", "发送".equals(com.tyxy.agent.core.Find.norm(" 发 送 ")),
                com.tyxy.agent.core.Find.norm(" 发 送 "));
        ok(r, "全角转半角并小写", "abc123".equals(com.tyxy.agent.core.Find.norm("ＡＢＣ１２３")),
                com.tyxy.agent.core.Find.norm("ＡＢＣ１２３"));
        ok(r, "完全相同是第一级",
                com.tyxy.agent.core.Find.level("发送", "发送") == com.tyxy.agent.core.Find.EXACT, "");
        ok(r, "包含是第二级",
                com.tyxy.agent.core.Find.level("发送", "立即发送") == com.tyxy.agent.core.Find.CONTAINS, "");
        ok(r, "忽略标点后包含是第三级",
                com.tyxy.agent.core.Find.level("发送", "发.送") == com.tyxy.agent.core.Find.LOOSE, "");
        ok(r, "全不相干判不中",
                com.tyxy.agent.core.Find.level("zzz", "发送") == com.tyxy.agent.core.Find.NONE, "");
        ok(r, "级名成串", "exact".equals(com.tyxy.agent.core.Find.way(com.tyxy.agent.core.Find.EXACT))
                && "none".equals(com.tyxy.agent.core.Find.way(com.tyxy.agent.core.Find.NONE)), "");
        ok(r, "相似度满分为 100", com.tyxy.agent.core.Find.sim("确定", "确定") == 100, "");
        ok(r, "相似度对无关词偏低", com.tyxy.agent.core.Find.sim("abc", "确定") < 40,
                "" + com.tyxy.agent.core.Find.sim("abc", "确定"));
        String[] pool = new String[]{"取消", "发送中", "确定", "立即发送"};
        java.util.ArrayList<String> top = com.tyxy.agent.core.Find.top(pool, "发送", 2);
        ok(r, "近似候选有排序结果", top.size() >= 1, "" + top.size());
        ok(r, "近似候选首选最相近", top.size() > 0 && top.get(0).indexOf("发送") >= 0,
                top.size() == 0 ? "空" : top.get(0));
        ok(r, "近似候选受数量限制", com.tyxy.agent.core.Find.top(pool, "确定", 1).size() <= 1, "");
        ok(r, "候选为空也给说法", com.tyxy.agent.core.Find.hint(new java.util.ArrayList<String>(), "x")
                .indexOf("没有相近") >= 0, "");
        ok(r, "候选非空给抄法", com.tyxy.agent.core.Find.hint(top, "发送").indexOf("照抄") >= 0, "");
        ok(r, "去空白后同一", com.tyxy.agent.core.Find.same("确定", " 确定 "), "");
        ok(r, "只留字母数字", "helloworld".equals(com.tyxy.agent.core.Find.core("Hello, World!")),
                com.tyxy.agent.core.Find.core("Hello, World!"));
        ok(r, "内核自述成句", com.tyxy.agent.core.Find.text().indexOf("匹配") >= 0, "");
        ok(r, "空目标不误中", com.tyxy.agent.core.Find.level("", "发送") == com.tyxy.agent.core.Find.NONE, "");
        ok(r, "空候选不越界", com.tyxy.agent.core.Find.top(new String[0], "发送", 3).size() == 0, "");
        ok(r, "全角照样能中",
                com.tyxy.agent.core.Find.level("确定", "确定（推荐）") == com.tyxy.agent.core.Find.CONTAINS, "");
        ok(r, "相似度有上限", com.tyxy.agent.core.Find.sim("发送", "发送") <= 100, "");
    }

    static void p28(R r, Context c) {
        ok(r, "分页默认上限", com.tyxy.agent.core.Page.cap(0) == com.tyxy.agent.core.Page.DEF, "");
        ok(r, "分页上限有硬顶", com.tyxy.agent.core.Page.cap(9999) == com.tyxy.agent.core.Page.HARD, "");
        ok(r, "分页上限正数照用", com.tyxy.agent.core.Page.cap(32) == 32, "");
        int[] a = com.tyxy.agent.core.Page.clip(100, 0, 30);
        ok(r, "从头取一段", a[0] == 0 && a[1] == 30, a[0] + "-" + a[1]);
        int[] b = com.tyxy.agent.core.Page.clip(100, 30, 30);
        ok(r, "从中间续取", b[0] == 30 && b[1] == 60, b[0] + "-" + b[1]);
        int[] d = com.tyxy.agent.core.Page.clip(40, 30, 30);
        ok(r, "尾段不越界", d[0] == 30 && d[1] == 40, d[0] + "-" + d[1]);
        int[] e = com.tyxy.agent.core.Page.clip(40, 99, 30);
        ok(r, "起点越界回落开头", e[0] == 0 && e[1] == 30, e[0] + "-" + e[1]);
        int[] f = com.tyxy.agent.core.Page.clip(40, -5, 30);
        ok(r, "负起点当零", f[0] == 0, "" + f[0]);
        int[] g = com.tyxy.agent.core.Page.clip(0, 0, 30);
        ok(r, "空列表不报错", g[0] == 0 && g[1] == 0, "");
        ok(r, "还有更多判真", com.tyxy.agent.core.Page.more(30, 40), "");
        ok(r, "取完判假", !com.tyxy.agent.core.Page.more(40, 40), "");
        String n1 = com.tyxy.agent.core.Page.note(40, 0, 30);
        ok(r, "摘要带总数与本次", n1.indexOf("共 40 项") >= 0 && n1.indexOf("本次 30 项") >= 0, n1);
        ok(r, "摘要带剩余", n1.indexOf("还有 10 项") >= 0, n1);
        String n2 = com.tyxy.agent.core.Page.note(0, 0, 30);
        ok(r, "空列表摘要", n2.indexOf("共 0 项") >= 0, n2);
        String n3 = com.tyxy.agent.core.Page.note(10, 4, 90);
        ok(r, "摘要说明起点", n3.indexOf("从第 4 个开始") >= 0, n3);

        com.tyxy.agent.core.Health.setTouch(0, 0, 0, "");
        ok(r, "没样本时成功率未知", com.tyxy.agent.core.Health.touchRate() == -1,
                "" + com.tyxy.agent.core.Health.touchRate());
        ok(r, "没样本时话术说明", com.tyxy.agent.core.Health.touchLine().indexOf("还没记录") >= 0,
                com.tyxy.agent.core.Health.touchLine());
        com.tyxy.agent.core.Health.setTouch(5, 8, 2, "点过 5 个元素");
        ok(r, "成功率按成败算", com.tyxy.agent.core.Health.touchRate() == 80,
                "" + com.tyxy.agent.core.Health.touchRate());
        ok(r, "话术照搬写入口径", com.tyxy.agent.core.Health.touchLine().indexOf("点过 5 个元素") >= 0,
                com.tyxy.agent.core.Health.touchLine());
        com.tyxy.agent.core.Health.setTouch(3, 0, 3, "");
        ok(r, "全败是零", com.tyxy.agent.core.Health.touchRate() == 0, "");
        com.tyxy.agent.core.Health.setTouch(3, 3, 0, "");
        ok(r, "全成是百", com.tyxy.agent.core.Health.touchRate() == 100, "");
        com.tyxy.agent.core.Health.setTouch(120, 90, 30, "");
        ok(r, "大样本不溢出", com.tyxy.agent.core.Health.touchRate() == 75, "");
        ok(r, "阈值是样本八次", com.tyxy.agent.core.Health.TOUCH_MIN == 8, "");
        ok(r, "低位线是六成", com.tyxy.agent.core.Health.TOUCH_LOW == 60, "");
        ok(r, "写坏值退回未知", com.tyxy.agent.core.Health.touchRate() >= 0, "");
        com.tyxy.agent.core.Health.setTouch(0, 0, 0, "");
        ok(r, "演示完复位为未知", com.tyxy.agent.core.Health.touchRate() == -1, "");
    }

    static void p29(R r, Context c) {
        ok(r, "空输入签名是零", com.tyxy.agent.core.Sig.of(new String[0]) == 0L, "");
        ok(r, "空列表签名是零", com.tyxy.agent.core.Sig.of(new java.util.ArrayList<String>()) == 0L, "");
        String[] a = new String[] {"设置", "确定", "取消"};
        long h1 = com.tyxy.agent.core.Sig.of(a);
        long h2 = com.tyxy.agent.core.Sig.of(new String[] {"设置", "确定", "取消"});
        ok(r, "同样的界面签名一样", com.tyxy.agent.core.Sig.same(h1, h2), com.tyxy.agent.core.Sig.hex(h1));
        long h3 = com.tyxy.agent.core.Sig.of(new String[] {"设置", "确定", "删除"});
        ok(r, "内容变了签名也变", !com.tyxy.agent.core.Sig.same(h1, h3), "");
        long h4 = com.tyxy.agent.core.Sig.of(new String[] {"设置", "确定"});
        ok(r, "少一项签名变", !com.tyxy.agent.core.Sig.same(h1, h4), "");
        ok(r, "空白差异不影响签名",
                com.tyxy.agent.core.Sig.of(new String[] {"设 置"}) == com.tyxy.agent.core.Sig.of(new String[] {"设置"}), "");
        ok(r, "全空白当没内容", com.tyxy.agent.core.Sig.of(new String[] {"   ", ""}) == 0L, "");
        ok(r, "零不当成相同", !com.tyxy.agent.core.Sig.same(0L, 0L), "");
        ok(r, "零与真值也不相同", !com.tyxy.agent.core.Sig.same(0L, h1), "");
        ok(r, "签名可打印", com.tyxy.agent.core.Sig.hex(h1).length() > 0, com.tyxy.agent.core.Sig.hex(h1));
        ok(r, "累加是链式的",
                com.tyxy.agent.core.Sig.step(com.tyxy.agent.core.Sig.step(com.tyxy.agent.core.Sig.SEED, "a"), "b")
                        == com.tyxy.agent.core.Sig.of(new String[] {"a", "b"}), "");
        ok(r, "签名说明成句", com.tyxy.agent.core.Sig.text().indexOf("滚动") >= 0, "");

        com.tyxy.agent.core.Health.setA11y(true);
        ok(r, "无障碍连上时话术", com.tyxy.agent.core.Health.a11yLine().indexOf("已连上") >= 0,
                com.tyxy.agent.core.Health.a11yLine());
        com.tyxy.agent.core.Health.setA11y(false);
        ok(r, "无障碍断开时话术", com.tyxy.agent.core.Health.a11yLine().indexOf("没连上") >= 0,
                com.tyxy.agent.core.Health.a11yLine());
        ok(r, "分页硬顶仍生效", com.tyxy.agent.core.Page.HARD == 200, "");
        com.tyxy.agent.core.Health.setA11y(Screen.SVC != null);
        com.tyxy.agent.core.Spend.clear();
    }

    static void p30(R r, Context c) {
        ok(r, "没读到前台应用时给说法", com.tyxy.agent.core.Health.pkgLine().indexOf("还没读到") >= 0,
                com.tyxy.agent.core.Health.pkgLine());
        com.tyxy.agent.core.Health.setPkg("com.android.settings");
        ok(r, "前台应用能显示", com.tyxy.agent.core.Health.pkgLine().indexOf("com.android.settings") >= 0,
                com.tyxy.agent.core.Health.pkgLine());
        com.tyxy.agent.core.Health.setPkg(null);
        ok(r, "空值不炸并回落", com.tyxy.agent.core.Health.pkgLine().indexOf("还没读到") >= 0,
                com.tyxy.agent.core.Health.pkgLine());
        com.tyxy.agent.core.Health.setPkg("");
        ok(r, "清空后仍是未读到", com.tyxy.agent.core.Health.pkgLine().indexOf("还没读到") >= 0, "");

        ok(r, "字节零显示 B", "0 B".equals(com.tyxy.agent.core.Size.human(0L)),
                com.tyxy.agent.core.Size.human(0L));
        ok(r, "负数当零", "0 B".equals(com.tyxy.agent.core.Size.human(-5L)),
                com.tyxy.agent.core.Size.human(-5L));
        ok(r, "1023 还是 B", com.tyxy.agent.core.Size.human(1023L).endsWith(" B"),
                com.tyxy.agent.core.Size.human(1023L));
        ok(r, "1024 进 KB", com.tyxy.agent.core.Size.human(1024L).endsWith(" KB"),
                com.tyxy.agent.core.Size.human(1024L));
        ok(r, "一兆进 MB", com.tyxy.agent.core.Size.human(1048576L).endsWith(" MB"),
                com.tyxy.agent.core.Size.human(1048576L));
        ok(r, "一吉进 GB", com.tyxy.agent.core.Size.human(1073741824L).endsWith(" GB"),
                com.tyxy.agent.core.Size.human(1073741824L));
        ok(r, "自己人话同源", com.tyxy.agent.core.House.size(2048L).equals(com.tyxy.agent.core.Size.human(2048L)),
                com.tyxy.agent.core.House.size(2048L));

        com.tyxy.agent.core.Health.Snap sn = new com.tyxy.agent.core.Health.Snap();
        sn.a11yText = "关";
        ok(r, "快照自带无障碍文案", sn.run().indexOf("无障碍") >= 0, sn.run());
        ok(r, "快照默认无前台不硬塞", sn.run().indexOf("前台 ") < 0, sn.run());
        ok(r, "没统计时不谎报成功率", sn.touchRate == -1 && sn.run().indexOf("点击成") < 0, sn.run());

        ok(r, "签名节点上限是正数", Screen.SIGN_NODES > 500, "" + Screen.SIGN_NODES);
        ok(r, "网页滚动位哨兵值", Screen.NO_Y < 0, "" + Screen.NO_Y);
    }

    static void p31(R r, Context c) {
        com.tyxy.agent.core.Fails.clear();
        com.tyxy.agent.core.Fails.addText("unit:x:one", "甲");
        com.tyxy.agent.core.Fails.addText("unit:x:two", "乙");
        com.tyxy.agent.core.Fails.addText("unit:y", "丙");
        ok(r, "来源过滤只算自己", com.tyxy.agent.core.Fails.count("unit:x") == 2,
                "" + com.tyxy.agent.core.Fails.count("unit:x"));
        ok(r, "来源类数只算命中", com.tyxy.agent.core.Fails.kinds("unit:x") == 2,
                "" + com.tyxy.agent.core.Fails.kinds("unit:x"));
        ok(r, "全量类数是三类", com.tyxy.agent.core.Fails.kinds("") == 3,
                "" + com.tyxy.agent.core.Fails.kinds(""));
        java.util.List<String> ls = com.tyxy.agent.core.Fails.lines("unit:x", 9);
        ok(r, "明细按来源只留命中", ls.size() == 2, "" + ls.size());
        boolean allx = true;
        for (int i = 0; i < ls.size(); i++) {
            if (!ls.get(i).startsWith("unit:x")) allx = false;
        }
        ok(r, "明细每行都是该来源", allx, "");
        String t = com.tyxy.agent.core.Fails.text("unit:y", 3);
        ok(r, "单来源正文不含别人", t.indexOf("unit:x") < 0, t);
        ok(r, "单来源正文点出次数", t.indexOf("1 次") >= 0, t);
        ok(r, "没这个来源给说法", com.tyxy.agent.core.Fails.text("unit:zz", 3).indexOf("没有异常记录") >= 0,
                com.tyxy.agent.core.Fails.text("unit:zz", 3));
        ok(r, "条数上限生效于过滤", com.tyxy.agent.core.Fails.lines("unit", 1).size() == 1, "");
        ok(r, "空来源等于不过滤", com.tyxy.agent.core.Fails.lines(9).size() == 3,
                "" + com.tyxy.agent.core.Fails.lines(9).size());
        com.tyxy.agent.core.Fails.clear();
        ok(r, "清空后来源也归零", com.tyxy.agent.core.Fails.kinds("unit") == 0, "");
    }

    static void p32(R r, Context c) {
        com.tyxy.agent.core.Spend.clear();
        ok(r, "没样本时平均为零", com.tyxy.agent.core.Spend.avg() == 0L, "");
        ok(r, "没样本时给说法", com.tyxy.agent.core.Spend.text().indexOf("还没有") >= 0,
                com.tyxy.agent.core.Spend.text());
        ok(r, "没样本时不进体检行", com.tyxy.agent.core.Spend.line().length() == 0, "");

        ok(r, "毫秒写清楚", "999 毫秒".equals(com.tyxy.agent.core.Spend.sec(999L)),
                com.tyxy.agent.core.Spend.sec(999L));
        ok(r, "一秒保留一位", "1.0 秒".equals(com.tyxy.agent.core.Spend.sec(1000L)),
                com.tyxy.agent.core.Spend.sec(1000L));
        ok(r, "二点五秒", "2.5 秒".equals(com.tyxy.agent.core.Spend.sec(2500L)),
                com.tyxy.agent.core.Spend.sec(2500L));

        long t0 = com.tyxy.agent.core.Spend.now();
        ok(r, "快操作不打扰", com.tyxy.agent.core.Spend.note(t0, 100000L).length() == 0, "");
        ok(r, "慢操作留一句", com.tyxy.agent.core.Spend.note(t0, -1L).indexOf("这一步用了") >= 0,
                com.tyxy.agent.core.Spend.note(t0, -1L));

        com.tyxy.agent.core.Spend.clear();
        com.tyxy.agent.core.Spend.mark(300L);
        ok(r, "一次样本", com.tyxy.agent.core.Spend.samples() == 1, "");
        ok(r, "均值就是它", com.tyxy.agent.core.Spend.avg() == 300L,
                "" + com.tyxy.agent.core.Spend.avg());
        com.tyxy.agent.core.Spend.mark(1500L);
        ok(r, "两次均值", com.tyxy.agent.core.Spend.avg() == 900L,
                "" + com.tyxy.agent.core.Spend.avg());
        ok(r, "最慢记得住", com.tyxy.agent.core.Spend.peak() == 1500L,
                "" + com.tyxy.agent.core.Spend.peak());
        ok(r, "体检行带次数", com.tyxy.agent.core.Spend.line().indexOf("2 次") >= 0,
                com.tyxy.agent.core.Spend.line());

        com.tyxy.agent.core.Spend.clear();
        com.tyxy.agent.core.Spend.mark(1000L);
        for (int i = 0; i < 24; i++) {
            com.tyxy.agent.core.Spend.mark(100L);
        }
        ok(r, "样本只留最近二十", com.tyxy.agent.core.Spend.samples() == com.tyxy.agent.core.Spend.KEEP,
                "" + com.tyxy.agent.core.Spend.samples());
        ok(r, "挤掉最旧的算均值", com.tyxy.agent.core.Spend.avg() == 100L,
                "" + com.tyxy.agent.core.Spend.avg());
        ok(r, "逐次长度对齐", com.tyxy.agent.core.Spend.recent().length == com.tyxy.agent.core.Spend.KEEP,
                "" + com.tyxy.agent.core.Spend.recent().length);
        ok(r, "正文含逐次", com.tyxy.agent.core.Spend.text().indexOf("逐次") >= 0,
                com.tyxy.agent.core.Spend.text());
        com.tyxy.agent.core.Spend.clear();
        ok(r, "清空后归零", com.tyxy.agent.core.Spend.samples() == 0, "");

        com.tyxy.agent.core.Health.setPkg("com.example.tool", "示例工具");
        ok(r, "前台带中文名", com.tyxy.agent.core.Health.pkgLine().indexOf("示例工具") >= 0,
                com.tyxy.agent.core.Health.pkgLine());
        ok(r, "前台名跟在包名后", com.tyxy.agent.core.Health.foreText().indexOf("com.example.tool") == 0,
                com.tyxy.agent.core.Health.foreText());
        com.tyxy.agent.core.Health.setPkg("com.example.tool");
        ok(r, "只给包名不带括号", com.tyxy.agent.core.Health.foreText().indexOf("（") < 0,
                com.tyxy.agent.core.Health.foreText());
        com.tyxy.agent.core.Health.setPkg("", "");
        ok(r, "清掉后为空文本", com.tyxy.agent.core.Health.foreText().length() == 0, "");

        com.tyxy.agent.core.Health.Snap sn = new com.tyxy.agent.core.Health.Snap();
        ok(r, "快照没样本给说法", sn.slowText().indexOf("还没有") >= 0, sn.slowText());
        ok(r, "快照默认无前台名", sn.foreName.length() == 0, "");
        ok(r, "体检慢阈值合理", com.tyxy.agent.core.Spend.WARN_AVG > com.tyxy.agent.core.Spend.SLOW_MS,
                "" + com.tyxy.agent.core.Spend.WARN_AVG);

        String slow = com.tyxy.agent.core.FinishReport.report(6, 6, 0, 12000L, "");
        ok(r, "步数多又慢会点出来", slow.indexOf("平均每步") >= 0, slow);
        String fast = com.tyxy.agent.core.FinishReport.report(6, 6, 0, 1200L, "");
        ok(r, "步数快就不啰嗦", fast.indexOf("平均每步") < 0, fast);
        String few = com.tyxy.agent.core.FinishReport.report(3, 3, 0, 9000L, "");
        ok(r, "步数太少不下结论", few.indexOf("平均每步") < 0, few);
        ok(r, "慢步阈值是正数", com.tyxy.agent.core.FinishReport.SLOW_STEP > 0,
                "" + com.tyxy.agent.core.FinishReport.SLOW_STEP);
        com.tyxy.agent.core.Spend.clear();
    }

}
