package com.tyxy.agent;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class Sheet {

    public interface Cb {
        void on(int i);
    }

    public interface Go {
        void run();
    }

    public static class Card {
        public String title;
        public String sub;
        public boolean header;
        public String[] actions;
        public Runnable[] acts;
        public boolean[] primary;
        public Runnable open;

        public Card(String t, String s) {
            this.title = t;
            this.sub = s;
            this.header = true;
        }

        public Card(String t, String s, String[] a, Runnable[] ac, boolean[] p) {
            this.title = t;
            this.sub = s;
            this.header = false;
            this.actions = a;
            this.acts = ac;
            this.primary = p;
        }
    }

    public static Dialog cards(final Activity a, String title, String note, final java.util.List<Card> cards) {
        if (bg(a, new Runnable() {
            public void run() {
                cards(a, title, note, cards);
            }
        })) {
            return null;
        }
        if (cards == null || cards.isEmpty()) {
            return null;
        }
        final Dialog d = base(a);
        if (d == null) {
            return null;
        }
        LinearLayout root = shell(a);
        View gv = grip(a, root);
        LinearLayout hv = title(a, root, title, note);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < cards.size(); i++) {
            final Card c = cards.get(i);
            if (c.header) {
                TextView h = new TextView(a);
                h.setText(c.title);
                h.setTextSize(11.5f);
                h.setTextColor(Style.SUB);
                h.setPadding(Style.dp(a, 10), Style.dp(a, 12), Style.dp(a, 10), Style.dp(a, 4));
                box.addView(h, Style.lp(-1, -2, 0, 0, 0, 0));
                continue;
            }
            LinearLayout card = Style.card(a);
            TextView t = Style.label(a, c.title, 14f, Style.TXT);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(t, Style.lp(-1, -2, 0, 0, 0, 0));
            if (c.sub != null && c.sub.length() > 0) {
                TextView s = Style.label(a, c.sub, 11.5f, Style.SUB);
                s.setLineSpacing(Style.dp(a, 2), 1f);
                card.addView(s, Style.lp(-1, -2, 0, Style.dp(a, 5), 0, 0));
            }
            if (c.actions != null && c.actions.length > 0) {
                LinearLayout bar = new LinearLayout(a);
                bar.setOrientation(LinearLayout.HORIZONTAL);
                bar.setPadding(0, Style.dp(a, 9), 0, 0);
                for (int k = 0; k < c.actions.length; k++) {
                    final Runnable r = c.acts == null ? null : c.acts[k];
                    boolean prim = c.primary != null && k < c.primary.length && c.primary[k];
                    TextView b = Style.button(a, c.actions[k], prim);
                    b.setTextSize(12f);
                    b.setPadding(Style.dp(a, 10), Style.dp(a, 9), Style.dp(a, 10), Style.dp(a, 9));
                    b.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View x) {
                            try {
                                if (r != null) {
                                    r.run();
                                }
                            } catch (Throwable t) {
                            }
                        }
                    });
                    Style.press(b);
                    LinearLayout.LayoutParams bp = Style.lpw(0, -2, 0, 0, k == c.actions.length - 1 ? 0 : Style.dp(a, 8), 0, 1f);
                    bar.addView(b, bp);
                }
                card.addView(bar, Style.lp(-1, -2, 0, 0, 0, 0));
            }
            if (c.open != null) {
                card.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        try {
                            c.open.run();
                        } catch (Throwable t) {
                        }
                    }
                });
                Style.press(card);
            }
            box.addView(card, Style.lp(-1, -2, 0, i == 0 ? Style.dp(a, 2) : Style.dp(a, 10), 0, 0));
        }
        cancelRow(a, root, d);
        show(a, d, root, sv, box, gv, hv);
        return d;
    }

    static int hairline() {
        return 0x1A8FA6B2;
    }

    static Dialog base(final Activity a) {
        try {
            if (a == null || a.isFinishing()) {
                return null;
            }
            Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            return d;
        } catch (Throwable t) {
            return null;
        }
    }

    static LinearLayout shell(Activity a) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0C1614);
        float r = Style.dp(a, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Style.dp(a, 1), 0x263DDC97);
        root.setBackground(bg);
        root.setPadding(Style.dp(a, 10), Style.dp(a, 8), Style.dp(a, 10), Style.dp(a, 14));
        return root;
    }

    static View grip(Activity a, LinearLayout root) {
        View g = new View(a);
        GradientDrawable gb = new GradientDrawable();
        gb.setColor(0xFF27403F);
        gb.setCornerRadius(Style.dp(a, 2));
        g.setBackground(gb);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Style.dp(a, 44), Style.dp(a, 4));
        p.gravity = Gravity.CENTER_HORIZONTAL;
        p.bottomMargin = Style.dp(a, 12);
        root.addView(g, p);
        return g;
    }

    static LinearLayout title(Activity a, LinearLayout root, String t, String note) {
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(Style.dp(a, 8), 0, Style.dp(a, 8), Style.dp(a, 8));
        TextView tv = new TextView(a);
        tv.setText(t == null ? "" : t);
        tv.setTextSize(15f);
        tv.setTextColor(Style.TXT);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(tv, new LinearLayout.LayoutParams(-1, -2));
        if (note != null && note.length() > 0) {
            TextView s = new TextView(a);
            s.setText(note);
            s.setTextSize(11.5f);
            s.setTextColor(Style.SUB);
            s.setPadding(0, Style.dp(a, 4), 0, 0);
            s.setLineSpacing(Style.dp(a, 2), 1f);
            head.addView(s, new LinearLayout.LayoutParams(-1, -2));
        }
        root.addView(head, new LinearLayout.LayoutParams(-1, -2));
        return head;
    }

    static void show(final Activity a, final Dialog d, LinearLayout root, final ScrollView sv, final View box, final View grip, final View head) {
        try {
            show0(a, d, root, sv, box, grip, head);
        } catch (Throwable t) {
            try {
                d.dismiss();
            } catch (Throwable t2) {
            }
        }
    }

    static void slideDown(final View panel, final Dialog d) {
        try {
            int h = panel.getHeight() > 0 ? panel.getHeight() : Style.dp(panel.getContext(), 300);
            panel.animate().translationY(h).alpha(0.15f).setDuration(170).withEndAction(new Runnable() {
                public void run() {
                    try {
                        d.dismiss();
                    } catch (Throwable t) {
                    }
                }
            }).start();
        } catch (Throwable t) {
            try {
                d.dismiss();
            } catch (Throwable t2) {
            }
        }
    }

    static void drag(final View handle, final View panel, final Dialog d) {
        if (handle == null) {
            return;
        }
        final int th = Style.dp(panel.getContext(), 92);
        handle.setOnTouchListener(new View.OnTouchListener() {
            float y0 = 0;
            boolean on = false;

            public boolean onTouch(View v, MotionEvent e) {
                try {
                    int act = e.getAction();
                    if (act == MotionEvent.ACTION_DOWN) {
                        y0 = e.getRawY();
                        on = true;
                        return true;
                    }
                    if (act == MotionEvent.ACTION_MOVE && on) {
                        float dy = e.getRawY() - y0;
                        if (dy < 0) {
                            dy = 0;
                        }
                        panel.setTranslationY(dy);
                        return true;
                    }
                    if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                        float dy = e.getRawY() - y0;
                        on = false;
                        if (dy > th) {
                            slideDown(panel, d);
                        } else {
                            panel.animate().translationY(0).setDuration(140).start();
                        }
                        return true;
                    }
                    return false;
                } catch (Throwable t) {
                    return false;
                }
            }
        });
    }

    static void show0(final Activity a, final Dialog d, LinearLayout root, final ScrollView sv, final View box, final View gripV, final View headV) {
        final android.widget.FrameLayout wrap = new android.widget.FrameLayout(a);
        wrap.setBackgroundColor(0x00000000);
        wrap.addView(root, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        d.setContentView(wrap);
        d.setCanceledOnTouchOutside(false);
        wrap.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                try {
                    if (e.getAction() != MotionEvent.ACTION_DOWN) {
                        return false;
                    }
                    int[] loc = new int[2];
                    root.getLocationOnScreen(loc);
                    float y = e.getRawY();
                    if (y < loc[1] - Style.dp(a, 6)) {
                        slideDown(root, d);
                        return true;
                    }
                    return false;
                } catch (Throwable t) {
                    return false;
                }
            }
        });
        drag(gripV, root, d);
        drag(headV, root, d);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setGravity(Gravity.BOTTOM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams at = w.getAttributes();
            at.dimAmount = 0.6f;
            at.width = -1;
            at.height = -1;
            w.setAttributes(at);
            w.getDecorView().setPadding(Style.dp(a, 8), 0, Style.dp(a, 8), 0);
        }
        d.show();
        if (w != null) {
            w.setLayout(-1, -1);
        }
        final int lim = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.84f);
        root.post(new Runnable() {
            public void run() {
                try {
                    int h = root.getHeight();
                    if (h > lim) {
                        ViewGroup.LayoutParams p = root.getLayoutParams();
                        p.height = lim;
                        root.setLayoutParams(p);
                    }
                } catch (Throwable t) {
                }
            }
        });
        if (sv != null && box != null) {
            final int cap = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.6f);
            box.post(new Runnable() {
                public void run() {
                    try {
                        int h = box.getHeight();
                        if (h > cap) {
                            ViewGroup.LayoutParams p = sv.getLayoutParams();
                            p.height = cap;
                            sv.setLayoutParams(p);
                        }
                    } catch (Throwable t) {
                    }
                }
            });
        }
    }

    static TextView row(Activity a, String text, boolean sel, boolean danger) {
        TextView v = new TextView(a);
        v.setText(text == null ? "" : text);
        v.setTextSize(13.5f);
        v.setTextColor(danger ? Style.ERR : (sel ? Style.ACC : Style.TXT));
        v.setPadding(Style.dp(a, 15), Style.dp(a, 13), Style.dp(a, 15), Style.dp(a, 13));
        v.setLineSpacing(Style.dp(a, 2), 1f);
        if (sel) {
            v.setBackground(Style.round(0x1C3DDC97, Style.dp(a, 14), Style.dp(a, 1), 0x333DDC97));
        } else {
            v.setBackground(Style.round(0x00000000, Style.dp(a, 14), 0, 0));
        }
        Style.press(v);
        return v;
    }

    static void cancelRow(final Activity a, LinearLayout root, final Dialog d) {
        TextView c = new TextView(a);
        c.setText("取消");
        c.setGravity(Gravity.CENTER);
        c.setTextSize(13f);
        c.setTextColor(Style.SUB);
        c.setPadding(0, Style.dp(a, 12), 0, Style.dp(a, 12));
        c.setBackground(Style.round(0x0DFFFFFF, Style.dp(a, 14), 0, 0));
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    d.dismiss();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(c);
        root.addView(c, Style.lp(-1, -2, 0, Style.dp(a, 10), 0, 0));
    }

    static boolean bg(final Activity a, final Runnable r) {
        try {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                return false;
            }
            if (a == null) {
                return true;
            }
            a.runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        r.run();
                    } catch (Throwable t) {
                    }
                }
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Dialog list(final Activity a, final String title, final String note, final String[] items,
            final int cur, final Cb cb) {
        if (bg(a, new Runnable() {
            public void run() {
                list(a, title, note, items, cur, cb);
            }
        })) {
            return null;
        }
        if (items == null || items.length == 0) {
            return null;
        }
        final Dialog d = base(a);
        if (d == null) {
            return null;
        }
        LinearLayout root = shell(a);
        View gv = grip(a, root);
        LinearLayout hv = title(a, root, title, note);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView v = row(a, items[i], i == cur, false);
            v.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        d.dismiss();
                        cb.on(idx);
                    } catch (Throwable t) {
                    }
                }
            });
            box.addView(v, Style.lp(-1, -2, 0, i == 0 ? Style.dp(a, 2) : Style.dp(a, 2), 0, 0));
        }
        cancelRow(a, root, d);
        show(a, d, root, sv, box, gv, hv);
        return d;
    }

    public static Dialog multi(final Activity a, String title, String note, final String[] items,
            final boolean[] disabled, final boolean[] state, final Runnable onChanged,
            final String[] barLabels, final Runnable[] barActs, final boolean[] barPrim) {
        if (bg(a, new Runnable() {
            public void run() {
                multi(a, title, note, items, disabled, state, onChanged, barLabels, barActs, barPrim);
            }
        })) {
            return null;
        }
        if (items == null || items.length == 0) {
            return null;
        }
        final Dialog d = base(a);
        if (d == null) {
            return null;
        }
        LinearLayout root = shell(a);
        View gv = grip(a, root);
        LinearLayout hv = title(a, root, title, note);
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            final boolean off = disabled != null && idx < disabled.length && disabled[idx];
            final LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            final TextView mark = new TextView(a);
            mark.setTextSize(14f);
            mark.setPadding(Style.dp(a, 4), 0, Style.dp(a, 10), 0);
            final TextView label = Style.label(a, items[idx], 13.5f, off ? Style.SUB : Style.TXT);
            label.setLineSpacing(Style.dp(a, 2), 1f);
            row.addView(mark);
            row.addView(label);
            final Runnable paint = new Runnable() {
                public void run() {
                    try {
                        boolean on = state != null && state[idx];
                        mark.setText(on ? "✓" : "□");
                        mark.setTextColor(off ? Style.SUB : (on ? Style.ACC : Style.SUB));
                        row.setBackground(on ? Style.round(0x1C3DDC97, Style.dp(a, 14), Style.dp(a, 1), 0x333DDC97)
                                : Style.round(0x00000000, Style.dp(a, 14), 0, 0));
                    } catch (Throwable t) {
                    }
                }
            };
            paint.run();
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View x) {
                    try {
                        if (off) {
                            return;
                        }
                        if (state != null) {
                            state[idx] = !state[idx];
                        }
                        paint.run();
                        if (onChanged != null) {
                            onChanged.run();
                        }
                    } catch (Throwable t) {
                    }
                }
            });
            Style.press(row);
            box.addView(row, Style.lp(-1, -2, 0, idx == 0 ? Style.dp(a, 2) : Style.dp(a, 2), 0, 0));
        }
        if (barLabels != null && barActs != null && barLabels.length == barActs.length) {
            LinearLayout bar = new LinearLayout(a);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setPadding(0, Style.dp(a, 10), 0, 0);
            for (int k = 0; k < barLabels.length; k++) {
                final Runnable r = barActs[k];
                boolean prim = barPrim != null && k < barPrim.length && barPrim[k];
                TextView b = Style.button(a, barLabels[k], prim);
                b.setTextSize(12f);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View x) {
                        try {
                            if (r != null) {
                                r.run();
                            }
                        } catch (Throwable t) {
                        }
                    }
                });
                Style.press(b);
                bar.addView(b, Style.lpw(0, -2, 0, 0, k == barLabels.length - 1 ? 0 : Style.dp(a, 8), 0, 1f));
            }
            root.addView(bar, Style.lp(-1, -2, 0, 0, 0, 0));
        }
        cancelRow(a, root, d);
        show(a, d, root, sv, box, gv, hv);
        return d;
    }

    public static Dialog list(final Activity a, String title, String[] items, int cur, final Cb cb) {
        return list(a, title, "", items, cur, cb);
    }

    public static Dialog list(final Activity a, String title, String[] items, final Cb cb) {
        return list(a, title, "", items, -1, cb);
    }

    public static Dialog list(final Activity a, String title, String note, String[] items, final Cb cb) {
        return list(a, title, note, items, -1, cb);
    }

    public static Dialog info(final Activity a, final String title, final String body) {
        if (bg(a, new Runnable() {
            public void run() {
                info(a, title, body);
            }
        })) {
            return null;
        }
        final Dialog d = base(a);
        if (d == null) {
            return null;
        }
        LinearLayout root = shell(a);
        View gv = grip(a, root);
        LinearLayout hv = title(a, root, title, "");
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(true);
        TextView tv = new TextView(a);
        tv.setText(body == null ? "" : body);
        tv.setTextSize(12.5f);
        tv.setTextColor(Style.TXT);
        tv.setTextIsSelectable(true);
        tv.setLineSpacing(Style.dp(a, 3), 1f);
        tv.setPadding(Style.dp(a, 8), Style.dp(a, 2), Style.dp(a, 8), Style.dp(a, 10));
        sv.addView(tv, new ViewGroup.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        TextView ok = new TextView(a);
        ok.setText("知道了");
        ok.setGravity(Gravity.CENTER);
        ok.setTextSize(13.5f);
        ok.setTextColor(0xFF06231A);
        ok.setTypeface(Typeface.DEFAULT_BOLD);
        ok.setBackground(Style.round(Style.ACC, Style.dp(a, 14), 0, 0));
        ok.setPadding(0, Style.dp(a, 13), 0, Style.dp(a, 13));
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    d.dismiss();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(ok);
        LinearLayout irow = new LinearLayout(a);
        irow.setOrientation(LinearLayout.HORIZONTAL);
        TextView cp = new TextView(a);
        cp.setText("复制全文");
        cp.setGravity(Gravity.CENTER);
        cp.setTextSize(13f);
        cp.setTextColor(Style.ACC);
        cp.setBackground(Style.round(0x2233D6A0, Style.dp(a, 14), 1, 0x5533D6A0));
        cp.setPadding(0, Style.dp(a, 11), 0, Style.dp(a, 11));
        cp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) a
                            .getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("info", body == null ? "" : body));
                    cp.setText("已复制");
                    android.widget.Toast.makeText(a, "已复制到剪贴板", android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(cp);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, -2);
        clp.weight = 1;
        clp.rightMargin = Style.dp(a, 8);
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(0, -2);
        okp.weight = 1;
        irow.addView(cp, clp);
        irow.addView(ok, okp);
        root.addView(irow, Style.lp(-1, -2, 0, Style.dp(a, 12), 0, 0));
        show(a, d, root, sv, tv, gv, hv);
        return d;
    }

    public static Dialog confirm(final Activity a, final String title, final String body, final String okText,
            final Go ok) {
        if (bg(a, new Runnable() {
            public void run() {
                confirm(a, title, body, okText, ok);
            }
        })) {
            return null;
        }
        final Dialog d = base(a);
        if (d == null) {
            return null;
        }
        LinearLayout root = shell(a);
        View gv = grip(a, root);
        LinearLayout hv = title(a, root, title, body);
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        TextView no = new TextView(a);
        no.setText("算了");
        no.setGravity(Gravity.CENTER);
        no.setTextSize(13f);
        no.setTextColor(Style.SUB);
        no.setBackground(Style.round(0x0DFFFFFF, Style.dp(a, 14), 0, 0));
        no.setPadding(0, Style.dp(a, 13), 0, Style.dp(a, 13));
        no.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    d.dismiss();
                } catch (Throwable t) {
                }
            }
        });
        Style.press(no);
        TextView yes = new TextView(a);
        yes.setText(okText == null ? "确定" : okText);
        yes.setGravity(Gravity.CENTER);
        yes.setTextSize(13.5f);
        yes.setTextColor(0xFF06231A);
        yes.setTypeface(Typeface.DEFAULT_BOLD);
        yes.setBackground(Style.round(Style.ACC, Style.dp(a, 14), 0, 0));
        yes.setPadding(0, Style.dp(a, 13), 0, Style.dp(a, 13));
        yes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    d.dismiss();
                    if (ok != null) {
                        ok.run();
                    }
                } catch (Throwable t) {
                }
            }
        });
        Style.press(yes);
        bar.addView(no, Style.lpw(0, -2, 0, 0, 0, 0, 1f));
        bar.addView(yes, Style.lpw(0, -2, Style.dp(a, 8), 0, 0, 0, 1f));
        root.addView(bar, Style.lp(-1, -2, 0, Style.dp(a, 12), 0, 0));
        show(a, d, root, null, null, gv, hv);
        return d;
    }

    public static Dialog list(final Activity a, String title, String note, String[] items, int cur, final android.content.DialogInterface.OnClickListener l) {
        return list(a, title, note, items, cur, new Cb() {
            public void on(int i) {
                try {
                    if (l != null) {
                        l.onClick(null, i);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static Dialog list(final Activity a, String title, String note, String[] items, final android.content.DialogInterface.OnClickListener l) {
        return list(a, title, note, items, -1, l);
    }
}
