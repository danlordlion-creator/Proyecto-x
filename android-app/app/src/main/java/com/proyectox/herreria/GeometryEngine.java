package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;
    public static final double MIN_GAP_CM = 1.0;

    private static class WallMember {
        final double x1, y1, x2, y2;
        final double ux, uy;
        final double nx, ny;
        final double halfThickness;
        final String label;
        final boolean outerBorder;

        WallMember(double x1, double y1, double x2, double y2, double halfThickness,
                   String label, boolean outerBorder) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            double dx = x2 - x1;
            double dy = y2 - y1;
            double len = Math.hypot(dx, dy);
            if (len > 1e-6) {
                this.ux = dx / len;
                this.uy = dy / len;
            } else {
                this.ux = 1.0;
                this.uy = 0.0;
            }
            this.nx = -this.uy;
            this.ny = this.ux;
            this.halfThickness = Math.max(0.05, halfThickness);
            this.label = label;
            this.outerBorder = outerBorder;
        }
    }

    private static class CapIntersection {
        final double hitX;
        final double hitY;
        final double wallUx;
        final double wallUy;
        final double wallNx;
        final double wallNy;
        final double pipeAngleDeg;
        final double sawAngleDeg;
        final String limitingLabel;
        final double[] leftPt;
        final double[] rightPt;
        final double[] centerPt;

        CapIntersection(double hitX, double hitY, double wallUx, double wallUy,
                        double wallNx, double wallNy, double pipeAngleDeg, double sawAngleDeg,
                        String limitingLabel, double[] leftPt, double[] rightPt, double[] centerPt) {
            this.hitX = hitX;
            this.hitY = hitY;
            this.wallUx = wallUx;
            this.wallUy = wallUy;
            this.wallNx = wallNx;
            this.wallNy = wallNy;
            this.pipeAngleDeg = pipeAngleDeg;
            this.sawAngleDeg = sawAngleDeg;
            this.limitingLabel = limitingLabel;
            this.leftPt = leftPt;
            this.rightPt = rightPt;
            this.centerPt = centerPt;
        }
    }

    public static void calculate(ProjectModel m) {
        if (m == null) return;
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

    private static double[] clipStrokeToInnerBox(double x0, double y0, double x1, double y1, double hw, double hh) {
        double t0 = 0.0;
        double t1 = 1.0;
        double dx = x1 - x0;
        double dy = y1 - y0;
        double[] p = new double[]{-dx, dx, -dy, dy};
        double[] q = new double[]{x0 + hw, hw - x0, y0 + hh, hh - y0};

        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1e-9) {
                if (q[i] < 0.0) return null;
            } else {
                double t = q[i] / p[i];
                if (p[i] < 0.0) {
                    if (t > t1) return null;
                    if (t > t0) t0 = t;
                } else {
                    if (t < t0) return null;
                    if (t < t1) t1 = t;
                }
            }
        }
        if (t0 > t1) return null;
        return new double[]{
                x0 + t0 * dx, y0 + t0 * dy,
                x0 + t1 * dx, y0 + t1 * dy
        };
    }

    private static double[] findStrokeAnchorInsideFrame(ProjectModel.CustomStroke stroke, double hw, double hh) {
        List<double[]> pts = stroke.pointsCm;
        double[] first = pts.get(0);
        double[] last = pts.get(pts.size() - 1);

        double[] clipped = clipStrokeToInnerBox(first[0], first[1], last[0], last[1], hw - 0.1, hh - 0.1);
        if (clipped != null) {
            return new double[]{
                    0.5 * (clipped[0] + clipped[2]),
                    0.5 * (clipped[1] + clipped[3])
            };
        }

        double sumX = 0.0, sumY = 0.0;
        int count = 0;
        for (double[] pt : pts) {
            if (Math.abs(pt[0]) <= hw - 0.1 && Math.abs(pt[1]) <= hh - 0.1) {
                sumX += pt[0];
                sumY += pt[1];
                count++;
            }
        }
        if (count > 0) {
            return new double[]{sumX / count, sumY / count};
        }

        return new double[]{
                clamp(0.5 * (first[0] + last[0]), -hw + 0.25, hw - 0.25),
                clamp(0.5 * (first[1] + last[1]), -hh + 0.25, hh - 0.25)
        };
    }

    private static void appendCustomStrokes(ProjectModel m, double inW, double inH) {
        if (m.customStrokes.isEmpty()) return;
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double barW = Math.max(0.5, m.infillFaceCm);
        double halfBar = barW / 2.0;
        double minGap = MIN_GAP_CM;

        int activeIdx = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                ? m.activeStrokeIndex : m.customStrokes.size() - 1;

        List<ProjectModel.CutPiece> frozenPieces = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        int activeMaxCopies = 1;

        double activeGroupGap = 0.0;
        boolean hasActiveGroupGap = false;
        double activeAngA = 90.0;
        double activeAngB = 90.0;
        int activePlacedCount = 0;
        int activeRequestedCount = 1;

        double fallbackGap = 0.0;
        int fallbackSamples = 0;

        double frameHalf = Math.max(0.25, m.frameFaceCm * 0.5);
        double innerHalf = Math.max(0.25, m.infillFaceCm * 0.5);

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);
            double dx = p1[0] - p0[0];
            double dy = p1[1] - p0[1];
            if (Math.hypot(dx, dy) < 0.5) continue;

            double[] anchor = findStrokeAnchorInsideFrame(stroke, hw, hh);
            double sMidX = anchor[0];
            double sMidY = anchor[1];

            double drawnDeg = Math.toDegrees(Math.atan2(dy, dx));
            double snappedDeg = snapToNearest45(drawnDeg);
            boolean isStraight = (Math.abs(snappedDeg % 90.0) < 1.0);

            double finalDeg = snappedDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg;
            double rad = Math.toRadians(finalDeg);

            double ux = Math.cos(rad);
            double uy = Math.sin(rad);
            double nx = -uy;
            double ny = ux;

            List<WallMember> compartmentWalls = new ArrayList<>();
            compartmentWalls.add(new WallMember(-hw, -hh, hw, -hh, frameHalf, "Marco Inferior", true));
            compartmentWalls.add(new WallMember(hw, -hh, hw, hh, frameHalf, "Marco Derecho", true));
            compartmentWalls.add(new WallMember(hw, hh, -hw, hh, frameHalf, "Marco Superior", true));
            compartmentWalls.add(new WallMember(-hw, hh, -hw, -hh, frameHalf, "Marco Izquierdo", true));
            for (ProjectModel.CutPiece fp : frozenPieces) {
                compartmentWalls.add(new WallMember(fp.x1, fp.y1, fp.x2, fp.y2, innerHalf,
                        fp.profileName + " previo", false));
            }

            List<double[]> compPoly = buildExactCompartmentPolygon(
                    sMidX, sMidY, hw, hh, compartmentWalls, innerHalf
            );
            if (compPoly.size() < 3) continue;

            double[] seedPt = projectSeedInsidePolygon(sMidX, sMidY, compPoly, compartmentWalls, innerHalf * 0.5);
            double seedX = seedPt[0];
            double seedY = seedPt[1];

            double minProj = Double.POSITIVE_INFINITY;
            double maxProj = Double.NEGATIVE_INFINITY;
            for (double[] v : compPoly) {
                double p = nx * v[0] + ny * v[1];
                if (p < minProj) minProj = p;
                if (p > maxProj) maxProj = p;
            }

            double totalSpan = maxProj - minProj;
            if (totalSpan < barW + 0.2) continue;

            int maxTheoretical = Math.max(1, Math.min(40,
                    (int) Math.floor((totalSpan - minGap) / (barW + minGap))));
            int validMaxCopies = 1;
            for (int cand = maxTheoretical; cand >= 1; cand--) {
                if (canFitAllMembersInCompartment(cand, minProj, maxProj, barW, minGap,
                        seedX, seedY, ux, uy, nx, ny, compPoly)) {
                    validMaxCopies = cand;
                    break;
                }
            }

            if (idx == activeIdx) {
                activeMaxCopies = validMaxCopies;
                activeRequestedCount = Math.max(1, stroke.copies);
            }

            int requested = Math.max(1, stroke.copies);
            int targetCount = Math.max(1, Math.min(Math.min(40, requested), validMaxCopies));

            double uniformGap = (targetCount == 1)
                    ? Math.max(0.0, (totalSpan - barW) * 0.5)
                    : Math.max(minGap, (totalSpan - targetCount * barW) / (targetCount + 1.0));
            double pitch = uniformGap + barW;
            double seedProj = nx * seedX + ny * seedY;

            List<ProjectModel.CutPiece> placedInGroup = new ArrayList<>();
            String modeLabel = isStraight ? "Recta" : "Diagonal";

            for (int c = 1; c <= targetCount; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double lineProj = (targetCount == 1)
                        ? (0.5 * (minProj + maxProj))
                        : (minProj + uniformGap + halfBar + (c - 1) * pitch);

                double ox = seedX + nx * (lineProj - seedProj);
                double oy = seedY + ny * (lineProj - seedProj);

                double[] spanCenter = intersectLineWithPolygon(ox, oy, ux, uy, compPoly);
                double[] spanLeft = intersectLineWithPolygon(ox - nx * halfBar, oy - ny * halfBar, ux, uy, compPoly);
                double[] spanRight = intersectLineWithPolygon(ox + nx * halfBar, oy + ny * halfBar, ux, uy, compPoly);

                if (spanCenter == null || spanLeft == null || spanRight == null) {
                    continue;
                }

                double tStart = Math.max(spanCenter[0], Math.max(spanLeft[0], spanRight[0]));
                double tEnd = Math.min(spanCenter[1], Math.min(spanLeft[1], spanRight[1]));
                if (tEnd - tStart < Math.max(barW * 0.75, 1.2)) {
                    continue;
                }

                CapIntersection capA = computeEndCapGeometry(
                        ox, oy, ux, uy, nx, ny, halfBar, tStart, true, compPoly, compartmentWalls
                );
                CapIntersection capB = computeEndCapGeometry(
                        ox, oy, ux, uy, nx, ny, halfBar, tEnd, false, compPoly, compartmentWalls
                );

                double[][] contour = new double[][]{
                        capA.leftPt,
                        capA.rightPt,
                        capB.rightPt,
                        capB.leftPt
                };

                if (!isContourInsideCompartment(contour, compPoly)) {
                    double[] aL = new double[]{ox - nx * halfBar + ux * spanLeft[0], oy - ny * halfBar + uy * spanLeft[0]};
                    double[] aR = new double[]{ox + nx * halfBar + ux * spanRight[0], oy + ny * halfBar + uy * spanRight[0]};
                    double[] bR = new double[]{ox + nx * halfBar + ux * spanRight[1], oy + ny * halfBar + uy * spanRight[1]};
                    double[] bL = new double[]{ox - nx * halfBar + ux * spanLeft[1], oy - ny * halfBar + uy * spanLeft[1]};
                    contour = new double[][]{aL, aR, bR, bL};
                }

                double pAx = 0.5 * (contour[0][0] + contour[1][0]);
                double pAy = 0.5 * (contour[0][1] + contour[1][1]);
                double pBx = 0.5 * (contour[2][0] + contour[3][0]);
                double pBy = 0.5 * (contour[2][1] + contour[3][1]);

                double centerLen = Math.hypot(pBx - pAx, pBy - pAy);
                double edgeLeftLen = Math.hypot(contour[3][0] - contour[0][0], contour[3][1] - contour[0][1]);
                double edgeRightLen = Math.hypot(contour[2][0] - contour[1][0], contour[2][1] - contour[1][1]);
                double realCutLen = Math.max(centerLen, Math.max(edgeLeftLen, edgeRightLen));
                if (realCutLen < Math.max(barW * 0.75, 1.2)) continue;

                String cutDesc = String.format(Locale.US,
                        "Ext. A: %.1f° tubo (%.1f° tronz., %s) | Ext. B: %.1f° tubo (%.1f° tronz., %s) [%s #%d]",
                        capA.pipeAngleDeg, capA.sawAngleDeg, capA.limitingLabel,
                        capB.pipeAngleDeg, capB.sawAngleDeg, capB.limitingLabel,
                        modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addCustomPiece(
                        m, idx, c, realCutLen, cutDesc,
                        pAx, pAy, pBx, pBy, ux, uy,
                        barW, m.infillDepthCm, capA, capB, contour
                );
                placedInGroup.add(piece);
                totalPiecesAdded++;
            }

            if (!placedInGroup.isEmpty()) {
                fallbackGap += uniformGap;
                fallbackSamples++;
                if (idx == activeIdx) {
                    activeGroupGap = uniformGap;
                    hasActiveGroupGap = true;
                    activePlacedCount = placedInGroup.size();
                    ProjectModel.CutPiece midPiece = placedInGroup.get(placedInGroup.size() / 2);
                    activeAngA = midPiece.cutAngleADeg;
                    activeAngB = midPiece.cutAngleBDeg;
                }
            }
            frozenPieces.addAll(placedInGroup);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        if (totalPiecesAdded > 0 && (hasActiveGroupGap || fallbackSamples > 0)) {
            double reportedGap = hasActiveGroupGap ? activeGroupGap : (fallbackGap / fallbackSamples);
            m.clearSpacingCm = reportedGap;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            int shownCount = hasActiveGroupGap ? activePlacedCount : act.copies;
            String limitSuffix = (activeRequestedCount > activeMaxCopies)
                    ? String.format(Locale.US, " | Límite real: %d pz", activeMaxCopies)
                    : "";
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d (%+.0f°): %d pz | Luz libre: %s | Tubo A:%.1f° B:%.1f° (Tronz. A:%.1f° B:%.1f°)%s",
                    activeIdx + 1, act.angleOffsetDeg, shownCount,
                    LocalizationHelper.formatShortLength(Math.max(0.0, reportedGap), m.unitSystem),
                    activeAngA, activeAngB,
                    Math.abs(90.0 - activeAngA), Math.abs(90.0 - activeAngB), limitSuffix);
        }
    }

    private static boolean canFitAllMembersInCompartment(int count,
                                                        double minProj, double maxProj,
                                                        double barW, double minGap,
                                                        double seedX, double seedY,
                                                        double ux, double uy, double nx, double ny,
                                                        List<double[]> compPoly) {
        double totalSpan = maxProj - minProj;
        double halfBar = barW * 0.5;
        if (count == 1) {
            return totalSpan >= barW;
        }
        double uniformGap = (totalSpan - count * barW) / (count + 1.0);
        if (uniformGap < minGap - 1e-4) return false;

        double pitch = uniformGap + barW;
        double seedProj = nx * seedX + ny * seedY;
        double minValidLen = Math.max(barW * 0.85, 1.5);

        for (int c = 1; c <= count; c++) {
            double lineProj = minProj + uniformGap + halfBar + (c - 1) * pitch;
            if (lineProj - halfBar < minProj + minGap - 1e-3 || lineProj + halfBar > maxProj - minGap + 1e-3) {
                return false;
            }
            double ox = seedX + nx * (lineProj - seedProj);
            double oy = seedY + ny * (lineProj - seedProj);

            double[] spanCenter = intersectLineWithPolygon(ox, oy, ux, uy, compPoly);
            double[] spanLeft = intersectLineWithPolygon(ox - nx * halfBar, oy - ny * halfBar, ux, uy, compPoly);
            double[] spanRight = intersectLineWithPolygon(ox + nx * halfBar, oy + ny * halfBar, ux, uy, compPoly);
            if (spanCenter == null || spanLeft == null || spanRight == null) return false;

            double tStart = Math.max(spanCenter[0], Math.max(spanLeft[0], spanRight[0]));
            double tEnd = Math.min(spanCenter[1], Math.min(spanLeft[1], spanRight[1]));
            if (tEnd - tStart < minValidLen) {
                return false;
            }
        }
        return true;
    }

    private static List<double[]> buildExactCompartmentPolygon(double seedX, double seedY,
                                                             double hw, double hh,
                                                             List<WallMember> walls,
                                                             double wallClearance) {
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{-hw, -hh});
        poly.add(new double[]{hw, -hh});
        poly.add(new double[]{hw, hh});
        poly.add(new double[]{-hw, hh});

        double pad = Math.max(0.2, wallClearance);
        for (WallMember w : walls) {
            if (w.outerBorder) continue;

            double segLen = Math.hypot(w.x2 - w.x1, w.y2 - w.y1);
            if (segLen < 1e-4) continue;
            double proj = ((seedX - w.x1) * w.ux + (seedY - w.y1) * w.uy);
            double tClamped = clamp(proj, 0.0, segLen);
            double cx = w.x1 + w.ux * tClamped;
            double cy = w.y1 + w.uy * tClamped;
            double dist = Math.hypot(seedX - cx, seedY - cy);

            if (dist > pad * 0.25 && wallCrossesPolygon(w, poly)) {
                double sideVal = (seedX - w.x1) * w.nx + (seedY - w.y1) * w.ny;
                if (Math.abs(sideVal) > 1e-5) {
                    double hnx = (sideVal >= 0) ? w.nx : -w.nx;
                    double hny = (sideVal >= 0) ? w.ny : -w.ny;
                    double shift = Math.max(pad, w.halfThickness);
                    double px = w.x1 + hnx * shift;
                    double py = w.y1 + hny * shift;
                    List<double[]> clipped = clipPolygonHalfPlane(poly, px, py, hnx, hny);
                    if (clipped.size() >= 3 && pointInPolygon(seedX, seedY, clipped)) {
                        poly = clipped;
                    }
                }
            }
        }
        return poly;
    }

    private static boolean wallCrossesPolygon(WallMember w, List<double[]> poly) {
        double minD = Double.POSITIVE_INFINITY;
        double maxD = Double.NEGATIVE_INFINITY;
        for (double[] v : poly) {
            double d = (v[0] - w.x1) * w.nx + (v[1] - w.y1) * w.ny;
            if (d < minD) minD = d;
            if (d > maxD) maxD = d;
        }
        return (minD < -1e-3 && maxD > 1e-3);
    }

    private static List<double[]> clipPolygonHalfPlane(List<double[]> poly,
                                                       double px, double py,
                                                       double hnx, double hny) {
        List<double[]> out = new ArrayList<>();
        int n = poly.size();
        for (int i = 0; i < n; i++) {
            double[] a = poly.get(i);
            double[] b = poly.get((i + 1) % n);
            double da = (a[0] - px) * hnx + (a[1] - py) * hny;
            double db = (b[0] - px) * hnx + (b[1] - py) * hny;
            if (da >= -1e-7) {
                out.add(new double[]{a[0], a[1]});
            }
            if ((da >= -1e-7 && db < -1e-7) || (da < -1e-7 && db >= -1e-7)) {
                double denom = da - db;
                if (Math.abs(denom) > 1e-12) {
                    double t = clamp(da / denom, 0.0, 1.0);
                    out.add(new double[]{a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])});
                }
            }
        }
        return out;
    }

    private static boolean pointInPolygon(double x, double y, List<double[]> poly) {
        boolean inside = false;
        int n = poly.size();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double xi = poly.get(i)[0], yi = poly.get(i)[1];
            double xj = poly.get(j)[0], yj = poly.get(j)[1];
            boolean intersect = ((yi > y) != (yj > y)) &&
                    (x < (xj - xi) * (y - yi) / ((yj - yi) == 0 ? 1e-12 : (yj - yi)) + xi);
            if (intersect) inside = !inside;
        }
        return inside;
    }

    private static boolean isContourInsideCompartment(double[][] contour, List<double[]> poly) {
        if (contour == null || contour.length < 4) return false;
        double cx = 0.0, cy = 0.0;
        for (double[] v : poly) {
            cx += v[0];
            cy += v[1];
        }
        cx /= poly.size();
        cy /= poly.size();

        for (double[] pt : contour) {
            double tx = pt[0] + (cx - pt[0]) * 1e-4;
            double ty = pt[1] + (cy - pt[1]) * 1e-4;
            if (!pointInPolygon(tx, ty, poly)) {
                return false;
            }
        }
        return true;
    }

    private static double[] projectSeedInsidePolygon(double sx, double sy,
                                                     List<double[]> poly,
                                                     List<WallMember> walls,
                                                     double pad) {
        if (pointInPolygon(sx, sy, poly) && !hitsWallMembers(sx, sy, walls, pad)) {
            return new double[]{sx, sy};
        }
        double cx = 0.0, cy = 0.0;
        for (double[] v : poly) {
            cx += v[0];
            cy += v[1];
        }
        cx /= poly.size();
        cy /= poly.size();
        for (int step = 1; step <= 25; step++) {
            double alpha = step / 25.0;
            double tx = sx + (cx - sx) * alpha;
            double ty = sy + (cy - sy) * alpha;
            if (pointInPolygon(tx, ty, poly) && !hitsWallMembers(tx, ty, walls, pad * 0.8)) {
                return new double[]{tx, ty};
            }
        }
        return new double[]{cx, cy};
    }

    private static boolean hitsWallMembers(double px, double py, List<WallMember> walls, double pad) {
        for (WallMember w : walls) {
            if (w.outerBorder) continue;
            double dx = w.x2 - w.x1, dy = w.y2 - w.y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = clamp(((px - w.x1) * dx + (py - w.y1) * dy) / lenSq, 0.0, 1.0);
            double cx = w.x1 + t * dx;
            double cy = w.y1 + t * dy;
            if (Math.hypot(px - cx, py - cy) < pad + w.halfThickness * 0.4) {
                return true;
            }
        }
        return false;
    }

    private static double[] intersectLineWithPolygon(double ox, double oy,
                                                     double ux, double uy,
                                                     List<double[]> poly) {
        double tEnter = Double.NEGATIVE_INFINITY;
        double tExit = Double.POSITIVE_INFINITY;
        int n = poly.size();
        for (int i = 0; i < n; i++) {
            double[] a = poly.get(i);
            double[] b = poly.get((i + 1) % n);
            double edx = b[0] - a[0];
            double edy = b[1] - a[1];
            double denom = ux * edy - uy * edx;
            double qpx = a[0] - ox;
            double qpy = a[1] - oy;
            if (Math.abs(denom) < 1e-9) {
                double inward = qpx * (-edy) + qpy * edx;
                if (inward < -1e-5) return null;
            } else {
                double t = (qpx * edy - qpy * edx) / denom;
                if (denom > 0) {
                    if (t > tEnter) tEnter = t;
                } else {
                    if (t < tExit) tExit = t;
                }
            }
        }
        if (Double.isInfinite(tEnter) || Double.isInfinite(tExit) || tExit <= tEnter + 1e-5) {
            return null;
        }
        return new double[]{tEnter, tExit};
    }

    private static CapIntersection computeEndCapGeometry(double ox, double oy,
                                                       double ux, double uy,
                                                       double nx, double ny,
                                                       double halfBar,
                                                       double tNominal,
                                                       boolean isStart,
                                                       List<double[]> compPoly,
                                                       List<WallMember> walls) {
        double dirSign = isStart ? -1.0 : 1.0;
        double rayUx = ux * dirSign;
        double rayUy = uy * dirSign;

        double bestWallUx = -nx, bestWallUy = -ny;
        double bestWallNx = ux, bestWallNy = uy;
        String bestLabel = "Marco";

        double cx = ox + ux * tNominal;
        double cy = oy + uy * tNominal;

        double bestDist = Double.POSITIVE_INFINITY;
        for (WallMember w : walls) {
            double segLen = Math.hypot(w.x2 - w.x1, w.y2 - w.y1);
            if (segLen < 1e-6) continue;
            double proj = clamp(((cx - w.x1) * w.ux + (cy - w.y1) * w.uy), 0.0, segLen);
            double px = w.x1 + w.ux * proj;
            double py = w.y1 + w.uy * proj;
            double d = Math.hypot(cx - px, cy - py);
            if (d < bestDist) {
                bestDist = d;
                bestWallUx = w.ux;
                bestWallUy = w.uy;
                bestWallNx = w.nx;
                bestWallNy = w.ny;
                bestLabel = w.label;
            }
        }

        int n = compPoly.size();
        for (int i = 0; i < n; i++) {
            double[] a = compPoly.get(i);
            double[] b = compPoly.get((i + 1) % n);
            double edx = b[0] - a[0];
            double edy = b[1] - a[1];
            double elen = Math.hypot(edx, edy);
            if (elen < 1e-6) continue;
            double eProj = clamp(((cx - a[0]) * edx + (cy - a[1]) * edy) / (elen * elen), 0.0, 1.0);
            double px = a[0] + eProj * edx;
            double py = a[1] + eProj * edy;
            double d = Math.hypot(cx - px, cy - py);
            if (d < bestDist) {
                bestDist = d;
                bestWallUx = edx / elen;
                bestWallUy = edy / elen;
                bestWallNx = -bestWallUy;
                bestWallNy = bestWallUx;
                bestLabel = "División";
            }
        }

        double dot = Math.abs(ux * bestWallUx + uy * bestWallUy);
        double pipeAngleDeg = Math.toDegrees(Math.acos(clamp(dot, 0.0, 1.0)));
        if (pipeAngleDeg < 2.0) pipeAngleDeg = 90.0;
        double sawAngleDeg = Math.abs(90.0 - pipeAngleDeg);

        double lOx = ox - nx * halfBar;
        double lOy = oy - ny * halfBar;
        double rOx = ox + nx * halfBar;
        double rOy = oy + ny * halfBar;

        double maxRange = Math.max(5.0, halfBar * 4.0);
        double tCenterHit = intersectRayWithPlane(ox, oy, rayUx, rayUy, cx, cy, bestWallNx, bestWallNy, 0.0, maxRange);
        double tLeftHit = intersectRayWithPlane(lOx, lOy, rayUx, rayUy, cx, cy, bestWallNx, bestWallNy,
                isStart ? -tNominal : tNominal, maxRange);
        double tRightHit = intersectRayWithPlane(rOx, rOy, rayUx, rayUy, cx, cy, bestWallNx, bestWallNy,
                isStart ? -tNominal : tNominal, maxRange);

        double[] centerPt = new double[]{ox + rayUx * tCenterHit, oy + rayUy * tCenterHit};
        double[] leftPt = new double[]{lOx + rayUx * tLeftHit, lOy + rayUy * tLeftHit};
        double[] rightPt = new double[]{rOx + rayUx * tRightHit, rOy + rayUy * tRightHit};

        return new CapIntersection(
                centerPt[0], centerPt[1],
                bestWallUx, bestWallUy, bestWallNx, bestWallNy,
                pipeAngleDeg, sawAngleDeg, bestLabel,
                leftPt, rightPt, centerPt
        );
    }

    private static double intersectRayWithPlane(double rox, double roy, double rux, double ruy,
                                                  double plx, double ply, double pnx, double pny,
                                                  double baseT, double maxDelta) {
        double denom = rux * pnx + ruy * pny;
        if (Math.abs(denom) < 1e-6) return baseT;
        double num = (plx - rox) * pnx + (ply - roy) * pny;
        double t = num / denom;
        if (Double.isNaN(t) || Double.isInfinite(t)) return baseT;
        return clamp(t, baseT - maxDelta, baseT + maxDelta);
    }

    private static double[][] buildCutContourFromCaps(double x1, double y1, double x2, double y2,
                                                     double widthCm, double cutAngleADeg, double cutAngleBDeg) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        double hw = Math.max(0.25, widthCm * 0.5);
        if (len < 1e-6) {
            return new double[][]{
                    {x1 - hw, y1 - hw}, {x1 + hw, y1 - hw}, {x1 + hw, y1 + hw}, {x1 - hw, y1 + hw}
            };
        }
        double ux = dx / len;
        double uy = dy / len;
        double nx = -uy;
        double ny = ux;

        double skewA = (cutAngleADeg < 89.5 && cutAngleADeg > 3.0)
                ? (hw / Math.tan(Math.toRadians(cutAngleADeg))) : 0.0;
        double skewB = (cutAngleBDeg < 89.5 && cutAngleBDeg > 3.0)
                ? (hw / Math.tan(Math.toRadians(cutAngleBDeg))) : 0.0;

        return new double[][]{
                {x1 - ux * skewA - nx * hw, y1 - uy * skewA - ny * hw},
                {x1 + ux * skewA + nx * hw, y1 + uy * skewA + ny * hw},
                {x2 + ux * skewB + nx * hw, y2 + uy * skewB + ny * hw},
                {x2 - ux * skewB - nx * hw, y2 - uy * skewB - ny * hw}
        };
    }

    private static ProjectModel.CutPiece addCustomPiece(ProjectModel m, int strokeIdx, int memberIdx,
                                                        double len, String desc,
                                                        double x1, double y1, double x2, double y2,
                                                        double ux, double uy,
                                                        double widthCm, double depthCm,
                                                        CapIntersection capA, CapIntersection capB,
                                                        double[][] contour) {
        ProjectModel.CutPiece piece = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        piece.widthCm = widthCm;
        piece.depthCm = depthCm;
        piece.dirUx = ux;
        piece.dirUy = uy;
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        piece.cutAngleADeg = capA.pipeAngleDeg;
        piece.cutAngleBDeg = capB.pipeAngleDeg;
        piece.endA = toModelEndCap(capA);
        piece.endB = toModelEndCap(capB);
        piece.contour2D = contour;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listPiece = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        listPiece.widthCm = widthCm;
        listPiece.depthCm = depthCm;
        listPiece.dirUx = ux;
        listPiece.dirUy = uy;
        listPiece.sourceStrokeIndex = strokeIdx;
        listPiece.generatedMemberIndex = memberIdx;
        listPiece.cutAngleADeg = capA.pipeAngleDeg;
        listPiece.cutAngleBDeg = capB.pipeAngleDeg;
        listPiece.endA = toModelEndCap(capA);
        listPiece.endB = toModelEndCap(capB);
        listPiece.contour2D = contour;
        m.cutList.add(listPiece);
        return piece;
    }

    private static ProjectModel.EndCapGeometry toModelEndCap(CapIntersection c) {
        ProjectModel.EndCapGeometry e = new ProjectModel.EndCapGeometry();
        e.hitX = c.hitX;
        e.hitY = c.hitY;
        e.wallUx = c.wallUx;
        e.wallUy = c.wallUy;
        e.wallNx = c.wallNx;
        e.wallNy = c.wallNy;
        e.pipeAngleDeg = c.pipeAngleDeg;
        e.sawAngleDeg = c.sawAngleDeg;
        e.limitingProfile = c.limitingLabel;
        return e;
    }

    private static void addInnerPieceWithGeometry(ProjectModel m, String profileName, int qty, double len,
                                                  String desc, double x1, double y1, double x2, double y2,
                                                  double faceCm, double depthCm, double angA, double angB,
                                                  String capLabel) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dLen = Math.hypot(dx, dy);
        double ux = (dLen > 1e-6) ? (dx / dLen) : 1.0;
        double uy = (dLen > 1e-6) ? (dy / dLen) : 0.0;
        double[][] c2d = buildCutContourFromCaps(x1, y1, x2, y2, faceCm, angA, angB);

        ProjectModel.CutPiece seg = new ProjectModel.CutPiece("Interior", profileName, 1, len, desc, x1, y1, x2, y2);
        seg.widthCm = faceCm;
        seg.depthCm = depthCm;
        seg.dirUx = ux;
        seg.dirUy = uy;
        seg.cutAngleADeg = angA;
        seg.cutAngleBDeg = angB;
        seg.endA.pipeAngleDeg = angA;
        seg.endA.sawAngleDeg = Math.abs(90.0 - angA);
        seg.endA.limitingProfile = capLabel;
        seg.endB.pipeAngleDeg = angB;
        seg.endB.sawAngleDeg = Math.abs(90.0 - angB);
        seg.endB.limitingProfile = capLabel;
        seg.contour2D = c2d;
        m.innerSegments.add(seg);

        ProjectModel.CutPiece item = new ProjectModel.CutPiece("Interior", profileName, qty, len, desc, x1, y1, x2, y2);
        item.widthCm = faceCm;
        item.depthCm = depthCm;
        item.dirUx = ux;
        item.dirUy = uy;
        item.cutAngleADeg = angA;
        item.cutAngleBDeg = angB;
        item.endA.pipeAngleDeg = angA;
        item.endA.sawAngleDeg = Math.abs(90.0 - angA);
        item.endA.limitingProfile = capLabel;
        item.endB.pipeAngleDeg = angB;
        item.endB.sawAngleDeg = Math.abs(90.0 - angB);
        item.endB.limitingProfile = capLabel;
        item.contour2D = c2d;
        m.cutList.add(item);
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

    private static void buildRectangle(ProjectModel m, double wOut, double hOut) {
        double hw = wOut / 2.0;
        double hh = hOut / 2.0;
        double f = m.frameFaceCm;
        double d = m.frameDepthCm;

        double cHw = hw - f / 2.0;
        double cHh = hh - f / 2.0;
        double endAng = m.frameMitreCut ? 45.0 : 90.0;

        double[][] segCoords = new double[][]{
                {-cHw, -cHh, cHw, -cHh, wOut},
                {cHw, -cHh, cHw, cHh, hOut},
                {cHw, cHh, -cHw, cHh, wOut},
                {-cHw, cHh, -cHw, -cHh, hOut}
        };
        for (double[] sc : segCoords) {
            double dx = sc[2] - sc[0];
            double dy = sc[3] - sc[1];
            double len = Math.hypot(dx, dy);
            ProjectModel.CutPiece op = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, sc[4], "",
                    sc[0], sc[1], sc[2], sc[3]);
            op.widthCm = f;
            op.depthCm = d;
            op.dirUx = (len > 1e-6) ? dx / len : 1.0;
            op.dirUy = (len > 1e-6) ? dy / len : 0.0;
            op.cutAngleADeg = endAng;
            op.cutAngleBDeg = endAng;
            op.contour2D = buildCutContourFromCaps(sc[0], sc[1], sc[2], sc[3], f, endAng, endAng);
            m.outerSegments.add(op);
        }

        if (m.frameMitreCut) {
            m.cornerAngleSummary = "Marco ext. 90° | Esquineras marco: 45° tubo (45° tronz.)";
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
            m.cornerAngleSummary = "Marco ext. 90° a tope | Esquineras marco: 90° recto (0° tronz.)";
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
        double barD = m.infillDepthCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            addInnerPieceWithGeometry(m, m.infillProfileName, 1, inW,
                    "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", -inW / 2.0, 0, inW / 2.0, 0, barW, barD, 90.0, 90.0, "Marco");
            addInnerPieceWithGeometry(m, m.infillProfileName, 1, inH,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0, barW, barD, 90.0, 90.0, "Marco");
            m.spacingAdvisory = "Cruz (+): 1 horizontal y 1 vertical al centro con cortes a 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            double diag = Math.hypot(inW, inH);
            double angDeg = Math.toDegrees(Math.atan2(inH, inW));
            double cutEnd = 90.0 - angDeg / 2.0;
            double sawEnd = 90.0 - cutEnd;
            String desc = String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Diagonal X]", cutEnd, sawEnd);
            addInnerPieceWithGeometry(m, m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0, barW, barD, cutEnd, cutEnd, "Esquina Marco");
            addInnerPieceWithGeometry(m, m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0, barW, barD, cutEnd, cutEnd, "Esquina Marco");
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
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, len, cutsDesc,
                        ux * hubR, uy * hubR, tx, ty, barW, barD, centerCut, 90.0, "Centro/Marco");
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
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, inH,
                        "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                        cx, -inH / 2.0, cx, inH / 2.0, barW, barD, 90.0, 90.0, "Marco");
            }
        } else if (m.infillType == ProjectModel.InfillType.HORIZONTAL) {
            double freeTotal = inH - (count * barW);
            double gap = freeTotal / (count + 1);
            m.clearSpacingCm = gap;
            m.centerToCenterSpacingCm = gap + barW;
            updateSpacingAdvisory(m, gap, inH, barW);

            double startY = -inH / 2.0;
            for (int i = 1; i <= count; i++) {
                double cy = startY + i * gap + (i - 0.5) * barW;
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, inW,
                        "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                        -inW / 2.0, cy, inW / 2.0, cy, barW, barD, 90.0, 90.0, "Marco");
            }
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            addDiagonalDirection(m, inW, inH, barW, barD, count, true, "Diag. /");
            if (m.enableSecondDirection && m.secondCount > 0) {
                addDiagonalDirection(m, inW, inH, barW, barD, m.secondCount, false, "Diag. \\");
            }
        }
    }

    private static void addDiagonalDirection(ProjectModel m, double inW, double inH, double barW, double barD,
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
                    addInnerPieceWithGeometry(m, m.infillProfileName, 1, len, desc,
                            seg[0], seg[1], seg[2], seg[3], barW, barD, 45.0, 45.0, "Marco");
                }
            }
        }
    }

    private static void buildRegularPolygon(ProjectModel m, int n, double spanOut) {
        double apothemOut = spanOut / 2.0;
        double radiusOut = apothemOut / Math.cos(Math.PI / n);
        double sideOut = 2.0 * radiusOut * Math.sin(Math.PI / n);

        double f = m.frameFaceCm;
        double d = m.frameDepthCm;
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
            double dx = verts[next][0] - verts[i][0];
            double dy = verts[next][1] - verts[i][1];
            double len = Math.hypot(dx, dy);
            ProjectModel.CutPiece op = new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, sideOut, "",
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            );
            op.widthCm = f;
            op.depthCm = d;
            op.dirUx = (len > 1e-6) ? dx / len : 1.0;
            op.dirUy = (len > 1e-6) ? dy / len : 0.0;
            op.cutAngleADeg = cutAngleFromPipe;
            op.cutAngleBDeg = cutAngleFromPipe;
            op.contour2D = buildCutContourFromCaps(
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1],
                    f, cutAngleFromPipe, cutAngleFromPipe
            );
            m.outerSegments.add(op);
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
        double barD = m.infillDepthCm;

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                double lenH = xH[1] - xH[0];
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", xH[0], 0, xH[1], 0, barW, barD, 90.0, 90.0, "Marco");
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1], barW, barD, 90.0, 90.0, "Marco");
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
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, radiusIn, desc,
                        0, 0, tx, ty, barW, barD, centerCut, 90.0, "Centro/Marco");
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
                addInnerPieceWithGeometry(m, m.infillProfileName, 1, rayLen, cutsDesc,
                        x1, y1, x2, y2, barW, barD, centerCut, outerCut, "Centro/Marco");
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

        addPolygonBarsAtAngle(m, inVerts, rotDeg, count, barW, barD, cutAngleFromPipe, sawAngle);
        if (m.infillType == ProjectModel.InfillType.DIAGONAL && m.enableSecondDirection && m.secondCount > 0) {
            addPolygonBarsAtAngle(m, inVerts, -45.0, m.secondCount, barW, barD, cutAngleFromPipe, sawAngle);
        }
    }

    private static void addPolygonBarsAtAngle(ProjectModel m, double[][] inVerts, double rotDeg,
                                              int count, double barW, double barD,
                                              double cutAngleFromPipe, double sawAngle) {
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

                    boolean isDiag = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1);
                    double ang = isDiag ? 45.0 : cutAngleFromPipe;
                    String angleTag = isDiag
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    addInnerPieceWithGeometry(m, m.infillProfileName, 1, len, angleTag,
                            x1, y1, x2, y2, barW, barD, ang, ang, "Marco");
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
