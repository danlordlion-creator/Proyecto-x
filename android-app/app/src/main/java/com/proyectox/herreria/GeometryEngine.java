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

        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        double sumUniformGaps = 0.0;
        int gapSamples = 0;
        int activeMaxCopies = 40;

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

            List<double[]> allWalls = new ArrayList<>();
            allWalls.add(new double[]{-hw, -hh, hw, -hh});
            allWalls.add(new double[]{hw, -hh, hw, hh});
            allWalls.add(new double[]{hw, hh, -hw, hh});
            allWalls.add(new double[]{-hw, hh, -hw, -hh});
            for (ProjectModel.CutPiece w : frozenWalls) {
                allWalls.add(new double[]{w.x1, w.y1, w.x2, w.y2});
            }

            double[] spanBounds = computeConnectedSpanBounds(
                    sMidX, sMidY, hw, hh, ux, uy, nx, ny, allWalls, effHalfBar
            );
            double minSpanProj = spanBounds[0];
            double maxSpanProj = spanBounds[1];
            double activeSpan = Math.max(barW + minGap, maxSpanProj - minSpanProj);

            int maxByClear = Math.max(1, (int) Math.floor((activeSpan - minGap) / (barW + minGap)));
            maxByClear = Math.min(40, maxByClear);
            if (idx == m.activeStrokeIndex || (m.activeStrokeIndex < 0 && idx == m.customStrokes.size() - 1)) {
                activeMaxCopies = maxByClear;
            }

            int requestedCopies = Math.max(1, stroke.copies);
            int allowedCopies = Math.max(1, Math.min(Math.min(40, requestedCopies), maxByClear));

            double uniformGap = Math.max(0.0, (activeSpan - allowedCopies * barW) / (allowedCopies + 1.0));
            double pitch = uniformGap + barW;
            double refAlong = ux * sMidX + uy * sMidY;

            String modeLabel = isStraight ? "Recta" : "Diagonal";
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();
            int placedInStroke = 0;

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double targetProj = (allowedCopies == 1)
                        ? ((minSpanProj + maxSpanProj) * 0.5)
                        : (minSpanProj + uniformGap + halfBar + (c - 1) * pitch);

                if (targetProj - effHalfBar < minSpanProj - 1e-4 || targetProj + effHalfBar > maxSpanProj + 1e-4) {
                    continue;
                }

                double baseX = nx * targetProj + ux * refAlong;
                double baseY = ny * targetProj + uy * refAlong;

                double[] freePt = findConnectedPointAlongBar(
                        baseX, baseY, ux, uy, sMidX, sMidY, hw, hh, allWalls, effHalfBar
                );
                if (freePt == null) continue;

                double anchorX = freePt[0];
                double anchorY = freePt[1];

                double maxRay = Math.hypot(inW, inH) * 2.0;
                double[] leftRay = trimRayAgainstWalls(anchorX - nx * effHalfBar, anchorY - ny * effHalfBar, ux, uy, maxRay, allWalls);
                double[] centerRay = trimRayAgainstWalls(anchorX, anchorY, ux, uy, maxRay, allWalls);
                double[] rightRay = trimRayAgainstWalls(anchorX + nx * effHalfBar, anchorY + ny * effHalfBar, ux, uy, maxRay, allWalls);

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
                if (centerLen < Math.max(barW * 0.5, 1.0)) continue;

                double tipExtraA = (wallAngleNegDeg < 89.0) ? (halfBar / Math.tan(Math.toRadians(wallAngleNegDeg))) : 0.0;
                double tipExtraB = (wallAnglePosDeg < 89.0) ? (halfBar / Math.tan(Math.toRadians(wallAnglePosDeg))) : 0.0;
                double realCutLen = centerLen + Math.max(0.0, tipExtraA) + Math.max(0.0, tipExtraB);

                String pieceDesc = String.format(Locale.US,
                        "Ext. A: %.1f deg tubo (%.1f deg tronz.) | Ext. B: %.1f deg tubo (%.1f deg tronz.) [%s #%d]",
                        wallAngleNegDeg, Math.abs(90.0 - wallAngleNegDeg),
                        wallAnglePosDeg, Math.abs(90.0 - wallAnglePosDeg),
                        modeLabel, idx + 1);

                ProjectModel.CutPiece piece = addPiece(m, idx, c, realCutLen, pieceDesc, sx, sy, ex, ey);
                strokeGenerated.add(piece);
                allWalls.add(new double[]{sx, sy, ex, ey});
                totalPiecesAdded++;
                placedInStroke++;
            }

            if (placedInStroke > 0) {
                sumUniformGaps += uniformGap;
                gapSamples++;
            }
            frozenWalls.addAll(strokeGenerated);
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        if (totalPiecesAdded > 0 && gapSamples > 0) {
            double avgGap = sumUniformGaps / gapSamples;
            m.clearSpacingCm = avgGap;
            int activeIdx = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                    ? m.activeStrokeIndex : m.customStrokes.size() - 1;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d: %d pz | Angulo %+.0f deg | Luz libre uniforme: %s (%d pz activas).",
                    activeIdx + 1, act.copies, act.angleOffsetDeg,
                    LocalizationHelper.formatShortLength(Math.max(0.0, avgGap), m.unitSystem),
                    totalPiecesAdded);
        }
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
                if (tRay > 0.05 && tRay < posT) {
                    posT = tRay;
                    wallAnglePosDeg = ang;
                } else if (tRay < -0.05 && (-tRay) < negT) {
                    negT = -tRay;
                    wallAngleNegDeg = ang;
                }
            }
        }
        return new double[]{posT, negT, wallAnglePosDeg, wallAngleNegDeg};
    }

    private static double[] trimRayAgainstWalls(double ox, double oy, double ux, double uy, double maxRay, List<double[]> walls) {
        double posT = maxRay, negT = maxRay, wallAnglePosDeg = 90.0, wallAngleNegDeg = 90.0;
        for (double[] w : walls) {
            double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
            double wdx = wx2 - wx1, wdy = wy2 - wy1, wLen = Math.hypot(wdx, wdy);
            if (wLen < 1e-4) continue;
            double wux = wdx / wLen, wuy = wdy / wLen, denom = ux * wdy - uy * wdx;
            if (Math.abs(denom) <= 1e-6) continue;
            double qpx = wx1 - ox, qpy = wy1 - oy, tRay = (qpx * wdy - qpy * wdx) / denom, uSeg = (qpx * uy - qpy * ux) / denom;
            if (uSeg >= -0.02 && uSeg <= 1.02) {
                double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0)));
                if (ang < 5.0) ang = 90.0;
                if (tRay > 0.05 && tRay < posT) { posT = tRay; wallAnglePosDeg = ang; }
                else if (tRay < -0.05 && (-tRay) < negT) { negT = -tRay; wallAngleNegDeg = ang; }
            }
        }
        return new double[]{posT, negT, wallAnglePosDeg, wallAngleNegDeg};
    }

    private static double[] findSeedInOpenSpace(double sMidX, double sMidY, double hw, double hh,
                                                List<double[]> walls, double halfBar) {
        double pad = Math.min(halfBar * 0.65, Math.min(hw, hh) * 0.25);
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

    private static double[] computeExactConnectedNormalSpan(double seedX, double seedY,
                                                           double seedProj, double refAlong,
                                                           double hw, double hh,
                                                           double ux, double uy,
                                                           double nx, double ny,
                                                           List<double[]> walls, double halfBar) {
        double maxNormalExtent = Math.hypot(hw * 2.0, hh * 2.0);
        double step = 0.25;
        double pad = Math.min(halfBar * 0.75, Math.min(hw, hh) * 0.25);

        double minProj = seedProj;
        for (double p = seedProj - step; p >= -maxNormalExtent; p -= step) {
            double bx = nx * p + ux * refAlong;
            double by = ny * p + uy * refAlong;
            double[] pt = findBestAnchorAlongBar(bx, by, ux, uy, seedX, seedY, hw, hh, walls, pad);
            if (pt == null) break;
            minProj = p;
        }

        double maxProj = seedProj;
        for (double p = seedProj + step; p <= maxNormalExtent; p += step) {
            double bx = nx * p + ux * refAlong;
            double by = ny * p + uy * refAlong;
            double[] pt = findBestAnchorAlongBar(bx, by, ux, uy, seedX, seedY, hw, hh, walls, pad);
            if (pt == null) break;
            maxProj = p;
        }

        if (maxProj <= minProj) {
            return new double[]{seedProj - halfBar, seedProj + halfBar};
        }
        return new double[]{minProj, maxProj};
    }

    private static double[] findBestAnchorAlongBar(double baseX, double baseY,
                                                   double ux, double uy,
                                                   double refX, double refY,
                                                   double hw, double hh,
                                                   List<double[]> walls, double pad) {
        double effPad = Math.min(pad, Math.min(hw, hh) * 0.25);
        double maxSpan = Math.hypot(hw * 2.0, hh * 2.0);
        double[] best = null;
        double bestDist = Double.MAX_VALUE;

        for (double t = -maxSpan; t <= maxSpan; t += 0.25) {
            double px = baseX + ux * t;
            double py = baseY + uy * t;
            if (px < -hw + effPad * 0.5 || px > hw - effPad * 0.5 ||
                    py < -hh + effPad * 0.5 || py > hh - effPad * 0.5) {
                continue;
            }
            if (hitsWallSegments(px, py, walls, effPad)) continue;

            double d = Math.hypot(px - refX, py - refY);
            if (d < bestDist) {
                bestDist = d;
                best = new double[]{px, py};
            }
        }
        return best;
    }

    private static double[] computeBarIntervalAlongLine(double anchorX, double anchorY,
                                                        double ux, double uy,
                                                        double nx, double ny,
                                                        List<double[]> walls, double halfBar,
                                                        double hw, double hh) {
        double maxRay = Math.hypot(hw * 2.0, hh * 2.0);
        double[] offsets = new double[]{-halfBar * 0.85, 0.0, halfBar * 0.85};

        double bestPos = maxRay;
        double bestNeg = maxRay;
        double angPosDeg = 90.0;
        double angNegDeg = 90.0;

        for (double off : offsets) {
            double ox = anchorX + nx * off;
            double oy = anchorY + ny * off;

            for (double[] w : walls) {
                double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
                double wdx = wx2 - wx1, wdy = wy2 - wy1;
                double wLen = Math.hypot(wdx, wdy);
                if (wLen < 1e-4) continue;

                double wux = wdx / wLen, wuy = wdy / wLen;
                double wnx = -wuy, wny = wux;

                double sideSign = (((ox - wx1) * wnx + (oy - wy1) * wny) >= 0.0) ? 1.0 : -1.0;
                double swx1 = wx1 + wnx * halfBar * sideSign;
                double swy1 = wy1 + wny * halfBar * sideSign;
                double swx2 = wx2 + wnx * halfBar * sideSign;
                double swy2 = wy2 + wny * halfBar * sideSign;

                double rdx = swx2 - swx1, rdy = swy2 - swy1;
                double denom = ux * rdy - uy * rdx;
                if (Math.abs(denom) < 1e-6) continue;

                double qpx = swx1 - ox, qpy = swy1 - oy;
                double tRay = (qpx * rdy - qpy * rdx) / denom;
                double uSeg = (qpx * uy - qpy * ux) / denom;

                if (uSeg >= -0.01 && uSeg <= 1.01) {
                    double dot = clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0);
                    double ang = Math.toDegrees(Math.acos(dot));
                    if (ang < 5.0) ang = 90.0;

                    if (tRay > 0.0 && tRay < bestPos) {
                        bestPos = tRay;
                        angPosDeg = ang;
                    } else if (tRay < 0.0 && (-tRay) < bestNeg) {
                        bestNeg = -tRay;
                        angNegDeg = ang;
                    }
                }
            }
        }

        double[] clipped = clipSegmentToBox(
                anchorX - ux * bestNeg, anchorY - uy * bestNeg,
                anchorX + ux * bestPos, anchorY + uy * bestPos,
                -hw + halfBar * 0.5, hw - halfBar * 0.5,
                -hh + halfBar * 0.5, hh - halfBar * 0.5
        );
        if (clipped == null) return null;

        double sx = clipped[0], sy = clipped[1], ex = clipped[2], ey = clipped[3];
        double finalNeg = Math.max(0.0, (anchorX - sx) * ux + (anchorY - sy) * uy);
        double finalPos = Math.max(0.0, (ex - anchorX) * ux + (ey - anchorY) * uy);
        return new double[]{finalNeg, finalPos, angNegDeg, angPosDeg};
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
            if (Math.hypot(px - cx, py - cy) < effPad) {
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
        m.cutList.add(new ProjectModel.CutPiece(
                "Interior", m.infillProfileName, 1, len, desc, 0, 0, 0, 0
        ));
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
                m.innerSegments.add(new ProjectModel.CutPiece(
                        "Interior", m.infillProfileName, 1, radiusIn, desc, 0, 0, tx, ty
                ));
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

    private static double[] computeConnectedSpanBounds(double seedX, double seedY,
                                                         double hw, double hh,
                                                         double ux, double uy,
                                                         double nx, double ny,
                                                         List<double[]> walls, double effHalfBar) {
        int cols = 100, rows = 100;
        double w = Math.max(1.0, hw * 2.0);
        double h = Math.max(1.0, hh * 2.0);
        double cw = w / cols;
        double ch = h / rows;

        boolean[][] blocked = new boolean[cols][rows];
        boolean[][] visited = new boolean[cols][rows];

        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                double px = -hw + (i + 0.5) * cw;
                double py = -hh + (j + 0.5) * ch;
                if (hitsWallSegments(px, py, walls, Math.max(0.25, effHalfBar * 0.75))) {
                    blocked[i][j] = true;
                }
            }
        }

        int si = (int) clamp(Math.floor(((seedX + hw) / w) * cols), 0, cols - 1);
        int sj = (int) clamp(Math.floor(((seedY + hh) / h) * rows), 0, rows - 1);

        if (blocked[si][sj]) {
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < cols; i++) {
                for (int j = 0; j < rows; j++) {
                    if (!blocked[i][j]) {
                        double px = -hw + (i + 0.5) * cw;
                        double py = -hh + (j + 0.5) * ch;
                        double d = Math.hypot(px - seedX, py - seedY);
                        if (d < bestDist) {
                            bestDist = d;
                            si = i;
                            sj = j;
                        }
                    }
                }
            }
        }

        int[] qI = new int[cols * rows];
        int[] qJ = new int[cols * rows];
        int[] dI = {-1, 1, 0, 0};
        int[] dJ = {0, 0, -1, 1};
        int head = 0, tail = 0;

        visited[si][sj] = true;
        qI[tail] = si;
        qJ[tail++] = sj;

        while (head < tail) {
            int ci = qI[head];
            int cj = qJ[head++];
            for (int k = 0; k < 4; k++) {
                int ni = ci + dI[k];
                int nj = cj + dJ[k];
                if (ni >= 0 && ni < cols && nj >= 0 && nj < rows && !visited[ni][nj] && !blocked[ni][nj]) {
                    visited[ni][nj] = true;
                    qI[tail] = ni;
                    qJ[tail++] = nj;
                }
            }
        }

        double rawMin = Double.MAX_VALUE;
        double rawMax = -Double.MAX_VALUE;
        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                if (visited[i][j]) {
                    double px = -hw + (i + 0.5) * cw;
                    double py = -hh + (j + 0.5) * ch;
                    double proj = nx * px + ny * py;
                    if (proj < rawMin) rawMin = proj;
                    if (proj > rawMax) rawMax = proj;
                }
            }
        }

        if (rawMin >= rawMax) {
            double p = nx * seedX + ny * seedY;
            return new double[]{p - effHalfBar - 1.0, p + effHalfBar + 1.0};
        }

        double pad = Math.min(effHalfBar * 0.5, (rawMax - rawMin) * 0.1);
        double minProj = rawMin + pad;
        double maxProj = rawMax - pad;
        if (maxProj <= minProj) {
            return new double[]{rawMin, rawMax};
        }
        return new double[]{minProj, maxProj};
    }

    private static double[] findConnectedPointAlongBar(double baseX, double baseY,
                                                       double ux, double uy,
                                                       double seedX, double seedY,
                                                       double hw, double hh,
                                                       List<double[]> walls, double effHalfBar) {
        double maxSpan = Math.hypot(hw * 2.0, hh * 2.0);
        double[] best = null;
        double bestDist = Double.MAX_VALUE;

        for (double t = -maxSpan; t <= maxSpan; t += 0.25) {
            double cx = baseX + ux * t;
            double cy = baseY + uy * t;
            if (cx < -hw + 0.05 || cx > hw - 0.05 || cy < -hh + 0.05 || cy > hh - 0.05) continue;
            if (hitsWallSegments(cx, cy, walls, Math.max(0.25, effHalfBar * 0.5))) continue;

            double d = Math.hypot(cx - seedX, cy - seedY);
            if (d < bestDist) {
                bestDist = d;
                best = new double[]{cx, cy};
            }
        }
        return best;
    }
}
