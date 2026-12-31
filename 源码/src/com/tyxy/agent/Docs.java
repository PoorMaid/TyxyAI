package com.tyxy.agent;

public class Docs {

    public static final String INDEX =
            "Notation: this manual writes tags as ‹tag attr=\"v\"› on purpose, so quoting them never fires a tool. Use real ASCII angle brackets only when you actually call one.\n"
                    + "Topics for ‹help topic=\"name\"/› (read one at a time):\n"
                    + "- tools   one-line syntax of every tag, in English (start here)\n"
                    + "- exec    shell exec, privilege chain root-›Shizuku-›Dhizuku-›sh\n"
                    + "- files   ls/read chunks/write, auto .bak on overwrite, rm/cp/mv/mkdir/grep/replace/hash\n"
                    + "- auth    raise Shizuku/Dhizuku dialogs, probe each channel\n"
                    + "- screen  ui/tap/click/swipe/key/scroll/scrollto/shot/cap/type/waitfor\n"
                    + "- sys     apps/appinfo/sysinfo/env/find/vol/sleep/wake/intent/act/settings/torch/notify/alarm\n"
                    + "- net     http/zip/unzip/shrink/battery/net\n"
                    + "- web     drive the chat page (DeepSeek by default, site is switchable): send, attach, read replies\n"
                    + "- file    send any file to the chat; unsupported types become TXT\n"
                    + "- memo    long-term memory read/write\n"
                    + "- msg     screen conversation messages: list, count, copy, quote into input, save to long-term memory (n=last N)\n"
                    + "- chat    history backup / import / copy / push into the page; ‹history q=\"kw\" all=\"1\"/› greps the archive\n"
                    + "- task    task budget, steps, ctx counters\n"
                    + "- rules   one tag per turn, result format, retry policy\n"
                    + "- safety  destructive command confirmation\n"
                    + "- mcp     external MCP servers wired by the user\n"
                    + "- gadget  calc/time/du/mem/img/dl/diff/count/csv/b64/regex/json/sort/webtext/units/rand/hashdir/md, all local, no shell\n"
                    + "- share   open a file with the system app, share files/text to other apps, record audio\n"
                    + "- flow    one tag, a whole chain: parallel, depends, conditions, loops, retry, saved scripts\n"
                    + "- draft   what sits in the web input box (leftover text, login page, generating); clear leftovers\n"
                    + "- manual  fetch the full manual text (role, rules, tool syntax) when the short briefing is not enough\n"
                    + "- setting every app setting in one table: list some or all, change any key (steps, delays, toggles, url, ua, notes)\n"
                    + "- web     the chat page itself: state, reload, clearcache, cleardata, nav\n"
                    + "- panel   every action the settings menu offers, callable by you (you cannot tap its dialogs)\n"
                    + "- site    per-site fit for every chat web app: probe input/send/mode, list every on-page feature, tap one by name (auto-expands its dropdown), toggle a switch, switch site, list archives by site\n"
                    + "- doctor  one-shot health check of the whole chain, and what to do next\n"
                    + "- rate    send budget: today/hour used+max, cooldown, night silence\n"
                    + "- crew    multi-site parallel crew: members run in own windows, dispatch, role, read reply, view a member's injected JS and fix it, team digest\n"
                    + "- box     named agent workspaces / personas, switch and manage\n"
                    + "- script  per-site script SET: folder of several js files + config.json; list/read/write/delete, bind to sites, update by url, one-click mount all\n"
                    + "- ext     registered command / http / js extensions the user or AI can add\n"
                    + "- art     built-in art/resource modules list and open\n"
                    + "- digest  archive recent messages into long-term memory\n"
                    + "- gh      GitHub: PAT/credential-zip login, private repo, file/release-asset upload, releases, workflows, dispatch cloud build, runs\n"
                    + "- term    multi-session terminal, command history, cd/export, shared with the user\n"
                    + "- toolchain detect and install local dev toolchain (JDK/python/git/chain)\n"
                    + "- flowgraph workflow node graph: nodes with title/body/state/kind, one/two-way edges with labels, run as a chain";

    static final String SYS =
            "sys：\n"
                    + "- ‹apps q=\"微信\"/› 按名字或包名找应用，返回 名称 | 包名；不加 q 列前 80 个。\n"
                    + "- ‹sysinfo/› 机型、系统版本、CPU、屏幕、电量、网络、存储、内存、音量。\n"
                    + "- ‹find path=\"/sdcard\" name=\"log\" max=\"40\" depth=\"6\"/› 按文件名关键词递归找，返回绝对路径和大小。\n"
                    + "- ‹vol set=\"30\"/› / ‹vol set=\"up\"/› / ‹vol/›（读当前媒体音量）。\n"
                    + "- ‹sleep sec=\"2\"/› 等一会儿，最长 60 秒；‹wait ms=\"800\"/› 按毫秒短等，最长 60 秒。\n"
                    + "- ‹stats/› 通道统计：每条通道跑过多少次、成功几次、平均耗时、最近失败的原因；‹stats reset=\"1\"/› 清零。判断「到底稳不稳」看这个，别看一次成败。\n"
                    + "- ‹wake sec=\"30\"/› 点亮屏幕并保持 30 秒不熄（最长 600）。屏幕黑着时点屏幕、截图都可能没反应，先 wake 一下；锁屏有密码只能亮屏，解不了锁。\n"
                    + "- ‹appinfo pkg=\"com.tencent.mm\"/› 版本、安装/更新时间、大小、申请的权限。\n"
                    + "- ‹intent uri=\"weixin://\"/› 或 ‹intent uri=\"https://…\"/› 发任意链接/深链，没有应用接会明确告诉你。\n"
                    + "- ‹act pkg=\"com.android.settings\" cls=\".Settings\"/› 直达某个界面（cls 带不带点都行）；‹act action=\"android.settings.WIFI_SETTINGS\"/› 走系统动作。比 intent 精确，找不到就报具体原因。\n"
                    + "- ‹http url=\"https://…\" method=\"GET\" header=\"A: b; C: d\" token=\"…\"/› 直接发请求；POST 把正文写在标签里或用 body=\"\"。\n"
                    + "- 要登录的服务：加 password=\"口令\"，会先自动试 GET /login?p= / POST 表单 / JSON 几种形态，拿到 token 或 cookie 再发你要的请求；cookie 和 token 自动存着，后面几次请求都带。\n"
                    + "- 看当前 cookie/token：‹http jar=\"1\"/›；清掉重来：‹http clear=\"1\"/›；需要响应头加 heads=\"1\"；结果太大加 out=\"/sdcard/x.txt\" 存文件再 ‹read›。\n"
                    + "- 返回值第一行是 HTTP 状态码。HTTP 0 / -1 是根本没连上，不是对方拒绝。对方回登录页 HTML 时，说明这次请求没带上有效 cookie。\n"
                    + "- ‹zip path=\"/sdcard/目录\" out=\"/sdcard/x.zip\"/› 打包（先不加 out 可只统计体积与文件数）；‹unzip path=\"…zip\" out=\"/sdcard/目录\"/› 解压（防目录穿越）；只想先看包里有什么就省略 out：‹unzip path=\"…zip\"/› 只列不解，会说明顶层目录与建议解压位置；要按包名自动建子目录就加 into=\"1\"：‹unzip path=\"…zip\" out=\"/sdcard\" into=\"1\"/›。\n"
                    + "- ‹shrink path=\"/sdcard/a.jpg\" width=\"1280\"/› 缩图压成 jpg，省上传时间。\n"
                    + "- ‹say›要读的话‹/say› 用系统语音读出来；‹shutup/› 停下。只在用户说要听、或场景明显需要时才用。\n"
                    + "- 文件管理（都不需要 shell）：‹mkdir path=\"/sdcard/a\"/›、‹cp from=\"\" to=\"\"/›、‹mv from=\"\" to=\"\"/›、‹rm path=\"\"/›、‹rm path=\"\" dir=\"1\"/› 删整个目录；‹rmdir path=\"\"/› 等价删目录，整机级路径同样拒绝。\n"
                    + "- 找文件：让用户自己开文件管理搜最省事（顶上输入名字，点「搜下级」是边搜边出结果，几千项也不会卡；读不进来的目录会直接说清是没给存储权限还是系统不让访问，不会假装\"这里是空的\"）。要看某个目录里谁占地方用 ‹du path=\"/sdcard\" min=\"20\"/› 列大文件。\n"
                    + "- 搜内容：‹grep path=\"/sdcard/a.log\" pattern=\"error\" max=\"40\"/›，返回行号；‹replace path=\"\" find=\"\" repl=\"\"/› 改内容，自动留 .bak，find 以 re: 开头当正则；repl 留空就是把 find 那段删掉；找不到不会动文件，改前先 grep 定位。\n"
                    + "- ‹alarm hour=\"7\" min=\"30\" label=\"起床\"/› 调系统闹钟，会弹确认；要算时间先 ‹sysinfo/› 看现在几点。\n"
                    + "- ‹mail to=\"a@b.com\" subject=\"主题\" body=\"正文\"/› 调系统邮件应用发信（to 必填，cc 可选）。双通道：‹mail do=\"web\" site=\"outlook\"/›（可选 gmail/qq/163/icloud/proton，也可 url=\"邮箱网页地址\"）在内置浏览层打开邮箱网页，先让用户登录，登录态保留后用 ‹page do=\"read\"/>、‹page do=\"click\"/>、‹page do=\"type\"/> 直接在页面收发；系统发信模式本机没装邮件客户端会报错。读取/删除邮件没有直连账号通道，在页面或邮件应用里用 ui/click 操作。\n"
                    + "- ‹sms to=\"13800000000\" body=\"短信正文\"/› 调系统短信应用发信；读取/删除短信同理在短信应用里操作。\n"
                    + "- ‹settings name=\"accessibility|storage|battery|app|notification|wifi|overlay|usage|write|dev|home\"/› 直接把用户带到对应系统设置页，缺权限时比嘴说管用。\n"
                    + "- ‹shot grid=\"200\"/› 截图并在图上画网格，格子标的是真实坐标数字。要精确点某处就先来一张。\n"
                    + "- ‹bak/› 看备份；‹bak restore=\"路径\"/› 把备份盖回去。备份含记忆、模板、定时任务、MCP 服务器、收藏站、设置和自建脚本集；恢复是追加合并、按名去重，不会清掉本地已有内容。覆盖写文件时会自动备份。\n"
                    + "- ‹env/› 本机画像（ABI、SDK、root/Shizuku、哪些命令不认）。写命令前先看一眼，别瞎猜语法。\n"
                    + "- ‹plan›1. …\n2. …‹/plan› 记任务计划；不带内容就是读回当前计划。动手前先写一遍，跑偏时我会提醒你。\n"
                    + "失败时结果里可能带 ‹hint›，那是 App 给的原因判断，照着改，别原样重试。\n"
                    + "- ‹dismiss/› 关掉网页上的弹层（「选择对话 / 创建分享链接」那种遮罩会挡住输入框，发送前也会自动关）。\n"
                    + "- ‹ask›问题‹/ask› 直接弹框问用户并等他回答，答案会作为回执返回；别连着问同一个问题。\n"
                    + "  弹窗同时给选项按钮和自由输入框：‹ask opts=\"选项A|选项B|选项C\"›问题‹/ask›，用户可点选项（回你选中那项原文）、可自己打字（回输入内容）、也可不选直接确认；都不选或取消返回空，别重复追问。最多 10 项，别写长句。\n"
                    + "  主动发问时机：任务缺对象（它/这个/那个 没说清指谁）、缺路径或文件名、有多个候选没指明选哪个、动词空泛（弄一下/处理一下）没目标时，先问再动手，不等卡住再问；已经说清对象、路径或目标的明确指令不要反过来再问一遍。用户跳过回答就按最稳妥、可撤销的方式继续。\n"
                    + "- ‹cron time=\"08:30\" every=\"day|once\" notify=\"1\" text=\"要发的话\"› 加定时任务（notify=1 只弹通知，不交给 AI）；间隔用 every=\"30m\" / \"2h\"（5 分钟~24 小时，不看钟点）；‹cron list› 看列表；‹cron del=\"id\"› 删。\n"
                    + "- ‹regen/› 让网页重新生成上一条回复；‹copy what=\"last|all\"/› 把最后一条回复或整个聊天记录复制到剪贴板。\n"
                    + "- ‹torch on=\"1\"/› 开手电筒，‹torch on=\"0\"/› 关；‹notify title=\"搞定\" text=\"文件已发\"/› 发条系统通知提醒用户（后台干活收尾时用）。\n"
                    + "- ‹key name=\"lock\"/› 锁屏（Android 9+），干完活用户不在时可以先锁上；back/home/recents/notifications 同理。\n"
                    + "- ‹cap path=\"/sdcard/shot.jpg\" q=\"90\"/› 直接把当前屏幕存成图片文件（不发给你），留证据、给别的应用用；‹shot/› 是发给我看。\n"
                    + "- ‹rm dir=\"1\"/› 删整个目录；/sdcard/DCIM、Download 这类大目录默认被拦，用户明确说要删时加 force=\"1\" 才放行，/ /sdcard /data /system 这些整机级路径永远拒绝。\n"
                    + "- 这些都不需要 shell、不需要 root，零权限也能用；打不开某功能时优先想到它们。";

    public static final String[] KEYS = new String[]{"exec", "read", "ls", "ui", "tap", "shot", "ocr", "swipe", "type", "key",
            "find", "grep", "fileread", "http", "mcp", "task", "ctx", "steps", "history", "plan", "memo", "msg",
            "ask", "notify", "battery", "net", "priv", "cfg", "safety", "rules", "appinfo", "apps", "gadget", "webtext", "share", "rec", "site", "script", "ext", "crew", "art", "box", "digest", "gh", "term", "toolchain", "flowgraph", "webapp", "mail", "sms"};

    public static String search(String kw) {
        String k = kw == null ? "" : kw.trim();
        if (k.length() == 0) {
            return "要搜什么？比如 ‹help search=\"截图\"/›。";
        }
        String[] keys = KEYS;
        StringBuilder b = new StringBuilder();
        int hit = 0;
        for (int i = 0; i < keys.length && hit < 6; i++) {
            String t;
            try {
                t = section(keys[i]);
            } catch (Throwable e) {
                continue;
            }
            if (t == null) {
                continue;
            }
            if (t.indexOf(k) < 0) {
                continue;
            }
            hit++;
            b.append("【").append(keys[i]).append("】\n");
            int at = t.indexOf(k);
            int s0 = Math.max(0, at - 120);
            int e0 = Math.min(t.length(), at + 260);
            b.append(t.substring(s0, e0)).append("\n\n");
        }
        if (hit == 0) {
            return "手册里没找到「" + k + "」。先 ‹help/› 看主题清单，或直接用 ‹help topic=\"工具名\"/›。";
        }
        return b.toString().trim();
    }

    static final String SHARE =
            "share / view / rec（文件外发与录音）：\n"
                    + "- ‹view path=\"/sdcard/DCIM/a.jpg\"/› 用系统默认应用打开文件（图片、PDF、视频、文本都行），走 content:// 授权，不需要存储豁免。\n"
                    + "- ‹share path=\"/sdcard/a.pdf\" text=\"给你\" title=\"标题\"/› 调系统分享面板，文件或文字都能发；多个文件用逗号：path=\"a.jpg,b.jpg\"；想直接发给某个应用就加 to=\"包名\"（如 to=\"com.tencent.mm\"），跳过选单。\n"
                    + "- ‹pdf path=\"/sdcard/a.jpg,b.png\" out=\"/sdcard/a.pdf\"/› 图片转 PDF（A4 居中、最多 200 张、自动缩）；path 给目录就整目录；纯文字写 ‹pdf text=\"…\" size=\"12\"/›，自动分页。\n"
                    + "- ‹rec sec=\"30\"/› 录 30 秒麦克风，默认存 /sdcard/Recordings/rec-时间.m4a；‹rec/› 一直录到 ‹rec stop=\"1\"/›；加 out=\"路径\" 自己定位置。第一次会弹麦克风授权。\n"
                    + "- ‹clip/› 读现在的剪贴板；‹clip set=\"1\"›文字‹/clip› 写进去；‹clip img=\"1\"/› 把剪贴板里的图存成 png 并报路径（out=\"…\" 可指定），‹clip img=\"/sdcard/a.jpg\"/› 把图放进剪贴板。\n"
                    + "- 打开网页类文件优先 ‹md› 转成 html 再 ‹view›；发图给别人优先 ‹share path=\"/sdcard/a.jpg\"/›，不要先把图片塞进对话。";

    static final String GADGET =
            "gadget：本机小工具，不用 shell、不用权限，模型自己就能算和看。\n"
                    + "- ‹calc expr=\"(1200-300)*0.85\"/› 算数：+ - * / % ^ 和括号，函数 sqrt abs round floor ceil pow min max log ln sin cos tan，常量 pi e。\n"
                    + "- ‹time/› 现在几点；‹time fmt=\"yyyy/MM/dd HH:mm\"/› 换格式；‹time add=\"+3d\"/› 往后数三天（支持 s/m/h/d/w，也能写负号）；‹time at=\"1735660800\"/› 时间戳转日期（10 位当秒、13 位当毫秒）；‹time at=\"2026-01-02 08:00\"/› 日期转时间戳；‹time a=\"…\" b=\"…\"/› 算两个时间差。\n"
                    + "- ‹du path=\"/sdcard/DCIM\" top=\"15\"/› 目录里谁最占地方（按一级子项汇总大小和文件数）。\n"
                    + "- ‹mem/› 运行内存、内部/外部存储剩余、负载、开机时长。\n"
                    + "- ‹img path=\"/sdcard/a.jpg\" w=\"1280\" q=\"80\" out=\"/sdcard/a2.jpg\"/› 缩放；再加 rotate=\"90\"、crop=\"0,0,50%,50%\"（左,上,右,下，可写像素或百分比）、fmt=\"png\"、wm=\"水印字\"。path 给目录就是批量（最多 80 张，默认输出到那个目录下的 tyxy-out，也可用 out 指定）。不给 out 就生成 原名-tyxy.jpg。\n"
                    + "- ‹dl url=\"https://…\" path=\"/sdcard/Download/x.apk\" max=\"200\"/› 断点无关的流式下载，默认存 Download，超过上限自动中止并删半截。\n"
                    + "- ‹diff a=\"/sdcard/a.txt\" b=\"/sdcard/b.txt\"/› 两份文本差多少行、差在哪（也可直接给两段文字）。\n"
                    + "- ‹count path=\"…\" top=\"10\"/› 行/字/词/字节，top 给出出现最多的词。\n"
                    + "- ‹csv path=\"…csv\" head=\"5\"/› 表头带列号、行数、前几行；where=\"2=北京\" 按列筛（列号从 0 数，多个条件用 & 连，contains 用 列号~词）；sum=\"3\" 对某列求和；sort=\"3\" 按某列排；cols=\"0,2\" 只显示这几列。\n"
                    + "- ‹b64 mode=\"enc\" text=\"abc\"/› base64 编码；mode=\"dec\" 解码（加 out=\"路径\" 就把解出来的字节写成文件）；mode=\"url\"/\"urldec\" 做 URL 编解码。也可以 path=\"文件\"（≤3MB）。\n"
                    + "- ‹regex pattern=\"\\d{4}-\\d{2}-\\d{2}\" text=\"…\" max=\"20\"/› 正则提取，带分组。\n"
                    + "- ‹json path=\"/sdcard/a.json\" q=\"data.list.0.name\"/› 看 JSON：不给 q 就格式化，给 q 就按 键.键.下标 一路取到底，q=\"*\" 列出这一层所有键，取不到会说这一层有哪些键。\n"
                    + "- ‹sort path=\"/sdcard/a.txt\" uniq=\"1\" rev=\"1\" num=\"1\" limit=\"50\"/› 排序（num 按数字、rev 倒序、uniq 去重、limit 只留前几行）。\n"
                    + "- ‹webtext url=\"https://…\" max=\"3000\"/› 只抓网页正文（去掉脚本/样式/标签，自动认 GBK），比 http 拉一堆 HTML 更适合读文章。\n"
                    + "- ‹units v=\"100\" from=\"km\" to=\"mile\"/› 换单位；to 留空就一次列出同类全部。支持长度 mm cm m km in ft mile 里、重量 g kg 斤 lb oz、存储 b kb mb gb tb、速度 m/s km/h mph 节、面积 m2 亩 ha、时间 s min h day、温度 c f k。\n"
                    + "- ‹rand n=\"5\" min=\"1\" max=\"100\"/› 随机数；‹rand len=\"16\"/› 随机密码；‹rand pick=\"A|B|C\"/› 抽签。\n"
                    + "- ‹hashdir path=\"/sdcard/Download\"/› 逐文件算 md5 找重复，告诉你哪几份一样、白占多少空间（超过 16MB 的跳过）。\n"
                    + "- ‹md path=\"/sdcard/a.md\" out=\"/sdcard/a.html\" open=\"1\"/› 把 Markdown 转成能直接看的网页，open=1 顺手用浏览器打开。\n"
                    + "- 这些都不碰 shell，算数、看时间、看空间、改图、比文本、看 JSON、读网页正文优先用它们。";

    public static String section(String t) {
        String k = t == null ? "" : t.trim().toLowerCase(java.util.Locale.US);
        if (k.equals("tools") || k.equals("all") || k.equals("crew") || k.equals("art") || k.equals("box")) {
            return "ALL TAGS, one line each (attribute names are literal; bodies are data):\n"
                    + "exec: ‹exec timeout=\"25\" via=\"root|shizuku|dhizuku|app\"›cmd‹/exec› one command per line, must exit by itself; ‹exec bg=\"1\"›long-running cmd‹/exec› starts it in the background, returns at once with the pid (for servers, services, logcat, sleep loops)\n"
                    + "files: ‹ls path=\"/sdcard\"/› ‹read path start len/› ‹read path from to/› ‹write path append=\"1\"›text‹/write› ‹mkdir path/› ‹cp from to/› ‹mv from to/› ‹rm path dir=\"1\" force=\"1\"/› ‹rmdir path/› ‹find path name max depth/› ‹grep path pattern max/› ‹replace path find repl/› ‹hash path=\"/sdcard/a.apk\" alg=\"md5|sha1|sha256\"/› ‹hash text=\"abc\"/› ‹zip path out/› ‹unzip path out/› ‹unzip path/›（只看包内） ‹unzip path out/ into=\"1\"/›（按包名建子目录） ‹shrink path width/›\n"
                    + "attach: ‹file path=\"…\"/› sends a file (auto images), ‹image path=\"…\"/› sends one image, ‹shot/› screenshot as attachment, ‹shot marks=\"1\"/› numbered (matches ‹ui/›), ‹shot grid=\"200\"/› coordinate grid, ‹cap path=\"/sdcard/x.jpg\" q=\"90\"/› save only\n"
                    + "ui: ‹ui q=\"kw\"/› numbered elements (‹ui only=\"click|input|scroll\" from=\"0\" max=\"60\"/› 只看可点/可输入/可滚并翻页), ‹tap x=\"1\" y=\"2\"/› real pixels, ‹tap index=\"3\"/›, ‹tap text=\"发送\"/›, ‹click text=…/› ‹click desc=…/›, ‹longpress text=… idx=\"3\"/› ‹longpress id=\"btn\" nth=\"1\"/›, ‹type text=…/›, ‹swipe x1 y1 x2 y2 ms/›, ‹key name=\"back|home|recents|enter|lock\"/›, ‹scroll …/›, ‹scrollto text dir=\"down\" max=\"6\" tap=\"0\"/›, ‹scrollto id=\"btn_x\" dir=\"down\"/›, ‹waitfor text=… timeout=8000/›, ‹waitfor text=… gone=\"1\"/›, ‹waitfor app=\"pkg\" text=…/›, ‹waitfor file=…|port=…|proc=…|http=…/›, ‹dismiss/›\n"
                    + "apps: ‹apps q=\"kw\"/› list, ‹appinfo pkg=\"…\"/› details, ‹pm do=\"list|install|uninstall|forcestop|grant|revoke|enable|disable|clear|path\" pkg=\"…\" path=\"…\" perm=\"…\" q=\"…\" timeout=\"60\"/›\n"
                    + "launch: ‹open pkg=\"…\"/› or ‹open›应用名‹/open›, ‹act pkg=\"…\" cls=\".Main\"/›, ‹act action=\"android.settings.WIFI_SETTINGS\"/›, ‹intent uri=\"weixin://\"/›\n"
                    + "system: ‹sysinfo/› ‹env/› ‹vol set=\"30|up\"/› ‹sleep sec=\"2\"/› ‹torch on=\"1\"/› ‹say›text‹/say› ‹shutup/› ‹notify title text/› ‹alarm hour=\"7\" min=\"30\" label=\"…\"/› ‹settings name=\"accessibility|storage|battery|notification|overlay|usage|write|dev\"/› ‹loc/› ‹battery/› ‹net/› ‹mode web=\"on\" think=\"on\"/›\n"
                    + "net: ‹http url method=\"GET|POST\" header=\"A: b; C: d\" token=\"…\" password=\"…\" heads=\"1\" jar=\"1\" clear=\"1\" out=\"/sdcard/x.txt\"›body‹/http› ‹serve do=\"start|stop|status\" port=\"8848\" dir=\"/sdcard\"/›\n"
                    + "agent: ‹plan›1. …‹/plan› ‹steps/› ‹task/› ‹ctx/› ‹stop why=\"…\"/› ‹regen/› ‹hitmem/› ‹hitmem q=\"…\"/› ‹hitmem clear=\"1\"/› ‹log n=\"30\"/› ‹fails/› ‹fails only=\"fileman\" n=\"20\"/› ‹fails clear=\"1\"/› ‹history n=\"20\"/› ‹history do=\"stat|backup|import|md|copy|push|del\" per=\"2000\" all=\"0\" last=\"200\" save=\"1\" max=\"200000\" key=\"1\" confirm=\"1\" path=\"…\"/› ‹copy what=\"last|all\"/› ‹clip set=\"1\"›text‹/clip› ‹clip hist=\"20\"/› ‹clip get=\"3\"/› ‹memo mode=\"add|set|clear\"›text‹/memo› ‹ask›question‹/ask› ‹cron time=\"08:30\" every=\"day|once\" notify=\"1\" text=\"…\"/›‹/cron› ‹cron list=\"1\"/› ‹cron del=\"id\"/› ‹bak/› ‹bak restore=\"path\"/› ‹cfg key=\"…\" value=\"…\"/› (same table as ‹setting/›, older short form) ‹self/› ‹quick add=\"名\" text=\"…\"/› ‹mcp›list‹/mcp› ‹box do=\"list|new|switch|del|test|persona\"/›\n"
                    + "mcp: ‹mcp list=\"1\"/› servers+tools, ‹mcp add=\"NAME\" url=\"http://host:port/\" password=\"TOKEN\"/› add and probe, ‹mcp del=\"NAME\"/› remove, ‹mcp diag=\"1\"/› why it fails, ‹mcp server=\"NAME\" tool=\"TOOL\"›{json args}‹/mcp› call, ‹mcp type=\"res\"›list‹/mcp›, ‹mcp type=\"prompt\" server=\"s\" name=\"n\"›{args}‹/mcp›, ‹mcp refresh=\"1\"/› reconnect ALL servers and re-read tools (use after the server restarts or its tools change), ‹mcp refresh=\"NAME\"/› just that one, ‹mcp restart=\"1\"/› drop the cached tool list AND reconnect every server from scratch (use when the server itself was restarted), ‹mcp restart=\"NAME\"/› just that one, ‹mcp cache=\"1\"/› cache size and age, ‹mcp health=\"1\"/› really probe EVERY server once and report up/down + ms + tool delta, ‹mcp off=\"TOOL\" server=\"NAME\"/› hide a tool, ‹mcp on=.../› restore, ‹mcp offlist=\"1\"/› list hidden, ‹mcp pw=\"NEW\" server=\"NAME\"/› change password and reconnect, ‹mcp login=\"/login?p=TOKEN\" server=\"NAME\"/› really log in once (GET that path, keep the cookie on this phone so it survives restart) and re-read tools; use this when a server answers HTTP 200 with an HTML login page instead of data\n"
                    + "flow: ‹flow›ID: tool k=\"v\" | after=a,b if=a.ok repeat=3 until=a.has:OK retry=2 sleep=3000 onfail=b stop=1‹/flow› one tag runs a whole DAG, ‹flow save=\"n\"›/‹flow run=\"n\"/›/‹flow do=\"list\"/›/‹flow del=\"n\"/›/‹flow check=\"1\"›\n"
                    + "rate: ‹rate/› send budget now: today/hour used+max, cooldown, night silence\n"
                    + "draft: ‹draft/› what is sitting in the web input box (len, login page, generating); ‹draft clear=\"1\"/› wipes leftovers\n"
                    + "script: ‹script do=\"list\"/› sets; ‹script do=\"new\" name=\"…\" desc=\"…\"/›; ‹script do=\"clone\" id name=\"副本名\"/› copy a set; ‹script do=\"meta\" id name=\"…\" version author upurl sites/›; ‹script do=\"read\" id part=\"agent|webcore\" file start len/›; ‹script do=\"write\" id part=\"agent|webcore\" file›js‹/script›; append=\"1\"; ‹script do=\"bind\" id host/›; ‹script do=\"bindall\" id/›; ‹script do=\"unbind\" host/›; ‹script do=\"bound\" id/›; ‹script do=\"update\" id/›; ‹script do=\"updateall\"/›; ‹script do=\"del\" id/›; ‹script do=\"delmany\" ids=\"集1,集2\"/›; ‹script do=\"bindmany\" ids=\"集1,集2\"/›; ‹script do=\"copypart\" id=\"源集\" ids=\"目标集\" part=\"agent|webcore\" file=\"…js\"/› one site binds one set; a set holds several js files under agent/ webcore/ plus config.json; deleting a set falls its sites back to the built-in base set; the base set cannot be deleted\n"
                    + "gh: ‹gh do=\"status|login|repos|new|upload|releases|asset|importzip|workflows|dispatch|runs\" repo=\"…\" token=\"…\" path=\"…\" workflow=\"…\" ref=\"…\"/› login by PAT or import a credential zip; new private repo; upload file / release asset; list workflows; dispatch a cloud build; list run history\n"
                    + "flowgraph: ‹flowgraph do=\"new|del|list|show|node|nodeup|nodedel|edge|edgedel|run\" name=\"…\" id=\"…\" to=\"…\" dir=\"one|bi\" label=\"…\" title=\"…\" kind=\"note|exec|link|app|path|settings\" arg=\"…\" state=\"idle|working|done|paused|fail\"/› node graph saved as json; tag body = node content (optional); run converts nodes to a flow chain\n"
                    + "ext: ‹ext do=\"list\"/› extensions; ‹ext do=\"add\" kind=\"tool|js\" target=\"shell|http|js|global|host\" name=\"…\" desc=\"…\"›body‹/ext›; ‹ext name=\"…\"/> call; ‹ext do=\"enable|disable|del\" id=\"…\"/>; generic registry for commands/http/web-js/injected snippets, no per-feature branch\n"
                    + "crew: ‹crew do=\"list\"/› members; ‹crew do=\"add\" name=\"…\" home=\"…\"/›（home 留空就用当前这一站）; ‹crew do=\"del\" name=\"…\"/›; ‹crew do=\"role\" name=\"…\" value=\"…\"/›; ‹crew do=\"read\" name=\"…\"/› last reply; ‹crew do=\"say\" name=\"…\" text=\"…\" all=\"1\"/› dispatch a task; sub workers must not open their own children; ‹crew do=\"inject\" name=\"…\"/› view that member's current injected JS snapshot; ‹crew do=\"digest\"/› whole team summary; ‹crew do=\"step\" name=\"…\"/›; ‹crew do=\"open\" name=\"…\"/›\n"
                    + "art: ‹art do=\"list\"/› available image sites; ‹art do=\"gen\" prompt=\"画面描述\" site=\"站id\"/› generates in the background and posts the picture address back to chat; keep working on other steps while it draws\n"
                    + "webapp: ‹webapp dir=\"/sdcard/web\"|url=\"https://…\" name=\"…\" pkg=\"…\" entry=\"…\" out=\"/sdcard/a.apk\"/› pack a local web folder or a remote site into a standalone APK; optional icon/splash/bg/bgm/ks/kspass/ksalias/vc\n"

                    + "manual: ‹manual/› returns the full manual as a result; ‹manual part=\"short\"/› the short one; ‹manual part=\"len\"/› sizes only\n"
                    + "web: ‹web/› page state (url, input, login, generating); ‹web do=\"reload\"/› reload the chat page; ‹web do=\"clearcache\"/› drop cache but keep login; ‹web do=\"nav\" url=\"...\"/› open a url; ‹web do=\"cleardata\" confirm=\"1\"/› wipe cookies/storage (logs you out, needs confirm)\n"
                    + "setting: ‹setting/› lists every setting with its current value; ‹setting key=\"steps\" value=\"40\"/› changes one; ‹setting key=\"steps\"/› reads one\n"
                    + "doctor: ‹doctor/› one-shot health check of the whole chain (device, page+script, send path, channels, rate, mcp, storage, watchdog) and what to do next; ‹doctor fix=\"1\"/› same check AND it fixes what can be fixed without asking (logs in to local MCP servers with their saved password, reconnects broken MCP servers, reloads the chat page when the script is missing) and tells you exactly what it did\n"
                    + "panel: ‹panel/› the table of every action the settings menu offers, callable by you: ‹panel do=\"clear|clearall|selftest|events|pack|clean|purge|crash|repair|sendcheck|stopgen|chats|switch|watch|ui\"/›, e.g. ‹panel do=\"events\" n=\"20\"/› ‹panel do=\"switch\" h=\"<href from panel do=chats>\"/› ‹panel do=\"purge\" confirm=\"1\"/›\n"
                    + "stats: ‹stats/› per-channel calls/success/avg/last-fail, ‹stats top=\"3\"/›, ‹stats reset=\"1\"/›\n"
                    + "priv: ‹priv/› per-channel state (ends with which channel exec will use), ‹priv who=\"sz|dz|all\"/› request, ‹priv probe=\"1\"/› really run id, ‹priv diag=\"1\"/› raw dump\n"
                    + "gadget: ‹calc expr=\"1+2*3\"/› ‹time/› ‹time at=\"1735660800\"/› ‹time a=\"…\" b=\"…\"/› ‹du path top/› ‹mem/› ‹img path=\"…\" out=\"…\" w h rotate crop=\"l,t,r,b\" q fmt/› ‹dl url=\"…\" path=\"…\" max=\"MB\"/› ‹diff a=\"…\" b=\"…\"/› ‹count path=\"…\" top=\"10\"/› ‹csv path=\"…\" where=\"2=北京\" sum=\"3\" head=\"5\"/› ‹b64 mode=\"enc|dec|url|urldec\" text=\"…\"/› ‹regex pattern=\"…\" text=\"…\" max=\"20\"/›\n"
                    + "share: ‹view path=\"…\"/› open with system app, ‹share path=\"…\" text=\"…\" to=\"pkg\"/› share sheet, ‹rec sec=\"30\"/› or ‹rec stop=\"1\"/› record mic, ‹clip/› read clipboard, ‹pdf path=\"a.jpg,b.jpg\" out=\"x.pdf\"/› or ‹pdf text=\"…\"/› make PDF\n"
                    + "help: ‹help/› topic index, ‹help topic=\"exec\"/›, ‹help search=\"截图\"/›\n";
        }
        if (k.equals("web")) {
            return "web：网页端本身的操作，不用点界面。\n"
                    + "- ‹web/› 看现在的地址、输入框有没有、几个字、是不是停在登录页、是不是还在吐字，以及设的对话页。\n"
                    + "- ‹web do=\"reload\"/› 重载对话页，等于「重新加载网页」；页面白屏、卡住、停在加载中先用它。\n"
                    + "- ‹web do=\"clearcache\"/› 只清网页缓存，登录态不动。\n"
                    + "- ‹web do=\"nav\" url=\"https://...\"/› 直接打开某个地址。\n"
                    + "- ‹web do=\"cleardata\" confirm=\"1\"/› 清 cookie 与本地存储，等于退出登录，必须带 confirm=\"1\"；不带会先被拦下来问一次。\n";
        }
        if (k.equals("doctor")) {
            return "doctor：一条命令看全链路，卡住时先跑它。\n"
                    + "- ‹doctor/› 一次给出：设备与版本、页面地址与脚本注入版本、输入框/残留字数/生成中/登录页/发送键候选、"
                    + "sendResult 是否在、三条特权通道状态、限流三项、MCP 台数与缓存工具数与最近错误、存储与全文件访问、"
                    + "看门狗与连败计数、历史成功率。\n"
                    + "- 末尾「结论」按严重程度列出该做什么，能照着做就照着做，不要自己另起一套猜。\n"
                    + "- 它只读不写：不改配置、不动网页、不发消息，随便跑。\n"
                    + "- 工具结果末尾若出现「（这一步用了 1.4 秒）」，说明那一步真的慢（超过 0.8 秒才标）；"
                    + "同一个界面反复出现这种标注，就换成先 ‹ui only=\"click\" max=\"40\"/› 缩小范围、或截图看坐标，别一遍遍读整棵界面树。等待类（wait/waitfor）不计入这个时间。\n"
                    + "- 和它分工：‹doctor/› 看全局（慢一点、一次到位）；‹web/› 只看页面；‹priv/› 只看通道；‹panel do=\"sendcheck\"/› 只看发送；‹panel do=\"selftest\"/› 只看逻辑层。\n";
        }
        if (k.equals("panel")) {
            return "panel：设置面板里每个动作的 AI 入口，不用你点界面。\n"
                    + "- ‹panel/› 这张表；‹panel do=\"列表里的名字\"/› 执行。\n"
                    + "- clear 清对话显示（存档保留）；clearall 连存档一起清，要 ‹panel do=\"clearall\" confirm=\"1\"/›。\n"
                    + "- selftest 逻辑自检，返回逐项结果；events n=20 事件流；pack 导出诊断包并给出路径。\n"
                    + "- clean 看存储占用；purge 真清 out/evt/cache 旧文件，要 confirm=\"1\"。\n"
                    + "- crash 上次崩溃记录；repair 修复网页（重载+清输入框残留+重置发送态）；sendcheck 发送体检。\n"
                    + "- stopgen 让网页立刻停止生成：它答跑偏了、或者你在等它停好接手，用这个；只停网页，不停止你自己（停自己用 ‹stop/›）。\n"
                    + "- chats 列网页里的对话（标题+href）；switch h=\"href\" 切过去；watch 看门狗与限流现状；ui 面板状态。\n"
                    + "- open what=\"mcp|rate|setting|priv|chats|history|tpl|task|diag|manual|send|keep|more\"：在手机上把那个面板打开给用户看或填。"
                    + "AI 手点不进 App 自己的弹窗，但可以让它出现在用户眼前；返回后先说明要他做什么。\n"
                    + "- 这些和你手动点菜单是同一套代码，做完的状态跟你点了按钮一样。\n";
        }
        if (k.equals("setting")) {
            return "setting：本软件所有配置，一处看、一处改。\n"
                    + "- ‹setting/› 全部列一遍，每行 键 = 当前值 加一句说明；‹setting key=\"steps\"/› 只看一项。\n"
                    + "- 改：‹setting key=\"steps\" value=\"40\"/>。数字项给整数（会自动收进合法范围），开关给 true/false 或 1/0。\n"
                    + "- 一次改多条：‹setting›steps=40\ndelay.min=2000\nconfirm.touch=true‹/setting›，一行一条 key=value，跳过的行会告诉你跳过原因。\n"
                    + "- 恢复常用默认：‹setting reset=\"1\"/>（步数 30、等待 3000/7000、字号 14、自动续跑关、保活开、两个确认、悬浮球显示）。\n"
                    + "- mcp.default 是真在用的：设了它以后 ‹mcp tool=\"工具名\"›{参数}‹/mcp› 不写 server 就默认打这台。\n"
                    + "- 能改的：delay.min delay.max steps rate.mode auto.continue auto.start auto.takeover keep.alive "
                    + "confirm.touch confirm.risky font ball.hide ball.x ball.y chat.url app.chat home ua notes manual.full manual.reuse care care.splash mcp.default。\n"
                    + "- 别名也认：delayMin / maxSteps / autoContinue / confirmTouch / ballhide / chatUrl 这些老写法直接传，会自动归一。\n"
                    + "- 改完立即生效：字号重设、悬浮球显隐、保活启停、说明书模式都会当场应用；网页地址与 UA 下次重开页面生效。\n"
                    + "- MCP 的刷新/重连不在这里：用 ‹mcp refresh=\"1\"/› 或 ‹mcp refresh=\"服务器名\"/›。只重握手用 refresh；连工具缓存一起清掉重来用 ‹mcp restart=\"1\"/›（服务器自己重启过、工具大改过就用这个）。\n";
        }
        if (k.equals("manual")) {
            return "manual：把说明书原文取回来。\n"
                    + "- 启动时只发很短的开工说明。后面如果觉得我该知道完整人格与规矩，就 ‹manual/› 取全文（约七千字，一次就够，别反复取）。\n"
                    + "- ‹manual part=\"short\"/› 只取启动用的简短版；‹manual part=\"len\"/› 只看两个版本各多少字。\n"
                    + "- 取回来的是正文，不是命令回显；按它说的做，工具语法不确定再 ‹help topic=\"tools\"/›。\n";
        }
        if (k.equals("draft")) {
            return "draft：网页输入框的现状与自救。\n"
                    + "- ‹draft/› 一行返回：输入框在不在 input=、框里现在几个字 len=、是不是登录页 login-page=、页面是不是还在吐字 generating=。\n"
                    + "- ‹draft clear=\"1\"/› 把框里的字清掉。\n"
                    + "- 什么时候用：发了消息没回执、发送键点了没反应、或者你怀疑框里积了半截上一次的字（那种残留会把新的字顶掉）。先 ‹draft/› 看一眼，len>0 而你没在打字，就 clear 掉再发。\n"
                    + "- 如果 login-page=yes，说明网页被退回登录页了，别再往框里打字，直接告诉用户需要重新登录一次。\n"
                    + "- 相关：‹rate/› 看是不是发太密被节制了（那种不是故障）；‹help topic=\"web\"/› 看整条发送链路。\n";
        }
        if (k.equals("exec")) {
            return "exec：‹exec›命令‹/exec› 或 ‹exec timeout=\"120\"›命令‹/exec›（5~300 秒，默认 25）。\n"
                    + "- 有 root 自动 root；否则依次尝试 Shizuku（uid 2000）、Dhizuku、普通 sh。结果 meta 里 via= 会告诉你走的哪条。\n"
                    + "- 想一条一条验证通道：‹exec via=\"root\"›id‹/exec› / via=\"shizuku\" / via=\"dhizuku\" / via=\"app\"。写了 via 就只走那一条，不通会直接说那条为什么不通。\n"
                    + "- 空输出一律按失败算：某条通道退出码正常但一个字都没吐，说明它起不了进程，别当成功、也别据此告诉用户通道能用。\n"
                    + "- 非 root 时 pm/am/input/screencap/uiautomator 可能被拒，遇到 Permission denied 就换 Shizuku 或改用无障碍工具。\n"
                    + "- 命令必须能自己结束，别开 vi/top 这类交互程序；看进程用 ps -A | head。\n"
                    + "- 输出多就自己加 | head -50 或重定向到文件再 read。";
        }
        if (k.equals("sys")) {
            return SYS;
        }
        if (k.equals("gadget") || k.equals("calc") || k.equals("util") || k.equals("img") || k.equals("csv")) {
            return GADGET;
        }
        if (k.equals("share") || k.equals("view") || k.equals("rec") || k.equals("record") || k.equals("audio")) {
            return SHARE;
        }
        if (k.equals("files")) {
            return "files：\n"
                    + "- 列目录：‹ls path=\"/sdcard/Download\"/›\n"
                    + "- 读文件：‹read path=\"/sdcard/a.txt\" start=\"0\" len=\"32768\"/›，返回带总大小和下次 start；大文件按 32~64KB 分段。\n"
                    + "- 写文件：‹write path=\"/sdcard/a.txt\"›内容‹/write›，追加加 append=\"1\"；单次最多 4 万字符。\n"
                    + "- 按行操作（行号从 1 数，to 留空表示到末尾）：读一段 ‹read path from=\"3\" to=\"8\"/›；替换 ‹write path op=\"replace\" from=\"3\" to=\"5\"›新内容‹/write›；在某行后插入 ‹write path op=\"insert\" after=\"2\"›新行‹/write›；删行 ‹write path op=\"delete\" from=\"3\" to=\"5\"/›，删完不留空行。\n"
                    + "- 覆盖写已有文件时会先把原内容存成同目录 .bak，改坏了自己能找回。\n"
                    + "- 读不到 /sdcard 先 ‹ls path=\"/sdcard\"/› 确认权限，再提醒用户开「所有文件访问」。";
        }
        if (k.equals("screen")) {
            return "screen：\n"
                    + "- ‹auth/› 唤起授权弹窗。\n"
                    + "- ‹mode web=\"on|off\" think=\"on|off\"/› 切联网搜索/深度思考；不写参数就是读当前状态。\n"
                    + "- exec 返回 via=app 表示只是普通应用身份，没有 shell；这时 pm/am/monkey 这类命令会被拒，不是命令写错。\n"
                    + "- ‹ui/› 读当前界面的可操作元素，每个带编号，形如 [3] 设置 #btn 可点 120,80-360,160；比坐标可靠，优先用它。\n"
                    + "- ‹tap index=\"3\"/› / ‹tap idx=\"3\"/› / ‹click idx=\"3\"/› 按编号点（找不到会提示先 ‹ui/›）。\n"
                    + "- ‹tap text=\"发送\"/› 直接按文字点，找不到会再去 ‹ui/› 的元素里找一次。\n"
                    + "- ‹longpress text=\"某条消息\"/› 按文字长按；也支持 idx / x,y。\n"
                    + "- ‹scrollto text=\"隐私\" dir=\"down\" max=\"6\"/› 滚着找，找到就点（tap=\"0\" 只找不点）。列表里翻东西优先用它，比手算坐标稳。滚到界面不再变化会自动收手，告诉你这条方向已经到头。\n"
                    + "- 只想确认「这个东西到底在不在当前界面」用 ‹findtext text=\"…\"/›：只找不点，回你坐标和「在屏内／在屏外」；‹findtext index=\"3\"/› 按元素表编号定位（同样不点）。不确定要不要动手时先跑它。\n"
                    + "- ‹ui only=\"click\" from=\"40\" max=\"60\"/› 元素多的时候只看可点项、按段往前翻：默认一次 90 个、最多 200 个，翻完会告诉你还有多少、下一段该填多少。0.3 秒内连着读会复用同一份界面快照（开头会标注），刚操作完想读最新就加 fresh=\"1\"。\n"
                    + "- ‹ocr/› 读全部文字（不分编号）。长内容分页 ‹ocr start=\"3000\" len=\"3000\"/›。\n"
                    + "- tap/click/type/scroll 执行后会自动比对界面是否变化，没变会告诉你“这一步可能没生效”。\n"
                    + "- ‹screen/› 看屏幕分辨率，用来算坐标。\n"
                    + "- ‹tap x y/› 点击、‹swipe x1 y1 x2 y2 ms/› 滑动、‹longpress x y ms/› 长按。\n"
                    + "- ‹click text=\"登录\"/› 按文字点；精确匹配 exact=\"1\"。点不到会退化成按坐标点。\n"
                    + "- 按文字点失败时会自动换招：先按文字（系统级）→ 再按描述（很多图标按钮只有 contentDescription）→ 再翻元素表（含描述、忽略标点/全角）→ 都不中就把界面里最相近的几个名字列给你，照抄一个重试。结果里的「走=」就是这次用了哪一招。\n"
                    + "- 明确知道是描述就直说：‹click desc=\"关闭\"/›（也可 ‹click desc=\"搜索\" exact=\"1\"/›），比猜文字快。\n"
                    + "- 无障碍没开的时候，‹ui/› 会自动改成读网页 DOM 的可点元素（带编号、文字、坐标），‹click text=/id=› 也会直接点网页里的元素——所以在网页里干活不一定要开无障碍。\n"
                    + "- 同名按钮有多个时用 ‹click text=\"确定\" nth=\"1\"/› 点第 2 个（nth 从 0 数）；有控件 id 就直接 ‹click id=\"btn_ok\"/›，比文字稳。‹longpress›、‹scrollto› 也认 id= 和 nth=。\n"
                    + "- ‹ui/› 里标了「同名N个」的，别默认点第一个，先想清楚要第几个；标了「上次点没反应」的，换 id 或换坐标，别原样再点；标了「desc=…」的是这控件的描述，图标的字看不到时可以照它点。\n"
                    + "- 元素坐标后面标了「在屏外」的，说明它这会儿不在可视区：先 ‹scroll› 滚过去，或 ‹scrollto text=…/› 让它自己滚到再点；硬点屏外坐标通常没反应。\n"
                    + "- 元素多的时候别整屏刷：‹ui only=\"click\"/› 只列能点的，‹ui from=\"60\" max=\"60\"/› 接着往下看，省得关键按钮被截断。\n"
                    + "- 只想确认某个按钮在不在、在哪儿，别点它：‹findtext text=\"提交\"/›（也认描述）回坐标与在屏内还是屏外；要动它再 ‹tap x y/›。\n"
                    + "- ‹scroll dir=\"down\" times=\"2\"/› 滚列表，dir=up/down/left/right，times 1~10。滚完会比对：网页读页面滚动位置，别的界面比文字签名；连续两次完全没变就直接告诉你「已经到底／到顶」，别再盲滚。\n"
                    + "- ‹key name=\"back\"/› 支持 back/home/recents/notifications/enter/menu/power/volumeup/volumedown。\n"
                    + "- ‹pixel x y/› 取颜色，判断按钮状态用。\n"
                    + "- 截图看图用 ‹shot/›（见 web 一节）。";
        }
        if (k.equals("apps")) {
            return "apps：列已装应用（‹apps/›，可加 q=\"关键词\" 过滤）。"
                    + "Android 11 起系统只允许应用看到「可见包」，本软件安装包里已带全量查询声明，装上后通常能列全；"
                    + "若本机仍只列出一部分（个别厂商 ROM 会拦），‹apps/› 首行会写清范围与原因，"
                    + "并已用启动器可见的 App 补齐，此时不要据此断定「没装某个 App」，需要精确判断请配合 ‹pm do=\"list\"/› 走特权通道或让用户确认。";
        }
        if (k.equals("pm")) {
            return "pm：系统级操作，走 root / Shizuku / Dhizuku 通道。\n"
                    + "- ‹pm do=\"list\" q=\"wechat\"/› 列包（按关键字过滤）。\n"
                    + "- ‹pm do=\"install\" path=\"/sdcard/x.apk\"/› 静默安装（-r -d -g）。\n"
                    + "- ‹pm do=\"uninstall\" pkg=\"com.x\" keep=\"1\"/› 卸载，keep=1 保留数据。\n"
                    + "- ‹pm do=\"forcestop\" pkg=\"com.x\"/› 强停；do 还能是 grant / revoke / enable / disable / clear / path。\n"
                    + "- disable 走 pm disable-user --user 0，能停系统应用；clear 等于 pm clear 清数据；path 给 apk 落点。\n"
                    + "- 没有 shell 时会直接说没有，不要拿普通 exec 反复试。\n"
                    + "- 用户侧：顶部「授权」里有三个按钮，① Shizuku、② Dhizuku、③ Root，点一下就弹授权框。";
        }
        if (k.equals("priv") || k.equals("auth") || k.equals("shizuku") || k.equals("dhizuku")) {
            return "priv / auth：\n"
                    + "- 设置 → 权限与环境 里有三个独立入口：Shizuku 授权 / Dhizuku 授权 / Root 授权。点哪一个就直接弹那一个的授权框，不用先开面板。\n"
                    + "- ‹priv/› 说清三条通道现在什么状态（root / Shizuku / Dhizuku）；‹priv who=\"sz\"/› 申请 Shizuku，‹priv who=\"dz\"/› 申请 Dhizuku。\n"
                    + "- ‹priv probe=\"1\"/› 真的分别用 root、Shizuku、Dhizuku 跑一次 id，把三行结果原样贴出来——谁活着一眼就看出来。\n"
                    + "- ‹priv diag=\"1\"/› 通道体检报告：相关包、binder、直连服务、Dhizuku 的 owner/provider/init/isInitialized/isAvailable，一次全打印。用户说「明明能用却用不了」时先来这一条，再下结论。\n"
                    + "- 通道不认包名：官方 Shizuku、Shevery 这类带兼容接口的 fork 都算。Shizuku 有两条路，先走 binder，走不通就直接绑定对方导出的服务；Dhizuku 只要它自己是设备所有者（或当前用户的管理员）并实现 provider 就能连。\n"
                    + "- 判定只看 probe：有 id 输出、含 uid=2000 就是 Shizuku 通了；含 uid=0 是 root；Dhizuku 通道要同时给出 uid。返回空输出不算能用，直接换下一条。\n"
                    + "- 真实能力：root 是 uid 0；Shizuku 是 uid 2000（shell）；Dhizuku 以它自己那份管理员身份（设备所有者，可以只作用于当前用户）跑，同样能起 shell、能碰 pm/am。\n"
                    + "- Dhizuku 不需要用户去把整机设成 Device Owner 来迁就本应用，它自己那份管理员在就够；所以别再劝用户去设整机所有者。\n"
                    + "- 连带检查：exec 返回 via=dhizuku 但输出是空的，说明那条通道只连了壳、进程起不来，不要当成功，换 ‹exec via=\"shizuku\"› 或 via=\"root\" 再试。\n"
                    + "- 通道连不上时的正确动作：点设置里对应按钮让它自己重连一次；次数过多就说明是那个软件的服务没起，直说一句，然后改用不需要 shell 的工具继续把事做完。";
        }
        if (k.equals("shot") || k.equals("marks")) {
            return "shot：\n"
                    + "- ‹shot/› 截图发给我（会缩小，返回值里带缩略图尺寸和真实屏幕尺寸）。\n"
                    + "- ‹shot marks=\"1\"/› 截图上会画出界面元素的编号框，编号和 ‹ui/› 里的一致。"
                    + "遇到不给无障碍信息的界面，先 ‹ui/› 再 ‹shot marks=\"1\"/›，就能照着编号点 ‹tap index=\"3\"/›。\n"
                    + "- ‹shot grid=\"200\"/› 画坐标网格，用来量坐标。\n"
                    + "- ‹hitmem/› 看哪些文字点过、界面有没有变，开头一行是总成功率和元素数；‹hitmem q=\"包名或文字\"/› 只看相关的几条；‹hitmem bad=\"2\"/>› 只列反复点不动的元素（败 ≥2 次且败多于成，按失败次数排）；‹ui/› 里每个可点元素也会标「上次点成功／上次点没反应」，成功过的还会写用了哪一招。"
                    + "这个成功率同时进体检：点过的样本满 8 次、成功率低于 60% 时，体检会直接给出处理办法，"
                    + "不用等你自己发现「怎么老是点不中」。";
        }
        if (k.equals("fails")) {
            return "fails：‹fails/› 列出被兜住的异常（按来源分类：后台线程/界面定时器/常驻任务，带最近一次原因与次数），"
                    + "排查\"某功能好像只做了一半\"时先看这里；只想看某一个模块加 ‹fails only=\"fileman\"/›（按来源前缀过滤，"
                    + "如 fileman、screen、pool、busy），想多看几类加 ‹fails n=\"20\"/›（默认列 8 类）；‹fails clear=\"1\"/› 清空记录。"
                    + "和 ‹log/› 的区别：log 是流水，fails 是已经把异常接住并按来源归好的账。";
        }
        if (k.equals("log")) {
            return "log：‹log n=\"30\"/› 读本机运行日志最后 n 行（5~200）。"
                    + "卡住、没反应、发了没回填，先读这个：里面写着每一步、发送回执、异常、锁屏、无障碍状态。"
                    + "‹history/› 是聊天记录，‹log/› 是软件自己的运行轨迹，两个不一样。";
        }
        if (k.equals("input")) {
            return "input：\n"
                    + "- ‹type text=\"要输入的内容\"/› 往当前焦点输入框写字，优先无障碍直接写入（中文、空格都行）；没开无障碍会退 shell input，中文可能失败，还是失败就自动改写到网页输入框。\n"
                    + "- ‹type into=\"web\" text=\"…\"/› 直接写进内置网页的输入框（无障碍关着也能用，写完不自动发送）。\n"
                    + "- 先用 ‹tap› 或 ‹click› 把光标放进输入框，再 type。\n"
                    + "- ‹waitfor text=\"登录成功\" timeout=\"8000\"/› 等界面出现某段文字再继续，比死等可靠。\n"
                    + "- ‹waitfor text=\"加载中\" gone=\"1\" timeout=\"15000\"/› 等某个提示消失（加载完），比固定 ‹sleep› 准。\n"
                    + "- 等非界面的事也用它，别自己 sleep 加轮询浪费回合：\n"
                    + "  ‹waitfor file=\"/sdcard/out.mp4\" timeout=\"60000\"/› 等文件生成；\n"
                    + "  ‹waitfor port=\"8080\" timeout=\"20000\"/› 等本地服务起来（服务没起时先去 ‹exec› 下面看日志）；\n"
                    + "  ‹waitfor proc=\"com.tencent.mm\" timeout=\"15000\"/› 等进程在跑；\n"
                    + "  ‹waitfor http=\"http://127.0.0.1:47830/\" timeout=\"20000\"/› 等 HTTP 返回 2xx/3xx；\n"
                    + "  这四种加 gone=\"1\" 就是等消失／断开／退出／不可用。timeout 单位毫秒，上限 120000。\n"
                    + "- 需要清空输入框时，可 ‹key name=\"enter\"/› 或长按选择全选删除；没有专门的清空工具。";
        }
        if (k.equals("app")) {
            return "app：‹open pkg=\"com.tencent.mm\"/› 打开应用。\n"
                    + "- 会先试 monkey，失败再解析启动 Activity 用 am start。\n"
                    + "- 不知道包名时用 ‹exec›pm list packages | grep 关键词‹/exec› 查。\n"
                    + "- 打开后建议 ‹waitfor› 或 ‹ocr/› 确认到前台了再操作。";
        }
        if (k.equals("web")) {
            return "web（你就在网页 AI 里，这些是网页侧的收发能力；默认 DeepSeek，可在设置里换站点）：\n"
                    + "- 普通回复直接说，会显示给用户；要动手就输出工具标签。\n"
                    + "- ‹shot/› 截当前屏幕并发给你看；‹shot q=\"看这个界面\"/› 带一句话。安卓 11+ 走无障碍截图，安卓 9/10 走投屏（需在授权中心点「截屏授权」），再不行用 root/shizuku 的 screencap。\n"
                    + "- ‹image path=\"/sdcard/DCIM/a.jpg\" q=\"这张图什么问题\"/› 发已有图片（3MB 内，超了先压）。\n"
                    + "- ‹file path=\"/sdcard/Download/a.pdf\"/› 发任意文件；多个用 paths=\"a|b|c\"（最多 3 个，单个 20MB 内）。\n"
                    + "- 对方不收的类型（docx/xlsx/zip/二进制）会自动转 TXT，再按开头 30%、中间 30%、最后 40% 分三条发出；需要重读某段用 ‹fileread path=\"...\" part=\"head|mid|tail\"/› 或 offset/len。\n"
                    + "- pdf 会自动渲染成图片发；heic/bmp/超大图自动转 jpg 再发。\n"
                    + "- 多附件是全部挂上并等页面稳定后才点发送，不会发到一半。\n"
                    + "- 附件是分块注入隐藏 file input 的，挂上会有回执；失败会自动重试一次，还失败就换路径或压小。\n"
                    + "- 发送前会等发送键可用，所以你不用管“还在生成”的时序。";
        }
        if (k.equals("chat") || k.equals("history")) {
            return "chat（历史记录）：\n"
                    + "- ‹history n=\"20\"/› 读本机存档最近 N 条（原始行，who\\ttime\\ttext）。\n"
                    + "- ‹history do=\"backup\"/› 把本机所有对话打包成一份 JSON 备份，返回文件路径；落到 /sdcard/Download/蜥蜴AI数据/（写不进去才退到私有目录），文件管理器里能直接看到。\n"
                    + "- ‹history do=\"backup\" last=\"200\"/› 只备份每个对话的最后 200 条，文件会小很多，换机/发给别人时用这个。last 可以写 100、200、500、1000，不写就是全部。\n"
                    + "- ‹history do=\"stat\"/› 本机存档总览：每个对话多少条、多少字、从什么时候到什么时候、占多大，末尾给存档目录和导出目录。管理历史先看这个，能拿到 key。\n"
                    + "- ‹history do=\"del\" key=\"1\" confirm=\"1\"/› 删掉某个对话的本机存档（不可恢复，网页那边不受影响）。不写 confirm 只回一句怎么删，不动手；怕丢先 backup。\n"
                    + "- ‹history do=\"md\" key=\"1\" last=\"50\"/› 只导某一个对话；‹history do=\"backup\" key=\"1\"/› 只备份某一个对话。key 从 stat 里看。\n"
                    + "- ‹history do=\"import\" path=\"…json\"/› 把备份导回本机存档（重复的会自动跳过），只写本机，不会动网页；‹history do=\"import\" path=\"…\" last=\"200\"/› 只把每个对话的最后 200 条捞回来。\n"
                    + "- ‹history do=\"md\"/› 全部对话导出成 Markdown（最多 2 万字），加 chain=\"1\" 会附上执行命令链；加 save=\"1\" 直接写成文件（存到 蜥蜴AI数据 目录）并给路径，last=\"200\" 只导最后 200 条；max=\"200000\" 放宽字数上限（默认 2 万，上限 200 万，超了会在返回里写明被截断）。\n"
                    + "- ‹history do=\"chain\" n=\"500\"/› 导出 AI 执行命令链：每一步的工具、动作、成功与否、返回摘要，是这台机器真实跑过的，不是复述；‹history do=\"chain\" save=\"1\"/› 直接写文件并给路径。用户要「完整任务链」「命令集」就是要这个。\n"
                    + "- ‹history do=\"copy\"/› 复制当前对话到剪贴板，‹history do=\"copy\" all=\"1\"/› 复制全部。\n"
                    + "- ‹history do=\"push\" per=\"2000\" all=\"0\"/› 把记录按 per 字一段陆续打进网页输入框并发送；发之前先说一句「补上下文，不用动手」，不然模型会当成新任务去做。\n"
                    + "- ‹history do=\"push\" key=\"db_7480000\" last=\"200\" per=\"2000\"/› 挑某一个对话（含别的站点留下的）灌进当前页面，只取最后 N 条。换了站点想接着聊就用这个：先让用户在网页里新开一个对话，再灌。\n"
                    + "- ‹history do=\"mix\" n=\"120\"/› 把所有站点的记录按时间混成一份（每段前面标【站点：会话号】）。换站、换对话以后想接着干，先看这个，别让用户重讲一遍。\n"
                    + "- ‹history do=\"relay\" scope=\"all\" n=\"40\"/› 把这一段（或加 scope=\"all\" 取全部站点最近 n 条）整理成「接手上下文」，直接打进当前网页的输入框；再加 send=\"1\" 就立刻发出去，让新站点的 AI 顺着做。max=\"5500\" 可改字数上限。\n"
                    + "- 存档按「站点_会话号」存（如 ds_、db_、km_），换站点不会互相覆盖，也不会丢；‹history do=\"stat\"/› 里能看到全部。\n"
                    + "- push 会在后台跑，进度写进对话；这段时间别让它再做别的，会抢同一个输入框。要停就 ‹stop/›。";
        }
        if (k.equals("site") || k.equals("换站") || k.equals("多站点")) {
            return "site（站点适配）：每个站点的输入框、发送键、功能按钮都不一样，脚本按站点分别认。\n"
                    + "站点分四类，换站先看清是哪一类：直连能用、要先登录（知乎直答 / 讯飞星火 / 商量）、要挂梯子（ChatGPT / Claude / Gemini / Grok / Perplexity / Copilot / Poe / Mistral，国内直连实测打不开）、搜索站（夸克等，那是搜索引擎不是对话页，绝不能往里发内容）。‹site do=\"list\"/› 每一站后面直接标出来，末尾按类汇总。\n"
                    + "31 个站每个站都有自己的档案（输入框 / 发送键 / 回复区 / 附件词 / 单条字数上限 / 确认窗口 / 新会话规则 / 额度提示），不再共用一个通用兜底；只有自定义网址才走兜底。想看某一站到底用哪几组选择器，用 ‹site do=\"profile\" url=\"https://站点/\"/›，不给 url 就看当前页。\n"
                    + "排在最前面的都是免登录能直接聊的：Agent123 / CodeNews / Homi / GPT.me / ChaGPT / 豆包 / Kimi / 千问 / 腾讯元宝 / 天工 / 千问国际 / nokeep；接着是要先登录的：DeepSeek / 智谱清言 / 文心一言 / 混元 / 纳米 / MiniMax / 讯飞星火 / 商量 / 知乎直答；最末尾是这会儿打不开的和要梯子的，每一站后面直接写原因（跃问官网 502、夸克是搜索页不能对话、境外八个国内直连不通）。\n"
                    + "哪些站是本机真测过的：站点菜单里「档案：…」那行写「输入框本机实测过」就是实测过；写「按该站结构写的，首次用点校准」的就是还没实测到输入框，第一次用点一下校准，程序会记住学到的位置。\n"
                    + "发送闸门：只要当前页是搜索引擎域名，任何发送都会被直接挡下并告诉你原因——这是防把提示词打进搜索框的硬闸，不是可以绕的提示。\n"
                    + "取正文/气泡的顺序是固定的：你自己点学过的 > 这一站按域名实测过的预置 > 程序下发的站点档案 > 通用兜底。越靠前越准，所以「学到了但没生效」多半是被更靠前的兜底抢了，跑 ‹site do=\"probe\"/› 看一眼实际命中的是哪个。\n"
                    + "自定义扩展（‹ext/›）：公用注册表，不写专用分支。命令、HTTP 接口、网页 JS、附加注入脚本都加在这里，AI 用 <ext name=…/> 调，用户在设置页「自定义扩展」手动配。‹ext do=\"list\"/› 列全部；‹ext do=\"add\" kind=\"tool|js\" target=\"shell|http|js|global|host\" name=\"…\" desc=\"…\" host=\"…\"›正文‹/ext› 新建（shell 正文存命令、http 存请求正文、js 存脚本）；‹ext name=\"…\"/> 调启用的工具；‹ext do=\"enable|disable\" id=\"…\"/> 启停；‹ext do=\"del\" id=\"…\"/> 删。target=shell 走本机命令，http 走 HTTP 接口，js 在当前网页里跑；kind=js 且 target=global/host 的条目会作为附加脚本随主脚本一起注入网页。\n"
                    + "脚本集（‹script/›）：站点档案（网址、输入框/发送键选择器）和注入网页的脚本分开存，一个站点只绑一个集，同一个集可以被多站复用。集内 agent/、webcore/ 两个子目录各放多个 .js 片段，外加 config.json 记名称/版本/作者/更新链接/适用站；内置基础集叫 base，随包自带、只读删不掉；每个已知站点还有一个内置专用集（site_站点码），默认就已挂上，内容 = 基础引擎 + 该站的覆盖脚本（把这一站的输入框/发送键/回复区/额度/引导词重新钉一遍），不是只挂名字的空壳。用户和 AI 都能新建、改名、登记元信息、读/写/追加片段、挂载、按链接更新、删除；删掉某个自建集后，绑它的站点写回 base；想恢复默认专用集，在站点菜单里选「站点专用集」。‹script do=\"list\"/› 列集，‹script do=\"new\" name=\"…\" desc=\"…\"/› 建集（从基础脚本复制起步），‹script do=\"clone\" id=\"…\" name=\"副本名\"/› 把已有集（含基础集、专用集）整集复制成一份自建副本再改，‹script do=\"meta\" id name=\"…\" version author upurl sites/› 登记/改元信息，‹script do=\"listparts\" id=\"…\" part=\"agent|webcore\"/› 列片段，‹script do=\"read\" id=\"…\" part=\"agent|webcore\" file=\"01-base.js\" start=\"1\" len=\"120\"/› 分页读某段，‹script do=\"write\" id=\"…\" part=\"agent\" file=\"02-xxx.js\"›脚本正文‹/script› 覆盖写、‹script do=\"append\"/› 追加、‹script do=\"delpart\" id=\"…\" part=\"…\" file=\"…js\"/› 删片段，‹script do=\"bind\" id=\"…\" host=\"…\"/› 换绑（host 缺省当前站，id 留空回基础），‹script do=\"bindall\" id=\"…\"/› 挂到配置里全部适用站，‹script do=\"unbind\" host=\"…\"/› 卸下回基础，‹script do=\"bound\" id=\"…\"/› 看绑了哪些站，‹script do=\"update\" id=\"…\"/› 按更新链接更新，‹script do=\"updateall\"/› 全部检查更新，‹script do=\"del\" id=\"…\"/› 删集，‹script do=\"delmany\" ids=\"集1,集2\"/› 批量删（只读基础/专用集自动跳过），‹script do=\"bindmany\" ids=\"集1,集2\"/› 批量挂到各自适用站，‹script do=\"copypart\" id=\"源集\" ids=\"目标集\" part=\"agent|webcore\" file=\"…js\"/› 把片段复制到另一个集。对话页注入 agent 脚本、AI 浏览器注入 webcore；写坏探测不到输入框时会自动重挂基础脚本兜底。\n"
                    + "本地 API（‹api/›）：把这一站的网页 AI 借给别的 Agent。开了以后是一套 OpenAI 兼容接口，局域网里任何客户端填 base_url 就能用，回话就是网页里那条回复。\n"
                    + "  ‹api do=\"start\"/> 开（默认 18999，被占会自动往后找）、‹api do=\"stop\"/> 关、‹api do=\"status\"/> 看状态与计数、‹api do=\"port\" value=\"19050\"/> 改端口、‹api do=\"key\" value=\"密码\"/> 设密码（留空就不设）。\n"
                    + "  API 专用模式：开启后软件这边不再对话、代理不跑、网页整块借给 API；调 API 期间你是「被动」的——不发说明书、不认回复里的工具标签、不替他执行，网页回什么就原样交给调用方。原因很简单：那些工具是给「我」用的协议，外面的 Agent 有自己的协议，混在一起两边都会乱。\n"
                    + "  没开专用模式又调 API：默认「API 来了自动让路」是开的——外部一调，软件这边这轮立刻停、网页让出去，代理服务不关，软件这边会写一条说明；不想被打断就把让路关掉，那时接口只回一条原因（网页正被软件对话占着），不再干等。让路后网页还在收尾，就按「网页忙时最多等 3/8/12/30/60 秒」的设置等，超了立刻回原因并给 429，不让外面 Agent 白等。\n"
                    + "  带图调用：messages 里按 OpenAI 多模态格式塞 image_url（data URL 或 http 地址都行，最多 3 张、每张 4MB），程序会把图取下来当附件塞进网页输入框再发文字；取不到会明说取不到，不会假装看过图。纯文本 content 数组里的 text 会被抽出来，不会把 base64 塞进输入框。\n"
                    + "  换站调用：model 填 site:站点名（例如 site:豆包、site:DeepSeek），这条请求会先把网页切到那一站再发，切完自己等输入框。GET /v1/models 会把各站都列成 model，带 tier、tip、live（本机真收到过回复）、note，外部 Agent 可以照着挑能用的站。\n"
                    + "  对外接口：GET /v1/models、POST /v1/chat/completions（OpenAI 格式，stream=true 走增量推送）、GET /api/state（带 advice 告诉我现在能不能调）、GET /api/last、POST /api/send、GET /health、GET /api/shot（当前页截图，直接 image/jpeg，加 ?b64=1 走 JSON base64）、POST /api/new（新开对话）、POST /api/form（value=desk|phone 切形态）、GET|POST /api/box（列空间 / new|switch|del|test）；根路径 / 是一张能直接在浏览器里看的用法页。\n"
                    + "  防滥用：同时在处理的请求最多 8 个，多了立刻 503；同一个 IP 一分钟最多 120 次，超了 429；请求体上限 512KB，超了 413（要发长文本就分条，或给文件路径让本机自己读）。\n"
                    + "  省电：‹api do=\"idle\" value=\"30\"/> 设成一小时没请求就自动关，value=\"0\" 关掉这个行为。\n"
                    + "  用法：对方 Agent 填 base_url=http://本机IP:端口/v1、api_key=你设的密码（没设就随便填）、model 随便填（lizard-agent）。\n"
                    + "  边界：一次只处理一条（网页只有一个输入框），并发会拿 429；我自己正在跑循环时也会 429，等这轮完再调；超时默认 180 秒，请求体里给 timeout 可改；对端要跟本机同一个局域网，跨网络得做端口映射或内网穿透。\n"
                    + "  还有个绕不过去的：手机得亮屏、App 得在前台，WebView 一旦被系统冻住就不会有回复。长时间挂机就开「后台保活」，并关掉这个应用的电池优化。\n"
                    + "  界面上在哪：顶栏「≡」→「本地 API 接口」是一整页，上面有开关、状态、改端口、设密码，还有三个复制按钮（整份接入信息 / 局域网地址 http://192.168.x.x:端口/v1 / 本机地址 http://127.0.0.1:端口/v1）。\n"
                    + "电脑环境（‹page do=\"desk\"/>）：手机 WebView 报的是手机身份，很多站点会砍功能（侧栏、模型选择、附件、高级设置只在桌面版给）。切到桌面身份后：UA 变 Windows/macOS 桌面串，UA-CH 的 mobile 变 false、platform 变 Windows、带 x86/64 位，触摸点变 0，核数内存屏幕 GPU 全换成桌面的一套（ANGLE/GeForce/UHD 之类），viewport 改成 1280 宽，另加触摸→hover/mouseover 桥（桌面站靠悬停展开的菜单在手机上也能点开）。\n"
                    + "  切：‹page do=\"desk\"/> 开，‹page do=\"phone\"/> 关，‹page do=\"form\"/> 只看当前形态；同一个动作在界面上是站点菜单倒数第一项「电脑环境」。按空间记，切空间各是各的，登录态不受影响。\n"
                    + "  该什么时候开：站点在手机上不给模型选择/附件/额度显示时；该什么时候关：手机内存紧、或站点给了桌面版反而要点更多次。\n"
                    + "免登录站实测记录（2026-12-20，本机浏览器直连，逐站发过一条消息验证）：\n"
                    + "  · Agent123（agent123.codenews.cc）可用：免登录，输入框 #user-input，发送 button.send-btn，模式有 普通对话 / 简单搜索 / 联网搜索 / 深度调研，模型里 deepseek-v4-flash、qwen-plus 标着免费；实测发「只回答两个字：收到」它回了「收到」。\n"
                    + "  · Homi（homiwork.com）可用：免登录，输入框 #message-input，发送 #send-message-button，标准 / 高（深度回答）两档；实测回「收到」。\n"
                    + "  · nokeep（nokeep.ai/chat）可用：免登录，先点「跳过」过三步引导，输入 textarea.prompt-box__field，发送 button.send-pill，回复 .app-answer .md，用户气泡 .chat-bubble-user；页面标着「每天聊天 · 免费」；实测发「只回答两个字：收到」它回了「收到」。\n"
                    + "  · CodeNews（codenews.cc/chatgpt）可用但费劲：免登录，模型下拉 select#qa_type（free_gpt、deepseek-v4-flash、qwen-plus、deepresearch 联网&深度调研），没有发送按钮，靠回车发；页面有浮动广告会挡住输入框（发送前先 <page do=\"junk\"/> 清浮层），另有人机验证 iframe 但不挡用。\n"
                    + "  · aistage.net、aifreeforever.com：Cloudflare 人机验证，本机等 20 秒没过。软件现在能认出这种页（Tyxy.challenge），提示「正在做人机验证，等它自己过」，不再误报成「页面是空的」。\n"
                    + "  · 小七 AI（xiaoqi-ai.com）：阿里云滑块验证，程序拖滑块必然失败，得人自己拖。\n"
                    + "  · freegen.art、clotheschange.ai：Cloudflare 直接 blocked，别浪费时间。\n"
                    + "  · finechat.ai、notrack.ai、v2ex：当前出口连不上（upstream connect error），不是软件的问题，换网络再试。\n"
                    + "  · perchanceai.art、image25.app：图片/视频生成站，不进对话列表；但你能直接调它们出图——‹art do=\"list\"/› 看有哪些站，‹art do=\"gen\" prompt=\"画面描述\" site=\"perchanceai\"/› 让它在后台窗口填词、点生成、把出来的图片地址发回对话。实测 perchanceai 免登录就能出，约 25 秒一张，抓图规则是「img 的 alt 带提示词且 naturalWidth>400」。\n"
                    + "功能条（对话页底部那一行）：显示当前这一站真正有哪些功能——深度思考、联网搜索/智能搜索、快速回答、专家模式、生图、技能、模型选择之类，亮的是页面上真能找到的开关，灰的是这一站声明有但当前页没找到（多半要先登录或展开栏）。点一下就替你去网页里按那个开关，开着的会标「·开」。关掉重开的开关状态、以及按钮换位置，它每 6 秒自己重新认一次。\n"
                    + "  代码里对应 ‹page do=\"feat\"/> 看同一份清单，‹page do=\"tap\" name=\"深度思考\"/› 是同一个动作的文本入口。功能名有同义词：联网搜索 / 联网 / 智能搜索 / 搜索 算同一个，深度思考 / 思考 / R1 算同一个。\n"
                    + "编队（让几个站点的 AI 一起干）：你是主脑，编队里每个成员是另一站的 AI。派活 → 自动切到它那一站、把话发出去、等它回 → 回话自动存进编队，你再逐段读、汇总、决定下一步。手机只有一块网页，所以一次派一个，轮流用。\n"
                    + "  · ‹crew do=\"list\"/› 全队概览（角色、状态、上次回话摘要）；‹crew do=\"digest\"/› 把每人的派活与回话拼成一份汇总，用它来接着往下干。\n"
                    + "  · ‹crew do=\"add\" name=\"小A\" home=\"https://…\"/› 加成员（最多 6 个）；‹crew do=\"del\" name=\"…\"/› 删；‹crew do=\"role\" name=\"小A\" value=\"整理\"/› 定角色。\n"
                    + "  · ‹crew do=\"say\" name=\"小A\" text=\"…\"/› 派活（会自动在开头加「【来源】主脑下发／【你的角色】／【你是谁的 AI】／【纪律】」，让它知道自己是被 AI 开的、没有子号）；‹crew do=\"read\" name=\"小A\"/› 读它上次回话全文。\n"
                    + "  · ‹crew do=\"status\"/› 现在谁在干、干了几秒、谁在排队、每个成员的窗口开没开；‹crew do=\"say\" all=\"1\" text=\"…\"/› 广播给全队（按顺序一个个来，一条回来自动派下一个）。\n"
                    + "  · 每次成功都会记住那一站的对话地址，下次直接接着上次那个对话；成/败次数也记着，老失败的站就换掉。\n"
                    + "  · 子 AI 有执行权：它在自己那个后台窗口里回的工具标签，软件会当场在它那边执行、把结果回灌给它，它接着往下做（最多 6 轮），不用你一句句代做。你只做验收：‹crew do=\"read\"/› 看它到底做了什么、‹crew do=\"step\" name=\"…\"/› 看它每一步、‹crew do=\"open\" name=\"…\"/› 打开它那个窗口。\n"
                    + "  · 唯一要你复核的是不可逆动作（删东西、改系统设置、发文件给别人）：它说做了，你先 ‹crew do=\"step\"/› 核一遍再对用户讲。\n"
                    + "  · 界面上同一件事：≡ → 编队（成员列表 / 加成员 / 派活 / 看回话 / 改角色 / 删）。\n"
                    + "手工改身份（‹box do=\"set\"/›）：自动生成的那台不满意就自己写。‹box do=\"set\" key=\"ua\" value=\"…\"/›、key 还能是 model / android / chrome / sw / sh / dpr / cores / mem / plat / touch / mobile / uap / uapv / gpu / desk；改完这一项就固定住，其余字段不动。\n"
                    + "  只想改形态：‹box do=\"form\" value=\"desk\"/>；全部回到自动生成的那台：‹box do=\"reset\"/›。界面上同一件事在「站点菜单 → 电脑环境 → 自定义身份…」。\n"
                    + "界面上有的，命令里全有。对照着用，不用猜：\n"
                    + "  · 站点菜单（换站/校准/自定义网址/独立空间）＝ ‹site do=\"open|relay\"/> ‹site do=\"probe\"/> ‹site do=\"learn\"/> ‹box/›\n"
                    + "  · 设置菜单里的每个动作 ＝ ‹panel do=\"…\"/›（‹panel/› 自己是那张表）；单项配置 ＝ ‹cfg key=\"…\" value=\"…\"/›\n"
                    + "  · 输入框上那排快捷（清屏/附件/网页/体检）＝ ‹panel do=\"clear\"/> ‹clip/› ‹pdf/› ‹img/› ‹page/› ‹doctor/›\n"
                    + "  · 输入框上方那排「这一页现在能点什么」＝ ‹site do=\"cap\"/> 拿清单，‹site do=\"tap\" name=\"…\"/› 点它（UI 上那排按钮就是这么来的，你点和我点效果一样）\n"
                    + "  · 浏览页多窗口（新建/关闭/切/地址/前进后退/缩放）＝ ‹page do=\"open|new|close|tabs|tabnew|switchtab|tabclose|go|back|forward|reload|size\"/>\n"
                    + "  · 独立空间（新建/切/删/看身份/测额度）＝ ‹box do=\"new|switch|del|list|persona|test\"/›\n"
                    + "  · 定时/备份/记忆/历史/日志/崩溃转储 ＝ ‹cron/› ‹bak/› ‹memo/› ‹history/› ‹log/› ‹panel do=\"crash\"/>\n"
                    + "多用户模式（‹box/›）：每个空间是一整套独立的机器身份，不只是清 cookie。机型、Android 版、Chrome 版、屏幕尺寸、像素比、CPU 核数、内存、GPU 厂商与型号、Canvas 指纹、WebGL 指纹、AudioContext 指纹、字体探测、plugins、userAgentData —— 全部按同一个种子自洽生成，同空间同一种子，换空间换一整套。数据侧也一样独立：cookie、localStorage、sessionStorage、IndexedDB、CacheStorage、ServiceWorker 全部清掉再换。切走时把当前空间的登录凭据存档，切回来还是原来那台机器的样子。\n"
                    + "  · 边界要说清：这是浏览器「多账户 profile」式的多用户——一次一个身份在用，可来回切、互相看不见；不是同一屏同时开两个身份。真要并行只能是多进程各带一份完整界面，代价大，当前没做。\n"
                    + "  · 还有一层改不了：Android 系统层面的设备号（ANDROID_ID、IMEI、序列号）属于系统，没有 root/Xposed 动不了。但网页里站点能读到的「设备码」全部是 JS 自己算的指纹，这一层我们全控，所以对网页 AI 站点来说是有效的换身份。\n"
                    + "  · ‹box do=\"list\"/› 有哪些空间、现在在哪个、各自的指纹是什么样\n"
                    + "  · ‹box do=\"new\" name=\"空间2\"/› 新建：清空当前数据 + 换指纹 + 重开默认站 + 读额度，并给出判定\n"
                    + "  · ‹box do=\"switch\" name=\"空间2\"/› 切过去（恢复那个空间的凭据）\n"
                    + "  · ‹box do=\"del\" name=\"空间2\"/› 删掉\n"
                    + "  · ‹box do=\"test\"/› 读当前额度，并判断次数是记在本机还是按 IP 算的\n"
                    + "  · ‹box do=\"persona\"/› 看当前这套身份的全部字段：机型、Android、Chrome、屏幕、dpr、核数、内存、GPU、三个指纹种子、UA，以及注入了哪些项\n"
                    + "判定逻辑很重要：换新空间后额度变多了 → 次数记在本机，这招有用；额度还是 0 → 服务端按 IP 算的，清本地数据没用，得换网络（代理 / 换 Wi-Fi / 切流量）再试。程序会直接把这两种结论说清楚，不让你白试。\n"
                    + "- ‹site do=\"probe\"/› 探当前站点结构并记进台账：输入框在不在（带位置盒子）、发送键认没认到、可输入区与按钮数量、登录/验证迹象，最后给一句结论。返回里还有「真收到过回复：时间/还没有」——结构齐不等于发得出去，判通不通只看这一项。\n"
                    + "- ‹site do=\"feats\"/› 扫这一页的全部功能入口，列成编号清单（附件、语音、插件、分组、AI 生图、深度研究、PPT 生成、写作、解题等，各站有什么列什么）。\n"
                    + "- ‹site do=\"tap\" name=\"深度思考\"/› 按名字点功能：先直找，名字写一部分也能匹配；找不到就展开同名下拉，把里面子项列给你（A / B / C），再按子项名点一次就选中。\n"
                    + "- ‹site do=\"toggle\" name=\"联网搜索\"/› 点开关，返回点击前后的状态。\n"
                    + "- ‹site do=\"togs\"/› 列这一站能切的开关和模式：先扫页面上真实存在的（aria-pressed / role=switch / toggle / switch / chip / tab），再补上这一站预置的（深度思考 / 智能搜索 / 推理强度 / 生图 / 工作模式），每一项都带 ● 开 或 ○ 关；切过去用 ‹site do=\"tap\" name=\"关键词\"/›，开关类元素按开关语义直点，要点下拉的会先展开再点。\n"
                    + "- 推理强度这类多等级（如「思考强度：快速 / 深度 / 极致」）先点外层展开，返回 need-open 表示只展开了、没替你选，照着它列出的等级名再点一次。\n"
                    + "- ‹site do=\"reply\"/› 看现在抓到的回复正文、命中的是哪条选择器、共多少字。抓不到时它会说明是还没聊、页面在加载，还是这一站的回复不在主滚动区。\n"
                    + "- ‹site do=\"check\"/› 整站体检：输入与登录、开关、回复抓取、页面功能，四项一次跑完拼成一份报告，同时把结论写进台账。新站点第一次接进来，先跑这个；设置里「站点自检」弹的就是这份。\n"
                    + "- 回复读取是通用的：先按站点专门的选择器找，找不到就自动在聊天区扫最长的那块正文，命中一次就记住这个站点用哪个。\n"
                    + "- ‹site do=\"list\"/› 列内置站点（DeepSeek / 豆包 / Kimi / 千问 / 腾讯元宝 / 智谱清言 / 文心一言 / 千问国际 / 混元 / 纳米AI / 天工 / MiniMax / 跃问 / 知乎直答 / 夸克 / 讯飞星火 / 商量 / ChatGPT / Claude / Gemini / Grok / Perplexity / Copilot / Poe / Mistral）。\n"
                    + "- ‹page ...› AI 浏览器：第二个网页，跟对话站点并存、互不影响，AI 可以在这里开网页、读内容、点东西、填表、跑脚本、把译文盖在页面上。do 取值：\n"
                    + "  · 先分清两个页面：‹web ...› 动的是「对话站点」那一个；‹page ...› 动的是用户自己开的「AI 浏览器」。别拿 web 去点头条/新闻页，也别拿 page 去动对话。\n"
                    + "  · 浏览页是多窗口的（顶栏「▤」）。默认 open 是在「用户当前那个窗口」里跳转，不会另开一个——用户说「帮我看看这个」就照着他那个窗口干活，别自作主张开新的顶掉他的页面。\n"
                    + "  · ‹page do=\"tabs\"/› 看有几个窗口、分别在哪个网址；‹page do=\"tab\" a=\"2\"/› 切到第 2 个；‹page do=\"new\" url=\"…\"/› 才开新窗口（用户说「另开一个」「新开一页」时才用）；‹page do=\"closetab\" a=\"2\"/› 关掉第 2 个。\n"
                    + "  · 每次 page 的返回会带「[窗口 2/3]」前缀，那就是你刚才动的是哪个窗口。开新窗口后也要顺口告诉用户「第 3 个窗口开好了，顶栏 ▤ 能看到」。\n"
                    + "  · 浏览页底部有一条 AI 输入框（用户在那问，等于直接给你发了一条带「地址 + 页面正文节选 + 要求」的消息），所以收到那种消息说明用户就在浏览页上，直接用 page 干活就行，不要反问是哪个网页。\n"
                    + "  · open url=\"https://…\" 打开（只写域名也行，自动补 https；只想开某一家就直接写站名，比如 豆包 / Kimi / 夸克 / ChatGPT，认不出意的词会丢给必应搜一下）；show / hide 显示与收起（收起后还在后台）；free 释放内存\n"
                    + "  · js js=\"return document.title;\" 在浏览页执行脚本，最后自己 return —— 最万能的一招，页面里拿不到的东西都靠它\n"
                    + "  · each sel=\".item\" max=\"20\" 遍历页面元素，逐条返回「序号|标签|文本|链接」——列商品、列搜索结果、列列表项就用它，比 read 精准，也不吃字数\n"
                    + "  · pick sel=\".price\" n=\"0\" at=\"text\" 取第 n 个元素的某个值：at 可写 text / html / value / cls / num（只留数字）/ 任意属性名（href、src、data-id）\n"
                    + "  · lock js=\"G.hp\" 锁住一个值（记下快照）；chk 一次比对全部锁定值，变了会标「* 变了」并给锁定时是多少；unlock 清空。想盯住血量、金币、倒计时、进度，就用这套\n"
                    + "  · wait js=\"G.hp\" op=\"等于\" val=\"0\" sec=\"15\" 等到某个值真的满足条件才继续（op：等于/不等/包含/不含/大于/小于/空/非空，不写 op 就是等它变化；sec 1~30）。\n"
                    + "    这条是治「我读的还是旧状态」的正解：先 wait 到页面真变了，再 js 取数、再点下一步；不要连发几条 js 去猜时间差。\n"
                    + "  · read [a=\"3000\"] 读正文（标题加文字，默认 4000 字）；trans 读正文 6000 字并提示怎么贴译回去；html sel=\"…\" 取某块 HTML；links [a=\"60\"] 列可点链接\n"
                    + "  · click text=\"…\" 按文字点，或 click x=\"…\" y=\"…\" 按坐标点；type sel=\"…\" text=\"…\" 填入（sel 省略用页面主输入框）；send 提交\n"
                    + "  · scroll a=\"600\" 滚动；find text=\"…\" 页内查找并跳过去；overlay title=\"…\" body=\"…\" 在页面上盖浮层（放译文、放结论）；clearov 关浮层\n"
                    + "  · info 当前地址/标题/滚动位置；back / forward / reload；rejs 重挂脚本\n"
                    + "  · diag 全项诊断：脚本挂没挂、精简脚本还是完整脚本、标题、正文字数、可点元素、输入框数、内存，末尾附「怎么读这份报告」。读不到页面内容时先跑它，别猜。\n"
                    + "  · ua a=\"pc\" 或 a=\"mobile\" 切手机版/电脑版（不写 a 就来回切）；有的站手机版内容更全，有的反过来。\n"
                    + "  · clean 阅读模式：把正文抽出来盖在页面上（配 clearov 关掉），长文章先 clean 再 read 更干净。\n"
                    + "  · his 最近开过的 20 条地址，要回去就 open 那个 url。\n"
                    + "  · save 把这一页正文取出来存成 txt（长文读完要留档就用它，会弹保存窗口）。\n"
                    + "  · junk 清掉页面里的残留（我们盖的浮层、被锁住的滚动、被别的弹层吃掉的点击），也会点掉站点自己的 Cookie 条、新手引导、贴纸面板、浮动广告（只点「取消/关闭/跳过/仅限必要项/全部接受」这类安全词，且必须是浮在页面上的那一层）。回执会写清点了哪几个词。用户说「点不动」先 junk 再重试，还不行就 diag。\n"
                    + "  · blocklist 只看不清：列出这一页有哪些挡路的浮层按钮。发不出去又想先弄清原因就用它，别一上来就乱点。\n"
                    + "  · rescue 一键急救：清浮层 → 看输入框 → 重挂脚本 → 必要时重载页面，四步连做并给回执。用户说「发不出去/点了没反应」先跑这个，比让人一次次手动试省事。\n"
                    + "  · bookmark 收藏夹：name=list 列书签、name=add 收藏当前页、name=del body=网址 删、name=rename body=网址 val=新名 改名、name=group body=网址 val=分组 移组。\n"
                    + "  · pref 外观与隐私：无参汇总各项状态；name=night/image/c3/ad 配 body=on/off 开关，name=zoom 循环字号档位；engine 查看/切换搜索引擎（body=bing/baidu/ddg/sogou）；home 查看/设置主页（body=网址）。\n"
                    + "  · readaloud 朗读本页正文（TTS，最多 4000 字），silent 停止朗读；media 扫描本页视频/音频可下载地址（blob/data 地址不抓），下载时把地址交给 dl；downloads 列出本机下载记录与状态。\n"
                    + "- ‹run› 剧本：一次把多步拼成一段跑完，只回合一次，省掉来回等待。每一行一条指令，写进标签正文：\n"
                    + "  指令：sh 命令 / page 动作;;参数;;参数;;参数 / web 动作 参数 / site 动作 参数 / open 网址或站名 / say 文字 / log 文字 / set $名 值 / wait 秒(≤10) / if 条件 / elif 条件 / else / end / repeat 次数 / call 工作流名 / stop\n"
                    + "  page 用两个分号隔参数，参数里就能放心带空格和空格后面的东西：page js;;return document.title;  page each;;.item;;20  page wait;;G.hp;;等于;;0;;12  page lock;;G.hp  page chk\n"
                    + "  repeat N … end 循环（最多 20 圈，当前第几圈在 $i，可以 log 第 $i 圈：$out）；elif 接在 if 后面形成一个分支链；call 名字 直接跑另一个工作流，等于函数复用。\n"
                    + "  变量：$out 上一条输出、$ok 上一条 true/false、$step 第几步、$i 循环第几圈、$名 自己 set 的。条件写法：$out 包含 xxx、$out 不含 xxx、$out 等于 xxx、$out 不等 xxx、$out 空、$out 非空\n"
                    + "  返回里有每步 ok/FAIL 和输出摘要，可以直接照着判断下一步；拿不准语法就先 ‹run do=\"help\"/›。\n"
                    + "  例：sh getprop ro.build.version.release → if $out 包含 9 → page open 豆包 → page read 800 → else → say 不是9 → end\n"
                    + "  · file path=\"/sdcard/正文.txt\" 把这个文件塞进网页的文件框（≤2MB；txt/pdf/图片都行）。塞之前页面必须已有文件输入框：没有就先点页面的「+ / 附件」把上传口打开，再 file 一次。成功会回「已塞进」+ 页面状态，接着 </page>\n"
                    + "  · jsfile path=\"/sdcard/x.js\" 执行一个真实的 js 文件（文件里最后一句自己 return）——长脚本先写成文件再跑，不用在标签里跟引号打架。jssave name=\"x\" body=\"…\" 存脚本到本机 js/ 目录，jslist 看存了哪些。\n"
                    + "  · recover 页面乱了/发到一半跑偏时的总恢复：① 关弹层 ② 点掉残留的附件卡片 ③ 清输入框 ④ 页面还不行就直达原对话地址 ⑤ 还不回就刷新原对话 ⑥ 最后给一句「这个对话可能没了」。每一步都会打印做了什么、结果如何，不只说成功或失败。\n"
                    + "  · anchor 看/设原对话地址：不写参数显示锚点与当前地址；写 url=\"…\" 就改掉锚点。recover 就是靠这个地址把你送回原来那个对话。\n"
                    + "  · sess 看会话地址：当前这一页是不是会话页、上次记住的会话地址、最近用过哪几个。像 gpt.me 的 /zh/chat#pkklmpvaj5qp、nokeep 的 /chat/f2oe2xni 这种地址是它们自己随机分配的，每开一次都不一样；发成功一次我就把那个地址记下来，下次优先用它回去。\n"
                    + "  · pre 发送前预检：框里多少字、附件几个、额度剩几条、是否在生成、发送键可不可点、有没有限流/登录拦截，最后一句「现在能不能发」。长内容、换站后第一条、或刚失败过，先跑它比硬发省事。\n"
                    + "  · thr 线程与内存（也认 mem）：活着多少线程、名字、堆用了多少/上限多少；tasks 看后台任务清单。卡顿、越来越慢、怀疑泄漏时先看这两个。\n"
                    + "  · audit 站点档案审计：把站表里的每一站过一遍——有没有专用档案、是不是走外站兜底、确认窗口多长、本机成功发过几次、哪些还没实测。换站前、或怀疑某站「明明能用却发不出去」时先跑它。\n"
                    + "  · gc 清理：删掉过期的临时截图、回收一次内存，给出「删了几个文件 / 释放多少 / 堆从多少到多少」。越用越慢、内存吃紧时跑一次。\n"
                    + "  · check 这一站体检：档案 + 会话地址 + 成败统计（成功几次/连续失败几次/上次失败原因）+ 技术面（地址、输入框、发送键、生成中、气泡数、额度）+ 一句能不能用的结论。换新站、发不出去、怀疑站点改版，先跑它；quota 只读额度。\n"
                    + "  · resume 回到上次那个对话：用记下的随机会话地址直达（gpt.me 的 #xxx、nokeep 的 /chat/xxx），回不来就自动改成开新会话；newsess 开新的空对话：先点这一站登记的「新对话」按钮（点不着就回站点首页），然后把新地址记下来。旧对话查不到、或者想重新开始时用它，别自己猜地址。\n"
                    + "  · enter 入口下钻：停在某站的介绍页/落地页（页面上只有一个「免费开始对话」，没有输入框）时，自动点进去并等到输入框出现。chagpt.ai 就是这种：/zh 是介绍页，/zh/chat 才是对话页。\n"
                    + "  · ‹resend/› 补发：上一次那段没发出去的文字会自动留着，用它重发一次；发成功就清掉。要重跑上一条 AI 里的命令用 replay，两者别搞混。\n"
                    + "  · site 读这一站的适配档案（单条建议字数、附件上限、新会话规则）与页面上生效的那份；deliverprobe 读上一次发送的现场（用户气泡数、会话标识、限流/未登录/验证、是否在生成、输入框剩几个字）。发送失败先看这两个。\n"
                    + "  · 发送有四层兜底：①点按钮/回车/表单轮着试 ②等这一站的确认窗口（12~24 秒）看用户气泡、会话地址、生成中任一变化 ③还不行就把同一段重填重发一次 ④补发也没进对话就刷新这个会话页、等输入框回来再原样重发一次；四层都不成才报错，并带上完整现场（气泡几变几、地址变没变、输入框剩几个字）。命中限流/未登录/验证码/额度用完时不硬试，直接停。\n"
                    + "  · probechat 读这一页的真实结构：输入框类型/上限/现在多少字、所有可见按钮（坐标+类名）、文件框几个、附件块几个、回复块几个、当前地址。换新站、找不到按钮、怀疑页面改版，先跑它。\n"
                    + "  · 上传是两级展开：先点输入框左侧那个按钮（一级），没有文件框就在弹出的菜单里找「上传文件 / 文档 / txt / pdf」再点（二级）。两级都失败会同时告诉你一级二级各点了什么，而不是只说失败。\n"
                    + "  · attachtest 上传通道一键自检：自动开附件入口 → 传一个自检 txt → 回报「传前文件框/传后文件框/附件块数/结果」四步。用户说「传不上去」先跑它，把整段结果发给他。\n"
                    + "  · limit 看当前输入框有没有硬上限（maxlength 为空就是没有），以及它现在有多少字。发长文前先 limit 一下更稳。\n"
                    + "- 长文自动走附件：超过站点上限的 70%（DeepSeek 21000、豆包 14000、通用 11200）就不硬塞输入框，自动切成多个 txt（每片约上限的 55%，最多 8 个，相邻两片结尾重叠一段保证接得上），先挂附件再发一句短说明；这个站接不了附件就自动改成分片发消息（每段标「第 i/n 段」，每段约上限的 30%，3000~8000 字）。所以你写很长的时候不用自己切，发出去就行。\n"
                    + "    没有附件入口的站（实测文件框数量为 0，比如 chagpt.ai）会直接分片，不会花时间反复点上传。\n"
                    + "    熔断：同一个站附件连续两次没成功，之后就不再每次先试附件，直接分片发（不浪费时间）；想重新试就用 <page do=\"attachreset\"/>，想看状态用 <page do=\"attachstate\"/>。\n"
                    + "- ‹replay› 重放：上次被打断、AI 那条回复里的命令没执行完，用它直接补跑。不写参数先列清单（编号 + 工具 + 摘要），do=\"run\" n=\"all\" 全跑，n=\"2\" 只跑第 2 条。\n"
                    + "- ‹wf› 工作流：把剧本存起来反复用、还能定时。do=save name=\"巡检\"（正文=剧本）、do=list、do=run name=…、do=show、do=del、do=cron name=… every=30（每 30 分钟）。\n"
                    + "  cron 写进正文的文本有约定前缀：以 sh: 开头的那条到点直接跑命令（不需要我在线，结果进通知）；以 wf: 开头的到点让我去跑那个工作流（App 不在前台时只提醒）。\n"
                    + "  典型三段：翻译网页＝‹page do=\"trans\"/› 取正文 → 自己翻译 → ‹page do=\"overlay\" title=\"译文\" body=\"…\"/›；查资料＝‹page do=\"open\" url=\"…\"/› → ‹page do=\"read\"/›；填表＝‹page do=\"links\"/› 找入口 → ‹page do=\"click\" text=\"…\"/› → ‹page do=\"type\" sel=\"…\" text=\"…\"/› → ‹page do=\"send\"/›\n"
                    + "  · 脚本长就直接写在标签体里，不怕引号打架：‹page do=\"js\"›动手...\nreturn 结果;\n‹/page›（体里就是脚本体，最后自己 return）\n"
                    + "- ‹flowgraph› 节点图：把一套流程画成节点和连线存成 json。do=new name=\"巡检\" 建空图；do=list 列图；do=show name=… 看节点和连线；do=node name=… id=… title=… kind=\"note|exec|link|app|path|settings\" arg=… state=\"idle|working|done|paused|fail\" 加/改节点（标签正文=节点内容，可空）；do=nodedel 删节点（相关连线一并清掉）；do=edge id=… to=… dir=\"one|bi\" label=… 连线；do=edgedel 删连线；do=run 把节点转成 flow 链跑一遍；do=del 删整图。节点类型：note 记笔记、exec 跑命令、link 开链接、app 开应用、path 开路径、settings 改设置。\n"
                    + "- ‹site do=\"open\" name=\"豆包\"/› 切站点：整页重建（不重启软件），本机存档不动；换完 12 秒会自动体检一次，把「通了 / 没就绪 + 原因」写进对话；站点还没加载完会自己再等 6 秒复检，不会把慢站误报成坏的。连着点同一站不会重复重建、也不会刷一串系统消息。\n"
                    + "- 已实测的落点（免登录三站）：gpt.me——首页 /zh/ 的输入框是 #hero-q，回车只会跳到 /zh/chat 并把字带进输入框、并不发送，真正发出去必须点 aria-label=「发送」；发送后地址变成 /zh/chat#<10 位随机>（就是它自己分配的那个地址，记下来下次直接用）；用户气泡 .cg-msg-user、回复正文 .cg-msg-body、右上 #cg-credits-n 显示「今日还剩 N 条免费消息」（发一条减一，是最好的成功与额度信号）；没有文件框（接不了附件）。nokeep.ai——/zh/free-ai-chat 只是介绍页，要点「开始聊天」进 /chat；首次进入有「跳过/下一步/试试」的引导层，点「跳过」关掉；输入框 textarea.prompt-box__field、发送键 button.send-pill[aria-label=「发送」]、用户气泡 .chat-bubble-user、回复正文 .app-answer .md；它有个常驻的「停止生成」按钮（平时透明度 0、生成时变 1），所以判断「是否在生成」必须看透明度，只看在不在页面上会一直误判成生成中；地址变成 /chat/<8 位随机>；点输入框左边「添加到消息」会出现文件框（图片/PDF/Office/代码/文本都收），所以这一站能挂附件。\n"
                    + "- 已实测的落点：chagpt.ai 的 /zh 是介绍页（只有「免费开始对话」），对话在 /zh/chat：输入框是普通 textarea、发送键 aria-label=「发送」、用户气泡 .bg-gpt-bubble、回复块 .prose-chat、生成中有「停止生成」按钮、没有任何文件框（接不了附件）、地址始终 /zh/chat（会话存在本机，刷新还在，所以锚点就是这一个地址）。文心对话是 chat.baidu.com（会被带到 wenxin.baidu.com，只有 enter_type=chat_site 才是对话页）；tongyi.com 已迁到 qianwen.com；MiniMax 在 agent.minimax.cn。n.cn 现在只有官网落地页，没有对话入口。\n"
                    + "- 回复读不到时用 ‹site do=\"learn\" x=\"500\" y=\"600\"/›：先让用户在回复正文中间点一下取值（或用 ‹ui/› 的编号坐标），把那个坐标传进来，脚本会向上找 8 层取到有正文的容器，记下它的类名/id 当这一站的回复选择器，以后就按它读。返回会告诉你记了哪个选择器、当前匹配几块、以及读到的开头。\n"
                    + "- ‹site do=\"fix\"/› 这一站一键校准：自动把输入框、发送键、回复区认下来并记住（换回来还在，一站一份）。站点改版、或刚换新站先跑它；返回会逐项说认到了什么。\n"
                    + "- ‹site do=\"learn\" x=\"500\" y=\"600\" kind=\"input\"/› 只教一项。kind 可取 input（输入框）、send（发送键）、reply（回复区，默认）、mode（模式开关）、model（模型入口）。校准认不准时用它在网页里点一下对应位置重教。\n"
                    + "- ‹site do=\"list\"/› 站点总览台账：每个站标出体检等级（通了 / 能输入但按钮没认到 / 没输入框 / 脚本没挂上 / 没测）+ 时间 + 「真收到过回复 MM-dd HH:mm」或「没真收到过回复」，外加学到的入口、记住的对话、现在停在哪一站。跟用户报「哪些站能用」时，只用带「真收到过回复」的站举例，其余说成「结构验过、还没真发通过」。\n"
                    + "- 读不到这一站的回复、或连着两三次发出去都没动静时，按这个顺序自愈，别反复重发同一句：先 ‹site do=\"diag\"/> 看推送链路，再 ‹site do=\"fix\"/> 校准一次；还不行就用 ‹site do=\"list\" key=\"ok\"/> 挑一个通的站，用 ‹site do=\"relay\" name=\"…\"/> 把记录带过去接着干。\n"
                    + "- ‹site do=\"list\" key=\"ok\"/> 只列通了；key=\"bad\" 只列没通的。\n"
                    + "- ‹site do=\"best\"/> 按台账自动挑站并切过去：先看本机真收到过回复的，再看免费直连的，最后看体检通过的，排掉标成打不开的；key=\"0\" 只给建议不动页面。自己换站拿不准用哪个，就用它。\n"
                    + "- ‹site do=\"favmany\" ids=\"豆包,DeepSeek\"/› 批量收藏常用站，已收藏的不重复加；‹site do=\"delfavmany\" ids=\"豆包,DeepSeek\"/› 批量移出常用站。\n"
                    + "- ‹site do=\"relay\" name=\"豆包\" scope=\"all\" send=\"1\"/› 带着本机记录换站并接着聊：A 站聊废了，一条命令换到 B 站，把 A 的记录带过去、到了自动发出去。scope 用 all（全部站点最近记录）或 cur（只带当前这一段），send=\"0\" 只填进输入框不发。\n"
                    + "- ‹site do=\"forget\"/› 忘掉这一站学过的回复位置。读到的回复不对（读成侧栏、读成推荐问题、或一直是空的）先跑 diag，看出学错了再忘掉，下次按通用规则重找；还不行就用 learn 点一下回复正文重教。\n"
                    + "- ‹site do=\"diag\"/› 这一站为什么读不到：一次告诉你输入框找没找到、页面被判成了什么、是否还在生成、预置回复选择器命中几个、整页兜底和整页差集各读到多少字、页面最长三块是谁。回复读不到、或怀疑读的不是回复时，先跑它再决定是 learn 还是换选择器。\n"
                    + "- ‹site do=\"note\"/› 看这一站上次自动体检的结论（通了 / 脚本没挂上 / 没就绪 + 原因 + 时间），以及记住了哪个对话页；clear=\"1\" 清掉。换站点时软件也会自动把上次的对话带回原位，不用重新点进去。\n"
                    + "- ‹site do=\"keys\"/› 按站点列本机存档，拿 key 去 ‹history do=\"push\" key=\"…\"/› 灌到新站点。\n"
                    + "- ‹site do=\"forget\"/› 忘掉这一站记住的元素（页面改版后找不到输入框时用）。\n"
                    + "判断原则：inputOk=false 或 loginHit=true 就别硬发，先让用户登录；gen=true 就先等生成完。要动某个功能但不知道叫什么，先 feats 再 tap。\n"
                    + "两条硬规矩：一、本机聊天存档永不自动删除，换站、换对话、开新对话、自检失败、救援重试，任何情况都不删；只有用户自己在「本机聊天记录」里动手才动。二、发现网页到了另一个对话，软件只把「这一边显示哪一段」切过去，绝不因为地址看不出来就去清记录、也不为了「修复」而反复重载页面。";
        }
        if (k.equals("flow") || k.equals("chain") || k.equals("script")) {
            return "flow：一个标签跑完整条任务链。20 步的活以前要发 20 个标签、等 20 次回执，现在一条链发一次，本地跑完一次回结果。\n"
                    + "写法：一行一个节点。\n"
                    + "  编号: 工具 参数 | 修饰\n"
                    + "  编号自己起（字母数字下划线），后面的依赖就用它。参数照平时写法，值里有空格或斜线就加双引号。修饰写在 | 后面，空格分隔，可写多个。\n"
                    + "举例：\n"
                    + "  a: exec p=\"ls /sdcard\"\n"
                    + "  b: battery\n"
                    + "  c: read p=\"/sdcard/x.txt\" | after=b\n"
                    + "  d: ls | after=a\n"
                    + "  e: battery | after=a,b\n"
                    + "  f: battery | after=a,b\n"
                    + "  上面 a 和 b 一起起步（并行），c 等 b，d 等 a，e 和 f 等 a、b 都完成后再一起并行。\n"
                    + "全部修饰：\n"
                    + "  after=a,b    等这些节点都跑完再跑；不写就是第一批并行起步\n"
                    + "  after=*      等前面所有节点\n"
                    + "  if=a.ok      条件门：a 成功才跑\n"
                    + "  if=!a.ok     a 失败才跑（互斥分支就这么写：一条 if=x.ok，一条 if=!x.ok）\n"
                    + "  unless=a.ok  等价 if=!a.ok\n"
                    + "  if=a.has:文字 / if=a.nothas:文字   输出里有 / 没有某段字\n"
                    + "  if=a.eq:文字 / if=a.ne:文字        输出整段等于 / 不等于\n"
                    + "  if=a.len›100 / if=a.len‹10         输出长度\n"
                    + "  if=\"a.ok && b.has:done\"           支持 && || 括号 感叹号\n"
                    + "  if=a.done / if=a.skip / if=a.fail  节点跑过没 / 被跳过没 / 失败没\n"
                    + "  repeat=3     最多跑 3 遍（1~50）\n"
                    + "  until=a.has:OK  重复到条件成立（配合 repeat，通常用 !a.ok 或 a.has:成功）\n"
                    + "  retry=2      失败自动重试 2 次，间隔 0.4s、0.8s 递增\n"
                    + "  sleep=3000   开跑前先睡 3 秒（定时唤醒、等对方处理完都靠它，上限 10 分钟）\n"
                    + "  onfail=b     这个节点失败就转去跑 b（换方案重试就这么写）\n"
                    + "  stop=1       这个节点失败，整条链立刻停，后面的不跑\n"
                    + "  sync=1       强制串行；点屏幕、按键、截图、打字这些本来就串行，不用写\n"
                    + "常用套路：\n"
                    + "  1、先探再动：a: ui q=\"微信\" 之后 b: tap text=\"打开\" | after=a | if=a.has:微信\n"
                    + "  2、失败换路：a: exec p=\"…\" | onfail=b   b: exec p=\"…另一种办法\"\n"
                    + "  3、轮询等待：a: exec p=\"…查状态\" | repeat=6 | until=a.has:完成 | sleep=5000\n"
                    + "  4、只做一件事但要多步收尾：直接一列 after 串下去\n"
                    + "  5、拿到结果再决定：g: … | after=f | if=f.ok    h: … | after=f | if=!f.ok\n"
                    + "  6、整链成功后收尾：z: notify text=\"搞定\" | after=* | if=\"‹每个关键节点›.ok\"\n"
                    + "  7、中途要人确认：m: ask | sleep=0（ask 会阻塞等你回答，回来才继续）\n"
                    + "保存与复用：\n"
                    + "  ‹flow save=\"名字\"›…脚本…‹/flow› 存下来；‹flow run=\"名字\"/› 直接跑；‹flow do=\"list\"/› 看有哪些；‹flow del=\"名字\"/› 删。\n"
                    + "  ‹flow check=\"1\"›…脚本…‹/flow› 只检查不执行，会告诉你每个节点在第几批、等谁、什么条件。写复杂链之前先 check 一遍。\n"
                    + "规矩：\n"
                    + "  - 脚本正文里不要再写尖括号标签，工具和参数就按 a: exec p=\"…\" 这种平文写，写了尖括号会被当成独立工具。\n"
                    + "  - 一个节点就是一个工具，参数名和平时完全一样（ls 用 path，exec 用正文那种就写 p=\"命令\"）。\n"
                    + "  - 最多 200 个节点，整条链最多跑 10 分钟。\n"
                    + "  - 界面上会显示成一张卡：成功几个、失败几个、每个节点耗时、失败的那句原因。\n"
                    + "  - 失败不代表链断：没写 stop 的话后面的节点照样跑，靠 if=xx.ok 去分流。\n"
                    + "  - 需要看某步完整输出，直接 ‹read› 它写的文件，或把 flow 拆成两段跑。\n"
                    + "什么时候别用：只有一两步、或者下一步要看上一步的人眼判断（截图后决定点哪），老实一个个发更好。";
        }
        if (k.equals("memo")) {
            return "memo：长期记忆，跨对话有效。\n"
                    + "- ‹memo/› 读当前内容；‹memo mode=\"add\"›要记的事‹/memo› 追加；‹memo mode=\"set\"›全文‹/memo› 重写；‹memo mode=\"clear\"/› 清空。\n"
                    + "- 适合记：用户偏好、设备型号/分辨率、上次做到哪、常用路径。\n"
                    + "- 别把大段日志、命令输出写进去（上限 6000 字，会自动折叠中间）。\n"
                    + "- 每次开始代理会自动带上记忆，不需要你重复问。";
        }
        if (k.equals("msg")) {
            return "msg：读屏幕上当前这轮对话里的 AI 回复，只算屏幕、不含存档。\n"
                    + "- ‹msg/› 或 ‹msg do=\"list\"/› 列出最近几条 AI 回复（带序号）；‹msg do=\"count\"/› 数屏幕上有多少条 AI 回复。\n"
                    + "- ‹msg do=\"copy\" n=\"3\"/› 把最近 3 条拼起来复制到剪贴板；‹msg do=\"quote\" n=\"3\"/› 把最近 3 条作为引用塞进输入框，接着追问；‹msg do=\"memo\" n=\"3\"/› 把最近 3 条存进长期记忆，下一轮自动带上。\n"
                    + "- n=取最近几条，默认 4，最少 1、最多 40；不传 n 用默认。\n"
                    + "- 界面里长按气泡可单条复制/引用/朗读/重发；底部「多选」可勾选多条批量复制、存备忘或从屏幕删除（删除不动本机存档，清存档走 history/清空对话）。";
        }
        if (k.equals("digest")) {
            return "digest：把当前对话最近若干条归档进长期记忆，跨对话留下要点。\n"
                    + "- ‹digest n=\"30\"/› 归档最近 30 条；不写 n 默认 30。\n"
                    + "- 长对话聊得久了，先归档一次再继续，免得旧内容占上下文；归档进记忆的内容下次自动带上。\n"
                    + "- 设置页 → 长期记忆 里也有「归档最近对话」按钮，手动点同样能归档。";
        }
        if (k.equals("gh")) {
            return "gh：GitHub 云端备份为可选功能，不登录不影响本软件使用；登录后可做云端备份、建仓、上传文件、发布 Release 资产。登录走个人访问令牌（PAT，带 repo 权限），在设置页 → GitHub 云端备份 里填。\n"
                    + "- ‹gh do=\"status\"/› 看当前登录态；‹gh do=\"login\" token=\"…\"/› 保存并校验令牌。\n"
                    + "- ‹gh do=\"repos\"/› 列出当前账号仓库（自动翻页）；‹gh do=\"new\" name=\"my-backup\" private=\"1\"/› 新建私有仓。\n"
                    + "- ‹gh do=\"upload\" repo=\"owner/仓名\" path=\"本地路径\" remote=\"仓内路径\"/› 上传文件到仓库目录，按原始字节 base64 保存，文本和小二进制都不坏。\n"
                    + "- ‹gh do=\"asset\" repo=\"仓名\" path=\"本地 apk/zip\" tag=\"v1.0\" asset=\"文件名.apk\"/› 上传到 Release 资产；没有同名 tag 会自动建 Release，返回下载地址。\n"
                    + "- ‹gh do=\"releases\" repo=\"仓名\"/› 看 Release 列表和已传资产。\n"
                    + "- 无令牌或网络不通会直接报错并带 GitHub 返回的 message，不要伪造成功；云端编译仍需凭据，先在手机上登录令牌后联调。";
        }
        if (k.equals("term")) {
            return "term：多开终端会话，命令在本机执行，你和 AI 共用同一个终端面板。\n"
                    + "- ‹term do=\"list\"/› 列会话；‹term do=\"new\" name=\"…\"/› 开新会话；‹term do=\"history\" id=\"…\"/› 看历史命令。\n"
                    + "- ‹term do=\"run\" id=\"t1\" sec=\"60\"›命令‹/term› 跑命令，输出追加到该会话；不传 id 用默认会话，sec 改超时（默认 30，上限 300 秒）。\n"
                    + "- 会话内 cd 会先验证目录存在再记住；export 名字=值 设的环境变量只在本会话保留；unset 名字 移除会话变量；env 列出自定义变量；pwd 看当前目录；‹term do=\"del\" id=\"…\"/› 关闭；‹term do=\"clear\" id=\"…\"/› 清屏（含历史和变量）。\n"
                    + "- 界面终端里上下方向键翻历史命令；设置页 → 终端 可手动开多会话。";
        }
        if (k.equals("webapp")) {
            return "webapp：把本地网页目录或远程网址套壳打包成一个独立 APK。\n"
                    + "- 本地目录：‹webapp dir=\"/sdcard/web\" name=\"我的应用\" pkg=\"com.x.y\" entry=\"index.html\" out=\"/sdcard/a.apk\"›；远程站：‹webapp url=\"https://…\" …›。\n"
                    + "- 可选：icon 图标、splash 启动图、bg 背景、bgm 背景音乐、ks/kspass/ksalias 自有签名、vc 版本号；title/data/dl/urlbar/lockHost 各开关。\n"
                    + "- 成功返回成品 APK 路径；缺 dir 与 url 会直接报错，不会伪造产物。";
        }
        if (k.equals("toolchain")) {
            return "toolchain：检测和编排本机开发/编译环境（JDK、Python、Git、编译链）。注意别和系统环境画像工具 ‹env› 混淆。\n"
                    + "- ‹toolchain do=\"probe\"/› 批量列运行时/编译链/架构/包管并给出可行路线；‹toolchain do=\"route\"/› 只看三条路线（壳打包/本地源码编译/远程编译）缺什么；‹toolchain do=\"chain\"/› 只查编译链就位情况。\n"
                    + "- ‹toolchain do=\"guide\"/› 看安装脚本与工具链目录约定；‹toolchain do=\"install\"/› 检测到 pkg/apt 才真正执行安装（含 JDK/Python/Git），主安卓空间没有包管理器时只给引导脚本，不会伪造成功。\n"
                    + "- 三条路线：壳打包随时可用不依赖依赖；本地源码编译需 JDK + 匹配架构的 aapt2/d8/zipalign/apksigner/android.jar；远程编译需自备编译后端端点。";
        }
        if (k.equals("ext")) {
            return "ext：公用扩展注册表，命令 / 接口 / 网页 JS 都能加，用户和 AI 都能建，建好后按名字调用。\n"
                    + "- ‹ext do=\"list\"/› 列现有扩展；‹ext do=\"get\" name=\"…\"/› 看配置。\n"
                    + "- ‹ext do=\"add\" kind=\"tool\" target=\"shell\" name=\"备份\" desc=\"说明\"›命令‹/ext› 加 shell 工具；target=\"http\" 配 url/method/type；target=\"js\" 正文是网页 JS。\n"
                    + "- 加完用 ‹ext name=\"备份\"/› 直接调；‹ext do=\"enable|disable\" name=\"…\"/› 启停；‹ext do=\"del\" name=\"…\"/› 删除。\n"
                    + "- 与脚本集分开：脚本集是注入网页的 JS 片段，ext 是软件自己可复用的命令/接口/JS 扩展。";
        }
        if (k.equals("rules")) {
            return "rules：\n"
                    + "- 一次只输出一个工具标签，等 ‹result› 回来再决定下一步；一批最多 3 个，多了只执行前 3 个。\n"
                    + "- 结果是 ‹result tool=\"名字\" meta=\"...\"›正文‹/result›，看到它再继续。这条是 App 发给你看的，你永远不要自己写 result 标签，也不要在自己的标签上加 tool=\"名字\" 这种属性：标签名本身就是工具名，正文才是内容。\n"
                    + "- 同一个工具+同样参数连续 4 次会被拦，说明你该换方法或先 ‹ocr/› 看界面。\n"
                    + "- 单条结果超 3000 字符会截断，输出多时自己收窄。\n"
                    + "- 工具标签可以写在正文里，也可以包在代码块里，两种都能识别；但一条消息里别写多个。\n"
                    + "- 工具失败时先读 meta=\"error\" 的原因，再决定重试、换工具还是问用户。\n"
                    + "- 需要细节就读 ‹help topic=\"exec\"/› 这类手册，不读也能用。";
        }
        if (k.equals("battery")) {
            return "battery：‹battery/› 返回电量百分比、在不在充电；低于 20% 且没充电时会额外提醒。"
                    + "跑长时间任务（批量点击、刷页面）之前先看一眼，电量太低容易中途关机。";
        }
        if (k.equals("clip")) {
            return "clip（剪贴板）：\n"
                    + "- ‹clip/› 读剪贴板里的文字；‹clip/> 里是图片会给你图片路径。\n"
                    + "- ‹clip set=\"1\"›要写的字‹/clip› 写进去。\n"
                    + "- ‹clip hist=\"20\"/› 看剪贴板历史：本机最近复制过的东西，每行带编号和字数，"
                    + "不管是你在网页上复制、还是我用 clip set / 复制对话 / 复制路径，都会记一条，最多留 60 条。\n"
                    + "- ‹clip get=\"3\"/› 把第 3 条放回剪贴板。用户说「刚才复制的那个」「上一条剪贴板」就用这个。\n"
                    + "- 注意：系统只允许前台读剪贴板，安卓 10 以上后台读不到，所以历史只记本软件在前台时发生的变化。";
        }
        if (k.equals("net")) {
            return "net：‹net/› 返回在线/离线、WiFi 还是移动数据、是不是计费网络。"
                    + "发送失败、MCP 连不上时先查这个，别一股脑怀疑页面。\n\n"
                    + "net · 局域网文件柜（替用户把手机文件直接给电脑，不经过任何网盘）：\n"
                    + "- ‹serve do=\"start\" port=\"8848\" dir=\"/sdcard/Download/蜥蜴AI数据\"/› 手机开一个 HTTP 服务，返回 http://手机IP:8848/ ；"
                    + "同一个 Wi-Fi 下电脑浏览器打开就能看目录、点着下载。port 不写默认 8848（被占用会自动往后找），dir 不写默认 蜥蜴AI数据。\n"
                    + "- 电脑往手机传：curl -T 文件名 \"http://手机IP:8848/u?p=文件名\"\n"
                    + "- ‹serve do=\"status\"/› 看还在不在、地址是什么、处理了几个请求；‹serve do=\"stop\"/› 关掉。\n"
                    + "- 只在局域网用，不要暴露到公网；用完就关。用户说「把文件传到电脑」「电脑怎么下载手机里的东西」就开这个。";
        }
        if (k.equals("task")) {
            return "task（看这轮任务本身）：\n"
                    + "- ‹task/› 返回：目标、状态（在做/等你回话/做完了/没做成）、第几步 / 预算几步、失败几次、耗时、计划、最近一次失败原因。\n"
                    + "- 用途：接了新活之前先看有没有旧活在跑；步数快到预算时主动收尾；失败次数多了就换方案，别硬撞。\n"
                    + "- 预算默认 60 步，超了 App 会给你一段 hint，让你把做到哪、卡在哪说清楚再交回用户。";
        }
        if (k.equals("ctx")) {
            return "ctx（上下文预算）：\n"
                    + "- ‹ctx/› 返回本轮已经回填了多少字、调用了多少次、因为超额被截断多少次。\n"
                    + "- 预算默认 24000 字。超过之后，超过 1400 字的结果只给你前 1200 字，并附一句提示。\n"
                    + "- 所以大文件别整段读：用 ‹grep›、‹fileread part=\"head|mid|tail\"/›、‹ls path› 精确取。\n"
                    + "- 这一轮确实要读很多东西时，可以 ‹ctx budget=\"36000\"/› 把预算调大（4000~200000），调完会回一句当前用量；调过的预算会被记住，下次启动仍按这个值。";
        }
        if (k.equals("mcp")) {
            return "mcp（外部 MCP 服务器，用户自己在设置里连的）：\n"
                    + "- 列工具：‹mcp›list‹/mcp›，按服务器分组，参数名后面标 (必填)。\n"
                    + "- 调工具：‹mcp server=\"服务器名\" tool=\"工具名\"›{\"参数\":\"值\"}‹/mcp›；没参数就不写正文。\n"
                    + "- 列资源：‹mcp type=\"res\"/›‹/mcp› 或 ‹mcp type=\"res\"›list‹/mcp›；读资源：‹mcp type=\"res\" server=\"名\" uri=\"file:///x\"/›。\n"
                    + "- 列提示词模板：‹mcp type=\"prompt\"›list‹/mcp›；取模板：‹mcp type=\"prompt\" server=\"名\" name=\"模板名\"›{参数}‹/mcp›。\n"
                    + "- 返回是对方的文本内容；meta=error 时先读原因，别原样重试。被用户关掉的工具会明确告诉你。\n"
                    + "- 只有内置工具做不了、或用户点名要某个服务时才用；能用 ‹exec›/‹ui›/‹http› 解决的优先用内置的，更便宜更快。\n"
                    + "- 认两种形态：①标准 MCP（JSON-RPC over HTTP，initialize → tools/list → tools/call，流式也认）；②自定 HTTP 接口（GET /methods 出方法清单，POST /call 传 {\"m\":\"方法\",\"p\":{参数}}）。连不上会自动换另一种再试，不用你先问用户是哪种。stdio 型的要在 Termux 里自己起服务再转 HTTP。\n"
                    + "- 要口令的服务：让用户在服务器设置里只填口令（如 69696969），App 自动加成 Authorization: Bearer。填整段请求头也行。\n"
                    + "- 连不上多半是地址写错、对方要鉴权、或手机没网；报错带 HTTP 状态和实际 POST 的端点，照着判断。HTTP 0 是根本没连上（服务没开 / 端口不对 / 局域网不同网段），不是对方拒绝。\n"
                    + "- 加服务器也可以命令行做：‹mcp add=\"名\" url=\"http://127.0.0.1:47830/\" password=\"69696969\"/›，然后 ‹mcp›list‹/mcp› 刷。\n"
                    + "- 对方回网页（HTTP 200 但正文是 HTML、看到 <html>/<form>/登录字样）就说明要登录，不是接口坏了：\n"
                    + "  ‹mcp login=\"/login?p=口令\" server=\"服务器名\"/›——它会真去 GET 一次、把 cookie 存到本机（重启也在），再自动重新列工具。\n"
                    + "  登录成功后以后所有请求自动带 cookie，不用每次重登。拿不到 cookie 再试 ‹mcp pw=\"口令\" server=\"名\"/›（服务器要 Bearer 头）。\n"
                    + "  别用 <exec> curl 去折腾登录：curl 在真机上可能根本没有，而且它存的 cookie 到不了 MCP 这条链路。";
        }
        if (k.equals("doc")) {
            return "doc：\n"
                    + "- ‹help topic=\"doc\"/› 会把整本手册里所有示例抽出来，喂给真解析器验一遍：工具名不认识、必填参数写漏、正文该有却是空的，都会点名到具体主题。\n"
                    + "- 也可以 ‹doctor what=\"doc\"/› 一起看全链路时顺带跑。\n"
                    + "- 用途：改完手册跑一次，防止手册教了跑不通的写法，AI 照着抄必然失败。";
        }
        if (k.equals("safety")) {
            return "safety：\n"
                    + "- rm -rf /、格式化、pm uninstall/clear、settings put、reboot、fastboot、mount -o rw 等会被 App 拦下弹窗问用户，120 秒不点算拒绝。\n"
                    + "- 被拒绝时你会收到 meta=\"denied\"，不要重复发同一条，改问用户或换方案。\n"
                    + "- 涉及删数据、改系统设置，先在正文说清楚后果再发命令。\n"
                    + "- 不要尝试绕过确认、不要伪造 root 或权限。";
        }
        String kk = t.trim().toLowerCase(java.util.Locale.US);
        String[] names = Tools.NAMES;
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(kk)) {
                return "「" + names[i] + "」这个工具没有长手册，记两条就够：\n"
                        + "- 自闭合：‹" + names[i] + " 属性=\"值\"/›\n"
                        + "- 带正文：‹" + names[i] + " 属性=\"值\"›内容‹/" + names[i] + "›\n"
                        + "属性值一律用英文双引号，一个回合只发一个工具。\n\n" + INDEX;
            }
        }
        return "没有这个手册条目：" + t + "\n" + INDEX;
    }

}
