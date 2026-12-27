package com.tyxy.agent;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Style {

    public static final int BG = 0xFF08110F;
    public static final int BG2 = 0xFF0D1A18;
    public static final int CARD = 0xFF101E1C;
    public static final int CARD2 = 0xFF14251F;
    public static final int ACC = 0xFF3DDC97;
    public static final int ACC2 = 0xFF48E0A8;
    public static final int TXT = 0xFFE6F0F3;
    public static final int SUB = 0xFF8FA6B2;
    public static final int LINE = 0x223DDC97;
    public static final int OK = 0xFF3DDC97;
    public static final int ERR = 0xFFF0736A;
    public static final int LOADING = 0xFF7FB6C9;

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static GradientDrawable round(int color, int radius, int strokeW, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        if (strokeW > 0) {
            g.setStroke(strokeW, strokeColor);
        }
        return g;
    }

    public static GradientDrawable gradient(int c1, int c2, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(radius);
        return g;
    }

    public static LinearLayout page(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF061110, 0xFF0A1714, 0xFF081210});
        v.setBackground(g);
        return v;
    }

    public static LinearLayout topBar(final Context c, String title, final Runnable back) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 10), dp(c, 10), dp(c, 14), dp(c, 8));
        TextView b = new TextView(c);
        b.setText("‹");
        b.setTextSize(24);
        b.setTextColor(ACC);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = round(0x143DDC97, dp(c, 12), 0, 0);
        b.setBackground(bg);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    if (back != null) {
                        back.run();
                    }
                } catch (Throwable t) {
                }
            }
        });
        row.addView(b, new LinearLayout.LayoutParams(dp(c, 38), dp(c, 38)));
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(TXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(dp(c, 12), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    public static TextView button(Context c, String label, boolean primary) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 11), dp(c, 16), dp(c, 11));
        if (primary) {
            b.setTextColor(0xFF06231B);
            b.setBackground(gradient(0xFF6FF0BE, 0xFF3DDC97, dp(c, 14)));
        } else {
            b.setTextColor(ACC);
            b.setBackground(round(0x143DDC97, dp(c, 14), dp(c, 1), 0x333DDC97));
        }
        b.setClickable(true);
        return b;
    }

    public static void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, android.view.MotionEvent e) {
                try {
                    if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                        view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    } else if (e.getAction() == android.view.MotionEvent.ACTION_UP
                            || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    }
                    return false;
                } catch (Throwable t) {
                    return false;
                }
            }
        });
    }

    public static void fadeUp(View v, long delay) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 14));
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(260).start();
    }

    public static TextView label(Context c, String s, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(c, 15), dp(c, 14), dp(c, 15), dp(c, 14));
        v.setBackground(round(CARD, dp(c, 18), dp(c, 1), LINE));
        return v;
    }

    public static LinearLayout.LayoutParams lpw(int w, int h, int l, int t, int r, int b, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        p.setMargins(l, t, r, b);
        return p;
    }

    public static LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    public static void divider(Context c, LinearLayout parent) {
        View d = new View(c);
        d.setBackgroundColor(0x1A8FA6B2);
        parent.addView(d, lp(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 1), 0, dp(c, 10), 0, dp(c, 10)));
    }
}
