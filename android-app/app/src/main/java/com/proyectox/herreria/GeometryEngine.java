package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;

    public static void calculate(ProjectModel m) {
        m.outerSegments.clear();
        m.innerSegments.clear();
        m.cutList.clear();

        m.frameFaceCm = (m.frameEdgeOn ? m.frameSideBIn : m.frameSideAIn) * INCH_TO_CM;
        m.frameDepthCm = (m.frameEdgeOn ? m.frameSideAIn : m.frameSideBIn) * INCH_TO_CM;

        m.infillFaceCm = (m.infillEdgeOn ? m.infillSideBIn : m.infillSideAIn) * INCH_TO_CM;
        m.infillDepthCm = (m.infillEdgeOn ? m.infillSideAIn : m.infillSideBIn) * INCH_TO_CM;

        double wOut, hOut;
        if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
            if (m.isOuterMeasure) {
                wOut = Math.max(10.0, m.widthCm);
                hOut = Math.max(10.0, m.heightCm);
            } else {
                wOut = Math.max(10.0, m.widthCm + 2.0 * m.frameFaceCm);
                hOut = Math.max(10.0, m.heightCm + 2.0 * m.frameFaceCm);
            }
            m.innerWidthCm = Math.max(1.0, wOut - 2.0 * m.frameFaceCm);
            m.innerHeightCm = Math.max(1.0, hOut - 2.0 * m.frameFaceCm);
            buildRectangle(m, wOut, hOut);
        } else {
            int n = m.shape.sides;
            double spanOut = m.isOuterMeasure
                    ? Math.max(15.0, m.widthCm)
                    : Math.max(15.0, m.widthCm + 2.0 * m.frameFaceCm);
            m.innerWidthCm = Math.max(2.0, spanOut - 2.0 * m.frameFaceCm);
            m.innerHeightCm = m.innerWidthCm;
            buildRegularPolygon(m, n, spanOut);
        }

        List<Double> frameCuts = new ArrayList<>();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Marco".equals(cp.group)) {
                for (int i = 0; i < cp.quantity; i++) frameCuts.add(cp.lengthCm);
            }
        }
        m.frameStockResult = optimizeStock(
                "Material de Marco",
                m.frameProfileName + " (" + m.frameGauge + ")",
                frameCuts,
                m.frameStockLenM * 100.0,
                m.frameStockPrice,
                m.kerfMm / 10.0,
                m.minUsableScrapCm
        );

        List<Double> infillCuts = new ArrayList<>();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Interior".equals(cp.group)) {
                for (int i = 0; i < cp.quantity; i++) infillCuts.add(cp.lengthCm);
            }
        }
        if (!infillCuts.isEmpty()) {
            m.infillStockResult = optimizeStock(
                    "Material Interior / Protectores",
                    m.infillProfileName + " (" + m.infillGauge + ")",
                    infillCuts,
                    m.infillStockLenM * 100.0,
                    m.infillStockPrice,
                    m.kerfMm / 10.0,
                    m.minUsableScrapCm
            );
        } else {
            m.infillStockResult = null;
        }

        m.totalPurchaseCost = m.frameStockResult.purchaseCost +
                (m.infillStockResult != null ? m.infillStockResult.purchaseCost : 0.0);
        m.totalExtrasCost = m.consumablesCost + m.laborCost + m.paintCost;
        m.totalProjectQuote = m.totalPurchaseCost + m.totalExtrasCost;
    }

    private static void buildRectangle(ProjectModel m, double wOut, double hOut) {
        double hw = wOut / 2.0;
        double hh = hOut / 2.0;
        double f = m.frameFaceCm;

        double cHw = hw - f / 2.0;
        double cHh = hh - f / 2.0;
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut, "", -cHw, -cHh, cHw, -cHh));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, hOut, "", cHw, -cHh, cHw, cHh));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, wOut, "", cHw, cHh, -cHw, cHh));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, hOut, "", -cHw, cHh, -cHw, -cHh));

        if (m.frameMitreCut) {
            m.cornerAngleSummary = "Marco 90° | Corte en tubo: 45° ambos extremos (Tronzadora: 45°)";
            if (Math.abs(wOut - hOut) < 0.05) {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 4, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.)", 0, 0, 0, 0));
            } else {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Ancho]", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, hOut,
                        "Ext. A/B: 45° tubo (45° tronz.) [Alto]", 0, 0, 0, 0));
            }
        } else {
            m.cornerAngleSummary = "Marco 90° a tope | Corte recto: 90° en tubo (0° tronzadora)";
            double sideLen = Math.max(1.0, hOut - 2.0 * f);
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut,
                    "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]", 0, 0, 0, 0));
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, sideLen,
                    "Ext. A/B: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
        }

        m.clearSpacingCm = 0;
        m.centerToCenterSpacingCm = 0;
        m.spacingAdvisory = "Nota: 'tubo' = ángulo al eje del perfil; 'tronz.' = escala de la tronzadora.";

        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH) {
            buildSmartBrushDesign(m, m.innerWidthCm, m.innerHeightCm);
            return;
        }

        int count = Math.max(0, m.infillCount);
        if (m.infillType == ProjectModel.InfillType.NONE) return;

        double inW = m.innerWidthCm;
        double inH = m.innerHeightCm;
        double barW = m.infillFaceCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inW,
                    "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", -inW / 2.0, 0, inW / 2.0, 0));
            m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0));
            m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inW,
                    "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", 0, 0, 0, 0));
            m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
            m.spacingAdvisory = "Cruz (+): 1 horizontal y 1 vertical al centro con cortes a 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            double diag = Math.hypot(inW, inH);
            double angDeg = Math.toDegrees(Math.atan2(inH, inW));
            double cutEnd = 90.0 - angDeg / 2.0;
            double sawEnd = 90.0 - cutEnd;
            String desc = String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Diagonal X]", cutEnd, sawEnd);
            m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0));
            m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0));
            m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 2, diag, desc, 0, 0, 0, 0));
            m.spacingAdvisory = "Equis (X): 2 diagonales de esquina a esquina interior.";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            int rays = Math.max(4, count);
            double hubR = m.showCenterHubCircle ? Math.max(barW * 0.5, m.centerHubDiameterCm / 2.0) : 0.0;
            double[][] targets = new double[][]{
                    {-inW / 2.0, -inH / 2.0}, {inW / 2.0, -inH / 2.0},
                    {inW / 2.0, inH / 2.0}, {-inW / 2.0, inH / 2.0},
                    {0, -inH / 2.0}, {inW / 2.0, 0}, {0, inH / 2.0}, {-inW / 2.0, 0}
            };
            int useRays = Math.min(rays, targets.length);
            double wedgeAngle = 360.0 / useRays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            for (int i = 0; i < useRays; i++) {
                double tx = targets[i][0];
                double ty = targets[i][1];
                double dist = Math.hypot(tx, ty);
                double len = Math.max(2.0, dist - hubR);
                double ux = tx / dist;
                double uy = ty / dist;
                String cutsDesc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Borde: ajuste a tope", centerCut, centerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, cutsDesc,
                        ux * hubR, uy * hubR, tx, ty
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, cutsDesc, 0, 0, 0, 0
                ));
            }
            m.spacingAdvisory = String.format(Locale.US,
                    "Radial (%d rayos): corte al centro a %.1f° tubo (%.1f° tronzadora).",
                    useRays, centerCut, centerSaw);
            return;
        }

        if (count == 0) return;

        if (m.infillType == ProjectModel.InfillType.VERTICAL) {
            double freeTotal = inW - (count * barW);
            double gap = freeTotal / (count + 1);
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, inW, barW);

            double startX = -inW / 2.0;
            for (int i = 1; i <= count; i++) {
                double cx = startX + i * gap + (i - 0.5) * barW;
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, inH,
                        "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                        cx, -inH / 2.0, cx, inH / 2.0
                ));
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, count, inH,
                    "Arr/Abj: 90° tubo (0° tronz.) [Verticales]", 0, 0, 0, 0
            ));
        } else if (m.infillType == ProjectModel.InfillType.HORIZONTAL) {
            double freeTotal = inH - (count * barW);
            double gap = freeTotal / (count + 1);
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, inH, barW);

            double startY = -inH / 2.0;
            for (int i = 1; i <= count; i++) {
                double cy = startY + i * gap + (i - 0.5) * barW;
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, inW,
                        "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                        -inW / 2.0, cy, inW / 2.0, cy
                ));
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, count, inW,
                    "Izq/Der: 90° tubo (0° tronz.) [Horizontales]", 0, 0, 0, 0
            ));
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            addDiagonalDirection(m, inW, inH, barW, count, true, "Diag. /");
            if (m.enableSecondDirection && m.secondCount > 0) {
                addDiagonalDirection(m, inW, inH, barW, m.secondCount, false, "Diag. \\");
            }
        }
    }

    /**
     * Toma los trazos dibujados con el dedo, endereza cada trazo en línea recta,
     * aplica la inclinación configurada, replica uniformemente según la cantidad pedida
     * y recorta/une cada barrote exactamente al interior del marco y a otros barrotes.
     */
    private static void buildSmartBrushDesign(ProjectModel m, double inW, double inH) {
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        int targetCount = Math.max(1, m.infillCount);

        if (m.customStrokes.isEmpty()) {
            m.spacingAdvisory = "Dibuja una línea guía con el dedo (vertical, horizontal o diagonal) y la app la enderezará y repetirá.";
            return;
        }

        // 1. Convertir cada trazo del dedo en una línea recta limpia (enderezada)
        List<double[]> rawLines = new ArrayList<>(); // {x1, y1, x2, y2}
        for (ProjectModel.CustomStroke stroke : m.customStrokes) {
            if (stroke.pointsCm.size() < 2) continue;
            double[] pStart = stroke.pointsCm.get(0);
            double[] pEnd = stroke.pointsCm.get(stroke.pointsCm.size() - 1);
            double dx = pEnd[0] - pStart[0];
            double dy = pEnd[1] - pStart[1];
            double len = Math.hypot(dx, dy);
            if (len < 3.0) continue;

            // Enderezar ángulos casi verticales o casi horizontales para que salgan limpios
            double angDeg = Math.toDegrees(Math.atan2(dy, dx));
            if (Math.abs(Math.abs(angDeg) - 90.0) < 10.0) {
                angDeg = (angDeg >= 0) ? 90.0 : -90.0;
            } else if (Math.abs(angDeg) < 10.0 || Math.abs(Math.abs(angDeg) - 180.0) < 10.0) {
                angDeg = (Math.abs(angDeg) < 10.0) ? 0.0 : 180.0;
            }

            // Aplicar ajuste fino de inclinación del usuario
            angDeg += m.brushTiltAdjustDeg;
            double rad = Math.toRadians(angDeg);
            double mx = (pStart[0] + pEnd[0]) / 2.0;
            double my = (pStart[1] + pEnd[1]) / 2.0;
            double halfSpan = Math.max(inW, inH) * 1.4;

            double lx1 = mx - Math.cos(rad) * halfSpan;
            double ly1 = my - Math.sin(rad) * halfSpan;
            double lx2 = mx + Math.cos(rad) * halfSpan;
            double ly2 = my + Math.sin(rad) * halfSpan;

            double[] clipped = clipLineToBox(lx1, ly1, lx2, ly2, -hw, hw, -hh, hh);
            if (clipped != null) {
                rawLines.add(clipped);
            }
        }

        if (rawLines.isEmpty()) {
            m.spacingAdvisory = "Trazo muy corto: desliza el dedo un poco más largo dentro o cerca del marco.";
            return;
        }

        // 2. Generar distribución uniforme usando la dirección del trazo principal y la cantidad solicitada
        double[] ref = rawLines.get(0);
        double dxRef = ref[2] - ref[0];
        double dyRef = ref[3] - ref[1];
        double angRad = Math.atan2(dyRef, dxRef);
        double ux = Math.cos(angRad);
        double uy = Math.sin(angRad);
        // Normal perpendicular para distribuir uniformemente
        double nx = -uy;
        double ny = ux;

        // Proyección del rectángulo interior sobre la normal (nx, ny)
        double projLimit = Math.abs(nx) * hw + Math.abs(ny) * hh;
        double spanN = projLimit * 2.0;
        double stepN = spanN / (targetCount + 1);

        List<double[]> finalBars = new ArrayList<>();
        double angleFromAxis = Math.abs(Math.toDegrees(angRad)) % 90.0;
        double sawAngle = Math.abs(90.0 - angleFromAxis);
        String angleDesc = String.format(Locale.US,
                "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Auto-ajustado]", angleFromAxis, sawAngle);

        for (int i = 1; i <= targetCount; i++) {
            double offsetN = -projLimit + i * stepN;
            // Punto sobre la línea normal
            double px = nx * offsetN;
            double py = ny * offsetN;
            double big = Math.max(inW, inH) * 1.6;
            double x1 = px - ux * big;
            double y1 = py - uy * big;
            double x2 = px + ux * big;
            double y2 = py + uy * big;

            double[] clipped = clipLineToBox(x1, y1, x2, y2, -hw, hw, -hh, hh);
            if (clipped != null) {
                finalBars.add(clipped);
            }
        }

        // 3. Si el usuario activó 2do sentido / cuadrícula, agregar también dirección perpendicular/opuesta
        if (m.enableSecondDirection && m.secondCount > 0) {
            double perpRad = angRad + Math.toRadians(90.0);
            double pux = Math.cos(perpRad);
            double puy = Math.sin(perpRad);
            double pnx = -puy;
            double pny = pux;
            double pLimit = Math.abs(pnx) * hw + Math.abs(pny) * hh;
            double pStep = (pLimit * 2.0) / (m.secondCount + 1);

            for (int j = 1; j <= m.secondCount; j++) {
                double off = -pLimit + j * pStep;
                double px = pnx * off;
                double py = pny * off;
                double big = Math.max(inW, inH) * 1.6;
                double[] clipped = clipLineToBox(px - pux * big, py - puy * big, px + pux * big, py + puy * big,
                        -hw, hw, -hh, hh);
                if (clipped != null) {
                    finalBars.add(clipped);
                }
            }
        }

        // 4. Registrar piezas y lista de cortes agrupada
        double totalClearApprox = (stepN > m.infillFaceCm) ? (stepN - m.infillFaceCm) : 0.0;
        m.clearSpacingCm = totalClearApprox;
        m.centerToCenterSpacingCm = stepN;

        for (double[] bar : finalBars) {
            double len = Math.hypot(bar[2] - bar[0], bar[3] - bar[1]);
            if (len >= 1.0) {
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, angleDesc, bar[0], bar[1], bar[2], bar[3]
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, angleDesc, 0, 0, 0, 0
                ));
            }
        }

        m.spacingAdvisory = String.format(Locale.US,
                "Croquis enderezado y unido al marco (%d piezas | Inclinación extra: %+.0f° | Separación: %.1f cm).",
                finalBars.size(), m.brushTiltAdjustDeg, totalClearApprox);
    }

    private static double[] clipLineToBox(double x1, double y1, double x2, double y2,
                                         double xMin, double xMax, double yMin, double yMax) {
        double t0 = 0.0, t1 = 1.0;
        double dx = x2 - x1;
        double dy = y2 - y1;
        double[] p = {-dx, dx, -dy, dy};
        double[] q = {x1 - xMin, xMax - x1, y1 - yMin, yMax - y1};

        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1e-9) {
                if (q[i] < 0) return null;
            } else {
                double r = q[i] / p[i];
                if (p[i] < 0) {
                    if (r > t1) return null;
                    if (r > t0) t0 = r;
                } else {
                    if (r < t0) return null;
                    if (r < t1) t1 = r;
                }
            }
        }
        if (t0 > t1) return null;
        return new double[]{x1 + t0 * dx, y1 + t0 * dy, x1 + t1 * dx, y1 + t1 * dy};
    }

    private static void addDiagonalDirection(ProjectModel m, double inW, double inH, double barW,
                                             int count, boolean positiveSlope, String tag) {
        double diagSpan = (inW + inH) / Math.sqrt(2.0);
        double step = diagSpan / (count + 1);
        m.clearSpacingCm = Math.max(0.0, step - barW);
        m.centerToCenterSpacingCm = step;
        updateSpacingAdvisory(m, m.clearSpacingCm, diagSpan, barW);

        double cMin = positiveSlope ? ((-inW / 2.0) + (-inH / 2.0)) : ((-inW / 2.0) - (inH / 2.0));
        double cMax = positiveSlope ? ((inW / 2.0) + (inH / 2.0)) : ((inW / 2.0) - (-inH / 2.0));
        double cStep = (cMax - cMin) / (count + 1);

        for (int i = 1; i <= count; i++) {
            double c = cMin + i * cStep;
            double[] seg = positiveSlope
                    ? clipLineXPlusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0)
                    : clipLineXMinusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0);
            if (seg != null) {
                double len = Math.hypot(seg[2] - seg[0], seg[3] - seg[1]);
                if (len > 1.0) {
                    String desc = "Ext. A/B: 45° tubo (45° tronz.) [" + tag + "]";
                    m.innerSegments.add(new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, desc, seg[0], seg[1], seg[2], seg[3]
                    ));
                    m.cutList.add(new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, desc, 0, 0, 0, 0
                    ));
                }
            }
        }
    }

    private static void buildRegularPolygon(ProjectModel m, int n, double spanOut) {
        double apothemOut = spanOut / 2.0;
        double radiusOut = apothemOut / Math.cos(Math.PI / n);
        double sideOut = 2.0 * radiusOut * Math.sin(Math.PI / n);

        double f = m.frameFaceCm;
        double apothemCenter = Math.max(2.0, apothemOut - f / 2.0);
        double radiusCenter = apothemCenter / Math.cos(Math.PI / n);

        double interiorAngle = (n - 2) * 180.0 / n;
        double cutAngleFromPipe = interiorAngle / 2.0;
        double sawAngle = 90.0 - cutAngleFromPipe;

        m.cornerAngleSummary = String.format(Locale.US,
                "Esquina %.1f° | Corte en tubo: %.1f° (Tronzadora: %.1f°)",
                interiorAngle, cutAngleFromPipe, sawAngle);

        double startAngle = (n == 6) ? 0.0 : (Math.PI / n);
        double[][] verts = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            verts[i][0] = radiusCenter * Math.cos(ang);
            verts[i][1] = radiusCenter * Math.sin(ang);
        }
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            m.outerSegments.add(new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, sideOut, "",
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            ));
        }

        m.cutList.add(new ProjectModel.CutPiece(
                "Marco", m.frameProfileName, n, sideOut,
                String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle),
                0, 0, 0, 0
        ));

        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH) {
            buildSmartBrushDesign(m, m.innerWidthCm, m.innerHeightCm);
            return;
        }

        double apothemIn = Math.max(2.0, apothemOut - f);
        double radiusIn = apothemIn / Math.cos(Math.PI / n);
        double[][] inVerts = new double[n][2];
        for (int i = 0; i < n; i++) {
            double ang = startAngle + i * (2.0 * Math.PI / n);
            inVerts[i][0] = radiusIn * Math.cos(ang);
            inVerts[i][1] = radiusIn * Math.sin(ang);
        }

        int count = Math.max(0, m.infillCount);
        double barW = m.infillFaceCm;

        if (m.infillType == ProjectModel.InfillType.NONE) {
            m.clearSpacingCm = 0;
            m.spacingAdvisory = "Marco poligonal sin barrotes interiores.";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                double lenH = xH[1] - xH[0];
                m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", xH[0], 0, xH[1], 0));
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", 0, 0, 0, 0));
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                m.innerSegments.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1]));
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
            }
            m.spacingAdvisory = "Cruz (+): barras horizontal y vertical al centro con corte recto 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            int rays = Math.max(4, count);
            double wedgeAngle = 360.0 / rays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            for (int i = 0; i < rays; i++) {
                double ang = i * (2.0 * Math.PI / rays);
                double tx = radiusIn * Math.cos(ang);
                double ty = radiusIn * Math.sin(ang);
                String desc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Borde: a tope/ajuste", centerCut, centerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, tx, ty
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, 0, 0
                ));
            }
            m.spacingAdvisory = String.format(Locale.US,
                    "Equis / Radios (%d tramos): unión al centro a %.1f° tubo (%.1f° tronzadora).",
                    rays, centerCut, centerSaw);
            return;
        }

        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            int rays = Math.max(3, count);
            double hubR = m.showCenterHubCircle ? Math.max(barW * 0.5, m.centerHubDiameterCm / 2.0) : 0.0;
            double rayLen = Math.max(2.0, radiusIn - hubR);
            double wedgeAngle = 360.0 / rays;
            double centerCut = wedgeAngle / 2.0;
            double centerSaw = 90.0 - centerCut;
            double outerCut = cutAngleFromPipe;
            double outerSaw = 90.0 - outerCut;

            for (int i = 0; i < rays; i++) {
                double ang = startAngle + i * (2.0 * Math.PI / rays);
                double x1 = hubR * Math.cos(ang);
                double y1 = hubR * Math.sin(ang);
                double x2 = radiusIn * Math.cos(ang);
                double y2 = radiusIn * Math.sin(ang);
                String cutsDesc = String.format(Locale.US,
                        "Centro: %.1f° tubo (%.1f° tronz.) | Punta: %.1f° tubo (%.1f° tronz.)",
                        centerCut, centerSaw, outerCut, outerSaw);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen, cutsDesc, x1, y1, x2, y2
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen, cutsDesc, 0, 0, 0, 0
                ));
            }
            m.clearSpacingCm = (hubR > 0) ? Math.max(0.0, (2.0 * Math.PI * hubR) / rays - barW) : 0.0;
            m.spacingAdvisory = String.format(Locale.US,
                    "Pizza (%d rayos): centro a %.1f° tubo (%.1f° tronz.) y punta a %.1f° tubo (%.1f° tronz.).",
                    rays, centerCut, centerSaw, outerCut, outerSaw);
            return;
        }

        if (count == 0) {
            m.spacingAdvisory = "Agrega barrotes para calcular separación.";
            return;
        }

        double rotDeg = 0.0;
        if (m.infillType == ProjectModel.InfillType.VERTICAL) rotDeg = 90.0;
        else if (m.infillType == ProjectModel.InfillType.DIAGONAL) rotDeg = 45.0;

        double span = apothemIn * 2.0;
        double freeTotal = span - (count * barW);
        double gap = freeTotal / (count + 1);
        m.clearSpacingCm = gap;
        m.centerToCenterSpacingCm = gap + barW;
        updateSpacingAdvisory(m, gap, span, barW);

        addPolygonBarsAtAngle(m, inVerts, rotDeg, count, barW, cutAngleFromPipe, sawAngle);
        if (m.infillType == ProjectModel.InfillType.DIAGONAL && m.enableSecondDirection && m.secondCount > 0) {
            addPolygonBarsAtAngle(m, inVerts, -45.0, m.secondCount, barW, cutAngleFromPipe, sawAngle);
        }
    }

    private static void addPolygonBarsAtAngle(ProjectModel m, double[][] inVerts, double rotDeg,
                                              int count, double barW, double cutAngleFromPipe, double sawAngle) {
        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);
        int n = inVerts.length;

        double[][] rotVerts = new double[n][2];
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double rx = inVerts[i][0] * cosR + inVerts[i][1] * sinR;
            double ry = -inVerts[i][0] * sinR + inVerts[i][1] * cosR;
            rotVerts[i][0] = rx;
            rotVerts[i][1] = ry;
            if (ry < minY) minY = ry;
            if (ry > maxY) maxY = ry;
        }

        double stepY = (maxY - minY) / (count + 1);
        for (int i = 1; i <= count; i++) {
            double yLine = minY + i * stepY;
            double[] xRange = intersectPolygonHorizontal(rotVerts, yLine);
            if (xRange != null) {
                double len = xRange[1] - xRange[0];
                if (len > 1.0) {
                    double x1 = xRange[0] * cosR - yLine * sinR;
                    double y1 = xRange[0] * sinR + yLine * cosR;
                    double x2 = xRange[1] * cosR - yLine * sinR;
                    double y2 = xRange[1] * sinR + yLine * cosR;

                    String angleTag = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1)
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    m.innerSegments.add(new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, angleTag, x1, y1, x2, y2
                    ));
                    m.cutList.add(new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, angleTag, 0, 0, 0, 0
                    ));
                }
            }
        }
    }

    private static double[][] rotatePoly(double[][] poly, double rad) {
        double cosR = Math.cos(rad), sinR = Math.sin(rad);
        double[][] out = new double[poly.length][2];
        for (int i = 0; i < poly.length; i++) {
            out[i][0] = poly[i][0] * cosR + poly[i][1] * sinR;
            out[i][1] = -poly[i][0] * sinR + poly[i][1] * cosR;
        }
        return out;
    }

    private static void updateSpacingAdvisory(ProjectModel m, double gap, double totalSpan, double barW) {
        int maxRecommended = (int) Math.floor((totalSpan - 8.0) / (barW + 8.0));
        if (maxRecommended < 0) maxRecommended = 0;
        if (gap <= 0.5) {
            m.spacingAdvisory = String.format(Locale.US,
                    "¡Demasiados perfiles! Luz libre: %.1f cm. Sugerido con 8 cm libres: hasta %d.",
                    gap, maxRecommended);
        } else if (gap < 8.0) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre de %.1f cm (cerrada). Para ≥8 cm libres, usa hasta %d perfiles.",
                    gap, maxRecommended);
        } else {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre entre barrotes: %.1f cm (centro a centro: %.1f cm).",
                    gap, gap + barW);
        }
    }

    private static double[] clipLineXPlusYEqualsC(double c, double xMin, double xMax, double yMin, double yMax) {
        List<double[]> pts = new ArrayList<>();
        double y1 = c - xMin;
        if (y1 >= yMin - 1e-6 && y1 <= yMax + 1e-6) pts.add(new double[]{xMin, y1});
        double y2 = c - xMax;
        if (y2 >= yMin - 1e-6 && y2 <= yMax + 1e-6) pts.add(new double[]{xMax, y2});
        double x1 = c - yMin;
        if (x1 > xMin + 1e-6 && x1 < xMax - 1e-6) pts.add(new double[]{x1, yMin});
        double x2 = c - yMax;
        if (x2 > xMin + 1e-6 && x2 < xMax - 1e-6) pts.add(new double[]{x2, yMax});
        if (pts.size() < 2) return null;
        return new double[]{pts.get(0)[0], pts.get(0)[1], pts.get(1)[0], pts.get(1)[1]};
    }

    private static double[] clipLineXMinusYEqualsC(double c, double xMin, double xMax, double yMin, double yMax) {
        List<double[]> pts = new ArrayList<>();
        double y1 = xMin - c;
        if (y1 >= yMin - 1e-6 && y1 <= yMax + 1e-6) pts.add(new double[]{xMin, y1});
        double y2 = xMax - c;
        if (y2 >= yMin - 1e-6 && y2 <= yMax + 1e-6) pts.add(new double[]{xMax, y2});
        double x1 = c + yMin;
        if (x1 > xMin + 1e-6 && x1 < xMax - 1e-6) pts.add(new double[]{x1, yMin});
        double x2 = c + yMax;
        if (x2 > xMin + 1e-6 && x2 < xMax - 1e-6) pts.add(new double[]{x2, yMax});
        if (pts.size() < 2) return null;
        return new double[]{pts.get(0)[0], pts.get(0)[1], pts.get(1)[0], pts.get(1)[1]};
    }

    private static double[] intersectPolygonHorizontal(double[][] poly, double y) {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        int hits = 0;
        int n = poly.length;
        for (int i = 0; i < n; i++) {
            double x1 = poly[i][0], y1 = poly[i][1];
            double x2 = poly[(i + 1) % n][0], y2 = poly[(i + 1) % n][1];
            if ((y1 <= y && y2 > y) || (y2 <= y && y1 > y)) {
                double x = x1 + (y - y1) * (x2 - x1) / (y2 - y1);
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                hits++;
            }
        }
        if (hits < 2) return null;
        return new double[]{minX, maxX};
    }

    private static ProjectModel.StockResult optimizeStock(
            String roleTitle, String profileDesc, List<Double> pieces,
            double stockLenCm, double pricePerBar, double kerfCm, double minUsableScrapCm) {

        ProjectModel.StockResult res = new ProjectModel.StockResult();
        res.roleTitle = roleTitle;
        res.profileDesc = profileDesc;
        res.stockLengthCm = stockLenCm;

        List<Double> sorted = new ArrayList<>(pieces);
        Collections.sort(sorted, Collections.reverseOrder());

        List<Double> remainingPerBar = new ArrayList<>();
        List<StringBuilder> layouts = new ArrayList<>();

        for (double p : sorted) {
            res.totalUsedNetCm += p;
            double pieceWithKerf = p + kerfCm;
            if (p > stockLenCm) {
                int extraBars = (int) Math.ceil(p / stockLenCm);
                for (int k = 0; k < extraBars; k++) {
                    remainingPerBar.add(0.0);
                    layouts.add(new StringBuilder(String.format(Locale.US, "Pieza larga %.1f cm", p)));
                }
                continue;
            }
            int bestIdx = -1;
            double bestRem = Double.MAX_VALUE;
            for (int i = 0; i < remainingPerBar.size(); i++) {
                double rem = remainingPerBar.get(i);
                double need = (rem == stockLenCm) ? p : pieceWithKerf;
                if (rem >= need && (rem - need) < bestRem) {
                    bestRem = rem - need;
                    bestIdx = i;
                }
            }
            if (bestIdx == -1) {
                double remAfter = Math.max(0.0, stockLenCm - p);
                remainingPerBar.add(remAfter);
                layouts.add(new StringBuilder(String.format(Locale.US, "%.1f cm", p)));
            } else {
                double rem = remainingPerBar.get(bestIdx);
                double remAfter = Math.max(0.0, rem - pieceWithKerf);
                remainingPerBar.set(bestIdx, remAfter);
                layouts.get(bestIdx).append(String.format(Locale.US, " + %.1f cm", p));
            }
        }

        res.stockBarsNeeded = remainingPerBar.size();
        for (int i = 0; i < remainingPerBar.size(); i++) {
            double rem = remainingPerBar.get(i);
            if (rem >= minUsableScrapCm) {
                res.usableScrapCm += rem;
            } else {
                res.wasteScrapCm += rem;
            }
            res.barLayouts.add(String.format(Locale.US,
                    "Tramo #%d: [%s] -> Sobrante: %.1f cm (%s)",
                    i + 1,
                    layouts.get(i).toString(),
                    rem,
                    rem >= minUsableScrapCm ? "Útil" : "Merma"
            ));
        }

        res.purchaseCost = res.stockBarsNeeded * pricePerBar;
        double totalBoughtCm = res.stockBarsNeeded * stockLenCm;
        double costPerCm = (stockLenCm > 0) ? (pricePerBar / stockLenCm) : 0.0;
        res.netMaterialCost = (totalBoughtCm - res.usableScrapCm) * costPerCm;
        return res;
    }
}
