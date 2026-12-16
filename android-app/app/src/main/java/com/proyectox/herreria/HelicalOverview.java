package com.proyectox.herreria;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.Locale;

/**
 * Vista general de la escalera helicoidal para los PDF (hoja aparte del dibujo del peldaño):
 * planta (vista aerea) con todos los peldaños y alzado (vista de lado) con alturas, mas el cuadro de datos.
 * Solo lleva cotas horizontales y verticales y los datos de la escalera completa; lo del peldaño va en su propio dibujo.
 */
final class HelicalOverview {

    private HelicalOverview() {
    }

    /** Pasa un punto del peldaño (x ancho, y hacia afuera) a planta (X, Z) girado phi radianes (igual que la vista 3D). */
    private static double[] toPlan(double x, double y, double phi) {
        double sp = Math.sin(phi);
        double cp = Math.cos(phi);
        return new double[]{x * sp + y * cp, -x * cp + y * sp};
    }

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

    private static final int DIM = Color.parseColor("#B91C1C");

    private static void dimH(Canvas c, float x1, float x2, float y, String txt, Paint dim, Paint dimT) {
        c.drawLine(x1, y - 4f, x1, y + 4f, dim);
        c.drawLine(x2, y - 4f, x2, y + 4f, dim);
        c.drawLine(x1, y, x2, y, dim);
        c.drawLine(x1, y, x1 + 5f, y - 2f, dim);
        c.drawLine(x1, y, x1 + 5f, y + 2f, dim);
        c.drawLine(x2, y, x2 - 5f, y - 2f, dim);
        c.drawLine(x2, y, x2 - 5f, y + 2f, dim);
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

    /** Hoja completa: marco, titulo, planta, alzado y cuadro de datos. */
    static void drawPage(Canvas c, ProjectModel m, String title) {
        Paint border = paint(Color.BLACK, Paint.Style.STROKE, 1.5f);
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 60, border);
        Paint titleP = text(Color.BLACK, 13f, true, Paint.Align.LEFT);
        c.drawText(PdfDesignPainter.fit(title, titleP, 540f), 34f, 47f, titleP);

        // Planta (vista aerea) a la izquierda, alzado a la derecha.
        c.drawRect(34, 70, 354, 440, border);
        c.drawRect(362, 70, 578, 756, border);
        drawPlan(c, m, 34, 70, 354, 440);
        drawElevation(c, m, 362, 70, 578, 756);

        // Cuadro de datos.
        c.drawRect(34, 450, 354, 756, border);
        Paint hp = text(Color.BLACK, 10f, true, Paint.Align.LEFT);
        Paint bp = text(Color.DKGRAY, 8.6f, false, Paint.Align.LEFT);
        Paint vp = text(Color.parseColor("#0B5394"), 8.6f, true, Paint.Align.LEFT);
        float y = 468f;
        c.drawText("DATOS DE LA ESCALERA", 42f, y, hp);
        y += 15f;
        String[][] rows = new String[][]{
                {"Cantidad de peldaños", String.valueOf(m.helSteps)},
                {"Altura de cada escalón", len(m, m.helRiseCm)},
                {"Altura al último peldaño", len(m, m.helSteps * m.helRiseCm)},
                {"Giro de cada peldaño", String.format(Locale.US, "%.1f°", m.helStepAngleDeg)},
                {"Giro total", String.format(Locale.US, "%.1f°", m.helStepAngleDeg * m.helSteps)},
                {"Diámetro visto desde arriba", len(m, m.helDiamCm)},
                {"Parte más ancha del peldaño", len(m, m.helTreadWideCm)},
                {"Poste central (tubo 4\" ced. 40)", len(m, m.helPoleLenCm)},
                {"Ø exterior del tubo", len(m, GeometryEngine.HEL_POLE_OD_CM)},
                {"Placa de anclaje", String.format(Locale.US, "%s x %s, espesor %s",
                        len(m, GeometryEngine.HEL_POLE_OD_CM + 2.0 * GeometryEngine.HEL_PLATE_OVERHANG_CM),
                        len(m, GeometryEngine.HEL_POLE_OD_CM + 2.0 * GeometryEngine.HEL_PLATE_OVERHANG_CM),
                        len(m, m.plateThickCm))},
                {"Ángulo del marco (cara ancha arriba)", String.format(Locale.US, "%s x %s, grosor %s",
                        len(m, m.helFlangeCm), len(m, m.helLegCm), len(m, m.helThickCm))},
                {"Altura libre entre peldaños", len(m, Math.max(0.0, m.helRiseCm - m.helLegCm))},
        };
        for (String[] r : rows) {
            c.drawText(PdfDesignPainter.fit(r[0] + ":", bp, 160f), 42f, y, bp);
            c.drawText(PdfDesignPainter.fitShrink(r[1], vp, 144f, 6f), 206f, y, vp);
            y += 14f;
        }
        Paint note = text(Color.GRAY, 7.2f, false, Paint.Align.LEFT);
        y += 6f;
        c.drawText("Todas las alturas se miden desde el piso (parte de abajo de la placa).", 42f, y, note);
        y += 10f;
        c.drawText("El dibujo y la lista de cortes de UN peldaño están en la hoja anterior.", 42f, y, note);
        y += 10f;
        c.drawText("La planta se ve desde arriba; el primer peldaño es el de abajo.", 42f, y, note);
    }

    private static void drawPlan(Canvas c, ProjectModel m, float l, float t, float r, float b) {
        double R = m.helDiamCm / 2.0;
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        double pw = rho + GeometryEngine.HEL_PLATE_OVERHANG_CM;
        float availW = r - l - 70f;
        float availH = b - t - 90f;
        float sc = (float) Math.min(availW / (2.0 * R), availH / (2.0 * R));
        float cx = (l + r) / 2f;
        float cy = t + 24f + (availH + 24f) / 2f + 10f;

        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText("VISTA AÉREA (PLANTA)", l + 8f, t + 14f, head);

        Paint ring = paint(Color.parseColor("#94A3B8"), Paint.Style.STROKE, 0.8f);
        c.drawCircle(cx, cy, (float) R * sc, ring);

        Paint fillA = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint fillB = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);
        Paint stroke = paint(Color.parseColor("#334155"), Paint.Style.STROKE, 0.8f);
        Paint num = text(Color.parseColor("#0F172A"), 7f, true, Paint.Align.CENTER);

        int n = Math.max(1, m.helSteps);
        double theta = Math.toRadians(m.helStepAngleDeg);
        for (int i = 1; i <= n; i++) {
            double phi = Math.toRadians(-90.0) + (i - 1) * theta;
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                if (seg.contour2D == null || seg.contour2D.length < 3) continue;
                Path p = new Path();
                for (int k = 0; k < seg.contour2D.length; k++) {
                    double[] q = toPlan(seg.contour2D[k][0], seg.contour2D[k][1], phi);
                    float px = cx + (float) q[0] * sc;
                    float py = cy + (float) q[1] * sc;
                    if (k == 0) p.moveTo(px, py);
                    else p.lineTo(px, py);
                }
                p.close();
                c.drawPath(p, (i % 2 == 0) ? fillA : fillB);
                c.drawPath(p, stroke);
            }
            double half = Math.toRadians(m.helStepAngleDeg / 2.0);
            double rm = (rho + R * Math.cos(half)) / 2.0 + 2.0;
            double[] q = toPlan(0.0, rm, phi);
            c.drawText(String.valueOf(i), cx + (float) q[0] * sc, cy + (float) q[1] * sc + 2.5f, num);
        }

        // Placa y poste central.
        Paint plate = paint(Color.parseColor("#64748B"), Paint.Style.STROKE, 0.8f);
        plate.setPathEffect(null);
        c.drawRect(cx - (float) pw * sc, cy - (float) pw * sc, cx + (float) pw * sc, cy + (float) pw * sc, plate);
        c.drawCircle(cx, cy, (float) rho * sc, paint(Color.parseColor("#475569"), Paint.Style.FILL, 1f));

        Paint dim = paint(DIM, Paint.Style.STROKE, 0.9f);
        Paint dimT = text(DIM, 8f, true, Paint.Align.CENTER);
        float yd = cy + (float) R * sc + 16f;
        dimH(c, cx - (float) R * sc, cx + (float) R * sc, yd, "Ø " + len(m, m.helDiamCm), dim, dimT);
        // Parte mas ancha del primer peldaño (su borde de adelante).
        double half = Math.toRadians(m.helStepAngleDeg / 2.0);
        double frontW = 2.0 * R * Math.sin(half);
        double yFront = R * Math.cos(half);
        float yf = cy - (float) yFront * sc - 12f;
        dimH(c, cx - (float) (frontW / 2.0) * sc, cx + (float) (frontW / 2.0) * sc, yf, len(m, frontW), dim, dimT);
        Paint small = text(DIM, 7.5f, false, Paint.Align.CENTER);
        c.drawText(String.format(Locale.US, "Giro por peldaño %.1f°  |  %d peldaños", m.helStepAngleDeg, n),
                cx, b - 8f, small);
    }

    private static void drawElevation(Canvas c, ProjectModel m, float l, float t, float r, float b) {
        double R = m.helDiamCm / 2.0;
        double L = m.helPoleLenCm;
        double pt = m.plateThickCm;
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        double pw = rho + GeometryEngine.HEL_PLATE_OVERHANG_CM;
        double rise = m.helRiseCm;
        int n = Math.max(1, m.helSteps);
        double leg = Math.max(m.helLegCm, m.helThickCm);
        double tl = Math.max(0.15, m.helThickCm);

        Paint head = text(Color.BLACK, 9.5f, true, Paint.Align.LEFT);
        c.drawText("VISTA DE LADO (ALZADO)", l + 8f, t + 14f, head);

        float availH = b - t - 70f;
        float availW = r - l - 90f;
        double totalH = pt + L;
        float sc = (float) Math.min(availH / totalH, availW / (2.0 * R));
        float cx = l + 62f + (availW) / 2f + 14f;
        float floor = b - 34f;

        Paint line = paint(Color.parseColor("#334155"), Paint.Style.STROKE, 0.8f);
        Paint steel = paint(Color.parseColor("#94A3B8"), Paint.Style.FILL, 1f);
        Paint poleP = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint fillA = paint(Color.parseColor("#E2E8F0"), Paint.Style.FILL, 1f);
        Paint fillB = paint(Color.parseColor("#CBD5E1"), Paint.Style.FILL, 1f);

        c.drawLine(l + 8f, floor, r - 8f, floor, line);
        // Poste y placa.
        c.drawRect(cx - (float) rho * sc, floor - (float) (pt + L) * sc, cx + (float) rho * sc, floor - (float) pt * sc, poleP);
        c.drawRect(cx - (float) rho * sc, floor - (float) (pt + L) * sc, cx + (float) rho * sc, floor - (float) pt * sc, line);
        c.drawRect(cx - (float) pw * sc, floor - Math.max(1.6f, (float) pt * sc), cx + (float) pw * sc, floor, steel);
        c.drawRect(cx - (float) pw * sc, floor - Math.max(1.6f, (float) pt * sc), cx + (float) pw * sc, floor, line);

        double theta = Math.toRadians(m.helStepAngleDeg);
        float[] topPx = new float[n + 1];
        for (int i = 1; i <= n; i++) {
            double phi = Math.toRadians(-90.0) + (i - 1) * theta;
            double minX = Double.MAX_VALUE;
            double maxX = -Double.MAX_VALUE;
            for (ProjectModel.CutPiece seg : m.outerSegments) {
                if (seg.contour2D == null) continue;
                for (double[] q0 : seg.contour2D) {
                    double[] q = toPlan(q0[0], q0[1], phi);
                    minX = Math.min(minX, q[0]);
                    maxX = Math.max(maxX, q[0]);
                }
            }
            if (minX > maxX) continue;
            double yTop = i * rise;
            float yT = floor - (float) yTop * sc;
            float yB = floor - (float) (yTop - leg) * sc;
            float yF = floor - (float) (yTop - tl) * sc;
            topPx[i] = yT;
            float xl = cx + (float) minX * sc;
            float xr = cx + (float) maxX * sc;
            Paint f = (i % 2 == 0) ? fillA : fillB;
            c.drawRect(xl, yT, xr, Math.max(yB, yT + 1.6f), f);
            c.drawRect(xl, yT, xr, Math.max(yB, yT + 1.6f), line);
            c.drawLine(xl, Math.max(yF, yT + 0.8f), xr, Math.max(yF, yT + 0.8f), line);
        }

        Paint dim = paint(DIM, Paint.Style.STROKE, 0.9f);
        Paint dimT = text(DIM, 8f, true, Paint.Align.CENTER);
        // Altura de cada escalon (entre el primero y el segundo, o entre el piso y el primero si solo hay uno).
        float xd = l + 20f;
        if (n >= 2) {
            dimV(c, xd, topPx[2], topPx[1], len(m, rise), dim, dimT);
        } else {
            dimV(c, xd, topPx[1], floor, len(m, rise), dim, dimT);
        }
        // Altura al ultimo peldaño y largo del poste.
        float xd2 = l + 46f;
        dimV(c, xd2, topPx[n], floor, len(m, n * rise), dim, dimT);
        float xd3 = r - 16f;
        dimV(c, xd3, floor - (float) (pt + L) * sc, floor, len(m, pt + L), dim, dimT);
        dimH(c, cx - (float) R * sc, cx + (float) R * sc, floor + 16f, "Ø " + len(m, m.helDiamCm), dim, dimT);
    }
}
