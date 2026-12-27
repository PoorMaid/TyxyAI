package com.tyxy.agent;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class SplashActivity extends Activity {

    int W = 0xFFFFF6E6;
    int W2 = 0xFFDCC6A6;
    int G1 = 0xFFFFD79A;
    int G2 = 0xFFB99B74;
    int BD = 0x44E0B074;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Care.splashOn(this)) {
            go();
            return;
        }
        try {
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            getWindow().setFormat(PixelFormat.TRANSLUCENT);
        } catch (Throwable t) {
        }
        LinearLayout root = Style.page(this);
        root.setPadding(0, 0, 0, 0);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF23170A, 0xFF170F06, 0xFF0A0703});
        root.setBackground(bg);

        root.addView(header(), new LinearLayout.LayoutParams(-1, -2));

        final ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Style.dp(this, 16), Style.dp(this, 6), Style.dp(this, 16), Style.dp(this, 8));

        if (Care.on(this)) {
            box.addView(artCard(), new LinearLayout.LayoutParams(-1, -2));
            box.addView(chip(), Style.lp(-1, -2, 0, Style.dp(this, 16), 0, 0));
            box.addView(title(), Style.lp(-1, -2, 0, Style.dp(this, 12), 0, 0));
            box.addView(desc(), Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
            box.addView(stat(), Style.lp(-1, -2, 0, Style.dp(this, 16), 0, 0));
            box.addView(gallery(), Style.lp(-1, -2, 0, Style.dp(this, 14), 0, 0));
            box.addView(btnRow(), Style.lp(-1, -2, 0, Style.dp(this, 16), 0, 0));
            box.addView(midFoot(), Style.lp(-1, -2, 0, Style.dp(this, 12), 0, 0));
            box.addView(info(), Style.lp(-1, -2, 0, Style.dp(this, 18), 0, 0));
        } else {
            box.addView(plain(), Style.lp(-1, -2, 0, Style.dp(this, 10), 0, 0));
        }

        sc.addView(box);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        addFoot(root);
        setContentView(root);
        Style.fadeUp(box, 80);

        sc.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            public void onScrollChange(View v, int x, int y, int ox, int oy) {
                View c = sc.getChildAt(0);
                if (c instanceof LinearLayout) {
                    View a = ((LinearLayout) c).getChildAt(0);
                    if (a != null && a.getBackground() != null) {
                        a.setTranslationY(-Math.min(y * 0.22f, Style.dp(SplashActivity.this, 46)));
                    }
                }
            }
        });
    }

    View header() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Style.dp(this, 18), Style.dp(this, 20), Style.dp(this, 14), Style.dp(this, 4));
        TextView brand = Style.label(this, "蜥蜴 AI  ·  " + verName() + "  ·  田园蜥蜴", 10.5f, 0x99E8D2B4);
        head.addView(brand, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView skip = Style.label(this, "跳过 ›", 11f, 0xFFFFFFFF);
        skip.setPadding(Style.dp(this, 14), Style.dp(this, 6), Style.dp(this, 14), Style.dp(this, 6));
        skip.setBackground(Style.round(0x2EFFFFFF, Style.dp(this, 15), 0, 0));
        Style.press(skip);
        skip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    go();
                } catch (Throwable x) {
                }
            }
        });
        head.addView(skip, new LinearLayout.LayoutParams(-2, -2));
        return head;
    }

    View artCard() {
        FrameLayout wrap = new FrameLayout(this);
        GradientDrawable ag = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF3E2A12, 0xFF221607, 0xFF120C06});
        ag.setCornerRadius(Style.dp(this, 22));
        wrap.setBackground(ag);
        wrap.setClipToOutline(true);
        CareArt art = new CareArt(this);
        wrap.addView(art, new FrameLayout.LayoutParams(-1, -1));
        int hpx = getResources().getDisplayMetrics().heightPixels;
        int ah = (int) (hpx * 0.46f);
        int min = Style.dp(this, 250);
        int max = Style.dp(this, 420);
        if (ah < min) {
            ah = min;
        }
        if (ah > max) {
            ah = max;
        }
        wrap.setLayoutParams(new LinearLayout.LayoutParams(-1, ah));
        return wrap;
    }

    View chip() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = Style.label(this, "宝贝回家志愿者协会 · 公益宣传", 10.5f, 0xFFF0D3A4);
        t.setPadding(Style.dp(this, 13), Style.dp(this, 6), Style.dp(this, 13), Style.dp(this, 6));
        t.setBackground(Style.round(0x1FFFD9A0, Style.dp(this, 16), Style.dp(this, 1), BD));
        row.addView(t, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    View title() {
        TextView t = Style.label(this, "关爱儿童，\n我们共同的责任", 25f, W);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Style.dp(this, 6), 1f);
        return t;
    }

    View desc() {
        TextView t = Style.label(this, "寻亲帮助全部免费，\n宝贝回家不会以任何理由收取费用。", 11.5f, W2);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(Style.dp(this, 5), 1f);
        return t;
    }

    View gallery() {
        FrameLayout wrap = new FrameLayout(this);
        final int gap = Style.dp(this, 12);
        int sw = getResources().getDisplayMetrics().widthPixels;
        final int side = sw - Style.dp(this, 56);
        final int ch = (int) (side * 0.66f);
        final float rad = Style.dp(this, 20);
        final HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setPadding(Style.dp(this, 28), 0, Style.dp(this, 28), 0);
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        String[] caps = new String[]{"让爱回家", "每一个孩子都值得被找到", "团圆不是奢望", "我们一起找"};
        for (int i = 1; i <= 4; i++) {
            int rid = getResources().getIdentifier("care_p" + i, "drawable", getPackageName());
            FrameLayout card = new FrameLayout(this);
            GradientDrawable cbg = new GradientDrawable();
            cbg.setColor(0xFF1B1209);
            cbg.setCornerRadius(rad);
            cbg.setStroke(Style.dp(this, 1), 0x55E0B074);
            card.setBackground(cbg);
            card.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            if (rid != 0) {
                iv.setImageResource(rid);
            }
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(this);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x00000000, 0xD9000000}));
            card.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            TextView cap = Style.label(this, caps[i - 1], 11.5f, 0xFFFFE9C8);
            cap.setPadding(Style.dp(this, 14), 0, Style.dp(this, 14), Style.dp(this, 12));
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, -2);
            clp.gravity = Gravity.BOTTOM;
            card.addView(cap, clp);
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(side, ch);
            lp2.rightMargin = gap;
            row.addView(card, lp2);
        }
        hs.addView(row, new FrameLayout.LayoutParams(-2, -2));
        wrap.addView(hs, new FrameLayout.LayoutParams(-1, ch));

        final LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < 4; i++) {
            View d = new View(this);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Style.dp(this, 6), Style.dp(this, 6));
            dl.leftMargin = Style.dp(this, 3);
            dl.rightMargin = Style.dp(this, 3);
            d.setBackground(Style.round(0x33FFFFFF, Style.dp(this, 3), 0, 0));
            dots.addView(d, dl);
        }
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-2, -2);
        dlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        dlp.bottomMargin = Style.dp(this, 12);
        wrap.addView(dots, dlp);

        final int step = side + gap;
        final int[] page = new int[]{0};
        final int[] hold = new int[]{0};
        hs.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            public void onScrollChange(View v, int x, int y, int ox, int oy) {
                int idx = step <= 0 ? 0 : Math.round((float) x / step);
                if (idx < 0) {
                    idx = 0;
                }
                if (idx > 3) {
                    idx = 3;
                }
                page[0] = idx;
                if (x == 0 || x >= step * 3) {
                    hold[0] = 0;
                }
                for (int i = 0; i < dots.getChildCount(); i++) {
                    dots.getChildAt(i).setBackground(Style.round(i == idx ? 0xFFE8C08A : 0x33FFFFFF, Style.dp(SplashActivity.this, 3), 0, 0));
                }
                int vw = hs.getWidth();
                if (vw <= 0) {
                    return;
                }
                for (int i = 0; i < row.getChildCount(); i++) {
                    View c2 = row.getChildAt(i);
                    float cc = c2.getLeft() + c2.getWidth() / 2f - x;
                    float d = Math.abs(cc - vw / 2f) / (vw / 2f + 1f);
                    float sc = 1f - Math.min(0.06f, d * 0.06f);
                    c2.setScaleX(sc);
                    c2.setScaleY(sc);
                    c2.setAlpha(1f - Math.min(0.22f, d * 0.22f));
                }
            }
        });

        final Runnable[] tick = new Runnable[1];
        tick[0] = new Runnable() {
            public void run() {
                if (isFinishing() || hs.getWindowToken() == null) {
                    return;
                }
                try {
                    int nx = (page[0] + 1) % 4;
                    hs.smoothScrollTo(nx * step, 0);
                } catch (Throwable x) {
                }
                hs.postDelayed(tick[0], 3400);
            }
        };
        hs.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                if (e.getAction() == android.view.MotionEvent.ACTION_DOWN) {
                    hold[0] = 1;
                    hs.removeCallbacks(tick[0]);
                } else if (e.getAction() == android.view.MotionEvent.ACTION_UP || e.getAction() == android.view.MotionEvent.ACTION_CANCEL) {
                    hs.removeCallbacks(tick[0]);
                    hs.postDelayed(tick[0], 4200);
                }
                return false;
            }
        });
        hs.postDelayed(tick[0], 2800);
        return wrap;
    }

    View stat() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(one(3934, "个", "家庭已团圆"), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView gap = new TextView(this);
        gap.setBackground(Style.round(0x22E0B074, Style.dp(this, 1), 0, 0));
        row.addView(gap, new LinearLayout.LayoutParams(Style.dp(this, 1), Style.dp(this, 34)));
        row.addView(one(91648, "名", "志愿者在行动"), new LinearLayout.LayoutParams(0, -2, 1f));
        return row;
    }

    View one(final int num, String unit, String label) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout numRow = new LinearLayout(this);
        numRow.setOrientation(LinearLayout.HORIZONTAL);
        numRow.setGravity(Gravity.BOTTOM);
        final TextView n = Style.label(this, "0", 26f, G1);
        n.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        numRow.addView(n, new LinearLayout.LayoutParams(-2, -2));
        TextView u = Style.label(this, unit, 11f, G2);
        u.setPadding(0, 0, 0, Style.dp(this, 5));
        numRow.addView(u, new LinearLayout.LayoutParams(-2, -2));
        col.addView(numRow, new LinearLayout.LayoutParams(-2, -2));
        TextView l = Style.label(this, label, 10.5f, G2);
        col.addView(l, Style.lp(-2, -2, 0, Style.dp(this, 3), 0, 0));
        countUp(n, num);
        return col;
    }

    void countUp(final TextView tv, final int target) {
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(1500);
        a.setStartDelay(320);
        a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator an) {
                float t = (Float) an.getAnimatedValue();
                tv.setText(String.valueOf((int) Math.round(target * t)));
            }
        });
        a.start();
    }

    View btnRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView b = Style.label(this, "让爱回家 · 让家团圆", 12.5f, 0xFFFFE6C0);
        b.setPadding(Style.dp(this, 26), Style.dp(this, 11), Style.dp(this, 26), Style.dp(this, 11));
        b.setBackground(Style.round(0x14FFD9A0, Style.dp(this, 22), Style.dp(this, 1), 0x66E0B074));
        Style.press(b);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Care.openSite(SplashActivity.this);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(b, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    View midFoot() {
        TextView t = Style.label(this, "公益广告 · 传递温暖", 9.5f, 0xFF8E7A5C);
        t.setGravity(Gravity.CENTER);
        t.setLetterSpacing(0.08f);
        return t;
    }

    View info() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(Style.round(0x14000000, Style.dp(this, 14), Style.dp(this, 1), 0x22E0B074));
        col.setPadding(Style.dp(this, 14), Style.dp(this, 12), Style.dp(this, 14), Style.dp(this, 12));
        TextView t = Style.label(this, "孩子失踪不用等 24 小时，立刻拨 110。", 10.5f, 0xFFA89272);
        t.setGravity(Gravity.CENTER);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView site = Style.button(this, "官方网站", false);
        site.setTextSize(11.5f);
        site.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Care.openSite(SplashActivity.this);
                } catch (Throwable x) {
                }
            }
        });
        row.addView(site, Style.lpw(0, -2, 0, Style.dp(this, 10), Style.dp(this, 6), 0, 1f));
        TextView call = Style.label(this, "拨 110", 11.5f, 0xFF1A1206);
        call.setGravity(Gravity.CENTER);
        call.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        GradientDrawable cg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFD79A, 0xFFE0B074});
        cg.setCornerRadius(Style.dp(this, 14));
        call.setBackground(cg);
        Style.press(call);
        call.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:110")));
                } catch (Throwable t2) {
                }
            }
        });
        row.addView(call, Style.lpw(0, -2, 0, Style.dp(this, 10), 0, 0, 1f));
        col.addView(row);
        return col;
    }

    View plain() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(0, Style.dp(this, 40), 0, Style.dp(this, 40));
        TextView n = Style.label(this, "蜥蜴 AI", 24f, W);
        n.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(n, new LinearLayout.LayoutParams(-1, -2));
        n.setGravity(Gravity.CENTER);
        TextView v = Style.label(this, "v" + verName() + " · 田园蜥蜴", 11f, G2);
        v.setGravity(Gravity.CENTER);
        col.addView(v, Style.lp(-1, -2, 0, Style.dp(this, 8), 0, 0));
        return col;
    }

    void addFoot(LinearLayout root) {
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(Style.dp(this, 18), Style.dp(this, 6), Style.dp(this, 16), Style.dp(this, 14));
        TextView skip = Style.label(this, "关闭启动页", 10.5f, 0xFF6F5E45);
        skip.setPadding(Style.dp(this, 4), Style.dp(this, 8), Style.dp(this, 8), Style.dp(this, 8));
        skip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Care.setSplash(SplashActivity.this, false);
                    go();
                } catch (Throwable x) {
                }
            }
        });
        foot.addView(skip, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView ent = Style.label(this, "进入应用  ›", 13f, 0xFF1A1206);
        ent.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        ent.setGravity(Gravity.CENTER);
        ent.setPadding(Style.dp(this, 26), Style.dp(this, 11), Style.dp(this, 26), Style.dp(this, 11));
        GradientDrawable gb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFD79A, 0xFFE0B074});
        gb.setCornerRadius(Style.dp(this, 22));
        ent.setBackground(gb);
        Style.press(ent);
        ent.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    go();
                } catch (Throwable x) {
                }
            }
        });
        foot.addView(ent, new LinearLayout.LayoutParams(-2, -2));
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));
        Style.fadeUp(foot, 240);
    }

    String verName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    void go() {
        try {
            startActivity(new Intent(this, MainActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (Throwable t) {
        }
        finish();
    }

    public void onBackPressed() {
        finish();
    }
}
