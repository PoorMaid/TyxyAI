package com.tyxy.agent.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

public final class FlowCanvasView extends View {

    public interface Listener {
        void onTap(FlowGraph.Node n);
        void onBlank(float lx, float ly);
        void onMoved();
    }

    private final FlowGraph g;
    private final Listener li;
    private final float density;
    private final Paint nodeFill;
    private final Paint nodeStroke;
    private final Paint titlePaint;
    private final Paint subPaint;
    private final Paint edgePaint;
    private final Paint arrowPaint;
    private final Paint labelPaint;
    private final Paint labelBg;

    private final float nodeW;
    private final float nodeH;
    private final float pad;
    private FlowGraph.Node dragNode;
    private float downX;
    private float downY;
    private boolean moved;
    private int canvasW = 0;
    private int canvasH = 0;

    public FlowCanvasView(Context c, FlowGraph graph, Listener l) {
        super(c);
        this.g = graph;
        this.li = l;
        this.density = c.getResources().getDisplayMetrics().density;
        this.nodeW = 150 * density;
        this.nodeH = 78 * density;
        this.pad = 28 * density;

        nodeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        nodeFill.setStyle(Paint.Style.FILL);
        nodeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        nodeStroke.setStyle(Paint.Style.STROKE);
        nodeStroke.setStrokeWidth(density);
        titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(0xFFE6F0F3);
        titlePaint.setTextSize(13 * density);
        subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(0xFF8FA6B2);
        subPaint.setTextSize(10 * density);
        edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        edgePaint.setColor(0xFF3DDC97);
        edgePaint.setStrokeWidth(1.6f * density);
        arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arrowPaint.setColor(0xFF3DDC97);
        arrowPaint.setStyle(Paint.Style.FILL);
        labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(0xFFE6F0F3);
        labelPaint.setTextSize(10 * density);
        labelBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelBg.setColor(0xFF111E26);

        layoutFallback();
        measureCanvas();
        setClickable(true);
        setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                if (li != null) {
                    li.onBlank(downX / density, downY / density);
                }
            }
        });
    }

    private void layoutFallback() {
        boolean hasPos = false;
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            if (n.x != 0 || n.y != 0) {
                hasPos = true;
                break;
            }
        }
        if (hasPos) {
            return;
        }
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            int col = i % 3;
            int row = i / 3;
            n.x = col * 190;
            n.y = row * 130;
        }
    }

    private void measureCanvas() {
        float maxX = pad;
        float maxY = pad;
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            maxX = Math.max(maxX, (float) (n.x * density) + nodeW + pad);
            maxY = Math.max(maxY, (float) (n.y * density) + nodeH + pad);
        }
        int w = (int) Math.max(maxX, getResources().getDisplayMetrics().widthPixels);
        int h = (int) Math.max(maxY, getResources().getDisplayMetrics().heightPixels);
        canvasW = w;
        canvasH = h;
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onMeasure(int wms, int hms) {
        measureCanvas();
    }

    private RectF rectOf(FlowGraph.Node n) {
        float l = (float) (n.x * density);
        float t = (float) (n.y * density);
        return new RectF(l, t, l + nodeW, t + nodeH);
    }

    private int stateColor(FlowGraph.Node n) {
        String s = n.state == null ? "" : n.state;
        if ("working".equals(s)) return 0xFF4A90E2;
        if ("done".equals(s)) return 0xFF3DDC97;
        if ("paused".equals(s)) return 0xFFE2C04A;
        if ("fail".equals(s)) return 0xFFE2604A;
        if ("idle".equals(s) || s.length() == 0) return 0xFF8FA6B2;
        return 0xFFB07BE2;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(0xFF0B141A);
        for (int i = 0; i < g.edges.size(); i++) {
            FlowGraph.Node a = g.node(g.edges.get(i).from);
            FlowGraph.Node b = g.node(g.edges.get(i).to);
            if (a == null || b == null) continue;
            RectF ra = rectOf(a);
            RectF rb = rectOf(b);
            float ax = ra.centerX();
            float ay = ra.centerY();
            float bx = rb.centerX();
            float by = rb.centerY();
            Path p = new Path();
            p.moveTo(ax, ay);
            p.lineTo(bx, by);
            edgePaint.setPathEffect(null);
            canvas.drawPath(p, edgePaint);
            if ("bi".equals(g.edges.get(i).dir)) {
                drawArrow(canvas, bx, by, ax, ay);
            }
            drawArrow(canvas, ax, ay, bx, by);
            if (g.edges.get(i).label != null && g.edges.get(i).label.length() > 0) {
                float mx = (ax + bx) / 2;
                float my = (ay + by) / 2 - 10 * density;
                String lb = g.edges.get(i).label;
                float tw = labelPaint.measureText(lb);
                RectF lr = new RectF(mx - tw / 2 - 6 * density, my - 12 * density,
                        mx + tw / 2 + 6 * density, my + 4 * density);
                canvas.drawRoundRect(lr, 6 * density, 6 * density, labelBg);
                canvas.drawText(lb, mx - tw / 2, my - 2 * density, labelPaint);
            }
        }
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            RectF r = rectOf(n);
            int col = stateColor(n);
            nodeFill.setColor(adjust(col, 26));
            nodeStroke.setColor(col);
            canvas.drawRoundRect(r, 14 * density, 14 * density, nodeFill);
            canvas.drawRoundRect(r, 14 * density, 14 * density, nodeStroke);
            String title = n.title.length() > 0 ? n.title : n.id;
            float tx = r.left + 10 * density;
            canvas.drawText(fit(title, titlePaint, nodeW - 20 * density), tx, r.top + 24 * density, titlePaint);
            String sub = n.kind + " · " + n.stateText();
            canvas.drawText(fit(sub, subPaint, nodeW - 20 * density), tx, r.top + 46 * density, subPaint);
            if (n.body.length() > 0) {
                canvas.drawText(fit(n.body, subPaint, nodeW - 20 * density), tx, r.top + 64 * density, subPaint);
            }
        }
    }

    private void drawArrow(Canvas c, float fromX, float fromY, float toX, float toY) {
        double ang = Math.atan2(toY - fromY, toX - fromX);
        float sz = 9 * density;
        float x1 = fromX - (float) Math.cos(ang - 0.45) * sz;
        float y1 = fromY - (float) Math.sin(ang - 0.45) * sz;
        float x2 = fromX - (float) Math.cos(ang + 0.45) * sz;
        float y2 = fromY - (float) Math.sin(ang + 0.45) * sz;
        Path p = new Path();
        p.moveTo(fromX, fromY);
        p.lineTo(x1, y1);
        p.lineTo(x2, y2);
        p.close();
        c.drawPath(p, arrowPaint);
    }

    private static int adjust(int color, int alpha) {
        int r = Color.red(color);
        int gr = Color.green(color);
        int b = Color.blue(color);
        return Color.argb(alpha, r, gr, b);
    }

    private String fit(String s, Paint p, float maxW) {
        if (s == null) return "";
        if (p.measureText(s) <= maxW) return s;
        String out = s;
        while (out.length() > 1 && p.measureText(out + "…") > maxW) {
            out = out.substring(0, out.length() - 1);
        }
        return out + "…";
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        float y = e.getY();
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                moved = false;
                dragNode = hit(x, y);
                if (dragNode == null) {
                    return false;
                }
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragNode != null) {
                    if (Math.abs(x - downX) > 8 * density || Math.abs(y - downY) > 8 * density) {
                        moved = true;
                    }
                    if (moved) {
                        dragNode.x = Math.max(0, x - nodeW / 2) / density;
                        dragNode.y = Math.max(0, y - nodeH / 2) / density;
                        measureCanvas();
                        invalidate();
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragNode != null) {
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(false);
                    }
                    if (moved) {
                        if (li != null) li.onMoved();
                    } else if (li != null) {
                        li.onTap(dragNode);
                    }
                    dragNode = null;
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private FlowGraph.Node hit(float x, float y) {
        for (int i = g.nodes.size() - 1; i >= 0; i--) {
            FlowGraph.Node n = g.nodes.get(i);
            RectF r = rectOf(n);
            if (r.contains(x, y)) return n;
        }
        return null;
    }
}
