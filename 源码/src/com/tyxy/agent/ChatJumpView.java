package com.tyxy.agent;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.Toast;

public class ChatJumpView extends View {

    public interface Host {
        int jumpTotal();
        int jumpFrom();
        int jumpSpan();
        void jumpMove(int from);
        void jumpCommit(int from);
        int jumpAccent();
    }

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rc = new RectF();
    Host host;
    float dragY = -1f;
    int dragBase;
    long lastTip;
    Toast tipToast;
    float dens = 1f;
    float sub = 0f;
    int accent = 0xFF33D6A0;

    public ChatJumpView(Context c) {
        super(c);
        dens = getResources().getDisplayMetrics().density;
        if (dens <= 0f) {
            dens = 1f;
        }
        p.setStyle(Paint.Style.FILL);
        setClickable(true);
    }

    public void setSub(float v) {
        if (v != v) {
            v = 0f;
        }
        if (v < 0f) {
            v = 0f;
        }
        if (v > 1f) {
            v = 1f;
        }
        if (Math.abs(sub - v) < 0.003f) {
            return;
        }
        sub = v;
        invalidate();
    }

    public void bind(Host h, int color) {
        host = h;
        accent = color;
    }

    float dpx(float v) {
        return v * dens;
    }

    int total() {
        return host == null ? 0 : host.jumpTotal();
    }

    int span() {
        int s = host == null ? 0 : host.jumpSpan();
        return s <= 0 ? 1 : s;
    }

    int from() {
        return host == null ? 0 : host.jumpFrom();
    }

    int maxFrom() {
        int m = total() - span();
        return m < 0 ? 0 : m;
    }

    float rTop() {
        return dpx(8);
    }

    float rBot() {
        float b = getHeight() - dpx(8);
        float lo = rTop() + dpx(12);
        return b < lo ? lo : b;
    }

    float thumbH() {
        float sp = rBot() - rTop();
        int n = total();
        float len = n <= 0 ? 1f : (float) span() / (float) n;
        if (len > 1f) {
            len = 1f;
        }
        if (len < 0.1f) {
            len = 0.1f;
        }
        float h = sp * len;
        return h < dpx(36) ? dpx(36) : h;
    }

    float frag() {
        int mf = maxFrom();
        if (mf <= 0) {
            return 1f;
        }
        float pos = (float) from() + sub * (float) span();
        if (pos < 0f) {
            pos = 0f;
        }
        if (pos > mf) {
            pos = mf;
        }
        float r = pos / (float) mf;
        if (r < 0f) {
            r = 0f;
        }
        if (r > 1f) {
            r = 1f;
        }
        return r;
    }

    float thumbY() {
        float a = rTop();
        float b = rBot() - thumbH();
        if (b < a) {
            b = a;
        }
        return a + (b - a) * frag();
    }

    protected void onDraw(Canvas cv) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || host == null) {
            return;
        }
        float cx = w * 0.5f;
        float rw = dpx(3.5f);
        rc.set(cx - rw, rTop(), cx + rw, rBot());
        p.setColor(0x2EFFFFFF);
        cv.drawRoundRect(rc, rw, rw, p);
        float th = thumbH();
        float ty = thumbY();
        if (ty < rTop()) {
            ty = rTop();
        }
        float hiY = rBot() - th;
        if (hiY < rTop()) {
            hiY = rTop();
        }
        if (ty > hiY) {
            ty = hiY;
        }
        rc.set(cx - rw, ty, cx + rw, ty + th);
        p.setColor(total() > span() ? accent : 0x5533D6A0);
        cv.drawRoundRect(rc, rw, rw, p);
    }

    public boolean onTouchEvent(MotionEvent ev) {
        if (host == null) {
            return false;
        }
        int a = ev.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            if (total() <= span()) {
                return false;
            }
            ViewParent pa = getParent();
            if (pa != null) {
                pa.requestDisallowInterceptTouchEvent(true);
            }
            dragY = ev.getY();
            dragBase = from();
            sub = 0f;
            invalidate();
            return true;
        }
        if (a == MotionEvent.ACTION_MOVE) {
            if (dragY < 0f) {
                return false;
            }
            dragBy(ev.getY());
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (dragY >= 0f) {
                dragBy(ev.getY());
                host.jumpCommit(from());
            }
            dragY = -1f;
            ViewParent pa = getParent();
            if (pa != null) {
                pa.requestDisallowInterceptTouchEvent(false);
            }
            invalidate();
            return true;
        }
        return super.onTouchEvent(ev);
    }

    void dragBy(float y) {
        int mf = maxFrom();
        if (mf <= 0) {
            return;
        }
        float sp = rBot() - rTop() - thumbH();
        if (sp <= 0f) {
            return;
        }
        float dy = y - dragY;
        float f = dy / sp * (float) mf;
        int at = Math.round(dragBase + f);
        if (at < 0) {
            at = 0;
        }
        if (at > mf) {
            at = mf;
        }
        host.jumpMove(at);
        invalidate();
        long now = System.currentTimeMillis();
        if (now - lastTip < 160) {
            return;
        }
        lastTip = now;
        String s = String.valueOf(at + span()) + " / " + total();
        if (at <= 0) {
            s = s + " · 最早";
        } else if (at >= mf) {
            s = s + " · 最新";
        }
        tip(s);
    }

    void pick(float y, boolean commit) {
        int n = total();
        if (n <= 0) {
            return;
        }
        float a = rTop();
        float b = rBot() - thumbH();
        float r = b <= a ? 1f : (y - thumbH() * 0.5f - a) / (b - a);
        if (r < 0f) {
            r = 0f;
        }
        if (r > 1f) {
            r = 1f;
        }
        int mf = maxFrom();
        int at = Math.round(r * mf);
        if (at < 0) {
            at = 0;
        }
        if (at > mf) {
            at = mf;
        }
        if (commit) {
            host.jumpCommit(at);
            return;
        }
        host.jumpMove(at);
        long now = System.currentTimeMillis();
        if (now - lastTip > 200) {
            lastTip = now;
            String s = String.valueOf(at + span()) + " / " + n;
            if (at <= 0) {
                s = s + " · 最早";
            } else if (at >= mf) {
                s = s + " · 最新";
            }
            tip(s);
        }
    }

    void tip(String s) {
        try {
            if (tipToast != null) {
                tipToast.cancel();
            }
            tipToast = Toast.makeText(getContext(), s, Toast.LENGTH_SHORT);
            tipToast.show();
        } catch (Throwable t) {
        }
    }
}
