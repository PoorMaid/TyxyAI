package com.tyxy.agent;

import android.content.Context;
import android.os.Build;

import java.util.ArrayList;

public class Doctor {

    static String screen(Context c) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            android.app.KeyguardManager km = (android.app.KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            boolean on = pm != null && pm.isInteractive();
            boolean lock = km != null && km.isKeyguardLocked();
            if (!on) {
                return "灭屏（点击与截图都不会生效：先 <wake sec=\"30\"/>）";
            }
            if (lock) {
                return "亮屏但锁着（有密码只能人解锁：<wake/> 只能点亮，点界面是白点）";
            }
            return "亮着并已解锁";
        } catch (Throwable t) {
            return "读不到（" + t + "）";
        }
    }

    static String ver(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName
                    + " (" + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode + ")";
        } catch (Throwable t) {
            return "?";
        }
    }

    public static String run(Context c, String fixArg) {
        String base = run(c);
        if (!Tools.onOff(fixArg)) {
            return base;
        }
        String d = fix(c);
        if (d.length() == 0) {
            return base + "\n\n自修：没有需要我动手的地方（只读检查全部通过，或问题必须由人处理）。";
        }
        return base + "\n\n自修（已自动做的事）：\n" + d;
    }

    static String cut(String s, int n) {
        if (s == null) {
            return "";
        }
        if (s.length() <= n) {
            return s;
        }
        return s.substring(0, n) + "…";
    }

    static String fix(Context c) {
        StringBuilder d = new StringBuilder();
        try {
            ArrayList<Mcp.Srv> l = Mcp.load(c);
            boolean err = false;
            for (int i = 0; i < l.size(); i++) {
                Mcp.Srv s = l.get(i);
                if (s.e != null && s.e.length() > 0) {
                    err = true;
                }
                if (NetKit.cookie(s.u).length() == 0 && Mcp.pwOf(c, s.u).length() > 0 && Mcp.localish(s.u)) {
                    boolean ok = Mcp.autoLogin(c, s.u);
                    d.append(ok ? "- MCP「" + s.n + "」用已存口令登录成功，cookie 已存到本机（以后自动带）\n"
                            : "- MCP「" + s.n + "」试过自动登录，没拿到 cookie，需要人看一眼它的登录路径\n");
                }
            }
            if (err) {
                String r = Mcp.refresh(c);
                d.append("- MCP 有错误，已重连一次：\n").append(cut(r, 500)).append("\n");
            }
        } catch (Throwable t) {
            d.append("- MCP 自修出错：" + t + "\n");
        }
        try {
            String j = js("(window.Tyxy&&window.Tyxy.sendResult)?'ok':'no'");
            if (j != null && !j.startsWith("ok") && Agent.UI != null) {
                Agent.UI.reloadPage();
                d.append("- 页面脚本不在，已重载对话页一次（草稿会自己保住）\n");
            }
        } catch (Throwable t) {
            d.append("- 页面自修出错：" + t + "\n");
        }
        return d.toString();
    }

    public static String run(Context c) {
        StringBuilder b = new StringBuilder();
        StringBuilder bad = new StringBuilder();
        StringBuilder warn = new StringBuilder();
        if (c == null) {
            return "没有上下文，体检做不了";
        }
        b.append("=== 蜥蜴 AI 全链路体检 ===\n");
        try {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            b.append("设备 ").append(Build.MODEL).append(" / Android ").append(Build.VERSION.RELEASE)
                    .append(" (SDK ").append(Build.VERSION.SDK_INT).append(") / ")
                    .append(Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "?")
                    .append(" / ").append(dm.widthPixels).append("x").append(dm.heightPixels).append("\n");
        } catch (Throwable t) {
        }
        b.append("版本 ").append(ver(c)).append(" ｜ 工具 ").append(Tools.NAMES.length).append(" 个\n");
        b.append("屏幕 ").append(screen(c)).append("\n");

        pPage(c, b, bad, warn);
        pSend(c, b, bad, warn);
        pPriv(c, b, bad, warn);
        pRate(c, b, bad, warn);
        pMcp(c, b, bad, warn);
        pStore(c, b, bad);
        pAgent(c, b, bad);
        pDoc(b, bad);

        b.append("\n结论：\n");
        ArrayList<String> acts = new ArrayList<String>();
        if (bad.length() > 0) {
            acts.add(bad.toString().trim());
        }
        if (warn.length() > 0) {
            acts.add(warn.toString().trim());
        }
        if (acts.isEmpty()) {
            b.append("一切正常，可以直接干活。");
        } else {
            int n = 1;
            for (int i = 0; i < acts.size(); i++) {
                b.append(n).append(". ").append(acts.get(i)).append("\n");
                n++;
            }
        }
        return b.toString();
    }

    static final java.util.regex.Pattern DPAIR = java.util.regex.Pattern
            .compile("\u2039(\\w+)([^\u203a]{0,200})\u203a([\\s\\S]{0,300}?)\u2039/\\1\\s*\u203a");
    static final java.util.regex.Pattern DSELF = java.util.regex.Pattern
            .compile("\u2039(\\w+)([^\u203a]{0,200})/\u203a");

    static String docAudit() {
        StringBuilder b = new StringBuilder();
        StringBuilder bad = new StringBuilder();
        pDoc(b, bad);
        return b.toString();
    }

    static void pDoc(StringBuilder b, StringBuilder bad) {
        int total = 0;
        int miss = 0;
        StringBuilder m = new StringBuilder();
        for (int i = -1; i < Docs.KEYS.length; i++) {
            String t;
            try {
                t = i < 0 ? Docs.INDEX : Docs.section(Docs.KEYS[i]);
            } catch (Throwable e) {
                continue;
            }
            if (t == null || t.length() == 0) {
                continue;
            }
            java.util.regex.Matcher pm = DPAIR.matcher(t);
            while (pm.find()) {
                String nm = pm.group(1);
                String mid = pm.group(2);
                String bd = pm.group(3);
                if (nm.equals("result") || nm.equals("hint") || nm.equals("tag")) {
                    continue;
                }
                if (mid.endsWith("/") || bd.indexOf('\u2039') >= 0) {
                    continue;
                }
                total++;
                String real = "<" + nm + mid + ">" + bd + "</" + nm + ">";
                String why = checkOne(real, nm);
                if (why.length() > 0) {
                    miss++;
                    if (miss <= 12) {
                        m.append("  · [").append(why).append("] ").append(cut(real, 90)).append("\n");
                    }
                }
            }
            java.util.regex.Matcher sm = DSELF.matcher(t);
            while (sm.find()) {
                String nm2 = sm.group(1);
                if (nm2.equals("result") || nm2.equals("hint") || nm2.equals("tag")) {
                    continue;
                }
                total++;
                String real2 = "<" + nm2 + sm.group(2) + "/>";
                String why2 = checkOne(real2, nm2);
                if (why2.length() > 0) {
                    miss++;
                    if (miss <= 12) {
                        m.append("  · [").append(why2).append("] ").append(cut(real2, 90)).append("\n");
                    }
                }
            }
        }
        if (total == 0) {
            b.append("手册 示例自检：没抽到示例\n");
            return;
        }
        if (miss == 0) {
            b.append("手册 示例自检：").append(total).append(" 条全部能被解析器认出来（说明书写法与执行器一致）\n");
            return;
        }
        b.append("手册 示例自检：").append(total).append(" 条里有 ").append(miss).append(" 条解析不出：\n").append(m);
        bad.append("手册里 " + miss + " 条示例解析不出，AI 照抄会失败 → 那几段说明要改写法。\n");
    }

    static String checkOne(String real, String want) {
        try {
            if (real.indexOf("\u2026") >= 0 || real.indexOf("...") >= 0
                    || real.indexOf("\u5c5e\u6027") >= 0 || real.indexOf("\u503c\"") >= 0
                    || real.indexOf("=\"\u503c") >= 0) {
                return "";
            }
            ArrayList<Tools.Call> l = Tools.parse(real);
            if (l == null || l.size() != 1) {
                return l == null ? "没解析" : ("解析成 " + l.size() + " 条");
            }
            Tools.Call c = l.get(0);
            if (!want.equals(c.name)) {
                return "名字对不上 " + c.name;
            }
            String body = c.body == null ? "" : c.body.trim();
            String need = needOf(want);
            if (need.equals("body")) {
                if (body.length() == 0) {
                    return "正文空了";
                }
            } else if (need.startsWith("attr:")) {
                String[] ks = need.substring(5).split(",");
                boolean any = false;
                for (int i = 0; i < ks.length; i++) {
                    if (Tools.attr(c.attrs, ks[i]).length() > 0) {
                        any = true;
                    }
                }
                if (!any) {
                    return "参数缺 " + need.substring(5);
                }
            }
            return "";
        } catch (Throwable t) {
            return "异常";
        }
    }

    static String needOf(String n) {
        if (n.equals("exec") || n.equals("write") || n.equals("type") || n.equals("say")
                || n.equals("notify") || n.equals("ask") || n.equals("plan")) {
            return "body";
        }
        if (n.equals("read") || n.equals("write") || n.equals("ls") || n.equals("mkdir")
                || n.equals("find") || n.equals("grep") || n.equals("rm") || n.equals("hash")) {
            return "attr:path,text,from";
        }
        if (n.equals("http")) {
            return "attr:url";
        }
        if (n.equals("open")) {
            return "attr:pkg,url";
        }
        if (n.equals("cp") || n.equals("mv")) {
            return "attr:from,to";
        }
        if (n.equals("tap")) {
            return "attr:x,index,text,id";
        }
        if (n.equals("key")) {
            return "attr:name";
        }
        return "";
    }

    static boolean hitOnce(String real, String want) {
        try {
            ArrayList<Tools.Call> l = Tools.parse(real);
            if (l == null || l.size() != 1) {
                return false;
            }
            return want.equals(l.get(0).name);
        } catch (Throwable t) {
            return false;
        }
    }

    static String js(String code) {
        try {
            if (Agent.UI == null) {
                return "";
            }
            return Agent.UI.jsSync(code, 1200);
        } catch (Throwable t) {
            return "";
        }
    }

    static void pPage(Context c, StringBuilder b, StringBuilder bad, StringBuilder warn) {
        String url = "";
        try {
            url = Agent.UI == null ? "" : Agent.UI.pageUrl();
        } catch (Throwable t) {
        }
        if (url.length() == 0) {
            b.append("页面 未创建（网页组件还没起来）\n");
            warn.append("网页组件没起来 → 回主界面等页面出来，或重进 App；这期间所有网页相关的工具都不可用。\n");
            return;
        }
        b.append("页面 ").append(url).append("\n");
        String p = js("(function(){try{var T=window.Tyxy;if(!T)return 'no';var p=T.probe?T.probe():null;"
                + "var o={b:String(window.__tyxyBuild||'?'),sr:(T.sendResult?1:0)};"
                + "if(p){o.i=p.input?1:0;o.l=p.login?1:0;o.g=p.gen?1:0;o.d=(p.draft==null?-1:p.draft);o.c=(p.cand?p.cand.length:0);}"
                + "return JSON.stringify(o)}catch(e){return 'err:'+e}})()");
        if (p.length() == 0) {
            b.append("  脚本：没回话（正在加载或没注入）\n");
            warn.append("页面脚本没回话 → <web do=\"reload\"/> 重载一次，等 5 秒再看 <web/>。\n");
            return;
        }
        if ("no".equals(p)) {
            b.append("  脚本：未注入（window.Tyxy 不存在）\n");
            bad.append("页面没有脚本注入 → <web do=\"reload\"/>；还不行 <panel do=\"repair\"/>，再不行重进 App。\n");
            return;
        }
        if (!p.startsWith("{")) {
            b.append("  脚本：异常 ").append(p).append("\n");
            return;
        }
        try {
            org.json.JSONObject o = new org.json.JSONObject(p);
            b.append("  脚本版本：").append(o.optString("b", "?"))
                    .append(" ｜ sendResult=").append(o.optInt("sr", 0) == 1 ? "在" : "缺").append("\n");
            if (o.optInt("sr", 0) != 1) {
                bad.append("脚本缺 sendResult → 注入不完整：<panel do=\"repair\"/>，还不行重进 App。\n");
            }
            b.append("  输入框：").append(o.optInt("i", 0) == 1 ? "有" : "找不到")
                    .append("，残留 ").append(o.optInt("d", -1)).append(" 字")
                    .append(" ｜ 生成中 ").append(o.optInt("g", 0) == 1 ? "是" : "否")
                    .append(" ｜ 登录页 ").append(o.optInt("l", 0) == 1 ? "是" : "否")
                    .append(" ｜ 发送键 ").append(o.optInt("c", 0)).append(" 个\n");
            if (o.optInt("l", 0) == 1) {
                bad.append("网页停在登录页 → 让用户登录一次，或 <web do=\"reload\"/> 后重试。\n");
            }
            if (o.optInt("i", 0) == 0 && o.optInt("sr", 0) == 1) {
                bad.append("找不到输入框 → 页面结构变了或没加载完：<web do=\"reload\"/>，5 秒后 <web/>。\n");
            }
            if (o.optInt("d", 0) > 0) {
                warn.append("输入框里残留 ").append(o.optInt("d", 0)).append(" 字 → <draft clear=\"1\"/> 清掉，否则会和下一条混起来。\n");
            }
            if (o.optInt("c", 0) == 0) {
                warn.append("找不到发送键 → <panel do=\"sendcheck\"/> 看候选按钮，或 <panel do=\"repair\"/> 重建发送态。\n");
            }
            if (o.optInt("g", 0) == 1) {
                warn.append("网页还在生成上一条回复 → 等它吐完再发，或 <stop/> 停掉当前任务。\n");
            }
        } catch (Throwable t) {
        }
    }

    static void pSend(Context c, StringBuilder b, StringBuilder bad, StringBuilder warn) {
        b.append("发送链：");
        b.append(" ｜ 上一条 ").append(Agent.lastSentText == null ? 0 : Agent.lastSentText.length()).append(" 字");
        b.append(" ｜ 看门狗 ");
        try {
            b.append(Agent.I == null ? "未初始化" : (Agent.I.running ? "在跑" : "停着"));
        } catch (Throwable t) {
            b.append("?");
        }
        b.append("\n");
    }

    static void pPriv(Context c, StringBuilder b, StringBuilder bad, StringBuilder warn) {
        boolean sz = Exec.hasShizuku();
        boolean dz = Exec.hasDhizuku();
        boolean rt = Exec.hasRoot();
        b.append("通道：root ").append(rt ? "有" : "无")
                .append(" ｜ shizuku ").append(sz ? "可用" : (Exec.szInstalled() ? "装了但没连上" : "没装"))
                .append(" ｜ dhizuku ").append(dz ? "可用" : (Exec.dzInstalled() ? "装了但没连上" : "没装"))
                .append("\n");
        String a11y = "没开";
        try {
            String v = android.provider.Settings.Secure.getString(c.getContentResolver(),
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            a11y = v != null && v.indexOf(c.getPackageName()) >= 0 ? "已开" : "没开";
        } catch (Throwable t) {
        }
        b.append("无障碍 ").append(a11y).append("\n");
        if ("没开".equals(a11y)) {
            bad.append("无障碍服务没开 → <tap>/<type>/<key>/<shot>/<ui>/<scroll> 全部用不了（点了也没反应）。"
                    + "让用户在系统「无障碍」里打开本应用，或先 <settings name=\"accessibility\"/> 把他带到那一页。\n");
        }
        String tp = Stats.tip("shizuku");
        if (tp.length() > 0) {
            warn.append(tp).append("\n");
        }
        if (!sz && !dz && !rt) {
            warn.append("三条特权通道都没通 → 只能走普通应用权限：<ui/> <tap/> <key/> <type/> <shot/> 仍可用；"
                    + "需要 shell 时先 <priv who=\"sz\"/> 申请。\n");
        }
    }

    static void pRate(Context c, StringBuilder b, StringBuilder bad, StringBuilder warn) {
        try {
            b.append("限流：模式 ").append(Rate.mode() == 0 ? "省额度" : (Rate.mode() == 1 ? "均衡" : "放开")).append(" ｜ 今日 ").append(Rate.dayCount())
                    .append("/").append(Rate.dayMax()).append(" ｜ 本小时 ").append(Rate.hourCount())
                    .append("/").append(Rate.hourMax()).append(" ｜ 冷却 ").append(Rate.pausing() ? "是" : "否").append("\n");
            if (Rate.pausing()) {
                warn.append("正在限流冷却 → 别连发，等冷却结束；<rate/> 看还剩多久。\n");
            }
        } catch (Throwable t) {
            b.append("限流：读不到（").append(t).append("）\n");
        }
    }

    static void pMcp(Context c, StringBuilder b, StringBuilder bad, StringBuilder warn) {
        try {
            ArrayList<Mcp.Srv> l = Mcp.load(c);
            int tools = Mcp.cached(c) == null ? 0 : Mcp.cached(c).length();
            b.append("MCP：").append(l.size()).append(" 台，缓存 ").append(tools).append(" 个工具");
            if (l.size() > 0) {
                b.append("，上次刷新 ").append(Mcp.age(c));
                StringBuilder ck = new StringBuilder();
                for (int i = 0; i < l.size(); i++) {
                    Mcp.Srv s = l.get(i);
                    String one = NetKit.cookie(s.u);
                    if (one.length() > 0) {
                        ck.append("[").append(s.n).append("] 有 cookie");
                    }
                }
                if (ck.length() > 0) {
                    b.append("，").append(ck);
                } else {
                    b.append("，没有任何 cookie");
                }
                StringBuilder er = new StringBuilder();
                for (int i = 0; i < l.size(); i++) {
                    Mcp.Srv s = l.get(i);
                    if (s.e != null && s.e.length() > 0) {
                        er.append("[").append(s.n).append("] ").append(s.e).append("; ");
                    }
                }
                if (er.length() > 0) {
                    b.append("，最近错误 ").append(er);
                    warn.append("MCP 有错误 → <mcp health=\"1\"/> 逐台真测一次，再按它给的处理顺序走。\n");
                }
            } else {
                b.append("（还没加服务器）");
            }
            b.append("\n");
        } catch (Throwable t) {
            b.append("MCP：读不到（").append(t).append("）\n");
        }
    }

    static void pStore(Context c, StringBuilder b, StringBuilder bad) {
        try {
            b.append("存储：App 数据 ").append(Clean.size(c));
            java.io.File sd = android.os.Environment.getExternalStorageDirectory();
            b.append(" ｜ 外置可用 ").append(sd.getUsableSpace() / 1024 / 1024 / 1024).append("GB");
            b.append(" ｜ 全文件访问 ").append(Perm.allFiles(c) ? "有" : "没有（/sdcard 读写会失败）").append("\n");
            if (!Perm.allFiles(c)) {
                bad.append("没有「所有文件访问」→ /sdcard 下读写都会失败：让用户在「存储」里授权，或用 App 私有目录。\n");
            }
        } catch (Throwable t) {
            b.append("存储：读不到（").append(t).append("）\n");
        }
    }

    static void pAgent(Context c, StringBuilder b, StringBuilder bad) {
        try {
            String w = Agent.I == null ? "代理没初始化（先点开始代理）" : Agent.I.watchText().replace("\n", " ｜ ");
            b.append("代理：").append(w).append("\n");
            String br = Stats.brief();
            if (br.length() > 0) {
                b.append("历史：").append(br).append("\n");
            }
        } catch (Throwable t) {
            b.append("代理：读不到（").append(t).append("）\n");
        }
    }
}
