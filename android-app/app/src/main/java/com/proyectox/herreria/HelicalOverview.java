package com.proyectox.herreria;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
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

    // ------------------------------------------------------------------
    // Cotas de esta hoja (editables en el editor de cotas): {tipo, peldaño}
    // ------------------------------------------------------------------

    /** Planta: diametro visto desde arriba. */
    static final int K_PLAN_DIAM = 0;
    /** Planta: parte mas ancha del primer peldaño. */
    static final int K_PLAN_FRONT = 1;
    /** Alzado: altura de cada escalon. */
    static final int K_EL_RISE = 2;
    /** Alzado: altura al ultimo peldaño. */
    static final int K_EL_TOP = 3;
    /** Alzado: largo del poste (con su placa). */
    static final int K_EL_POLE = 4;
    /** Alzado: diametro. */
    static final int K_EL_DIAM = 5;
    /** Alzado: altura de un peldaño (el que se toco) desde el piso. */
    static final int K_EL_STEP = 6;

    /** Las cotas de siempre (automaticas). */
    static List<int[]> defaultDims() {
        List<int[]> d = new ArrayList<>();
        d.add(new int[]{K_PLAN_DIAM, 0});
        d.add(new int[]{K_PLAN_FRONT, 0});
        d.add(new int[]{K_EL_RISE, 0});
        d.add(new int[]{K_EL_TOP, 0});
        d.add(new int[]{K_EL_POLE, 0});
        d.add(new int[]{K_EL_DIAM, 0});
        return d;
    }

    /** Posicion de la cota (tipo, peldaño) en la lista; -1 si no esta. */
    static int indexOf(List<int[]> dims, int kind, int step) {
        if (dims == null) return -1;
        for (int i = 0; i < dims.size(); i++) {
            int[] d = dims.get(i);
            if (d[0] == kind && (kind != K_EL_STEP || d[1] == step)) return i;
        }
        return -1;
    }

    private static void mark(List<float[]> marks, int idx, float x, float y) {
        if (marks != null && idx >= 0) marks.add(new float[]{idx, x, y});
    }

    /** Recuadros de la planta y del alzado en la hoja. */
    static final float PLAN_L = 34f, PLAN_T = 70f, PLAN_R = 354f, PLAN_B = 440f;
    static final float ELEV_L = 362f, ELEV_T = 70f, ELEV_R = 578f, ELEV_B = 756f;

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

    /** Hoja completa: marco, titulo, planta, alzado y cuadro de datos (con las cotas editadas, si las hay). */
    static void drawPage(Canvas c, ProjectModel m, String title) {
        drawPage(c, m, title, m.pdfOvDims != null ? m.pdfOvDims : defaultDims(), null);
    }

    /** Igual, con la lista de cotas dada; en marks se guarda {indice, x, y} del centro de cada cota dibujada. */
    static void drawPage(Canvas c, ProjectModel m, String title, List<int[]> dims, List<float[]> marks) {
        Paint border = paint(Color.BLACK, Paint.Style.STROKE, 1.5f);
        c.drawRect(24, 24, 588, 768, border);
        c.drawRect(24, 24, 588, 60, border);
        Paint titleP = text(Color.BLACK, 13f, true, Paint.Align.LEFT);
        c.drawText(PdfDesignPainter.fit(title, titleP, 540f), 34f, 47f, titleP);

        // Planta (vista aerea) a la izquierda, alzado a la derecha.
        c.drawRect(34, 70, 354, 440, border);
        c.drawRect(362, 70, 578, 756, border);
        drawPlan(c, m, 34, 70, 354, 440, dims, marks);
        drawElevation(c, m, 362, 70, 578, 756, dims, marks);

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
                {m.helAngleInverted ? "Ángulo invertido (plano abajo)" : "Ángulo del marco (cara ancha arriba)",
                        String.format(Locale.US, "%s x %s, grosor %s",
                        len(m, m.helFlangeCm), len(m, m.helLegCm), len(m, m.helThickCm))},
                {"Frente del peldaño (extremo ancho)", m.helFrontCurved ? "Curva (sigue el diámetro)" : "Recta"},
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

    private static void drawPlan(Canvas c, ProjectModel m, float l, float t, float r, float b,
                                 List<int[]> dims, List<float[]> marks) {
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
        int kd = indexOf(dims, K_PLAN_DIAM, 0);
        if (kd >= 0) {
            dimH(c, cx - (float) R * sc, cx + (float) R * sc, yd, "Ø " + len(m, m.helDiamCm), dim, dimT);
            mark(marks, kd, cx, yd);
        }
        // Parte mas ancha del primer peldaño (su borde de adelante).
        double half = Math.toRadians(m.helStepAngleDeg / 2.0);
        double frontW = 2.0 * R * Math.sin(half);
        double yFront = R * Math.cos(half);
        float yf = cy - (float) yFront * sc - 12f;
        int kf = indexOf(dims, K_PLAN_FRONT, 0);
        if (kf >= 0) {
            dimH(c, cx - (float) (frontW / 2.0) * sc, cx + (float) (frontW / 2.0) * sc, yf, len(m, frontW), dim, dimT);
            mark(marks, kf, cx, yf);
        }
        Paint small = text(DIM, 7.5f, false, Paint.Align.CENTER);
        c.drawText(String.format(Locale.US, "Giro por peldaño %.1f°  |  %d peldaños", m.helStepAngleDeg, n),
                cx, b - 8f, small);
    }

    private static void drawElevation(Canvas c, ProjectModel m, float l, float t, float r, float b,
                                      List<int[]> dims, List<float[]> marks) {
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
        float[] leftPx = new float[n + 1];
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
            // Linea del espesor de la cara plana: arriba (angulo de siempre) o abajo (angulo invertido).
            float yF = floor - (float) (m.helAngleInverted ? (yTop - leg + tl) : (yTop - tl)) * sc;
            topPx[i] = yT;
            float xl = cx + (float) minX * sc;
            leftPx[i] = xl;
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
        int kr = indexOf(dims, K_EL_RISE, 0);
        if (kr >= 0) {
            if (n >= 2) {
                dimV(c, xd, topPx[2], topPx[1], len(m, rise), dim, dimT);
                mark(marks, kr, xd, (topPx[2] + topPx[1]) / 2f);
            } else {
                dimV(c, xd, topPx[1], floor, len(m, rise), dim, dimT);
                mark(marks, kr, xd, (topPx[1] + floor) / 2f);
            }
        }
        // Altura al ultimo peldaño y largo del poste.
        float xd2 = l + 46f;
        int kt = indexOf(dims, K_EL_TOP, 0);
        if (kt >= 0) {
            dimV(c, xd2, topPx[n], floor, len(m, n * rise), dim, dimT);
            mark(marks, kt, xd2, (topPx[n] + floor) / 2f);
        }
        float xd3 = r - 16f;
        int kp = indexOf(dims, K_EL_POLE, 0);
        if (kp >= 0) {
            dimV(c, xd3, floor - (float) (pt + L) * sc, floor, len(m, pt + L), dim, dimT);
            mark(marks, kp, xd3, floor - (float) (pt + L) * sc / 2f);
        }
        int ke = indexOf(dims, K_EL_DIAM, 0);
        if (ke >= 0) {
            dimH(c, cx - (float) R * sc, cx + (float) R * sc, floor + 16f, "Ø " + len(m, m.helDiamCm), dim, dimT);
            mark(marks, ke, cx, floor + 16f);
        }
        // Alturas de peldaños elegidos (desde el piso): cada una junto a la orilla izquierda de su peldaño.
        Paint ext = paint(DIM, Paint.Style.STROKE, 0.4f);
        List<Float> usedX = new ArrayList<>();
        if (dims != null) {
            for (int k = 0; k < dims.size(); k++) {
                int[] d = dims.get(k);
                if (d[0] != K_EL_STEP || d[1] < 1 || d[1] > n) continue;
                float x0 = Math.max(l + 58f, Math.min(r - 28f, leftPx[d[1]] - 4f));
                float xs = x0;
                for (int tryI = 0; tryI < 40; tryI++) {
                    float cand = x0 + ((tryI % 2 == 0) ? -1f : 1f) * 10f * ((tryI + 1) / 2);
                    if (cand < l + 58f || cand > r - 28f) continue;
                    boolean free = true;
                    for (Float u : usedX) {
                        if (Math.abs(u - cand) < 9.5f) free = false;
                    }
                    if (free) {
                        xs = cand;
                        break;
                    }
                }
                usedX.add(xs);
                c.drawLine(leftPx[d[1]], topPx[d[1]], xs, topPx[d[1]], ext);
                dimV(c, xs, topPx[d[1]], floor, len(m, d[1] * rise), dim, dimT);
                mark(marks, k, xs, (topPx[d[1]] + floor) / 2f);
            }
        }
    }

    /**
     * Que cota agrega un toque en la hoja (coordenadas del PDF): planta arriba = ancho del peldaño, planta abajo =
     * diametro; alzado: un peldaño = su altura desde el piso (el ultimo = altura al ultimo peldaño), el poste = su
     * largo, debajo del piso = diametro, la orilla izquierda = altura de cada escalon. null = no se toco nada util.
     */
    static int[] pickDim(ProjectModel m, float px, float py) {
        if (px >= PLAN_L && px <= PLAN_R && py >= PLAN_T && py <= PLAN_B) {
            float availH = PLAN_B - PLAN_T - 90f;
            float cy = PLAN_T + 24f + (availH + 24f) / 2f + 10f;
            return new int[]{py < cy ? K_PLAN_FRONT : K_PLAN_DIAM, 0};
        }
        if (px < ELEV_L || px > ELEV_R || py < ELEV_T || py > ELEV_B) return null;
        float l = ELEV_L, t = ELEV_T, r = ELEV_R, b = ELEV_B;
        double R = m.helDiamCm / 2.0;
        double L = m.helPoleLenCm;
        double pt = m.plateThickCm;
        double rho = GeometryEngine.HEL_POLE_OD_CM / 2.0;
        int n = Math.max(1, m.helSteps);
        double leg = Math.max(m.helLegCm, m.helThickCm);
        float availH = b - t - 70f;
        float availW = r - l - 90f;
        float sc = (float) Math.min(availH / (pt + L), availW / (2.0 * R));
        float cx = l + 62f + (availW) / 2f + 14f;
        float floor = b - 34f;
        if (py > floor + 1f) return new int[]{K_EL_DIAM, 0};
        if (px < l + 34f) return new int[]{K_EL_RISE, 0};
        int best = -1;
        float bestD = Float.MAX_VALUE;
        for (int i = 1; i <= n; i++) {
            float yT = floor - (float) (i * m.helRiseCm) * sc;
            float yB = Math.max(floor - (float) (i * m.helRiseCm - leg) * sc, yT + 1.6f);
            float d = (py < yT) ? (yT - py) : (py > yB ? py - yB : 0f);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        if (best >= 1 && bestD <= 5f && px >= cx - (float) R * sc - 6f && px <= cx + (float) R * sc + 6f) {
            return best == n ? new int[]{K_EL_TOP, 0} : new int[]{K_EL_STEP, best};
        }
        if (Math.abs(px - cx) <= (float) rho * sc + 6f && py >= floor - (float) (pt + L) * sc - 4f) {
            return new int[]{K_EL_POLE, 0};
        }
        if (best >= 1 && bestD <= 14f) {
            return best == n ? new int[]{K_EL_TOP, 0} : new int[]{K_EL_STEP, best};
        }
        return null;
    }
}
