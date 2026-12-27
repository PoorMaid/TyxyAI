package com.tyxy.agent;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class TasksActivity extends Activity {

    LinearLayout body;
    LinearLayout chips;
    int fmode;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Style.page(this);
        root.addView(Style.topBar(this, "任务历史", new Runnable() {
            public void run() {
                try {
                    finish();
                } catch (Throwable x) {
                }
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Style.dp(this, 16), Style.dp(this, 4), Style.dp(this, 16), Style.dp(this, 28));
        sc.addView(body);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        fill();
    }

    void fill() {
        body.removeAllViews();
        final String[] raw = Hist.read(this, 60);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView cnt = Style.label(this, "最近 " + raw.length + " 次", 12, Style.SUB);
        bar.addView(cnt, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clr = Style.button(this, "清空", false);
        Style.press(clr);
        clr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    new AlertDialog.Builder(TasksActivity.this)
                            .setTitle("清空任务历史")
                            .setMessage("只删这里的记录，不影响对话和记忆。继续？")
                            .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    try {
                                        Hist.clear(TasksActivity.this);
                                        fill();
                                    } catch (Throwable x) {
                                    }
                                }
                            })
                            .setNegativeButton("取消", null)
                            .show();
                } catch (Throwable x) {
                }
            }
        });
        bar.addView(clr, Style.lpw(-2, -2, 0, 0, 0, 0, 0f));
        body.addView(bar, Style.lp(-1, -2, 0, 0, 0, 6));

        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = new String[]{"全部", "只看中断", "复制全部", "再跑上次目标"};
        for (int k = 0; k < names.length; k++) {
            final int idx = k;
            boolean on = (idx < 2 && fmode == idx);
            TextView t = Style.label(this, names[idx], 11, on ? 0xFF0B1216 : 0xFFB9D4C9);
            t.setPadding(Style.dp(this, 12), Style.dp(this, 6), Style.dp(this, 12), Style.dp(this, 6));
            t.setBackground(Style.round(on ? 0xFF48E0A8 : 0x1AFFFFFF, Style.dp(this, 12), 0, 0));
            Style.press(t);
            t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        if (idx < 2) {
                            fmode = idx;
                            fill();
                            return;
                        }
                        if (idx == 3) {
                            rerunLast();
                            return;
                        }
                        StringBuilder sb = new StringBuilder();
                        String[] all = Hist.read(TasksActivity.this, 60);
                        for (int q = 0; q < all.length; q++) {
                            sb.append(all[q].replace("\t", "  ")).append('\n');
                        }
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("tasks", sb.toString()));
                            Toast.makeText(TasksActivity.this, "已复制 " + all.length + " 条", Toast.LENGTH_SHORT).show();
                        } catch (Throwable e) {
                            Toast.makeText(TasksActivity.this, "复制失败：" + e, Toast.LENGTH_SHORT).show();
                        }
                    } catch (Throwable x) {
                    }
                }
            });
            chips.addView(t, Style.lpw(-2, -2, 0, 0, Style.dp(this, 8), 0, 0f));
        }
        body.addView(chips, Style.lp(-1, -2, 0, 0, 0, 10));

        if (raw.length == 0) {
            body.addView(Style.label(this, "还没有记录。跑完一次任务（AI 收工或被停下）就会出现在这里。", 11.5f, Style.SUB));
            return;
        }
        int shown = 0;
        for (int i = raw.length - 1; i >= 0; i--) {
            String[] p = raw[i].split("\t", 3);
            if (p.length < 3) {
                continue;
            }
            String[] f0 = p[2].split("\\|", 2);
            if (fmode == 1 && !"stop".equals(f0[0])) {
                continue;
            }
            long ts = 0;
            try {
                ts = Long.parseLong(p[1]);
            } catch (Throwable t) {
            }
            body.addView(card(p[2], ts), Style.lp(-1, -2, 0, 0, 0, Style.dp(this, 8)));
            shown++;
        }
        if (shown == 0) {
            body.addView(Style.label(this, "没有中断过的任务，挺好的", 11.5f, Style.SUB));
        }
    }

    LinearLayout card(final String text, long ts) {
        String[] f = text.split("\\|", 7);
        String outcome = f.length > 0 ? f[0] : "-";
        String steps = f.length > 1 ? f[1] : "0";
        String ok = f.length > 2 ? f[2] : "0";
        String bad = f.length > 3 ? f[3] : "0";
        String secs = f.length > 4 ? f[4] : "0";
        String why = f.length > 5 ? f[5] : "";
        String tail = f.length > 6 ? f[6] : "";

        boolean done = "done".equals(outcome);
        boolean cron = "cron".equals(outcome);
        LinearLayout c = Style.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView tm = Style.label(this, Hist.when(ts), 11, Style.SUB);
        head.addView(tm, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView tag = Style.label(this, cron ? "定时" : (done ? "收工" : "中断"), 9.5f,
                cron ? 0xFF0B1216 : (done ? 0xFF0B1216 : 0xFF2A1F0B));
        tag.setPadding(Style.dp(this, 8), Style.dp(this, 2), Style.dp(this, 8), Style.dp(this, 2));
        tag.setBackground(Style.round(cron ? 0xFF6EC6FF : (done ? 0xFF48E0A8 : 0xFFE0B84A), Style.dp(this, 7), 0, 0));
        head.addView(tag);
        c.addView(head);

        c.addView(Style.label(this, steps + " 步 · 成功 " + ok + " · 失败 " + bad + " · 工具耗时 " + secs + "s",
                11.5f, Style.TXT), Style.lp(-1, -2, 0, Style.dp(this, 6), 0, 0));
        if (why.length() > 0) {
            c.addView(Style.label(this, "原因：" + why, 10.5f, Style.SUB), Style.lp(-1, -2, 0, Style.dp(this, 4), 0, 0));
        }
        if (tail.length() > 0) {
            TextView t = Style.label(this, tail, 10.5f, 0xFF9FB5AC);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            c.addView(t, Style.lp(-1, -2, 0, Style.dp(this, 4), 0, 0));
        }
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    copyOrShow(text);
                } catch (Throwable x) {
                }
            }
        });
        c.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("task", text));
                    Toast.makeText(TasksActivity.this, "已复制这条记录", Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                }
                return true;
            }
        });
        return c;
    }

    void rerunLast() {
        String g = "";
        try {
            g = TaskStore.read(this)[1];
        } catch (Throwable t) {
            g = "";
        }
        if (g == null || g.trim().length() == 0) {
            Toast.makeText(this, "还没有上一次的目标可以重跑", Toast.LENGTH_SHORT).show();
            return;
        }
        final String goal = g.trim();
        new AlertDialog.Builder(this)
                .setTitle("再跑一次这个目标？")
                .setMessage((goal.length() > 160 ? goal.substring(0, 160) + "…" : goal)
                        + "\n\n会把这句话重新发给 AI，按当前界面重新做一遍。")
                .setPositiveButton("再跑", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            if (Agent.I == null) {
                                Toast.makeText(TasksActivity.this, "主界面没在运行，先回去打开一次", Toast.LENGTH_LONG).show();
                                return;
                            }
                            if (Agent.I.running) {
                                Toast.makeText(TasksActivity.this, "现在正跑着，先回主界面停一下", Toast.LENGTH_LONG).show();
                                return;
                            }
                            Agent.I.send(goal);
                            Toast.makeText(TasksActivity.this, "已经交给 AI 了，回主界面看进度", Toast.LENGTH_SHORT).show();
                        } catch (Throwable x) {
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void copyOrShow(final String text) {
        String show = text.replace("|", "　");
        new AlertDialog.Builder(this)
                .setTitle("任务记录")
                .setMessage(show)
                .setPositiveButton("复制", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        try {
                            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("task", text));
                            Toast.makeText(TasksActivity.this, "已复制", Toast.LENGTH_SHORT).show();
                        } catch (Throwable t) {
                        }
                    }
                })
                .setNegativeButton("关", null)
                .show();
    }

    public void onBackPressed() {
        finish();
    }
}
