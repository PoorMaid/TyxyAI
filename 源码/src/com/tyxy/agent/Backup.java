package com.tyxy.agent;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import com.tyxy.agent.core.ScriptPool;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;

public class Backup {

    public static String dump(Context c) {
        JSONObject o = new JSONObject();
        try {
            o.put("app", "tyxy-agent");
            o.put("rev", 1);
            o.put("at", System.currentTimeMillis());
            o.put("memo", Memo.read(c));
            JSONArray tp = new JSONArray();
            ArrayList<String[]> tl = Tpl.list(c);
            for (int i = 0; i < tl.size(); i++) {
                JSONObject t = new JSONObject();
                t.put("n", tl.get(i)[0]);
                t.put("t", tl.get(i)[1]);
                tp.put(t);
            }
            o.put("tpl", tp);
            JSONArray cr = new JSONArray();
            ArrayList<Cron.Item> cl = Cron.load(c);
            for (int i = 0; i < cl.size(); i++) {
                Cron.Item it = cl.get(i);
                JSONObject t = new JSONObject();
                t.put("h", it.hour);
                t.put("m", it.min);
                t.put("d", it.daily);
                t.put("e", it.enabled);
                t.put("x", it.text);
                t.put("o", it.notifyOnly);
                t.put("i", it.everyMin);
                cr.put(t);
            }
            o.put("cron", cr);
            JSONArray mp = new JSONArray();
            ArrayList<Mcp.Srv> ml = Mcp.load(c);
            for (int i = 0; i < ml.size(); i++) {
                JSONObject t = new JSONObject();
                t.put("n", ml.get(i).n);
                t.put("u", ml.get(i).u);
                t.put("h", ml.get(i).h == null ? "" : ml.get(i).h);
                mp.put(t);
            }
            o.put("mcp", mp);
            JSONArray fv = new JSONArray();
            ArrayList<String[]> fl = Cfg.favList(c);
            for (int i = 0; i < fl.size(); i++) {
                JSONObject f = new JSONObject();
                f.put("n", fl.get(i)[0]);
                f.put("h", fl.get(i)[1]);
                fv.put(f);
            }
            o.put("fav", fv);
            Cfg cf = Cfg.load(c);
            JSONObject g = new JSONObject();
            g.put("dmin", cf.delayMin);
            g.put("dmax", cf.delayMax);
            g.put("steps", cf.maxSteps);
            g.put("font", cf.font);
            g.put("ua", cf.ua == null ? "" : cf.ua);
            g.put("auto", cf.autoContinue);
            g.put("keep", cf.keepAlive);
            g.put("touch", cf.confirmTouch);
            g.put("chatUrl", cf.chatUrl == null ? "" : cf.chatUrl);
            g.put("splash", Care.splashOn(c));
            g.put("care", Care.on(c));
            g.put("reuse", Manual.reuse(c));
            o.put("set", g);
        } catch (Throwable t) {
        }
        try {
            JSONArray sc = new JSONArray();
            ArrayList<ScriptPool.Meta> sl = new ArrayList<ScriptPool.Meta>(ScriptPool.list(c));
            for (int i = 0; i < sl.size(); i++) {
                ScriptPool.Meta m = sl.get(i);
                if (m.base || m.builtin || m.official) {
                    continue;
                }
                String ag = ScriptPool.readAgent(c, m.id);
                String wc = ScriptPool.readWebcore(c, m.id);
                if ((ag == null || ag.trim().length() == 0) && (wc == null || wc.trim().length() == 0)) {
                    continue;
                }
                JSONObject j = new JSONObject();
                j.put("n", m.name == null ? "" : m.name);
                j.put("d", m.desc == null ? "" : m.desc);
                j.put("v", m.version == null ? "" : m.version);
                j.put("a", m.author == null ? "" : m.author);
                j.put("u", m.upUrl == null ? "" : m.upUrl);
                j.put("ag", ag == null ? "" : ag);
                j.put("wc", wc == null ? "" : wc);
                sc.put(j);
            }
            o.put("scripts", sc);
        } catch (Throwable t) {
        }
        return o.toString();
    }

    public static String file(Context c) {
        try {
            String nm = "蜥蜴AI-备份-"
                    + new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(new java.util.Date())
                    + ".json";
            File d = new File("/sdcard/Download");
            if (!d.exists() || !d.canWrite()) {
                d = c.getExternalFilesDir(null);
                if (d == null) {
                    d = new File(c.getFilesDir(), "备份");
                } else {
                    d = new File(d, "备份");
                }
            }
            if (!d.exists()) {
                d.mkdirs();
            }
            File t = new File(d, nm);
            FileOutputStream fo = new FileOutputStream(t);
            try {
                fo.write(dump(c).getBytes("UTF-8"));
            } finally {
                try { fo.close(); } catch (Throwable x) { }
            }
            return t.getAbsolutePath();
        } catch (Throwable t) {
            return "";
        }
    }

    public static String restore(Context c, String json) {
        if (json == null || json.trim().length() == 0) {
            return "error: 没有内容";
        }
        JSONObject o = null;
        try {
            int a = json.indexOf('{');
            int b = json.lastIndexOf('}');
            if (a < 0 || b <= a) {
                return "error: 这段不像备份（找不到 JSON）";
            }
            o = new JSONObject(json.substring(a, b + 1));
        } catch (Throwable t) {
            return "error: 解析失败 " + t.getMessage();
        }
        String rev = o.optString("app", "");
        if (!"tyxy-agent".equals(rev)) {
            return "error: 这不是蜥蜴 AI 的备份文件";
        }
        StringBuilder sb = new StringBuilder();
        int nTpl = 0;
        int nCron = 0;
        int nMCP = 0;
        try {
            String memo = o.optString("memo", "");
            if (memo.length() > 0) {
                Memo.write(c, memo);
                sb.append("· 记忆 ").append(memo.length()).append(" 字\n");
            }
        } catch (Throwable t) {
        }
        try {
            JSONArray tp = o.optJSONArray("tpl");
            for (int i = 0; tp != null && i < tp.length(); i++) {
                JSONObject t = tp.optJSONObject(i);
                if (t == null) {
                    continue;
                }
                String n = t.optString("n", "");
                String x = t.optString("t", "");
                if (n.length() > 0 && x.length() > 0) {
                    Tpl.save(c, n, x);
                    nTpl++;
                }
            }
            if (nTpl > 0) {
                sb.append("· 模板 ").append(nTpl).append(" 条\n");
            }
        } catch (Throwable t) {
        }
        try {
            JSONArray cr = o.optJSONArray("cron");
            ArrayList<Cron.Item> now = Cron.load(c);
            for (int i = 0; cr != null && i < cr.length(); i++) {
                JSONObject t = cr.optJSONObject(i);
                if (t == null) {
                    continue;
                }
                int ch = t.optInt("h", 8);
                int cm = t.optInt("m", 0);
                int ce = t.optInt("i", 0);
                String cx = t.optString("x", "");
                if (cx.length() == 0) {
                    continue;
                }
                boolean dup = false;
                for (int j = 0; j < now.size(); j++) {
                    Cron.Item q = now.get(j);
                    if (q.hour == ch && q.min == cm && q.everyMin == ce && cx.equals(q.text)) {
                        dup = true;
                        break;
                    }
                }
                if (dup) {
                    continue;
                }
                Cron.Item it = Cron.newItem();
                it.hour = ch;
                it.min = cm;
                it.everyMin = ce;
                it.daily = t.optBoolean("d", true);
                it.enabled = t.optBoolean("e", true);
                it.text = cx;
                it.notifyOnly = t.optBoolean("o", false);
                now.add(it);
                nCron++;
            }
            if (nCron > 0) {
                Cron.saveAll(c, now);
                sb.append("· 定时任务 ").append(nCron).append(" 条\n");
            }
        } catch (Throwable t) {
        }
        try {
            JSONArray mp = o.optJSONArray("mcp");
            for (int i = 0; mp != null && i < mp.length(); i++) {
                JSONObject t = mp.optJSONObject(i);
                if (t == null) {
                    continue;
                }
                String n = t.optString("n", "");
                String u = t.optString("u", "");
                if (n.length() > 0 && u.length() > 0) {
                    Mcp.add(c, n, u, t.optString("h", ""));
                    nMCP++;
                }
            }
            if (nMCP > 0) {
                sb.append("· MCP 服务器 ").append(nMCP).append(" 个（要重新刷新工具清单）\n");
            }
        } catch (Throwable t) {
        }
        int nFav = 0;
        try {
            JSONArray fv = o.optJSONArray("fav");
            for (int i = 0; fv != null && i < fv.length(); i++) {
                JSONObject f = fv.optJSONObject(i);
                if (f == null) {
                    continue;
                }
                String fn = f.optString("n", "");
                String fh = f.optString("h", "");
                if (fh.startsWith("http") && !Cfg.favHas(c, fh)) {
                    Cfg.favAdd(c, fn, fh);
                    nFav++;
                }
            }
            if (nFav > 0) {
                sb.append("· 收藏站 ").append(nFav).append(" 个\n");
            }
        } catch (Throwable t) {
        }
        int nScript = 0;
        try {
            JSONArray sc = o.optJSONArray("scripts");
            java.util.HashSet<String> haveNames = new java.util.HashSet<String>();
            ArrayList<ScriptPool.Meta> exist = new ArrayList<ScriptPool.Meta>(ScriptPool.list(c));
            for (int i = 0; i < exist.size(); i++) {
                if (exist.get(i).name != null) {
                    haveNames.add(exist.get(i).name.trim());
                }
            }
            for (int i = 0; sc != null && i < sc.length(); i++) {
                JSONObject j = sc.optJSONObject(i);
                if (j == null) {
                    continue;
                }
                String nm = j.optString("n", "").trim();
                String ag = j.optString("ag", "");
                String wc = j.optString("wc", "");
                if (nm.length() == 0 || (ag.trim().length() == 0 && wc.trim().length() == 0)) {
                    continue;
                }
                if (haveNames.contains(nm)) {
                    continue;
                }
                ScriptPool.Meta m = ScriptPool.create(c, nm, j.optString("d", ""));
                if (m == null) {
                    continue;
                }
                if (ag.trim().length() > 0) {
                    ScriptPool.writePart(c, m.id, "agent", ag);
                }
                if (wc.trim().length() > 0) {
                    ScriptPool.writePart(c, m.id, "webcore", wc);
                }
                haveNames.add(nm);
                nScript++;
            }
            if (nScript > 0) {
                sb.append("· 自建脚本集 ").append(nScript).append(" 个（可在脚本池面板查看）\n");
            }
        } catch (Throwable t) {
        }
        try {
            JSONObject g = o.optJSONObject("set");
            if (g != null) {
                Cfg cf = Cfg.load(c);
                cf.delayMin = g.optInt("dmin", cf.delayMin);
                cf.delayMax = g.optInt("dmax", cf.delayMax);
                cf.maxSteps = g.optInt("steps", cf.maxSteps);
                cf.font = g.optInt("font", cf.font);
                String ua = g.optString("ua", "");
                if (ua.length() > 0) {
                    cf.ua = ua;
                }
                cf.autoContinue = g.optBoolean("auto", cf.autoContinue);
                cf.keepAlive = g.optBoolean("keep", cf.keepAlive);
                cf.confirmTouch = g.optBoolean("touch", cf.confirmTouch);
                String cu = g.optString("chatUrl", "");
                if (cu.length() > 0) {
                    cf.chatUrl = cu;
                }
                cf.save(c);
                Care.setSplash(c, g.optBoolean("splash", Care.splashOn(c)));
                Care.setOn(c, g.optBoolean("care", Care.on(c)));
                Manual.setReuse(c, g.optBoolean("reuse", Manual.reuse(c)));
                sb.append("· 设置（字号、节奏、开关）\n");
            }
        } catch (Throwable t) {
        }
        if (sb.length() == 0) {
            return "备份里没有可恢复的内容";
        }
        return "恢复完成：\n" + sb.toString();
    }
}
