package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

public class BlueprintView extends View {

    private ProjectModel model;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint infillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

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
        framePaint.setStrokeWidth(4.5f);

        innerPaint.setColor(Color.parseColor("#64748B"));
        innerPaint.setStyle(Paint.Style.STROKE);
        innerPaint.setStrokeWidth(2.0f);
        innerPaint.setPathEffect(new DashPathEffect(new float[]{10f, 8f}, 0f));

        infillPaint.setColor(Color.parseColor("#F59E0B"));
        infillPaint.setStyle(Paint.Style.STROKE);
        infillPaint.setStrokeWidth(3.0f);
    }

    public void setModel(ProjectModel model) {
        this.model = model;
        invalidate();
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

        if (model.outerSegments != null) {
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                canvas.drawLine(
                        cx + (float) (seg.x1 * scale),
                        cy - (float) (seg.y1 * scale),
                        cx + (float) (seg.x2 * scale),
                        cy - (float) (seg.y2 * scale),
                        framePaint
                );
            }
        }

        if (model.innerSegments != null) {
            for (ProjectModel.CutPiece seg : model.innerSegments) {
                canvas.drawLine(
                        cx + (float) (seg.x1 * scale),
                        cy - (float) (seg.y1 * scale),
                        cx + (float) (seg.x2 * scale),
                        cy - (float) (seg.y2 * scale),
                        innerPaint
                );
            }
        }

        if (model.cutList != null) {
            for (ProjectModel.CutPiece cp : model.cutList) {
                if (!"MARCO".equals(cp.group)) {
                    canvas.drawLine(
                            cx + (float) (cp.x1 * scale),
                            cy - (float) (cp.y1 * scale),
                            cx + (float) (cp.x2 * scale),
                            cy - (float) (cp.y2 * scale),
                            infillPaint
                    );
                }
            }
        }
    }
}
