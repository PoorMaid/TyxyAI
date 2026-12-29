package com.tyxy.agent.core;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public final class Busy {

    public interface Job {
        void run(Handle h);
    }

    public static final class Handle {

        private final AlertDialog dlg;
        private final TextView note;
        private volatile boolean cancelled;
        private long lastAt;

        Handle(AlertDialog d, TextView n) {
            dlg = d;
            note = n;
        }

        public boolean cancelled() {
            return cancelled;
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
    }

    static int dp(android.content.Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    public static Handle run(final Activity a, final String title, final Job job, final Runnable done) {
        return run(a, title, job, done, null);
    }

    public static Handle run(final Activity a, String title, final Job job, final Runnable done, final String cancelText) {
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
            if (!a.isFinishing()) {
                hod[0] = b.show();
            }
        } catch (Throwable t) {
            hod[0] = null;
        }
        hh[0] = new Handle(hod[0], note);
        final Handle h = hh[0];
        Pool.bg(new Runnable() {
            public void run() {
                try {
                    job.run(h);
                } catch (Throwable t) {
                    h.note("!出错：" + t.getClass().getSimpleName() + " " + t.getMessage());
                    try {
                        Thread.sleep(600);
                    } catch (Throwable x) {
                    }
                }
                Pool.ui(new Runnable() {
                    public void run() {
                        try {
                            if (hod[0] != null) {
                                hod[0].dismiss();
                            }
                        } catch (Throwable t) {
                        }
                        try {
                            if (done != null) {
                                done.run();
                            }
                        } catch (Throwable t) {
                        }
                    }
                });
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
