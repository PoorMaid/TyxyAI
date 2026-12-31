package com.tyxy.agent.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Map;
import java.util.WeakHashMap;

public final class Busy {

    public interface Job {
        void run(Handle h);
    }

    public interface Done {
        void done(Outcome o);
    }

    public static final class Outcome {

        public final boolean ok;
        public final boolean cancelled;
        public final String msg;

        Outcome(boolean ok, boolean cancelled, String msg) {
            this.ok = ok;
            this.cancelled = cancelled;
            this.msg = msg == null ? "" : msg;
        }

        public boolean silent() {
            return cancelled;
        }
    }

    public static final class Handle {

        private final AlertDialog dlg;
        private final TextView note;
        private volatile boolean cancelled;
        private volatile String failMsg = "";
        private volatile String last = "";
        private long lastAt;

        Handle(AlertDialog d, TextView n) {
            dlg = d;
            note = n;
        }

        public boolean cancelled() {
            return cancelled;
        }

        public String failMsg() {
            return failMsg;
        }

        public void stop() {
            cancelled = true;
        }

        public void note(String s) {
            if (s == null) {
                s = "";
            }
            if (!s.startsWith("!")) {
                long now = System.currentTimeMillis();
                if (now - lastAt < 120) {
                    return;
                }
                lastAt = now;
            }
            final String v = s.startsWith("!") ? s.substring(1) : s;
            last = v;
            Pool.ui(new Runnable() {
                public void run() {
                    try {
                        if (note != null) {
                            note.setText(v);
                        }
                    } catch (Throwable t) {
                    }
                }
            });
        }

        public void fail(String s) {
            failMsg = s == null ? "" : s;
        }
    }

    static final Map<Activity, Boolean> LIVE = new WeakHashMap<Activity, Boolean>();

    static synchronized boolean claim(Activity a) {
        if (a == null) {
            return true;
        }
        if (LIVE.containsKey(a)) {
            return false;
        }
        LIVE.put(a, Boolean.TRUE);
        return true;
    }

    static synchronized void release(Activity a) {
        if (a == null) {
            return;
        }
        LIVE.remove(a);
    }

    public static synchronized boolean busy(Activity a) {
        return a != null && LIVE.containsKey(a);
    }

    public static int busyCount() {
        synchronized (Busy.class) {
            return LIVE.size();
        }
    }

    static int dp(android.content.Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    static boolean dead(Activity a) {
        if (a == null) {
            return true;
        }
        try {
            return a.isFinishing() || a.isDestroyed();
        } catch (Throwable t) {
            return true;
        }
    }

    public static Handle run(final Activity a, final String title, final Job job, final Runnable done) {
        return run(a, title, job, done, null);
    }

    public static Handle run(final Activity a, final String title, final Job job, final Runnable done, final String cancelText) {
        return run(a, title, job, wrap(done), cancelText);
    }

    static Done wrap(final Runnable done) {
        if (done == null) {
            return null;
        }
        return new Done() {
            public void done(Outcome o) {
                done.run();
            }
        };
    }

    public static Handle run(final Activity a, String title, final Job job, final Done done, final String cancelText) {
        if (job == null || a == null) {
            return null;
        }
        if (!claim(a)) {
            try {
                Toast.makeText(a, "上一个操作还没结束，等它完成再试", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
            }
            return null;
        }
        if (dead(a)) {
            release(a);
            return null;
        }
        final TextView note = new TextView(a);
        note.setTextSize(12.5f);
        note.setText(title == null || title.length() == 0 ? "处理中…" : title);
        note.setTextColor(0xFFB9C4CF);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 18), dp(a, 16), dp(a, 18), dp(a, 8));
        ProgressBar pb = new ProgressBar(a);
        pb.setIndeterminate(true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(pb, plp);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
        nlp.topMargin = dp(a, 10);
        box.addView(note, nlp);

        final AlertDialog[] hod = new AlertDialog[1];
        final Handle[] hh = new Handle[1];
        AlertDialog.Builder b = new AlertDialog.Builder(a).setView(box).setCancelable(true);
        final String ct = cancelText == null ? "取消" : cancelText;
        b.setNegativeButton(ct, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                try {
                    if (hh[0] != null && !hh[0].cancelled) {
                        hh[0].cancelled = true;
                        hh[0].note("!正在停止…");
                    }
                } catch (Throwable t) {
                }
            }
        });
        b.setOnCancelListener(new DialogInterface.OnCancelListener() {
            public void onCancel(DialogInterface d) {
                try {
                    if (hh[0] != null) {
                        hh[0].cancelled = true;
                    }
                } catch (Throwable t) {
                }
            }
        });
        try {
            hod[0] = b.show();
        } catch (Throwable t) {
            hod[0] = null;
        }
        hh[0] = new Handle(hod[0], note);
        final Handle h = hh[0];
        final long at = System.currentTimeMillis();
        Pool.bg(new Runnable() {
            public void run() {
                boolean good = true;
                String why = "";
                try {
                    job.run(h);
                } catch (Throwable t) {
                    good = false;
                    why = t.getClass().getSimpleName() + (t.getMessage() == null ? "" : " " + t.getMessage());
                    h.fail(why);
                    h.note("!出错：" + why);
                    try {
                        Thread.sleep(700);
                    } catch (Throwable x) {
                    }
                }
                long wait = 320L - (System.currentTimeMillis() - at);
                if (wait > 0) {
                    try {
                        Thread.sleep(wait);
                    } catch (Throwable x) {
                    }
                }
                final boolean fGood = good;
                final String fWhy = why;
                final boolean cancelled = h.cancelled;
                final String fFail = h.failMsg;
                final String fMsg = h.last;
                final Runnable back = new Runnable() {
                    public void run() {
                        try {
                            if (hod[0] != null) {
                                hod[0].dismiss();
                            }
                        } catch (Throwable t) {
                        }
                        hod[0] = null;
                        release(a);
                        if (done == null || dead(a)) {
                            return;
                        }
                        String msg;
                        boolean ok;
                        if (cancelled) {
                            msg = "已取消";
                            ok = false;
                        } else if (fGood && fFail.length() == 0) {
                            ok = true;
                            msg = fMsg;
                        } else {
                            ok = false;
                            msg = fFail.length() > 0 ? fFail : (fMsg.length() > 0 ? fMsg : "操作失败");
                        }
                        try {
                            done.done(new Outcome(ok, cancelled, msg));
                        } catch (Throwable t) {
                        }
                    }
                };
                try {
                    Pool.ui(back);
                } catch (Throwable t) {
                    Fails.add("busy:back", t);
                    release(a);
                }
            }
        }, "busy");
        return h;
    }

    public static String progress(String what, int done, int total) {
        if (total <= 0) {
            return what;
        }
        return what + " " + done + "/" + total;
    }
}
