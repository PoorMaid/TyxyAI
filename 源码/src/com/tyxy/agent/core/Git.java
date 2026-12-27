package com.tyxy.agent.core;

import com.tyxy.agent.NetKit;
import com.tyxy.agent.Cfg;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class Git {

    static final String API = "https://api.github.com";
    static final String UP = "https://uploads.github.com";
    static final long MAX_CONTENT = 5L * 1024 * 1024;

    public static String token(Context c) {
        if (c == null) {
            return "";
        }
        return Cfg.p(c).getString("ghToken", "");
    }

    public static String user(Context c) {
        if (c == null) {
            return "";
        }
        return Cfg.p(c).getString("ghUser", "");
    }

    public static void setToken(Context c, String token) {
        SharedPreferences.Editor e = Cfg.p(c).edit();
        if (token == null || token.trim().length() == 0) {
            e.remove("ghToken");
            e.remove("ghUser");
        } else {
            e.putString("ghToken", token.trim());
        }
        e.apply();
    }

    static final Pattern TOK = Pattern.compile("ghp_[A-Za-z0-9_]{20,}");

    public static String importZip(Context c, String zipPath) {
        if (zipPath == null || zipPath.trim().length() == 0) {
            return "要给凭证包 zip 的路径";
        }
        File f = new File(zipPath.trim());
        if (!f.exists() || f.isDirectory()) {
            return "凭证包不存在：" + zipPath;
        }
        String tk = "";
        ZipFile zf = null;
        try {
            zf = new ZipFile(f);
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) {
                    continue;
                }
                String nm = e.getName().toLowerCase(java.util.Locale.ROOT);
                if (!(nm.endsWith("token.txt") || nm.endsWith("hosts.yml") || nm.endsWith("config.yml")
                        || nm.endsWith("token.sh") || nm.endsWith("ghpush.sh"))) {
                    continue;
                }
                InputStream in = null;
                try {
                    in = zf.getInputStream(e);
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n);
                    }
                    String txt = new String(bo.toByteArray(), "UTF-8");
                    Matcher m = TOK.matcher(txt);
                    if (m.find()) {
                        tk = m.group();
                        break;
                    }
                } finally {
                    if (in != null) try { in.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            return "解析凭证包失败：" + t;
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (Throwable t) {
                }
            }
        }
        if (tk.length() == 0) {
            return "凭证包里没找到 ghp_ 开头的令牌";
        }
        NetKit.Res r = apiWithToken(c, tk, "GET", "/user", null);
        if (r.code == 401 || r.code == 403) {
            return "令牌无效或权限不够：" + errMsg(r);
        }
        if (r.code <= 0) {
            return "连不上 GitHub：" + errMsg(r);
        }
        String login = "";
        try {
            login = new JSONObject(r.body).optString("login", "");
        } catch (Throwable t) {
        }
        SharedPreferences.Editor e = Cfg.p(c).edit();
        e.putString("ghToken", tk);
        e.putString("ghUser", login);
        e.apply();
        return login.length() > 0 ? "已导入凭证，登录：" + login : "已导入令牌（未读到账号名）";
    }

    static NetKit.Res apiWithToken(Context c, String tk, String method, String path, String body) {
        String url = path.startsWith("http") ? path : API + path;
        Map<String, String> h = heads(tk);
        return NetKit.req(url, method, body, "application/json", h, 20000, false);
    }

    public static String workflows(Context c, String repo) {
        String[] rp = splitRepo(c, repo);
        NetKit.Res r = api(c, "GET", "/repos/" + rp[0] + "/" + rp[1] + "/actions/workflows", null);
        if (r.code <= 0) {
            return "拉取工作流失败：" + errMsg(r);
        }
        try {
            JSONObject o = new JSONObject(r.body);
            JSONArray a = o.optJSONArray("workflows");
            StringBuilder b = new StringBuilder();
            int n = a == null ? 0 : a.length();
            b.append("工作流 ").append(n).append(" 个：\n");
            for (int i = 0; i < n; i++) {
                JSONObject w = a.getJSONObject(i);
                b.append("· ").append(w.optString("name", ""))
                        .append("  file=").append(w.optString("path", ""))
                        .append("  state=").append(w.optString("state", ""))
                        .append("\n");
            }
            return b.toString();
        } catch (Throwable t) {
            return "解析工作流失败：" + crop(r.body, 300);
        }
    }

    public static String actionsDispatch(Context c, String repo, String workflow, String ref) {
        if (workflow == null || workflow.trim().length() == 0) {
            return "要给 workflow（文件名或 id）";
        }
        String[] rp = splitRepo(c, repo);
        String wf = workflow.trim();
        String branch = ref == null || ref.trim().length() == 0 ? "main" : ref.trim();
        JSONObject body = new JSONObject();
        try {
            body.put("ref", branch);
            body.put("inputs", new JSONObject());
        } catch (Throwable t) {
            return "参数出错：" + t;
        }
        NetKit.Res r = api(c, "POST", "/repos/" + rp[0] + "/" + rp[1] + "/actions/workflows/" + enc(wf) + "/dispatches", body.toString());
        if (r.code == 204) {
            return "已触发 " + rp[1] + " 工作流 " + wf + "（分支 " + branch + "）";
        }
        return "触发失败：" + errMsg(r);
    }

    public static String runs(Context c, String repo) {
        String[] rp = splitRepo(c, repo);
        NetKit.Res r = api(c, "GET", "/repos/" + rp[0] + "/" + rp[1] + "/actions/runs?per_page=10", null);
        if (r.code <= 0) {
            return "拉取运行记录失败：" + errMsg(r);
        }
        try {
            JSONObject o = new JSONObject(r.body);
            JSONArray a = o.optJSONArray("workflow_runs");
            StringBuilder b = new StringBuilder();
            int n = a == null ? 0 : a.length();
            b.append("最近运行 ").append(n).append(" 条：\n");
            for (int i = 0; i < n; i++) {
                JSONObject w = a.getJSONObject(i);
                b.append("· ").append(w.optString("name", ""))
                        .append("  状态=").append(w.optString("status", ""))
                        .append("  结论=").append(w.optString("conclusion", ""))
                        .append("  ").append(w.optString("created_at", "").replace("T", " ").replace("Z", ""))
                        .append("\n");
            }
            return b.toString();
        } catch (Throwable t) {
            return "解析运行记录失败：" + crop(r.body, 300);
        }
    }

    static Map<String, String> heads(String token) {
        Map<String, String> h = new HashMap<String, String>();
        h.put("Authorization", "Bearer " + token);
        h.put("Accept", "application/vnd.github+json");
        h.put("User-Agent", "tyxy-agent");
        h.put("X-GitHub-Api-Version", "2022-11-28");
        return h;
    }

    static NetKit.Res api(Context c, String method, String path, String body) {
        String tk = token(c);
        if (tk.length() == 0) {
            NetKit.Res r = new NetKit.Res();
            r.code = 401;
            r.err = "还没填 GitHub 令牌";
            return r;
        }
        String url = path.startsWith("http") ? path : API + path;
        return NetKit.req(url, method, body, "application/json", heads(tk), 20000, false);
    }

    static String errMsg(NetKit.Res r) {
        if (r == null) {
            return "无响应";
        }
        if (r.code <= 0) {
            return r.err == null ? "网络不通" : r.err;
        }
        String msg = "";
        try {
            JSONObject o = new JSONObject(r.body);
            msg = o.optString("message", "");
            String doc = o.optString("documentation_url", "");
            if (doc.length() > 0) {
                msg = msg + " (" + doc + ")";
            }
        } catch (Throwable t) {
        }
        if (msg.length() == 0) {
            msg = crop(r.body, 200);
        }
        return "HTTP " + r.code + "：" + msg;
    }

    public static String status(Context c) {
        String tk = token(c);
        if (tk.length() == 0) {
            return "未登录：GitHub 云端备份为可选功能，不登录不影响本软件使用。如需云端存储、建仓备份或发布，可在此填入个人访问令牌（PAT）。";
        }
        NetKit.Res r = api(c, "GET", "/user", null);
        if (r.code == 401 || r.code == 403) {
            return "令牌无效或权限不足（" + errMsg(r) + "）：可在 GitHub 生成带 repo 权限的个人访问令牌后重新填入。";
        }
        if (r.code <= 0) {
            return "连不上 GitHub：" + errMsg(r) + "（网络/梯子可能要开）";
        }
        try {
            JSONObject o = new JSONObject(r.body);
            String login = o.optString("login", "");
            Cfg.p(c).edit().putString("ghUser", login).apply();
            return "已登录：" + login + "（HTTP " + r.code + "）";
        } catch (Throwable t) {
            return "登录态读取失败：" + t + "（HTTP " + r.code + "）";
        }
    }

    public static String repos(Context c) {
        StringBuilder all = new StringBuilder();
        int total = 0;
        for (int page = 1; page <= 10; page++) {
            NetKit.Res r = api(c, "GET", "/user/repos?per_page=100&sort=updated&page=" + page, null);
            if (r.code <= 0) {
                return "拉取仓库失败：" + errMsg(r);
            }
            if (r.code == 401 || r.code == 403) {
                return "令牌权限不够（" + errMsg(r) + "），需要 repo 权限。";
            }
            JSONArray a;
            try {
                a = new JSONArray(r.body);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    all.append("· ").append(o.optString("full_name", o.optString("name", "")))
                            .append(o.optBoolean("private") ? "（私有）" : "（公开）")
                            .append(" · 更新 ").append(o.optString("updated_at", "").replace("T", " ").replace("Z", ""))
                            .append("\n");
                }
                total += a.length();
                if (a.length() < 100) {
                    break;
                }
            } catch (Throwable t) {
                return "解析仓库列表失败：" + t + "\n" + crop(r.body, 400);
            }
        }
        return "仓库 " + total + " 个：\n" + all.toString();
    }

    public static String newRepo(Context c, String name, boolean priv) {
        if (name == null || name.trim().length() == 0) {
            return "建仓要带仓库名：name=\"my-backup\"";
        }
        JSONObject body = new JSONObject();
        try {
            body.put("name", name.trim());
            body.put("private", priv);
            body.put("auto_init", true);
            body.put("description", "蜥蜴 AI 备份仓");
        } catch (Throwable t) {
            return "参数出错：" + t;
        }
        NetKit.Res r = api(c, "POST", "/user/repos", body.toString());
        if (r.code == 201 || r.code == 200) {
            try {
                JSONObject o = new JSONObject(r.body);
                return "已建 " + o.optString("full_name", name) + (o.optBoolean("private") ? "（私有）" : "（公开）");
            } catch (Throwable t) {
                return "仓库已建（" + name + "）";
            }
        }
        return "建仓失败：" + errMsg(r);
    }

    public static String putFile(Context c, String repo, String path, byte[] content, String message) {
        if (repo == null || repo.trim().length() == 0 || path == null || path.trim().length() == 0) {
            return "要 repo=\"owner/仓名\" 和 path=\"文件路径\"";
        }
        String[] rp = splitRepo(c, repo);
        String owner = rp[0];
        String repoName = rp[1];
        String b64 = Base64.encodeToString(content == null ? new byte[0] : content, Base64.NO_WRAP);
        String sha = existingSha(c, owner, repoName, path.trim());
        JSONObject body = new JSONObject();
        try {
            body.put("message", message == null || message.trim().length() == 0 ? "update " + path : message.trim());
            body.put("content", b64);
            if (sha.length() > 0) {
                body.put("sha", sha);
            }
        } catch (Throwable t) {
            return "参数出错：" + t;
        }
        NetKit.Res r = api(c, "PUT", "/repos/" + owner + "/" + repoName + "/contents/" + enc(path.trim()), body.toString());
        if (r.code == 200 || r.code == 201) {
            return "已上传 " + owner + "/" + repoName + ":" + path.trim() + "（HTTP " + r.code + "）";
        }
        return "上传失败：" + errMsg(r);
    }

    static String existingSha(Context c, String owner, String repo, String path) {
        NetKit.Res r = api(c, "GET", "/repos/" + owner + "/" + repo + "/contents/" + enc(path), null);
        if (r.code != 200) {
            return "";
        }
        try {
            return new JSONObject(r.body).optString("sha", "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static String uploadLocalFile(Context c, String repo, String localPath, String remotePath, String message) {
        File f = new File(localPath == null ? "" : localPath.trim());
        if (!f.exists() || f.isDirectory()) {
            return "本地文件不存在：" + localPath;
        }
        if (f.length() > MAX_CONTENT) {
            return "文件超过 5MB（" + (f.length() / 1024) + "KB），先打包成压缩包再传；contents 通道不适合传更大的二进制。";
        }
        try {
            byte[] bytes = readAll(f);
            String rp = remotePath == null || remotePath.trim().length() == 0 ? f.getName() : remotePath.trim();
            return putFile(c, repo, rp, bytes, message);
        } catch (Throwable t) {
            return "读本地文件失败：" + t;
        }
    }

    public static String releases(Context c, String repo) {
        String[] rp = splitRepo(c, repo);
        NetKit.Res r = api(c, "GET", "/repos/" + rp[0] + "/" + rp[1] + "/releases", null);
        if (r.code <= 0) {
            return "拉取 Release 失败：" + errMsg(r);
        }
        try {
            JSONArray a = new JSONArray(r.body);
            StringBuilder b = new StringBuilder(rp[1] + " Release " + a.length() + " 个：\n");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                b.append("· ").append(o.optString("tag_name", ""))
                        .append("  ").append(o.optString("name", ""))
                        .append(" · ").append(o.optString("published_at", "").replace("T", " ").replace("Z", ""))
                        .append("\n");
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a2 = assets.getJSONObject(j);
                        b.append("    └ ").append(a2.optString("name", ""))
                                .append("（").append(a2.optLong("size", 0) / 1024).append("KB）\n");
                    }
                }
            }
            return b.toString();
        } catch (Throwable t) {
            return "解析 Release 失败：" + crop(r.body, 300);
        }
    }

    public static String uploadAsset(Context c, String repo, String localPath, String tag, String assetName, String note) {
        File f = new File(localPath == null ? "" : localPath.trim());
        if (!f.exists() || f.isDirectory()) {
            return "本地文件不存在：" + localPath;
        }
        String[] rp = splitRepo(c, repo);
        Rel rel = ensureRelease(c, rp[0], rp[1], tag);
        if (rel.id < 0) {
            return "准备 Release 失败：" + errMsg(rel.res);
        }
        byte[] bytes;
        try {
            bytes = readAll(f);
        } catch (Throwable t) {
            return "读本地文件失败：" + t;
        }
        String name = assetName == null || assetName.trim().length() == 0 ? f.getName() : assetName.trim();
        String ct = contentType(name);
        NetKit.Res r = rawPost(c, UP + "/repos/" + rp[0] + "/" + rp[1] + "/releases/" + rel.id
                + "/assets?name=" + enc(name), bytes, ct);
        if (r.code == 201 || r.code == 200) {
            try {
                JSONObject o = new JSONObject(r.body);
                return "已发布资产 " + o.optString("name", name) + "（" + (o.optLong("size", 0) / 1024) + "KB）\n"
                        + o.optString("browser_download_url", "");
            } catch (Throwable t) {
                return "资产已上传（HTTP " + r.code + "）";
            }
        }
        return "资产上传失败：" + errMsg(r);
    }

    public static String deleteFile(Context c, String repo, String path, String message) {
        if (repo == null || repo.trim().length() == 0 || path == null || path.trim().length() == 0) {
            return "要 repo=\"owner/仓名\" 和 path=\"文件路径\"";
        }
        String[] rp = splitRepo(c, repo);
        String p = path.trim();
        String sha = existingSha(c, rp[0], rp[1], p);
        if (sha.length() == 0) {
            return "仓库里没这个文件：" + p;
        }
        JSONObject body = new JSONObject();
        try {
            body.put("message", message == null || message.trim().length() == 0 ? "delete " + p : message.trim());
            body.put("sha", sha);
        } catch (Throwable t) {
            return "参数出错：" + t;
        }
        NetKit.Res r = api(c, "DELETE", "/repos/" + rp[0] + "/" + rp[1] + "/contents/" + enc(p), body.toString());
        if (r.code == 200 || r.code == 204) {
            return "已删除 " + rp[0] + "/" + rp[1] + ":" + p;
        }
        return "删除失败：" + errMsg(r);
    }

    static long findRelease(Context c, String owner, String repo, String tag) {
        NetKit.Res list = api(c, "GET", "/repos/" + owner + "/" + repo + "/releases", null);
        if (list.code != 200) {
            return -1;
        }
        try {
            JSONArray a = new JSONArray(list.body);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (tag != null && tag.trim().equals(o.optString("tag_name", ""))) {
                    return o.optLong("id", -1);
                }
            }
        } catch (Throwable t) {
        }
        return -1;
    }

    public static String deleteAsset(Context c, String repo, String tag, String assetName) {
        if (assetName == null || assetName.trim().length() == 0) {
            return "要 asset=资产文件名";
        }
        String[] rp = splitRepo(c, repo);
        long rid = findRelease(c, rp[0], rp[1], tag);
        if (rid < 0) {
            return "没找到 Release：" + (tag == null ? "" : tag);
        }
        NetKit.Res list = api(c, "GET", "/repos/" + rp[0] + "/" + rp[1] + "/releases/" + rid, null);
        if (list.code != 200) {
            return "读 Release 失败：" + errMsg(list);
        }
        long aid = -1;
        String want = assetName.trim();
        try {
            JSONArray assets = new JSONObject(list.body).optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (want.equals(a.optString("name", ""))) {
                        aid = a.optLong("id", -1);
                        break;
                    }
                }
            }
        } catch (Throwable t) {
        }
        if (aid < 0) {
            return "Release 里没这个资产：" + want;
        }
        NetKit.Res r = api(c, "DELETE", "/repos/" + rp[0] + "/" + rp[1] + "/releases/assets/" + aid, null);
        if (r.code == 204 || r.code == 200) {
            return "已删除资产 " + want;
        }
        return "删除资产失败：" + errMsg(r);
    }

    public static String deleteRelease(Context c, String repo, String tag) {
        if (tag == null || tag.trim().length() == 0) {
            return "要 tag=Release 标签";
        }
        String[] rp = splitRepo(c, repo);
        long rid = findRelease(c, rp[0], rp[1], tag.trim());
        if (rid < 0) {
            return "没找到 Release：" + tag.trim();
        }
        NetKit.Res r = api(c, "DELETE", "/repos/" + rp[0] + "/" + rp[1] + "/releases/" + rid, null);
        if (r.code == 204 || r.code == 200) {
            return "已删除 Release " + tag.trim();
        }
        return "删除 Release 失败：" + errMsg(r);
    }

    static final class Rel {
        long id = -1;
        NetKit.Res res;
    }

    static Rel ensureRelease(Context c, String owner, String repo, String tag) {
        Rel out = new Rel();
        NetKit.Res list = api(c, "GET", "/repos/" + owner + "/" + repo + "/releases", null);
        out.res = list;
        if (list.code == 200) {
            try {
                JSONArray a = new JSONArray(list.body);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    if (tag != null && tag.trim().equals(o.optString("tag_name", ""))) {
                        out.id = o.optLong("id", -1);
                        return out;
                    }
                }
            } catch (Throwable t) {
            }
        }
        String tg = tag == null || tag.trim().length() == 0 ? "v" + System.currentTimeMillis() / 1000 : tag.trim();
        JSONObject body = new JSONObject();
        try {
            body.put("tag_name", tg);
            body.put("name", tg);
            body.put("body", "蜥蜴 AI 发布");
            body.put("draft", false);
            body.put("prerelease", false);
        } catch (Throwable t) {
            return out;
        }
        NetKit.Res created = api(c, "POST", "/repos/" + owner + "/" + repo + "/releases", body.toString());
        out.res = created;
        if (created.code == 201 || created.code == 200) {
            try {
                out.id = new JSONObject(created.body).optLong("id", -1);
            } catch (Throwable t) {
            }
        }
        return out;
    }

    static NetKit.Res rawPost(Context c, String url, byte[] bytes, String contentType) {
        NetKit.Res out = new NetKit.Res();
        HttpURLConnection conn = null;
        OutputStream o = null;
        InputStream in = null;
        try {
            conn = (HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(9000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("Authorization", "Bearer " + token(c));
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "tyxy-agent");
            conn.setRequestProperty("Content-Type", contentType);
            conn.setRequestProperty("Content-Length", String.valueOf(bytes.length));
            conn.setDoOutput(true);
            o = conn.getOutputStream();
            o.write(bytes);
            o.flush();
            o.close();
            out.code = conn.getResponseCode();
            in = out.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (in != null) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) {
                    bo.write(b, 0, n);
                }
                out.body = new String(bo.toByteArray(), "UTF-8");
            }
        } catch (Throwable t) {
            out.err = t.getClass().getSimpleName() + " " + (t.getMessage() == null ? "" : t.getMessage());
            if (out.code == 0) {
                out.code = -1;
            }
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable t) {
                }
            }
            if (o != null) {
                try { o.close(); } catch (Throwable x) { }
            }
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        return out;
    }

    static String[] splitRepo(Context c, String repo) {
        String owner = user(c);
        String repoName = repo == null ? "" : repo.trim();
        if (repoName.contains("/")) {
            String[] sp = repoName.split("/", 2);
            owner = sp[0];
            repoName = sp[1];
        }
        return new String[]{owner, repoName};
    }

    static byte[] readAll(File f) throws Throwable {
        FileInputStream in = null;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            in = new FileInputStream(f);
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                bo.write(b, 0, n);
            }
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable x) { }
            }
        }
        return bo.toByteArray();
    }

    static String contentType(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.US);
        if (n.endsWith(".apk")) {
            return "application/vnd.android.package-archive";
        }
        if (n.endsWith(".zip")) {
            return "application/zip";
        }
        if (n.endsWith(".png")) {
            return "image/png";
        }
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (n.endsWith(".json")) {
            return "application/json";
        }
        if (n.endsWith(".md") || n.endsWith(".txt")) {
            return "text/plain; charset=utf-8";
        }
        return "application/octet-stream";
    }

    static String enc(String s) {
        if (s == null) {
            return "";
        }
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Throwable t) {
            return s;
        }
    }

    static String crop(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() > n ? s.substring(0, n) + "…" : s;
    }
}
