package com.proyectox.herreria;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;
    private static final double MIN_CLEAR_GAP_CM = 1.0;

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

        appendCustomStrokes(m, m.innerWidthCm, m.innerHeightCm);
        populateContours(m);

        List<Double> frameCuts = new ArrayList<>();
        for (ProjectModel.CutPiece cp : m.cutList) {
            if ("Marco".equals(cp.group)) {
                for (int i = 0; i < cp.quantity; i++) frameCuts.add(cp.lengthCm);
            }
        }
        m.frameStockResult = optimizeStock(
                m,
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
                    m,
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

    private static void populateContours(ProjectModel m) {
        double barW = Math.max(0.5, m.infillFaceCm);
        double frameW = Math.max(0.5, m.frameFaceCm);
        double hwIn = m.innerWidthCm / 2.0;
        double hhIn = m.innerHeightCm / 2.0;

        for (ProjectModel.CutPiece seg : m.outerSegments) {
            seg.widthCm = frameW;
            seg.depthCm = m.frameDepthCm;
            double dx = seg.x2 - seg.x1;
            double dy = seg.y2 - seg.y1;
            double len = Math.hypot(dx, dy);
            if (len > 1e-4) {
                seg.dirUx = dx / len;
                seg.dirUy = dy / len;
            }
            if (seg.contour2D == null) {
                seg.contour2D = buildMiteredSegmentContour(seg.x1, seg.y1, seg.x2, seg.y2, frameW,
                        90.0, 90.0);
            }
        }

        for (ProjectModel.CutPiece seg : m.innerSegments) {
            seg.widthCm = barW;
            seg.depthCm = m.infillDepthCm;
            double dx = seg.x2 - seg.x1;
            double dy = seg.y2 - seg.y1;
            double len = Math.hypot(dx, dy);
            if (len < 1e-4) continue;
            double ux = dx / len;
            double uy = dy / len;
            seg.dirUx = ux;
            seg.dirUy = uy;

            double angA = seg.cutAngleADeg;
            double angB = seg.cutAngleBDeg;

            if (m.shape == ProjectModel.ShapeType.RECTANGLE) {
                double[] endA = intersectRayWithInnerRect(seg.x1, seg.y1, -ux, -uy, hwIn, hhIn);
                double[] endB = intersectRayWithInnerRect(seg.x2, seg.y2, ux, uy, hwIn, hhIn);
                if (endA != null && Math.hypot(endA[0] - seg.x1, endA[1] - seg.y1) < barW * 2.0) {
                    seg.x1 = endA[0];
                    seg.y1 = endA[1];
                    angA = endA[2];
                }
                if (endB != null && Math.hypot(endB[0] - seg.x2, endB[1] - seg.y2) < barW * 2.0) {
                    seg.x2 = endB[0];
                    seg.y2 = endB[1];
                    angB = endB[2];
                }
            }

            seg.cutAngleADeg = angA;
            seg.cutAngleBDeg = angB;
            seg.endA.pipeAngleDeg = angA;
            seg.endA.sawAngleDeg = Math.abs(90.0 - angA);
            seg.endB.pipeAngleDeg = angB;
            seg.endB.sawAngleDeg = Math.abs(90.0 - angB);

            seg.contour2D = buildMiteredSegmentContour(seg.x1, seg.y1, seg.x2, seg.y2, barW, angA, angB);
        }
    }

    private static double[] intersectRayWithInnerRect(double px, double py, double rx, double ry,
                                                      double hw, double hh) {
        double bestT = Double.POSITIVE_INFINITY;
        double bestAng = 90.0;
        double[][] edges = new double[][]{
                {-hw, -hh, hw, -hh},
                {hw, -hh, hw, hh},
                {hw, hh, -hw, hh},
                {-hw, hh, -hw, -hh}
        };
        double magR = Math.hypot(rx, ry);
        if (magR < 1e-6) return null;
        double urx = rx / magR, ury = ry / magR;

        for (double[] e : edges) {
            double ex1 = e[0], ey1 = e[1], ex2 = e[2], ey2 = e[3];
            double edx = ex2 - ex1, edy = ey2 - ey1;
            double eLen = Math.hypot(edx, edy);
            if (eLen < 1e-6) continue;
            double uex = edx / eLen, uey = edy / eLen;
            double denom = urx * edy - ury * edx;
            if (Math.abs(denom) < 1e-6) continue;
            double qpx = ex1 - px, qpy = ey1 - py;
            double t = (qpx * edy - qpy * edx) / denom;
            double u = (qpx * ury - qpy * urx) / denom;
            if (t >= -2.0 && u >= -0.05 && u <= 1.05 && Math.abs(t) < bestT) {
                bestT = Math.abs(t);
                double dot = Math.abs(urx * uex + ury * uey);
                double ang = Math.toDegrees(Math.acos(clamp(dot, 0.0, 1.0)));
                if (ang < 10.0) ang = 90.0;
                bestAng = ang;
            }
        }
        if (Double.isInfinite(bestT)) return null;
        return new double[]{px + urx * bestT, py + ury * bestT, bestAng};
    }

    private static double[][] buildMiteredSegmentContour(double x1, double y1, double x2, double y2,
                                                         double faceWidthCm, double angleADeg, double angleBDeg) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 1e-4) {
            double h = Math.max(0.25, faceWidthCm * 0.5);
            return new double[][]{{x1 - h, y1 - h}, {x1 + h, y1 - h}, {x1 + h, y1 + h}, {x1 - h, y1 + h}};
        }

        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy;
        double ny = ux;
        double half = Math.max(0.25, faceWidthCm * 0.5);

        // Intersectamos cada borde lateral del barrote (izquierdo = +half*n, derecho = -half*n)
        // con la linea de corte en el extremo A y en el extremo B para que ambas esquinas toquen
        // exactamente el perfil/pared sin hueco ni desfase.
        double[] endA_L = intersectEdgeWithEndCut(x1, y1, ux, uy, nx, ny, half, true, angleADeg);
        double[] endA_R = intersectEdgeWithEndCut(x1, y1, ux, uy, nx, ny, -half, true, angleADeg);
        double[] endB_L = intersectEdgeWithEndCut(x2, y2, ux, uy, nx, ny, half, false, angleBDeg);
        double[] endB_R = intersectEdgeWithEndCut(x2, y2, ux, uy, nx, ny, -half, false, angleBDeg);

        return new double[][]{
                endA_L,
                endB_L,
                endB_R,
                endA_R
        };
    }

    private static double[] intersectEdgeWithEndCut(double ex, double ey, double ux, double uy,
                                                 double nx, double ny, double lateralOffset,
                                                 boolean isStartA, double angleDeg) {
        // Origen sobre el borde lateral del barrote
        double ox = ex + nx * lateralOffset;
        double oy = ey + ny * lateralOffset;

        if (Math.abs(angleDeg - 90.0) < 1.2 || angleDeg <= 10.0) {
            return new double[]{ox, oy};
        }

        // Vector director de la cara de corte en el extremo (girado angleDeg respecto al eje del tubo)
        double cutRad = Math.toRadians(clamp(angleDeg, 15.0, 85.0));
        double signDir = isStartA ? 1.0 : -1.0;
        double cosC = Math.cos(cutRad);
        double sinC = Math.sin(cutRad) * signDir;

        // Direccion de la linea de corte en el plano XY
        double cdx = ux * cosC - nx * sinC;
        double cdy = uy * cosC + ny * sinC;

        // Recta del borde lateral: P(t) = (ox, oy) + t * (ux, uy)
        // Recta del corte:     Q(s) = (ex, ey) + s * (cdx, cdy)
        double denom = ux * cdy - uy * cdx;
        if (Math.abs(denom) < 1e-6) {
            return new double[]{ox, oy};
        }

        double qpx = ex - ox;
        double qpy = ey - oy;
        double t = (qpx * cdy - qpy * cdx) / denom;
        t = clamp(t, -halfMaxShift(lateralOffset), halfMaxShift(lateralOffset));

        return new double[]{ox + ux * t, oy + uy * t};
    }

    private static double halfMaxShift(double lateralOffset) {
        return Math.max(1.5, Math.abs(lateralOffset) * 2.5);
    }

    private static void appendCustomStrokes(ProjectModel m, double inW, double inH) {
        if (m.customStrokes.isEmpty()) return;
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double barW = Math.max(0.5, m.infillFaceCm);
        double halfBar = barW / 2.0;
        double kerfCm = Math.max(0.0, m.kerfMm / 10.0);
        double effHalfBar = halfBar + kerfCm * 0.5;
        double minGap = Math.max(MIN_CLEAR_GAP_CM, kerfCm);

        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        double sumUniformGaps = 0.0;
        int gapSamples = 0;
        int activeIdxForGap = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                ? m.activeStrokeIndex : m.customStrokes.size() - 1;
        double activeGap = -1.0;
        int activeMaxCopies = 40;

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);

            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            if (Math.hypot(dx, dy) < 0.5) continue;

            double[] clippedStroke = clipSegmentToBox(p0[0], p0[1], p1[0], p1[1],
                    -hw + 0.1, hw - 0.1, -hh + 0.1, hh - 0.1);
            double rawMidX = (clippedStroke != null) ? 0.5 * (clippedStroke[0] + clippedStroke[2]) : 0.5 * (p0[0] + p1[0]);
            double rawMidY = (clippedStroke != null) ? 0.5 * (clippedStroke[1] + clippedStroke[3]) : 0.5 * (p0[1] + p1[1]);

            double drawnDeg = Math.toDegrees(Math.atan2(dy, dx));
            double snappedDeg = snapToNearest45(drawnDeg);
            boolean isStraight = (Math.abs(snappedDeg % 90.0) < 1.0);

            double finalDeg = snappedDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg;
            double rad = Math.toRadians(finalDeg);

            double ux = Math.cos(rad);
            double uy = Math.sin(rad);
            double nx = -uy;
            double ny = ux;

            List<double[]> baseWalls = new ArrayList<>();
            baseWalls.add(new double[]{-hw, -hh, hw, -hh});
            baseWalls.add(new double[]{hw, -hh, hw, hh});
            baseWalls.add(new double[]{hw, hh, -hw, hh});
            baseWalls.add(new double[]{-hw, hh, -hw, -hh});
            for (ProjectModel.CutPiece w : frozenWalls) {
                baseWalls.add(new double[]{w.x1, w.y1, w.x2, w.y2, barW * 0.5});
            }

            double[] seedPt = findSeedInOpenSpace(rawMidX, rawMidY, hw, hh, baseWalls, effHalfBar);
            double sMidX = seedPt[0];
            double sMidY = seedPt[1];

            CellRegion cell = buildConnectedCellRegion(sMidX, sMidY, hw, hh, baseWalls, effHalfBar);
            double[] spanBounds = exactEdgeSpan(cell, nx, ny, hw, hh, baseWalls, effHalfBar);
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double rawClearSpan = Math.max(0.0, maxSpanProj - minSpanProj);

            int maxByClear = Math.max(1, (int) Math.floor((rawClearSpan - minGap) / (barW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (idx == m.activeStrokeIndex || (m.activeStrokeIndex < 0 && idx == m.customStrokes.size() - 1)) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));

            double totalClearForCopies = Math.max(0.0, rawClearSpan - (allowedCopies * barW));
            double uniformGap = (allowedCopies == 1)
                    ? Math.max(0.0, (rawClearSpan - barW) * 0.5)
                    : totalClearForCopies / (allowedCopies + 1.0);
            double pitch = uniformGap + barW;

            String modeLabel = isStraight ? "Recta" : "Diagonal";
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();
            List<double[]> localWalls = new ArrayList<>(baseWalls);
            int placedInStroke = 0;

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double targetProj = (allowedCopies == 1)
                        ? ((minSpanProj + maxSpanProj) * 0.5)
                        : (minSpanProj + uniformGap + halfBar + (c - 1) * pitch);

                double[] anchor = cell.findBestAnchorAtProj(targetProj, ux, uy, nx, ny, localWalls, effHalfBar);
                if (anchor == null) continue;

                double anchorX = anchor[0];
                double anchorY = anchor[1];

                double maxRay = Math.hypot(inW, inH) * 2.0;
                double[] leftRay = trimRayAgainstWalls(anchorX - nx * effHalfBar, anchorY - ny * effHalfBar, ux, uy, maxRay, localWalls);
                double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, localWalls);
                double[] rightRay = trimRayAgainstWalls(anchorX + nx * effHalfBar, anchorY + ny * effHalfBar, ux, uy, maxRay, localWalls);

                double posT = Math.min(leftRay[0], Math.min(centerRay[0], rightRay[0]));
                double negT = Math.min(leftRay[1], Math.min(centerRay[1], rightRay[1]));
                double wallAnglePosDeg = centerRay[2];
                double wallAngleNegDeg = centerRay[3];

                if (posT + negT < Math.max(barW * 0.5, 1.0)) continue;

                double[] clipped = clipSegmentToBox(
                        anchorX - ux * negT, anchorY - uy * negT,
                        anchorX + ux * posT, anchorY + uy * posT,
                        -hw, hw, -hh, hh
                );
                if (clipped == null) continue;

                double sx = clipped[0], sy = clipped[1], ex = clipped[2], ey = clipped[3];
                double centerLen = Math.hypot(ex - sx, ey - sy);
                if (centerLen < 0.8) continue;

                double tipExtraA = (wallAngleNegDeg < 89.0) ? (halfBar / Math.tan(Math.toRadians(wallAngleNegDeg))) : 0.0;
                double tipExtraB = (wallAnglePosDeg < 89.0) ? (halfBar / Math.tan(Math.toRadians(wallAnglePosDeg))) : 0.0;
                double realCutLen = centerLen + Math.max(0.0, tipExtraA) + Math.max(0.0, tipExtraB);

                String pieceDesc = String.format(Locale.US,
                        "Ext. A: %.1f deg tubo (%.1f deg tronz.) | Ext. B: %.1f deg tubo (%.1f deg tronz.) [%s #%d]",
                        wallAngleNegDeg, Math.abs(90.0 - wallAngleNegDeg),
                        wallAnglePosDeg, Math.abs(90.0 - wallAnglePosDeg),
                        modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addPiece(m, idx, c, realCutLen, pieceDesc, sx, sy, ex, ey);
                piece.cutAngleADeg = wallAngleNegDeg;
                piece.cutAngleBDeg = wallAnglePosDeg;
                strokeGenerated.add(piece);
                localWalls.add(new double[]{sx, sy, ex, ey, barW * 0.5});
                totalPiecesAdded++;
                placedInStroke++;
            }

            if (placedInStroke > 0) {
                sumUniformGaps += uniformGap;
                gapSamples++;
                if (idx == activeIdxForGap) {
                    activeGap = uniformGap;
                }
            }
            frozenWalls.addAll(strokeGenerated);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        if (totalPiecesAdded > 0 && gapSamples > 0) {
            double avgGap = sumUniformGaps / gapSamples;
            double shownGap = (activeGap >= 0.0) ? activeGap : avgGap;
            m.clearSpacingCm = shownGap;
            avgGap = shownGap;
            int activeIdx = activeIdxForGap;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d: %d pz | Angulo %+.0f deg | Luz libre uniforme: %s (%d pz activas).",
                    activeIdx + 1, act.copies, act.angleOffsetDeg,
                    LocalizationHelper.formatShortLength(Math.max(0.0, avgGap), m.unitSystem),
                    totalPiecesAdded);
        }
    }

    private static class CellRegion {
        final double step;
        final List<double[]> openPoints = new ArrayList<>();
        final double centroidX;
        final double centroidY;

        CellRegion(double step, List<double[]> pts, double cx, double cy) {
            this.step = step;
            this.openPoints.addAll(pts);
            this.centroidX = cx;
            this.centroidY = cy;
        }

        double[] projectBounds(double nx, double ny, double effHalfBar) {
            if (openPoints.isEmpty()) {
                return new double[]{-effHalfBar, effHalfBar};
            }
            double minP = Double.POSITIVE_INFINITY;
            double maxP = Double.NEGATIVE_INFINITY;
            double pad = step * 0.5;
            for (double[] pt : openPoints) {
                double pr = nx * pt[0] + ny * pt[1];
                if (pr - pad < minP) minP = pr - pad;
                if (pr + pad > maxP) maxP = pr + pad;
            }
            if (maxP - minP < effHalfBar * 2.0) {
                double mid = 0.5 * (minP + maxP);
                return new double[]{mid - effHalfBar, mid + effHalfBar};
            }
            return new double[]{minP, maxP};
        }

        double[] findBestAnchorAtProj(double targetProj, double ux, double uy, double nx, double ny,
                                      List<double[]> walls, double effHalfBar) {
            if (openPoints.isEmpty()) return null;
            double tol = Math.max(step * 1.15, 0.75);
            double minAlong = Double.POSITIVE_INFINITY;
            double maxAlong = Double.NEGATIVE_INFINITY;
            List<double[]> band = new ArrayList<>();

            for (double[] pt : openPoints) {
                double pr = nx * pt[0] + ny * pt[1];
                if (Math.abs(pr - targetProj) <= tol) {
                    band.add(pt);
                    double al = ux * pt[0] + uy * pt[1];
                    if (al < minAlong) minAlong = al;
                    if (al > maxAlong) maxAlong = al;
                }
            }
            if (band.isEmpty()) return null;

            double midAlong = 0.5 * (minAlong + maxAlong);
            double probe = Math.max(0.15, Math.min(effHalfBar * 0.45, 0.45));

            double candX = nx * targetProj + ux * midAlong;
            double candY = ny * targetProj + uy * midAlong;
            if (!hitsWallSegments(candX, candY, walls, probe)) {
                return new double[]{candX, candY};
            }

            double[] best = null;
            double bestScore = Double.MAX_VALUE;
            for (double[] pt : band) {
                if (hitsWallSegments(pt[0], pt[1], walls, probe)) continue;
                double prDiff = Math.abs((nx * pt[0] + ny * pt[1]) - targetProj);
                double alDiff = Math.abs((ux * pt[0] + uy * pt[1]) - midAlong);
                double score = prDiff * 4.0 + alDiff;
                if (score < bestScore) {
                    bestScore = score;
                    best = new double[]{pt[0], pt[1]};
                }
            }
            return best;
        }
    }

    private static CellRegion buildConnectedCellRegion(double seedX, double seedY,
                                                       double hw, double hh,
                                                       List<double[]> walls, double effHalfBar) {
        double maxSide = Math.max(hw * 2.0, hh * 2.0);
        double step = Math.max(0.4, Math.min(1.0, maxSide / 110.0));
        int cols = Math.max(4, (int) Math.ceil((hw * 2.0) / step));
        int rows = Math.max(4, (int) Math.ceil((hh * 2.0) / step));
        double dx = (hw * 2.0) / cols;
        double dy = (hh * 2.0) / rows;
        double cellStep = Math.min(dx, dy);
        double wallBlockRadius = 0.05;

        boolean[][] blocked = new boolean[cols][rows];
        for (int ix = 0; ix < cols; ix++) {
            double px = -hw + (ix + 0.5) * dx;
            for (int iy = 0; iy < rows; iy++) {
                double py = -hh + (iy + 0.5) * dy;
                blocked[ix][iy] = hitsWallSegments(px, py, walls, wallBlockRadius);
            }
        }

        int sx = Math.max(0, Math.min(cols - 1, (int) Math.floor((seedX + hw) / dx)));
        int sy = Math.max(0, Math.min(rows - 1, (int) Math.floor((seedY + hh) / dy)));

        if (blocked[sx][sy]) {
            int bestX = sx, bestY = sy;
            double bestD = Double.MAX_VALUE;
            for (int ix = 0; ix < cols; ix++) {
                double px = -hw + (ix + 0.5) * dx;
                for (int iy = 0; iy < rows; iy++) {
                    if (blocked[ix][iy]) continue;
                    double py = -hh + (iy + 0.5) * dy;
                    double d = Math.hypot(px - seedX, py - seedY);
                    if (d < bestD) {
                        bestD = d;
                        bestX = ix;
                        bestY = iy;
                    }
                }
            }
            sx = bestX;
            sy = bestY;
        }

        boolean[][] visited = new boolean[cols][rows];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        List<double[]> pts = new ArrayList<>();

        if (!blocked[sx][sy]) {
            visited[sx][sy] = true;
            queue.add(new int[]{sx, sy});
        }

        double sumX = 0.0;
        double sumY = 0.0;
        int[][] dirs = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int cx = cur[0];
            int cy = cur[1];
            double px = -hw + (cx + 0.5) * dx;
            double py = -hh + (cy + 0.5) * dy;
            pts.add(new double[]{px, py});
            sumX += px;
            sumY += py;

            for (int[] d : dirs) {
                int nxIdx = cx + d[0];
                int nyIdx = cy + d[1];
                if (nxIdx < 0 || nxIdx >= cols || nyIdx < 0 || nyIdx >= rows) continue;
                if (visited[nxIdx][nyIdx] || blocked[nxIdx][nyIdx]) continue;
                visited[nxIdx][nyIdx] = true;
                queue.add(new int[]{nxIdx, nyIdx});
            }
        }

        if (pts.isEmpty()) {
            pts.add(new double[]{seedX, seedY});
            return new CellRegion(cellStep, pts, seedX, seedY);
        }
        return new CellRegion(cellStep, pts, sumX / pts.size(), sumY / pts.size());
    }

    private static double[] trimRayAgainstWalls(double ox, double oy, double ux, double uy,
                                                 double maxRay, List<double[]> walls) {
        double posT = maxRay;
        double negT = maxRay;
        double wallAnglePosDeg = 90.0;
        double wallAngleNegDeg = 90.0;

        for (double[] w : walls) {
            double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
            double wdx = wx2 - wx1, wdy = wy2 - wy1;
            double wLen = Math.hypot(wdx, wdy);
            if (wLen < 1e-4) continue;

            double wux = wdx / wLen, wuy = wdy / wLen;
            double denom = ux * wdy - uy * wdx;
            if (Math.abs(denom) <= 1e-6) continue;

            double qpx = wx1 - ox, qpy = wy1 - oy;
            double tRay = (qpx * wdy - qpy * wdx) / denom;
            double uSeg = (qpx * uy - qpy * ux) / denom;
            if (uSeg >= -0.02 && uSeg <= 1.02) {
                double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0)));
                if (ang < 5.0) ang = 90.0;
                double faceOff = 0.0;
                if (w.length > 4 && w[4] > 0.0) {
                    faceOff = w[4] / Math.max(Math.sin(Math.toRadians(ang)), 0.2);
                }
                if (tRay > 0.05 && Math.max(0.0, tRay - faceOff) < posT) {
                    posT = Math.max(0.0, tRay - faceOff);
                    wallAnglePosDeg = ang;
                } else if (tRay < -0.05 && Math.max(0.0, -tRay - faceOff) < negT) {
                    negT = Math.max(0.0, -tRay - faceOff);
                    wallAngleNegDeg = ang;
                }
            }
        }
        return new double[]{posT, negT, wallAnglePosDeg, wallAngleNegDeg};
    }

    private static double[] findSeedInOpenSpace(double sMidX, double sMidY, double hw, double hh,
                                                List<double[]> walls, double halfBar) {
        double pad = Math.max(0.2, Math.min(halfBar * 0.5, Math.min(hw, hh) * 0.2));
        double cx = clamp(sMidX, -hw + pad, hw - pad);
        double cy = clamp(sMidY, -hh + pad, hh - pad);
        if (!hitsWallSegments(cx, cy, walls, pad)) {
            return new double[]{cx, cy};
        }

        double maxR = Math.hypot(hw, hh);
        for (double r = 0.25; r <= maxR; r += 0.25) {
            int steps = Math.max(12, (int) Math.ceil(2.0 * Math.PI * r / 0.25));
            for (int k = 0; k < steps; k++) {
                double a = (2.0 * Math.PI * k) / steps;
                double px = clamp(cx + Math.cos(a) * r, -hw + pad, hw - pad);
                double py = clamp(cy + Math.sin(a) * r, -hh + pad, hh - pad);
                if (!hitsWallSegments(px, py, walls, pad)) {
                    return new double[]{px, py};
                }
            }
        }
        return new double[]{cx, cy};
    }

    private static boolean isFreeExact(double px, double py, double hw, double hh, List<double[]> walls) {
        if (Math.abs(px) > hw + 1e-9 || Math.abs(py) > hh + 1e-9) return false;
        for (double[] w : walls) {
            if (w.length <= 4) continue;
            double x1 = w[0], y1 = w[1], dx = w[2] - x1, dy = w[3] - y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = Math.max(0.0, Math.min(1.0, ((px - x1) * dx + (py - y1) * dy) / lenSq));
            double ddx = px - (x1 + t * dx), ddy = py - (y1 + t * dy);
            if (ddx * ddx + ddy * ddy < (w[4] - 1e-6) * (w[4] - 1e-6)) return false;
        }
        return true;
    }

    private static double marchExact(double px, double py, double dx, double dy, double maxDist,
                                     double hw, double hh, List<double[]> walls) {
        double lo = 0.0, hi = 0.1;
        while (hi <= maxDist && isFreeExact(px + dx * hi, py + dy * hi, hw, hh, walls)) {
            lo = hi;
            hi += 0.1;
        }
        if (hi > maxDist) return lo;
        for (int i = 0; i < 10; i++) {
            double mid = 0.5 * (lo + hi);
            if (isFreeExact(px + dx * mid, py + dy * mid, hw, hh, walls)) lo = mid; else hi = mid;
        }
        return lo;
    }

    private static double climbExtreme(double sx, double sy, double sign, double nx, double ny,
                                       double hw, double hh, List<double[]> walls) {
        double[][] dirs = new double[9][];
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(45.0 * k);
            dirs[k] = new double[]{Math.cos(a), Math.sin(a)};
        }
        dirs[8] = new double[]{sign * nx, sign * ny};
        double px = sx, py = sy;
        for (int it = 0; it < 10; it++) {
            boolean moved = false;
            for (double[] d : dirs) {
                if (sign * (nx * d[0] + ny * d[1]) <= 1e-6) continue;
                double t = marchExact(px, py, d[0], d[1], 4.0, hw, hh, walls);
                if (t > 1e-4) {
                    px += d[0] * t;
                    py += d[1] * t;
                    moved = true;
                }
            }
            if (!moved) break;
        }
        return nx * px + ny * py;
    }

    private static double[] exactEdgeSpan(CellRegion cell, double nx, double ny, double hw, double hh,
                                          List<double[]> walls, double effHalfBar) {
        double[] coarse = cell.projectBounds(nx, ny, effHalfBar);
        if (cell.openPoints.isEmpty()) return coarse;
        double[] lo = null, hi = null;
        double loP = Double.POSITIVE_INFINITY, hiP = Double.NEGATIVE_INFINITY;
        for (double[] pt : cell.openPoints) {
            double pr = nx * pt[0] + ny * pt[1];
            if (pr < loP) { loP = pr; lo = pt; }
            if (pr > hiP) { hiP = pr; hi = pt; }
        }
        double minP = climbExtreme(lo[0], lo[1], -1.0, nx, ny, hw, hh, walls);
        double maxP = climbExtreme(hi[0], hi[1], 1.0, nx, ny, hw, hh, walls);
        if (maxP - minP < effHalfBar * 2.0 || maxP - minP > (coarse[1] - coarse[0]) + 2.5) return coarse;
        return new double[]{minP, maxP};
    }

    private static boolean hitsWallSegments(double px, double py, List<double[]> walls, double pad) {
        if (walls == null || walls.isEmpty()) return false;
        double effPad = Math.max(0.15, pad);
        for (double[] w : walls) {
            double x1 = w[0], y1 = w[1], x2 = w[2], y2 = w[3];
            double dx = x2 - x1, dy = y2 - y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = ((px - x1) * dx + (py - y1) * dy) / lenSq;
            t = Math.max(0.0, Math.min(1.0, t));
            double cx = x1 + t * dx;
            double cy = y1 + t * dy;
            double r = (w.length > 4) ? Math.max(effPad, w[4]) : effPad;
            double ddx = px - cx, ddy = py - cy;
            if (ddx * ddx + ddy * ddy < r * r) {
                return true;
            }
        }
        return false;
    }

    private static double clamp(double v, double min, double max) {
        if (min > max) return (min + max) / 2.0;
        return Math.max(min, Math.min(max, v));
    }

    private static double snapToNearest45(double deg) {
        double[] candidates = new double[]{-135.0, -90.0, -45.0, 0.0, 45.0, 90.0, 135.0, 180.0};
        double best = 0.0;
        double bestDiff = Double.MAX_VALUE;
        for (double cand : candidates) {
            double diff = Math.abs(normalizeDiffDeg(deg, cand));
            if (diff < bestDiff) {
                bestDiff = diff;
                best = cand;
            }
        }
        return best;
    }

    private static double normalizeDiffDeg(double a, double b) {
        double d = (a - b) % 360.0;
        if (d > 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }

    private static ProjectModel.CutPiece addPiece(ProjectModel m, int strokeIdx, int memberIdx, double len, String desc,
                                                double x1, double y1, double x2, double y2) {
        ProjectModel.CutPiece piece = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listPiece = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        listPiece.sourceStrokeIndex = strokeIdx;
        listPiece.generatedMemberIndex = memberIdx;
        m.cutList.add(listPiece);
        return piece;
    }

    private static double[] clipSegmentToBox(double x1, double y1, double x2, double y2,
                                            double xMin, double xMax, double yMin, double yMax) {
        if (xMin > xMax || yMin > yMax) return null;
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
            m.cornerAngleSummary = "Marco 90° | Tubo: 45° ambos extremos (Tronzadora: 45°)";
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
            m.cornerAngleSummary = "Marco 90° a tope | Tubo: 90° recto (Tronzadora: 0°)";
            double sideLen = Math.max(1.0, hOut - 2.0 * f);
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, wOut,
                    "Ext. A/B: 90° tubo (0° tronz.) [Cabezales]", 0, 0, 0, 0));
            m.cutList.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 2, sideLen,
                    "Ext. A/B: 90° tubo (0° tronz.) [Laterales]", 0, 0, 0, 0));
        }

        m.clearSpacingCm = 0;
        m.centerToCenterSpacingCm = 0;
        m.spacingAdvisory = "Nota: 'tubo' = ángulo respecto al eje del perfil; 'tronz.' = escala de tronzadora.";

        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH || m.infillType == ProjectModel.InfillType.NONE) {
            return;
        }

        int count = Math.max(0, m.infillCount);
        double inW = m.innerWidthCm;
        double inH = m.innerHeightCm;
        double barW = m.infillFaceCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            ProjectModel.CutPiece hPiece = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inW,
                    "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", -inW / 2.0, 0, inW / 2.0, 0);
            hPiece.cutAngleADeg = 90.0;
            hPiece.cutAngleBDeg = 90.0;
            m.innerSegments.add(hPiece);

            ProjectModel.CutPiece vPiece = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, inH,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0);
            vPiece.cutAngleADeg = 90.0;
            vPiece.cutAngleBDeg = 90.0;
            m.innerSegments.add(vPiece);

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

            ProjectModel.CutPiece d1 = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0);
            d1.cutAngleADeg = cutEnd;
            d1.cutAngleBDeg = cutEnd;
            m.innerSegments.add(d1);

            ProjectModel.CutPiece d2 = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0);
            d2.cutAngleADeg = cutEnd;
            d2.cutAngleBDeg = cutEnd;
            m.innerSegments.add(d2);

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
                ProjectModel.CutPiece ray = new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, len, cutsDesc,
                        ux * hubR, uy * hubR, tx, ty
                );
                ray.cutAngleADeg = centerCut;
                ray.cutAngleBDeg = 90.0;
                m.innerSegments.add(ray);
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
                ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, inH,
                        "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                        cx, -inH / 2.0, cx, inH / 2.0
                );
                p.cutAngleADeg = 90.0;
                p.cutAngleBDeg = 90.0;
                m.innerSegments.add(p);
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
                ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, inW,
                        "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                        -inW / 2.0, cy, inW / 2.0, cy
                );
                p.cutAngleADeg = 90.0;
                p.cutAngleBDeg = 90.0;
                m.innerSegments.add(p);
            }
            m.cutList.add(new ProjectModel.CutPiece(
                    "Interior", m.infillProfileName, count, inW,
                    "Izq/Der: 90° tubo (0° tronz.) [Horizontales]", 0, 0, 0, 0
            ));
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            addDiagonalDirection(m, inW, inH, barW, count, true, "Diag. /");
            if (m.enableSecondDirection && m.secondCount > 0) {
                addDiagonalDirection(m, inW, inH, barW, m.secondCount, false, "Diag. \\\\");
            }
        }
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
                    ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, desc, seg[0], seg[1], seg[2], seg[3]
                    );
                    p.cutAngleADeg = 45.0;
                    p.cutAngleBDeg = 45.0;
                    m.innerSegments.add(p);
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
                "Esquina %.1f° | Tubo: %.1f° (Tronzadora: %.1f°)",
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
            ProjectModel.CutPiece s = new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, sideOut, "",
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            );
            s.cutAngleADeg = cutAngleFromPipe;
            s.cutAngleBDeg = cutAngleFromPipe;
            m.outerSegments.add(s);
        }

        m.cutList.add(new ProjectModel.CutPiece(
                "Marco", m.frameProfileName, n, sideOut,
                String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle),
                0, 0, 0, 0
        ));

        if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH || m.infillType == ProjectModel.InfillType.NONE) {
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

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                double lenH = xH[1] - xH[0];
                ProjectModel.CutPiece pH = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", xH[0], 0, xH[1], 0);
                pH.cutAngleADeg = cutAngleFromPipe;
                pH.cutAngleBDeg = cutAngleFromPipe;
                m.innerSegments.add(pH);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", 0, 0, 0, 0));
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                ProjectModel.CutPiece pV = new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1]);
                pV.cutAngleADeg = cutAngleFromPipe;
                pV.cutAngleBDeg = cutAngleFromPipe;
                m.innerSegments.add(pV);
                m.cutList.add(new ProjectModel.CutPiece("Interior", m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, 0, 0, 0));
            }
            m.spacingAdvisory = "Cruz (+): barras horizontal y vertical al centro con corte 90° (0° tronzadora).";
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
                        "Centro: %.1f° tubo (%.1f° tronz.) | Borde: a tope", centerCut, centerSaw);
                ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, tx, ty
                );
                p.cutAngleADeg = centerCut;
                p.cutAngleBDeg = cutAngleFromPipe;
                m.innerSegments.add(p);
                m.cutList.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, 0, 0
                ));
            }
            m.spacingAdvisory = String.format(Locale.US,
                    "Equis / Radios (%d tramos): centro a %.1f° tubo (%.1f° tronzadora).",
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
                ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, rayLen, cutsDesc, x1, y1, x2, y2
                );
                p.cutAngleADeg = centerCut;
                p.cutAngleBDeg = outerCut;
                m.innerSegments.add(p);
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

                    boolean isDiag = Math.abs(Math.abs(rotDeg) - 45.0) < 0.1;
                    String angleTag = isDiag
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    ProjectModel.CutPiece p = new ProjectModel.CutPiece(
                            "Interior", m.infillProfileName, 1, len, angleTag, x1, y1, x2, y2
                    );
                    p.cutAngleADeg = isDiag ? 45.0 : cutAngleFromPipe;
                    p.cutAngleBDeg = isDiag ? 45.0 : cutAngleFromPipe;
                    m.innerSegments.add(p);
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
        String gapStr = LocalizationHelper.formatShortLength(gap, m.unitSystem);
        String c2cStr = LocalizationHelper.formatShortLength(gap + barW, m.unitSystem);
        if (gap <= 0.5) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre: %s. Sugerido: hasta %d perfiles.", gapStr, maxRecommended);
        } else if (gap < 8.0) {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre de %s (cerrada). Sugerido: hasta %d perfiles.", gapStr, maxRecommended);
        } else {
            m.spacingAdvisory = String.format(Locale.US,
                    "Luz libre entre barrotes: %s (centro a centro: %s).", gapStr, c2cStr);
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
            ProjectModel m, String roleTitle, String profileDesc, List<Double> pieces,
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
                    layouts.add(new StringBuilder("Pieza larga " + LocalizationHelper.formatShortLength(p, m.unitSystem)));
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
                layouts.add(new StringBuilder(LocalizationHelper.formatShortLength(p, m.unitSystem)));
            } else {
                double rem = remainingPerBar.get(bestIdx);
                double remAfter = Math.max(0.0, rem - pieceWithKerf);
                remainingPerBar.set(bestIdx, remAfter);
                layouts.get(bestIdx).append(" + ").append(LocalizationHelper.formatShortLength(p, m.unitSystem));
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
                    "Tramo #%d: [%s] -> Sobrante: %s (%s)",
                    i + 1,
                    layouts.get(i).toString(),
                    LocalizationHelper.formatShortLength(rem, m.unitSystem),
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
