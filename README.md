# 蜥蜴AI

安卓上的自动化 AI 助手。把网页版大模型当大脑，手机当手脚：跑命令、读写文件、看屏幕点屏幕、截图、装应用、定时任务、查定位、启停服务。网页只负责想，执行全在本机。

- 包名：`com.tyxy.agent`
- 当前版本：v1.84
- 作者：田园蜥蜴工作室
- 与「田园协议修改器」同一作者，两者独立：修改器是免 root 的框架容器，蜥蜴AI 是自动化客户端

## 1.84 更新

1. **电脑环境（桌面身份）**：每个空间可选手机身份或桌面身份。桌面形态下 UA / UA-CH / platform / 触点数 / 核数内存 / 屏幕 dpr / GPU 串 / viewport 整套换成桌面，并补了一层「触摸 → hover/mouseover/mousemove」的桥，解决桌面站菜单靠悬停展开、手机 WebView 点不开的问题。命令：`<page do="desk"/>`、`<page do="phone"/>`、`<page do="form"/>`；界面上在站点菜单最后一项。
2. **「这一页能点什么」通用兜底**：读不到站点预置功能时，扫页面可见按钮（按可见区域、尺寸、可见性过滤、去重取前 14 个）铺到胶囊条，任何站点都有能力条。
3. **形态与空间绑定**：切空间连形态一起切，不会留下「身份换了、视口还是旧的」。
4. 教程补「电脑环境」一节：什么时候开、什么时候关、怎么切。

历史更新与完整功能说明见 `介绍.txt`，完整手册见 `完整手册-README.md`。

## 能力

- **空间（多用户）**：一个空间一整套自洽的机器画像（机型 / Android 版本 / Chrome 版本 / 屏幕 / dpr / 核数 / 内存 / GPU / Canvas 与 WebGL 噪声 / 字体与 AudioContext），14 台常见机型可选，切换空间连 cookie、缓存、IndexedDB、ServiceWorker 一起清；`<box do="new|switch|del|persona|test"/>`。
- **站点适配**：`site/SiteBook` 16 站 + 通用兜底，统一给字数上限、附件上限、回复块候选、会话 URL 规则、发送确认窗口。新增站点只改 `ALL` 数组一处。
- **长文**：`core/LongText` 按站点算阈值、智能切片、写 txt、分片发送，无附件站直接分片。
- **恢复**：`core/PageHeal` 锚点 + 现场快照 + 逐级恢复（清理 → 直达原对话 → 刷新），发送失败不会把页面带跑偏。
- **会话地址**：`core/Session` 记住随机会话地址，能列出、回去、开新的。
- **执行**：`Exec` root/sh 双路，超时杀进程树；`Screen` 无障碍读屏点击滑动输入截图，三级降级（无障碍 / 投屏 / shell）；`Guard` 拦危险命令并弹确认。
- **长记忆**：`Memo` 的 memory.md，可读可追加可重写，超长自动折叠。
- **定时与任务**：`Cron` + `CronReceiver` 定时触发；`core/Tasks` 统一线程门面（run / later / every / restart / stop）带任务清单与内存快照。
- **外部接口**：`Mcp` 提供 MCP 接口，`Lan` 局域网访问，`Bridge` 注入 `TyxyAgent` 给页面用。

## 源码结构

```
源码/
  AndroidManifest.xml      权限、minSdk 23、无障碍与前台服务
  build.sh                 无 Gradle 构建（aapt2 + ecj + d8 + zipalign + apksigner）
  checktools.py            构建前自检工具链
  ks.p12                   签名密钥 alias=agent 口令=agentpass，升级必须复用
  assets/agent.js          页面侧全部逻辑（ES5，兼容 Chrome 66+）
  assets/webcore.js        WebView 内核页逻辑
  assets/webmini.js        精简页逻辑
  res/                     图标、无障碍配置、字符串
  libs/                    shizuku / dhizuku 接口 jar
  src/com/tyxy/agent/      主程序约 100 个类
  src/com/tyxy/agent/core/ Box Finger House LongText PageHeal Persona Session SiteStat Tasks
  src/com/tyxy/agent/site/ SiteBook
  开发指南.md              接手必读：数据流、分层约定、判据
```

分层约定：站点差异进 `site/`，跨站成组能力进 `core/`，单一动作进能力层（`Exec`/`Screen`/`Files`/`FilePrep`），调度与失败退让进编排层（`Agent`），文案进 `Docs`/README，DOM 只留在 `assets/*.js`。

## 构建

需要 Android SDK 的 `build-tools`（aapt2、d8、zipalign、apksigner）与 JDK、ecj，路径在 `build.sh` 顶部配置。用 `checktools.py` 先自检，再执行 `bash build.sh`，产物按版本号命名。

## 发布

每个版本的 Release 带三样：`蜥蜴AI-v<版本>.apk`、`TyxyAI-src-v<版本>.zip`（源码整包）、`SHA256SUMS.txt`。只发 arm64 与通用包中的实机可装版本，下载后可对照校验值。
