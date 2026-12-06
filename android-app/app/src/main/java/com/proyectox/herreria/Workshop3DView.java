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
import java.util.Locale;

public class Workshop3DView extends View {

    private ProjectModel model;
    private float rotX = -22f;
    private float rotY = 28f;
    private float lastTouchX;
    private float lastTouchY;

    private boolean brushMode = false;
    private boolean deletePostMode = false;
    private Runnable onStrokeFinished;
    private Runnable onPostDeleted;
    private ProjectModel.CustomStroke currentStroke;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint faceEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float lastScale = 1f;
    private float lastCx = 0f;
    private float lastCy = 0f;
    private double lastRx = 0.0;
    private double lastRy = 0.0;

    private static class Quad3D {
        float[] sx = new float[4];
        float[] sy = new float[4];
        double avgZ;
        int fillColor;
        int edgeColor;
    }

    public Workshop3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        bgPaint.setColor(Color.parseColor("#0B1120"));
        gridPaint.setColor(Color.parseColor("#1E293B"));
        gridPaint.setStrokeWidth(1.2f);

        faceFillPaint.setStyle(Paint.Style.FILL);
        faceEdgePaint.setStyle(Paint.Style.STROKE);
        faceEdgePaint.setStrokeWidth(2.0f);
        faceEdgePaint.setStrokeJoin(Paint.Join.MITER);

        brushPaint.setColor(Color.parseColor("#22C55E"));
        brushPaint.setStyle(Paint.Style.STROKE);
        brushPaint.setStrokeWidth(5f);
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
        if (enabled) {
            this.deletePostMode = false;
            this.rotX = 0f;
            this.rotY = 0f;
        }
        this.onStrokeFinished = onFinished;
        invalidate();
    }

    public boolean isBrushMode() {
        return brushMode;
    }

    public void setDeletePostMode(boolean enabled, Runnable onDeleted) {
        this.deletePostMode = enabled;
        if (enabled) {
            this.brushMode = false;
            this.rotX = 0f;
            this.rotY = 0f;
        }
        this.onPostDeleted = onDeleted;
        invalidate();
    }

    public boolean isDeletePostMode() {
        return deletePostMode;
    }

    private double[] screenToModelCm(float sx, float sy) {
        double mx = (sx - lastCx) / lastScale;
        double my = -(sy - lastCy) / lastScale;
        return new double[]{mx, my};
    }

    private float distPointToSegmentPx(float px, float py, float x1, float y1, float x2, float y2) {
        float vx = x2 - x1;
        float vy = y2 - y1;
        float wx = px - x1;
        float wy = py - y1;
        float lenSq = vx * vx + vy * vy;
        float t = (lenSq > 1e-5f) ? ((wx * vx + wy * vy) / lenSq) : 0f;
        t = Math.max(0f, Math.min(1f, t));
        float projX = x1 + t * vx;
        float projY = y1 + t * vy;
        return (float) Math.hypot(px - projX, py - projY);
    }

    private boolean tryDeletePostAt(float sx, float sy) {
        if (model == null) return false;
        float bestDist = 36f;
        ProjectModel.CutPiece bestPiece = null;

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            if (seg.sourceStrokeIndex < 0) continue;
            float[] p1 = project3D(seg.x1, seg.y1, 0.0, lastRx, lastRy, lastScale, lastCx, lastCy);
            float[] p2 = project3D(seg.x2, seg.y2, 0.0, lastRx, lastRy, lastScale, lastCx, lastCy);
            float d = distPointToSegmentPx(sx, sy, p1[0], p1[1], p2[0], p2[1]);
            if (d < bestDist) {
                bestDist = d;
                bestPiece = seg;
            }
        }

        if (bestPiece != null && bestPiece.sourceStrokeIndex < model.customStrokes.size()) {
            ProjectModel.CustomStroke st = model.customStrokes.get(bestPiece.sourceStrokeIndex);
            if (!st.skippedIndices.contains(bestPiece.generatedMemberIndex)) {
                st.skippedIndices.add(bestPiece.generatedMemberIndex);
            }
            model.activeStrokeIndex = bestPiece.sourceStrokeIndex;
            if (onPostDeleted != null) {
                onPostDeleted.run();
            }
            invalidate();
            return true;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (deletePostMode && model != null) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                tryDeletePostAt(event.getX(), event.getY());
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return true;
        }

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

        double rx = Math.toRadians(rotX);
        double ry = Math.toRadians(rotY);

        this.lastScale = scale;
        this.lastCx = cx;
        this.lastCy = cy;
        this.lastRx = rx;
        this.lastRy = ry;

        // Grosor rectangular visible tanto en vista frontal como en canto/3D
        double frameFace = Math.max(model.frameFaceCm, 2.8);
        double frameDepth = Math.max(model.frameDepthCm, 5.5);
        double barFace = Math.max(model.infillFaceCm, 2.4);
        double barDepth = Math.max(model.infillDepthCm, 5.0);

        List<Quad3D> quads = new ArrayList<>();

        for (ProjectModel.CutPiece seg : model.outerSegments) {
            addRectangularBarQuads(quads, seg.x1, seg.y1, seg.x2, seg.y2,
                    frameFace, frameDepth, rx, ry, scale, cx, cy,
                    Color.parseColor("#CBD5E1"), Color.parseColor("#64748B"), Color.parseColor("#1E293B"));
        }

        for (ProjectModel.CutPiece seg : model.innerSegments) {
            addRectangularBarQuads(quads, seg.x1, seg.y1, seg.x2, seg.y2,
                    barFace, barDepth, rx, ry, scale, cx, cy,
                    Color.parseColor("#F59E0B"), Color.parseColor("#B45309"), Color.parseColor("#451A03"));
        }

        Collections.sort(quads, new Comparator<Quad3D>() {
            @Override
            public int compare(Quad3D a, Quad3D b) {
                return Double.compare(a.avgZ, b.avgZ);
            }
        });

        for (Quad3D q : quads) {
            Path p = new Path();
            p.moveTo(q.sx[0], q.sy[0]);
            p.lineTo(q.sx[1], q.sy[1]);
            p.lineTo(q.sx[2], q.sy[2]);
            p.lineTo(q.sx[3], q.sy[3]);
            p.close();
            faceFillPaint.setColor(q.fillColor);
            faceEdgePaint.setColor(q.edgeColor);
            canvas.drawPath(p, faceFillPaint);
            canvas.drawPath(p, faceEdgePaint);
        }

        if (brushMode) {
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
        }

        String profDims = LocalizationHelper.formatProfileDims(
                model.frameSideAIn, model.frameSideBIn, model.frameEdgeOn, model.unitSystem);
        String hud;
        if (deletePostMode) {
            hud = "TOCA UN POSTE PARA BORRAR | " + profDims;
        } else if (brushMode) {
            hud = "PINCEL ACTIVO | " + profDims;
        } else {
            hud = String.format(Locale.US, "3D (%.0f°, %.0f°) | %s", rotX, rotY, profDims);
        }
        canvas.drawText(hud, 18f, 42f, textPaint);

        if (model.clearSpacingCm > 0.5) {
            Paint spPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            spPaint.setColor(Color.parseColor("#38BDF8"));
            spPaint.setTextSize(26f);
            String spText = "Luz libre: " + LocalizationHelper.formatShortLength(model.clearSpacingCm, model.unitSystem);
            canvas.drawText(spText, 18f, h - 22f, spPaint);
        }
    }

    private void addRectangularBarQuads(List<Quad3D> out,
                                        double x1, double y1, double x2, double y2,
                                        double faceCm, double depthCm,
                                        double rx, double ry, float scale, float cx, float cy,
                                        int frontColor, int sideColor, int edgeColor) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;

        // Vector perpendicular en XY para ancho de cara rectangular (sin puntas redondas)
        double nx = (-dy / len) * (faceCm / 2.0);
        double ny = (dx / len) * (faceCm / 2.0);
        double hz = depthCm / 2.0;

        double[][] corners = new double[][]{
                {x1 + nx, y1 + ny, hz},
                {x2 + nx, y2 + ny, hz},
                {x2 - nx, y2 - ny, hz},
                {x1 - nx, y1 - ny, hz},
                {x1 + nx, y1 + ny, -hz},
                {x2 + nx, y2 + ny, -hz},
                {x2 - nx, y2 - ny, -hz},
                {x1 - nx, y1 - ny, -hz}
        };

        double[][] p3 = new double[8][3];
        for (int i = 0; i < 8; i++) {
            double[] c = corners[i];
            double xRot = c[0] * Math.cos(ry) + c[2] * Math.sin(ry);
            double zRot = -c[0] * Math.sin(ry) + c[2] * Math.cos(ry);
            double yRot = c[1] * Math.cos(rx) - zRot * Math.sin(rx);
            double zFinal = c[1] * Math.sin(rx) + zRot * Math.cos(rx);
            p3[i][0] = cx + xRot * scale;
            p3[i][1] = cy - yRot * scale;
            p3[i][2] = zFinal;
        }

        int[][] faceIndices = new int[][]{
                {0, 1, 2, 3},
                {4, 5, 6, 7},
                {0, 1, 5, 4},
                {3, 2, 6, 7},
                {0, 3, 7, 4},
                {1, 2, 6, 5}
        };
        int[] colors = new int[]{frontColor, sideColor, sideColor, sideColor, sideColor, sideColor};

        for (int f = 0; f < faceIndices.length; f++) {
            Quad3D q = new Quad3D();
            double sumZ = 0.0;
            for (int k = 0; k < 4; k++) {
                int idx = faceIndices[f][k];
                q.sx[k] = (float) p3[idx][0];
                q.sy[k] = (float) p3[idx][1];
                sumZ += p3[idx][2];
            }
            q.avgZ = sumZ / 4.0;
            q.fillColor = colors[f];
            q.edgeColor = edgeColor;
            out.add(q);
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
