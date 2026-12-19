package com.proyectox.herreria;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Escalera recta con zancas laterales: hoja con la escalera completa (vista de lado con sus cotas, planta, datos y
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

    /**
     * Hoja completa. full = true (taller): todas las cotas para el armado y el trazo de cada peldaño; false
     * (cliente): solo las medidas de afuera (altura, largo en planta y ancho).
     */
    static List<String> drawPage(Canvas c, ProjectModel m, String title, boolean full) {
        StraightStair.Data d = m.straightData;
        Paint border = paint(Color.BLACK, Paint.Style.STROKE, 1.5f);
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 60, border);
        Paint titleP = text(Color.BLACK, 13f, true, Paint.Align.LEFT);
        c.drawText(PdfDesignPainter.fit(title, titleP, 540f), 34f, 47f, titleP);
        List<String> rest = new ArrayList<>();
        if (d == null) return rest;

        c.drawRect(34, 70, 578, 430, border);
        drawSide(c, m, d, 34, 70, 578, 430, full);
        c.drawRect(34, 438, 330, 756, border);
        drawPlan(c, m, d, 34, 438, 330, 756, full);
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

    /** Vista de lado: piso, peldaños y zanca (con sus cortes), con las cotas. */
    private static void drawSide(Canvas c, ProjectModel m, StraightStair.Data d, float l, float t, float r, float b,
                                 boolean full) {
        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText("VISTA DE LADO (la escalera sube hacia la derecha)", l + 8f, t + 14f, head);
        double w = d.run;
        double h = d.H + (d.railSides.isEmpty() ? 0.0 : d.railH + 8.0);
        float padL = 62f, padR = 34f, padT = 40f, padB = 46f;
        float sc = (float) Math.min((r - l - padL - padR) / w, (b - t - padT - padB) / h);
        float ox = l + padL + (float) (((r - l - padL - padR) - w * sc) / 2.0);
        float oy = b - padB;
        // Piso.
        Paint floor = paint(Color.parseColor("#64748B"), Paint.Style.STROKE, 1.2f);
        c.drawLine(l + 10f, oy, r - 10f, oy, floor);
        Paint hatch = paint(Color.parseColor("#94A3B8"), Paint.Style.STROKE, 0.5f);
        for (float x = l + 14f; x < r - 10f; x += 8f) c.drawLine(x, oy, x - 5f, oy + 5f, hatch);
        // Zanca.
        Paint zFill = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);
        Paint zStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 1f);
        if (d.poly != null && d.poly.length >= 3) {
            Path p = new Path();
            for (int i = 0; i < d.poly.length; i++) {
                float x = ox + (float) d.poly[i][0] * sc;
                float y = oy - (float) d.poly[i][1] * sc;
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            p.close();
            c.drawPath(p, zFill);
            c.drawPath(p, zStroke);
        }
        // Peldaños (orilla del angulo vista de lado).
        Paint sFill = paint(Color.parseColor("#F59E0B"), Paint.Style.FILL, 1f);
        Paint sStroke = paint(Color.parseColor("#92400E"), Paint.Style.STROKE, 0.7f);
        Paint num = text(Color.parseColor("#0F172A"), 6.5f, true, Paint.Align.CENTER);
        for (int k = 1; k <= d.n; k++) {
            float x0 = ox + (float) d.stepX(k) * sc;
            float x1 = ox + (float) (d.stepX(k) + d.stepDepth) * sc;
            float y0 = oy - (float) d.stepZ(k) * sc;
            float y1 = oy - (float) (d.stepZ(k) - d.stepEdge) * sc;
            c.drawRect(x0, y0, x1, y1, sFill);
            c.drawRect(x0, y0, x1, y1, sStroke);
            if (full && (d.n <= 14 || k == 1 || k == d.n || k % 2 == 1)) {
                c.drawText(String.valueOf(k), (x0 + x1) / 2f, y0 - 2f, num);
            }
        }

        // Postes (anclaje, verticales, barandal), placas, barandas y pasamanos vistos de lado.
        Paint pFill = paint(Color.parseColor("#BAE6FD"), Paint.Style.FILL, 1f);
        Paint rFill = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint plFill = paint(Color.parseColor("#64748B"), Paint.Style.FILL, 1f);
        Paint pStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 0.5f);
        for (StraightStair.Solid so : d.solids) {
            Path p = new Path();
            for (int i = 0; i < so.side2.length; i++) {
                float x = ox + (float) so.side2[i][0] * sc;
                float y = oy - (float) so.side2[i][1] * sc;
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            p.close();
            c.drawPath(p, so.kind == StraightStair.K_PLATE ? plFill : so.kind == StraightStair.K_RPOST ? rFill : pFill);
            c.drawPath(p, pStroke);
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
        dimV(c, l + 26f, oy, yTop, "Altura " + len(m, d.H), dim, dimT);
        c.drawLine(l + 22f, yTop, ox + (float) d.stepX(d.n) * sc, yTop, dim);
        dimH(c, xFront, xBack, oy + 24f, "Largo en planta " + len(m, d.run), dim, dimT);
        if (!full) return;
        // Sube y avanza (entre el primer y el segundo peldaño).
        if (d.n >= 2) {
            float xa = ox + (float) d.stepX(1) * sc;
            float xb = ox + (float) d.stepX(2) * sc;
            float ya = oy - (float) d.stepZ(1) * sc;
            float yb = oy - (float) d.stepZ(2) * sc;
            dimH(c, xa, xb, yb - 16f, "Avanza " + len(m, d.going), dim, dimT);
            c.drawLine(xa, ya, xa, yb - 20f, dim);
            c.drawLine(xb, yb, xb, yb - 20f, dim);
        }
        float y1s = oy - (float) d.stepZ(1) * sc;
        dimV(c, xFront - 12f, oy, y1s, "Sube " + len(m, d.rise), dim, dimT);
        if (!d.railSides.isEmpty() && d.n >= 3) {
            // Altura del pasamanos: de la cara de un peldaño a la parte de arriba del pasamanos.
            int k = Math.max(2, d.n / 2);
            float xk = ox + (float) (d.stepX(k) + d.stepDepth / 2.0) * sc;
            float yk = oy - (float) d.stepZ(k) * sc;
            float yh = oy - (float) (d.stepZ(k) + d.railH) * sc;
            dimV(c, xk - (float) d.stepDepth * sc * 0.5f - 10f, yk, yh, "Pasamanos " + len(m, d.railH), dim, dimT);
        }
        // Largo de la zanca (paralela a su orilla de abajo) y la inclinacion.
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
            // Se dibuja abajo de la zanca: proyecciones de los extremos sobre la orilla de abajo.
            double z0 = d.zc0 - d.hv;
            double ax = (pl[0] * cosA + (pl[1] - z0) * sinA) * cosA;
            double bx = (ph[0] * cosA + (ph[1] - z0) * sinA) * cosA;
            float px1 = ox + (float) ax * sc, py1 = oy - (float) (z0 + ax * d.tanA) * sc;
            float px2 = ox + (float) bx * sc, py2 = oy - (float) (z0 + bx * d.tanA) * sc;
            dimSlant(c, px1, py1, px2, py2, -18f, "Largo de cada zanca " + len(m, d.stringerLen), dim, dimT);
            Paint angT = text(DIM, 8f, true, Paint.Align.LEFT);
            c.drawText(String.format(Locale.US, "Inclinación %.0f°", d.angleDeg), xBack - 70f, oy - 8f, angT);
        }
    }

    /** Planta: zancas a los lados y los peldaños entre ellas. */
    private static void drawPlan(Canvas c, ProjectModel m, StraightStair.Data d, float l, float t, float r, float b,
                                 boolean full) {
        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText("PLANTA (vista desde arriba)", l + 8f, t + 14f, head);
        double runW = d.W;
        double runH = d.run;
        float padL = 40f, padR = 30f, padT = 44f, padB = 40f;
        float sc = (float) Math.min((r - l - padL - padR) / runW, (b - t - padT - padB) / runH);
        float cx = l + padL + (r - l - padL - padR) / 2f;
        float oy = b - padB;
        float hw = (float) (d.W / 2.0) * sc;
        float bw = (float) d.b * sc;
        Paint zFill = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);
        Paint zStroke = paint(Color.parseColor("#1E293B"), Paint.Style.STROKE, 0.8f);
        float yTop = oy - (float) d.run * sc;
        c.drawRect(cx - hw, yTop, cx - hw + bw, oy, zFill);
        c.drawRect(cx - hw, yTop, cx - hw + bw, oy, zStroke);
        c.drawRect(cx + hw - bw, yTop, cx + hw, oy, zFill);
        c.drawRect(cx + hw - bw, yTop, cx + hw, oy, zStroke);
        Paint sFill = paint(Color.parseColor("#FDE68A"), Paint.Style.FILL, 1f);
        Paint sStroke = paint(Color.parseColor("#92400E"), Paint.Style.STROKE, 0.6f);
        for (int k = 1; k <= d.n; k++) {
            float y0 = oy - (float) (d.stepX(k) + d.stepDepth) * sc;
            float y1 = oy - (float) d.stepX(k) * sc;
            c.drawRect(cx - hw + bw, y0, cx + hw - bw, y1, sFill);
            c.drawRect(cx - hw + bw, y0, cx + hw - bw, y1, sStroke);
        }
        // Postes que llegan al piso y barandal vistos desde arriba.
        Paint pFill = paint(Color.parseColor("#0EA5E9"), Paint.Style.FILL, 1f);
        for (StraightStair.Solid so : d.solids) {
            if (so.kind != StraightStair.K_ANCHOR && so.kind != StraightStair.K_VPOST) continue;
            double xa = so.side2[0][0], xb = so.side2[1][0];
            c.drawRect(cx + (float) so.x0 * sc, oy - (float) Math.max(xa, xb) * sc, cx + (float) so.x1 * sc,
                    oy - (float) Math.min(xa, xb) * sc, pFill);
        }
        Paint railP = paint(Color.parseColor("#475569"), Paint.Style.STROKE, 1.6f);
        for (int sd : d.railSides) {
            float xr = cx + (float) (sd * (d.W / 2.0 - d.b / 2.0)) * sc;
            c.drawLine(xr, oy - (float) (d.stepDepth / 2.0) * sc, xr, oy - (float) (d.stepX(d.n) + d.stepDepth / 2.0) * sc, railP);
        }
        Paint arrow = text(Color.parseColor("#334155"), 7f, true, Paint.Align.CENTER);
        c.drawText("SUBE ↑", cx, oy + 10f, arrow);
        Paint dim = paint(DIM, Paint.Style.STROKE, 0.6f);
        Paint dimT = text(DIM, 7.5f, true, Paint.Align.CENTER);
        dimH(c, cx - hw, cx + hw, oy + 26f, "Ancho " + len(m, d.W), dim, dimT);
        dimV(c, cx - hw - 14f, oy, yTop, "Largo " + len(m, d.run), dim, dimT);
        if (!full) return;
        // Largo del peldaño (arriba de la escalera) y huella (del ultimo peldaño, a la derecha).
        dimH(c, cx - hw + bw, cx + hw - bw, yTop - 8f, "Peldaño " + len(m, d.stepLen), dim, dimT);
        float y1 = oy - (float) d.stepX(d.n) * sc;
        float y0 = oy - (float) (d.stepX(d.n) + d.stepDepth) * sc;
        dimV(c, cx + hw + 14f, y1, y0, "Huella " + len(m, d.stepDepth), dim, dimT);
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
        rows.add(new String[]{"Peldaños", String.valueOf(d.n)});
        rows.add(new String[]{"Altura (al último peldaño)", len(m, d.H)});
        rows.add(new String[]{"Inclinación", String.format(Locale.US, "%.0f°", d.angleDeg)});
        rows.add(new String[]{"Largo en planta", len(m, d.run)});
        rows.add(new String[]{"Ancho total", len(m, d.W)});
        if (full) {
            rows.add(new String[]{"Sube cada escalón", len(m, d.rise)});
            rows.add(new String[]{"Avance entre peldaños", len(m, d.going)});
            rows.add(new String[]{"Peldaño (largo x huella)", len(m, d.stepLen) + " x " + len(m, d.stepDepth)});
            rows.add(new String[]{m.helAngleInverted ? "Ángulo invertido" : "Ángulo (cara ancha arriba)",
                    String.format(Locale.US, "%s x %s, grosor %s", len(m, m.helFlangeCm), len(m, m.helLegCm),
                            len(m, m.helThickCm))});
            rows.add(new String[]{"Zancas (2)", StraightStair.stringerName(m)});
            rows.add(new String[]{"Largo de cada zanca", len(m, d.stringerLen)});
            if (d.channel) rows.add(new String[]{"Cara larga (alma)", d.webOut ? "Por fuera" : "Por dentro"});
            rows.add(new String[]{"Libre entre peldaños", len(m, Math.max(0.0, d.rise - d.stepEdge))});
            if (!d.anchorInfo.isEmpty()) {
                rows.add(new String[]{"Postes de anclaje", d.anchorInfo.size() + ", " + m.postProfileName});
            }
            if (!d.vpostInfo.isEmpty()) rows.add(new String[]{"Postes verticales al piso", String.valueOf(d.vpostInfo.size())});
            if (!d.railSides.isEmpty()) {
                rows.add(new String[]{"Barandal", d.railSides.size() == 2 ? "Los dos lados"
                        : "Lado " + StraightStair.sideName(d.railSides.get(0))});
                rows.add(new String[]{"Pasamanos (sobre el peldaño)", len(m, d.railH) + ", "
                        + StraightStair.HAND_STYLES[d.railStyle].replaceAll(" \\(.*\\)", "")});
            }
        } else {
            rows.add(new String[]{"Zancas", StraightStair.stringerName(m)});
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
            lines.add(String.format(Locale.US, "%d: %s / %s", k, len(m, d.stepZ(k)), len(m, d.stepX(k))));
        }
        for (double[] a : d.anchorInfo) {
            lines.add(String.format(Locale.US, "Anclaje %s: a %s, largo %s", a[0] < 0 ? "izq." : "der.",
                    len(m, a[1]), len(m, a[2])));
        }
        for (int[] v : d.vpostInfo) {
            lines.add(String.format(Locale.US, "Vertical %s: peldaño %d", v[0] < 0 ? "izq." : "der.", v[1]));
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
