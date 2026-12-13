package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

public class BlueprintView extends View {

    private ProjectModel model;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frameFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BlueprintView(Context context) {
        super(context);
        init();
    }

    public BlueprintView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public BlueprintView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bgPaint.setColor(Color.parseColor("#0F172A"));
        bgPaint.setStyle(Paint.Style.FILL);

        gridPaint.setColor(Color.parseColor("#1E293B"));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1.5f);

        framePaint.setColor(Color.parseColor("#38BDF8"));
        framePaint.setStyle(Paint.Style.STROKE);
        framePaint.setStrokeWidth(2.5f);

        frameFillPaint.setColor(Color.parseColor("#3338BDF8"));
        frameFillPaint.setStyle(Paint.Style.FILL);

        innerPaint.setColor(Color.parseColor("#94A3B8"));
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(1.5f);
        innerPaint.setPathEffect(new DashPathEffect(new float[]{8f, 6f}, 0f));

        infillPaint.setColor(Color.parseColor("#F59E0B"));
        infillPaint.setStyle(Paint.Style.STROKE);
        infillPaint.setStrokeWidth(1.8f);

        infillFillPaint.setColor(Color.parseColor("#66F59E0B"));
        infillFillPaint.setStyle(Paint.Style.FILL);
    }

    public void setModel(ProjectModel model) {
        this.model = model;
        invalidate();
    }

    private void drawPieceGeometry(Canvas canvas, ProjectModel.CutPiece seg, float scale, float cx, float cy,
                                   Paint fillP, Paint strokeP, double fallbackHalfW) {
        Path path = new Path();
        if (seg.contour2D != null && seg.contour2D.length >= 3) {
            for (int i = 0; i < seg.contour2D.length; i++) {
                float px = cx + (float) (seg.contour2D[i][0] * scale);
                float py = cy - (float) (seg.contour2D[i][1] * scale);
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
        } else {
            double dx = seg.x2 - seg.x1;
            double dy = seg.y2 - seg.y1;
            double len = Math.hypot(dx, dy);
            if (len < 1e-4) return;
            double nx = (-dy / len) * fallbackHalfW;
            double ny = (dx / len) * fallbackHalfW;
            double[][] poly = new double[][]{
                    {seg.x1 + nx, seg.y1 + ny},
                    {seg.x2 + nx, seg.y2 + ny},
                    {seg.x2 - nx, seg.y2 - ny},
                    {seg.x1 - nx, seg.y1 - ny}
            };
            for (int i = 0; i < 4; i++) {
                float px = cx + (float) (poly[i][0] * scale);
                float py = cy - (float) (poly[i][1] * scale);
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
        }
        if (fillP != null) canvas.drawPath(path, fillP);
        canvas.drawPath(path, strokeP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);

        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float step = 40f;
        for (float x = 0; x < w; x += step) {
            canvas.drawLine(x, 0, x, h, gridPaint);
        }
        for (float y = 0; y < h; y += step) {
            canvas.drawLine(0, y, w, y, gridPaint);
        }

        if (model == null) return;

        double spanX = Math.max(10.0, model.widthCm + model.frameFaceCm * 2.0);
        double spanY = Math.max(10.0, model.heightCm + model.frameFaceCm * 2.0);
        float scale = (float) Math.min((w * 0.75) / spanX, (h * 0.75) / spanY);
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        if (model.innerSegments != null) {
            // Primero las soleras (van detras de los postes), luego los postes.
            for (int pass = 1; pass >= 0; pass--) {
                for (ProjectModel.CutPiece seg : model.innerSegments) {
                    if (seg.kind != pass) continue;
                    double hf = model.faceOf(seg) * 0.5;
                    if (seg.sourceStrokeIndex >= 0 || seg.kind == 1) {
                        drawPieceGeometry(canvas, seg, scale, cx, cy, infillFillPaint, infillPaint, hf);
                    } else {
                        drawPieceGeometry(canvas, seg, scale, cx, cy, null, innerPaint, hf);
                    }
                }
            }
        }

        if (model.outerSegments != null) {
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                drawPieceGeometry(canvas, seg, scale, cx, cy, frameFillPaint, framePaint, model.frameFaceCm * 0.5);
            }
        }
    }
}


