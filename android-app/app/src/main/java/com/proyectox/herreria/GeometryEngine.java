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
            double spanOut;
            if (m.isOuterMeasure) {
                spanOut = Math.max(15.0, m.widthCm);
            } else {
                spanOut = Math.max(15.0, m.widthCm + 2.0 * m.frameFaceCm);
            }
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
        m.totalProjectQuote = m.totalPurchaseCost + m.consumablesCost + m.laborCost;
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
            m.cornerAngleSummary = "Esquina 90° | Corte Inglete: 45° ambos extremos";
            if (Math.abs(wOut - hOut) < 0.05) {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 4, wOut, "45° / 45°", 0, 0, 0, 0));
            } else {
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut, "45° / 45° (Ancho)", 0, 0, 0, 0));
                m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, hOut, "45° / 45° (Alto)", 0, 0, 0, 0));
            }
        } else {
            m.cornerAngleSummary = "Esquina 90° | Corte recto a tope: 90° (0° en tronzadora)";
            double sideLen = Math.max(1.0, hOut - 2.0 * f);
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut, "90° / 90° (Cabezales)", 0, 0, 0, 0));
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, sideLen, "90° / 90° (Laterales)", 0, 0, 0, 0));
        }

        m.clearSpacingCm = 0;
        m.centerToCenterSpacingCm = 0;
        m.spacingAdvisory = "Sin barrotes interiores seleccionados.";

        int count = Math.max(0, m.infillCount);
        if (m.infillType == ProjectModel.InfillType.NONE || count == 0) {
            return;
        }

        double inW = m.innerWidthCm;
        double inH = m.innerHeightCm;
        double barW = m.infillFaceCm;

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
                        "Interior", m.infillProfileName, 1, inH, "90° / 90°",
                        cx, -inH / 2.0, cx, inH / 2.0
                ));
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, count, inH, "90° / 90° (Verticales)", 0, 0, 0, 0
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
                        "Interior", m.infillProfileName, 1, inW, "90° / 90°",
                        -inW / 2.0, cy, inW / 2.0, cy
                ));
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, count, inW, "90° / 90° (Horizontales)", 0, 0, 0, 0
            ));
        } else if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            int rays = Math.max(4, count);
            double hubR = Math.max(barW, m.centerHubDiameterCm / 2.0);
            double[][] targets = new double[][]{
                    {-inW / 2.0, -inH / 2.0}, {inW / 2.0, -inH / 2.0},
                    {inW / 2.0, inH / 2.0}, {-inW / 2.0, inH / 2.0},
                    {0, -inH / 2.0}, {inW / 2.0, 0}, {0, inH / 2.0}, {-inW / 2.0, 0}
            };
            int useRays = Math.min(rays, targets.length);
            for (int i = 0; i < useRays; i++) {
                double tx = targets[i][0];
                double ty = targets[i][1];
                double dist = Math.hypot(tx, ty);
                double len = Math.max(2.0, dist - hubR);
                double ux = tx / dist;
                double uy = ty / dist;
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, "Ajuste centro / esquina",
                        ux * hubR, uy * hubR, tx, ty
                ));
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len,
                        String.format(Locale.US, "Rayo #%d (a núcleo Ø%.1f cm)", i + 1, hubR * 2),
                        0, 0, 0, 0
                ));
            }
            m.clearSpacingCm = (2.0 * Math.PI * hubR) / useRays - barW;
            m.spacingAdvisory = String.format(Locale.US,
                    "Modo Radial con núcleo central de Ø %.1f cm (%d rayos).", hubR * 2, useRays);
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            double diagSpan = (inW + inH) / Math.sqrt(2.0);
            double step = diagSpan / (count + 1);
            m.clearSpacingCm = Math.max(0.0, step - barW);
            m.centerToCenterSpacingCm = step;
            updateSpacingAdvisory(m, m.clearSpacingCm, diagSpan, barW);

            double cMin = (-inW / 2.0) + (-inH / 2.0);
            double cMax = (inW / 2.0) + (inH / 2.0);
            double cStep = (cMax - cMin) / (count + 1);
            for (int i = 1; i <= count; i++) {
                double c = cMin + i * cStep;
                double[] seg = clipLineXPlusYEqualsC(c, -inW / 2.0, inW / 2.0, -inH / 2.0, inH / 2.0);
                if (seg != null) {
                    double len = Math.hypot(seg[2] - seg[0], seg[3] - seg[1]);
                    if (len > 1.0) {
                        m.innerSegments.add(new ProjectModel.CutPiece(
                                "Interior", m.infillProfileName, 1, len, "45° / 45°",
                                seg[0], seg[1], seg[2], seg[3]
                        ));
                        m.cutList.add(new ProjectModel.CutPiece(
                                "Interior", m.infillProfileName, 1, len, "45° / 45° (Diagonal)", 0, 0, 0, 0
                        ));
                    }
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
                "Esquina interior: %.1f° | Corte en tubo: %.1f° (Tronzadora: %.1f°)",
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
                String.format(Locale.US, "%.1f° / %.1f° (Tronz. %.1f°)", cutAngleFromPipe, cutAngleFromPipe, sawAngle),
                0, 0, 0, 0
        ));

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

        if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) {
            double hubR = Math.max(barW * 0.8, m.centerHubDiameterCm / 2.0);
            double rayLen = Math.max(2.0, radiusIn - hubR);
            for (int i = 0; i < n; i++) {
                double ang = startAngle + i * (2.0 * Math.PI / n);
                double x1 = hubR * Math.cos(ang);
                double y1 = hubR * Math.sin(ang);
                double x2 = radiusIn * Math.cos(ang);
                double y2 = radiusIn * Math.sin(ang);
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen,
                        String.format(Locale.US, "90° centro / %.1f° esquina", cutAngleFromPipe),
                        x1, y1, x2, y2
                ));
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, n, rayLen,
                    String.format(Locale.US, "Radial Pizza (90° en núcleo Ø%.1f cm / %.1f° punta)", hubR * 2, cutAngleFromPipe),
                    0, 0, 0, 0
            ));
            m.clearSpacingCm = Math.max(0.0, (2.0 * Math.PI * hubR) / n - barW);
            m.spacingAdvisory = String.format(Locale.US,
                    "Radial Pizza: %d rayos hacia núcleo central de Ø %.1f cm. Separación en borde de núcleo: %.1f cm.",
                    n, hubR * 2, m.clearSpacingCm);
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

        double rad = Math.toRadians(rotDeg);
        double cosR = Math.cos(rad);
        double sinR = Math.sin(rad);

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

                    String angleTag = (m.infillType == ProjectModel.InfillType.DIAGONAL)
                            ? "Corte inclinado según cara"
                            : String.format(Locale.US, "Corte %.1f° (Tronz. %.1f°)", cutAngleFromPipe, sawAngle);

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

    private static void updateSpacingAdvisory(ProjectModel m, double gap, double totalSpan, double barW) {
        int maxRecommended = (int) Math.floor((totalSpan - 8.0) / (barW + 8.0));
        if (maxRecommended < 0) maxRecommended = 0;
        if (gap <= 0.5) {
            m.spacingAdvisory = String.format(Locale.US,
                    "¡Demasiados perfiles! Ya no queda luz libre (%.1f cm). Máximo sugerido con 8 cm de luz: %d.",
                    gap, maxRecommended);
        } else if (gap < 8.0) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Separación muy cerrada (%.1f cm). Para dejar al menos 8–10 cm libres, usa hasta %d perfiles.",
                    gap, maxRecommended);
        } else if (gap > 15.0) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre de %.1f cm (amplia para seguridad). Si buscas ≤12 cm entre barrotes, agrega más piezas.",
                    gap);
        } else {
            m.spacingAdvisory = String.format(Locale.US,
                    "Separación óptima de taller: %.1f cm libres entre cada perfil (centro a centro: %.1f cm).",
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
