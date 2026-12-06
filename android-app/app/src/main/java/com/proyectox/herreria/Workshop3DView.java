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

    private ProjectModel model;
    private float rotX = -22f;
    private float rotY = 28f;
    private float lastTouchX;
    private float lastTouchY;

    private boolean brushMode = false;
    private Runnable onStrokeFinished;
    private ProjectModel.CustomStroke currentStroke;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint outerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float lastScale = 1f;
    private float lastCx = 0f;
    private float lastCy = 0f;

    public Workshop3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        bgPaint.setColor(Color.parseColor("#0B1120"));
        gridPaint.setColor(Color.parseColor("#1E293B"));
        gridPaint.setStrokeWidth(1.2f);

        outerPaint.setColor(Color.parseColor("#94A3B8"));
        outerPaint.setStyle(Paint.Style.STROKE);
        outerPaint.setStrokeCap(Paint.Cap.ROUND);
        outerPaint.setStrokeJoin(Paint.Join.ROUND);

        outerStrokePaint.setColor(Color.parseColor("#E2E8F0"));
        outerStrokePaint.setStyle(Paint.Style.STROKE);
        outerStrokePaint.setStrokeWidth(2f);

        innerPaint.setColor(Color.parseColor("#F59E0B"));
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeCap(Paint.Cap.ROUND);

        brushPaint.setColor(Color.parseColor("#22C55E"));
        brushPaint.setStyle(Paint.Style.STROKE);
        brushPaint.setStrokeWidth(6f);
        brushPaint.setStrokeCap(Paint.Cap.ROUND);
        brushPaint.setStrokeJoin(Paint.Join.ROUND);

        textPaint.setColor(Color.parseColor("#38BDF8"));
        textPaint.setTextSize(30f);
    }

    public void setModel(ProjectModel model) {
        this.model = model;
        invalidate();
    }

    public void setPresetView(float rx, float ry) {
        this.rotX = rx;
        this.rotY = ry;
        invalidate();
    }

    public void setBrushMode(boolean enabled, Runnable onFinished) {
        this.brushMode = enabled;
        this.onStrokeFinished = onFinished;
        if (enabled) {
            this.rotX = 0f;
            this.rotY = 0f;
        }
        invalidate();
    }

    public boolean isBrushMode() {
        return brushMode;
    }

    private double[] screenToModelCm(float sx, float sy) {
        double mx = (sx - lastCx) / lastScale;
        double my = -(sy - lastCy) / lastScale;
        return new double[]{mx, my};
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (brushMode && model != null) {
            float x = event.getX();
            float y = event.getY();
            double[] pt = screenToModelCm(x, y);

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                currentStroke = new ProjectModel.CustomStroke();
                currentStroke.copies = 1;
                currentStroke.angleOffsetDeg = 0.0;
                currentStroke.pointsCm.add(pt);
                model.customStrokes.add(currentStroke);
                model.activeStrokeIndex = model.customStrokes.size() - 1;
                invalidate();
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE && currentStroke != null) {
                currentStroke.pointsCm.add(pt);
                invalidate();
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (currentStroke != null && currentStroke.pointsCm.size() < 2) {
                    model.customStrokes.remove(currentStroke);
                    model.activeStrokeIndex = model.customStrokes.size() - 1;
                }
                currentStroke = null;
                if (onStrokeFinished != null) {
                    onStrokeFinished.run();
                }
                invalidate();
                return true;
            }
        }

        float x = event.getX();
        float y = event.getY();

        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            lastTouchX = x;
            lastTouchY = y;
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
            float dx = x - lastTouchX;
            float dy = y - lastTouchY;
            rotY += dx * 0.6f;
            rotX += dy * 0.6f;
            rotX = Math.max(-85f, Math.min(85f, rotX));
            lastTouchX = x;
            lastTouchY = y;
            invalidate();
            return true;
        } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            getParent().requestDisallowInterceptTouchEvent(false);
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

        int step = 36;
        for (int gx = 0; gx < w; gx += step) {
            canvas.drawLine(gx, 0, gx, h, gridPaint);
        }
        for (int gy = 0; gy < h; gy += step) {
            canvas.drawLine(0, gy, w, gy, gridPaint);
        }

        if (model == null) return;

        double maxDim = Math.max(40.0, Math.max(model.widthCm, model.heightCm));
        float scale = (float) (Math.min(w, h) * 0.62 / maxDim);
        float cx = w / 2f;
        float cy = h / 2f + 12f;

        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;

        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);
        double depth = Math.max(1.5, model.frameDepthCm);

        float framePx = Math.max(5f, (float) (model.frameFaceCm * scale));
        float barPx = Math.max(3f, (float) (model.infillFaceCm * scale));

        outerPaint.setStrokeWidth(framePx);
        innerPaint.setStrokeWidth(barPx);

        for (ProjectModel.CutPiece seg : model.outerSegments) {
            float[] p1 = project3D(seg.x1, seg.y1, -depth / 2.0, rx, ry, scale, cx, cy);
            float[] p2 = project3D(seg.x2, seg.y2, -depth / 2.0, rx, ry, scale, cx, cy);
            canvas.drawLine(p1[0], p1[1], p2[0], p2[1], outerPaint);
            canvas.drawLine(p1[0], p1[1], p2[0], p2[1], outerStrokePaint);
        }

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            float[] p1 = project3D(seg.x1, seg.y1, 0.0, rx, ry, scale, cx, cy);
            float[] p2 = project3D(seg.x2, seg.y2, 0.0, rx, ry, scale, cx, cy);
            canvas.drawLine(p1[0], p1[1], p2[0], p2[1], innerPaint);
        }

        for (ProjectModel.CustomStroke st : model.customStrokes) {
            if (st.pointsCm.size() < 2) continue;
            Path path = new Path();
            for (int i = 0; i < st.pointsCm.size(); i++) {
                double[] pt = st.pointsCm.get(i);
                float[] sp = project3D(pt[0], pt[1], 0.5, rx, ry, scale, cx, cy);
                if (i == 0) path.moveTo(sp[0], sp[1]);
                else path.lineTo(sp[0], sp[1]);
            }
            canvas.drawPath(path, brushPaint);
        }

        String profDims = LocalizationHelper.formatProfileDims(
                model.frameSideAIn, model.frameSideBIn, model.frameEdgeOn, model.unitSystem);
        String hud = brushMode
                ? "PINCEL ACTIVO | " + profDims
                : String.format(Locale.US, "3D (%.0f°, %.0f°) | %s", rotX, rotY, profDims);
        canvas.drawText(hud, 18f, 42f, textPaint);

        if (model.clearSpacingCm > 0.5) {
            Paint spPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            spPaint.setColor(Color.parseColor("#38BDF8"));
            spPaint.setTextSize(26f);
            String spText = "Luz libre: " + LocalizationHelper.formatShortLength(model.clearSpacingCm, model.unitSystem);
            canvas.drawText(spText, 18f, h - 22f, spPaint);
        }
    }

    private float[] project3D(double x, double y, double z,
                            double rx, double ry, float scale, float cx, float cy) {
        double x1 = x * Math.cos(ry) + z * Math.sin(ry);
        double z1 = -x * Math.sin(ry) + z * Math.cos(ry);
        double y2 = y * Math.cos(rx) - z1 * Math.sin(rx);
        float sx = (float) (cx + x1 * scale);
        float sy = (float) (cy - y2 * scale);
        return new float[]{sx, sy};
    }
}
