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
    private float rotX = -24f;
    private float rotY = 30f;
    private float zoom = 1.0f;

    private float lastTouchX;
    private float lastTouchY;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceSidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceTopPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillFrontPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillSidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

        dimPaint.setColor(Color.parseColor("#38BDF8"));
        dimPaint.setTextSize(30f);
        dimPaint.setFakeBoldText(true);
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

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        getParent().requestDisallowInterceptTouchEvent(true);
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

        double maxDim = Math.max(model.widthCm, model.heightCm);
        if (maxDim <= 0) maxDim = 100.0;
        float scale = (float) ((Math.min(w, h) * 0.62) / maxDim) * zoom;

        float cx = w / 2f;
        float cy = h / 2f + 10f;

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            draw3DBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2,
                    model.infillFaceCm, model.infillDepthCm,
                    cx, cy, scale, infillFrontPaint, infillSidePaint, infillSidePaint);
        }

        if (model.infillType == ProjectModel.InfillType.PIZZA_RADIAL && !model.innerSegments.isEmpty()) {
            drawCenterHub(canvas, model.centerHubDiameterCm / 2.0, model.infillDepthCm, cx, cy, scale);
        }

        for (ProjectModel.CutPiece seg : model.outerSegments) {
            draw3DBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2,
                    model.frameFaceCm, model.frameDepthCm,
                    cx, cy, scale, faceFrontPaint, faceSidePaint, faceTopPaint);
        }

        canvas.drawText(
                String.format(Locale.US, "Vista 3D (Giro X:%.0f° Y:%.0f°) | Perfil: %.1f x %.1f cm",
                        rotX, rotY % 360, model.frameFaceCm, model.frameDepthCm),
                24f, 40f, dimPaint
        );
        if (model.clearSpacingCm > 0) {
            canvas.drawText(
                    String.format(Locale.US, "Luz libre entre barrotes: %.1f cm", model.clearSpacingCm),
                    24f, h - 24f, dimPaint
            );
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
