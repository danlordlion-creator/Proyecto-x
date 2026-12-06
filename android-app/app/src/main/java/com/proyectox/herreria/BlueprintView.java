package com.proyectox.herreria;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class BlueprintView extends View {

    public interface OnCanvasActionListener {
        void onBrushStrokeAdded(ProjectModel.CustomStroke stroke);
        void onMemberClicked(ProjectModel.CutPiece piece);
    }

    private ProjectModel model;
    private OnCanvasActionListener actionListener;
    private boolean brushMode = false;
    private boolean is3D = false;

    private float rotX = -22f;
    private float rotY = 28f;
    private float lastTouchX;
    private float lastTouchY;

    private ProjectModel.CustomStroke activeDraftStroke;
    private float lastScale = 1f;
    private float lastCenterX = 0f;
    private float lastCenterY = 0f;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frameFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frameStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint draftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hudPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BlueprintView(Context context) {
        super(context);
        init();
    }

    public BlueprintView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        bgPaint.setColor(Color.parseColor("#0D1117"));
        gridPaint.setColor(Color.parseColor("#1E2633"));
        gridPaint.setStrokeWidth(1.5f);

        frameFillPaint.setStyle(Paint.Style.FILL);
        frameStrokePaint.setStyle(Paint.Style.STROKE);
        frameStrokePaint.setColor(Color.parseColor("#475569"));
        frameStrokePaint.setStrokeWidth(2.2f);

        barFillPaint.setStyle(Paint.Style.FILL);
        barStrokePaint.setStyle(Paint.Style.STROKE);
        barStrokePaint.setColor(Color.parseColor("#78350F"));
        barStrokePaint.setStrokeWidth(2.2f);

        draftPaint.setStyle(Paint.Style.STROKE);
        draftPaint.setColor(Color.parseColor("#22C55E"));
        draftPaint.setStrokeWidth(5f);
        draftPaint.setStrokeCap(Paint.Cap.ROUND);

        hudPaint.setColor(Color.parseColor("#60A5FA"));
        hudPaint.setTextSize(26f);
    }

    public void setModel(ProjectModel m) {
        this.model = m;
        invalidate();
    }

    public void setActionListener(OnCanvasActionListener listener) {
        this.actionListener = listener;
    }

    public void setBrushMode(boolean enabled) {
        this.brushMode = enabled;
        invalidate();
    }

    public boolean isBrushMode() {
        return brushMode;
    }

    public void set3D(boolean enabled) {
        this.is3D = enabled;
        invalidate();
    }

    public boolean is3D() {
        return is3D;
    }

    public void setCantoView() {
        this.is3D = true;
        this.rotX = -12f;
        this.rotY = 74f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        canvas.drawRect(0, 0, w, h, bgPaint);

        float step = 36f;
        for (float x = 0; x < w; x += step) canvas.drawLine(x, 0, x, h, gridPaint);
        for (float y = 0; y < h; y += step) canvas.drawLine(0, y, w, y, gridPaint);

        if (model == null) return;

        double spanCm = Math.max(40.0, Math.max(model.widthCm, model.heightCm));
        float avail = Math.min(w, h) * 0.70f;
        lastScale = (float) (avail / spanCm);
        lastCenterX = w / 2f;
        lastCenterY = h / 2f;

        if (!is3D) {
            draw2D(canvas);
        } else {
            draw3DRectangularBars(canvas);
        }

        String modeText = is3D
                ? String.format("3D (%.0f°, %.0f°) | %.1f cm x %.1f cm", rotX, rotY, model.infillFaceCm, model.infillDepthCm)
                : (brushMode
                ? String.format("PINCEL ACTIVO | %.1f cm x %.1f cm", model.infillFaceCm, model.infillDepthCm)
                : String.format("2D FRENTE | %.1f cm x %.1f cm", model.infillFaceCm, model.infillDepthCm));
        canvas.drawText(modeText, 24f, 40f, hudPaint);
    }

    private void draw2D(Canvas canvas) {
        frameFillPaint.setColor(Color.parseColor("#CBD5E1"));
        for (ProjectModel.CutPiece seg : model.outerSegments) {
            draw2DRectBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2, model.frameFaceCm, frameFillPaint, frameStrokePaint);
        }

        barFillPaint.setColor(Color.parseColor("#F59E0B"));
        for (ProjectModel.CutPiece seg : model.innerSegments) {
            draw2DRectBar(canvas, seg.x1, seg.y1, seg.x2, seg.y2, model.infillFaceCm, barFillPaint, barStrokePaint);
        }

        for (ProjectModel.CustomStroke s : model.customStrokes) {
            drawStrokePath(canvas, s);
        }
        if (activeDraftStroke != null) {
            drawStrokePath(canvas, activeDraftStroke);
        }
    }

    private void draw2DRectBar(Canvas canvas, double x1, double y1, double x2, double y2,
                               double faceCm, Paint fill, Paint stroke) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;
        double nx = (-dy / len) * (faceCm / 2.0);
        double ny = (dx / len) * (faceCm / 2.0);

        Path path = new Path();
        path.moveTo(toScreenX(x1 + nx), toScreenY(y1 + ny));
        path.lineTo(toScreenX(x2 + nx), toScreenY(y2 + ny));
        path.lineTo(toScreenX(x2 - nx), toScreenY(y2 - ny));
        path.lineTo(toScreenX(x1 - nx), toScreenY(y1 - ny));
        path.close();
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);
    }

    private static class Face3D {
        float[] sx = new float[4];
        float[] sy = new float[4];
        double avgZ;
        int color;
        int edgeColor;
    }

    /**
     * Dibuja cada barra como prisma rectangular sólido con sección rectangular visible
     * en las caras laterales, tapas de corte y frente/reverso.
     */
    private void draw3DRectangularBars(Canvas canvas) {
        List<Face3D> faces = new ArrayList<>();

        // Escala visual mínima para que el espesor/canto rectangular sea bien legible en pantalla
        double visFrameFace = Math.max(model.frameFaceCm, 2.6);
        double visFrameDepth = Math.max(model.frameDepthCm, 4.8);
        double visBarFace = Math.max(model.infillFaceCm, 2.4);
        double visBarDepth = Math.max(model.infillDepthCm, 4.6);

        for (ProjectModel.CutPiece seg : model.outerSegments) {
            addRectangularPrism(faces, seg.x1, seg.y1, seg.x2, seg.y2,
                    visFrameFace, visFrameDepth,
                    Color.parseColor("#E2E8F0"), Color.parseColor("#94A3B8"),
                    Color.parseColor("#64748B"), Color.parseColor("#1E293B"));
        }

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            addRectangularPrism(faces, seg.x1, seg.y1, seg.x2, seg.y2,
                    visBarFace, visBarDepth,
                    Color.parseColor("#FBBF24"), Color.parseColor("#D97706"),
                    Color.parseColor("#92400E"), Color.parseColor("#451A03"));
        }

        Collections.sort(faces, new Comparator<Face3D>() {
            @Override
            public int compare(Face3D a, Face3D b) {
                return Double.compare(a.avgZ, b.avgZ);
            }
        });

        Paint fPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fPaint.setStyle(Paint.Style.FILL);
        Paint ePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ePaint.setStyle(Paint.Style.STROKE);
        ePaint.setStrokeWidth(2.0f);
        ePaint.setStrokeJoin(Paint.Join.MITER);

        for (Face3D f : faces) {
            Path p = new Path();
            p.moveTo(f.sx[0], f.sy[0]);
            p.lineTo(f.sx[1], f.sy[1]);
            p.lineTo(f.sx[2], f.sy[2]);
            p.lineTo(f.sx[3], f.sy[3]);
            p.close();
            fPaint.setColor(f.color);
            ePaint.setColor(f.edgeColor);
            canvas.drawPath(p, fPaint);
            canvas.drawPath(p, ePaint);
        }
    }

    private void addRectangularPrism(List<Face3D> out,
                                     double x1, double y1, double x2, double y2,
                                     double faceCm, double depthCm,
                                     int frontColor, int sideColor, int backColor, int edgeColor) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;

        double nx = (-dy / len) * (faceCm / 2.0);
        double ny = (dx / len) * (faceCm / 2.0);
        double hz = depthCm / 2.0;

        double[][] v = new double[][]{
                {x1 + nx, y1 + ny, hz},
                {x2 + nx, y2 + ny, hz},
                {x2 - nx, y2 - ny, hz},
                {x1 - nx, y1 - ny, hz},
                {x1 + nx, y1 + ny, -hz},
                {x2 + nx, y2 + ny, -hz},
                {x2 - nx, y2 - ny, -hz},
                {x1 - nx, y1 - ny, -hz}
        };

        double[][] proj = new double[8][3];
        for (int i = 0; i < 8; i++) {
            proj[i] = project3D(v[i][0], v[i][1], v[i][2]);
        }

        int[][] quads = new int[][]{
                {0, 1, 2, 3},
                {4, 5, 6, 7},
                {0, 1, 5, 4},
                {3, 2, 6, 7},
                {0, 3, 7, 4},
                {1, 2, 6, 5}
        };
        int[] colors = new int[]{frontColor, backColor, sideColor, sideColor, sideColor, sideColor};

        for (int q = 0; q < quads.length; q++) {
            Face3D f = new Face3D();
            double sumZ = 0.0;
            for (int k = 0; k < 4; k++) {
                int idx = quads[q][k];
                f.sx[k] = (float) proj[idx][0];
                f.sy[k] = (float) proj[idx][1];
                sumZ += proj[idx][2];
            }
            f.avgZ = sumZ / 4.0;
            f.color = colors[q];
            f.edgeColor = edgeColor;
            out.add(f);
        }
    }

    private double[] project3D(double x, double y, double z) {
        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);

        double x1 = x * Math.cos(ry) + z * Math.sin(ry);
        double z1 = -x * Math.sin(ry) + z * Math.cos(ry);

        double y2 = y * Math.cos(rx) - z1 * Math.sin(rx);
        double z2 = y * Math.sin(rx) + z1 * Math.cos(rx);

        return new double[]{
                lastCenterX + x1 * lastScale,
                lastCenterY + y2 * lastScale,
                z2
        };
    }

    private void drawStrokePath(Canvas canvas, ProjectModel.CustomStroke stroke) {
        if (stroke.pointsCm.size() < 2) return;
        Path p = new Path();
        double[] first = stroke.pointsCm.get(0);
        p.moveTo(toScreenX(first[0]), toScreenY(first[1]));
        for (int i = 1; i < stroke.pointsCm.size(); i++) {
            double[] pt = stroke.pointsCm.get(i);
            p.lineTo(toScreenX(pt[0]), toScreenY(pt[1]));
        }
        canvas.drawPath(p, draftPaint);
    }

    private float toScreenX(double cmX) {
        return lastCenterX + (float) (cmX * lastScale);
    }

    private float toScreenY(double cmY) {
        return lastCenterY + (float) (cmY * lastScale);
    }

    private double toModelX(float sx) {
        return (sx - lastCenterX) / lastScale;
    }

    private double toModelY(float sy) {
        return (sy - lastCenterY) / lastScale;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        if (is3D) {
            if (event.getAction() == MotionEvent.ACTION_MOVE) {
                rotY += (x - lastTouchX) * 0.5f;
                rotX -= (y - lastTouchY) * 0.5f;
                invalidate();
            }
            lastTouchX = x;
            lastTouchY = y;
            return true;
        }

        if (brushMode) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    activeDraftStroke = new ProjectModel.CustomStroke();
                    activeDraftStroke.pointsCm.add(new double[]{toModelX(x), toModelY(y)});
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (activeDraftStroke != null) {
                        activeDraftStroke.pointsCm.add(new double[]{toModelX(x), toModelY(y)});
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (activeDraftStroke != null && activeDraftStroke.pointsCm.size() >= 2) {
                        if (actionListener != null) {
                            actionListener.onBrushStrokeAdded(activeDraftStroke);
                        }
                    }
                    activeDraftStroke = null;
                    invalidate();
                    return true;
            }
        } else if (event.getAction() == MotionEvent.ACTION_UP && model != null && actionListener != null) {
            double mx = toModelX(x);
            double my = toModelY(y);
            ProjectModel.CutPiece hit = findNearestInnerPiece(mx, my);
            if (hit != null) {
                actionListener.onMemberClicked(hit);
            }
        }

        lastTouchX = x;
        lastTouchY = y;
        return true;
    }

    private ProjectModel.CutPiece findNearestInnerPiece(double mx, double my) {
        ProjectModel.CutPiece best = null;
        double bestDist = 6.0;
        for (ProjectModel.CutPiece p : model.innerSegments) {
            double d = pointToSegDist(mx, my, p.x1, p.y1, p.x2, p.y2);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    private double pointToSegDist(double px, double py, double x1, double y1, double x2, double y2) {
        double vx = x2 - x1;
        double vy = y2 - y1;
        double lenSq = vx * vx + vy * vy;
        double t = (lenSq > 1e-6) ? (((px - x1) * vx + (py - y1) * vy) / lenSq) : 0.0;
        t = Math.max(0.0, Math.min(1.0, t));
        return Math.hypot(px - (x1 + t * vx), py - (y1 + t * vy));
    }
}
