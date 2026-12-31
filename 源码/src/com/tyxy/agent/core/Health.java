package com.tyxy.agent.core;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Environment;

import com.tyxy.agent.Fs;

import java.io.File;
import java.util.ArrayList;

public final class Health {

    public static final long HEAP_HARD = 85L;
    public static final long HEAP_SOFT = 70L;
    public static final long FILES_WARN = 200L * 1024L * 1024L;
    public static final long CACHE_WARN = 120L * 1024L * 1024L;
    public static final long FREE_MIN = 800L * 1024L * 1024L;
    public static final int THREAD_WARN = 48;
    public static final int TASK_WARN = 24;
    public static final int TICK_WARN = 14;
    public static final int BUSY_TIP = 1;
    public static volatile boolean a11ySvc = false;
    public static volatile String forePkg = "";
    public static volatile String foreName = "";

    public static void setPkg(String pkg) {
        setPkg(pkg, "");
    }

    public static void setPkg(String pkg, String name) {
        forePkg = pkg == null ? "" : pkg;
        foreName = name == null ? "" : name;
    }

    public static String foreText() {
        if (forePkg.length() == 0) {
            return "";
        }
        return foreName.length() == 0 ? forePkg : forePkg + "（" + foreName + "）";
    }

    public static String pkgLine() {
        return forePkg.length() == 0 ? "前台应用：还没读到" : "前台应用：" + foreText();
    }

    public static void setA11y(boolean on) {
        a11ySvc = on;
    }

    public static String a11yLine() {
        return a11ySvc ? "无障碍：本应用的读屏服务已连上" : "无障碍：本应用的读屏服务没连上（读屏与点击都用不了）";
    }

    public static final int TOUCH_MIN = 8;
    public static final int TOUCH_LOW = 60;

    public static volatile int touchOk = 0;
    public static volatile int touchBad = 0;
    public static volatile int touchKeys = 0;
    public static volatile String touchText = "";

    public static synchronized void setTouch(int keys, int ok, int bad, String text) {
        touchKeys = keys;
        touchOk = ok;
        touchBad = bad;
        touchText = text == null ? "" : text;
    }

    public static int touchRate() {
        int all = touchOk + touchBad;
        return all <= 0 ? -1 : touchOk * 100 / all;
    }

    public static final class Snap {

        public String ver = "";
        public long code;
        public String model = "";
        public int sdk;
        public String abi = "";
        public long heapUsed;
        public long heapMax;
        public long dataFree;
        public long dataTotal;
        public long filesBytes;
        public int filesCount;
        public long cacheBytes;
        public int cacheCount;
        public int threads;
        public int tasks;
        public int tasksAlive;
        public int poolActive;
        public int poolPeak;
        public int poolReject;
        public int poolFail;
        public String poolFailLast = "";
        public int failCount;
        public int tickFail;
        public int taskFail;
        public String failBy = "";
        public boolean a11yOn;
        public boolean a11ySvc;
        public String a11yText = "";
        public String forePkg = "";
        public String foreName = "";
        public int slowN;
        public long slowAvg;
        public long slowPeak;
        public int touchOk;
        public int touchBad;
        public int touchRate = -1;
        public String touchText = "";
        public int appsMode;
        public int appsCount;
        public String appsNote = "";
        public int ticks;
        public boolean tickPaused;
        public int busy;
        public int partCount;
        public long partBytes;
        public boolean scanned;
        public long at;
        public final ArrayList<String> warns = new ArrayList<String>();
        public final ArrayList<String> tips = new ArrayList<String>();

        public long heapPct() {
            if (heapMax <= 0L) {
                return 0L;
            }
            return heapUsed * 100L / heapMax;
        }

        public long storeBytes() {
            return filesBytes + cacheBytes;
        }

        public String head() {
            return "v" + ver + " (" + code + ") · " + model + " · API " + sdk + " · " + abi;
        }

        public String mem() {
            return Size.human(heapUsed) + " / " + Size.human(heapMax) + "（" + heapPct() + "%）";
        }

        public String disk() {
            if (dataTotal <= 0L) {
                return "未知";
            }
            return Size.human(dataFree) + " 可用 / " + Size.human(dataTotal);
        }

        public String store() {
            if (!scanned) {
                return "还没扫（点体检里的扫描）";
            }
            return "files " + Size.human(filesBytes) + "（" + filesCount + " 个文件）· cache "
                    + Size.human(cacheBytes) + "（" + cacheCount + " 个文件）";
        }

        public String run() {
            return "线程 " + threads + " · 无障碍 " + a11yText + " · 应用 " + appsNote + "(" + appsCount + ") · 常驻任务 " + tasks
                    + "（在跑 " + tasksAlive + "）· 池活跃 " + poolActive
                    + " · 池峰值 " + poolPeak + " · 池满兜底 " + poolReject + " 次"
                    + (touchRate >= 0 ? (" · 点击成 " + touchRate + "%(" + (touchOk + touchBad) + ")") : "")
                    + (forePkg.length() == 0 ? "" : (foreName.length() == 0 ? (" · 前台 " + forePkg)
                            : (" · 前台 " + foreName)))
                    + (slowN > 0 ? (" · 交互均 " + Spend.sec(slowAvg)) : "")
                    + (failCount > 0 ? (" · 兜住异常 " + failCount + " 次") : "");
        }

        public String slowText() {
            if (slowN == 0) {
                return "交互耗时：还没有样本";
            }
            return "交互耗时：最近 " + slowN + " 次平均 " + Spend.sec(slowAvg) + "，最慢 " + Spend.sec(slowPeak);
        }

        public String timers() {
            return ticks + " 个" + (tickPaused ? "（已挂起）" : "（运行中）");
        }

        public int level() {
            if (!warns.isEmpty()) {
                return 2;
            }
            if (!tips.isEmpty()) {
                return 1;
            }
            return 0;
        }

        public String tag() {
            int l = level();
            return l == 2 ? "要处理" : (l == 1 ? "还行" : "正常");
        }
    }

    private Health() {
    }

    public static Snap collect(Context c) {
        Snap s = new Snap();
        s.at = System.currentTimeMillis();
        s.model = Build.MODEL == null ? "?" : Build.MODEL;
        s.sdk = Build.VERSION.SDK_INT;
        try {
            String[] ab = Build.SUPPORTED_ABIS;
            s.abi = ab != null && ab.length > 0 ? ab[0] : "?";
        } catch (Throwable t) {
            s.abi = "?";
        }
        if (c != null) {
            try {
                PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
                s.ver = pi.versionName == null ? "?" : pi.versionName;
                if (Build.VERSION.SDK_INT >= 28) {
                    s.code = pi.getLongVersionCode();
                } else {
                    s.code = pi.versionCode;
                }
            } catch (Throwable t) {
            }
        }
        Runtime rt = Runtime.getRuntime();
        s.heapMax = rt.maxMemory();
        s.heapUsed = rt.totalMemory() - rt.freeMemory();
        try {
            File d = Environment.getDataDirectory();
            s.dataFree = d.getUsableSpace();
            s.dataTotal = d.getTotalSpace();
        } catch (Throwable t) {
        }
        s.threads = Thread.activeCount();
        try {
            s.tasks = Tasks.namesSize();
            s.tasksAlive = Tasks.alive();
        } catch (Throwable t) {
        }
        try {
            s.poolActive = Pool.count();
            s.poolPeak = Pool.peak();
            s.poolReject = Pool.rejects();
            s.poolFail = Pool.fails();
            s.poolFailLast = Pool.failLast();
            s.failCount = Fails.count();
            s.tickFail = Fails.count("tick");
            s.taskFail = Fails.count("task");
            java.util.List<String> fl = Fails.lines(2);
            StringBuilder fb = new StringBuilder();
            for (int i = 0; i < fl.size(); i++) {
                if (fb.length() > 0) {
                    fb.append("；");
                }
                fb.append(fl.get(i));
            }
            s.failBy = fb.toString();
        } catch (Throwable t) {
        }
        try {
            s.appsMode = Apps.mode(c);
            s.appsCount = Apps.count(c);
            s.appsNote = Apps.shortState(c);
            s.ticks = Tick.count();
            s.tickPaused = Tick.paused();
        } catch (Throwable t) {
        }
        try {
            s.busy = Busy.busyCount();
        } catch (Throwable t) {
        }
        s.a11ySvc = a11ySvc;
        if (c != null) {
            try {
                android.view.accessibility.AccessibilityManager am =
                        (android.view.accessibility.AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
                s.a11yOn = am != null && am.isEnabled();
            } catch (Throwable t) {
                s.a11yOn = false;
            }
        }
        s.a11yText = !s.a11yOn ? "关" : (s.a11ySvc ? "开并已连上" : "系统开了但本应用服务没连上");
        s.forePkg = forePkg;
        s.foreName = foreName;
        try {
            s.slowN = Spend.samples();
            s.slowAvg = Spend.avg();
            s.slowPeak = Spend.peak();
        } catch (Throwable t) {
            s.slowN = 0;
        }
        s.touchOk = touchOk;
        s.touchBad = touchBad;
        s.touchRate = touchRate();
        s.touchText = touchText;
        judge(s);
        return s;
    }

    public static boolean scanStorage(Context c, Snap s, Fs.Stop st) {
        if (c == null || s == null) {
            return false;
        }
        long[] b = new long[1];
        int[] n = new int[1];
        File files = c.getFilesDir();
        File cache = c.getCacheDir();
        File ext = null;
        try {
            ext = c.getExternalFilesDir(null);
        } catch (Throwable t) {
        }
        Fs.sizeOf(files, st, b, n);
        if (ext != null && !ext.getAbsolutePath().equals(files == null ? "" : files.getAbsolutePath())) {
            Fs.sizeOf(ext, st, b, n);
        }
        s.filesBytes = b[0];
        s.filesCount = n[0];
        b[0] = 0L;
        n[0] = 0;
        Fs.sizeOf(cache, st, b, n);
        s.cacheBytes = b[0];
        s.cacheCount = n[0];
        scanPart(files, s, st, 0);
        if (ext != null && !ext.getAbsolutePath().equals(files == null ? "" : files.getAbsolutePath())) {
            scanPart(ext, s, st, 0);
        }
        scanPart(cache, s, st, 0);
        s.scanned = true;
        judge(s);
        return st == null || !st.cancelled();
    }

    static void scanPart(File dir, Snap s, Fs.Stop st, int depth) {
        if (dir == null || s == null || depth > 6) {
            return;
        }
        if (st != null && st.cancelled()) {
            return;
        }
        File[] fs = dir.listFiles();
        if (fs == null) {
            return;
        }
        for (int i = 0; i < fs.length; i++) {
            File f = fs[i];
            if (f == null) {
                continue;
            }
            if (f.isDirectory()) {
                scanPart(f, s, st, depth + 1);
                continue;
            }
            if (f.getName().endsWith(".part")) {
                s.partCount++;
                s.partBytes += f.length();
            }
        }
    }

    public static void judge(Snap s) {
        if (s == null) {
            return;
        }
        s.warns.clear();
        s.tips.clear();
        long pct = s.heapPct();
        if (pct >= HEAP_HARD) {
            s.warns.add("内存吃紧：已用 " + s.mem() + "，再长的对话或大文件容易失败");
        } else if (pct >= HEAP_SOFT) {
            s.tips.add("内存用到 " + s.mem() + "，可以顺手清一下太长的对话");
        }
        if (s.partCount > 0) {
            s.warns.add("残留 " + s.partCount + " 个 .part 临时包（" + Size.human(s.partBytes)
                    + "），是打包或诊断包被中断留下的；设置·数据与清理里点存储清理可一并清掉，启动时也会自动清 30 分钟前的");
        }
        if (!s.a11yOn) {
            s.tips.add("无障碍总开关是关的：读屏、按文字点、按编号点都用不了，只能截图 + 坐标点。"
                    + "要让它自己看界面点按钮，去 设置 → 无障碍 里打开本应用的读屏服务");
        } else if (!s.a11ySvc) {
            s.warns.add("无障碍总开关是开的，但本应用的读屏服务没连上：多半是服务被系统回收或权限被关。"
                    + "去 设置 → 无障碍 → 已安装的服务 里把它关掉再打开一次，然后 <auth/> 提醒系统重新绑定");
        }
        if (s.touchRate >= 0 && s.touchOk + s.touchBad >= TOUCH_MIN && s.touchRate < TOUCH_LOW) {
            s.tips.add("最近的点击成功率只有 " + s.touchRate + "%（成 " + s.touchOk + " / 败 " + s.touchBad
                    + "）：常见原因是列表已经滚走、控件被弹窗挡住、或同一句话点了多个同名元素。"
                    + "动手前先 <ui only=\"click\"/> 看当前可点项，别照旧坐标硬点；用 <hitmem/> 看哪些元素反复点不动");
        }
        if (s.slowN >= 3 && s.slowAvg >= Spend.WARN_AVG) {
            s.tips.add("最近 " + s.slowN + " 次交互平均要 " + Spend.sec(s.slowAvg) + "（最慢 " + Spend.sec(s.slowPeak)
                    + "）：读屏一次要遍历整棵界面树，界面越大越慢。动手前先用 <ui only=\"click\" max=\"40\"/> "
                    + "把范围缩小，或者干脆截图看坐标，别一句一句地反复读整树");
        }
        if (s.appsMode == Apps.LIMITED) {
            s.tips.add("应用列表只有 " + s.appsCount + " 个，是系统只允许本应用看见的部分；新版安装包里已带全量查询声明，"
                    + "Android 11 及以上的机器装上后能列全，个别厂商 ROM 仍限制则属厂商行为，可用带特权的机器查看完整清单");
        }
        if (s.failCount > 0) {
            StringBuilder fb = new StringBuilder();
            fb.append("兜住了 ").append(s.failCount).append(" 次异常");
            if (s.poolFail > 0) {
                fb.append("（后台线程 ").append(s.poolFail);
            } else {
                fb.append("（");
            }
            if (s.tickFail > 0) {
                fb.append("、界面定时器 ").append(s.tickFail);
            }
            if (s.taskFail > 0) {
                fb.append("、常驻任务 ").append(s.taskFail);
            }
            fb.append("）");
            if (s.failBy != null && s.failBy.length() > 0) {
                fb.append("，最近：").append(s.failBy);
            }
            fb.append("；功能可能只做了一半，可用 ‹fails/› 看按来源归好的明细，日志里也有上下文");
            s.warns.add(fb.toString());
        }
        if (s.poolReject > 0) {
            s.warns.add("线程池满过 " + s.poolReject + " 次，重活被兜底线程接走了（结果正确，但会更慢）");
        }
        if (s.dataFree > 0L && s.dataFree < FREE_MIN) {
            s.warns.add("数据区只剩 " + Size.human(s.dataFree) + "，下载和打包可能写不下");
        }
        if (s.scanned) {
            if (s.filesBytes >= FILES_WARN) {
                s.warns.add("应用数据占了 " + Size.human(s.filesBytes) + "（" + s.filesCount + " 个文件），建议清理脚本缓存与存档");
            }
            if (s.cacheBytes >= CACHE_WARN) {
                s.warns.add("缓存占了 " + Size.human(s.cacheBytes) + "，" + (s.cacheCount > 0 ? "有些是旧页面和旧包" : "") + "可以清");
            }
        }
        if (s.threads >= THREAD_WARN) {
            s.warns.add("线程数 " + s.threads + " 偏多，长时间用容易涨内存");
        }
        if (s.tasksAlive >= TASK_WARN) {
            s.tips.add("常驻任务有 " + s.tasksAlive + " 个正在跑（登记 " + s.tasks + " 个），任务页里停掉不用的会轻一点");
        }
        if (s.ticks >= TICK_WARN) {
            s.tips.add("界面定时器 " + s.ticks + " 个，超过 " + TICK_WARN + " 个就该看看有没有重复挂的");
        }
        if (s.tickPaused) {
            s.tips.add("界面定时器当前挂起（后台状态），回到前台会自动恢复");
        }
        if (s.busy >= BUSY_TIP) {
            s.tips.add("有 " + s.busy + " 个阻塞任务在跑，等它结束再动同一批文件");
        }
        if (s.poolPeak > 0 && s.poolActive >= s.poolPeak && s.poolReject == 0) {
            s.tips.add("池子正好跑满（峰值 " + s.poolPeak + "），再提交会排一下队");
        }
    }

    public static String touchLine() {
        return touchRate() < 0 ? "点击：还没记录" : "点击：" + touchText;
    }

    public static String line(Snap s) {
        if (s == null) {
            return "";
        }
        return "运行体检 " + s.tag() + " · 内存 " + s.heapPct() + "% · 数据区剩 "
                + (s.dataTotal > 0L ? Size.human(s.dataFree) : "?") + " · 定时器 " + s.ticks
                + " · 池兜底 " + s.poolReject + " 次"
                + (s.failCount > 0 ? (" · 兜住异常 " + s.failCount + " 次") : "");
    }

    public static String text(Snap s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        b.append("运行体检 · ").append(s.tag()).append('\n');
        b.append("版本：").append(s.head()).append('\n');
        b.append("内存：").append(s.mem()).append('\n');
        b.append("数据区：").append(s.disk()).append('\n');
        b.append("占用：").append(s.store()).append('\n');
        b.append("线程：").append(s.run()).append('\n');
        b.append("界面定时器：").append(s.timers()).append('\n');
        b.append("阻塞任务：").append(s.busy).append(" 个\n");
        b.append("临时残留：").append(s.partCount).append(" 项 / ").append(Size.human(s.partBytes)).append('\n');
        b.append("交互耗时：").append(s.slowText()).append('\n');
        b.append("前台应用：").append(s.forePkg.length() == 0 ? "还没读到"
                : (s.foreName.length() == 0 ? s.forePkg : s.forePkg + "（" + s.foreName + "）")).append('\n');
        if (s.failCount > 0) {
            b.append("兜住异常：").append(s.failCount).append(" 次");
            if (s.poolFail > 0) {
                b.append(" · 后台 ").append(s.poolFail);
            }
            if (s.tickFail > 0) {
                b.append(" · 定时器 ").append(s.tickFail);
            }
            if (s.taskFail > 0) {
                b.append(" · 任务 ").append(s.taskFail);
            }
            b.append('\n');
            if (s.failBy != null && s.failBy.length() > 0) {
                b.append("最近：").append(s.failBy).append('\n');
            }
        }
        b.append("时间：").append(stamp(s.at)).append('\n');
        if (!s.warns.isEmpty()) {
            b.append("\n要处理：\n");
            for (int i = 0; i < s.warns.size(); i++) {
                b.append("- ").append(s.warns.get(i)).append('\n');
            }
        }
        if (!s.tips.isEmpty()) {
            b.append("\n可以更好：\n");
            for (int i = 0; i < s.tips.size(); i++) {
                b.append("- ").append(s.tips.get(i)).append('\n');
            }
        }
        if (s.warns.isEmpty() && s.tips.isEmpty()) {
            b.append("\n没发现问题。\n");
        }
        return b.toString();
    }

    public static String stamp(long at) {
        long v = at <= 0L ? System.currentTimeMillis() : at;
        try {
            return com.tyxy.agent.core.Clock.stamp(v);
        } catch (Throwable t) {
            return "" + v;
        }
    }

    public static String name(long at) {
        long v = at <= 0L ? System.currentTimeMillis() : at;
        try {
            return "health-" + com.tyxy.agent.core.Clock.tag(v) + ".txt";
        } catch (Throwable t) {
            return "health-" + v + ".txt";
        }
    }

    public static File export(Context c, Snap s) {
        if (c == null || s == null) {
            return null;
        }
        File dir = c.getFilesDir();
        if (dir == null) {
            return null;
        }
        File f = new File(dir, name(s.at));
        String r = Fs.atomicWrite(f.getAbsolutePath(), text(s));
        if (r != null && r.startsWith("error")) {
            return null;
        }
        return f;
    }
}
