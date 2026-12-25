# 蜥蜴 AI（com.tyxy.agent）

把 DeepSeek 网页版当大脑、把手机当执行终端的安卓客户端。不是套壳：网页只负责"想"，动手的部分（跑命令、读文件、看屏幕、点屏幕、发截图）全在本地完成，再把结果按约定格式喂回对话。

当前版本：1.122

---

## 一、它怎么工作

```
┌─────────────── 手机 ───────────────┐
│  WebView（PC UA + Cookie 持久化）   │
│    chat.deepseek.com               │
│      ↑ 注入 agent.js               │
│      │ ① 监听回复 DOM              │
│      │ ② 逐字输入 + 点发送          │
│  ┌───┴──────────────┐              │
│  │ Agent 循环        │              │
│  │ 解析 <exec>/<read>│              │
│  └───┬──────────────┘              │
│      ↓                             │
│  执行器：root/sh、文件、无障碍      │
│  截图 → JPEG → 拖进输入框           │
└────────────────────────────────────┘
```

1. 点「开始代理」，把一份「工具说明书」逐字打进输入框发给 AI。
2. AI 想动手时输出 `<exec>...</exec>` 这类标签。
3. `agent.js` 用 MutationObserver 抓到回复，等 1.3 秒不再变化判定为完整，交给 Java。
4. Java 解析标签、执行、把结果包成 `<result tool="...">`，随机等 3~7 秒，再逐字打进输入框发送。
5. 循环，直到步数上限或你点停止。

## 二、工具清单

| 标签 | 作用 | 说明 |
|---|---|---|
| `<exec>cmd</exec>`、`<exec timeout="120">` | 跑 shell | 有 root 走 `su -c`，没有走 `sh -c`；默认 25 秒、可指定到 300 秒 |
| `<ls path="/sdcard"/>` | 列目录 | 最多 300 项，带大小 |
| `<read path="..." start="0" len="32768"/>` | 分块读文件 | 单次上限 64KB，返回总大小、本次区间、下次从哪继续；二进制自动转十六进制 |
| `<write path="..." append="0">内容</write>` | 写文件 | 自动建父目录 |
| `<ocr/>` | 读屏幕文字和坐标 | 走无障碍树，返回 `[l,t][r,b] 类名 文本`，原生界面有效 |
| `<screen/>` | 屏幕尺寸 | 截图后返回宽高 |
| `<tap x="540" y="1200"/>` | 点击坐标 | 无障碍手势 |
| `<pixel x="540" y="900"/>` | 取颜色 | 截图取点，返回 `#RRGGBB` |
| `<wait ms="2000"/>` | 等待 | 上限 15 秒 |
| `<shot/>`、`<shot q="帮我看看这个界面"/>` | 截屏发给 AI | 截图压成 1280px JPEG，塞进页面隐藏的 file input 挂成附件，AI 能直接看图 |
| `<image path="/sdcard/DCIM/a.jpg" q="看下这图"/>` | 发已有图片 | jpg/png/webp/gif；超过 3MB 自动压到 1600px 再发 |
| `<clip/>`、`<clip set="文字"/>` | 读写剪贴板 | 读不到（系统限制或为空）会明说 |
| `<click text="登录" exact="1"/>` | 按文字点按钮 | 先找可点父节点，不行按中心坐标点 |
| `<swipe x1="540" y1="1600" x2="540" y2="600" ms="300"/>` | 滑动 | 无障碍手势，没开降级 `input swipe` |
| `<key name="back"/>` | 按键 | back/home/recents/notifications/enter/menu/power/音量 |
| `<open pkg="com.tencent.mm"/>` | 打开应用 | `monkey` 优先，失败退 `am start` |

文件、命令这些都不经过服务器，只有聊天内容本身会发给 DeepSeek。

## 三、已经处理过的坑

- **输入不是 `setText`**：用原生 value setter + `input` 事件逐字写入，每个字 12~50ms 随机，React 能感知到；发送优先点按钮，找不到按钮再回车。
- **回复抓取要等稳定**：流式输出时文本一直在变，1.3 秒不变才认；同一段文本只交一次，避免重复执行工具。
- **页面一加载就注入**：`onPageFinished` 时把 `assets/agent.js` 灌进去，`window.__tyxy` 防重复注入。
- **登录态**：CookieManager 接收三方 Cookie，`onPause` 时 flush，杀进程再开还在。
- **多步失控**：默认最多 12 步，每步之间 3~7 秒随机；点「停止」后当前工具跑完就不再发。
- **命令卡死**：25 秒强制 destroy，不会把整个循环挂住。
- **大文件**：`read` 强制分块，一次最多 64KB，返回里明确告诉 AI 下一段从哪读。

## 四、没做 / 做不到（别当成 bug）

- **Shizuku 没接**：0.1 的执行器是 root 或普通 shell 两档。Shizuku 需要引入它的 AIDL 和权限申请流程，`Exec` 已经抽成单入口，下一版替换 `run()` 即可，但这一版没有。
- **OCR 不是 ML Kit**：`<ocr/>` 读的是无障碍树，纯 canvas、游戏画面、部分 WebView 内容读不到。要真 OCR 得接 ML Kit 或 PaddleOCR，还没接。
- **验证码不破、指纹不伪造**：滑块、点选、无头检测这些属于绕过平台安全机制，不做。人味节奏（随机延迟、逐字输入、轻微滚动）是模拟正常操作，不是破解。
- **DOM 选择器会飘**：DeepSeek 前端改版，`textarea`、`.ds-markdown` 这些类名可能失效。`Tyxy.probe()` 会返回输入框/发送按钮/消息数量的探测结果，日志里能看到；失效时改 `assets/agent.js` 顶部的选择器即可。
- **图片上传走隐藏 file input**：页面里有一个 `input[type=file][multiple]`（accept 含 png/jpg/webp/gif 和 pdf/docx 等），塞文件 + 派发 `change` 就能挂上，日志里 `thumb N` 增加即成功；拖拽只作兜底。
- **没在真手机上跑过**：开发环境只有编译工具链，APK 做的是静态校验（签名、dex 里有对应类、资源与权限正确），装到手机第一次跑请自己确认能登录、能发消息、截图能发出去。网页侧的选择器是在真实 DeepSeek 页面上验证过的，客户端侧没跑过。

## 五、编译

需要一份构建工具链（aapt2/d8/zipalign/apksigner/android.jar/ecj.jar），放成：

```
<任意目录>/
├── buildenv/          # bt/android-9、pf/android-11/android.jar、ecj.jar
└── aiagent/
```

```sh
cd aiagent
ANDBASE=../buildenv bash build.sh
```

产物 `build/蜥蜴AI-v0.5.apk`，自带 `ks.p12`（alias `agent`，密码 `agentpass`）签名，后续升级必须用同一个 keystore。

## 六、0.1 → 0.2 改了什么（基于真实页面实测）

2026-12-13 在已登录的 DeepSeek 网页端（PC UA）实测，结论和 0.1 的猜测不一样，按实测重写了 `assets/agent.js`：

| 项目 | 实测事实 | 0.2 的做法 |
| --- | --- | --- |
| 输入框 | `textarea`，没有 id，placeholder「给 DeepSeek 发送消息」 | 取第一个可见 `textarea`，用原生 value setter + `input`/`change` 事件逐字写入 |
| 发送按钮 | `div[role=button].ds-button--circle`，在 composer 内 | 从输入框往上 4 层找最后一个 `.ds-button--circle`；点完输入框没清空就补一次回车，再没清空就报错 |
| 附件 | 隐藏 `input[type=file][multiple]`，父容器 class `bf38813a` | 塞 `DataTransfer` → 赋 `files` → 派发 `change`，轮询 6 秒看 `img[src^=blob:]` 数量是否增加；没增加再对输入框及其 4 层父级派发 dragenter/dragover/drop |
| 助手消息 | `.ds-markdown.ds-assistant-message-main-content`，父级 `.ds-message` | 只取最后一条，文本 2.2 秒不变才回调 Java |
| 消息列表 | `.ds-virtual-list-visible-items` 虚拟列表，滚出视口会卸载 | 只抓最后一条，不受卸载影响；长回复分段时靠 2.2 秒稳定判定兜住 |

同日实测结果（就在真页面上跑本工程的 `agent.js`）：

- 注入后 `Tyxy.probe()` 返回 `{"input":true,"send":true,"messages":3,"files":1,"thumbs":0}` —— 选择器全中。
- 调 `Tyxy.attachImage(<32x32 png base64>)`，1 秒内 `thumbs` 从 0 变 1 —— **图片上传链路确认可用**。
- 调 `Tyxy.typeText('自动化测试，不发送')`，`textarea.value` 变成该文本、发送按钮保持可用 —— React 受控输入接受这种写法。
- 没发真消息（不想污染你的会话列表），所以"点发送→AI 真收到图"这最后一跳要你装上去自己点一次。

### 0.2 的功能变化

- **新增 `<image path="..." q="..."/>`**：把手机里现成的图片（jpg/png/webp/gif，≤8MB）挂成附件发出去，不必先截屏。
- **发送有回执**：`sendResult` 会把结果写进 `window.__tyxyAck`，Java 端轮询，失败（输入没落进去、点了发送没清空）会明确写日志并停止循环，不再"以为发了其实没发"。
- **挂图有回执**：`attachImage` 写 `window.__tyxyAttach`，截图/发图工具现在会等这个回执，没挂上就直接把错误回给 AI，不会出现"文字说发了图、实际没图"。
- **看门狗**：4 分钟没新回复就提示"网页可能卡住/要登录/触发验证码"，避免无限干等。
- **工具标签解析更严**：先剥掉 ``` 代码块和 `行内代码`，再按出现顺序解析，最多执行 3 个；AI 在示例里写的 `<exec>ls</exec>` 不会被误执行。
- **失败即停**：结果发送失败不再继续下一步，防止整串动作跑偏。

## 七、0.3 自检清单（哪里会坏 → 怎么修的）

这一版是拿 0.2 逐项挑毛病改出来的，每条都对应真实会发生的场景。

| # | 问题 / 风险 | 0.3 处理 |
| --- | --- | --- |
| 1 | 0.2 一个存储权限都没声明，`ls /sdcard`、`read` 在 Android 11+ 全失败 | 声明 `MANAGE_EXTERNAL_STORAGE` + 读写权限 + `requestLegacyExternalStorage`，面板加「存储」按钮跳系统授权页，`Files` 失败时改用 shell 兜底并把原因写进结果 |
| 2 | 逐字输入 6000 字要 1~2 分钟，网页还会卡 | 自适应分段：>800 字每 40 字一段（间隔 18ms）、>240 每 24 字，短的才逐字。真实 DeepSeek 页面实测 2800 字回填 0.61 秒 |
| 3 | 发送按钮取"最后一个圆按钮"，可能点到附件删除键 | 只在输入框上方 4 层内找宽 20~90、不含图片、最靠右的圆按钮；点完输入框没清空就补回车，仍没清空直接报错 |
| 4 | 网页弹 `confirm/alert` 会卡死 WebView | `WebChromeClient` 接管：alert 自动确认、confirm 自动取消、prompt 跳过，全部写日志 |
| 5 | 网页自己的上传按钮点了没反应 | 实现 `onShowFileChooser`，接系统文件选择器 |
| 6 | 点网页里的下载链接没反应 | `DownloadListener` + `DownloadManager`，自动带 Cookie 存到 Download |
| 7 | 前端刷新后注入的脚本消失，整机变哑巴 | 每 25 秒探测 `window.Tyxy`，丢了自动重新注入 |
| 8 | 掉到登录页没有提示 | URL 含 `sign_in` 时状态栏显示「需要登录」并写日志 |
| 9 | 文件内容里有 `</result>` 会把标签切坏 | 回填前转义 `</result>`、`<result` |
| 10 | AI 在代码块里写示例标签会被误执行 | 解析前先剥掉 ``` 代码块和 `行内代码` |
| 11 | 一条回复多个标签时执行顺序乱 | 按标签在原文里的位置排序 |
| 12 | AI 忘了格式就原地停住 | 自动催 3 次（可在设置里关），催的话术固定 |
| 13 | 结果发不出去还在往下跑 | 发送失败立即停，并写"停在这里，避免瞎跑" |
| 14 | 命令超时 `destroy()` 杀不掉子进程 | `destroyForcibly()` + `kill -9` |
| 15 | `su` 弹授权框会把主流程卡 25 秒 | root 探测 4 秒超时、结果缓存 60 秒；root 执行失败自动降级 `sh` |
| 16 | 无障碍没开就什么都不能干 | 点击降级 `input tap`；截图降级 `screencap`（有 root）；屏幕尺寸降级 `wm size` |
| 17 | `ocr` 只列有文字的节点，按钮/输入框完全看不见 | 现在带 `viewId`、可点/可输入/可滚/已勾选/已禁用标记，空文字的可点节点也会列出来 |
| 18 | 后台被系统杀掉 | 前台服务 + WakeLock + 屏幕常亮（设置里可关） |
| 19 | 出问题没法复盘 | 「导出日志」把整段日志写到 `Download/tyxy-时间.log` |
| 20 | 日志无限长拖慢界面 | 界面 400 行、内存 200KB 双上限 |

## 八、0.4 这一批改了什么

0.3 解决的是"能不能跑"，0.4 解决的是"跑长了会不会崩、出事能不能兜住、用户看不看得懂"。

**1. 危险命令强制二次确认（防事故）**

以前只在提示词里要求 AI 自己确认，等于没拦。现在 `Guard` 会对 `rm -rf /`、`rm -rf /sdcard`、`mkfs`、`dd if=`、`pm uninstall`、`pm clear`、`settings put`、`reboot`、`fastboot`、`chmod 777 /`、`mount -o rw` 等模式弹窗，必须你点「允许」才执行；120 秒不点按拒绝处理，拒绝原因会回给 AI，它知道该换方案而不是死循环。

**2. 点「停止」能真停下来**

原来源码输入是异步的，3000 字要打好几秒，点了停止仍会把整段打完再发出去。现在 `Tyxy.abort()` 让输入循环每段检查一次，`stop()` 立刻中断；发送锁也改成串行，多个结果不会交错打字。

**3. 图片改成"分块传输"（防 OOM / 防截断）**

`evaluateJavascript` 塞一个几 MB 的 base64 字符串很容易被截断或直接 OOM。现在每次传 160KB 分片，`pushChunk(i,total,part)` 在页面侧拼回 File，再 `finishAttach` 挂上去；同时把单图上限从 8MB 降到 3MB，截图用完即删（原来会一直堆在 cache）。

**4. 网页进程崩了能自己爬起来**

长跑时 WebView 渲染进程被杀会白屏且彻底断线。现在 `onRenderProcessGone` 里重建 WebView、重新注入脚本、回到原对话页，并把代理停下来提示你重点开始，而不是假装还在跑。

**5. 执行步骤面板**

新增「步骤」按钮：每一步一行，带成功/失败标记、工具名、耗时、参数，点开看完整结果并复制。以前只有满屏文本日志，出了问题只能靠翻。

**6. 一键诊断**

新增「诊断」按钮：版本、root、无障碍、存储、当前 URL、页面探测结果（输入框/发送键/文件框/缩略图）、UA、等待与步数配置、本次与历史步骤数、最近 5 条执行记录。可复制、可存成 `Download/diag-*.txt`。你报 bug 时把这个发我就够了。

**7. 执行账本**

每步工具调用写进 `ledger.jsonl`（时间、工具、参数、耗时、结果摘要），重启后仍在，诊断里能看到"上次留了 N 条记录"，崩溃也能追。

**8. 三种输入 / 三种发送 / 三种附图**

- 输入：原生 value setter → 不被接受时 `execCommand('insertText')` 兜底。
- 发送：点圆按钮 → 补回车 → 再补 Ctrl+Enter，最后还清不掉就报错。
- 附图：隐藏 file input → 拖拽 → 粘贴事件（ClipboardEvent + DataTransfer）。

**9. 抓回复前先滚到底**

DeepSeek 是虚拟列表，滚出视口的长回复节点会被卸载。现在检测到内容变化就把消息列表滚到最底，降低抓到半截的概率。

**10. 布局与键盘**

面板高度改成 `min(420dp, 屏幕 60%)`，横屏和小屏不再顶掉一大半；`windowSoftInputMode=adjustResize`，弹出输入法不会把按钮挡死。

**实测**：最终脚本在你登录的 DeepSeek 页面上跑过——分块挂图 `{ok:true, thumb 1}`，1200 字回填 1.27 秒，2800 字 0.61 秒、中止后长度不再增长。

## 九、0.5 这一批（修 bug + 补能力）

**先修的实际缺陷**

| 问题 | 后果 | 0.5 处理 |
| --- | --- | --- |
| 大偏移读文件用 `dd bs=1` | 读 5MB 处的 32KB 要几十秒，直接超时 | 换成 `tail -c +N ｜ head -c LEN`，按字节定位但顺序读，几 MB 也是秒级 |
| 同一条回复重复到达 | 文本完全一样时被永久忽略，AI 说两次"好的"就卡住 | 去重改成 60 秒时间窗，同样的文本 1 分钟后仍会处理 |
| 上一批工具没跑完，新回复就到 | 两个工具线程并发，命令交错、日志乱序 | 加 `busy` 忙锁 + 单条排队，跑完自动接着处理排队的那条 |
| `stop()` 在工具线程里直接操作 WebView | 非 UI 线程调 WebView 有崩溃风险 | 改成 `WV.post(...)` |
| 「诊断」在 UI 线程里调 `evaluateJavascript` | 等回调必然超时，报告里脚本字段是 null | 改到后台线程收集，先弹窗显示"正在收集…"再填内容 |
| shell 截图写 `/data/local/tmp` | 文件属主是 root，App 读不到，兜底等于没兜 | 改写 App 缓存目录并 `chmod 644`，截图后自动删 |
| `input tap` 无输出被判成失败 | 无障碍没开时误报"点击也失败" | 命令尾部加 `&& echo __OK__` 判成功 |
| `dd if=` 一律弹危险确认 | 正常的镜像复制也被拦，很烦 | 只有写 `/dev/block` 才拦 |
| 摄像头原图 4~8MB 超限 | 发图直接失败 | 超过 3MB 自动采样+压到 1600px JPEG 再发，日志写明压缩前后大小 |

**新增的六类工具（更全面、适配各类软件）**

- `<clip/>` 读剪贴板、`<clip set="..."/>` 写剪贴板。
- `<click text="登录"/>` 按文字点按钮：先找可点击的父节点，节点不支持点击就按它的中心坐标点；`exact="1"` 精确匹配。
- `<swipe x1 y1 x2 y2 ms="300"/>` 滑动（无障碍手势，没开降级 `input swipe`）。
- `<key name="back"/>` 返回/桌面/最近任务/通知栏/回车/菜单/电源/音量（全局动作优先，其余走 `input keyevent`）。
- `<open pkg="com.tencent.mm"/>` 打开应用（`monkey` 优先，失败退 `am start`）。
- `<exec timeout="120">` 长命令放宽到最多 300 秒，装 APK 这类不再 25 秒被砍。

**其它调整**

- `<ocr/>` 支持分页 `<ocr start="3000" len="3000"/>`，屏幕节点多时不会被 3000 字截断吞掉后半屏。
- 默认步数上限 12 → 30，真实自动化（点十几下）不会提前停。
- 悬浮球半透明（0.82），不再死死挡住网页右上角的按钮。

## 十、下一步（按优先级）

1. 接 Shizuku：`Exec` 换成 Shizuku UserService，普通 shell 也能跑 `pm`/`am`。
2. 接 ML Kit 文字识别：`<ocr/>` 增加整屏识别 + 每行坐标，替代无障碍树。
3. 图片双向：现在能发（截图、已有图片），还不能把聊天里对方发的图存下来当素材。
4. 会话恢复：WebView 崩溃/被杀后自动回到原对话继续跑。
5. 轨迹面板：把工具调用做成时间线（折叠、耗时、重试），替掉现在纯文本日志。
## 十一、0.6：这轮抓到的逻辑错 + 补的执行能力

### 这次是真的“用起来才会踩”的错

1. **排队回复一定会被吞（严重）**：0.5 的忙锁把新回复放进 `pending`，但去重判断写在忙锁之前，而 `lastHandled` 已经先被改成这条文本；等上一批跑完再回放这条 `pending`，去重窗口（60 秒）直接把它当重复丢掉——也就是“AI 连着发两条、或一条里既有工具又有后续”，第二条永远不执行。现在顺序改成“先判忙 → 再判重 → 才记录”，`pending` 回放不会再被自己挡掉。
2. **读文件分页偏移算错字符数**：shell 分支拿 `String.length()` 当字节数算下一次 `start`，中文一个字符 3 字节，偏移会越走越偏，导致重复读或整段跳过。改成按 UTF-8 字节长度计算。
3. **WebView 跨线程调用**：0.4/0.5 在工具线程里直接 `evaluateJavascript` 传附件分片，属于未定义行为，长任务下有概率直接崩掉 WebView 进程。现在统一走 `WV.post` 到 UI 线程，读返回值同样 post 之后再等回调。
4. **代理自己停下来后屏幕一直常亮**：步数到上限或手动停只清了服务，没清 `FLAG_KEEP_SCREEN_ON`，屏幕挂一整晚。现在 `stop` 时通过 UI 线程清标志。
5. **保活服务被杀后无限复活**：`START_STICKY` 让系统重启服务，但代理其实没在跑，于是通知栏永远挂着一条“运行中”。现在 `onStartCommand` 先看 `Agent.running`，没跑就 `stopSelf`；WakeLock 也从永久持有改成 6 小时上限。
6. **打开没有 LAUNCHER 的应用失败**：monkey 失败后原来退到 `am start -n 包名`（语法错，缺 Activity）。现在先用 `cmd package resolve-activity --brief` 解析出组件再 `am start -n 组件`。
7. **崩溃后什么都查不到**：加了全局未捕获异常处理器，把线程名 + 堆栈写到 `files/crash.log`，「诊断」里会多一段“上次崩溃”，用户可以复制出来给我。

### 补的工具（原生 App 自动化原来根本没法打字）

- `<type text="..."/>`：优先无障碍 `ACTION_SET_TEXT` 直接写进当前焦点输入框（中文、空格、换行都行）；无障碍没开才退 `input text`（会提示中文容易失败）。
- `<waitfor text="登录" timeout="8000"/>`：每 250ms 查一次无障碍树，等到文字出现才继续，比让 AI 盲等或反复截图省事得多。
- `<longpress x y ms="800"/>`：无障碍手势长按，退化到 `input swipe` 原地滑。

### 已知仍未做（不藏着）

- Shizuku 通道仍未接（要有它的 AIDL 与授权交互）；ML Kit OCR 仍未接，`<ocr/>` 目前只能读无障碍树，纯 canvas/游戏画面读不到文字。
- 崩溃恢复只做到“提示 + 留日志”，没有自动从断点续跑。
- 全部代码依旧只做过静态校验（签名、dex 字符串、资源、权限），没有真机跑过一遍。

## 十二、0.7：装不上/灰包的真因，以及低版本安卓的活路

### 真因不是“包坏了”，是 minSdk 写错

`AndroidManifest.xml` 里原来写的是 `minSdkVersion="30"`，也就是**只允许 Android 11 及以上安装**。你的手机是 Android 9（API 28），系统直接判为“不兼容”，安装器表现就是灰掉/无法点击/解析失败——和包有没有签名、图标有没有问题都无关。现在改成 `minSdkVersion="23"`（Android 6 起），target 仍是 30。

### 跟着降版本必须一起改的地方（不改就会在安卓 9 上直接崩）

1. `dispatchGesture` 是 API 24 才有的：`tap / swipe / longpress` 在 API 23 上会 `NoSuchMethodError`。加了 `canGesture()` 判断，低于 24 一律退回 `shell input tap/swipe`。
2. `AccessibilityService.takeScreenshot` 是 API 30 才有的：安卓 9、10 上根本不存在，之前 `<shot/>`、`<pixel>`、`<ocr/>` 的截图分支在这类机器上是废的。现在：
   - 30+ 走无障碍截图；
   - 30 以下走**投屏截图**（MediaProjection）：面板新增「截屏授权」按钮，点一次系统弹“是否开始录制/投射”，允许之后 `<shot/>`、`<pixel>` 在安卓 6~13 都能用；
   - 最后才退 root 的 `screencap`。
3. 无障碍手势回调、`ScreenshotResult` 这些高版本类的引用都收进带版本判断的方法里，避免低版本类加载失败。
4. 存储权限：Android 10 及以下没有“所有文件访问”这个开关，走的是运行时 `READ/WRITE_EXTERNAL_STORAGE`，`Perm.ask` 里早就分了岔，这次确认没漏。

### 灰图标 / 白块图标

只有 5 套 PNG、没有 adaptive icon，部分启动器（尤其国产 ROM）会把它画成灰底占位图。补了 `mipmap-anydpi-v26/ic_launcher.xml`：深蓝底 + 62% 内缩的前景图，安卓 8 以上按自适应图标裁圆/切方，8 以下仍用原来的 PNG。

### 诊断更能定位“到底是手机的问题还是页面的问题”

「诊断」第一行现在是 `Android 版本(API) · 厂商 型号`，第二行是 `WebView 版本`。如果 DeepSeek 页面白屏、脚本注入不进去，多半是系统 WebView 太老（安卓 9 出厂常带 Chrome 66~74），去应用商店更新 “Android System WebView” 或 Chrome 再试，这条会直接写在报告里。

### 这轮新增的工具说明（0.6 加的三个已在说明书里）

`<type text="..."/>` 往当前焦点输入框写字、`<waitfor text="..." timeout="ms"/>` 等文字出现、`<longpress x y ms/>` 长按。

### 仍然没做的

- 投屏截图在 Android 14 上需要前台服务带 `mediaProjection` 类型并每次重新授权，当前 target 30 不强制，但新系统可能拒绝，届时用「截屏授权」重新点一次即可。
- Shizuku、ML Kit OCR、断点续跑仍未做；代码依旧只做过静态校验，没有真机跑过。

## 十三、0.8：让它在“AI 不听话”和“网页崩了”的时候还能自己回来

### 修的逻辑漏洞

1. **AI 标签写错就永远卡死**：以前解析不到工具只发一句“请继续”，AI 不知道自己错在哪，往往原样再发一遍，循环三次后彻底停。现在解析器会把具体错误告诉它：
   - 属性支持单引号、双引号、不带引号三种写法（`x=1`、`x='1'`、`x="1"` 都认）；
   - 出现 `<exec>ls</exec>` 这种没写 `/>` 也没闭合的、或把工具名写错（`<exe>`）的，回一条“`<exec>` 没写完整 / 不认识的工具名 `<exe>`”，并重述格式，让它自己改；
   - HTML 常见标签（div/span/p/code…）会被过滤，不会把正常解释误判成工具。
2. **死循环空转**：同一个调用（工具+参数完全一样）在一次任务里第 4 次出现会被直接拦掉，返回“先别重复，换个做法或先 `<ocr/>` 看界面”，避免它反复 `<tap x=540 y=1200>` 烧步数。
3. **发送失败直接放弃**：回填消息没发出去原来立刻 `stop()`，现在会等 2 秒、4 秒各重试一次，三次都失败才停。
4. **看门狗误报**：4 分钟没回复就提示，长上下文+深度思考时经常误判；改成 6 分钟。
5. **网页进程崩溃后任务直接死**：现在重建 WebView 后，6 秒自动 `start()` 并补一句“刚崩过，先用 `<ocr/>` 看停在哪，再继续没做完的部分”，3 分钟内最多自动续一次，防止崩溃循环。
6. **通知栏只能看不能停**：保活通知加了「停止」按钮，直接调 `Agent.stop()`，不用切回 App。
7. **`<shot/>` 的报错文案过期**：安卓 11 以下没有无障碍截图，原来提示“去开无障碍”是错的，现在提示去点「截屏授权」。

### 当前各能力的真实边界（按你的安卓 9 算）

| 能力 | 安卓 9 无 root | 说明 |
|---|---|---|
| 发消息 / 收回复 / 回填 | 可用 | WebView + JS 注入，已验证 |
| 发图片给 AI | 可用 | file input 注入，缩略图已实测出现 |
| 读屏幕文字 `<ocr/>` | 可用 | 走无障碍树，能读到按钮文字、输入框、可点状态 |
| 截图 `<shot/>` | 需授权一次 | 点「截屏授权」后走投屏，之后可反复截 |
| 点按/滑动/长按 | 可用 | 无障碍手势（API 24+），安卓 9 满足 |
| 往别的 App 打字 `<type>` | 可用 | 无障碍直接写入，中文没问题 |
| 执行 shell | 受限 | 非 root 只能跑 app 权限内命令，`pm/am/input` 可用，`screencap` 不行 |
| 读其他 App 私有目录 | 不行 | 需要 root 或 Shizuku |

### 还是没做的

Shizuku 通道、ML Kit 离线 OCR、真正的断点续跑（现在只是崩溃后重开并让 AI 自己看界面）；代码依旧没有真机跑过。

## 十四、0.9：UA 伪装反而害了自己 + 发送时机

### 最要命的一个兼容性反噬

之前默认 UA 写死成 `Chrome/131`，但安卓 9 出厂 WebView 常常只有 Chrome 66~74。服务端看到“Chrome 131”就发新版 JS（可选链、class fields 之类），老内核解析直接 `SyntaxError`，表现就是**页面白屏、脚本注入不进去、什么都点不了**——伪装越新，死得越快。

现在改成默认 `UA_AUTO`：拿 WebView 自己的默认 UA，把平台段换成 `X11; Linux x86_64`、去掉 `wv` 和 `Mobile`，**内核版本号保持真实**。这样既是桌面版布局，又不会被喂超出内核能力的语法。设置里仍然保留「恢复默认 UA（Chrome 131）」和「Mac UA」，想试可以手动切。

另外加了**白屏自检**：页面加载 8 秒后在后台线程读 `document.body.innerText.length`，如果小于 40 字符，说明页面基本没渲染出来，日志会写清楚，并且自动把 UA 切回「跟随内核」再重载一次（只切一次，避免死循环）。

### 发送时机的坑

DeepSeek 在生成回复时，发送按钮是禁用状态。我们回填结果时如果它还在生成，点击等于没点，接着回车会把内容变成换行，最后抛“点了发送但输入框没清空”，整条任务就停了。现在 `send()` 会先等按钮真正可用（`disabled`、`aria-disabled`、class 里带 disabled 都算不可用），最多等 15 秒；点完 400ms 还没清空就再点一次，然后才走回车兜底。

### 其他

- 日志/诊断导出：Download 写不进去（没给存储权限）时自动落到应用私有目录，并把路径写进日志，不再只弹一句“保存失败”。
- 白屏自检本身跑在后台线程，不会卡住界面 3 秒。

### 已知仍可能踩的

如果 WebView 内核低于 Chrome 80，DeepSeek 仍可能拒绝或渲染异常，这时候唯一正解是去应用商店更新「Android System WebView」或 Chrome；UA 怎么伪装都救不了老引擎。

## 十五、0.10：AI 把工具写在代码块里就永远不执行

### 最隐蔽的一个 bug

模型（尤其被要求“按格式输出”的时候）很爱这样写：

```xml
<exec>ls /sdcard</exec>
```

而解析器第一步是“把所有 ``` 代码块整段删掉”，于是这段里的工具被删得干干净净，解析结果为空，App 只能发“请继续”，AI 再原样发一次，三次后任务结束——**用户看到的现象就是“AI 明明发了命令，它却什么都没干”**。行内反引号包裹的 `<exec>ls</exec>` 同理。

现在改成：代码块和行内代码**只有在不含工具标签时才删除**，含 `<exec|read|ls|…>` 的会保留内容继续解析。这条是这一轮最重要的修复。

### 新增

- **`<scroll dir="down" times="2"/>`**：不用自己算坐标就能滚列表/长页面，dir 支持 up/down/left/right，times 1~10，按屏幕比例滑动，每次都等一下动画。以前 AI 要滚屏只能先 `<ocr/>` 拿尺寸再算 `<swipe>`，很容易算错。
- **登录失效自动暂停**：25 秒巡检发现 URL 变成 `sign_in` 且代理在跑，立刻停代理 + 提示“DeepSeek 登录失效，已暂停代理”，不再对着登录页空转烧步数。
- **任务告一段落提示**：AI 这轮没有工具请求（说明它认为做完了）时弹一条 Toast，不用一直盯着日志判断“到底跑完没有”。
- **`开发指南.md`**：接手文档，写了架构、数据流、源码职责、编译命令、签名规则、加工具的步骤、DeepSeek 真实 DOM、14 条踩过的坑、调试入口、以及没做的方向和理由。换任何人来都能接着改。

### 这轮没动的

Shizuku、ML Kit、真机回归仍未做。另外要说明：`<scroll>` 和 `<waitfor>`、`<type>`、`<longpress>` 一样，只在代码层面验证过，没在真机上跑过。

## 十六、0.11：长期记忆 + 真正的后台运行

### 记忆怎么做的

不做向量库、不做额外存储服务，就一个纯文本文件：

```
/data/data/com.tyxy.agent/files/memory.md
```

- **每次点「开始代理」自动读进来**，拼在说明书后面发给 AI（超过 2600 字只取最后一段，避免撑爆上下文）。
- **AI 可以自己记**：`<memo mode="add">用户是安卓9，屏幕1080x2160</memo>` 追加一条；`<memo mode="set">全文</memo>` 整体重写；`<memo/>` 读当前内容；`<memo mode="clear"/>` 清空。
- **任务收尾自动写**：这一轮 AI 不再请求工具（说明它认为做完了），App 自动把「最后 5 步的成功/失败 + 它最后一句收尾」按时间戳追加进去，下次开新对话也能知道上次做到哪。
- **你也能手动改**：设置 →「编辑长期记忆」，直接编辑、保存、清空。
- 文件上限 6000 字，超了保留开头 1200 字（稳定事实）和最后一段（最近任务），中间折叠。不会无限膨胀。

它和 DeepSeek 自带记忆的区别：那个只在同一个会话里有效，换新对话就没了；这个跟着 App 走，换对话、重装前导出都还在。

### 后台运行

要让它在你切走、锁屏后继续跑，靠四层一起兜：

1. **前台服务**（`KeepService`）+ 常驻通知，进程不会被当缓存随手杀；
2. **PARTIAL_WAKE_LOCK**（6 小时上限），CPU 不进深度休眠；
3. **电池白名单**：设置里新增「加入电池白名单」，走系统 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`，避开 Doze 掐网络；
4. **原生侧主动扫描**：这是关键。WebView 在后台被系统判定不可见时，页面里的 `setInterval` 会被节流到一分钟一次，光靠 JS 轮询会“卡住不动”。现在 Java 每 4 秒主动调一次 `Tyxy.scanNow()`，不依赖页面定时器；回到前台还会 `onResume + resumeTimers` 补一刀。

另外 `wv.setKeepScreenOn(true)` 和窗口常亮一起开，避免息屏后渲染被挂起。想省电可以在设置里关掉「后台保活」，但那样切走就可能停。

### 还是要提醒的

后台能不能一直活着，最终取决于 ROM。国产 ROM（MIUI/EMUI/ColorOS）还会额外杀后台，需要你在系统设置里给它「允许后台运行 / 自启动 / 锁定任务」。App 只能申请，不能强迫。

## 十七、0.12：Shizuku / Dhizuku 真接进来 + 原生对话主界面

### Shizuku：不是“提示你去装”，是真的能借它的 shell

接入方式（没有 Gradle，手工并进构建）：

- 从 Maven 取了 `shizuku:api`、`shizuku:provider`、`shizuku:aidl`、`shizuku:shared` 四个 13.1.5 的 AAR，把 `classes.jar` 放进 `libs/`；
- 清单里声明 `rikka.shizuku.ShizukuProvider`，authorities 用写死的 `com.tyxy.agent.shizuku`（没有 AGP 的占位符替换，不能写 `${applicationId}`）；
- 授权入口在「授权中心 → Shizuku 授权」：先 `pingBinder()` 判断 Shizuku 有没有在跑，再 `checkSelfPermission()`，没给就 `requestPermission()`，结果通过 `OnRequestPermissionResultListener` 回调写进日志；
- 执行链路顺序：**root → Shizuku → Dhizuku → 普通 sh**。Shizuku 通道用 `Shizuku.newProcess`，但 13.x 把该方法设成了包内可见，所以走反射调用；拿到的是 shell 用户（uid 2000）的进程，`pm`、`am`、`screencap`、`uiautomator`、读写 `/sdcard` 都能真跑，不再被 “Permission denied”。

### Dhizuku：库是 Java 21 字节码，旧 d8 读不了，所以用反射

它的官方 AAR 编译目标比我们工具链（android-9 build-tools）能读的版本高，直接并进 dex 会 `IllegalArgumentException` 崩在 `ClassReader`。处理办法是**不打包它的 jar**，运行时用 `Class.forName` + 反射调用：

- `Dhizuku.init(context)` 判断是否安装且激活为设备所有者；
- `isPermissionGranted()` / `requestPermission(listener)`，listener 用动态代理实现；
- `newProcess(...)` 同样反射，拿到进程后当 shell 用。

这样装没装 Dhizuku 都不会影响 App 启动，装了并且是设备所有者就能用。

### 授权中心（全在 App 里点，不用背命令）

面板 →「授权」或对话页右上「授权」，一个列表六项：

1. 无障碍服务；2. 所有文件访问 / 存储；3. **电池白名单**（`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`，已加权限声明，点一下弹系统框）；4. Shizuku；5. Dhizuku；6. 截屏（安卓 11 以下必需）。

### 原生对话主界面（你要的那个）

打开 App 默认看到的是自己画的界面，不是网页：

- 上面是对话流：你说的、AI 回的、每一步工具（`✓ 执行命令：ls /sdcard · 0.4s` / `✗ …`）都在里面，不再是一堆 `<exec>` 标签躺在网页上；
- 底部输入框直接说任务，点发送就注入网页里的 DeepSeek，等同于你手打；
- 右上「网页」随时切回原版页面（登录、验证码、看原始回复用），面板里也有「对话 / 网页」互切；
- 悬浮球和面板永远在最上层，不会被对话界面盖住。

实现上是把对话层盖在 WebView 上面（不是销毁 WebView），所以网页依旧在跑，JS 不被暂停，切回去状态还在。

### 后台闭环

链路是：对话/网页 → 注入文字 → 点发送 → 等回复 → 解析工具 → 执行（root/Shizuku/Dhizuku/shell）→ 结果回填 → 再等回复。为了让它在你退出前台后不断：

- 前台服务 + 6 小时 WakeLock + 电池白名单；
- Java 侧每 4 秒主动 `Tyxy.scanNow()`，不依赖页面里可能被节流的定时器；
- WebView 保持可见（对话层只是盖住，不是隐藏），`setKeepScreenOn(true)`。

### 仍然要说清的

- Shizuku 必须先装它的 App 并用 adb/root 启动，否则 `pingBinder()` 为 false；
- Dhizuku 必须先把手机激活成设备所有者（通常要恢复出厂），不是装个 App 就行；
- 这两个通道都没在真机上验证过（本环境无安卓设备），只做了编译、清单、dex 类存在性校验；第一次用请先点「授权」看日志里的返回。

## 十八、0.13：文件/图片上传做实 + 说明书改成“目录 + 按需读”（SQ 形式）

### 上传这块原来只有图片能用，现在补齐

1. **通用文件 `<file path="..."/>`**：pdf、docx、xlsx、pptx、zip、apk、txt、mp4 都能发；一次最多 3 个，写 `paths="a|b|c"`。按扩展名自动判 MIME（`FileMime`），不再一律当 jpeg。
2. **上限分开**：图片 3MB（超了先走压缩），普通文件 20MB；超了直接回明确的错误，不会传到一半才失败。
3. **回执不再只认图片缩略图**：以前 `attachFile` 只数 `img[src^=blob:]`，发 pdf 永远判定失败。现在同时看三样证据——缩略图数量、文件卡片节点数量、页面正文里有没有出现文件名；任一命中就算挂上，回执里带 `{"thumb":..,"chip":..,"name":..}`。
4. **失败自动重试一次**：第一次没回执，会重新 `finishAttach` 再等一遍，两次都失败才报错，不会因为一次时序抖动就废掉整条任务。
5. **发送前等附件挂稳**：挂上后固定再等 1.2 秒才回填文字，避免“图还没挂好就点发送”。

注意：DeepSeek 的文件上传是走隐藏 `input[type=file]`，我这里没法真机验证它对 pdf/docx 的接受度，如果它拒收某类文件，回执会明确告诉你 `页面没接这个附件`，换格式或先压小。

### 说明书改成 SQ：目录常驻，细节按需取

原来启动时一次发 4KB 的完整工具清单，又长又难维护。现在：

- 常驻的只有一段 **核心规则 + 一行常用工具 + 手册目录**（约 1KB）；
- 细节放在 `Docs.java` 的条目里：`exec / files / screen / input / app / web / memo / rules / safety`；
- AI 需要时输出 `<help topic="web"/>` 才拿那一节，`<help/>` 只返回目录。等于给它一本可以自己翻的手册，而不是每次背整本。
- 好处：上下文占用小、条目可以写细（上传的重试、Shizuku 的 via、危险命令的确认都写进去了），而且**以后加工具只改 `Docs.java` 一处**，目录和条目天然同步。

### 这轮改的文件

`Assets/agent.js`（证据判定）、`Agent.java`（通用 attach、重试、`<file>`、新 PROMPT）、`Tools.java`（`<help>`、`<file>` 描述）、`FileMime.java`（新增）、`Docs.java`（新增，手册唯一来源）。

## 十九、0.15：文件分段读、截屏修好、授权链路修正、原生对话界面重做

### 1. DeepSeek 不收的文件怎么办

按类型自动处理，不再“发不出去就完事”：

| 类型 | 处理 |
| --- | --- |
| jpg/png/webp/gif | 直接发 |
| heic/heif/bmp/超大图 | 先转 jpg（长边 1600、自动降质量到 3MB 内）再发 |
| pdf | 用 `PdfRenderer` 渲染成图片，最多前 5 页，按页发 |
| docx/pptx/xlsx/odt | 解 zip 读 `word/document.xml` 等，剥标签取正文，存成 txt |
| zip/apk | 列出包内清单转 txt |
| 其它二进制 | 抽可打印字符串转 txt |
| txt/md/json/csv… | 直接按文本读 |

转成 txt 后按 **开头 30% / 中间 30% / 最后 40%** 三条消息依次发出（每条超过 1800 字再自动切片），每条前面标「【文件名 · 开头 30%（总 N 字）】」。要重读某段，用 `<fileread path="..." part="head|mid|tail"/>`，或用 `offset`/`len` 精确取。

### 2. 截屏的真相

安卓 11+ 才有无障碍截图接口（`AccessibilityService.takeScreenshot`）；安卓 9/10 系统层面就没有，只能走 **MediaProjection 投屏**，所以不是“没走无障碍”，是系统不给。

这轮修的是投屏本身：

- 尺寸改用 `getRealDisplayMetrics`，不再用 Activity 的可用区域，避免截图裁掉状态栏/错位；
- 按 `rowStride/pixelStride` 建位图再裁剪，修掉之前可能的斜图/花屏；
- 失败自动重试 2 次，每次重建 VirtualDisplay；
- 三条通道（无障碍 → 投屏 → root/shizuku `screencap`）会记录实际走的那条，`<shot/>` 的返回里直接写「投屏截图 / 无障碍截图 / shell screencap」，失败时给出对应修复建议。

### 3. 授权链路：之前真的有两个硬 bug

- **ShizukuProvider 的 `android:permission` 写成了 `INTERACT_ACROSS_USERS_FULL`**（签名级系统权限）。provider 用这个权限等于“只有系统能访问”，我们自己的调用也被挡，binder 永远拿不到 → 表现就是怎么点都没反应。已改回官方要求的 `moe.shizuku.manager.permission.API_V23`。
- **Dhizuku 的 jar 之前根本没进包**：它的 classes 是 Java 21 字节码（major 65），旧 d8 直接拒绝。现在构建时把 class 版本降到 52 再打包（`libs/dhizuku-api-j8.jar`），并且 `init/requestPermission` 都加了无参、带 Context 两种签名回退。
- Shizuku 侧补了 `addBinderReceivedListenerSticky`、`addBinderDeadListener`、`shouldShowRequestPermissionRationale`，授权结果会打到日志和对话里；服务没启动时明确提示“先启动 Shizuku/Shivery”，而不是静默失败。

Shivery 是 Shizuku 的复刻，只要它保留 `moe.shizuku.manager.permission.API_V23` 这个权限名（一般都保留，否则生态全崩），上面这条链路就通用。

### 4. 原生对话界面重做

- 消息改成气泡：**用户在右（薄荷绿）、AI 在左（深色卡片）**，工具执行是灰色小字，系统提示居中；
- 文字全部可长按选择、复制；
- 输入框重做：多行、回车即发、IME 发送键可用、点一下就能聚焦（之前输入没反应是焦点和层级的问题）；
- 顶部：**新对话 / 历史 / 网页 / 授权**；「历史」直接读网页侧的对话链接列表，点了跳转；
- 左下「+」：选图片或任意文件，选中后显示“待发送 N 个”，点发送时先挂附件再发文字；
- AI 回复靠轮询网页最后一条 `.ds-markdown` 自动进气泡，不用手动切网页看。

还没做的：网页端的“重新生成/编辑/深度思考开关/联网搜索开关”没有搬成原生按钮，需要就切「网页」。

## 二十、0.16：卡顿与“打字被打断”的真凶

### 卡：主线程被 JS 回读堵死

上一版 AI 回复轮询是 `Handler` 跑在主线程，每 1.6 秒调一次 `lastReply()`，而 `readJs()` 内部是 `evaluateJavascript` + `wait` 最多 3 秒。等于主线程每隔 1.6 秒就被挂起最多 3 秒——输入法、滚动、点击全部卡住，低端机直接像死机。

改法：

- 轮询搬到独立后台线程，间隔 5 秒，首轮延迟 6 秒；
- `readJs` 等待上限 3s → 1.8s；
- 日志只在面板展开时才写 `TextView`（之前每来一行都 `getLineCount()`，那可是整段文本重排）；
- 步骤列表只在面板展开时刷新；
- 气泡上限 200 → 60，被移除的气泡先关掉 `setTextIsSelectable` 再丢，减少可选文本的布局开销。

### 打字被打断：WebView 抢焦点

自动化发消息时，页面里执行 `textarea.focus()`，Android 会把焦点和输入法从原生输入框切到 WebView，你正在打的字就“没作用”了。现在：

- 对话模式下 WebView `setFocusable(false)`，切到网页才恢复；
- 每次自动发送结束，主动把焦点还给原生输入框；
- 还焦点时只在你没在输入的情况下移动光标，不会打断你正在编辑的内容。

### 还卡的话

面板里的日志、步骤是开销大头，现在隐藏就不重绘了；如果仍然卡，把 `<exec>` 里带 `top`/`logcat` 的长命令换成 `| head`，以及别在网页开着视频/大图时跑自动化。

## 二十一、0.17：Shizuku / Dhizuku 为什么“看不到、点不动”

对照两家官方接入文档逐条核，缺的是**权限声明**，不是代码逻辑。

### Shizuku 必须两处都写

```xml
<uses-permission android:name="moe.shizuku.manager.permission.API_V23" />
<provider
    android:name="rikka.shizuku.ShizukuProvider"
    android:authorities="${applicationId}.shizuku"
    android:permission="moe.shizuku.manager.permission.API_V23"
    android:exported="true" />
```

之前只有 provider 那一条，`<uses-permission>` 漏了。缺它的后果是：ShizukuProvider 初始化时拿不到这个权限，binder 永远不回调，`pingBinder()` 一路 false，表现就是“服务在跑但死活连不上”。0.14 修了 provider 的权限名，0.17 补上了 `uses-permission`，两条都齐才算完成官方接入。

### Dhizuku 同理

```xml
<uses-permission android:name="com.rosan.dhizuku.permission.API" />
```

Dhizuku 的「应用列表」就是按“谁声明了这个权限”来枚举的。没声明 → 它那边根本不会出现 蜥蜴 AI这一项，你自然找不到开关。补上后重新安装，Dhizuku 里才会列出本应用，点允许后 `requestPermission` 的回调才会回来。

### 还加了「权限自检」

授权中心第六项「权限自检」会逐条列出：两个 API 权限是否已声明、Shizuku 是否连上（版本/uid）、是否已授权、Dhizuku 是否连上/已授权、无障碍、投屏、root、存储，并能一键复制。连不上时先看这个，不用猜。

### 已知不确定

Shevery 显示的是 API 14.6，而 Maven 上 Shizuku API 最新只有 13.1.5（14.x 是 Shevery 自己的版本号，不是 API 版本）。如果自检里 ③ 显示“已连接”但 ④ 一直“未允许”，说明 binder 通了、授权没给，去 Shevery 的「管理应用」里允许；如果 ③ 都连不上，把自检文本发我，我按实际报错继续收。

## 二十二、0.18：Shizuku 与 Shevery 双通道

查到了 Shevery 的真实身份，之前失败不是“没写对逻辑”，是名字对不上：

- 包名 **`com.hamondev.shevery`**，不是 `moe.shizuku.privileged.api`；
- 权限命名空间是 **`com.hamondev.shevery.permission.PRIVILEGED_API`** 和 `...MANAGER`，不是 `moe.shizuku.manager.permission.API_V23`；
- 官方兼容做法是它自己提供“兼容性存根”，让老应用仍按 `moe.shizuku.privileged.api` 找它。

所以这版做了三件事：

1. **双命名空间 provider**：同时声明 `com.tyxy.agent.shizuku`（对官方 Shizuku / 老存根）和 `com.tyxy.agent.shevery`（权限用 Shevery 自己的 `PRIVILEGED_API`），并用 `<uses-permission>` 把两套权限都声明上。哪套管理器活着，就走哪套。
2. **直连通道 `ShizukuDirect`**：不依赖“管理器推 binder 给应用”，直接 `bindService` 到 `moe.shizuku.privileged.api.SERVER` / `com.hamondev.shevery.SERVER`，用 `IShizukuService.newProcess` 执行命令，读完 `IRemoteProcess` 的输入流、拿退出码。执行链变成 **root → Shizuku API → Shizuku 直连 → Dhizuku → 普通 sh**。
3. **主动拉起授权页**：pingBinder 和直连都不行时，直接发 `com.hamondev.shevery.intent.action.REQUEST_PERMISSION`（兼容旧 `moe.shizuku.privileged.api.intent.action.REQUEST_PERMISSION`）把它的授权弹窗拉起来，而不是只弹个 Toast 让你自己找。

Dhizuku 那边补了诊断：如果没连上，会直接告诉你「装了 vX 但没设成设备所有者」还是「没装」，不再是笼统一句不可用。

「权限自检」也加了两行：③b 直连通道状态、③c 两个管理器的安装情况。这次再连不上，自检文本能直接定位是“没装 / 装了没启动 / 启动了但没授权 / 授权了但 binder 协议不对”。

## 二十三、0.19：相册、拍照、附件芯片、可操作的消息

### 选图片走图库

之前图片和文件共用一个入口，`ACTION_OPEN_DOCUMENT` 在很多机型上开的是“文件”应用，不是图库。现在分开：

- 安卓 13+：`ACTION_PICK_IMAGES`（系统照片选择器，最快）；
- 13 以下：`ACTION_GET_CONTENT` + `image/*` 包一层 chooser，正常会列出相册/图库/文件管理器；
- 再兜底：`ACTION_PICK` + `MediaStore.Images`；
- 另外加了「拍照」：写入 MediaStore 再 `ACTION_IMAGE_CAPTURE`，不需要 FileProvider。

### 附件芯片

选完不再只显示“待发送 N 个”，而是一排芯片，每个带文件名和「×」，点 × 单独移除；发送时先挂全部附件、等页面稳定，再发文字。

### 消息可操作

长按任意气泡：复制 / 用这条再发一次 / 删除。删除会真的从列表移除（之前只弹提示）。

### 界面补的东西

- 顶部状态点：「● 运行中 · SZ」实时反映代理和 Shizuku 状态，点它直接进权限自检；
- 快捷条：截图 / 读屏 / 停止；
- 「⋯」菜单：编辑长期记忆、清空对话显示、重新加载网页、诊断信息、权限自检；
- 输入框最多 4 行自动增高；
- 新对话会清空气泡并重置“最后一条回复”的记录，避免串台；
- 自动滚到底只在“你本来就在底部”时触发，往上翻历史时不会被拽回去。

### 仍然没做的

编辑已发送消息、重新生成、深度思考/联网开关、对话重命名/删除——这些都要动 DeepSeek 的虚拟列表，风险高，需要真机确认后再做。

## 二十四、0.20：把 Operit 的思路搬过来了（重写，不是拷代码）

Operit（`AAswordman/Operit`，Kotlin，LGPL-3.0）里跟本机自动化最相关的三个文件我逐个读了：`OperitNodeInfo.kt`、`AccessibilityUITools.kt`、`UIHierarchyManager`。它是 Compose + Kotlin + Gradle，直接搬代码既编不过（没有 AndroidX/Compose），也有许可问题（LGPL 代码进闭源工程要连带开源）。所以我按它的**行为**用 Java 重写了一遍。

### 搬过来的三点

1. **元素编号，而不是让模型猜坐标**
   `Ui.java` 把无障碍树拍平成带编号的列表：文本、类型、id、可点/可输入/可滚、bounds，一行一个。模型说「点 3 号」，比「点 540,1200」稳得多。这正是 Operit `simplifyLayout` + `clickElement(bounds)` 的做法。

2. **点击的两级回退**
   先对该节点 `performAction(ACTION_CLICK)`，不行再按 bounds 中心点手势点击。Operit 在 `clickElement` 里就是先按 selector 找节点、拿 bounds、再点中心。

3. **动作后校验**
   执行 `tap/click/type/scroll/longpress/key` 前记一份界面指纹（可见文本拼接的 hash + 元素数），执行后 750ms 再取一次；两次一样就在结果里追加「界面 750ms 内没有变化，这一步可能没生效」。这是 Mobile-Agent 系列 reflection 的最小实现，Operit 没有完全等价物，但思路一致。

### 新增工具

- `<ui/>`：带编号的可操作元素列表（约 90 条内，2800 字符内）
- `<tap index="3"/>` / `<click index="3"/>`：按编号点
- 找不到编号会直接回「先 `<ui/>` 重新看一遍」，不会盲点

### 没搬的

Operit 的浏览器代理、Ubuntu/PRoot、MCP、Skill/ToolPkg、本地模型（MNN/llama.cpp）——这些要么依赖它的运行时，要么体积几十 MB，跟本工程「一个 300KB 的 APK、纯 Java、无 Gradle」的定位冲突。要用的话应该是另一条产品线，不是塞进这个包。

## 二十五、0.21：授权能主动唤起了 + 节奏/限流（防封号）

### 1. 为什么之前"服务没连上"

本应用 targetSdk 是 30，Android 11 起有包可见性限制：**不声明 `<queries>`，`getPackageInfo("com.hamondev.shevery")` 直接抛 NameNotFound**，所以哪怕 Shevery 明明装着、服务也运行中，我们也"看不见"它。构建链里的 aapt2 来自 API 28 平台，不认 `<queries>` 标签，一加就编译失败。解法是把 targetSdk 降到 29——包可见性限制按 targetSdk>=30 生效，29 就是旧行为，能看见所有已安装应用。侧载应用不受应用商店 targetSdk 要求约束。

### 2. 授权唤起：四路兜底（`Auth.java`）

你截图里的对话框是 Shevery 自己画的授权弹窗，说明它实现了请求-授权协议。所以不是"只能进它界面点"，而是可以主动请求。`Auth.wake(pkg)` 依次尝试：

1. **binder 直连请求**：`ShizukuDirect` 连上它的 `SERVER` 后调 `IShizukuService.requestPermission(2003)`（反射调用，避免版本差异）；
2. **官方 SDK 请求**：`Shizuku.requestPermission(2003)`；
3. **显式 Activity**：先按 `queryIntentActivities` 找能接 `REQUEST_PERMISSION` 的导出 Activity，带上 uid/包名 extras 拉起，同时试带/不带 `CATEGORY_DEFAULT`；再按名字里含 `auth/permission/request/grant/approve/su` 的导出 Activity 兜底；
4. **广播** `REQUEST_PERMISSION`；
5. 最后 `getLaunchIntentForPackage` 打开管理器首页，至少让你手动点到。

Dhizuku 单独走 `Dhizuku.requestPermission(Activity, listener)`，连不上就打开它的首页。

授权中心新增「一键唤起授权弹窗」，一次把 Shevery / Shizuku / Dhizuku 都试一遍，并每 1.5 秒轮询 12 次，一旦通道就绪就回报。`Exec` 在遇到 `Permission denied` 且所有通道都没授权时，也会自动唤一次（25 秒内不重复弹）。

### 3. 节奏与限流（`Rate.java`）

你说"几乎没延迟"是对的——之前只有零散的 `Jitter.sleep(280,950)`，没有全局节流。现在加了真正的闸门，三档：

| 档位 | 两次发送间隔 | 每小时 | 每天 | 随机长停顿 |
| --- | --- | --- | --- | --- |
| 极速 | 1.5–4 秒 | 120 | 600 | 无 |
| 均衡（默认） | 6–18 秒 | 40 | 200 | 6% 概率停 1–3 分钟 |
| 保守 | 15–45 秒 | 20 | 90 | 12% 概率停 2–5 分钟 |

另外几层：

- **步间停顿**：每个工具动作之间均衡档随机 0.9–2.6 秒，保守档 1.8–4.5 秒；
- **夜间静默**：1:00–7:00 自动不发（防异常作息，也防半夜跑任务被抓），要发就手动或切极速；
- **失败退避**：回复里出现"请求过于频繁/稍后再试/访问频繁/服务繁忙/too many requests"就进入退避，30 秒起、翻倍、封顶 15 分钟，连续触发会连坐更长；
- **计数持久化**：今日/本小时计数存 SharedPreferences 重启不清零，可手动清零。

入口：「⋯」→ 节奏与限流，或在授权中心点「节奏与限流」。可以选档、看状态、清零。

### 4. 说明

延迟只能降低"因为节奏不像人"被风控的概率，不能保证不封。真要稳，还得控制总量、别在深夜跑、别同一账号同时开两个客户端。另外我没有做指纹伪装和验证码绕过——那两条线我不碰。

## 二十六、0.22：Dhizuku 那个 NoSuchMethodException 的真因

### 报错本身

你截图里 `java.lang.NoSuchMethodException: newProcess [class [Ljava.lang.String;, ...]` 是我们自己的 bug，不是 Dhizuku 抽风。

打包的 `dhizuku-api-j8.jar` 里，`com.rosan.dhizuku.api.Dhizuku` 的方法签名是：

```
Dhizuku.newProcess(String[] cmd, String[] env, java.io.File dir) -> DhizukuRemoteProcess
```

第三个参数是 `java.io.File`，我们反射时按 `String.class` 去找，当然找不到。0.22 改成按四种签名依次试：`(String[],String[],File)`、`(String[],String[],String)`、`(String[],String[])`、`(String[])`，并且不再假设返回值是 `java.lang.Process`——`DhizukuRemoteProcess` 本身继承 `Process`（我扒了它的 class），但为了兼容版本差异，仍加了一层包装：任何带 `getInputStream/getErrorStream/getOutputStream/waitFor/destroy/alive` 的对象都能当进程用。

### 顺带修的两个会误导你的地方

1. **`via=shell` 是假话**。没有 root、没有 Shizuku 时，命令其实是本应用自己 `Runtime.exec` 跑的，uid 是 `u0_a658` 这种普通应用。旧版回执写 `via=shell`，AI 读了会以为有 shell 级权限，然后一路 `pm list packages`、`monkey`、`cmd package resolve-activity` 全撞墙——这也是你截图里 AI 那段推理的来源。现在统一写 `via=app`，并在 meta 里加 `身份=普通应用(非shell)`。
2. **直连失败没有证据**。`ShizukuDirect` 原来只会试 `bindService(action, package)`，失败只留一行。现在补了"显式绑定"：枚举目标包里所有导出且名字含 `server/shizuku/service` 的 Service，用 `ComponentName` 直接绑。管理器如果把 Server 服务改名或换 action，这条路还能兜住。自检里也会打印 `⑤c 直连错误` 的原始异常。

### 新增 `<auth/>` 工具

AI 自己就能唤起授权弹窗，不用你切回界面点。它返回三行日志（Shevery / Shizuku / Dhizuku 各一行），写了每路试了什么、失败在哪个类。查不动的时候让它 `<auth/>`，然后把返回发我。

### 你截图里还有一件事

Dhizuku 显示版本 2.12.0，而打包的 API 是更早的版本。如果 AIDL 事务号变了，可能出现 `init` 成功但 `isPermissionGranted` 一直 false 的情况。0.22 的自检新增 `⑤b Dhizuku 方法表`，会把这个 API jar 里所有含 `rocess/ermission/ersion/nit` 的方法签名打出来。下次装好后点「权限自检」，把 ⑤b、⑤c 两行发我，我就能判断是签名不兼容还是根本没授权。

## 二十七、0.23：自检之后这一轮查出来的东西

### 1. 每条 AI 回复会显示两遍（真 bug）

`agent.js` 的 MutationObserver 已经在推 `TyxyAgent.onReply()`，`Agent.onReply()` 里也 `chatAdd("AI", text)`；而界面上的 `pollReply()` 每 5 秒还会 `readJs` 拿一次 `lastReply` 再 `addBubble` 一次。同一句话被画两次。

顺手一起解决的是性能：`pollReply` 原来每 5 秒调一次 `readJs`，每次同步等 1.8 秒，WebView 的线程被反复占着——你最早说"卡得要死"有一部分就是它。现在 `pollReply` 只更新左上角状态点，不再读页面；AI 文本只由 JS 推送一次。

### 2. 脚本被 SPA 路由冲掉后，发送静默失败

`onPageFinished` 注入一次脚本，但 DeepSeek 是单页应用，会话切换、登录跳转都不重新触发。原来的处理是打印一句"发送没有回执，页面可能还没加载好"就放弃。

现在 `sendBlock` 拿不到回执时会：重新注入 `agent.js` → 等 2.2 秒 → 再发一次 → 再等 1.5 秒取回执。还失败才判死，并明确说是网络断了还是页面结构变了。

### 3. 界面补了三个真用得上的功能

- **停止生成**：快捷条新增「停生成」，点网页上那个停止按钮（按 aria-label / title / 图标三重匹配），不用等它吐完。
- **编辑后重发**：气泡长按菜单新增一项，把内容填回输入框并定位到末尾。
- **导出对话**：快捷条「导出」把当前所有气泡写成 Markdown，存到 `Android/data/com.tyxy.agent/files/export/chat-<时间戳>.md`，并给出完整路径。

### 4. 自检从"列状态"改成"给下一步"

原来结尾只写一句"去 Shevery 里点允许"。现在按实际检测结果给不同的下一步：

- 无障碍没开 → 先去开（读屏点击输入全靠它）
- 两个管理器都没装 → 装一个并启动服务
- 都装了但没授权 → 先点「一键唤起授权弹窗」，回来再点「Shizuku 授权」
- 唤起了但没弹窗 → 把 ⑤c 那行发我
- Dhizuku 连上但没授权 → 去 Dhizuku 里点允许
- Shizuku 装了但服务没起 → 先用无线调试启动服务

### 5. 还欠着的

`Ui.signature()` 和 `<tap index>` 只有静态验证；WebView 崩溃重建、投屏截图、`<stopGen>` 也都没在真机上跑过。这些只能等你装上看效果。

## 二十八、0.25：输入框被抢焦点（这条是真烦，找到三处原因）

你说"每来一条 AI 消息，输入框就掉焦"，我顺着焦点链查了一遍，一共三个地方在抢。

### 1. 气泡 TextView 是可获焦的

`addBubble` 里每个泡泡都 `setTextIsSelectable(true)`。这个属性会把 TextView 变成 `focusable=true`，新气泡插进 LinearLayout 后，焦点搜索会自动落到它身上，正在输入的 EditText 就丢了焦点。修法是保留可选中（长按复制还要用），但显式 `setFocusable(false)` + `setFocusableInTouchMode(false)`。

### 2. WebView 在对话模式下还能抢

`webFocus(false)` 原来只设了 `setFocusable(false)`，子 View 依旧可以拿焦点；而且 DeepSeek 页面加载后自己 `focus()` 输入框，WebView 一拿到焦点，原生输入法就被它接管。现在对话模式下额外设 `FOCUS_BLOCK_DESCENDANTS`，并主动 `document.activeElement.blur()` 把网页焦点清掉。切到「网页」模式会恢复。

### 3. AI 的回复刚好在你打字时插进来

即使焦点没被抢，气泡文本在脚下不停变也会让人烦。现在 `chatInput` 挂了 `TextWatcher` 记录最后一次输入时间；只要"有焦点 + 有内容 + 4 秒内打过字"，AI 新消息先缓存，输入停 0.9 秒后再显示，显示完立刻把焦点和输入法还回去（`showSoftInput`）。同理，代理要往网页发消息前会先 `waitIdle(6s)`，你正在打字它就不动。

### 顺带补的（上一轮被打断的部分）

- **重启恢复对话**：新增 `ChatStore`，消息按 TSV 追加到 `files/chat/log.tsv`，超过 900KB 自动裁到 200 行。启动时恢复最后 40 条，恢复过程不写回文件、不重复堆积。「新对话」会一并清空。
- **AI 气泡去重**：`showAi` 会在 90 秒窗口内判断"完全相同 / 新文本是旧文本的延长 / 旧文本是新文本的延长"，命中就原地改文字，不再新起一个气泡。流式输出导致"半截 + 完整版"两条的老问题也一起消失了。
- **SPA 路由重置**：劫持 `history.pushState/replaceState` 与 `popstate`，切会话后重置 `baseline`，避免把历史消息当成新回复推上来。
- **附件事件补全**：给隐藏 file input 赋值后同时派发 `input` 和 `change`，有些页面只听 `input`。

### 已知未验证

焦点行为依赖真实输入法和 ROM，我只能按 Android 焦点规则推。如果还有掉焦，告诉我"是刚发出去时掉，还是 AI 回消息时掉"，这两个路径的修法不一样。

## 二十九、0.27：没有 shell 也能干活（这轮最重要的一条）

### 1. `<open>` 之前必须有 shell，等于废了

原来 `<open pkg="..."/>` 走 `monkey -p ...` 再退到 `am start`——两个都要 shell。没有 root、Shizuku 没授权的时候，这命令 100% 失败，而"打开某个应用"是最常用的动作。

现在先用 `PackageManager.getLaunchIntentForPackage(pkg)` + `startActivity` 直接起，这条路普通应用就能走，不需要任何特权；只有它返回空（包没有 LAUNCHER 入口）才退到 monkey/am。

`<key back/home/recents>` 早就是先走无障碍 `performGlobalAction`，没问题。所以现在**零权限状态下，开应用、读屏、点击、输入、返回、截图（无障碍截屏）都能用**，缺的只是 `pm/am/screencap` 这类纯 shell 命令。

### 2. AI 撞墙时会给替代方案

`<exec>` 回执里如果 `via=app`，并且命令命中已知需要 shell 的几类，会追加一行提示：

- `pm list / pm grant / pm dump` → 改用 `<ui/>` 或 `<open/>`
- `am start / monkey` → 改用 `<open pkg="..."/>`
- `input tap / input keyevent / input text` → 改用 `<tap>/<key>/<type>`
- `screencap` → 改用 `<shot/>`

目的很直接：你截图里那种"AI 一路试 pm list、monkey、resolve-activity 全失败，还继续试"的死循环，现在会被打断在第一步，并告诉它该换什么。

### 3. 每次 exec 都在重试 6 种绑定（真卡顿源）

`Exec.run` 每条命令都会尝试 `ShizukuDirect.connect`，而 connect 会遍历 2 个包 × 3 个 action × 每个等 2.5 秒，再加显式服务枚举。没装或没授权时，**单条命令光等待就十几秒**，一连串命令下来体感就是"卡死"。

现在 connect 失败后记时间戳，45 秒内直接返回 false，不再逐条重试；root 探测的缓存也分档（有 root 10 分钟内不再探，没 root 3 分钟）。

### 4. 任务能接着做（上一轮被打断的部分）

新增 `TaskStore`：每次你发任务（输入框或快捷条）就写 `files/task/last.txt`，标记 pending；正常收尾（`stop()` 或 AI 不再请求工具）改成 done。下次启动如果发现 pending，弹出「上次的任务没做完」——接着做 / 丢掉 / 以后再说。点"接着做"会自动 `start()` 并发送"接着做上次没做完的任务：<原文>"。

### 5. 自检发现的其它风险

- 看门狗每 60 秒检查"6 分钟没新回复"，会和节奏限流的长停顿（最长 5 分钟）打架，误报。现在 `Rate.pausing()` 期间跳过检查。
- `Ui.list()` 在无障碍没开时返回"无障碍没开或拿不到窗口"，不会再让 AI 以为是界面空白。

## 三十、0.28：发得慢、顺序乱，三条根因

### 1. 手动发一句话被塞进限流队列（最直接的那条）

之前所有发送都走同一个 `sendBlock()`，里面先 `waitIdle(6s)` 再 `Rate.gateSend()`。手动发消息也被当成代理的一步：等输入停 6 秒、等 6-18 秒的"人性间隔"、再等随机停顿。你按发送到真的发出去，最坏二十几秒。

现在拆两条通道：

- **手动**（输入框、快捷条、附件）：不等输入空闲、不做长停顿，只保底 120-320ms 抖动 + 与上一条至少间隔 900ms；回执轮询上限从 90 次压到 20 次。正常 1-3 秒。
- **自动**（代理循环、分段长文本）：还是原来的节奏，防封号策略只作用在这条路上。

### 2. 自动分段把锁占死，手动消息在后面排队

`sendBlock` 是 `synchronized(sendLock)`。代理正在发一段 1800 字的长文本时，你手动发一句，必须等它把整段发完——长文本还会被切成好几段，每段之间还有 6-18 秒间隔。

现在加了"让路"机制：任何手动发送都会打时间戳 `manualAt`；自动通道在进入 `sendBlock` 前、以及 `sendLong` 每一段之间都会检查，12 秒内有人手动发过，就主动放弃这一段并释放锁。手动消息不用再排长队。

### 3. 气泡顺序错乱：AI 抢在"我"前面

用户消息先上屏（本地立刻画），真正的发送在后台线程。这段时间里上一条 AI 回复被 JS 推送过来，就直接插在你那条消息后面，看起来像"AI 先回、我才发"。

现在加了 `sendingUser` 闸门：手动发送期间到达的 AI 消息先缓存，发送成功/失败回调 `onUserSent()` 之后才显示。失败会补一条"这条没发出去：原因"，不会再静默吞掉。所有失败分支（门禁拒绝、无回执、页面拒绝、异常）都补了回调，之前有几条 return 是不通知的。

另外加了 30 分钟窗口的内容去重：同一条 AI 文本重复推送（切会话、WebView 重建、脚本重复注入）只显示一次。

### 4. 每条消息同步写盘，卡在 UI 线程

`ChatStore.append` 原来直接在 UI 线程 `FileOutputStream` 写。虽然文件小，但每条消息都做一次 IO，加上启动恢复 40 条，长时间用会明显发涩。现在改成队列 + 单后台线程写，队列上限 200 条，满了丢最旧的。

## 0.29：把"卡在半路"的地方逐个收口

这一版没有新界面，全是把上一版留下的坑填掉，外加一个等了很久的能力：让 AI 自己决定要不要开联网搜索和深度思考。

### 1. 生成中插话：不再必然失败

上一版手动通道绕开了限流，但漏了一种情况——DeepSeek 正在输出（发送键是 disabled），这时候你插一句话，JS 点发送点不动，输入框没清空，回执报"点了发送但输入框没清空"。用户看到的就是"发不出去"。

现在 JS 加了 `generating()`：按 `aria-label` / `title` / 按钮文字找"停止生成"这类按钮，且该按钮可用就判定为正在生成。手动发送前先等最多 8 秒；还没结束就替你点停止，再发这一句。日志里会写"上一轮还在生成，已替你停掉再发"。

判据只认 `停止生成|停止输出|stop generating`，不敢用裸 `stop`——中文界面里 SVG 按钮的文本很多，泛匹配会误判成"一直在生成"，那每句话都要白等 8 秒。

顺带调了顺序：先处理生成状态，再等附件上传（`settle()`）。原来反过来，附件在生成中上传大概率失败。

### 2. 自动通道"让路"加了次数上限

0.28 里自动通道只要 12 秒内有人手动发过就放弃当前段，意图是别跟人抢。但如果代理正好在连发长文本，而用户在这段时间里连发几条，自动通道会一直"让路"、一直不前进，看起来像死了。

现在数着：连续让路 3 次之后不再退，改成先停 3 秒再发这一段。人手动发完通常也就这几秒的事，不会真抢。

### 3. `<mode>`：AI 自己开联网/深度思考

以前 AI 只能在这两个开关上干瞪眼——要查最新资料得让你手动点"联网搜索"。现在加了工具：

```
<mode web="on"/>         开联网搜索
<mode think="on"/>       开深度思考
<mode web="off" think="off"/>  两个都关
<mode/>                  只读当前状态
```

JS 侧 `findToggle()` 按文字找 chip，然后向上找 4 层里第一个 `role=button` / `BUTTON` / class 含 `chip|toggle|switch|tag` 的祖先来点。点之前先读一次状态（`aria-pressed` 或 class 含 `active|selected|checked|on`），已经是目标状态就不点，避免"点一下开、再点一下关"的来回。读不到状态时盲点一次，并在回执里说明"盲点了一次"。

系统提示里也跟了一句：要查最新资料先开联网，用完记得关——不然一直开着会拖慢每次回答。

### 4. `<ui/>` 的编号会过期

编号本来是每次 `<ui/>` 重新从 1 开始，这点没问题。但元素可能已经滚走、页面已经换了。现在记录 `listedAt`，超过 45 秒再用 `<tap index="3"/>` 会直接提示"这份编号超过 45 秒了，先 `<ui/>` 重新读一遍"，而不是照着旧坐标点下去点到别的东西。

45 秒是折中：正常"看一眼→点"远用不到，但 AI 中间插几个别的工具调用也不至于马上失效。

### 5. `<exec>` 输出截断改成保头又保尾

原来超长输出直接砍掉尾部——而报错、`tail`、`grep` 的结果恰恰都在尾部，砍掉等于白跑。现在保留前 60% 和后 40%，中间用 `…` 连起来。

### 6. 发送时有状态了

点发送之后顶部状态点立刻变"● 发送中…"，直到 `onUserSent()` 回来才恢复"● 运行中"。之前这段时间界面没有任何反馈，尤其手动通道还有 120–320ms 抖动 + 900ms 间隔，看起来像没反应。`pendingAi` 也加了 `volatile`——它是后台线程写、UI 线程读，之前有小概率丢。

### 7. 草稿不会因为切出去就没了

输入框内容实时写进 `cfg` 的 `draft`，下次进来还在；发送成功才清空。之前切到别的 app 再回来（Activity 被回收重建），打了一半的任务描述就没了。

### 8. 超长回复折起来，但存档留全文

气泡超过 4000 字会折叠显示（TextView 渲染几万字会明显拖慢滚动），末尾写明"共 N 字，存档里有全文，要全份说一声我导出"。同时 `ChatStore.append` 存的是**全文**而不是折叠后的文本——之前两处都截断，导出的存档里也是半截。

## 仍然没验证的

`<mode>` 的选择器是按 DeepSeek 现有 DOM 推断的，没在真机上点过；`generating()` 的判定同理。这两处如果误判，表现是"每句话都要等 8 秒"或"开关点不动"，日志里会写清楚是哪种，回传日志就能定位。

## 0.30：回不去的地方补回来

上一版把"发不出去"的路径堵了，这一版处理的是**发出去之后消息丢了、或者用户还得重新打字**的场景。

### 1. 回复丢了没人知道

DeepSeek 是 SPA 虚拟列表，我们的 `MutationObserver` 靠 DOM 变化推消息。切会话、页面重渲染、WebView 被系统挂起，都可能让一次推送整条消失——而 `pollReply` 之前只更新状态点，不看内容，丢了就是丢了，界面停在上一句，用户以为 AI 没回。

现在 `pollReply` 每 15 秒做一次静默核对：条件是**没有在发送、代理没在跑、距上次推送超过 45 秒**。满足就调 JS 的 `lastState()` 拿 `{生成中?, 最后一条回复, 是否联网}`，只有"没在生成 + 内容和当前显示的不一样 + 30 分钟去重窗口里没有"才补一条。

三个前置条件都不能省：正在生成时拿到的必然是半截，补上去会和真正完成时的完整版打两遍；代理在跑时 AI 可能还在改，同理。

### 2. 断网时提示"没发出去"没有任何信息量

JS 的 `send()` 开头加了 `navigator.onLine === false` 就直接抛"设备没联网，先连上网络再发"。以前这种情况走到最后是"点了发送但输入框没清空"，让人以为是页面结构变了。

### 3. 熄屏之后 JS 会停

`FLAG_KEEP_SCREEN_ON` 之前只在 `startAgent()` 里开，也就是说**手动聊天时屏幕一熄，WebView 的 JS 就冻住**，AI 的回复推不过来，`readJs` 还会返回 null，被误判成"页面结构变了"。

现在 `onUserSent(true)` 之后会把屏幕保持常亮 3 分钟，定时器到点且代理没在跑才关。发完一句话就锁屏的习惯，不再会吃掉回复。

### 4. 发送失败，原文不能丢

`sendFromChat()` 会先把输入框清空再交给后台线程。一旦发送失败，用户刚打的一大段就没了，只留一句"这条没发出去"。现在失败时把原文填回输入框（仅当输入框是空的，不覆盖你新打的字），草稿也一并写回。

### 5. 时间轴

消息间隔超过 5 分钟会插一条灰字 `HH:mm`，气泡本身不带时间。恢复历史也一样——`ChatStore` 的行格式从 `who\ttext` 改成 `who\tts\ttext`，旧存档仍能读（第二段不是纯数字就按旧格式处理）。

这主要是给"顺序错位"这类问题留证据：以后再说乱了，看一眼时间戳就知道是真的乱还是感觉乱。

### 6. 快捷条

原来 4 个 chip 挤在一行，屏幕窄一点就被裁掉。现在包在 `HorizontalScrollView` 里可以横滑。同时加了一个「继续」（每次让 AI 接着干都要打两个字，很烦），并把「停止 / 停生成」改成「停任务 / 停回复」——这两个以前名字太像，点错过一次就浪费一整轮。

### 7. 字号

更多 → 气泡字号，13 / 14 / 16 / 18 四档，改完当前所有气泡和输入框立即生效，也记住。小屏手机 14 是真偏小。

### 8. 日志裁剪

`logView.getLineCount()` 每写一行都调一次，几百行之后每次都要重新布局，越用越涩。现在每 32 条才裁一次；后台缓冲区也从 20 万字符降到 6 万，面板打开时 `setText` 不再卡一下。

## 已知没验证

`lastState()` 的静默补漏没在真机上跑过完整流程（需要"故意让推送丢失"才能触发）；`generating()` 与 `<mode>` 的选择器仍按现有 DOM 推断。这三处出错的表现都会写在日志里。

## 0.31：把"没反应"变成"知道为什么"

0.30 解决的是消息丢了没人发现。这一版解决的是**丢了之后用户不知道该干什么**，以及几处会让人白折腾的细节。

### 1. 九十秒没回复就直说

发出去之后 AI 一直不吭声，是限流、断网、还是网页把话拦了？以前界面只会停在"● 运行中"，跟挂着没区别。

现在发送成功起计时，`pollReply` 里超过 90 秒且没有新回复、没有在发送、代理也没在跑，就在聊天里补一条系统消息：

> 90 秒还没等到回复。可能被限流、网络断了，或者网页把这句话拦下了。可以点「停回复」再手动重发一次。

只提示一次，不刷屏。AI 一回复就清掉计时。

### 2. 发送失败，附件也还回来

0.30 会把文字填回输入框，但附件是另一条路：`sendUser()` 之后立刻 `pending.clear()`，失败也不还。截图和文件比文字更贵——重选一遍很烦。

现在发送前把附件列表拷一份 `sentPending`，失败时（`onUserSent(false)`）逐个补回 `pending`（已经在里面的跳过），并刷新附件栏。

### 3. 后台收到回复会通知

以前必须盯着屏幕。切出去回个消息，回来发现 AI 早就答完了，还得往上翻。

现在 `onPause` 之后（`fg=false`）有新回复就发一条系统通知，标题「AI 回复了」，正文是回复前 80 字，点开直接回到这个界面。回到前台自动取消。通知渠道 `tyxy-chat`，只在 Android 8 以上建，低版本走老构造函数。

图标用 `getIdentifier` 拿 `ic_launcher`——工程没有生成 `R.java`（`aapt2 link` 没带 `--java`），写 `R.mipmap.xxx` 直接编译不过，这个坑记一下。

### 4. "清空对话"清完又回来了

这是个真会让人困惑的 bug：菜单里"清空当前对话显示"只 `removeAllViews()`，存档文件还在，杀进程重进 40 条原样回来。用户以为清空失败。

现在点"清空"会先问：

- 只清屏幕（存档保留，重进会回来）
- 连存档一起清掉（不可恢复）

两个都顺手重置了 `lastAiText` / `lastMarkAt`，否则下一条回复会被当成"上一条变长了"直接改写旧气泡。

### 5. 回执等待从 10 秒放宽到 15 秒

手动通道的回执轮询上限是 20 次 × 500ms。带附件、长文本的时候，DeepSeek 那边光上传就可能超过 10 秒，于是被误判成"网页没响应，可能是断网或页面结构变了"——最气人的是其实已经发出去了。现在 30 次。

### 6. 找不到输入框时说清楚

原来是"没有输入框"，看不出是什么状况。现在直接说"页面上找不到输入框，可能不在对话页——点右上「网页」看一眼现在停在哪"。

### 7. 字号不作用于时间标记

调字号会遍历 `msgBox` 里所有 TextView，把 5 分钟一条的 `HH:mm` 也放大成 18 号，很跳。时间标记加了 `tag="tyxy-mark"`，遍历时跳过。

## 还是没验证

后台通知在 `targetSdk 29` 下不需要运行时权限，但国产 ROM 的通知开关、锁屏显示都可能拦，这条只能真机看。90 秒提示同理——要真等 90 秒。

## 0.32：别再每次开一个新对话

这个问题比前面几版的发送 bug 更伤：**每次打开应用都落在 `https://chat.deepseek.com/`，也就是一个全新的对话**。界面上的对话记录是本地 `ChatStore` 存的，看起来像接着上次，但 DeepSeek 那边是空的——AI 完全不记得之前说过什么，"继续"自然接不上。侧边栏也会堆一串用了一次就再没打开过的对话。

### 1. 记住当前会话，启动直接回去

`Cfg` 加了 `chatUrl`，只在 URL 形如 `.../a/chat/s/<id>` 时才记录（登录页、首页、设置页一律不记）。三个地方更新：

- `shouldOverrideUrlLoading`：点链接跳转时
- `onPageFinished`：整页加载完
- `pollReply` 每 30 秒读一次 `location.href`：DeepSeek 是 SPA，点侧边栏切对话不会触发前两个回调，只能靠这个兜住

启动时 `onCreate` 读 `chatUrl`，有就 `loadUrl` 它，日志里写"接着上次的对话：…"。WebView 渲染进程崩了重建（`onRenderProcessGone`）也优先回这个地址，不再回首页。

### 2. 「新对话」才真的开新对话

右上「新对话」和网页面板的「新对话」都会先 `forgetChatUrl()` 再跳首页，避免"我明明点了新对话，重启又回去了"。

### 3. 「继续」会自动切回上次那个

点「继续」时如果当前停在新对话页（URL 里没有 `/a/chat/s/`）而记录里有上次的会话，会先跳回去，等 7 秒加载完再自动把「继续」发出去，中间给一条系统提示。这样就算是应用刚启动、页面还没加载好就点了继续，也不会变成在新对话里说"继续"。

其他按钮（截图、读屏）不走这个逻辑——那些是当下操作，跟哪个对话无关。

### 4. 上次那个对话没了会说一声

如果带着 `chatUrl` 启动，轮询发现地址最终还是首页，说明那个对话打不开了（被删、换账号、链接过期）。这时清掉记录并提示：

> 上次那个对话打不开了，可能被删了。现在停在新对话，之前的上下文接不上。

不提示的话，用户会以为上下文莫名其妙丢了。

### 5. 在新对话页发消息会提醒一次

如果记录里有旧会话、当前却在新对话页，发送时补一条系统消息说明"之前的内容 AI 看不到，要接着聊点历史或者重启"。同一个会话只提醒一次，切回旧会话或回到新对话会重置。

## 没验证

`/a/chat/s/` 这个路径形态是按之前实测的会话链接写的；如果 DeepSeek 换了路由格式，表现为"启动仍然回首页"+"日志里没有'接着上次的对话'"，把日志发我改判断条件就行。

## 0.33：补上"零权限也能干的事"，并让每个对话各记各的

前面十几版基本都在修发送链路。这一版加的是这台设备本来就能给、但一直没给的能力——全部走 SDK，不依赖 root / Shizuku，装完就能用。

### 1. 七个新工具

| 工具 | 作用 | 为什么需要 |
| --- | --- | --- |
| `<apps q="微信"/>` | 列已装应用，返回「名称 \| 包名」，支持关键词 | AI 想打开某个 app，之前只能靠猜包名 |
| `<sysinfo/>` | 机型、系统版本、CPU、屏幕、电量、联网、存储、内存、音量 | 判断"这个操作在当前设备上行不行" |
| `<find path="/sdcard" name="log"/>` | 按文件名关键词递归找，返回绝对路径和大小 | 找下载的文件、找日志，不用一层层 `<ls>` |
| `<vol set="30"/>` | 读/调媒体音量，支持 `up/down/max/mute` 和百分比 | 半夜跑任务别吵，或调大了听语音 |
| `<sleep sec="2"/>` | 等 1~60 秒 | 之前只能靠 `<waitfor>` 等文字，等动画、等加载没辙 |
| `<appinfo pkg="..."/>` | 版本、安装/更新时间、大小、申请的权限 | 判断版本、排查权限问题 |
| `<intent uri="weixin://"/>` | 发任意 URI / 深链 | 打开 app 的某个页面，比 `<open>` 通用 |

`<apps>` 遍历几百个应用 `loadLabel` 很慢，所以设了 6 秒预算和 80 条上限，超了就直接说"应用太多，加 q 缩小范围"，不会卡住不动。排序时会把那行提示先摘出来再排，否则"…"会排到中间。

`<sysinfo/>` 的存储读取写了两套：`getAvailableBlocksLong` 是 API 18 之后才有，minSdk 23 用不到，但还是留了旧 API 的兜底，个别定制 ROM 上老方法反而更稳。

### 2. 每个对话单独存档

之前 `ChatStore` 只有一份 `log.tsv`，不管你在哪个对话里说话都往里写。结果是：切到对话 B，恢复出来的 40 条是 A 和 B 混在一起的——看起来像"消息串了"，其实就是存档没分家。

现在按会话 id 分文件：`chat/log-<uuid>.tsv`，没有 id（新对话、登录页）时仍用 `log.tsv`。`append / tail / clear / trim` 全部带上 key，写入队列还是单线程，不会互相踩。

### 3. 切对话会自动换记录

DeepSeek 是 SPA，切对话不改页面标题也不重新加载，所以靠每 30 秒读一次 `location.href` 来发现 key 变了。一变就：清屏 → 读该会话自己的本地记录 → 补一条说明「本机记录不全，网页里才完整」。

顺带修了「新对话」按钮清错文件的问题：原来是先 `forgetChatUrl()` 再 `clear(chatKey())`，此时 key 已经变成空的，清掉的是默认文件，刚离开那个对话的记录还在。现在先取 `oldKey` 再清。

### 4. 日志能一键复制

更多 → 「复制最近 200 行日志」。之前要排查问题只能截图，长日志截不全。

## 没验证

七个新工具都只做了静态校验（能编译、dex 里有对应字符串）。`<apps>` 在装了几百个应用的机器上的耗时、`<find>` 在 `/sdcard` 大目录下的深度，都是按经验设的保守值，真机上慢就调 `max` / `depth`。

## 0.34：让它能连网、能打包、能出声

0.33 补的是读设备状态，这一版补的是**动手能力**和**不用盯着屏幕的交互**。

### 1. `<http>`：直接发请求

```
<http url="https://api.example.com/v1/x" method="GET" header="A: b; C: d" token="sk-..."/>
<http url="https://api.example.com/post" method="POST" type="application/json">{"a":1}</http>
```

用 `HttpURLConnection`，不走 shell（所以不需要任何权限，`INTERNET` 本来就有）。返回第一行是 `HTTP 状态码 + Content-Type`，正文最多 4096 字，超过 1MB 的响应只留前 1MB 并注明。连接 12 秒、读取 20 秒超时，失败返回异常类名而不是一堆堆栈。

`token="..."` 会自动拼成 `Authorization: Bearer ...`（已经是 `Bearer`/`Basic` 开头就原样用）。`header` 用分号分隔多个头。

这类工具的风险很实在：**它能把本机数据发到任意地址**。所以只在用户明确要求联网取数据时用，系统提示里也写了这一条。

### 2. `<zip>` / `<unzip>`

交付文件、打包日志常用。解压专门做了目录穿越校验：每个 entry 的绝对路径必须落在目标目录下，`../` 那种直接跳过——这条不做的话，一个恶意压缩包就能往 `/sdcard` 外面写文件。

两边都限 4000 个文件，防止一个巨包把手机卡死。

### 3. `<shrink>`：发图前先压

`<shrink path="/sdcard/a.jpg" width="1280"/>`，先 `inJustDecodeBounds` 读原始尺寸算 `inSampleSize`（按 2 的幂降采样，比直接 createScaledBitmap 省内存），再等比缩到目标宽，输出 JPEG 86。原图 4000×3000 直接上传到 DeepSeek 很慢，压到 1280 宽通常只有几百 KB。

### 4. 长按「发送」= 语音输入

走系统 `ACTION_RECOGNIZE_SPEECH`，识别结果追加到输入框（不是直接发送，还能改）。没有语音服务的机器会明确说"这台机器没装语音识别服务"，不会静默无反应。

国内 ROM 多半带讯飞/搜狗引擎，能不能用取决于机器；不行就当这个功能不存在，不影响别的。

### 5. `<say>` / 读气泡

`<say>要读的话</say>` 用系统 TTS 读出来，`<shutup/>` 停。AI 气泡长按菜单多了「朗读这条」。

TTS 实例是懒加载的：第一次调用时初始化，如果引擎还没就绪，这句话会排队，`onInit` 回来再读，不会丢掉第一句。系统提示里限定了"只在用户说要听、或场景明显需要时才用"，避免每句话都念。

### 6. 顺手修的

气泡长按菜单原来只有 4 项，加「朗读」后索引全变了，所以改成按 `type` 计算偏移——AI 气泡 5 项、其他 4 项，逐个对上，不留"点了朗读却触发删除"这种错位。

## 没验证

`<http>` 没在真机上打过真实接口（当前环境只有编译能力）；`<say>` 依赖设备有没有中文 TTS 引擎；语音输入依赖系统识别服务。这三处都是"能用就用、不能用会明确报原因"，不会静默失败。

## 0.35：0.34 有一半工具是"哑的"，这次接上了

写 0.34 的时候我把新工具的执行分支插错了位置——插进了 `describe()`（负责给日志写"工具 N：正在干什么"的那段），而不是 `run()`（真正执行的那段）。后果是：工具能被识别、日志里也会显示"设备信息"这种描述，但执行时走到 `run()` 末尾直接返回"不认识这个工具"。

更难看的是这个错误不报编译错——两段方法都返回 `String`，`wrap(...)` 在哪儿都能编过。0.34 的 dex 校验我只查了字符串在不在，没查执行路径，所以漏了。

顺着这条线查，发现**更早就有同样的问题**：`<ui/>`、`<auth/>`、`<mode/>` 从 0.20 / 0.22 / 0.29 加进来时就一直只在 `describe()` 里，`run()` 里没有对应分支。也就是说 `<ui/>` 这些工具在真机上大概一直是"不认识这个工具"——只是没人连着试。

### 这次实际做了什么

- 在 `run()` 里补齐 16 个分支：`ui`、`auth`、`mode`、`apps`、`sysinfo`、`find`、`vol`、`sleep`、`appinfo`、`intent`、`http`、`zip`、`unzip`、`shrink`、`say`、`shutup`
- `run()` 里 `if` 的缩进是 12 空格（在 `try` 里面），`describe()` 是 8 空格。之前用 12 空格的锚点去替换，锚点不存在时 Python 的 `replace` 静默失败，脚本还打印了 ok——这次换成先 `assert` 锚点存在再替换
- `TAGISH` 正则也补全了：它的作用是判断"代码块 / 反引号里的内容要不要当成工具保留"，原来只认 exec/read/tap 这些老工具，AI 如果写成 ` ```<ui/>``` ` 会被整块删掉，现在全部工具名都在里面

### 验证方式换了

不再只 grep 字符串。现在用 `grep -a "Authorization" classes.dex` 这类**只有执行分支才会出现的字面量**做存在性检查：`Authorization` 来自 `<http token="...">` 拼头，`inSampleSize` 来自 `<shrink>`，两处都在，才认为真的接上了。

## 哪些还是"只有静态验证"

16 个分支都能编译、dex 里能找到执行路径专属字符串。但 `<apps>` 的耗时、`<find>` 的深度、`<http>` 的真接口、`<say>` 的中文引擎、语音输入的系统识别服务，仍然只有真机能证明。

## 0.36：文件该能改了，闹钟该能定了

0.35 把执行路径接上之后，这一版补的是"改文件"和"定时提醒"——这两件事以前只能靠 `exec`，而 `exec` 在没有 shell 权限时是废的。

### 1. 七个文件管理工具（不需要 shell）

| 工具 | 说明 |
| --- | --- |
| `<mkdir path="..."/>` | 建目录（多层一次建） |
| `<cp from="..." to="..."/>` | 复制文件或整个目录；目标是目录时自动放进里面 |
| `<mv from="..." to="..."/>` | 移动；同一分区走 `renameTo`，跨分区自动降级成"复制+删源" |
| `<rm path="..."/>` | 删文件；`dir="1"` 删整个目录（递归，上限 5000 项） |
| `<rmdir path="..."/>` | 只删目录 |
| `<grep path="a.log" pattern="error" max="40"/>` | 按行搜内容，返回行号，最多 200 行命中 |
| `<replace path="a.txt" find="旧" repl="新"/>` | 改内容，**自动留 `.bak`**；`find` 以 `re:` 开头当正则 |

`<replace>` 的字符串模式一开始写错了：用 `out.substring(0,i) + rep + out.substring(...)` 一边改一边用原串索引，替换长度一变索引就错位。改成扫描原串、拼新串，才正确。

`<cp>`/`<mv>` 遇到目标已存在直接拒绝而不是覆盖——这个 app 里的操作没有回收站，覆盖等于数据消失。

### 2. `<alarm>` 定闹钟

`<alarm hour="7" min="30" label="起床"/>`，走系统 `ACTION_SET_ALARM`，会弹系统确认，点了才生效。顺带在 `<sysinfo/>` 第一行加了当前时间（`yyyy-MM-dd HH:mm 星期`）——不然 AI 算"明早七点"很容易算错，尤其是跨零点。

### 3. 加了一个工具一致性自检脚本

0.34 那个"工具只在描述里、没有执行分支"的问题，本质是**没人核对过 known / run / describe 三处是否对齐**。现在工程里放了 `checktools.py`：

- 解析 `known()`（哪些标签算工具）
- 解析 `run()`（哪些真的会执行）
- 解析 `Agent` 里特判的（shot/image/file/fileread）
- 解析 `describe()`（哪些会在日志里显示）

三者对不上就退出码 1。当前 48 个工具全部对齐，`wait` 缺描述也一并补了。以后加工具先跑这个脚本，不会再出现"能识别但不执行"。

## 0.37：把"说了不做"和"手滑删库"这两个坑填了

这次没急着加新花样，先把两件会真正坏事的东西修掉，再补几个顺手的小功能。

### 1. 代理没开的时候，AI 说了但不做（最要命的那个）

以前的行为：代理没开 → 你在聊天框让 AI"帮我看看截图""把那个文件删了" → AI 一本正经回一句 `<shot/>` / `<exec>…</exec>` → **什么都不发生**，你只看到一行灰字"未开始代理，收到回复只记账"。这就是"它明明会却不动手"的来源。

现在：

- 检测到回复里带工具标签、而代理没开时，会明确告诉你"这条里有工具请求，但代理没开"，并在快捷条出现一个新按钮 **接手**。
- 点「接手」，直接把上一条回复里的工具按顺序执行，不用再复述一遍、不用重开代理。
- 同一轮里最多接手上一条，执行完就停，不会顺手把你没让做的事一起干了。

顺带修了一个隐藏问题：`lastReplyText` 原来只在"代理没开"的支路里赋值，代理跑着的时候是空的，导致"重放上一条"根本拿不到内容。现在 `onReply` 一进来就存。

### 2. 删目录不再"一键清空相册"

`<rm dir="1"/>` 是递归删除。之前唯一的保护是"路径必须存在"，等于 AI 写错一个路径就可能把相册清掉，而这个 app 没有回收站。

现在 `Fs.risky()` 做两层硬拦：

| 被直接拒绝的路径 | 为什么 |
| --- | --- |
| `/`、`/sdcard`、`/storage`、`/storage/emulated/0`、`/data`、`/system`、`/vendor`、`/proc`、`/dev`、`/mnt` | 整机级路径，删了就是砖 |
| `/data/data`、`/data/user` | 所有应用的私有数据 |
| `/sdcard/{DCIM,Pictures,Android,Download,Music,Movies,Documents,Tencent,weixin}` 以及它们下面**一层**子目录（如 `/sdcard/DCIM/Camera`） | 照片、聊天记录的常见位置 |

拦下来时返回的是 `error:` 而不是静默失败，AI 会读到"这个目录太大，先精确到具体子目录"，自己往下钻。要删 `/sdcard/DCIM/Camera/2024` 这种具体目录仍然允许。

### 3. 覆盖写文件前自动留 .bak

`<write>` 是直接截断重写的。写错一次，原文件就没了。

现在覆盖已有非空文件时，先把它复制成同目录的 `<原名>.bak`，再写新内容，返回值里也会说明。这里踩到一个自己挖的坑：`Fs.cp` 遇到目标已存在是**拒绝**的（故意的，防覆盖），所以第一次写出来时 `.bak` 只在第一次生效、之后就静默失败了——补了"先删旧的 .bak 再复制"。

### 4. 新增 `<cap>`：截图存文件

`<shot/>` 是把截图发给 AI 看，`<cap path="/sdcard/x.jpg" q="90"/>` 是把当前屏幕存成文件留在手机上（`.png` 走无损，其它走 JPEG 质量参数）。用途：留证据、给别的应用当输入、批量记录操作过程。

### 5. 找界面元素不用再"全量读一遍再数编号"

- `<ui q="登录"/>`：只列文字/ID/类型里含"登录"的元素，元素多的界面（微信、淘宝那种上百个节点）能少读 80% 的内容。
- `<click text="登录"/>` 原来只按 `getText()` 精确/包含匹配，匹配不到就报"屏幕上没找到文字"。很多按钮其实没有 text、只有 `contentDescription`（返回箭头、扫一扫、更多这种图标按钮都是）。现在 `Screen.clickText` 失败后会自动用无障碍树再找一遍（那里 text 是 getText 或 contentDescription 兜底），并往上找 6 层可点击父节点。

### 6. 其它小修

- `<sleep>2</sleep>`（把秒数写在标签体里）以前被忽略成 1 秒，现在能读；`sec="0"` 也不再当成"不给参数"。
- 快捷条加了 **复制**（复制最后一条 AI 回复全文）、**诊断**（不用再进"更多"）、**清屏**（只清屏幕，存档还在）。
- 删目录表里提到的 `risky()` 判断对 `top` 目录做了归一化，`/sdcard/DCIM/` 带尾斜杠也能命中。

### 7. 一个"防复发"的改动：工具名单只留一份

0.35 那次事故（工具只在 describe 里、run 里没有分支）之后，`TAGISH` 正则还是手写的工具名清单，结果每加一个工具就要在**五个地方**同步改：`NAMES`、`run()`、`describe()`、`TAGISH`、`Docs`。少一处就出 bug——这次就发现 `rm/mkdir/cp/mv/grep/replace/alarm/cap` 全都不在 `TAGISH` 里，代码块包着的这些标签会被当成普通代码块整段丢掉。

现在 `NAMES` 是唯一清单，`known()` 和 `TAGISH` 都从它生成。加工具只需改：`NAMES` 一行 + `run()` 一个分支 + `describe()` 一条。`checktools.py` 也改成优先解析 `NAMES` 数组（旧的 `n.equals()` 解析留着兜底），跑出来依旧是"工具总数 49 / 一致性检查通过"。

### 这次仍然只有静态验证

没有真机，所以下面这些依旧只是"代码在、编译过、dex 里有字符串"：`<cap>` 存图、接手按钮的完整流程、`ui q` 在真实复杂界面上的过滤效果、`.bak` 在真机存储上的写权限、`risky()` 对各家 ROM 路径的覆盖度（有的机器相册在 `/sdcard/Pictures`，有的在 `/sdcard/DCIM`，MIUI 还可能在 `/sdcard/MIUI`）。


## 0.38：让它能"带路"，也让它别在同一个地方摔两次

这轮分两块：补上"AI 明明知道该怎么做、却只能嘴上让你自己去设置里找"的断点；再把上一轮加的保护改成两档，别把该能干的活也一起拦了。

### 1. `<settings name="…"/>`：缺权限时直接把人带到那个页面

以前 AI 只会说"请到系统设置里打开无障碍/所有文件访问/电池白名单"，用户得自己一层层翻菜单——这是这类工具最容易被放弃的地方。

现在支持直接跳：

| name | 跳到 |
| --- | --- |
| `accessibility` | 无障碍服务列表 |
| `storage` / `files` | 本应用的"所有文件访问"（Android 11+ 走 `MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`，更老的落到应用详情） |
| `battery` | 本应用的电池优化白名单 |
| `notification` | 本应用的通知设置（带 `APP_PACKAGE` / `app_uid` 两个 extra，各家 ROM 认其中一个） |
| `overlay` | 悬浮窗权限 |
| `usage` | 使用情况访问 |
| `write` | 修改系统设置 |
| `wifi` / `dev` / `home` / `app` | 对应系统页 |

打不开就退回"让用户自己找"，不会静默失败。

### 2. 三个零权限的小工具

- `<torch on="1"/>` / `<torch on="0"/>`：手电筒。走 `CameraManager.setTorchMode`，**不需要 CAMERA 权限**。找灯的逻辑是两轮：先找"有闪光灯且是后摄"的，找不到再退而求其次找任意有闪光灯的——有些机器摄像头 ID 顺序不规整。
- `<notify title="搞定" text="文件已发到微信"/>`：发系统通知。和"AI 回复"共用 `tyxy-chat` 渠道，不额外建渠道；`notify id` 用时间戳取模，多条不会互相覆盖。
- `<key name="lock"/>`：锁屏，走无障碍 `GLOBAL_ACTION_LOCK_SCREEN`（Android 9+，低于 9 明确报错而不是装作成功）。

### 3. `<open>` 现在认应用名

以前只认包名。AI 写 `<open pkg="微信"/>` 就一路失败（`getLaunchIntentForPackage("微信")` 返回 null，monkey 也 aborted），然后它只能去 `<apps>` 里翻包名再来一次。

现在包名里没有点号时，先按应用名匹配：先找 `label` 完全相同的，没有再找"包含"或包名包含关键词的，找到就用真实包名启动，回执里会写"按名字「微信」找到 com.tencent.mm"。这样少一轮往返。

### 4. `<type>` 找不到焦点时自己找输入框

以前只认 `findFocus(FOCUS_INPUT)`，拿不到就掉到 shell `input text`——中文必挂。现在会遍历无障碍树找第一个 `editable` 元素，先点一下它（聚焦），再重新取焦点写文本。三步都失败才落到 shell。

### 5. 删大目录改成两档

上一轮把 `/sdcard/Download`、`/sdcard/DCIM` 这类目录一律拦死，结果用户说"把下载目录清空"时 AI 也删不了，只能回一句"这个目录太大"——保护过头了。

现在是两档：

- 默认拦，返回的错误里明确写着"确认要删就加 `force=\"1\"`"。
- AI 在用户明确要求时加 `force="1"` 就放行。
- 但 `/`、`/sdcard`、`/storage/emulated/0`、`/data`、`/system`、`/vendor`、`/proc`、`/dev`、`/mnt` **无论加不加 force 都拒绝**——这一档不设例外。

### 6. 步数到上限不再"悄悄停"

以前 30 步用完直接 `stop()`，日志里一行"步数到上限"，用户感觉是"它自己不动了"。

现在除了日志，还会在聊天里明确说"这轮跑到上限、任务可能没完、点继续接着跑、嫌小点上面的步骤调大"，并且把中断点存进任务记录。顺带修了一个假指引：原来写的是"更多 → 步数上限"，实际入口是工具栏上的「步骤」按钮。

### 7. 工具数

52 个，`checktools.py` 一致性通过（`NAMES` 与 `run()`/`describe()` 三处对齐）。

### 依旧只有静态验证

`<settings>` 各页面在不同 ROM 上的实际可达性、`setTorchMode` 在相机被占用时的行为、`GLOBAL_ACTION_LOCK_SCREEN` 在国产 ROM 上是否被拦、`<open pkg="微信">` 的按名匹配在装了同名/多开应用时的选择结果——这些都要真机才能确认。


## 0.39：把发给 AI 的提示词重做了一遍（结构化 · 英文 · 更省 token）

上一版的系统提示是一段中文长句拼起来的"小抄"，问题有三个：

- **结构混乱**：角色、规则、工具、手册目录混在一段里，AI 容易只看前半段。
- **中文占 token**：同一句话中文比英文多 1.5～2 倍 token，而这段提示每开一次代理都要发一遍，是纯成本。
- **规则散落**：一次一个工具、失败怎么办、什么时候停，这些散在几句话里，没有形成可执行的循环。

现在整段提示改成英文分节结构，中文只保留一句硬约束"所有面向用户的文字必须用简体中文"。工具标签、属性名保持原样。

### 新的提示词骨架

| 段 | 作用 |
| --- | --- |
| `ROLE` | 你是手机上的大脑，不能直接碰设备，只能发标签 |
| `LANGUAGE` | 面向用户的话必须简体中文；标签和属性值不动 |
| `LOOP` | 五步循环：读结果 → 决定一个动作 → 停 → 看 error 换法 → 收尾 |
| `RESULT FORMAT` | `<result tool meta="ok/error/denied">` 是唯一事实来源 |
| `OUTPUT RULES` | 不编结果、不宣布成功、不复述工具输出、不重复句子、最终只报改了什么/在哪/还有什么不知道 |
| `PERMISSION REALITY` | `via=app` 不是语法错；缺权限用 `<auth/>` / `<settings/>`；零权限工具清单 |
| `TOOL CHEATSHEET` | 一行一类工具，替代原来分散的几句 |
| `KNOWLEDGE` | 手册目录（英文）＋"不够再 `<help topic>`，别整本读" |
| `START` | 先回一句中文确认就绪 |

### 顺带改的两处

- `Docs.INDEX`（每次都会附带的目录）翻成英文紧凑列表，`<help>` 的正文细节仍是中文——那部分是按需读取的，不必为它牺牲可读性。
- `Memo.promptBlock`（长期记忆块）标题和用法说明改成英文，记忆正文保持用户写的原文不动。

### 为什么要动"和 DeepSeek 来回的逻辑"

这一版的 `LOOP` 段不是装饰。它对应代码里真实的三条硬规则：

1. **一次一个工具**（`Tools.run` 只取前 3 个，其余丢弃）；
2. **同签名连续 4 次会被拦**（`sigs` 计数），所以提示里直接写"别重复同一个调用 4 次"；
3. **单条结果 3000 字符截断**，所以提示里要求"自己收窄查询，别要全量"。

以前这三条只在代码里拦，AI 不知道，撞了才改；现在写进提示，第一轮就不会撞。

工具数仍是 52，`checktools.py` 通过。提示词长度约 4.1k 字符（原来中文版同等信息量约 6k+）。


## 0.40：发送这一步彻底改成"发没发出去，看结果说话"

真机反馈三条，指的都是同一处：输入框里字进去了，按了发送，消息其实没走；界面上又"莫名其妙停了"。原因查下来是三件事叠在一起。

### 1. 以前的"成功"是假的

旧 `send()` 的判定只有一句：**输入框清空了就算成功**。于是有两条路会谎报：

- 点到的按钮根本不是发送键（页面上一堆圆形按钮：上传、深度思考、联网搜索），点了没反应，但某次 Enter 误触把输入框清了 → 报成功；
- 点对了、消息也被服务端静默拒了，输入框照样被清空 → 报成功。

结果就是"看起来发了，实际上没去"。现在判定换成**页面事实**：

发送前先记下 `document.body.innerText` 里这段文本（取前 24 字）出现几次，发完再数一遍，只有**出现次数真的增加了**才算发出。文本不进 `innerText`（textarea 的 value 不在里面），所以这个判据不会被输入框本身污染。

### 2. 按钮不再"猜一个"，改成按分数排队逐个试

`candidates()` 给每个候选按钮打分：

| 加分 | 减分 |
| --- | --- |
| `aria-label`/`title` 含"发送/send/submit" +100 | 含"上传/附件/语音/深度/思考/联网/搜索/工具/停止" −200 |
| 紧贴输入框右侧（-90～240px）+30 | disabled / aria-disabled −60 |
| 与输入框垂直居中 +20 | 带 `img` 图标的 −5 |
| class 含 `primary/send/submit` +15 | |
| 内含 `svg` +10 | |

取前 3 名依次点击，每次点击后最多等 1.8 秒看 `innerText` 有没有变。三个都不行，再试焦点 + `Enter`、再试 `Ctrl+Enter`。全部失效才抛错，并且错误里带上试过的候选（label/class/tag），下次一看就知道页面改成什么样了。

失败时**不再清空输入框**，草稿还在，重试不用重打。

### 3. 回执超时不再当成功

Java 侧原来只看 `ack` 里有没有 `"ok":false`；如果 JS 一直没回（`ok:null` / `running`）或者根本没回执，会被当成成功继续往下跑，`Rate` 也记了一笔。现在：

- `ok:null` / 仍含 `running` → 判失败，明确告诉你"等回执超时，这条可能没发出去"；
- 连续失败计数，到第 3 次在聊天里直说"先点右上「网页」看页面状态：被踢回登录、弹了验证、还是输入框没拿到内容"；
- 但 JS 端加了反过来的兜底：如果 `send()` 抛错、可文本其实已经在对话里出现了，回执记 `sent-unconfirmed` 并按成功处理——避免"已经发出去了却报失败"导致重发两遍。

### 4. "莫名其妙停了"现在会告诉你为什么

`stop()` 以前只把状态改成"已停止"，聊天里一个字都没有，所以看起来像自己停了。现在带原因：

`代理已停：跑到步数上限 / 你点了停任务 / 通知栏里点了停止 / 手动停止或内部原因。点「开始代理」或「接手」可继续。`

### 5. 两个拖慢速度的坑

- `uploading()` 原来在**整页**找 `[class*="loading"]`，页面上任何一个转圈元素都会让它等满 `48 × 250ms = 12 秒`，每次发送前白等。现在只在输入框附近（`composer()`）找，并去掉过于宽泛的 `loading`。
- `inputEl()` 原来只判 `offsetParent !== null`，零宽隐藏的 textarea 也算"可见"，写进去的字其实没进 React。现在要求宽度 > 80、高度 > 12；找不到 textarea 时再尝试可见的 `[contenteditable="true"]`，写入走 `execCommand('insertText')`。

### 6. 顺带

- `setValue`/`tailOk` 全部改成兼容 `textarea` 与 `contenteditable` 两种输入框。
- 自动步骤让路给你手动消息时，聊天里会留一行提示，不再静默丢弃。

### 还是静态验证

没有真机，所以这一版最需要你回传的是：发一条消息后，日志里那句是 `已发送（点按钮 0：…）`、`已发送（回车）`，还是 `点了 N 个候选按钮又试了回车…`。第三个会直接把候选列表打出来，那就是改选择器的依据。


## 0.41：给"我看不到你手机"这个死结，装了一只眼睛

前面几版每次修发送，靠的都是你一句话描述"没发出去"。没有真机，我只能猜按钮长什么样、输入框有没有拿到。这一版把"猜"变成"你自己能取证"。

### 1. 快捷条新增「体检」

点一下，弹窗里给三段：

**第一段是结论**（不需要你懂 JSON）：

| 看到这句 | 说明 |
| --- | --- |
| 设备没联网 | 先连网 |
| 当前页面没有输入框 | 停在首页 / 登录页，或被弹窗盖住 |
| 找不到候选发送按钮 | 页面结构变了，把这份记录发出来 |
| 页面正在生成回复 | 发送会先被拦下等它结束 |
| 输入框和候选按钮都在 | 再看日志里「已发送（…）」那行 |

**第二段是网页探针**：脚本版本号、URL、输入框的标签和几何尺寸、有几个 textarea / contenteditable、`sendBtn()` 拿到的元素、**按分数排行的候选按钮前 6 个**（分数 | 标签 | aria-label | class | 坐标尺寸 | 是否 disabled）、是否在生成、上次回执、**上次发送用了哪个策略**。

**第三段是最近 24 行日志**。

弹窗右下两个按钮：复制、存文件。把复制出来的那段贴给我，我就能直接改选择器，不用再猜。

### 2. 每个脚本都会报版本号

注入时会带 `window.__tyxyBuild = versionName`，探针第一行显示。以后你说"体检里 build 是 0.41"，我就能确认你装的是哪版，不会再出现"改了但你没装对"的扯皮。

脚本加载完会自己打一行：`脚本就绪 0.41：输入框就绪 · 候选按钮 3 个`。如果这行变成"当前页没有输入框"，问题就在时机或页面状态，不在发送逻辑。

### 3. 纯附件消息（只发图、不写字）以前会直接被拒

上一版把"输入框空"当失败，但发截图时正文可能为空（只有附件）。现在：

- 输入框空但附件在 → 允许发送；
- 判定改看**附件 chip 数量减少**且输入框清空，不依赖文本。

### 4. 小修

- 体检在后台线程读探针，日志改成在弹窗打开时先抓一份快照再传进去——避免 `StringBuilder` 被日志线程边写边读，偶发读到空。

### 这次最需要你做的

装完点一次「体检」→ 复制 → 贴给我。三件事我一次就能定：发送键到底是哪个元素、输入框是不是 contenteditable、以及上次发送走的是按钮还是回车。


## 0.42：把"点了没反应"拆成四种可能，逐个堵住

上一版靠体检取证；这一版不等取证结果，先把能想到的失败路径都补一遍——反正每一条都是独立的坑。

### 1. 点击不再只发 `click`

React 那套东西经常挂在 `onPointerDown` 上，纯 `element.click()` 有时候确实"点了没反应"。现在每次点击都按顺序派发完整事件链：

`pointerdown → mousedown → pointerup → mouseup → click`

`PointerEvent` 不存在的老内核退回 `MouseEvent`，再不行才用 `click()`。

### 2. 发之前先确认脚本还在

SPA 换路由会把页面上下文冲掉，`window.Tyxy` 就没了。那时 `evaluateJavascript` 静默失败，Java 只看到"没有回执"，用户看到"没反应"。

现在发送前先读一次 `String(!!window.Tyxy)`，为 false 就先重新注入、等 1.5 秒再发。多花几十毫秒，换掉一整类静默失败。

### 3. 生成中的等待从 8 秒提到 20 秒

原来只要页面在生成，等 8 秒就强行 `stopGen` 抢发送。这对付"上一轮卡住"是有效的，但会把正在写的好回复掐断——尤其是重生成。

现在给 20 秒。真要抢，20 秒后照样抢。

### 4. 新工具两个：`<regen/>`、`<copy/>`

- `<regen/>`：点页面的「重新生成」，让 AI 重写上一条。回执会区分三种结果——确认开始重写、点了但页面没反应、等不到回执。
- `<copy what="last|all"/>`：把最后一条 AI 回复（或整个聊天记录）复制到剪贴板。以前 AI 想"把这句给你复制好"只能让你自己长按。

`<regen/>` 有个坑写在这里：它依赖"重新生成/Regenerate"这几个字。如果 DeepSeek 换了文案，回执会是"点了但页面没反应"，那就该改词表了。

### 5. 体检里的结论又加了一条判据

探针多报 `build`（脚本版本）和 `cand`（候选按钮数量），结论段会先看联网、再看输入框、再看候选按钮、最后看是不是在生成。哪一环断了，第一行就直说。

### 工具数

54 个，`checktools.py` 通过。

### 老规矩

没有真机。这一版唯一能验证的是"代码在、逻辑自洽、编译过"。真机上如果还是发不出去，体检里的 `cand` 列表就是下一步的钥匙。


## 0.43：先解决"任务为什么自己没了"，再加定时

### 1. 找到"莫名停了"的一个确定原因

`onDestroy()` 里原来写的是：只要界面销毁就把代理停掉。问题是——系统内存吃紧时会回收后台 Activity，这就触发 `onDestroy`，于是任务被自己杀掉，日志停在半路，回来一看"代理已停"。

现在改成分三种情况：

- 你按返回键真的退出，而且开了保活 → **不停**，任务转后台继续，通知栏挂着停止按钮；
- 界面被系统回收（不是你要退出）→ 不停，只在日志里留一句"界面被系统回收，任务没停"；
- 你主动退出且关掉了保活 → 才停。

### 2. 新增「保活」

「⋯」→「保活」：

- 电池优化有没有放行，一键跳系统框（`isIgnoringBatteryOptimizations` + `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`）；
- 通知有没有被关（关了后台回复和定时任务都收不到）；
- 自启动管理页，按机型逐个试小米/华为/OPPO/vivo/魅族/三星/努比亚/联想的 Activity，试不到就退到应用详情页。

探不到就明说"没找到本机自启动页，试过哪几个"，不装懂。

首屏也只提醒一次，不烦人；「体检」弹窗里也带这三行。

### 3. 新增定时任务

「⋯」→「定时任务」，或者直接让 AI 用工具加：

```
<cron time="08:30" every="day" text="把今天的天气和课表发我"/>
<cron list/>
<cron del="12345678"/>
```

实现在 `Cron.java`：

- 存 `files/cron/list.tsv`，字段 `id 时 分 每天 启用 内容`；
- `setExactAndAllowWhileIdle` 排闹钟，能穿透 Doze；
- 到点由 `CronReceiver` 接住：App 在前台就直接发；不在前台就发一条高优先级通知，**点开即发**——因为 targetSdk 29 在 Android 10+ 不许后台直接拉起界面，硬拉会静默失败，与其假装成功不如给一个你点得到的入口；
- 开机、升级重装都会 `rearmAll()` 重排，不然重启一次定时全丢；
- 只跑一次的到点后自动删，每天的自动排下一次。

到点触发时走 `Agent.resume()`：不发说明书，直接置运行态、起保活、挂看门狗，然后把那条话当用户消息发出去——这样"定时让它干活"才真的会干，不是只发条消息完事。

没配电池白名单会提示一句，因为定时任务最怕的就是被系统按住不放。

### 4. 界面：AI 回复不再是原始 markdown

以前 `**加粗**`、`` `代码` ``、``` 代码块 ``` 全是原样字符糊在屏幕上，这就是"界面功能太差"最直观的一处。

现在 AI 气泡（只有 AI，用户自己的话不动）会做轻量渲染：

- `**文字**` → 去掉星号、真加粗；
- `` `代码` `` → 等宽 + 淡色底；
- ``` 围栏 ``` → 去掉围栏、整段等宽 + 淡色底。

超过 4000 字的回复直接走纯文本，避免流式刷新时反复重建 span 卡顿。标题和链接**不处理**——宁可少做，不做歪。

### 5. 顺手补的守卫

- `readJs` 加主线程检测。以前如果在界面线程调它，会自己等自己 1.8 秒再返回 null；现在直接跳过并记一行日志。
- `resume` 会重置 `step / steps / lastHandled / lastShown`。不重置的话，上次跑到第 30 步，这次一接管就顶到上限。
- 进程里没有界面时 `resume` 直接放弃，不去碰空引用。

### 工具数

55 个（新增 `cron`），`checktools.py` 通过。

### 还是那句实话

这台机器上没有安卓设备。定时任务的闹钟、开机重排、后台拉起、Markdown 渲染，全部只做到"代码在、逻辑自洽、编译签名过"。真机上第一次用定时任务，建议先设一个两分钟后的，看它到底响不响。


## 0.44：改名「蜥蜴 AI」，顺手补几处硬伤

### 名字

桌面图标、状态栏、通知、导出标题、无障碍说明、日志文件头，全部从「AI 终端」改成「蜥蜴 AI」。包名 `com.tyxy.agent` 没动——动了就是另一个应用，升不上去，数据也会丢。

### 1. 通知栏能看到 AI 正在干什么

以前前台通知永远是"代理循环进行中"，锁屏后根本不知道它卡在哪。

现在每一步都刷新通知：`第 7 步 · 点击坐标 (512, 1840)`。`setOnlyAlertOnce(true)`，不会反复响铃。WakeLock 从 6 小时提到 12 小时。

### 2. 硬拦截毁灭性命令

`Guard.risk()` + 弹窗确认是第一层，挡的是"看起来危险"的命令。但有些命令不该给用户点确认的机会——`rm -rf /`、`mkfs`、`dd of=/dev/block`、`chmod -R 777 /`、卸载 `com.android.*`、`reboot recovery`、往 `/system/` 里 echo。

这些现在在 `Exec.run()` 最前面直接拒绝，返回 `via=guard`：

> 我不执行这条：它属于「整盘删除」，一旦执行设备可能直接变砖。如果只是想清理某个目录，请给具体路径。

匹配用的是精确正则，`rm -rf /sdcard/Download/x` 照常执行，只会挡根目录。

### 3. 断网自动重试

`onReceivedError` 以前只写一行日志，然后页面就白着。现在主框架报 `-2 / -6 / -8 / -9`（DNS、连接、超时、重定向）时，25 秒后自动 reload 一次，40 秒内不重复重试。

### 4. 定时任务可以只提醒

`<cron>` 加 `notify="1"`：到点只弹系统通知，**不**把内容发给 AI。写作业提醒、吃药提醒这种不需要花额度，也不依赖网络。

界面上「新建定时任务」多一个勾选框「只提醒我，不交给 AI」。

### 5. 新工具 `<loc/>`

读最近一次定位（纬度、经度、精度、记录时间）。没权限时不说"失败"，而是说"去系统设置给蜥蜴 AI 开位置权限（粗略定位就够）"。只读 `getLastKnownLocation`，不主动申请定位，不后台偷位置。

### 6. 两条真话

- 这个包里**没有**任何后台持续定位、读取通知、读短信的能力，也不打算加。
- 定时任务在国产 ROM 上仍然可能被"省电策略"按住。这不是代码能解决的，得靠「保活」里的电池白名单 + 自启动。

### 工具数

56 个（新增 `loc`），`checktools.py` 通过。


## 0.45：让它敢问、会停、不闪退

### 1. 新工具 `<ask>`：AI 可以直接问你

以前 AI 不确定就只能猜，或者干脆停下来等你发现。现在它可以：

```
<ask>要删的是 /sdcard/Download 里哪个文件？给个名字</ask>
```

界面弹一个「蜥蜴 AI 在问你」，你打一句、点回答，答案直接作为回执回到 AI 手里，任务接着往下走。点「跳过」或 5 分钟不答，它会收到一句很明确的话：别重复问，用最保守可撤销的做法继续，实在没法继续就直说在等什么。

弹窗同时会写进通知栏（"在等你回答：…"），你不在界面里也看得到。

这是本轮最值得的一个功能——**不确定就问，比猜错再收拾强**。

### 2. 长结果不再硬截断

工具结果超过 3000 字时，以前直接砍掉，AI 永远看不到后面。现在：

- 全文写到 `files/out/out-<时间戳>.txt`；
- 回执里保留前 6 成 + 后 4 成；
- 末尾加一句「全文已存到 …，需要就 `<read path="…"/>`」。

上下文该省还是省，但信息不再真的丢掉。旧文件超过 40 个且放了 10 分钟以上会自动清。

### 3. 定时任务不再打断正在跑的任务

cron 到点时如果代理正忙（`busy`），以前会直接插一条消息进去，把正在做的事搅乱。现在跳过并说明：

> 定时任务到点了，但现在有任务在跑，这条先不发，避免把正在做的事打断。

宁可不发，不添乱。

### 4. 修一个会闪退的坑

`askBlocking` / `confirmBlocking` 都是在后台线程 `runOnUiThread` 弹对话框。如果这时 Activity 已经被系统销毁（就是 0.43 修的那个后台回收场景），`AlertDialog.show()` 会抛 `BadTokenException`——**主线程崩溃，整个 App 直接闪退**。

现在两个方法都先检查 `isFinishing() || isDestroyed()`，并且整段包了 try/catch。回收后要弹窗就直接放弃，不再把进程带走。

这东西平时不出现，一出现就是"用着用着突然没了"，很难查。

### 5. 连续失败熔断

连着 6 步工具都没成功（`meta="error"` / `"denied"` / `"blocked"` 都算），自动停：

> 连着 6 步都没成功，我先停了。翻一下上面的 ✗ 那几行，通常第一条就是真原因。

以前这种情况会一直重试到 30 步上限，白烧额度还看不出问题在哪。计步 6 是宽松值，偶发失败不会误伤。

### 6. 长任务的内存

- `steps` 超过 300 条从头裁；
- 调用签名表 `sigs` 超过 400 条清空重来。

这两个都只在超长任务里才触发，但不裁的话跑一天就是内存泄漏。

### 工具数

57 个（新增 `ask`），`checktools.py` 通过。


## 0.46：把"静默吞掉"的地方一个个挖出来

这一版没有新工具，全是"以前悄悄做错、你还不知道"的地方。

### 1. AI 一次发太多操作，以前直接丢掉

`Tools.parse` 最多认 3 个标签，第 4 个开始**静默丢弃**——AI 以为做了，实际上没做，然后接着往下跑，越跑越偏。

现在两处都说话：

- 界面：「AI 一次发了 5 个操作，这里只执行前 3 个，剩下的没做」；
- 回执末尾追加一句给 AI：「你这次一次发了 5 个标签，只执行了前 3 个，剩下的没做。以后一次只发一个。」

不猜、不假装，缺了就明说缺了什么。

### 2. 发送判定不再反复重排页面

`bodyText()` 每次都读 `document.body.innerText`，而读这个属性会强制浏览器重算布局。长对话页面里 `waitDelivered` 每 300ms 调一次，一次发送就是十几次全页重排——手机上"点发送之后卡一下"多半是这儿。

现在加 220ms 缓存：判定窗口 1.8 秒里能省掉一半以上的重排，判定结果不受影响（缓存过期就重读）。

### 3. 长期记忆不会越写越胖

`Memo` 每次任务结束都会追加一段「### 时间 任务」，跑几十次就顶到 6000 字上限，然后 `promptBlock` 只取最后 2600 字——**早期的记忆和用户手写的那部分会一起被挤掉**。

现在 `append` 之后自动治理：超过 4200 字时，保留手写头部（最多 1200 字）+ 从最新往前累加到 2800 字的任务块，旧的按块整段丢弃，并且日志里说一句"已按任务块裁掉最旧的部分"。丢的是最没用的，留的是你写的和最近的。

### 4. 会话被删了会自动退回首页

DeepSeek 里删掉过的对话，App 还记着那个 URL（`Cfg.chatUrl` 持久化），每次启动都打开一个"对话不存在"的页面，AI 就一直说页面不对。

现在页面加载完 3 秒后检查一次正文，出现「对话不存在 / 会话不存在 / 该对话已被删除 / 找不到该对话 / Conversation not found」就清掉记录并回首页。用词卡得比较死，正常聊天里不会误触。

### 5. 新增「动手前每次确认」（默认关）

设置里多一个开关：勾上之后，每一次点屏幕、输入、滑动、长按、按键都会先弹窗问你，拒绝就回给 AI 一句"用户拒绝了这一步，换个更保守的做法"。

给刚上手、还不敢让它乱点的人用。老手别开，不然每一步都要点一下。

### 6. 顺带

- 截图用完即删（`<shot/>` 一直是这样），`<cap/>` 是你明确要留文件才保留，两者不混淆；
- 长结果落盘目录超过 40 个文件且超过 10 分钟自动清。

### 工具数

57 个（0.48 起 58 个），`checktools.py` 通过。


## 0.47：改骨架，不是加功能

前六版都是"发现一个坑补一个"。这一版动的是结构——因为有几个毛病反复出现，根源不在某一处代码，而在没有骨架。

### 1. 新增事件流（`Evt`）

以前出问题，唯一线索是你的一句"莫名其妙停了"。日志是给人看的散句，分不清是"没发出去"还是"发出去了但没回"。

现在每个关键动作都写一条结构化事件到 `files/evt/e-日期.jsonl`：

```
13:02:11.204  send    begin 128字 手动
13:02:12.918  send    ok 1714ms 手动
13:02:14.002  recv    AI 回复 96字，解析到 1 个工具：exec
13:02:14.110  exec    exec ok 2331ms 执行命令：ls -l /sdcard
13:02:17.882  send    begin 1204字 回填
13:02:20.001  send    fail 2119ms 回填
13:02:22.014  send    retry 1
```

哪一环断的，一眼就能看出来。写入走独立线程队列，不阻塞主流程；单个文件超 8 万字符只读尾部；7 天后自动清。

「⋯」→「事件流」可以看最近 60 条、复制、导出成一个 txt 文件。

「体检」里也接了最近 10 条事件——以后你截图体检，我能直接看到链路断在哪。

### 2. 每步执行收进一条管线

原来 `loop()` 里塞了十三件事：去重、确认、风险判断、分派、界面比对、记步骤、记账、熔断、打气泡、等间隔、超长提醒、发送、失败停。

现在是 `executeStep(call)` 一个方法负责"做好这一步"，`loop()` 只负责"走下一步"。以后要加任何横切能力（超时、脱敏、审计），改一处就够，不用担心漏掉某个分支。

同一次重构也修掉了一个隐患：`exec` 的风险确认以前没判 `UI == null`，进程没有界面时会空指针。

### 3. 工具名不再区分大小写

AI 偶尔会写 `<TAP/>` 或 `<Exec>`，以前直接当"不认识的工具"丢掉。现在 `known()` 用 `equalsIgnoreCase`，解析出来的名字统一转小写，下游 `c.name.equals("tap")` 不受影响。

### 4. 内置自检（`SelfTest`）

「⋯」→「自检（逻辑层）」，跑 38 条纯逻辑断言，不碰任何真机能力：

- 标签解析：自闭合 / 成对 / 属性含空格 / 中文值 / 大小写 / 代码块内 / 行内代码 / 未知标签 / 多标签 / 纯聊天；
- 工具表：数量、重名、每个工具都有说明（逐个 `describe` 冒烟）；
- 定时：补零格式、下一次触发时间在 23:59 和 00:00 两个边界上算得对不对；
- 命令护栏：12 条正反用例；
- 危险路径：`/`、`/system` 拦、普通路径放行；
- 事件流：转义、截断、字段解析。

**这一条马上就有回报**：写断言时发现护栏正则 `rm -rf /(\s|$|\*)?` 末尾那个 `?` 让分组变成可选，结果**所有** `rm -rf /xxx` 都会被拦——包括正常的 `/sdcard/Download`。已经改成必选分组，并补了一条"删系统级目录"的规则（`rm -rf /sdcard` 拦，`rm -rf /sdcard/Download` 放行）。12 条正反用例全部符合预期。

这就是自检的意义：没有真机，逻辑层也得能自证。

### 5. 目录

```
src/com/tyxy/agent/  (31 个类)
├── MainActivity 界面与 WebView
├── Agent        状态机、发送、回复解析
├── Tools        标签解析 + 55 个工具的执行体
├── Evt          事件流（新）
├── SelfTest     逻辑自检（新）
└── ...
files/evt/       事件流文件（新）
```

### 工具数

57 个（0.48 起 58 个），`checktools.py` 通过。


## 交付方式变了

从这个版本起不再分三个文件，直接给一个整合 zip：里面是 apk、源码、README。省得三个链接对着下。

# 0.48

这一版专门收拾"点了没反应 / 老是弹分享面板"。

## 那个"选择对话 / 创建分享链接"面板

你截图里那层，是 DeepSeek 网页的分享选择器。它一盖上来，输入框和发送键就都点不动了，所以表现就是"字打进去了，但没发出去"。

现在的处理分四层，不赌一条路：

1. **认出来**：`role=dialog`、`modal`、`mask`、`overlay`、`dialog` 五种选择器全扫一遍，宽高都过 200 才算弹层（小气泡、tooltip 不算）。
2. **分清楚是什么**：弹层文字里有"登录/验证码/人机验证/扫码"就**不关**，直接把话甩给你——"这层是登录，你自己登"。不然我把登录框关掉，你永远登不上。
3. **关掉**：先在里面找"取消 / 关闭 / Cancel / Close / ×"的文字按钮，按真实点击序列打一遍；找不到就往页面发 ESC。两条都不行才算失败。
4. **发送前兜底**：`send()` 和 `typeAndSend()` 开头都会先看一眼有没有弹层，有就先清场再写再发。清不掉就直接报错，让你点「网页」手动点取消——不会闷头失败。

另外候选按钮打分里，带"分享 / 发布 / 编辑 / 删除 / 点赞 / 复制 / 重新生成"字样的直接扣 500 分，基本不会再误点。

新增工具 `<dismiss/>`，什么时候想手动清场就发它。工具总数 57 → 58。

## 发送改成三级瀑布，每级都要"看见"才算成功

以前点不出去就干等。现在是：

- **L1 按钮**：候选最多 3 个，逐个点，每个点完等 1.8 秒看对话里有没有这条。
- **L2 回车**：Enter 一次，不成就 Ctrl+Enter 一次。
- **L3 表单**：`form.requestSubmit()` 兜底。

每级失败才往下走，成功后立刻返回，不会重复发。

## 顺手修掉的两个真 bug

**一、点了跟没点一样**：以前是直接对按钮派发事件，不管它中心点有没有被别的东西盖住。现在先用 `elementFromPoint` 探一下——命中不了就跳过这个候选，日志写"被别的东西盖住了"。这也是"植入文字没点发送"的一个直接原因。

**二、发成功却被判失败，于是发两遍**：以前拿草稿前 24 个字去正文里数，可 markdown 的 `*`、`` ` ``、`#` 在渲染后是消失的，数不到就判失败，接着又按一次回车。现在改成从草稿里抽最多 4 段**纯文字**（去掉 markdown 和标点，每段 6–18 字），任一段出现次数变多就算发成功。

## 还有一处：回车事件的 code 字段发错了

`KeyboardEvent` 的 `code` 被塞了 `13`，那是 `keyCode`。有的前端会读 `e.code === 'Enter'`，读到数字就当成没按回车。现在改成发 `'Enter'` 字符串。

## 体检多了"弹层"一栏

`probe()` 输出里多了 `modal` 字段。体检结论的优先级变成：没联网 → **有弹层** → 找不到输入框 → 候选为空 → 正在生成。下次再出这毛病，点「体检」直接把结论拍给我。

## 状态

- 58 个工具，`checktools.py` 一致性通过
- `node --check` 通过
- 签名沿用老证书（SHA-256 `a167fc8e...3179e`），可以直接覆盖安装
- 照旧没有真机，以上全是静态校验

# 0.49

这一版把 AI 回复里的东西拆开了。

## 工具调用变成抽屉

以前一整条回复是一个大 TextView，`<exec>` 连标签带命令全糊在正文里。现在一条回复会切成几块：

- 普通文字 → 自己的气泡块
- 每个工具调用 → 一张小卡：`▸ exec · pm list packages -3 · 2 行`

**点一下卡头就展开**，命令原文用等宽字体显示出来；**再点一下收起**。正在跑、还没闭合的标签是金色描边加「执行中」，跑完变绿色描边。

展开后底下有一行「查看全文 ⤢」，点它弹一个小窗口，里面是完整原文，可选中、底下有「复制」。嫌点两次麻烦的，直接长按卡头也是这个弹窗。

长按正文任一段，弹同一个窗口，看的是这一整条的全文。

## 顺带修掉"竖排单字"

你截图那串 `p
m

 p
a
t
h` 不是 AI 输出的，是渲染出来的。原因两个：

1. 整条消息塞一个 TextView，又放在横向 LinearLayout 里用 wrap_content，长串等宽字符算宽度时塌掉了。
2. 没设 `breakStrategy`，Android 默认的断行策略对这种长串处理很差。

现在每段是 `MATCH_PARENT` 的独立块，并且统一设了 `BREAK_STRATEGY_SIMPLE` + 关掉连字符。不会再一字一行。

## 流式别把手机拖死

分段要做 DOM 重建，如果每个字都重来一遍会卡。现在：

- **结构没变**（还是那几段）就只改最后一段的文字，220ms 内不重复干
- **结构变了**（新冒出一个工具卡）立刻重建
- 卡在节流窗口里时补一次延迟渲染，保证最后几个字不丢

## 别的

- 气泡上限 60 条也管到新容器了，翻老聊天不再越滚越卡
- 「导出聊天记录」认得出新结构，AI 那段不会漏
- 58 个工具，`checktools.py` 通过
- 签名没变，照旧覆盖安装

# 0.50

这版动的是"失败了怎么办"和"停了以后怎么接"。

## 执行结果也变成抽屉

以前每跑一步就是一行 `✓ 唤起授权弹窗 · 0.095s`，想看点开到底返回了啥没地方点。现在是张细卡片：

- `✓ 描述 · 0.1s ▸`
- 点一下展开，看这一步真正返回的内容（去掉了 `<result>` 这些壳）
- 再点收起；右边「全文 ⤢」或者长按，弹窗看完整原文，可复制
- 成功绿描边，失败红描边

## 失败自动附诊断

以前失败了就把原始报错甩回去，AI 有时会原地重试同一条，一直撞墙。现在 App 会先看一遍错误内容，归类后在结果里塞一句 `<hint>`：

| 报错里出现 | 给的提示 |
|---|---|
| Permission denied / EACCES | 先走 `<auth/>`，/data/app 这类目录普通权限读不了是正常的 |
| Permission Denial / SecurityException | 可能要 root 或用户手工授权，先 `<ask>` 问 |
| No such file / not found | 先 `<ls>` 看真实名字，试试 `/system/bin/` 或 toybox |
| Unknown option / unrecognized | 这台机器的 toybox 不认，换朴素写法或先 `--help` |
| timed out | 命令太重，缩小范围或用 dumpsys 原生统计 |
| meta="error" | 参数名可能写错，对照说明书 |
| 空返回 | 参数缺项或没执行到 |

说明书里也加了一句，让 AI 把 `<hint>` 当诊断建议，别原样重试。

## 断点续跑

以前重启只记得"上次的任务是什么"这一句话，AI 从零开始，会把已经做过的事再做一遍。现在每一步都往 `files/task/prog.txt` 记一行：第几步、哪个工具、成没成、描述。

重启后弹窗会写「上次没做完 · 停在第 N 步」，列出最近 12 步。点「接着做」时，这段话会一起发给 AI：

```
接着做上次没做完的任务：<原文>

下面这些已经做过了，不要重复做，直接从这里往下一步走：
第3步 exec 成功 列目录 /sdcard
第4步 read 失败 读 /sdcard/x.txt
如果发现某一步其实没成功，先补那一步。
```

## 顺手修一个反逻辑的地方

以前 `stop()` 不管什么原因停的，都会把任务标成"已完成"，于是重启再也不提示续做——你手动停一下，任务就等于被扔了。现在只有 AI 真的收尾（不再要工具）才算完成，中途停的会留着进度等你接。

## 状态

- 58 个工具，`checktools.py` 通过
- 签名没变，直接覆盖装
- 照旧没真机，静态校验

# 0.51

这版不是加零碎功能，是先走一遍全链路，再从缺口里挑板块补。

## 全链路走查

| 环节 | 原来 | 现在 |
|---|---|---|
| 启动 → 注入脚本 | 成功率高，失败会重注入 | 没动 |
| 发说明书 | 只带长期记忆 | **多带一份本机环境画像**（新） |
| 用户输入 → 打字 → 点发送 | 三级瀑布 + 弹层清理 | 没动 |
| 页面回复 → 取文本 | 全页 innerText，220ms 缓存 | 没动 |
| 解析工具标签 | 58 名逐个比对 | 60 个，大小写不敏感 |
| 执行工具 | 串行，失败只回原始报错 | 失败附 `<hint>` 诊断 |
| 结果回填 | 一次 3000 字，超了落盘 | 每 8 步加一次目标锚点（新） |
| 展示 | 卡片 + 抽屉 | 计划面板（新） |
| 持久化 | 任务一句话 + 步骤进度 | **加计划文件**（新） |
| 后台 | 保活 / 定时 / 看门狗 | 没动 |

## 新板块一：本机环境画像 `<env/>`

这是兼容性的地基。以前 AI 不知道你这台机器有什么，就会瞎试 `sed -i`、`grep -P`、`find -printf`，然后报错、重试、再报错。

现在开机后台跑一次探测，把这些测出来存到 `files/env/profile.txt`：

- ABI、SDK、系统版本、shell 的 uid
- toybox / busybox 有没有
- `stat -c` / `sed -i` / `awk` / `grep -P` / `find -printf` 能不能用
- `dumpsys` / `uiautomator` / `screencap` / `pm` / `am` / `settings` / `su` 有没有
- root / Shizuku / Dhizuku 三个通道的状态

然后自动翻译成规则，塞进说明书：

```
## DEVICE PROFILE (measured on this phone, trust it over guesses)
...
Rules derived from it: sed -i is unavailable -> write files with `cat > path`;
grep -P is unavailable -> use grep -E; no busybox -> stick to toybox;
```

AI 写命令前照着来，不用试错。装了新软件或换了权限，发 `<env>x</env>` 重测。

## 新板块二：任务计划 `<plan>`

以前 AI 做到第 20 步可能忘了要干嘛。现在说明书要求：3 步以上的活，先写

```
<plan>1. 列出第三方应用
2. 算每个的占用
3. 排前 10</plan>
```

App 存在 `files/task/plan.txt`，不用重新发。要看就发 `<plan/>`。

**每 8 步自动加一次锚点**：

```
[锚点：目标是「看一下这台设备安装的应用大小」，现在第 16 步。
如果已经绕远了，先回到目标；计划乱了就用 <plan> 重写一遍。]
```

点「步骤」面板，最上面就是计划卡，下面才是执行记录。任务中断重开，续做时计划一起带过去。

## 冲突与兼容性

- **续做污染**：以前点「接着做」会把拼接后的长文存成"任务原文"，越长越离谱。现在先发再回写原文。
- **`stop()` 误标完成**（0.50 那个）继续生效，中途停的不会被扔掉。
- **`<hint>` 与 AI 自造标签**：说明书里写明这是 App 的诊断，AI 不会当工具回显。
- **`Env` 探测在后台线程**，25 秒超时，不阻塞界面；结果有进程内缓存，不重复跑。
- **计划与记忆分工**：`plan` 只管这一次任务，`Memo` 管长期。不打架。

## 性能

- 流式渲染仍是 220ms 节流 + 末帧补渲染
- 结果卡展开上限 16 → 30 行（上一版留的问题）
- 环境探测只在缓存为空时跑一次

## 还欠着的

- **无真机**：`<env/>` 的真实输出长什么样我没见过，`sed -i` 探测在部分机型可能误判成 n（写临时文件失败）。你第一次点「开始代理」后，把说明书里那段 DEVICE PROFILE 截图发我，我照着校准。
- **弹层源头没抓到**：现在是"出现就关"，不是"不让它出现"。
- **无障碍点击在部分 ROM 上会被拦**（小米/华为的"无障碍权限自动关闭"），这个只能靠保活向导缓解。

- 60 个工具，`checktools.py` 通过
- 签名没变，覆盖安装

# 0.52

这版盯的是"出了事能不能退回来"和"点错一下会不会连累后面"。

## 新板块：写文件前自动备份 `<bak/>`

以前 `<write>` 覆盖一个文件，就是覆盖了，写坏也没得救。系统配置文件、脚本、快捷方式都在这条路上。

现在覆盖写（不是 append）之前，自动把原文件复制到 `files/bak/`，文件名带时间戳，索引里记着原路径：

- `<bak/>` 看最近 20 条：时间、原路径、大小
- `<bak restore="/某个/路径"/>` 把最近一次备份盖回去
- 最多留 40 份，超了从最旧的删

写成功时结果里会带一句「原内容已备份，不对劲就 `<bak restore="…"/>`」，AI 和你在结果卡里都能看到。

细节：

- 只在目标文件已存在且是普通文件时备；新建不备
- 单文件上限 4MB，超了跳过（不阻塞写）
- Java 复制失败（权限不够）会自动改走 root/Shizuku 的 `cp`，两条路都不通才算没备成
- 恢复同理，Java 写不进去就走 `cp`

## 界面动作失败就停手

以前一次发 3 个 `<tap>`，第 1 个点空了，第 2、3 个照样点，等于在错的界面上乱戳。现在：**界面动作（tap/click/type/longpress/scroll/key）失败，后面没执行的直接跳过**，并回填一条：

```
[提醒：这次发了 3 个标签，第 1 个（tap）失败，剩下的没执行。
先 <ui/> 看当前界面，再决定下一步，别连着点。]
```

说明书也加了硬规则：一次只发一个标签，尤其是点击。

## 任务收尾给一张账单

AI 收尾时（不再要工具），系统提示会写一行：

```
这轮跑了 14 步：成功 13，失败 1，工具耗时 46 秒
```

同时写进事件流。省得你翻半天不知道刚才到底跑了多久。

## 环境画像瘦身

0.51 是把探测结果整段贴进说明书，太长。现在压成四行：

```
## DEVICE PROFILE (measured on this phone; trust it over guesses)
arm64-v8a · Android 13 (SDK 33) · shell uid 2000
channels: root no / shizuku yes / dhizuku no
MISSING: sed -i, grep -P, find -printf, busybox
RULES: no sed -i -> create files with `cat > path <<'EOF'`; grep -E only; ...
SETTLE: toybox yes, awk yes, dumpsys yes, uiautomator yes, screencap yes
```

只列"缺什么"和"因此该怎么写"，可用的不占篇幅。老格式的缓存文件（0.51 写的）会被自动识别成过期并重测，不会读出错位的值。

## 顺手

- `Env` / `TaskStore` 在界面还没起来时被调用会空指针，都加了判空
- 61 个工具，`checktools.py` 通过

## 还欠着的

- `<write>` 备份只管这一条路；`<exec>` 里你自己写 `> 文件` 的重定向拦不住
- 备份不带校验和，恢复的是"最近一次"，不是"某一步之前的"

# 0.53

这版补三块：不让它原地打转、常用任务存成模板、能看清这轮到底跑了多少。

## 板块一：原地打转熔断

原来只看"连续失败 6 步"。问题是有一种更常见的卡死：每步都"成功"，但其实在同一个地方反复点、反复查，永远不往前走。这种失败计数抓不到。

现在每一步都记一个动作指纹（工具 + 参数 + 内容），判两种情况：

| 情况 | 判定 | 结果 |
|---|---|---|
| 界面动作（tap/click/type/长按/滑动/按键）连着 3 次一样 | 必定卡了 | 直接停，告诉你看当前界面 |
| 界面动作 A→B→A→B 来回两轮 | 来回绕圈 | 直接停 |
| 其他工具连 4 次一样 | 可能在轮询 | 结果里塞 `<hint>` 提醒换招 |
| 其他工具连 8 次一样 | 明显空转 | 直接停 |

停的时候会写一条：`这一步（点 540,1200）和前面几步几乎一样，再点下去就是在原地打转。我停了。换个思路：先点「读屏」看当前界面，或者直接告诉我卡在哪一步。`

指纹只在内存里留最近 24 个，点「开始代理」或「接手」都会清空，不会跨任务误伤。

## 板块二：模板（快捷指令）

「更多 → 模板（快捷指令）」。

- 点一条 → 直接发出去（等于替你打字 + 点发送）
- 长按一条 → 删掉
- 底部「存成一个模板」→ 把输入框里现在这段存起来，起个短名字

存在 `files/tpl/list.txt`，一行一条，重装前记得备份。适合存"看一下存储占用前 10 的 App""把屏幕亮度调最低""截图并存到相册"这种你隔几天就要说一遍的话。

## 板块三：这次跑了多少

「更多 → 这次跑了多少（统计）」，从本机事件流里数：

- 工具执行成功 / 失败次数
- 消息回填成功 / 失败次数
- 代理停了几次
- 上次任务停在第几步
- 当前计划原文

可一键复制。**只统计本机日志**，DeepSeek 那边真实消耗的额度它看不到，这点弹窗里也写明了。

## 顺手

- 执行步骤面板加了「复制全部」，计划 + 每一步一起复制，方便贴给我看
- 结果卡裁剪时会把 `lastAiBox` 一起清掉，流式不会再往已经删掉的容器里写字
- 环境画像里字段缺失时显示 `?` 而不是 `null`
- 61 个工具，`checktools.py` 通过

## 还没解决

- 熔断只看"重复"，看不出"每步都不同但方向全错"。这个只能靠 `<plan>` 锚点 + 你看一眼
- 模板是纯文本，不能带附件（截图/文件）

# 0.54

这版抓的是一个一直存在、但没人报过的错：**截图上的坐标不是屏幕坐标**。

## 病根

`<shot>` 会把截图缩到最长边 1280 再上传，省流量、省上传时间。但回执里写的尺寸是"缩放后的尺寸"，而 `<tap x y>`、`<swipe>` 用的是**真实屏幕像素**，`<ui/>` 给的元素边界也是真实像素。

于是 AI 看着一张 576×1280 的图，说"点 (300, 900)"，App 就在 1080×2400 的真屏上点 (300,900)——点到了左上角。点空了它不知道原因，下一轮再猜一个坐标，再点空。

## 两种解法，一起上

**一、回执里说清楚换算**

```
<result tool="shot" meta="576x1280 · 实屏 1080x2400 · 无障碍截图">
截图已作为附件随消息发出（图 576x1280，真实屏幕 1080x2400）。
注意坐标：你在图上量的坐标要换算成真实坐标才能用于 <tap>/<swipe>，
换算就是按比例放大（真实x = 图x × 1080/576）。
```

**二、`<shot grid="200"/>` 直接在图上画网格**

每隔 200 真实像素画一条红线，格子上用黄字标**真实坐标数字**。AI 不用换算，照着数字报就行：

```
<shot grid="200"/>
```

参数是格距（80–600，默认 200）。嫌密就用 `grid="300"`，嫌疏用 `grid="100"`。

说明书里也加了一条硬规则：`<shot>` 的图是缩过的，`<tap>` 只认真实像素，要精确就用带网格的图。

## 界面动作失败时给换招清单

以前 tap 没生效，只回一个失败。现在会附：

```
<hint>界面动作没生效。别用同样坐标重发：先 <ui/> 看元素，用 <tap index="n"/>
或 <click text="…"/> 点；要更准的图用 <shot grid="200"/>（图上标好了真实坐标数字）。</hint>
```

三条替代路都写明白了，配合 0.53 的"重复动作熔断"，点了两次同样的地方就会被拦下来。

## 备份目录加总容量闸

0.52 只限了"最多 40 份 × 单份 4MB"，最坏能占到 160MB。现在再加一道：**总量超过 24MB 就从最旧的开始删**，删的时候连磁盘文件一起删，不是只删索引。

## 状态

- 61 个工具，`checktools.py` 通过
- 签名没变，覆盖安装
- 照旧没真机：网格线在深色界面上的可读性、`grid` 参数实际效果要你装上看一眼

## 还欠着

- 网格会盖住一点画面内容，如果 AI 抱怨看不清字，我就把线调细、标签改半透明
- 真实屏幕尺寸取的是截图位图尺寸；分屏/悬浮窗下可能和 App 报告的 `wm size` 不一致，这种情况还没处理

## 0.55 · 补齐 Operit 那套显示逻辑 + 界面交互整体重排

这一版不是加小功能，是把「显示层」和「交互层」按 Operit AI 的思路重做了一遍（只取设计与渲染模型，代码全部自己写，不引入 LGPL 代码）。

- **新渲染器 `Md.java`**：原来那个 `md()` 只认粗体和代码，现在支持标题（# ~ ####，四级字号）、有序/无序列表（带悬挂缩进）、引用块（`▎` + 灰字）、表格（等宽对齐 + `─┼─` 分隔线 + 超宽列自动截断加 `…`）、代码块（等宽 + 底色 + 内缩）、行内 `code`、**粗**、*斜体*、~~删除线~~、[链接] 文本染色。这同时干掉了之前「竖排单字」那个毛病（老渲染器在长行上会一字一行）。
- **分享面板守护**：`agent.js` 起了一个 `MutationObserver`，只要页面里冒出含「创建分享链接 / 选择对话 + 全选」的弹层，350ms 内自动点「取消」收起，并且日志里写一行「守护：自动收起分享面板」。同时 `candidates()` 对分享/发布/删除/点赞/重新生成这类按钮直接跳过（连候选都不算），从源头不让它被点开。
- **回到底部悬浮球**：聊天往上翻超过 160dp，右下角浮出绿色 `↓`，点一下回最新。之前流式输出时想回底部只能狂滑。
- **工具卡升级**：左边加了状态点（执行中金 / 完成绿）、右边箭头独立显示；展开后先出「参数」小节（等宽浅绿，可选中），再出正文，跟 Operit 的 `ParamVisualizer` + `ToolResultDisplay` 分区一个意思。
- **详情面板改成底部抽屉**：`sheetDlg()`，从底部滑出，顶部有抓手、标题、「全屏 / 还原」「复制」「收起」；默认高度 55% 屏，全屏一键铺满。字号跟着设置里的气泡字号走（比正文小 1.5sp）。
- **步骤面板改成常驻抽屉**：右侧边缘一条「步骤」小标签，随时点开，宽 74% 屏，从右边滑入；打开时每 1.4s 自动刷新，计划卡在顶部，每条步骤点开走同一个底部抽屉，长按直接复制，右上角「复制」一次导出全部步骤。
- **AI 气泡长按菜单**：复制这一段 / 复制这条全文 / 展开看全文 / 让 AI 接着这个说（会把这段放进输入框等你改）。
- **分享类按钮硬屏蔽**：之前只是扣分（−500），现在直接从候选里剔除。

操作提示：右下角 `↓` 回底部；右边缘「步骤」开抽屉；气泡长按出菜单；工具卡点一下展开/收起，展开后「查看全文 ⤢」或长按看完整内容。

## 0.56 · 执行链路框架级加固（自愈 + 状态机 + 可读回执）

这版动的是「跑起来之后」那条链路，不是界面皮肤。

- **自动降级 `Heal.java`**：`<exec>` 失败后不让 AI 白跑一轮，App 自己先换一套写法重试一次。覆盖：`stat -c` → `toybox stat -c`、`sed -i` → `toybox sed -i`、`grep -P/-oP` → `-E/-oE`、`du -sb` → `du -sk`、`sort -h` → `sort -n`、`--max-depth=` → `-d `、`date -d` → `toybox date -d`、`find -printf` 去掉、`dumpsys/pm/am` 不存在 → `cmd …`、未知命令先套 `toybox`；超时类：`find /` 自动加 `-maxdepth 4`、`du` 自动 `-d 2`、`ls -R` 退成 `ls -l`。成功会在回执里标 `<healed>`，失败标 `<heal>` 告诉 AI 别再重复原写法。被拦（denied/blocked）的命令不重试。
- **运行状态单一真相源 `Run.java`**：空闲/思考/执行/等回执/完成/出错/已停止七态，加步数、失败数、开始时间、停止原因。`Agent` 只往它写，界面只从它读，不再各处自己猜。
- **顶部运行概览条**：一行显示「● 执行中 · 第 12 步 · 失败 1 · 01:23」，按状态变色（跑中青、完成绿、出错红、停止黄），点一下直接开步骤抽屉。之前要知道跑到哪只能开面板翻。
- **接手逻辑修 bug**：`takeOver()` 原来遇到「已在跑」直接静默返回，用户以为按钮坏了；现在会明确告诉你卡在第几步、先「停任务」再「接手」。同时加了幂等：同一条回复已经执行过就不再重复跑一遍（避免同一批点击做两次）。
- **`stop()` 不再误报**：没在跑的时候点停止，不再弹出「代理已停」并把任务标成被扔掉。
- **回执可读化**：工具卡正文不再原样显示 `<result tool=... meta="ok">`，去掉外层标签，`<hint>` 变「提示：」，`<healed>` 变「自动降级后成功」，`<heal>` 变「自动降级也失败了」。原始文本仍可长按看全文。
- **工具卡排版加固**：正文/参数显式 `MATCH_PARENT` + 关闭横向滚动，断行改 `HIGH_QUALITY`。这是「竖排单字」的第二处隐患（长行无空格 token 会把 TextView 测成很窄）。
- **步骤抽屉省电**：内容没变就不重建（按步数+最后编号+计划长度判重），开抽屉才刷新。
- **自检扩到 43 条**：新增 9 条覆盖 `Heal` 五条规则与 `Run` 状态机。

## 0.57 · 省 token 的说明书复用 + 诊断包

两个都在补「长期用下去」的短板。

- **说明书复用 `Manual.java`**：以前每点一次「开始代理」，都把整份说明书（约 4400 字）+ 长期记忆 + 环境画像重发一遍。同一个 DeepSeek 会话本身就有上下文，重发纯属烧 token。现在记下「上次发说明书是哪个会话、什么时候」：同一个会话、6 小时内再开始，只发记忆 + 环境 + 一句「规则照旧，忘了就 `<help/>` 取」，实测省掉 4000 多字每次。换会话、点「新对话」、点「重载」会自动作废，回到全量。
- **开关**：更多 →「说明书复用（省 token，现在 开/关）」。关掉就回到每次全量，格式最稳；格式错乱时先关它。
- **诊断包导出**：更多 →「导出诊断包」。把事件流、任务进度、环境画像、模板、最近界面日志、版本与机型打成一个 zip 丢到 `Download/lizard-diag-时间.zip`，并把路径复制到剪贴板。以后出问题不用截图猜，直接把这个包发我。
- **自检 47 → 50 条**：补 `Manual` 三条（无会话/空 url 不复用等）。

## 0.58 · 发送通道不再互相抢 + 未知标签不再当死信

这轮动的是「消息怎么排队发出去」和「AI 写了不存在的标签怎么办」。

- **让路不再丢消息**：以前自动回填撞上你刚手动发消息，会直接放弃这一段（`return false`）并提示「先让路，稍后自己重试」——实际经常就丢了一步，表现出来就是「步骤漏了 / 顺序错乱」。现在改成等 8 秒再发，一定发出去。
- **手动消息可插队**：自动回填在等网页回执（最多 45 秒）时，只要你又发了一句，它会马上松开发送锁让你先过，而不是让你干等。日志写「你手动发了新消息，这一步先让出通道」。
- **未知标签拦截**：AI 偶尔会写 `<shell>`、`<scan>` 这种本机没有的标签。以前这些标签被静默丢掉，AI 以为执行了、继续下一步，整条任务就歪了。现在解析时把不认识的标签记下来（`Tools.unknown`），并在回执里明确回一句「你写的 <shell> 不是能执行的工具，这部分我没做，用 `<help/>` 看现有标签」，同时进事件流方便排查。HTML 类标签（`<b>` `<details>` `<br>` 等）不误报。
- **任务结束自动收抽屉**：跑完/停下时步骤面板自己收起，不用手动点。
- **自检 50 → 53 条**：补未知标签三条（收集、已知不误判、HTML 不误报）。

## 0.59 · 插话排队 + 存储清理

- **插话排队**：AI 正在动手机（执行工具）时你发消息，以前是直接怼进网页，AI 一边点一边读到你的话，容易点错地方。现在先排队，气泡上标「⏳ 排队中（正在执行第 N 步）」，这轮工具跑完立刻自动发出，并提示「排队的那句发出去了」。状态栏同步显示「● 排队 n」。AI 只是在想（没有动手）时插话照旧立即生效，不打折。
- **存储清理 `Clean.java`**：长结果落盘目录 `out/`、事件流 `evt/`、缓存 `cache/` 会一直长。现在每次「开始代理」后台扫一遍：`out` 超 40MB 或超 240 个文件按最旧删、`evt` 保留 14 天、`cache` 超 60MB 删最旧。更多菜单里也有「存储清理（现在 xxMB）」可以手动跑，跑完告诉你清了多少、现在占多少。
- **自检 53 → 55 条**：补 `Clean` 两条空上下文安全断言。

## 0.61 · 产品化外壳 + 设置菜单分组 + 应用管理页

上一版按一份说错的清单做了一批容器/模块的东西（内置模块 APK、作用域、容器应用列表），
那些属于另一个项目，这一版全部撤掉，只留下真正属于本软件的。

**撤掉的**：`Module`、`ModuleActivity`、`assets/module/`、菜单里的「内置模块」、应用页里的模块置顶卡与作用域弹窗。

**留下的**（都是本软件该有的）：

| 板块 | 内容 |
|---|---|
| 启动页 | `SplashActivity` 是 LAUNCHER。渐变底 + 淡入，右下「继续」进主界面。设置里能关，关了直接进主界面。 |
| 首屏公益卡 | 宝贝回家官方入口 + 警方提示，可滚动，能单独关。只放官方网址、值班热线和公安部「团圆」系统公开数据，不放个案照片和个人信息。 |
| 使用须知 | 首次进入弹一次，四条：要哪些授权、银行/支付/微信/QQ/大游戏大概率不行、封号自行承担、数据都在本机。点「我已知晓」不再弹，设置里能再看。 |
| 关于页 | 作者田园蜥蜴、版本号读安装包自动同步、说明、免责、隐私、相关入口。 |
| 应用管理 | 新页面。搜索、用户/系统筛选、按名称或大小排序、图标、启动、应用信息、复制包名、清除数据、卸载、从 APK 安装并识别 `assets/xposed_init`。多开明确说明需要容器，不做假按钮。 |
| 统一样式 | `Style`：页面底色、顶栏返回、圆角卡片、主/次按钮、按下回弹、淡入上浮。新页面全部走这一套。 |

**设置菜单重构**：以前「…」里一口气 22 项，翻半天找不到。现在一级 5 组，进组看二级：

```
对话与记忆   记忆 · 清屏 · 重载 · 模板
权限与环境   权限自检 · 授权 · 限流 · 保活 · 定时任务
运行与诊断   诊断 · 自检 · 事件流 · 统计 · 诊断包 · 复制日志
界面与页面   字号 · 启动页 · 须知 · 关于 · 应用管理
数据与清理   存储清理 · 说明书复用
```

判定单一律走 `settingAct(int id)`，`actName(id)` 出名字，`groupDlg` 按 `map` 分组。
**加一项只需要：`actName` 加一个分支、`settingAct` 加一个分支、把 id 塞进 `map` 的某个组**，不会再出现"数组长度和 switch 索引错位"。

**步骤抽屉重做**：以前每个步骤是一行挤在一起的字符串（`✓ 3 exec 2.1s` 加换行描述），错的时候看不出来。现在每步一张小卡：状态点 + 序号 + 工具名 + 耗时 + 描述，失败的卡整张变红框；点开是底部详情抽屉（全屏 / 复制 / 收起），长按复制整步。抽屉顶部加了「只看失败」和「复制全部」。

**修的真 bug**：`build.sh` 以前只 `cp assets/agent.js`，`assets/` 下别的东西从来没进过包。现在 `cp -r assets/.`。

## 0.62 · 任务历史 + 应用列表性能 + 崩溃可回看

**任务历史（新板块）**：以前一轮跑完，除了聊天里一条「这轮跑了 N 步」的系统消息，什么都没有；第二天想不起昨天停在哪、为什么停。

- `Hist`：把每次任务压成一行写进 `tasks`。格式 `状态|步数|成功|失败|工具秒|原因|收尾摘要`，字段里的 `|`、制表符、换行先洗掉，所以读回来一定能拆开。
- 写入时机：`Agent` 的「AI 收工」分支记 `done`，`stop(why)` 记 `stop`（跑到步数上限也走这里，原因会写「跑到步数上限」）。
- `TasksActivity`：倒序列表，每张卡显示时间、收工/中断徽标、步数/成功/失败/耗时、原因、两行摘要；点开看全文并可复制，长按直接复制，右上角能清空（只删历史，不动对话和记忆）。
- 入口在「运行与诊断 → 任务历史」。

**应用列表不再卡**：原来每次输入搜索词都会重新 `getInstalledPackages` + 逐个 `getApplicationLabel` / `getApplicationIcon`，几百个包在主线程上跑，打字都掉帧。

- 现在 `scan()` 只在后台线程跑一次，结果放进静态 `ALL`，搜索/筛选/排序全在内存里做。
- 首次进来显示「正在读应用列表…」，读完自动刷新；旋转屏幕复用缓存。
- 筛选条加了「刷新」，装完应用点一下就行（`reload()` 清缓存重扫）。

**崩溃可回看**：`Crash.last()` 一直有，但没有任何入口，用户只看到「莫名其妙停了」。
现在「运行与诊断 → 上次崩溃记录」，有就弹出等宽字体的栈，能复制，没有就告诉你没有。

**菜单**：诊断组现在 8 项（诊断、自检、事件流、统计、诊断包、复制日志、任务历史、上次崩溃）。

## 0.63 · 分享面板根治 + 卡死自愈 + 原生切换网页对话

这一版全冲着「老是弹分享面板」「思考中卡好几分钟」「换个对话还得回网页手动点」三个毛病去的。

### 1. 分享面板为什么老是关不掉（两个真 bug）

旧守护是这样判的：`MutationObserver({childList: true, subtree: true, characterData: false})`，且必须同时看到「选择对话」和「全选」才动手。

- **bug 一**：`characterData: false`。面板先渲染「选择对话 / 取消」，底部的「全选 / 创建分享链接」是后面才补进去的，而且往往是文本节点变化——不触发观察器。等文字齐了，观察器早就不再被叫醒，面板就留在那儿。
- **bug 二**：条件太严。只认「创建分享链接」或「选择对话 + 全选」两种组合，少一个就放过。

改法（四层）：

1. `characterData: true`，文字一出现就能抓。
2. 条件放宽：含「创建分享链接」/「分享对话」/「选择对话 + 全选」任一即判定。
3. 加 `setInterval` 1 秒轮询兜底——观察器漏了也能扫到。
4. 点「取消」点不到时，先点遮罩外部 + 发 ESC；还不行就 `forceShare()` 直接把面板和它的遮罩 `display:none`。

另外加了**捕获阶段的点击拦截**：在 `document` 上用 `addEventListener('click', h, true)`，命中「创建分享链接 / 分享对话」就 `preventDefault + stopPropagation`，从源头就不让它开。不是靠事后补救。

`send()` 里原来只要看到任何弹层就抛「页面被弹层挡住了」，现在先分辨：是分享面板就 `forceShare()` 强移后继续发；只有**非分享**的弹层才拦。

### 2. 思考中卡死（04:33 不动）现在会自己救

`Agent` 的看门狗以前每 60 秒只往日志写一句「已经 N 秒没收到新回复」，等于没救。

现在：任务处于「思考中」、没有正在执行、且 55 秒没动静 → 调 `Tyxy.rescue()`：

- `rescue()` 一次性做四件事：关分享面板、数剩下的弹层、问 `generating()` 还在不在生成、滚到底。
- 结果通过 `TyxyAgent.onRescue(json)` 回传 Java：
  - 还在生成 → 只重置计时，继续等（连续 3 次约 2 分钟还在「生成中」但没内容，提示你去看网页有没有「停止」按钮）；
  - 有弹层 → 已尝试关，重置计时；
  - 断网 → 直接告诉你连网；
  - 你 25 秒内手动发过消息 → 不插嘴（避免打断你）；
  - 其它情况 → 补发一句「请继续」，最多 2 次，再多就明确告诉你网页可能卡了。

### 3. 原生里直接换网页对话

点顶部「历史」，现在是**网页对话列表**，不是本机记录：

- `Tyxy.chats()` 重写：多个选择器兜底（`a[href*="/a/chat/s/"]`、`a[href*="/chat/s/"]`、`[data-chat-id]`），相对路径补全域名，去重，最多 80 条。
- 弹层里逐条列出，点一下 `Tyxy.openChat(href)` 直接跳过去，不用回网页点。
- 顶部「侧栏」会调 `Tyxy.chatsPrep()`：找「历史 / 侧边栏 / history / sidebar」按钮帮你展开，1.5 秒后自动重读——因为 DeepSeek 的会话列表是懒加载的，侧栏折叠时 DOM 里根本没有链接。
- 一条都读不到时不给假数据，直说「侧栏可能是折叠的，点侧栏再刷新」。
- 底部还有「新对话」和「本机记录」（本机记录在「⋯ → 界面与页面 → 本机聊天记录」也有）。

## 0.64

- 任务历史（`TasksActivity`）：顶部加筛选条「全部 / 只看中断 / 复制全部」，卡片多一种蓝色「定时」徽标；列表按时间倒序，筛选只重建界面、不重读文件，切起来不卡。
- 定时任务会写一条 `Hist`（`cron` 类型，内容截取任务前 30 字）。以前定时跑完只留一条「AI 收工」，看不出是定时触发的；现在两者对照能看出先后。
- 网页对话列表：加标题搜索框（本地过滤已读到的列表，打字不重新读网页）、当前会话用绿字 + 绿边 + 「●」标出（对比 `wv.getUrl()`），顶部提示变成「筛出 N / 共 M 个」。
- `Tyxy.openChat` 改成先找侧栏里同一个 `href` 的链接并 `click()`（SPA 内部导航，不整页重载、不丢上下文），找不到才退回 `location.href`。
- 切对话前如果代理还在跑，先 `stop("切到别的网页对话")`，避免换页后旧任务继续往新对话里灌结果。
- 设置里加「界面与页面 → 网页对话（在这里换）」入口（id 25），不用非得回顶部点历史。
- 结果抽屉 `sheetDlg` 加「横排」开关：长命令行不再被折成一堆碎行，开了横排可以左右拖；再点一次变回「折行」。
- 思考中看门狗阈值 75 秒 → 55 秒，救援间隔 45 秒 → 35 秒，卡住时更快有人管。

## 0.65

公益卡（`SplashActivity`）整页重做，改成海报式版面，不再是纯文字列表：

- 新增 `CareArt` 自绘插图：暖棕渐变背景、从门洞向外放射的光束、房顶与两堵墙的剪影、门框与门内炽白光、一家三口剪影、地面光斑、飘浮尘点。
- 插图是三层 Bitmap 缓存（背景 / 光束 / 前景），只在尺寸变化时重画，动画每帧只做三次贴图 + 几十个点，低端机也不掉帧。
- 动效：光束明暗呼吸、前景上下微幅浮沉（约 0.4% 高度）、尘点闪烁，另配合 `ScrollView` 下滑时的轻微视差。
- 版面：顶部品牌行 + 右上「跳过」、「宝贝回家志愿者协会 · 公益宣传」胶囊、大标题「关爱儿童，我们共同的责任」、免费声明、`3934 个 家庭已团圆` / `91648 名 志愿者在行动`（数字从 0 滚到目标值）、「让爱回家 · 让家团圆」胶囊按钮、`公益广告 · 传递温暖`。
- 真实信息只留最关键一条：孩子失踪不用等 24 小时，立刻拨 110；配「官方网站」「拨 110」两个按钮，整块压到页面底部弱化处理。原来五条长文案已删。
- 「拨 110」改成金色胶囊，不再用主色绿，和整页色调统一。
- 插图高按屏高 0.46 取，250dp~420dp 之间夹紧，小屏不会被挤扁。

## 0.66

这一版主要在堵「脚本自己点开分享面板」这个老毛病，顺带把 MCP 接进来了。

分享面板这次改的是「别再点错」，不是「开了再关」：

- `realClick` 加了统一闸门 `blockedClick`：一次点击之前先往上找 5 层，只要按钮自身的 `aria-label / title / data-testid / 文字` 里出现「分享 / 创建分享链接 / 选择对话 / 全选 / share / publish」，直接拒绝执行，并把已经冒出来的面板按下去。全工程所有点击都走这个出口，谁传错元素都点不出去。
- `stopGen` 删掉了「圆形图标兜底」：以前找不到「停止」字样时，会按 `svg path d*="M6"` + `class` 含 `circle` 去盲点一个圆形按钮，而 DeepSeek 的「分享」正好就是这种圆形图标——面板就是它点出来的。现在只认「停止生成 / 停止回答 / stop generating / 文字正好是「停止」」，认不出就明确记一条日志，不点。
- `chatsPrep` 删掉了 `[class*="sidebar"] button` 和宽泛文字兜底：以前会取侧栏里第一个按钮就点，侧栏第一个恰好是分享入口。现在只认 aria-label 明确写着「历史 / 侧边栏 / history / sidebar」的，或者标题含「历史」、菜单图标的按钮。
- `forceShare` 不再 `display:none` 上级容器：以前只要祖先容器尺寸超过屏幕 75%，就整个隐藏——React 的主容器正好是满屏，一隐藏整页就白/黑、输入框没了，表现就是「到这一步之后再也发不出消息」。现在只把面板自身 `visibility:hidden + pointer-events:none`，祖先容器最多去掉鼠标事件，不动布局。
- `typeAndSend` 一进来先 `forceShare()` 再判断弹层，发消息前就把面板按掉，不用等遮罩挡住输入框才发现。
- 弹层轮询 1000ms → 700ms，面板冒出来不到一秒就被处理。
- 新增 `repair()` 并暴露成 `window.Tyxy.repair()`：清分享面板、清全屏遮罩、恢复 `html/body` 的滚动和 `pointer-events`、滚到底、聚焦输入框，返回做了什么。设置里加「运行与诊断 → 修复网页（发不出消息点这个）」（id 26），一点就好，不用重开 App。
- 连续 2 次发不出去时自动跑一次 `repair()`，第 3 次才提示用户去看页面。

MCP：

- 新增 `Mcp.java`：JSON-RPC 2.0 over HTTP，自带长响应读取（256KB，不受 `Net.http` 的 4KB 限制）、认 `Mcp-Session-Id`、认 `text/event-stream` 的 `data:` 行。
- 设置里加「界面与页面 → MCP 工具」（id 27）：列表显示每个服务器和工具数，可加、可改名改地址、可看工具清单（含参数名）、可删、可一键刷新。
- AI 侧新增 `<mcp>` 标签：`<mcp server="名" tool="工具名">{"参数":"值"}</mcp>`，也可以整段 JSON `{"server":"…","tool":"…","args":{…}}`。
- 说明书里加 `mcp` 条目；发系统提示时会把已连服务器的工具清单追加在末尾（没连就不追加，不白花 token），并写明「能内置解决的就别用外部，内置更便宜更快」。

公益页：

- 统计数字下面加了一条横向照片墙：4 张暖金插画（托扶的小脚丫 / 放纸飞机的孩子 / 志愿者牵着孩子 / 门口亮着灯），圆角 18dp，`setClipToOutline` 真裁切。
- 自动缓慢左右往返：每帧 1px、26ms 一帧，到头停 1.1 秒再回，不抖不跳。
- 图片压成 360×360 的 jpg（单张 17~24KB），四张一共不到 90KB，包里没变重。

## 0.67

这一版动的是**界面层与配置层**：把「设置」从两级文字列表改成真正的设置页，顺带把配置项接到实际行为上。

设置页（`settingsPage()`，全屏 `Dialog` + `Style.page` 渐变底）：

- 主界面右上「⋯」直接进整页设置，右上角「‹」返回，不再是一层组名、一层条目、再一层弹窗的三段式。
- 布尔项一律是自绘开关 `Knob`（`View` 自己 `onDraw` 画轨道和滑块，`ValueAnimator` 170ms 推 `0→1` 的进度，进度同时驱动轨道绿化和滑块位移；轨道色从 `0xFF25332F` 混到 `Style.ACC`，滑块关了是浅灰、开了转深墨绿）。**点整行也能切**。
- 多选项用底部圆角选择浮层 `pick()`：窗口贴底、上方圆角 22dp、当前项绿底 + 右侧「✓」，点一下选中即关。字号走这个。
- 配置分组：对话（长期记忆 / 清屏 / 重载网页 / 模板）、代理（自动继续 / 保活 / 说明书复用 / 保活详情 / 节奏与限流 / 定时任务 / 修复网页）、界面（字号 / 启动页 / 首屏公益卡 / 使用须知）、外部能力（MCP）、权限与环境（自检 / 授权 / 应用管理 / 存储清理）、诊断（诊断信息 / 自检 / 事件流 / 统计 / 诊断包 / 复制日志）、记录与页面（任务历史 / 崩溃 / 本机记录 / 网页对话）、关于。
- 副标题全部是**当前真实状态**：字数、`3~7 秒一条 · 最多 30 步`、`已存 N 条`、`现在 16`、`N 个服务器 · M 个工具`、`现在占 12MB`，不用点进去猜。
- 开关不是摆设：`自动继续`、`保活` 改完立刻 `Cfg.save` 并同步 `Agent.I.cfg`（不用重启）；`说明书复用` 关掉时顺手 `Manual.clear`；`启动页`、`公益卡` 走 `Care`，下次进主界面即生效。
- 旧的 `moreDlg` / `groupDlg` 保留在代码里但已不从主界面进入，属于兼容残留。

MCP 加鉴权：

- 服务器配置多一个「请求头」输入，写法跟 `<http>` 一致：`Authorization: Bearer xxx; X-Api-Key: yyy`。
- `Mcp.headsOf()` 按地址匹配取头，`post()` 里逐条 `setRequestProperty`，会话 ID 仍然单独跟。
- 没有头的老配置照样能连，字段为空就什么都不加。

发送链路补一刀：

- `typeAndSend` 一开始找不到输入框时，不再直接报错，先跑一次 `repair()`、等 500ms 再找一遍。输入框被遮罩顶掉、或 DOM 重建的瞬间，这一下能救回来。

## 0.68

这一版补的是**链路的观测层**：以前网页出了问题只能靠「发不出去」这个结果倒推，现在能直接看到它哪里不对，并且让它自己先试着修。

网页体检（新增 `PageGuard.java` + JS `health()`）：

- `Tyxy.health()` 在 `probe()` 的基础上给一个判定，输出 `state` 和 `why`：`0` 正常 / `1` 有弹层或发送键暂时按不了 / `2` 页面结构不对（没输入框、脚本没注入、脚本报错）/ `3` 像是被退回登录页（URL 或标题命中 `sign_in`、`login`、`登录`，且没有输入框）。
- 主界面右上「网页」左边多一个 9dp 小圆点：绿=正常、黄=有点问题、红=不对、紫=要登录、灰=还没查。点它直接体检，弹「网页体检」详情（状态、本机自愈次数、上次检查时间、原始 JSON），带复制。
- 前台每 15 秒静默查一次（进界面先等 4 秒），切后台立刻停，不白耗电。检测到黄或红时先自己 `repair()` 一遍再报状态，`heals` 计数记着这轮救了几次。
- 每次检查带 4 秒超时：`evaluateJavascript` 迟迟不回来（页面卡死、渲染进程挂了）直接判红，不用干等。
- 连着 3 次红就自动 `reload()` 一次（5 分钟内只做一次，避免反复刷），并在对话里记一条；登录态不重载，只提示一次。
- 体检结果是给用户看的，也是给后面排查用的：截图里只要能看到那个点是什么颜色，就能判断是「网页坏」还是「发送按钮在生成中」。

MCP 补完：

- 工具清单缓存存时间戳（`mcp_tools_at`），设置页副标题直接写「N 个服务器 · M 个工具 · 3 小时前刷新」，太旧自己就知道该点刷新。
- `<mcp list</mcp>`（正文写 `list`、`tools` 或 `?`）直接返回按服务器分组的工具清单和每个工具的参数名，AI 不用先翻说明书。
- 单次调用网络层失败（`error:` 开头）会自动隔 400ms 重试一次，抖动一次不至于整步失败。

顺手改的：

- 设置页「代理」组加「网页体检」，副标题实时显示 `PageGuard.label()`。

## 0.69

这一版补两块：**配置能带走了**，**长会话不再越用越卡**。

备份与恢复（新增 `Backup.java`）：

- `dump()` 把记忆、模板、定时任务、MCP 服务器（含请求头）、字号 / 节奏 / 步数 / UA / 网页地址 / 三个开关 / 说明书复用，打成一个 JSON。
- 「备份」：写一份到 `/sdcard/Download/蜥蜴AI-备份-日期-时间.json`，同时整段放进剪贴板；没有存储权限就只进剪贴板，提示里说清楚。
- 「从备份恢复」：输入框预填剪贴板里像 JSON 的内容，可手改；点恢复走 `restore()`，**合并写回**——现有记忆不会被清，同名模板覆盖、同名 MCP 服务器更新、定时任务追加（重新分配 id，不会撞号）。
- 恢复后立刻 `Cfg.load` + `syncCfg()`，字号、节奏马上生效；启动页和公益卡下次进主界面看。
- 不是本 App 的备份会直接拒绝（检查 `app` 字段），不会把随便一段 JSON 写进配置。

长会话折叠：

- 气泡超过 320 条时，把最早的逐步收进 `foldedViews`，顶部留一条「较早的 N 条已收起 · 点开」。
- 点开按原顺序插回；清屏时连同折叠区一起清。
- 只折叠、不销毁数据：存档（`ChatStore`）一直是全量，折叠只影响屏幕上的 View 数量。

顺手：设置 →「记录与页面」里多了「备份配置」「从备份恢复」两项。

---

## 0.70 更新

**一、发消息就自动开代理（不用再点「开始代理」）**

以前要先开面板点「开始代理」，再发第一条，才有人接活。现在直接发：代理没开就先把它开起来，先发开场（说明书/记忆/环境），再把这条消息接上去跑，全程不用点任何按钮。

- `Cfg.autoStart`（键 `autostart`，默认开）：想回到老样子去设置 →「代理 → 发消息就自动开代理」关掉。
- `Agent.startWith(first)`：记住"开场发完还要发这条"，开场成功后隔 1.2 秒自动把首条任务发出去，再回调 `UI.onUserSent`；开场失败则把这条留着，不丢。
- 有排队/正在跑的情况仍走原来的 `send()`，不会插队。

**二、分享面板：不再卡在「选择对话」**

真机上出现过的样子：不知哪一下点到了分享入口，页面停在「选择对话 / 全选 / 创建分享链接」，输入框被盖住，之后什么都发不出去，脚本再往里注入也是空转。

根因有两个，都在脚本侧：

1. **识别不到图标分享键**。闸门只看 `aria-label`/文字，而分享键往往只有一个图标，`aria-label` 是空的 —— 于是"看起来像发送"就被点了。现在闸门额外查 `className` 和 `svg use` 的 `href`，带 `share` 的一律拦。
2. **自锁**。`killShare()` 处理面板时调 `realClick("取消")`，而 `realClick` 一看"分享面板在"就一律拦 —— 连想关它的那一下也被自己拦掉，面板永远关不掉。现在 `blockedClick` 对**面板内的「取消 / 关闭」**放行。

配套：

- 新增 `escapeShare(ms)`：真去点「取消」→ 点遮罩 → 发 ESC，每步回查是否已退出；都失败才退化成"藏起来"，并在日志里说明。
- `send()` 之前先 `escapeShare`，退不出来就**明确报错**（让你点「网页」手动取消），不会再假装在发。
- 点完发送 240ms 内若弹出分享面板，判定"这个候选按钮是分享入口"，退出后面换下一个候选，不会一路错下去。
- `clickTextBtn`、`setMode`（联网/深度思考开关）等原来直接 `.click()` 绕过闸门的地方，全部改走 `realClick`。
- `window.Tyxy.escapeShare()` 也暴露出来，原生侧和体检都能调。

**三、MCP 补齐：资源、提示词、工具开关、启动静默刷新**

- 工具：`<mcp server="名" tool="工具名">{JSON}</mcp>`；`<mcp>list</mcp>` 看清单，参数后标 **(必填)**。
- 资源：`<mcp type="res">list</mcp>` 列，`<mcp type="res" server="名" uri="..."/>` 读（走 `resources/list` / `resources/read`）。
- 提示词模板：`<mcp type="prompt">list</mcp>` 列，`<mcp type="prompt" server="名" name="模板名">{参数}</mcp>` 取（走 `prompts/list` / `prompts/get`）。
- 单个工具可关：设置 →「MCP 工具」→ 点服务器 →「管理单个工具」，一行一个开关；关掉的工具不会出现在清单里，AI 硬调也会被挡并告诉它原因（`mcp_off`）。
- 启动静默刷新：进主界面时若缓存超过 6 小时（或从没刷新过），后台自动 `initialize + tools/list` 一遍，不弹窗不打断。
- 服务器菜单里直接有「看资源」「看提示词模板」，不用敲标签也能看。

**四、公益页照片墙改成轮播**

原来是 4 张 116dp 小图横向慢慢挪。现在是整宽卡片轮播：

- 卡片宽度 = 屏宽 − 56dp，圆角 20dp、1dp 金边、`clipToOutline` 硬裁，图不会溢出圆角；底部压一层黑渐变 + 一句短文案。
- 每 3.4 秒自动 `smoothScrollTo` 下一张，到头循环；手一按就暂停，松手 4.2 秒后自己接着走。
- 底部 4 个圆点指示当前页，选中的点亮金色。
- 滚动时按离屏幕中心的距离做 0.94~1.0 缩放和淡出，边缘卡片弱化，中间那张突出。

**五、其它**

- 设置「代理」组第一项就是「发消息就自动开代理」，开关直接写 `cfg.autoStart`。
- `Mcp` 里 `urlOf()` 统一取地址，`call/resourceRead/promptGet` 共用一份，少一处重复匹配。

---

## 0.71 更新

**一、交付物瘦身**

压缩包里只留四样：apk、README.md、介绍.txt、源码/。之前多出来的「交接」「32位测试包」两个目录按你的要求去掉了 —— 32 位测试包本来就是一次性给的，交接文档的内容合进 `源码/开发指南.md` 末尾，不另占目录。

**二、省 token：重复行自动合并**

长输出（日志、目录列表、`ps`、`logcat`）经常一堆一模一样的行。回执打包前先过一遍 `foldRepeats()`：

- 同一行连续出现 ≥4 次 → 收成一行加 `[同 N 行]`；
- 连续空行只留一行；
- 只在能省下 5% 以上才用折叠结果，否则原样返回（短输出不受影响）；
- 会多用几个字说明合并了多少行，不让 AI 误以为输出真的这么短。

**三、省 token：截图压得更狠一点**

发出去的图最长边从 1600 收到 1280，JPEG 质量 85 → 80。手机文字截图在这个档位仍然清楚，但每张的体积和视觉 token 明显下来。

**四、导出本对话（重做）**

原来只把**屏幕上看得见的气泡**拼成 md，存在 App 私有目录里，还得连电脑才拿得到。现在：

- 从存档读**全量**（折叠起来的、滚上去的都在），最多 20 万字符；
- 按角色区分：`**我**` / `**AI**` / `> 系统：` / `> 工具 ✓：`；
- 写到 `/sdcard/Download/蜥蜴AI-对话-时间.md`，没权限自动退到 App 外部目录；
- 路径自动进剪贴板，弹层里给前 1200 字预览，直接从文件管理器就能发出去。
- 入口：设置 →「记录与页面 → 导出本对话」。

**五、性能：聊天存档批量落盘**

原来每来一条消息就开一次文件流追加一行，跑长任务时一分钟能开几十次。现在后台写线程一次取出最多 60 条拼成一个字符串写一次，开流次数降到原来的几十分之一；队列空才退出线程，逻辑不变。

---

## 0.72 更新

**一、彻底不要「接手」这一步**

之前只做了「发消息自动开代理」。漏了一半：代理没开的时候，AI 回过来的工具请求只会打一句「代理没开，点『接手』就执行这条」，等于把活又推回给你。

现在 `Agent.onReply()` 里：`!running` 且这条回复带工具请求、且不是已经执行过的同一条 → 直接 `takeOver()`，自己接手跑，并留一句「代理没开，这条要动手机，我自己接手，你不用点」。由设置「代理 → 自动接手」控制，默认开。

**二、发消息路径不再有静默失败**

- `sendQuickRaw()` 里 `Agent.I == null` 原来直接 `return`（消息进了气泡、网页却没收到，什么都不说）。现在写日志 + 弹提示。
- `cfg.autoStart` 关掉时也不再闷着：明确告诉你"这条只发出去了，没进执行循环"，并且 AI 要动手机时照样自动接手。
- 两个开关都关的情况才需要手点「开始代理」。

**三、发送键被盖住：先修再点，不再跳过**

日志里那两条 `候选 1/2 被别的东西盖住了，跳过` 说明主按钮被浮层压着，直接放弃改走回车。现在第一次遇到遮挡会：记录遮挡元素（`tag#class` 写进日志）→ `repair()` 清遮罩 / 恢复滚动 → 重新取候选再点；还不行才跳过。

**四、`hitOK()` 不再误判**

命中元素如果是 `visibility:hidden` 的（实际看不见），照样放行；被挡住时把遮挡物记到 `window.__tyxyCover`，体检和日志都能看到到底是谁盖住了发送键。

---

## 0.72 补充（同版）

**五、修掉一个真 bug：主输入框发消息根本没走自动开代理**

上一版只改了「快捷胶囊」那条路（`sendQuickRaw`），而**主输入框的「发送」按钮走的是 `sendFromChat() → Agent.send()`**，那里压根没判断要不要开代理。所以你看到的现象是：消息确实发出去了，AI 也回了，然后只留一句「代理没开，点接手」——因为 `running` 一直是 false。

修法不放在界面层，放在 `Agent.send()` 开头：未运行且 `cfg.autoStart` → 先 `startWith(text)`，说明书发完自动把这条接上。所有路径（输入框、胶囊、模板、气泡重发、附件前的文字）一次全覆盖。

**六、我的快捷指令（DIY）**

输入框上面那排胶囊末尾，现在能加自己的：

- 设置 →「界面 → 我的快捷指令」，或胶囊末尾的「＋我的」直接进；
- 一句话就行，比如「读一下现在电量」「截个图发我」；最多 12 条；
- 胶囊上点一下 = 直接发；长按 = 只填进输入框，改完再发；
- 管理页每条点开：现在就发一次 / 改内容 / 删掉。

**七、我的规矩（长期嘱咐）**

设置 →「界面 → 我的规矩」，写一段话，跟着每次说明书一起发出去。比如「叫我田园蜥蜴」「回答先给结论，别写客套话」「不要用表格」。只有发说明书那一轮会带（说明书复用时也带），不是每条都塞，不浪费 token。

**八、发失败不再丢字**

`onUserSent(false)` 时，如果输入框是空的，自动把刚那条放回去，并说明「这条没发出去，我放回输入框了」。以前发失败就是一句话消失，还得重打。

---

## 0.73 更新

**这版只干一件事：把「选择对话 / 创建分享链接」这个页面从根上掐掉**

之前两版都在「点开之后怎么关」上打转，方向就是错的。这次分四层堵：

**一、真正的原因：那个页面根本没被识别成弹层**

`sharePanel()` 判断分享面板用的是 `modalEls()`，而 `modalEls()` 只认 `[role="dialog"]`、`class*="modal"`、`class*="mask"` 这些。这个「选择对话」是全屏视图，不带任何这类特征 —— 所以 `sharePanel()` 一直返回 null，`killShare` 一直返回 `none`，我写的所有"自动收起"从来没对它生效过。

现在 `findShare()` 不依赖弹层特征：先看弹层，再兜底用整页文本判断（页面上有「创建分享链接」，或「选择对话」+「全选」），然后从命中节点往上找宽度超过屏幕 6 成的容器。判定结果缓存 280ms，不影响点击性能。

**二、入口直接消失**

- 注入一段 CSS：`button[aria-label*="分享"]`、`[class*="share"]` 的按钮/链接一律 `display:none !important`，React 重渲染也照样隐藏。
- 再叠一层 JS：每 1.4 秒扫一遍 `button/[role=button]/a`，className、aria-label、title、`svg use` 的 href 里带 share/分享、或文字正好是「分享」的，逐个隐藏并打标记。

**三、点了也无效**

`pointerdown` / `mousedown` / `click` 三个事件都在**捕获阶段**挂了监听，从点击目标往上数 8 层，命中分享特征就 `preventDefault + stopPropagation + stopImmediatePropagation`。不管是脚本点的还是手滑点的，事件到不了 React 那边。

**四、万一已经进去了，1 秒内出来**

- 轮询从 700ms 收到 500ms，命中就点「取消」；点不到就 `history.back()`，再不行才隐藏面板并把原因写进日志。
- Java 侧兜底：`shouldOverrideUrlLoading` 和 `onPageFinished` 都查 URL，含 `/share`、`share/`、`shared` 的直接拦下，并退回上次那个对话 URL。
- `chatUrlSaved()` / `saveChatUrl()` 不再接受分享页 URL。以前如果被带到分享页，那个 URL 会被存成"上次的对话"，之后每次启动都回到分享页 —— 这很可能是你"老是看到"的原因之一。存过的脏 URL 会在读取时自动清掉。
- JS 的 `openChat()` 也不再点含 `/share` 的链接。

---

## 0.74 更新

**你反复看到「选择对话」的直接原因找到了：是我自己点开的**

发消息时，脚本会列出页面上所有 18–64 像素的圆角按钮，按分数挑最像发送键的那个点。问题在打分规则里：

- 图标按钮（`svg`）**加 10 分**；
- class 里带 `primary`/`send` **加 15 分**；
- 位置分只是加减，**不构成排除**。

DeepSeek 顶栏那个分享图标，正好是「svg 图标 + class 带 primary 的圆角按钮 + 尺寸 40 左右」，稳稳拿到正分进了候选池。点下去就是「选择对话 / 创建分享链接」。之前点完有一句 `if (sharePanel())` 想兜住，但 `sharePanel()` 认不出这个全屏页（0.73 才修），所以它从来没拦住过，反而一路把页面带到分享页。

**这版把这些口子一个个堵死：**

一、候选池的准入改成硬条件，不再是打分
- 名字里带分享/share/发布/点赞/删除/重新生成的，直接不进池（原来就有，但只认 aria-label，纯图标按钮没标签，白名单形同虚设）。
- 用 `shareFeature()` 复查，命中就踢出。
- 检查 class 里（按钮本身、里面的 `svg`、`<use>` 的 href）有没有 share，有就踢出。
- **位置硬门槛**：不在输入框所在容器里的按钮，必须和输入框同一水平带（上下 130 像素内）且在输入框左侧 80 像素以内。顶栏那个图标直接被排除。
- 在同一个容器里的，加 40 分优先；这一条让"发送键"更准，也顺带解决"候选被盖住"。

二、点完还会被记住
- 万一某个按钮点下去真的弹出分享面板，立刻打 `__tyxyBad` 标记，以后永远不再点它，并在日志里写清楚。

三、拦截从"点下去那一下"扩到全链路
- 捕获阶段监听从 3 个事件扩到 8 个：pointerdown/pointerup/mousedown/mouseup/click/touchstart/touchend/contextmenu，全部 `passive:false`。
- 每次拦截都会在日志里写「拦下一次点分享入口（第 N 次）」，N 会累加，`<健康检查>` 里也带出来了。如果还出问题，看这个数字就知道拦没拦住。
- 顺手也拦了别的入口：`window.open` 打开分享地址、`history.pushState/replaceState` 把地址改成分享页。地址层面就回不去了。

四、顺手改的一个体验问题
- 发消息前如果页面正在生成，会先等它停（最多 6 秒），不再硬塞进去打断它。

装 0.74 覆盖即可，签名没变。

---

## 0.75 更新

### 一、顶栏最右边那个按钮点不到

原因：原来那排按钮是「标题 + 状态点 + 6 个固定宽按钮」硬塞在一行。720p 屏按 3 倍密度算只有 240dp 宽，固定项加起来 370 多 dp，LinearLayout 把标题压到 0 之后开始裁最后一个 —— 也就是 `⋯`（设置）被裁到屏幕外，看得见一点、点不到。

改法：标题和状态点留在左边，右边 6 个按钮整体塞进一个 `HorizontalScrollView`，高度 38dp、`OVER_SCROLL_NEVER`，内容用 `Gravity.RIGHT`。屏幕够宽就贴右对齐，不够宽就能横滑，任何机型都不会再有"露一半点不到"的按钮。

### 二、弹窗全面换皮

- 新增 `Sheet.java`：圆角 24dp 的底部抽屉，顶部拖拽条、标题 + 副标题、可滚动列表、选中项描边、底部「取消」。长列表超过屏高 60% 自动变成内部滚动，不会再被裁。
- 这批入口全部从 `AlertDialog.setItems` 换成底部抽屉：授权中心、更多、设置分组、MCP 工具（含单服务器二级菜单）、定时任务、启动页与公益卡、清空对话、添加附件、气泡菜单、选择对话。
- 另外加了一套统一主题 `@style/TyxyTheme` + `@style/TyxyDialog`：还剩的 `AlertDialog`（表单类、确认类）也自动变成暗底、圆角 22dp、绿色描边、暗色遮罩。不用一个个改，全局生效。

### 三、MCP 客户端按协议重写

原来那套问题不少：每次调用都重新 `initialize`（多两次往返、还可能打爆对方的会话限制）、SSE 只取最后一行 `data:`、没有 `notifications/initialized`、`tools/list` 不翻页、工具调用失败还盲重试（有副作用的工具会被执行两次）。

- **握手只做一次**：`initialize` → 记 `Mcp-Session-Id`、服务端回的 `protocolVersion`、`capabilities`、`serverInfo` → 发 `notifications/initialized`。之后 20 分钟内复用，超时或收到 404/400/406 才重来一次。
- **SSE 正确解析**：按空行切事件、多行 `data:` 拼接、挑 `id` 对得上的那条；对不上就退回第一条带 `result`/`error` 的；纯 JSON 也认。
- **分页**：`tools/list` 跟 `nextCursor` 最多 6 页，`resources/list`、`prompts/list` 各 4 页。
- **不再盲重试工具调用**：`tools/call` 只发一次。断网/超时会明确说"对方可能已经执行，先别自动重试"，避免重复扣费、重复执行。只有网络没建立（连都没连上）才自动再试一次。
- **错误翻译成人话**：JSON-RPC 的 -32601/-32602/-32603 和 HTTP 401/403/404/405/406/429/5xx 都给了中文解释和下一步该干嘛（比如"去高级请求头加 Authorization"）。
- **调用前先自检**：工具名不存在会挑一个最像的提示；必填参数缺了直接告诉你缺哪个、并把这个工具的 schema 贴出来，AI 一次就能改对。
- **返回内容渲染**：text / image / audio / resource（内嵌文本或二进制）/ resource_link / structuredContent 都分别处理，不再只认得 text。
- **能力感知**：服务器没声明 `resources` 或 `prompts` 就直接说"不支持"，不再白跑一趟。
- **新增「会话与协议体检」**：MCP 工具页第三项，能看到每个服务器的地址、工具数、能力、Session 有没有、协议版本、服务端名字版本、上次握手多久前、上次错误。
- **新增「长按试跑」**：MCP 工具开关页里长按任意一行，填 JSON 参数直接调一次，看真实返回。调不通的时候不用再让 AI 猜。

---

## 0.76 更新

### 一、顶栏还是被截断 —— 这次换成菜单，不再塞按钮

0.75 把按钮塞进横滑条，结果标题和横滑条都带 `weight=1`，宽带被对半分，横滑条只剩一半，看着还是"只显示到那个地方"。真问题不是滚动，是**这一行根本放不下 5 个按钮**：720p 按 3 倍密度只有 240dp，标题 + 状态 + 6 个按钮要 370 多 dp。

所以这次把顶栏压到只剩三样：`蜥蜴 AI`（占剩余宽度、超长省略）、状态点（限宽 64dp、超长省略）、右边一个 `≡`（34dp）。所有入口收进 `≡` 弹出的抽屉：

`新对话 / 历史对话 / 切到网页 / 网页体检 / 授权中心 / 诊断与日志 / 清空对话 / 设置`

长按 `≡` 直接进设置。这样不管屏多窄，右上角都完整可见、可点。

### 二、闪退不再"不知道为什么"

原来就装了崩溃捕获，但只写进私有目录的 `crash.log`，要自己翻设置才看得到，崩了等于没说。

- 崩溃记录现在带**版本号、机型、Android 版本、API、线程名**，私有目录和 `Android/data/.../files/蜥蜴AI崩溃.txt` 各写一份。
- **下次启动自动弹出来**（同一份崩溃只弹一次，不烦人）：可以「看完整堆栈 / 复制给开发者 / 清掉」。
- 复制出来的内容直接发我就行，一行行能定位到具体类和方法。
- 抽屉和弹窗全部加了 try/catch 和 `isFinishing` 保护，界面层出错最多是弹不出来，不会把整个 App 带走。

### 三、顺手清理

- 去掉了 0.75 误加的时间/日期选择器主题覆盖（那个主题是给 Alert 弹窗的，给选择器用有崩的风险）。

## 0.77 这一版解决了什么

- 分享面板彻底封死：网页里新插进来的分享面板（选择对话 / 创建分享链接 / 全选）用 MutationObserver 在浏览器绘制之前就 display:none 掉，日志里记「秒杀分享面板」；顶栏 13% 高度内的图标点击一律拦下，不会再误点分享入口；每次点击都留痕，「≡ → 分享守卫」能看拦了多少次、最近点了什么。
- 聊天输入框绝对干净：不再有 hint 提示语、不再启动时回填草稿、发送失败也不往框里塞字，用户打什么就是什么。
- 顶栏只留一个「≡」，去掉了重复的「菜单」文字按钮，标题、状态点、图标三段在一行内完整可见。
- 底部抽屉换成可手势关闭：点抽屉上方任意空白、或按住手柄/标题往下拖，抽屉自动上滑退出；「取消」仍然保留。
- 抽屉高度钳制在屏高 84%，条目再多也不会顶出屏幕。

## 0.78 这一版

- 切网页这件事彻底做硬：点「网页」时强制把 WebView 提到最前、恢复渲染与计时器、页面若是空的重开对话页；1.2 秒后自检一次「脚本在不在、页面有没有内容」，不在就重新注入，还是空的就重载。
- 网页模式左上多了一个绿色「⟵ 对话」药丸，永远点得到，不用再摸面板找「对话」。
- 代理没开却要动手时，第一次会弹一个「要不要以后都自动执行？」，点「以后都自动」就再也不用点接手。
- 设置里「代理」那一块的空白修掉了：开关控件原来没量尺寸，被撑成一条空条；现在固定 44×26dp，右侧控件参数也不会被丢掉。
- 「代理」组新增两条：「一键全自动」（自动开代理+自动接手+自动继续一次点齐）、「此刻运行状态」（跑没跑、第几步、页面在哪、多久前有回复）。

## 0.79 这一版

- 悬浮球重做：位置改成左上坐标系，拖动有屏幕边界限制，不会再被拖出屏幕「消失」；松手自动吸边；位置写进配置，重启还在原位；长按球出菜单（打开面板 / 回到右上角 / 收起来），收起来后从 ≡ 菜单能找回；设置里也有入口。
- 卡顿优化：运行条原来每 900ms 无条件 setText 触发整屏重排，现在只在文字变化时刷；步骤列表本来就有指纹去重，未变不重建。
- 步骤页不再自己关：跑完、空闲都不再自动收起，只有你点「收起」或返回键才关；没有步骤时给的是说明页而不是一句 Toast。
- 设置新增「网页数据」：清空网页缓存（只清临时文件）、清空网页全部数据（会退出登录，连续两次确认才执行）、重开对话页。
- 应用管理去掉「多开」假功能：清除数据跳系统应用页并提示点「存储和缓存」；卸载走系统卸载确认；安装先把 APK 复制进应用缓存，再交给系统安装器（新加了 ApkProv），content:// 选择器选的文件也能装了。
- AI 自己能管自己：新增 <stop/> 自己叫停、<self/> 看自身状态、<cfg/> 读写自己的配置、<quick/> 管快捷指令、<mcp type="add|del|diag"/> 自己接 MCP 服务器；说明书里补了英文 SELF SERVICE 段。
- 说明书不再刷屏：同一份说明书 45 分钟内不重复发送，只发记忆与环境。

## v1.100 设置页结构自检与补全

- 主设置页补齐原来只在旧弹窗或 AI 命令里能改的开关：完整说明书、危险操作先问我、动手前每次确认、收起悬浮球。
- 新增「步长与步数」表单：每步最短/最长等待毫秒、最多连续跑几步，保存后统一走配置门面收敛范围并即时生效。
- 诊断组补「点过的元素记录」：查看点过哪些坐标、有没有反应，可一键清空，排查 UI 适配。
- 主对话页「设置」小按钮改为打开新分组大页，不再进旧表单；旧表单方法保留以免断引用，已不再作为入口。
- 旧表单可迁移能力逐项核对到新页：节奏限流、步长步数、确认类、点过记录、长期记忆、电池白名单、UA 身份（电脑/手机/手改/查看/清回自动）。对话地址、默认 MCP、球坐标等高级项留在通用键值表兜底。

## v1.101 常用站收藏 + 编队复用当前站

- 站点列表顶部新增「我的常用站」：收藏过的站置顶直接点，不用每次手输网址；点开可切到或从收藏移除。内置站菜单里也能「★ 收藏这一站」。
- 自定义站输完网址切过去后自动存进常用站，下次在列表顶部直接选。
- 编队加成员时网址留空就用当前这一站，弹窗里还有「用当前这一站」快捷按钮，不用抄网址。
- 文件片段操作话术补全：replace 留空 repl 即删片段，re: 开头按正则，找不到不会动文件，改前先 grep 定位。

## v1.102 编队直接挑站点 + 修成员换站

- 编队加成员新增「从站点清单挑选」：把站点清单里现成的站直接选给成员，不用敲网址；也能用当前这一站或手输网址。
- 修了成员「换它那一站」原来误打开新建成员表单的问题；现在只改现有成员的站，换站后清掉旧站记住的对话页，不会串。
- 抽出通用站点挑选弹窗，分组列清单，编队加成员和换站共用一套。

## v1.103 编队并行 + 工作流面板 + 对话归档

- 编队改成并行：不同站的成员各占后台窗口同时干活，最多同时 2 个，其余排队；同站复用同一个后台窗口。成员回话、发工具都在各自后台线程跑，工具执行同一时刻只进一个，防止串站。
- 后台窗口开不出时不再切走你当前主站，直接提示失败，主对话始终留给你。
- 设置页新增「工作流」面板：存好的一连串步骤点一下就跑，能看内容、挂定时、删除，和 AI 命令 `<wf>` 读写同一份。
- 新增对话归档：`<digest n="30"/>` 或长期记忆弹窗里的「归档最近对话」，把最近对话打包进长期记忆，长对话聊久了先归档一次，旧要点下次自动带上。

## v1.104 脚本池文件夹式多片段

- 每个脚本池里对话脚本、浏览脚本各可放多个 `.js` 片段，放在 `agent/`、`webcore/` 子文件夹，按文件名顺序合并注入；旧版单文件脚本自动兼容，不用搬。
- 界面「管理对话/浏览脚本片段」里能看、覆盖写、追加、删片段、新建片段；AI 用 `<script do="listparts/read/write/append/delpart" file="…"/>` 管片段。
- 绑定关系不变：一个站点只绑一个脚本池，一个池可复用给多个站。

## v1.105 GitHub 备份 / 终端多开 / 环境安装

- GitHub：PAT 登录校验、列仓库、建私有仓、上传本地文件、看 Release；AI 用 `<gh>` 命令，设置页「GitHub 备份」面板可手动操作。无令牌或网络不通直接报错，不伪造成功。
- 终端：多开会话跑命令，AI 和你共用同一个终端面板；`<term do="run/list/new/del/clear">` 管会话，命令复用原有权限链自动降级，超时 30 秒。
- 环境：`<env do="probe/guide/install">` 检测 node/python/git/java 等工具链，检测到 pkg/apt 才真正安装，主安卓空间只给引导脚本。
- 手册与设置页按板块重新归类，新增「云端与终端」分组。

## v1.106 真实链路加固

- GitHub：修掉二进制上传损坏（按原始字节 base64，不再走 UTF-8 文本往返）；新增 Release 资产上传，自动查/建 tag 并返回下载地址；错误响应提取 GitHub 返回的 message；仓库列表自动翻页。
- 终端：cd 先验证目录存在再记住；支持 export 会话环境变量；命令历史上下键翻页；执行段不持锁不阻塞别的会话；只回本次输出不喂整段历史；超时可调（默认 30 秒，上限 300 秒）。
- 工具链：探测改成一条 shell 批量跑完；工具链安装命令独立成 `<toolchain>`，避让既有系统画像工具 `<env>`，不再撞车。

## v1.107 站点-脚本集双板块 / 行级文件 / 节点图 / 编队快照

- 站点 ↔ 脚本集：站点列表直接标出当前挂载的脚本集；站点菜单可卸下（回基础集，基础集不可卸）；脚本集面板支持挂到适用站、卸下、按链接更新、全部更新、登记/改元信息；删集后绑定站自动回基础。
- 脚本集结构：每集一个文件夹，`agent/`、`webcore/` 各放多个 `.js`，外加 `config.json`（名称/版本/作者/更新链接/适用站）；基础集随包只读删不掉。
- 文件按行操作：`read from/to` 读区间；`write op=replace/insert/delete` 替换、某行后插入、删行，删完不留空行；改前自动留 `.bak`。
- 节点图（flowgraph）：可视化步骤图，节点带标题/内容/状态/类型（笔记/命令/链接/应用/路径/设置），连线单向或双向、可带注释；可新建/改/删节点与连线，跑图转成既有步骤链执行；AI 与界面双端可调。
- 编队：成员窗口可直接打开查看；成员菜单新增「注入快照」，看它当前网址与挂载脚本集；主脑可查看成员注入情况。
- GitHub：支持导入凭证包 zip（自动识别 token 并校验）；新增列工作流、触发云端编译、看运行记录；命令面 `<gh do="importzip/workflows/dispatch/runs"/>`。

## v1.108 关于入口 / 反馈链路 / GitHub 可选定位

- 关于页新增「联系与官方」：官方仓库、官方网站在应用内 AI 浏览器打开，反馈邮箱通过系统邮件应用调起；并提示先导出诊断包再反馈。
- 诊断与反馈措辞统一为「联系作者」：闪退记录、诊断报告、诊断包、页面自检等复制结果不再写「发给我/复制给我」，统一引导到关于页反馈邮箱。
- GitHub 云端备份明确为可选增强：不登录不影响软件使用；未登录/令牌无效文案与手册均改为可选定位，登录方式为用户自填 PAT 或导入凭证包，包内不内置任何账号或令牌。
- 全局措辞官方化：面板标题、按钮、提示与快捷指令去掉口语化指代。

## v1.109 官方链接走应用内 AI 浏览器 / 浏览器改名

- 关于页官方仓库、官方网站不再拉起外部浏览器，改为复用软件自带的 AI 浏览器（独立浏览层）在应用内打开；经 `open_url` 接力，`singleTask` 下 onCreate 与 onNewIntent 都会落到浏览层；反馈邮箱仍走系统邮件应用。
- 自带浏览层统一更名为「AI 浏览器」：菜单、地址栏标题、编队引导、命令面与手册描述同步改名。
- 回归自检：脚本集、文件行级读写、节点图、GitHub、编队、终端、AI 浏览器多窗口等命令面均在 Tools → MainActivity/core 闭环，未发现占位实现。

## v1.110 站点 / 脚本集弹窗卡片化

- 站点选择由长条文字列表改为宽长方形卡片：每站一张卡，标题站名、副标题网址与脚本集/状态标签，按钮行直达「切换 / 校准 / 脚本集」；点卡片进站点详情（收藏、忘掉位置、接力、换绑等高级操作仍在详情）。
- 脚本集面板改为卡片列表：每集一张卡，副标题行数/绑定站数/版本/说明，按钮直达「绑当前站 / 更新 / 删除」（基础集无更新删除）；点卡片进集详情，管理各片段、改名、元信息、挂载适用站等。
- 通用卡片组件 `Sheet.cards` 复用既有底部弹窗骨架，分组头、卡片按钮、整卡点击均可配置；命令面与后端方法未改，AI 仍可经 `site` / `script` 命令直接操作。

## v1.111 内置文件管理器 / GitHub 选文件 / 执行链路诊断修复

- 新增内置文件管理器 `FileManActivity`：浏览本机、SD 卡、OTG U 盘；目录在前文件在后排序；顶部路径面包屑、新建文件/目录、按名搜索；长按多选，底部全选/复制/剪切/粘贴/删除/分享/退出；单项菜单含复制路径、信息与哈希（md5/sha1）、改名、复制/剪切/删除/分享。
- 打开分派：文本类进内置编辑器（>500KB 只读，保存留 .bak）；html/htm 走应用内 AI 浏览器；sh/bash 二级确认后在新终端会话执行；zip 解压到同级目录（加密包提示用系统/终端工具解压，不伪造解密）；apk 走安装 intent；其余系统打开。可作为外部应用调起的文件/目录选择器，回传绝对路径与 FileProvider uri。
- GitHub 链路做实：导入凭证包、上传文件、发布资产三处对话框的本地路径框旁加「浏览选择」，打开内置文件管理器点选文件，回传自动填入；凭证包选完自动导入；GitHub 菜单由纯文字列表改为分组卡片，AI 仍经 `<gh do=.../>` 走后端带令牌。
- 修复 ask 问答工具参数丢失：问题属性兼容 q/text/question/title/ask/body，选项属性兼容 opts/options/choose/choices/items，选项按 `|` 拆分，不再裸显 `question` 字样。
- 修复生成中误点停止生成按钮：发送键候选四处循环（圆形按钮/主按钮/兜底/邻近按钮）与记忆校验、记忆写入均排除停止/中断/重新生成类按钮，busy 期间不会把停止按钮当发送键。
- 修复一批多操作只执行前 3 个：单批上限由 3 提到 6；超出的操作在回执里列名带回，下一轮继续，不再静默丢弃；界面日志同步说明本批与剩余。
- 存储授权引导：文件管理器进入时检测所有文件访问，缺失则弹窗引导前往授权；设置页「应用管理」后新增「文件管理」入口。

## v1.112 框架收口 / 资源泄漏修复 / 链路加固

- 线程收口：一次性后台任务统一迁入 `core.Pool` 线程池（apps 导出/扫描/图标、定时命令、环境探测、MCP 自动刷新、Shizuku/Dhizuku 授权探测），长驻 watchdog、写队列、录音计时、网络监听与并行探针保留原线程；后台任务带名称、存活计数与慢任务诊断，便于定位卡顿。
- 资源泄漏修复：文件管理器解压补目录穿越校验、回滚只删本次新建目录、各读写流改 try-finally；GitHub 凭证包解压流、文件复制流、哈希计算流、说明文件读取流异常路径均保证关闭。
- 文件管理器信息框：大文件哈希计算移到后台线程，先弹“正在计算哈希…”，主线程不卡住；目录不计算哈希。
- ask 问答工具再补 body/title 属性兼容，界面日志与后端解析一致；文件管理器搜索栏恢复可见。
- 关于页仓库入口文案定为「开源仓库」，点击复用应用内 AI 浏览器打开。

## v1.113 开源仓库地址回填

- 关于页「开源仓库」入口指向真实公开仓库 `https://github.com/PoorMaid/TyxyAI`，点击在应用内 AI 浏览器打开；源码、手册、说明与本版本号同步托管到该仓库。

## v1.114 ask 问答兼容补全 / 文件管理器目录导航

- `ask` 问答问题属性再补 prompt/message/content/desc/ask_q/question_text 等别名，选项补 answers/answer；属性全空时取首个非空属性兜底，不再裸报「没写要问什么」。
- 文件管理器顶部新增「目录」入口：列出本机根目录与已挂载存储、收藏目录、手动输入路径跳转；当前目录可一键收藏/取消收藏，收藏持久化；面包屑点击同样打开目录选择。
- 目录进入、返回上级、多选复制剪切粘贴删除分享、文本编辑、哈希详情等既有能力保留。

## v1.115 工作流矢量画布 / 脚本集挂载修正

- 工作流节点图改为原生矢量画布：节点按状态着色（待命/进行中/已完成/已暂停/失败/自定义），显示标题、类型、参数与内容；连线支持单向/双向箭头，连线注释落在中点上方带底色、不压线；可拖拽节点落点，点节点查看/编辑/改状态/删除，点空白处新建节点，画布可双向滚动。
- 脚本集「挂载全部适用站」修正：内置站点也纳入批量挂载；被其他集占用的站跳过并单列提示；卡片副标题补作者、适用站点清单。
- 发送键选择器在记忆读取与候选阶段双重排除停止生成按钮，旧错误记忆不会再被选中。

## v1.116 官方脚本集包分发

- 脚本集面板新增「拉取官方集」：从 GitHub Release 资产 `scripts.zip` 多源（直连 + 镜像）下载整包，按集并入；本地自建集保留不覆盖，官方集按版本比对更新，不删除任何本地集。
- 脚本集卡片标注来源：内置 / 官方 / 自建；AI 可用 `<script do="official"/>` 拉取官方集、`<script do="updateall"/>` 批量更新。

## v1.117 内置基础集纳入官方包覆盖

- 并入规则修正：内置基础集不再只读跳过，官方包内的对话页 / 浏览页脚本片段会覆盖安装包内置版本；目录有覆盖片段时优先读目录，缺失再回退内置 assets。
- 官方集与基础集更新前先清空旧片段目录再写入本次包内片段，版本升级后被移除的旧片段不再残留；本地自建集始终保留不动。
- 基础集对用户手动编辑仍只读，仅官方包可更新；脚本集片段列表与行数统计改为按实际目录内容计算。

## v1.118 ask 选项弹窗解析加固

- 选项兼容更多编码：JSON 数组、逗号 / 顿号 / 分号 / 换行 / 空格分隔，自动去引号、去键名前缀、去空项去重，最多 6 项。
- 选项字段名补充 buttons / prompts / menu / actions，问题字段补充 label / subject；选项写在标签正文（换行分段）时自动从正文提取。
- 选项不足 2 个时回退手动输入框，不再只给「都不对」；ask 原始属性与正文写入本地日志，便于排查未识别的站点回复格式。

## v1.119 站点专用脚本集与面板卡顿修复

- 脚本池按站点派生只读专用集：每个内置站点对应一个「站点专用集」（id 为 `site_站点代号`），标注适用站点域名，可绑当前站或挂载到全部适用站；通用基础集只作兜底，未单独绑集的站点仍走基础脚本。
- 站点专用集内容随通用基础脚本下发，站点选择器差异由内置引擎按当前域名自动匹配；专用集不可改名、改说明、覆盖写、追加、删片段或删除，要改先自建一个自己的集。
- 面板卡顿修复：站点弹窗与脚本集弹窗在主线程只解析集元信息（名称、适用站、绑定数、版本、作者），不再逐个读取整段脚本统计行数；脚本行数改为后台或详情按需统计，避免打开站点 / 脚本集面板时长时间卡住。
- AI 工具列出脚本集时在后台补全行数；内置专用集在 AI 工具侧同样只读，读脚本、绑站可用，写改删会被拒绝并给出提示。

## v1.120 专用集接入真实站点档案与 ask 选项解析加固

- 内置站点专用集不再只挂名字：档案从站点档案表按代号取回，卡片与详情直接显示实测 / 待校准、单条字数上限、附件个数、回复区与用户气泡候选组数、发送确认窗口等真实适配信息，适用域名一并列出。
- 站点档案表按代号反查补齐接口；专用集与站点一一对应，注入时仍按当前 URL 注入本站档案，绑定集只作挂载标签，档案随站、脚本随集。
- ask 问答选项解析加固：去除选项残留的序号 / 列表前缀（`1.`、`2)`、`①`、`-`、`·`、`•` 等），补充分隔符；选项能被切成两项及以上时直接弹按钮列表，避免只剩「都不对」的自由输入。
- 站点 / 脚本集面板沿用轻量元信息加载，行数仍后台或详情按需统计，打开面板不再卡主线程。

## v1.122 网页应用打包链路重构（纯 Java 出包）

- 打包核心独立收口到 `core/webpack/`：二进制清单生成（Axml）、手写 ZIP 组装（ZipBuild）、手写 v1 签名（SignV1）、运行时密钥生成（KeyUtil）、组装编排（PackCore），同类逻辑集中归类，便于定位与后续扩展。
- 包名、版本码、版本名、应用名、首页、图标、标题栏 / 数据持久化 / 下载开关全部本地可配；Manifest 由 Axml 按入参直接生成，不再锁模板包名，权限只保留联网、网络状态、读写存储等壳所必需项。
- 签名不再内置固定 keystore：每次出包在运行时生成 RSA2048 自签密钥，纯 Java 完成 v1 签名；移除内置 apksig 库与打包专用 p12，主包相应瘦身。
- 内置极简 WebView 壳模板（含本地资源拦截、下载、文件选择、长按存图等运行时能力）；选定整个 HTML 工程目录（依赖、图片、脚本、样式表一并打入）即可出可安装 APK，面板内可查看大小、安装或删除，复用现有安装器链路。
- 图标提供四套内置配色（按应用名首字母生成），也支持导入本地图片；AI 可直接用 `<webapp dir="..." name="..." pkg="..." vc="..." vn="..." entry="..." icon="..."/>` 一路调用出包。
- 本轮为本地纯代码路线：产物走 v1 签名；自有 keystore 导入、v2 / v3 签名属后续云端构建能力，接口预留。

