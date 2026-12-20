package com.tyxy.agent;

import android.content.Context;
import android.content.SharedPreferences;

public class Set {

    static final String[] KEYS = new String[]{
            "delay.min", "delay.max", "steps", "rate.mode",
            "auto.continue", "auto.start", "auto.takeover", "keep.alive",
            "confirm.touch", "confirm.risky", "font", "ball.hide",
            "chat.url", "app.chat", "home", "ua", "notes",
            "manual.full", "manual.reuse", "care", "care.splash",
            "ball.x", "ball.y", "mcp.default", "quick"
    };

    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    static boolean on(String v) {
        if (v == null) {
            return false;
        }
        String t = v.trim().toLowerCase();
        return t.equals("1") || t.equals("true") || t.equals("on") || t.equals("yes")
                || t.equals("开") || t.equals("是") || t.equals("打开") || t.equals("启用");
    }

    static String b(boolean v) {
        return v ? "true" : "false";
    }

    static String norm(String k) {
        if (k == null) {
            return "";
        }
        String t = k.trim();
        if (t.equals("delayMin") || t.equals("dmin") || t.equals("min")) {
            return "delay.min";
        }
        if (t.equals("delayMax") || t.equals("dmax") || t.equals("max")) {
            return "delay.max";
        }
        if (t.equals("maxSteps") || t.equals("step") || t.equals("maxsteps")) {
            return "steps";
        }
        if (t.equals("rateMode") || t.equals("mode") || t.equals("rate")) {
            return "rate.mode";
        }
        if (t.equals("autoContinue") || t.equals("auto") || t.equals("continue")) {
            return "auto.continue";
        }
        if (t.equals("autoStart") || t.equals("autostart")) {
            return "auto.start";
        }
        if (t.equals("autoTakeover") || t.equals("autotake") || t.equals("takeover")) {
            return "auto.takeover";
        }
        if (t.equals("keepAlive") || t.equals("keep") || t.equals("alive")) {
            return "keep.alive";
        }
        if (t.equals("confirmTouch") || t.equals("touch")) {
            return "confirm.touch";
        }
        if (t.equals("confirmRisky") || t.equals("risky")) {
            return "confirm.risky";
        }
        if (t.equals("ballhide") || t.equals("ball") || t.equals("ballHide")) {
            return "ball.hide";
        }
        if (t.equals("ballx") || t.equals("ball.x") || t.equals("球x")) {
            return "ball.x";
        }
        if (t.equals("bally") || t.equals("ball.y") || t.equals("球y")) {
            return "ball.y";
        }
        if (t.equals("chatUrl") || t.equals("url") || t.equals("chaturl")) {
            return "chat.url";
        }
        if (t.equals("appChat") || t.equals("appchat")) {
            return "app.chat";
        }
        if (t.equals("manualFull") || t.equals("manualfull") || t.equals("manual")) {
            return "manual.full";
        }
        if (t.equals("manualReuse") || t.equals("reuse")) {
            return "manual.reuse";
        }
        if (t.equals("splash") || t.equals("careSplash")) {
            return "care.splash";
        }
        if (t.equals("mcpDefault") || t.equals("mcp.default") || t.equals("mcp")) {
            return "mcp.default";
        }
        if (t.equals("quickcmds") || t.equals("quick_cmds") || t.equals("quick") || t.equals("快捷")) {
            return "quick";
        }
        return t;
    }

    static int rateMode(Context c) {
        try {
            Rate.bind(c);
            return Rate.mode();
        } catch (Throwable t) {
            return -1;
        }
    }

    public static String[] keys() {
        String[] r = new String[KEYS.length];
        for (int i = 0; i < KEYS.length; i++) {
            r[i] = KEYS[i];
        }
        return r;
    }

    public static String typeOf(String k) {
        String t = norm(k);
        if (t.equals("delay.min") || t.equals("delay.max") || t.equals("steps") || t.equals("rate.mode")
                || t.equals("font") || t.equals("ball.x") || t.equals("ball.y")) {
            return "int";
        }
        if (t.equals("auto.continue") || t.equals("auto.start") || t.equals("auto.takeover")
                || t.equals("keep.alive") || t.equals("confirm.touch") || t.equals("confirm.risky")
                || t.equals("ball.hide") || t.equals("manual.full") || t.equals("manual.reuse")
                || t.equals("care") || t.equals("care.splash")) {
            return "bool";
        }
        return "str";
    }

    public static String label(String k) {
        String t = norm(k);
        if (t.equals("delay.min")) {
            return "每步最短等待（毫秒）";
        }
        if (t.equals("delay.max")) {
            return "每步最长等待（毫秒）";
        }
        if (t.equals("steps")) {
            return "最多跑几步";
        }
        if (t.equals("rate.mode")) {
            return "节奏档 0 省额度 1 均衡 2 放开";
        }
        if (t.equals("auto.continue")) {
            return "跑完自动接着跑";
        }
        if (t.equals("auto.start")) {
            return "打开就开工";
        }
        if (t.equals("auto.takeover")) {
            return "网页卡住自动接手";
        }
        if (t.equals("keep.alive")) {
            return "后台保活";
        }
        if (t.equals("confirm.touch")) {
            return "点界面前问你";
        }
        if (t.equals("confirm.risky")) {
            return "危险命令问你";
        }
        if (t.equals("font")) {
            return "气泡字号";
        }
        if (t.equals("ball.hide")) {
            return "收起悬浮球";
        }
        if (t.equals("chat.url")) {
            return "对话页地址";
        }
        if (t.equals("app.chat")) {
            return "应用内对话标识";
        }
        if (t.equals("home")) {
            return "起始页（空=跟随站点）";
        }
        if (t.equals("ua")) {
            return "浏览器 UA（auto=自动）";
        }
        if (t.equals("notes")) {
            return "规矩（拼进给它的话）";
        }
        if (t.equals("manual.full")) {
            return "启动发完整说明书";
        }
        if (t.equals("manual.reuse")) {
            return "说明书短时间内不重发";
        }
        if (t.equals("care")) {
            return "公益卡";
        }
        if (t.equals("care.splash")) {
            return "启动页";
        }
        if (t.equals("mcp.default")) {
            return "默认 MCP 服务器";
        }
        if (t.equals("quick")) {
            return "快捷指令（| 分隔，最多 12 条）";
        }
        return t;
    }

    public static String all(Context c) {
        Cfg f = Cfg.load(c);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < KEYS.length; i++) {
            String k = KEYS[i];
            String v = one(c, k);
            if (typeOf(k).equals("bool")) {
                v = "true".equals(v) ? "开" : "关";
            }
            if (v.length() == 0) {
                v = "(空)";
            }
            if (v.length() > 60) {
                v = v.substring(0, 60) + "…";
            }
            sb.append(k).append(" = ").append(v).append("  ").append(label(k)).append("\n");
        }
        sb.append("\n改法：<setting key=\"steps\" value=\"40\"/>　单看一项：<setting key=\"steps\"/>");
        sb.append("\nMCP 重连：<mcp refresh=\"1\"/>（全部）或 <mcp refresh=\"服务器名\"/>；连工具缓存一起清掉重来：<mcp restart=\"1\"/> / <mcp restart=\"服务器名\"/>");
        return sb.toString();
    }

    public static String one(Context c, String key) {
        String k = norm(key);
        Cfg f = Cfg.load(c);
        if (k.equals("delay.min")) {
            return String.valueOf(f.delayMin);
        }
        if (k.equals("delay.max")) {
            return String.valueOf(f.delayMax);
        }
        if (k.equals("steps")) {
            return String.valueOf(f.maxSteps);
        }
        if (k.equals("rate.mode")) {
            int rm = rateMode(c);
            return rm < 0 ? "?" : String.valueOf(rm);
        }
        if (k.equals("auto.continue")) {
            return b(f.autoContinue);
        }
        if (k.equals("auto.start")) {
            return b(f.autoStart);
        }
        if (k.equals("auto.takeover")) {
            return b(f.autoTakeover);
        }
        if (k.equals("keep.alive")) {
            return b(f.keepAlive);
        }
        if (k.equals("confirm.touch")) {
            return b(f.confirmTouch);
        }
        if (k.equals("confirm.risky")) {
            return b(f.confirmRisky);
        }
        if (k.equals("font")) {
            return String.valueOf(f.font);
        }
        if (k.equals("ball.x")) {
            return String.valueOf(sp(c).getInt("ballx", -1));
        }
        if (k.equals("ball.y")) {
            return String.valueOf(sp(c).getInt("bally", -1));
        }
        if (k.equals("ball.hide")) {
            return b(sp(c).getBoolean("ballhide", false));
        }
        if (k.equals("chat.url")) {
            return f.chatUrl == null ? "" : f.chatUrl;
        }
        if (k.equals("app.chat")) {
            return f.appChat == null ? "" : f.appChat;
        }
        if (k.equals("home")) {
            return f.home == null ? "" : f.home;
        }
        if (k.equals("ua")) {
            return f.ua == null ? "" : f.ua;
        }
        if (k.equals("notes")) {
            return f.notes == null ? "" : f.notes;
        }
        if (k.equals("manual.full")) {
            return b(Manual.fullPrompt(c));
        }
        if (k.equals("manual.reuse")) {
            return b(Manual.reuse(c));
        }
        if (k.equals("care")) {
            return b(Care.on(c));
        }
        if (k.equals("care.splash")) {
            return b(Care.splashOn(c));
        }
        if (k.equals("mcp.default")) {
            return sp(c).getString("mcpDefault", "");
        }
        if (k.equals("quick")) {
            java.util.ArrayList<String> q = Quick.list(c);
            StringBuilder qb = new StringBuilder();
            for (int qi = 0; qi < q.size(); qi++) {
                if (qb.length() > 0) {
                    qb.append(" | ");
                }
                qb.append(q.get(qi));
            }
            return qb.length() == 0 ? "" : qb.toString();
        }
        if (k.length() == 0) {
            return all(c);
        }
        String sug = Tools.suggest(k);
        return "不认识这项：" + key + (sug.length() > 0 ? "。" + sug : "。不写 key 就是列全部：<setting/>");
    }

    public static String apply(Context c, String key, String val) {
        String k = norm(key);
        if (k.length() == 0) {
            return all(c);
        }
        if (k.equals("mcp.refresh") || k.equals("refresh")) {
            String t = val == null ? "" : val.trim();
            if (t.length() == 0 || t.equals("1") || t.equals("all") || t.equals("全部")) {
                return Mcp.refresh(c);
            }
            return Mcp.refreshOne(c, t);
        }
        Cfg f = Cfg.load(c);
        String v = val == null ? "" : val.trim();
        try {
            if (k.equals("delay.min")) {
                f.delayMin = Math.max(0, Math.min(8000, Integer.parseInt(v)));
                if (f.delayMax < f.delayMin) {
                    f.delayMax = f.delayMin;
                }
            } else if (k.equals("delay.max")) {
                f.delayMax = Math.max(f.delayMin, Math.min(20000, Integer.parseInt(v)));
            } else if (k.equals("steps")) {
                f.maxSteps = Math.max(1, Math.min(200, Integer.parseInt(v)));
            } else if (k.equals("rate.mode")) {
                int m = Integer.parseInt(v);
                Rate.bind(c);
                Rate.setMode(Math.max(0, Math.min(2, m)));
            } else if (k.equals("auto.continue")) {
                f.autoContinue = on(v);
            } else if (k.equals("auto.start")) {
                f.autoStart = on(v);
            } else if (k.equals("auto.takeover")) {
                f.autoTakeover = on(v);
            } else if (k.equals("keep.alive")) {
                f.keepAlive = on(v);
            } else if (k.equals("confirm.touch")) {
                f.confirmTouch = on(v);
            } else if (k.equals("confirm.risky")) {
                f.confirmRisky = on(v);
            } else if (k.equals("font")) {
                f.font = Math.max(10, Math.min(24, Integer.parseInt(v)));
            } else if (k.equals("ball.x")) {
                int bx = Integer.parseInt(v);
                if (bx < -1) {
                    bx = -1;
                }
                if (bx > 3000) {
                    bx = 3000;
                }
                sp(c).edit().putInt("ballx", bx).apply();
            } else if (k.equals("ball.y")) {
                int by = Integer.parseInt(v);
                if (by < -1) {
                    by = -1;
                }
                if (by > 3000) {
                    by = 3000;
                }
                sp(c).edit().putInt("bally", by).apply();
            } else if (k.equals("ball.hide")) {
                sp(c).edit().putBoolean("ballhide", on(v)).apply();
            } else if (k.equals("chat.url")) {
                if (v.length() > 0 && v.indexOf("/a/chat/s/") < 0) {
                    return "这个地址不会被保存：对话页只认分享出来的会话地址（路径里带 /a/chat/s/ 的那种），"
                            + "别的会被自动清掉。要留空就 value=\"\"。现在仍是：" + one(c, "chat.url");
                }
                f.chatUrl = v;
            } else if (k.equals("app.chat")) {
                f.appChat = v;
            } else if (k.equals("home")) {
                f.home = v;
            } else if (k.equals("ua")) {
                f.ua = v.length() == 0 ? Cfg.UA_AUTO : v;
            } else if (k.equals("notes")) {
                f.notes = v;
            } else if (k.equals("manual.full")) {
                Manual.setFullPrompt(c, on(v));
                Manual.clear(c);
            } else if (k.equals("manual.reuse")) {
                Manual.setReuse(c, on(v));
                Manual.clear(c);
            } else if (k.equals("care")) {
                Care.setOn(c, on(v));
            } else if (k.equals("care.splash")) {
                Care.setSplash(c, on(v));
            } else if (k.equals("mcp.default")) {
                sp(c).edit().putString("mcpDefault", v).apply();
            } else if (k.equals("quick")) {
                java.util.ArrayList<String> ql = new java.util.ArrayList<String>();
                String[] parts = v.split("\\||\\n");
                for (int qi = 0; qi < parts.length && ql.size() < 12; qi++) {
                    String qs = parts[qi].trim();
                    if (qs.length() > 0) {
                        ql.add(qs);
                    }
                }
                Quick.save(c, ql);
            } else {
                String sug = Tools.suggest(k);
                return "不认识这项：" + key + (sug.length() > 0 ? "。" + sug : "。不写 key 就是列全部：<setting/>");
            }
            f.save(c);
            if (c instanceof MainActivity) {
                ((MainActivity) c).afterSet(k);
            }
            String tail = "";
            if (k.equals("ua") || k.equals("chat.url") || k.equals("home")) {
                tail = "（下次重开页面生效；想立刻生效就 <web do=\"reload\"/>）";
            }
            return "已改：" + k + " = " + one(c, k) + (v.equals(one(c, k)) ? "" : "（已按合法范围收敛）") + tail;
        } catch (Throwable t) {
            return "改失败（" + k + "）：" + t.getMessage() + "。数字项要给整数，开关给 true/false 或 1/0。";
        }
    }
}
