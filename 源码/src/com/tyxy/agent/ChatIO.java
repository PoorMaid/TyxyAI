package com.tyxy.agent;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;

public class ChatIO {

    public static final int VERSION = 1;

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "chat");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    static File file(Context c, String key) {
        String k = key == null ? "" : key.replaceAll("[^A-Za-z0-9_-]", "");
        if (k.length() == 0) {
            return new File(dir(c), "log.tsv");
        }
        return new File(dir(c), "log-" + k + ".tsv");
    }

    static String keyOfFile(String name) {
        if (name == null) {
            return null;
        }
        if (name.equals("log.tsv")) {
            return "";
        }
        if (!name.startsWith("log-") || !name.endsWith(".tsv")) {
            return null;
        }
        return name.substring(4, name.length() - 4);
    }

    public static ArrayList<String> keys(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        File[] fs = dir(c).listFiles();
        if (fs == null) {
            return out;
        }
        for (int i = 0; i < fs.length; i++) {
            String k = keyOfFile(fs[i].getName());
            if (k != null && fs[i].isFile()) {
                out.add(k);
            }
        }
        Collections.sort(out);
        return out;
    }

    public static String label(String key) {
        if (key == null || key.length() == 0) {
            return "未绑定对话";
        }
        int i = key.indexOf('_');
        String id = i <= 0 ? key : key.substring(i + 1);
        if (id.length() > 14) {
            id = id.substring(0, 6) + "…" + id.substring(id.length() - 6);
        }
        return Site.nameOfKey(key) + "：" + id;
    }

    public static String shortId(String key) {
        if (key == null || key.length() == 0) {
            return "-";
        }
        int i = key.indexOf('_');
        String id = i <= 0 ? key : key.substring(i + 1);
        return id.length() > 10 ? id.substring(0, 10) : id;
    }

    public static boolean migrate(Context c) {
        ArrayList<String> ks = keys(c);
        boolean any = false;
        for (int i = 0; i < ks.size(); i++) {
            String k = ks.get(i);
            if (k.length() == 0 || k.indexOf('_') > 0) {
                continue;
            }
            String nk = "ds_" + Site.clean(k);
            if (nk.length() <= 3) {
                continue;
            }
            File a = file(c, k);
            File b = file(c, nk);
            if (b.exists()) {
                continue;
            }
            try {
                if (a.renameTo(b)) {
                    any = true;
                }
            } catch (Throwable t) {
            }
        }
        return any;
    }

    public static int count(Context c, String key) {
        try {
            return ChatStore.count(c, key);
        } catch (Throwable t) {
            return 0;
        }
    }

    public static ArrayList<String[]> window(Context c, String key, int from, int count) {
        ArrayList<String[]> all = msgs(c, key);
        ArrayList<String[]> out = new ArrayList<String[]>();
        if (count <= 0 || all.size() == 0) {
            return out;
        }
        int s = from < 0 ? 0 : from;
        int e = s + count;
        if (e > all.size()) {
            e = all.size();
        }
        for (int i = s; i < e; i++) {
            out.add(all.get(i));
        }
        return out;
    }

    public static String peek(Context c, String key) {
        ArrayList<String[]> ms = msgs(c, key);
        for (int i = 0; i < ms.size(); i++) {
            if ("我".equals(ms.get(i)[0])) {
                String t = ms.get(i)[2].replace("\n", " ");
                return t.length() > 30 ? t.substring(0, 30) : t;
            }
        }
        return ms.size() == 0 ? "" : "（无我的发言）";
    }

    public static ArrayList<String[]> msgs(Context c, String key) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        String[] lines = ChatStore.tail(c, key, 500000);
        for (int i = 0; i < lines.length; i++) {
            String one = lines[i];
            if (one == null || one.length() == 0) {
                continue;
            }
            String[] p = one.split("\t", 3);
            if (p.length < 3) {
                continue;
            }
            out.add(new String[]{p[0], p[1], p[2].replace("\\n", "\n")});
        }
        return out;
    }

    static ArrayList<String[]> msgsN(Context c, String key, int per) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        String[] lines = ChatStore.tail(c, key, per);
        for (int i = 0; i < lines.length; i++) {
            String one = lines[i];
            if (one == null || one.length() == 0) {
                continue;
            }
            String[] p = one.split("\t", 3);
            if (p.length < 3) {
                continue;
            }
            out.add(new String[]{p[0], p[1], p[2].replace("\\n", "\n")});
        }
        return out;
    }

    static volatile String MIX_CACHE = "";
    static volatile long MIX_AT = 0;

    public static ArrayList<String[]> mix(Context c, int limit) {
        if (limit > 0 && System.currentTimeMillis() - MIX_AT < 1500L) {
            ArrayList<String[]> cached = fromCache(limit);
            if (cached != null) {
                return cached;
            }
        }
        ArrayList<String> ks = keys(c);
        int per = limit > 0 ? Math.max(40, limit / Math.max(1, ks.size()) + 24) : 500000;
        ArrayList<String[]> bag = new ArrayList<String[]>();
        for (int i = 0; i < ks.size(); i++) {
            String k = ks.get(i);
            ArrayList<String[]> ms = msgsN(c, k, per);
            for (int j = 0; j < ms.size(); j++) {
                String[] one = ms.get(j);
                if (one[2] == null || one[2].trim().length() == 0) {
                    continue;
                }
                bag.add(new String[]{one[0], one[1], one[2], k});
            }
        }
        Collections.sort(bag, new java.util.Comparator<String[]>() {
            public int compare(String[] a, String[] b) {
                long x = 0;
                long y = 0;
                try {
                    x = Long.parseLong(a[1]);
                } catch (Throwable t0) {
                }
                try {
                    y = Long.parseLong(b[1]);
                } catch (Throwable t1) {
                }
                if (x == y) {
                    return 0;
                }
                return x < y ? -1 : 1;
            }
        });
        if (limit > 0 && bag.size() > limit) {
            ArrayList<String[]> out = new ArrayList<String[]>();
            int s = bag.size() - limit;
            for (int i = s; i < bag.size(); i++) {
                out.add(bag.get(i));
            }
            bag = out;
        }
        if (limit > 0) {
            saveCache(bag);
        }
        return bag;
    }

    static void saveCache(ArrayList<String[]> ms) {
        try {
            org.json.JSONArray a = new org.json.JSONArray();
            for (int i = 0; i < ms.size(); i++) {
                String[] e = ms.get(i);
                org.json.JSONArray one = new org.json.JSONArray();
                one.put(e[0]);
                one.put(e[1]);
                one.put(e[2]);
                one.put(e.length > 3 ? e[3] : "");
                a.put(one);
            }
            MIX_CACHE = a.toString();
            MIX_AT = System.currentTimeMillis();
        } catch (Throwable t) {
            MIX_CACHE = "";
            MIX_AT = 0;
        }
    }

    static ArrayList<String[]> fromCache(int limit) {
        if (MIX_CACHE == null || MIX_CACHE.length() == 0) {
            return null;
        }
        try {
            org.json.JSONArray a = new org.json.JSONArray(MIX_CACHE);
            if (a.length() == 0) {
                return null;
            }
            ArrayList<String[]> out = new ArrayList<String[]>();
            int s = a.length() > limit ? a.length() - limit : 0;
            for (int i = s; i < a.length(); i++) {
                org.json.JSONArray one = a.getJSONArray(i);
                out.add(new String[]{one.getString(0), one.getString(1), one.getString(2), one.getString(3)});
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void mixDrop() {
        MIX_CACHE = "";
        MIX_AT = 0;
    }

    public static int countAll(Context c) {
        int n = 0;
        ArrayList<String> ks = keys(c);
        for (int i = 0; i < ks.size(); i++) {
            n += msgs(c, ks.get(i)).size();
        }
        return n;
    }

    public static String statText(Context c) {
        ArrayList<String> ks = keys(c);
        if (ks.size() == 0) {
            return "本机还没有任何对话存档（先让它在网页里跑一轮，存档会自动生成）";
        }
        StringBuilder b = new StringBuilder();
        int totN = 0;
        long totC = 0;
        long totB = 0;
        for (int i = 0; i < ks.size(); i++) {
            String k = ks.get(i);
            ArrayList<String[]> ms = msgs(c, k);
            int n = ms.size();
            long ch = 0;
            for (int j = 0; j < n; j++) {
                ch += ms.get(j)[2].length();
            }
            String t0 = n == 0 ? "-" : ms.get(0)[1];
            String t1 = n == 0 ? "-" : ms.get(n - 1)[1];
            long sz = 0;
            try {
                File f = file(c, k);
                sz = f.length();
            } catch (Throwable t) {
            }
            totN += n;
            totC += ch;
            totB += sz;
            b.append("· ").append(label(k)).append("（").append(k).append("）：").append(n).append(" 条 / ").append(ch).append(" 字 / ")
                    .append(sz / 1024).append("KB").append("\n    ").append(t0).append(" → ").append(t1).append("\n");
        }
        b.append("\n合计：").append(ks.size()).append(" 个对话，").append(totN).append(" 条，")
                .append(totC).append(" 字，").append(totB / 1024).append("KB");
        try {
            b.append("\n存档目录：").append(dir(c).getAbsolutePath());
            b.append("\n导出目录：").append(dataDir(c).getAbsolutePath());
        } catch (Throwable t) {
        }
        return b.toString();
    }

    public static String siteStatText(Context c) {
        ArrayList<String> ks = keys(c);
        if (ks.size() == 0) {
            return "本机还没有存档。用哪个站点聊过，这里就按站点记账。";
        }
        java.util.LinkedHashMap<String, int[]> bag = new java.util.LinkedHashMap<String, int[]>();
        java.util.LinkedHashMap<String, Long> last = new java.util.LinkedHashMap<String, Long>();
        java.util.LinkedHashMap<String, long[]> sizes = new java.util.LinkedHashMap<String, long[]>();
        int allN = 0;
        long allC = 0;
        for (int i = 0; i < ks.size(); i++) {
            String k = ks.get(i);
            if (k.length() == 0) {
                continue;
            }
            String code = Site.siteOfKey(k);
            ArrayList<String[]> ms = msgs(c, k);
            int n = ms.size();
            long ch = 0;
            long t1 = 0;
            for (int j = 0; j < n; j++) {
                ch += ms.get(j)[2].length();
                try {
                    long t = Long.parseLong(ms.get(j)[1]);
                    if (t > t1) {
                        t1 = t;
                    }
                } catch (Throwable t) {
                }
            }
            int[] agg = bag.get(code);
            if (agg == null) {
                agg = new int[]{0, 0};
                bag.put(code, agg);
            }
            agg[0]++;
            agg[1] += n;
            Long l0 = last.get(code);
            if (l0 == null || t1 > l0) {
                last.put(code, t1);
            }
            long[] sz = sizes.get(code);
            if (sz == null) {
                sz = new long[1];
                sizes.put(code, sz);
            }
            sz[0] += ch;
            allN += n;
            allC += ch;
        }
        StringBuilder b = new StringBuilder();
        b.append("按站点看用量（本机存档，真实数字）：\n");
        java.util.Iterator<String> it = bag.keySet().iterator();
        while (it.hasNext()) {
            String code = it.next();
            int[] agg = bag.get(code);
            long ch = sizes.get(code) == null ? 0 : sizes.get(code)[0];
            Long t1 = last.get(code);
            String when = "-";
            if (t1 != null && t1 > 0) {
                when = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date(t1));
            }
            String nm = Site.nameOfKey(code + "_x");
            b.append("· ").append(nm).append("：").append(agg[0]).append(" 个对话 / ").append(agg[1]).append(" 条 / ")
                    .append(fmtK(ch)).append(" 字 / 最近 ").append(when).append('\n');
        }
        b.append("\n合计 ").append(allN).append(" 条，").append(fmtK(allC)).append(" 字。\n");
        String ck = "";
        try {
            ArrayList<String[]> ms = msgs(c, "");
            if (ms.size() == 0) {
                ArrayList<String> kk = keys(c);
                for (int i = 0; i < kk.size(); i++) {
                    if (kk.get(i).length() == 0) {
                        continue;
                    }
                    ms = msgs(c, kk.get(i));
                }
            }
            long ch = 0;
            for (int i = 0; i < ms.size(); i++) {
                ch += ms.get(i)[2].length();
            }
            b.append("\n最近这个对话：").append(ms.size()).append(" 条 / ").append(fmtK(ch)).append(" 字")
                    .append("，粗估上下文 ").append(fmtK((long) (ch * 1.6))).append(" tokens（中文约 1 字 1.6 token，只是估）\n");
        } catch (Throwable t) {
        }
        b.append("\n说明：网页端的「缓存命中率 / 剩余额度」只有各站自己的页面显示，本机拿不到，也不编。");
        b.append("\n要看真实 token 用量就去各站网页的账单页；这里给的是本机存档的条数和字数，用来判断哪个站点用得多、上下文有多长。");
        return b.toString();
    }

    static String fmtK(long v) {
        if (v < 1000) {
            return String.valueOf(v);
        }
        if (v < 1000000) {
            return (v / 1000) + "." + ((v % 1000) / 100) + "k";
        }
        return (v / 1000000) + "." + ((v % 1000000) / 100000) + "M";
    }

    public static int del(Context c, String key) {
        if (key == null || key.length() == 0) {
            return -1;
        }
        try {
            ChatStore.clear(c, key);
            File f = file(c, key);
            if (f.exists() && !f.delete()) {
                return -2;
            }
            return 1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static java.io.File dataDir(Context c) {
        java.io.File d = new java.io.File("/sdcard/Download/蜥蜴AI数据");
        if (ok(d)) {
            return d;
        }
        try {
            java.io.File ext = c.getExternalFilesDir(null);
            if (ext != null) {
                java.io.File e = new java.io.File(ext, "蜥蜴AI数据");
                if (ok(e)) {
                    return e;
                }
            }
        } catch (Throwable t) {
        }
        java.io.File in = new java.io.File(c.getFilesDir(), "蜥蜴AI数据");
        ok(in);
        return in;
    }

    static boolean ok(java.io.File d) {
        try {
            if (!d.exists()) {
                d.mkdirs();
            }
            if (d.isDirectory() && d.canWrite()) {
                java.io.File probe = new java.io.File(d, ".t");
                boolean w = probe.createNewFile();
                if (w) {
                    probe.delete();
                }
                return w || !w;
            }
        } catch (Throwable t) {
        }
        return false;
    }

    public static String toJson(Context c, String onlyKey) {
        return toJson(c, onlyKey, 0);
    }

    public static String toJson(Context c, String onlyKey, int lastN) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "tyxy");
            root.put("kind", "chat-backup");
            root.put("v", VERSION);
            root.put("at", System.currentTimeMillis());
            root.put("tag", new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date()));
            JSONArray chats = new JSONArray();
            ArrayList<String> ks = onlyKey == null ? keys(c) : new ArrayList<String>();
            if (onlyKey != null) {
                ks.add(onlyKey);
            }
            for (int i = 0; i < ks.size(); i++) {
                String k = ks.get(i);
                ArrayList<String[]> ms = msgs(c, k);
                if (ms.size() == 0) {
                    continue;
                }
                JSONObject chat = new JSONObject();
                chat.put("key", k);
                JSONArray arr = new JSONArray();
                int from0 = 0;
                if (lastN > 0 && ms.size() > lastN) {
                    from0 = ms.size() - lastN;
                }
                chat.put("total", ms.size());
                chat.put("from", from0);
                for (int j = from0; j < ms.size(); j++) {
                    String[] m = ms.get(j);
                    JSONObject o = new JSONObject();
                    o.put("w", m[0]);
                    o.put("t", m[1]);
                    o.put("x", m[2]);
                    arr.put(o);
                }
                chat.put("msgs", arr);
                chats.put(chat);
            }
            root.put("chats", chats);
            return root.toString(1);
        } catch (Throwable t) {
            return "";
        }
    }

    public static String toMd(Context c, String onlyKey, int max) {
        return toMd(c, onlyKey, max, 0);
    }

    public static String toMd(Context c, String onlyKey, int max, int lastN) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 蜥蜴 AI 对话记录\n\n");
        sb.append("- 导出时间：").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date())).append('\n');
        ArrayList<String> ks = onlyKey == null ? keys(c) : new ArrayList<String>();
        if (onlyKey != null) {
            ks.add(onlyKey);
        }
        int total = 0;
        for (int i = 0; i < ks.size(); i++) {
            total += msgs(c, ks.get(i)).size();
        }
        sb.append("- 对话数：").append(ks.size()).append("　条数：").append(total).append("\n\n");
        for (int i = 0; i < ks.size(); i++) {
            String k = ks.get(i);
            ArrayList<String[]> ms = msgs(c, k);
            if (ms.size() == 0) {
                continue;
            }
            sb.append("## 对话：").append(label(k)).append('\n');
            sb.append("条数：").append(ms.size());
            int from = 0;
            if (lastN > 0 && ms.size() > lastN) {
                from = ms.size() - lastN;
            }
            if (from > 0) {
                sb.append("　（只导出最后 ").append(ms.size() - from).append(" 条）");
            }
            sb.append("\n\n");
            if (max > 0) {
                int used = 0;
                for (int j = ms.size() - 1; j >= 0; j--) {
                    used += ms.get(j)[2].length();
                    if (used > max) {
                        if (j + 1 > from) {
                            from = j + 1;
                        }
                        break;
                    }
                }
            }
            for (int j = from; j < ms.size(); j++) {
                String[] m = ms.get(j);
                String who = m[0];
                if ("我".equals(who)) {
                    sb.append("**我**\n\n");
                } else if ("系统".equals(who)) {
                    sb.append("> 系统：");
                } else if (who != null && (who.startsWith("✓") || who.startsWith("✗"))) {
                    sb.append("> 工具 ").append(who).append("：\n\n");
                } else {
                    sb.append("**AI**\n\n");
                }
                sb.append(m[2]).append("\n\n");
            }
            sb.append("---\n\n");
        }
        return sb.toString();
    }

    public static int importJson(Context c, String json, String targetKey) {
        return importJson(c, json, targetKey, 0);
    }

    public static int importJson(Context c, String json, String targetKey, int lastN) {
        if (json == null || json.trim().length() == 0) {
            return -1;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONArray chats = root.optJSONArray("chats");
            if (chats == null) {
                return -1;
            }
            int added = 0;
            for (int i = 0; i < chats.length(); i++) {
                JSONObject chat = chats.optJSONObject(i);
                if (chat == null) {
                    continue;
                }
                String key = targetKey != null ? targetKey : chat.optString("key", "");
                key = key == null ? "" : key.replaceAll("[^A-Za-z0-9_-]", "");
                HashSet<String> have = new HashSet<String>();
                String[] old = ChatStore.tail(c, key, 500000);
                for (int j = 0; j < old.length; j++) {
                    have.add(old[j]);
                }
                JSONArray arr = chat.optJSONArray("msgs");
                if (arr == null) {
                    continue;
                }
                File f = file(c, key);
                java.io.FileOutputStream fo = null;
                StringBuilder sb = new StringBuilder();
                int from1 = 0;
                if (lastN > 0 && arr.length() > lastN) {
                    from1 = arr.length() - lastN;
                }
                for (int j = from1; j < arr.length(); j++) {
                    JSONObject o = arr.optJSONObject(j);
                    if (o == null) {
                        continue;
                    }
                    String w = o.optString("w", "");
                    String t = o.optString("t", "");
                    String x = o.optString("x", "");
                    if (x.length() == 0) {
                        continue;
                    }
                    String line = w + "\t" + t + "\t" + x.replace("\t", " ").replace("\n", "\\n");
                    if (have.contains(line)) {
                        continue;
                    }
                    have.add(line);
                    sb.append(line).append('\n');
                    added++;
                }
                if (sb.length() == 0) {
                    continue;
                }
                try {
                    synchronized (ChatStore.IO) {
                        ChatStore.ensureNl(f);
                        fo = new java.io.FileOutputStream(f, true);
                        fo.write(sb.toString().getBytes("UTF-8"));
                    }
                } finally {
                    try {
                        if (fo != null) {
                            fo.close();
                        }
                    } catch (Throwable t) {
                    }
                }
            }
            return added;
        } catch (Throwable t) {
            return -1;
        }
    }

    public static ArrayList<String> slice(String s, int per) {
        ArrayList<String> out = new ArrayList<String>();
        if (s == null) {
            return out;
        }
        int p = per < 200 ? 200 : per;
        int i = 0;
        while (i < s.length()) {
            int end = Math.min(s.length(), i + p);
            if (end < s.length()) {
                int floor = i + (p * 6 / 10);
                int nl = s.lastIndexOf('\n', end - 1);
                if (nl >= floor) {
                    end = nl + 1;
                } else {
                    int sp = s.lastIndexOf(' ', end - 1);
                    if (sp >= floor) {
                        end = sp + 1;
                    }
                }
                if (end > i && end < s.length() && Character.isHighSurrogate(s.charAt(end - 1))) {
                    end--;
                }
            }
            if (end <= i) {
                end = Math.min(s.length(), i + p);
            }
            out.add(s.substring(i, end));
            i = end;
        }
        return out;
    }

    public static ArrayList<String> jsonFiles(Context c) {
        ArrayList<String> out = new ArrayList<String>();
        ArrayList<File> ds = new ArrayList<File>();
        ds.add(dataDir(c));
        ds.add(new File("/sdcard/Download/蜥蜴AI数据"));
        ds.add(new File("/sdcard/Download"));
        ds.add(new File("/sdcard/Documents"));
        ds.add(new File("/sdcard"));
        File ext = c.getExternalFilesDir(null);
        if (ext != null) {
            ds.add(new File(ext, "导出"));
            ds.add(ext);
        }
        ds.add(new File(c.getFilesDir(), "导出"));
        for (int i = 0; i < ds.size(); i++) {
            File d = ds.get(i);
            File[] fs = d.listFiles();
            if (fs == null) {
                continue;
            }
            for (int j = 0; j < fs.length; j++) {
                String n = fs[j].getName().toLowerCase();
                if (fs[j].isFile() && n.endsWith(".json") && n.indexOf("蜥蜴") >= 0) {
                    if (!out.contains(fs[j].getAbsolutePath())) {
                        out.add(fs[j].getAbsolutePath());
                    }
                }
            }
        }
        return out;
    }
}
