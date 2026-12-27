package com.tyxy.agent;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

public class CareArt extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private Bitmap bgB;
    private Bitmap rayB;
    private Bitmap frB;
    private float[] dx = new float[46];
    private float[] dy = new float[46];
    private float[] dr = new float[46];
    private float[] dd = new float[46];
    private float phase;
    private ValueAnimator va;

    public CareArt(Context c) {
        super(c);
    }

    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        build(w, h);
        start();
    }

    void start() {
        if (va != null) {
            return;
        }
        va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(5600);
        va.setRepeatCount(ValueAnimator.INFINITE);
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                phase = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        va.start();
    }

    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start();
    }

    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (va != null) {
            va.cancel();
            va = null;
        }
        drop();
    }

    void build(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (bgB != null && bgB.getWidth() == w && bgB.getHeight() == h) {
            return;
        }
        drop();
        bgB = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        rayB = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        frB = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        drawBg(new Canvas(bgB), w, h);
        float s = Math.min(w / 720f, h / 640f) * 1.05f;
        for (int i = 1; i < 3; i++) {
            Canvas c = new Canvas(i == 1 ? rayB : frB);
            c.save();
            c.translate((w - 720f * s) / 2f, (h - 640f * s) / 2f);
            c.scale(s, s);
            if (i == 1) {
                drawRays(c);
            } else {
                drawFront(c);
            }
            c.restore();
        }
        java.util.Random rnd = new java.util.Random(19);
        for (int i = 0; i < dx.length; i++) {
            dx[i] = rnd.nextFloat() * w;
            dy[i] = rnd.nextFloat() * h * 0.60f;
            dr[i] = 1.2f + rnd.nextFloat() * 2.2f;
            dd[i] = rnd.nextFloat();
        }
    }

    void drop() {
        if (bgB != null) {
            bgB.recycle();
            bgB = null;
        }
        if (rayB != null) {
            rayB.recycle();
            rayB = null;
        }
        if (frB != null) {
            frB.recycle();
            frB = null;
        }
    }

    void drawBg(Canvas c, int w, int h) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF3E2812, 0xFF251709, 0xFF0C0804, 0xFF080502}, new float[]{0f, 0.46f, 0.84f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        float r1 = Math.max(w * 0.62f, h * 0.42f);
        c.save();
        c.translate(w / 2f, h * 0.40f);
        c.scale(1.5f, 0.95f);
        p.setShader(new RadialGradient(0, 0, r1, new int[]{0x40FFDC9E, 0x1CFFD090, 0x00FFC880},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, r1, p);
        p.setShader(null);
        c.restore();

        c.save();
        c.translate(w / 2f, h * 0.46f);
        c.scale(1.15f, 0.82f);
        p.setShader(new RadialGradient(0, 0, w * 0.34f, 0x34FFF0CC, 0x00FFF0CC, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, w * 0.34f, p);
        p.setShader(null);
        c.restore();
    }

    void drawRays(Canvas c) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.BUTT);
        float cx = 360f;
        float cy = 620f;
        int n = 26;
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians(-174 + (168.0 / (n - 1)) * i);
            float x0 = cx + (float) Math.cos(a) * 130f;
            float y0 = cy + (float) Math.sin(a) * 130f;
            float x1 = cx + (float) Math.cos(a) * 820f;
            float y1 = cy + (float) Math.sin(a) * 820f;
            p.setStrokeWidth(3f + (i % 4) * 2.4f);
            p.setColor(0x28FFCC88);
            c.drawLine(x0, y0, x1, y1, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    void drawFront(Canvas c) {
        p.setStyle(Paint.Style.FILL);

        path.reset();
        path.moveTo(100f, 190f);
        path.lineTo(360f, 58f);
        path.lineTo(620f, 190f);
        path.close();
        p.setColor(0xFF0B0704);
        c.drawPath(path, p);

        p.setColor(0xFF070502);
        rf.set(88f, 182f, 632f, 214f);
        c.drawRect(rf, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.4f);
        p.setColor(0x44FFD89E);
        c.drawLine(100f, 190f, 360f, 58f, p);
        c.drawLine(360f, 58f, 620f, 190f, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(0xFF0A0703);
        rf.set(116f, 214f, 292f, 646f);
        c.drawRect(rf, p);
        rf.set(428f, 214f, 604f, 646f);
        c.drawRect(rf, p);

        p.setColor(0xFF160E05);
        rf.set(292f, 214f, 428f, 640f);
        c.drawRect(rf, p);

        p.setShader(new LinearGradient(0, 214f, 0, 642f,
                new int[]{0xE8FFF6DC, 0xFAFFFAEA, 0xC6FFE3AE, 0x66FFD28E},
                new float[]{0f, 0.40f, 0.78f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(294f, 214f, 426f, 642f, p);
        p.setShader(null);

        p.setShader(new RadialGradient(360f, 400f, 250f, 0x8CFFFCEF, 0x00FFFCEF, Shader.TileMode.CLAMP));
        c.drawCircle(360f, 400f, 250f, p);
        p.setShader(null);

        p.setColor(0x30FFEEC4);
        rf.set(215f, 600f, 505f, 648f);
        c.drawOval(rf, p);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4f);
        p.setColor(0x66C08E4A);
        rf.set(294f, 220f, 426f, 640f);
        c.drawRect(rf, p);
        p.setStyle(Paint.Style.FILL);

        sil(c, 238f, 392f, 26f, 78f);
        sil(c, 482f, 392f, 26f, 78f);
        sil(c, 360f, 428f, 20f, 56f);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(16f);
        p.setColor(0xFF080502);
        c.drawLine(272f, 470f, 332f, 446f, p);
        c.drawLine(448f, 470f, 388f, 446f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    void sil(Canvas c, float cx, float hy, float hr, float bw) {
        p.setColor(0xFF080502);
        c.drawCircle(cx, hy, hr, p);
        float top = hy + hr * 0.66f;
        rf.set(cx - bw / 2f, top, cx + bw / 2f, 648f);
        c.drawRoundRect(rf, bw * 0.14f, bw * 0.14f, p);
        rf.set(cx - bw / 2f, top + bw * 0.14f, cx + bw / 2f, 648f);
        c.drawRect(rf, p);
    }

    protected void onDraw(Canvas cv) {
        if (bgB == null) {
            build(getWidth(), getHeight());
            if (bgB == null) {
                return;
            }
        }
        cv.drawBitmap(bgB, 0, 0, null);
        float fy = (float) Math.sin(phase * 6.2832f) * getHeight() * 0.004f;
        cv.save();
        cv.translate(0, fy);
        p.setAlpha((int) (190 + 65 * Math.sin(phase * 6.2832f)));
        cv.drawBitmap(rayB, 0, 0, p);
        p.setAlpha(255);
        cv.drawBitmap(frB, 0, 0, null);
        cv.restore();

        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < dx.length; i++) {
            float k = (float) Math.abs(Math.sin((phase + dd[i]) * 6.2832f));
            p.setColor(0xFFFFE9C0);
            p.setAlpha((int) (26 + 62 * k));
            cv.drawCircle(dx[i], dy[i], dr[i], p);
        }
        p.setAlpha(255);
    }
}
