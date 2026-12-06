package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

public class Workshop3DView extends View {

    public interface OnBrushStrokeListener {
        void onStrokeFinished();
    }

    private ProjectModel model;
    private boolean brushMode = false;
    private OnBrushStrokeListener strokeListener;

    private float rotX = -24f;
    private float rotY = 30f;
    private float zoom = 1.0f;

    private float lastTouchX;
    private float lastTouchY;
    private ProjectModel.CustomStroke activeStroke;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceSidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceTopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillSidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Workshop3DView(Context context) {
        super(context);
        init();
    }

    public Workshop3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgPaint.setColor(Color.parseColor("#11161D"));
        gridPaint.setColor(Color.parseColor("#1E2836"));
        gridPaint.setStrokeWidth(1.5f);

        faceFrontPaint.setColor(Color.parseColor("#4B6584"));
        faceFrontPaint.setStyle(Paint.Style.FILL);

        faceSidePaint.setColor(Color.parseColor("#2C3E50"));
        faceSidePaint.setStyle(Paint.Style.FILL);

        faceTopPaint.setColor(Color.parseColor("#778CA3"));
        faceTopPaint.setStyle(Paint.Style.FILL);

        infillFrontPaint.setColor(Color.parseColor("#D97706"));
        infillFrontPaint.setStyle(Paint.Style.FILL);

        infillSidePaint.setColor(Color.parseColor("#92400E"));
        infillSidePaint.setStyle(Paint.Style.FILL);

        edgePaint.setColor(Color.parseColor("#E2E8F0"));
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(2.0f);

        brushPaint.setColor(Color.parseColor("#22C55E"));
        brushPaint.setStyle(Paint.Style.STROKE);
        brushPaint.setStrokeWidth(5f);
        brushPaint.setStrokeCap(Paint.Cap.ROUND);

        dimPaint.setColor(Color.parseColor("#38BDF8"));
        dimPaint.setTextSize(28f);
        dimPaint.setFakeBoldText(true);
    }

    public void setModel(ProjectModel model) {
        this.model = model;
        invalidate();
    }

    public void setBrushMode(boolean enabled, OnBrushStrokeListener listener) {
        this.brushMode = enabled;
        this.strokeListener = listener;
        if (enabled) {
            rotX = 0f;
            rotY = 0f;
        }
        invalidate();
    }

    public boolean isBrushMode() {
        return brushMode;
    }

    public void setPresetView(float rx, float ry) {
        this.brushMode = false;
        this.rotX = rx;
        this.rotY = ry;
        invalidate();
    }

    private float currentScale(int w, int h) {
        double maxDim = (model != null) ? Math.max(model.widthCm, model.heightCm) : 100.0;
        if (maxDim <= 0) maxDim = 100.0;
        return (float) ((Math.min(w, h) * 0.62) / maxDim) * zoom;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        getParent().requestDisallowInterceptTouchEvent(true);
        if (model == null) return false;

        if (brushMode) {
            float sc = currentScale(getWidth(), getHeight());
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f + 10f;
            double xCm = (event.getX() - cx) / sc;
            double yCm = (event.getY() - cy) / sc;

            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                activeStroke = new ProjectModel.CustomStroke();
                activeStroke.pointsCm.add(new double[]{xCm, yCm});
                model.customStrokes.add(activeStroke);
                invalidate();
                return true;
            } else if (act == MotionEvent.ACTION_MOVE && activeStroke != null) {
                double[] prev = activeStroke.pointsCm.get(activeStroke.pointsCm.size() - 1);
                if (Math.hypot(xCm - prev[0], yCm - prev[1]) >= 2.0) {
                    activeStroke.pointsCm.add(new double[]{xCm, yCm});
                    invalidate();
                }
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                activeStroke = null;
                if (strokeListener != null) strokeListener.onStrokeFinished();
                invalidate();
                return true;
            }
            return true;
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - lastTouchX;
                float dy = event.getY() - lastTouchY;
                rotY += dx * 0.45f;
                rotX -= dy * 0.45f;
                rotX = Math.max(-85f, Math.min(85f, rotX));
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                invalidate();
                return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        canvas.drawRect(0, 0, w, h, bgPaint);

        for (int x = 0; x < w; x += 48) canvas.drawLine(x, 0, x, h, gridPaint);
        for (int y = 0; y < h; y += 48) canvas.drawLine(0, y, w, y, gridPaint);

        if (model == null) return;

        float scale = currentScale(w, h);
        float cx = w / 2f;
        float cy = h / 2f + 10f;

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            draw3DBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2,
                    model.infillFaceCm, model.infillDepthCm,
                    cx, cy, scale, infillFrontPaint, infillSidePaint, infillSidePaint);
        }

        if (model.infillType == ProjectModel.InfillType.PIZZA_RADIAL && model.showCenterHubCircle && model.centerHubDiameterCm > 0.5) {
            drawCenterHub(canvas, model.centerHubDiameterCm / 2.0, model.infillDepthCm, cx, cy, scale);
        }

        for (ProjectModel.CutPiece seg : model.outerSegments) {
            draw3DBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2,
                    model.frameFaceCm, model.frameDepthCm,
                    cx, cy, scale, faceFrontPaint, faceSidePaint, faceTopPaint);
        }

        if (brushMode) {
            for (ProjectModel.CustomStroke stroke : model.customStrokes) {
                if (stroke.pointsCm.size() < 2) continue;
                Path p = new Path();
                for (int i = 0; i < stroke.pointsCm.size(); i++) {
                    float[] pt = project(stroke.pointsCm.get(i)[0], stroke.pointsCm.get(i)[1], 0, cx, cy, scale);
                    if (i == 0) p.moveTo(pt[0], pt[1]);
                    else p.lineTo(pt[0], pt[1]);
                }
                canvas.drawPath(p, brushPaint);
            }
        }

        String modeLabel = brushMode ? "PINCEL ACTIVO" : String.format(Locale.US, "3D (X:%.0f° Y:%.0f°)", rotX, rotY % 360);
        String faceA = LocalizationHelper.formatShortLength(model.frameFaceCm, model.unitSystem);
        String faceB = LocalizationHelper.formatShortLength(model.frameDepthCm, model.unitSystem);
        canvas.drawText(String.format(Locale.US, "%s | %s x %s", modeLabel, faceA, faceB), 20f, 36f, dimPaint);

        if (model.clearSpacingCm > 0) {
            canvas.drawText("Luz libre: " + LocalizationHelper.formatShortLength(model.clearSpacingCm, model.unitSystem), 20f, h - 20f, dimPaint);
        }
    }

    private void drawCenterHub(Canvas canvas, double r, double depth, float cx, float cy, float scale) {
        int steps = 20;
        Path front = new Path();
        Path back = new Path();
        double hz = depth / 2.0;
        for (int i = 0; i <= steps; i++) {
            double a = (2.0 * Math.PI * i) / steps;
            float[] pf = project(r * Math.cos(a), r * Math.sin(a), hz, cx, cy, scale);
            float[] pb = project(r * Math.cos(a), r * Math.sin(a), -hz, cx, cy, scale);
            if (i == 0) {
                front.moveTo(pf[0], pf[1]);
                back.moveTo(pb[0], pb[1]);
            } else {
                front.lineTo(pf[0], pf[1]);
                back.lineTo(pb[0], pb[1]);
            }
        }
        canvas.drawPath(back, faceSidePaint);
        canvas.drawPath(front, faceTopPaint);
        canvas.drawPath(front, edgePaint);
    }

    private void draw3DBar(Canvas canvas, double x1, double y1, double x2, double y2,
                           double faceWidth, double depthZ, float cx, float cy, float scale,
                           Paint frontP, Paint sideP, Paint topP) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.01) return;

        double ux = dx / len;
        double uy = dy / len;
        double ext = faceWidth * 0.45;
        double ax = x1 - ux * ext;
        double ay = y1 - uy * ext;
        double bx = x2 + ux * ext;
        double by = y2 + uy * ext;

        double nx = -uy * (faceWidth / 2.0);
        double ny = ux * (faceWidth / 2.0);
        double hz = depthZ / 2.0;

        float[] p0f = project(ax + nx, ay + ny, hz, cx, cy, scale);
        float[] p1f = project(bx + nx, by + ny, hz, cx, cy, scale);
        float[] p2f = project(bx - nx, by - ny, hz, cx, cy, scale);
        float[] p3f = project(ax - nx, ay - ny, hz, cx, cy, scale);

        float[] p0b = project(ax + nx, ay + ny, -hz, cx, cy, scale);
        float[] p1b = project(bx + nx, by + ny, -hz, cx, cy, scale);
        float[] p2b = project(bx - nx, by - ny, -hz, cx, cy, scale);
        float[] p3b = project(ax - nx, ay - ny, -hz, cx, cy, scale);

        drawQuad(canvas, p0f, p1f, p1b, p0b, sideP);
        drawQuad(canvas, p3f, p2f, p2b, p3b, topP);
        drawQuad(canvas, p0f, p1f, p2f, p3f, frontP);
    }

    private void drawQuad(Canvas canvas, float[] a, float[] b, float[] c, float[] d, Paint fill) {
        Path path = new Path();
        path.moveTo(a[0], a[1]);
        path.lineTo(b[0], b[1]);
        path.lineTo(c[0], c[1]);
        path.lineTo(d[0], d[1]);
        path.close();
        canvas.drawPath(path, fill);
        canvas.drawPath(path, edgePaint);
    }

    private float[] project(double x, double y, double z, float cx, float cy, float scale) {
        double radX = Math.toRadians(rotX);
        double radY = Math.toRadians(rotY);

        double x1 = x * Math.cos(radY) + z * Math.sin(radY);
        double z1 = -x * Math.sin(radY) + z * Math.cos(radY);

        double y2 = y * Math.cos(radX) - z1 * Math.sin(radX);
        double z2 = y * Math.sin(radX) + z1 * Math.cos(radX);

        double fov = 900.0;
        double factor = fov / (fov + z2);
        float sx = (float) (cx + x1 * scale * factor);
        float sy = (float) (cy + y2 * scale * factor);
        return new float[]{sx, sy};
    }
}
