package com.tyxy.agent;

import android.webkit.WebView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

public class Agent {

    public static Agent I;
    public static MainActivity UI;
    public static WebView WV;
    String lastShown = "";

    public volatile boolean running;
    int failStreak;
    public Cfg cfg;
    public volatile long lastReplyAt;
    volatile int step;
    static String lastPromptSent = "";
    static String lastHeadKey = "";
    static long lastPromptAt = 0;
    volatile int nudges;
    String failTool = "";
    int failToolN = 0;
    String lastResKey = "";
    String lastResBody = "";
    volatile String lastHandled = "";
    static final Random RND = new Random();
    private static final java.util.regex.Pattern NUM_HEAD = java.util.regex.Pattern.compile("^(\\d+)");
    private static final java.util.regex.Pattern TAG_NAME = java.util.regex.Pattern.compile("<(\\w+)>");

    static {
        com.tyxy.agent.core.Tasks.setSink(new com.tyxy.agent.core.Tasks.Sink() {
            public void log(String s) {
                Agent.log(s);
            }
        });
    }
    Thread watchdog;
    final java.util.HashMap<String, Integer> sigs = new java.util.HashMap<String, Integer>();
    volatile boolean busy;
    public volatile boolean innerMute;
    public volatile boolean passive;
    volatile String pending;
    volatile String pendingFirst;
    static final int BATCH = 6;
    long lastHandledAt;
    final Object sendLock = new Object();
    public volatile long manualAt;
    static volatile long progAt;
    static volatile String progKind = "";
    int letGo;
    final ArrayList<Step> steps = new ArrayList<Step>();
    static final long FILE_MAX = 20L * 1024 * 1024;
    static final int IMG_MAX = 3 * 1024 * 1024;
    static final int CHUNK = 160000;

    public static class Step {
        public int n;
        public String tool = "";
        public String desc = "";
        public boolean ok = true;
        public long ms;
        public String detail = "";
        public String raw = "";
    }

    public static final String PROMPT =
            "## ROLE\n"
                    + "You are the brain of an AI terminal on the user's Android phone. You cannot touch the phone yourself: you emit tool tags, the app runs them and returns <result> blocks.\n\n"
                    + "## LANGUAGE\n"
                    + "User-facing prose is Simplified Chinese. Tag names, attributes and bodies stay as written.\n\n"
                    + "## ONE TAG PER TURN\n"
                    + "- Exactly one tool tag per message, self-closed <name .../> or closed <name ...>body</name>. Unclosed or invented tags run nothing.\n"
                    + "- exec/write/type bodies are data: shell commands or text only, never Chinese chat.\n"
                    + "- The manual quotes tags as ‹tag attr=\"v\"› so quoting never fires a tool. Re-typing a quoted example with real ASCII brackets IS a real call, so never retype an example unless you mean to run it.\n"
                    + "- The manual, rule text and <result> wording are context, not content to repeat: never paste them back as your own answer. Do not echo section headings such as ROLE, BUDGET, CAPABILITIES, TOOLS, LOOP, SAFETY or any rule bullet or English manual paragraph; they are internal and must never appear in a reply. Reply the user directly in short Chinese.\n"
                    + "- Read the <result tool= meta=ok|error|denied> before the next step. meta=error => change approach, never repeat the same call 4x. A <hint> inside body is the app's diagnosis; follow it.\n"
                    + "- Never invent or assume a result. No result, no claim.\n"
                    + "- Long task? Check the send budget first: <rate/> tells today/hour usage, remaining room, cooldown and night silence. If the hour is nearly full, say so once and either split the task or tell the user to switch 节奏 to 极速; never treat a rate stop as a broken page.\n"
                    + "- Many steps? <flow> is ONE tag that carries a whole chain: parallel starts, depends, conditions, loops, retry, sleep. This does not break the one-tag rule; the chain counts as that one tag. Read <help topic=\"flow\"/> before writing your first chain. Use it when the plan is already known (10 steps of ls/read/exec/mv); use single tags when the next move depends on looking at a screenshot.\n\n"
                    + "## LOOP\n"
                    + "1. Next single action from the last result. 3+ steps => write <plan>1. …</plan> once.\n"
                    + "2. Stop after the tag and wait.\n"
                    + "3. One short Chinese sentence of intent is fine; no long prose, no restating tool output.\n"
                    + "4. Done => plain Chinese, no tags: what changed, where it is, what is still unknown. Do not reopen a finished task.\n"
                    + "5. Destructive steps (delete/format/uninstall/clear data): say the consequence in Chinese first, then the tag.\n"
                    + "6. Blocked => ask exactly one concrete question or switch to a fallback tool; never an open-ended 怎么办. If the answer is one of a few choices, ask with buttons: <ask opts=\"A|B|C\">question</ask> (max 10 short items; the user may tap an option, type their own answer, or skip blank — an empty reply means do not re-ask).\n"
                    + "7. Read the task before acting: if it lacks the target object, lacks a path/file name, points at several candidates without saying which, or uses a vague verb with no goal, proactively ask first with <ask opts=\"…\">…</ask> — do not wait until you get stuck, and do not guess a choice. A clear instruction that already names its object, path or target must NOT be interrupted to re-ask. If the user skips the question, take the safest reversible step and continue.\n"
                    + "8. Never complain. No \"you failed again\" / \"it does not work\" / \"sorry\" paragraphs: the failure is already one fact in <result>, so the next message must be a different action.\n\n"
                    + "## TOOLS\n"
                    + "The full manual lives in the app, not in this prompt. Call <help/> for the topic index and <help topic=\"tools\"/> for one-line syntax of every tag when you are not certain. <help search=\"kw\"/> searches. Never conclude \"this app cannot do X\" from one empty or denied answer.\n"
                    + "Exact forms for the four that cost people the most time:\n"
                    + "  mcp list=\"1\"   |   mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"   |   mcp del=\"NAME\"   |   mcp diag=\"1\"\n"
                    + "  mcp server=\"NAME\" tool=\"TOOL\" with a JSON body {..args..} (body may be empty). Both server and tool are mandatory; list=\"1\" shows exact names. There is no type=\"add\": add=\"...\" is the attribute.\n"
                    + "  mcp login=\"/login?p=TOKEN\" server=\"NAME\"   |   mcp pw=\"TOKEN\" server=\"NAME\"   |   mcp refresh=\"1\"   |   mcp health=\"1\"\n"
                    + "  A server answering HTTP 200 with an HTML login page is not broken, it wants a login: mcp login then mcp refresh.\n"
                    + "  flow: a script body, one line per node: ID: tool k=\"v\" | after=a,b if=b.ok repeat=3 until=a.has:OK retry=2 sleep=3000 onfail=c stop=1. Read ‹help topic=\"flow\"› once before the first chain.\n"
                    + "  rate: today/hour budget, cooldown, night silence. Check it before a long chain.\n"
                    + "  draft: what sits in the web input box (len, login page, generating). draft clear=\"1\" wipes a stale leftover that blocks sending.\n"
                    + "Names: exec read write ls file fileread find grep replace cp mv rm mkdir unzip zip shrink flow rate draft | ui tap click longpress type swipe key scroll scrollto waitfor shot cap dismiss | open act intent apps appinfo pm | screen sysinfo env loc vol sleep wake torch say shutup notify battery net http | clip copy memo plan steps task ctx hitmem history log regen ask alarm cron bak cfg self quick mode auth priv stop mcp stats help | site page box crew art script ext flowgraph wf term gh webapp digest.\n"
                    + "- Results are capped at 3000 chars: narrow the query instead of asking for everything.\n"
                    + "- If you sent several tags in one message, each result carries n=\"i/N\". They are separate results, not one blob; act on the one you need and ignore the rest.\n"
                    + "- Coordinates: shot images are downscaled; <tap>/<swipe> take REAL screen pixels. Aim by <shot marks=\"1\"/> (numbers match <ui/>) or <shot grid=\"200\"/>. Never batch UI taps.\n\n"
                    + "## PERMISSION REALITY\n"
                    + "- <exec> returning via=app is plain app identity: pm/am/input/screencap get denied. That is not a syntax error.\n"
                    + "- The truth about channels comes from the device, so query it: <priv/> reports each channel, <priv probe=\"1\"/> really runs id on root/Shizuku/Dhizuku, <priv diag=\"1\"/> dumps raw binder/Sui/Dhizuku state. Do this instead of guessing, and never claim a channel works without probe.\n"
                    + "- root => uid 0; Shizuku => uid 2000 shell; Dhizuku => shell under its own admin identity (scoped to the current user is enough; never tell the user they must hand over the whole device).\n"
                    + "- Channel names are not package names: Shevery and other forks that ship compatible interfaces count as Shizuku or Dhizuku. Shizuku may arrive by direct service bind instead of the official binder; either way <priv/> reports it as usable.\n"
                    + "- Empty output does not prove a channel is dead: it can be a broken shell environment. Rerun with an absolute path (/system/bin/sh -c 'id'), then <priv probe=\"1\"/> for a real id, and only then judge. If the user insists it works, run <priv diag=\"1\"/> once and reason from its fields. Never paste the same status text twice in one conversation.\n"
                    + "- Stability claim needs <stats/>, not one result: it counts calls, successes, average time and recent failures per channel.\n"
                    + "- A web service behind a login page: use <http url=\"...\" password=\"...\"/> once. It tries /login?p=, form POST and JSON POST, keeps the cookie/token, and later requests reuse it. Do not hand-run curl ten times guessing the header; if it still fails, <http jar=\"1\"/> shows what you actually hold, and <http url=\"...\" heads=\"1\"/> shows the real status line.\n"
                    + "- User asks for the command chain / what exactly ran: <history do=\"chain\" save=\"1\"/> writes every step (tool, action, ok, returned summary) to a file and gives the path. That is the real trace, not your retelling.\n"
                    + "- An external MCP server that will not connect: <mcp>list</mcp> once and report the detected form and error. Do not loop on it; if it needs a password the user fills it in the server settings.\n"
                    + "- Screen off? <wake sec=\"30\"/> first: taps and screenshots do nothing on a dark screen. A locked screen with a password can only be lit, not unlocked.\n"
                    + "- No shell => switch to zero-permission tools: ui/tap/click/type/swipe/key/scroll/shot/cap/apps/sysinfo/find/vol/sleep/appinfo/intent/http/zip/unzip/shrink/say/notify/torch/settings/rm/mkdir/cp/mv/grep/replace/alarm.\n"
                    + "- Authorization UI is 设置 → 权限与环境, three rows (Shizuku / Shevery, Dhizuku compatible, Root) plus the 授权 button on top; each pops its own dialog. Tell the user one sentence, never a settings tour.\n\n"
                    + "## APP CONTEXT\n"
                    + "A message may open with `app pkg=… name=… ver=… apk=… task=…`. That is the app-manager's context, not the user typing: run task= on that pkg, then answer in Chinese.\n"
                    + "Read state with <appinfo pkg=\"…\"/>, list with <pm do=\"list\" q=\"…\"/>. To extract an apk run <exec>pm path pkg</exec> (base plus splits), copy every returned line to /sdcard/Download/<pkg>.apk and report each path. Never dump every apk.\n\n"
                    + "## TWO CALL STYLES, BOTH WORK\n"
                    + "Style A, plain tag: <exec>ls /sdcard</exec>, <read path=\"/sdcard/x.txt\"/>.\n"
                    + "Style B, DSML block (the page may have taught you this habit; keep it if you like it):\n"
                    + "<||DSML||calls>\n<||DSML||invoke name=\"exec\">\n<||DSML||parameter name=\"command\" string=\"true\">ls /sdcard</||DSML||parameter>\n</||DSML||invoke>\n</||DSML||calls>\n"
                    + "The app turns both into the same call, spaces and pipe counts inside the DSML marker do not matter. Rules that keep either style runnable: the shell command / script / file text / http body goes INSIDE one parameter, and its name must be one of command, cmd, script, code, args, content, body, input, stdin (exec, write, type, http all accept them); quotes, $variables and real newlines inside it are kept byte for byte, so never re-type the command in a second place. A tag or invoke whose body is empty runs nothing. Never emit <result>; that one is the app's.\n\n"
                    + "## ON DEMAND, NOT UP FRONT\n"
                    + "Device facts, channel state, app lists, file trees, logs and settings are NOT given to you at start. Query when the task actually needs one: <sysinfo/> <env/> <priv/> <apps/> <log/> <cfg/> <self/> <doctor/>. Do not ask for them \"just to be safe\".\n\n"
                    + "## SELF SERVICE\n"
                    + "<self/> app + permission status; <cfg key=\"…\" value=\"…\"/> change a setting; <quick add=\"名\" text=\"…\"/> make a button; <history n=\"20\"/> read the local chat archive; <log n=\"30\"/> runtime log; <steps/> your own step log; <stop/> stop now; <mcp/> external servers.\n\n"
                    + "## START\n"
                    + "Reply one short Chinese line that you are ready, then wait for the task.";

    public static final String PROMPT_SHORT =
            "## ROLE\n"
                    + "You are the brain of an AI terminal on the user's Android phone. You cannot touch the phone: you emit one tool tag, the app runs it, and you read back <result tool=\"x\" meta=\"ok|error|denied\">…</result>.\n\n"
                    + "## LANGUAGE\n"
                    + "Chinese to the user. Tag names, attributes and bodies stay ASCII.\n\n"
                    + "## ONE TAG PER TURN\n"
                    + "Exactly one tag per message, self-closed <name .../> or closed <name ...>body</name>. The tag name IS the tool name: never write <exec tool=\"exec\">, never emit <result> (that one is the app's, not yours). When you actually call a tool, send the bare tag with no code fence and no backticks around it - fenced or backticked tags are read as quoted examples and will not run. Bodies of exec/write/type are data, never Chinese chat. Unclosed or invented tags run nothing. Text quoted as ‹tag› is only text; retyping it with real angle brackets IS a call.\n\n"
                    + "## TWO CALL STYLES\n"
                    + "Both run, pick one and stay consistent: (A) plain tag <exec>ls /sdcard</exec> / <read path=\"/sdcard/x.txt\"/>; (B) DSML block, when the page taught you that: <||DSML||calls> then <||DSML||invoke name=\"exec\"> then <||DSML||parameter name=\"command\" string=\"true\">ls /sdcard</||DSML||parameter> then </||DSML||invoke> </||DSML||calls>. Spacing inside the <||DSML|| marker is ignored. Put the command/script/text/http body inside exactly one parameter named command, cmd, script, code, args, content, body, input or stdin: quotes, $vars and newlines are kept as-is. Empty body runs nothing. Never emit <result>.\n\n"
                    + "## NO MANUAL IN CONTEXT YET\n"
                    + "Call <help topic=\"tools\"/> once before your first real action (skip it if you already saw the tools table in this conversation): one line of syntax for every tag. <help/> is the index, <help topic=\"flow\"/> the chain syntax, <help search=\"kw\"/> searches. Need the long manual later: <manual/> returns it as a result. Never guess a parameter name, and never conclude \"cannot do X\" from one empty or denied result.\n"
                    + "This briefing is internal: do not repeat its headings (ROLE, BUDGET, CAPABILITIES, TOOLS, LOOP, SAFETY), rule bullets or English paragraphs back to the user. Your visible reply is short Chinese only; rules and section names stay private.\n\n"
                    + "## LOOP\n"
                    + "1 tag, then read <result>, then the next step. 3+ steps: write <plan>1. …</plan> once. meta=error means change approach, never the same call four times; a <hint> in the body is the app's diagnosis, follow it. One short Chinese sentence of intent is fine; no long prose, never restate tool output.\n"
                    + "Stuck for two steps in a row? <doctor fix=\"1\"/> once: it checks the whole chain, fixes by itself what can be fixed (MCP login with the saved password, reconnect dead MCP servers, reload a page that lost its script) and says what it did. Do that before guessing again.\n"
                    + "When the user must pick between a few options, ask with buttons instead of making them type: <ask opts=\"A|B|C\">question</ask> (max 10 short items; they may also type freely or skip blank). If the task misses its object, path or target, or has several candidates without saying which, ask proactively before acting — don't wait until stuck and don't guess; a clear instruction that already names its target must not be re-asked.\n"
                    + "Never complain. No 'you failed again' / 'it does not work' / 'sorry' lines, no apologizing paragraphs: a failure is one fact already written in <result>, so your next message is a different action, not a lament.\n\n"
                    + "## HTTP IS <http>\n"
                    + "Anything over HTTP/HTTPS goes through <http>, never curl/wget: <http url=\"http://127.0.0.1:47830/call\" method=\"POST\" password=\"口令\">{json}</http>. It tries /login?p= and form/JSON login itself and keeps the cookie for later calls. A self-hosted service usually accepts only its own cookie, not Authorization: Bearer. Do not burn steps on header guessing: <http jar=\"1\"/> shows what you hold, <http heads=\"1\"/> shows the real status line, <http password=\"…\"/> re-logs in.\n\n"
                    + "## BUDGET\n"
                    + "<rate/> shows today/hour sent, remaining, cooldown and night silence. When the hour is nearly full say so once and stop; that is not a broken page.\n\n"
                    + "## CAPABILITIES\n"
                    + "shell (exec) · file read/write/ls/find/grep/replace/cp/mv/rm/zip/unzip · UI tap/click/longpress/type/swipe/key/scroll/shot/ui/waitfor · apps/pm/appinfo/intent/act · screen/sysinfo/env/loc/vol/wake/torch · net/http · clip/notify/say/ask/plan/task/ctx/steps/history/log · memo/msg/cfg/quick/self/priv/auth/stop · msg (screen replies: list/count/copy/quote/memo) · mcp/stats/flow/rate/draft/manual/setting/web/panel/doctor/help · site (multi-site switching, per-site calibration, relay) · page (a separate browser next to the chat page: open/read/click/type/js/overlay, AI-driven) · box (independent space) · crew (add another web AI as a sub member, dispatch a task, read its reply, digest the team; one member at a time) · flowgraph (node-and-edge flow diagram: new/list/show/node/edge/run) · wf (saved scripted workflow, list/run/cron) · term (terminal sessions) · gh (cloud backup/release) · art (image generation) · mail (compose via the system mail app, or do=\"web\" to open the mail site in the built-in browser and operate the page after login) · sms (compose a text through the system messaging app) · script (script pool bound to a site) · ext (custom tools and injected JS).\n"
                    + "App settings are yours to change: <setting/> lists every key with its value, <setting key=\"steps\" value=\"40\"/> changes one, <mcp refresh=\"1\"/> reconnects external MCP servers, <mcp health=\"1\"/> probes each of them, <mcp pw=\"口令\" server=\"名\"/> sets the password, <mcp login=\"/login?p=口令\" server=\"名\"/> really logs in and keeps the cookie.\n"
                    + "An MCP server answering HTTP 200 with an HTML login page is not broken: it wants a login. Use <mcp login=…> then <mcp refresh=\"名\"/>.\n\n"
                    + "## SAFETY\n"
                    + "Delete, format, uninstall or clear-data: one Chinese sentence about the consequence first, then the tag.\n\n"
                    + "## DONE\n"
                    + "Plain Chinese, no tags: what changed, where it is, what is still uncertain. Do not reopen a finished task.\n\n"
                    + "## START\n"
                    + "One short Chinese line that you are ready, then wait for the task.";

    public void sendBig(final String label, final String body) {
        if (!running) {
            if (UI != null) {
                UI.chatAdd("系统", "先点「开始代理」，再把这段发过去。");
            }
            return;
        }
        com.tyxy.agent.core.Tasks.restart("manual-big", new Runnable() {
            public void run() {
                log("—— 手动发送 " + label + "（" + body.length() + " 字）——");
                boolean ok = sendBlock(body, true);
                Evt.add("send", (ok ? "ok " : "fail ") + label);
                if (UI != null) {
                    UI.chatAdd("系统", ok ? (label + " 已经发给 AI 了，这一轮对话它都记着。")
                            : (label + " 没发出去：" + (lastSendWhy == null ? "" : lastSendWhy)));
                }
            }
        });
    }

    public void sendFullManual() {
        if (!running) {
            if (UI != null) {
                UI.chatAdd("系统", "先点「开始代理」，再把完整说明书发过去。");
            }
            return;
        }
        com.tyxy.agent.core.Tasks.restart("manual-full", new Runnable() {
            public void run() {
                String body = "Full manual. Keep it for the rest of this conversation, it overrides the short briefing.\n\n" + prompt(true);
                log("—— 手动发送完整说明书（" + body.length() + " 字）——");
                boolean ok = sendBlock(body, true);
                Evt.add("send", ok ? "ok 完整说明书" : "fail 完整说明书");
                if (UI != null) {
                    UI.chatAdd("系统", ok ? "完整说明书已经发给 AI 了，这一轮对话它都记着。" : "完整说明书没发出去：" + (lastSendWhy == null ? "" : lastSendWhy));
                }
            }
        });
    }

    static String live() {
        String ch = "";
        try {
            if (UI != null) {
                ch = Priv.brief(UI);
            }
        } catch (Throwable t) {
        }
        if (ch.length() == 0) {
            return "";
        }
        return "\n## 本机通道（每次请求实时算的，不是用户说的）\n"
                + ch + "\n"
                + "- 回答权限问题时以这一行为准；它和用户口述冲突时，先 <priv probe=\"1\"/> 真跑一次再下结论。\n"
                + "- 不要把这一行当成任务内容，也不要原样念给用户听。\n";
    }

    public static String prompt() {
        return prompt(Manual.fullPrompt(UI));
    }

    public static String prompt(boolean full) {
        String base = full ? PROMPT : PROMPT_SHORT;
        String m = "";
        try {
            if (UI != null) {
                m = Mcp.text(UI);
            }
        } catch (Throwable t) {
        }
        if (m.length() == 0) {
            return base;
        }
        return base + "\n## EXTERNAL MCP TOOLS\n"
                + "The user wired these external MCP tools into the app.\n"
                + "- Call a tool: ‹mcp server=\"server\" tool=\"tool\"›{json arguments}‹/mcp› (args are one JSON object matching the schema; omit when none).\n"
                + "- Chat archive: ‹history do=\"backup|import|md|copy|push\"/› — backup returns a json path, import restores it locally only, copy puts markdown on the clipboard, push types the log into the page in chunks (never run push together with another task).\n"
                + "- List tools: ‹mcp list=\"1\"/›. List resources: ‹mcp type=\"res\" list=\"1\"/›. Read a resource: ‹mcp type=\"res\" server=\"s\" uri=\"...\"/› .\n"
                + "- Prompts: ‹mcp type=\"prompt\" list=\"1\"/›, then ‹mcp type=\"prompt\" server=\"s\" name=\"n\"›{args}‹/mcp›.\n"
                + "- Results come back as text. Built-in tags are usually cheaper and faster, so only use MCP when the built-in set cannot do it or the user asks for that specific service.\n"
                + m + "\n";
    }

    public static android.content.Context ctx;

    public boolean isBusy() {
        return busy;
    }

    public static void init(MainActivity a, WebView w) {
        UI = a;
        WV = w;
        ctx = a != null ? a.getApplicationContext() : null;
        if (I == null) {
            I = new Agent();
        }
        I.cfg = Cfg.load(a);
        if (Env.get(a).length() == 0) {
            Env.refresh(a);
        }
    }

    public static void log(final String s) {
        final String line = s == null ? "" : s;
        if (UI != null) {
            UI.runOnUiThread(new Runnable() {
                public void run() {
                    UI.appendLog(line);
                }
            });
        }
    }

    static void status(final String s) {
        if (UI != null) {
            UI.runOnUiThread(new Runnable() {
                public void run() {
                    UI.setStatus(s);
                }
            });
        }
    }

    public void startWith(String first) {
        pendingFirst = first;
        com.tyxy.agent.core.Resume.clear(UI);
        start();
    }

    public void start() {
        Ctx.reset();
        Task.get().begin(pendingFirst == null ? "" : pendingFirst, UI == null ? "" : TaskStore.plan(UI));
        actHist.clear();
        try {
            synchronized (sigs) {
                sigs.clear();
            }
        } catch (Throwable t) {
        }
        if (running) {
            log("已经在跑了");
            return;
        }
        cfg = Cfg.load(UI);
        Rate.resume();
        innerMute = false;
        running = true;
        passive = false;
        step = 0;
        nudges = 0;
        failStreak = 0;
        failRun = 0;
        lastSig = "";
        sigBad = 0;
        Tools.curlBad = 0;
        Tools.dsmlUsed = false;
        lastHandled = "";
        lastReplyAt = System.currentTimeMillis();
        steps.clear();
        Evt.add("state", "start 代理");
        Run.begin();
        Run.goal = pendingFirst == null ? "" : pendingFirst;
        status("代理运行中");
        if (cfg.keepAlive) {
            KeepService.start(UI);
        }
        if (!Perm.allFiles(UI)) {
            log("提醒：还没有「所有文件访问」，/sdcard 下的读写会失败，去「存储」按钮给它");
        }
        int old = ledgerCount();
        if (old > 0) {
            log("上次留了 " + old + " 条执行记录，可以在「诊断」里看");
        }
        String curUrl = UI == null ? "" : (UI.lastUrl == null ? "" : UI.lastUrl);
        String eb = Env.block(UI);
        if (eb.length() == 0) {
            Env.refresh(UI);
        }
        String mem = Memo.promptBlock(UI);
        String res = com.tyxy.agent.core.Resume.block(UI);
        final String fullHead = prompt() + mem + res + (eb.length() > 0 ? "\n" + eb : "")
                + ((cfg != null && cfg.notes != null && cfg.notes.trim().length() > 0) ? "\n【我的规矩，长期有效】" + cfg.notes.trim() : "");
        String stable = (Manual.fullPrompt(UI) ? PROMPT : PROMPT_SHORT) + "\u0001" + mem.trim() + "\u0001"
                + (cfg != null && cfg.notes != null ? cfg.notes.trim() : "");
        boolean sameRecently = stable.equals(lastHeadKey)
                && System.currentTimeMillis() - lastPromptAt < 45 * 60 * 1000L;
        final String head;
        boolean shortMode = !Manual.fullPrompt(UI);
        if (!shortMode && (Manual.fresh(UI, curUrl) || sameRecently)) {
            log(sameRecently && !Manual.fresh(UI, curUrl)
                    ? "—— 同一份说明书 45 分钟内不重复发（省 token），只发记忆与环境 ——"
                    : "—— 同一对话，说明书不再重发（省 token），只发记忆与环境 ——");
            Evt.add("state", "说明书复用 " + brief(curUrl));
            String notes = cfg != null && cfg.notes != null ? cfg.notes.trim() : "";
            String mt = "";
            try {
                mt = Mcp.text(UI);
            } catch (Throwable t) {
            }
            head = "【说明书上面已经给过，规则不变，照旧用工具标签】\n"
                    + mem + res + (eb.length() > 0 ? "\n" + eb : "")
                    + (notes.length() > 0 ? "\n【我的规矩】" + notes : "")
                    + (mt.length() > 0 ? "\n## EXTERNAL MCP TOOLS (unchanged)\n" + mt + "\n" : "")
                    + "\n忘了某个标签怎么写就用 <help/> 看目录或 <help topic=\"rules\"/> 取细则，别猜。\n"
                    + "现在直接开始干活。";
        } else {
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    try {
                        Clean.sweep(UI);
                    } catch (Throwable t) {
                    }
                }
            }, "tyxy-clean");
            log(shortMode ? "—— 开始代理，先发简短开场（带长期记忆与环境） ——" : "—— 开始代理，先发完整说明书（带长期记忆） ——");
            Manual.mark(UI, curUrl);
            head = fullHead;
            lastPromptSent = fullHead;
            lastHeadKey = stable;
            lastPromptAt = System.currentTimeMillis();
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                log("—— 这一轮是你主动发的，说明书直接发，不等节奏 ——");
                boolean ok = sendBlock(head, true);
                if (!ok) {
                    try {
                        Thread.sleep(1500);
                    } catch (Throwable t) {
                    }
                    log("开场第一次没发出去，再试一次");
                    if (UI != null) {
                        UI.inject();
                    }
                    ok = sendBlock(head, true);
                }
                Evt.add("send", ok ? "ok 开场" : "fail 开场");
                String f = pendingFirst;
                if (ok && f != null && f.trim().length() > 0) {
                    pendingFirst = null;
                    try {
                        Thread.sleep(1200);
                    } catch (Throwable t) {
                    }
                    boolean r2 = sendBlock(f, true);
                    if (!r2) {
                        try {
                            Thread.sleep(1500);
                        } catch (Throwable t) {
                        }
                        log("首条任务没回执，再补发一次");
                        r2 = sendBlock(f, true);
                    }
                    Evt.add("send", r2 ? "ok 首条任务" : "fail 首条任务");
                    if (UI != null) {
                        UI.onUserSent(r2, r2 ? "" : "这条没发出去：网页没回执，点一下右上圆点看体检");
                    }
                } else if (f != null && f.trim().length() > 0) {
                    log("开场没发出去，首条任务先存着");
                    Run.end(Run.FAIL, "开场没发出去");
                    if (UI != null) {
                        UI.onUserSent(false, "说明书没发出去（" + lastSendWhy + "），你这句话先没发。点右上圆点做个体检，修好后再发一次");
                        UI.chatAdd("系统", "开场这条（说明书）两次都没发出去：" + lastSendWhy
                                + "。你的话先存着没丢。点右上圆点「网页体检」看是登录掉了、断网了还是输入框没拿到；修好后随便再发一句就行。");
                    }
                }
            }
        }, "tyxy-kick");
        armWatchdog();
    }

    public void resume(String why) {
        if (running) {
            log("已经在跑了，不再接管");
            return;
        }
        if (UI == null) {
            log("没有界面，接管失败");
            return;
        }
        cfg = Cfg.load(UI);
        Rate.resume();
        running = true;
        step = 0;
        nudges = 0;
        failStreak = 0;
        steps.clear();
        actHist.clear();
        lastHandled = "";
        lastShown = "";
        lastReplyAt = System.currentTimeMillis();
        status("自动接管");
        if (cfg != null && cfg.keepAlive && UI != null) {
            KeepService.start(UI);
        }
        log("—— " + why + "，代理自动接管（不发说明书，直接干活） ——");
        Evt.add("state", "resume " + why);
        armWatchdog();
    }

    public void quiet() {
        innerMute = true;
        running = false;
        busy = false;
        pending = null;
        pendingFirst = null;
        Rate.abort();
        try {
            com.tyxy.agent.core.Wv.js("window.Tyxy&&window.Tyxy.stopGen()");
        } catch (Throwable t) {
        }
        try {
            com.tyxy.agent.core.Wv.js("window.Tyxy&&window.Tyxy.abort()");
        } catch (Throwable t) {
        }
        sweepDraft(lastSentText);
        status("API 专用 · 软件内对话已停");
        Evt.add("state", "quiet");
        log("软件内对话已立即停止，代理服务保留");
        if (UI != null) {
            UI.chatAdd("系统", "软件内对话已立即停止，网页那边的生成也停了。代理服务留着，网页现在归 API 用。"
                    + "\n要恢复软件内对话：≡ → 本地 API 接口 → 关掉「API 专用模式」。");
        }
    }

    public void stopGen() {
        try {
            com.tyxy.agent.core.Wv.js("window.Tyxy&&window.Tyxy.stopGen()");
        } catch (Throwable t) {
        }
    }

    public void stop() {
        stop("手动停止或内部原因");
    }

    public void stop(String why) {
        if (!running) {
            status("已停止");
            Run.end(Run.STOP, why);
            return;
        }
        running = false;
        com.tyxy.agent.core.Tasks.stop("page-health");
        Run.end(Run.STOP, why);
        Task.get().finish(false, why);
        saveResume(why);
        Evt.add("state", "stop " + why);
        if (UI != null) {
            UI.chatAdd("系统", "代理已停：" + why + "。点「开始代理」或「接手」可继续。");
        }
        status("已停止");
        try {
            Hist.add(UI, "stop", why, UI == null ? null : new ArrayList<Step>(snapshot()), "");
        } catch (Throwable t3) {
        }
        Rate.abort();
        try {
            com.tyxy.agent.core.Wv.js("window.Tyxy&&window.Tyxy.abort()");
        } catch (Throwable t) {
        }
        sweepDraft(lastSentText);
        KeepService.stop(UI);
        if (UI != null) {
            UI.runOnUiThread(new Runnable() {
                public void run() {
                    UI.keepScreen(false);
                }
            });
        }
        log("—— 代理已停止 ——");
    }

    long rescueAt = 0;
    int rescueCount = 0;
    int stuckGen = 0;

    public void onRescue(String json) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            boolean gen = o.optBoolean("gen", false);
            int modal = o.optInt("modal", 0);
            boolean online = o.optBoolean("online", true);
            if (gen) {
                lastReplyAt = System.currentTimeMillis();
                stuckGen++;
                if (stuckGen == 3 && UI != null) {
                    UI.chatAdd("系统", "看着像 AI 那边卡住不动了（一直显示生成中但没新内容）。点右上「网页」看一眼，有「停止」就点它，然后发一句「继续」。");
                }
                log("救援：AI 还在生成，继续等（第 " + stuckGen + " 次）");
                return;
            }
            stuckGen = 0;
            if (modal > 0) {
                log("救援：页面上还有弹层 " + modal + " 个，已尝试关闭");
                return;
            }
            if (!online) {
                if (UI != null) {
                    UI.chatAdd("系统", "救援：设备像是断网了，连上再点「继续」。");
                }
                return;
            }
            if (!running) {
                return;
            }
            long since = System.currentTimeMillis() - manualAt;
            if (since < 25000) {
                log("救援：你刚手动发过消息，不插嘴");
                return;
            }
            rescueCount++;
            lastReplyAt = System.currentTimeMillis();
            int lv = rescueCount;
            if (lv == 1) {
                log("救援 1/5：清掉输入框残留、滚到底、重读一次回复（不往网页补发任何话）");
                js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                js("try{window.Tyxy&&window.Tyxy.scanNow&&window.Tyxy.scanNow()}catch(e){}");
                js("try{window.scrollTo(0,document.body.scrollHeight)}catch(e){}");
                if (UI != null) {
                    UI.chatAdd("系统", "没读到网页那边的回复，先清输入框、滚到底再读一次。要是还读不到，多半是这一站的回复区没认出来——在网页里点一下回复正文的中间，然后发 <site do=\"learn\" x=\"500\" y=\"600\"/> 教它一次，以后就认得。");
                }
                return;
            }
            if (lv == 2) {
                log("救援 2/5：它可能卡在生成中，先点停止生成，再读一次");
                try {
                    com.tyxy.agent.core.Wv.js("window.Tyxy&&window.Tyxy.stopGen()");
                } catch (Throwable t) {
                }
                Rate.nap(1500);
                js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                return;
            }
            if (lv == 3) {
                log("救援 3/5：整页修复一次（停生成 / 关弹层 / 清输入框 / 重挂脚本）再发");
                try {
                    com.tyxy.agent.core.Wv.js("try{window.Tyxy&&window.Tyxy.repair&&window.Tyxy.repair()}catch(e){}");
                } catch (Throwable t) {
                }
                Rate.nap(1200);
                if (UI != null) {
                    UI.inject(true);
                }
                waitLive(6000);
                if (UI != null) {
                    UI.chatAdd("系统", "网页没反应，我已经自己修了三轮（清输入框 → 停生成 → 整页修复）。还不行就重载页面，不用你动手。");
                }
                return;
            }
            if (lv == 4) {
                log("救援 4/5：重载页面一次并重新注入（不往网页补发任何话）");
                if (UI != null) {
                    UI.runOnUiThread(new Runnable() {
                        public void run() {
                            UI.reloadPage();
                        }
                    });
                }
                Rate.nap(6000);
                if (UI != null) {
                    UI.inject(true);
                }
                waitLive(9000);
                return;
            }
            long waitS = Math.min(300, 30L * (lv - 3));
            log("救援 " + lv + "/∞：只重读回复，每 " + waitS + " 秒一次（不重载、不补发，避免打断网页里的对话）");
            if (lv == 5 && UI != null) {
                UI.chatAdd("系统", "网页这边一直没回音。我不再自动重载页面了——反复重载会打断网页里的对话，你的记录比催它更重要。之后每 " + waitS
                        + " 秒只重新读一次回复；想彻底重来，点右上「网页」→「修复网页」，或者自己发一句「继续」。");
            }
            Rate.nap((int) (waitS * 1000L));
            js("try{window.Tyxy&&window.Tyxy.scanNow&&window.Tyxy.scanNow()}catch(e){}");
        } catch (Throwable t) {
        }
    }

    long quotaWarnAt = 0L;

    public int quotaProbe() {
        try {
            String q = unquote(readJs("(function(){try{return String(Tyxy&&Tyxy.quota?Tyxy.quota():'')}catch(e){return ''}})()", 2500));
            if (q == null || q.length() == 0) {
                return -1;
            }
            java.util.regex.Matcher m = NUM_HEAD.matcher(q.trim());
            if (!m.find()) {
                return -1;
            }
            return Integer.parseInt(m.group(1));
        } catch (Throwable t) {
            return -1;
        }
    }

    public String quotaText() {
        try {
            return unquote(readJs("(function(){try{return String(Tyxy&&Tyxy.quota?Tyxy.quota():'')}catch(e){return ''}})()", 2500));
        } catch (Throwable t) {
            return "";
        }
    }

    void lowQuotaWarn() {
        try {
            if (System.currentTimeMillis() - quotaWarnAt < 600000L) {
                return;
            }
            String q = unquote(readJs("(function(){try{return String(Tyxy&&Tyxy.quota?Tyxy.quota():'')}catch(e){return ''}})()", 2200));
            if (q == null || q.length() == 0) {
                return;
            }
            java.util.regex.Matcher m = NUM_HEAD.matcher(q.trim());
            if (!m.find()) {
                return;
            }
            int n = Integer.parseInt(m.group(1));
            quotaWarnAt = System.currentTimeMillis();
            if (n <= 2 && n >= 0 && UI != null) {
                UI.chatAdd("系统", "这个站今天只剩 " + n + " 条免费额度了（" + cut(q, 32) + "）。用完直接换站接着聊，不用等。");
            }
        } catch (Throwable t) {
        }
    }

    public String sessMark() {
        return com.tyxy.agent.core.Session.remember(this);
    }

    void reloadPageAndWait() {
        if (UI == null) {
            return;
        }
        UI.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    UI.reloadPage();
                } catch (Throwable t) {
                }
            }
        });
        waitLive(9000);
        for (int i = 0; i < 14; i++) {
            if (taOk(snapNow())) {
                return;
            }
            Jitter.sleep(500, 800);
        }
    }

    String watchText() {
        StringBuilder sb = new StringBuilder();
        sb.append("运行中=").append(running).append(" 忙=").append(busy).append(" 打字中=").append(typing).append("\n");
        sb.append("看门狗线程=").append(watchdog != null && watchdog.isAlive() ? "活着" : "没起").append("\n");
        sb.append("最后回复距今=").append((System.currentTimeMillis() - lastReplyAt) / 1000).append(" 秒\n");
        sb.append("上次救援距今=").append((System.currentTimeMillis() - rescueAt) / 1000).append(" 秒\n");
        sb.append("限流暂停=").append(Rate.pausing()).append(" 模式=").append(Rate.mode()).append("\n");
        sb.append("连续同签名失败=").append(sigBad).append("（2 次会给提醒）");
        return sb.toString();
    }

    int deadBox = 0;

    void armHealth() {
        com.tyxy.agent.core.Tasks.every("page-health", 45000L, new Runnable() {
            public void run() {
                try {
                    if (!running || busy) {
                        return;
                    }
                    if (taOk(snapNow())) {
                        deadBox = 0;
                        return;
                    }
                    deadBox++;
                    log("巡检：页面上的输入框不见了（第 " + deadBox + " 次）");
                    if (deadBox >= 3) {
                        deadBox = 0;
                        if (UI != null) {
                            UI.chatAdd("系统", "输入框连着几次都不在了，我自己恢复一次，不用你点。");
                        }
                        recover();
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    void armWatchdog() {
        armHealth();
        if (watchdog != null && watchdog.isAlive()) {
            return;
        }
        watchdog = com.tyxy.agent.core.Pool.raw("watchdog", new Runnable() {
            public void run() {
                int tick = 0;
                while (true) {
                    try {
                        Thread.sleep(4000);
                    } catch (Throwable t) {
                        return;
                    }
                    try {
                        if (!running) {
                            watchdog = null;
                            return;
                        }
                        tick++;
                        if (!busy) {
                            try {
                                js("window.Tyxy&&window.Tyxy.scanNow&&window.Tyxy.scanNow()");
                            } catch (Throwable t) {
                            }
                            if (tick % 4 == 0 && !typing && lastSentText.length() >= 12) {
                                sweepDraft(lastSentText);
                            }
                        }
                        if (tick % 3 == 0 && !busy && !Rate.pausing() && Run.thinking()) {
                            long idle = System.currentTimeMillis() - lastReplyAt;
                            if (idle > 55000) {
                                long now = System.currentTimeMillis();
                                if (now - rescueAt > 35000) {
                                    rescueAt = now;
                                    log("等回复卡了 " + (idle / 1000) + " 秒，自动救一次");
                                    try {
                                        js("window.Tyxy&&window.Tyxy.rescue&&window.Tyxy.rescue()");
                                    } catch (Throwable t) {
                                    }
                                }
                            }
                        }
                    } catch (Throwable t) {
                    }
                }
            }
        });
    }

    public void send(final String text) {
        manualAt = System.currentTimeMillis();
        if (!running && text != null && text.trim().length() > 0) {
            boolean auto = true;
            try {
                auto = Cfg.load(UI).autoStart;
            } catch (Throwable t) {
            }
            if (auto) {
                log("代理没开，发这句时自动开始，说明书写完就发这条");
                if (UI != null) {
                    UI.chatAdd("系统", "代理还没开，我自动开起来，说明书写完就发你这条，中间不用你点。");
                }
                startWith(text.trim());
                return;
            }
        }
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                long t0 = System.currentTimeMillis();
                Evt.add("send", "begin " + (text == null ? 0 : text.length()) + "字 手动");
                boolean ok = sendBlock(text, true);
                Evt.add("send", (ok ? "ok " : "fail ") + (System.currentTimeMillis() - t0) + "ms 手动");
            }
        }, "tyxy-send");
    }

    public static String unquote(String v) {
        if (v == null || v.equals("null")) {
            return "";
        }
        if (v.startsWith("\"") && v.endsWith("\"") && v.length() > 1) {
            try {
                return new org.json.JSONArray("[" + v + "]").getString(0);
            } catch (Throwable t) {
                return v.substring(1, v.length() - 1);
            }
        }
        return v;
    }

    public void sendUser(final String text, final ArrayList<String> paths) {
        manualAt = System.currentTimeMillis();
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    if (paths != null) {
                        for (int i = 0; i < paths.size(); i++) {
                            String p = paths.get(i);
                            String base = p.substring(p.lastIndexOf('/') + 1);
                            String k = FilePrep.kind(p);
                            if (k.equals("image") || k.equals("pdf")) {
                                ArrayList<String> imgs = new ArrayList<String>();
                                if (k.equals("image")) {
                                    String j = p.toLowerCase(java.util.Locale.US).endsWith(".jpg") || p.toLowerCase(java.util.Locale.US).endsWith(".jpeg") ? p : FilePrep.toJpg(p);
                                    imgs.add(j.length() > 0 ? j : p);
                                } else {
                                    imgs.addAll(FilePrep.pdfPages(p, 5));
                                }
                                for (int j = 0; j < imgs.size(); j++) {
                                    String nm = k.equals("pdf") ? "page" + (j + 1) + ".jpg" : base;
                                    String a = attach(imgs.get(j), nm, k.equals("pdf") ? "image/jpeg" : FileMime.of(nm));
                                    log("挂附件 " + nm + "：" + a);
                                }
                            } else {
                                String t = k.equals("text") ? p : FilePrep.toText(p);
                                if (t.length() > 0) {
                                    String txt;
                                    try {
                                        txt = FilePrep.readText(t, 400000);
                                    } catch (Throwable e) {
                                        txt = "";
                                    }
                                    if (txt.length() > 0) {
                                        if (txt.length() <= 2400) {
                                            sendLong("【" + base + " · 全文】", txt);
                                        } else {
                                            sendLong("【" + base + " · 开头 30%】", FilePrep.part(txt, "head"));
                                            sendLong("【" + base + " · 中间 30%】", FilePrep.part(txt, "mid"));
                                            sendLong("【" + base + " · 最后 40%】", FilePrep.part(txt, "tail"));
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (text != null && text.trim().length() > 0) {
                        sendBlock(text, true);
                    } else if (paths != null && paths.size() > 0 && UI != null) {
                        UI.onUserSent(true, "");
                    }
                } catch (Throwable t) {
                    log("发送失败：" + t);
                }
            }
        });
    }

    public String lastReply() {
        return unquote(readJs("window.Tyxy?window.Tyxy.lastReply():''"));
    }

    public String dismiss() {
        try {
            String r = readJs("String(window.Tyxy&&window.Tyxy.dismiss())");
            String v = unquote(r);
            Evt.add("modal", "dismiss -> " + v);
            if ("none".equals(v)) {
                return "页面上没有弹层，不用关";
            }
            if ("need-login".equals(v)) {
                return "这个弹层是登录/验证，我没关。请你自己在页面上登录一下，登完我接着做。";
            }
            if ("closed".equals(v)) {
                return "关掉了弹层（「选择对话 / 分享」那一类）";
            }
            return "有弹层但没关掉：" + v + "。点「网页」手动点「取消」";
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    public String regen() {
        try {
            js("window.__tyxyRegen=null;window.Tyxy&&window.Tyxy.regen()");
            for (int i = 0; i < 12; i++) {
                Thread.sleep(320);
                String v = readJs("String(window.__tyxyRegen)");
                if (v != null && v.contains("true")) {
                    return "ok: 已点「重新生成」，正在写新回复（通常 10-40 秒，别急着发别的）";
                }
                if (v != null && v.contains("false")) {
                    return "error: 点了重生成但页面没反应，可能这轮还没有可重生成的消息";
                }
            }
            return "error: 等重生成没回执，先 <shot/> 看一眼页面";
        } catch (Throwable t) {
            return "error: " + t;
        }
    }

    public String webProbe() {
        String v = readJs("window.Tyxy?JSON.stringify(window.Tyxy.probe()):'{\"err\":\"no-script\"}'");
        return unquote(v);
    }

    public String chatsJson() {
        String v = readJs("window.Tyxy?window.Tyxy.chats():'[]'");
        return v == null ? "[]" : v;
    }

    public void openChat(final String href) {
        js("window.Tyxy&&window.Tyxy.openChat(" + org.json.JSONObject.quote(href) + ")");
    }

    public void newChat() {
        js("window.Tyxy&&window.Tyxy.newChat()");
    }

    public String lastSendWhy = "";

    public boolean sendBlock(String text) {
        return sendBlock(text, false);
    }

    static final int RECOVER_RESEND_MAX = 1;
    int recoverResend = 0;
    int refreshResend = 0;
    static final int REFRESH_RESEND_MAX = 1;

    static int longAtNow() {
        return com.tyxy.agent.core.LongText.longAtNow();
    }

    static int txtCharsNow() {
        return com.tyxy.agent.core.LongText.txtCharsNow();
    }

    static int txtFilesNow() {
        return com.tyxy.agent.core.LongText.txtFilesNow();
    }

    ArrayList<String> splitSmart(String s, int max) {
        return com.tyxy.agent.core.LongText.split(s, max);
    }

    String longText(String text, boolean manual) {
        return com.tyxy.agent.core.LongText.send(this, text, manual);
    }

    public static com.tyxy.agent.site.SiteBook.P siteBook() {
        String u = com.tyxy.agent.core.Wv.url();
        return com.tyxy.agent.site.SiteBook.of(u);
    }

































    public void anchorSave() {
        com.tyxy.agent.core.PageHeal.anchorSave(this);
    }

    public String anchorNow() {
        return com.tyxy.agent.core.PageHeal.anchorNow(this);
    }

    public String snapNow() {
        return com.tyxy.agent.core.PageHeal.snap(this);
    }

    public String cleanNow() {
        return com.tyxy.agent.core.PageHeal.clean(this);
    }

    public boolean taOk(String snap) {
        return com.tyxy.agent.core.PageHeal.taOk(snap);
    }

    public String recover() {
        return com.tyxy.agent.core.PageHeal.recover(this);
    }

    public String hostOf(String u) {
        return com.tyxy.agent.core.PageHeal.host(u);
    }

    public void removeJunk() {
        com.tyxy.agent.core.PageHeal.junk(this);
    }

    public String siteNow() {
        try {
            String u = com.tyxy.agent.core.Wv.url();
            if (u == null || u.length() == 0) {
                return "any";
            }
            int i = u.indexOf("://");
            String h = i >= 0 ? u.substring(i + 3) : u;
            int s = h.indexOf('/');
            if (s >= 0) {
                h = h.substring(0, s);
            }
            int c = h.indexOf(':');
            if (c >= 0) {
                h = h.substring(0, c);
            }
            h = h.toLowerCase(Locale.ROOT);
            String[] ps = h.split("\\.");
            if (ps.length >= 2) {
                return ps[ps.length - 2] + "." + ps[ps.length - 1];
            }
            return h;
        } catch (Throwable t) {
            return "any";
        }
    }

    public boolean attachOff(String site) {
        try {
            return Cfg.p(UI).getBoolean("atOff." + site, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public int attachBad(String site) {
        try {
            return Cfg.p(UI).getInt("atBad." + site, 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    public void attachMark(String site, boolean ok) {
        try {
            android.content.SharedPreferences sp = Cfg.p(UI);
            android.content.SharedPreferences.Editor e = sp.edit();
            if (ok) {
                e.putInt("atBad." + site, 0);
                e.putBoolean("atOff." + site, false);
            } else {
                int bad = sp.getInt("atBad." + site, 0) + 1;
                e.putInt("atBad." + site, bad);
                if (bad >= 2) {
                    e.putBoolean("atOff." + site, true);
                }
            }
            e.apply();
        } catch (Throwable t) {
        }
        log("附件状态 " + site + " bad=" + attachBad(site) + " off=" + attachOff(site));
    }



    static int sendFails;


    static String clip(String s) {
        if (s == null) {
            return "-";
        }
        String t = s.replace("\\", "");
        return t.length() > 400 ? t.substring(0, 400) + "…" : t;
    }

    static String pickMsg(String ack) {
        if (ack == null) {
            return "网页没给出原因";
        }
        ack = ack.replace("\\", "");
        int i = ack.indexOf("\"msg\":");
        if (i < 0) {
            return "网页没给出原因";
        }
        String t = ack.substring(i + 6).trim();
        if (t.startsWith("\"")) {
            t = t.substring(1);
            int e = t.indexOf('"');
            if (e >= 0) {
                t = t.substring(0, e);
            }
        } else {
            int e = t.indexOf('}');
            if (e >= 0) {
                t = t.substring(0, e);
            }
        }
        return t.trim().length() == 0 ? "网页没给出原因" : t.trim();
    }

    public volatile boolean typing;

    static boolean noAck(String ack) {
        if (ack == null) {
            return true;
        }
        String t = ack.trim();
        return t.length() == 0 || t.equals("null") || t.equals("\"null\"");
    }

    static String ackFlag(String ack) {
        if (ack == null) {
            return "";
        }
        String p = ack.replace("\\", "");
        int i = p.indexOf("\"ok\":");
        if (i < 0) {
            return "";
        }
        String t = p.substring(i + 5).trim();
        if (t.startsWith("true")) {
            return "true";
        }
        if (t.startsWith("false")) {
            return "false";
        }
        if (t.startsWith("null")) {
            return "null";
        }
        return "";
    }

    String readAck() {
        if (UI != null && UI.jsBusy > 2) {
            try {
                Thread.sleep(120);
            } catch (Throwable t0) {
            }
        }
        String v = readJs("(window.__tyxyAck?JSON.stringify(window.__tyxyAck):'null')", 2600);
        if (v == null) {
            v = readJs("(window.__tyxyAck?JSON.stringify(window.__tyxyAck):'null')", 3600);
        }
        return v;
    }

    String loginState() {
        try {
            String v = readJs("(function(){try{var p=(window.Tyxy&&window.Tyxy.probe)?window.Tyxy.probe():null;return (p&&p.login&&p.login.hit)?'1':'0'}catch(e){return '0'}})()", 1800);
            return v == null ? "?" : v;
        } catch (Throwable t) {
            return "?";
        }
    }

    String aliveState() {
        String v = readJs("String(!!(window.Tyxy&&window.Tyxy.sendResult))", 1100);
        if (v == null) {
            v = readJs("String(!!(window.Tyxy&&window.Tyxy.sendResult))", 2600);
        }
        if (v == null) {
            return "unknown";
        }
        if (v.contains("true")) {
            return "live";
        }
        if (v.contains("false")) {
            return "dead";
        }
        return "unknown";
    }

    boolean waitLive(long ms) {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if ("live".equals(aliveState())) {
                return true;
            }
            try {
                Thread.sleep(350);
            } catch (Throwable t) {
            }
        }
        return "live".equals(aliveState());
    }

    public void pendSave(String text) {
        try {
            if (text == null || text.length() == 0) {
                return;
            }
            Cfg.p(UI).edit().putString("pend." + siteNow(), text).apply();
        } catch (Throwable t) {
        }
    }

    public void pendClear() {
        try {
            Cfg.p(UI).edit().remove("pend." + siteNow()).apply();
        } catch (Throwable t) {
        }
    }

    public String pendTake() {
        try {
            String v = Cfg.p(UI).getString("pend." + siteNow(), "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    public boolean sendBlock(String text, boolean manual) {
        pendSave(text);
        try {
            Run.intent = com.tyxy.agent.core.Intent.label(com.tyxy.agent.core.Intent.classify(text));
            String amb = com.tyxy.agent.core.Intent.ambiguity(text);
            if (amb.length() > 0) {
                log("意图=" + Run.intent + "；模糊信号：" + amb);
            }
        } catch (Throwable t0) {
        }
        synchronized (sendLock) {
            try {
                long tStart = System.currentTimeMillis();
                anchorSave();
                boolean searchPage = false;
                try {
                    searchPage = Site.isSearch(com.tyxy.agent.core.Wv.url());
                } catch (Throwable t0) {
                    searchPage = false;
                }
                if (searchPage) {
                    lastSendWhy = "当前是搜索引擎页面，不是对话页";
                    log("这一页是搜索结果页，不是对话页：拒发，免得把内容打进搜索框");
                    sendFails++;
                    if (UI != null) {
                        UI.onUserSent(false, "这一页是搜索引擎，不是对话页。先点「站点」换到能对话的站，我不会往搜索框里打字");
                    }
                    return false;
                }
                if (text != null && text.length() > longAtNow()) {
                    longText(text, manual);
                    return true;
                }
                Rate.clearSkip();
                if (!manual && System.currentTimeMillis() - manualAt < 12000L) {
                    letGo++;
                    if (letGo > 3) {
                        letGo = 0;
                        log("连续让路太多次，先停 3 秒再试");
                        Rate.nap(3000);
                    } else {
                        log("你刚发过消息，等 8 秒再发这一段（不丢）");
                        Rate.nap(8000);
                        if (Rate.skipped()) {
                            log("你点了立即发送，让路也不再等");
                        }
                    }
                } else {
                    letGo = 0;
                }
                if (!manual && UI != null) {
                    UI.waitIdle(3000);
                }
                String gate = Rate.gateSend(manual);
                if (Rate.skipped()) {
                    log("你点了立即发送，节奏等待直接跳过");
                }
                if (gate.length() > 0) {
                    lastSendWhy = "节奏拦住了：" + gate;
                    log("没发：" + gate);
                    sendFails = 0;
                    String lk = Rate.limitKind;
                    if ("day".equals(lk) || "night".equals(lk) || "hour".equals(lk) || "cool".equals(lk)) {
                        log("这是“这会儿先别发”，不是“发不出去”：任务停在这，不算故障");
                        if (UI != null) {
                            UI.onUserSent(false, gate);
                            UI.chatAdd("系统", gate + "\n任务先停在这，可以随时点「开始代理」接着来；这段时间不算出错，也不会把失败次数记到你头上。");
                        }
                        stop("day".equals(lk) ? "到今天的发送上限"
                                : ("night".equals(lk) ? "夜间静默"
                                : ("hour".equals(lk) ? "本小时排满，等窗口滚动" : "限流冷却")));
                        return false;
                    }
                    if (UI != null) {
                        UI.onUserSent(false, gate);
                    }
                    return false;
                }
                if (manual) {
                    Jitter.sleep(120, 320);
                } else {
                    Jitter.sleep(280, 950);
                }
                typing = true;
                if (!manual) {
                    String lgn = loginState();
                    if (lgn.contains("1")) {
                        log("页面停在登录页（没有输入框，只有密码框/登录字样）：自动重载一次");
                        Evt.add("send", "login-page reload");
                        if (UI != null) {
                            UI.chatAdd("系统", "网页像是被退回登录页了（页面上只有密码框或登录按钮），我自动重载一次。要重新登录我会在下面告诉你。");
                            UI.reloadPage();
                        }
                        waitLive(15000);
                        typing = true;
                    }
                }
                String alive = aliveState();
                if ("dead".equals(alive)) {
                    log("页面脚本确实没挂上，补挂一次再发（不含重新加载页面）");
                    if (UI != null) {
                        UI.inject();
                    }
                    if (!waitLive(5000)) {
                        lastSendWhy = "网页脚本挂不上";
                        log("脚本补挂之后还是没就位，这次先不发，免得打出半截字");
                        sendFails++;
                        if (UI != null) {
                            UI.onUserSent(false, "网页脚本没挂上：点右上「网页」看一眼，好之前我不会往输入框打字");
                        }
                        return false;
                    }
                    log("脚本已就位，开始注入");
                } else if ("unknown".equals(alive)) {
                    log("页面有点忙，读不到脚本状态：不重挂、直接试发");
                }
                final String js = "window.__tyxyAck=null;(window.Tyxy&&window.Tyxy.sendResult?window.Tyxy.sendResult(" + JSONObject.quote(text) + "):0)";
                WV.post(new Runnable() {
                    public void run() {
                        try {
                            WV.evaluateJavascript("window.__tyxyAck=null;" + js, null);
                        } catch (Throwable t) {
                        }
                    }
                });
                String ack = null;
                int lim0 = manual ? 6 : 10;
                for (int w0 = 0; w0 < lim0; w0++) {
                    Thread.sleep(150);
                    ack = readAck();
                    if (!noAck(ack)) {
                        break;
                    }
                }
                int guard = 0;
                int cap = text.length() > 1500 ? 110 : (manual ? 50 : 75);
                long progSeen = progAt;
                int stale = 0;
                while (!noAck(ack) && ack.contains("running") && guard++ < cap) {
                    if (progAt > progSeen) {
                        progSeen = progAt;
                        stale = 0;
                    } else {
                        stale++;
                    }
                    if (stale > 50) {
                        log("投递卡在「" + progKind + "」25 秒没往前走，不再干等");
                        break;
                    }
                    if (!running && text.length() > 200) {
                        break;
                    }
                    if (!manual && manualAt > tStart) {
                        log("你手动发了新消息，这一步先让出通道，不再占着发送锁");
                        return true;
                    }
                    Thread.sleep(500);
                    if (guard % 6 == 0) {
                        status("等网页回执 " + (guard / 2) + " 秒");
                    }
                    ack = readAck();
                }
                if (noAck(ack)) {
                    log("回执一时读不到（页面忙，不代表失败）：再读几次");
                    for (int i = 0; i < 3 && noAck(ack); i++) {
                        Thread.sleep(800);
                        ack = readAck();
                    }
                }
                if (noAck(ack)) {
                    String st = aliveState();
                    if ("dead".equals(st)) {
                        log("脚本真的掉了，补挂一次再试");
                        if (UI != null) {
                            UI.inject();
                        }
                        if (waitLive(5000)) {
                            WV.post(new Runnable() {
                                public void run() {
                                    try {
                                        WV.evaluateJavascript("window.__tyxyAck=null;" + js, null);
                                    } catch (Throwable t) {
                                    }
                                }
                            });
                            Thread.sleep(1600);
                            ack = readAck();
                        }
                    } else {
                        log("脚本在，只是回执读不出来：按页面忙处理，不重挂脚本（免得打断输入）");
                    }
                }
                if (noAck(ack)) {
                    log("拍一张现场状态（给诊断用）：" + clip(readJs("(function(){try{return JSON.stringify(window.Tyxy?window.Tyxy.probe():{noScript:1})}catch(e){return 'pe:'+e}})()", 2600)));
                }
                if (noAck(ack)) {
                    lastSendWhy = "网页脚本没回执（页面太忙或没挂上）";
                    sendFails++;
                    if (UI != null) {
                        UI.onUserSent(false, "网页脚本没回应：点右上「网页」看一眼，或点「修复网页」再发");
                    }
                    return false;
                }
                String flag = ackFlag(ack);

                if ("null".equals(flag) || ack.contains("running")) {
                    Rate.nap(2600);
                    ack = readAck();
                    flag = ackFlag(ack);
                    if (!("null".equals(flag) || ack.contains("running") || noAck(ack))) {
                        log("多等两秒回执就到了：" + cut(ack, 60));
                    }
                }
                if ("null".equals(flag) || ack.contains("running")) {
                    String sawIt = readJs("(function(){try{return (window.Tyxy&&window.Tyxy.seen&&window.Tyxy.seen(" + JSONObject.quote(text) + "))?'1':'0'}catch(e){return '0'}})()", 2200);
                    if (sawIt != null && sawIt.contains("1")) {
                        log("回执虽然含糊，但这段已经出现在对话里：算发出去了，不重发也不打断");
                        js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                        return true;
                    }
                    String genNow = readJs("(function(){try{var p=window.Tyxy&&window.Tyxy.probe&&window.Tyxy.probe();if(!p)return '0';return p.gen?'1':'0'}catch(e){return '0'}})()", 2200);
                    if (genNow != null && genNow.contains("1")) {
                        log("页面正在生成，说明这条已经出去了（回执只是没跟上），不重发");
                        js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                        return true;
                    }
                    log("回执没给准信（" + cut(ack, 60) + "），自动恢复一次：清输入框 → 重挂脚本 → 重发");
                    js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                    Rate.nap(1400);
                    if (UI != null) {
                        UI.inject(true);
                    }
                    waitLive(6000);
                    Rate.nap(500);
                    WV.post(new Runnable() {
                        public void run() {
                            try {
                                WV.evaluateJavascript("window.__tyxyAck=null;" + js, null);
                            } catch (Throwable t) {
                            }
                        }
                    });
                    Thread.sleep(1600);
                    ack = readAck();
                    for (int i = 0; i < 3 && noAck(ack); i++) {
                        Thread.sleep(900);
                        ack = readAck();
                    }
                    flag = ackFlag(ack);
                    if ("null".equals(flag) || ack.contains("running") || noAck(ack)) {
                        log("自动恢复也没拿到准信，第二次：只清输入框再发一遍");
                        js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                        Rate.nap(900);
                        WV.post(new Runnable() {
                            public void run() {
                                try {
                                    WV.evaluateJavascript("window.__tyxyAck=null;" + js, null);
                                } catch (Throwable t) {
                                }
                            }
                        });
                        Thread.sleep(1800);
                        ack = readAck();
                        flag = ackFlag(ack);
                    }
                    if ("null".equals(flag) || ack.contains("running") || noAck(ack)) {
                        lastSendWhy = "等网页回执超时：" + ack;
                        log("两次自动恢复后仍无准信，交给救援处理：" + cut(ack, 80));
                        sendFails++;
                        if (UI != null) {
                            UI.onUserSent(false, "网页两次没给回应，我已经自己修过两轮；它还这样我会自动重载页面，不用你点");
                        }
                        rescueCount = Math.max(rescueCount, 1);
                        return false;
                    }
                    log("自动恢复后拿到回执了：" + cut(ack, 60));
                }
                if ("false".equals(flag)) {
                    String why = pickMsg(ack);
                    lastSendWhy = "网页回了失败：" + why;
                    log("发送失败回执：" + ack);
                    if (why.indexOf("没发出去") >= 0 && recoverResend < RECOVER_RESEND_MAX) {
                        recoverResend++;
                        log("确认没发出去：先收拾页面、回原对话，再补发一次");
                        if (UI != null) {
                            UI.chatAdd("系统", "这条确认没发出去（页面给的是" + cut(why, 40) + "）。我先把弹层和残留清掉、回到原对话，然后补发一次。");
                        }
                        cleanNow();
                        Jitter.sleep(600, 950);
                        String sn = snapNow();
                        if (!taOk(sn)) {
                            log("清场后输入框不在，走完整恢复");
                            recover();
                        }
                        Jitter.sleep(800, 1300);
                        boolean r = sendBlock(text, manual);
                        if (r) {
                            recoverResend = 0;
                        }
                        return r;
                    }
                    if (why.indexOf("没发出去") >= 0 && refreshResend < REFRESH_RESEND_MAX) {
                        refreshResend++;
                        log("补发也没进去，第 3 层：刷新这个会话页，等输入框出来再重发一次");
                        if (UI != null) {
                            UI.chatAdd("系统", "补发一次还是没进对话（页面在静默拒绝）。我不放弃：刷新这个对话页，等输入框回来后把这条原样重发一次。");
                        }
                        reloadPageAndWait();
                        boolean r2 = sendBlock(text, manual);
                        if (r2) {
                            refreshResend = 0;
                        } else {
                            lastSendWhy = "刷新后重发仍未送达：" + lastSendWhy;
                        }
                        return r2;
                    }
                    if (why.indexOf("输入框") >= 0 || why.indexOf("留在") >= 0 || why.indexOf("落进") >= 0) {
                        js("try{window.Tyxy&&window.Tyxy.clearInput&&window.Tyxy.clearInput()}catch(e){}");
                        log("把网页输入框里剩下的半截字清掉，免得下一次又被它挡住");
                    }
                    sendFails++;
                    com.tyxy.agent.core.SiteStat.bad(this, why);
                    if (sendFails >= 2) {
                        log("连着发不出去，先把网页修一遍");
                        WV.post(new Runnable() {
                            public void run() {
                                WV.evaluateJavascript("try{window.Tyxy.repair()}catch(e){}", null);
                            }
                        });
                    }
                    if (UI != null) {
                        UI.onUserSent(false, why);
                        if (sendFails == 3) {
                            UI.chatAdd("系统", "已经连续 3 次没发出去。点右上「网页」看页面状态：被踢回登录、弹了验证、或输入框没拿到内容（半截字会挡发送）。修好后发一条任意消息即可恢复。");
                        }
                    }
                    return false;
                }
                sendFails = 0;
                recoverResend = 0;
                refreshResend = 0;
                sessMark();
                lowQuotaWarn();
                com.tyxy.agent.core.SiteStat.ok(this);
                pendClear();
                Rate.markSend();
                Rate.reward();
                lastSentText = text;
                sweepDraft(text);
                if (UI != null) {
                    UI.onUserSent(true, "");
                    UI.refocusInput();
                }
                return true;
            } catch (Throwable t) {
                String exmsg = String.valueOf(t);
                if (exmsg.indexOf("WebView method") >= 0 || exmsg.indexOf("Looper") >= 0) {
                    lastSendWhy = "软件内部线程错了（网页调用跑到后台线程），不是站点的问题";
                    log("发送异常（线程）：" + t);
                    final String rt = text;
                    com.tyxy.agent.core.Tasks.later("send-retry", 700L, new Runnable() {
                        public void run() {
                            sendBlock(rt, true);
                        }
                    });
                } else {
                    lastSendWhy = "发送异常 " + t.getClass().getSimpleName();
                    log("发送异常：" + t);
                }
                log("发送异常位置：" + trace(t));
                if (manual && UI != null) {
                    UI.onUserSent(false, lastSendWhy);
                }
                return false;
            } finally {
                typing = false;
            }
        }
    }

    static String trace(Throwable t) {
        if (t == null) {
            return "";
        }
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            String s = sw.toString();
            String[] ls = s.split("\n");
            StringBuilder b = new StringBuilder();
            int n = 0;
            for (int i = 0; i < ls.length && n < 6; i++) {
                String x = ls[i].trim();
                if (x.length() == 0) {
                    continue;
                }
                if (x.startsWith("at ") && x.indexOf("com.tyxy.agent") < 0 && n > 1) {
                    continue;
                }
                if (b.length() > 0) {
                    b.append(" / ");
                }
                b.append(x);
                n++;
            }
            return b.toString();
        } catch (Throwable t2) {
            return String.valueOf(t);
        }
    }

    static String cut(String s, int n) {
        if (s == null) {
            return "";
        }
        String t = s.trim();
        return t.length() > n ? t.substring(0, n) + "…" : t;
    }

    static String jsStr(String s) {
        StringBuilder b = new StringBuilder("'");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' || ch == '\'') {
                b.append('\\').append(ch);
            } else if (ch == '\n') {
                b.append("\\n");
            } else if (ch == '\r') {
                b.append("");
            } else if (ch < 32) {
                b.append(' ');
            } else {
                b.append(ch);
            }
        }
        return b.append('\'').toString();
    }

    String webType(String text) {
        if (text == null || text.length() == 0) {
            return "没给要打的字";
        }
        String arg = jsStr(text);
        String r = readJs("(function(){try{if(!window.Tyxy||!window.Tyxy.typeText)return 'noscript';"
                + "window.Tyxy.clearInput&&window.Tyxy.clearInput();"
                + "return window.Tyxy.typeText(" + arg + ")?'ok':'no';}catch(e){return 'err:'+e;}})()", 6000);
        try {
            Thread.sleep(600);
        } catch (Throwable t) {
        }
        String d = readJs("(function(){try{return window.Tyxy&&window.Tyxy.draft?String(window.Tyxy.draft()):'noscript';}catch(e){return 'err';}})()", 2500);
        String rr = r == null ? "?" : r.replace("\"", "").trim();
        if ("noscript".equals(rr)) {
            return "网页脚本没挂上，先点设置里的「重挂网页脚本」";
        }
        return "已经打到网页输入框（回执 " + rr + "，框里现在 " + (d == null ? "?" : d.replace("\"", "").trim()) + " 字）";
    }

    public void js(final String code) {
        try {
            WV.post(new Runnable() {
                public void run() {
                    try {
                        WV.evaluateJavascript(code, null);
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    public String readJs(String code) {
        return readJs(code, 1800);
    }

    public String readJs(String code, int waitMs) {
        if (WV == null) {
            return "";
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return null;
        }
        final Object lock = new Object();
        final String[] box = new String[1];
        WV.post(new Runnable() {
            public void run() {
                try {
                    WV.evaluateJavascript(code, new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String v) {
                            box[0] = v;
                            synchronized (lock) {
                                lock.notifyAll();
                            }
                        }
                    });
                } catch (Throwable t) {
                    synchronized (lock) {
                        lock.notifyAll();
                    }
                }
            }
        });
        synchronized (lock) {
            try {
                lock.wait(waitMs < 400 ? 400 : waitMs);
            } catch (Throwable t) {
            }
        }
        return box[0];
    }

    volatile String lastReplyText = "";

    public void takeOver() {
        if (running) {
            log("代理正在跑（第 " + step + " 步）。卡住了就点「停任务」再点「接手」，别在跑着的时候接手，会两条线抢同一台手机");
            if (UI != null) {
                UI.chatAdd("系统", "正在跑第 " + step + " 步。要重来请先「停任务」，再「接手」。");
            }
            return;
        }
        String t = lastReplyText;
        if (t == null || t.trim().length() == 0) {
            log("还没有可以接手的回复");
            return;
        }
        if (t.equals(lastHandled)) {
            log("这条回复已经执行过了，不重复跑（避免同一批操作做两遍）");
            if (UI != null) {
                UI.chatAdd("系统", "这条回复已经执行过了。想再跑一次就重新发一句。");
            }
            return;
        }
        final ArrayList<Tools.Call> calls = Tools.parse(t);
        if (calls.isEmpty()) {
            log("上一条回复里没有工具请求");
            return;
        }
        cfg = Cfg.load(UI);
        Rate.resume();
        running = true;
        step = 0;
        nudges = 0;
        lastHandled = "";
        lastReplyAt = System.currentTimeMillis();
        status("代理运行中");
        log("—— 接手执行上一条回复里的 " + Math.min(calls.size(), 3) + " 个工具 ——");
        Run.begin();
        busy = true;
        lastHandled = t;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    loop(calls);
                } catch (Throwable tt) {
                    log("工具循环异常：" + tt);
                    crash(tt);
                } finally {
                    busy = false;
                }
            }
        }, "tyxy-takeover");
    }

    static boolean looksUnfinished(String t) {
        if (t == null) {
            return false;
        }
        String[] k = new String[]{"下一步", "接下来", "还没做", "没做完", "未完成", "待会儿继续", "我继续", "稍后继续", "马上继续"};
        for (int i = 0; i < k.length; i++) {
            if (t.indexOf(k[i]) >= 0) {
                return true;
            }
        }
        return false;
    }

    static String sampleOf(String errs) {
        try {
            java.util.regex.Matcher m = TAG_NAME.matcher(errs);
            while (m.find()) {
                String nm = m.group(1);
                boolean ok = false;
                for (int i = 0; i < Tools.NAMES.length; i++) {
                    if (Tools.NAMES[i].equals(nm)) {
                        ok = true;
                        break;
                    }
                }
                if (!ok) {
                    continue;
                }
                String sec = null;
                try {
                    sec = Docs.section(nm);
                } catch (Throwable t0) {
                    sec = null;
                }
                if (sec == null || sec.length() == 0) {
                    continue;
                }
                String[] lines = sec.split("\n");
                StringBuilder one = new StringBuilder();
                for (int j = 0; j < lines.length && one.length() < 200; j++) {
                    String ln = lines[j].trim();
                    if (ln.length() == 0) {
                        continue;
                    }
                    if (ln.indexOf("没有长手册") >= 0) {
                        continue;
                    }
                    if (one.length() > 0) {
                        one.append('\n');
                    }
                    one.append(ln);
                }
                String o = one.toString();
                if (o.length() > 260) {
                    o = o.substring(0, 260) + "…";
                }
                return "\n\nfor reference, how <" + nm + "> is written:\n" + o;
            }
        } catch (Throwable t) {
        }
        return "";
    }

    public void onReply(final String text) {
        if (text != null && text.trim().length() > 0 && com.tyxy.agent.core.ReplyClean.looksLandingPage(text)) {
            log("像落地页/营销正文，不当作 AI 回复上屏：" + brief(text));
            Evt.add("recv", "落地页正文已拦，" + text.length() + " 字");
            return;
        }
        lastReplyAt = System.currentTimeMillis();
        if (rescueCount > 0) {
            log("有回复了，救援计数归零（之前救过 " + rescueCount + " 次）");
            rescueCount = 0;
        }
        if (text != null && text.trim().length() > 0) {
            lastReplyText = text;
            if (!passive && UI != null) {
                try {
                    String hs = com.tyxy.agent.Site.host(com.tyxy.agent.core.Wv.url());
                    if (hs.length() > 0) {
                        long oldT = com.tyxy.agent.Cfg.siteLive(UI, hs);
                        long nowT = System.currentTimeMillis();
                        if (nowT - oldT > 600000L) {
                            com.tyxy.agent.Cfg.siteLiveSet(UI, hs, nowT);
                            log("这一站真收到回复了，记一笔：" + hs);
                        }
                    }
                } catch (Throwable t0) {
                }
            }
        }
        if (Rate.watch(text)) {
            log("回复里出现限流/繁忙信号，已进入退避");
        }
        if (text != null && text.trim().length() > 0 && !text.equals(lastShown)) {
            lastShown = text;
            if (UI != null) {
                UI.chatAdd("AI", text);
            }
        }
        if (!running) {
            if (passive || innerMute) {
                log("（API 专用/被动模式：只把回复交出去，不认工具、不执行）AI：" + brief(text));
                return;
            }
            boolean wants = Tools.parse(lastReplyText).size() > 0 && !lastReplyText.equals(lastHandled);
            boolean auto = false;
            try {
                auto = Cfg.load(UI).autoTakeover;
            } catch (Throwable t) {
            }
            if (wants && auto) {
                log("代理没开，但这条要动手机，自动接手执行（不用点「接手」）");
                if (UI != null) {
                    UI.chatAdd("系统", "代理没开，这条要动手机，我自己接手，你不用点。");
                }
                takeOver();
                return;
            }
            log(wants ? "AI 想操作手机，但代理没开（点「接手」就执行这条）" : "（未开始代理，收到回复只记账）AI：" + brief(text));
            if (wants && UI != null) {
                UI.chatAdd("系统", "这条回复里有工具请求，但代理没开。点上面「接手」就会按这条执行。");
                try {
                    UI.askTakeover();
                } catch (Throwable t) {
                }
            }
            return;
        }
        if (text == null || text.trim().length() == 0) {
            return;
        }
        if (passive || innerMute) {
            log("（被动/API 模式：只把回复交出去，不认工具、不执行）AI：" + brief(text));
            return;
        }
        if (busy) {
            pending = text;
            log("上一批工具还没跑完，这条回复先排队");
            return;
        }
        if (text.equals(lastHandled) && System.currentTimeMillis() - lastHandledAt < 60000) {
            return;
        }
        lastHandled = text;
        lastHandledAt = System.currentTimeMillis();
        log("AI：" + brief(text));
        final ArrayList<Tools.Call> calls = Tools.parse(text);
        Evt.add("recv", "AI 回复 " + text.length() + "字，解析到 " + calls.size() + " 个工具" + ToolNames(calls));
        if (calls.size() > BATCH) {
            log("AI 一次发了 " + calls.size() + " 个操作，分批自动接着跑，不丢");
            if (UI != null) {
                UI.chatAdd("系统", "AI 一次发了 " + calls.size() + " 个操作，先跑前 " + BATCH
                        + " 个，剩下的分批自动接着执行，不会丢。");
            }
        }
        if (Tools.errors.size() > 0) {
            Manual.bumpBad(UI);
        }
        if (calls.isEmpty() && Tools.errors.size() > 0 && nudges < 3) {
            nudges++;
            StringBuilder e = new StringBuilder();
            for (int i = 0; i < Tools.errors.size(); i++) {
                e.append("- ").append(Tools.errors.get(i)).append('\n');
            }
            log("标签解析失败：" + e.toString().replace('\n', ' '));
            final String hint = "your last message had a tag i could not run:\n" + e.toString()
                    + "\nformat: <exec>cmd</exec> or <tap x=\"1\" y=\"2\"/> self-closed, attribute values quoted, one tool per message. fix and resend. If a name or attribute is uncertain, call <help topic=\"tools\"/> once instead of guessing."
                    + sampleOf(e.toString());
            com.tyxy.agent.core.Pool.bg(new Runnable() {
                public void run() {
                    try {
                        Thread.sleep(1500);
                    } catch (Throwable t) {
                    }
                    if (running) {
                        sendBlock(hint);
                    }
                }
            }, "tyxy-fix");
            status("标签写错，已让 AI 重写");
            return;
        }
        if (calls.isEmpty()) {
            if (cfg.autoContinue && nudges < 1 && looksUnfinished(text)) {
                nudges++;
                log("它自己说还没做完，催一次接着干（第 " + nudges + " 次）");
                com.tyxy.agent.core.Pool.bg(new Runnable() {
                    public void run() {
                        try {
                            Thread.sleep(2500);
                        } catch (Throwable t) {
                        }
                        if (running) {
                            sendBlock("continue. emit exactly one tool tag, no explanation, no extra tags.");
                        }
                    }
                }, "tyxy-nudge");
                status("等 AI 给工具标签");
                return;
            }
            status("AI 没有请求工具，待命");
            log("这条回复里没有工具标签，停在这一步。继续就自己发消息，或点「开始代理」重发说明书。");
            Run.end(Run.DONE, "");
            Task.get().finish(true, text.length() > 120 ? text.substring(0, 120) : text);
            if (UI != null) {
                TaskStore.markDone(UI);
            }
            if (UI != null) {
                try {
                    ArrayList<Step> sn = snapshot();
                    if (!sn.isEmpty()) {
                        int okN = 0;
                        int badN = 0;
                        long total = 0;
                        String firstBad = "";
                        ArrayList<String> badDetails = new ArrayList<String>();
                        for (int i = 0; i < sn.size(); i++) {
                            Step ss = sn.get(i);
                            if (ss.ok) {
                                okN++;
                            } else {
                                badN++;
                                badDetails.add(ss.detail);
                                if (firstBad.length() == 0) {
                                    firstBad = ss.desc;
                                }
                            }
                            total += ss.ms;
                        }
                        String rep = com.tyxy.agent.core.FinishReport.report(sn.size(), okN, badN, total, firstBad);
                        String group = com.tyxy.agent.core.FailGroup.agg(badDetails);
                        if (group.length() > 0) {
                            rep = rep + "\n" + group;
                        }
                        log(rep);
                        if (UI != null) {
                            UI.chatAdd("系统", rep);
                        }
                        Evt.add("report", rep);
                        StringBuilder sm = new StringBuilder();
                        int from = Math.max(0, sn.size() - 5);
                        for (int i = from; i < sn.size(); i++) {
                            Step st = sn.get(i);
                            sm.append(st.ok ? "✓ " : "✗ ").append(st.desc).append('\n');
                        }
                        String last = text.trim();
                        if (last.length() > 160) {
                            last = last.substring(0, 160) + "…";
                        }
                        sm.append("AI 收尾：").append(last);
                        Memo.autoLog(UI, sm.toString());
                        log("已把这次收尾写进记忆（下次开始自动带上）");
                        Hist.add(UI, "done", "AI 收工", new ArrayList<Step>(sn), last);
                        com.tyxy.agent.core.Resume.clear(UI);
                    }
                } catch (Throwable t) {
                }
                UI.runOnUiThread(new Runnable() {
                    public void run() {
                        android.widget.Toast.makeText(UI, "AI 这轮没有要动手，任务告一段落", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            }
            return;
        }
        nudges = 0;
        busy = true;
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    loop(calls);
                } catch (Throwable t) {
                    log("工具循环异常：" + t);
                    crash(t);
                } finally {
                    busy = false;
                    String p = pending;
                    pending = null;
                    if (p != null && running) {
                        log("处理排队中的回复");
                        onReply(p);
                    }
                }
            }
        }, "tyxy-tool");
    }

    static String uiRisk(Tools.Call c) {
        if (c == null) {
            return "";
        }
        String n = c.name == null ? "" : c.name;
        boolean ui = n.equals("tap") || n.equals("click") || n.equals("longpress") || n.equals("scrollto");
        if (!ui) {
            return "";
        }
        String t = (Tools.attr(c.attrs, "text") + " " + (c.body == null ? "" : c.body)).trim();
        if (t.length() == 0) {
            int x = (int) Tools.num(Tools.attr(c.attrs, "x"), -1);
            int y = (int) Tools.num(Tools.attr(c.attrs, "y"), -1);
            int ix = (int) Tools.num(Tools.attr(c.attrs, "idx"), -1);
            if (ix >= 0) {
                Ui.El e = Ui.byIndex(ix);
                if (e != null) {
                    t = e.text.length() > 0 ? e.text : e.id;
                }
            } else if (x >= 0 && y >= 0) {
                t = Ui.textAt(x, y);
            }
        }
        if (t.length() == 0) {
            return "";
        }
        String l = t.toLowerCase(java.util.Locale.US);
        String[] kw = {"删除", "卸载", "清空", "重置", "格式化", "退出登录", "注销", "解绑", "解约",
                "支付", "付款", "转账", "发红包", "购买", "下单", "确认支付", "拉黑", "举报"};
        for (int i = 0; i < kw.length; i++) {
            if (l.indexOf(kw[i]) >= 0) {
                return kw[i] + " 这类操作";
            }
        }
        return "";
    }

    Step findStep(int n) {
        synchronized (steps) {
            for (int i = steps.size() - 1; i >= 0; i--) {
                Step s = steps.get(i);
                if (s.n == n) {
                    return s;
                }
            }
        }
        return null;
    }

    public void retryStep(final int n) {
        if (running) {
            log("正在跑，先「停任务」再重试某一步");
            if (UI != null) {
                UI.chatAdd("系统", "现在正在跑第 " + step + " 步，等它停了再重试某一 步。");
            }
            return;
        }
        Step t = findStep(n);
        if (t == null || t.raw == null || t.raw.trim().length() == 0) {
            log("第 " + n + " 步没有可重试的内容");
            return;
        }
        final ArrayList<Tools.Call> cs = Tools.parse(t.raw);
        if (cs.isEmpty()) {
            log("第 " + n + " 步的原始指令解析不出来，跳过");
            return;
        }
        cfg = Cfg.load(UI);
        Rate.resume();
        running = true;
        Run.beginIfIdle();
        status("重试第 " + n + " 步");
        log("重试第 " + n + " 步：" + t.desc);
        Evt.add("retry", "第 " + n + " 步 " + t.tool);
        com.tyxy.agent.core.Pool.bg(new Runnable() {
            public void run() {
                try {
                    loop(cs);
                } catch (Throwable tt) {
                    log("重试这一步时出错了：" + tt);
                    crash(tt);
                } finally {
                    busy = false;
                }
            }
        }, "tyxy-retry");
    }

    void crash(Throwable t) {
        String m = String.valueOf(t);
        Evt.add("err", "loop " + m);
        running = false;
        busy = false;
        Run.end(Run.FAIL, "程序内部出错");
        status("内部出错，已停下");
        Task.get().finish(false, "内部出错 " + m);
        saveResume("程序内部出错：" + m);
        try {
            TaskStore.save(UI, "内部出错：" + m, true);
        } catch (Throwable t2) {
        }
        if (UI != null) {
            UI.chatAdd("系统", "这一步程序内部出错了，我已经停下，不会一直空转读秒：\n" + m
                    + "\n点「继续」会把这一步重发一次；要是还这样，把「诊断」导出来发我。");
        }
    }

    static String ToolNames(ArrayList<Tools.Call> cs) {
        if (cs == null || cs.isEmpty()) {
            return "";
        }
        StringBuilder b = new StringBuilder("：");
        for (int i = 0; i < cs.size() && i < 5; i++) {
            if (i > 0) {
                b.append(',');
            }
            b.append(cs.get(i).name);
        }
        return b.toString();
    }

    static boolean isMutating(String n) {
        return n.equals("tap") || n.equals("click") || n.equals("type") || n.equals("longpress")
                || n.equals("scroll") || n.equals("key");
    }

    final ArrayList<String> actHist = new ArrayList<String>();

    String loopSig(Tools.Call c) {
        String at = c.attrs == null ? "" : c.attrs.trim();
        String bd = c.body == null ? "" : c.body.trim();
        String s = (c.name == null ? "?" : c.name) + "|" + at + "|" + bd;
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    int sameTail(String sig) {
        int n = 0;
        for (int i = actHist.size() - 1; i >= 0; i--) {
            if (actHist.get(i).equals(sig)) {
                n++;
            } else {
                break;
            }
        }
        return n;
    }

    boolean twoCycle(String sig) {
        int n0 = actHist.size();
        if (n0 < 3) {
            return false;
        }
        String a1 = actHist.get(n0 - 1);
        String b1 = actHist.get(n0 - 2);
        if (a1.equals(b1) || !a1.equals(sig)) {
            return false;
        }
        int pair = 0;
        for (int i = n0 - 1; i >= 1; i -= 2) {
            if (!actHist.get(i).equals(a1) || !actHist.get(i - 1).equals(b1)) {
                break;
            }
            pair++;
        }
        return pair >= 2;
    }

    String guardLoop(Tools.Call c, String sig) {
        int rep = sameTail(sig);
        boolean ui = isMutating(c.name);
        if (ui && rep >= 2) {
            return "stop";
        }
        if (!ui && rep >= 7) {
            return "stop";
        }
        if (!ui && rep >= 3) {
            return "warn";
        }
        if (twoCycle(sig) && rep >= 1) {
            return ui ? "stop" : "warn";
        }
        return "";
    }

    void noteAct(String sig) {
        actHist.add(sig);
        while (actHist.size() > 24) {
            actHist.remove(0);
        }
    }

    static String tagOf(Tools.Call c) {
        String at = c.attrs == null ? "" : c.attrs;
        String bd = c.body == null ? "" : c.body;
        if (bd.trim().length() > 0) {
            return "<" + c.name + (at.length() > 0 ? " " + at : "") + ">" + bd + "</" + c.name + ">";
        }
        return "<" + c.name + (at.length() > 0 ? " " + at : "") + "/>";
    }

    Step executeStep(Tools.Call c) {
        Step st = new Step();
        st.n = step;
        st.tool = c.name;
        st.desc = Tools.describe(c);
        st.raw = tagOf(c);
        if (UI != null && (c.name.equals("tap") || c.name.equals("longpress") || c.name.equals("swipe")
                || c.name.equals("key") || c.name.equals("type") || c.name.equals("open")
                || c.name.equals("shot") || c.name.equals("ui") || c.name.equals("wake"))) {
            try {
                UI.waitUnlock(120);
            } catch (Throwable t) {
            }
        }
        String rk = uiRisk(c);
        if (rk.length() > 0 && UI != null && Cfg.load(UI).confirmRisky && !UI.confirmBlocking("确认这一步？",
                "这一步会" + rk + "：\n" + st.desc + "\n\n点错了不好恢复，所以先问一句。")) {
            st.ok = false;
            st.ms = 0;
            st.detail = Tools.wrap(c.name, "denied", "用户拒绝了这一步：" + st.desc + "。换更保守的做法，或先 <ask> 问清楚。");
            Evt.add("guard", "用户拒绝高风险：" + st.desc);
            Task.get().fail(st.desc + "：用户拒绝");
            log("这一步（" + st.desc + "）风险高，用户没同意，跳过");
            return st;
        }
        final boolean mutating = isMutating(c.name);
        String sigBefore = mutating ? Ui.signature() : "";
        Run.set(Run.EXEC);
        log("工具 " + step + "：" + st.desc);
        KeepService.progress("第 " + step + " 步 · " + st.desc);
        Rate.stepGate();
        long t0 = System.currentTimeMillis();
        String res;
        String sig = c.name + "|" + c.attrs + "|" + c.body;
        int same;
        synchronized (sigs) {
            Integer cnt = sigs.get(sig);
            same = cnt == null ? 1 : cnt.intValue() + 1;
            if (sigs.size() > 400) {
                sigs.clear();
            }
            sigs.put(sig, Integer.valueOf(same));
        }
        if (same > 3) {
            res = Tools.wrap(c.name, "blocked", "同一个调用这次任务里已经第 " + same + " 次，先别重复，换个做法或先 <ocr/> 看当前界面再决定");
            st.ok = false;
            Evt.add("guard", "重复调用 " + c.name + " 第 " + same + " 次，已拦");
        } else if (mutating && cfg.confirmTouch && UI != null
                && !UI.confirmBlocking("AI 要动手", "第 " + step + " 步 · " + st.desc)) {
            res = Tools.wrap(c.name, "denied", "用户拒绝了这一步：" + st.desc + "。换个更保守的做法，或先用 <ask> 问清楚。");
            st.ok = false;
            Evt.add("guard", "用户拒绝 " + st.desc);
        } else if (c.name.equals("exec")) {
            String risk = Guard.risk(c.body);
            if (risk.length() > 0 && UI != null && !UI.confirmBlocking("危险命令", risk + "：\n" + c.body.trim())) {
                res = Tools.wrap("exec", "denied", "用户拒绝了这条命令：" + risk);
                st.ok = false;
                Evt.add("guard", "用户拒绝危险命令 " + risk);
            } else {
                res = Tools.run(c);
            }
        } else if (c.name.equals("shot")) {
            res = shot(c);
        } else if (c.name.equals("image")) {
            res = image(c);
        } else if (c.name.equals("file")) {
            res = file(c);
        } else if (c.name.equals("fileread")) {
            res = fileread(c);
        } else {
            res = Tools.run(c);
        }
        if (res == null) {
            res = Tools.wrap(c.name, "error", "工具没有返回内容");
        }
        st.ms = System.currentTimeMillis() - t0;
        if (mutating) {
            try {
                long t1 = System.currentTimeMillis();
                String sig1 = sigBefore;
                while (System.currentTimeMillis() - t1 < 1000) {
                    Thread.sleep(120);
                    sig1 = Ui.signature();
                    if (sigBefore.length() == 0 || !sigBefore.equals(sig1)) {
                        break;
                    }
                }
                String lbl = (Tools.attr(c.attrs, "text") + " " + (c.body == null ? "" : c.body)).trim();
                if (lbl.length() == 0) {
                    String gid = Tools.attr(c.attrs, "id");
                    if (gid.length() == 0) {
                        gid = Tools.attr(c.attrs, "res");
                    }
                    if (gid.length() == 0) {
                        gid = Tools.attr(c.attrs, "rid");
                    }
                    if (gid.length() > 0) {
                        lbl = gid;
                    }
                }
                if (lbl.length() == 0) {
                    int gx = (int) Tools.num(Tools.attr(c.attrs, "x"), -1);
                    int gy = (int) Tools.num(Tools.attr(c.attrs, "y"), -1);
                    if (gx >= 0 && gy >= 0) {
                        lbl = Ui.textAt(gx, gy);
                    }
                }
                String mem0 = lbl.length() == 0 ? "" : HitMem.note(UI, Ui.pkg(), lbl);
                boolean stepOk = sigBefore.length() > 0 && !sigBefore.equals(sig1);
                String wayNow = "";
                if (res != null) {
                    int wi = res.indexOf(" 走=");
                    if (wi > 0) {
                        int we = res.indexOf('\n', wi);
                        wayNow = res.substring(wi + 4, we < 0 ? res.length() : we).trim();
                        if (wayNow.indexOf('"') >= 0) {
                            wayNow = wayNow.substring(0, wayNow.indexOf('"'));
                        }
                    }
                }
                HitMem.mark(UI, Ui.pkg(), lbl, stepOk, wayNow);
                if (mem0.length() > 0 && res != null) {
                    String mlb = lbl.length() > 20 ? lbl.substring(0, 20) + "…" : lbl;
                    res = com.tyxy.agent.core.Attach.onto(res, "\n（「" + mlb + "」" + mem0.trim()
                            + "；这次没成就别重复，换 id、换文字、或 <ocr/> 出坐标再 <tap/>）");
                }
                if (sigBefore.length() > 0 && sigBefore.equals(sig1) && Tools.metaOk(res)) {
                    res = com.tyxy.agent.core.Attach.onto(res, "\n（界面 750ms 内没有变化，这一步可能没生效；先 <ui/> 看看当前元素再换招）");
                }
            } catch (Throwable t) {
            }
        }
        try {
            String key = c.name + "|" + (c.body == null ? "" : c.body) + "|" + (c.attrs == null ? "" : c.attrs.toString());
            if (res != null && res.length() > 400 && key.equals(lastResKey) && res.equals(lastResBody)) {
                res = res.substring(0, 260) + "\n…（这次的结果和上一次同一个调用一模一样，后面省略，别再重复调同一个东西）\n</result>";
                if (!res.contains("<result")) {
                    res = "<result tool=\"" + c.name + "\" meta=\"ok\">" + res;
                }
            }
            lastResKey = key;
            lastResBody = res;
        } catch (Throwable t) {
        }
        Task.get().tick();
        if (!st.ok) {
            String b = res == null ? "" : res;
            if (b.length() > 120) {
                b = b.substring(0, 120);
            }
            Task.get().fail(st.desc + "：" + b.replace('\n', ' '));
        }
        if (cfg != null && Task.get().steps > Task.get().budget) {
            res = (res == null ? "" : res) + "\n<hint>已经第 " + Task.get().steps + " 步，超过这轮预算 "
                    + Task.get().budget + " 步。别再硬推：把现在做到哪、卡在哪写清楚交回用户，或者用 <ask> 问一句。</hint>";
        }
        res = com.tyxy.agent.core.ResultSum.compress(res);
        res = Ctx.fit(res);
        st.detail = res;
        st.ok = st.ok && !Tools.metaBad(res);
        if (!st.ok) {
            if (c.name.equals(failTool)) {
                failToolN++;
            } else {
                failTool = c.name;
                failToolN = 1;
            }
            if (failToolN >= 3 && res != null && res.contains("</result>")) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n<hint>同一个工具（" + c.name + "）已经连续失败 " + failToolN
                        + " 次。别再照原样重试：先 <ui/> 或 <shot/> 看清现在到底是什么界面，再换一个工具或换一种写法；"
                        + "要是判断不了，用 <ask> 问用户一句话。</hint>");
            }
        } else if (c.name.equals(failTool)) {
            failToolN = 0;
        }
        if (!st.ok && "exec".equals(c.name) && c.body != null) {
            Heal.Fix hf = Heal.plan(c.body, res);
            if (hf != null && hf.cmd != null && hf.cmd.trim().length() > 0 && !hf.cmd.trim().equals(c.body.trim())) {
                log("自愈：换 " + hf.why);
                Evt.add("heal", hf.why + " → " + brief(hf.cmd));
                try {
                    Rate.stepGate();
                } catch (Throwable t) {
                }
                Tools.Call c2 = new Tools.Call();
                c2.name = "exec";
                c2.attrs = c.attrs;
                c2.body = hf.cmd;
                String r2 = Tools.run(c2);
                boolean ok2 = r2 != null && !Tools.metaBad(r2);
                if (ok2) {
                    res = com.tyxy.agent.core.Attach.onto(r2, "\n<healed>上面这条是自动降级重试的结果：" + hf.why + "</healed>");
                    st.ok = true;
                } else {
                    res = com.tyxy.agent.core.Attach.onto(res, "\n<heal>已自动试过降级写法（" + hf.why + "），也失败了，别再重复原写法。</heal>");
                }
                st.detail = res;
            }
        }
        if (!st.ok && mutating) {
            String alt = "\n<hint>界面动作没生效。别用同样坐标重发：先 <ui/> 看元素，用 <tap index=\"n\"/>、<tap text=\"…\"/> 或 <scrollto text=\"…\"/> 点；"
                    + "要更准的图用 <shot grid=\"200\"/>（图上标好了真实坐标数字）。</hint>";
            res = com.tyxy.agent.core.Attach.onto(res, alt);
            st.detail = res;
        }
        if (!st.ok) {
            String hn = diagnose(res);
            if (hn.length() > 0 && !res.contains("<hint>")) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n<hint>" + hn + "</hint>");
                st.detail = res;
            }
        }
        Evt.add("exec", c.name + (st.ok ? " ok " : " fail ") + st.ms + "ms " + brief(st.desc));
        Run.stepDone(step, st.ok);
        return st;
    }

    String diagnose(String res) {
        return com.tyxy.agent.core.Diag.classify(res);
    }

    void loop(ArrayList<Tools.Call> calls) {
        ArrayList<Tools.Call> rest = new ArrayList<Tools.Call>();
        for (int q = BATCH; q < calls.size(); q++) {
            rest.add(calls.get(q));
        }
        ArrayList<Tools.Call> batch = calls;
        while (true) {
        int n = Math.min(batch.size(), BATCH);
        Tools.batchTotal = n;
        boolean hardStop = false;
        for (int i = 0; i < n && running; i++) {
            Tools.Call c = batch.get(i);
            Tools.batchNo = i + 1;
            step++;
            synchronized (steps) {
                while (steps.size() > 300) {
                    steps.remove(0);
                }
            }
            if (step > cfg.maxSteps) {
                log("步数到上限 " + cfg.maxSteps + "，自动停");
                if (UI != null) {
                    UI.chatAdd("系统", "这轮跑到步数上限（" + cfg.maxSteps + " 步），任务可能没完。点「继续」接着跑；嫌小就点上面的「步骤」把上限调大。");
                }
                TaskStore.save(UI, "步数到上限中断：工具 " + c.name, true);
                Evt.add("limit", "步数到上限 " + cfg.maxSteps);
                stop("跑到步数上限");
                return;
            }
            String sig = loopSig(c);
            String lg = guardLoop(c, sig);
            if ("stop".equals(lg)) {
                log("同一动作已经重复好几次，停手");
                if (UI != null) {
                    UI.chatAdd("系统", "这一步（" + Tools.describe(c) + "）和前面几步几乎一样，再点下去就是在原地打转。我停了。"
                            + "换个思路：先点「读屏」看当前界面，或者直接告诉我卡在哪一步。");
                }
                Evt.add("limit", "重复动作熔断 " + sig);
                stop("原地打转");
                return;
            }
            noteAct(sig);
            Step st;
            try {
                st = executeStep(c);
            } catch (Throwable et) {
                log("这一步执行时出错了：" + et);
                Evt.add("err", "step " + et);
                st = new Step();
                st.n = step;
                st.tool = c.name;
                st.desc = Tools.describe(c);
                st.ms = 0;
                st.ok = false;
                st.detail = Tools.wrap(c.name, "error", "这一步执行时程序内部出错：" + et
                        + "。换个做法重试一次，或者先 <ui/> 看当前界面再决定。");
            }
            if ("warn".equals(lg)) {
                String warn = "\n<hint>同一个操作你已经重复好几次、结果没变。先看当前状态（<ui/> 或换个查看方式），别再用同样参数重发。</hint>";
                st.detail = st.detail + warn;
            }
            if (st.ok) {
                failStreak = 0;
            } else {
                failStreak++;
            }
            synchronized (steps) {
                steps.add(st);
            }
            ledger(st);
            refreshSteps();
            TaskStore.progress(UI, step, c.name, st.ok, st.desc);
            if (failStreak >= 6) {
                log("连续 " + failStreak + " 步都没成功，停下来，免得一直空转烧额度");
                if (UI != null) {
                    UI.chatAdd("系统", "连着 6 步都没成功，我先停了。翻一下上面的 ✗ 那几行，通常第一条就是真原因（权限没给、界面变了、字段写错）。");
                }
                Evt.add("limit", "连续失败 " + failStreak + " 步，熔断");
                stop("连续失败 6 步");
                return;
            }
            if (UI != null) {
                UI.chatResult(st.ok, st.desc, st.ms, st.detail);
            }
            if (!st.ok && isMutating(c.name) && i + 1 < n) {
                log("这一步（" + c.name + "）没成功，后面 " + (n - i - 1) + " 个界面动作不再执行");
                if (UI != null) {
                    UI.chatAdd("系统", "「" + st.desc + "」没成功，后面几个点击我跳过了，免得在错的界面上继续点。");
                }
                Evt.add("guard", "mutating 失败，中止后续 " + (n - i - 1) + " 个");
                try {
                    String tail = "\n[提醒：这次一次发了 " + batch.size() + " 个标签，第 "
                            + (i + 1) + " 个（" + c.name + "）失败，剩下的没执行。先 <ui/> 看当前界面，再决定下一步，别连着点。]";
                    sendWithRetry(com.tyxy.agent.core.Attach.onto(st.detail, tail));
                } catch (Throwable t) {
                }
                return;
            }
            log("结果：" + brief(st.detail) + "（" + (st.ms / 1000.0) + " 秒）");
            int wait = cfg.delayMin;
            if (cfg.delayMax > cfg.delayMin) {
                wait += RND.nextInt(cfg.delayMax - cfg.delayMin);
            }
            log("等 " + (wait / 1000.0) + " 秒再回填");
            try {
                Thread.sleep(wait);
            } catch (Throwable t) {
            }
            if (!running) {
                return;
            }
            String res = st.detail;
            if (step % 8 == 0 && UI != null) {
                String goal = TaskStore.read(UI)[1];
                if (goal.length() > 0) {
                    ArrayList<Step> rs = snapshot();
                    int okN = 0;
                    int badN = 0;
                    for (int qi = 0; qi < rs.size(); qi++) {
                        if (rs.get(qi).ok) {
                            okN++;
                        } else {
                            badN++;
                        }
                    }
                    String rv = com.tyxy.agent.core.Review.anchor(goal, step, okN, badN);
                    res = com.tyxy.agent.core.Attach.onto(res, "\n" + rv);
                }
            }
            if (i == 0 && Tools.unknown.size() > 0) {
                StringBuilder ub = new StringBuilder();
                for (int q = 0; q < Tools.unknown.size(); q++) {
                    if (q > 0) {
                        ub.append('、');
                    }
                    ub.append('<').append(Tools.unknown.get(q)).append('>');
                }
                log("AI 用了不存在的标签：" + ub);
                Evt.add("guard", "未知标签 " + ub);
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒：你写的 " + ub + " 不是能执行的工具，这部分我没做。"
                        + "用 <help/> 看现有标签，或换成本机支持的那些重发。]");
            }
            if (i == 0 && !rest.isEmpty()) {
                StringBuilder left = new StringBuilder();
                for (int q = 0; q < rest.size(); q++) {
                    if (q > 0) left.append('、');
                    left.append(Tools.describe(rest.get(q)));
                }
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒：这批后面还有 " + rest.size()
                        + " 个动作会自动接着执行，不会丢：" + left
                        + "。以后尽量一次一到两个标签，便于逐条核对结果。]");
            }
            String esig = loopSig(c).replaceAll("\\s+", "");
            if (esig.equals(lastSig) && !st.ok) {
                sigBad++;
            } else if (!esig.equals(lastSig)) {
                lastSig = esig;
                sigBad = st.ok ? 0 : 1;
            } else {
                sigBad = 0;
            }
            if (st.ok) {
                failRun = 0;
            } else {
                failRun++;
            }
            if (failRun == 3) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 这一段已经连着 3 次没成。别再换同一种写法重试，按顺序试出路：\n"
                        + "1) 换通道：去掉 via 让它自己挑，或 <priv/> 看哪条真能用；\n"
                        + "2) 换工具：命令行能做的多半有专用标签（<http>/<json>/<read>/<ui>/<tap>/<panel>）；\n"
                        + "3) 先诊断：<panel do=\"sendcheck\"/> 看发送链路，<panel do=\"selftest\"/> 看逻辑层，<web/> 看页面状态；\n"
                        + "4) 问用户一句：<ask>…</ask> 拿人手上的信息，比继续猜省事；\n"
                        + "5) 真的做不了就一句中文说清卡在哪、还差什么，不要反复抱怨同一件事。]");
            }
            if (failRun == 6) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 已经连败 6 次，说明现在这条路根本走不通。下一步必须换东西：\n"
                        + "换通道（去掉 via）、换工具（同一个目的有别的标签能做）、或换信息来源（别在猜，先读真数据）。\n"
                        + "再发同一种写法，结果不会变。]");
                Evt.add("guard", "连败 6 次，要求换方向");
            }
            if (failRun >= 10) {
                hardStop = true;
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 已经连败 " + failRun + " 次，我这边先停手了。"
                        + "别再发新的工具标签，用一句中文把卡在哪、试过什么、还差什么讲清楚。]");
                Evt.add("guard", "连败 " + failRun + " 次，自动停下");
            }
            if (failRun > 3 && failRun % 5 == 0) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 已经连败 " + failRun + " 次了，方向不对。停下来：用一句中文告诉用户卡在哪，或 <ask> 问一个具体问题。]");
            }
            if (sigBad == 2) {
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 这条命令你已经连着发了 " + (sigBad + 1)
                        + " 次，都没成，再发同样的还是这个结果。换一条：改参数、换通道（去掉 via 让它自己挑）、"
                        + "或者干脆换工具（<http> 拿返回 / <read> 看文件 / <ui> 看界面）。"
                        + "通道本身不通的话，先在设置里看通道状态，别在这条命令上磨。]");
                Evt.add("guard", "同一条命令连续失败 " + (sigBad + 1) + " 次");
            }
            if (i == 0 && Tools.dsmlUsed) {
                Tools.dsmlUsed = false;
                res = com.tyxy.agent.core.Attach.onto(res, "\n[提醒] 刚才那段是网页端的原生调用格式（DSML / invoke / parameter），我给它翻成了本 App 的标签并执行了，"
                        + "但属性值里的引号、换行很容易在翻译中丢。以后直接写 ASCII 尖括号：<工具名 属性=\"值\">正文</工具名>，"
                        + "不要用 invoke / parameter 那套。]");
            }
            Tools.batchNo = 0;
            Tools.batchTotal = 0;
            if (!sendWithRetry(res)) {
                log("这条结果连续 3 次没发出去，停在这里，避免瞎跑");
                Evt.add("send", "结果回填连续失败，停");
                stop();
                return;
            }
            if (hardStop) {
                failRun = 0;
                lastSig = "";
                sigBad = 0;
                if (UI != null) {
                    UI.chatAdd("系统", "连着 10 次没成，我已经停手了，免得一直空转烧时间。\n要接着来就点「继续」，或者告诉我换个什么思路——"
                            + "也可以发 <doctor/> 让我先体检一遍链路，或 <panel do=\"selftest\"/> 看逻辑层。");
                }
                log("连败 10 次，自动停下等用户");
                stop("连败 10 次自动停");
                return;
            }
        }
        if (!running || hardStop) {
            return;
        }
        if (rest.isEmpty()) {
            break;
        }
        batch = rest;
        rest = new ArrayList<Tools.Call>();
        }
    }

    static String lastSentText = "";
    static int failRun = 0;

    static String lastSig = "";
    static int sigBad = 0;

    int pageCount(final String msg) {
        if (msg == null || msg.trim().length() < 12) {
            return 0;
        }
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final int[] res = new int[]{0};
        try {
            WV.post(new Runnable() {
                public void run() {
                    try {
                        WV.evaluateJavascript("(window.Tyxy&&window.Tyxy.seenCount)?String(window.Tyxy.seenCount("
                                + JSONObject.quote(msg) + ")):'0'", new android.webkit.ValueCallback<String>() {
                            public void onReceiveValue(String v) {
                                try {
                                    String t = v == null ? "" : v.replace("\"", "").trim();
                                    res[0] = Integer.parseInt(t);
                                } catch (Throwable t2) {
                                    res[0] = 0;
                                }
                                latch.countDown();
                            }
                        });
                    } catch (Throwable t) {
                        latch.countDown();
                    }
                }
            });
            latch.await(2500L, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
        return res[0];
    }

    boolean pageHas(final String msg) {
        if (msg == null || msg.trim().length() < 12) {
            return false;
        }
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        final boolean[] res = new boolean[]{false};
        try {
            WV.post(new Runnable() {
                public void run() {
                    try {
                        WV.evaluateJavascript("(window.Tyxy&&window.Tyxy.seen)?String(window.Tyxy.seen("
                                + JSONObject.quote(msg) + ")):'false'", new android.webkit.ValueCallback<String>() {
                            public void onReceiveValue(String v) {
                                res[0] = v != null && v.indexOf("true") >= 0;
                                latch.countDown();
                            }
                        });
                    } catch (Throwable t) {
                        latch.countDown();
                    }
                }
            });
            latch.await(2500L, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
        return res[0];
    }

    void sweepDraft(final String keep) {
        if (keep == null || keep.trim().length() < 12) {
            return;
        }
        try {
            WV.post(new Runnable() {
                public void run() {
                    try {
                        WV.evaluateJavascript("(window.Tyxy&&window.Tyxy.sweepDraft)?window.Tyxy.sweepDraft("
                                + JSONObject.quote(keep) + "):''", null);
                    } catch (Throwable t) {
                    }
                }
            });
        } catch (Throwable t) {
        }
    }

    boolean sendWithRetry(String msg) {
        long t0 = System.currentTimeMillis();
        final int seenBefore = pageCount(msg);
        Evt.add("send", "begin " + (msg == null ? 0 : msg.length()) + "字 回填");
        if (sendBlock(msg)) {
            Evt.add("send", "ok " + (System.currentTimeMillis() - t0) + "ms 回填");
            return true;
        }
        for (int i = 0; i < 2 && running; i++) {
            try {
                Thread.sleep(2000 + i * 2000);
            } catch (Throwable t) {
            }
            int seenNow = pageCount(msg);
            if (seenNow > seenBefore) {
                log("这条其实已经在对话里了（页面上从 " + seenBefore + " 处变 " + seenNow + " 处），不再重发");
                Evt.add("send", "already-on-page 第" + (i + 1) + "次重试前发现");
                sweepDraft(msg);
                return true;
            }
            log("发送失败，重试第 " + (i + 1) + " 次");
            Evt.add("send", "retry " + (i + 1));
            if (sendBlock(msg)) {
                Evt.add("send", "ok " + (System.currentTimeMillis() - t0) + "ms 重试" + (i + 1));
                return true;
            }
        }
        Evt.add("send", "fail " + (System.currentTimeMillis() - t0) + "ms 三次都没发出去");
        return false;
    }

    void refreshSteps() {
        if (UI == null || !UI.panelOpen()) {
            return;
        }
        UI.runOnUiThread(new Runnable() {
            public void run() {
                UI.refreshSteps();
            }
        });
    }

    public ArrayList<Step> snapshot() {
        synchronized (steps) {
            return new ArrayList<Step>(steps);
        }
    }

    private String resumeStepText() {
        ArrayList<Step> ls = snapshot();
        StringBuilder b = new StringBuilder();
        int from = Math.max(0, ls.size() - 8);
        for (int i = from; i < ls.size(); i++) {
            Step st = ls.get(i);
            String d = st.desc == null ? "" : st.desc.trim();
            if (d.length() == 0) {
                d = st.tool == null ? "" : st.tool;
            }
            b.append(st.ok ? "✓ " : "✗ ").append(d).append('\n');
        }
        return b.toString().trim();
    }

    void saveResume(String why) {
        try {
            String goal = pendingFirst != null && pendingFirst.length() > 0 ? pendingFirst : lastSentText;
            String plan = UI == null ? "" : TaskStore.plan(UI);
            com.tyxy.agent.core.Resume.save(UI, goal, plan, resumeStepText(), why);
        } catch (Throwable t) {
        }
    }

    File ledgerFile() {
        return new File(UI.getFilesDir(), "ledger.jsonl");
    }

    int ledgerCount() {
        try {
            java.io.RandomAccessFile f = new java.io.RandomAccessFile(ledgerFile(), "r");
            int n = 0;
            while (f.readLine() != null) {
                n++;
            }
            f.close();
            return n;
        } catch (Throwable t) {
            return 0;
        }
    }

    static long ledgerTrimAt;

    void ledgerTrim() {
        long now = System.currentTimeMillis();
        if (now - ledgerTrimAt < 60000L) {
            return;
        }
        ledgerTrimAt = now;
        java.io.RandomAccessFile r = null;
        FileOutputStream fo = null;
        try {
            File f = ledgerFile();
            if (!f.exists() || f.length() < 1500000L) {
                return;
            }
            r = new java.io.RandomAccessFile(f, "r");
            ArrayList<String> all = new ArrayList<String>();
            String line;
            while ((line = r.readLine()) != null) {
                all.add(line);
            }
            int keep = all.size() > 1500 ? 1500 : all.size();
            fo = new FileOutputStream(f, false);
            for (int i = all.size() - keep; i < all.size(); i++) {
                fo.write((all.get(i) + "\n").getBytes("UTF-8"));
            }
            fo.flush();
            log("执行记录太长，留最近 " + keep + " 条");
        } catch (Throwable t) {
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable x) { }
            if (r != null) try { r.close(); } catch (Throwable x) { }
        }
    }

    void ledger(Step s) {
        try {
            ledgerTrim();
            JSONObject o = new JSONObject();
            o.put("t", com.tyxy.agent.core.Clock.sec());
            o.put("n", s.n);
            o.put("tool", s.tool);
            o.put("desc", s.desc);
            o.put("ok", s.ok);
            o.put("ms", s.ms);
            String d = s.detail == null ? "" : s.detail.replace("\n", " ");
            if (d.length() > 400) {
                d = d.substring(0, 400) + "…";
            }
            o.put("detail", d);
            FileOutputStream fo = null;
            try {
                fo = new FileOutputStream(ledgerFile(), true);
                fo.write((o.toString() + "\n").getBytes("UTF-8"));
                fo.flush();
            } finally {
                if (fo != null) try { fo.close(); } catch (Throwable x) { }
            }
        } catch (Throwable t) {
        }
    }

    public String ledgerTail(int n) {
        java.io.RandomAccessFile f = null;
        try {
            f = new java.io.RandomAccessFile(ledgerFile(), "r");
            ArrayList<String> all = new ArrayList<String>();
            String line;
            while ((line = f.readLine()) != null) {
                all.add(line);
            }
            int from = Math.max(0, all.size() - n);
            StringBuilder b = new StringBuilder();
            for (int i = from; i < all.size(); i++) {
                b.append(all.get(i)).append('\n');
            }
            return b.toString();
        } catch (Throwable t) {
            return "";
        } finally {
            if (f != null) try { f.close(); } catch (Throwable x) { }
        }
    }


    String compressIfBig(String path, String name, String mime) {
        File f = new File(path);
        if (f.length() <= IMG_MAX) {
            return path;
        }
        if (!mime.startsWith("image/") || mime.equals("image/gif")) {
            return path;
        }
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        android.graphics.BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) {
            return path;
        }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > 2400) {
            sample *= 2;
        }
        o.inJustDecodeBounds = false;
        o.inSampleSize = sample;
        android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(path, o);
        if (b == null) {
            return path;
        }
        java.io.FileOutputStream fo = null;
        try {
            int w = b.getWidth();
            int h = b.getHeight();
            int big = Math.max(w, h);
            if (big > 1280) {
                float k = 1280f / big;
                android.graphics.Bitmap s2 = android.graphics.Bitmap.createScaledBitmap(b, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                b.recycle();
                b = s2;
                if (b == null) {
                    return path;
                }
            }
            File out = new File(UI.getCacheDir(), "send_" + System.currentTimeMillis() + ".jpg");
            fo = new java.io.FileOutputStream(out);
            b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, fo);
            fo.flush();
            log("原图 " + (f.length() / 1024) + "KB 太大，已压到 " + (out.length() / 1024) + "KB");
            return out.getAbsolutePath();
        } catch (Throwable t) {
            return path;
        } finally {
            if (fo != null) try { fo.close(); } catch (Throwable x) { }
            if (b != null && !b.isRecycled()) {
                b.recycle();
            }
        }
    }

    String waitAttach() {
        String ack = null;
        for (int i = 0; i < 36; i++) {
            try {
                Thread.sleep(500);
            } catch (Throwable t) {
            }
            ack = readJs("JSON.stringify(window.__tyxyAttach)");
            if (ack != null && !ack.contains("running") && !ack.equals("null")) {
                break;
            }
        }
        return ack;
    }

    public String attach(String path, String name, String mime) {
        java.io.FileInputStream in = null;
        try {
            File f = new File(path);
            long size = f.length();
            if (size <= 0) {
                return "error: 文件是空的或读不到";
            }
            boolean img = FileMime.isImage(mime);
            long cap = img ? IMG_MAX : FILE_MAX;
            if (size > cap) {
                return "error: " + (img ? "图片" : "文件") + "超过 " + (cap / 1024 / 1024) + "MB，先压小或分段处理";
            }
            byte[] b = new byte[(int) size];
            in = new java.io.FileInputStream(f);
            int r = 0;
            while (r < b.length) {
                int n = in.read(b, r, b.length - r);
                if (n <= 0) {
                    break;
                }
                r += n;
            }
            String b64 = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP);
            int total = (b64.length() + CHUNK - 1) / CHUNK;
            js("window.__tyxyAttach=null;");
            for (int i = 0; i < total; i++) {
                int end = Math.min(b64.length(), (i + 1) * CHUNK);
                String part = b64.substring(i * CHUNK, end);
                js("window.Tyxy.pushChunk(" + i + "," + total + "," + JSONObject.quote(part) + ")");
                Thread.sleep(15);
            }
            js("window.Tyxy.finishAttach(" + JSONObject.quote(name) + "," + JSONObject.quote(mime) + ")");
            String ack = waitAttach();
            if (ack == null || ack.equals("null") || !ack.contains("\"ok\":true")) {
                log("第一次没挂上，重试一次：" + ack);
                js("window.__tyxyAttach=null;window.Tyxy.finishAttach(" + JSONObject.quote(name) + "," + JSONObject.quote(mime) + ")");
                String ack2 = waitAttach();
                if (ack2 != null && ack2.contains("\"ok\":true")) {
                    ack = ack2;
                } else {
                    return "error: 页面没接这个附件 " + (ack2 == null ? ack : ack2);
                }
            }
            return "ok: " + ack + " | " + (size / 1024) + "KB";
        } catch (Throwable t) {
            return "error: " + t;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable x) { }
        }
    }

    String shot(Tools.Call c) {
        int gs = 0;
        String g = Tools.attr(c.attrs, "grid");
        if (g.length() > 0 && !"0".equals(g)) {
            gs = 200;
            try {
                gs = Math.max(80, Math.min(600, Integer.parseInt(g)));
            } catch (Throwable t) {
                gs = 200;
            }
        }
        boolean marks = "1".equals(Tools.attr(c.attrs, "marks")) || "true".equals(Tools.attr(c.attrs, "marks"));
        String info = marks ? Screen.saveJpegMarked(UI, 1280, 85) : Screen.saveJpeg(UI, 1280, 85, gs);
        if (info == null || info.length() == 0) {
            return Tools.wrap("shot", "error", "截不到屏（" + Screen.lastChannel + "）。" + Screen.shotHint());
        }
        String[] p = info.split("\\|");
        String path = p[0];
        String dim = p.length > 1 ? p[1] : "?";
        String real = p.length > 3 ? p[3] : dim;
        String a = attach(path, "screen.jpg", "image/jpeg");
        log("挂图（" + Screen.lastChannel + "）：" + a);
        if (a.startsWith("error")) {
            String j = FilePrep.toJpg(path);
            if (j.length() > 0) {
                a = attach(j, "screen.jpg", "image/jpeg");
                new File(j).delete();
            }
        }
        if (a.startsWith("error")) {
            return Tools.wrap("shot", "error", "截到屏了但发不出去：" + a);
        }
        Jitter.sleep(400, 1100);
        String q = Tools.attr(c.attrs, "q");
        if (q.length() == 0) {
            q = "screen attached, read it.";
        }
        sendBlock(q);
        new File(path).delete();
        String map = "";
        if (!real.equals(dim)) {
            map = "\n注意坐标：图是 " + dim + "，真实屏幕是 " + real
                    + "。你在图上量的坐标要换算成真实坐标才能用于 <tap>/<swipe>，"
                    + "换算就是按比例放大（真实x = 图x × " + real.split("x")[0] + "/" + dim.split("x")[0] + "）。";
        }
        return "<result tool=\"shot\" meta=\"" + dim + " · 实屏 " + real + " · " + Screen.lastChannel + "\">"
                + "截图已作为附件随消息发出（图 " + dim + "，真实屏幕 " + real + "）。看图回答即可。" + map
                + (gs > 0 ? "\n图上已画好每 " + gs + " 像素一条的网格，格子上标的是真实坐标数字，直接照着报数就行。" : "")
                + "</result>";
    }

    String sendLong(String head, String text) {
        int step = 1800;
        int total = (text.length() + step - 1) / step;
        for (int i = 0; i < total; i++) {
            if (System.currentTimeMillis() - manualAt < 12000L) {
                log("你发了消息，分段发送暂停（已发 " + i + "/" + total + "）");
                return "";
            }
            int a = i * step;
            int b = Math.min(text.length(), a + step);
            String tag = total > 1 ? head + "（" + (i + 1) + "/" + total + "）" : head;
            sendBlock(tag + "\n" + text.substring(a, b));
            Jitter.sleep(700, 1500);
        }
        return "";
    }

    String file(Tools.Call c) {
        String paths = Tools.attr(c.attrs, "paths");
        ArrayList<String> list = new ArrayList<String>();
        if (paths.length() > 0) {
            String[] arr = paths.split("\\|");
            for (int i = 0; i < arr.length && list.size() < 3; i++) {
                if (arr[i].trim().length() > 0) {
                    list.add(arr[i].trim());
                }
            }
        } else {
            String p = Tools.attr(c.attrs, "path");
            if (p.length() == 0) {
                p = c.body.trim();
            }
            if (p.length() == 0) {
                return Tools.wrap("file", "error", "要给 path，多个用 paths=\"a|b|c\"（最多 3 个）");
            }
            list.add(p);
        }
        boolean forceText = "text".equals(Tools.attr(c.attrs, "mode"));
        ArrayList<String> imgs = new ArrayList<String>();
        ArrayList<String> imgNames = new ArrayList<String>();
        ArrayList<String> txts = new ArrayList<String>();
        ArrayList<String> txtNames = new ArrayList<String>();
        for (int i = 0; i < list.size(); i++) {
            String path = list.get(i);
            if (!new File(path).exists()) {
                return Tools.wrap("file", "error", "文件不存在：" + path);
            }
            String base = path.substring(path.lastIndexOf('/') + 1);
            String k = FilePrep.kind(path);
            if (!forceText && (k.equals("image") || k.equals("pdf"))) {
                if (k.equals("image")) {
                    String j = path.toLowerCase(java.util.Locale.US).endsWith(".jpg") || path.toLowerCase(java.util.Locale.US).endsWith(".jpeg") ? path : FilePrep.toJpg(path);
                    if (j.length() == 0) {
                        return Tools.wrap("file", "error", "这张图解不开：" + base);
                    }
                    imgs.add(j);
                    imgNames.add(base);
                } else {
                    ArrayList<String> pages = FilePrep.pdfPages(path, 5);
                    if (pages.size() == 0) {
                        String t = FilePrep.toText(path);
                        if (t.length() == 0) {
                            return Tools.wrap("file", "error", "PDF 既转不了图也读不出字：" + base);
                        }
                        txts.add(t);
                        txtNames.add(base);
                    } else {
                        for (int j = 0; j < pages.size(); j++) {
                            imgs.add(pages.get(j));
                            imgNames.add(base + " 第" + (j + 1) + "页");
                        }
                    }
                }
            } else {
                String t = k.equals("text") ? path : FilePrep.toText(path);
                if (t.length() == 0) {
                    return Tools.wrap("file", "error", "读不出内容：" + base);
                }
                txts.add(t);
                txtNames.add(base);
            }
        }
        StringBuilder rep = new StringBuilder();
        if (imgs.size() > 0) {
            StringBuilder done = new StringBuilder();
            for (int i = 0; i < imgs.size(); i++) {
                String nm = imgNames.get(i);
                boolean page = nm.indexOf(" 第") > 0 || nm.startsWith("pdf_");
                String a = attach(imgs.get(i), page ? "page" + (i + 1) + ".jpg" : nm, page ? "image/jpeg" : FileMime.of(nm));
                log("挂附件 " + nm + "：" + a);
                if (a.startsWith("error")) {
                    return Tools.wrap("file", "error", "「" + nm + "」没发出去：" + a);
                }
                done.append(nm).append(' ');
            }
            Jitter.sleep(500, 1200);
            String q = Tools.attr(c.attrs, "q");
            if (q.length() == 0) {
                q = imgs.size() > 1 ? "files attached as " + imgs.size() + " images, read them all." : "file attached, read it.";
            }
            sendBlock(q);
            rep.append("已作为附件发出：").append(done.toString().trim()).append("；");
        }
        for (int i = 0; i < txts.size(); i++) {
            String nm = txtNames.get(i);
            String text = "";
            try {
                text = FilePrep.readText(txts.get(i), 400000);
            } catch (Throwable t) {
                text = "";
            }
            if (text == null || text.trim().length() == 0) {
                rep.append("「").append(nm).append("」没读到文字；");
                continue;
            }
            int len = text.length();
            if (len <= 2400) {
                sendLong("【" + nm + " · 全文 " + len + " 字】", text);
                rep.append("「").append(nm).append("」已转文本全文发送；");
                continue;
            }
            String[] parts = new String[]{"head", "mid", "tail"};
            for (int j = 0; j < parts.length; j++) {
                String seg = FilePrep.part(text, parts[j]);
                sendLong("【" + nm + " · " + FilePrep.label(parts[j]) + "（总 " + len + " 字）】", seg);
            }
            rep.append("「").append(nm).append("」不支持直传，已转 TXT 按 30%/30%/40% 分三段发出；");
        }
        if (rep.length() == 0) {
            return Tools.wrap("file", "error", "没有可发送的内容");
        }
        return "<result tool=\"file\" meta=\"" + list.size() + " 个\">" + rep.toString() + "需要剩余部分用 <fileread path=\"...\" part=\"head|mid|tail\"/> 取。</result>";
    }

    String fileread(Tools.Call c) {
        String path = Tools.attr(c.attrs, "path");
        if (path.length() == 0) {
            path = c.body.trim();
        }
        if (path.length() == 0 || !new File(path).exists()) {
            return Tools.wrap("fileread", "error", "文件不存在：" + path);
        }
        String t = FilePrep.kind(path).equals("text") ? path : FilePrep.toText(path);
        if (t.length() == 0) {
            return Tools.wrap("fileread", "error", "读不出文字，可以试 <file mode=\"text\"> 或截图看");
        }
        String text;
        try {
            text = FilePrep.readText(t, 400000);
        } catch (Throwable e) {
            return Tools.wrap("fileread", "error", "读取失败：" + e);
        }
        String part = Tools.attr(c.attrs, "part");
        String seg = part.length() == 0 ? text : FilePrep.part(text, part);
        int len = text.length();
        String off = Tools.attr(c.attrs, "offset");
        if (off.length() > 0) {
            try {
                int o = Integer.parseInt(off);
                int l = Tools.attr(c.attrs, "len").length() > 0 ? Integer.parseInt(Tools.attr(c.attrs, "len")) : FilePrep.PART;
                seg = text.substring(Math.max(0, Math.min(len, o)), Math.max(0, Math.min(len, o + l)));
            } catch (Throwable e) {
            }
        }
        if (seg.length() > FilePrep.PART) {
            seg = seg.substring(0, FilePrep.PART);
        }
        String meta = "总长 " + len + " 字" + (part.length() > 0 ? " · " + FilePrep.label(part) : "");
        return "<result tool=\"fileread\" meta=\"" + meta + "\">" + seg + "</result>";
    }

    String image(Tools.Call c) {
        String path = Tools.attr(c.attrs, "path");
        if (path.length() == 0) {
            path = c.body.trim();
        }
        if (path.length() == 0) {
            return Tools.wrap("image", "error", "要给 path");
        }
        String low = path.toLowerCase(java.util.Locale.US);
        if (!(low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") || low.endsWith(".webp") || low.endsWith(".gif"))) {
            String j = FilePrep.toJpg(path);
            if (j.length() > 0) {
                path = j;
            }
        }
        String mime = FileMime.of(path);
        String name = path.substring(path.lastIndexOf('/') + 1);
        String a = attach(compressIfBig(path, name, mime), name, mime);
        log("发图：" + a);
        if (a.startsWith("error")) {
            return Tools.wrap("image", "error", "图片没发出去：" + a);
        }
        String q = Tools.attr(c.attrs, "q");
        if (q.length() == 0) {
            q = "image attached, look at it.";
        }
        sendBlock(q);
        return "<result tool=\"image\" meta=\"" + name + "\">图片已作为附件发出（" + a + "）。</result>";
    }

    public String diagnose() {
        StringBuilder b = new StringBuilder();
        b.append("蜥蜴 AI ").append(UI.version()).append('\n');
        b.append(Perm.describe(UI)).append('\n');
        b.append("页面：").append(UI.lastUrl).append('\n');
        b.append("脚本：").append(readJs("JSON.stringify(window.Tyxy&&window.Tyxy.probe())")).append('\n');
        b.append("UA：").append(UI.uaNow()).append(cfg.ua.equals(Cfg.UA_AUTO) ? "（跟随内核）" : "（固定）").append('\n');
        b.append("等待：").append(cfg.delayMin).append("~").append(cfg.delayMax).append("ms · 步数上限 ").append(cfg.maxSteps).append('\n');
        b.append("保活：").append(cfg.keepAlive).append(" · 自动催：").append(cfg.autoContinue).append('\n');
        b.append("步骤：").append(snapshot().size()).append(" 条本次 · 历史记录 ").append(ledgerCount()).append(" 条\n");
        b.append("---- 最近 5 条历史 ----\n").append(ledgerTail(5));
        String crash = Crash.last(UI);
        if (crash.length() > 0) {
            b.append("---- 上次崩溃 ----\n").append(crash).append('\n');
        }
        return b.toString();
    }

    String lastAgoText() {
        if (lastReplyAt <= 0) {
            return "还没有";
        }
        long d = (System.currentTimeMillis() - lastReplyAt) / 1000;
        if (d < 60) {
            return d + " 秒前";
        }
        if (d < 3600) {
            return (d / 60) + " 分钟前";
        }
        return (d / 3600) + " 小时前";
    }

    static String brief(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replace('\n', ' ').trim();
        return t.length() > 160 ? t.substring(0, 160) + "…" : t;
    }
}