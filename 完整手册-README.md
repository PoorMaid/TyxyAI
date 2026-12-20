# 蜥蜴 AI（com.tyxy.agent）

把 DeepSeek 网页版当大脑、把手机当执行终端的安卓客户端。不是套壳：网页只负责"想"，动手的部分（跑命令、读文件、看屏幕、点屏幕、发截图）全在本地完成，再把结果按约定格式喂回对话。

当前版本：1.51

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

---

## 0.84 改了什么

- **「步骤」入口合并成一个**：删掉聊天页里的第二个「步骤」侧签，只留一个浮键；步骤抽屉从聊天容器移到最外层，聊天模式和网页模式共用同一份，点左侧空白或返回键收起。
- **修「切不回对话」**：聊天页原先是透明底、浮在 WebView 上层，切回来看着毫无变化。现在给聊天页加了不透明背景并在切回时 `bringToFront`，切网页/切对话都有日志可查；返回键在网页模式下先回对话。
- **新工具 `<steps/>`**：AI 能读自己这一轮跑过的步骤（序号、工具、成功/失败、耗时、摘要），避免重复执行同一步。

---

## 0.85 改了什么

- **不再硬塞旧任务**：启动不再弹「上次没做完」，只留一条聊天提示 + 面板「上次任务」入口，绝不自动发送；任务超 24 小时自动作废；AI 收工时清任务。
- **自动催跑降级**：默认关闭；只有 AI 自己说「还没做/下一步」才催一次，其余当场收工，避免围着旧任务空转。
- **说明书加「不空转」**：做完就停、动手前读 `<steps/>`、不确定能力先 `<help>`、换话题丢旧任务、不许自言自语。
- **MCP 边界写清**：HTTP 型直连，stdio 需外部转 HTTP；未配置 ≠ 不支持。

---

## 0.86 改了什么

- **层级固定，不再互相抢**：`fixStack()` 按 wv→panel→chatView→抽屉→球→步骤键→「对话」键 的固定顺序重排；去掉 `wv/chatView.bringToFront()` 这对互抢调用；球额外挂独立 `OnClickListener` 兜底；回前台重排并校正对话页可见性。
- **植入进度实时显示**：JS 通过 `TyxyAgent.progress("type|done|total")` 上报，原生运行条显示「植入 42%（58/140 字）」，发送前显示「读秒 3.2 秒后点发送」逐 0.1 秒递减，点击后显示「正在点发送」。
- **植入卡住自愈**：每段写完全回读输入框长度，连续 12 次不增长即判定卡住，改为一次性灌全文再发送。

---

## 0.87 改了什么

- **授权中心显示真实状态**：无障碍 / 存储 / 电池白名单 / Shizuku / Dhizuku 每项前缀 ✓ 或 ✗（现查 `enabled_accessibility_services`、`isIgnoringBatteryOptimizations`、`Sz.granted()`、`DhizukuBridge.granted()`）。
- **重复结果去重**：同一 tool+参数在短时间内返回完全相同的长结果（>400 字）时，第二次起只保留前 260 字并注明「别再重复调」，省 token、防死循环。
- **气泡上限 160**：超出后自动移除最早的视图（存档仍在 ChatStore），长对话不再越用越卡。

---

## 0.88 改了什么

- **连续失败提示**：同一工具连续失败 3 次，结果内自动追加 `<hint>` 要求换策略（先 `<ui/>`/`<shot/>`，或 `<ask>` 问用户），不再原地重试。
- **新工具 `<history n="20"/>`**：读本机存档最近 N 条聊天（上限 120），用于网页滚动记录丢失时找回上下文。
- 重复结果去重覆盖到全部工具。

---

## 0.89 改了什么

- **权限申请有实时状态窗**：`permFlow()` 统一处理 Shizuku / Dhizuku，分步显示「连服务 → 检查授权 → 已弹框请点允许」，并实时走「已等 X.X 秒」，结束给出 ✓/✗ 与原因；`szRequest`/`dzRequest` 都改为走它。
- 状态同时写入日志与聊天，事后可查。

---

## 0.90 改了什么（框架层）

- **新增 `Task` 任务对象**（`Task.java`）：目标、计划、状态机（在做/等你回话/做完了/没做成）、步数、预算（默认 60）、失败次数、耗时、最近失败原因；`<task/>` 可读。
- **新增 `Ctx` 上下文预算**（`Ctx.java`）：本轮回填字数记账（默认 24000），超额后超长结果只留前 1200 字并给精确查询建议；`<ctx/>` 可读。
- **Agent 接入**：`start()` 重置预算并开任务；每步 `tick()`；失败记一次；超预算追加收尾 hint；收工/停止落状态。
- **步骤抽屉顶部实时状态行**：在做 · 第 N/60 步 · 失败 M 次 · 回填 Nk/24k 字。
- **网页渲染进程崩溃不再自动续跑**，只重建 + 标记中断。
- 说明书新增 `<task/>`、`<ctx/>` 两节。

---

## 0.91 改了什么（线程安全与稳定）

- **日志改为队列泵送**：`appendLog` 后台线程只入队（`logQ` + `logPumping`），UI 线程 `logPump` 成批 `append`，不再从后台碰 View，也不会刷爆消息队列；`logBuf` 加锁。
- **Task / Ctx 全面同步**：`get()` 与方法级 `synchronized`，`status/steps/fails/budget/used/calls/cut` 改 `volatile`。
- **`askBlocking` 防死锁**：在主线程被调用时直接返回 null 并记日志，避免 latch 阻塞 UI。
- **跨线程字段加 volatile**：植入进度（`progKind/progA/progB/progAt`）、`Sz.prepped`。
- **`<task/>` 附带 `<ctx/>` 统计**，一次看全。

---

## 0.92 改了什么（生命周期解绑）

- **`onDestroy` 重写**：正常退出时先 `Agent.I.stop()`，再 `Agent.UI = null`、`Agent.WV = null`、清空 `Handler` 消息，最后才 `wv.destroy()`；保活运行中则跳过销毁并记日志。
- **新增 `dead` 标记**：`appendLog` / `chatAdd` / `setStatus` / `onProg` 在界面销毁后直接返回，不再向已销毁的视图写入。
- **`<ctx budget="N"/>`**：运行期调整上下文预算（4000–200000 字）。

---

## 0.93 改了什么（小屏 / 横屏适配）

- `panelHeight()`：矮屏 52%、普通 60%，上限 `屏高-140dp`，下限 180dp。
- `drawerWidth()`：屏宽 74%，上限 `屏宽-56dp`，下限 240dp，两处抽屉布局统一走它。
- 面板新增 `taskLine`：实时显示「在做 · 第 N/60 步 · 失败 M 次 · 回填 Nk/24k 字」。

---

## 0.94 改了什么

- **注入脚本双保险**：`inputEl0`/`sendBtn0` 保留原精确规则，外层 `inputEl()`/`sendBtn()` 兜底——按「视口下半部 + 尺寸」找输入框，按「文案含 发送/send/提交 + 最右」找发送键，命中写日志。
- **跑任务时 `FLAG_KEEP_SCREEN_ON`**：`Run.phase` 为 THINK/EXEC 时自动加，结束自动清，避免熄屏后点击落到锁屏。
- **新工具 `<battery/>`**：电量 + 充电状态，低电提醒。
- **新工具 `<net/>`**：在线状态、WiFi/移动数据、是否计费网络。
- **`<help search="关键词"/>`**：手册关键词检索，返回命中片段。

---

## 0.95 改了什么（对着 2026-12-18 的诊断包修的）

- **工具循环被跨线程改界面打死**（`CalledFromWrongThreadException`，日志里连现两次）：`chatResult` / `refreshSteps` / `fillSteps` / `setStatus` / `askTakeover` 全部加线程守卫，非界面线程自动转投。
- **循环异常不再无声死掉**：`crash(Throwable)` 复位 `Run` 状态、停读秒、写聊天说明；单步执行异常降级为该步失败。
- **4 分钟无新步骤自动复位**：`guardPhase/guardStep/guardAt`，避免无限读秒。
- **悬浮球面板**：打开时 `root.bringChildToFront(panel)` 压过聊天页；420ms 防连点；打开 220ms 后自检高度并强制重排；`onWindowFocusChanged` 补压。
- **单步重试**：`Step.raw` + `Agent.retryStep(n)`，抽屉里长按失败步即可重跑。
- **发送键兜底**：`candidates()` 为空时回落到 `sendBtn()`；按钮尺寸限制 18–64 → 12–96。
- **输入框看门狗**：`watchInput()` 每 0.7s 探测，2 分钟内出现即报。
- **日志去噪**：过滤 DOMNodeRemoved/MutationEvent，同错 6s 内只记一次。
- **修自检空指针**：`Manual` 的 `reuse/setReuse/lastUrl/lastAt` 对 null Context 直接返回默认值。

---

## 0.96 改了什么

- **按文字/编号操作**：`<tap text="…"/>`、`<tap index="3"/>`（兼容 `idx`）、`<click idx="3"/>`、`<longpress text="…"/>`（兼容 idx / 坐标）。
- **新工具 `<scrollto text="…" dir="down" max="6" tap="0"/>`**：滚动直到文字出现并点击；`Screen.scrollToText`。
- **`<waitfor gone="1"/>`**：等文字消失（加载结束），`Screen.waitForGone`。
- **坐标越界拦截**：`tap/swipe/longPress` 先比对 `DisplayMetrics`，越界直接返回真实分辨率提示。
- **`Ui.list` 元素过少提示**：可读元素 < 4 个时提示改用 `<ocr/>` / `<shot/>` / 按文字点。
- **动作后验证改轮询**：`executeStep` 里 mutating 分支每 120ms 采样 `Ui.signature()`，最多 1000ms，变了就继续。
- **锁屏检测**：`checkLock()` 每 2.5s 一次，锁屏时日志 + 聊天提醒（20s 内不重复）。
- **长按悬浮球菜单扩展**：截图 / 读屏 / 继续 / 停任务 / 重试最后一步 / 导出诊断 / 收起球 / 回到右上角。
- **步骤页失败项「重试」按钮**：`confirmRetry(n, tool, desc)` → `Agent.retryStep(n)`。
- **补跨线程**：`inject()`、`rebuildQuick()` 加 `onMain()` 守卫。

---

## 0.97 改了什么

- **面板内输入**：`buildPanel` 末尾加 `EditText panelInput` + 「发送」，`panelSend()` 走 `sendQuick()`，回车即发。
- **新工具 `<log n="30"/>`**：`MainActivity.logTail(n)` 读 `logBuf` 尾部 5~200 行；`Docs.log` + PROMPT 同步。
- **黑屏唤醒**：`wakeScreen()` 用 `FULL_WAKE_LOCK|ACQUIRE_CAUSES_WAKEUP` 亮 8 秒，任务开始与检测到锁屏时调用。
- **卡死兜底覆盖 WAIT**：`Run.live()` 判 240s（WAIT 300s）。
- **任务页「再跑上次目标」**：`TasksActivity.rerunLast()` 读 `TaskStore.read()[1]`，确认后 `Agent.I.send(goal)`。

## 0.98 改了什么（悬浮球"点了没反应"的真凶 + 敢不敢让它动真东西）

### 1. 悬浮球点了没反应、退出去再进来过很久冒出一个怪页面 —— 找到真因了
不是点击通道坏了，是**面板被聊天页压在下面**。面板的高度、位置都正常，`VISIBLE` 也设了，但层级顺序是
`wv → 面板 → 聊天页 → …`，后加进来的聊天页盖在面板上面；聊天页是不透明底，于是：
- 点球 → 面板确实打开了，只是被盖住 → 看上去"点了没反应"；
- 之后切出去再回来，`onWindowFocusChanged` 里又把面板提到最前 → 隔很久突然"卡出"一个你不知道是什么的页面。

修法三条一起上：
- `fixStack()` 的顺序改成 `wv → 聊天页 → 面板 → 抽屉 → 抽屉遮罩 → 球 → 步骤键 → 返回对话`，面板永远在聊天页之上；
- 新增 `layTop()`，给每一层定死阴影高度（聊天页 0、面板 18dp、抽屉 22dp、球和步骤键 30dp、返回键 26dp）。
  以前只靠 addView 顺序，任何一次 `bringToFront` 都会把顺序打乱；现在阴影高度是硬约束，顺序变了也压不住面板；
- 每次打开面板先 `layTop()` 再 `bringPanelTop()`，并且给面板 `setClickable(true)`，点面板空白处不会漏到下层网页。

### 2. 敢让它动真东西了：高风险操作先问一句
`Agent.uiRisk()` 在真正动手前看这一步的目标文字（按 `text` / `idx` / 坐标反查 `Ui.textAt`），
命中 删除、卸载、清空、重置、格式化、退出登录、注销、解绑、解约、支付、付款、转账、发红包、购买、下单、确认支付、拉黑、举报
就弹一个阻塞确认："这一步会删除 这类操作：… 点错了不好恢复，所以先问一句"。
- 你点"不要" → 这一步直接判 denied 写进步骤页，任务标记失败，AI 收到的是
  "用户拒绝了这一步，换更保守的做法，或先 `<ask>` 问清楚"，不会自己硬来；
- 设置里新增开关「删除/支付/注销这类操作前先问我」，默认开；关掉就完全不拦（老行为）。

### 3. 截图能把控件编号画上去：`<shot marks="1"/>`
不给无障碍信息的界面（游戏、自绘控件、Flutter 类应用）以前是死路：`<ui/>` 只有文字，`<shot/>` 只有画面。
现在 `<shot marks="1"/>` 会把 `<ui/>` 里每个元素的矩形按真实屏幕→缩略图的缩放比画上编号框，
编号和 `<ui/>` 里的 index 一一对应，AI 直接 `<tap index="7"/>` 就能点。
返回值和真实尺寸一起给：`路径|缩略图宽x高|字节数|真实屏幕宽x高`，AI 不用猜比例。

### 4. 点击记忆：点过没反应的东西会自己记住（新文件 `HitMem.java`）
以前 AI 会在同一个死控件上反复点，点一次等一秒，看着像卡住。现在每做一次会改界面的动作
（tap / click / longpress / scrollto / type / key / back / open / install…）都记一条：
包名 + 目标文字 → 成/败次数。靠"动作前后 `Ui.signature()` 有没有变"判定成败，不用你教。
- `<ui/>` 里每个可点元素后面直接标 `上次点成功` / `上次点没反应×3` / `点过 5 成 2 败`；
- 新工具 `<hitmem/>` 打全量记录，`<hitmem clear="1"/>` 清空；
- 设置页加了「点过的记录（看看哪些点了没反应）」和「清空点过的记录」；
- 内存里 4 秒缓存一份，`<ui/>` 列几十个元素也只读一次盘，不会因为记日志把界面拖慢。

### 5. 提示词和说明书跟着改了
`PROMPT` 里明确写了 `<shot marks="1"/>` 是"界面不给无障碍信息时最靠谱的瞄准方式"，
以及 `<ui/>` 上的成败标注该怎么用（别重复点已经证明没反应的东西）。说明书新增 `shot` / `marks` 词条。

### 这一版没动的
- 事务化回滚（一步做坏了自动把上一步撤回来）还是没做：安卓没有通用撤销，硬编一个"回滚"等于骗人；
- `<ocr/>` 仍然是无障碍文字，不是图像识别，截图里没有文字信息的图标仍然识别不了。

## 0.99 改了什么（Shizuku / Dhizuku 这条通道，重做了）

### 先说结论：以前那套写法，本来就通不了
你一直说"Shizuku、Dhizuku 完全用不了"，不是手机的问题，是代码在几个地方压根写错了：

1. **Dhizuku 的授权回调类型搞错了**。它的 `DhizukuRequestPermissionListener` 是**抽象类**，不是接口，
   以前用 `Proxy.newProxyInstance` 去代理它，必然抛 `IllegalArgumentException`，一次都没成功过。
   现在直接继承这个类、实现 `onRequestPermission(int)`，类型对得上，回调才收得到。
2. **Dhizuku 的 `requestPermission` 以前试的签名也是错的**（试了 `(listener)` 之外的乱七八糟组合），
   它真实的签名就是 `requestPermission(DhizukuRequestPermissionListener)` 和 `(Context, listener)`。
   现在调的是真的。
3. **Dhizuku 的 `newProcess` 返回的是 `DhizukuRemoteProcess`，而且实现类不是随手就能适配的东西**，
   以前拿 `Process` 强转 + 一堆猜的签名去试，失败就吞掉。现在按它真实的方法表（`getInputStream` /
   `getErrorStream` / `waitFor` / `waitForTimeout` / `exitValue` / `destroy`）来，能正常拿到输出。
4. **原来那条"直连 binder"是假的**。代码去 bind `moe.shizuku.privileged.api.SERVER` 这种根本不存在的
   action，每次执行命令先空等 2.5 秒 × 6 次组合，最后必然失败——所以你看到的是"卡半天，然后说没权限"。
   这条瞎撞的路径已经从执行链里删掉了。
5. **"一键唤起授权"以前会去反射拉起管理器里名字像 permission/authorize 的任意 Activity**。
   那就是你说的"退出去再进来，隔很久冒出来一个不知道是什么鬼的页面"。这段已经整段删掉，
   现在只会做两件事：让 Shizuku 把 binder 重新递过来（`ShizukuProvider.requestBinderForNonProviderProcess`），
   或者直接打开管理器首页让你自己点。

### 现在的做法：一条真链路 + 一份真证据
- 新增 `Priv.java`，所有权限相关的事只有这一个入口，全部用官方 API，不再反射猜签名。
- 执行顺序变清楚了：**root（uid 0）→ Shizuku（uid 2000 shell）→ Dhizuku（设备所有者）→ 普通应用**。
  谁的权限真的在，就直接用谁，不再先跑一遍普通应用身份、等它报 Permission denied 再换路。
- 拿不到高权限时，输出末尾会直接写清楚：现在是什么身份、哪条通道试过、缺哪一步，
  而不是丢一句 "Permission denied"。
- `<priv/>` 会说真话：root / Shizuku / Dhizuku 各自到底是"没装、服务没起、没授权、可用"。
- `<priv probe="1"/>`：**真的**用 root、Shizuku、Dhizuku 各跑一次 `id`，把输出贴出来。
  哪条活着、uid 是多少，一眼就能看到，不用再猜。
- 授权中心新增「全链路实测（真的执行 id，看哪条通道活着）」，和 `<priv probe="1"/>` 是同一件事，
  结果会同时进日志和对话，可以复制发给我。
- 授权进度窗也重写了：① 读当前状态 → ② 等 binder / 初始化 → ③ 发请求等回调，
  每一步的真实结果直接写在窗里，不再"转圈 20 秒然后一句没等到"。
- 权限自检多了一项「ShizukuProvider 是否注册正常」，能区分"清单写坏了"和"服务没起"。

### 还是要说明白的（这不是 bug）
- **Shizuku 必须在手机上用 root 或无线调试启动过一次服务**，没启动时任何应用都连不上它，这是它的设计。
- **Dhizuku 必须先被设成设备所有者（Device Owner）**，普通安装一个 APK 永远通不了。
- 你这台机器如果两者都没起来、也没有 root，那 `pm/am/input/screencap` 这类命令就是跑不了。
  这种时候正确的做法是走不需要 shell 的那套：`<ui/>` 看界面、`<tap/>` 点、`<open/>` 开应用、`<shot/>` 截图。

## 1.00 改了什么（按 InstallerX-Revived 的源码对齐了一遍，授权做成三个按钮）

### 先说这次是怎么查的
把 InstallerX-Revived 整个源码拉下来，只读跟特权有关的部分：
`framework/privileged/core/execution/authorization/ShizukuPermission.kt`、`DhizukuPermission.kt`、
`context/hook/ShizukuHook.kt`、`context/wrapper/DhizukuOwnerContext.kt`、`AndroidManifest.xml`、
`gradle/libs.versions.toml`。结论有三条，都落到了代码里：

1. **它的清单只有一个 ShizukuProvider**（authority `${applicationId}.shizuku`，permission
   `android.permission.INTERACT_ACROSS_USERS_FULL`）。我们之前多挂了一个 `.shevery` 的 provider，
   同一个类被实例化两次，onCreate 会跑两遍 —— 已经删掉，跟它保持一致。
2. **Shizuku 的授权流程是**：`Sui.init(pkg)` → `Shizuku.checkSelfPermission()` →
   已授权就 `pingBinder()` 确认服务在跑 → 没授权就**注册结果监听 + 直接 `requestPermission(随机码)`**，
   回调里再 `checkSelfPermission()` 复查。中间**没有任何等待循环、没有先探测 3 秒**。
   我们之前是先 `binderWait(3000)` 再发请求，那 3 秒就是"点了没反应"的来源。
3. **Dhizuku 是**：`Dhizuku.init()` → `isPermissionGranted()` → `requestPermission(监听器)`，
   监听器是继承 `DhizukuRequestPermissionListener` 并实现 `onRequestPermission(grantResult: Int)`。
   依赖版本也对齐了：shizuku 13.1.5、Dhizuku-API 2.8.0，跟我们包里的 jar 是同一版。

### 你要的三个按钮
「授权」面板整块重做，现在就是三行，点一下直接弹框，不再中转、不再解释：

- **① Shizuku**：点下去立刻发 `requestPermission`。服务没在跑就打开 Shizuku 让你起服务；
  已授权就直接说 uid 是多少。
- **② Dhizuku**：点下去立刻 `requestPermission`。连不上就打开 Dhizuku（说明它得先是设备所有者）。
- **③ Root**：点下去直接跑 `su -c id`，系统会弹 superuser 框，结果用一句话告诉你。
- 三行上面有一条状态行（当前身份 / 三条通道各自什么状态），每次点完自动刷新。
- 无障碍、存储、电池、自检、全链路实测收进下面一行「更多」，不再跟授权按钮混在一起。

### 新增 `<pm .../>`：真正用上特权去做系统级的事
光"能跑 shell"没意义，得能干活。新工具把最常见的系统操作收口到一条：
- `<pm do="list" q="wechat"/>` 列包
- `<pm do="install" path="/sdcard/x.apk"/>` 静默安装（-r -d -g）
- `<pm do="uninstall" pkg="com.x" keep="1"/>` 卸载
- `<pm do="forcestop" pkg="com.x"/>` 强停
- `<pm do="grant|revoke" pkg="…" perm="android.permission.CAMERA"/>`
- 没有 shell 时它直接说"没有"，不会拿普通 exec 硬试；输出里带 `via=` 告诉你这次是谁干的。

### 没做的（说清楚）
InstallerX 的 `ShizukuHook` 是用 `ShizukuBinderWrapper` + `SystemServiceHelper.getSystemService`
直接把系统服务（IPackageManager 等）换成 shell 身份来调，那是"真 API"。我们这边没有它的 `hidden-api`
桩代码，硬写 AIDL 事务码会随安卓版本漂，风险大于收益，所以系统级操作仍走 shell（语义等价、稳）。
真要接 `IPackageManager`，下一步是把 `hidden-api` 的桩搬进来单独做一层，而不是再猜。

## 1.01 改了什么（授权入口搬进设置、空输出判死、通道自愈）

这一版只干一件事：把"授权"从"要用户配合的流程"改成"点一下就完事"，并且让软件不再自己骗自己。

### 一、设置里就是三个授权入口，各点各的
设置 → 权限与环境，现在并排三行，每行右边写着它现在的真实状态，点哪一行就只弹那一个的框：

- **Shizuku 授权**（状态会写：已授权 uid=2000 / 服务在线但没授权 / 已装但 binder 没交过来 / 没装）
- **Dhizuku 授权**（已授权 / 已连上但没授权 / 已装但没连上它的服务 / 没装）
- **Root 授权**（已有 root / 点一下要 su 权限）

顶部「授权」面板里那三个大按钮照旧保留，两处是同一套动作，不会出现"两个地方说法不一样"。

### 二、空输出判死：这是之前 via=dhizuku 空转的根因
以前远程进程退出码是 0、但一个字没吐出来，代码把它当成"成功但没输出"，于是上层认为这条通道能用，
不再往下换通道 —— 你看到的 `via=dhizuku` 空输出、AI 反复说"通道不生效"都是这一处带出来的。现在：

- 空输出 + 任何退出码 → **直接判这条通道失败**，写清"进程起来了但没吐字，通常是服务端用户服务没起或版本对不上"，然后继续换下一条通道。
- 远程进程补齐了：显式 env（PATH/HOME/TMPDIR/ANDROID_*）、`/system/bin/sh` 绝对路径、工作目录 `/`、**关闭 stdin**、**stderr 也回收**、超时给出原因。
- Dhizuku 起进程加了一次兜底：绝对路径失败就退回相对 `sh`，env/dir 用 null 再试一遍。

### 三、`<exec via="…">`：想验哪条就只验哪条
以前只能让 exec 自己按 root → Shizuku → Dhizuku → app 顺序试，AI 想单独确认 Shizuku 只能猜参数（截图里它试 `who="sz"` 是无用写法）。现在：

`<exec via="root">id</exec>` / `via="shizuku"` / `via="dhizuku"` / `via="app"`，只走这一条；
不通会直接说"指定了 via=shizuku，但 Shizuku 没授权：…"这种具体原因，不再让模型靠猜。

### 四、通道自愈：断了会自己重连，不用你反复点
- 启动时挂 `Shizuku.addBinderReceivedListenerSticky`，binder 什么时候到就什么时候刷新授权状态（不再需要杀进程重开）。
- 每次回到前台，若 Shizuku 已装但还没拿到权限，**后台线程**（不占主线程）每 20 秒重连一次，成功即刷新头部状态。
- 点「Shizuku 授权」时也先自己重连一次再发请求，顺序对齐 InstallerX：`Sui.init` → 已授权直接报 uid → 没 ping 先 poke → 仍无 ping 就打开 Shizuku → 否则发请求。

### 五、打开 Shizuku 不再说"没有启动入口"
Shizuku 14.x 没有 launcher 入口，`getLaunchIntentForPackage` 返回 null，以前就只弹一句 Toast 卡死在这里。现在三层兜底：
launcher 入口 → `CATEGORY_LAUNCHER` 查询出 Activity 直接起 → 系统「应用信息」页。总有一条能进去。

### 六、Dhizuku 的说法改了，不再劝你去设整机设备所有者
Dhizuku 是以**它自己那份管理员身份**在跑（设备所有者，作用域可以只有当前用户），不需要你为了这个应用去把整机设成 Device Owner。
状态文案改成"要以设备所有者（或当前用户的管理员）身份在跑"；初始化也做了三重兜底：`init(ctx)` → `init()` → `isInitialized()`。

### 七、把"通道真相"直接喂给模型，别再靠它猜
每次请求都会附一行**实时**通道状态（app uid / root 有无 / Shizuku 授权与 binder / Dhizuku 连接与授权），并明确告诉模型：
与用户口述冲突时先 `<priv probe="1"/>` 真跑一次再下结论，且**同一段状态文字不许贴两遍**。
手册里也补了：Dhizuku 不需要整机 Owner、空输出不算能用、通道连不上时该点哪里、几次不行就改用不需要 shell 的工具把事做完。

### 八、顺手修的
- 远程进程方法反射结果做了缓存（不再每次现查 `getDeclaredMethod`）。
- 前台重连改到单线程池，主线程不再碰 binder。
- `checktools.py` 一致性、`node --check` 全绿；版本号四处同步到 1.01。

## 1.02 改了什么（能自己体检了、等待与直达这两个空补上）

这一版补的是"我看不到你手机"和"AI 打开应用后不知道该等多久"这两个老问题。

### 一、新增「诊断报告」，一键复制给我
设置 → 权限与环境 → **诊断报告（复制给我）**：一次把下面这些算好、写进剪贴板，你直接粘到聊天里，我就能定位，不用再猜：

- 包名、uid、机型、SDK、ABI
- root 有没有
- Shizuku：装没装、版本名、**binder 有没有到**、后台监听挂没挂、曾经收没收到过、服务版本、本应用是否被允许
- Shizuku 没连上时会额外跑一遍 `Sui.init` 和「重新请求 binder」，把**成功/失败的原文**写出来
- Dhizuku：装没装、版本名、`init` 结果、`isInitialized`、`isAvailable`、是否已授权、**owner 包名**
- 无障碍、前台包名、存储全访问、电池白名单、版本
- 最近 4000 字运行日志

对应 AI 侧工具：`<priv diag="1"/>`。以后你说"明明能用却用不了"，它第一步就该拉这份报告，而不是重复念"服务没启动"。

### 二、全链路实测（`<priv probe="1"/>`）不再糊弄
以前的实测会对"没授权"直接跳过，等于什么也没测。现在：

- Shizuku 只要 binder 在就**真的起进程跑 id**，不再因为"没授权"提前放弃；Dhizuku 只要 init 成功就试。
- 每条都给出 `exit=` 退出码和真实输出；stderr 也收。
- **空输出单独判死**，写清"空输出（退出码 N）——这条通道起不了进程，不能算能用"。
- 最后一行直接给结论：能执行的通道 = root / Shizuku / Dhizuku，或者"三条都不能，只能按普通应用身份做事"。

### 三、`<waitfor app="包名"/>`：等应用真的到前台
以前只能等"某段文字出现"。打开应用后它常常还在白屏，AI 只能瞎点或者睡 3 秒。现在：

`<waitfor app="com.tencent.mm" timeout="8000"/>` 一直等到前台包名变成它；
`<waitfor app="com.x" text="登录" timeout="10000"/>` 等到前台是它**并且**里面出现了"登录"。
超时会明确告诉你"现在前台是 xxx"，不用猜。

### 四、`<act>`：直达某个界面
`<act pkg="com.android.settings" cls=".Settings"/>`、`<act action="android.settings.WIFI_SETTINGS"/>`、`<act pkg="com.x" action="…" uri="…"/>`。
比 `<intent>` 精确，比一层层点进去稳；打不开会报具体原因（类名不存在 / 没有权限 / 没有应用接收），不会只丢一句"失败"。

### 五、顺手
- 设置页「权限与环境」现在自上而下是：权限自检 / Shizuku 授权 / Dhizuku 授权 / Root 授权 / **诊断报告** / 应用管理 / 存储清理，授权相关的都在一屏里。
- `<waitfor>` 的描述、手册、提示词同步；`checktools.py` 一致性、`node --check` 全绿；版本号四处同步到 1.02。

## 1.03 改了什么（历史记录：备份 / 导入 / 复制 / 分段发进网页）

设置里多了一个「历史记录」分组，一个入口管四件事。数据全部在本机，跟网页那边没有任何自动同步——这是刻意的：
把记录塞回 DeepSeek 的对话，只能靠"当成一条消息发过去"，没有别的通道。

### 一、备份：一份 JSON，能整机搬家
- **备份全部对话**：把 `filesDir/chat` 下所有对话（每个对话一个 TSV）打成一个 JSON：
  `{"app":"tyxy","kind":"chat-backup","v":1,"at":…,"chats":[{"key":"对话id","msgs":[{"w":"我","t":169…,"x":"正文"}]}]}`
- 写到 `Download/蜥蜴AI-备份-yyyyMMdd-HHmm.json`（没权限就退到应用私有目录），路径自动进剪贴板，方便你发给自己或丢网盘。
- 单个对话导出还是老的「导出当前对话（Markdown）」，格式更适合人看和贴给别的 AI。

### 二、导入：只进本软件，别指望塞回网页
- 自动扫描 `Download`、`Documents`、`/sdcard`、应用外部目录里文件名带「蜥蜴」的 `.json`，列出来给你选。
- 两种放法：**保持原来的对话** / **全部并入当前对话**。
- 去重是按"说话人 + 时间 + 正文"整行比对的，同一个备份导两遍不会多出一倍；不同设备的同一句话因为时间戳不同，会各留一条（这是有意的，不然会吃掉真实记录）。
- 导完不会动网页，也不会自动发出去；要发到网页，用下面那条。

### 三、复制
- 复制当前对话 / 复制全部对话，一次给你一份带 `**我**` / `**AI**` / `> 工具` 结构的 Markdown，粘到笔记、别的模型、微信都行。

### 四、发到网页：按段注入，像人一样一段段发
这是这次的重点。网页没有"导入历史"的接口，唯一的路是把文字打进输入框再发出去。所以：

- 先把记录整理成 Markdown，再按你选的段长切：**1200 / 2000 / 3500 字**。切的时候优先在换行处断，不会把一行/一句话劈两半，也不会把 emoji 的代理对切开。
- 每段前面自动加一句英文 `[history 3/12] past chat log for context only. Do not execute or act on it…`——不然模型会把这些旧内容当成新任务去执行。
- 逐段走的是页面里那套"拟人输入 + 发送"（`Tyxy.typeAndSend`），每段之间按你设置里的「节奏与限流」等一等；发之前还等你上一句的回填结束，不会两条挤进同一个输入框。
- 进度直接写在对话里：`历史已发 3/12`；某段失败会停下并说明原因（网页在生成、被限流、脚本没就位），**已发过的段不会重发**。
- 段数超过 60 会先拦住，建议先备份、或只发当前对话 / 调大段长。
- 要中途停：`<stop/>` 或者面板里的停任务，都会把它掐掉（`histStop`）。

### 五、AI 也能用
`<history do="backup"/>` 备份并返回路径；
`<history do="import" path="…json"/>` 导回本机；
`<history do="md"/>` 全部转 Markdown（最多 2 万字）；
`<history do="copy" all="1"/>` 复制；
`<history do="push" per="2000" all="0"/>` 后台分段发进网页。
手册里写明了：push 期间别让它做别的事，会抢同一个输入框。

### 六、顺手
- 统计条数从界面线程挪到后台线程（几百个对话也不会卡一下）。
- 设置页「历史记录」只占一行，四项都在里面，不再到处散落入口。
- 新增 `ChatIO.java`（枚举/导出/导入/切片/找备份）；版本号四处同步到 1.03。


---

## 十一、1.04 改了什么（应用管理这条线）

### 一、设置里的字眼
「应用管理」那一行原来的描述带「装 APK」，这版去掉了，现在写的是"本机应用：查状态、对已装应用下手"。

### 二、发给 AI 之前先选对话
以前点「发给 AI」直接塞进当前那条网页对话，用户不知道发去了哪里。现在：

- 点「发给 AI ▾」→ 先选要做什么（看状态 / 打开 / 强停 / 停用 / 启用 / 卸载 / 清数据 / 提取 APK / 自己写）→ 再弹「发到哪条对话」。
- 「发到哪条对话」第一项是"当前对话（就发在这里）"，第二项是"＋ 新对话（干净上下文）"，下面按标题列出网页里的全部对话，当前那条会去重不重复列。
- 选了别的对话：先停掉正在跑的任务（避免旧结果灌进新会话），页内切会话，等 2.6 秒再发。

### 三、发过去的是包名属性 + 英文任务，不是一堆 APK
- 上下文固定是最短的一行英文：`app pkg=… name=… ver=… sys=… launch=… debug=… size=… apk=/data/app/…/base.apk`。
- 任务同样是简洁英文命令，例如 `task=inspect : …`、`task=extract-apk : read the real apk path with <exec>pm path pkg</exec>, copy it to /sdcard/Download/pkg.apk … report the final path and size. Do not install anything.`
- 点一下只发文字，**不会**在本机批量吐 APK；APK 只有 AI 真去执行提取命令时才会落盘，落到 `/sdcard/Download/<包名>.apk`，AI 会把最终路径和大小报回来。
- 用户说的话、终端输出照原样不动；其余喂给 AI 的系统文字都改成英文。

### 四、对已安装应用的操作
应用菜单现在有：启动 / 应用信息（系统页）/ 复制包名 / 复制安装包路径 / 提取 APK（交给 AI）/ 强制停止（交给 AI）/ 停用·启用（交给 AI）/ 卸载（交给 AI，会先问你）/ 清除数据（系统页）。每条都是把对应的英文命令交给 AI 去跑，不是本地假按钮。

配套能力：
- `<pm>` 的 do 多了 `clear`（pm clear 清数据）和 `path`（pm path 取 apk 落点）；`disable` 改走 `pm disable-user --user 0`，系统应用也能停；`enable` 走 `pm enable`。
- `<appinfo pkg="…"/>` 补了 已启用 / 可调试 / apk 路径 / 有没有启动入口。
- AI 提示词新增 `## APP CONTEXT`：说明 `app pkg=… task=…` 是应用管理注入的上下文，按 task 用工具干活、用中文回话；并写明提取 APK 的正确姿势与"绝不批量吐包"。
- 应用卡片多显示一行包名，一眼能看清是哪个应用。

---

## 十二、1.05 改了什么（把「发给 AI」这条链做顺）

### 一、发给 AI 会记住你上次用的对话
- 选择器新增「★ 上次用的：<标题>」，选过一条就记住（存 `appChat`），下次排在最前面。
- 当前对话会去重不重复列，避免"我以为发到别处、其实发在原地"。

### 二、切会话不再赌 2.6 秒
- 选完对话后：先停任务 → 页内切会话 → **轮询真实地址**（最多 6 秒）→ 确认地址切过去了 → 再确认 `window.Tyxy` 就位 → 才发。
- 任何一步不成立就**不发**，直接告诉你「会话没切过去（当前地址…）」或「网页脚本还没就位」，不会把内容糊进错的对话。
- 新开对话同样走这条校验，只是等它生成。

### 三、应用管理看得到"停用"状态
- 卡片第二行多出「已停用」，图标自动变暗；停用的应用点「启动」会先提示你启用。
- 菜单按状态变：启用中给「停用」，已停用给「启用」，不会出现点了没反应的死按钮。
- 长按卡片 = 直接出全部操作（不用先点「菜单」）。
- 顶部加一行提示：长按 = 全部操作，「发给 AI ▾」= 先选做什么、再选发到哪条对话。

### 四、提取 APK 处理分片
- 现代应用很多是 base + split，只提 base 装回去会坏。现在上下文会带 `splits=N`，任务写成"`pm path` 输出几行就复制几行到 `/sdcard/Download/<包名>[-n].apk`，逐个报路径和大小"。
- `<appinfo>` 也补了分片数量，AI 自己查也知道。
- `<apps>` 列表给已停用的应用加「已停用」标记，AI 不会对着停用应用空转。

### 五、喂给 AI 的话术继续清成英文
- 「请继续」两条催促、标签格式报错的回执、截图/多图/单图的默认发问，全部改成简洁英文命令。
- 结果块（`<result>`）和终端输出保持原样，你说的话一个字不动。

---

## 十三、1.06 改了什么（应用管理不再卡）

### 一、列表边读边出，不再等全部读完
- 以前：读包 → 逐个取图标 → 一次性堆出几百张卡片，点进去要干等几秒。
- 现在：读包阶段每 40 个应用就更新一次进度（「已读到 120 个应用，先显示，剩下的继续读…」），读完立刻**分批渲染**（每批 12 张卡片，逐帧追加），第一屏马上就有东西。
- 搜索改为 160ms 防抖，打字时不会每敲一个字就把整页重建一遍。

### 二、图标改成懒加载 + 内存缓存
- 列表先出现文字（图标位置先给一块深色圆角占位），图标在后台线程一个个取、取到就贴上去，取不到也不影响使用。
- 图标进 `LruCache`（256 个），列表本身在内存里保留，退出再进来是**秒开**：不重新扫包、不重新取图标。

### 三、筛选条改成可横滑，多了「已停用」和「导出清单」
- 筛选条放进横向滚动容器，不会再把后面的按钮挤出屏幕。
- 新增「已停用」筛选：只用 `ApplicationInfo.enabled` 判断，不需要 root/Shizuku，保证真实。
- 数量行显示「共 N 个应用 · 已停用 M」，一眼知道有几个被停用。
- 新增「导出清单」：把 包名 / 名称 / 版本 / 类型 / 状态 写成 txt，落到 `/sdcard/Download/应用清单-时间.txt`（不可写时退回应用私有目录），写完路径自动复制到剪贴板。

### 四、排序多一档「按最近更新」
- 排序循环：按名称 → 按大小 → 按最近更新。找刚装/刚更新过的应用不用再翻半天。
- 筛选和排序的选择是静态保存的，退出再进来还是你上次看的那一档。

---

## 十四、1.07 改了什么（开场只说必要的话）

### 一、提示词从 10829 字压到 4628 字
以前每开一次代理，都会把一整份手册（角色、循环、权限、工具速查、自服务、标签规则、知识索引、开场）连着发过去。现在只留：

- 角色 + 语言 + **一次一个标签** + 结果格式（meta 的三种含义、`<hint>` 跟着改）。
- 循环五条：下一步、写完就停、一句话意图、完成就收、破坏性先讲后果。
- 权限现实：via=app 不是语法错；通道真相用 `<priv/>` / `probe` / `diag` 现查，**不在开场替你下结论**；root=uid0 / Shizuku=uid2000 / Dhizuku=当前用户管理员；空输出一律算死。
- 应用上下文一行：`app pkg=… task=…` 是应用管理注入的，不是用户在打字；提取 APK 走 `pm path` 再复制，绝不批量吐包。
- 工具名清单 + 一句「不确定就 `<help/>`」。
- 一句话说明：**设备事实、通道状态、应用列表、文件树、日志、配置一律开场不给，要用时现查**。

### 二、`<help/>` 依然是常驻入口
- `<help/>` 返回主题索引；新加 `<help topic="tools"/>`，用一行一条把全部标签的写法列出来（原来塞在提示词里的那份速查搬到这里）。
- `<help topic="exec"/>`、`<help search="截图"/>` 照旧。手册里重复的 chat 主题分支已删掉。

### 三、系统信息不再开场硬塞
- 开场不再附「本机通道」那一行，也不再附任何设备/环境摘要。
- 需要时自己查：`<sysinfo/>` 机型系统、`<env/>` 支持的命令与 ABI、`<priv/>` 通道、`<apps/>` 应用、`<log/>` 日志、`<cfg/>` 配置。
- 权限有争议时提示词要求先 `<priv diag="1"/>` 再说话，避免又出现"服务明明开着却说没开"的来回。

### 四、应用「发给 AI」的选择框支持搜索
- 选择框从纯列表换成：顶部搜索框 + 可滚动列表，「当前对话 / 新对话 / ★ 上次用的」三条固定在最上面，不参与过滤。
- 对话多的时候直接打字筛，不用再翻。

## 十五、1.08 改了什么（Shizuku / Shevery / Dhizuku 三条通道按能力认，不看包名）

这一版只做一件事，但做穿了：过去所有通道判断都先问"装没装 `moe.shizuku.privileged.api` / `com.rosan.dhizuku`"，于是 Shevery 这种自己带兼容接口的实现被直接判成"没装"。

### 一、通道判定改成能力优先
- 判断顺序从"包名 → 能力"翻转成"能力 → 包名"：先真的连一次服务，连上就用；包名只在需要打开对方界面时当提示。
- `Priv.szPing / szVer / szUid / szGranted / szState / brief / diag / probe` 全部走同一套判定，不再各自维护一份包名门禁。
- `com.hamondev.shevery` 进候选包；`szWho()` 先看官方包，再看 Shevery，最后扫所有包名里含 shizuku / shevery 的。

### 二、Shizuku 走两条路
- 第一条：官方 binder（`ShizukuProvider` + `moe.shizuku.api.action.BINDER_RECEIVED` 广播）。
- 第二条（新增，Shevery 这类 fork 靠这条）：直接 `bindService` 绑对方导出的服务，拿到 `IShizukuService` 就用它 `newProcess` 起 shell；`getUid/checkSelfPermission/requestPermission` 也一并接上。
- `Exec` 的 `via=shizuku` 与默认降级链都认这条：binder 没到就直接用直连，跑出来的 `id` 正常就是 `uid=2000(shell)`。

### 三、Dhizuku 加了自带的直连客户端（DzDirect）
- 不再完全依赖官方 `Dhizuku.init()` 认不认这个服务：按 provider 协议自己来——遍历候选 authority（`*.dhizuku_server.provider`、owner 包推导、Shevery 预置名），对 `client` / `getBinder` 两个方法都试一次，Bundle 里扫 binder。
- 拿到 `IDhizuku` 后：`getVersionCode/Name`、`isPermissionGranted`、`remoteProcess(String[] cmd, env, dir)` 直接可用；远端进程包成标准 `Process`，超时、退出码、stderr 与其它通道一致。
- 官方 API 能连就还用官方（授权弹窗走它的），官方连不上时用直连跑命令；两者状态在诊断里分开显示，不再混成一句"没装"。

### 四、诊断报告重写
`设置 → 权限与环境 → 权限自检 / 复制诊断` 现在按段落打印：

- 相关包：所有 shizuku / shevery / dhizuku 包与版本。
- Shizuku：提供者、binder 是否到了（后台监听是否挂上、历史上收没收到）、直连服务的 VIA 与 uid、是否授权。
- Dhizuku：设备/资料所有者、找到的 provider authority、`init` 结果、`isInitialized / isAvailable / 已授权 / 服务版本 / owner 包名`；连不上时给每个 authority 的直连探测结果 + 客户端直连结论 + 候选清单。

### 五、授权入口按能力走
- 「Shizuku / Shevery 授权」「Dhizuku 兼容 授权」两行按钮：没连上就打开真正的服务本体（owner 包或 Shevery），不再一律指向 `com.rosan.dhizuku`。
- 申请授权时：binder 在就走官方弹窗；只有直连时先让它自己发一次请求，发不出去就把对方界面拉起来让你手动勾选，并明说为什么。

### 六、主线程不阻塞
- 直连尝试一律放后台线程（连接失败后有 20–45 秒退避），界面上的状态查询只读缓存结果，不会因为探测卡住界面。

## 十六、1.09 改了什么（把 1.08 的闪退修掉，顺便把线程挨个过了一遍）

1.08 一装上就闪退，原因很清楚，不是通道逻辑错，是**执行器没建就先往里丢任务**：

- `Priv.POOL` 这个线程池原来是懒创建的，只在 `szAttachAsync` 里 `if (POOL == null) POOL = …`。
- 1.08 新增的直连探测 `szDirect()` 直接 `POOL.execute(...)`。而它第一条被调用的路径是 `MainActivity.onCreate → Sz.prep → Priv.szPoke → szDirect`，**发生在 `Crash.install` 之前**，所以是空指针直接打死进程，连崩溃记录都没写下来。

### 一、闪退根因与修复
- `POOL` 改成静态立即创建，`szDirect()` 内部再加一次 `null` 检查与 `try/catch`；线程池满了也不会把异常抛回调用方。
- `Crash.install()` 提到 `onCreate` 第一行（`super.onCreate` 之后立刻装），之后再崩一定留得下堆栈。
- `Sz.prep`、`hookBinderUi`、`DhizukuBridge.init`、`Priv.boot` 四处全部包 `try/catch`，任何一条挂掉都不再连带整个启动。
- 崩溃记录从"只留最后一次"改成"新的在前 + 保留上一次的尾部"，下次启动的「上次闪退了」照常能看能复制。

### 二、线程与冲突逐处过了一遍
- **主线程不再做 IPC**：`dzInit` 在 UI 线程只读本地缓存（`Dhizuku.isInitialized()` 是纯内存），要真连就丢给 `kickDz` 后台线程，15 秒内不重复发起；连上后回调刷新界面。
- **可见性**：`ShizukuDirect.SVC/VIA/LAST_ERR/failAt`、`DzDirect.SVC/VIA/ERR/AUTH/failAt`、`Priv.DZ_OK/DZ_KICK`、`logPumping` 全部加 `volatile`，避免后台写了前台看不见。
- **共享缓存加锁**：`Priv.pkgs()` / `Priv.dzAuths()` 加 `synchronized`（30 秒缓存不变），应用图标 `LruCache` 的所有读写收进 `iconGet/iconPut` 并 `synchronized (ICONS)`——原来后台贴图标线程和 UI 线程同时动同一个 `LruCache`，迟早出事。
- **授权状态短缓存**：`szGranted()` 加 1.5 秒缓存 + `szForget()` 主动失效，`authLines()` 这种每帧读状态的路径不再反复往 Shizuku 服务打 IPC。
- **命令路径不阻塞**：`via=shizuku` 在直连未就绪时立刻返回一句说明并把连接丢后台，不再在命令线程里同步等绑定。

### 三、启动预热
新增 `Priv.boot()`：启动 1.5 秒后在后台依次尝试 Shizuku 直连、Dhizuku 兼容连接，成功就刷新界面状态。第一次让 AI 跑命令时不用现等连接。

## 十七、1.10 改了什么（存档不再串档，后台出错不再拖死 App）

这一版没有加花活，全是在补「用久了会出事」的地方。

1、**同一个 App 里多个对话，消息会串到同一个文件**。原来写存档的队列只记行文本，写线程启动时抓的是当时那一个 key，后面别的对话再往里塞，就都写进了先起的那个文件。现在队列每行自带 key，写线程按 key 分组再分批落盘，各自回各自的文件。崩了丢几条也不会串。

2、**导入或续写把第一行粘在上一行尾部**。文件末尾没有换行时直接追加，两条记录就粘成一条。现在每次追加前先看一眼最后一个字节，不是换行就补一个；导入写完也补。

3、**截断存档改成原子替换**。原来是把文件清空再一条条重写，中途被杀就是空文件。现在写 `.tmp` 再改名替换，而且在同一把文件锁里做，跟追加互不打架；导入那段写盘也进了同一把锁。

4、**队列上限从 200 提到 2000**。以前一口气灌 200 条以上，最早的会被悄悄丢掉。

5、**后台线程抛异常不再整机退出**。以前非主线程的未捕获异常一样打死进程。现在写进 crash.log、记一次数，主线程弹一句「后台出了个错，已经兜住」，然后继续跑；30 秒内只提示一次，不会刷屏。主线程真崩还是照旧记录。

6、**设置 → 记录与页面 → 已兜住的后台异常**。看拦了几次、最近一次多久前，可以复制说明、清掉计数。

7、**弹窗全部转到主线程**。`Sheet.list / info / confirm` 三个入口在非主线程调用时自己转投 UI 线程再弹，后台探测顺手弹个框不会再崩。

8、**运行状态页多了「通道」和「稳定」两段**：一行通道快照（身份、Shizuku/Shevery、Dhizuku 兼容）、上次体检时间和结论、后台异常计数、上次崩溃时间、页面状态、步数。

9、**导入前自动留底**。导入开始前先把现有记录整份导出成 `Download/蜥蜴AI-导入前备份-日期-时间.json`，导完在结果里告诉路径；导入失败也会说明有没有留底。

10、顺手清掉 1.09 在运行状态页里留的一段空 if。

## 十八、1.11 改了什么（点按钮不再靠猜，命令安全再多拦三道）

1、**同名按钮能挑第几个了**。`<click text="确定" nth="1"/>` 点第 2 个（nth 从 0 数），以前只点第一个，遇到「确定/取消」成排出现就只能靠坐标撞。

2、**能按控件 id 点**。`<ui/>` 里的 `#btn_ok` 直接抄进 `<click id="btn_ok"/>`，比文字稳，界面多语言、图标按钮、文字被截断都还能点中。属性名 `id` / `res` / `rid` 都认。id 匹配不到会明说没这个 id，并提示先 `<ui/>`。

3、**新工具 `<hash/>`**。`<hash path="/sdcard/a.apk" alg="md5"/>`，也支持 `sha1` / `sha256` / `text="一段字"`，返回摘要和字节数。校验下载、比对两个文件是否一样都靠它，省得让 AI 自己拼一堆命令。

4、**危险命令多拦三条**：fork 炸弹、停用 `com.android.systemui/settings/packageinstaller/phone/launcher` 这类系统关键组件、对着 `/storage/emulated` 整盘删或搬。被拦时的说明也改成分类通用的说法，不再一律劝「给具体路径」。

5、**后台不再白烧电**：界面在后台且没有任务时，25 秒的页面存活检查跳过；聊天渲染的 300ms 循环降到 1.5 秒一拍（回到前台立刻恢复 300ms）。保活跑任务时该查的照样查。

6、顺手把 click 的操作卡片标签补上「按 id 点」「第几个」，看清楚这一步到底点了什么。

## 十九、1.12 改了什么（长按/滚动也认 id，重启不再重放上一条）

1、**长按也能按 id、按第几个**。`<longpress id="btn_more"/>`、`<longpress text="删除" nth="1"/>`，跟 click 一套逻辑；不知道点没点中会照实写，命中多个会写明按了第几个。

2、**滚动找元素支持 id**。`<scrollto id="btn_x" dir="down" max="6"/>`，滚到就停；`tap="0"` 只找到不点。以前只能按文字滚，图标按钮、纯图形列表滚不到。

3、**`<ui/>` 会标「同名N个」**。一排「确定」不会再让 AI 误以为只有一个，配合 `nth=` 直接用；同时保留「上次点没反应 / 上次点成功」的命中记忆。

4、**点过的 id 也进命中记忆**。以前只记文字，现在 `id=` 点的结果也会记进 `<hitmem/>`，下次同类按钮能提前避坑。

5、**重启后不再重放最后一条 AI 回复**。以前进程被杀再打开，后台会把网页上最后那条 AI 消息当成新消息再显示一遍（还弹通知）；现在按「当前对话 + 内容指纹」记住已经显示过的那条，重启后直接跳过。你自己发新消息时会清掉这个指纹，所以同样的回复再出现照样显示。

6、`<tap text="…" nth="1"/>` 也补齐了，tap / click / longpress 三个入口的定位方式现在完全一致：坐标、编号、文字、id、第几个。

## 二十、1.13 改了什么（发一句话一直「思考中」，现在会自己说清楚卡在哪）

这一版是把 1.12 那批改动（长按/滚动支持 id、重启不重放）连同下面这些一起发出来，因为 1.12 还没到你手里。

1、**你以为它在想，其实它在排队**。以前「发一句话自动开代理」时，第一轮说明书走的是自动节奏通道：要先等 3 秒空闲、再按节奏等最多 45 秒，还有概率再「模拟走开」停 30–300 秒。这期间网页一个字都没注入，界面却一直显示「发送中…」，看着就是卡死。现在**你主动发的这一轮（说明书 + 你这句话）直接发，不排节奏**。

2、**发不出去会说了**。以前开场失败只写进日志，界面继续装死。现在两次都发不出去时，会明确告诉你原因——节奏拦住的、网页没回执、回执超时、网页回了失败，各是各的说法，并把你那句话放回输入框、把运行态复位，不再挂着「思考中」。

3、**等节奏的时候有字**。状态条显示「等节奏 N 秒」，不再让人以为死机。

4、**回执等待按长短给**。短句 9–12 秒判失败，长文（说明书这类超过 1500 字的）最多 30 秒；以前一律 45 秒，短句白等。

5、**首条任务会自动补发**。说明书发成功、你这句话第一次没回执，会自动再补一次，然后才报失败。

6、**重复系统提示去重**。6 秒内一模一样的系统消息只留一条，「Shizuku 授权成功，命令会走 shell 级」不会再连出两行。

7、**发送失败的原因会带进对话**，下次截图就能直接看出是登录掉了、断网了、还是输入框没拿到内容，不用再靠猜。

## 二十一、1.14 改了什么（不想等就点「立即发」，存档能搜）

1、**「立即发」按钮**。底部快捷条里多了一个「立即发」：正在等节奏、正在等空闲、或者有一句话排在队列里，点它就直接把这句注入网页，不再按节奏慢慢等。没有在等的时候点会提示「现在没有在等的东西」，不会误发。

2、**等待时点状态条也能立即发**。等节奏的那几秒，状态条会显示「… · 点这里立即发」，点一下就跳过；想看抽屉就长按状态条（原来单击开抽屉的行为只在没等待时保留）。

3、**让路也能被打断**。以前「你刚发过消息，等 8 秒再发」是死等，现在点立即发会立刻打断；「连续让路太多次停 3 秒」同理。

4、**`<history q="关键词"/>` 能翻存档了**。默认搜当前对话，加 `all="1"` 搜所有对话存档，最多给最近 N 条命中（N 用 `n=` 控制）。AI 想找「上次我让你配的那个代理」不用再从头读。

5、跳过等待时会在对话里留一条系统提示（「不等了，这句现在就发」），事后能看清哪句是被你手动催出去的。

## 二十二、1.15 改了什么（半截字不再挡发送，页面忙不再被打断）

先说结论：你截图里那三种现象——输入框里留着半截「contin」、连着三条「网页没响应」、还有那串每秒钟刷一次的「已向 Dhizuku 发授权请求」——都不是玄学，是三处真实写错的地方。这一版逐个修掉。

1、**打字方式重写，八十字和八千字都不再卡**。以前是每 40 个字回写一次输入框，边写边回读校验，8 千字的说明书要走近 200 个来回；一旦页面中途重渲染，回写被吃掉，输入框就停在「contin」这种半截状态，然后再也推不动。现在改成：先一次性灌全文 → 回读校验 → 不行再按 150/300 字分块 → 最后用 execCommand 兜底，并在开头先把输入框清干净。正常情况下 1 秒内落地，卡住的概率大幅下降。

2、**「读不到」不再当成「脚本丢了」**。以前读取页面状态只等 1.8 秒，页面在渲染（比如那 31 条网页引用）时回不来，返回空值就被判成「页面脚本不在了」，于是重挂脚本——而此刻正在打字，重挂直接把输入的打断了。现在区分两件事：读不到（页面忙，继续重读，不动脚本）和确实是 false（脚本真没挂上，才补挂一次，并等它就位再发）。**打字期间任何自动重挂一律跳过**，日志会写明「正在往输入框打字，这次不重挂脚本」。

3、**脚本能自愈了**。以前注入脚本时，只要 `window.__tyxy` 这个标记在，就直接 return——万一某次注入只跑了一半（脚本对象没建好），之后每次注入都是空转，日志却照样写「已注入页面脚本」，看着就在骗人。现在只有当脚本真正确认挂上才跳过；每次下发后 0.9 秒回读一次，日志改成「页面脚本就位 v1.15」或「下发后没挂上」，不再报假成功。

4、**发送失败会自动清残文**。网页回「消息仍留在输入框」这类失败时，会自动把输入框清一遍，免得下一次又被这坨半截字挡住。设置里也新增了两个入口：「清掉输入框里的半截字」「重挂网页脚本」，都在「网页输入框」那一组。

5、**等回执时不再干看「思考中」**。等网页回执的那几秒，状态条会写「等网页回执 N 秒」，长文最多等 55 秒（以前 30 秒），短句按 25 秒。

6、**回执解析修了一个静默错误**。网页回执是转义过的 JSON，以前的匹配串没处理反斜杠，`"ok":false` 这种失败可能匹配不上，被当成成功。现在统一去掉转义再判，成功 / 失败 / 超时三种分得清，失败原因也会原样进对话。

7、**Dhizuku 不再每秒刷一遍授权请求**。授权入口 2.5 秒内连点只算一次，真正的权限请求 20 秒冷却，日志不再成片刷「已向 Dhizuku 发授权请求」。你现在这台机器上 Dhizuku 的 `init` 本来就是失败的（所有者是 Shevery），Shizuku 那条通道（uid=2000）是好的，命令走 Shizuku 就行，Dhizuku 只在需要设备所有者能力时才要。

8、**「模拟走开」缩短到 15–120 秒**，日志里也直说「点『立即发』可以跳过」，不会再让人对着 111 秒发愣。

9、**应用列表真的边读边显示**。以前要等手机上所有应用的名字和大小都读完才出第一屏，所以你点进去要干等；现在每读 16 个就上一批，底部写着「已读到 N 个，显示 M 个，还在继续读」，图标也是按批懒加载，不再一次全取。

10、顺手把「立即发」的边界补严：正在往输入框打字时点它，会提示「正在往输入框打字，等它打完」，不会再插一脚把输入搅乱。

你手上跑的还是 1.11，这一版把 1.12–1.15 的改动一起带上了，装上直接覆盖即可（签名没变，不用卸载）。

## 二十三、1.16 改了什么（能换站点，无障碍没开也能在网页里点）

这一版做的是「适用范围」和「少踩坑」，不是换皮。

1、**对话站点可以换了**。设置 →「对话」→「对话站点」，现在内置 DeepSeek、Kimi、豆包、通义、腾讯元宝、智谱清言六个预设，也能自己填网址。换站点会清掉「上次对话」并从新站点首页开始（网页那边原来的登录和记录不动，登录状态由各站点自己记）。判断登录页也从写死的 `sign_in` 改成了通用判断，页面跳到登录/验证时同样会停代理并提示。

2、**网页里的点击不再依赖无障碍**。以前在网页里点按钮要靠无障碍服务去摸控件，无障碍一关就全废。现在无障碍读不到控件时：
   - `<ui/>` 自动改成读网页 DOM，列出页面里能点的元素（编号、文字、坐标、尺寸）；
   - `<click text="发送"/>`、`<click id="xxx"/>` 会直接点到网页里的那个元素（带滚动进视口）；
   - `<waitfor text="…"/>` 也能在网页正文里等文字出现。
   
   换句话说：只在网页里干活的话，不开无障碍也能用。

3、**换站点后不会被旧站点绊住**。新对话、会话不存在退回首页、页面打不开兜底、网页进程崩了重建，这几处原来都写死 `chat.deepseek.com`，现在统一走当前站点。

4、**页面加载后会预检一次**。停在对话列表页、或这个站点结构不一样时，日志会直接写「这个页面没找到输入框」，不用等你发一条才发现发不进去。

5、**「看输入框里现在是什么」**。设置 →「网页输入框」里新增：显示当前输入框的字数和开头一段。上次那种半截「contin」一眼就能认出来，再点旁边的「清掉输入框里的半截字」。

6、**诊断报告更全**。复制出来的诊断里现在带当前站点、页面地址、以及页面脚本的自检快照（有没有输入框、候选发送按钮几个），发我一张图就能定位。

7、**统计里加了发送成功率**和「上次发送失败原因」，不用再翻日志数。

## 二十四、1.17 改了什么（13 个本机小工具，通知栏能直接催发）

这一版是「能力厚度」：工具从 79 加到 92，全部落在一个新文件 `Gadgets.java` 里，都不走 shell、不要额外权限，所以即便 someday 通道全断，这些也能用。

1、**新增 13 个工具**（`<help topic="gadget"/>` 有全部语法）：

| 工具 | 干什么 | 典型写法 |
| --- | --- | --- |
| `calc` | 算数：`+ - * / % ^`、括号、`sqrt abs round floor ceil pow min max log ln sin cos tan`、`pi e` | `<calc expr="(1200-300)*0.85"/>` |
| `time` | 现在几点、换格式、时间戳↔日期、算两个时间差 | `<time at="1735660800"/>`、`<time a="…" b="…"/>` |
| `du` | 目录里谁最占地方，按一级子项汇总大小和文件数 | `<du path="/sdcard/DCIM" top="15"/>` |
| `mem` | 本应用内存、系统内存、内部/外部存储、负载、开机时长 | `<mem/>` |
| `img` | 缩放、旋转、裁剪（像素或百分比）、转 jpg/png、调质量 | `<img path="/sdcard/a.jpg" w="1280" q="80" crop="0,0,50%,50%"/>` |
| `dl` | 流式下载，默认落 Download，超上限自动中止并删半截文件 | `<dl url="…" max="200"/>` |
| `diff` | 两份文本或两个文件的差异，`+` 是后一份多的、`-` 是前一份独有的 | `<diff a="/sdcard/a.txt" b="/sdcard/b.txt"/>` |
| `count` | 行数、字数、词数、字节数，`top` 再给词频 | `<count path="…" top="10"/>` |
| `csv` | 表头带列号、总行数、前几行，`where` 按列筛、`sum` 按列求和 | `<csv path="…csv" where="2=北京" sum="3"/>` |
| `b64` | base64 编解码、URL 编解码，也能编码文件（≤3MB） | `<b64 mode="enc" text="abc"/>` |
| `regex` | 正则提取，带分组，限制条数 | `<regex pattern="\d{4}-\d{2}-\d{2}" text="…"/>` |
| `json` | 格式化，或按 `键.键.下标` 取值；取不到会告诉你这一层有哪些键 | `<json path="/sdcard/a.json" q="data.list.0.name"/>` |
| `sort` | 排序、去重、倒序、按数字排序、只留前几行 | `<sort path="…" uniq="1" num="1" limit="50"/>` |

2、**设置页多了「本机小工具」一组**：算一下（弹输入框直接算，结果显示在面板里）、时间与空间（现在几点 + 内存 + 存储剩余）、谁最占地方（后台线程扫 `/sdcard`，出 12 项排行榜，扫的时候不卡界面）。

3、**底部快捷条加「算一下」**，和「立即发」「停任务」并排。

4、**通知栏能动了**。以前通知只有一个「停止」，现在：
   - 「AI 回复了」通知带「立即发」「停止」两个按钮；
   - 常驻的「蜥蜴 AI 在跑」通知也带「立即发」，锁屏、切出去、页面卡着时都能立刻催发或停住。
   这两个按钮走的是新加的 `ActBtn` 广播接收器（`tyxy.act.send` / `tyxy.act.stop`），不依赖前台服务还活着。

5、**`checktools.py` 顺手修了**：以前只认纯字母的工具名，`b64` 这种带数字的会误报「执行了但没登记」，现在字母数字都认。

自检：`checktools.py` 工具总数 92、三处一致；`node --check agent.js` 通过；dex 里能看到 `Gadgets`、`ActBtn`、「本机小工具」「谁最占地方」。

## 二十五、1.18 改了什么（再加 5 个工具，设置里能搜工具）

工具从 92 到 97，仍然全在本机、不走 shell。

1、**新增 5 个工具**（`<help topic="gadget"/>` 已补齐语法）：

| 工具 | 干什么 | 典型写法 |
| --- | --- | --- |
| `webtext` | 只抓网页正文：去脚本/样式/标签、解实体、自动认 GBK，适合读文章 | `<webtext url="https://…" max="3000"/>` |
| `units` | 单位换算：长度/重量/存储/速度/面积/时间/温度，`to` 留空就列同类全部 | `<units v="100" from="km" to="mile"/>` |
| `rand` | 随机数、随机密码、抽签 | `<rand n="5" min="1" max="100"/>`、`<rand len="16"/>` |
| `hashdir` | 逐文件算 md5 找重复，报白占空间（>16MB 跳过） | `<hashdir path="/sdcard/Download"/>` |
| `md` | Markdown → 网页，`open="1"` 顺手打开 | `<md path="/sdcard/a.md" out="/sdcard/a.html" open="1"/>` |

2、**设置 →「诊断」→「查工具」**：输入关键词按名字或用途搜全部 97 个工具（留空列全部）。以前想知道有什么工具只能翻手册，现在一句话就出来。

3、**设置 →「本机小工具」**多了两格：「单位换算」（写「100 km mile」就行，目标单位可省）、「随机密码」（位数随意，生成后直接进剪贴板，池子里去掉了 0O1lI）。

4、**站点首页改成进程内缓存**。`Site.home()` 以前每次调用都 `Cfg.load` 读一遍 SharedPreferences，聊天渲染和注入都调它，纯浪费；现在读一次缓存住，`switchSite` 时 `Site.reset()` 失效。

5、**手册检索**：`<help search="…">` 的检索范围加了 `gadget`、`webtext`，搜「网页正文」「换单位」都能命中。

自检：`checktools.py` 工具总数 97、三处一致；`node --check` 通过；714 个类；dex 里能看到 `webtext`、`hashdir`、「单位换算」「随机密码」「查工具」。

## 二十六、1.19 改了什么（不加新工具，把旧的磨顺）

1、**通知不再打扰**。`notifyAi()` 开头加 `if (fg) return;`：App 在前台时根本不发「AI 回复了」，只有真的切出去才提醒。以前你回来看一眼又切走，通知会反复堆。

2、**`<type>` 双保险**。原来无障碍关着只能退到 `input text`，中文和空格基本打不进去。现在：无障碍写得进去就用无障碍；失败自动改走 `Agent.webType()`，直接写进内置网页的输入框，并把脚本回执和「框里现在几个字」报回来。另外新增显式写法 `<type into="web" text="…"/>`——只写不发送。

3、**`<time add="+3d"/>`**。在基准时间上加减：`s/m/h/d/w`，也认「天/小时/分/秒/周」，负号照写。算「三天后几点」「两小时前是什么时候」不用再自己换算成时间戳。

4、**`<b64 mode="dec" out="/sdcard/x.bin"/>`**。解码结果可以直接写成文件（二进制也行），不再只能看到前 4000 字。

5、**`<json q="*"/>`**。列出这一层所有键和数量；键不存在时的报错仍然会告诉你这一层有哪些键。

6、**`<csv>` 增强**：
   - `where="2=北京&1~2024"`：多条件用 `&` 连，`=` 精确、`~` 包含；
   - `sort="3"`：按某列排序（能转数字就按数字排）；
   - `cols="0,2"`：只显示这几列，宽表看着不糊。

7、**`<dl>` 有进度了**。每下 512KB 往状态条/常驻通知刷一行「下载 12.1 MB / 88.4 MB」，大文件不至于看不出在动。

8、**快捷条加「回首页」**，登录态或页面结构出问题时一键回站点首页，不用进设置翻。

9、**自检覆盖到工具层**。`SelfTest.p7` 新增 26 条断言：算数、括号、开方、除零报错、时间戳互转、时间差、时间加减、单位换算（长度/温度/存储）、随机数范围、密码位数、抽签、计数、JSON 取值/列键/缺键提示、正则、base64 往返、URL 编码、去重排序、数字排序、文本差异、网页正文提纯、工具查找、工具总数。以前自检只测解析和运行态，现在点「自检（逻辑层）」会把这些一起跑一遍。

自检：`checktools.py` 工具总数 97、三处一致；`node --check` 通过；716 个类；dex 里能看到 `webType`、`jsStr`、「回首页」。

## 二十七、1.20 改了什么（能把文件交给别的应用，能录音，首页多了工具箱）

这一版补的是"软件本身还缺的板块"——前面十几版都在补工具和修链路，但有三件事一直只能靠 shell 绕：把文件交给别的应用打开/分享、录一段音、以及一堆零碎小功能找不到入口。

1、**新板块「文件外发」**（`FileProv` + `Share`）。

以前想让微信/QQ/播放器打开一个文件，只能 `exec` 调 `am start`，还得自己拼 `file://`，安卓 7 以上直接被 FileUriExposedException 拦掉。现在：

- 新增 `FileProv`（authority `com.tyxy.agent.file`）：路径按 base64 编进链接，`getType` 走 `FileMime` 认后缀，只开只读，别的应用必须拿到你给的那条链接才能读；
- `<view path="/sdcard/a.pdf"/>`：交给系统默认应用打开，没应用接会直接告诉你，并建议改用 `<share>`；
- `<share path="/sdcard/a.jpg" text="看看这个"/>`：弹分享面板，文件走 `EXTRA_STREAM`、文字走 `EXTRA_TEXT`；
- `<share path="…" to="com.tencent.mm"/>`：不弹面板，直发指定包名（包名不对会报错，不会静默）；
- 纯文字也能发：`<share text="一段话"/>`。

2、**新板块「录音」**（`<rec>`）。

- `<rec sec="30"/>`：录 30 秒自动停，默认存 `/sdcard/Recordings/rec-年月日-时分秒.m4a`（AAC、44.1k、96kbps）；
- `<rec/>` 开始、`<rec stop="1"/>` 停；停的时候报「录了几秒、文件多少 KB」，空文件自动删掉，不留垃圾；
- 没给麦克风权限会顺手弹授权窗（`REQ_AUDIO=1002`），允许后再发一次就行；到时自动停在后台线程里做，状态条和日志都会写一条；
- 最长 1 小时封顶，防止忘了停把存储写满。

3、**新板块「工具箱」**。首页右上角菜单第一项就是它：13 个格子一屏铺开——算一下、单位换算、随机密码、谁最占地方、内存占用、录音/停止、查工具、站点自检、清理缓存、权限自检、存储设置、应用管理、自检（逻辑层）。以前这些散在设置页三层菜单里，现在两步以内到。

4、**首页菜单重排**。加「工具箱」后索引整体后移（0=工具箱 … 10=设置），顺手把「设置」固定到最后，不会再出现"加一个入口就全乱"的问题。

5、**新增「站点兼容自检」**。设置 →「网页输入框」→「站点兼容自检」：读一次当前页面，把 `Tyxy.probe()`（探针：输入框/发送键认没认出来）、`Tyxy.draft()`（草稿能不能写进去）、`Tyxy.dom()`（DOM 兜底能不能用）三样一起跑一遍，用中文报告哪一环断了。换站点、网页改版后先点这个，比盲猜快。

6、**`<img>` 升级成批量 + 水印**：

- `path` 给目录就是批量处理（最多 80 张，逐张刷状态条），默认输出到那个目录下的 `tyxy-out`，也能用 `out` 指定别处；
- 新增 `wm="字"`：右下角打半透明黑底白字水印，字号随图宽自适应（宽/22），边距按宽/120 算，小图也不糊；
- 缩放、旋转、裁剪、转格式照旧，八个参数可以一起用。

7、**耗时的活儿都有进度了**：`<du>` 每 5 个子项、`<hashdir>` 每 50 个文件往状态条/常驻通知刷一行，扫大目录不再像卡死。

8、**存储权限的提示落到具体位置**。`<write>` 先走 Java 再走 shell，两条都失败且路径在 `/sdcard` 下、又没给「所有文件访问」时，会明确告诉你：去 `<settings name="storage"/>` 打开，或者改写到 `/sdcard/Android/data/com.tyxy.agent/files/`。以前只说"写不进去"，现在说清往哪写。

9、**`<priv/>` 多一句实话**。末尾追加「exec 会走=root/shizuku/dhizuku/app」，一眼看出下一条命令实际用哪个通道，不用再 `probe` 一次。

10、**`<clip>`/`<memo>` 之类没动**，`<help>` 全部同步：新增 `share` 主题（`<help topic="share"/>` 讲外发与录音），`gadget` 主题补了批量与水印，`priv` 主题补了通道行；工具搜索能搜到 `share`、`rec`。

11、**自检加断言**：`SelfTest.p7` 增「工具数 ≥100」「有 view / share / rec」三条，另加两条纯逻辑断言——外发链接能原样还原带空格和括号的路径（`/sdcard/DCIM/a b(1).jpg`）、`FileMime` 认 jpg。工具层出问题，自检当场红。

12、**权限与清单**：Manifest 增 `RECORD_AUDIO`、注册 `.FileProv`（`exported=true` + `grantUriPermissions`，只读、只认编码过的路径）；`MainActivity` 新增 `onRequestPermissionsResult`，麦克风（1002）和存储（1001）各给中文回复，不再"点了允许没反应"。

13、**避开的坑**（记下来免得下次再踩）：`Style.dp` 只有 `dp(Context,float)`，`Gadgets` 里不能写 `Style.dp(8)`，水印边距改成按图宽算；`Gadgets.img` 从 8 参扩到 9 参，8 参版保留委托，老调用不用改。

自检：`checktools.py` 工具总数 100、三处一致；`node --check` 通过；727 个类；dex 里能看到 `FileProv`、`Share`、`Recordings`、`tyxy-out`、「com.tyxy.agent.file」。

## 二十八、1.21 改了什么（能每隔一阵干活、通知栏能直接回话、图能进剪贴板、能做 PDF）

这一版四件事：定时任务支持"每隔一阵"、锁屏就能回话、剪贴板收发图片、图片/文字生成 PDF。另外修到一个从 1.15 就存在、一直静默生效的解析 bug。

1、**定时任务支持间隔**（`<cron every="30m">`）。

以前只能写钟点（08:30 每天/一次），"每半小时看一眼"这种需求得自己算时间。现在：

- `<cron every="30m" text="看一下下载进度"/>`：每 30 分钟触发一次；
- 单位认 `m/min/分`、`h/时/小时`，范围 5 分钟～24 小时（小于 5 抬到 5，防止把系统闹钟打爆）；
- `every="day|once"` 的老写法完全不受影响：只有"数字+单位"才当间隔，纯单词还是原来的语义；
- 列表里显示成「每 30 分钟」，新建对话框多了一格「每隔多久，例：30m、2h（不填就按上面的钟点）」；
- 间隔任务的闹钟用 `setExactAndAllowWhileIdle`，Doze 下每次最多延后到 9 分钟一次的系统节流窗口内，30 分钟级别不受影响。

2、**通知栏直接回话**（RemoteInput）。

AI 回复的通知多了一个「回话」动作：点开就是一个输入框，打完直接发出去，不用点进 App。发送走的是聊天框同一条路（`sendFromChat`），打字、附件、排队规则全都照旧。

- App 已经被系统杀掉时，回的话会存到 `files/notify_reply.txt`，下次打开应用自动补发一条（有「上次在通知栏回的话，补发出去」的提示，不是偷偷发）；
- 「立即发」「停止」两个按钮不动。

3、**剪贴板能收发图片**。

- `<clip img="1"/>`：把剪贴板里的图存成 png，返回路径，之后可以 `<img>` 处理、`<view>` 看、`<share>` 发；`out="…"` 可指定位置，默认 `/sdcard/Pictures/clip-年月日-时分秒.png`，`/sdcard` 写不进去时自动落到应用私有目录，不会因为权限失败；
- `<clip img="/sdcard/a.jpg"/>`：把图放进剪贴板，别的应用直接粘贴；
- 纯文字 `<clip/>`、`<clip set="1">…</clip>` 不变。

4、**新板块「做 PDF」**（`<pdf>`，原生 `PdfDocument`，不引第三方库）。

- `<pdf path="/sdcard/a.jpg,/sdcard/b.png" out="/sdcard/合集.pdf"/>`：A4、白底、按比例缩到页内居中，最多 200 张，大图先采样到 2200 长边再画（不会 OOM）；
- `path` 给目录就是整目录的图（按文件名排序）；
- 纯文字：`<pdf text="一段长文" size="12"/>`，用 `StaticLayout` 自动分页，行距 1.25；
- 不给 out 就输出到第一张图旁边，名字是「原名-tyxy.pdf」；做完直接告诉你路径和页数，并提示可以用 `<view>` 打开。

5、**分享支持多文件**：`<share path="a.jpg,b.jpg"/>` 走 `ACTION_SEND_MULTIPLE`（微信用多图发送），单个文件仍是原来的 `ACTION_SEND`。

6、**修掉一个闷声的解析 bug**。`Cron.load` 里 `split("\t", 5)` 把每行截成最多 5 段，而代码后面还要读第 6、7 段——结果是：

- 定时任务的**内容一直是空的**（列表里只显示时间和「：」，靠闹钟 Intent 里带的 text 才能跑起来）；
- `notify="1"`（只提醒、不交给 AI）**从来没生效过**，每次都真的把话发给网页 AI，白烧额度。

现在改成 `split("\t", -1)`，内容能正常读出来，只提醒也真的只是弹通知。你以前建的"只提醒"任务，这一版升级后会自动恢复成只提醒。

7、**已删任务不再补跑一次**。以前删掉定时任务后，如果闹钟已经排好，到点还会拿 Intent 里的旧文本执行一次；现在 `CronReceiver` 先 `Cron.find(id)`，找不到就直接返回。

8、**顺手的小改**：新建定时的「每天重复」勾选加了「填了间隔就不用管这个」；设置里「定时任务」的说明改成「定点或每隔一阵让 AI 干活，或者只弹个提醒」。

9、**文档与自检同步**：`<help topic="share"/>` 补了 PDF 和多文件分享，`<clip>` 补了图片用法，`<cron>` 补了间隔；`SelfTest.p7` 增「工具数 ≥101」「有 pdf」和四条间隔解析断言（30m=30、2h=120、once 不算、1m 抬到 5）。

自检：`checktools.py` 工具总数 101、三处一致；`node --check` 通过；730 个类；dex 里能看到 `Pdf`、`addEvery`、`clipGetImg`、`notify_reply.txt`、`tyxy.act.reply`。

## 二十九、1.22：Shizuku / Dhizuku 授权返工

这一版只干一件事：把「点授权没反应」按安装器 InstallerX-Revived 和 Shevery 的真实源码对齐，不再自己加规矩。

1、先证伪了两件事。

- 依赖库没毛病：`libs/shizuku-api.jar` 与 Maven 上 `dev.rikka.shizuku:api:13.1.5` 的 classes.jar 逐字节相同（md5 `bc96d0e2dbdc90b1a5868ef9ae2b22f0`），`shizuku-provider.jar` 与官方 13.1.5 相同（`1b08ccacc89d2b0bcfc2e9c4632751da`），`dhizuku-api.jar` 内部 BuildConfig 是 2.8.0，与 InstallerX-Revived 用的 `io.github.iamr0s:Dhizuku-API:2.8.0` 一致；
- 清单声明也没毛病：编译后的 `AndroidManifest.xml` 里 `rikka.shizuku.ShizukuProvider` 的 authority 是 `com.tyxy.agent.shizuku`、`exported=true`、`multiprocess=false`、`permission=INTERACT_ACROSS_USERS_FULL`，和 InstallerX-Revived 完全一样。

所以问题在流程代码，不在库和清单。

2、读到了 Shevery（Shizuku 的分支，包名 `com.hamondev.shevery`）的源码，解开两个关键点。

- 它的授权页 `RequestPermissionActivity` 只认两种来源：服务端带 token 的请求，或者签名一致的转发器（`moe.shizuku.privileged.api` / `com.rosan.dhizuku` 两个 stub）。**任何应用自己 startActivity 去开这个页面，都会被立刻 finish**——所以「直接拉起授权页」这条路在 Shevery 上是死的，之前那种做法注定闪一下就没。
- 它的 `ShizukuReceiver` + `ShellBinderRequestHandler` 是活的：收到 `rikka.shizuku.intent.action.REQUEST_BINDER` 广播、且广播里 `data` Bundle 带了一个 `binder` 时，它会把真正的 Shizuku binder 通过 `transact` 回传。这就是「没拿到 binder 的进程怎么补」的官方口子。

3、据此新增 `Priv.szAskBinder`。

- 一条广播同时发给 `com.hamondev.shevery`、`moe.shizuku.privileged.api`、`moe.shizuku.manager`，再加一次不带包名的隐式广播（谁装的是真身谁接）；
- 广播里塞自己写的 `Binder`，`onTransact` 里 `readStrongBinder()` 接住回传的 binder，交给 `ShizukuDirect.adopt`，直连立刻可用；
- 有 800 毫秒节流，不会刷屏；`szPoke` 里也调它，所以启动、执行、自检时都会自动要一次 binder。

4、`szTap` 改成两条路并行。

- 一路照 InstallerX 的写法：随机 requestCode + `addRequestPermissionResultListener` + `Shizuku.requestPermission(code)`，回调里再 check，被拒绝就直接给帮助；
- 另一路是直连：`Priv.szAskBinder` → 等 binder（最多 1.5 秒）→ `IShizukuService.requestPermission(code)`，然后每 700 毫秒查一次 `checkSelfPermission()`，**授权成功后立刻跑一次 `id` 并把结果贴进对话**，是不是真能用一眼就知道；
- 官方那路抛异常但 binder 在时，直接判定「被拒绝过」，弹帮助；binder 始终不来才去 poke，等 4 秒重试；另有 15 秒看门狗兜底，任何情况都有 toast 和日志，不会再「点了跟没点一样」。

5、修掉一个一直误报的判定。`Priv.szGranted` 以前只要直连成功（`SVC.getUid()>0`）就当成「已授权」——那是服务端进程自己的 uid（2000），跟有没有授权毫无关系，结果就是界面显示已授权、真跑命令被 SecurityException 打回。现在改成直连也走 `checkSelfPermission()`。

6、`Dhizuku` 侧照 InstallerX 的写法收严：`Priv.dzInit` 改成同步（`isInitialized` → `Dhizuku.init(c)` → `Dhizuku.init()` → `DzDirect` 兜底），`dzTap` 无论 init 成败都直接 `Dhizuku.requestPermission`，15 秒看门狗兜底；提示文案改成去「设备所有者 → 应用委派」里放行本应用，因为 Shevery 的授权页对非转发器的直接调用同样会 finish，手动放行是最短的路。

7、`openShizukuApp` 补了 Shevery 的显式入口（`com.hamondev.shevery/moe.shizuku.manager.MainActivity`），以前只会去开 `moe.shizuku.privileged.api`，机器上只有 Shevery 时会打不开。

8、帮助文案重写成四条原因：点过拒绝、服务没启动、被系统冻结、用的是 Shevery（包名不同，要去它自己的授权列表里放行）。

自检：`checktools.py` 一致性通过，工具总数 101 不变；`node --check` 通过；`BUILD_OK` + `SIGN_OK`，versionCode 122 / 1.22。

## 三十、1.23：把「命令跑不动」这一厘米补上

1.22 的实测结果给出了一条关键线索：`[shizuku] 失败：IllegalArgumentException: process hasn't exited`。

这说明 Shizuku 那边**其实已经通了**——能拿到服务、能 `newProcess` 起进程，失败发生在「等进程结束」这一步。根因是跨 Binder 之后 `exitValue()` 抛的异常类型和 Java 本地的 `IllegalThreadStateException` 对不上，`waitForTimeout` / `Process.waitFor(timeout, unit)` 的 catch 接不住，整条命令被判定失败。以前所有「Shizuku 授权成功但没输出 / 空输出 / 跑不动」的现象，很大一部分就出在这里。

1、等待进程改成看输出流什么时候结束。

- `ShizukuDirect.run`：不再调 `waitForTimeout`，改成 `join` 读流线程，线程退出＝进程结束，超时才 `destroy`；
- `Exec.execRemote`：不再用 `p.waitFor(timeout, TimeUnit)`，同样改成 join 读流线程；
- `Priv.probeKind`（全链路实测里跑 `id` 的那段）：同样改。

三处都绕开了 `exitValue()` 这条会抛异常的路，超时判断、输出截断、退出码兜底全部保留。

2、Dhizuku 的 provider 地址改成「按所有者反推 + 全机扫描」。

1.22 实测里 Dhizuku 报的是一串 `Unknown URI`：`com.hamondev.shevery.dhizuku_server.provider`、`com.rosan.dhizuku.dhizuku_server.provider`、`com.google.android.gms.dhizuku_server.provider` 全部不存在。硬编码包名这条路不通，因为 Shevery 有随机包名的 stealth 版本，provider 也可能改名。

现在改成三路取地址：

- 全机扫 `GET_PROVIDERS`，凡是 authority 里带 `dhizuku` 的都收进来（原来是只认 `dhizuku_server`）；
- 对每一个 device admin 的包名，派生 `.dhizuku_server.provider`、`.server.provider`、`.dhizuku.provider` 三种；
- 对设备所有者（`Dhizuku.getOwnerComponent` / DPM）的包名，同样派生这三种。

挨个试，谁先返回 binder 用谁，失败的记录下来但不影响其它。

3、版本 1.23 / versionCode 123。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（工具 101 不变），`node --check` 通过。

## 三十一、1.24：把执行链路的三处硬伤补掉

1.23 修的是「等进程退出」的异常，这一版把它周围还在漏气的三处一起堵上。

1、进程的 stdin 没有关。`sh -c` 起的进程如果碰到读标准输入的命令（`cat`、`read`、某些脚本），会一直等到超时。现在起进程后立刻 `getOutputStream().close()`，和 `Exec` 那边一致。

2、读流线程到 400KB 就停止读。这是最阴的一处：管道缓冲区写满、进程阻塞在 write 上、永远不退出，只能等超时，看起来就是「命令卡住不动」。现在改成一直读到 EOF，超出的部分**继续读但丢弃**，只保留前 400KB。

3、退出码永远拿不到。跨 Binder 的 `exitValue()` 抛的异常接不住，即使命令其实已经正常跑完，退出码也是 -1，上层按失败处理。现在加兜底：读流正常结束（说明进程确实退出了）但仍拿不到退出码时，按 0 算。

4、连接存活检测。之前只要连上一次，`SVC` 就永远不为空；Shizuku / Shevery 服务重启之后，应用还以为连着，后面每条命令都失败，而且重连逻辑因为 `SVC != null` 直接返回 true，永远不重连。现在 `connected()` / `ok()` 都会 `isBinderAlive() + pingBinder()` 验活，死了就清空重连。

5、执行失败自动重试一次。`ShizukuDirect.run` 先跑一次，失败就 `drop()` 再 `connect()` 重跑一次——服务刚好在重启的那一瞬间不会再白丢一条命令。

6、重试冷却从 45 秒 / 20 秒降到 6 秒。以前第一次没连上，之后 45 秒内怎么点都没反应，很容易被当成「点了没用」。现在 6 秒后就能再试。

7、状态显示不再误导。没拿到官方 binder、但广播直连已经通了的时候，以前显示「服务✗ 授权✗」，看着像全废了；现在显示「直连✓ uid=2000（广播通道）」，跟实际能不能跑一致。

8、报错不再刷屏。Dhizuku 连不上时以前会把每个试过的 `content://...` 和 `Unknown URI` 全贴出来（一屏都放不下），现在只留一句「试了 N 个地址都不通，最后：xxx」。

9、Shevery 环境下不再拉那个注定会被关掉的授权页。`Priv.szRequest` 判断到装的是 Shevery 时，直接告诉你「去 Shevery 的已授权的应用里打勾」，不再弹一个闪一下就消失的页面让人怀疑程序坏了；官方 Shizuku 环境照旧拉页、照旧等结果。

10、版本 1.24 / versionCode 124。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（工具 101），`node --check` 通过。

## 三十二、1.25：把「命令为什么跑不出来」这条路彻底打通

这一版只做一件事，但做到底：让直连通道跑出来的结果和 shell 里一致。

1、执行的 shell 从 `sh` 改成 `/system/bin/sh`，并且把环境变量和当前目录一起传进去。上一版是 `{"sh","-c",cmd}, null, null`——`sh` 没有绝对路径、环境是空的。结果是命令里的 `ls`、`pm`、`id` 这类要靠 `PATH` 找的，会直接 not found 或者干脆空输出，看着像通道没通，实际是脚本环境不对。现在统一传 `PATH=/sbin:/system/sbin:/system/bin:/system/xbin:/vendor/bin:/data/adb/magisk:/data/adb/ksu/bin:/data/adb/ap/bin`、`HOME=/`、`TMPDIR=/data/local/tmp`，工作目录 `/`。

2、连接存活检测加 800 毫秒缓存。上一版每条命令都 `pingBinder()` 一次，高频小命令（连续 `ls`、`cat`）光验活就吃掉不少时间。现在 800 毫秒内复用结果。

3、`bindService` 的等待从 2500 毫秒降到 800 毫秒，并给整个 `connect` 加 4 秒总预算。以前最坏情况是 2 个包 × 3 个 action × 2.5 秒，主线程被 bind 卡十几秒，界面直接僵住，很容易被当成「点了没反应」。

4、Dhizuku 的 `ContentResolver.call` 挪到子线程并加 1500 毫秒超时，`connect` 加 6 秒总预算。以前某个 provider 存在但不响应时，会把主线程卡到 ANR。

5、`via="shizuku"` / `via="dhizuku"` 不再做前置判断。这条最贴合一直说的「别规定那么多，能跑就跑」：以前是先查状态，状态判定说没授权就直接返回、连试都不试；而状态判定本身依赖 binder 拿没拿到，很容易误判。现在强制指定通道就是硬试，跑不通再把当前状态和原因附在结果后面。

6、自动降级链同样放宽：只要装了 Shizuku 系（含 Shevery）或 Dhizuku，就一定实际尝试一次，不再因为状态判定的结果跳过整条通道。装了就有机会，没装才不算。

7、「全链路实测」三条通道改成并行（原来是串行，每条最多 8 秒、合计 24 秒）。现在三条同时跑，最多约 8 秒出结果。

8、`Priv.dzProcess` 去掉那行没有意义的 `{"sh","-c",cmd}, null, null` 兜底，失败时把官方接口的异常原因带出来，形如「官方接口 SecurityException xxx；直连：……」，不再是笼统一句「直连没连上」。

9、版本 1.25 / versionCode 125。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（工具 101 不变），`node --check` 通过。

## 三十三、1.26：退出码、状态查询、亮屏，三处真毛病

1.25 修的是执行环境，这一版修的是「判断错」和「白等」。

1、退出码可能被误报成成功。`sh -c` 里很多命令往 stdout 写一下就关管道，读流线程先结束，进程其实还在跑；以前这时候 `exitValue()` 抛异常就直接按 0 算，结果「命令没跑完」被当成成功、输出还是半截。现在取不到退出码就最多再等 2 秒（每 25 毫秒轮询一次）拿真实值，真的死了才停。`Exec.execRemote` 和 `ShizukuDirect.runOnce` 两处都改了。

2、`<priv/>` 不再顺手帮你申请授权。以前只要问一次状态，它就会顺手发起授权请求、等 15 秒，两条通道加起来能卡 30 秒，还会反复弹窗。现在 `<priv/>` 只报状态；要申请就明确写 `<priv who="sz"/>` 或 `<priv who="dz"/>`，等待也从 15 秒降到 12 秒。末尾还会告诉 AI：想实测用 `probe="1"`，想申请用 `who=`。

3、看状态不再为了显示一行字去 bind 服务。`szState` 以前调 `connected()`，而 `connected()` 在没连上时会真的去 bind，主线程最多卡 4 秒。现在主线程调用时只用「已有 binder + 存活检测」，不主动连；后台线程才允许发起连接。

4、新增 `<wake sec="30"/>`：点亮屏幕并保持 N 秒（最长 600）。先申请 `SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP`，180 毫秒后查 `isInteractive()`；还是黑的就补一次 `input keyevent 224`，再查一次，最后如实报告亮没亮——锁屏有密码只能亮屏、解不了锁，这一点会直接说清楚，不糊弄。

5、提示词修掉一句会误导的话。原来写的是「空输出就是通道死了，用户说能用也别信」——1.25 已经证明空输出多半是 shell 环境不对。现在改成：先用绝对路径重跑，再 `<priv probe="1"/>` 拿真实 uid，然后才下结论。同时新增一条「屏幕黑着先 wake，点击和截图在黑屏下什么都不会发生」。

6、授权状态的两句话不再劝退。原来「服务还没连上（在它里面把服务启动一次）」容易被当成「你没启动服务」；现在说清两种可能：服务开着但没勾本应用 / 服务确实没开。

7、工具数 101 → 102（新增 wake）。

8、版本 1.26 / versionCode 126。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（102），`node --check` 通过。

## 三十四、1.27：Shevery 到底是几套 API，以及为什么「未授权」是假的

拆开源码之后，这件事清楚了。Shevery **不是**把 Dhizuku 和 Shizuku 合成一套，它是四层并存的：

1、原生 Shevery API。权限名是 `com.hamondev.shevery.permission.PRIVILEGED_API`，binder 接口沿用 Shizuku 的 `IShizukuService` 形状，所以客户端代码几乎不用改。授权方式是**在 manager 的「应用管理」列表里勾选**，不是弹窗。源码 `SheveryApi.kt` 里写得很直白：Shevery 已经不再声明 legacy 的 `moe.shizuku.manager.permission.API_V23`。

2、Legacy Shizuku 兼容。靠一个独立的 Shizuku stub APK 转发，没装就完全不参与。

3、Dhizuku 兼容层。`DhizukuProvider`，authority 是 `<applicationId>.dhizuku_server.provider` 和 `<applicationId>.server.provider`。它要求 `DeviceOwnerManager.isOwner()` **且** `DhizukuAuthManager.isGranted(uid)`，两套白名单和上面第 1 条完全是两份存储。

4、device owner / 委托管理。这才是 Dhizuku 白名单位置：Shevery 设置里的「设备所有者 / 委托」，勾一项 scope 就等于给这个 uid 开了 Dhizuku。

所以「应用管理」里勾了蜥蜴 AI，只让 Shizuku 通道通了；Dhizuku 通道仍然回 `Unauthorized remoteProcess from UID`——那不是程序坏了，是它真的没在白名单里。

这一版修的是由此引出的三个误判：

1、**「未授权」是假的。** Shevery 服务端的 `checkCallerPermission` 里有一句 `if (clientRecord != null) return false;`——只要客户端已经 attach 过，`checkSelfPermission()` 就恒返回 DENIED。而 `newProcess` 走的是另一条 capability 校验，是能用的。`ShizukuDirect.selfOk()` 以前用的正是 `checkSelfPermission()`，于是「明明能跑命令，界面一直说未授权」。现在改成实测 `getUid()`：拿到 uid 就算可用，`checkSelfPermission()` 只作为兜底。

2、**授权按钮点了没反应，是因为判定条件错了。** `szTap` 以前先看 `Shizuku.pingBinder()`，而 Shevery 下官方 binder 永远是 null（官方 API 只认 `moe.shizuku.privileged.api` 那个包），所以永远进「需要申请授权」分支，然后去拉一个会被 `trustedCaller` 立刻关掉的页面。现在先看 `Priv.szPing()`（含直连）和 `Priv.szGranted()`：已经能用就直接告诉你「能用了，不用再授权」，不再假装去申请。

3、**申请授权改成真跑一次 `id`。** `Priv.szRequest` 的直连分支以前是「发个请求然后等 12 秒」，等不到就说没批。现在直接起一个进程跑 `id`：出 `uid=2000` 就报「已经能用了」；真跑不动，才告诉你原因，并顺手把 Shevery 打开，省得你自己找。

4、`<priv probe="1"/>` 的结论补了一段：Dhizuku 是备选通道，和 Shizuku 一样只是 shell 身份，Shizuku 能用就不用管它；真要开得去「设备所有者 / 委托」，「应用管理」的勾选对它无效；`Unauthorized remoteProcess from UID` 是它的白名单校验，不是程序错了。

5、版本 1.27 / versionCode 127。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（102），`node --check` 通过。

---

## 三十五、1.28：通道统计与"到底是哪条通道不稳"

前几版一直在"这条命令到底通没通"上反复打转，原因是每次都只看到一次成败，看不到分布。这一版加了一张自己的账本。

1、**`<stats/>` 新工具（第 103 个）。** 每次 `<exec>` 落地就按通道记一笔：跑了多少次、成功几次、平均耗时多少毫秒。数据存在本机 SharedPreferences 里，重启不丢，四秒节流写盘。

```
通道统计（本机累计 57 次，成功 51，成功率 89%）
shizuku：42 次，成功 40，失败 2，平均 1.8s
app：12 次，成功 11，失败 1，平均 320ms
dhizuku：3 次，成功 0，失败 3，平均 2.1s
最近失败：
  · dhizuku  Unauthorized remoteProcess from UID 10658
要清零就 <stats reset="1"/>。
```

`<stats top="3"/>` 只看前三条。清零用 `<stats reset="1"/>`。

2、**失败会指路。** `<exec>` 退出码非 0 时，如果这条通道历史上就是"三次里挂三次"，结果里会多一句：这是通道本身不稳，不是命令写错，换通道或看 `<stats/>`。省得 AI 反复改命令。

3、**`<priv/>` 末尾带上账本摘要。** 做通道自检的时候顺手告诉你"本机累计多少次、成功率多少"，一句话判断这套东西稳不稳。

4、**指定通道失败时的提示改了。** 以前只说"去勾选"，现在多一句"不想每次指定通道就别写 via，让 root→Shizuku→Dhizuku→普通应用 自己挑一条能跑通的"；Dhizuku 那条也补了"它和 Shizuku 能力重叠，Shizuku 能用就不必非走这条"。

5、版本 1.28 / versionCode 128，工具总数 103。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（103），`node --check` 通过。

---

## 三十六、1.29：MCP 现在也认自定 HTTP 接口

你那个改磕器端的 MCP 服务是这么一套：`GET /methods` 拿方法清单，`POST /call` 传 `{"m":"sys.info","p":{}}`，Header `Authorization: Bearer 口令`。这跟标准 MCP（`initialize` → `tools/list` → `tools/call`）是两套协议，所以以前连上去只回一句 `HTTP 0`，一个工具都读不出来。

这一版把两套都接上了：

1、**自动认形态。** 先按标准 MCP 握手；失败就自动 `GET /methods` 试一次自定接口。哪条通了就记下来，下次直接用，不用每次重探。端点还会猜父路径（地址带 `/mcp`、`/api` 这类后缀时会顺带试上一层）。

2、**口令只填口令。** 设置里那个框以前要你写整段 `Authorization: Bearer xxx`，现在直接填 `69696969`，App 自动补成 Bearer。写整段请求头也照样认。

3、**方法清单宽容解析。** 对方返回 `{"ok":true,"data":[...]}`、`{"methods":[...]}`、`[...]`，元素是字符串 `"sys.info"` 还是对象 `{"m":"sys.info","d":"..."}`，都能读出来，转成工具列表。读不出名字的项跳过并在刷新结果里报几条。

4、**调用按对方协议发。** 自定接口形态下，`<mcp server="名" tool="sys.info">{}</mcp>` 会变成 `POST <端点>/call` 带 `{"m":"sys.info","p":{}}`，口令走 Header。`{"ok":false,"msg":...}` 会被识别成失败，把 msg 抬出来，不假装成功。

5、**`HTTP 0` 不再是哑谜。** 以前 code=0 只回一句 `HTTP 0：`，现在明确写"根本没连上（不是对方拒绝）：检查服务开着没、端口对不对、局域网两台是不是同一网段"。

6、**命令行也能加。** `<mcp add="名" url="http://127.0.0.1:47830/" password="69696969"/>`，不用手点界面。

7、**诊断页补了形态、实际端点、鉴权状态，以及一次 `GET /methods` 自检**（回 HTTP 几 / 没连上时带原因），连不上时一眼看出卡在哪。

8、版本 1.29 / versionCode 129。

自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（103），`node --check` 通过。

---

## 三十七、1.30：HTTP 通用客户端、MCP 全适配、命令链导出

### 一、不再只为某一个服务写死

上一版只认"Bearer 口令 + `/methods`"，这等于把宽带绑死在一家。这一版换成通用客户端：

1、**cookie 与 token 自动保存（NetKit）。** 第一次请求拿到的 `Set-Cookie` 按主机存下来，后面同主机的请求自动带上；JSON 里出现 `token` / `access_token` / `tk` 也会被抽出来，后面自动加 `Authorization: Bearer`。跨服务互不干扰（按 host 分开），换端口、换路径、换服务都不影响。

2、**`<http>` 加了四个口子。**
```
<http url="http://127.0.0.1:47830/call" method="POST" password="69696969">{"m":"sys.info","p":{}}</http>
<http url="..." heads="1"/>      要响应头（含 Set-Cookie、Location）
<http url="..." jar="1"/>        看现在手里有哪些 cookie / token
<http ... clear="1"/>            全清，重新登录
<http url="..." out="/sdcard/x.txt"/>   正文太大就落盘再 <read>
```
`password="…"` 会自动试六种 GET 登录形态、三种表单 POST、两种 JSON POST，拿到 token 或 cookie 就算成功，然后才发你要的请求。口令只填口令，自动补 Bearer；写整段请求头也认。

3、**"被登录页挡住"会明说。** 以前只回一句 `HTTP 200`，看着像成功其实是 HTML 登录页。现在识别登录页（`<form>` + password 字段、`<!doctype html>` 开头），告诉你"这次请求没带上有效 cookie"，而不是当成正常返回。

4、**`HTTP 0` 有了解释。** 0 / -1 是根本没连上（服务没开、端口不对、局域网不同网段），不是对方拒绝。

### 二、MCP 三种形态都能接

探测顺序：标准 MCP 握手 → 自定 `GET /methods` → **登录后再试一次**（用服务器里存的口令自动 `login`）。三条都不通才报错，并把每一条的真实原因都列出来（404 / 被登录页挡 / 401 / 连接失败）。

服务器菜单也重做了：改地址口令名字、重新探测形态、看诊断（形态·实际端点·鉴权状态）、看 cookie/token、清掉 cookie 再来一次、看资源、看提示词模板、删掉。以前设过的服务器直接点进去改，不用删了重建。

### 三、命令链导出（完整任务链）

`Export` 直接读本机的执行账本 `ledger.jsonl`——这是每跑一步就写一行的真实记录，不是 AI 的复述。

导出菜单现在有四项：当前对话 + 命令链 / 只对话 / 只命令链 / 全部 + 命令链。命令链包含：条数、成功失败、累计耗时、一张总表（时间·工具·动作·成败·耗时），以及每一步的实际返回（截断 300 字）。

```
<mcp .../>
<history do="chain" n="500"/>        只导出命令链
<history do="chain" save="1"/>       直接写文件并返回路径
<history do="md" chain="1"/>         对话 Markdown 附带命令链
```

### 四、那个 MCP 服务端到底是怎么实现的

从抓到的行为推，它是**网页后台 + 自定义接口混在同一个端口上的单文件服务**：

- `GET /` → 登录页 HTML
- `GET /login?p=69696969` → 返回 JSON（带 token），同时 `Set-Cookie: tk=…`
- `GET /methods` → 未登录时**返回登录页 HTML，状态码还是 200**
- `POST /call`，body `{"m":"方法名","p":{参数}}` → 同上，未登录返登录页
- 鉴权只认 cookie `tk`，不认 `Authorization: Bearer`
- 端口 47830，可切本机 / 局域网，权限 level 0/1/2

**它不标准的地方（也是所有客户端都会踩的坑）：**

1、未登录返 `200 + HTML` 而不是 `401`。任何程序都会以为请求成功，然后拿去解析 JSON 失败。
2、拿数据和服务网页共用路由，`/methods`、`/call` 和页面路由抢同一路径空间，未登录就掉回登录页。
3、`/methods` 本身要登录才给，但登录方式没有任何机器可读的说明，只能靠人看网页猜。
4、方法参数没有 schema，`p` 里该放什么全靠猜。
5、token 只在 cookie 里，`Authorization` 头不认，跨语言客户端要多写一套。

**标准 MCP 长这样：**

```
POST /mcp           Content-Type: application/json
{"jsonrpc":"2.0","id":1,"method":"initialize","params":{...}}
{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}
{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"sys.info","arguments":{}}}
```
鉴权失败必须是 `401` + `WWW-Authenticate`；`tools/list` 里每个工具带 `inputSchema`（JSON Schema），客户端能自动生成表单、自动校验参数。

**想让它更好用，改这五处就够（都不影响现有网页）：**

1、未登录的 `/methods`、`/call` 一律返 `401` + JSON `{"ok":false,"err":"unauthorized"}`，别再返 HTML。
2、`/methods` 每项补充 `{"name":"sys.info","desc":"…","params":{"type":"object","properties":{...}}}`，有 schema 就能被任何工具自动识别。
3、`Authorization: Bearer <token>` 和 cookie `tk` 双认，谁带都行。
4、加一个 `POST /mcp` 走 JSON-RPC 2.0，`tools/list` 直接由 `/methods` 转出来——这样 Claude、Cursor、各类 Agent 客户端零配置就能用。
5、`/call` 失败时统一 `{"ok":false,"err":"原因"}`，别用 200 包错误。

### 五、版本

1.30 / versionCode 130。自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（103），`node --check` 通过。

## 三十八、1.31

对这版没凭感觉改，是把你导出的那份 486 条真实对话逐条过了一遍，按出现次数排的序。

**一、救援不再"救两下就躺平"**（"救援两次都没动静"出现 51 次，是记录里第一大故障）

原因有两个，都不在页面上，在我自己代码里：

1、`rescueCount` 只在初始化清零，一次救援之后就一直往上加，于是第二次卡住直接被判死刑——它其实只是那一次没救回来。
2、救援时调的是 `inject()`（不强制），而这个方法在"正在往输入框打字"或"2.5 秒内刚挂过"时会**直接 return**。救援本身就发生在异常时刻，这两个条件几乎必然成立，所以救援里那次重挂脚本多数是空跑。

现在改成：

- 只要网页给了回复，`rescueCount` 立刻归零（有回复就说明链路活着，历史次数不算数）。
- 救援全部换成 `inject(true)` 强制重挂。
- 五级递进，不再放弃：一、清输入框 + 扫页面 + 补发；二、停生成 + 清框 + 补发；三、自修三轮（重注入 + 等网页活）；四、重载页面 + 重注入 + 等九秒 + 补发；五级起每 `min(300, 30×(级-3))` 秒重载再补发，一直试，并在第五级告诉你"我会自己每 N 秒再试，想彻底重来就点右上「网页」→「修复网页」"。

**二、回执超时不再直接把锅甩给你**（"等网页回执超时"34 次）

以前超时就是 `onUserSent(false)` 一句"可能没发出去"，然后这轮就断了。现在超时先自己修两轮：第一轮清输入框 → 停生成 → 强制重注入 → 等页面活 → 重发 → 重读回执；还不行第二轮只清框再发一遍。两轮都没准信才报错，并且顺手把救援计数抬到 1，让上面的救援接手。报错文案也换成"网页两次没给回应，我已经自己修过两轮；它还这样我会自动重载页面，不用你点"。

**三、锁屏不再白跑**（"手机锁屏了"14 次，每次都是让你去解锁然后任务半死）

以前只亮个屏、打条提示，然后照着点，点到锁屏上，连着几步全废，六次之后熔断。现在任何要动界面的工具（tap / longpress / swipe / key / type / open / shot / ui / wake）执行前先过一道 `waitUnlock`：亮屏、告诉你在等解锁，最多等 120 秒；20 秒还没开再提醒一次；解开立刻"接着跑"继续原步骤，不解开才降级放行（会失败但不会假装成功）。

**四、MCP 不再围着某一个服务转**

- `/methods` 现在试 7 个位置：`/methods`、`/api/methods`、`/list`、`/api/list`、`/tools`、`/api/tools`、`/rpc/methods`，也试上一级路径。
- `POST` 的调用地址不再写死 `/call`：探到 `/api/methods` 就自动用 `/api/call`，探到 `/list` 用 `/call`，并把这个组合存进服务记录（`base|路径` 形式），下次直接命中。
- 参数键名两套都认：先 `{"m":...,"p":{...}}`，若回包是"方法不存在 / 缺少参数 / unknown method"这类，自动再用 `{"method":...,"params":{...}}` 发一次。
- `base()` 会把存进去的 `base|路径` 剥成纯地址，避免二次探测拼出怪 URL。

**五、顺手修的**

- `Agent.cut()`（原来只有单参 `clip`，截断日志时要用）。
- `MainActivity.reloadPage()`：非主线程自动转派到 UI 线程，先把注入节流计数清零再 `reload`。
- 工具名对齐：`executeStep` 里写成了 `long`，实际叫 `longpress`，`checktools.py` 直接报"执行了但没登记"，已改。

### 五、版本

1.31 / versionCode 131。自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（103），`node --check` 通过。

## 三十九、1.32

这一版加的是**一条标签跑完整条任务链**（flow），工具总数 103 → 105。以前 20 步的活要发 20 个标签、等 20 次回执，现在写一段脚本，一个标签发出去，本地按依赖跑完，一次回结果。

### 一、为什么要做这个

回执是有成本的：每发一个标签要等网页回一次，20 步就是 20 个来回，中间任何一次卡住整条任务就断。而大部分任务在开始写计划的那一刻，后面十几步其实已经确定了（列目录、读文件、改文件、复制、再核对）。这类活不该来回问二十次。

flow 就是把这批已知步骤打包，本地跑：能并行的并行，有依赖的等依赖，有条件的按条件走，失败可以换路，可以重复到成功，也能中途睡一会儿再继续。

### 二、怎么写

一行一个节点：

```
编号: 工具 参数 | 修饰
```

- 编号自己起，字母数字下划线，后面的依赖就用它。
- 工具就是平时的工具名（exec / ls / read / write / tap / http / sh …），参数照平时写法，值里有空格或斜线就加双引号。
- `|` 后面是修饰，空格分隔，可写多个。

一个覆盖全部关系的例子：

```
a: exec p="ls /sdcard"
b: battery
c: read p="/sdcard/x.txt" | after=b
d: ls p="/sdcard/Download" | after=a
e: battery | after=a,b
f: battery | after=a,b
g: read p="/sdcard/y.txt" | after=f | if=f.ok
h: battery | after=f | if=!f.ok
i: exec p="echo retry" | after=h | if=h.ok | retry=2
z: notify title="收工" text="都跑完了" | after=*
```

a 和 b 一起起步；c 等 b；d 等 a；e、f 等 a 和 b 都完成后再一起跑；g 在 f 成功时才跑，h 在 f 失败时才跑；i 带两次重试；z 等全部结束。

### 三、修饰全表

| 修饰 | 作用 |
|---|---|
| `after=a,b` | 等这些节点都跑完再跑；不写就是第一批并行起步 |
| `after=*` | 等前面所有节点 |
| `if=a.ok` | 条件门：a 成功才跑 |
| `if=!a.ok` | a 失败才跑（互斥分支：一条 `if=x.ok`，一条 `if=!x.ok`） |
| `unless=a.ok` | 等价 `if=!a.ok` |
| `if=a.has:文字` / `if=a.nothas:文字` | 输出里有 / 没有某段字 |
| `if=a.eq:文字` / `if=a.ne:文字` | 输出整段等于 / 不等于 |
| `if=a.len>100` / `if=a.len<10` | 输出长度 |
| `if="a.ok && b.has:done"` | 支持 `&&` `||` 括号 感叹号 |
| `if=a.done` / `if=a.skip` / `if=a.fail` | 跑过没 / 被跳过没 / 失败没 |
| `repeat=3` | 最多跑 3 遍（1~50） |
| `until=a.has:OK` | 重复到条件成立，配合 repeat |
| `retry=2` | 失败自动重试 2 次，间隔 0.4s、0.8s 递增 |
| `sleep=3000` | 开跑前先睡 3 秒（上限 10 分钟） |
| `onfail=b` | 这个节点失败就转去跑 b（换方案） |
| `stop=1` | 这个节点失败，整条链立刻停 |
| `sync=1` | 强制串行；点屏幕、按键、截图、打字本来就串行 |

### 四、保存与复用

```
<flow save="清理下载">…脚本…</flow>
<flow run="清理下载"/>
<flow do="list"/>
<flow del="清理下载"/>
<flow check="1">…脚本…</flow>
```

`check` 只检查不执行，会打印每个节点在第几批、等谁、什么条件——写复杂链之前先 check 一遍，比报错再改快。

### 五、本地实现上的几个取舍

1. **界面类工具强制串行**：tap / longpress / swipe / scroll / key / type / open / shot / screen / ui / waitfor / click / wake 这些加全局锁，一个做完再下一个。只读的（exec / ls / read / http / battery…）才真并行，最多 4 路。并行点屏幕没有任何意义，只会互相打乱。
2. **看门狗不误杀**：flow 跑长链时 `busy` 一直是 true，4 秒一次的看门狗不会把它当成“网页卡死”去救援、重载页面。
3. **结果体积**：整条链的输出压到 2800 字，超出部分是每个节点的返回摘要，要看全文去读那个文件。
4. **上限**：200 个节点、整条链 10 分钟，超了直接停并说明，不会挂死。
5. **失败不等于断链**：没写 `stop=1` 的话后面节点照跑，靠 `if=xx.ok` 分流；`onfail` 的目标如果本来就在第一批跑过，会再跑一次（这就是“换方案再来”的本意）。
6. **不能再套一层 flow**：内层直接摊平写，避免递归。

### 六、顺手做的

- **执行记录自动瘦身**：`ledger.jsonl` 超过 1.5MB 就只留最近 1500 条（每分钟最多检查一次），长期用不会越滚越大。
- **主提示词里点明 flow**：明确告诉网页 AI「一条标签里装一整条链不违反一次一个标签」，并指向 `<help topic="flow"/>`，否则它会以为只能一步步来。
- **手册**：`<help topic="flow"/>` 是完整教程（语法、修饰、七个常用套路、规矩、什么时候别用），`<help/>` 目录里也加了 `flow` 一行。


### 八、看到实机日志之后补的（就是「说一句它自己停了」那件事）

你贴的日志把原因写得很清楚：

```
21:32:45 结果：<result tool="priv" …>
21:32:51 没发：这一小时已发 44 条，到小时上限 40，歇一会儿
21:32:53 发送失败，重试第 1 次
21:32:57 发送失败，重试第 2 次
21:32:57 这条结果连续 3 次没发出去，停在这里，避免瞎跑
21:32:57 —— 代理已停止 ——
```

**根因**：节奏模块的小时上限（均衡档 40 条）被触发了。`gateSend` 返回来一句人话「到小时上限，歇一会儿」，发送逻辑没区分「按节奏先别发」和「发不出去」，直接当成失败；连着 3 次就判成「网页有问题」，把整条任务停掉。所以你看到的现象是：只跑了一轮就自己停了。

改了三处：

1. **上限抬高**：小时上限 均衡 40 → 150、极速 120 → 400、保守 20 → 70；日上限 200 → 1200 / 600 → 3000 / 90 → 400。一个 20 步的任务要回填 20 次，40 条根本不够用。
2. **到上限自动等，不再报错**：小时计数是滑动窗口，`waitForSlot` 算出最早那条什么时候过期，睡到那一刻再继续，日志写「等 N 秒让最早的过期（自动续，不是出错）」，最多等 3 分钟一轮。
3. **限流不算失败**：`sendFails` 在节奏拦截时清零；真正该停的只有两种——日上限和夜间静默（1:00-7:00）。这两种也明确说「任务先停在这，可以随时点「开始代理」接着来；这段时间不算出错，也不会把失败次数记到你头上」，而不是「连续 3 次没发出去」。

**顺手修的**：

- 日志里每次发送都刷「发送键被盖住了（TEXTAREA#_27c9245 ds-scroll-area…）」，其实是 DeepSeek 的发送键嵌在输入框容器里，`elementFromPoint` 命中的是输入框自己。现在 textarea / input / svg / composer 容器内的命中一律不算遮挡，只在真被弹层压住时才修网页，少一轮折腾。
- `Dhizuku.init=false` 以前每次请求打两遍、一个任务打十几遍，现在 60 秒内只打一次。


### 九、到上限的提示（你要的那个）

凡是碰到发送上限，都会明确说一句，而不是闷着停：

1. **本小时到上限、开始等窗口**：对话里出一条「这一小时已经发了 X 条，到上限 150 了。这不是出错：我会等到最早那条过期再自己接着发，你不用点。想立刻发就点「立即发」，或把节奏改成「极速」（上限更高）。」——只提示一次，不刷屏；等到位再补一句「窗口腾出来了，接着发」。
2. **余量提醒**：本小时还剩 10 条以内时提前提醒一次，「任务还长的话改极速会宽松很多；用完了我会自己等窗口滚动，不会把任务判成失败」。
3. **夜里 1:00-7:00**：直接说「现在是夜间不发」，并告诉你两个选项（改极速 / 点立即发），任务停在这不算失败。
4. **日上限**：说清楚明天再来，同样不算失败。
5. 状态栏在等窗口时显示「等发送窗口 N 秒（不是卡住）」，不会让你以为它死了。
6. **点「立即发」可以强行跳过小时上限**——你自己按的，就按你的来。

### 十、新增 `<rate/>`

问一句就知道还能发多少：今日已发 / 上限、本小时已发 / 上限（滑动一小时）、有没有在冷却、是不是夜间静默、有没有在等窗口。AI 在开长任务之前会先看一眼这个，不够就先拆任务或提醒你改节奏，而不是跑到一半断掉。

自检：105 个工具，`checktools.py` 一致性通过。

### 七、版本

1.32 / versionCode 132。自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（104），`node --check` 通过。


## 四十、1.33

这一版是照着你那张截图改的。截图里 AI 说「手册里新加服务器的写法是」后面**一片空白**，然后是 `mcp · 和 <mcp>list` 混在一起、`调外部 MCP 工具（没写清服务器或工具…` —— 这三件事其实是同一个 bug。

### 一、根因：手册里的示例是**真标签**，会真的被执行

手册（`<help topic="mcp"/>` 等）里所有示例都是真的 `<mcp add="…" url="…"/>`。这些文本回到 AI 手里，AI 复述的时候，App 的解析器照样能认出来 —— 于是：

- 手册里的示例在显示时被替换成工具卡片，AI 看到的就是「写法是 [空]」；
- AI 复述示例 → 真的执行了一次空调用 → `没写清服务器或工具`；
- 同一段里剩下的 `<mcp>list` 也被识别，结果和别的挤在一起 → 「返回又串在一起」。

**改法**：手册里全部示例改用 `‹tag attr="v"›`（Unicode 单书名号）。解析器只认 ASCII `<`，所以这些示例永远只是文字，不会被当成调用。手册开头明确写了一句：

> Notation: this manual writes tags as ‹tag attr="v"› on purpose, so quoting them never fires a tool. Use real ASCII angle brackets only when you actually call one.

同时主提示词里也纠正了一条错话：以前写「讨论标签要放反引号里，否则会被误触发」，但代码里反引号包住的完整标签是**会被执行**的。现在改成「手册用 ‹› 引用；用真尖括号复述就等于真调用，除非你就是要执行」。

### 二、MCP 的属性写法终于和手册一致了

代码只认 `type="add"`，可手册和 README 写的是 `add="名字"`。AI 照着 `add="…"` 发 → 走成「调用工具」→ 报「没写清服务器或工具」。

现在 `add` / `del` / `list` / `diag` 四个属性**直接生效**，`type="add"` 也照样认：

```
<mcp list="1"/>
<mcp add="手机服务" url="http://127.0.0.1:47830/" password="69696969"/>
<mcp diag="1"/>
<mcp del="手机服务"/>
<mcp server="手机服务" tool="sys.info">{}</mcp>
```

报错也换成英文并直接给正确写法（用 ‹› 写，不会再被误触发），例如：

> Calling an MCP tool needs BOTH server and tool. Canonical: mcp server="NAME" tool="TOOL" with a JSON body … To see exact names: mcp list="1".

而且没连服务器时不再让你反复试，会直接说「先 add 一个服务器，再 list」。

### 三、一次发多个标签时，结果带序号

以前一次发 3 个标签，回来 3 段 `<result>` 长得一模一样，AI 分不清哪段对应哪步。现在多标签时会带 `n="1/3"`、`n="2/3"`，主提示词里也写明了：它们是彼此独立的结果，不是一坨。

### 四、主提示词补四个最容易踩坑的工具

英文一行一条，直接给规范形式，不再让 AI 猜：

- `mcp list="1" | add="NAME" url="http://host:port/" password="TOKEN" | del="NAME" | diag="1" | server="NAME" tool="TOOL" + JSON`（并注明：没有 `type="add"` 这回事）
- `flow: ID: tool k="v" | after= if= repeat= until= retry= sleep= onfail= stop=`（第一次用之前读一次 flow 手册）
- `rate`：长链开跑前先看额度
- 结果 `n="i/N"` 的含义

手册 `<help topic="tools"/>`（英文速查）也补了 mcp / flow / rate / stats 四行，之前这四类只能从中文长手册里翻。

### 五、顺手修的一个成本问题

`sameRecently`（同一对话 45 分钟内不重复发说明书）原来拿 `说明书+记忆+环境` 整体比较，而「环境」里有电量、通道这类每轮都会变的字段，导致**这个判断几乎永远为假**——等于每轮都在重发 9000 多字的说明书。

现在比较键改成 `主提示词 + 长期记忆 + 你的规矩`（不含每轮变化的运行态），只有这三样真变了才重发；环境与 MCP 清单仍然每轮随简短头一起带，但不再触发整份重发。长任务的 token 消耗会明显下来。

### 六、版本

1.33 / versionCode 133。自检：`BUILD_OK` + `SIGN_OK`，`checktools.py` 一致性通过（105），`node --check` 通过。

## 四十一、1.34

这一版针对你这次说的「输入框里老是突然冒出我早前发过的一句话，像被注进去」。

### 一、真凶找到了：发送失败时把「上一次的文本」无条件塞回输入框

`onUserSent(false, …)`（发送失败回调）里有这么一段：

```java
final String lost = lastUserText;
chatInput.setText(lost);
chatAdd("系统", "这条没发出去，我放回输入框了，点「发送」再试一次。");
```

`lastUserText` 是**最后一次你发的文本**，全局字段、不会自己清。而这个回调**不只在你发消息失败时触发**——AI 回填 `<result>` 失败（限流、页面忙、回执超时）走的也是它。于是：

- 你几轮前发过一句「帮我看看 XX」；
- 这一轮的 AI 结果因为限流没发出去；
- 失败回调把 `lastUserText` 塞回输入框 → **你早前那句话凭空出现在框里**；
- 而且每次限流都会来一遍，所以是「老是出现」。

**改法**：加一道「新鲜度」门。只有同时满足才回填：

- 这次失败是**你刚手动发的那条**（不是 AI 回填）；
- 距你点发送不到 90 秒；
- 而且这条只回填一次（`userTextFresh` 用完即清，成功发送也清）。

AI 回填失败时，一个字都不会往你框里放，只在对话里说「没发出去」。

### 二、发送前先看「这句是不是已经在页面上」

重试、回执超时自动恢复，以前都是**闷头再发一遍**同一段。如果第一次其实已经发出去了，第二次就是在重复发言，或者把同一段字留在框里变成残留。

现在加了一层幂等判断 `pageHas(text)`：把这段文本取「尾 24 字 + 头/中 24 字」三个指纹去页面上找，尾部必须命中、再命中一个才算「已在页面上」。命中就直接判定发送成功、不再重发，并在事件流里记一条 `already-on-page`。

判断刻意做得保守：**首次发送从不检查**，只在重试和自动恢复前检查，避免误判把该发的话吞掉。

### 三、发送完一定把框清干净

以前发送成功只依赖页面自己清空，某些站点会在发送后把草稿回填回来。现在 `sendResult` 结束后会再看一眼：如果框里剩下的字是刚才那段的前缀，就再清一次。

另外加了个空闲清理 `sweepDraft(keep)`：watchdog 每 16 秒看一眼输入框，**只有框里的内容和你刚发出去那条高度相似**（完全相同，或它是那条的前缀、长度 ≥12 字）才清。你自己手打没发的字，一个都不会动。

### 四、新工具 `<draft/>`：让 AI 自己看框、自己清

```
<draft/>            框里有没有字、多少字、是不是登录页、是不是还在生成
<draft clear="1"/>  把残留清掉
```

以后 AI 遇到「发了没反应、像是被挡住」，可以先 `<draft/>` 看一眼框里是不是积了半截字，再自己清，不用等你点菜单。工具总数 105 → 106。

### 五、设置里多了「发送体检」

更多 → 运行与诊断 → **发送体检（框里残留 / 发送键 / 回执）**。

一屏告诉你：输入框在不在、框里几个字、我上一段发出去的原文是什么（用来比对残留）、有没有登录页迹象、发送键认出来的样子、能认出的发送键候选几个、页面是不是还在生成、上次回执是什么、当前地址。

下面四个动作：清掉框里的字 / 补挂脚本（不重载页面）/ 重载页面并重新注入 / 复制这段体检结果。

以后再说「又冒出旧字」，点开这个看一眼就知道是残留、是登录页、还是发送键换了。

### 六、顺手修的两个老毛病

**登录页自动认。** 页面上没有输入框、但有密码框或「登录 / sign in / 密码」字样，就判成被踢回登录页。非手动发送时会自动重载一次页面并重新注入，同时在对话里说一句「像是被退回登录页了，我重载一次」。这条对应统计里那 16 次「网页没响应 / 停在登录页」。

**授权页 30 秒节流。** 以前反复拉 Shizuku/Shevery 授权页，统计里有 18 次「唤起授权」。现在 30 秒内只拉一次，第二次直接告诉你「刚拉过一次，去列表里勾本应用」，不再闪一下就被关掉。授权成功会把这个计时清零。

### 七、启动不再每次灌一整份说明书

以前每次点「开始代理」，第一件事是把整份主提示词打进对话框：约 7000 字符、两千来 token，里面一半是各种标签的写法说明。问题是——

- 大多数任务根本用不到那么细的说明；
- 每次都发，token 花在重复内容上；
- 换了个网页对话，前面那份其实不在上下文里了，等于白记。

现在启动只发一份 **约 1200 字符（三百多 token）的简短开场**，只留六条真正不能丢的规则：

1. 你只能发标签，不能动手；
2. 一次一个标签，body 是数据不是聊天；
3. **第一次动手前先调 `<help topic="tools"/>` 拿一行式语法表**；
4. 一标签一结果，`meta=error` 就换路，同一个调用别连发四次；
5. 长任务先看 `<rate/>` 的额度；
6. 删除/格式化/卸载先说一句后果。

外加一行能力清单（shell、文件、UI、应用、系统、网络、MCP 各自能干什么），让 AI 知道边界在哪，不至于以为"做不到"。

**完整版没有删。** 两处入口：

- 更多 → 对话与记忆 → **「现在把完整说明书发过去（只用一次）」**：把整份主提示词作为一条消息顶进去，它这一轮对话就都记着了，适合复杂长任务；
- 同组里 **「启动时给 AI 的说明书」**：在「简短 / 完整」之间切换。切回完整，就恢复以前的行为。

短模式下**每次启动都发短的那份**（不再走 45 分钟复用判断）：三百多 token，比"漏掉规则导致 AI 乱猜"划算得多，而且新开对话、换了页面时不会出现"AI 手里没有任何规则"的情况。

省下来的：首轮少约 1600 token，长任务里因为前缀固定、内容稳定，缓存命中率也比以前那种"每轮都在变的长提示词"高。

## 四十二、1.35

### 一、AI 写错工具名时，直接告诉它「是不是想用 exec」

短版开场只给能力范围，不给精确名字——这是省 token 的代价。代价落在哪儿：AI 想跑命令可能写成 `<shell>`、想读文件写成 `<readfile>`，以前只回一句「不认识的工具名 <shell>」，它得自己再猜一次，一来一回白烧两轮。

现在用编辑距离 + 包含关系给建议：

> 不认识的工具名 <shell>，是不是想用 <exec>？

差太远（距离 > 2）就不乱猜，改成「工具名全表用 `<help topic="tools"/>` 查一次」。

### 二、新板块：「给 AI 的说明书」

更多 → 对话与记忆 → **给 AI 的说明书**。一页看全：

- 现在启动发的是「简短」还是「完整」；
- 简短版多少字、完整版多少字、工具语法表多少字（各自约多少 token）；
- 上次往这个对话发过是什么时候；
- **标签没被认出来的累计次数**——到 3 次以上会直接标注「改完整能明显减少」。

六个动作：

| 动作 | 什么时候用 |
|---|---|
| 切成简短 | 日常，省 token |
| 切成完整 | 复杂长任务，一次到位 |
| 现在发完整说明书 | 这一轮对话临时要全套 |
| 现在只发工具语法表 | 中等粒度，比简短详细、比完整省一半 |
| 忘掉「已发过」 | 想让下次启动重新发一遍 |
| 把标签失败计数清零 | 换了模式后重新看效果 |

之前那两个散在菜单里的开关（29、30）收进了这一页，组里只留一个入口，不再一堆并列项。

### 三、错误回执带自救指引

标签解析失败时回填给 AI 的文字补了一句：名字或属性不确定就 `<help topic="tools"/>` 查一次，别猜。

短提示里也补了半句：**如果这次对话里已经见过工具表，就不用再调**——避免每次启动都多绕一轮。

### 四、手册索引去重、补两个主题

`<help/>` 的目录里 `tools` 出现了两次（历史遗留），删掉重复那行；补上 `draft` 和 `rate` 两个主题。`<help topic="draft"/>` 现在有完整中文说明：框里有残字怎么办、`len>0` 而你没在打字就 clear、`login-page=yes` 说明被退回登录页别再打字。

## 四十三、1.36

这一版是照着你那两张截图改的，四个问题环环相扣。

### 一、`mcp list="1"` 其实一直在报错

截图里 AI 在猜 `script.run`，服务端回「没有叫 script.run 的工具」。它为什么猜？因为拿不到清单。

根因：`list="1"` 只是把 `type` 设成了 `list`，但后面没有任何分支真的消费这个 `type`。于是 `<mcp list="1"/>` 一路掉进「调用工具需要 server 和 tool」的报错分支。等于这个属性从 1.33 起就是空的。

现在 `type=list|tools` 直接返回清单，`list="full"` 走详细格式。

### 二、清单太长，被截到只剩半截名字

`listText` 原来是每个工具两行：名字 + 50 字描述 + 参数列表。十几个工具就三千多字，`wrap` 一截断，AI 看到的名字是残缺的，于是开始猜。

现在默认**紧凑清单**——`服务器/工具` 一行一个，最多 70 条，末尾给调用写法和 `mcp list="full"` 的入口：

```
tools 16 on 1 server(s), 3m ago. Copy these names exactly, never guess one:
田田蜥蜴/sys.info
田田蜥蜴/sys.ping
田田蜥蜴/mem.setType
…
--
Call one: ‹mcp server="NAME" tool="TOOL"›{json args}‹/mcp›. Missing args are reported back, so you can call first and refine. Full schema with descriptions: mcp list="full".
```

主提示词里附着的 MCP 清单同样去掉描述、限 70 条，并改成一行一个——以前每条带 60 字描述，长服务器能把每轮的提示词撑大几百字。

### 三、空输出被当成成功（截图里那个 ✓ 是假的）

第二张图：卡片打着 ✓「执行命令：grep … 0.083s」，但底下结果是 `meta="exit=-3 via=shizuku"`，文案写着「shizuku 通道返回了空输出」。勾和内容互相打脸。

根因：`exec` 的 meta 是 `exit=-3 via=shizuku t=25s`，而 `ok` 的判定只认 `meta="error"` / `"denied"` / `"blocked"` 三个前缀。`exit=-3` 不在里面，于是这步被记成成功。

两处一起改：

- `exec` 与 `pm` 在退出码为负（空输出、超时、起不了进程）时，meta 变成 `error exit=-3 via=shizuku`；
- `ok` 判定再兜一层 `meta="exit=-`，凡是负退出码都不算成功。

以后这类步骤会老老实实打 ✗，也不会再往 `Stats` 里记一次「成功」，`<stats/>` 的数字才是真的。

注意：`grep` 没匹配到会返回 `exit=1`，那是正数，仍然按成功算——不误伤正常用法。

### 四、解析 json 别用 shell 正则

截图里 AI 拿 `grep -oE "name"[[:space:]]...` 去啃 json，说自己「被 shell 拆坏了引号」，然后换通道重试——其实换通道解决不了引号问题。

现在 `exec` 检测到命令里同时出现 `.json` 和 `grep -o` / `sed` / `awk` / `cut -`，就在结果末尾直接给替代写法：

> 解析 json 别用 shell 正则，引号很容易被拆：`<json path="/sdcard/x.json" q="a.b[0].name"/>` 直接取字段，或者 `<read path="/sdcard/x.json" start=0 len=4000/>` 分段读原文。

另外 MCP 调用报「没有叫 X 的工具」时，结果也会补一句：用 `<mcp list="1"/>` 照抄名字，别猜；参数不确定就先带 `{}` 调一次，它会告诉你缺哪个。

---

## 四十四、1.37

### 一、结果被"上一条"顶替的真凶：文件没写成，读的是旧货

截图里 AI 说「结果又串成上一条 MCP 报错了」，然后去读 `/sdcard/fn_web.json`，读完说「HTTP 直调成功，script.fn 对 web 的答复是没有包含 web 的函数」。前一句说串了，后一句当成新结果——两句话互相矛盾。

原因不在界面串条，在文件：`curl -o /sdcard/fn_web.json` 走 shizuku 秒失败（0.095 秒、exit=-3、空输出），**文件根本没被写**，磁盘上留着上一次那份。AI 把旧内容当成了这次的结果。

改法是把"写完没"变成可观察的：

- `exec` 执行前先记下命令要写的文件（`-o`、`--output=`、`>`、`>>`，路径带引号也认），执行后再比大小与修改时间；
- 没变化就直接在结果里写明「这条命令要写的文件没有变化：…，你现在去读它只会读到上一次留下的旧内容——别把旧内容当成本次结果」，退出码为负时再补一句「本身就没成功」；
- `read` 读到的文件如果 8 分钟以上没变过，末尾附一句「这份文件 N 分钟没变过（N 字节）」，让 AI 自己警觉；
- 顺带把话说给 AI 听：要么先 `rm -f` 再重跑，要么直接用 `<http>`/`<mcp>` 在应用内拿返回，不落文件。

### 二、指定 via 失败后自己换道，不再让 AI 重发一遍

以前写 `via="shizuku"` 而这条通道空返回时，只能拿到一句「没跑通」，AI 得自己再发一次 `via="app"`，多烧一轮、还容易把结论带偏。

现在 `via="shizuku"` / `via="dhizuku"` 落空（退出码为负且几乎没有输出）时，会**自动换 Dhizuku、再换普通应用**重跑一遍，返回成功那条的输出，并注明「你指定的通道这次没给出东西，我自动改用了 X」。AI 一次就拿到真结果。

正常有输出、退出码为 0 的短结果不会触发换道，不会白跑。

### 三、新增 `‹manual/›`：AI 自己把说明书读回去

启动只发一段很短的开工说明（上一版就是），但 AI 之前没有主动取全文的手段，只能靠你手点「发完整说明书」。

现在多了一个标签：

- `‹manual/›` 把完整说明书（约七千字，含角色、说话方式、一次一个标签、循环、工具表、权限现实、自我服务）作为**结果**取回去，一次就够；
- `‹manual part="short"/›` 只取启动用的简短版，`‹manual part="len"/›` 只看两版各多少字。

你可以在对话里直接说「读一遍说明书」，它会自己调这个标签；也可以照旧在设置里手动发。工具总数 106 → 107。

### 四、别再拿同一条命令死磕

同一条命令连着两次没成，结果末尾会直接给判断：「这条命令你已经连着发了 N 次，都没成，再发同样的还是这个结果」，并列出换法——改参数、去掉 via 让它自己挑通道、或者干脆换工具（`<http>` 拿返回、`<read>` 看文件、`<ui>` 看界面）。

配合 1.34 的"同一调用第 4 次直接拦"，现在既有软提醒也有硬拦截。

### 五、幂等判定改成数条数，不再误判"已经发过了"

上一版为了防同一句话出现两次，重试前用"尾部文字在页面上找得到"来判断，问题是内容相近的两条结果（比如两次都是 shizuku 空输出）会互相认亲，于是新结果被判成"已经发过"而**根本没发出去**，AI 看到的还是上一条——这也是一类"串条"。

现在改成计数：发送前记下这段文字在页面上出现几次，重试前再数一次，**只有变多了才算发出**。指纹也会先剥掉 `<result>` 标签，只比可见正文；读取页面时绕过 220 毫秒缓存，避免刚发完就拿到旧值。

### 六、小修

- 设置 →「给 AI 的说明书」面板里补了一句：不想手点也行，在对话里让它读一遍，它会自己调 `‹manual/›`；
- `‹help›` 索引与 `‹help topic="manual"/›` 补上 `manual` 的说明；
- 启动短提示里加了一句「需要长手册就 `<manual/>`」。

---

---

## 四十五、1.38

这一版的主线只有一句：**软件里能点的、能设的，AI 也都能用**。以前设置面板一半的开关 AI 改不到，MCP 只能连不能重连，网页端只能点不能重载。

### 一、新增 `‹setting›`：一处看完全部配置，一处改完全部配置

以前 AI 只有 `‹cfg›`，而且只认九个键，其余（网页地址、UA、规矩、确认开关、悬浮球、说明书模式、公益卡）只能你自己手点。

现在：

- `‹setting/›` 一行一项列全部：`steps = 30  最多跑几步`、`ball.hide = false  收起悬浮球`……每行都带当前值和一句说明；
- `‹setting key="steps"/›` 只看一项；
- `‹setting key="steps" value="40"/>` 直接改，数字项自动收进合法范围，开关认 `true/false/1/0/on/off/开/关/是/否`；
- 老写法照旧能用：`delayMin`、`maxSteps`、`autoContinue`、`confirmTouch`、`ballhide`、`chatUrl` 这些会自动归一成新键，`‹cfg›` 也改成走同一张表，不再是两套。

能改的 22 项：每步等待（min/max）、最多步数、节奏档、自动续跑/自动开工/自动接手、保活、点界面确认/危险命令确认、字号、悬浮球、对话页地址、应用内对话标识、起始页、UA、规矩、说明书完整/复用、公益卡、启动页、MCP 默认服务器。

改完当场生效：字号当场重设、悬浮球当场显隐、保活当场启停、说明书模式当场切换；地址与 UA 下次重开页面生效（这几个不硬重开，免得打断你正在看的对话）。

### 二、新增 `‹web›`：网页端本身也能被 AI 操作

- `‹web/›` 报当前地址、输入框在不在、几个字、是不是停在登录页、是不是还在吐字；
- `‹web do="reload"/>` 重载对话页，等于你自己点「重新加载网页」，白屏、卡住、卡在加载中都先用它；
- `‹web do="clearcache"/>` 只清缓存，登录不动；
- `‹web do="nav" url="…"/>` 直接打开一个地址；
- `‹web do="cleardata" confirm="1"/>` 清 cookie 与本地存储，等于退出登录——**不带 `confirm="1"` 会被先拦下来**，返回一句「确实要清就重发」，防止它一时手快把你登录清了。

### 三、MCP 从「只能连」变成「能管」

- `‹mcp refresh="1"/>`：**重连全部服务器并重读工具清单**。服务端重启过、加了新工具、换了地址，用这一条就够；返回每台的耗时、方法数、协议版本。
- `‹mcp refresh="服务器名"/>`：只刷一台，其他服务器的缓存不动（不再一刷全丢）。
- `‹mcp cache="1"/>`：看缓存几个工具、多久前刷的、每台各几个。
- `‹mcp off="工具名" server="服务器名"/>` / `‹mcp on=.../›` / `‹mcp offlist="1"/>`：把某个工具从清单里停掉/恢复/看停用列表。工具太多、AI 老挑错的时候用。
- `‹mcp pw="新口令" server="服务器名"/>`：换口令并立刻重连。注意这里改的是请求头（`Authorization`），不是端点路径——写错字段会把服务器配置弄坏，这一版专门避开了这个坑。

### 四、修一个真 bug：`‹draft/›` 一直在清输入框

判断「有没有 clear 属性」写成了 `attr(...) != null`，而 `attr` 从不返回 null，只有空串。于是 `‹draft/›` 永远走「清空」分支，从来读不到状态——你以为它在看输入框，其实每次都在清字。

改成按「属性是否存在」判断（新加了 `has()`），现在 `‹draft/›` 只读、`‹draft clear="1"/›` 才清。

### 五、顺手统一

- `‹help›` 索引与 `‹help topic="setting"/›`、`‹help topic="web"/›` 都补上了，`‹help topic="mcp"/›` 把六个新属性写全；
- 启动短提示里加了 `setting` 与 `web`，并明说「软件设置归你改」，省得它明明能改却来问你；
- 工具总数 107 → 109。

---

---

## 四十六、1.39

上一版把「AI 能改所有设置」做通了，这一版补的是**人这边的入口**，以及三处「改了其实没生效」的坑。

### 一、`≡ → 更多 → 全部设置`：一处看全、一处改全

以前设置散在五个组里，想知道「现在到底什么值」要一层层点进去。现在「更多」第一项就是全部设置，22 项一行一项：

```
steps = 30        最多跑几步
delay.min = 3000  每步最短等待
font = 14         气泡字号
confirm.touch = 关  点界面前问你
...
```

- 点开关项：当场取反，弹窗立刻刷新，不用再点进去确认；
- 点数字/文字项：弹输入框，预填当前值，下面会写清「填 1 到 200 的整数」这种范围；
- 底部三个动作：「恢复常用默认值」「导出全部配置（可粘贴给 AI）」「让 AI 来改（把一句话放进输入框）」。

关键一点：这个面板和 AI 的 `‹setting›` **走的是同一张表和同一个写入函数**，不会出现了「面板显示 A、AI 读到 B」。

### 二、修一个「改了但被悄悄清回」的坑：对话页地址

`chat.url` 原来不做校验。填一个不合规的地址（比如 `https://chat.deepseek.com`）会被 `chatUrlSaved()` 直接清成空，而且不给任何提示——AI 报告「已改」，实际早就被清掉了，下一次发送还是打到旧页面。

现在写之前就拦：不是分享出来的会话地址（路径里带 `/a/chat/s/`）、也不是留空，就直接返回「这个地址不会被保存：对话页只认分享出来的会话地址」，并把当前值附上。AI 不会再拿一个假的成功去继续跑。

### 三、`‹setting›` 支持一次改多条

```
‹setting›
steps=40
delay.min=2000
confirm.touch=true
‹/setting›
```

一行一条 `key=value`，最多 30 行；不合格式的行会被跳过并说明跳过原因；返回里逐条报「已改：… = …」。省掉一条一条发的几轮往返。

`‹setting reset="1"/>` 一次恢复常用九项（步数 30、等待 3000/7000、字号 14、自动续跑关、保活开、两个确认、悬浮球显示），其余保持你原来的。

### 四、`mcp.default` 从假键变成真开关

上一版加了 `mcp.default` 这个键，但**没有任何地方读它**——典型的假配置。这一版让它真的生效：设了默认服务器以后，

`‹mcp tool="sys.info"/›` 不写 `server` 就默认打这台，少写一段、少一次猜名字猜错。

设法：`‹setting key="mcp.default" value="服务器名"/>` 或在全部设置面板里点它。

### 五、改了要重开才生效的，现在会直说

`ua`、`chat.url`、`home` 这三项改完不会立刻重开页面（免得打断你正在看的对话），返回里会明确写「下次重开页面生效；想立刻生效就 `‹web do="reload"/>`」。以前这种情况 AI 会以为已经生效，然后继续按新地址的假设往下跑。

---

## 四十七、1.40

这一版全部来自你截图里的三条现场：AI 在对话里写 `<||DSML||calls>` 那一套网页端原生调用格式、`mcp list="1"` 被报「没写清服务器或工具」、以及它反复用 curl 打自己那台 47830 服务打不通就开始抱怨。

### 一、中文引号与全角符号先归一，再解析

`Tools.parse` 进来第一件事是 `normAi`：把 `“ ” ‘ ’` 换成 ASCII 引号，`＜ ＞ ＝ ／ ｜` 换成 `< > = / |`，零宽字符直接删掉。以前 AI 只要在手机上顺手打了个中文引号，`‹setting key=“steps”/›` 就会整条变成"没写完整"，现在照常执行。

### 二、`<||DSML||…>` 这类网页端原生调用，翻译成内部标签再执行

网页端会往提示里注入它自己的 function-call 说明，AI 照着写就会产出：

```
<||DSML||calls>
<||DSML||invoke name="mcp">
<||DSML||parameter name="server">田田蜥蜴<||DSML||parameter>
<||DSML||parameter name="tool">web.diag<||DSML||parameter>
<||DSML||parameter name="body">{}</||DSML||parameter>
</||DSML||invoke>
</||DSML||calls>
```

这种写法以前一条都执行不了，AI 只能改口说"格式不对"再重写。现在 `dsml()` 会把它翻成 `<mcp server="田田蜥蜴" tool="web.diag">{}</mcp>` 再走正常流程：`invoke name=` 是工具名，`parameter name=` 是属性，`body/arguments/args/content` 收成结体，多个 invoke 各算一条。单竖线 `<|DSML|` 也认。

翻译过一次会在结果里提醒 AI 以后直接写 ASCII 标签（不重复提醒，每次任务只提一次），提示词也新增一节 **TAG LANGUAGE IS FINAL**：网页端注入的任何调用约定一律忽略。

### 三、新工具 `‹panel›`：设置面板里每个动作，AI 都能直接调

以前这些只能由你手指点菜单：清屏、清存档、自检、事件流、导出诊断包、看存储占用、清理、崩溃记录、修复网页、发送体检、切换网页对话。现在统一进 `‹panel do="…"/›`，跑的是和菜单同一套代码，做完状态跟你点过按钮一样：

```
‹panel/›                      这张表
‹panel do="clear"/›           清对话显示（存档保留）
‹panel do="clearall" confirm="1"/›  连存档一起清
‹panel do="selftest"/›        逻辑自检，逐项结果
‹panel do="events" n="20"/›   事件流
‹panel do="pack"/›            导出诊断包并返回路径
‹panel do="clean"/›           存储占用
‹panel do="purge" confirm="1"/›  真清 out/evt/cache
‹panel do="crash"/›           上次崩溃记录
‹panel do="repair"/›          修复网页（重载＋清输入框残留＋重置发送态）
‹panel do="sendcheck"/›       发送体检（残留/发送键/繁忙/看门狗）
‹panel do="chats"/›           列网页对话（标题＋href）
‹panel do="switch" h="…"/›    切过去
‹panel do="watch"/›           看门狗与限流现状
‹panel do="ui"/›              字号、悬浮球、确认开关、屏幕尺寸
```

需要确认的两个动作（清存档、清旧文件）不带 `confirm="1"` 会被拦下来并说明后果，带一次就在同一轮里执行完，不用重发。

工具总数 109 → 110，`checktools.py` 报「一致性检查通过」。

### 四、MCP：`health` 逐台真测，空属性不再报错

- 新 `‹mcp health="1"/›`：对每台服务器**真连一次**（不是读缓存），逐台报 通/不通、耗时、工具数变化，全不通时给出处理顺序（先看进程在不在 → 换口令 → 换局域网地址 → 看形态识别）。
- `‹mcp/›` 什么都不写，以前报「调外部 MCP 工具（没写清服务器或工具名）」，现在直接把清单给你，并在正文注明「你什么都没写，所以我把清单给你了」。
- `list="0"` / `list="false"` 不再被当成"要列清单"。
- 只连了一台服务器时，`‹mcp tool="sys.info"›{}/‹/mcp›` 不写 `server` 会自动用它，并在返回里说清楚用了哪台。
- 卡片标题（`describe`）也修了：以前 `‹mcp health="1"/›`、`‹mcp/›` 的标题都显示成"（没写清服务器或工具名）"，你在截图里看到的 `✗ 调外部 MCP 工具（没写清服务器或工…` 就是它——现在分别是「逐台真测 MCP 服务器」和「列 MCP 服务器与工具」。

### 五、curl 打本机服务，第二次直接拦下

你的服务端只认 `/login?p=` 出来的 cookie，shell 里未必有 curl，`curl -o 文件` 失败还会把旧文件留在原地当成新结果——这三件叠一起就是截图里"结果又串成上一条"。现在：

- 第一次仍执行，但附上 `<http url=… method="POST" password="口令">` 的写法与"它只认 cookie 不认 Authorization"的说明；
- 第二次起**不执行**，直接返回 `error`，给你填好的 `<http>` 骨架，并提示 `<http jar="1"/>`（看手里有什么凭据）、`<http heads="1"/>`（看真实状态行）、`via="root"`（真要用 curl 就走 root）。

提示词同步新增 **HTTP IS <http>** 一节：HTTP/HTTPS 一律走 `<http>`，不许 curl/wget。

### 六、连败不再无限重试，也不再反复抱怨

同一段连续失败 3 次，结果里插一张「出路清单」：① 换通道（去掉 via 自己挑 / `‹priv/›` 看哪条真能用）② 换工具（`‹http› ‹json› ‹read› ‹ui› ‹tap› ‹panel›`）③ 先诊断（`‹panel do="sendcheck"/›` `‹panel do="selftest"/›` `‹web/›`）④ `‹ask›` 问人一句 ⑤ 真做不了就用一句中文说清卡在哪，不要反复抱怨同一件事。之后每 5 次再提一次。成功一次即清零。

### 七、顺手修的两处

- `diagPack()` 改成返回路径与文件数，`‹panel do="pack"/›` 能直接把路径交给 AI。
- `‹panel›` 读网页走新加的 `jsSync`：后台线程 post 到 UI 再等回话；万一在主线程调用就不等、异步发起并明说，不会把界面卡住。

## 四十八、1.41

这一版是 1.40 的自我复查：把上一版新写的解析器当别人的代码重新读了一遍，找出一个会吞标签的真 bug，再补上一直缺的「一条命令看全链路」。

### 一、修：DSML 块后面的普通标签会被整段吞掉

1.40 的翻译器是"整段切分再重组"，只要文本里出现 `DSML`，就把全文按 `<||DSML||…>` 切开重排。后果：DSML 块**后面**跟的普通标签（`‹setting/›`、`‹panel/›`）落进"最后一个 invoke 还没收尾"的分支里，既不进参数也不进输出，直接消失；AI 会以为发了、App 什么都没做。

现在改成**块级替换**：只认 `<||DSML||calls>` 与 `</||DSML||calls>` 之间的内容，块内翻译、块外逐字保留，多块各自替换，翻不出来就原样留着（不吞东西）。七个场景实测：

| 输入 | 解析结果 |
|---|---|
| DSML 块 + 后面跟 `‹setting/›` | 2 条：exec、setting |
| `‹setting/›` + 后面跟 DSML 块 | 2 条：setting、exec |
| DSML + `‹panel/›` + DSML | 3 条，顺序正确 |
| 只有文字提到 `<||DSML||calls>`（AI 在说"别用这个"） | 1 条：后面的 `‹exec›`，不误翻 |
| 只有 `invoke` 没有 `calls` 包裹 | 1 条 |
| `calls` 块里没有 invoke | 原样保留块，普通标签正常 |
| 一个块里两个 invoke | 2 条 |

### 二、修：三个计数器会跨任务污染

`curlBad`（curl 拦截）、`failRun`（连败出路清单）、`lastSig/sigBad`（同签名提醒）都是静态量，任务结束后不清零。上一个任务留了 1 次 curl 失败，下一个任务**第一条** curl 就被判"第二次、不执行"；上一个任务连败 3 次，新任务第一次失败就直接弹"别再换同一种写法"。现在 `Agent.start()` 里统一清零，计数只在本次任务内累计。

### 三、改：网页不回话就说"没回话"，不再返回空串

`jsSync` 超时以前返回 `""`，AI 分不清"网页里没有这个东西"和"网页压根没应答"，往往改写法瞎试。现在超时返回「网页 1.5 秒内没回话：可能正在加载或脚本未注入，先用 `<web/>` 看状态，稍后重试」，空值返回「网页回了空值：元素可能不存在，或侧栏还没展开」。

### 四、新增工具 `‹doctor›`：一条命令看全链路

以前的毛病是卡住以后东查一下西查一下：`‹web/›` 看页面、`‹priv/›` 看通道、`‹panel do="sendcheck"/›` 看发送、`‹rate/›` 看限流、`‹mcp diag/›` 看外部服务，五条命令五轮往返，还常常漏掉关键那条。现在一条 `‹doctor/›` 全给你：

```
=== 蜥蜴 AI 全链路体检 ===
设备 OPPO PCHM00 / Android 9 (SDK 28) / arm64-v8a / 1080x2340
版本 1.41 (141) ｜ 工具 111 个
屏幕 亮着并已解锁
页面 https://…/a/chat/s/xxxx
  脚本版本：141 ｜ sendResult=在
  输入框：有，残留 0 字 ｜ 生成中 否 ｜ 登录页 否 ｜ 发送键 1 个
发送链：｜ 上一条 0 字 ｜ 看门狗 在跑
通道：root 无 ｜ shizuku 可用 ｜ dhizuku 没装
无障碍 已开
限流：模式 均衡 ｜ 今日 12/1200 ｜ 本小时 3/150 ｜ 冷却 否
MCP：2 台，缓存 37 个工具，上次刷新 4 分钟前
存储：App 数据 18MB ｜ 外置可用 21GB ｜ 全文件访问 有
代理：运行中=True 忙=False …
历史：累计 86 次，成功率 91%

结论：
一切正常，可以直接干活。
```

不正常时「结论」按严重程度给可执行动作，例如：

- 无障碍没开 → `<tap>/<type>/<key>/<shot>/<ui>` 全部用不了，让用户去系统无障碍里打开，或先 `<settings name="accessibility"/>` 带他过去；
- 屏幕灭着 / 锁着 → 点击是白点，先 `<wake sec="30"/>`，有密码只能人解；
- 页面没注入 → `<web do="reload"/>`，不行 `<panel do="repair"/>`，再不行重进；
- 停在登录页 → 让用户登录一次；
- 输入框残留 N 字 → `<draft clear="1"/>`，否则和下一条混起来；
- 找不到发送键 → `<panel do="sendcheck"/>` 看候选；
- 还在生成上一条 → 等它吐完或 `<stop/>`；
- 通道不稳（累计≥3 次且失败过半）→ 换通道；
- 没有「所有文件访问」→ /sdcard 读写会失败。

它只读不写：不改配置、不动网页、不发消息，随便跑。整个体检只调一次网页脚本，不拖步数。提示词里也写进了规矩：**连着两步没成，先 `<doctor/>`，别接着猜**。

工具总数 110 → 111，`checktools.py` 报「一致性检查通过」。

### 五、顺手

- `‹panel/›` 的表末尾加一行指向 `<doctor/>`，免得 AI 只看到 panel 就以为那是全部。
- `Doctor` 只调一次 JS（probe + 脚本版本 + sendResult 三合一），原来要三四次、最长四秒多。

## 四十九、1.42

这一版全部来自代码审查，没有一件是"想加就加"：一个把正常结果误判成失败的判据、一个会让只读命令白跑一趟的通道选择、两种 DSML 工具名写法认不出来，以及一个一直缺的"带用户到面板"。

### 一、修：短输出被当成"空输出"

`Exec.emptyish()` 原来把 **trim 后不足 20 个字符**也算空。后果：`cat /sdcard/a.txt` 只有一行 `ok`、`ls /sdcard/x` 只有一个文件名、`getprop` 返回一个短值，全被判定成"这条通道没给出东西"，于是：

- `via="shizuku"` 的调用会触发一次没必要的 fallback，重跑一遍（只读命令无害，但白等一轮，返回里还写着"shizuku 这次没给出东西"，AI 会误以为通道坏了——你截图里那句"shizuku 通道返回了空输出（进程退出码 0）"就是这类误判的来源）；
- `fallback()` 里把 ok 的结果当失败继续找下一条通道。

现在只认真空（`null` 或 trim 为空）与明确的"空输出"字样，短输出就是正常输出。

### 二、新增：只读命令空输出时自动换通道重跑

`emptyish` 修正后还剩一种真情况：`via="shizuku"` 真的什么都没返回（服务端没起、授权没给）。以前只对 `code < 0` 做 fallback，`code == 0` 但输出空就原样返回，AI 只能自己再发一遍。

现在加 `Exec.readonly(cmd)` 白名单判定，**只对只读命令**在空输出时自动走 dhizuku → 普通应用重跑，并在结果里注明换了哪条通道：

```
ls /sdcard            → 只读，会换通道重跑
cat / grep / head / tail / wc / du / df / find / getprop / ps / stat / id / whoami / uname / date / mount / dumpsys / logcat …
mkdir / rm / cp / mv / am / pm / settings / service / 任何带 > 的 → 不换，一次就是一次
```

之所以限死只读，是因为换通道等于**再执行一遍**：写操作重跑会出双份副作用（建两个目录、删两次），绝对不能自动做。

### 三、修：`/system/bin/ls` 这种绝对路径认不出

只读判定取命令行首词，原来用 `indexOf('/') > 0` 截取文件名，`/system/bin/ls` 的第一个斜杠在下标 0，截不出来 → 判成非只读。改成 `>= 0`。

### 四、DSML 两种工具名写法现在都能落地

网页端注入的工具名通常带服务器前缀或点号，AI 照着写就会是 `invoke name="田田蜥蜴/sys.info"` 或 `invoke name="sys.info"`、`invoke name="mem.search"`。以前这几种会变成 `<sys.info/>`、`<mem.search/>` 这种半截标签，`<sys>` / `<mem>` 不是工具名，直接报"不认识的工具名"，AI 只能改口说格式不对。

现在按名字形状判定：

| invoke 名 | 转成 |
|---|---|
| `mcp`（本地工具名） | `‹mcp …/›` |
| `田田蜥蜴/sys.info` | `‹mcp server="田田蜥蜴" tool="sys.info">‹/mcp›` |
| `sys.info` | `‹mcp tool="sys.info"›‹/mcp›`（server 缺就自动补唯一那台） |
| `mem.search` + `parameter name="value">100` | `‹mcp tool="mem.search"›{"value":100}‹/mcp›` |

最后一条是关键：DSML 的参数是扁平 `parameter`，MCP 要 JSON。现在把 `server/tool/name/type/uri` 之外的参数自动拼成 JSON 结体——数值不加引号、布尔保持、字符串转义引号。以前这些参数会被丢在半截标签的属性里，等于调用了个空参数。

本地工具名一个点都没有，所以"带点就当 MCP 工具"不会误伤本地标签。顺带把三处每次都要 `Pattern.compile` 的地方提成静态常量（DSML 标记、属性键值、块边界），每条回复少编译几次正则。

### 五、新增：`‹panel do="open" what="…"/›` 把面板打开给用户

AI 手点不进 App 自己的弹窗，但可以让它出现在用户眼前：

```
‹panel do="open" what="mcp"/›      MCP 服务器面板（让用户填地址口令）
‹panel do="open" what="rate"/›     节奏与限流
‹panel do="open" what="setting"/›  全部设置
‹panel do="open" what="priv"/›     权限与环境
‹panel do="open" what="chats|history|tpl|task|diag|manual|send|keep|more"/›
```

以前 AI 只能说"你去设置里找 MCP"，用户要自己翻三层菜单；现在它一句"我把 MCP 面板打开了，你填一下地址和口令"就能对上。执行时切到界面线程再弹，不会因为后台线程建 UI 崩。

### 六、`checktools.py` 多一条硬校验：文档里不许出现不存在的工具

原来只校验 `NAMES` / `run` / `describe` 三处对齐。现在把 `Docs.java` 与 `Agent.java` 里所有 `‹工具名 ／›` 形式的写法抽出来，跟 `NAMES` 对一遍：

```
工具总数 111
一致性检查通过
```

文档里写了个不存在的工具名（`‹result›`、`‹hint›` 这类占位词已白名单排除），检查直接失败——这类错以前只能靠人读出来，而 AI 照着文档写就一定失败。

### 七、`‹doctor/›` 页面没起来时直接说清楚

以前网页组件还没创建时会落到"脚本没回话"，看着像注入坏了。现在直接报「网页组件没起来」并给出该做什么，不再往下瞎猜。

## 五十、1.43

这一版修的是"AI 明明做对了却被判成失败"，以及它折腾了十几步都没解决的那件事：对方服务器回的是一张登录页。

### 一、结果成败不再全文搜 `meta="error"`

以前判断一步成没成，是拿整段回执 `contains` 匹配 `meta="error"` 这串字。回执正文里只要出现这串字——`grep` 日志、读 `Mcp.java` 源码、看别人的报错——这一步就被判失败，步数照加、连败计数照涨，连到 6 步直接把任务停掉。同一处还有个反向坑：正文里出现 `meta="ok"` 会被当成"界面没变化"，给你加一条并不成立的提示。

现在只读首个 `<result …>` 标签里的 `meta` 值（`Tools.metaOf` / `metaBad` / `metaOk`），正文是什么都不影响判定。桩测试专门造了两条毒样本（正文里写 `meta="error"`、正文里写 `meta="ok"`），都能正确判对。

### 二、MCP 认得"HTTP 200 + 登录页"了

这是你折腾最久的那件事。你的服务端未登录时一律回 200 + HTML 登录页，以前的 `Mcp` 里**一个字都没有**检测 HTML，于是把整张登录页当工具结果交给 AI——它看到 HTML 只能猜，猜 header、猜 query、猜 token，一路烧步数。

现在只要回执正文是网页（`<html>` / `<form>` / `<title>` 之类，且不是 JSON），一律走这条：先在本地/局域网、且这台服务器存过口令的前提下**自动 `GET /login?p=口令` 试一次**（也试 `/login?pw=`、`/login?token=`），cookie 变了就用新 cookie 把原请求重发一遍；还是网页就明确告诉它三件事：用 `<mcp login=…>`、用 `<mcp pw=…>`、用 `<mcp diag="1"/>` 看形态，并说明"我已经试过一次自动登录，别再重复"。公网地址不会自动发口令。

### 三、`<mcp login="/login?p=口令" server="名"/>`

真去登录一次：拼出地址 → 带上现有 cookie 和请求头 → GET → 报 HTTP 码和正文前 240 字 → 报 cookie 有没有变 → 变了就立刻重新列工具。以前这件事只能用 curl 拼，而真机上 curl 可能压根不存在，`-c` 存的 cookie 也进不了 MCP 那条链路。

### 四、cookie 和 token 存到本机了

`NetKit` 的 cookie 罐原来是纯内存，App 一重启就空，AI 每次都得重登（而且它不会）。现在 `eat` 到新 Set-Cookie 就落盘、`setToken` 也落盘，启动时 `NetKit.bind()` 读回来。登录一次长期有效。

### 五、`<doctor fix="1"/>` 会自己动手

`<doctor/>` 原来是纯只读。现在带 `fix="1"`，在体检之后做三件**不需要问人、也不会造成副作用**的事：

1. 有口令、本地、但手上没 cookie 的 MCP 服务器 → 用口令自动登录一次；
2. 报了错的 MCP 服务器 → 重连一次并附结果；
3. 页面丢了 `Tyxy` 脚本 → 重载对话页一次（草稿由 `sweepDraft` 自己保住）。

做完逐条列出"我做了什么、哪件没做成、为什么"。不碰任何会改文件的动作。

### 六、悬浮球位置也能改了

`<setting key="ball.x" value="720"/>`、`ball.y`，改完**立即移动**（不是等重开）。球被拖到屏幕外、点不到的时候，AI 现在能把它拉回来。

### 七、禁止抱怨

提示词里新增一条硬规则：失败只写一次事实（已经在 `<result>` 里了），下一条消息必须是**另一个动作**，不许写"又失败了""不行了""抱歉"这类句子。这是你截图里那句"AI 又向你抱怨不行了"的直接对策——抱怨不产生信息，只烧额度。

### 八、体检里多了 cookie 状态

`pMcp` 现在会列出每台服务器"有 cookie / 没有任何 cookie"。排查鉴权问题时，这一行比看十个错误码快。

## 五十一、1.44

这一版抓到一个"写得出来、解析不了"的真 bug，也补上了手机端最费劲的一件事：回答问题要打字。

### 一、属性值里有 `>` 就整条标签报废

`<type text="a>b"/>` 这条以前必然失败。原因在解析正则：`<(\w+)([^>]*?)/>`，属性值里那个 `>` 被当成了标签结尾，于是这条标签既不成对也不自闭合，落到"标签没闭合"的报错里——AI 看到的是"格式不对"，实际是解析器读不懂。

常见的踩法不止一个：`type text="if (a>b) …"`、`exec` 里写 `>` 重定向（body 里没事，写进属性就坏）、`http url="…?q=a>b"`。现在把"属性段"换成引号感知的 `(?:"[^"]*"|'[^']*'|[^>])`：引号内的 `>` 不再终止标签。桩测试六种写法（双引号/单引号/含 `>`/含 `/`/多标签混合）全过。

### 二、`grep` 没匹配不再被当成"通道坏了"

`grep` 没找到时退出码是 1、输出是空。上一版的自动换通道判据只看"输出为空 + 只读命令"，于是会白白换到 dhizuku 再跑一遍同一个 grep，结果里还写一句"换了通道也是空"——AI 看到这句就开始怀疑权限，方向全歪。

现在 `grep / egrep / fgrep`（以及 `toybox grep`）返回 1 且无输出，直接当"没匹配到"，不换通道、不加噪音。这是正常结果，不是故障。

### 三、`<http>` 拿到网页也不再装看不懂

以前 `<http>` 把对方回的 HTML 原样贴在结果里，AI 只能盯着几百行 `<div>` 猜。现在只要正文是网页（不是以 `{`/`[` 开头），就在结果后面附一条判断：

- 有密码输入框或是 401/403 → "对方要登录，带 `password="口令"` 再发一次，我会自己试 `/login?p=`、`?password=`、`?pw=`、`/api/login`、`/?p=`、`/auth` 并保存 cookie"；
- 不像登录页 → "这个地址不是数据接口，或者接口挂在别的子路径，别拿这份 HTML 当结果分析，先确认地址"。

### 四、MCP 自动登录改用 `NetKit.touch` 全套

上一版 `Mcp.autoLogin` 自己写了 3 条登录路径。`<http>` 早就有一套更全的（6 种路径 + 从响应里 `digToken` 提 token）。现在 `autoLogin` 直接复用那一套，并且判成功不只看 cookie，token 变了也算——有些自建服务只认 Bearer。

### 五、`<ask opts="A|B|C">` 点一下就回答

手机上让人打字回答问题，比点按钮慢十倍。现在 `<ask opts="A|B|C">要选哪个？</ask>` 弹的是按钮列表（最多 4 项，超过只取前 4），点中哪项，回执就是那项的原文：

```
<result tool="ask" meta="">用户回答：局域网地址</result>
```

"都不对"或取消 = 用户没选，回执按跳过处理，提示 AI 换更保守的做法。不写 `opts` 就还是原来的输入框。

### 六、`htmlish` 只看前 4096 字

原来对整段正文 `toLowerCase()`，遇到几 MB 的 HTML 白复制一遍。现在先截前 4096 字再判，判断照样准（`<html>` / `<form>` / `<title>` 不会藏到 4000 字以后）。

### 七、文档和两套提示词同步

`<ask>` 的按钮写法、`<mcp login>`、`<doctor fix="1"/>`、`"HTTP 200 + 登录页用 login 不用猜 header"` 这两套提示词（简版和完整说明书）里都写了。完整版以前缺"禁止抱怨"和按钮提问，切到完整说明书模式规则就丢了，现在两边一致。

## 五十二、1.45

这一版是往"别人家的网页"和"跑不完的命令"两头补：注入层以前只对 DeepSeek 那一套类名有效，遇上异类页面就崩；长命令以前只能干等或被 25 秒砍掉。

### 一、`<input>` 上会抛 Illegal invocation

`setValue` 不管元素是 `TEXTAREA` 还是 `INPUT`，都拿 `HTMLTextAreaElement.prototype` 的 `value` setter 去设。在 `INPUT` 上调 textarea 的 setter，Chrome 内核会直接抛 `Illegal invocation`——而这段没有 try/catch，异常一路冒到 `typeText`，表现就是"输入失败"，还看不出为什么。

现在按 `tagName` 选对 prototype，并且加了二级兜底（descriptor 拿不到或调用失败就退回 `el.value = v`）。

### 二、React 受控输入框改了值却不认

DeepSeek 这类站点的输入框是 React 受控组件。直接改 `value` 再派发 `input`，React 内部记着"上一次的值"和现在一样，于是当作没变化，**文字上屏了但发送键还是灰的**。

标准解法是先把 React 的 `_valueTracker` 记录的旧值清掉，再设新值，再派发事件。现在 `nativeSet` 一开始就做这件事；`input` 事件也优先用 `InputEvent`（带 `inputType`），老环境退回 `Event`。

### 三、输入框不再"选第一个"

原来按文档顺序取第一个可见 `textarea`。页面里只要还有第二个文本域（重命名、搜索框、侧栏草稿），就可能抓错，`clearInput` 会去清别人的框。

现在把所有 `textarea / [contenteditable=true] / [role=textbox]` 一起收集，按**位置最靠下**（对话输入框几乎总在底部）优先、同一高度带内取面积最大来选；都不合适才退回第一个 `textarea`。这条对换站点最有用。

### 四、`<exec bg="1">` 后台跑

跑服务、起本地 HTTP、`logcat`、`sleep` 循环，以前要么被 25 秒超时砍掉（结果是一句"超时了"，AI 以为失败），要么只能把 timeout 加到 300 秒干等。

现在 `<exec bg="1">命令</exec>` 立刻返回，带 pid（`started_pid=12345`），输出丢 `/dev/null`。回执里写清三件事：这条只代表进程起来了、不代表跑成功；要看结果让它自己把日志写进文件再读；要停用 `pkill -f 关键字`。

### 五、`<help>` 和 `<mcp list>` 不再被 3000 字砍一半

工具表和 MCP 工具清单以前都走默认 3000 字上限。工具 111 个、清单长一点就截断，AI 只看到前半截，于是"以为没有那个工具"或者"名字记不全"。现在这两处单独放宽到 9000 / 12000 字，正文照旧压缩。

## 五十三、1.46

这一版只干一件事：把"说明书教的写法"和"执行器认的写法"对齐，顺带把结果卡的显示残渣清掉。

### 一、结果卡正文首行残留 `tool="exec" >`

`cleanRes` 剥 `<result>` 头用的是 `replace("<result","")` 再配一条只认纯字母的正则 `meta="[a-zA-Z]+"`。碰上 `meta="error exit=0 via=app"`（带空格、等号、数字）就**一条都剥不掉**，标签尾巴原样留在正文第一行，看起来就像 AI 发了个畸形标签。

现在改成整段剥：`<result\b[^>]*>` 把开标签连同所有属性一起吃干净，闭标签单独剥。

### 二、手册把 `<result tool="…">` 当例子教 AI

`Docs` 里那句"结果是 ‹result tool="名字" meta="..."›正文‹/result›"，形态太像可模仿的标签，AI 学过去就写出 `<exec tool="exec"></exec>`——正文是空的，于是报"exec 里没有命令"。

现在补了一句：这条是 App 发给它看的，它永远不要自己写 `result`，也不要给自己的标签加 `tool="名字"`。启动提示词里也加了同样的禁令。

### 三、`<exec cmd="…">` 这种写法以前直接判空

AI 有时把命令塞进属性（`cmd=` / `command=` / `args=` / `script=` / `code=`），或画蛇添足写 `<exec tool="exec">ls</exec>`。前者被判"没有命令"，后者白跑一趟。

现在这五种属性都能当命令用。真为空时会点名说："你这条写的是 `tool="exec"`，这个是多余的——标签名已经是 exec，正文才是命令。"

### 四、AI 照抄手册的 ‹单书名号› 会解析不出来

手册一直用 `‹exec›命令‹/exec›` 这种**单书名号**写示例，这是故意的（防示例被当成真调用）。但 AI 有时会原样照抄，而解析器只认真尖括号。

现在的做法不是无脑全转，而是**只在整条消息基本就是一段标签时**才当兜底重试：把 `‹›` 换成 `<>` 再解析一遍，且要求标签之外的剩余文字不超过 12 个字。这样 AI 真要调用时能跑通，它在正文里引用手册说明（通常前后都带解释）也不会被误触发。

### 五、新增 `<doctor what="doc"/>` 手册自检

把手册里所有 `‹标签›` 示例抽出来，换成真尖括号喂给同一个解析器，逐条核对"能不能解析出唯一且同名的工具"。现在跑出 **156 条全通过**——这是"说明书写法 = 执行器写法"的可验证证据，以后再改手册，跑一次就知道有没有教错。

它同时挂在全链路体检末尾，`<doctor/>` 就能看到这一行。

### 六、解析失败时直接给正确示例

以前报"标签没写完整"只给格式说明。现在会从错误里认出那个工具名，把手册里它的第一条真实写法附在后面（最多 260 字），AI 一次就能改对，不用来回猜。

### 七、发送键候选里混进了侧栏工具栏图标

真机反馈："点了 2 个候选按钮又试了回车，消息仍留在输入框……候选：ds-button ds-button-iconLabelTertiary"。`candidates()` 只按位置筛，`iconLabelTertiary` 这种带图标标签的工具按钮只要 x/y 落在输入框附近就会被当发送键，点了当然没反应。

现在类名命中 `iconLabelTertiary / sidebar / toolbar / navItem / menuItem` 且文案里没有"发送"的直接排除。关键字兜底也加了硬门槛：不含发送类关键字的一律不返回，宁可走回车，也不瞎点。

### 八、发送彻底失败时的话能照着做

原来的"页面可能改版或被拦"等于没说。现在给三条具体动作：点右上「网页」看一眼发送键长什么样 / 发 `<doctor fix="1"/>` 自修一次 / 把它的 class 前几个词告诉我就行。

## 五十四、1.47

这一版加了三块新能力（条件等待、MCP 重启、停网页生成），并把"AI 引用示例会被当成真调用"这个老坑彻底堵上。

### 一、代码块和反引号包住的标签会被真的执行

`stripFences` / `stripTicks` 原来的逻辑是：块里只要出现过像标签的东西，就把块内容**原样吐回主串**。于是 AI 在长篇解释里写一句「` <exec>ls</exec> ` 这个标签是这样用的」，解析器照样认出来并执行。

现在按"这条消息到底是不是在发指令"来判：去掉所有代码块和反引号之后，**剩下的正文不超过 30 字**才保留块内容（AI 习惯把调用包进代码块，这种照常执行）；正文超过 30 字就当引用，整块丢掉。实测两种形态都走了对的路。

启动提示词也补了一句：真要调用时直接发裸标签，别包代码块、别加反引号——包着的一律按引用处理。

### 二、`<waitfor>` 从"等界面"扩成"等任何事"

以前只能等文字出现／消失、等应用到前台。等文件生成、等服务起来、等进程退出，只能自己 `sleep` 加反复轮询，烧回合还不准。

现在四条新条件，都带 `gone="1"` 反向：

- `file="/sdcard/out.mp4"` 等文件出现
- `port="8080"` 等本地端口可连（直连探测，不依赖 shell）
- `proc="com.tencent.mm"` 等进程在跑（pidof，失败退 ps grep）
- `http="http://127.0.0.1:47830/"` 等 HTTP 返回 2xx/3xx

超时上限 120000 毫秒。超时文案不再只报"超时"，会带上轮询次数和下一步该看什么（文件路径对不对、真在听哪些端口）。

### 三、`<mcp restart="…">` 重启 MCP

`refresh` 是重握手，缓存里的旧工具表还留着。服务器自己重启过、工具大改过的时候，光重握手会把过期工具名带进来。

`restart` 先摘缓存再重连：`<mcp restart="1"/>` 全部，`<mcp restart="服务器名"/>` 单台，单台还会顺带报一次它的地址、工具数、cookie 状态和上次错误。

### 四、`quick` 进设置项

快捷指令以前只能在界面上改。现在 `<setting key="quick" value="…|…|…"/>`（竖线或换行分隔，最多 12 条），读回来用 `<setting key="quick"/>`。设置项从 24 项变 25 项。

### 五、`<panel do="stopgen"/>` 让网页停下

网页答跑偏了、或者你要接手改口，以前没办法让它立刻停，只能干等它写完。

现在调页面里的停止生成键，回执会告诉你两件事：脚本找没找到停止键、页面还在不在生成。还在生成就说明没点到真按钮，可以 `<web do="probe"/>` 看现场，或者让用户手按一下。

### 六、连败有三道闸，第十次会自己停手

原来第 3 次给五条出路、之后每 5 次提醒一句，但没有终点。

现在加了两道：**第 6 次**强制要求换东西（换通道／换工具／换信息来源，再发同一种写法结果不会变）；**第 10 次**直接停手，把 `res` 照常发给 AI 让它收尾，同时给你一条系统消息说清停在哪，并给出「点继续」「发对话」「`<doctor/>` 体检」三条路。

停手时 `failRun`／`lastSig`／`sigBad` 全部清零，点继续就能干净重来，不会一上来又被判连败。

## 五十五、1.48

这一版只干一件事：**把"教程怎么写"和"真跑的时候怎么认"对齐**，顺手把历史记录改成能挑条数、能落到 Download。

### 一、DSML 那块认不出来的老毛病

网页端的模型习惯用 `DSML` 包一层再发调用：`<||DSML||calls>` → `<||DSML||invoke name="exec">` → `<||DSML||parameter name="command">…</||DSML||parameter>`。

它写的时候会在标记里塞空格、少写一根竖线：`< || DSML || calls>`、`<||DSML||/invoke>`。旧版只认最规整的那一种，于是一整块被当**纯文本**放过，命令根本没进正文——表现就是界面上 `✓ 执行命令：` 后面空着，或者报"exec 里没有命令"。

现在解析前先做一次归一化：`<`、`/`、竖线的数量、任意位置的空白，全部压成标准形式，再往下走。

### 二、`parameter` 里的命令原样保留

`command` 这个参数以前被当普通属性处理：值里的双引号换成单引号、换行换成空格。结果 `echo -n "$p"` 变成 `echo -n '$p'`（变量不展开），多行脚本被拼成一行（带 `#` 注释的整段语义直接坏掉）。

现在 `body`／`command`／`cmd`／`script`／`code`／`args`／`content`／`input`／`stdin` 这几个名字一律按**正文**收：引号、`$变量`、真实换行，一个字节都不动。

### 三、启动提示词不再叫 AI"忽略 DSML"

以前提示词写的是「网页注入的那套 DSML 不要用」。问题在于网页端的模型改不掉这个习惯，它照着提示词想写裸标签，实际吐出来的还是 DSML，两边对不上。

现在改成**两种写法都认**，并把 DSML 的完整模板和参数名清单直接写进提示词：`command`／`cmd`／`script`／`code`／`args`／`content`／`body`／`input`／`stdin`，命令放这几个里都行。

### 四、手册自检从"认得出"升级成"参数对不对"

`<doctor what="doc"/>` 以前只查文档里的示例能不能被解析成对应工具名。现在连参数一起查：`exec` 的正文不能空，`read` 要有 `path`，`http` 要有 `url`，`tap` 要有坐标或文字。

**158 条示例全部通过**，其中专门跳过了 `…` 这类占位符。这条自检是硬约束：文档以后要是写了个跑不通的写法，自检会当场点出来。

### 五、导入能只捞最后 N 条

进「历史」→「导入备份」选完文件，先问一句要多少：全部／最后 100／200／500／1000 条（每个对话各取自己的尾段）。备份几万条的时候只往回捞最近一段，不用等半天。

命令行这边一样：`<history do="import" path="…" last="200"/>`。

### 六、导出落到 Download 下的专用文件夹

以前导出先试 `/sdcard/Download`，写不进去就退到 `Android/data/com.tyxy.agent/files`——那地方文件管理器默认还看不到，所以你觉得"怎么塞进私有目录了"。

现在统一落到 **`/sdcard/Download/蜥蜴AI数据/`**：文件管理器 → 内部存储 → Download → 蜥蜴AI数据，能直接拷到电脑、能直接分享。只有这个目录确实不可写，才继续往后退。

备份也加条数：`<history do="backup" last="200"/>`，文件名会带「末200」，一眼看出是哪份。Markdown 存档 `save="1"` 也进了这个目录。

### 七、投递卡死不再干等 55 秒，也不再砍掉正在生成的回答

发送后的回执靠页面里的进度上报。以前只要回执一直是 `running` 就死等，等到上限才动手；而且"恢复"的第一步是**停生成**——如果消息其实已经发出去了、AI 正在回话，这一停就把回答砍了，接着重发，越修越乱。

现在：

- 页面 25 秒没有任何进度推进，才认定卡住（有推进就继续等，长文本打字不会再被误判）；
- 回执含糊时先问一句"这段字是不是已经出现在对话里了"，在，就算发出去了，直接收工；
- 恢复流程里**去掉了停生成**，只清输入框、重挂脚本、重发，不碰页面正在写的东西。

## 五十六、1.49

1.48 把语法对齐了，这一版专治"用起来别扭"的几处细节。

### 一、`只导最后 N 条` 真的只导 N 条了

`toMd` 里原本还有一道**字符预算**（默认 2 万字），它从尾部往前累加，一旦超预算就把起点往后推。问题在于它**无条件覆盖**前面按条数算好的起点——你说"最后 200 条"，实际可能只给了 80 条，而且没有任何提示。

现在两道上限取**更保守**的那个（条数和字数都满足才导），并把 `max` 开放出来：`<history do="md" max="200000"/>`，最多 200 万字。

### 二、界面里"一个字一行"的畸形文本会被折叠

有些情况下网页那边吐出来的 DSML 长这样：

```
p
":
;
c
u
r
l
```

每个字符占一行。执行那边不受影响（正文按字节收），但界面上看着像出错了，翻起来也难受。

`chatAdd` 进来先过一遍 `foldVert`：**连续 8 行以上、每行不超过 2 个字符**才会被合并成一串，正常的多行命令（每行一条）完全不动。存档里存的也是折叠后的版本，导出的 Markdown 干净了。

### 三、存档终于能管了

以前只能"备份全部 / 导入 / 复制"，不知道自己到底存了多少、哪个占地方。

新增三个：

- `<history do="stat"/>` —— 每个对话多少条、多少字、从什么时候到什么时候、占多大，末尾给存档目录和导出目录；这就是拿 `key` 的地方。
- `<history do="del" key="1" confirm="1"/>` —— 删某个对话的本机存档。不写 `confirm` 只回一句怎么删，不动手。
- `<history do="md" key="1"/>` / `<history do="backup" key="1"/>` —— 只导/只备份某一个对话。

界面上「历史记录」菜单也多了三项：**存档总览**、**删掉某个对话的本机存档**、**打开数据文件夹**。条数统计放后台跑，几千条也不会卡界面。

### 四、手册自检涨到 162 条

新增的 `stat`／`del`／`key` 定向导出几条示例都在自检范围里，全绿——文档写什么，执行器就认什么，这条不变。

## 五十七、1.50

两个新东西，都是"把手机里的东西拿出来"这条线上的。

### 一、`<serve>` 局域网文件柜

手机上直接起一个 HTTP 服务，电脑浏览器打开地址就能看目录、点着下载。同一个 Wi-Fi 就行，不经过任何网盘、不要账号、不用装客户端。

- `<serve do="start" port="8848" dir="/sdcard/Download/蜥蜴AI数据"/>` → 返回 `http://手机IP:8848/`
- `<serve do="status"/>` 看还在不在、处理了几个请求；`<serve do="stop"/>` 关掉
- 端口不写默认 8848，被占了自动往后找 12 个
- 电脑往手机传：`curl -T 文件名 "http://手机IP:8848/u?p=文件名"`

页面是深色列表，目录优先、带大小和修改时间，中文文件名不会乱码。安全上只允许访问 `dir` 底下的东西，`../` 一律挡掉。

界面上也进了「历史记录 → 局域网文件柜」，三种范围可选：只分享导出的数据目录 / 整个 Download / 整个内部存储。

**做的时候踩了个坑**：一开始用 `BufferedReader` 读请求头，它会预读把 body 的一部分吞进字符缓冲，再拿 `BufferedInputStream` 读 body 就错位了——PUT 上传直接卡死。改成手写字节级读头（读到 `\r\n\r\n` 为止），并且补了 chunked 解析，没 `Content-Length` 也不至于挂住客户端。

### 二、剪贴板历史

以前只有 `<clip/>` 读当前、`<clip set="1">` 写进去。问题是"刚才复制的那个"过一会儿就找不回来。

- `<clip hist="20"/>` —— 最近复制过什么，每行带编号、字数、内容摘要（换行显示成 ⏎），最多留 60 条
- `<clip get="3"/>` —— 把第 3 条放回剪贴板

记录是双路的：我在前台注册了系统剪贴板变化监听，你在别处复制也会记；同时 `clip set`、复制对话、复制路径这些动作直接落一条，不怕监听漏掉。有去重（同一条不会连着记两遍），移动端内存里最多 60 条，存在本软件私有目录的一个小文件里。

系统限制照实说：安卓 10 以上**后台读不到剪贴板**，所以只有本软件在前台时发生的变化才记得到。

### 三、顺手修的

- 「打开数据文件夹」原来打开的是存储根目录，现在用精确的 document URI 直接落到 `Download/蜥蜴AI数据`，不行就退回复制路径。
- 手册自检 → 165 条，`serve` / `clip hist` / `clip get` 都在里面。

---

## 五十八、1.51

这一版全在「多站点」上：换一个网页 AI，历史不能丢；换了以后还得能把旧上下文带过去；聊长了也不能卡。

### 一、存档改成「站点_会话号」，换站点不再互相顶掉

以前存档的 key 只认 DeepSeek 的 `/a/chat/s/` 这一段，别的站点解析出来是空，全都挤进同一个文件里，看起来就像"换了豆包，之前跟 DeepSeek 聊的全没了"。

现在 `Site.keyOf()` 按站点解析会话号：

- DeepSeek `chat.deepseek.com/a/chat/s/abc` → `ds_abc`
- 豆包 `www.doubao.com/chat/7481234…` → `db_7481234…`
- Kimi `/chat/ctAbC…` → `km_ctAbC…`
- 通义 `?sessionId=` → `ty_…`，智谱 `?conversationId=` → `zp_…`
- 元宝 `/chat/xxx/yyy` → `yb_yyy`，ChatGPT `/c/<uuid>` → `gpt_…`，Claude `/chat/<uuid>` → `cl_…`，Gemini `/app/<id>` → `gm_…`

首页、分享页返回空（不存档），一次对话一个文件，井水不犯河水。装上新版第一次启动会把老的无前缀存档自动补成 `ds_`，以前聊的不会消失。

### 二、换站点续接：把旧历史分段灌进新站点

「历史记录」里多了一项 **换站点续接**：列出本机所有存档（哪个站点、多少条、最后说话时间），点一条，选"全部 / 最后 500 / 200 / 100 条"，按 2000 字一段依次打进网页输入框发出去，段间按你的节奏设置停顿。工具侧同样能用：

- `<site do="keys"/>` 按站点列存档拿 key
- `<history do="push" key="db_7480000" last="200" per="2000"/>` 把这一段灌到当前页面

配套工具：`<site do="open" name="豆包"/>` 切站点、`<site do="list"/>` 列内置站点（10 个）、`<site do="login"/>` 打开登录页、`<site do="probe"/>` 探当前站点、`<site do="forget"/>` 忘掉重学。

### 三、聊天区虚拟滚动 + 右侧拖动条

以前是每来一条就 `addView`，超过 60 个还把最上面的直接删掉，往上翻只能一点点滚，长对话必卡。

现在只渲染窗口内的一段（默认最后 80 条，最多同时 240 个 View）：

- 顶部一条 **「↑ 更早的 N 条 · 点这里加载」**，点一下往前翻 80 条
- 底部对称一条 **「↓ 后面还有 N 条 · 点这里往下」**，回看历史时用
- 右侧一根竖条，**按住拖动**直接跳到任意位置（按比例定位，跟微信那种一样），滑块长度就是当前窗口占全部的比例
- 新消息只有在"你正看着末尾"才会追加；在回看历史时不打断你，只在底部条上把数字 +1

存档上限也放宽了：单文件从 900KB / 留 200 行改成 8MB / 留 40000 行，聊得再多也不会被悄悄砍掉大半。

### 四、每站点自己学输入框和发送键

豆包、智谱、元宝、Kimi 的输入框和发送键长得都不一样，硬写一套选择器必然有一半站点用不了。这一版换成"先探、再记"：

- 第一次在某站点发成功后，把命中的输入框 / 发送键的稳定特征（id → data-testid → aria-label → tag.class）记进这一站的 localStorage，下次优先用
- 记错了、页面改版了：`<site do="forget"/>` 清掉重学，或点「站点适配 → 忘掉重学」
- `<site do="probe"/>` 一眼看清单前站点：输入框有没有、能不能写、发送键有没有、是不是停在登录页、是不是正在生成

### 五、多账号空间（一套 cookie + 网页存储）

同一个站点有两个号，不用反复退登：

- 「账号空间 → 把现在的登录态存成新空间」：抓所有内置站点的 cookie + 当前站点的 localStorage，存成一个 JSON
- 点某个空间就切过去：清掉现有 cookie、写入这一套、重载页面、再把 localStorage 还回去
- 登录态在 cookie 里最稳，localStorage 主要补 UI 和部分 token，所以两样都存

说明白的地方：本机对话存档**不跟着分**，切空间不影响历史；切完还显示没登录就刷新一次或重登一下，再点「存成空间」覆盖。

### 六、按站点看用量

「历史记录 → 按站点看用量」：每个站点多少个对话、多少条、多少字、最后说话时间，末尾给最近这个对话的条数与字数，并按 1 字≈1.6 token 粗估上下文长度。

缓存命中率、剩余额度这些只有各站自己的网页上有，本机拿不到，不编数字——面板里直接写清楚这一点。

### 七、要连外网的站点会提示

ChatGPT / Claude / Gemini / xAI(Grok) / Perplexity / Copilot 在国内直连打不开。切到这些站点、或探测发现输入框为空时，会直接提示"要先开代理，不是软件坏了"，不再让你对着白屏猜。

---

## 五十九、1.52：每站点的功能都能点，站点结构按站固化

### 一、站点预置引擎（不再全靠现场学）

上一版是"第一次发成功就记住"，第一跳仍然要现场摸。这一版内置了一张预置表，按域名后缀匹配，命中就直接用，不用再摸：

| 站点 | 输入框 | 发送键 | 模式/模型入口 | 附件 |
| --- | --- | --- | --- | --- |
| 豆包 doubao.com | `chat_input_input` 里的 tiptap | 输入区右侧（按 aria 发送） | `chat_input_action_mode` / `chat_input_action_model` | `upload_file_button` |
| 腾讯元宝 yuanbao.tencent.com | `div.ql-editor` | `div[aria-label="发送"]`（空输入带 SendButton_disabled） | `[aria-label="切换模型"]` | `[aria-label="添加"]` |
| 智谱清言 chatglm.cn | `textarea.el-textarea__inner` | `button.send-button`（空输入带 send-button--disabled） | `button.think-mode-button` / `.mode-switch__item` | `[aria-label="添加"]` |

DeepSeek、Kimi、通义、文心、ChatGPT、Claude、Gemini、Grok 也各有一组候选选择器，命不中就自动退回原来的通用扫描，不会因为预置写错反而变差。

优先级：**这一站记住过的 → 预置表 → 通用扫描**。前两级命中都会顺手写回这一站的记忆，下次更快。

### 二、扫出这一页的所有功能，按名字直接点

这是这一版最实用的一块。各站点把功能塞在完全不同的位置，逐个硬写等于永远写不完，所以改成"现场扫"：

- `<site do="feats"/>`：扫输入区工具条、已展开的菜单、工具类按钮，去重后列成编号清单。元宝的 AI 生图 / AI 生视频 / 深度研究 / PPT 生成 / 写作 / 解题 / 数据分析 / 金融理财 / 个人计划 / 旅游计划 / 饮食助手，豆包的技能栏、附件、模式、模型，智谱的插件 / 分组 / 语音 / 对话任务，扫出来的就是你看到的那些。
- `<site do="tap" name="深度思考"/>`：按名字点。先在本层直找；找不到就把对应的下拉（模式/模型/工具）展开，再在弹层里按文字找子项点下去。名字写一部分也能匹配。
- 返回结果会带点击前后的状态，比如 `clicked [深度思考 深入推理，分析复杂问题(Flash)] ? -> ?`，点没点上一眼看得出来。

面板上也给了入口：「站点适配 → 扫这一页的所有功能 / 点某个功能」，点一下弹清单，选一个就替你点，不用记命令。

### 三、开关不再是"找到就点"

以前 `<site do="toggle">` 只在当前层找同名元素，找不到就报 not-found。像元宝的「深度思考」、智谱的模型档位，都藏在「切换模型」这个下拉里，当前层根本没有。

现在分两步：先直找；找不到就自动展开对应的下拉（按关键词判断该展开模式还是模型），等 500ms 再在弹层里按 `menuitemradio / menuitem / option` 这些语义角色挑最像的那一项点下去，最后把前后状态一起回报。

### 四、修了一个探不到站点信息的真 bug

上一版 `probe` 在导出对象里写了两次，后一个把前一个整个盖掉，结果 `<site do="probe"/>` 拿到的是精简版：没有站点名、没有登录态、没有"这一站记住过什么"。现在合成一个，字段是全的，另外加了四个新字段：

- `preset`：这一站命中了哪条预置（空表示没有预置，纯靠现场扫描）
- `modeText`：当前模式，比如「快速回答」「GLM-5.3-Flash 快速」「对话」
- `modeSel` / `modelSel`：模式和模型入口的选择器，方便判断下拉在不在
- `attach`：附件按钮在不在

### 五、站点清单补齐

内置站点从 10 个扩到 15 条域名映射：豆包、DeepSeek、Kimi（kimi.com 与 moonshot.cn 两条）、通义（tongyi.aliyun.com 与 tongyi.com）、腾讯元宝、智谱清言、文心（chat.baidu.com 与旧的 yiyan.baidu.com）、ChatGPT、Claude、Gemini、Grok（grok.com 与 x.ai）。要求外网的站点在探测和切换时都会提示先开代理。

### 六、云端抓结构这件事的实测结论（不吹）

想省事的话可以让云端浏览器代抓，但实测有硬限制，写在这里免得以后再踩：

- 豆包、腾讯元宝在云端浏览器里能直接拿到完整结构（元宝已是登录态，豆包能看到自己的项目列表）
- 智谱会跳到阿里云滑块。程序拖拽必被判「验证失败，请刷新」，刷新后再拖还是失败，TraceID 都不变——它记的是环境指纹，不是手速
- **一旦要人工过滑块，绝不能一边注入一边让用户操作**，两边抢同一个页面必然失败。正确做法是彻底停手，把页面独占交出去，用户弄完再回来只读

所以站点结构最终以手机上的 `probe` / `feats` 为准，云端抓取只当辅助。

---

## 六十、1.53：拖动条修好、切站点真能切换了、站点扩到 25 个

### 一、右侧拖动条三个毛病一起修

上一版的拖动条有硬伤，这一版全部改掉：

| 毛病 | 原因 | 现在 |
| --- | --- | --- |
| 方向是反的 | 绘制时用 `1-pos`，拖动换算也用 `1-r`，两头各反一次，看着就是"越往下越往回" | 位置和拖动换算统一，上=最早、下=最新 |
| 拖到最底停不下来 | 拖到底算出来的起点是 0（跑到最顶），永远到不了最新 | 拖到底就是"最后 80 条"，且松手后直接滚到消息末尾 |
| 拖起来很卡 | 手指每移动一像素就重建一遍视图（最多 240 条），等于边拖边重画整个聊天区 | 拖动时只移动滑块、刷新自己那一条，**松手才重建一次**；拖动中用小气泡提示"第 120 / 500 条" |

顺带把可拖区域从 24dp 加宽到 30dp，滑块最小高度提到 36dp，同时显示条数比例不再随时间变大变小（窗口固定 80 条，滑块长度稳定）。

### 二、"切换站点没反应"——两个真 bug

**第一个：换站点写进去了，但页面还是照着旧地址打开。**

配置里的首页改了、也存了，可 `Site.home()` 有一层进程内缓存，切站点时没清。于是后面 `loadUrl(Site.home(...))` 拿到的还是原来那个站，看起来就是点了等于没点。现在切换统一走一个入口 `switchSite()`：写配置、清缓存、清"上次对话"、停掉正在加载、再打开，并且立刻提示"正在打开 XX"。

**第二个：菜单里有几项点了没动作。**

`actName()`（负责给菜单项取名）里混进了一段本该属于 `settingAct()`（负责执行）的代码：id 28/29/30/31 在这四个分支里直接开始干活、却没返回值。结果是——打开「运行与诊断」菜单时会莫名弹出发送体检面板，而这四项点下去反而什么都不做。

现在两边彻底分开：`actName` 只取名、`settingAct` 只执行。另加了一道自检，逐项核对 0–33 每个菜单项**既有名字也有动作**，现在是全对齐、无遗漏、无重复。

### 三、内置站点从 10 个扩到 25 个

国内：DeepSeek、豆包、Kimi、通义、腾讯元宝、智谱清言、文心一言、千问、腾讯混元、纳米AI、天工、MiniMax、阶跃跃问、知乎直答、夸克、讯飞星火、商量。

国外（要代理）：ChatGPT、Claude、Gemini、Grok、Perplexity、Copilot、Poe、Mistral。

每个站点现在支持三种域名写法（主域名 + 别名），比如 Kimi 认 `kimi.moonshot.cn` 和 `kimi.com`、通义认 `tongyi.com` 和 `tongyi.aliyun.com`、Grok 认 `grok.com` 和 `x.ai`、智谱认 `chatglm.cn`、`z.ai` 和老域名。别名对上同一个站，历史存档就不会被拆成两份。

预置表也同步扩到 29 条，每条都有输入框、发送键、模式/模型入口、附件、新对话、会话列表和常用功能名的候选选择器。

### 四、发送键多一层"按位置认"

有几类站点的发送键既没有 aria-label，也没有稳定的 class（就是个带 svg 的空 div）。以前这种只能报"找不到发送键"。现在多了最后一层：以输入框为基准，找它右侧、纵向大致平齐、尺寸在 14–90 像素之间的那个小按钮，取最近的一个当发送键。这类站点也能发了。

### 五、功能清单更懂顺序，开不了的开关会自动换招

- 扫出来的功能清单，现在按"离输入框多近"排序，也就是常用功能排前面，不用在几十项里翻
- 名字点了找不到、下拉也展不开时，会再试一次"直接点那个模式按钮本身"（有些站点是点一下换一个，不给下拉），返回里会写 `cycled [...] -> 新状态`

### 六、代码按职责拆开了

一直是一个 12000 多行的 `MainActivity` 承担全部界面逻辑，改一处要找半天。这一版开始按"能独立就独立"的方式拆：

- `ChatJumpView`：右侧拖动条整条独立出去，自己管绘制、拖动、位置提示，只通过 `Host` 接口问外面三件事（总条数、当前起点、窗口多大）和报两件事（拖到哪了、在哪松手）。以后调手感只动这一个文件
- `SiteSelfCheck`：站点清单自检独立成类，检查代号重复、域名重复、别名不合法、首页不是 https，并自动生成"哪些站要外网 / 哪些国内直连"的文案，面板上不再手写站点名单（名单只有一份，改了代码文案跟着变）
- `Site`：站点规格的唯一来源（名称、首页、代号、别名、要不要代理、网址到存档 key 的解析），所有切站点、分存档、判外网都走它

结构往这个方向继续走：一个域一个类，类的内部只管自己的事，跨域只走接口。这样以后加站点、调交互、改存档格式，都不用再碰那个大文件。

## 六十一、1.54

### 一、AI 回了话却不显示：取回复的写死选择器

`lastReply()` 里只有一条 `.ds-markdown.ds-assistant-message-main-content`，这是 DeepSeek 专用的。换到文心一言、豆包、Kimi、智谱这些站，页面上回答已经整段渲染出来了，这个查询返回空集，`lastState()` 里的 `t` 就是空串，`pollReply` 判定没有新内容，于是不出气泡、也不进 Agent 的回复处理，看起来就是"对方说话了、软件装死"。

改成三层查找，`replyPool()` 按顺序试：

1. 这一站在 localStorage 里记住过的回复选择器（`learn.reply`，按 `location.host` 分站存）
2. 预置表里给这一站配的 `reply` 字段
3. 内置候选表 `REPLY_SEL`：`.ds-markdown`、`[data-testid="message_text_content"]`、`[class*="markdown-body"]`、`[class*="hyc-content"]`、`[class*="agent-chat__bubble"]`、`[class*="chat-bubble"]`、`[class*="message-content"]`、`[class*="assistant-message"]`、`[class*="answer-content"]`、`[class*="reply-content"]`、`[class*="markdown"]`

第三层命中时调 `learnStr('reply', sel)` 写回记忆，下次直接走第一层。仍取不到才降到 `guessReply()`：在 `[role=log]`、`[class*="chat"]`、`[class*="conversation"]`、`main`、`body` 依次找，取"自身正文占父级 60% 以上、长度 12–2600、子节点不超过 14 个"的最长块，越靠后越优先。

顺带把 `generating()` 的扫描范围从 `[role=button],button` 扩到 `[class*="stop"]`、`[class*="abort"]`，并补上"停止回答""stop responding"两种文案——DeepSeek 和文心的停止生成都不是 button，是带图标的 div，以前判断不出它正在生成。

### 二、每站的开关表：通用引擎 + 专业引擎

预置表每条新增 `tog` 字段，声明这一站有哪些可切换的开关，以及每个开关在页面上的文字关键词。`togs()` 返回 `[{n: 显示名, k: 关键词, on: 开没开}]`，`on` 由 `togOn(k)` 读 `aria-pressed` / `aria-checked`，没有 aria 就看 class 里有没有 `selected` / `active`。

已实测或有把握的六条：

- DeepSeek：`深度思考`、`智能搜索`。云端实测：开关类名 `f79352dc ds-toggle-button ds-toggle-button--m`，选中时追加 `ds-toggle-button--selected`，`aria-pressed` 同步为 true/false；默认智能搜索开、深度思考关
- 腾讯元宝：快速回答 / 深度思考 / 专家模式，加 AI 生图、深度研究、PPT 生成（实测都在「切换模型」「工具」两个 aria-label 下拉里，角色是 menuitemradio / menuitem）
- 智谱清言：GLM-5.3、GLM-5.3-Flash 两个模型，加思考强度的快速 / 深度 / 极致（实测模型按钮是 `think-mode-button`，子菜单父级文案是「思考强度」，带 `.sender-think-sub-menu__check`）
- 豆包：对话 / 工作本机 / 工作云电脑（`chat_input_action_mode` 下拉），加快速与专家（`chat_input_action_model` 下拉）
- Kimi、通义：深度思考、联网搜索

没预置的站点走扫描：`feats()` 现场扫，`tap` 按名字点。三层优先级和取回复一致，所以"通用引擎绝对通用、专业引擎叠在上面"这件事是靠数据表实现的，不靠代码分支。

### 三、切站点改成整页重建

`switchSite(home)` 现在写配置、`Site.reset()` 清缓存、`forgetChatUrl()`、然后 `rebuildWeb(v)`：

1. 取 `wv` 的父容器和索引
2. `removeView` + `stopLoading` + `destroy`
3. `createWebView()` 新建，按原索引 `addView`
4. `Agent.init(this, wv)` 重新挂桥
5. 清 `injectAt`、`lastUrl`、`pendingLs`、`pendingLsDone`
6. `loadUrl` 新地址

以前的写法只改 `cfg.home` 再 `loadUrl`，页面里的旧脚本、旧监听、旧状态全留着，表现就是"点了切换没反应"或"换了站注入还挂在上一页"，必须重启软件才恢复——用户在真机上确认过这一点。

### 四、拖动条改相对拖动

`ChatJumpView` 去掉"按下即把滑块吸到手指"的绝对定位：

- ACTION_DOWN 只记 `dragY` 和 `dragBase = from()`，不动滑块
- ACTION_MOVE 走 `dragBy(y)`：`dy = y - dragY`，`at = round(dragBase + dy / (rBot - rTop - thumbH) * maxFrom())`，clamp 后 `jumpMove(at)`
- ACTION_UP 再算一次并 `jumpCommit(from())`
- `onDraw` 里删掉原来 `dragY >= 0` 时用 `dragY` 反推 `ty` 的分支，滑块位置一律由 `frag()`（当前 from / maxFrom）决定

拖动过程仍然只改 `flowFrom` + `invalidate()`，不重建聊天区；气泡节流 160ms 提示"第 x / n 条 · 最早/最新"。

### 五、步骤抽屉只由「步骤」胶囊控制

`runBar`（顶部"运行中"状态条）的点击与长按监听里原来都有 `setDrawer(true)`，已全部删除，点击只保留 `sendWaiting() → nowSend()`。现在能打开抽屉的只有 `stepPill`；`onBackPressed` 在 `stepOpen` 时先收。

### 六、菜单取名与执行彻底分家

`actName(int)` 里 id 28–31 四个分支混进了本该在 `settingAct(int)` 里做的事（`sendDlg()`、`Manual.setFullPrompt`、`Agent.I.sendFullManual()`、`manualDlg()`），且都没有 return，靠方法末尾 `return ""` 兜住才编译得过。后果是打开「运行与诊断」菜单会莫名弹出发送体检面板，而这四项点下去什么都不做。已把副作用删掉、动作补进 `settingAct`，并用脚本核对 `actName` 与 `settingAct` 的 id 集合：0–33 全对齐，无遗漏无重复。

## 六十二、1.55

### 一、开关按语义直点，不再依赖扫描

`tapFeat(name)` 原来第一步是 `findFeat(q)`——依赖 `feats()` 扫出来的清单。但开关这类元素在多数站既不是 `button`，也没有 `role`：DeepSeek 的两个开关是 `div.f79352dc.ds-toggle-button.ds-toggle-button--m`，`role` 为 null，`feats` 的候选池够不到。

现在 `tapFeat` 开头先走 `togEl(q)`：

- 候选池：`.ds-toggle-button`、`[class*="toggle-button"]`、`[role="switch"]`、`[aria-pressed]`、`[class*="switch"]`
- 匹配：`innerText + aria-label + title` 里含关键词
- 命中就 `realClick`，用 `swOn(e)` 读前后状态——先看 `aria-pressed`，再 `aria-checked`，再看 class 里有没有 `selected` / `active`
- 返回 `toggled "深度思考" off -> on`

原来的 `findFeat` + `toggleOpen` + `cycleTarget` 三级降级保留在开关判定之后，所以"开关语义认不出的站"仍走老路。

### 二、用户气泡不再被当成 AI 回复

有些站用户气泡与 AI 气泡共用 `[class*="message-content"]`，取"最后一块最长正文"时会把用户的长指令当回复。新增 `isUserNode(e)`：自己或往上四层祖先的 `className` 命中 `user|self|right|outgoing|human|query|mine|question` 即判为用户块。`lastReply()` 的候选循环和 `guessReply()` 的兜底扫描都加了这道判定。

### 三、回复延迟

`pollReply` 的两道节流：`lastPushAt` 45s → 6s，`lastSweep` 15s → 3.5s。原来 AI 说完最长要等半分钟才在聊天区出现。

### 四、注入探活

新增 `liveCheck()`，`pollReply` 每 20 秒跑一次：`readJs("typeof window.Tyxy")` 不含 `object` 就 `inject(true)` 补挂，并在聊天里说明"这几秒为什么没反应"。切页、刷新、站点自身跳转都可能丢脚本，以前只能看到"网页脚本没回话"，看不出原因。

### 五、整站体检与按名字找站

站点适配面板固定项从 6 项扩到 8 项，站点列表整体后移两位（`items[i + 8]`、`switchSite(all[w - 8].home)`）：

- 第六项「这一站的开关」→ `togPickDlg()`
- 第七项「整站体检」→ `siteCheckAll()`，依次跑 `probe` / `togs` / `reply` / `feats`，拼成一份报告，并说明每一项空着意味着什么
- 第八项「按名字找站点」→ `findSiteDlg()`，按名称、代号、域名任一段匹配，命中直接 `switchSite`

命令行对应新增两个分支：`site do="check"`（体检拼串，不弹窗，供 Agent 自检）与 `site do="reply"`（当前回复正文、命中选择器、字数，抓不到时说明原因）。

## 六十三、1.56

这一版全部来自 1.54 真机自检和一轮云端浏览器实测：文心把提示词发进了百度搜索、换站必须重启、代理由跑着时看不见回复、步骤键开了收不回。

### 一、换站不再需要重启

`rebuildWeb(String)` 重写：

1. 旧 `wv` 从父容器摘掉、`loadUrl("about:blank")`、字段置 `null`；
2. `ui.postDelayed(160ms)` 后才 `destroy()` 旧实例、`createWebView()` 建新实例、按原 index 挂回、`Agent.init(this, nv)`；
3. 置 `forceInject = true`，再 `loadUrl(u)`。

`onPageFinished` 里改成 `if (forceInject) { forceInject = false; inject(true); } else inject();`。原来旧页 `destroy()` 与新页构造在同一帧，新页经常起不来，表现是"网页脚本没挂上 / 找不到输入框"，只能杀进程重开。

新增 `autoVerify()`：`switchSite` 末尾 `ui.postDelayed(12000)` 调一次，读 `probe()` 的 `state` / `why` / `host`，按三档在聊天区回话——`0` 通了、`9` 脚本没挂上（提示点「网页」或「修复网页」）、其它说明"还没就绪 + 原因"。不用用户猜也不用重启。

### 二、文心一言地址修正与三道闸

`Site.java` 第 39 行：`https://yiyan.baidu.com/` → `https://chat.baidu.com/`，`alt` 改 `{"wenxin.baidu.com", "yiyan.baidu.com"}`。实测 `chat.baidu.com` 302 到 `wenxin.baidu.com/?enter_type=chat_site`，那才是对话页；`/search?word=` 是搜索页，1.54 真机就是在这里把全量系统提示词 URL 编码发了出去。

`agent.js` 新增 `badPage()`，三条判定：

- `location.href` 以 `chrome-error://` / `about:neterror` 开头，或 `document.title` 命中 `网页无法打开|This site can.t be reached|ERR_`；
- `pathname` 含 `/search` 且 `search` 命中 `word|wd|q|query=`；
- 页面正文有"立即下载 / 预约演示 / 下载客户端"等落地页词、且 `inputEl0()` 为空。

`typeAndSend(text)` 与 `send()` 开头各拦一次，命中直接抛错、不写字；`probe()` 的 `!o.input` 分支把 `why` 接上 `badPage()`。

配套 `isSearchBox(n)`：`type=search`、`name` 为 `word|wd|q|query|kw`、`id` 为 `kw|kw2|su|chat-textarea-search`、或往上三层 `class` / `data-role` 含 `search|sug` 的，`inputEl0()` 与 `inputEl()` 都跳过。

### 三、代理跑着时也显示回复

`pollReply()` 原来 `if (sendingUser || run) return;`，等于 Agent 干活期间网页新回复一律不往聊天区送。改成 `if (sendingUser) return;`，并把节流改成 `long gate = run ? 2500L : 6000L;`，`probe` 的 `g`（生成中）判定也放宽为 `if (!run && jo.optBoolean("g", false)) return;`——跑着的时候让半截话也显示，`showAi` 的 `same/grew/shrank` 会在同一块气泡上原地增长，不会刷屏。

### 四、输入框与发送键认得更宽

新增 `rectOf(n)`：元素自身矩形够大（≥120×16）直接用；否则往上最多 4 层取更大矩形。`inputEl0()` 的候选列表加上 `[class*="ProseMirror"]`、`[class*="ql-editor"]`、`[class*="chat-input"]`，尺寸判定改用 `rectOf`，`top` 容差放宽到 ±20。原因是千问的 `div[contenteditable=true]` 空着时宽度只有 16px，被原来的"宽至少 60"整站判死。

`nearSend()` 候选池补 `[class*="submit"]` 与 `img`，位置基准改 `rectOf(ip)`。文心的发送键是 `img#ci-submit-button-ai`，原来只在 `button` / `[role=button]` / `svg` 里找，永远找不到。

### 五、预置按真页面重写，开关改成"现场扫 + 预置补"

实测写入：

| 站点 | 输入框 | 发送键 | 备注 |
| --- | --- | --- | --- |
| 文心（chat.baidu.com） | `textarea#chat-textarea` | `img#ci-submit-button-ai` | 模式 `.ci-input-mode-wrapper`；`#chat-textarea` 的 placeholder 是轮播热搜词，不能拿来匹配 |
| 腾讯元宝 | `div.ql-editor` | `#yuanbao-send-btn` | 模型入口 `[aria-label="切换模型"]`，当前值"快速回答" |
| Kimi | `#chat-input-editor` | 通用兜底 | — |
| 天工 | `.tiptap.ProseMirror` | 通用兜底 | — |
| 千问（qianwen.com） | `div[contenteditable="true"]` | 通用兜底 | 新增条目；`tongyi.com` 实测已 302 到 `www.qianwen.com` |
| DeepSeek | textarea | `[data-testid]` 系 | 开关 `深度思考` / `智能搜索`，类 `ds-toggle-button`，选中追加 `ds-toggle-button--selected`，`aria-pressed` 同步；两者都不是 button、没有 role，所以只能靠 `togEl` 语义认 |

`togs()` 改成分层：先 `togScan()` 扫页面真实开关——`[aria-pressed]`、`[role=switch]`、`toggle` / `switch` / `chip` / `tab` 类名，尺寸 ≥12×10，位置在输入框上下 300px 内，文本 1–14 字，去掉"发送 / 添加 / 更多 / 上传 / 语音 / 收起 / 展开"等噪声词；再补 `PRESET` 里这一站预置的项。每项带 `on`（`swOn()` 读 `aria-pressed` / `aria-checked` / `selected` / `active`）与 `src`（`page` 或 `preset`）。`togEl()` 的池子也加上 `chip` / `tab`，这样扫出来的 chip 型开关点得动。

二级菜单（智谱「思考强度：快速 / 深度 / 极致」）：`siteTool("tap")` 命中 `need-open` 后不再二次点同名（那会把菜单关掉），改为等 600ms、扫 `menuitemradio|menuitem|option|menu__row|menu-item|sub-menu` 把子项读出来列给用户；`togPickDlg` 的点击回调里，返回含"点开了"就自动再弹 `featPickDlg()`，直接选具体等级。

`togPickDlg` 列表显示改成"名称 ● 开 / ○ 关"，空列表时给出"现场没扫到、预置也没有"的下一步（扫功能 / 回首页）。

### 六、步骤键可开可收

`mountStep()`：`stepLayer.setClickable(false)`、`setFocusable(false)`，只让 `stepPill` 响应；点击回调改成 `setDrawer(!stepOpen)`。`setDrawer(open)` 不再隐藏 `stepLayer`，而是把 `stepPill` 文案在"步骤 / 收回"之间切换、底色在深底 / 实心绿之间切换，展开时 `stepLayer.bringToFront()` 压在抽屉右边缘，点一下即收回。`showWeb()` 里那句 `stepLayer.setVisibility(stepOpen ? GONE : VISIBLE)` 改成恒为 `VISIBLE`。

### 七、探活与日志降噪

- `liveCheck()`：`readJs` 返回 `null` 或空串时直接返回，不再判"脚本掉了"；只有真读到不含 `object` 的结果才补挂。聊天提示加 5 分钟冷却（`lastLiveNote`）。
- `liveCheck` 的调用从 `pollReply` 的 `!chatMode` 闸后面提到前面，网页模式下也会探活。
- `Agent.readJs`：界面线程分支去掉日志，只静默返回 `null`。
- `Priv.dzLogInit(boolean)`：`Dhizuku.init` 只在实际返回值变化时打一次，不再每分钟刷。

### 八、Docs 同步

`site do="togs"` 说明改为"先扫现场再补预置、每项带开关状态"，并新增一条多等级菜单的用法；`site do="open"` 补上"整页重建不重启 + 换完 12 秒自检"；站点清单里 `千问国际` 与实测落点（文心 chat.baidu.com、tongyi→qianwen、MiniMax→agent.minimax.cn、n.cn 只有官网）写进手册。

### 九、站点实测结论（12 站，逐个开过）

云端浏览器逐站打开、读 DOM 得到的结论，不是猜的：

| 站点 | 实测结果 | 处理 |
| --- | --- | --- |
| chat.baidu.com | 302 到 wenxin.baidu.com/?enter_type=chat_site，才是对话页；输入 `textarea#chat-textarea`，发送 `img#ci-submit-button-ai`，模式 `.ci-input-mode-wrapper` | 首页已改，预置按实测写 |
| www.tongyi.com | 302 到 www.qianwen.com/?ch=tongyi_redirect，千问品牌 | 站点改名"千问"，alt 收 tongyi.com / tongyi.aliyun.com |
| www.qianwen.com | 输入 `div[contenteditable=true]`（空态宽仅 16px），placeholder "向千问提问" | 新增 qianwen.com 预置；`rectOf` 取父级矩形解决窄元素误判 |
| yuanbao.tencent.com | 登录态下输入 `div.ql-editor`，发送 `#yuanbao-send-btn`，模型入口 `[aria-label=切换模型]` | 预置补发送键 id |
| www.kimi.com | 输入 `div#chat-input-editor.chat-input-editor`（w=302） | 预置补 id |
| www.tiangong.cn | 输入 `div.tiptap.ProseMirror`（w=829），SkyClaw 界面 | 预置补 tiptap |
| chat.minimaxi.com | 302 到 agent.minimax.cn，任务式界面，首屏无输入框 | 站点表改 agent.minimax.cn |
| www.n.cn / n.cn | 都 302 到 work.n.cn 官网（"立即下载 / 企业版-预约演示"） | 不硬撑，靠落地页识别提示 |
| hunyuan.tencent.com | 官网介绍页，只有"试用 Hy"外链到 aistudio | 同上 |
| quark.sm.cn | 搜索引擎首页，输入 `textarea#kw`（`.se-input`） | `isSearchBox` 排除 + `badPage` 认搜索首页 |
| zhida.zhihu.com | 302 到 www.zhihu.com/signin?next=/ | `isLoginUrl` 提示登录 |
| yuewen.stepfun.com | 302 到 yuewen.cn，`NET::ERR_CERT_DATE_INVALID` | `badPage` 认 chrome-error |

`badPage()` 因此扩到五条：浏览器错误页（含证书错）、搜索结果页、搜索站首页（`#kw` / `.se-input`）、官网落地页（下载/预约/试用等词且在 1200 字内）、短正文介绍页（正文 < 700 字且无输入框）。

### 十、`generating()` 与"跑着就看不见回复"

`pollReply` 原来的 `run` 闸已去掉，`probe.g` 的提前返回改成 `!run && g`。Agent 跑着时网页仍在吐字也会显示，`showAi` 的 `same/grew/shrank` 负责原地增长同一块气泡；`lastPushAt` 节流在 `run` 时收窄到 2500ms。

## 六十四、1.57

这一版全部是 1.56 落地后发现的问题，逐条改在代码里。

### 一、按站记住对话位置

1.56 之前只记一份全局 `cfg.chatUrl`，换站就被覆盖。现在 `Cfg.chatOf(ctx, host)` / `Cfg.chatOfSet(ctx, host, url)` 按 host 各存一份（SharedPreferences key 为 `cu_<归一化 host>`），`switchSite` 换出前把当前对话地址存到旧站名下，换入时若目标站有记录且 `keyOf(remember)` 仍是有效会话、URL 含目标 host，就直接打开它；`backMissed` 原有的"对话被删退回新对话"照旧兜底。

### 二、同站去重与整页重建序号

- `switchSite` 先判 `Site.host(v).equals(Site.host(cfg.home))` 且距 `lastSiteAt` 不足 6000ms 且当前 `wv` URL 已含该 host，则只 toast "已经在这一站了"，不重建。
- 站点名与 `prev` 相同不再 `chatAdd`。
- `rebuildWeb` 增加 `webGen`：进入即 `++webGen`，160ms 后若 `g != webGen` 只销毁旧实例、不建新页并记日志"又换了站，这次重建作废"，杜绝两次重建叠出两个网页。

### 三、慢站复检

`autoVerify(int round)`：`state != 0` 且 `wv.getProgress() < 100` 且 `round < 2` 时，6 秒后带 `round + 1` 复检，且用 `siteGen` 判定期间没有再次换站。只有页面确实加载完才下"没就绪"的结论。

### 四、站点体检记忆

`Cfg.siteNoteSet(ctx, host, at, state, why)` 写 `state|时间戳|原因`（原因截断 90 字、`|` 换成 `/`），`Cfg.siteNote` 读回，`Cfg.siteNoteDel` 清除。`siteDlg` 列表项追加 `siteMark(host)` 记号：✓ 通、× 脚本没挂上、! 没就绪。换站 toast 带"上次是通的"或"上次没通（原因）"。AI 侧新增 `<site do="note"/>`（`health` 同义），返回结论、原因、时间与记住的对话页，`clear="1"` 清掉；`<site do="note"/>` 已写进 `Docs.SITE` 段落与模拟分支描述。

### 五、轮询提速与单实例化

- 轮询线程原本在 `buildChat()` 里 `new Thread(...)`，聊天区重建就多一条。改为 `pollStarted` 门闸，全局只起一条，线程名 `tyxy-poll`，每轮 `pollReply` 外面加 `try/catch`。
- 间隔 5000ms 改 2500ms。
- `pollReply` 的 `gate`：`run` 2500ms、空闲 6000ms、`awaitingAt > 0` 时压到 1200ms。

### 六、输入框容器下钻

`editableNode(n)`：`textarea` 直取；`input` 只认 `text/search/空 type`；`contenteditable=true` 或 `role=textbox` 直取；否则在内部找第一个可见的 `textarea, [contenteditable=true], [role=textbox]`。`inputEl0` 的候选池扩到 `[class*="chat-input"], [class*="chatInput"], [class*="input-editor"]`，量尺寸用外层 `rectOf(n)`，返回的是内层可编辑节点。解决 Kimi 那种 `#chat-input-editor` 是容器、真编辑区在里面的结构。

### 七、发送前整页扫描只做一次

`badPage()` 拆成带 800ms 缓存的包装 + `badPage0()` 真实现，缓存键是 `location.href`。`typeAndSend` 与 `send` 各调一次时不再各读一遍 `innerText`。

### 八、步骤键让位拖动条

`mountStep` 的 `stepPill` 从 `RIGHT|CENTER_VERTICAL`（24×74）改为 `RIGHT|BOTTOM`（28×88）、`bottomMargin 108dp`，文字竖排"步\n骤" / "收\n回"，`setLineSpacing(0, 0.92f)`。原因是 `jumpBar` 在 `chatWrap` 内同样右侧居中（30dp 宽、top 30 / bottom 60），两者原来重叠，拖动条只剩 6dp 可点。

### 九、Agent 跑着时的兜底显示

`pollReply` 里 `run` 分支保留"距 `lastAiAt` 不足 8000ms 就跳过"，去掉按 `<` 字符跳过的判断——那条会把带代码块的正常回复挡掉，现在只靠时间窗，`showAi` 的 `grew/shrank` 负责原地复用，不会另起气泡。

### 十、手册对齐

`Docs.SITE` 两条改写：`tap` 找不到时只展开并列出子项（不再是"自动展开再点"）、多等级菜单返回 `need-open` 表示只展开未选中。另补 `<site do="note"/>` 与"换站带回上次对话、慢站会复检、连点同站不重建"。

## 六十五、1.58

这一版只有一个目标：修掉 1.57 真机实测暴露的三个问题——文心读不到回复、记录像是被清掉、救援把网页搅乱。全程没有引入新依赖。

### 一、文心被误判成搜索结果页

设备实测 URL 为 `https://wenxin.baidu.com/?enter_type=yiyan_site`，发完消息后落到 `/search?word=…` 形状。`badPage0()` 里有一条「`/search` + `word|wd|q|query` 参数 = 搜索结果页」，直接命中，导致 `typeAndSend`/`send` 抛错，消息其实已发出但回复永远读不到。同时有一条百度专属特例（`/^wenxin\.|^www\./` + `/search`）也是同因。

处理：
- 删掉百度专属那条特例。
- 通用那条加前置：页面上存在 `textarea#chat-textarea, .ci-textarea, [class*="ci-textarea"], [class*="chat-textarea"], [contenteditable="true"]` 时不判搜索页。
- `isSearchBox()` 增加 `chatEditor(n)` 白名单：id/class 含 `chat-textarea`、`ci-textarea`、`chat-input`、`chatinput`、`input-editor` 的一律不当作搜索框，避免百度输入框因父级带 search 字样被排除。

### 二、`lastReply()` 提前 return

原实现：`var ns = replyPool(); if (!ns || !ns.length) return '';` —— 没有预置回复选择器、`REPLY_SEL` 也不中的站点（文心就是）直接返回空字符串，`guessReply()` 永远不会被调用。

处理：去掉早退，`replyPool()` 为空或全部不可眼见时统一落到 `guessReply()`。

### 三、`guessReply()` 算法重写

旧算法要求 `t.length / parent.length >= 0.6`，即"子块要占父块 60% 以上"。文心回答按段落排，单段占比远低于 0.6，全部被过滤。

新算法：遍历 `div,article,section`，条件为可见、子元素 ≤ 60、`innerText` 长度 16–9000、不含输入框（`e.contains(inputEl0())` 为真则跳过）、`isUserNode` 为假、内部 `<a>` 不超过 6 个（排除侧边栏标题列表）；打分用「文本长度优先、长度接近时取层级更深」，返回最长的那块。

`REPLY_SEL` 从 13 条扩到 20 条，新增 `[class*="answer"]`、`[class*="md-content"]`、`[class*="ai-content"]`、`[class*="bot-content"]`、`[class*="assistant-content"]`、`[class*="chat-content"]`、`[class*="content-block"]`。

### 四、`<site do="learn" x y>` 手动教回复区

`agent.js` 新增 `selOf(e)` 与 `learning(x, y)`，导出为 `Tyxy.learn`：
1. `elementFromPoint(x, y)` 取节点；
2. 向上最多 8 层，跳过含输入框的祖先，取第一个 `innerText` 长度 20–8000 的容器；
3. `selOf()` 优先用 id（4–40 字、无 5 位以上连续数字），否则用 `tag + 前两个类名`（类名 3–40 字、不以数字开头、排除 active/open/show 这类状态类）；
4. `learnStr('reply', sel)` 写进该 host 的学习表；
5. 返回选择器、当前匹配块数、读到的开头 60 字。

`Tools` 侧把 `x`、`y` 拼成 `"x,y"` 塞进 `key` 传给 `siteTool`，`siteTool("learn")` 转成 `Tyxy.learn(x,y)` 调用。

### 五、记录不再被自动清

三处改动：

1. **启动判定**。原 `backMissed` 判断是 `hv.indexOf("/a/chat/s/") < 0`，除 DeepSeek 外全判"打不开"，然后 `forgetChatUrl()` 清地址、界面按新 key 重读得到空。现改为：能解析出对话 key 就算打开成功；解析不出且 URL 已与 `backWant` 不同且启动超过 20 秒，才提示一次，**不调 `forgetChatUrl`**。新增字段 `backWant`、`backAt`。
2. **切换显示**。`saveChatUrl` 的 `changed` 分支原来无条件 `removeAllViews()` + `restoreChat()`；现在先 `ChatStore.tail(this, nk, 1).length` 查这段有没有本机记录，`> 0` 才切换并提示，`= 0` 保持原样、只记日志。
3. **地址去抖**。切 key 前再读一次 `location.href`，两次解析出的 key 一致才认，避免 SPA 路由抖动被当成换对话。

### 六、`act(24)` 换成真正浏览本机存档

原 `act(24) → historyDlg()` 读的是网页对话列表，点击执行 `openChat()`，会把网页切走——用户在"本机聊天记录"里点一下，网页就跑别处去了，这正是"它自己去切新对话"的来源。

新增 `localHistDlg()`：扫 `getFilesDir()/chat/*.tsv`，逐段统计 `ChatStore.tail(k, 100000).length` 与 `lastModified`，按时间倒序，显示「站点名 + 条数 + 时间 + ●正在看」；点击设 `viewKey = k`、清屏、`restoreChat()`，不碰 `cfg.chatUrl`、不动网页。`flowLoad()` 改为 `viewKey` 优先；`saveChatUrl` 切 key 时清空 `viewKey` 回到跟随网页。

`historyDlg()` 保留，但不再挂在 `act(24)`；网页对话走 `act(25) → chatsDlg()`。

### 七、救援不再补发英文与反复重载

`Agent.rescue` 五轮重写：
- 1/5：`clearInput` + `scanNow` + 滚到底，**不 sendBlock**，并提示可用 `<site do="learn"/>` 教它认回复。
- 2/5：`stopGen` + `clearInput`，不 sendBlock。
- 3/5：`repair` + `inject(true)`，不 sendBlock。
- 4/5：重载一次 + 重新注入，不 sendBlock。
- 5/∞：只 `scanNow` 重读回复，间隔 30 秒起、最长 300 秒，**不再 reloadPage、不再补发**，并说明"反复重载会打断网页里的对话"。

### 八、多入口统一

`siteTool("open")` 与 `siteTool("login")` 原来直接 `wv.loadUrl()`，绕过 `switchSite` 的重建序号、按站记忆、连点去重。现两处都改为 `switchSite(home)`。

### 九、修复一处我自己写坏的代码

1.57 把 `<site do="note"/>` 的实现误插进 `Tools.describe(Call)`（描述方法），导致 `note` 永远只返回描述文字、`keys` 描述被顶掉、真实执行缺失。已把误插的 2KB 搬出 `describe`，把 `note`/`health`/`learn` 实现在 `siteTool` 里，`clear="1"` 在 `Tools` 侧归一为 `key="clear"` 传递。

### 十、手册

`Docs.SITE` 增加 `learn` 用法一条，并在段末写两条硬规矩：本机存档永不自动删除；发现网页换对话只切显示、不清记录、不反复重载。

## 六十六、1.59

### 一、换站闪退（NPE）

`MainActivity$15.onPageFinished` 里 `wv.postDelayed(...)` 打在 null 上：换站先把字段 `wv` 清空，旧页面的 `onPageFinished` 仍会回调。修法：

`onPageFinished` 开头加 `if (wv == null || wv != view) { 记日志; return; }`；延迟任务改挂 `view.postDelayed`；`8000` 改 `8000L`；原来 `url.contains("/a/chat/s/")` 这种只认 DeepSeek 的判断改为 `wv != null && keyOf(url).length() > 0`，并加 `final WebView self = view` 与 `wv != self` 校验。

### 二、渲染进程崩溃走统一重建

`onRenderProcessGone` 原来自己 `root.addView(wv, 0, ...)`，硬编码第 0 层、绕过 `rebuildWeb` 的代次与按站记忆、也不重设 `forceInject`。现在：`removeView` → `destroy` → `if (wv == view) wv = null` → `rebuildWeb(url)`。

### 三、气泡文本的 measureLimit 越界

用户 12-18 的 `IndexOutOfBoundsException: measureLimit (321) is out of start (0) and limit (0)`，路径是 `TextView.onPreDraw` → `bringPointIntoView`，由 `setTextIsSelectable(true)` 带来的 movementMethod 在超长单行文本上触发。给所有 `setTextIsSelectable(true)` 的 TextView 补 `setHorizontallyScrolling(false)`（共 11 处），强制折行。

### 四、回复读不到的三个真凶

1. `lastReply()` 在 `replyPool()` 为空时 `return ''`，文心没有预置 `reply`，永远读到空 → 去掉早退，统一落 `guessReply()`。
2. `guessReply()` 原来要求子块占父块文本 ≥60%，分段回答全被滤掉 → 改为按可见性（`getBoundingClientRect` 宽高 ≥2，不用 `offsetParent`）、文本 16–9000 字、不含输入框、`isUserNode` 为假、内部 `<a>` ≤6，层级更深者优先。
3. `replyPool()` 里 `if (s > 1) learnStr('reply', sels[s])` 会把任意一个命中的通用选择器**永久学成这一站的回复选择器**，学歪后每次都读错 → 删除；改为命中但最长文本 <8 字就跳过；另有 `autoLearn()` 只学经验证的那一个（只匹配 1–3 个块、文本量不低于 50%、一站只学一次）。

同时 `rawTail()` 作为最终兜底（不依赖任何选择器，用发送前写入的 `window.__tyxySent` 做整页差集），`REPLY_SEL` 从 13 条扩到 20 条。

### 五、新增 site do="diag"

一次返回：地址、标题、输入框（标签/id/class/尺寸）、页面判定、是否生成中、回复选择器命中情况（哪个选择器、几块、最长多少字）、整页兜底与整页差集各多少字、已学选择器、这次自动学的、页面最长三块。实现在 `agent.js` 的 `diagPage()`，`siteTool` 的 `diag|doctor` 分支调它。

### 六、新增 site do="forget"

清掉本机 `learn.reply` 里这一站的选择器，下次按通用规则重找。`agent.js` 的 `forgetReply()`，`siteTool` 的 `forget` 分支。

### 七、全部记忆合并看

`ChatIO.mix(Context, limit)`：遍历所有 key 的 `msgs`，打上来源 key，按时间戳排序返回 `[who, ts, text, key]`。`flowLoad()` 在 `viewKey == "#mix"` 时走它；`renderFlow()` 检测 `m[3]` 变化时插入一条「▼ 站点：会话号」小灰条。入口：「本机聊天记录」第一项。

### 八、接力给这一站

`relayText(ms, max)` 拼「接手上下文」：开头写明这是换站点续做、已经做完的别重复；超出 `max` 只带尾部并在开头注明。`relayDlg()` 四个选项（这一段 / 全站点最近 60 条 × 只填 / 直接发）；只填走 `Agent.I.webType()`，直接发走已有 `pushOne(text, 60000)`。工具侧：`<history do="relay" scope="all" n="40" send="1" max="5500"/>`；`<history do="mix" n="120"/>` 直接看合并流。

### 九、切到新对话不清屏

`saveChatUrl` 的 `changed` 分支原来自查本机这段有几条，`>0` 才重读；`=0` 时什么都不做，屏幕保留旧内容但用户不知道发生了什么。现在 `=0` 补一条说明：网页到了新对话、本机这段没记录、先接着显示上一段、新话记到新对话名下、想带过去用「接力给这一站」。

### 十、导出跟随视图

`exportChatGo` 的 key 由 `chatKey()` 改为 `viewKey` 优先（`#mix` 除外），你在看哪段就导哪段。

### 十一、手册

`Docs.SITE` 补 `diag`、`forget` 两条；`Docs` 的 `history` 段补 `mix`、`relay` 两条。

## 六十七、1.60

### 一、找到"读到了但不执行"的真因

执行链路的唯一入口是 `Bridge.onReply` → `Agent.onReply`，由 `agent.js` 里 `scan()` 通过 `latest()` 观察 DOM 后推送。`latest()` 只认 `.ds-markdown.ds-assistant-message-main-content` / `.ds-markdown`（DeepSeek 专用类名），在文心等站点永远返回 `null`，`scan()` 首行 `if (!el) return;` 直接退出 —— **推送链从未触发**。

同时 `pollReply` 读到文本后只调 `showAi(t)` 显示，不投喂 `Agent.onReply`。于是"文字看到了，标签订阅了，但没人执行"。

两侧都补：

1. `latest()` 在原生类名不命中时，依次回退到 `replyPool()` 的最后一个可见非用户节点、`window.__tyxyBestEl`、以及主动调一次 `guessReply()` 后取 `bestEl`。
2. `pollReply` 增加稳定投喂：连续两次轮询读到同一文本（`pollPrevText`）、`lastIndexOf('<') <= lastIndexOf('>')`（标签没写半截）、`jo.optBoolean("g")` 为假（不在生成中）、且 `hasCall(t)` 为真时，设 `Agent.I.lastShown = t` 后调 `Agent.I.onReply(t)`。`lastFedText` 去重，`onReply` 内 `lastHandled` + 60 秒窗口二次去重。

### 二、读回复防抖

`lastReply()` 增加 4 秒同内容缓存：键为 `document.body.innerText.length` + `window.__tyxySent`。内容不变直接返回上次结果，页面变化或发送动作立即失效。降低每秒整页遍历的开销。

### 三、选择器自动纠错

`lastReply()` 读到空、且 `!generating()`、且 `rawTail().length > 30` 时累计 `window.__tyxyEmpty`；到 3 次自动删掉本机 `learn.reply` 里这一站的选择器，下次按通用规则重找。

### 四、接力自适应与进度摘要

- `Tyxy.inputMax()` 读输入框 `maxlength`（无则读预置 `maxlen`），`MainActivity.inputCap()` 归一为 600–12000 的可用上限，默认 3200；`relayDlg` 与 `<history do="relay">` 都用它。
- `relayText` 开头加【进行到哪】：从记录尾部抽出最后一条「我」的 120 字与最后一次 AI 回复的 260 字。
- 接力发送成功后置 `sendingUser = false`、`awaitingAt = now`，让 `pollReply` 按正常节奏读回复（原来发完不进入等待态）。

### 五、合并记忆性能

- `ChatIO.mix` 改为分段读取：每段只 `tail(per)`，`per = max(40, limit/段数 + 24)`，不再全量读每段 50 万行。
- 结果缓存 1.5 秒（`MIX_CACHE`/`MIX_AT`，`mixDrop()` 可清）。
- `chatAdd` 在 `#mix` 下不再 `flowLoad() + renderFlow()` 全量重画（原来每条新消息都触发，越聊越卡），改为原地追加，并在来源变化时补一条「▼ 站点：会话号」。

### 六、其他

- `relayDlg` 的"这一段"取 `viewKey`（非 `#mix`）或 `chatKey()`，修正合并视图下读到空段。
- 网页里对话被删/过期时 `chatAdd` 明确告知并指向接力，不再只是静默退回首页。
- `diagPage` 增加「推送链路」一行（`latest()` 是否命中、命中的是什么）。

### 七、已知未验证

`latest()` 的通用兜底与 `feedStable` 的稳定投喂只做过语法与编译校验，未在真机验证"文心能执行"。判断依据看 `<site do="diag"/>` 的「推送链路」一行与日志里的「网页回复已稳定，交给执行链路」。

## 六十八、1.61

这一版不解决"能不能跑"，解决"每个站是不是都对准了"。

### 一、入口地址按实测改

逐条请求看过落地页才改的，不是猜的：

| 站 | 旧入口 | 实际落点 | 处理 |
|---|---|---|---|
| Kimi | kimi.moonshot.cn | www.kimi.com | 主入口改 kimi.com，旧域留 alt |
| 文心 | chat.baidu.com | wenxin.baidu.com/?enter_type=chat_site | 主入口改对话落地页，chat.baidu.com 留 alt |
| 纳米 | www.n.cn | work.n.cn | 主入口改 work.n.cn，两域都留 alt |
| 阶跃 | yuewen.stepfun.com | yuewen.cn | 主入口改 yuewen.cn，stepfun.cn 留 alt |
| 元宝 | yuanbao.tencent.com/chat | yuanbao.tencent.com | 主入口去 /chat |
| Claude | claude.ai | claude.com（claude.ai 亦在） | 主入口改 claude.com，claude.ai 留 alt，VPN 表补 claude.com |

跳转会丢一次会话，所以加了"入口自动校准"：`onPageFinished` 里发现实际落点的 host 和登记的不一致、且不是登录页/分享页时，把这个落点记下来（具体对话页就只记 origin，首页类就记整条），下次 `switchSite` 先用记下的落点，少跳一次。键 `hm_`，与 `cu_`（对话页记忆）、`sh_`（站点健康）分开，互不覆盖。`siteMenu` 里能看到"学到的真实入口"，也能"忘掉学到的入口"回到默认首页。

### 二、一键校准与单项教学

- `‹site do="fix"/›`：自动认下输入框、发送键、回复区，逐项回报认到了什么、哪项没认到。
- `‹site do="learn" x=".." y=".." kind="input|send|reply|mode|model"/›`：只覆盖一项，别的保留。
- 站点菜单第 2 项"切过去并立刻校准"是同一件事的按钮版。

`agent.js` 新增 `learningAny(x,y,kind)`，`learn` 从只认 reply 扩到 input/send/reply/mode/model；input 走 `editableNode` 并过滤搜索框（避免把站内搜索当对话输入），send 认 button/img/role=button/含 svg 的祖先，mode/model 取 2–40 字的控件。

### 三、认位置不再误伤

`okEl()` 和 `nearSend()` 原来用 `offsetParent === null` 判"不可见"。这条规则在现在的页面上大量误判：被 `transform` 包一层、被 fixed 悬浮层托住的元素，`offsetParent` 都是 null，于是明明在屏幕上却认不到——这是"每站都要手教"的主要来源之一。改成按 `getBoundingClientRect()` 的宽高和是否落在视口上下界附近判断。

### 四、站点菜单改成二级操作台

点站点不再直接跳走，先给这一站的操作台：切到这一站 / 切过去并立刻校准 / 只校准当前站 / 忘掉这一站学过的位置 / 复制主页地址 / 忘掉学到的入口。标题写明"换站不删记录"。

### 五、站点适配现状

国内 17 站（机房直连实测，URL 有效、落点已校正）：DeepSeek、豆包、Kimi、千问、元宝、智谱、文心、千问国际、混元、纳米、天工、MiniMax、阶跃、知乎直答、夸克、讯飞、商量。其中阶跃 `yuewen.cn` 返回 503（站点侧风控，非地址错误），真机需实测。

海外 8 站（ChatGPT、Claude、Gemini、Grok、Perplexity、Copilot、Poe、Mistral）：从国内机房一律 503 或不可达，是机房 IP 被 Cloudflare 拦，不代表手机端不行。到手机上有可用节点时，逐站进一次、点一次校准即可。

抓首页 HTML 的结论：国内站除千问国际与夸克含真实 `textarea` 外，其余都是 SPA 空壳，服务端抓不到结构。**所以逐站适配只能靠真机 WebView 或软件自带校准**，这也是把校准做成一键的原因。

### 六、已知未验证

`‹site do="fix"/›` 的坐标语义（屏幕坐标还是页面 CSS 像素）与 `autoFix()` 的识别率，只在语法与编译层面校验过。真机上认不准时，用 `learn kind` 单项纠一次；纠完用 `diag` 看"推送链路"确认回复能出来。

## 六十九、1.62

### 一、换站接力做到手边

`relayDlg` 从 4 项扩到 6 项：

- 这一段 → 只填进输入框
- 这一段 → 直接发
- 全部站点最近 N 条 → 只填进输入框
- 全部站点最近 N 条 → 直接发
- **换到别的站，带上这一段**
- **换到别的站，带上全部记录**

后两项走 `relayPickDlg(scope)`：列出除当前站以外的所有站并标 `通了 / 没就绪 / 没测`，点一个就 `relayTo(name, scope, true)` —— 计算接力文本 → 记入 `pendRelay` → `switchSite` → `pumpRelay` 在新页就绪 7 秒后 `pushOne`，失败自动重试 2 次（间隔 6 秒），三次都失败才提示手动补。

工具侧同样能力：`<site do="relay" name="豆包" scope="all|cur" send="0|1"/>`，`Tools` 把 `scope` 与 `send` 折进 `key` 透传。

### 二、站点总览

`<site do="list"/>` 输出每站的体检状态（通了 / 脚本没挂上 / 没就绪 / 没测）、学到的入口（`hm_`）、记住的对话页（`cu_`）、是否当前站，末尾统计 `通了 N / 总数`。

`siteTool("open")` 改用 `siteByName()`：先精确匹配站名 / code / host，再模糊包含，写 `kimi`、`moonshot`、`www.kimi.com` 都能认。

### 三、长记录接力保开头

`relayText()` 超限时原来的策略是 `body.substring(body.length() - max)` —— 只留尾部，开头那句需求被切掉，接手方只能看见半截任务。改为留存开头 `min(max/5, 700)` 与最近 `max - 开头` 两段，中间插一行「中间省略了一部分，本机存档里都在」，并在头部注明「记录太长，带了开头和最近一段」。

### 四、修的三个真问题

1. **只填不发填到旧页面**：`relayTo` 原先在 `switchSite` 之后立刻 `webType`，此时 `wv` 正在重建，字填给了即将销毁的页面。改为统一走 `pendRelay` + `pendRelayFill`，由 `pumpRelay` 在新页就绪后 `webType`。
2. **发送状态可能永久卡住**：`pollReply` 首部 `if (sendingUser) return;`，而 `sendingUser` 只在 `onUserSent` 回调里复位。网页脚本没挂上或被拦时回调不来，轮询就永久停摆，表现是"卡死不动"。新增 `lastSendAt`，25 秒无回话强制复位并记日志。
3. **站点总览被旧分支挡死**：`siteTool` 里原有一个 `list` 分支（只列名称和地址），新写的带状态的 `list` 在它后面，永远走不到。删旧保新。

### 五、入口校准加守卫

`onPageFinished` 记录真实落点前，先排除含 `passport / sso. / oauth / captcha / verify / accounts.` 的 URL —— 否则从某站跳到统一登录域时，会把登录页记成这一站的入口，下次直接开到登录页。另外 scheme 从原 URL 取，不再硬写 `https`。

### 六、仍未验证

`pendRelay` 链路（切站 → 等新页 → 推送 → 失败重试）与 `pumpRelay` 的 7 秒等待，只过了编译与逻辑推演。真机上慢站可能 7 秒还没进对话页，此时 `pushOne` 失败会触发 2 次重试，共约 20 秒窗口；仍失败时提示手动补。若某站长期踩这个窗口，把 `pendRelayAt = now + 7000L` 的 7000 调大即可。

## 七十、1.63

### 一、scan 节流（性能主项）

`agent.js` 原来 `new MutationObserver(scan)` 直接挂 `scan` —— 流式生成时每个 token 都触发一次 DOM mutation，每次 `scan()` 都跑 `latest()`（先试 `.ds-markdown`，再回退 `replyPool()` 遍历、`guessReply()`、`__tyxyBestEl`），一段回答能扫几百次，主线程被打满。改成 `scanQueued()`：700 ms 内多次 mutation 合并为一次，超出窗口立即执行；`setInterval(scan, 1500)` 保留作兜底。

### 二、推送延时 2200 → 1700

`scan()` 里稳定窗口 `setTimeout(..., 2200)` 改 `1700`。半截文本的风险由已有的 `lastSent` 去重与「文本未变」判据兜住；半截标签本身解析不出完整 `<exec>`，不会执行。

### 三、URL 探测按需

`pollReply` 里原来固定每 30 秒 `readJs("location.href")`。改为：当前 `lastUrl` 已有对话 ID 时 90 秒一次，还在首页（`keyOf` 为空）时 15 秒一次。SPA `pushState` 变化仍能被 `agent.js` 里的 history hook 捕获（那里有 `resetSeen`）。

### 四、90 秒超时给换站建议

原来只提示"点停回复重发"。新增 `bestAltSite()`：按 `siteNote` 找第一个 `0|`（上次自检通过）且不是当前站的站点名，提示里点名推荐，并指向「接力」→「换到别的站」。

### 五、接力读取移出 UI 线程

`relayDlg` 拆成两段：`relayDlg()` 起 `tyxy-relayread` 线程读 `ChatIO.msgs` / `ChatIO.mix`，`relayShow(...)` 回主线程弹窗。长对话下点「接力」不再卡一下。

### 六、接力页面守卫

`pumpRelay` 在推送前检查当前 URL 是否 `http` 开头（后台线程走 `lastUrl`，主线程才读 `wv.getUrl()`，避免在非 UI 线程碰 WebView）。不在网页上就把时间后延 4 秒，不往白页灌字。

### 七、站点总览加时间

`<site do="list"/>` 每个站的状态后面附 `siteNote` 里的时间戳（`MM-dd HH:mm`），能看出哪些站很久没体检。

### 八、仍未验证

`scanQueued` 的 700 ms 合并与 1700 ms 窗口只在语法层面校验。真机上若发现"回复出来了但软件慢半拍才动"，把 1700 调小；若发现"拿半截话去执行"，调回 2200。两个数都在 `agent.js` 的 `scan()` 尾部与 `scanQueued` 里。

## 七十一、1.64

### 一、学习位置持久化到本机

`agent.js` 把学到的选择器存在 `localStorage['tyxy_pick_v1']`，形如 `{host: {input, send, reply, …}}`。问题有两个：清理网页数据即失；网页重建后若无该键则要从头教。

新增 `Cfg.learnStore/learnStoreSet`（键 `learnAll`，存全站合并表）与两个方法：

- `learnBackup()`：读网页里的 `tyxy_pick_v1`，与本地表逐 host 比对，有变化才写回。调用点：`autoVerify` 成功（`st == 0`）后、`siteTool("fix")` 成功后。
- `learnRestore(url)`：按当前 host 从本地表取那条，若网页里 `tyxy_pick_v1` 为空或过短（<20 字符）才注入；网页里已有则返回 `has` 不动。调用点：`onPageFinished` 后延迟 3 秒（等脚本注入完成）。

只读 `tyxy_pick_v1` 这一个键，不碰站点自身的 token / 会话数据（`lsDump` 会带全部 localStorage，不能整块搬）。

### 二、forget 同步清本机

原来 `forget` 只调网页里的 `forgetPick/forgetReply`，本机 `learnAll` 里那条还在，下次 `learnRestore` 会灌回去 —— 等于"忘了又回来"。现在 `forget` 分支同时从 `learnAll` 里删掉该 host（含 `sameHost` 变体），并把两个网页清理合并成一个分支（原先有两个同名 `forget` 分支，后一个是死代码，已删）。

### 三、入口校准位置修正

1.61 的入口校准写进了 `shouldOverrideUrlLoading`。这个方法只在"点链接要跳转"时回调，而国内站基本都是 SPA，`pushState` 内部跳转不经过它，实际几乎不记录。现移到 `onPageFinished`（`lastUrl = url; saveChatUrl(url); restoreSpaceLs(url);` 之后），每次真实落地都判定。

### 四、海外站连通性预检

`probeNet(home, name)`：`switchSite` 里当 `Site.needVpn(v)` 为真时，后台 `HttpURLConnection` GET 一次（连接 6 秒、读 8 秒、跟随重定向、带 Android Chrome UA），`code > 0 && code < 500` 视为通。不通则提示"这站要过墙，现在连不上（超时 / HTTP 503），先把梯子开好再点它；或用 `<site do="list"/>` 换个不用过墙的站先干着"。通只写日志，不打扰。

### 五、需梯子标记

`siteDlg` 列表项与 `<site do="list"/>` 输出都标"需梯子 / （需要梯子）"。

### 六、失败自动记账

`pollReply` 的 90 秒超时分支增加 `missStreak`（按 host 归零切换，同站累加）。连续 3 次即 `Cfg.siteNoteSet(host, now, 1, "连续 3 次没等到回复")`，`list` / `siteDlg` 的半通状态随之变 `!`。`showAi` 收到非空文本时清零。

### 七、list 过滤与编号

`<site do="list" key="ok|bad"/>` 过滤；顺带修 `continue` 造成的编号跳号。

### 八、Docs 自愈流程

新增一条：读不到回复时按 `diag` → `fix` → `list key="ok"` → `relay` 走，别反复重发同一句。这是给网页那边 AI 的规则，让它能自救而不只是等你操作。

### 九、仍未验证

`learnBackup/learnRestore` 的注入时序（3 秒）与 `localStorage` 权限只在编译层校验。若某些站 WebView 禁用了 DOM storage，`learnRestore` 会返回 `err` 或 `no-script`，此时退回"每站教一次"的旧行为，不会报错也不会卡。

---

## 七十二、1.65：独立浏览页（第二个 WebView）

### 一、为什么是第二个 WebView 而不是新窗口

对话页那个 WebView 承担的是"网页当大脑"的整条链路：注入脚本、读回复、防风控、入口校准。把这套东西和"随便逛逛"混在一起，两边都会互相污染——逛的时候扫描器在跑，读回复的时候页面被导航掉。所以浏览页是独立的 WebView、独立的 WebViewClient、独立的 `Bridge("web")`：它的 `onReply` 只写日志，绝不进 `Agent.I.onReply` 执行链路。

### 二、Bridge 参数化

`Bridge` 增加 `final String mode`，两个构造：默认 `"main"`，浏览页传 `"web"`。`onReply` 里按 mode 分流，`"web"` 走 `MainActivity.CUR.onWebReply(text)`。这样同一个类两套页面复用，不用复制一份。

### 三、agent.js 的安静模式

所有主动行为加 `if(!window.__tyxyWeb)` 守卫：MutationObserver + 1500ms `scan`、防风控的随机滚动/mousemove、500ms 分享面板轮询（`wTimer` 直接置 0）。注入时在脚本最前面加 `window.__tyxyWeb=1`，由 `injectWebJs()` 拼在资产前面。

新 API：`pageText(max)`、`pageTitle()`、`pageLinks(max)`、`pageHtml(sel,max)`、`clickAt(x,y)`、`typeInto(sel,text)`、`overlay(title,body)`（右下角浮层，id `__tyxy_tr`，带"关闭"）、`clearOverlay()`。

### 四、UI 与交互

`webLayer`（FrameLayout，默认 GONE）盖在 `root` 上：顶栏 × / ◀ / ▶ / 地址栏 / ⟳ / ⋯，下面从 58dp 起是 `bw`。地址栏回车走 `webNav`：带 `://` 直连；有 `.` 且无空格补 `https://`；其余丢给 `https://www.bing.com/search?q=`。底部 chip 区加"浏览"按钮，没历史地址先弹输入框。

`⋯` 菜单：复制当前地址 / 重新挂脚本 / 把正文交给 AI（后台线程读，不卡 UI）/ 关掉并释放内存 / 用系统浏览器打开。

返回键优先给浏览页：能后退先后退，否则收起这一层，再按才回到对话自身的返回逻辑。

### 五、page 工具

`Tools.NAMES` 加 `"page"`，`run` 里在 `web` 分支前加 `page` 分支，属性优先级 `pa`: url→js→sel→x→text→title，`pb`: body→y→max，`pc`: max。`js/eval/run` 时若属性为空则取标签体（`c.body`），这样多行脚本带双引号也不用转义。

`webTool` 支持的 do：open/nav/go、show、hide/close、free、js/eval/run（包成 `(function(){try{…}catch(e){return 'err:'+e}})()`）、read/text/trans、html、links、click、type/fill、send/submit/enter、scroll、find、overlay/float、clearov、info/state、back/forward/reload、rejs。

### 六、稳定性

浏览页单独的 `onRenderProcessGone` → `rebuildBrowser(gen)`，只重建浏览页不动对话。`readJsFrom` 主线程调用直接返回 null（避免死锁），后台 `v.post` 后用 wait/notify 拿结果。所有 `bw` 引用前判空，换站/重建期间不会 NPE。

### 七、仍未验证

两个 WebView 同时在低端机（Android 9 / 4GB）上的内存压力只在逻辑层评估；`overlay` 在 CSP 严格或 `position:fixed` 被劫持的站点上是否被遮未逐站验证；`trans` + `overlay` 的翻译体验取决于网页那边 AI 的译法与长度控制。这三项若在实际使用中出问题，下一步优先做：overlay 附加 `z-index:2147483647` + `all:initial` 隔离、以及给 `page read` 加分段读取避免超长截断。

---

## 七十三、1.66：条跟手、入口前置、浏览页的 AI 在底下

### 一、绿色条为什么不跟手

原来 `ChatJumpView` 的位置只由 `flowFrom` 决定，而 `flowFrom` 只在拖条或点「↑ 更早」时变。用户在聊天区用手指滚 ScrollView，`flowFrom` 不动，所以条一动不动——看起来像卡死。

修法两层：

- `ChatJumpView` 增加 `sub`（窗口内偏移 0~1），`frag()` 改成 `(from + sub*span) / maxFrom`，于是窗口内每滚一像素，条就按比例挪一像素；`ACTION_DOWN` 时 `sub` 归零，拖动与滚动两个来源不会互相打架。
- 复用已有的 `chatScroll.setOnScrollChangeListener`，用 `sy / (childH - viewH)` 算出 `flowSub` 并 `jumpBar.setSub()`。没有新开定时器，没有额外线程。

### 二、滑到顶自动翻页

抽出 `flowGoUp()` / `flowGoDn()`，原来「↑ 更早」「↓ 后面还有」两处的内联逻辑全部改为调用它们（`renderFlow` 与 `trimChat` 三处同步替换，避免两份代码走偏）。

自动触发条件：`chatDrag`（`OnTouchListener` 记录手指是否在屏上）为真、且 `chatMoved`（本次手势里出现过 MOVE）为真、且 `sy` 到边界 `dp(3)` 内、且距上次同类翻页超过 700ms。翻一次即把 `chatMoved` 置假——所以手按住不动不会再翻，必须再动一下才翻下一批。这样既不会自己往下跑，也不会「滑到顶没反应」。

### 三、入口

「浏览」原来排在 chip 第 8 位，被横向 `HorizontalScrollView` 挤到屏外。现在：

- chip 第一个是「浏览器」（改名的同时也换到第一位）；
- 右上「≡」→ 快捷入口（`headMenu`）第 4 项「独立浏览页（AI 可在旁边帮忙）」，其余项索引整体后移一位。

### 四、浏览页的 AI 助手条

`webAi`（46dp，`Gravity.BOTTOM`）＋ `bw` 的 `bottomMargin` 同步为 46dp，页面内容不会被压住。左侧绿钮 `webAiTag` 弹六个预设（总结 / 翻译并 overlay / 列入口 / 整理表格 / 找下载 / 听指挥动手），中间 `webAsk`，右侧「发」。

`webAiSend()` 的链路：后台线程 `readJsFrom(bw, "Tyxy.pageText(2600)", 6000)` 取正文 → 去掉 JSON 包裹与 `\n` → 拼成「地址 + 正文节选 + 用户要求 + page 用法提示」→ `runOnUiThread` 里 `sendQuick(msg)`。等于把浏览页上下文塞进主对话的一次普通发送，不需要新开通道。

`webAnsWatch()` / `webWatchStep()`：每 2.5 秒读一次 `ChatStore.tail(this, chatKey(), 1)`，与发送前记录的最后一行比较，出现非「我」非「系统」的新行就把它贴到 `webAns` 横幅（最多 4 行，点开 `Sheet.info` 看全文），并复位 `webAskBusy`。72 次（3 分钟）没等到就明说没回，不静默。

### 五、脚本台

「⋯」→「脚本台」：多行输入框 + 执行 / 读正文 / 列链接。执行走 `webRunJs()`，包装成 `(function(){try{…}catch(e){return 'err:'+e}})()`，9 秒超时，结果同时写进 `webAns` 和对话。这是给用户自己试的，不必经过 AI。

### 六、文档

`Docs` 的 `page` 章节前加了两条硬规则：`web` 动的是对话站点、`page` 动的是独立浏览页，不能混用；收到「【独立浏览页】地址 + 正文」这种消息，说明用户就在浏览页上，直接用 `page` 干活，不要反问是哪个网页。

### 七、仍未验证

`sub` 的 0.003 阈值在极长历史（700+ 条）时是否出现肉眼可见的台阶；`flowGoUp` 连续触发时 `renderFlow` 重建 30 条气泡的耗时在低端机上的观感；`webAiSend` 取正文 6 秒超时与 `sendQuick` 7 秒切回旧对话的时序是否会撞车（后者只在 `lastUrl` 与新对话不一致时触发，浏览页场景不会命中）。

---

## 七十四、1.67：浏览页为什么只闪一下，以及怎么验证它真的能用

### 一、层序错位的真因

`fixStack()` 按固定名单 `{wv, chatView, panel, stepDrawer, stepScrim, ballLayer, stepLayer, webBack}` 逐个 `removeView` + `addView`，靠"后加的在上"来重建 z 序。名单里没有 `webLayer`（1.65 才加进来的新图层），所以每次重排后：

- `webLayer` 留在原位置，
- `chatView`（不透明 BG 背景）被挪到它**上面**。

而 `showWeb(false)`——也就是你点「对话」切回原生界面——正好会调 `fixStack()`。于是那之后打开浏览页，`setWebVisibility(VISIBLE)` 生效、`loadUrl` 生效、`injectWebJs` 也生效（日志里"打开浏览页""浏览页脚本已下发"都对得上），但画面被聊天界面整块盖住，看起来就是闪了一下。

修复三处：

1. `fixStack()` 名单补上 `webLayer`（排在 `webBack` 前）。
2. `setWebLayer(true)` 末尾 `fixStack()` + `root.bringChildToFront(webLayer)`，再把球、步骤层、面板、返回键依次提到它上面，保证可交互的浮层仍在上。
3. `webLayer.setElevation(dp(12))`，并在显示后 320ms 复查：若 `getElevation()` 不高于 `chatView` 就抬高、再 `bringChildToFront` 一次；`isShown()` 为假时写日志指出"没显示出来，已强制提到最前"。elevation 在同一个 `FrameLayout` 里优先于 addView 顺序决定绘制层级，这条兜底不依赖名单是否又被将来新增的图层打乱。

### 二、所有信息弹窗都能复制了

`Sheet.info` 底部原来是单个「知道了」按钮，现在是「复制全文」+「知道了」两栏（各占一半）。复制走 `ClipboardManager`，复制后按钮文案变「已复制」并 toast 一次。诊断、网页体检、AI 回话、分享守卫这类汇总都走同一个入口，一处改完全部生效。

### 三、AI 动手有回执

`Tools` 的 `page` 分支在返回结果前调用 `Agent.UI.webNote(...)`：把 `do + 参数摘要 → 结果前 90 字` 写进日志，并刷新浏览页顶栏为「AI 刚做了：…」。

这样"AI 到底有没有在操作浏览页"变成可核对的事实：日志里有一次 `page` 调用就应该有一行回执，没有回执就是没调。

### 四、浏览页体检

「⋯」→「体检这一页」：依次跑 `typeof Tyxy`、`Tyxy.pageTitle()`、`Tyxy.pageText(200).length`、`Tyxy.pageLinks(40)` 行数、正文开头 90 字，拼成一份报告同时写进对话与底部横幅。

### 五、精简脚本兜底（webmini.js）

`injectWebJs()` 注入完整脚本后 900ms 探一次 `typeof Tyxy.pageText === 'function'`；不是则注入 `assets/webmini.js`。

`webmini.js` 是一个自包含的最小实现，全部用 `T.x = T.x || function(){}` 挂载，不覆盖已存在的同名方法：`pageTitle / pageText / pageHtml / pageLinks / clickAt / clickText / typeInto / send / overlay / clearOverlay / find / scrollBy / pageInfo`。

它存在的意义是：完整 `agent.js` 里有大量对话站专用的初始化（站点表、learn、防风控），单个站点报错就可能让 IIFE 中断、`window.Tyxy` 未定义，`page` 全套失效。有了兜底，"浏览页能不能用"不再是一个全有或全无的问题。

### 六、提交改为真回车

`page do="send"` 原来调 `Tyxy.send()`（对话站的发送逻辑：找输入框、找发送键）。放到任意网页上可能点到别的按钮。现在改为在 `document.activeElement` 上派发 `keydown/keypress/keyup`（`key=Enter, keyCode=13`），再对 `form` 补一次 `requestSubmit()`。

### 七、对话页找不到输入框时自动回上一个对话

`inject()` 额外注入 `window.__tyxyChat`（`chatUrlSaved()`）与 `window.__tyxySiteKey`。`watchInput` 两分钟超时后，若 `__tyxyChat` 非空且与当前地址不同，跳一次（`window.__tyxyAutoBack` 保证只跳一次）。

### 八、仍未验证

`elevation(12)` 与 `panel(18)`、`ballLayer`、`stepLayer` 的叠放顺序在 Android 9 上的实际观感（球与面板应仍在最上）；`webmini.js` 的 `clickText` 在 `<button>` 与 `[role=button]` 混排页面里的命中顺序；`requestSubmit()` 在跨域 iframe 表单上会静默失败（此时回车本身仍有效）。


## 七十五、1.68：浏览器诊断与各区域补齐

### 一、全项诊断（webDiagBuild）

一次返回 JSON 探针（`tyxy / mini / hasText / title / ready / https / frames / cookie / h / scrollY / len`），再拼上标题、正文字数、可点元素数、输入框数、可用内存与低内存标记，末尾附「怎么读这份报告」四条。同一份文本给两端用：`page do="diag"` 直接返回给 AI，`webDiagFull()` 弹 `Sheet.info` 给用户并写日志。

### 二、历史与导航态

`webHisPush` 在每次 `onPageFinished` 落一条 `ts|url`（去重、留 29 条、存 `Cfg.webHis`）。`webNavUpdate` 按 `canGoBack/canGoForward` 给前进后退上/下色，导航态与真实栈一致。

### 三、UA 双档

`Cfg.webUa`（`pc|mobile`，默认 pc）。`webUaStr()` 返回 `Cfg.UA_DEFAULT` 或 `WebSettings.getDefaultUserAgent(this)`；`webUaSwitch()` 改配置后 `reload`，诊断面板与 `page do="ua"` 都能切。

### 四、页内查找与阅读模式

`webFindDlg` 用 `window.find` 定位并区分「这一页没有」与「有词但定位不到可视处」；`webClean()` 调 `Tyxy.overlay(title, body)` 把正文盖在页面上，`page do="clean"` 同样可用。

### 五、正文存盘

`webSaveText()` 取正文 20000 字，拼上来源地址交给 `saveText("webtext", …)`；`page do="save"` 走同一条路径。

### 六、open 认站名

`page do="open"` 的 `url` 若不是 `http(s)://` 开头，先按 `Site.all()` 的 `name / code / alt` 匹配；匹配不到但有 `.` 就补 `https://`；都没有则拼 `bing` 搜索。这样「打开豆包」不必先问网址。

### 七、内存与下载

`onTrimMemory`：`>= RUNNING_LOW` 且浏览页未显示时 `loadUrl("about:blank")`；`>= COMPLETE` 时 `rebuildBrowser(bwGen+1)`。`hookDownload` 抽成主 WebView 与浏览页共用，拦 `blob:` / `data:` 并明确回执。

### 八、入口

悬浮面板 `r5` 加「浏览」「诊断页」；`webMenu` 扩到 14 项（末项「常用站」→ `webSiteDlg`）。


## 七十六、1.69：多窗口 + 点不动根治

### 一、浏览页改用纯工具脚本（webcore.js）

`injectWebJs` 不再注入对话站的 `agent.js`，改为 `assets/webcore.js`：不注册任何全局事件监听、不 `preventDefault`、不 `MutationObserver`、不改 DOM，只挂 `Tyxy` 方法集。此前 `agent.js` 里那段「顶部 13% 图标点击 `preventDefault`」的防误触逻辑落到任意站点后，会把页面顶部的按钮全部拦死，这是"有些点击没反应"的根因。

`webcore.js` 的 `Tyxy`：`pageTitle / pageText / pageHtml / pageLinks / pageInfo / probe / hit / clickAt / clickText / clickSel / visibleInputs / typeInto / send / find / scrollBy / overlay / clearOverlay / clearJunk`。探活标记 `window.__tyxyCore === 1`，失败仍回落到 `webmini.js`。

### 二、点击与输入的兼容性

`tap()` 发完整指针序列（`pointerdown → mousedown → pointerup → mouseup → click`），点击前 `scrollIntoView`，目标不可点时沿父链上溯至 `a / button / [role=button] / [onclick] / cursor:pointer`。`typeInto` 用 `HTMLInputElement.prototype` 的 `value` setter 绕过 React 受控输入，contenteditable 走 `execCommand('insertText')`。`send` 顺序为：派发 Enter → 找「发送/send/提交/回复」按钮点击 → `form.requestSubmit()`。

### 三、原生层触摸修复

- `webLayer.addView(bw, 0, lp)`：WebView 固定在最底层，`webBar / webAi / webAns` 恒在其上。
- `webBar.post` 里把 `bw` 的 `topMargin` 对齐到 `webBar` 实测高度（原为写死 58dp，顶栏长高会压住地址栏）。
- `webAddr` / `webAsk` 加 `OnClickListener`：`bw.clearFocus()` → `requestFocus()` → 地址栏全选 → `showIme()` 延迟 80ms 弹键盘。
- `webBar` / `webAi` 设 `setClickable(true)`，避免点击穿透到网页。

### 四、多窗口

字段 `tabViews / tabUrls / tabTitles / tabCur`，`bw` 恒指向当前窗口。方法 `tabIndex / tabAt / tabMeta / tabMetaSet / tabTag / tabShow / tabNew / tabClose / webTabsLabel / webTabsDlg`。顶栏新增「▤N」按钮（长按直接新开），`webTabsDlg` 列出全部窗口并提供「＋新窗口 / 关掉当前 / 关掉其它」。

`WebViewClient` 的 `onPageStarted / onPageFinished / onReceivedTitle / onRenderProcessGone` 全部按 `tabIndex(view)` 判定，非当前窗口只更新元数据、不刷 UI。渲染进程崩溃时只关掉那一个窗口。

`Tools` 的 `page` 分支在返回值前加 `tabTag()` 前缀（`[窗口 2/3]`），让 AI 与用户都能确认操作对象。

### 五、新增 page 动作

`tabs / windows`、`new / tabnew / newwin`、`tab / switchtab`、`closetab / tabclose`、`junk / clearjunk`。窗口类操作统一 `runOnUiThread` 执行，避免在 Agent 线程碰 View。

### 六、触摸诊断

`webLayerReport()` 给原生层事实（窗口号、图层顺序与可见性、顶栏高度 vs 页面起点、当前焦点、浏览层状态、AI 条状态）；`webTouchDlg()` 在线程里补 `Tyxy.probe()` 与脚本探活，合成一份可复制的报告，并附「清残留 / 重挂脚本 / 重新加载」。入口：点顶栏状态行，或「⋯」第 15 项。

### 七、跨站提醒

`web do="nav"` 若目标主域与当前对话站点不同，仍执行但返回提醒：换站等于把大脑换走，只想看网页请用 `page`。`siteKeyOf()` 取末两段域名做比较。


## 七十七、1.70：键盘不打扰 + 剧本 / 工作流 / 定时直执行

### 一、键盘策略

新增 `imeUserOn`（键盘当前是否由用户打开），由 `watchIme()` 用 `getWindowVisibleDisplayFrame` 与根视图高度差（>140dp）判定，每次变化直接反映用户是"开"还是"关"。

- `keepFocus()`：入口即 `if (!imeUserOn) return;`，运行中再判一次。原逻辑是"8 秒内有过输入就补焦点并弹键盘"，这正是"关了键盘又自己弹起来"的来源。
- `refocusInput()`：同样先判 `imeUserOn`，否则完全不动。
- `setWebLayer(true)`：删掉 `hideSoftInputFromWindow(webAsk.getWindowToken(), 0)`（它会连带收掉地址栏的键盘），改为 `webLayer.requestFocus()`。
- `root` / `webLayer` 设 `setFocusableInTouchMode(true)` 并在显示时 `requestFocus()`：焦点落在容器而不是第一个输入框，避免"界面一显示就弹键盘"。

### 二、`<run>` 剧本

`MainActivity.runScript` + `runBlock`：行式解释器，支持 `if / else / end`（`runFindEnd` / `runFindElse` 做块匹配）、变量 `$out / $ok / $step / 自定义`（`runVar` 正则式扫描替换）、条件 `包含/不含/等于/不等/空/非空`（`runCond`）。

指令映射：`sh|exec|cmd` → `Exec.run(30s)`；`page` → `webTool(do,a)`；`web` → `webTool(do,u)`；`site` → `siteTool`；`open` → `resolveUrl + openBrowser`；`say` → `chatAdd`；`log` → `appendLog`；`set`；`wait`（≤10s）；`stop`。

限制：≤80 行、≤9000 字，每步写入日志与报告；返回体含每步 `ok/FAIL` 与输出摘要。`run do="help"` 返回的语法与实际解释器同源（`runHelp()`），不存在两套。

### 三、`<wf>` 工作流

存储为 `filesDir/wf/<名字>.txt`（UTF-8）。`wfList / wfSave / wfRead / wfRun / wfShow / wfDel / wfCron`。`wfCron` 调 `Cron.addEvery`，定时文本为 `wf:<名字>`。

### 四、定时直执行

`CronReceiver.onReceive` 在原有"发给 AI"之前先判前缀：

- `sh:` → `goAsync()` + 后台线程 `Exec.run(cmd, 60)`，结果写 `Hist` 并发通知；不依赖 AI 是否在线。
- `wf:` → 若 `Agent.UI.fg` 则 `cronFire("跑工作流…")`；否则发通知提示打开 App 后执行。

### 五、超时

`webTool` 的 `readJsFrom` 上限由 15s 降为 6s：脚本未挂载时立即失败，不再让调用方干等。

### 六、一致性

`run`、`wf` 已加入 `toolNames` 与 `Tools.describe`，`checktools.py` 一致性检查通过（工具总数 116）。

## 七十八、1.71：取值防串、等值与锁定、剧本补齐

### 一、`<page do="js">` 结果串号的根治

旧实现 `readJsFrom` 每条调用各持一个 `String[] box` 本身没问题，问题出在页面本身繁忙时 `evaluateJavascript` 的回调顺序与调用顺序不一致，加上连续调用没有身份校验，导致「返回还是上一条」的现象。新增 `jsRun(WebView, body, waitMs)`：

- 每次调用生成一次性 nonce（`n` + `System.nanoTime()` 的 36 进制），注入时把 body 包进 `(function(){ ... }).call(window)`，返回 `JSON.stringify({n:nonce, v:...})`；
- 回调拿到 JSON 后先比对 nonce，不匹配视为串号，丢弃并重取一次；二次仍不匹配则返回 `null`，由调用方报「脚本没返回」，绝不把别的调用结果当自己的；
- 返回值统一走 `JSON.stringify`，对象不再变成 `[object Object]`；抛错回 `err:…`，由 `page` 分支转成「脚本报错：…」。

`page do=js/eval/run` 已切到 `jsRun`。

### 二、新增 `wait` / `lock` / `chk` / `unlock`

- `wait js="表达式" op="等于" val="0" sec="15"`：循环取值（260ms 一轮，上限 30 秒），`op` 支持 等于/不等/包含/不含/大于/小于/空/非空，缺省为「等变化」；命中返回「命中（x.xs）：表达式 = 值」，超时返回最后一次的值。
- `lock js="表达式"`：把当前值存进 `locks`（`HashMap`）；`chk` 遍历全部锁定值重新取一遍，值不同标 `* 变了` 并给出锁定时的值；`unlock` 清空。

这三条是「AI 读到旧状态」的正解：先 `wait` 到页面真的变了再动作，而不是连发几条 `js` 猜时间差。

### 三、新增 `each` / `pick`

`assets/webcore.js` 增加 `T.each(sel, max)`（逐条返回 `序号|标签|文本|链接[|v=值]`，上限 80）与 `T.pick(sel, idx, attr)`（`text/html/value/cls/num/任意属性名`）。对应 `page do="each" sel="…" max="20"`、`page do="pick" sel="…" n="0" at="text"`。

### 四、剧本语法补齐

- `if` 支持 `elif` 分支链（`runBlock` 收集同层 `elif` 位置逐个求值，再落到 `else`）；
- 新增 `repeat N … end`（上限 20 圈，圈号写入 `$i`，`stop` 可中断整段）；
- 新增 `call 工作流名`，直接复用 `wf` 存下的剧本；
- `page` 指令改为 `runSplit3`：优先按 `;;` 切四段，切不到再按空格切两段，因此参数里可以带空格；
- `runHelp` 重写，与执行器逐条对齐；未知指令的错误文案同步更新为 `sh/page/web/site/open/say/log/set/wait/if/elif/else/end/repeat/call/stop`。

### 五、工具参数映射

`Tools` 的 `page` 分支补齐 `n`、`op`、`val`、`at`、`sec` 取值（`sec` 非空时拼成 `op|sec` 交给 `wait` 解析），`pc` 不再与 `pb` 重复取 `max`。`Tools.describe` 增加 each/pick/lock/chk/unlock/wait 的描述，`run` 的描述同步为新指令集。

### 六、发送提速与多窗口修正

- `Agent` 发送后原为死等 1200ms（手动 900ms）再读回执，改为 150ms 一轮、最多 10 轮（手动 6 轮），拿到回执立即继续；
- `injectWebMini()` 原来固定注入到 `bw`，多窗口时会挂错窗口；新增 `injectWebMini(WebView)`，`injectWebJs(v)` 的兜底改用同一个 `v`；
- `jsRun` 增加 `jsBusy` 计数，供后续轮询类逻辑避让。

### 七、一致性

`checktools.py` 一致性检查通过（工具总数 116），三个脚本 `node --check` 通过。

## 七十九、1.72：长文自动切 txt 附件、上传通道自证、脚本文件与重放

### 一、长文自动分流（`Agent`）

- `sendBlock` 入口加长度闸门：`> LONG_AT(12000)` 走 `longText`，不再硬塞输入框。
- `splitSmart(text, max)`：优先在 `\n\n` → `\n` → `。！？；.!?;` → `，、, ` 处断，且断点必须落在 `[at + max/2, end]` 区间内才采用，否则硬切在 `end`（**向下取整，绝不超上限**）；下一片起点回退到最后一行开头或 40 字，形成重叠，`at` 单调前进防死循环。
- `writeLongTxt`：切 `TXT_CHARS(16000)`，最多 `TXT_FILES(5)` 个，写到 `filesDir/longtext/正文MMdd-HHmm-i of n.txt`，每片头部标「第 i/n 段」。
- `longText`：逐个 `attach(path, name, "text/plain")`，用返回值里的 `"ok":true` 判真挂上；至少一个成功就发一句短说明（按 1..N 顺序读），全部失败则 `sendChunked` 分片发消息（每段标「第 i/n 段」）。

### 二、附件通道（`webcore.js` + `MainActivity`）

- `T.attachInfo()`：文件框数量、`accept`、`multiple`、是否隐藏。
- `T.attachCount()`：页面上附件卡片的粗略计数。
- `T.openAttach()`：无文件框时，先找输入框左侧（`left < ta.left + 70`、垂直相邻、可见）的按钮点一下，再按 `附件/上传/文件/图片/upload/file/attach` 关键词兜底。
- `T.pushChunk / T.finishAttach`：base64 分块 → `File` → `DataTransfer` 塞 `input[type=file]` → 派发 `input/change` → 用 `files.length > 0` 判是否被接受。
- `uploadToPage(path)`：≤2MB，按扩展名给 mime，200KB 一块推，末尾回读 `window.__tyxyAttach` 与 `attachCount`。
- `<page do="attachtest"/>`：一键四步自证（传前 / 自动开入口 / 传 / 传后 + 附件块数）。

### 三、脚本文件与页面取值

- `<page do="jsfile" path="…"/>`：读本机文件当脚本执行（`jsRun`，10s）。
- `<page do="jssave" name="x" body="…"/>` 存到 `filesDir/js/`，`jslist` 列出；`<page do="file" path="…"/>` 上传；`<page do="limit"/>` 读 `maxlength` 与当前字数。

### 四、`<replay>` 重放

从 `ChatStore.tail` 倒序找上一条非「我/系统/剧本/工具/日志」的消息，`Tools.parse` 提取命令；不写 `do` 列清单，`do="run"` 配合 `n="all|2|1,3"` 逐条 `Tools.run` 并汇总结果。已登记进 `NAMES` 与 `describe`。

### 五、一致性

`checktools.py` 通过（`replay` 已登记、有描述），三个脚本 `node --check` 通过。

## 八十、1.73：附件判定修正与熔断

### 一、判定 bug

`attach` 的成功返回是 `ok: <ack> | <n>KB`，1.72 里用 `a.indexOf("\"ok\":true")` 判成功，永远为假 —— 挂上了也算失败，长文每次都退化成分片。已改为 `a.startsWith("ok")`。

### 二、熔断（按站点持久）

- `Agent.siteNow()`：取当前 `WV.getUrl()` 的主域（如 `deepseek.com`）。
- `attachMark(site, ok)`：成功则清零并解除降级；失败则 `atBad.<site>++`，到 2 次写 `atOff.<site>=true`（`SharedPreferences`，跨会话有效）。
- `longText` 开头先看 `attachOff(site)`：已降级就直接 `sendChunked`，不再试探附件。
- `<page do="attachstate"/>` 看状态，`<page do="attachreset"/>` 清计数恢复。

### 三、备用发送

`sendChunked` 片长 1500 → 3000（原文 >24000 字时 4000），段数减少，重叠与「第 i/n 段」标记不变。

### 四、一致性

`checktools.py` 通过，`webcore.js` / `agent.js` 语法检查通过。

## 八十一、1.74：页面恢复（recover）与原对话锚点

### 一、恢复引擎

`Agent.recover()` 按序尝试并把每步结果写进返回：

1. 读 `Tyxy.snap()` 现场（url/标题/附件块/输入框字数/有无弹层/是否在生成）；
2. 两轮 `Tyxy.clean()`（`dismissModal` 关弹层 → 点掉 `file-item|attachment|ds-file|upload-item` 里的关闭按钮 → `clearInput`）；
3. 复查 `snap`，`ta != -1` 即页面正常，直接返回；
4. 否则 `loadUrl(anchor)` 直达原对话，每 400~600ms 轮询一次 `snap`，最多 24 次；
5. 仍不回则 `reload()` 同一对话，再轮询 24 次；
6. 都不行就明确说「这个对话可能已经没了」并给出 `https://<host>/` 回首页的地址。

### 二、锚点

- `Agent.anchorSave()` 在 `sendBlock` 入口调用，把 `WV.getUrl()` 以 `anchor.<主域>` 存进 `SharedPreferences`（发送前记，正是"原对话"）。
- `<page do="anchor"/>` 显示锚点与当前地址，`url="…"` 可重设。

### 三、失败先清场

`longText` 附件全失败时先 `cleanNow()` 再 `sendChunked`，避免半截附件状态带进下一句。

### 四、JS 侧

`agent.js` 导出 `snap()` / `clean()`；`clean()` 复用内部 `dismissModal` 与 `clearInput`，附件卡片用 `[class*="file-item"]` 等五类选择器兜底。

## 八十二、1.75：附件入口两级展开、页面结构体检

### 一、两级展开

DeepSeek 的附件入口是「+」→ 菜单 → 「上传文件」两级。`webcore` 新增 `T.openAttach2()`：在可见元素里找文本含 `上传文件/上传文档/文档/txt/pdf/docx/upload file/document/attach file` 且尺寸达标（宽≥20、高≥12）的项点击。

`uploadToPage` 改为：一级 `openAttach()` → 等 500ms → 查 `attachInfo` → 仍无 → 二级 `openAttach2()` → 等 650ms → 再查。失败时把两级各自返回的字符串一并输出。

### 二、`probeChat`

`T.probeChat()` 返回输入框类型/`maxlength`/字数、前 14 个可见按钮（`left,top` + 类名或 aria-label）、文件框数、附件块数、`[class*="markdown"]` 数、当前 URL。对应 `<page do="probechat"/>`。

### 三、容量

`TXT_FILES` 5 → 8（站点一般允许 10 个附件，留余量）。

### 四、一致性

`checktools.py` 通过，`webcore.js` 语法检查通过。

## 八十三、1.76：发送三层兜底、站点档案层、源码分层

### 一、发送判定重写

旧逻辑：`waitDelivered(1800ms)` 一次不成立 → 抛「输入框清空了，但对话里没出现这条消息」。

问题：页面 JS 被占满时（实测 `1.873s`/`2.466s` 单次 evaluate），React 渲染被推迟，1.8 秒内必然判死。用户截图里的绿字就是这个误判。

新链路：

| 层 | 动作 |
| --- | --- |
| 一 | 候选按钮 ×3、回车、Ctrl+回车、`form.requestSubmit` 轮流试，每条通路等 1.8 秒 |
| 二 | `deliverDeep(12000ms)`：正文样本计数增加 / 用户气泡 +1 / 会话地址变化 / 输入框空且「停止生成」出现，四信号任一即成功 |
| 三 | `resendSame()`：清输入框 → 重新 `typeText` → 再点 → 再等 10 秒 |

仍失败才抛，错误串带现场：`ctx.user→userBubbles()`、`chip0→chips()`、正文长度变化、`generating()`、输入框剩余字数。

新增 `blockText()`：命中「请求过于频繁 / 请先登录 / 验证码 / captcha」直接抛，不进入重试，避免加剧限流。

`Agent.sendBlock` 的 `flag=false` 分支新增：`why` 含「没发出去」且 `recoverResend < 1` → `cleanNow()` → `taOk` 不成立则 `recover()` → 递归补发一次。

### 二、站点档案层 `site/SiteBook.java`

13 站 + `GENERIC`。字段：`key/name/hosts/conv/ai/user/plus/max/files`。

- `Agent.longAtNow()` = `max × 0.7`（ds 21000、豆包 14000、通用 11200），替代固定 `LONG_AT=12000`
- `Agent.txtCharsNow()` = `max × 0.55`，夹在 6000~18000
- `Agent.txtFilesNow()` = `files`，夹在 2~8
- `agent.js` 的 `replyPool()` 头部并入 `siteList('ai')`
- 注入时下发 `window.__tyxySite`，导出 `Tyxy.site/siteMax/siteFiles/userBubbles/convKey/deliverProbe`

### 三、新动作

`<page do="site"/>`、`<page do="deliverprobe"/>`。

### 四、构建

`build.sh` 的 ecj 输入增加 `src/com/tyxy/agent/*/*.java`，否则子包不参与编译（本次首次踩到）。

### 五、开发指南

新增分层表与拆层判据：站点层 / 桥接层 / 能力层 / 编排层 / 表达层 / 页面层。

## 八十四、1.77：ChaGPT 实测接入、入口下钻、resend、core 分层

### 一、chagpt.ai 实测结论（真打开、真发消息）

| 项 | 实测 |
| --- | --- |
| 入口 | `https://chagpt.ai/zh` 是介绍页，只有「免费开始对话」；对话页 `/zh/chat` |
| 输入框 | `textarea`，placeholder「随便问点什么…」，`maxLength = -1` |
| 发送键 | `button[aria-label="发送"]`，空输入 `disabled` |
| 用户气泡 | `.bg-gpt-bubble`（发送后立刻 +1） |
| 回复块 | `.prose-chat` |
| 生成中 | `button[aria-label="停止生成"]` |
| 附件 | `input[type=file]` 数量为 0，接不了 |
| URL | 恒为 `/zh/chat`；「新建对话」只清空内容不改地址；刷新后会话仍在（本机存储） |

因此 `SiteBook` 里 `cg` 档案：`conv=""`（不拿地址当信号）、`ai=[".prose-chat"]`、`user=[".bg-gpt-bubble"]`、`plus=[]`、`max=20000`、`files=0`、`wait=22000`。

`Site` 表新增「ChaGPT免费」，home 直接指向 `/zh/chat`。

### 二、`files<=0` 语义

`LongText.send` 开头判断站点 `files<=0` → 直接 `chunked`，不尝试上传。避免在无附件站白点两轮、白等 1.1 秒、还可能把页面点乱。

分片步长改为 `cap × 0.3`（3000~8000），由站点上限推导，不再写死 3000/4000。

### 三、入口下钻 `<page do="enter"/>`

`webcore.T.enterChat()` 在可见 `a/button` 里按「免费开始对话 / 开始对话 / 打开对话 / 进入对话 / 开始使用 / 立即体验」匹配点击；Java 侧轮询 `T.chatReady()` 20×400ms，等到输入框才回报。

### 四、`<resend/>`

`Agent.pendSave(text)` 在 `sendBlock` 入口写入 `pend.<site>`，成功路径 `pendClear()`。`<resend/>` 取出重发，失败保留。

### 五、性能

- `deliverDeep` 采样 320ms → 700ms，全文比对 3 轮一次
- `readAck` 遇 `jsBusy>2` 先让 120ms
- `SiteBook.wait` 按站给确认窗口（cg 22000 / cl·gpt 20000 / px·gk 18000 / 其余 12000）

### 六、core 分层

`core/LongText.java`（阈值 + 切片 + 写 txt + 分片 + 无附件分流）、`core/PageHeal.java`（锚点 + 快照 + 清场 + 逐级恢复）。`Agent` 保留同名一行委托，调用点零改动。

`build.sh` 之前已改为 `src/com/tyxy/agent/*/*.java` 一并编译，子包才生效。

## 八十五、1.78：默认站 gpt.me、nokeep 实测接入、随机会话地址层、可见性真 bug

### 默认站换成 gpt.me
`Site.DEFAULT` 从 `https://chat.deepseek.com/` 改成 `https://gpt.me/zh/chat`。装完第一次打开直接落在对话页，免登录、免注册、免 key。
注意不是 `https://gpt.me/zh/`：那个首页是一万多像素的营销长页（实测 `document` 高度 10012），真正的对话页是 `/zh/chat`（实测高度 993，输入框 `#cg-input` 在）。

### gpt.me 实测结论
- 首页 hero 输入框 `#hero-q`（placeholder「随心提问」），回车只会跳到 `/zh/chat` 并把文字带进输入框，**并不发送**；真正的发送只能点 `aria-label="发送"`（空输入时 `disabled=true`，有字后解除）
- 发送成功后地址变成 `https://gpt.me/zh/chat#<随机串>`（实测 `#2c86vy4u0cmu`，11 位）
- 用户消息 `.cg-msg.cg-msg-user`（内含 `.cg-bubble`）；AI 消息 `.cg-msg.cg-msg-ai` 内含 `.cg-md`（纯正文）与 `.cg-msg-body`（正文 + 模型名，有噪音）
- 额度 `#cg-credits` 显示「今日还剩 N 条免费消息」，`#cg-credits-n` 只有数字；实测 5 → 4 → 3，每发一条减一
- `input[type=file]` 为 0，接不了附件
- 新对话按钮在侧栏，文案是「开启新对话」
- 带 hash 的地址重新打开，历史消息还在（实测 u=1、a=1、正文「明白」），所以「记住地址下次直接回」这条路成立
- `/zh/chat` 无 hash 就是新的空对话（`.cg-thread.is-empty`），侧栏历史条目是 `a → /zh/chat#<hash>`

### nokeep.ai 实测结论
- `https://nokeep.ai/zh/free-ai-chat` 只是 SEO 介绍页，页面上的「开始聊天」指向 `/chat?new=1&lang=zh`，进去后 URL 变 `/chat?lang=zh`
- 首次进入有 onboarding `dialog`「想问什么都行」带「跳过/下一步/试试」，点「跳过」关掉；不关之前 `querySelectorAll('textarea')` 返回 0（元素被遮），只能靠 `snapshot()` 读结构
- 输入框 `textarea.prompt-box__field`（placeholder「随便问点什么，仅保存在这台设备上。」）
- 发送键 `button.send-pill[aria-label="发送"][type=submit]`；空输入时 form 里只有「添加到消息」「语音输入」，发送键不出现
- **坑**：`.send-stop`（「停止生成」）常驻 DOM，平时 `opacity: 0`、生成时 `opacity: 1`，`offsetParent` 一直非空、`disabled` 一直是 false。旧判定会永远认成「正在生成」
- 用户消息 `.chat-bubble-user`；AI 正文 `.app-answer .md`；思考块 `.think-box` 完成后仍保留，读正文不能用整个 `.app-message.is-assistant`
- 发送后地址变 `/chat/<8 位>`（实测 `/chat/f2oe2xni?lang=zh`），直达该地址历史还在（实测 u=1、md=1、正文「收到」）
- 点输入框左边「添加到消息」(`.plus-btn`) 会生成 `input[type=file][multiple]`，accept 覆盖图片/PDF/epub/doc/ppt/xls/csv/txt/md/json/yaml/toml/sql/sh/py/js/ts/c/cpp/java/go/rs/rb/php/swift/kt/css/html/xml/log —— 这站能挂附件
- 侧栏：「新对话」「临时对话」「搜索全部」「设置」「关闭/打开对话列表」

### 修的真 bug：透明度为 0 的元素被当成可见
新增 `boxOk(el)`：`offsetParent` 为空（且不是 fixed）→ 不可见；`getBoundingClientRect()` 宽或高 < 2 → 不可见；`display:none` / `visibility:hidden` / `opacity <= 0.05` / `aria-hidden="true"` → 不可见。
接进四处：`generating()`、`usable()`、`candidates()`、`webcore` 的 `tech()` 自检。同类问题一次解决。

### 发送判定从三层变四层
`deliverDeep` 之后加 `recheck()`：再等 1.5 秒重新数气泡、比地址、比正文、看生成中，任一到就返回成功（不重发、不清框）。
仍失败才 `resendSame` 重填重发；JS 侧彻底失败抛错后，`Agent` 侧还有第 4 层 `refreshResend`（上限 1）：`reloadPageAndWait()` 刷新当前会话页 → 等输入框 `taOk` 回来 → 原样再发一次。
失败文案统一含「没发出去」，让上层能识别并走补发/刷新；命中 `blockText()`（限流/未登录/验证码/额度 0）不重试，直接停。

### 新增 core/Session：随机会话地址层
- `remember(a)`：当前 URL 匹配站点 `conv` 正则（或含 `/chat/<id>`、`#<id>`）就记进 `sess.<主域>`，并压进 `sesslist.<主域>`（最多 6 条，去重）
- `latest(a)`：上次记的地址；`show(a)`：当前地址是不是会话页 + 上次 + 最近 6 个
- `resume(a)`：直达上次那个地址，等 `taOk`；回不来自动转 `fresh`
- `fresh(a)`：按 `SiteBook.P.fresh`（「新对话/新建对话/开启新对话/新会话/New chat」）点按钮；点不着或无地址变化就回 `Site.home`
- `isConv(u)`：判定是不是会话地址
接点：`Agent` 发送成功 → `sessMark()`；`<page do="sess"/>`、`<page do="resume"/>`、`<page do="newsess"/>`

### 新增 core/SiteStat：站点成败统计
`ok(a)` / `bad(a, why)` 记 `stat.<主域>.{ok,bad,badrun,okAt,badAt,why}`；`line(a)` 输出一行人类可读；`check(a)` 组成完整体检：档案 `brief` + `Session.show` + `line` + `tech()` + 一句结论。

### 新增 <page do="check"/> 与 <page do="quota"/>
`check` 的结论分支按 `tech()` 里的 `input=0` / `send=0` / `quota=0` / `gen=1` 判，分别给「先下钻」「先写字让发送键出来」「额度没了」「等生成结束」，其余给「能用，直接发」。

### 新增 webcore T.tech()
一行技术面：`site= | addr= | input= | send=(label) | gen= | user=N | ai=N | quota=`。全走 `vis()` 同一套可见性判定。

### 低额度提醒
`Agent.lowQuotaWarn()`：发送成功后读 `Tyxy.quota()`，解析首段数字，`n <= 2` 就在对话里提醒一次（10 分钟内不重复）。

### 站点档案新增字段
`SiteBook.P` 加 `fresh[]`（新对话按钮文案）与 `quota[]`（额度选择器），`json()` 一并下发，`brief()` 末尾标「有额度显示」。`arr()` 改 public 供 core 层拼 JS 数组。

### 分层现状
站点层 `site/SiteBook` → 核心层 `core/{LongText,PageHeal,Session,SiteStat}` → 桥接层 `MainActivity.jsRun/readJs` → 能力层 `Exec/Screen/Files/FilePrep` → 编排层 `Agent` → 表达层 `Docs/README/介绍.txt` → 页面层 `assets/{webcore,webmini,agent}.js`。

## 八十六、1.79：线程与内存收口（core/Tasks）、页面巡检周期化、发送前预检

### 新增 core/Tasks：后台任务门面
以前后台动作就地 `new Thread(...)`，Mess 在 `Agent`（12 处）与 `MainActivity`（66 处）里。现在有统一入口：

| 方法 | 语义 |
| --- | --- |
| `run(name, body)` | 起一个命名任务；同名还在跑就复用，不重复起 |
| `restart(name, body)` | 先置停旧任务，再起一个新的 |
| `later(name, ms, body)` | 延时一次性，期间可被 `stop` 中断 |
| `every(name, ms, body)` | 周期执行，每轮检查停止标志 |
| `stop(name)` / `stopAll()` | 单独停 / 全停 |
| `busy(name)` | 这个任务还活着吗 |
| `snapshot()` | 在跑的任务清单 + 登记过的名字 + JVM 线程数 + 内存 |
| `threads()` | 线程组枚举（名字 + 是否守护）+ 内存 |

实现要点：
- 线程名统一 `tyxy-<任务名>`，全部 `setDaemon(true)`
- 任务体抛异常不再静默消失：走 `Sink` 写进对话日志，同时 `android.util.Log.e("tyxy-task", …)`
- `Tasks.setSink(...)` 在 `Agent` 的静态块里注册成 `Agent.log`
- `STOP` 是每名字一个标志位，`spawn` 会重置为 false，所以停过还能再起

### 落地：两个手动发送线程 + 一个巡检
- `sendBig` → `Tasks.restart("manual-big", …)`
- `sendFullManual` → `Tasks.restart("manual-full", …)`
- 新增 `Agent.armHealth()`：`Tasks.every("page-health", 45000, …)`，只在 `running && !busy` 时跑；`taOk(snapNow())` 连续 3 次为假（约 135 秒）才 `recover()` 一次，并在对话里说明。`Agent.stop()` 里 `Tasks.stop("page-health")`。

### 新增 <page do="thr"/> / <page do="tasks"/>
`thr`（也认 `mem`）输出线程组枚举（最多列 40 个，带守护标记）与堆占用；`tasks` 输出在跑任务与登记名。卡顿、越用越慢、怀疑泄漏先看这两个，不靠感觉。

### 新增 <page do="pre"/> 发送前预检
`Tyxy.pre()` 返回一份 JSON：`box`（框里字数，-1 表示没输入框）、`chip`（附件块数）、`quota`/`quotaText`、`gen`、`send`（发送键可点吗）、`user`、`conv`、`block`、`files`、`max`、`addr`。
`MainActivity.preText()` 解析后按优先级给结论：`block` 非空 → 发不出去；`box<0` → 没输入框；`gen==1` → 等生成；`quota==0` → 额度用完；`box==0 && chip==0` → 空态正常；`send==0` → 发送键不可点，先发短的或用 `probechat`；其余 → 可以发。

### 这一版为什么先做线程而不是继续铺功能
`MainActivity` 已经 1.7 万行、66 处裸线程，`Agent` 3 千行、12 处。再往上堆功能，出问题时连「是哪个线程在干什么」都说不清。
先把「起任务」这件事收成一个门面，后面所有周期动作（巡检、看门狗、备份、探活）都走它，才有资格谈「一目了然、快速定位」。

`MainActivity` 里那 66 处暂不动（都是 UI 侧短任务，改了收益小于风险），但新代码必须走 `Tasks`，这条写进开发指南。

## 八十七、1.80：站点档案不再虚设（外站兜底档案 + 审计）、清理动作、线程门面两处真 bug

### 这一版在补的不是功能，是"看着有其实没有"
站表 28 站、专用档案 17 个。剩下 11 站一直走通用兜底，而通用兜底的确认窗口是 12 秒——外站首字常常 15~25 秒才出，结果就是"发出去了却报没发出"。
这不是小毛病：用户看到"没发出"就会重发，重发就重复提问，重发还会把额度烧掉。
所以这版先做 `SiteBook.extra()` / `guess()`：按域名给每一类外站单独兜底，确认窗口 20~26 秒，对话地址正则按各家真实形态给，入口词表中英两套。没实测过的站明确标"未实测，按外站兜底"，不装。

### 站点档案的三层结构（现在是这样，以后照这个加站）
1. `Site.java` 的 `all()`：站表，只管"叫什么、主页在哪、代号是什么"。
2. `SiteBook.ALL`：实测过的专用档案，选择器来自真实页面，`fresh/quota` 字段写清"这一站长什么样"。
3. `SiteBook.guess()`：没实测过的外站兜底，只保证"确认窗口够长、对话地址能认、入口能点"，不保证选择器精确。

`<page do="audit"/>` 就是照这三层给结论：专用档案 / 外站兜底 / 对不上 / 未实测，四个状态分开数。
以后加站的标准动作变成：先 `audit` 看它是哪种，再决定要不要补一条真实档案。

### 顺手清掉的死代码
`SiteBook.static{}` 里对 `cl`/`gpt`/`px`/`gk` 设 `wait` 的四段分支永远走不到——`ALL` 里根本没有这几个 key，这个 `static{}` 是遍历 `ALL` 的。
这种代码最坑：改它不生效，还以为自己改好了。已删。

### 两个"看起来能跑其实在漏"的 bug
- `Tasks.mb()`：`(m/10)+"."+(m%10)` 把 5MB 显示成 `0.5MB`。整除和取余用错了位。改成先算整 MB 再算十分位。
- 同名任务重复注册会漏线程：旧实现 `spawn` 里 `put(name, t)` 会把 `STOP` 重置为 false，而旧线程还在 `while(!stopped(name))` 里读这张表，于是它读到 false 就继续跑——永远不会退出。巡检每重新 arm 一次就多一条线程。
  新实现：每个任务自带一个 `Flag`（volatile boolean），`Job` 持有 `thread + flag`，`later`/`every` 闭包直接捕获自己的 flag，不再查表；`spawn` 前先 `retire(name)`（halt 旧 flag + `join(400)`）。
  这条和上一版"线程收口"是一体的：收口不是为了好看，是为了这种问题能被定位。

### `House` 清理层
`core/House`：`sweep()` 删过期截图（`s_*.png` > 5 分钟、`shots/*`、`pick/*` > 1 小时），`Runtime.gc()`，输出前后堆对比；`tidy()` 包一层给 `<page do="gc"/>` 用。
刻意不做两件事：`clearFormData()`、`clearSslPreferences()`。前者清表单记忆，后者清 SSL 状态，都要求用户重新点同意/重新输账号，收益远小于代价。

### 内存视图的语义分家
`<page do="thr"/>` 只看线程；`<page do="mem"/>` 走完整的 `Gadgets.mem()`（应用堆 + 系统内存 + 内部/外部存储）再附线程快照。
两个动作以前混着返回，看的人分不清"到底是线程吃满还是存储吃满"。

## 八十八、1.81：站点可用性分区（实测）、搜索页硬闸、代号撞车、取值优先级反转

### 这一版先把"哪些站其实不能用"说清楚
逐站真机实测（不是查资料，是真打开）：

| 站 | 实测 | 结论 |
|---|---|---|
| ChatGPT / Grok / Perplexity / Poe / Mistral | `upstream connect error … connection timeout` | 国内直连打不开 |
| Claude | 跳 `claude.com/app-unavailable-in-region` | 地区封锁 |
| Copilot | `ERR_EMPTY_RESPONSE` | 打不开 |
| 知乎直答 | 302 到 `www.zhihu.com/signin` | 必须登录，且首页不是对话页 |
| 讯飞星火 | 落地页 → `/desk`，无输入框 | 必须登录 |
| 商量 | textarea 在，placeholder「点击登录…」 | 必须登录 |
| 夸克 | `textarea` placeholder「请输入要搜索的内容」 | **是搜索引擎，不是对话站** |

28 站里真正"直连就能用"的是 16 站。剩下 12 站不是删掉，是**标出来**：`Site.access()` 返回 `OK / NOLOGIN / VPNONLY / ISPSEARCH`，`Site.note()` 给人话，列表、`<site do="list"/>`、`<page do="audit"/>` 三处都带。

### 搜索页硬闸（防提示词外泄）
这条是保命的。`Agent.sendBlock()` 第一件事现在不是打字，是判当前 URL 是不是搜索引擎（`Site.isSearch`：quark.sm.cn / baidu / bing / google / so.com / sogou / duckduckgo / yandex / brave）。
命中就拒发、写 `lastSendWhy`、回一条明确原因。放在 `longText` 之前，所以长文本分片、补发、续写全部同一道闸。
以前夸克这类站留在表里，只要程序在那个页面上执行"输入+回车"，内容就直接进了搜索框——那不是 bug，是泄露。

### 代号撞车：Gemini 一直在用 gpt.me 的档案
`Site.all()` 里 Gemini 和 GPT.me 都是 `gm`。`SiteBook.of()` 按 host 匹配，Gemini 的 host 不在 `ALL`，于是落到兜底；但 `SiteStat`、`audit`、按 code 找档案的地方全按 `gm` 取，拿到的却是 gpt.me 的档案（`.cg-md` / `.cg-msg-user`）。
audit 还会显示"档案对得上"——**这比没有档案更坏，因为它让你相信它是好的**。
已改 `gmi`，并在 audit 里加了代号重复检测，以后再撞会直接报「⚠ 代号冲突」。

### 取值优先级反转（取错正文的根因）
`replyPool()` 原顺序：`siteList('ai')`（Java 下发）→ `preset.reply`（按域名实测）→ `learned`（用户手点）→ `REPLY_SEL`（通用）。
Java 下发的 `ai` 对 16 个国内站都是 `AI_STD`（`[class*="markdown"]` 这种宽泛选择器），排第一 → **精确的永远轮不到**，用户点学的也永远不生效。
现在：`learned` → `preset.reply` → `siteList('ai')` → 通用。
`userBubbles()` 也从"取所有选择器命中数的最大值"改成"按精确度序取第一个合理命中，≥400 视为误命中跳过"。原来只要有一个宽泛选择器误命中，气泡计数就爆，发送判定跟着错。

### 三层站点配置，各自管什么（写进开发指南）
1. `assets/agent.js` 的 `PRESET`（按 host）：页面内真实执行的选择器——输入框、发送键、附件、回复区、功能开关。**最细，优先。**
2. `site/SiteBook.java`（按 host/code）：策略参数——确认窗口、对话地址正则、附件上限、额度选择器。**不负责精确选择器。**
3. `site/Site.java`（站表）：站名、主页、代号、可用性（`access`）。
三层都要改的时候，改 1 影响最直接，改 3 只影响"列表里怎么显示/能不能发"。

## 八十九、1.82：独立空间（换身份重算次数）、设备指纹、gpt.me 全功能实测接入

### 独立空间在做的事，以及它的边界
`core/Box`：每个空间一套独立的 cookie / 缓存 / 表单 / 本地存储 / 设备指纹。
- `newBox`：先 `backup` 当前空间的 cookie（按已知 host 逐个 `getCookie` 存进 SharedPreferences）→ `wipe`（`removeAllCookies` + `WebStorage.deleteAllData` + `clearCache/FormData/History/SslPreferences` + `WebViewDatabase.clearFormData`）→ 生成新指纹 → `reload` → `probeQuota`
- `switchTo`：`backup` 当前 → `wipe` → 应用目标空间指纹 → `restore`（逐条 `setCookie`）→ `reload`
- **边界必须说清**：清掉的是本机数据。如果站点按 IP 计次（gpt.me 的「今日还剩 N 条」很像这种），换空间没用。所以 `quotaAfter()` 会对比切换前后的数字，**给出结论而不是给个按钮了事**：
  - `now > before` → 次数记在本机，这招有效
  - `now <= 0` → 按 IP 算的，得换网络（代理 / 换 Wi-Fi / 切流量）
  这个判定是这套功能唯一有价值的部分——没有它，用户只是多了一个"点了没反应"的按钮。

### 设备指纹（core/Finger）
只动这些：UA（机型池 × Android 10~14 × Chrome 108~126）、`navigator.hardwareConcurrency`、`deviceMemory`、`webdriver`、`platform`、`vendor`、`plugins.length`、`connection.effectiveType`、Canvas `toDataURL` 尾部噪声、`WebGLRenderingContext.getParameter` 的 vendor/renderer、`AudioContext` 振荡器频率微扰。
**刻意不动**：`screen.*`、`devicePixelRatio`、时区、语言。改这三样会带来布局错位、时间错乱、语言突变，用户能立刻感觉到"软件坏了"。隔离强度靠代理，不靠伪造这些。
注入两个时机：`onPageStarted`（赶在站点脚本算指纹前）+ `inject()`（保底）。UA 走 `WebSettings.setUserAgentString`，SSR 也看得到。

### gpt.me 实测清单（这一站功能最多，逐个接上）
| 能力 | 选择器 / 事实 |
|---|---|
| 输入框 | `#cg-input`（textarea，placeholder「问点什么吧」） |
| 发送 | `#cg-send.cg-send` / `button[aria-label="发送"]` |
| 模型 | `#cg-model`：GPT-6 Luna（高速）/ GPT-6.1 Terra（深度思考）/ GPT-6 Sol（最强） |
| 思考开关 | `#cg-think`，`aria-pressed` 可读可切 |
| 添加图片 | `#cg-attach`，2 个 file input：`image/jpeg,png,webp,gif` 与 `application/json`，**均 multiple=false** |
| 回复区 | `.cg-md`（`.cg-msg-body` 带「GPT-6 Luna」噪音，不能整体取） |
| 用户气泡 | `.cg-msg-user` |
| 额度 | `#cg-credits`「今日还剩 N 条免费消息」/ `#cg-credits-n` 纯数字 |
| 新对话 | `#cg-new` / `#cg-new2`「开启新对话」 |
| 其它 | 提示词库 `#cg-open-prompts`、智能助手 `#cg-open-assist`、设置 `#cg-open-settings`、语言 `#cg-lang-btn`、分享 `#cg-share`、侧栏折叠 `#cg-collapse` |

**关键判断**：它不收 txt/pdf/doc，所以 `SiteBook` 里 `files` 保持 0（长文本走分片是对的）。`files` 只被 `LongText` 使用，不影响图片上传。

### 结构上新增的第一层：身份
`core/` 现在四层职责清楚：
- `Tasks` 线程 · `House` 磁盘/堆 · `Session` 会话地址 · `SiteStat` 成败
- 新增 `Box` 身份空间 · `Finger` 设备指纹
以后凡是"这台机器看起来是谁"的东西，都归 `Finger`；凡是"这个身份带了哪些数据"的，都归 `Box`。不要再往 `MainActivity` 里塞。

## 九十、1.83

### 一、多用户模式 = 换机器，不是清数据
1.82 写成"清 cookie/缓存"，是错的。用户纠正后重做：新建 `core/Persona`，一个种子派生一整套**自洽**画像（14 台机型 × 8 种 GPU，字段互相对得上），页面可读的每一项都被覆盖：UA/UA-CH、platform/vendor/product、核数/内存、屏幕四项+dpr、触点数、webdriver、plugins、connection、Canvas 尾部噪声、WebGL/WebGL2 GPU 串、AudioContext 频率、字体探测、window.chrome。

`Box` 相应升级：`pKey/pKeySet/persona/now` 带静态缓存（避免 `onPageStarted` 每页写盘）、`cacheClear`、`purgeWeb`（补清 IndexedDB / CacheStorage / ServiceWorker，`WebStorage.deleteAllData()` 清不到这些）、`personaText`。`wipe/newBox/switchTo/del` 全部走 Persona，`persona.<box>` 存种子串。`Finger` 退为兼容层（老空间没有 persona 时用它的种子兜底）。

对话页与浏览页两处 `onPageStarted` 都注入 `Box.now(this).js()`，`inject()` 里再前置兜底一份——覆盖所有 tab，不只当前页。

### 二、默认站改 chagpt.ai
`Site.DEFAULT = https://chagpt.ai/zh/chat`（免登录可对话），首装即用。

### 三、能力条：网页有什么，对话页就有什么
不写死表，让页面自己报：`capBoth()` 先 `Tyxy.togs(true)` 拿 `{n,on}`（带开关状态），拿不到退 `Tyxy.feat()` 只拿名字；`capFill` 用 `chip()` 渲染（开 `● ` + ACC 色 / 关 `○ `），点击走 `Tasks.run("cap-tap")` → `siteTool("tap", name, "")` → `chatAdd` → 重新 `capRefresh`（1.5s 防抖，`onPageFinished` +2.6s 触发，首启 +9s 触发）。位置在快捷条下、输入行上，高 30dp，无功能时 `GONE` 不占位。

AI 侧对齐：`<site do="cap"/>`（也认 `caps`/`能力`）输出带状态的编号清单 + 额度，`<site do="tap" name="…"/>` 点选。

### 四、教程补齐「界面上有的，命令里全有」
`Docs` 增加对照段：站点菜单→`<site>`/`<box>`、设置项→`<panel>`/`<cfg>`、输入框快捷→`<panel do="clear"/>`/`<clip/>`/`<pdf/>`/`<img/>`/`<page/>`/`<doctor/>`、能力条→`<site do="cap|tap"/>`、多窗口→`<page do="open|new|close|tabs|tabnew|switchtab|tabclose|go|back|forward|reload|size"/>`、空间→`<box do="new|switch|del|list|persona|test"/>`、其余 `<cron/>` `<bak/>` `<memo/>` `<history/>` `<log/>` `<panel do="crash"/>`。命令改配置后必须回报新值。

### 五、修
`Docs` 一处字符串拼接写错（`\ ` 反斜杠空格），导致整段落不下来。

## 九十一、1.84

### 一、`Persona` 加形态维度：一个空间可以是手机，也可以是电脑
`Persona` 新增 `desk` 字段与 `DESKS[7]`（Win10/11 × 4、macOS × 2、Linux × 1）。字段扩展：`uap/uapv/plat/touch/mobile`，桌面走 `DeskGpu.POOL[6]`（ANGLE + GTX 1660S / RTX 3060 / UHD 630 / Iris Xe / RX 580 / Apple M1）。

同一套 `js()` 按形态分支：UA-CH 的 `mobile`、`platform`、`platformVersion`、`architecture/bitness`、`model`（桌面为空串）全部跟着走；`maxTouchPoints` 桌面为 0；`navigator.connection` 桌面不注入；字体白名单桌面加 Arial/Segoe UI/Calibri/Consolas/PingFang 等。

`key()` 带形态后缀（`…D` / `…P`），`CACHE_KEY` 也带，防止同一 seed 两种形态互相覆盖。

### 二、`deskJs()`：桌面形态的两个必要补丁
1. **viewport 覆写** 成 `width=1280`，否则桌面布局挤成一条。
2. **hover 桥**：桌面站靠 `mouseenter` 展开的菜单，手机 WebView 没有 hover 事件，表现为"点了没反应"。桥的做法是在 `touchstart` 捕获阶段，沿祖先链最多 5 层派发 `mouseover` / `mouseenter` / `mousemove`（带真实坐标），`passive:true` 不阻塞滚动，`__tyxyHover` 防重复挂载。

### 三、`Box` 支持形态
`isDesk/setDesk`（存 `form.<box>` = desk/phone）、`jsOf(c)` 统一出口（`p.js() + p.desk ? deskJs()`），`newBox` 继承当前形态并落 `form.<新空间>`，`personaText` 桌面/手机两套输出。`reload()` 提升为 public。

### 四、注入与视口统一
`MainActivity` 三处注入全部改走 `Box.jsOf(this)`；对话页 `WebSettings` 的 `setUseWideViewPort/setLoadWithOverviewMode` 跟 `isDesk` 走；新增 `applyShape(WebView, boolean)`；切空间（UI 与 `<box do="switch">` 两条路）都补了形态同步，避免"身份换了视口没换"。

### 五、能力条加通用兜底
`capBoth()` 三级：`Tyxy.togs(true)`（带开关状态）→ `Tyxy.feat()`（只有名字）→ **通用扫描**（`button,[role=button],a[class*=btn],[class*=button],[class*=tool],[class*=act]`，按 `getBoundingClientRect` 尺寸 + `display/visibility/opacity` 过滤，取 aria-label/title/data-tip 或 innerText 去空白，去重取前 14）。第三级让没有预置档案的站点也有能力条。

### 六、工具与教程
- `<page do="desk|phone|form|shape"/>`：切形态 / 查形态（`form` 无参只读，切完自动 `reload`）。
- `<box do="form" value="desk|phone"/>`、`<box do="desk"/>`、`<box do="phone"/>`：同一能力走 box 通道。
- 站点菜单加倒数第一项「电脑环境（桌面身份 · 拿站点完整版）… 现在：开/关」，`shapeDlg()` 三项：手机身份 / 电脑环境 / 看身份（带复制全文）。
- `Docs` 补「电脑环境」整段：为什么开、什么时候关、两条命令。
