package com.tyxy.agent;

import android.webkit.ValueCallback;
import android.webkit.WebView;

import org.json.JSONObject;

public class PageGuard {

    public static final int UNKNOWN = -1;
    public static final int OK = 0;
    public static final int WARN = 1;
    public static final int BAD = 2;
    public static final int LOGIN = 3;

    public static int state = UNKNOWN;
    public static String why = "还没查";
    public static String json = "";
    public static long at = 0;
    public static int heals = 0;

    public interface Cb {
        void on(int st, String why, String raw);
    }

    public static int color() {
        if (state == OK) {
            return Style.ACC;
        }
        if (state == WARN) {
            return 0xFFE8C06A;
        }
        if (state == BAD) {
            return 0xFFE8705F;
        }
        if (state == LOGIN) {
            return 0xFF9A8CF5;
        }
        return 0xFF4E6662;
    }

    public static String label() {
        if (state == OK) {
            return "网页正常";
        }
        if (state == WARN) {
            return "有点问题：" + why;
        }
        if (state == BAD) {
            return "不对劲：" + why;
        }
        if (state == LOGIN) {
            return "需要登录：" + why;
        }
        return "还没检查";
    }

    public static void check(final WebView w, final boolean heal, final Cb cb) {
        if (w == null) {
            state = BAD;
            why = "网页还没起来";
            if (cb != null) {
                cb.on(state, why, "");
            }
            return;
        }
        final boolean[] done = new boolean[]{false};
        w.post(new Runnable() {
            public void run() {
                try {
                    w.evaluateJavascript("(function(){try{var h=window.Tyxy&&window.Tyxy.health;if(!h){return JSON.stringify({state:2,why:'脚本还没注入'});}return JSON.stringify(h());}catch(e){return JSON.stringify({state:2,why:'检查异常 '+e});}})()",
                            new ValueCallback<String>() {
                                public void onReceiveValue(String v) {
                                    if (done[0]) {
                                        return;
                                    }
                                    done[0] = true;
                                    apply(v, w, heal, cb);
                                }
                            });
                } catch (Throwable t) {
                    done[0] = true;
                    state = BAD;
                    why = "调脚本失败 " + t.getClass().getSimpleName();
                    if (cb != null) {
                        cb.on(state, why, "");
                    }
                }
            }
        });
        w.postDelayed(new Runnable() {
            public void run() {
                try {
                    if (done[0]) {
                        return;
                    }
                    done[0] = true;
                    state = BAD;
                    why = "4 秒没回应（网页卡死或渲染进程挂了）";
                    at = System.currentTimeMillis();
                    json = "";
                    if (cb != null) {
                        cb.on(state, why, "");
                    }
                } catch (Throwable t) {
                }
            }
        }, 4000);
    }

    static void apply(String v, WebView w, boolean heal, Cb cb) {
        String raw = Agent.unquote(v);
        if (raw == null) {
            raw = "";
        }
        json = raw;
        at = System.currentTimeMillis();
        int st = BAD;
        String wy = "读不到状态";
        try {
            JSONObject o = new JSONObject(raw);
            st = o.optInt("state", BAD);
            wy = o.optString("why", "");
            if (wy.length() == 0) {
                wy = labelOf(st);
            }
        } catch (Throwable t) {
            wy = "回执不是 JSON：" + (raw.length() > 70 ? raw.substring(0, 70) : raw);
        }
        state = st;
        why = wy;
        if (heal && (st == WARN || st == BAD)) {
            try {
                w.evaluateJavascript("try{window.Tyxy.repair()}catch(e){}", null);
                heals++;
            } catch (Throwable t) {
            }
        }
        if (cb != null) {
            cb.on(state, why, json);
        }
    }

    static String labelOf(int st) {
        if (st == OK) {
            return "正常";
        }
        if (st == WARN) {
            return "有弹层，或发送键暂时按不了";
        }
        if (st == BAD) {
            return "页面结构不对";
        }
        if (st == LOGIN) {
            return "要登录";
        }
        return "未知";
    }

    public static String report() {
        StringBuilder b = new StringBuilder();
        b.append("状态：").append(label()).append('\n');
        b.append("本机自愈次数：").append(heals).append('\n');
        if (at > 0) {
            b.append("上次检查：")
                    .append(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date(at)))
                    .append('\n');
        }
        b.append('\n').append(json == null ? "" : json);
        return b.toString();
    }
}
