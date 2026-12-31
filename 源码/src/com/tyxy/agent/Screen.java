package com.tyxy.agent;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;
import android.accessibilityservice.AccessibilityService.ScreenshotResult;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class Screen {

    public static volatile AgentService SVC;

    public static boolean ready() {
        return SVC != null;
    }

    public static String dump() {
        return dump(0, 3000);
    }

    public static String dump(int start, int len) {
        String all = dumpAll();
        if (all == null) {
            return "无障碍服务没开：读屏/点击/取色用不了。去系统设置 → 无障碍 → 蜥蜴 AI 打开";
        }
        if (start < 0) {
            start = 0;
        }
        if (len <= 0) {
            len = 3000;
        }
        if (start >= all.length()) {
            return "起始偏移超出（全文 " + all.length() + " 字符），已经到末尾";
        }
        int end = Math.min(all.length(), start + len);
        StringBuilder b = new StringBuilder();
        b.append("屏幕文字 共 ").append(all.length()).append(" 字符，本次 ").append(start).append("~").append(end - 1).append('\n');
        if (end < all.length()) {
            b.append("还没读完，下次用 start=").append(end).append(" 继续\n");
        }
        b.append("---- 内容 ----\n").append(all.substring(start, end));
        return b.toString();
    }

    public static String dumpAll() {
        AgentService s = SVC;
        if (s == null) {
            return null;
        }
        AccessibilityNodeInfo root = null;
        try {
            root = s.getRootInActiveWindow();
            if (root == null) {
                return "拿不到当前窗口（可能锁屏了，或当前界面禁止读取）";
            }
            count = 0;
            StringBuilder b = new StringBuilder();
            b.append("包名：").append(root.getPackageName()).append('\n');
            Rect r0 = new Rect();
            root.getBoundsInScreen(r0);
            b.append("窗口：").append(r0.width()).append('x').append(r0.height()).append('\n');
            b.append("---- 文字与控件 ----\n");
            walk(root, 0, b);
            b.append("---- 共 ").append(count).append(" 个节点 ----\n");
            return b.toString();
        } catch (Throwable t) {
            return "读屏失败：" + t;
        } finally {
            try {
                if (root != null) {
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
    }

    static int count = 0;

    static void walk(AccessibilityNodeInfo n, int depth, StringBuilder b) {
        if (n == null || depth > 40 || count > 2200) {
            return;
        }
        count++;
        try {
            CharSequence tx = n.getText();
            CharSequence ds = n.getContentDescription();
            String s = tx != null && tx.length() > 0 ? tx.toString() : (ds != null ? ds.toString() : "");
            boolean clickable = n.isClickable();
            boolean editable = n.isEditable();
            boolean scrollable = n.isScrollable();
            String id = "";
            try {
                id = n.getViewIdResourceName();
            } catch (Throwable t) {
            }
            if (s.length() == 0 && !clickable && !editable && !scrollable) {
                for (int i = 0; i < n.getChildCount(); i++) {
                    AccessibilityNodeInfo c = n.getChild(i);
                    if (c != null) {
                        walk(c, depth + 1, b);
                        c.recycle();
                    }
                }
                return;
            }
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            b.append('[').append(r.left).append(',').append(r.top).append("][").append(r.right).append(',').append(r.bottom).append("] ");
            b.append(shortName(n.getClassName()));
            if (id != null && id.length() > 0) {
                b.append('#').append(id.substring(id.lastIndexOf('/') + 1));
            }
            if (clickable) {
                b.append(" 可点");
            }
            if (editable) {
                b.append(" 可输入");
            }
            if (scrollable) {
                b.append(" 可滚");
            }
            if (n.isCheckable()) {
                b.append(n.isChecked() ? " 已勾选" : " 未勾选");
            }
            if (!n.isEnabled()) {
                b.append(" 已禁用");
            }
            if (s.length() > 0) {
                b.append("  ").append(s.length() > 240 ? s.substring(0, 240) + "…" : s);
            }
            b.append('\n');
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) {
                    walk(c, depth + 1, b);
                    c.recycle();
                }
            }
        } catch (Throwable t) {
        }
    }

    static String shortName(CharSequence c) {
        if (c == null) {
            return "?";
        }
        String s = c.toString();
        int i = s.lastIndexOf('.');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    public static String clickText(String text, boolean exact) {
        AgentService s = SVC;
        if (s == null) {
            return "无障碍没开，按文字点需要无障碍；可以先 <ocr/> 拿坐标再 <tap/>";
        }
        if (text == null || text.trim().length() == 0) {
            return "要指定 text";
        }
        try {
            AccessibilityNodeInfo root = s.getRootInActiveWindow();
            if (root == null) {
                return "拿不到当前窗口";
            }
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(text);
            AccessibilityNodeInfo hit = null;
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    AccessibilityNodeInfo n = list.get(i);
                    String t = n.getText() != null ? n.getText().toString() : "";
                    if (exact && !t.equals(text)) {
                        continue;
                    }
                    AccessibilityNodeInfo c = n;
                    for (int d = 0; d < 6 && c != null; d++) {
                        if (c.isClickable()) {
                            hit = c;
                            break;
                        }
                        c = c.getParent();
                    }
                    if (hit != null) {
                        break;
                    }
                    hit = n;
                    break;
                }
            }
            if (hit == null) {
                root.recycle();
                return "屏幕上没找到文字「" + text + "」";
            }
            Rect r = new Rect();
            hit.getBoundsInScreen(r);
            boolean ok = hit.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            String label = Ui.textOf(hit);
            root.recycle();
            if (!ok) {
                String t = tap(r.centerX(), r.centerY());
                return "节点不支持点击，已改按坐标点：" + t + "（" + label + " @" + r.centerX() + "," + r.centerY() + "）";
            }
            return "已点「" + (label.length() > 40 ? label.substring(0, 40) + "…" : label) + "」 @" + r.centerX() + "," + r.centerY();
        } catch (Throwable t) {
            return "按文字点击失败：" + t;
        }
    }

    static boolean canGesture() {
        return SVC != null && android.os.Build.VERSION.SDK_INT >= 24;
    }

    static AccessibilityNodeInfo descHit(AccessibilityNodeInfo root, String want, boolean exact, int[] counted) {
        if (root == null || want == null || want.trim().length() == 0) {
            return null;
        }
        ArrayList<AccessibilityNodeInfo> keep = new ArrayList<AccessibilityNodeInfo>();
        ArrayList<AccessibilityNodeInfo> stack = new ArrayList<AccessibilityNodeInfo>();
        stack.add(root);
        int seen = 0;
        AccessibilityNodeInfo found = null;
        while (stack.size() > 0 && seen < 1200) {
            AccessibilityNodeInfo n = stack.remove(stack.size() - 1);
            seen++;
            String ds = "";
            String tx = "";
            try {
                CharSequence d = n.getContentDescription();
                ds = d == null ? "" : d.toString();
                CharSequence t = n.getText();
                tx = t == null ? "" : t.toString();
            } catch (Throwable t) {
            }
            int lv = com.tyxy.agent.core.Find.level(want, ds);
            int lv2 = com.tyxy.agent.core.Find.level(want, tx);
            if (lv2 > lv) {
                lv = lv2;
            }
            boolean good = lv != com.tyxy.agent.core.Find.NONE && (!exact || lv == com.tyxy.agent.core.Find.EXACT);
            if (good) {
                AccessibilityNodeInfo c = n;
                for (int d = 0; d < 6 && c != null; d++) {
                    if (c.isClickable()) {
                        found = c;
                        break;
                    }
                    c = c.getParent();
                }
                if (found == null) {
                    found = n;
                }
                keep.add(n);
                break;
            }
            int k = 0;
            try {
                k = n.getChildCount();
            } catch (Throwable t) {
                k = 0;
            }
            for (int i = 0; i < k; i++) {
                try {
                    AccessibilityNodeInfo c = n.getChild(i);
                    if (c != null) {
                        stack.add(c);
                        keep.add(c);
                    }
                } catch (Throwable t) {
                }
            }
        }
        if (counted != null && counted.length > 0) {
            counted[0] = seen;
        }
        if (found == null) {
            for (int i = 0; i < keep.size(); i++) {
                try {
                    keep.get(i).recycle();
                } catch (Throwable t) {
                }
            }
        }
        return found;
    }

    public static String clickDesc(String desc, boolean exact) {
        AgentService s = SVC;
        if (s == null) {
            return "无障碍没开，按描述点需要无障碍；可以先 <ocr/> 拿坐标再 <tap/>";
        }
        if (desc == null || desc.trim().length() == 0) {
            return "要指定 desc";
        }
        AccessibilityNodeInfo root = null;
        try {
            root = s.getRootInActiveWindow();
            if (root == null) {
                return "拿不到当前窗口";
            }
            int[] cnt = new int[]{0};
            AccessibilityNodeInfo hit = descHit(root, desc, exact, cnt);
            if (hit == null) {
                return "屏幕上没找到描述或文字为「" + desc + "」的控件（扫了 " + cnt[0] + " 个节点）";
            }
            Rect r = new Rect();
            hit.getBoundsInScreen(r);
            String label = Ui.textOf(hit);
            boolean ok = hit.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            if (!ok) {
                String t2 = tap(r.centerX(), r.centerY());
                return "节点不支持点击，已改按坐标点：" + t2 + "（" + label + " @" + r.centerX() + "," + r.centerY() + "）";
            }
            return "已按描述点「" + (label.length() > 40 ? label.substring(0, 40) + "…" : label) + "」 @"
                    + r.centerX() + "," + r.centerY();
        } catch (Throwable t) {
            return "按描述点击失败：" + t;
        } finally {
            try {
                if (root != null) {
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
    }

    static int[] wh() {
        int w = 0;
        int h = 0;
        try {
            android.util.DisplayMetrics dm = Agent.UI.getResources().getDisplayMetrics();
            w = dm.widthPixels;
            h = dm.heightPixels;
        } catch (Throwable t) {
        }
        return new int[]{w, h};
    }

    public static String tap(final int x, final int y) {
        int[] wh = wh();
        if (wh[0] > 0 && wh[1] > 0 && (x < 0 || y < 0 || x >= wh[0] || y >= wh[1])) {
            return "坐标越界：" + x + "," + y + " 不在 " + wh[0] + "x" + wh[1] + " 里。先 <shot grid=\"200\"/> 看真实屏幕坐标，别用截图缩略图的像素";
        }
        AgentService s = SVC;
        if (!canGesture()) {
            Exec.R r = Exec.run("input tap " + x + " " + y + " && echo __OK__", 8);
            if (r.out.contains("__OK__")) {
                return "无障碍没开，用 shell input tap 点了 " + x + "," + y;
            }
            return "无障碍没开，shell 点击也失败：" + r.out.trim();
        }
        try {
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.Builder b = new GestureDescription.Builder();
            b.addStroke(new GestureDescription.StrokeDescription(p, 0, 60));
            final CountDownLatch l = new CountDownLatch(1);
            s.dispatchGesture(b.build(), new AccessibilityService.GestureResultCallback() {
                public void onCompleted(GestureDescription g) {
                    l.countDown();
                }

                public void onCancelled(GestureDescription g) {
                    l.countDown();
                }
            }, null);
            boolean ok = l.await(2, TimeUnit.SECONDS);
            return ok ? "已点 " + x + "," + y : "点击超时";
        } catch (Throwable t) {
            return "点击失败：" + t;
        }
    }

    public static String swipe(int x1, int y1, int x2, int y2, int ms) {
        if (ms < 50) {
            ms = 300;
        }
        int[] wh = wh();
        if (wh[0] > 0) {
            if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0 || x1 >= wh[0] || x2 >= wh[0] || y1 >= wh[1] || y2 >= wh[1]) {
                return "滑动坐标越界（屏幕 " + wh[0] + "x" + wh[1] + "）：" + x1 + "," + y1 + " → " + x2 + "," + y2;
            }
        }
        AgentService s = SVC;
        if (!canGesture()) {
            Exec.R r = Exec.run("input swipe " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + ms + " && echo __OK__", 10);
            if (r.out.contains("__OK__")) {
                return "shell 滑动完成";
            }
            return "无障碍没开，shell 滑动也失败：" + r.out.trim();
        }
        try {
            Path p = new Path();
            p.moveTo(x1, y1);
            p.lineTo(x2, y2);
            GestureDescription.Builder b = new GestureDescription.Builder();
            b.addStroke(new GestureDescription.StrokeDescription(p, 0, ms));
            final CountDownLatch l = new CountDownLatch(1);
            s.dispatchGesture(b.build(), new AccessibilityService.GestureResultCallback() {
                public void onCompleted(GestureDescription g) {
                    l.countDown();
                }

                public void onCancelled(GestureDescription g) {
                    l.countDown();
                }
            }, null);
            return l.await(3, TimeUnit.SECONDS) ? "已滑动 " + x1 + "," + y1 + " → " + x2 + "," + y2 : "滑动超时";
        } catch (Throwable t) {
            return "滑动失败：" + t;
        }
    }

    public static String key(String name) {
        String n = name == null ? "" : name.trim().toLowerCase(java.util.Locale.US);
        AgentService s = SVC;
        if (s != null) {
            if (n.equals("back")) {
                return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) ? "已返回" : "返回失败";
            }
            if (n.equals("home")) {
                return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) ? "已回桌面" : "回桌面失败";
            }
            if (n.equals("recents")) {
                return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS) ? "已打开最近任务" : "打开最近任务失败";
            }
            if (n.equals("notifications")) {
                return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) ? "已拉下通知栏" : "拉通知栏失败";
            }
            if (n.equals("lock") || n.equals("screenoff")) {
                if (android.os.Build.VERSION.SDK_INT < 28) {
                    return "error: 锁屏要 Android 9 以上，这台是 " + android.os.Build.VERSION.SDK_INT;
                }
                return s.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) ? "已锁屏" : "锁屏失败（无障碍可能被系统限制）";
            }
        }
        int code = -1;
        if (n.equals("back")) {
            code = 4;
        } else if (n.equals("home")) {
            code = 3;
        } else if (n.equals("enter")) {
            code = 66;
        } else if (n.equals("menu")) {
            code = 82;
        } else if (n.equals("power")) {
            code = 26;
        } else if (n.equals("volumeup")) {
            code = 24;
        } else if (n.equals("volumedown")) {
            code = 25;
        }
        if (code < 0) {
            return "不认识的键：" + name + "（可用 back/home/recents/notifications/enter/menu/power/volumeup/volumedown）";
        }
        Exec.R r = Exec.run("input keyevent " + code + " && echo __OK__", 8);
        return r.out.contains("__OK__") ? "已发按键 " + n : "发按键失败：" + r.out.trim();
    }


    public static long sign() {
        if (SVC == null) {
            return 0L;
        }
        AccessibilityNodeInfo root = null;
        try {
            root = SVC.getRootInActiveWindow();
            if (root == null) {
                return 0L;
            }
            java.util.ArrayList<String> ts = new java.util.ArrayList<String>();
            walkText(root, ts, 0, new int[] {0});
            return com.tyxy.agent.core.Sig.of(ts);
        } catch (Throwable t) {
            return 0L;
        } finally {
            if (root != null) {
                try {
                    root.recycle();
                } catch (Throwable t) {
                }
            }
        }
    }

    public static final int NO_Y = -999999;

    public static int pageY() {
        try {
            if (Agent.I == null) {
                return NO_Y;
            }
            String r = Agent.I.readJs("(function(){try{var y=window.scrollY;"
                    + "if(y===undefined||y===null){y=document.documentElement.scrollTop||document.body.scrollTop||0;}"
                    + "return String(Math.round(y));}catch(e){return 'x';}})()", 1200);
            if (r == null) {
                return NO_Y;
            }
            String t = r.trim();
            if (t.startsWith("\"") && t.endsWith("\"")) {
                t = t.substring(1, t.length() - 1);
            }
            if (t.length() == 0 || t.equals("x") || t.equals("null")) {
                return NO_Y;
            }
            return Integer.parseInt(t);
        } catch (Throwable t) {
            return NO_Y;
        }
    }

    public static final int SIGN_NODES = 1500;

    static void walkText(AccessibilityNodeInfo n, java.util.ArrayList<String> out, int depth, int[] cnt) {
        if (n == null || depth > 40 || out.size() > 400 || cnt[0] > SIGN_NODES) {
            return;
        }
        cnt[0]++;
        try {
            CharSequence tx = n.getText();
            if (tx != null && tx.length() > 0) {
                out.add(tx.toString());
            }
            CharSequence ds = n.getContentDescription();
            if (ds != null && ds.length() > 0) {
                out.add(ds.toString());
            }
            int cn = n.getChildCount();
            for (int i = 0; i < cn; i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) {
                    walkText(c, out, depth + 1, cnt);
                    try {
                        c.recycle();
                    } catch (Throwable t) {
                    }
                }
            }
        } catch (Throwable t) {
        }
    }

    public static String scroll(String dir, int times) {
        int w = 1080;
        int h = 1920;
        try {
            android.util.DisplayMetrics dm = Agent.UI.getResources().getDisplayMetrics();
            w = dm.widthPixels;
            h = dm.heightPixels;
        } catch (Throwable t) {
        }
        String d = dir == null ? "down" : dir.trim().toLowerCase(java.util.Locale.US);
        int ok = 0;
        int dead = 0;
        long last = sign();
        int lastY = pageY();
        for (int i = 0; i < times; i++) {
            int x1 = w / 2;
            int y1 = h / 2;
            int x2 = w / 2;
            int y2 = h / 2;
            if (d.equals("up")) {
                y1 = (int) (h * 0.35);
                y2 = (int) (h * 0.8);
            } else if (d.equals("down")) {
                y1 = (int) (h * 0.75);
                y2 = (int) (h * 0.3);
            } else if (d.equals("left")) {
                x1 = (int) (w * 0.8);
                x2 = (int) (w * 0.25);
            } else if (d.equals("right")) {
                x1 = (int) (w * 0.25);
                x2 = (int) (w * 0.8);
            }
            String r = swipe(x1, y1, x2, y2, 320);
            if (r.indexOf("失败") >= 0) {
                return "第 " + (i + 1) + " 次滚动失败：" + r;
            }
            ok++;
            try {
                Thread.sleep(450);
            } catch (Throwable t) {
            }
            int nowY = pageY();
            boolean still;
            if (nowY != NO_Y && lastY != NO_Y) {
                still = nowY == lastY;
                lastY = nowY;
            } else {
                long now = sign();
                still = com.tyxy.agent.core.Sig.same(last, now);
                if (!still) {
                    last = now;
                }
            }
            if (still) {
                dead++;
            } else {
                dead = 0;
            }
            if (dead >= 2) {
                return "已滚 " + ok + " 次（" + d + "），后 2 次界面完全没变："
                        + (d.equals("down") ? "多半已经到底" : (d.equals("up") ? "多半已经到顶" : "这一侧到头了"))
                        + "，换个方向或先 <ui only=\"click\"/> 看当前有哪些可点项，不要再盲滚。屏幕 " + w + "x" + h;
            }
        }
        return "已滚 " + ok + " 次（" + d + "）" + (dead > 0 ? "，最后 1 次界面没变（可能已到头）" : "")
                + "，屏幕 " + w + "x" + h;
    }

    public static String typeText(String text) {
        if (text == null) {
            text = "";
        }
        AgentService s = SVC;
        if (s != null) {
            AccessibilityNodeInfo root = null;
            try {
                root = s.getRootInActiveWindow();
                if (root != null) {
                    AccessibilityNodeInfo n = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (n == null) {
                        n = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                    }
                    if (n == null || !n.isEditable()) {
                        ArrayList<Ui.El> els = Ui.collect();
                        if (els != null) {
                            for (int i = 0; i < els.size(); i++) {
                                if (els.get(i).editable) {
                                    int cx = els.get(i).rect.centerX();
                                    int cy = els.get(i).rect.centerY();
                                    tap(cx, cy);
                                    try {
                                        Thread.sleep(350);
                                    } catch (Throwable t2) {
                                    }
                                    root.recycle();
                                    root = s.getRootInActiveWindow();
                                    n = root == null ? null : root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                                    if (n == null && root != null) {
                                        n = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
                                    }
                                    break;
                                }
                            }
                        }
                    }
                    if (n != null && n.isEditable()) {
                        android.os.Bundle b = new android.os.Bundle();
                        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
                        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
                        if (ok) {
                            root.recycle();
                            root = null;
                            return "已输入 " + text.length() + " 字（无障碍直接写入）";
                        }
                    }
                    root.recycle();
                    root = null;
                }
            } catch (Throwable t) {
            } finally {
                try {
                    if (root != null) {
                        root.recycle();
                    }
                } catch (Throwable t) {
                }
            }
        }
        String esc = text.replace("\n", " ").replace(" ", "%s").replace("'", "");
        Exec.R r = Exec.run("input text '" + esc + "' && echo __OK__", 12);
        if (r.out.contains("__OK__")) {
            return "已输入 " + text.length() + " 字（shell input text）";
        }
        return "输入失败：无障碍没开，shell input text 也不支持这段文字（中文/空格容易失败），可改用 <click> 聚焦后再试：" + r.out.trim();
    }

    public static String waitForPkg(String pkg, String text, int timeoutMs) {
        if (pkg == null || pkg.trim().length() == 0) {
            return "要指定 app（包名）";
        }
        String want = pkg.trim();
        String t2 = text == null ? "" : text.trim();
        if (timeoutMs <= 0) {
            timeoutMs = 8000;
        }
        if (timeoutMs > 60000) {
            timeoutMs = 60000;
        }
        if (SVC == null) {
            return "无障碍没开，判断不了前台是哪个应用；可以先 <ocr/> 看界面上的字";
        }
        long t0 = System.currentTimeMillis();
        String last = "?";
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            last = Ui.pkg();
            if (want.equals(last)) {
                if (t2.length() == 0) {
                    return "第 " + (System.currentTimeMillis() - t0) + "ms 已经到 " + want;
                }
                AccessibilityNodeInfo root = null;
                try {
                    root = SVC.getRootInActiveWindow();
                    if (root != null) {
                        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(t2);
                        if (l != null && !l.isEmpty()) {
                            return "第 " + (System.currentTimeMillis() - t0) + "ms " + want + " 里出现了「" + t2 + "」";
                        }
                    }
                } catch (Throwable t) {
                } finally {
                    try {
                        if (root != null) {
                            root.recycle();
                        }
                    } catch (Throwable t) {
                    }
                }
            }
            try {
                Thread.sleep(200);
            } catch (Throwable t) {
            }
        }
        return "等了 " + timeoutMs + "ms 还没到 " + want + "（现在前台是 " + last + "）";
    }

    public static String waitForText(String text, int timeoutMs) {
        if (text == null || text.length() == 0) {
            return "要指定 text";
        }
        if (timeoutMs <= 0) {
            timeoutMs = 8000;
        }
        if (timeoutMs > 60000) {
            timeoutMs = 60000;
        }
        AgentService s = SVC;
        if (s == null) {
            return "无障碍没开，等不到界面变化；可以先 <ocr/> 自己轮询";
        }
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            AccessibilityNodeInfo root = null;
            try {
                root = s.getRootInActiveWindow();
                if (root != null) {
                    List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(text);
                    if (l != null && !l.isEmpty()) {
                        return "第 " + (System.currentTimeMillis() - t0) + "ms 出现「" + text + "」";
                    }
                }
            } catch (Throwable t) {
            } finally {
                try {
                    if (root != null) {
                        root.recycle();
                    }
                } catch (Throwable t) {
                }
            }
            try {
                Thread.sleep(250);
            } catch (Throwable t) {
                break;
            }
        }
        return "等 " + timeoutMs + "ms 没等到「" + text + "」";
    }

    public static String waitForGone(String text, int timeoutMs) {
        if (text == null || text.length() == 0) {
            return "要指定 text";
        }
        if (timeoutMs <= 0) {
            timeoutMs = 8000;
        }
        if (timeoutMs > 120000) {
            timeoutMs = 120000;
        }
        AgentService s = SVC;
        if (s == null) {
            return "无障碍没开，看不到界面变化；可以先 <sleep sec=\"3\"/> 再 <ui/>";
        }
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            AccessibilityNodeInfo root = null;
            boolean still = false;
            try {
                root = s.getRootInActiveWindow();
                if (root != null) {
                    java.util.List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(text);
                    still = l != null && !l.isEmpty();
                }
            } catch (Throwable t) {
            } finally {
                try {
                    if (root != null) {
                        root.recycle();
                    }
                } catch (Throwable t) {
                }
            }
            if (!still) {
                return "第 " + (System.currentTimeMillis() - t0) + "ms 时「" + text + "」已经不见了";
            }
            try {
                Thread.sleep(250);
            } catch (Throwable t) {
                break;
            }
        }
        return "等了 " + timeoutMs + "ms「" + text + "」还在，可能还没加载完";
    }

    static String[] spot(String kw, boolean exact) {
        AgentService s = SVC;
        if (s == null || kw == null || kw.trim().length() == 0) {
            return null;
        }
        AccessibilityNodeInfo root = null;
        try {
            root = s.getRootInActiveWindow();
            if (root == null) {
                return null;
            }
            List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByText(kw);
            AccessibilityNodeInfo hit = null;
            if (l != null && l.size() > 0) {
                for (int i = 0; i < l.size(); i++) {
                    AccessibilityNodeInfo n = l.get(i);
                    String t = "";
                    try {
                        CharSequence tx = n.getText();
                        t = tx == null ? "" : tx.toString();
                    } catch (Throwable tt) {
                    }
                    if (exact && !com.tyxy.agent.core.Find.same(kw, t)) {
                        continue;
                    }
                    hit = n;
                    break;
                }
            }
            if (hit == null) {
                hit = descHit(root, kw, exact, null);
            }
            if (hit == null) {
                return null;
            }
            Rect r = new Rect();
            hit.getBoundsInScreen(r);
            int[] wh0 = wh();
            if (r.width() <= 0 || r.height() <= 0 || (wh0[1] > 0 && (r.bottom <= 0 || r.top >= wh0[1]))) {
                return new String[]{"-1", "-1", Ui.textOf(hit), "屏外"};
            }
            return new String[]{"" + r.centerX(), "" + r.centerY(), Ui.textOf(hit), "屏内"};
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                if (root != null) {
                    root.recycle();
                }
            } catch (Throwable t) {
            }
        }
    }

    public static String findText(String text, boolean exact) {
        if (SVC == null) {
            return "无障碍没开，找元素需要无障碍；可以先 <ocr/> 找文字";
        }
        String[] p = spot(text, exact);
        if (p == null) {
            return "没找到「" + text + "」\n" + Ui.nearHint(text);
        }
        if ("-1".equals(p[0])) {
            return "「" + text + "」在屏外（" + (p[2].length() > 20 ? p[2].substring(0, 20) + "…" : p[2])
                    + "）：用 <scrollto text=\"" + text + "\" tap=\"0\"/> 先滚到屏内确认，再决定点不点";
        }
        return "找到「" + (p[2].length() > 20 ? p[2].substring(0, 20) + "…" : p[2]) + "」在 " + p[0] + "," + p[1];
    }

    public static String scrollToText(String text, String dir, int max, boolean tapIt) {
        if (text == null || text.trim().length() == 0) {
            return "要指定 text";
        }
        String d = dir == null || dir.trim().length() == 0 ? "down" : dir.trim().toLowerCase(java.util.Locale.US);
        if (max < 1) {
            max = 4;
        }
        if (max > 12) {
            max = 12;
        }
        String[] p0 = spot(text, false);
        if (p0 != null && !"-1".equals(p0[0])) {
            if (!tapIt) {
                return "当前屏就找到了「" + text + "」在 " + p0[0] + "," + p0[1] + "（没点，按 tap=\"1\" 才点）";
            }
            String t0 = tap(Integer.parseInt(p0[0]), Integer.parseInt(p0[1]));
            return "当前屏就找到并点了：「" + text + "」→ " + t0;
        }
        int dead = 0;
        for (int i = 0; i < max; i++) {
            String sc = scroll(d, 1);
            if (sc.indexOf("失败") >= 0) {
                return "滚动失败：" + sc;
            }
            try {
                Thread.sleep(300);
            } catch (Throwable t) {
            }
            if (sc.indexOf("没变") >= 0) {
                dead++;
            } else {
                dead = 0;
            }
            if (dead >= 2) {
                return "往" + d + "滚了 " + (i + 1) + " 屏都没变化（"
                        + (d.equals("down") ? "已经到底" : (d.equals("up") ? "已经到顶" : "这一侧到头"))
                        + "），「" + text + "」不在这条方向上：换 dir=\"up\" 或先 <ui/> 确认它叫什么"
                        + Ui.nearHint(text);
            }
            String[] p = spot(text, false);
            if (p == null) {
                continue;
            }
            if ("-1".equals(p[0])) {
                continue;
            }
            if (!tapIt) {
                return "往" + d + "滚了 " + (i + 1) + " 屏找到「" + text + "」在 " + p[0] + "," + p[1]
                        + "（没点，按 tap=\"1\" 才点）";
            }
            String tt = tap(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
            return "往" + d + "滚了 " + (i + 1) + " 屏找到并点了：「" + text + "」→ " + tt;
        }
        return "往" + d + "滚了 " + max + " 屏还是没找到「" + text + "」；先 <ui/> 看当前界面，或者换更短的词，或者用 <scroll dir=\""
                + d + "\" times=\"3\"/> 再 <ui/>" + Ui.nearHint(text);
    }

    public static String longPress(int x, int y, int ms) {
        if (ms < 300) {
            ms = 800;
        }
        int[] wh0 = wh();
        if (wh0[0] > 0 && (x < 0 || y < 0 || x >= wh0[0] || y >= wh0[1])) {
            return "坐标越界：" + x + "," + y + " 不在 " + wh0[0] + "x" + wh0[1] + " 里";
        }
        if (ms > 5000) {
            ms = 5000;
        }
        AgentService s = SVC;
        if (!canGesture()) {
            Exec.R r = Exec.run("input swipe " + x + " " + y + " " + x + " " + y + " " + ms + " && echo __OK__", 12);
            return r.out.contains("__OK__") ? "shell 长按完成 " + ms + "ms" : "长按失败：" + r.out.trim();
        }
        try {
            Path p = new Path();
            p.moveTo(x, y);
            GestureDescription.Builder b = new GestureDescription.Builder();
            b.addStroke(new GestureDescription.StrokeDescription(p, 0, ms));
            final CountDownLatch l = new CountDownLatch(1);
            s.dispatchGesture(b.build(), new AccessibilityService.GestureResultCallback() {
                public void onCompleted(GestureDescription g) {
                    l.countDown();
                }

                public void onCancelled(GestureDescription g) {
                    l.countDown();
                }
            }, null);
            return l.await(6, TimeUnit.SECONDS) ? "已长按 " + x + "," + y + " " + ms + "ms" : "长按超时";
        } catch (Throwable t) {
            return "长按失败：" + t;
        }
    }

    static android.media.projection.MediaProjection PROJ;

    public static void setProjection(android.media.projection.MediaProjection p) {
        PROJ = p;
    }

    public static boolean hasProjection() {
        return PROJ != null;
    }

    public static String lastChannel = "";

    static Bitmap mediaShot(android.content.Context c) {
        if (PROJ == null || c == null) {
            return null;
        }
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        try {
            android.view.WindowManager wm = (android.view.WindowManager) c.getSystemService(android.content.Context.WINDOW_SERVICE);
            wm.getDefaultDisplay().getRealMetrics(dm);
        } catch (Throwable t) {
            dm = c.getResources().getDisplayMetrics();
        }
        int w = dm.widthPixels;
        int h = dm.heightPixels;
        for (int attempt = 0; attempt < 2; attempt++) {
            android.media.ImageReader reader = null;
            android.hardware.display.VirtualDisplay vd = null;
            try {
                reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2);
                vd = PROJ.createVirtualDisplay("tyxy-cap", w, h, dm.densityDpi,
                        android.hardware.display.DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, null);
                long t0 = System.currentTimeMillis();
                while (System.currentTimeMillis() - t0 < 2000) {
                    android.media.Image img = reader.acquireLatestImage();
                    if (img != null) {
                        try {
                            android.media.Image.Plane[] planes = img.getPlanes();
                            java.nio.ByteBuffer buf = planes[0].getBuffer();
                            int rowStride = planes[0].getRowStride();
                            int pixStride = planes[0].getPixelStride();
                            int row = rowStride / Math.max(1, pixStride);
                            if (row * h * 4 > buf.capacity()) {
                                row = buf.capacity() / (h * 4);
                            }
                            Bitmap b = Bitmap.createBitmap(row, h, Bitmap.Config.ARGB_8888);
                            buf.rewind();
                            b.copyPixelsFromBuffer(buf);
                            if (row != w) {
                                int cw = Math.min(w, row);
                                Bitmap cut = Bitmap.createBitmap(b, 0, 0, cw, h);
                                b.recycle();
                                b = cut;
                            }
                            if (b.getWidth() > 0 && b.getHeight() > 0) {
                                return b;
                            }
                            b.recycle();
                        } finally {
                            img.close();
                        }
                    }
                    Thread.sleep(100);
                }
            } catch (Throwable t) {
                Agent.log("投屏截图失败（第 " + (attempt + 1) + " 次）：" + t);
            } finally {
                try {
                    if (vd != null) {
                        vd.release();
                    }
                } catch (Throwable t) {
                }
                try {
                    if (reader != null) {
                        reader.close();
                    }
                } catch (Throwable t) {
                }
            }
            try {
                Thread.sleep(250);
            } catch (Throwable t) {
            }
        }
        return null;
    }

    public static String cap(String path, int quality) {
        String p = path == null ? "" : path.trim();
        if (p.length() == 0) {
            return "error: 要 path=\"/sdcard/a.png\"";
        }
        Bitmap b = shot();
        if (b == null) {
            return "error: 截不到屏（先确认无障碍服务开着，或系统截屏权限已给）";
        }
        java.io.FileOutputStream o = null;
        try {
            File f = new File(p);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists()) {
                dir.mkdirs();
            }
            o = new java.io.FileOutputStream(f);
            int q = quality <= 0 ? 90 : Math.min(quality, 100);
            if (p.toLowerCase(java.util.Locale.US).endsWith(".png")) {
                b.compress(Bitmap.CompressFormat.PNG, 100, o);
            } else {
                b.compress(Bitmap.CompressFormat.JPEG, q, o);
            }
            int w = b.getWidth();
            int h = b.getHeight();
            b.recycle();
            return "已保存 " + p + "（" + w + "×" + h + "，" + (f.length() / 1024) + "KB）";
        } catch (Throwable t) {
            try { b.recycle(); } catch (Throwable t2) { }
            return "error: 存不了 " + t;
        } finally {
            if (o != null) {
                try { o.close(); } catch (Throwable x) { }
            }
        }
    }

    public static Bitmap shot() {
        AgentService s = SVC;
        Bitmap b = accShot(s);
        if (b != null) {
            lastChannel = "无障碍截图";
            return b;
        }
        b = mediaShot(Agent.UI);
        if (b != null) {
            lastChannel = "投屏截图";
            return b;
        }
        b = shellShot();
        if (b != null) {
            lastChannel = "shell screencap";
            return b;
        }
        lastChannel = "全部失败";
        return null;
    }

    public static String shotHint() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            return "先去「授权中心」开无障碍（安卓 11+ 可无障碍截图）；不行再点「截屏授权」允许投屏";
        }
        return "安卓 9/10 没有无障碍截图接口，必须在面板点「截屏授权」允许投屏，或给 root";
    }

    static Bitmap accShot(AgentService s) {
        if (s == null || android.os.Build.VERSION.SDK_INT < 30) {
            return null;
        }
        try {
            final CountDownLatch l = new CountDownLatch(1);
            final Bitmap[] out = new Bitmap[1];
            s.takeScreenshot(Display.DEFAULT_DISPLAY, s.getMainExecutor(), new AccessibilityService.TakeScreenshotCallback() {
                public void onSuccess(ScreenshotResult r) {
                    try {
                        Bitmap b = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace());
                        if (b != null) {
                            out[0] = b.copy(Bitmap.Config.ARGB_8888, false);
                            b.recycle();
                        }
                    } catch (Throwable t) {
                    }
                    l.countDown();
                }

                public void onFailure(int code) {
                    l.countDown();
                }
            });
            l.await(3, TimeUnit.SECONDS);
            return out[0];
        } catch (Throwable t) {
            return null;
        }
    }

    static Bitmap shellShot() {
        if (Agent.UI == null) {
            return null;
        }
        String path = new java.io.File(Agent.UI.getCacheDir(), "s_" + System.currentTimeMillis() + ".png").getAbsolutePath();
        try {
            Exec.R r = Exec.run("screencap -p " + path + " && chmod 644 " + path + " && echo __OK__", 12);
            if (!r.out.contains("__OK__")) {
                return null;
            }
            Bitmap b = BitmapFactory.decodeFile(path);
            return b;
        } catch (Throwable t) {
            return null;
        } finally {
            try {
                new java.io.File(path).delete();
            } catch (Throwable t) {
            }
        }
    }

    public static String pixel(int x, int y) {
        Bitmap b = shot();
        if (b == null) {
            return "截不到屏：无障碍没开且 shell 截图也失败（无 root 时 shell 截不了屏）";
        }
        if (x < 0 || y < 0 || x >= b.getWidth() || y >= b.getHeight()) {
            String s = "坐标越界，屏幕是 " + b.getWidth() + "x" + b.getHeight();
            b.recycle();
            return s;
        }
        int c = b.getPixel(x, y);
        b.recycle();
        return String.format("像素 (%d,%d) = #%02X%02X%02X", x, y, (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
    }

    public static String saveJpeg(android.content.Context c, int maxDim, int quality) {
        return saveJpeg(c, maxDim, quality, 0);
    }

    public static String saveJpeg(android.content.Context c, int maxDim, int quality, int gridStep) {
        Bitmap b = shot();
        if (b == null) {
            return "";
        }
        try {
            int rw = b.getWidth();
            int rh = b.getHeight();
            int w = rw;
            int h = rh;
            int big = Math.max(w, h);
            float k = 1f;
            if (big > maxDim) {
                k = maxDim / (float) big;
                Bitmap s2 = Bitmap.createScaledBitmap(b, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                b.recycle();
                b = s2;
                w = b.getWidth();
                h = b.getHeight();
            }
            if (gridStep > 0) {
                try {
                    Bitmap g = b.copy(Bitmap.Config.ARGB_8888, true);
                    b.recycle();
                    b = g;
                    drawGrid(b, rw, rh, w, h, gridStep);
                } catch (Throwable t3) {
                }
            }
            java.io.File d = new java.io.File(c.getCacheDir(), "shots");
            if (!d.exists()) {
                d.mkdirs();
            }
            java.io.File f = new java.io.File(d, "shot_" + System.currentTimeMillis() + ".jpg");
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(f);
                b.compress(Bitmap.CompressFormat.JPEG, quality, fo);
                fo.flush();
                String r = f.getAbsolutePath() + "|" + b.getWidth() + "x" + b.getHeight() + "|" + f.length() + "|" + rw + "x" + rh;
                b.recycle();
                return r;
            } finally {
                if (fo != null) {
                    try { fo.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            try {
                b.recycle();
            } catch (Throwable t2) {
            }
            return "";
        }
    }

    public static String saveJpegMarked(android.content.Context c, int maxDim, int quality) {
        Bitmap b = shot();
        if (b == null) {
            return "";
        }
        try {
            int rw = b.getWidth();
            int rh = b.getHeight();
            int w = rw;
            int h = rh;
            int big = Math.max(w, h);
            if (big > maxDim) {
                float k = maxDim / (float) big;
                Bitmap s2 = Bitmap.createScaledBitmap(b, Math.max(1, (int) (w * k)), Math.max(1, (int) (h * k)), true);
                b.recycle();
                b = s2;
                w = b.getWidth();
                h = b.getHeight();
            }
            try {
                Bitmap g = b.copy(Bitmap.Config.ARGB_8888, true);
                b.recycle();
                b = g;
                drawMarks(b, rw, rh, w, h);
            } catch (Throwable t3) {
            }
            java.io.File d = new java.io.File(c.getCacheDir(), "shots");
            if (!d.exists()) {
                d.mkdirs();
            }
            java.io.File f = new java.io.File(d, "shot_" + System.currentTimeMillis() + ".jpg");
            java.io.FileOutputStream fo = null;
            try {
                fo = new java.io.FileOutputStream(f);
                b.compress(Bitmap.CompressFormat.JPEG, quality, fo);
                fo.flush();
                String r = f.getAbsolutePath() + "|" + b.getWidth() + "x" + b.getHeight() + "|" + f.length() + "|" + rw + "x" + rh;
                b.recycle();
                return r;
            } finally {
                if (fo != null) {
                    try { fo.close(); } catch (Throwable x) { }
                }
            }
        } catch (Throwable t) {
            try {
                b.recycle();
            } catch (Throwable t2) {
            }
            return "";
        }
    }

    static void drawMarks(Bitmap b, int rw, int rh, int w, int h) {
        try {
            ArrayList<Ui.El> els = Ui.collect();
            if (els == null || els.isEmpty()) {
                return;
            }
            android.graphics.Canvas cv = new android.graphics.Canvas(b);
            float kx = w / (float) rw;
            float ky = h / (float) rh;
            android.graphics.Paint box = new android.graphics.Paint();
            box.setColor(0x99FF3B5C);
            box.setStyle(android.graphics.Paint.Style.STROKE);
            box.setStrokeWidth(Math.max(1.5f, h / 700f));
            android.graphics.Paint fill = new android.graphics.Paint();
            fill.setColor(0x88101A20);
            fill.setStyle(android.graphics.Paint.Style.FILL);
            android.graphics.Paint tx = new android.graphics.Paint();
            tx.setColor(0xFFFFFFFF);
            tx.setTextSize(Math.max(13f, h / 62f));
            tx.setAntiAlias(true);
            tx.setFakeBoldText(true);
            int n = 0;
            for (int i = 0; i < els.size() && n < 40; i++) {
                Ui.El e = els.get(i);
                if (e.rect.width() <= 0 || e.rect.height() <= 0) {
                    continue;
                }
                float l = e.rect.left * kx;
                float t = e.rect.top * ky;
                float r = e.rect.right * kx;
                float bo = e.rect.bottom * ky;
                if (r - l < 6 || bo - t < 6) {
                    continue;
                }
                cv.drawRect(l, t, r, bo, box);
                String lab = "[" + e.index + "]";
                float tw = tx.measureText(lab);
                float bh = tx.getTextSize() + 4f;
                float bx = Math.min(l, w - tw - 6f);
                float by = t - bh < 0 ? t : t - bh;
                cv.drawRect(bx, by, bx + tw + 5f, by + bh, fill);
                cv.drawText(lab, bx + 2.5f, by + bh - 4f, tx);
                n++;
            }
        } catch (Throwable t) {
        }
    }

    static void drawGrid(Bitmap b, int rw, int rh, int w, int h, int step) {
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        android.graphics.Paint ln = new android.graphics.Paint();
        ln.setColor(0x55FF3B5C);
        ln.setStrokeWidth(1f);
        android.graphics.Paint tx = new android.graphics.Paint();
        tx.setColor(0xCCFFE25A);
        tx.setTextSize(Math.max(11f, h / 90f));
        tx.setAntiAlias(true);
        tx.setFakeBoldText(true);
        float kx = w / (float) rw;
        float ky = h / (float) rh;
        for (int x = step; x < rw; x += step) {
            float px = x * kx;
            cv.drawLine(px, 0, px, h, ln);
            cv.drawText(String.valueOf(x), px + 2, tx.getTextSize() + 2, tx);
        }
        for (int y = step; y < rh; y += step) {
            float py = y * ky;
            cv.drawLine(0, py, w, py, ln);
            cv.drawText(String.valueOf(y), 2, py - 3, tx);
        }
        android.graphics.Paint bd = new android.graphics.Paint();
        bd.setColor(0xAA000000);
        bd.setStyle(android.graphics.Paint.Style.STROKE);
        bd.setStrokeWidth(2f);
        cv.drawRect(1, 1, w - 1, h - 1, bd);
    }

    public static String size() {
        Bitmap b = shot();
        if (b != null) {
            String s = b.getWidth() + "x" + b.getHeight();
            b.recycle();
            return s;
        }
        String wm = Exec.quick("wm size 2>/dev/null");
        if (wm.length() > 0) {
            return wm + "（来自 wm size）";
        }
        return "拿不到屏幕尺寸";
    }
}