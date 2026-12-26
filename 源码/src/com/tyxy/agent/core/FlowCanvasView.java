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
        void onEdgeTap(FlowGraph.Edge e);
    }

    private FlowGraph g;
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
    private final Paint hintPaint;

    private final float nodeW;
    private final float nodeH;
    private final float pad;
    private FlowGraph.Node dragNode;
    private FlowGraph.Edge selEdge;
    private float downX;
    private float downY;
    private boolean moved;
    private float scale = 1f;
    private float ox = 0f;
    private float oy = 0f;
    private int viewW = 0;
    private int viewH = 0;
    private float lastX = 0f;
    private float lastY = 0f;
    private float lastDist = 0f;
    private int pointers = 0;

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
        edgePaint.setStyle(Paint.Style.STROKE);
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
        hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        hintPaint.setColor(0xFF8FA6B2);
        hintPaint.setTextSize(13 * density);

        if (graph.allZeroPos()) {
            graph.layoutColumns();
        }
        setClickable(true);
    }

    public FlowGraph graph() {
        return g;
    }

    public void reload(FlowGraph graph) {
        this.g = graph;
        selEdge = null;
        if (g.allZeroPos()) {
            g.layoutColumns();
        }
        fit();
        invalidate();
    }

    public void refit() {
        fit();
        invalidate();
    }

    public void resetLayout() {
        g.layoutColumns();
        fit();
        invalidate();
    }

    private float contentW() {
        float m = pad;
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            m = Math.max(m, (float) (n.x * density) + nodeW + pad);
        }
        return m;
    }

    private float contentH() {
        float m = pad;
        for (int i = 0; i < g.nodes.size(); i++) {
            FlowGraph.Node n = g.nodes.get(i);
            m = Math.max(m, (float) (n.y * density) + nodeH + pad);
        }
        return m;
    }

    private void fit() {
        if (viewW <= 0 || viewH <= 0 || g.nodes.isEmpty()) {
            scale = 1f;
            ox = 0f;
            oy = 0f;
            return;
        }
        float cw = contentW();
        float ch = contentH();
        float s = Math.min(viewW / cw, viewH / ch);
        s = Math.max(0.35f, Math.min(s, 1.15f));
        scale = s;
        ox = (viewW - cw * scale) / 2f;
        oy = (viewH - ch * scale) / 2f;
    }

    @Override
    protected void onMeasure(int wms, int hms) {
        int w = MeasureSpec.getSize(wms);
        int h = MeasureSpec.getSize(hms);
        if (w <= 0) w = getResources().getDisplayMetrics().widthPixels;
        if (h <= 0) h = getResources().getDisplayMetrics().heightPixels;
        viewW = w;
        viewH = h;
        setMeasuredDimension(w, h);
        fit();
    }

    private RectF rectOf(FlowGraph.Node n) {
        float l = ox + (float) (n.x * density) * scale;
        float t = oy + (float) (n.y * density) * scale;
        return new RectF(l, t, l + nodeW * scale, t + nodeH * scale);
    }

    private float toLogicX(float sx) {
        return (sx - ox) / scale / density;
    }

    private float toLogicY(float sy) {
        return (sy - oy) / scale / density;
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
        if (g.nodes.isEmpty()) {
            String h1 = "这张图还没有节点";
            String h2 = "点空白处加节点，或用顶栏「＋节点」「＋连线」";
            float w1 = hintPaint.measureText(h1);
            float w2 = hintPaint.measureText(h2);
            canvas.drawText(h1, (viewW - w1) / 2f, viewH / 2f - 12 * density, hintPaint);
            canvas.drawText(h2, (viewW - w2) / 2f, viewH / 2f + 14 * density, hintPaint);
            return;
        }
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
            boolean sel = g.edges.get(i) == selEdge;
            edgePaint.setColor(sel ? 0xFFE2C04A : 0xFF3DDC97);
            edgePaint.setStrokeWidth((sel ? 2.8f : 1.6f) * density);
            edgePaint.setPathEffect(null);
            canvas.drawPath(p, edgePaint);
            if ("bi".equals(g.edges.get(i).dir)) {
                drawArrow(canvas, bx, by, ax, ay);
            }
            drawArrow(canvas, ax, ay, bx, by);
            if (g.edges.get(i).label != null && g.edges.get(i).label.length() > 0) {
                float mx = (ax + bx) / 2;
                float my = (ay + by) / 2 - 10 * density * scale;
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
            canvas.drawRoundRect(r, 14 * scale, 14 * scale, nodeFill);
            canvas.drawRoundRect(r, 14 * scale, 14 * scale, nodeStroke);
            String title = n.title.length() > 0 ? n.title : n.id;
            float tx = r.left + 10 * density * scale;
            canvas.drawText(fit(title, titlePaint, r.width() - 20 * density), tx, r.top + 24 * density * scale, titlePaint);
            String sub = n.kind + " · " + n.stateText();
            canvas.drawText(fit(sub, subPaint, r.width() - 20 * density), tx, r.top + 46 * density * scale, subPaint);
            if (n.body.length() > 0) {
                canvas.drawText(fit(n.body, subPaint, r.width() - 20 * density), tx, r.top + 64 * density * scale, subPaint);
            }
        }
    }

    private void drawArrow(Canvas c, float fromX, float fromY, float toX, float toY) {
        double ang = Math.atan2(toY - fromY, toX - fromX);
        float sz = 9 * density * scale;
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
        pointers = e.getPointerCount();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                moved = false;
                lastX = e.getX();
                lastY = e.getY();
                dragNode = hit(e.getX(), e.getY());
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                lastDist = dist(e);
                dragNode = null;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pointers >= 2) {
                    float d = dist(e);
                    if (lastDist > 0) {
                        float ns = Math.max(0.35f, Math.min(1.6f, scale * (d / lastDist)));
                        float midX = (e.getX(0) + e.getX(1)) / 2f;
                        float midY = (e.getY(0) + e.getY(1)) / 2f;
                        ox = midX - (midX - ox) * (ns / scale);
                        oy = midY - (midY - oy) * (ns / scale);
                        scale = ns;
                    }
                    lastDist = d;
                    moved = true;
                    invalidate();
                    return true;
                }
                float x = e.getX();
                float y = e.getY();
                if (dragNode != null) {
                    if (Math.abs(x - downX) > 8 * density || Math.abs(y - downY) > 8 * density) {
                        moved = true;
                    }
                    if (moved) {
                        dragNode.x = Math.max(0, toLogicX(x) - nodeW / 2 / density);
                        dragNode.y = Math.max(0, toLogicY(y) - nodeH / 2 / density);
                        invalidate();
                    }
                } else {
                    ox += x - lastX;
                    oy += y - lastY;
                    if (Math.abs(x - downX) > 6 * density || Math.abs(y - downY) > 6 * density) {
                        moved = true;
                    }
                    invalidate();
                }
                lastX = x;
                lastY = y;
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                lastDist = 0f;
                return true;
            case MotionEvent.ACTION_UP:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                if (dragNode != null) {
                    if (moved) {
                        if (li != null) li.onMoved();
                    } else if (li != null) {
                        li.onTap(dragNode);
                    }
                } else {
                    FlowGraph.Edge edge = hitEdge(e.getX(), e.getY());
                    if (edge != null) {
                        selEdge = edge;
                        if (li != null) li.onEdgeTap(edge);
                        invalidate();
                    } else if (!moved && li != null) {
                        li.onBlank(toLogicX(downX), toLogicY(downY));
                    }
                }
                dragNode = null;
                pointers = 0;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragNode = null;
                pointers = 0;
                return false;
            default:
                return false;
        }
    }

    private float dist(MotionEvent e) {
        if (e.getPointerCount() < 2) return 0f;
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private FlowGraph.Node hit(float x, float y) {
        for (int i = g.nodes.size() - 1; i >= 0; i--) {
            FlowGraph.Node n = g.nodes.get(i);
            RectF r = rectOf(n);
            if (r.contains(x, y)) return n;
        }
        return null;
    }

    private FlowGraph.Edge hitEdge(float x, float y) {
        for (int i = g.edges.size() - 1; i >= 0; i--) {
            FlowGraph.Node a = g.node(g.edges.get(i).from);
            FlowGraph.Node b = g.node(g.edges.get(i).to);
            if (a == null || b == null) continue;
            RectF ra = rectOf(a);
            RectF rb = rectOf(b);
            float d = distToSeg(x, y, ra.centerX(), ra.centerY(), rb.centerX(), rb.centerY());
            if (d <= 12 * density * scale) {
                return g.edges.get(i);
            }
        }
        return null;
    }

    private static float distToSeg(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax;
        float dy = by - ay;
        float len2 = dx * dx + dy * dy;
        if (len2 <= 0f) {
            return (float) Math.sqrt((px - ax) * (px - ax) + (py - ay) * (py - ay));
        }
        float t = ((px - ax) * dx + (py - ay) * dy) / len2;
        t = Math.max(0f, Math.min(1f, t));
        float cx = ax + t * dx;
        float cy = ay + t * dy;
        return (float) Math.sqrt((px - cx) * (px - cx) + (py - cy) * (py - cy));
    }
}
