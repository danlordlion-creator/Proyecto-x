package com.proyectox.herreria;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dibujo del diseno (marco + relleno + numeros) y utilidades de membrete, compartidos por los dos PDF. */
final class PdfDesignPainter {

    private PdfDesignPainter() {
    }

    /** Caja envolvente exterior del diseno en cm: {minX, minY, maxX, maxY}. */
    static double[] outerBounds(ProjectModel m) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        boolean any = false;
        if (m.outerSegments != null) {
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                if (seg.contour2D == null) continue;
                for (double[] pt : seg.contour2D) {
                    any = true;
                    if (pt[0] < minX) minX = pt[0];
                    if (pt[0] > maxX) maxX = pt[0];
                    if (pt[1] < minY) minY = pt[1];
                    if (pt[1] > maxY) maxY = pt[1];
                }
            }
        }
        if (!any) {
            double w = Math.max(10.0, m.widthCm + (m.isOuterMeasure ? 0.0 : 2.0 * m.frameFaceCm));
            double h = Math.max(10.0, m.heightCm + (m.isOuterMeasure ? 0.0 : 2.0 * m.frameFaceCm));
            return new double[]{-w / 2.0, -h / 2.0, w / 2.0, h / 2.0};
        }
        return new double[]{minX, minY, maxX, maxY};
    }

    /**
     * Dibuja el diseno centrado y a escala dentro del rectangulo dado.
     * @return {escala pt/cm, cx, cy}: x_pt = cx + x_cm*escala ; y_pt = cy - y_cm*escala
     */
    static float[] drawDesign(Canvas c, ProjectModel m, float left, float top, float right, float bottom,
                              float pad, boolean labels) {
        float[] tfm = transform(m, left, top, right, bottom, pad);
        float sc = tfm[0];
        float cx = tfm[1];
        float cy = tfm[2];

        Paint frameFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameFill.setColor(Color.parseColor("#CBD5E1"));
        frameFill.setStyle(Paint.Style.FILL);

        Paint frameStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        frameStroke.setColor(Color.parseColor("#334155"));
        frameStroke.setStyle(Paint.Style.STROKE);
        frameStroke.setStrokeWidth(1.2f);
        frameStroke.setStrokeJoin(Paint.Join.MITER);

        Paint angledFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        angledFill.setColor(Color.parseColor("#F59E0B"));
        angledFill.setStyle(Paint.Style.FILL);

        Paint postFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        postFill.setColor(Color.parseColor("#FBBF24"));
        postFill.setStyle(Paint.Style.FILL);

        // Material alterno (intercalado redondo / cuadrado): otro color para distinguirlo.
        Paint altFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        altFill.setColor(Color.parseColor("#6EE7B7"));
        altFill.setStyle(Paint.Style.FILL);
        Paint altAngledFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        altAngledFill.setColor(Color.parseColor("#34D399"));
        altAngledFill.setStyle(Paint.Style.FILL);

        Paint infillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        infillStroke.setColor(Color.parseColor("#92400E"));
        infillStroke.setStyle(Paint.Style.STROKE);
        infillStroke.setStrokeJoin(Paint.Join.MITER);
        infillStroke.setStrokeWidth(0.9f);

        // Escalera helicoidal con angulo invertido: el interior va ENCIMA de la cara plana del angulo,
        // asi que visto desde arriba el marco se dibuja primero y el interior encima.
        boolean frameUnder = m.shape.isHelical() && m.helAngleInverted;
        if (frameUnder) drawFrame(c, m, sc, cx, cy, frameFill, frameStroke);

        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (!isAngled(seg)) continue;
            Path p = polygonPath(seg, m.faceOf(seg), sc, cx, cy);
            c.drawPath(p, seg.alt ? altAngledFill : angledFill);
            c.drawPath(p, infillStroke);
        }
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (isAngled(seg) || Math.hypot(seg.x2 - seg.x1, seg.y2 - seg.y1) < 0.1) continue;
            Path p = polygonPath(seg, m.faceOf(seg), sc, cx, cy);
            c.drawPath(p, seg.alt ? altFill : postFill);
            c.drawPath(p, infillStroke);
        }
        if (!frameUnder) drawFrame(c, m, sc, cx, cy, frameFill, frameStroke);

        drawPlates(c, m, sc, cx, cy);
        drawHardware(c, m, sc, cx, cy);

        if (labels) drawLabels(c, m, sc, cx, cy);
        return new float[]{sc, cx, cy};
    }

    /** Marco: aro continuo o piezas con su contorno real. */
    private static void drawFrame(Canvas c, ProjectModel m, float sc, float cx, float cy,
                                  Paint frameFill, Paint frameStroke) {
        if (m.shape == ProjectModel.ShapeType.CIRCLE && m.outerSegments != null && !m.outerSegments.isEmpty()) {
            // Aro: una sola curva continua (dos circulos), no 64 pedacitos.
            double[] rb = outerBounds(m);
            float rOut = (float) ((rb[2] - rb[0]) / 2.0) * sc;
            float rIn = Math.max(0.5f, rOut - (float) m.frameFaceCm * sc);
            float ccx = cx + (float) ((rb[0] + rb[2]) / 2.0) * sc;
            float ccy = cy - (float) ((rb[1] + rb[3]) / 2.0) * sc;
            Path ring = new Path();
            ring.setFillType(Path.FillType.EVEN_ODD);
            ring.addCircle(ccx, ccy, rOut, Path.Direction.CW);
            ring.addCircle(ccx, ccy, rIn, Path.Direction.CCW);
            c.drawPath(ring, frameFill);
            c.drawPath(ring, frameStroke);
        } else {
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                Path p = polygonPath(seg, m.frameFaceCm, sc, cx, cy);
                c.drawPath(p, frameFill);
                c.drawPath(p, frameStroke);
            }
        }
    }

    /** Placas de anclaje (1/4") bajo los postes de anclaje, vistas de frente. */
    private static void drawPlates(Canvas c, ProjectModel m, float sc, float cx, float cy) {
        if (m.plates == null || m.plates.isEmpty()) return;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.parseColor("#94A3B8"));
        fill.setStyle(Paint.Style.FILL);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setColor(Color.parseColor("#1E293B"));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(0.9f);
        for (ProjectModel.Plate pl : m.plates) {
            float left = cx + (float) (pl.cx - pl.widthCm / 2.0) * sc;
            float right = cx + (float) (pl.cx + pl.widthCm / 2.0) * sc;
            float top = cy - (float) pl.cy * sc;
            float bottom = top + Math.max(1.6f, (float) pl.thickCm * sc);
            c.drawRect(left, top, right, bottom, fill);
            c.drawRect(left, top, right, bottom, stroke);
        }
    }

    /** Escala y centro del dibujo dentro del rectangulo: {pt por cm, cx, cy}. */
    static float[] transform(ProjectModel m, float left, float top, float right, float bottom, float pad) {
        double[] bb = outerBounds(m);
        double bw = Math.max(1.0, bb[2] - bb[0]);
        double bh = Math.max(1.0, bb[3] - bb[1]);
        float availW = Math.max(10f, right - left - 2f * pad);
        float availH = Math.max(10f, bottom - top - 2f * pad);
        float sc = (float) Math.min(availW / bw, availH / bh);
        float cx = (left + right) / 2f - sc * (float) ((bb[0] + bb[2]) / 2.0);
        float cy = (top + bottom) / 2f + sc * (float) ((bb[1] + bb[3]) / 2.0);
        return new float[]{sc, cx, cy};
    }

    // ------------------------------------------------------------------
    // Cotas de los espacios entre postes (PDF de taller)
    // ------------------------------------------------------------------

    private static final float GAP_TEXT_SIZE = 6.5f;

    private static Paint gapTextPaint() {
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.parseColor("#0E7490"));
        t.setTextSize(GAP_TEXT_SIZE);
        t.setFakeBoldText(true);
        t.setTextAlign(Paint.Align.CENTER);
        return t;
    }

    /** Distancia (pt) de la linea de una cota exterior al borde del marco. */
    private static final float EXT_OFFSET = 26f;

    /** Linea de la cota exterior en pt: {x1, y1, x2, y2}. */
    static float[] exteriorLine(GapDimensions.Gap g, float[] tf) {
        float sc = tf[0];
        float x1 = tf[1] + (float) g.p1x * sc + (float) g.nx * EXT_OFFSET;
        float y1 = tf[2] - (float) g.p1y * sc - (float) g.ny * EXT_OFFSET;
        float x2 = tf[1] + (float) g.p2x * sc + (float) g.nx * EXT_OFFSET;
        float y2 = tf[2] - (float) g.p2y * sc - (float) g.ny * EXT_OFFSET;
        return new float[]{x1, y1, x2, y2};
    }

    private static boolean gapFitsInside(GapDimensions.Gap g, float sc, Paint tp) {
        if (g.exterior) return false;
        String txt = g.label();
        return g.sizeCm * sc >= tp.measureText(txt) + 16f;
    }

    /** true si alguna cota no cabe legible dentro de su espacio (hay que sacarla del marco). */
    static boolean gapsNeedOutside(List<GapDimensions.Gap> gaps, float sc) {
        if (gaps == null) return false;
        Paint tp = gapTextPaint();
        for (GapDimensions.Gap g : gaps) {
            if (!gapFitsInside(g, sc, tp)) return true;
        }
        return false;
    }

    /** true si alguna cota que iria dentro de su espacio quedaria tapada por un numero de pieza. */
    static boolean gapsBlocked(List<GapDimensions.Gap> gaps, float[] tf, List<float[]> obstacles) {
        if (gaps == null || obstacles == null || obstacles.isEmpty()) return false;
        Paint tp = gapTextPaint();
        for (GapDimensions.Gap g : gaps) {
            if (gapFitsInside(g, tf[0], tp) && gapBlocked(g, tf, tp, obstacles)) return true;
        }
        return false;
    }

    /**
     * true si un numero de pieza (circulo) cae encima de la linea de la cota o de su texto, dibujada dentro
     * de su espacio. Entonces la cota se saca del marco (igual que las que no caben).
     */
    private static boolean gapBlocked(GapDimensions.Gap g, float[] tf, Paint tp, List<float[]> obstacles) {
        if (obstacles == null || obstacles.isEmpty() || g.exterior) return false;
        float sc = tf[0];
        float x1 = tf[1] + (float) g.p1x * sc;
        float y1 = tf[2] - (float) g.p1y * sc;
        float x2 = tf[1] + (float) g.p2x * sc;
        float y2 = tf[2] - (float) g.p2y * sc;
        float tw = tp.measureText(g.label());
        float tx = (x1 + x2) / 2f;
        float ty = (y1 + y2) / 2f - 1.2f;
        float hl = tx - tw / 2f - 1.5f;
        float hr = tx + tw / 2f + 1.5f;
        float ht = ty - GAP_TEXT_SIZE * 0.95f;
        float hb = ty + GAP_TEXT_SIZE * 0.35f;
        for (float[] o : obstacles) {
            float r = o[2] + 0.6f;
            if (distPtSeg(o[0], o[1], x1, y1, x2, y2) < r) return true;
            float qx = Math.max(hl, Math.min(hr, o[0]));
            float qy = Math.max(ht, Math.min(hb, o[1]));
            if (Math.hypot(o[0] - qx, o[1] - qy) < r) return true;
        }
        return false;
    }

    private static float distPtSeg(float px, float py, float ax, float ay, float bx, float by) {
        float vx = bx - ax;
        float vy = by - ay;
        float l2 = vx * vx + vy * vy;
        float t = l2 < 1e-6f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * vx + (py - ay) * vy) / l2));
        return (float) Math.hypot(px - (ax + t * vx), py - (ay + t * vy));
    }

    static void drawGapDims(Canvas c, ProjectModel m, List<GapDimensions.Gap> gaps, float[] tf,
                            float aL, float aT, float aR, float aB) {
        drawGapDims(c, m, gaps, tf, aL, aT, aR, aB, null);
    }

    /**
     * Igual, pero las cotas que quedarian tapadas por un numero de pieza ('obstacles': {x, y, radio} en pt)
     * se sacan del marco como las que no caben en su espacio.
     */
    static void drawGapDims(Canvas c, ProjectModel m, List<GapDimensions.Gap> gaps, float[] tf,
                            float aL, float aT, float aR, float aB, List<float[]> obstacles) {
        if (gaps == null || gaps.isEmpty()) return;
        final float sc = tf[0];
        final float cx = tf[1];
        final float cy = tf[2];
        double[] bb = outerBounds(m);
        final float bx0 = cx + (float) bb[0] * sc;
        final float bx1 = cx + (float) bb[2] * sc;
        final float by0 = cy - (float) bb[3] * sc;
        final float by1 = cy - (float) bb[1] * sc;
        final float margin = 16f;

        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(Color.parseColor("#0E7490"));
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(0.7f);
        Paint ext = new Paint(Paint.ANTI_ALIAS_FLAG);
        ext.setColor(Color.parseColor("#0E7490"));
        ext.setStyle(Paint.Style.STROKE);
        ext.setStrokeWidth(0.5f);
        ext.setPathEffect(new DashPathEffect(new float[]{2.5f, 2f}, 0f));
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setColor(Color.WHITE);
        halo.setStyle(Paint.Style.FILL);
        Paint tp = gapTextPaint();

        for (GapDimensions.Gap g : gaps) {
            float x1 = cx + (float) g.p1x * sc;
            float y1 = cy - (float) g.p1y * sc;
            float x2 = cx + (float) g.p2x * sc;
            float y2 = cy - (float) g.p2y * sc;
            String txt = g.label();

            if (g.exterior) {
                // Medida exterior: lineas de extension desde las esquinas del marco y cota afuera.
                float[] dl = exteriorLine(g, tf);
                float ox = (float) g.nx;
                float oy = -(float) g.ny;
                c.drawLine(x1 + ox * 2f, y1 + oy * 2f, dl[0] + ox * 2.5f, dl[1] + oy * 2.5f, ext);
                c.drawLine(x2 + ox * 2f, y2 + oy * 2f, dl[2] + ox * 2.5f, dl[3] + oy * 2.5f, ext);
                dimLine(c, dl[0], dl[1], dl[2], dl[3], line);
                float mx = (dl[0] + dl[2]) / 2f;
                float my = (dl[1] + dl[3]) / 2f;
                if (g.extSide <= 1) {
                    drawHaloText(c, txt, mx + ox * 0f, my + oy * 8f, tp, halo);
                } else {
                    c.save();
                    c.rotate(-90f, mx + ox * 8f, my);
                    drawHaloText(c, txt, mx + ox * 8f, my, tp, halo);
                    c.restore();
                }
                continue;
            }

            if (gapFitsInside(g, sc, tp) && !gapBlocked(g, tf, tp, obstacles)) {
                dimLine(c, x1, y1, x2, y2, line);
                drawHaloText(c, txt, (x1 + x2) / 2f, (y1 + y2) / 2f - 1.2f, tp, halo);
                continue;
            }

            // Afuera del marco: se prolongan las dos caras a lo largo del eje de los postes.
            float dx = (float) g.ux;
            float dy = -(float) g.uy;
            float bestT = -1f;
            float bestSgn = 1f;
            for (int k = 0; k < 2; k++) {
                float sgn = (k == 0) ? 1f : -1f;
                for (float t = 0f; t <= 320f; t += 1f) {
                    float q1x = x1 + sgn * dx * t;
                    float q1y = y1 + sgn * dy * t;
                    float q2x = x2 + sgn * dx * t;
                    float q2y = y2 + sgn * dy * t;
                    boolean out1 = outsideBox(q1x, q1y, bx0, by0, bx1, by1, margin);
                    boolean out2 = outsideBox(q2x, q2y, bx0, by0, bx1, by1, margin);
                    if (out1 && out2) {
                        float tx = (q1x + q2x) / 2f + sgn * dx * 8f;
                        float ty = (q1y + q2y) / 2f + sgn * dy * 8f;
                        boolean inArea = q1x > aL + 3f && q1x < aR - 3f && q2x > aL + 3f && q2x < aR - 3f
                                && q1y > aT + 3f && q1y < aB - 3f && q2y > aT + 3f && q2y < aB - 3f
                                && tx > aL + 6f && tx < aR - 6f && ty > aT + 6f && ty < aB - 3f;
                        if (inArea && (bestT < 0f || t < bestT)) {
                            bestT = t;
                            bestSgn = sgn;
                        }
                        break;
                    }
                }
            }

            if (bestT < 0f) {
                // Sin lugar afuera: se deja junto al espacio, con el texto a un lado.
                dimLine(c, x1, y1, x2, y2, line);
                float nx = -(y2 - y1);
                float ny = (x2 - x1);
                float nl = (float) Math.hypot(nx, ny);
                if (nl > 1e-3f) {
                    nx /= nl;
                    ny /= nl;
                }
                drawHaloText(c, txt, (x1 + x2) / 2f + nx * 7f, (y1 + y2) / 2f + ny * 7f, tp, halo);
                continue;
            }

            float q1x = x1 + bestSgn * dx * bestT;
            float q1y = y1 + bestSgn * dy * bestT;
            float q2x = x2 + bestSgn * dx * bestT;
            float q2y = y2 + bestSgn * dy * bestT;
            c.drawLine(x1, y1, q1x + bestSgn * dx * 2.5f, q1y + bestSgn * dy * 2.5f, ext);
            c.drawLine(x2, y2, q2x + bestSgn * dx * 2.5f, q2y + bestSgn * dy * 2.5f, ext);
            dimLine(c, q1x, q1y, q2x, q2y, line);
            drawHaloText(c, txt, (q1x + q2x) / 2f + bestSgn * dx * 8f, (q1y + q2y) / 2f + bestSgn * dy * 8f, tp, halo);
        }
    }

    private static boolean outsideBox(float x, float y, float x0, float y0, float x1, float y1, float m) {
        return x < x0 - m || x > x1 + m || y < y0 - m || y > y1 + m;
    }

    private static void drawHaloText(Canvas c, String txt, float x, float y, Paint tp, Paint halo) {
        float tw = tp.measureText(txt);
        c.drawRect(x - tw / 2f - 1.5f, y - GAP_TEXT_SIZE * 0.95f, x + tw / 2f + 1.5f, y + GAP_TEXT_SIZE * 0.35f, halo);
        c.drawText(txt, x, y + GAP_TEXT_SIZE * 0.3f - 0.8f, tp);
    }

    /** Linea de cota con puntas de flecha (hacia afuera si el espacio es muy chico). */
    private static void dimLine(Canvas c, float ax, float ay, float bx, float by, Paint p) {
        float len = (float) Math.hypot(bx - ax, by - ay);
        if (len < 0.5f) return;
        float ux = (bx - ax) / len;
        float uy = (by - ay) / len;
        float px = -uy;
        float py = ux;
        final float ah = 4.2f;
        final float aw = 1.8f;
        if (len >= 11f) {
            c.drawLine(ax, ay, bx, by, p);
            c.drawLine(ax, ay, ax + ux * ah + px * aw, ay + uy * ah + py * aw, p);
            c.drawLine(ax, ay, ax + ux * ah - px * aw, ay + uy * ah - py * aw, p);
            c.drawLine(bx, by, bx - ux * ah + px * aw, by - uy * ah + py * aw, p);
            c.drawLine(bx, by, bx - ux * ah - px * aw, by - uy * ah - py * aw, p);
        } else {
            c.drawLine(ax - ux * 8f, ay - uy * 8f, bx + ux * 8f, by + uy * 8f, p);
            c.drawLine(ax, ay, ax - ux * ah + px * aw, ay - uy * ah + py * aw, p);
            c.drawLine(ax, ay, ax - ux * ah - px * aw, ay - uy * ah - py * aw, p);
            c.drawLine(bx, by, bx + ux * ah + px * aw, by + uy * ah + py * aw, p);
            c.drawLine(bx, by, bx + ux * ah - px * aw, by + uy * ah - py * aw, p);
        }
    }

    private static boolean isAngled(ProjectModel.CutPiece seg) {
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return false;
        return Math.abs(dx / len) > 0.08 && Math.abs(dy / len) > 0.08;
    }

    private static Path polygonPath(ProjectModel.CutPiece seg, double faceCm, float sc, float cx, float cy) {
        Path path = new Path();
        if (seg.contour2D != null && seg.contour2D.length >= 3) {
            for (int i = 0; i < seg.contour2D.length; i++) {
                float px = (float) (cx + seg.contour2D[i][0] * sc);
                float py = (float) (cy - seg.contour2D[i][1] * sc);
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
            return path;
        }
        double dx = seg.x2 - seg.x1;
        double dy = seg.y2 - seg.y1;
        double len = Math.hypot(dx, dy);
        if (len < 0.1) return path;
        double half = Math.max(faceCm, 2.0) / 2.0;
        double nx = -dy / len * half;
        double ny = dx / len * half;
        double[][] pts = new double[][]{
                {seg.x1 + nx, seg.y1 + ny}, {seg.x2 + nx, seg.y2 + ny},
                {seg.x2 - nx, seg.y2 - ny}, {seg.x1 - nx, seg.y1 - ny}
        };
        for (int i = 0; i < 4; i++) {
            float px = (float) (cx + pts[i][0] * sc);
            float py = (float) (cy - pts[i][1] * sc);
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
        return path;
    }

    /** Un numero ya acomodado en la hoja: posicion, texto, tamaño de letra, color y radio del circulo (pt). */
    static final class LabelSpot {
        float x, y, textSize, r;
        String text, color;

        LabelSpot(float x, float y, String text, float textSize, String color) {
            this.x = x;
            this.y = y;
            this.text = text;
            this.textSize = textSize;
            this.color = color;
        }
    }

    private static final float LABEL_BASE_R = 5.6f;

    /** Un solo numero por pieza: postes dentro del marco, piezas del marco (M1, M2...) afuera. */
    private static void drawLabels(Canvas c, ProjectModel m, float sc, float cx, float cy) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(0.9f);
        ring.setColor(Color.parseColor("#0F172A"));
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setColor(Color.parseColor("#0F172A"));
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setFakeBoldText(true);
        for (LabelSpot ls : layoutLabels(m, sc, cx, cy)) {
            drawOneLabel(c, ls.x, ls.y, ls.text, ls.textSize, LABEL_BASE_R, ls.color, fill, ring, txt);
        }
    }

    /**
     * Circulos de los numeros de pieza tal como salen en el PDF de taller: {x, y, radio} en pt.
     * Sirve para que ninguna cota quede tapada por un numero.
     */
    static List<float[]> labelCircles(ProjectModel m, float[] tf) {
        List<float[]> out = new ArrayList<>();
        for (LabelSpot ls : layoutLabels(m, tf[0], tf[1], tf[2])) out.add(new float[]{ls.x, ls.y, ls.r});
        return out;
    }

    /** Donde va cada numero (misma colocacion que siempre), sin dibujarlo. */
    private static List<LabelSpot> layoutLabels(ProjectModel m, float sc, float cx, float cy) {
        List<LabelSpot> spots = new ArrayList<>();
        Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setFakeBoldText(true);
        final float baseR = LABEL_BASE_R;
        List<double[]> fixed = new ArrayList<>();

        for (ProjectModel.CutPiece seg : m.outerSegments) {
            if (seg.number <= 0 || seg.label == null || seg.label.isEmpty()) continue;
            double mx = (seg.x1 + seg.x2) / 2.0;
            double my = (seg.y1 + seg.y2) / 2.0;
            double dxo = mx;
            double dyo = my;
            if (seg.labelPt != null && seg.labelPt.length >= 4) {
                mx = seg.labelPt[0];
                my = seg.labelPt[1];
                dxo = seg.labelPt[2];
                dyo = seg.labelPt[3];
            }
            double ml = Math.hypot(dxo, dyo);
            if (ml < 1e-6) continue;
            float off = (float) (m.frameFaceCm * sc / 2.0) + baseR + 3f;
            float px = cx + (float) mx * sc + (float) (dxo / ml) * off;
            float py = cy - (float) my * sc - (float) (dyo / ml) * off;
            spots.add(new LabelSpot(px, py, seg.label, 6.4f, "#38BDF8"));
            fixed.add(new double[]{px, py});
        }

        List<ProjectModel.CutPiece> posts = new ArrayList<>();
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (seg.number > 0 && seg.label != null && !seg.label.isEmpty()
                    && Math.hypot(seg.x2 - seg.x1, seg.y2 - seg.y1) > 0.1) {
                posts.add(seg);
            }
        }
        double[][] segs = new double[posts.size()][4];
        for (int i = 0; i < posts.size(); i++) {
            ProjectModel.CutPiece s = posts.get(i);
            segs[i] = new double[]{cx + s.x1 * sc, cy - s.y1 * sc, cx + s.x2 * sc, cy - s.y2 * sc};
        }
        double[][] pos = LabelPlacer.place(segs, baseR * 2.0 + 1.5, fixed);
        for (int i = 0; i < posts.size(); i++) {
            spots.add(new LabelSpot((float) pos[i][0], (float) pos[i][1], posts.get(i).label, 7f, "#FFFFFF"));
        }

        if (m.plates != null) {
            for (ProjectModel.Plate pl : m.plates) {
                if (pl.label == null || pl.label.isEmpty()) continue;
                float px = cx + (float) pl.cx * sc;
                float py = cy - (float) pl.cy * sc + Math.max(1.6f, (float) pl.thickCm * sc) + baseR + 1.5f;
                spots.add(new LabelSpot(px, py, pl.label, 6.2f, "#FDBA74"));
            }
        }
        for (LabelSpot ls : spots) {
            txt.setTextSize(ls.textSize);
            ls.r = Math.max(baseR, txt.measureText(ls.text) / 2f + 2.2f);
        }
        return spots;
    }

    private static void drawOneLabel(Canvas c, float x, float y, String text, float textSize, float baseR,
                                     String colorHex, Paint fill, Paint ring, Paint txt) {
        txt.setTextSize(textSize);
        float r = Math.max(baseR, txt.measureText(text) / 2f + 2.2f);
        fill.setColor(Color.parseColor(colorHex));
        c.drawCircle(x, y, r, fill);
        c.drawCircle(x, y, r, ring);
        c.drawText(text, x, y + textSize * 0.35f, txt);
    }

    // ------------------------------------------------------------------
    // Membrete (logo, empresa, eslogan, telefono)
    // ------------------------------------------------------------------

    static void drawLogoFit(Canvas c, Bitmap logo, float left, float top, float right, float bottom) {
        if (logo == null || logo.getWidth() <= 0 || logo.getHeight() <= 0) return;
        float bw = logo.getWidth();
        float bh = logo.getHeight();
        float k = Math.min((right - left) / bw, (bottom - top) / bh);
        float w = bw * k;
        float h = bh * k;
        float l = left + ((right - left) - w) / 2f;
        float t = top + ((bottom - top) - h) / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(logo, null, new RectF(l, t, l + w, t + h), p);
    }

    /** Recorta con "..." para que el texto quepa en maxWidth. */
    static String fit(String s, Paint p, float maxWidth) {
        if (s == null) return "";
        if (p.measureText(s) <= maxWidth) return s;
        String ell = "...";
        int n = s.length();
        while (n > 1 && p.measureText(s.substring(0, n) + ell) > maxWidth) n--;
        return s.substring(0, Math.max(1, n)) + ell;
    }

    /** Achica la letra (hasta minSize) para que el texto quepa; si aun no cabe lo recorta. */
    static String fitShrink(String s, Paint p, float maxWidth, float minSize) {
        if (s == null) return "";
        float size = p.getTextSize();
        while (p.measureText(s) > maxWidth && size > minSize) {
            size -= 0.5f;
            p.setTextSize(size);
        }
        return fit(s, p, maxWidth);
    }

    /**
     * Bisagras, chapa y su base dibujadas en el plano (vista de frente), no solo su informacion: la base gris, el cuerpo
     * de la chapa oscuro con su cilindro de llave, y las bisagras en su orilla.
     */
    private static void drawHardware(Canvas c, ProjectModel m, float sc, float cx, float cy) {
        Hardware.Data d = m.hwData;
        if (d == null) return;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.0f);
        line.setColor(Color.parseColor("#111827"));
        // Bisagras.
        if (d.hinge != null) {
            fill.setColor(Color.parseColor("#64748B"));
            for (double s : d.hingeCenters) {
                double w = d.hinge.barrel ? d.hinge.width : d.hinge.width / 2.0;
                double[] ctr = d.toWorld(d.hingeSide, s, w / 2.0);
                boolean vert = d.hingeSide <= 1;
                double hx = vert ? w / 2.0 : d.hinge.len / 2.0;
                double hy = vert ? d.hinge.len / 2.0 : w / 2.0;
                rectCm(c, ctr[0] - hx, ctr[1] - hy, ctr[0] + hx, ctr[1] + hy, sc, cx, cy, fill, line);
            }
        }
        if (d.lock == null) return;
        // Base de la chapa (desde la cara de adentro del marco).
        if (d.plateOn) {
            fill.setColor(Color.parseColor("#9CA3AF"));
            rectCm(c, d.plateX0, d.plateY0, d.plateX1, d.plateY1, sc, cx, cy, fill, line);
        }
        // Cuerpo de la chapa, al ras de la cara de afuera del marco.
        Hardware.LockType t = d.lock;
        double bw = t.bodyW / 2.0;
        double bh = t.bodyH / 2.0;
        fill.setColor(Color.parseColor("#374151"));
        rectCm(c, d.lockX - bw, d.lockY - bh, d.lockX + bw, d.lockY + bh, sc, cx, cy, fill, line);
        fill.setColor(Color.parseColor("#D4A017"));
        float kx = (float) (cx + d.lockX * sc);
        float ky = (float) (cy - d.lockY * sc);
        c.drawCircle(kx, ky, Math.max(1.5f, (float) (Math.min(bw, bh) * 0.35 * sc)), fill);
    }

    private static void rectCm(Canvas c, double x0, double y0, double x1, double y1, float sc, float cx, float cy,
                               Paint fill, Paint line) {
        float l = (float) (cx + Math.min(x0, x1) * sc);
        float r = (float) (cx + Math.max(x0, x1) * sc);
        float t = (float) (cy - Math.max(y0, y1) * sc);
        float b = (float) (cy - Math.min(y0, y1) * sc);
        c.drawRect(l, t, r, b, fill);
        c.drawRect(l, t, r, b, line);
    }
}


