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
    private final Paint miterLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

        miterLinePaint.setStyle(Paint.Style.STROKE);
        miterLinePaint.setColor(Color.parseColor("#334155"));
        miterLinePaint.setStrokeWidth(2.2f);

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

        double frameFace = Math.max(model.frameFaceCm, 2.8);
        double frameDepth = Math.max(model.frameDepthCm, 5.5);
        double barFace = Math.max(model.infillFaceCm, 2.4);
        double barDepth = Math.max(model.infillDepthCm, 5.0);

        List<Quad3D> outerQuads = new ArrayList<>();
        if (model.shape == ProjectModel.ShapeType.RECTANGLE && model.frameMitreCut) {
            addMiteredRectangleFrameQuads(outerQuads, model.innerWidthCm, model.innerHeightCm,
                    frameFace, frameDepth, rx, ry, scale, cx, cy,
                    Color.parseColor("#CBD5E1"), Color.parseColor("#64748B"), Color.parseColor("#1E293B"));
        } else {
            for (ProjectModel.CutPiece seg : model.outerSegments) {
                addRectangularBarQuads(outerQuads, seg.x1, seg.y1, seg.x2, seg.y2,
                        frameFace, frameDepth, rx, ry, scale, cx, cy,
                        Color.parseColor("#CBD5E1"), Color.parseColor("#64748B"), Color.parseColor("#1E293B"));
            }
        }

        List<Quad3D> innerQuads = new ArrayList<>();
        for (int i = 0; i < model.innerSegments.size(); i++) {
            ProjectModel.CutPiece seg = model.innerSegments.get(i);
            addAngledBarQuads(innerQuads, model.innerSegments, i, seg,
                    barFace, barDepth, rx, ry, scale, cx, cy,
                    Color.parseColor("#F59E0B"), Color.parseColor("#B45309"), Color.parseColor("#451A03"));
        }

        drawSortedQuads(canvas, outerQuads);

        canvas.save();
        Path innerClipPath = buildInnerFrameClipPath(rx, ry, scale, cx, cy);
        if (innerClipPath != null) {
            canvas.clipPath(innerClipPath);
        }
        drawSortedQuads(canvas, innerQuads);
        canvas.restore();

        if (model.shape == ProjectModel.ShapeType.RECTANGLE && model.frameMitreCut) {
            double hwIn = model.innerWidthCm / 2.0;
            double hhIn = model.innerHeightCm / 2.0;
            double hwOut = hwIn + frameFace;
            double hhOut = hhIn + frameFace;
            double hz = frameDepth / 2.0;
            double[][] corners = new double[][]{
                    {-hwIn, -hhIn, -hwOut, -hhOut},
                    {hwIn, -hhIn, hwOut, -hhOut},
                    {hwIn, hhIn, hwOut, hhOut},
                    {-hwIn, hhIn, -hwOut, hhOut}
            };
            for (double[] cPt : corners) {
                float[] a = project3D(cPt[0], cPt[1], hz, rx, ry, scale, cx, cy);
                float[] b = project3D(cPt[2], cPt[3], hz, rx, ry, scale, cx, cy);
                canvas.drawLine(a[0], a[1], b[0], b[1], miterLinePaint);
            }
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

    private void addAngledBarQuads(List<Quad3D> out,
                                   List<ProjectModel.CutPiece> allInner,
                                   int selfIndex,
                                   ProjectModel.CutPiece seg,
                                   double faceCm, double depthCm,
                                   double rx, double ry, float scale, float cx, float cy,
                                   int frontColor, int sideColor, int edgeColor) {
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return;

        double ux = dx / len;
        double uy = dy / len;
        double half = faceCm / 2.0;

        // Si el barrote es diagonal (no puramente horizontal ni vertical),
        // se recorta limpiamente el extremo que llega a otro poste sin acortar los postes principales.
        boolean isAngled = (Math.abs(ux) > 0.08 && Math.abs(uy) > 0.08);
        double ax1 = seg.x1;
        double ay1 = seg.y1;
        double ax2 = seg.x2;
        double ay2 = seg.y2;

        if (isAngled) {
            for (int j = 0; j < allInner.size(); j++) {
                if (j == selfIndex) continue;
                ProjectModel.CutPiece other = allInner.get(j);
                double odx = other.x2 - other.x1;
                double ody = other.y2 - other.y1;
                double olen = Math.hypot(odx, ody);
                if (olen < 2.0) continue;

                // Solo si el otro es un poste vertical o travesaño horizontal
                boolean otherVert = Math.abs(odx) < 1.0;
                boolean otherHoriz = Math.abs(ody) < 1.0;
                if (!otherVert && !otherHoriz) continue;

                double[] inter = lineLineIntersection(
                        seg.x1, seg.y1, seg.x2, seg.y2,
                        other.x1, other.y1, other.x2, other.y2
                );
                if (inter == null) continue;
                double ix = inter[0];
                double iy = inter[1];

                // Verificar si el punto de cruce cae dentro de la longitud del otro poste
                double oMinX = Math.min(other.x1, other.x2) - half;
                double oMaxX = Math.max(other.x1, other.x2) + half;
                double oMinY = Math.min(other.y1, other.y2) - half;
                double oMaxY = Math.max(other.y1, other.y2) + half;
                if (ix < oMinX || ix > oMaxX || iy < oMinY || iy > oMaxY) continue;

                double dStart = Math.hypot(ix - seg.x1, iy - seg.y1);
                double dEnd = Math.hypot(ix - seg.x2, iy - seg.y2);

                if (dEnd < dStart && dEnd < faceCm * 2.5) {
                    // Extremo 2 llega al poste: retroceder hasta el filo exterior del poste
                    if (otherVert && Math.abs(ux) > 1e-4) {
                        double targetX = ix + (seg.x1 < ix ? -half : half);
                        double t = (targetX - seg.x1) / (seg.x2 - seg.x1);
                        ax2 = seg.x1 + t * (seg.x2 - seg.x1);
                        ay2 = seg.y1 + t * (seg.y2 - seg.y1);
                    } else if (otherHoriz && Math.abs(uy) > 1e-4) {
                        double targetY = iy + (seg.y1 < iy ? -half : half);
                        double t = (targetY - seg.y1) / (seg.y2 - seg.y1);
                        ax2 = seg.x1 + t * (seg.x2 - seg.x1);
                        ay2 = seg.y1 + t * (seg.y2 - seg.y1);
                    }
                } else if (dStart < dEnd && dStart < faceCm * 2.5) {
                    // Extremo 1 llega al poste: avanzar hasta el filo exterior del poste
                    if (otherVert && Math.abs(ux) > 1e-4) {
                        double targetX = ix + (seg.x2 < ix ? -half : half);
                        double t = (targetX - seg.x1) / (seg.x2 - seg.x1);
                        ax1 = seg.x1 + t * (seg.x2 - seg.x1);
                        ay1 = seg.y1 + t * (seg.y2 - seg.y1);
                    } else if (otherHoriz && Math.abs(uy) > 1e-4) {
                        double targetY = iy + (seg.y2 < iy ? -half : half);
                        double t = (targetY - seg.y1) / (seg.y2 - seg.y1);
                        ax1 = seg.x1 + t * (seg.x2 - seg.x1);
                        ay1 = seg.y1 + t * (seg.y2 - seg.y1);
                    }
                }
            }
        }

        addRectangularBarQuads(out, ax1, ay1, ax2, ay2,
                faceCm, depthCm, rx, ry, scale, cx, cy, frontColor, sideColor, edgeColor);
    }

    private double[] lineLineIntersection(double x1, double y1, double x2, double y2,
                                          double x3, double y3, double x4, double y4) {
        double denom = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4);
        if (Math.abs(denom) < 1e-7) return null;
        double px = ((x1 * y2 - y1 * x2) * (x3 - x4) - (x1 - x2) * (x3 * y4 - y3 * x4)) / denom;
        double py = ((x1 * y2 - y1 * x2) * (y3 - y4) - (y1 - y2) * (x3 * y4 - y3 * x4)) / denom;
        return new double[]{px, py};
    }

    private Path buildInnerFrameClipPath(double rx, double ry, float scale, float cx, float cy) {
        Path path = new Path();
        if (model.shape == ProjectModel.ShapeType.RECTANGLE) {
            double hw = model.innerWidthCm / 2.0;
            double hh = model.innerHeightCm / 2.0;
            float[] p0 = project3D(-hw, -hh, 0.0, rx, ry, scale, cx, cy);
            float[] p1 = project3D(hw, -hh, 0.0, rx, ry, scale, cx, cy);
            float[] p2 = project3D(hw, hh, 0.0, rx, ry, scale, cx, cy);
            float[] p3 = project3D(-hw, hh, 0.0, rx, ry, scale, cx, cy);
            path.moveTo(p0[0], p0[1]);
            path.lineTo(p1[0], p1[1]);
            path.lineTo(p2[0], p2[1]);
            path.lineTo(p3[0], p3[1]);
            path.close();
            return path;
        }
        int n = model.shape.sides;
        double spanOut = model.isOuterMeasure
                ? Math.max(15.0, model.widthCm)
                : Math.max(15.0, model.widthCm + 2.0 * model.frameFaceCm);
        double apothemIn = Math.max(2.0, spanOut / 2.0 - model.frameFaceCm);
        double radiusIn = apothemIn / Math.cos(Math.PI / n);
        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            float[] sp = project3D(radiusIn * Math.cos(ang), radiusIn * Math.sin(ang), 0.0, rx, ry, scale, cx, cy);
            if (i == 0) path.moveTo(sp[0], sp[1]);
            else path.lineTo(sp[0], sp[1]);
        }
        path.close();
        return path;
    }

    private void drawSortedQuads(Canvas canvas, List<Quad3D> quads) {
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
    }

    private void addMiteredRectangleFrameQuads(List<Quad3D> out,
                                               double innerW, double innerH,
                                               double frameFace, double frameDepth,
                                               double rx, double ry, float scale, float cx, float cy,
                                               int frontColor, int sideColor, int edgeColor) {
        double hwIn = innerW / 2.0;
        double hhIn = innerH / 2.0;
        double hwOut = hwIn + frameFace;
        double hhOut = hhIn + frameFace;
        double hz = frameDepth / 2.0;

        double[][][] trapezoids = new double[][][]{
                {{-hwOut, -hhOut}, {hwOut, -hhOut}, {hwIn, -hhIn}, {-hwIn, -hhIn}},
                {{-hwIn, hhIn}, {hwIn, hhIn}, {hwOut, hhOut}, {-hwOut, hhOut}},
                {{-hwOut, -hhOut}, {-hwIn, -hhIn}, {-hwIn, hhIn}, {-hwOut, hhOut}},
                {{hwIn, -hhIn}, {hwOut, -hhOut}, {hwOut, hhOut}, {hwIn, hhIn}}
        };

        for (double[][] poly : trapezoids) {
            addPrismFromPoly(out, poly, hz, rx, ry, scale, cx, cy, frontColor, sideColor, edgeColor);
        }
    }

    private void addPrismFromPoly(List<Quad3D> out, double[][] poly, double hz,
                                  double rx, double ry, float scale, float cx, float cy,
                                  int frontColor, int sideColor, int edgeColor) {
        int n = poly.length;
        if (n < 3) return;
        double[][] fPts = new double[n][3];
        double[][] bPts = new double[n][3];
        for (int i = 0; i < n; i++) {
            fPts[i] = project3DWithZ(poly[i][0], poly[i][1], hz, rx, ry, scale, cx, cy);
            bPts[i] = project3DWithZ(poly[i][0], poly[i][1], -hz, rx, ry, scale, cx, cy);
        }

        if (n == 4) {
            out.add(makeQuad(fPts[0], fPts[1], fPts[2], fPts[3], frontColor, edgeColor));
            out.add(makeQuad(bPts[0], bPts[1], bPts[2], bPts[3], sideColor, edgeColor));
        } else {
            for (int i = 1; i + 1 < n; i++) {
                out.add(makeQuad(fPts[0], fPts[i], fPts[i + 1], fPts[i + 1], frontColor, frontColor));
                out.add(makeQuad(bPts[0], bPts[i], bPts[i + 1], bPts[i + 1], sideColor, sideColor));
            }
        }
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            out.add(makeQuad(fPts[i], fPts[next], bPts[next], bPts[i], sideColor, edgeColor));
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

        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy * (faceCm / 2.0);
        double ny = ux * (faceCm / 2.0);
        double hz = depthCm / 2.0;

        double[][] poly = new double[][]{
                {x1 + nx, y1 + ny},
                {x2 + nx, y2 + ny},
                {x2 - nx, y2 - ny},
                {x1 - nx, y1 - ny}
        };

        addPrismFromPoly(out, poly, hz, rx, ry, scale, cx, cy, frontColor, sideColor, edgeColor);
    }

    private Quad3D makeQuad(double[] a, double[] b, double[] c, double[] d, int fill, int edge) {
        Quad3D q = new Quad3D();
        q.sx[0] = (float) a[0]; q.sy[0] = (float) a[1];
        q.sx[1] = (float) b[0]; q.sy[1] = (float) b[1];
        q.sx[2] = (float) c[0]; q.sy[2] = (float) c[1];
        q.sx[3] = (float) d[0]; q.sy[3] = (float) d[1];
        q.avgZ = (a[2] + b[2] + c[2] + d[2]) / 4.0;
        q.fillColor = fill;
        q.edgeColor = edge;
        return q;
    }

    private double[] project3DWithZ(double x, double y, double z,
                                    double rx, double ry, float scale, float cx, float cy) {
        double x1 = x * Math.cos(ry) + z * Math.sin(ry);
        double z1 = -x * Math.sin(ry) + z * Math.cos(ry);
        double y2 = y * Math.cos(rx) - z1 * Math.sin(rx);
        double zFinal = y * Math.sin(rx) + z1 * Math.cos(rx);
        return new double[]{cx + x1 * scale, cy - y2 * scale, zFinal};
    }

    private float[] project3D(double x, double y, double z,
                              double rx, double ry, float scale, float cx, float cy) {
        double[] p = project3DWithZ(x, y, z, rx, ry, scale, cx, cy);
        return new float[]{(float) p[0], (float) p[1]};
    }
}
