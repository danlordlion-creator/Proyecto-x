package com.proyectox.herreria;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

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
        double[] bb = outerBounds(m);
        double bw = Math.max(1.0, bb[2] - bb[0]);
        double bh = Math.max(1.0, bb[3] - bb[1]);
        float availW = Math.max(10f, right - left - 2f * pad);
        float availH = Math.max(10f, bottom - top - 2f * pad);
        float sc = (float) Math.min(availW / bw, availH / bh);
        float cx = (left + right) / 2f - sc * (float) ((bb[0] + bb[2]) / 2.0);
        float cy = (top + bottom) / 2f + sc * (float) ((bb[1] + bb[3]) / 2.0);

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

        Paint infillStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        infillStroke.setColor(Color.parseColor("#92400E"));
        infillStroke.setStyle(Paint.Style.STROKE);
        infillStroke.setStrokeJoin(Paint.Join.MITER);
        infillStroke.setStrokeWidth(0.9f);

        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (!isAngled(seg)) continue;
            Path p = polygonPath(seg, m.infillFaceCm, sc, cx, cy);
            c.drawPath(p, angledFill);
            c.drawPath(p, infillStroke);
        }
        for (ProjectModel.CutPiece seg : m.innerSegments) {
            if (isAngled(seg) || Math.hypot(seg.x2 - seg.x1, seg.y2 - seg.y1) < 0.1) continue;
            Path p = polygonPath(seg, m.infillFaceCm, sc, cx, cy);
            c.drawPath(p, postFill);
            c.drawPath(p, infillStroke);
        }
        for (ProjectModel.CutPiece seg : m.outerSegments) {
            Path p = polygonPath(seg, m.frameFaceCm, sc, cx, cy);
            c.drawPath(p, frameFill);
            c.drawPath(p, frameStroke);
        }

        if (labels) drawLabels(c, m, sc, cx, cy);
        return new float[]{sc, cx, cy};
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

        final float baseR = 5.6f;
        List<double[]> fixed = new ArrayList<>();

        for (ProjectModel.CutPiece seg : m.outerSegments) {
            if (seg.number <= 0 || seg.label == null || seg.label.isEmpty()) continue;
            double mx = (seg.x1 + seg.x2) / 2.0;
            double my = (seg.y1 + seg.y2) / 2.0;
            double ml = Math.hypot(mx, my);
            if (ml < 1e-6) continue;
            float off = (float) (m.frameFaceCm * sc / 2.0) + baseR + 3f;
            float px = cx + (float) mx * sc + (float) (mx / ml) * off;
            float py = cy - (float) my * sc - (float) (my / ml) * off;
            drawOneLabel(c, px, py, seg.label, 6.4f, baseR, "#38BDF8", fill, ring, txt);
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
            drawOneLabel(c, (float) pos[i][0], (float) pos[i][1], posts.get(i).label, 7f, baseR, "#FFFFFF", fill, ring, txt);
        }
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
}
