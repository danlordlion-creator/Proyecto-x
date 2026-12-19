package com.proyectox.herreria;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera recta (los cuatro acomodos): hoja con la escalera completa (vista de lado con sus cotas, planta, datos y
 * trazo de los peldaños sobre las zancas). La usan el PDF de taller (con todas las cotas) y el de cliente (solo las
 * medidas de afuera).
 */
final class StraightStairOverview {

    private StraightStairOverview() {
    }

    private static final int DIM = Color.parseColor("#B91C1C");

    private static Paint paint(int color, Paint.Style st, float w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(st);
        p.setStrokeWidth(w);
        return p;
    }

    private static Paint text(int color, float size, boolean bold, Paint.Align al) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        p.setFakeBoldText(bold);
        p.setTextAlign(al);
        return p;
    }

    private static String len(ProjectModel m, double cm) {
        return LocalizationHelper.formatShortLength(cm, m.unitSystem);
    }

    private static void dimH(Canvas c, float x1, float x2, float y, String txt, Paint dim, Paint dimT) {
        c.drawLine(x1, y - 4f, x1, y + 4f, dim);
        c.drawLine(x2, y - 4f, x2, y + 4f, dim);
        c.drawLine(x1, y, x2, y, dim);
        float a = x2 > x1 ? 5f : -5f;
        c.drawLine(x1, y, x1 + a, y - 2f, dim);
        c.drawLine(x1, y, x1 + a, y + 2f, dim);
        c.drawLine(x2, y, x2 - a, y - 2f, dim);
        c.drawLine(x2, y, x2 - a, y + 2f, dim);
        c.drawText(txt, (x1 + x2) / 2f, y - 3f, dimT);
    }

    private static void dimV(Canvas c, float x, float y1, float y2, String txt, Paint dim, Paint dimT) {
        c.drawLine(x - 4f, y1, x + 4f, y1, dim);
        c.drawLine(x - 4f, y2, x + 4f, y2, dim);
        c.drawLine(x, y1, x, y2, dim);
        float top = Math.min(y1, y2);
        float bot = Math.max(y1, y2);
        c.drawLine(x, top, x - 2f, top + 5f, dim);
        c.drawLine(x, top, x + 2f, top + 5f, dim);
        c.drawLine(x, bot, x - 2f, bot - 5f, dim);
        c.drawLine(x, bot, x + 2f, bot - 5f, dim);
        c.save();
        c.rotate(-90f, x - 3f, (y1 + y2) / 2f);
        c.drawText(txt, x - 3f, (y1 + y2) / 2f, dimT);
        c.restore();
    }

    /** Cota paralela a una linea inclinada (de a a b), separada 'off' pt hacia su lado izquierdo. */
    private static void dimSlant(Canvas c, float ax, float ay, float bx, float by, float off, String txt,
                                 Paint dim, Paint dimT) {
        float dx = bx - ax;
        float dy = by - ay;
        float l = (float) Math.hypot(dx, dy);
        if (l < 1f) return;
        float nx = dy / l * off;
        float ny = -dx / l * off;
        float x1 = ax + nx, y1 = ay + ny, x2 = bx + nx, y2 = by + ny;
        c.drawLine(ax, ay, x1 + nx * 0.15f, y1 + ny * 0.15f, dim);
        c.drawLine(bx, by, x2 + nx * 0.15f, y2 + ny * 0.15f, dim);
        c.drawLine(x1, y1, x2, y2, dim);
        float ux = dx / l, uy = dy / l;
        c.drawLine(x1, y1, x1 + ux * 5f - uy * 2f, y1 + uy * 5f + ux * 2f, dim);
        c.drawLine(x1, y1, x1 + ux * 5f + uy * 2f, y1 + uy * 5f - ux * 2f, dim);
        c.drawLine(x2, y2, x2 - ux * 5f - uy * 2f, y2 - uy * 5f + ux * 2f, dim);
        c.drawLine(x2, y2, x2 - ux * 5f + uy * 2f, y2 - uy * 5f - ux * 2f, dim);
        float deg = (float) Math.toDegrees(Math.atan2(dy, dx));
        float mx = (x1 + x2) / 2f, my = (y1 + y2) / 2f;
        c.save();
        c.rotate(deg, mx, my);
        c.drawText(txt, mx, my - 3f, dimT);
        c.restore();
    }

    // ------------------------------------------------------------------
    // Cotas de la hoja (editables en el editor de cotas): {tipo, peldaño}
    // ------------------------------------------------------------------

    static final int D_HEIGHT = 0, D_RUN = 1, D_GOING = 2, D_RISE = 3, D_RAIL = 4, D_STRINGER = 5, D_ANGLE = 6,
            D_P_WIDTH = 7, D_P_LEN = 8, D_P_STEP = 9, D_P_TREAD = 10, D_STEP_H = 11, D_TRI = 12, D_BENT = 13, D_LAND = 14;

    /** Las cotas de siempre (automaticas). */
    static List<int[]> defaultDims() {
        List<int[]> d = new ArrayList<>();
        int[] all = {D_HEIGHT, D_RUN, D_GOING, D_RISE, D_RAIL, D_STRINGER, D_ANGLE, D_P_WIDTH, D_P_LEN, D_P_STEP,
                D_P_TREAD, D_TRI, D_BENT, D_LAND};
        for (int k : all) d.add(new int[]{k, 0});
        return d;
    }

    /** Posicion de la cota (tipo, peldaño) en la lista; -1 si no esta. */
    static int indexOf(List<int[]> dims, int kind, int step) {
        if (dims == null) return -1;
        for (int i = 0; i < dims.size(); i++) {
            int[] d = dims.get(i);
            if (d[0] == kind && (kind != D_STEP_H || d[1] == step)) return i;
        }
        return -1;
    }

    /** Cotas que se dibujan: en el taller las de la lista; en el cliente solo las medidas de afuera. */
    private static final class Dims {
        final boolean full;
        final List<int[]> list;
        final List<float[]> marks;

        Dims(boolean full, List<int[]> list, List<float[]> marks) {
            this.full = full;
            this.list = list;
            this.marks = marks;
        }

        int idx(int kind, int step) {
            if (!full) {
                boolean outer = kind == D_HEIGHT || kind == D_RUN || kind == D_P_WIDTH || kind == D_P_LEN;
                return outer ? 0 : -1;
            }
            return indexOf(list, kind, step);
        }

        boolean on(int kind) {
            return idx(kind, 0) >= 0;
        }

        void mark(int kind, int step, float x, float y) {
            int i = idx(kind, step);
            if (marks != null && full && i >= 0) marks.add(new float[]{i, x, y});
        }
    }

    /** Recuadros de la hoja. */
    static final float SIDE_L = 34f, SIDE_T = 70f, SIDE_R = 578f, SIDE_B = 430f;
    static final float PLAN_L = 34f, PLAN_T = 438f, PLAN_R = 330f, PLAN_B = 756f;

    /**
     * Hoja completa. full = true (taller): las cotas de la lista (las editadas, o las de siempre) y el trazo de cada
     * peldaño; false (cliente): solo las medidas de afuera (altura, largo en planta y ancho). Regresa los renglones
     * del trazo que no cupieron (van en otra hoja).
     */
    static List<String> drawPage(Canvas c, ProjectModel m, String title, boolean full) {
        return drawPage(c, m, title, full, full && m.pdfOvDims != null ? m.pdfOvDims : defaultDims(), null);
    }

    static List<String> drawPage(Canvas c, ProjectModel m, String title, boolean full, List<int[]> dims,
                                 List<float[]> marks) {
        StraightStair.Data d = m.straightData;
        Paint border = paint(Color.BLACK, Paint.Style.STROKE, 1.5f);
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 60, border);
        Paint titleP = text(Color.BLACK, 13f, true, Paint.Align.LEFT);
        c.drawText(PdfDesignPainter.fit(title, titleP, 540f), 34f, 47f, titleP);
        List<String> rest = new ArrayList<>();
        if (d == null) return rest;
        Dims dm = new Dims(full, dims, marks);
        c.drawRect(SIDE_L, SIDE_T, SIDE_R, SIDE_B, border);
        drawSide(c, m, d, SIDE_L, SIDE_T, SIDE_R, SIDE_B, dm);
        c.drawRect(PLAN_L, PLAN_T, PLAN_R, PLAN_B, border);
        drawPlan(c, m, d, PLAN_L, PLAN_T, PLAN_R, PLAN_B, dm);
        c.drawRect(338, 438, 578, 756, border);
        drawData(c, m, d, 338, 438, 578, 756, full, rest);
        return rest;
    }

    /** Hoja extra con el trazo que no cupo (peldaños y postes). */
    static void drawMorePage(Canvas c, ProjectModel m, String title, List<String> lines) {
        Paint border = paint(Color.BLACK, Paint.Style.STROKE, 1.5f);
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 60, border);
        Paint titleP = text(Color.BLACK, 13f, true, Paint.Align.LEFT);
        c.drawText(PdfDesignPainter.fit(title, titleP, 540f), 34f, 47f, titleP);
        Paint hp = text(Color.BLACK, 10f, true, Paint.Align.LEFT);
        c.drawText("TRAZO DE LOS PELDAÑOS Y POSTES (continuación)", 34f, 80f, hp);
        Paint tp = text(Color.parseColor("#0F172A"), 8f, false, Paint.Align.LEFT);
        float colW = 540f / 3f;
        int perCol = 70;
        for (int i = 0; i < lines.size() && i < perCol * 3; i++) {
            tp.setTextSize(8f);
            c.drawText(PdfDesignPainter.fitShrink(lines.get(i), tp, colW - 6f, 5f), 34f + (i / perCol) * colW,
                    98f + (i % perCol) * 9.5f, tp);
        }
    }

    /** Largo de lo que se dibuja de lado (con lo que sigue atras en la zanca quebrada). */
    private static double sideRun(StraightStair.Data d) {
        double w = d.run;
        for (StraightStair.Beam b : d.beams) for (double[] q : b.poly) w = Math.max(w, q[0]);
        return w;
    }

    /** Escala y origen de la vista de lado: {sc, ox, oy}. */
    private static float[] sideTf(StraightStair.Data d, float l, float t, float r, float b) {
        double w = sideRun(d);
        double h = d.H + (d.railSides.isEmpty() ? 0.0 : d.railH + 8.0);
        float padL = 62f, padR = 34f, padT = 40f, padB = 46f;
        float sc = (float) Math.min((r - l - padL - padR) / w, (b - t - padT - padB) / h);
        float ox = l + padL + (float) (((r - l - padL - padR) - w * sc) / 2.0);
        float oy = b - padB;
        return new float[]{sc, ox, oy};
    }

    private static void fillPoly(Canvas c, double[][] poly, float ox, float oy, float sc, Paint fill, Paint stroke) {
        Path p = new Path();
        for (int i = 0; i < poly.length; i++) {
            float x = ox + (float) poly[i][0] * sc;
            float y = oy - (float) poly[i][1] * sc;
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        c.drawPath(p, fill);
        c.drawPath(p, stroke);
    }

    /** Vista de lado: piso, zancas, triangulos, peldaños, postes y barandal, con las cotas. */
    private static void drawSide(Canvas c, ProjectModel m, StraightStair.Data d, float l, float t, float r, float b,
                                 Dims dm) {
        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText(d.twoFlights() ? "VISTA DE LADO DESARROLLADA (primer tramo, descanso y segundo tramo en línea)"
                : "VISTA DE LADO (la escalera sube hacia la derecha)", l + 8f, t + 14f, head);
        float[] tf = sideTf(d, l, t, r, b);
        float sc = tf[0], ox = tf[1], oy = tf[2];
        // Piso.
        Paint floor = paint(Color.parseColor("#64748B"), Paint.Style.STROKE, 1.2f);
        c.drawLine(l + 10f, oy, r - 10f, oy, floor);
        Paint hatch = paint(Color.parseColor("#94A3B8"), Paint.Style.STROKE, 0.5f);
        for (float x = l + 14f; x < r - 10f; x += 8f) c.drawLine(x, oy, x - 5f, oy + 5f, hatch);
        // Zancas y triangulos.
        Paint zFill = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);
        Paint tFill = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint zStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 1f);
        for (StraightStair.Beam bm : d.beams) {
            if (bm.poly == null || bm.poly.length < 3) continue;
            if (!d.central() && bm.y0 + bm.y1 < 0) continue; // las dos zancas se ven igual
            fillPoly(c, bm.poly, ox, oy, sc, bm.kind == StraightStair.Beam.TRIANGLE ? tFill : zFill, zStroke);
        }
        // Peldaños (orilla del angulo vista de lado).
        Paint sFill = paint(Color.parseColor("#F59E0B"), Paint.Style.FILL, 1f);
        Paint sStroke = paint(Color.parseColor("#92400E"), Paint.Style.STROKE, 0.7f);
        Paint num = text(Color.parseColor("#0F172A"), 6.5f, true, Paint.Align.CENTER);
        for (int k = 1; k <= d.n; k++) {
            float x0 = ox + (float) d.stepX(k) * sc;
            float x1 = ox + (float) (d.stepX(k) + d.depthOf(k)) * sc;
            float y0 = oy - (float) d.stepZ(k) * sc;
            float y1 = oy - (float) (d.stepZ(k) - d.stepEdge) * sc;
            c.drawRect(x0, y0, x1, y1, sFill);
            c.drawRect(x0, y0, x1, y1, sStroke);
            if (k == d.landK) {
                c.drawText("DESCANSO", (x0 + x1) / 2f, y0 - 2f, num);
            } else if (dm.full && (d.n <= 14 || k == 1 || k == d.n || k % 2 == 1)) {
                c.drawText(String.valueOf(k), (x0 + x1) / 2f, y0 - 2f, num);
            }
        }

        // Postes (anclaje, verticales, horizontales, barandal), placas, barandas y pasamanos vistos de lado.
        Paint pFill = paint(Color.parseColor("#BAE6FD"), Paint.Style.FILL, 1f);
        Paint rFill = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint plFill = paint(Color.parseColor("#64748B"), Paint.Style.FILL, 1f);
        Paint pStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 0.5f);
        // Puertas de la escalera: marco, relleno, bisagras y chapa.
        Paint dFill = paint(Color.parseColor("#93C5FD"), Paint.Style.FILL, 1f);
        Paint diFill = paint(Color.parseColor("#FDE68A"), Paint.Style.FILL, 1f);
        Paint dhFill = paint(Color.parseColor("#334155"), Paint.Style.FILL, 1f);
        for (StraightStair.Solid so : d.solids) {
            Paint f = so.kind == StraightStair.K_PLATE ? plFill : so.kind == StraightStair.K_RPOST ? rFill : pFill;
            if (so.kind == StraightStair.K_DOOR) f = dFill;
            else if (so.kind == StraightStair.K_DINF) f = diFill;
            else if (so.kind == StraightStair.K_DHINGE || so.kind == StraightStair.K_DLOCK) f = dhFill;
            fillPoly(c, so.side2, ox, oy, sc, f, pStroke);
        }
        for (StraightStair.Sweep sw : d.sweeps) {
            Paint ln = paint(Color.parseColor(sw.kind == StraightStair.K_HAND ? "#475569" : "#94A3B8"),
                    Paint.Style.STROKE, Math.max(0.8f, (float) sw.v * sc));
            ln.setStrokeCap(Paint.Cap.ROUND);
            Path p = new Path();
            for (int i = 0; i < sw.pts.size(); i++) {
                float x = ox + (float) sw.pts.get(i)[1] * sc;
                float y = oy - (float) sw.pts.get(i)[2] * sc;
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            c.drawPath(p, ln);
        }

        Paint dim = paint(DIM, Paint.Style.STROKE, 0.6f);
        Paint dimT = text(DIM, 7.5f, true, Paint.Align.CENTER);
        float xFront = ox;
        float xBack = ox + (float) d.run * sc;
        float yTop = oy - (float) d.H * sc;
        // Altura total (a la izquierda) y largo en planta (abajo).
        if (dm.on(D_HEIGHT)) {
            dimV(c, l + 26f, oy, yTop, "Altura " + len(m, d.H), dim, dimT);
            c.drawLine(l + 22f, yTop, ox + (float) d.stepX(d.n) * sc, yTop, dim);
            dm.mark(D_HEIGHT, 0, l + 23f, (oy + yTop) / 2f);
        }
        if (dm.on(D_RUN)) {
            dimH(c, xFront, xBack, oy + 24f, (d.twoFlights() ? "Desarrollo (tramos y descanso en línea) " : "Largo en planta ")
                    + len(m, d.run), dim, dimT);
            dm.mark(D_RUN, 0, (xFront + xBack) / 2f, oy + 21f);
        }
        if (!dm.full) return;
        // Sube y avanza (entre el primer y el segundo peldaño).
        if (d.n >= 2 && dm.on(D_GOING)) {
            float xa = ox + (float) d.stepX(1) * sc;
            float xb = ox + (float) d.stepX(2) * sc;
            float ya = oy - (float) d.stepZ(1) * sc;
            float yb = oy - (float) d.stepZ(2) * sc;
            dimH(c, xa, xb, yb - 16f, "Avanza " + len(m, d.going), dim, dimT);
            c.drawLine(xa, ya, xa, yb - 20f, dim);
            c.drawLine(xb, yb, xb, yb - 20f, dim);
            dm.mark(D_GOING, 0, (xa + xb) / 2f, yb - 19f);
        }
        float y1s = oy - (float) d.stepZ(1) * sc;
        if (dm.on(D_RISE)) {
            dimV(c, xFront - 12f, oy, y1s, "Sube " + len(m, d.rise), dim, dimT);
            dm.mark(D_RISE, 0, xFront - 15f, (oy + y1s) / 2f);
        }
        // Altura de peldaños sueltos (los que se agregaron tocando el peldaño).
        if (dm.list != null) {
            for (int[] q : dm.list) {
                if (q[0] != D_STEP_H || q[1] < 1 || q[1] > d.n) continue;
                int k = q[1];
                float xk = ox + (float) d.stepX(k) * sc - 5f;
                float yk = oy - (float) d.stepZ(k) * sc;
                dimV(c, xk, oy, yk, "Peldaño " + k + ": " + len(m, d.stepZ(k)), dim, dimT);
                dm.mark(D_STEP_H, k, xk - 3f, (oy + yk) / 2f);
            }
        }
        if (!d.railSides.isEmpty() && d.n >= 3 && dm.on(D_RAIL)) {
            // Altura del pasamanos: de la cara de un peldaño a la parte de arriba del pasamanos.
            int k = Math.max(2, d.n / 2);
            float xk = ox + (float) (d.stepX(k) + d.stepDepth / 2.0) * sc;
            float yk = oy - (float) d.stepZ(k) * sc;
            float yh = oy - (float) (d.stepZ(k) + d.railH) * sc;
            float xd = xk - (float) d.stepDepth * sc * 0.5f - 10f;
            dimV(c, xd, yk, yh, "Pasamanos " + len(m, d.railH), dim, dimT);
            dm.mark(D_RAIL, 0, xd - 3f, (yk + yh) / 2f);
        }
        // Descanso: su altura desde el piso y su largo.
        if (d.twoFlights() && dm.on(D_LAND)) {
            float xd = ox + (float) d.stepX(d.landK) * sc - 4f;
            float yd = oy - (float) d.landZ * sc;
            dimV(c, xd, oy, yd, "Descanso " + len(m, d.landZ), dim, dimT);
            dm.mark(D_LAND, 0, xd - 3f, (oy + yd) / 2f);
        }
        // Triangulo de un peldaño de en medio: su alto al frente y su largo.
        if (d.triCount > 0 && dm.on(D_TRI)) {
            int k = Math.max(1, Math.min(d.n, (d.n + 1) / 2 + 1));
            float xf = ox + (float) d.stepX(k) * sc;
            float xb2 = ox + (float) (d.stepX(k) + d.triLen) * sc;
            float yu = oy - (float) d.stepUnder(k) * sc;
            float yl = oy - (float) (d.stepUnder(k) - d.triFront) * sc;
            Paint small = text(DIM, 6.5f, true, Paint.Align.CENTER);
            dimV(c, xf - 4f, yu, yl, "Triáng. " + len(m, d.triFront), dim, small);
            dimH(c, xf, xb2, yl + 9f, len(m, d.triLen), dim, small);
            dm.mark(D_TRI, 0, xf - 7f, (yu + yl) / 2f);
        }
        // Zanca quebrada: largo de la parte vertical y de la horizontal (por la cara de afuera).
        if (d.layout == 3 && d.bentV > 0.0 && dm.on(D_BENT)) {
            float xv = ox + (float) d.stepDepth * sc;
            float yv = oy - (float) d.bentV * sc;
            dimV(c, xv - 5f, oy, yv, "Vert. " + len(m, d.bentV), dim, dimT);
            float xh0 = ox + (float) d.run * sc;
            float xh1 = ox + (float) (d.run + d.bentH) * sc;
            float yh = oy - (float) d.stepUnder(d.n) * sc;
            dimH(c, xh0, xh1, yh - 10f, "Horiz. " + len(m, d.bentH), dim, dimT);
            dm.mark(D_BENT, 0, (xh0 + xh1) / 2f, yh - 13f);
        }
        // Largo de la zanca (parte inclinada; paralela a su orilla de abajo) y la inclinacion.
        if (d.poly != null && d.poly.length >= 3) {
            double cosA = Math.cos(Math.toRadians(d.angleDeg));
            double sinA = Math.sin(Math.toRadians(d.angleDeg));
            double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            double[] pl = null, ph = null;
            for (double[] q : d.poly) {
                double sAx = q[0] * cosA + q[1] * sinA;
                if (sAx < lo) {
                    lo = sAx;
                    pl = q;
                }
                if (sAx > hi) {
                    hi = sAx;
                    ph = q;
                }
            }
            if (dm.on(D_STRINGER)) {
                // Se dibuja abajo de la zanca: proyecciones de los extremos sobre la orilla de abajo.
                double z0 = d.zc0 - d.hv;
                double ax = (pl[0] * cosA + (pl[1] - z0) * sinA) * cosA;
                double bx = (ph[0] * cosA + (ph[1] - z0) * sinA) * cosA;
                float px1 = ox + (float) ax * sc, py1 = oy - (float) (z0 + ax * d.tanA) * sc;
                float px2 = ox + (float) bx * sc, py2 = oy - (float) (z0 + bx * d.tanA) * sc;
                String what = d.layout == 0 ? "Largo de cada zanca " : d.layout == 3 ? "Parte inclinada " : d.central()
                        ? "Largo de la zanca " : "Largo de cada zanca ";
                dimSlant(c, px1, py1, px2, py2, -18f, what + len(m, d.stringerLen), dim, dimT);
                float dx = px2 - px1, dy = py2 - py1;
                float ll = (float) Math.max(1.0, Math.hypot(dx, dy));
                dm.mark(D_STRINGER, 0, (px1 + px2) / 2f - dy / ll * 18f, (py1 + py2) / 2f + dx / ll * 18f);
            }
            if (dm.on(D_ANGLE)) {
                Paint angT = text(DIM, 8f, true, Paint.Align.LEFT);
                c.drawText(String.format(Locale.US, "Inclinación %.0f°", d.angleDeg), xBack - 70f, oy - 8f, angT);
                dm.mark(D_ANGLE, 0, xBack - 40f, oy - 11f);
            }
        }
    }

    /** Escala y origen de la planta: {sc, x de pantalla del A minimo, y de pantalla del X minimo}, y los limites. */
    private static float[] planTf(StraightStair.Data d, float l, float t, float r, float b) {
        double[] bb = StraightStair.planBounds(d);
        double runW = bb[3] - bb[2];
        double runH = bb[1] - bb[0];
        float padL = 40f, padR = 30f, padT = 44f, padB = 40f;
        float sc = (float) Math.min((r - l - padL - padR) / runW, (b - t - padT - padB) / runH);
        float ox = l + padL + (float) ((r - l - padL - padR) - runW * sc) / 2f;
        float oy = b - padB;
        return new float[]{sc, ox, oy, (float) bb[0], (float) bb[1], (float) bb[2], (float) bb[3]};
    }

    /** Punto del tramo seg (avance X, a lo ancho x) en la planta de la hoja. */
    private static float[] pp(StraightStair.Data d, float[] tf, int seg, double X, double x) {
        double[] p = StraightStair.toPlan(d, seg, X, x);
        return new float[]{tf[1] + (float) (p[1] - tf[5]) * tf[0], tf[2] - (float) (p[0] - tf[3]) * tf[0]};
    }

    /** Rectangulo (avance X0..X1, a lo ancho x0..x1) del tramo seg en la planta. */
    private static Path rectPath(StraightStair.Data d, float[] tf, int seg, double X0, double X1, double x0, double x1) {
        float[][] q = {pp(d, tf, seg, X0, x0), pp(d, tf, seg, X1, x0), pp(d, tf, seg, X1, x1), pp(d, tf, seg, X0, x1)};
        Path p = new Path();
        p.moveTo(q[0][0], q[0][1]);
        for (int i = 1; i < 4; i++) p.lineTo(q[i][0], q[i][1]);
        p.close();
        return p;
    }

    /** Planta: zancas, peldaños, descanso, postes y barandal. */
    private static void drawPlan(Canvas c, ProjectModel m, StraightStair.Data d, float l, float t, float r, float b,
                                 Dims dm) {
        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText("PLANTA (vista desde arriba)", l + 8f, t + 14f, head);
        float[] tf = planTf(d, l, t, r, b);
        float sc = tf[0];
        Paint zFill = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);
        Paint zStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 0.8f);
        Paint hidden = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 0.7f);
        hidden.setPathEffect(new android.graphics.DashPathEffect(new float[]{3f, 2f}, 0f));
        List<Path> beamPaths = new ArrayList<>();
        for (StraightStair.Beam bm : d.beams) {
            if (bm.kind != StraightStair.Beam.STRINGER) continue;
            double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            for (double[] q : bm.poly) {
                lo = Math.min(lo, q[0]);
                hi = Math.max(hi, q[0]);
            }
            beamPaths.add(rectPath(d, tf, bm.seg, lo, hi, bm.y0, bm.y1));
        }
        if (!d.onTop()) {
            for (Path p : beamPaths) {
                c.drawPath(p, zFill);
                c.drawPath(p, zStroke);
            }
        }
        Paint sFill = paint(Color.parseColor("#FDE68A"), Paint.Style.FILL, 1f);
        Paint sStroke = paint(Color.parseColor("#92400E"), Paint.Style.STROKE, 0.6f);
        for (int k = 1; k <= d.n; k++) {
            if (k == d.landK) continue;
            Path p = rectPath(d, tf, d.segOf(k), d.stepX(k), d.stepX(k) + d.stepDepth, -d.stepLen / 2.0, d.stepLen / 2.0);
            c.drawPath(p, sFill);
            c.drawPath(p, sStroke);
        }
        if (d.landRect != null) {
            Paint lFill = paint(Color.parseColor("#FEF3C7"), Paint.Style.FILL, 1f);
            Path p = rectPath(d, tf, 1, d.landRect[0], d.landRect[1], d.landRect[2], d.landRect[3]);
            c.drawPath(p, lFill);
            c.drawPath(p, sStroke);
            Paint lt = text(Color.parseColor("#92400E"), 7f, true, Paint.Align.CENTER);
            float[] cc = pp(d, tf, 1, (d.landRect[0] + d.landRect[1]) / 2.0, (d.landRect[2] + d.landRect[3]) / 2.0);
            c.drawText("DESCANSO", cc[0], cc[1] + 2f, lt);
        }
        // Peldaños encima de las zancas: la zanca se ve punteada (va por debajo).
        if (d.onTop()) {
            for (Path p : beamPaths) c.drawPath(p, hidden);
        }
        // Postes que bajan al piso o salen a la pared, y barandal, vistos desde arriba.
        Paint pFill = paint(Color.parseColor("#0EA5E9"), Paint.Style.FILL, 1f);
        Paint plFill = paint(Color.parseColor("#64748B"), Paint.Style.FILL, 1f);
        for (StraightStair.Solid so : d.solids) {
            boolean hp = so.kind == StraightStair.K_HPOST;
            boolean wallPlate = so.kind == StraightStair.K_PLATE && so.side2[0][1] - (so.seg == 2 ? d.landZ : 0.0) > 0.5
                    && so.side2[0][1] > 0.5;
            if (so.kind != StraightStair.K_ANCHOR && so.kind != StraightStair.K_VPOST && so.kind != StraightStair.K_LPOST
                    && !hp && !wallPlate) continue;
            double xa = Double.MAX_VALUE, xb = -Double.MAX_VALUE;
            for (double[] q : so.side2) {
                xa = Math.min(xa, q[0]);
                xb = Math.max(xb, q[0]);
            }
            c.drawPath(rectPath(d, tf, so.seg, xa, xb, so.x0, so.x1), wallPlate ? plFill : pFill);
        }
        // Puertas de la escalera vistas desde arriba (marco, relleno y bisagras).
        Paint dpF = paint(Color.parseColor("#2563EB"), Paint.Style.FILL, 1f);
        Paint dpI = paint(Color.parseColor("#D97706"), Paint.Style.FILL, 1f);
        Paint dpH = paint(Color.parseColor("#0F172A"), Paint.Style.FILL, 1f);
        for (StraightStair.Solid so : d.solids) {
            if (!StraightStair.doorKind(so.kind) || so.kind == StraightStair.K_DLOCK) continue;
            double xa = Double.MAX_VALUE, xb = -Double.MAX_VALUE;
            for (double[] q : so.side2) {
                xa = Math.min(xa, q[0]);
                xb = Math.max(xb, q[0]);
            }
            c.drawPath(rectPath(d, tf, so.seg, xa, xb, so.x0, so.x1),
                    so.kind == StraightStair.K_DOOR ? dpF : so.kind == StraightStair.K_DINF ? dpI : dpH);
        }
        Paint railP = paint(Color.parseColor("#475569"), Paint.Style.STROKE, 1.6f);
        for (StraightStair.Sweep sw : d.sweeps) {
            if (sw.kind != StraightStair.K_HAND) continue;
            for (int i = 0; i + 1 < sw.pts.size(); i++) {
                double[] a = sw.pts.get(i);
                double[] q = sw.pts.get(i + 1);
                float[] pa = pp(d, tf, sw.seg, a[1], a[0]);
                float[] pb = pp(d, tf, sw.seg, q[1], q[0]);
                c.drawLine(pa[0], pa[1], pb[0], pb[1], railP);
            }
        }
        Paint arrow = text(Color.parseColor("#334155"), 7f, true, Paint.Align.CENTER);
        float[] ar = pp(d, tf, 0, 0.0, 0.0);
        c.drawText("SUBE ↑", ar[0], ar[1] + 10f, arrow);
        Paint dim = paint(DIM, Paint.Style.STROKE, 0.6f);
        Paint dimT = text(DIM, 7.5f, true, Paint.Align.CENTER);
        float xL = tf[1], xR = tf[1] + (tf[6] - tf[5]) * sc;
        float yB = tf[2], yT = tf[2] - (tf[4] - tf[3]) * sc;
        if (d.twoFlights()) {
            // Dos tramos: medidas de todo lo que ocupa en planta.
            if (dm.on(D_P_WIDTH)) {
                dimH(c, xL, xR, yB + 26f, "Ancho total " + len(m, tf[6] - tf[5]), dim, dimT);
                dm.mark(D_P_WIDTH, 0, (xL + xR) / 2f, yB + 23f);
            }
            if (dm.on(D_P_LEN)) {
                dimV(c, xL - 14f, yB, yT, "Largo total " + len(m, tf[4] - tf[3]), dim, dimT);
                dm.mark(D_P_LEN, 0, xL - 17f, (yB + yT) / 2f);
            }
            if (!dm.full) return;
            if (dm.on(D_P_STEP)) {
                float[] a = pp(d, tf, 1, d.landRect[1], d.landRect[2]);
                float[] q = pp(d, tf, 1, d.landRect[1], d.landRect[3]);
                dimH(c, a[0], q[0], yT - 8f, "Descanso " + len(m, d.landRect[3] - d.landRect[2]) + " x "
                        + len(m, d.landRect[1] - d.landRect[0]), dim, dimT);
                dm.mark(D_P_STEP, 0, (a[0] + q[0]) / 2f, yT - 11f);
            }
            if (dm.on(D_P_TREAD)) {
                float y1 = tf[2] - (float) (d.stepX(1) - tf[3]) * sc;
                float y0 = tf[2] - (float) (d.stepX(1) + d.stepDepth - tf[3]) * sc;
                dimV(c, xR + 14f, y1, y0, "Huella " + len(m, d.stepDepth), dim, dimT);
                dm.mark(D_P_TREAD, 0, xR + 11f, (y0 + y1) / 2f);
            }
            return;
        }
        float[] w0 = pp(d, tf, 0, 0.0, -d.W / 2.0);
        float[] w1 = pp(d, tf, 0, 0.0, d.W / 2.0);
        float yTop = tf[2] - (float) (d.run - tf[3]) * sc;
        if (dm.on(D_P_WIDTH)) {
            dimH(c, w0[0], w1[0], yB + 26f, "Ancho " + len(m, d.W), dim, dimT);
            dm.mark(D_P_WIDTH, 0, (w0[0] + w1[0]) / 2f, yB + 23f);
        }
        if (dm.on(D_P_LEN)) {
            dimV(c, xL - 14f, tf[2] - (float) (0.0 - tf[3]) * sc, yTop, "Largo " + len(m, d.run), dim, dimT);
            dm.mark(D_P_LEN, 0, xL - 17f, (yB + yTop) / 2f);
        }
        if (!dm.full) return;
        // Largo del peldaño (arriba de la escalera) y huella (del ultimo peldaño, a la derecha).
        if (dm.on(D_P_STEP)) {
            float[] s0 = pp(d, tf, 0, d.run, -d.stepLen / 2.0);
            float[] s1 = pp(d, tf, 0, d.run, d.stepLen / 2.0);
            dimH(c, s0[0], s1[0], yTop - 8f, "Peldaño " + len(m, d.stepLen), dim, dimT);
            dm.mark(D_P_STEP, 0, (s0[0] + s1[0]) / 2f, yTop - 11f);
        }
        if (dm.on(D_P_TREAD)) {
            float y1 = tf[2] - (float) (d.stepX(d.n) - tf[3]) * sc;
            float y0 = tf[2] - (float) (d.stepX(d.n) + d.stepDepth - tf[3]) * sc;
            dimV(c, xR + 14f, y1, y0, "Huella " + len(m, d.stepDepth), dim, dimT);
            dm.mark(D_P_TREAD, 0, xR + 11f, (y0 + y1) / 2f);
        }
    }

    /**
     * Que cota agrega un toque en la hoja (coordenadas del PDF). Vista de lado: debajo del piso = largo en planta,
     * orilla izquierda = altura, un peldaño = su altura (el 1o = sube, el 2o = avanza, el ultimo = altura), la zanca =
     * su largo, un triangulo = sus medidas, el pasamanos = su altura, la esquina de abajo a la derecha = inclinacion.
     * Planta: abajo = ancho, izquierda = largo, derecha = huella, arriba = largo del peldaño. null = nada util.
     */
    static int[] pickDim(ProjectModel m, float px, float py) {
        StraightStair.Data d = m.straightData;
        if (d == null) return null;
        if (px >= PLAN_L && px <= PLAN_R && py >= PLAN_T && py <= PLAN_B) {
            float[] tf = planTf(d, PLAN_L, PLAN_T, PLAN_R, PLAN_B);
            float sc = tf[0];
            float xL = tf[1], xR = tf[1] + (tf[6] - tf[5]) * sc;
            float yB = tf[2], yT = tf[2] - (tf[4] - tf[3]) * sc;
            if (py > yB + 2f) return new int[]{D_P_WIDTH, 0};
            if (py < yT) return new int[]{D_P_STEP, 0};
            if (px < xL) return new int[]{D_P_LEN, 0};
            if (px > xR) return new int[]{D_P_TREAD, 0};
            return null;
        }
        if (px < SIDE_L || px > SIDE_R || py < SIDE_T || py > SIDE_B) return null;
        float[] tf = sideTf(d, SIDE_L, SIDE_T, SIDE_R, SIDE_B);
        float sc = tf[0], ox = tf[1], oy = tf[2];
        double X = (px - ox) / sc;
        double Z = (oy - py) / sc;
        if (py > oy + 2f) return new int[]{D_RUN, 0};
        if (px < SIDE_L + 40f) return new int[]{D_HEIGHT, 0};
        float xBack = ox + (float) d.run * sc;
        if (px > xBack - 80f && py > oy - 22f && X > d.run * 0.7) return new int[]{D_ANGLE, 0};
        // Peldaños.
        double tol = 5.0 / sc;
        for (int k = 1; k <= d.n; k++) {
            double x0 = d.stepX(k) - tol, x1 = d.stepX(k) + d.depthOf(k) + tol;
            double z0 = d.stepUnder(k) - tol, z1 = d.stepZ(k) + tol;
            if (X >= x0 && X <= x1 && Z >= z0 && Z <= z1) {
                if (k == d.landK) return new int[]{D_LAND, 0};
                if (k == 1) return new int[]{D_RISE, 0};
                if (k == d.n) return new int[]{D_HEIGHT, 0};
                if (k == 2 && indexOf(m.pdfOvDims, D_GOING, 0) < 0) return new int[]{D_GOING, 0};
                return new int[]{D_STEP_H, k};
            }
        }
        // Pasamanos.
        for (StraightStair.Sweep sw : d.sweeps) {
            if (sw.kind != StraightStair.K_HAND) continue;
            for (int i = 0; i + 1 < sw.pts.size(); i++) {
                double[] a = sw.pts.get(i);
                double[] q = sw.pts.get(i + 1);
                if (segDist(X, Z, a[1], a[2], q[1], q[2]) * sc < 8.0) return new int[]{D_RAIL, 0};
            }
        }
        // Triangulos y zanca.
        for (StraightStair.Beam bm : d.beams) {
            if (!inside(bm.poly, X, Z)) continue;
            if (bm.kind == StraightStair.Beam.TRIANGLE) return new int[]{D_TRI, 0};
            if (d.layout == 3 && Math.abs(bm.axisDeg - d.angleDeg) > 1.0) return new int[]{D_BENT, 0};
            return new int[]{D_STRINGER, 0};
        }
        if (px < ox) return new int[]{D_RISE, 0};
        return null;
    }

    private static double segDist(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double l2 = dx * dx + dy * dy;
        double t = l2 < 1e-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((x - ax) * dx + (y - ay) * dy) / l2));
        return Math.hypot(x - (ax + t * dx), y - (ay + t * dy));
    }

    private static boolean inside(double[][] poly, double x, double y) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            double xi = poly[i][0], yi = poly[i][1], xj = poly[j][0], yj = poly[j][1];
            if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) in = !in;
        }
        return in;
    }

    /** Datos de la escalera y trazo de los peldaños sobre la zanca. */
    private static void drawData(Canvas c, ProjectModel m, StraightStair.Data d, float l, float t, float r, float b,
                                 boolean full, List<String> rest) {
        Paint hp = text(Color.BLACK, 10f, true, Paint.Align.LEFT);
        Paint bp = text(Color.DKGRAY, 7.8f, false, Paint.Align.LEFT);
        Paint vp = text(Color.parseColor("#0B5394"), 7.8f, true, Paint.Align.LEFT);
        float y = t + 16f;
        c.drawText("DATOS DE LA ESCALERA", l + 8f, y, hp);
        y += 13f;
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"Acomodo", StraightStair.layoutName(d)});
        if (d.twoFlights()) {
            rows.add(new String[]{"Tramos", StraightStair.FLIGHT_OPTIONS[d.flights].replace("Dos tramos con descanso ", "Dos tramos ")});
            rows.add(new String[]{"Peldaños", (d.landK - 1) + " + descanso + " + (d.n - d.landK)});
            rows.add(new String[]{"Descanso (ancho x fondo)", len(m, d.landRect[3] - d.landRect[2]) + " x "
                    + len(m, d.landRect[1] - d.landRect[0]) + ", a " + len(m, d.landZ)});
        } else {
            rows.add(new String[]{"Peldaños", String.valueOf(d.n)});
        }
        rows.add(new String[]{"Altura (al último peldaño)", len(m, d.H)});
        rows.add(new String[]{"Inclinación", String.format(Locale.US, "%.0f°", d.angleDeg)});
        if (!d.twoFlights()) rows.add(new String[]{"Largo en planta", len(m, d.run)});
        rows.add(new String[]{"Ancho total", len(m, d.W)});
        if (full) {
            rows.add(new String[]{"Sube cada escalón", len(m, d.rise)});
            rows.add(new String[]{"Avance entre peldaños", len(m, d.going)});
            rows.add(new String[]{"Peldaño (largo x huella)", len(m, d.stepLen) + " x " + len(m, d.stepDepth)});
            rows.add(new String[]{m.helAngleInverted ? "Ángulo invertido" : "Ángulo (cara ancha arriba)",
                    String.format(Locale.US, "%s x %s, grosor %s", len(m, m.helFlangeCm), len(m, m.helLegCm),
                            len(m, m.helThickCm))});
            rows.add(new String[]{d.central() ? "Zanca central" : "Zancas (2)", StraightStair.stringerName(m)});
            if (d.layout == 3 && d.bentV > 0.0) {
                rows.add(new String[]{"Zanca: vertical / inclinada / horiz.", len(m, d.bentV) + " / " + len(m, d.stringerLen)
                        + " / " + len(m, d.bentH)});
            } else {
                rows.add(new String[]{d.central() ? "Largo de la zanca" : "Largo de cada zanca", len(m, d.stringerLen)
                        + (d.twoFlights() ? " / " + len(m, d.stringerLen2) + " (tramo 2)" : "")});
            }
            if (d.channel && !d.central()) rows.add(new String[]{"Cara larga (alma)", d.webOut ? "Por fuera" : "Por dentro"});
            if (d.triCount > 0) {
                rows.add(new String[]{"Triángulos", d.triCount + " (" + len(m, d.triLen) + " x " + len(m, d.triFront)
                        + " al frente)"});
            }
            rows.add(new String[]{"Libre entre peldaños", len(m, Math.max(0.0, d.rise - d.stepEdge))});
            if (!d.anchorInfo.isEmpty()) {
                rows.add(new String[]{"Postes de anclaje", d.anchorInfo.size() + ", " + m.postProfileName});
            }
            if (!d.vpostInfo.isEmpty()) rows.add(new String[]{"Postes verticales al piso", String.valueOf(d.vpostInfo.size())});
            if (!d.hpostInfo.isEmpty()) {
                rows.add(new String[]{"Postes horizontales a la pared", d.hpostInfo.size() + ", pared a " + len(m, m.stairHPostLenCm)});
            }
            if (!d.railSides.isEmpty()) {
                rows.add(new String[]{"Barandal", d.railSides.size() == 2 ? "Los dos lados"
                        : "Lado " + StraightStair.sideName(d.railSides.get(0))});
                rows.add(new String[]{"Pasamanos (sobre el peldaño)", len(m, d.railH) + ", "
                        + StraightStair.HAND_STYLES[d.railStyle].replaceAll(" \\(.*\\)", "")});
            }
        } else {
            rows.add(new String[]{d.central() ? "Zanca central" : "Zancas", StraightStair.stringerName(m)});
        }
        // Puertas de la escalera (al inicio y / o arriba).
        for (StairDoor.Door dr : d.doors) {
            rows.add(new String[]{dr.name, len(m, dr.width) + " x " + len(m, dr.height) + ", bisagras en " + dr.hingeOn});
        }
        for (String[] rr : rows) {
            vp.setTextSize(7.8f);
            c.drawText(PdfDesignPainter.fit(rr[0] + ":", bp, 112f), l + 8f, y, bp);
            c.drawText(PdfDesignPainter.fitShrink(rr[1], vp, r - l - 128f, 5.5f), l + 122f, y, vp);
            y += 10.5f;
        }
        if (full && d.needH > 0.0) {
            Paint warn = text(Color.parseColor("#B91C1C"), 7f, true, Paint.Align.LEFT);
            c.drawText(PdfDesignPainter.fitShrink(String.format(Locale.US,
                    "Aviso: la zanca no cubre todo el peldaño (ocupa %s de peralte).", len(m, d.needH)),
                    warn, r - l - 16f, 5f), l + 8f, y, warn);
            y += 11f;
        }
        if (!full) return;
        y += 4f;
        c.drawText("TRAZO DE LOS PELDAÑOS", l + 8f, y, hp);
        y += 11f;
        Paint note = text(Color.GRAY, 6.6f, false, Paint.Align.LEFT);
        c.drawText("Altura de la cara de cada peldaño (desde el piso) / frente", l + 8f, y, note);
        y += 8f;
        c.drawText("medido desde el frente del primer peldaño:", l + 8f, y, note);
        y += 10f;
        Paint tp = text(Color.parseColor("#0F172A"), 6.8f, false, Paint.Align.LEFT);
        float colW = (r - l - 12f) / 2f;
        int perCol = (int) Math.max(1, Math.floor((b - 8f - y) / 9f));
        List<String> lines = new ArrayList<>();
        for (int k = 1; k <= d.n; k++) {
            if (k == d.landK) {
                lines.add(String.format(Locale.US, "Descanso: %s / %s", len(m, d.stepZ(k)), len(m, d.stepX(k))));
            } else if (d.twoFlights() && k > d.landK) {
                lines.add(String.format(Locale.US, "%d: %s / %s del descanso", k, len(m, d.stepZ(k)), len(m, d.stepX(k) - d.x2)));
            } else {
                lines.add(String.format(Locale.US, "%d: %s / %s", k, len(m, d.stepZ(k)), len(m, d.stepX(k))));
            }
        }
        for (double[] a : d.anchorInfo) {
            lines.add(String.format(Locale.US, "Anclaje %s: a %s, largo %s", a[0] < 0 ? "izq." : a[0] > 0 ? "der." : "centro",
                    len(m, a[1]), len(m, a[2])));
        }
        for (int[] v : d.vpostInfo) {
            lines.add(String.format(Locale.US, "Vertical %s: peldaño %d", v[0] < 0 ? "izq." : v[0] > 0 ? "der." : "centro", v[1]));
        }
        for (int[] v : d.hpostInfo) {
            lines.add(String.format(Locale.US, "Horizontal %s: peldaño %d", v[0] < 0 ? "izq." : "der.", v[1]));
        }
        for (int k = 1; k <= lines.size(); k++) {
            int col = (k - 1) / perCol;
            if (col > 1) {
                c.drawText("(continúa en la hoja siguiente)", l + 8f, b - 4f, tp);
                rest.addAll(lines.subList(k - 1, lines.size()));
                break;
            }
            int row = (k - 1) % perCol;
            tp.setTextSize(6.8f);
            c.drawText(PdfDesignPainter.fitShrink(lines.get(k - 1), tp, colW - 4f, 5f), l + 8f + col * colW,
                    y + row * 9f, tp);
        }
    }
}
