package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class GeometryEngine {

    private static final double INCH_TO_CM = 2.54;

    private static class WallSegment {
        final double x1, y1, x2, y2;
        final double ux, uy;
        final double nx, ny;
        final double halfThickness;

        WallSegment(double x1, double y1, double x2, double y2, double halfThickness) {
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
            this.halfThickness = Math.max(0.0, halfThickness);
        }
    }

    private static class EndHit {
        final double tCenter;
        final double wx, wy;
        final double wux, wuy;
        final double wnx, wny;
        final double angleDeg;

        EndHit(double tCenter, double wx, double wy, double wux, double wuy, double wnx, double wny, double angleDeg) {
            this.tCenter = tCenter;
            this.wx = wx;
            this.wy = wy;
            this.wux = wux;
            this.wuy = wuy;
            this.wnx = wnx;
            this.wny = wny;
            this.angleDeg = angleDeg;
        }
    }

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

    private static void appendCustomStrokes(ProjectModel m, double inW, double inH) {
        if (m.customStrokes.isEmpty()) return;
        double hw = inW / 2.0;
        double hh = inH / 2.0;
        double barW = Math.max(0.5, m.infillFaceCm);
        double halfBar = barW / 2.0;
        double kerfCm = Math.max(0.0, m.kerfMm / 10.0);
        double effHalfBar = halfBar + kerfCm * 0.5;
        double minGap = Math.max(1.0, kerfCm);

        int activeIdx = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                ? m.activeStrokeIndex : m.customStrokes.size() - 1;

        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        int activeMaxCopies = 40;

        double activeGroupGap = 0.0;
        boolean hasActiveGroupGap = false;
        double activeAngA = 90.0;
        double activeAngB = 90.0;
        int activePlacedCount = 0;
        int activeRequestedCount = 1;

        double fallbackGap = 0.0;
        int fallbackSamples = 0;

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);
            double sx0 = clamp(p0[0], -hw + 0.05, hw - 0.05);
            double sy0 = clamp(p0[1], -hh + 0.05, hh - 0.05);
            double sx1 = clamp(p1[0], -hw + 0.05, hw - 0.05);
            double sy1 = clamp(p1[1], -hh + 0.05, hh - 0.05);

            double dx = sx1 - sx0;
            double dy = sy1 - sy0;
            if (Math.hypot(dx, dy) < 0.5) continue;

            double sMidX = clamp((sx0 + sx1) * 0.5, -hw + 0.05, hw - 0.05);
            double sMidY = clamp((sy0 + sy1) * 0.5, -hh + 0.05, hh - 0.05);

            double drawnDeg = Math.toDegrees(Math.atan2(dy, dx));
            double snappedDeg = snapToNearest45(drawnDeg);
            boolean isStraight = (Math.abs(snappedDeg % 90.0) < 1.0);

            double finalDeg = snappedDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg;
            double rad = Math.toRadians(finalDeg);

            double ux = Math.cos(rad);
            double uy = Math.sin(rad);
            double nx = -uy;
            double ny = ux;

            List<WallSegment> allWalls = new ArrayList<>();
            double frameHalf = Math.max(0.2, m.frameFaceCm * 0.5);
            double innerWallHalf = Math.max(0.2, m.infillFaceCm * 0.5);
            allWalls.add(new WallSegment(-hw, -hh, hw, -hh, frameHalf));
            allWalls.add(new WallSegment(hw, -hh, hw, hh, frameHalf));
            allWalls.add(new WallSegment(hw, hh, -hw, hh, frameHalf));
            allWalls.add(new WallSegment(-hw, hh, -hw, -hh, frameHalf));
            for (ProjectModel.CutPiece w : frozenWalls) {
                allWalls.add(new WallSegment(w.x1, w.y1, w.x2, w.y2, innerWallHalf));
            }

            List<double[]> compPoly = buildCompartmentPolygon(sMidX, sMidY, hw, hh, allWalls, innerWallHalf);
            if (compPoly.size() < 3) continue;

            double[] anchorSeed = ensurePointInsidePolygon(sMidX, sMidY, compPoly, allWalls, innerWallHalf);
            double seedX = anchorSeed[0];
            double seedY = anchorSeed[1];

            double rawMinProj = Double.POSITIVE_INFINITY;
            double rawMaxProj = Double.NEGATIVE_INFINITY;
            for (double[] v : compPoly) {
                double proj = nx * v[0] + ny * v[1];
                if (proj < rawMinProj) rawMinProj = proj;
                if (proj > rawMaxProj) rawMaxProj = proj;
            }

            double minSpanProj = rawMinProj + effHalfBar * 0.35;
            double maxSpanProj = rawMaxProj - effHalfBar * 0.35;
            if (maxSpanProj <= minSpanProj) {
                double midP = 0.5 * (rawMinProj + rawMaxProj);
                minSpanProj = midP - halfBar;
                maxSpanProj = midP + halfBar;
            }

            double clearSpan = Math.max(barW + minGap, maxSpanProj - minSpanProj);
            int maxByClear = Math.max(1, (int) Math.floor((clearSpan - minGap) / (barW + minGap)));
            maxByClear = Math.min(40, maxByClear);

            if (idx == activeIdx) {
                activeMaxCopies = maxByClear;
                activeRequestedCount = Math.max(1, stroke.copies);
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));

            double uniformGap = (allowedCopies == 1)
                    ? Math.max(0.0, clearSpan - barW)
                    : Math.max(0.0, (clearSpan - allowedCopies * barW) / (allowedCopies + 1.0));
            double pitch = uniformGap + barW;

            String modeLabel = isStraight ? "Recta" : "Diagonal";
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();
            int placedInStroke = 0;

            double seedPerp = nx * seedX + ny * seedY;

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double targetProj = (allowedCopies == 1)
                        ? clamp(seedPerp, minSpanProj + halfBar, maxSpanProj - halfBar)
                        : (minSpanProj + uniformGap + halfBar + (c - 1) * pitch);

                if (targetProj - halfBar < rawMinProj - 1e-3 || targetProj + halfBar > rawMaxProj + 1e-3) {
                    continue;
                }

                double deltaPerp = targetProj - seedPerp;
                double lineOx = seedX + nx * deltaPerp;
                double lineOy = seedY + ny * deltaPerp;

                double[] spanT = computeLineSpanInCompartment(lineOx, lineOy, ux, uy, compPoly, allWalls);
                if (spanT == null || spanT[1] - spanT[0] < Math.max(barW * 0.5, 1.0)) {
                    continue;
                }

                double tStart = spanT[0];
                double tEnd = spanT[1];

                double sxCenter = lineOx + ux * tStart;
                double syCenter = lineOy + uy * tStart;
                double exCenter = lineOx + ux * tEnd;
                double eyCenter = lineOy + uy * tEnd;

                EndHit hitA = findLimitingWallAtEnd(sxCenter, syCenter, ux, uy, nx, ny, halfBar, true, compPoly, allWalls);
                EndHit hitB = findLimitingWallAtEnd(exCenter, eyCenter, ux, uy, nx, ny, halfBar, false, compPoly, allWalls);

                double[][] contour = buildCutContour2D(
                        lineOx, lineOy, ux, uy, nx, ny, halfBar,
                        tStart, tEnd, hitA, hitB
                );

                double angA = (hitA != null) ? hitA.angleDeg : 90.0;
                double angB = (hitB != null) ? hitB.angleDeg : 90.0;

                double centerLen = Math.hypot(exCenter - sxCenter, eyCenter - syCenter);
                double leftLen = Math.hypot(contour[3][0] - contour[0][0], contour[3][1] - contour[0][1]);
                double rightLen = Math.hypot(contour[2][0] - contour[1][0], contour[2][1] - contour[1][1]);
                double realCutLen = Math.max(centerLen, Math.max(leftLen, rightLen));
                if (realCutLen < Math.max(barW * 0.5, 1.0)) continue;

                String pieceDesc = String.format(Locale.US,
                        "Ext. A: %.1f deg tubo (%.1f deg tronz.) | Ext. B: %.1f deg tubo (%.1f deg tronz.) [%s #%d]",
                        angA, Math.abs(90.0 - angA),
                        angB, Math.abs(90.0 - angB),
                        modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addPiece(m, idx, c, realCutLen, pieceDesc,
                        sxCenter, syCenter, exCenter, eyCenter, contour);
                piece.cutAngleADeg = angA;
                piece.cutAngleBDeg = angB;
                strokeGenerated.add(piece);
                totalPiecesAdded++;
                placedInStroke++;
            }

            if (placedInStroke > 0) {
                fallbackGap += uniformGap;
                fallbackSamples++;
                if (idx == activeIdx) {
                    activeGroupGap = uniformGap;
                    hasActiveGroupGap = true;
                    activePlacedCount = placedInStroke;
                    ProjectModel.CutPiece samplePc = strokeGenerated.get(strokeGenerated.size() / 2);
                    activeAngA = samplePc.cutAngleADeg;
                    activeAngB = samplePc.cutAngleBDeg;
                }
            }
            frozenWalls.addAll(strokeGenerated);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        if (totalPiecesAdded > 0 && (hasActiveGroupGap || fallbackSamples > 0)) {
            double reportedGap = hasActiveGroupGap ? activeGroupGap : (fallbackGap / fallbackSamples);
            m.clearSpacingCm = reportedGap;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            int shownCount = hasActiveGroupGap ? activePlacedCount : act.copies;
            String limitNote = (activeRequestedCount > activeMaxCopies)
                    ? String.format(Locale.US, " | Límite físico: %d pz", activeMaxCopies)
                    : "";
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d (%+.0f°): %d pz | Luz libre: %s | Tubo A:%.1f° B:%.1f° (Tronz. A:%.1f° B:%.1f°)%s",
                    activeIdx + 1, act.angleOffsetDeg, shownCount,
                    LocalizationHelper.formatShortLength(Math.max(0.0, reportedGap), m.unitSystem),
                    activeAngA, activeAngB,
                    Math.abs(90.0 - activeAngA), Math.abs(90.0 - activeAngB), limitNote);
        }
    }

    private static List<double[]> buildCompartmentPolygon(double seedX, double seedY,
                                                          double hw, double hh,
                                                          List<WallSegment> walls,
                                                          double wallPad) {
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{-hw, -hh});
        poly.add(new double[]{hw, -hh});
        poly.add(new double[]{hw, hh});
        poly.add(new double[]{-hw, hh});

        double pad = Math.max(0.25, wallPad);
        for (WallSegment w : walls) {
            boolean isOuterBorder =
                    (Math.abs(w.y1 + hh) < 1e-4 && Math.abs(w.y2 + hh) < 1e-4) ||
                    (Math.abs(w.y1 - hh) < 1e-4 && Math.abs(w.y2 - hh) < 1e-4) ||
                    (Math.abs(w.x1 + hw) < 1e-4 && Math.abs(w.x2 + hw) < 1e-4) ||
                    (Math.abs(w.x1 - hw) < 1e-4 && Math.abs(w.x2 - hw) < 1e-4);
            if (isOuterBorder) continue;

            double projSeg = ((seedX - w.x1) * w.ux + (seedY - w.y1) * w.uy);
            double segLen = Math.hypot(w.x2 - w.x1, w.y2 - w.y1);
            double clampedT = clamp(projSeg, 0.0, segLen);
            double cx = w.x1 + w.ux * clampedT;
            double cy = w.y1 + w.uy * clampedT;
            double distToSeg = Math.hypot(seedX - cx, seedY - cy);

            if (distToSeg > pad * 0.4 && segmentCrossesPolygon(w, poly)) {
                double sideSign = ((seedX - w.x1) * w.nx + (seedY - w.y1) * w.ny);
                if (Math.abs(sideSign) > 1e-5) {
                    double hnx = (sideSign >= 0) ? w.nx : -w.nx;
                    double hny = (sideSign >= 0) ? w.ny : -w.ny;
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

    private static boolean segmentCrossesPolygon(WallSegment w, List<double[]> poly) {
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

    private static double[] ensurePointInsidePolygon(double sx, double sy,
                                                   List<double[]> poly,
                                                   List<WallSegment> walls,
                                                   double pad) {
        if (pointInPolygon(sx, sy, poly) && !hitsWallSegments(sx, sy, walls, pad * 0.5)) {
            return new double[]{sx, sy};
        }
        double cx = 0.0, cy = 0.0;
        for (double[] v : poly) {
            cx += v[0];
            cy += v[1];
        }
        cx /= poly.size();
        cy /= poly.size();
        for (int step = 1; step <= 20; step++) {
            double alpha = step / 20.0;
            double tx = sx + (cx - sx) * alpha;
            double ty = sy + (cy - sy) * alpha;
            if (pointInPolygon(tx, ty, poly) && !hitsWallSegments(tx, ty, walls, pad * 0.4)) {
                return new double[]{tx, ty};
            }
        }
        return new double[]{cx, cy};
    }

    private static double[] computeLineSpanInCompartment(double ox, double oy,
                                                         double ux, double uy,
                                                         List<double[]> poly,
                                                         List<WallSegment> walls) {
        double tMin = Double.NEGATIVE_INFINITY;
        double tMax = Double.POSITIVE_INFINITY;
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
                double dist = qpx * (-edy) + qpy * edx;
                if (dist < -1e-5) return null;
            } else {
                double t = (qpx * edy - qpy * edx) / denom;
                if (denom > 0) {
                    if (t > tMin) tMin = t;
                } else {
                    if (t < tMax) tMax = t;
                }
            }
        }
        if (Double.isInfinite(tMin) || Double.isInfinite(tMax) || tMax <= tMin + 1e-5) {
            return null;
        }

        for (WallSegment w : walls) {
            double denom = ux * (w.y2 - w.y1) - uy * (w.x2 - w.x1);
            if (Math.abs(denom) < 1e-9) continue;
            double qpx = w.x1 - ox;
            double qpy = w.y1 - oy;
            double tLine = (qpx * (w.y2 - w.y1) - qpy * (w.x2 - w.x1)) / denom;
            double uSeg = (qpx * uy - qpy * ux) / denom;
            if (uSeg >= -0.02 && uSeg <= 1.02 && tLine > tMin + 1e-4 && tLine < tMax - 1e-4) {
                double tMid = 0.5 * (tMin + tMax);
                if (tLine > tMid) {
                    tMax = Math.min(tMax, tLine);
                } else {
                    tMin = Math.max(tMin, tLine);
                }
            }
        }
        return (tMax > tMin + 1e-5) ? new double[]{tMin, tMax} : null;
    }

    private static EndHit findLimitingWallAtEnd(double px, double py,
                                               double ux, double uy,
                                               double nx, double ny,
                                               double halfBar,
                                               boolean isStart,
                                               List<double[]> compPoly,
                                               List<WallSegment> walls) {
        double bestDist = Double.POSITIVE_INFINITY;
        double bestWx = px, bestWy = py;
        double bestWux = -nx, bestWuy = -ny;
        double bestWnx = ux, bestWny = uy;

        int n = compPoly.size();
        for (int i = 0; i < n; i++) {
            double[] a = compPoly.get(i);
            double[] b = compPoly.get((i + 1) % n);
            double edx = b[0] - a[0];
            double edy = b[1] - a[1];
            double elen = Math.hypot(edx, edy);
            if (elen < 1e-6) continue;
            double eProj = ((px - a[0]) * edx + (py - a[1]) * edy) / (elen * elen);
            double cx = a[0] + clamp(eProj, 0.0, 1.0) * edx;
            double cy = a[1] + clamp(eProj, 0.0, 1.0) * edy;
            double d = Math.hypot(px - cx, py - cy);
            if (d < bestDist) {
                bestDist = d;
                bestWx = a[0];
                bestWy = a[1];
                bestWux = edx / elen;
                bestWuy = edy / elen;
                bestWnx = -bestWuy;
                bestWny = bestWux;
            }
        }

        for (WallSegment w : walls) {
            double segLen = Math.hypot(w.x2 - w.x1, w.y2 - w.y1);
            if (segLen < 1e-6) continue;
            double sProj = ((px - w.x1) * w.ux + (py - w.y1) * w.uy);
            double cx = w.x1 + w.ux * clamp(sProj, 0.0, segLen);
            double cy = w.y1 + w.uy * clamp(sProj, 0.0, segLen);
            double d = Math.hypot(px - cx, py - cy);
            if (d < bestDist) {
                bestDist = d;
                bestWx = w.x1;
                bestWy = w.y1;
                bestWux = w.ux;
                bestWuy = w.uy;
                bestWnx = w.nx;
                bestWny = w.ny;
            }
        }

        double dot = Math.abs(ux * bestWux + uy * bestWuy);
        double angleDeg = Math.toDegrees(Math.acos(clamp(dot, 0.0, 1.0)));
        if (angleDeg < 1.0) angleDeg = 90.0;
        return new EndHit(0.0, bestWx, bestWy, bestWux, bestWuy, bestWnx, bestWny, angleDeg);
    }

    private static double[][] buildCutContour2D(double lineOx, double lineOy,
                                              double ux, double uy,
                                              double nx, double ny,
                                              double halfBar,
                                              double tStart, double tEnd,
                                              EndHit hitA, EndHit hitB) {
        double lOx = lineOx - nx * halfBar;
        double lOy = lineOy - ny * halfBar;
        double rOx = lineOx + nx * halfBar;
        double rOy = lineOy + ny * halfBar;

        double tALeft = intersectRayWithLineParam(lOx, lOy, ux, uy, hitA, tStart);
        double tARight = intersectRayWithLineParam(rOx, rOy, ux, uy, hitA, tStart);
        double tBLeft = intersectRayWithLineParam(lOx, lOy, ux, uy, hitB, tEnd);
        double tBRight = intersectRayWithLineParam(rOx, rOy, ux, uy, hitB, tEnd);

        double maxSpan = Math.max(2.0, Math.abs(tEnd - tStart) + halfBar * 3.0);
        tALeft = clamp(tALeft, tStart - maxSpan, tEnd + maxSpan);
        tARight = clamp(tARight, tStart - maxSpan, tEnd + maxSpan);
        tBLeft = clamp(tBLeft, tStart - maxSpan, tEnd + maxSpan);
        tBRight = clamp(tBRight, tStart - maxSpan, tEnd + maxSpan);

        return new double[][]{
                {lOx + ux * tALeft, lOy + uy * tALeft},
                {rOx + ux * tARight, rOy + uy * tARight},
                {rOx + ux * tBRight, rOy + uy * tBRight},
                {lOx + ux * tBLeft, lOy + uy * tBLeft}
        };
    }

    private static double intersectRayWithLineParam(double ox, double oy,
                                                    double ux, double uy,
                                                    EndHit hit, double fallbackT) {
        if (hit == null) return fallbackT;
        double denom = ux * hit.wnx + uy * hit.wny;
        if (Math.abs(denom) < 1e-6) return fallbackT;
        double num = (hit.wx - ox) * hit.wnx + (hit.wy - oy) * hit.wny;
        double t = num / denom;
        if (Math.abs(t - fallbackT) > Math.max(15.0, Math.abs(fallbackT) * 0.5 + 10.0)) {
            return fallbackT;
        }
        return t;
    }

    private static double[][] buildBarContourFromEndpoints(double x1, double y1, double x2, double y2,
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

        double skewA = (cutAngleADeg < 89.5 && cutAngleADeg > 5.0)
                ? (hw / Math.tan(Math.toRadians(cutAngleADeg))) : 0.0;
        double skewB = (cutAngleBDeg < 89.5 && cutAngleBDeg > 5.0)
                ? (hw / Math.tan(Math.toRadians(cutAngleBDeg))) : 0.0;

        double tAL = -skewA;
        double tAR = +skewA;
        double tBR = len + skewB;
        double tBL = len - skewB;

        return new double[][]{
                {x1 + ux * tAL - nx * hw, y1 + uy * tAL - ny * hw},
                {x1 + ux * tAR + nx * hw, y1 + uy * tAR + ny * hw},
                {x1 + ux * tBR + nx * hw, y1 + uy * tBR + ny * hw},
                {x1 + ux * tBL - nx * hw, y1 + uy * tBL - ny * hw}
        };
    }

    private static boolean hitsWallSegments(double px, double py, List<WallSegment> walls, double pad) {
        if (walls == null || walls.isEmpty()) return false;
        double effPad = Math.max(0.15, pad);
        for (WallSegment w : walls) {
            double dx = w.x2 - w.x1, dy = w.y2 - w.y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = clamp(((px - w.x1) * dx + (py - w.y1) * dy) / lenSq, 0.0, 1.0);
            double cx = w.x1 + t * dx;
            double cy = w.y1 + t * dy;
            if (Math.hypot(px - cx, py - cy) < effPad + w.halfThickness * 0.5) {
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
                                                double x1, double y1, double x2, double y2, double[][] contour) {
        ProjectModel.CutPiece piece = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        piece.sourceStrokeIndex = strokeIdx;
        piece.generatedMemberIndex = memberIdx;
        piece.contour2D = contour;
        m.innerSegments.add(piece);

        ProjectModel.CutPiece listCopy = new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, x1, y1, x2, y2
        );
        listCopy.sourceStrokeIndex = strokeIdx;
        listCopy.generatedMemberIndex = memberIdx;
        listCopy.contour2D = contour;
        m.cutList.add(listCopy);
        return piece;
    }

    private static void addInnerPieceWithContour(ProjectModel m, String profileName, int qty, double len,
                                                 String desc, double x1, double y1, double x2, double y2,
                                                 double faceCm, double angA, double angB) {
        double[][] c2d = buildBarContourFromEndpoints(x1, y1, x2, y2, faceCm, angA, angB);
        ProjectModel.CutPiece seg = new ProjectModel.CutPiece("Interior", profileName, 1, len, desc, x1, y1, x2, y2);
        seg.cutAngleADeg = angA;
        seg.cutAngleBDeg = angB;
        seg.contour2D = c2d;
        m.innerSegments.add(seg);

        ProjectModel.CutPiece item = new ProjectModel.CutPiece("Interior", profileName, qty, len, desc, x1, y1, x2, y2);
        item.cutAngleADeg = angA;
        item.cutAngleBDeg = angB;
        item.contour2D = c2d;
        m.cutList.add(item);
    }

    private static void buildRectangle(ProjectModel m, double wOut, double hOut) {
        double hw = wOut / 2.0;
        double hh = hOut / 2.0;
        double f = m.frameFaceCm;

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
            ProjectModel.CutPiece op = new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, sc[4], "",
                    sc[0], sc[1], sc[2], sc[3]);
            op.cutAngleADeg = endAng;
            op.cutAngleBDeg = endAng;
            op.contour2D = buildBarContourFromEndpoints(sc[0], sc[1], sc[2], sc[3], f, endAng, endAng);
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

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            addInnerPieceWithContour(m, m.infillProfileName, 1, inW,
                    "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", -inW / 2.0, 0, inW / 2.0, 0, barW, 90.0, 90.0);
            addInnerPieceWithContour(m, m.infillProfileName, 1, inH,
                    "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, -inH / 2.0, 0, inH / 2.0, barW, 90.0, 90.0);
            m.spacingAdvisory = "Cruz (+): 1 horizontal y 1 vertical al centro con cortes a 90° (0° tronzadora).";
            return;
        }

        if (m.infillType == ProjectModel.InfillType.CROSS_X) {
            double diag = Math.hypot(inW, inH);
            double angDeg = Math.toDegrees(Math.atan2(inH, inW));
            double cutEnd = 90.0 - angDeg / 2.0;
            double sawEnd = 90.0 - cutEnd;
            String desc = String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.) [Diagonal X]", cutEnd, sawEnd);
            addInnerPieceWithContour(m, m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, -inH / 2.0, inW / 2.0, inH / 2.0, barW, cutEnd, cutEnd);
            addInnerPieceWithContour(m, m.infillProfileName, 1, diag, desc,
                    -inW / 2.0, inH / 2.0, inW / 2.0, -inH / 2.0, barW, cutEnd, cutEnd);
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
                addInnerPieceWithContour(m, m.infillProfileName, 1, len, cutsDesc,
                        ux * hubR, uy * hubR, tx, ty, barW, centerCut, 90.0);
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
                addInnerPieceWithContour(m, m.infillProfileName, 1, inH,
                        "Arr/Abj: 90° tubo (0° tronz.) [Vertical]",
                        cx, -inH / 2.0, cx, inH / 2.0, barW, 90.0, 90.0);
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
                addInnerPieceWithContour(m, m.infillProfileName, 1, inW,
                        "Izq/Der: 90° tubo (0° tronz.) [Horizontal]",
                        -inW / 2.0, cy, inW / 2.0, cy, barW, 90.0, 90.0);
            }
        } else if (m.infillType == ProjectModel.InfillType.DIAGONAL) {
            addDiagonalDirection(m, inW, inH, barW, count, true, "Diag. /");
            if (m.enableSecondDirection && m.secondCount > 0) {
                addDiagonalDirection(m, inW, inH, barW, m.secondCount, false, "Diag. \\");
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
                    addInnerPieceWithContour(m, m.infillProfileName, 1, len, desc,
                            seg[0], seg[1], seg[2], seg[3], barW, 45.0, 45.0);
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
            ProjectModel.CutPiece op = new ProjectModel.CutPiece(
                    "Marco", m.frameProfileName, 1, sideOut, "",
                    verts[i][0], verts[i][1], verts[next][0], verts[next][1]
            );
            op.cutAngleADeg = cutAngleFromPipe;
            op.cutAngleBDeg = cutAngleFromPipe;
            op.contour2D = buildBarContourFromEndpoints(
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

        if (m.infillType == ProjectModel.InfillType.CROSS_HV) {
            double[] xH = intersectPolygonHorizontal(inVerts, 0.0);
            if (xH != null) {
                double lenH = xH[1] - xH[0];
                addInnerPieceWithContour(m, m.infillProfileName, 1, lenH,
                        "Ext. Izq/Der: 90° tubo (0° tronz.) [Cruz Hor.]", xH[0], 0, xH[1], 0, barW, 90.0, 90.0);
            }
            double[][] vPoly = rotatePoly(inVerts, Math.toRadians(90.0));
            double[] yV = intersectPolygonHorizontal(vPoly, 0.0);
            if (yV != null) {
                double lenV = yV[1] - yV[0];
                addInnerPieceWithContour(m, m.infillProfileName, 1, lenV,
                        "Ext. Arr/Abj: 90° tubo (0° tronz.) [Cruz Vert.]", 0, yV[0], 0, yV[1], barW, 90.0, 90.0);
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
                addInnerPieceWithContour(m, m.infillProfileName, 1, radiusIn, desc, 0, 0, tx, ty, barW, centerCut, 90.0);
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
                addInnerPieceWithContour(m, m.infillProfileName, 1, rayLen, cutsDesc, x1, y1, x2, y2, barW, centerCut, outerCut);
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

                    boolean isDiag = (Math.abs(Math.abs(rotDeg) - 45.0) < 0.1);
                    double ang = isDiag ? 45.0 : cutAngleFromPipe;
                    String angleTag = isDiag
                            ? "Ext. A/B: 45° tubo (45° tronz.) [Diagonal]"
                            : String.format(Locale.US, "Ext. A/B: %.1f° tubo (%.1f° tronz.)", cutAngleFromPipe, sawAngle);

                    addInnerPieceWithContour(m, m.infillProfileName, 1, len, angleTag, x1, y1, x2, y2, barW, ang, ang);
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
