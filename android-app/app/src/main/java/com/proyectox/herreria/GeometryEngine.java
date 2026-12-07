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

        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        int totalPiecesAdded = 0;
        double lastGap = 0.0;

        for (int idx = 0; idx < m.customStrokes.size(); idx++) {
            ProjectModel.CustomStroke stroke = m.customStrokes.get(idx);
            if (stroke.pointsCm.size() < 2) continue;

            double[] p0 = stroke.pointsCm.get(0);
            double[] p1 = stroke.pointsCm.get(stroke.pointsCm.size() - 1);
            double sx0 = clamp(p0[0], -hw + 0.1, hw - 0.1);
            double sy0 = clamp(p0[1], -hh + 0.1, hh - 0.1);
            double sx1 = clamp(p1[0], -hw + 0.1, hw - 0.1);
            double sy1 = clamp(p1[1], -hh + 0.1, hh - 0.1);

            double dx = sx1 - sx0;
            double dy = sy1 - sy0;
            if (Math.hypot(dx, dy) < 0.5) continue;

            double sMidX = clamp((sx0 + sx1) / 2.0, -hw + 0.1, hw - 0.1);
            double sMidY = clamp((sy0 + sy1) / 2.0, -hh + 0.1, hh - 0.1);

            // Compartimento cerrado donde cae el trazo
            double[] box = resolveMiniFrame(sx0, sy0, sx1, sy1, sMidX, sMidY, hw, hh, frozenWalls, halfBar);
            double bLeft = box[0];
            double bRight = box[1];
            double bBottom = box[2];
            double bTop = box[3];

            double bW = Math.max(2.0, bRight - bLeft);
            double bH = Math.max(2.0, bTop - bBottom);
            double bCx = (bLeft + bRight) / 2.0;
            double bCy = (bBottom + bTop) / 2.0;

            double drawnDeg = Math.toDegrees(Math.atan2(dy, dx));
            double snappedDeg = snapToNearest45(drawnDeg);
            boolean isStraight = (Math.abs(snappedDeg % 90.0) < 1.0);

            double finalDeg = snappedDeg + stroke.angleOffsetDeg + m.brushTiltAdjustDeg;
            double rad = Math.toRadians(finalDeg);

            double ux = Math.cos(rad);
            double uy = Math.sin(rad);
            double nx = -uy;
            double ny = ux;

            int copies = Math.max(1, stroke.copies);
            double distBottom = bBottom;
            double distTop = bTop;
            double distLeft = bLeft;
            double distRight = bRight;

            // Si el trazo es horizontal (o casi horizontal), acotar rango vertical local en sMidX
            if (Math.abs(uy) < 0.25 && !frozenWalls.isEmpty()) {
                double locB = bBottom;
                double locT = bTop;
                for (ProjectModel.CutPiece w : frozenWalls) {
                    double wMinX = Math.min(w.x1, w.x2) - halfBar;
                    double wMaxX = Math.max(w.x1, w.x2) + halfBar;
                    if (sMidX >= wMinX && sMidX <= wMaxX) {
                        double wy;
                        if (Math.abs(w.x2 - w.x1) < 1e-4) {
                            continue;
                        } else {
                            double t = (sMidX - w.x1) / (w.x2 - w.x1);
                            t = Math.max(0.0, Math.min(1.0, t));
                            wy = w.y1 + t * (w.y2 - w.y1);
                        }
                        if (wy <= sMidY + 0.25 && wy + halfBar > locB) locB = wy + halfBar;
                        if (wy > sMidY - 0.25 && wy - halfBar < locT) locT = wy - halfBar;
                    }
                }
                if (locT - locB >= 1.0) {
                    distBottom = locB;
                    distTop = locT;
                }
            }

            double dW = Math.max(2.0, distRight - distLeft);
            double dH = Math.max(2.0, distTop - distBottom);
            double dCx = (distLeft + distRight) / 2.0;
            double dCy = (distBottom + distTop) / 2.0;

            double spanAlongNormal = Math.abs(nx) * dW + Math.abs(ny) * dH;
            double step = spanAlongNormal / (copies + 1.0);

            double effectiveClearSpan = isStraight ? spanAlongNormal : Math.min(bW, bH) * Math.sqrt(2.0);
            lastGap = Math.max(0.0, (effectiveClearSpan - copies * barW) / (copies + 1.0));

            double degAxis = Math.abs(finalDeg) % 90.0;
            double sawDeg = Math.abs(90.0 - degAxis);
            String modeLabel = isStraight ? "Recta" : "Diagonal";
            String desc = String.format(Locale.US,
                    "Ext. A: %.1f° tubo (%.1f° tronz.) | Ext. B: %.1f° tubo (%.1f° tronz.) [%s #%d]",
                    degAxis, sawDeg, degAxis, sawDeg, modeLabel, idx + 1);

            // Desplazamiento del punto medio del trazo dentro del mini-marco sobre el eje normal
            double clampedMidX = clamp(sMidX, bLeft + 0.2, bRight - 0.2);
            double clampedMidY = clamp(sMidY, bBottom + 0.2, bTop - 0.2);
            double userNormalOffset = (clampedMidX - bCx) * nx + (clampedMidY - bCy) * ny;
            double maxNormalOffset = Math.max(0.0, spanAlongNormal / 2.0 - barW);
            userNormalOffset = clamp(userNormalOffset, -maxNormalOffset, maxNormalOffset);

            double rayLen = Math.hypot(bW, bH) * 2.0;
            List<ProjectModel.CutPiece> strokeGenerated = new ArrayList<>();

            double minClearCm = 1.0;

            // Determinar rango real de la celda conectada donde cae (sMidX, sMidY)
            double[] cellRange = computeConnectedCellNormalRange(
                    sMidX, sMidY, bLeft, bRight, bBottom, bTop, nx, ny, false, frozenWalls, halfBar
            );
            double minCellProj = cellRange[0];
            double maxCellProj = cellRange[1];
            double rawCellSpan = Math.max(1.0, maxCellProj - minCellProj);

            // Si es barra recta en sub-espacio sin diagonal cruzando, usar el rango del sub-marco;
            // si hay diagonal o obstáculo en frozenWalls, acotar al hueco real de la celda
            boolean hasDiagonalWall = false;
            for (ProjectModel.CutPiece w : frozenWalls) {
                double wdx = Math.abs(w.x2 - w.x1);
                double wdy = Math.abs(w.y2 - w.y1);
                if (wdx > 2.0 && wdy > 2.0) {
                    hasDiagonalWall = true;
                    break;
                }
            }

            double activeClearSpan;
            double centerProj;
            if (isStraight && !hasDiagonalWall) {
                double proj1 = nx * distLeft + ny * distBottom;
                double proj2 = nx * distRight + ny * distBottom;
                double proj3 = nx * distRight + ny * distTop;
                double proj4 = nx * distLeft + ny * distTop;
                double minP = Math.min(Math.min(proj1, proj2), Math.min(proj3, proj4));
                double maxP = Math.max(Math.max(proj1, proj2), Math.max(proj3, proj4));
                activeClearSpan = Math.max(1.0, maxP - minP);
                centerProj = (minP + maxP) / 2.0;
            } else {
                activeClearSpan = rawCellSpan;
                centerProj = (minCellProj + maxCellProj) / 2.0;
            }

            // Límite estricto: detener aumento si se llega a 1.0 cm entre postes
            // o si ya no cabe otro poste más con su separación mínima (lo que pase primero)
            int maxByClearGap = (int) Math.floor((activeClearSpan - minClearCm) / (barW + minClearCm));
            maxByClearGap = Math.max(1, maxByClearGap);

            int allowedCopies = Math.min(copies, maxByClearGap);
            boolean hitCapacityLimit = (copies > allowedCopies)
                    || ((activeClearSpan - allowedCopies * barW) < (barW + minClearCm));

            double usableLocalSpan = Math.max(1.0, activeClearSpan - barW);
            double activeStep = (allowedCopies > 1) ? (usableLocalSpan / (allowedCopies + 1.0)) : 0.0;

            if (allowedCopies > 1) {
                double rawGap = (activeClearSpan - allowedCopies * barW) / (allowedCopies + 1.0);
                lastGap = Math.max(minClearCm, rawGap);
            } else {
                lastGap = Math.max(0.0, activeClearSpan - barW);
            }

            for (int c = 1; c <= allowedCopies; c++) {
                if (stroke.skippedIndices.contains(c)) continue;

                double centeredIdx = c - (allowedCopies + 1.0) / 2.0;
                double targetProj = (allowedCopies == 1)
                        ? centerProj
                        : (centerProj + centeredIdx * activeStep);
                double currentProj = nx * bCx + ny * bCy;
                double deltaProj = targetProj - currentProj;

                double anchorX = clamp(bCx + nx * deltaProj, bLeft + 0.05, bRight - 0.05);
                double anchorY = clamp(bCy + ny * deltaProj, bBottom + 0.05, bTop - 0.05);

                double[] seg = clipSegmentToBox(
                        anchorX - ux * rayLen, anchorY - uy * rayLen,
                        anchorX + ux * rayLen, anchorY + uy * rayLen,
                        bLeft, bRight, bBottom, bTop
                );

                if (seg == null) {
                    double cpx = clamp(anchorX, bLeft, bRight);
                    double cpy = clamp(anchorY, bBottom, bTop);
                    seg = clipSegmentToBox(
                            cpx - ux * rayLen, cpy - uy * rayLen,
                            cpx + ux * rayLen, cpy + uy * rayLen,
                            bLeft, bRight, bBottom, bTop
                    );
                }

                if (seg != null) {
                    double sx = clamp(seg[0], bLeft, bRight);
                    double sy = clamp(seg[1], bBottom, bTop);
                    double ex = clamp(seg[2], bLeft, bRight);
                    double ey = clamp(seg[3], bBottom, bTop);

                    double maxPosT = Math.hypot(ex - anchorX, ey - anchorY);
                    double maxNegT = Math.hypot(anchorX - sx, anchorY - sy);
                    for (ProjectModel.CutPiece w : frozenWalls) {
                        double wx1 = w.x1, wy1 = w.y1, wx2 = w.x2, wy2 = w.y2;
                        double wdx = wx2 - wx1, wdy = wy2 - wy1;
                        double wLen = Math.hypot(wdx, wdy);
                        if (wLen < 1e-4) continue;
                        double wnx = -wdy / wLen, wny = wdx / wLen;

                        double sideSign = (((anchorX - wx1) * wnx + (anchorY - wy1) * wny) >= 0) ? 1.0 : -1.0;
                        double ox1 = wx1 + wnx * halfBar * sideSign;
                        double oy1 = wy1 + wny * halfBar * sideSign;
                        double ox2 = wx2 + wnx * halfBar * sideSign;
                        double oy2 = wy2 + wny * halfBar * sideSign;

                        double rdx = ox2 - ox1, rdy = oy2 - oy1;
                        double denom = ux * rdy - uy * rdx;
                        if (Math.abs(denom) > 1e-6) {
                            double qpx = ox1 - anchorX, qpy = oy1 - anchorY;
                            double tRay = (qpx * rdy - qpy * rdx) / denom;
                            double uSeg = (qpx * uy - qpy * ux) / denom;
                            if (uSeg >= -0.05 && uSeg <= 1.05) {
                                if (tRay > 0.25 && tRay < maxPosT) {
                                    maxPosT = tRay;
                                } else if (tRay < -0.25 && -tRay < maxNegT) {
                                    maxNegT = -tRay;
                                }
                            }
                        }
                    }
                    sx = clamp(anchorX - ux * maxNegT, bLeft, bRight);
                    sy = clamp(anchorY - uy * maxNegT, bBottom, bTop);
                    ex = clamp(anchorX + ux * maxPosT, bLeft, bRight);
                    ey = clamp(anchorY + uy * maxPosT, bBottom, bTop);

                    if (Math.abs(ux) < 0.25 && !frozenWalls.isEmpty()) {
                        double localBottom = bBottom;
                        double localTop = bTop;
                        double refY = clamp(sMidY, bBottom + 0.1, bTop - 0.1);
                        for (ProjectModel.CutPiece w : frozenWalls) {
                            double wMinX = Math.min(w.x1, w.x2) - halfBar;
                            double wMaxX = Math.max(w.x1, w.x2) + halfBar;
                            if (anchorX >= wMinX && anchorX <= wMaxX) {
                                double wy;
                                if (Math.abs(w.x2 - w.x1) < 1e-4) {
                                    continue;
                                } else {
                                    double t = (anchorX - w.x1) / (w.x2 - w.x1);
                                    t = Math.max(0.0, Math.min(1.0, t));
                                    wy = w.y1 + t * (w.y2 - w.y1);
                                }
                                if (wy <= refY + 0.25 && wy + halfBar > localBottom) {
                                    localBottom = wy + halfBar;
                                }
                                if (wy > refY - 0.25 && wy - halfBar < localTop) {
                                    localTop = wy - halfBar;
                                }
                            }
                        }
                        if (localTop - localBottom >= 1.0) {
                            sy = clamp(sy, localBottom, localTop);
                            ey = clamp(ey, localBottom, localTop);
                            double minY = Math.min(sy, ey);
                            double maxY = Math.max(sy, ey);
                            if (maxY - minY >= 0.5) {
                                sy = minY;
                                ey = maxY;
                            }
                        }
                    }

                    double realLen = Math.hypot(ex - sx, ey - sy);
                    if (realLen >= 0.5) {
                        double drawSx = sx;
                        double drawSy = sy;
                        double drawEx = ex;
                        double drawEy = ey;

                        // Ocultar corte recto cuando una barra horizontal se une a un poste/pared vertical
                        // o en diagonales/tramos cortos: meter levemente detrás del encuentro sin alterar realLen
                        boolean isHorizontalBar = (Math.abs(uy) < 0.25);
                        boolean isShortHorizontalOrDiag = (!isStraight) || (isHorizontalBar && realLen < Math.min(bW, bH) * 0.95);
                        if (isShortHorizontalOrDiag) {
                            double tuck = isHorizontalBar ? Math.min(halfBar * 1.25, 2.0) : Math.min(halfBar * 1.15, 1.5);
                            double candSx = clamp(sx - ux * tuck, -hw, hw);
                            double candSy = clamp(sy - uy * tuck, -hh, hh);
                            double candEx = clamp(ex + ux * tuck, -hw, hw);
                            double candEy = clamp(ey + uy * tuck, -hh, hh);
                            if (Math.hypot(candEx - candSx, candEy - candSy) >= realLen) {
                                drawSx = candSx;
                                drawSy = candSy;
                                drawEx = candEx;
                                drawEy = candEy;
                            }
                        }

                        ProjectModel.CutPiece created = addPiece(m, idx, c, realLen, desc, drawSx, drawSy, drawEx, drawEy);
                        strokeGenerated.add(created);
                        totalPiecesAdded++;
                    }
                }
            }

            // Sincronizar la cantidad efectiva si el espacio o el mínimo de 1.0 cm limitó las piezas
            if (!strokeGenerated.isEmpty() && stroke.copies > strokeGenerated.size()) {
                stroke.copies = strokeGenerated.size();
            }
            if (hitCapacityLimit && !strokeGenerated.isEmpty()) {
                stroke.copies = strokeGenerated.size();
            }

            frozenWalls.addAll(strokeGenerated);
        }

        if (totalPiecesAdded > 0) {
            m.clearSpacingCm = lastGap;
            int activeIdx = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size())
                    ? m.activeStrokeIndex : m.customStrokes.size() - 1;
            ProjectModel.CustomStroke act = m.customStrokes.get(activeIdx);
            m.spacingAdvisory = String.format(Locale.US,
                    "Grupo #%d: %d pz | Ángulo %+.0f° | Luz libre: %s (%d pz activas).",
                    activeIdx + 1, act.copies, act.angleOffsetDeg,
                    LocalizationHelper.formatShortLength(Math.max(0.0, lastGap), m.unitSystem),
                    totalPiecesAdded);
        }
    }

    private static double[] resolveMiniFrame(double x0, double y0, double x1, double y1,
                                             double mx, double my, double hw, double hh,
                                             List<ProjectModel.CutPiece> walls, double halfBar) {
        double[] bMid = computeSubFrameBounds(mx, my, hw, hh, walls, halfBar);
        double[] b0 = computeSubFrameBounds(x0, y0, hw, hh, walls, halfBar);
        double[] b1 = computeSubFrameBounds(x1, y1, hw, hh, walls, halfBar);

        boolean same0 = Math.abs(b0[0] - bMid[0]) < 0.5 && Math.abs(b0[1] - bMid[1]) < 0.5
                && Math.abs(b0[2] - bMid[2]) < 0.5 && Math.abs(b0[3] - bMid[3]) < 0.5;
        boolean same1 = Math.abs(b1[0] - bMid[0]) < 0.5 && Math.abs(b1[1] - bMid[1]) < 0.5
                && Math.abs(b1[2] - bMid[2]) < 0.5 && Math.abs(b1[3] - bMid[3]) < 0.5;

        if (same0 && same1) {
            return bMid;
        }
        return bMid;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double[] computeSubFrameBounds(double mx, double my, double hw, double hh,
                                                    List<ProjectModel.CutPiece> bars, double halfBar) {
        double left = -hw;
        double right = hw;
        double bottom = -hh;
        double top = hh;

        for (ProjectModel.CutPiece b : bars) {
            double bxMin = Math.min(b.x1, b.x2);
            double bxMax = Math.max(b.x1, b.x2);
            double byMin = Math.min(b.y1, b.y2);
            double byMax = Math.max(b.y1, b.y2);

            if (Math.abs(b.x2 - b.x1) < 1.5 && (byMax - byMin) > 4.0) {
                double bx = (b.x1 + b.x2) / 2.0;
                if (my >= byMin - halfBar * 2.0 && my <= byMax + halfBar * 2.0) {
                    if (bx <= mx && bx + halfBar > left) left = bx + halfBar;
                    if (bx > mx && bx - halfBar < right) right = bx - halfBar;
                }
            }

            if (Math.abs(b.y2 - b.y1) < 1.5 && (bxMax - bxMin) > 4.0) {
                double by = (b.y1 + b.y2) / 2.0;
                if (mx >= bxMin - halfBar * 2.0 && mx <= bxMax + halfBar * 2.0) {
                    if (by <= my && by + halfBar > bottom) bottom = by + halfBar;
                    if (by > my && by - halfBar < top) top = by - halfBar;
                }
            }
        }

        if (right - left < 2.0) {
            left = -hw;
            right = hw;
        }
        if (top - bottom < 2.0) {
            bottom = -hh;
            top = hh;
        }
        return new double[]{left, right, bottom, top};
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


    private static double[] computeConnectedCellNormalRange(
            double seedX, double seedY,
            double bLeft, double bRight, double bBottom, double bTop,
            double nx, double ny, boolean isStraight,
            List<ProjectModel.CutPiece> walls, double halfBar) {

        double pad = halfBar + 0.15;
        double safeLeft = bLeft + halfBar;
        double safeRight = bRight - halfBar;
        double safeBottom = bBottom + halfBar;
        double safeTop = bTop - halfBar;

        if (safeRight <= safeLeft) {
            safeLeft = bLeft;
            safeRight = bRight;
        }
        if (safeTop <= safeBottom) {
            safeBottom = bBottom;
            safeTop = bTop;
        }

        // Para barras rectas (verticales u horizontales), el rango transversal abarca todo el sub-marco
        // y sus extremos luego se recortan contra las diagonales existentes
        if (isStraight) {
            double p1 = nx * safeLeft + ny * safeBottom;
            double p2 = nx * safeRight + ny * safeBottom;
            double p3 = nx * safeRight + ny * safeTop;
            double p4 = nx * safeLeft + ny * safeTop;
            double minP = Math.min(Math.min(p1, p2), Math.min(p3, p4));
            double maxP = Math.max(Math.max(p1, p2), Math.max(p3, p4));
            return new double[]{minP, maxP};
        }

        // Para diagonales: flood-fill sobre una rejilla dentro del sub-marco sin cruzar paredes/diagonales
        int cols = 28;
        int rows = 28;
        double w = safeRight - safeLeft;
        double h = safeTop - safeBottom;
        if (w < 0.5 || h < 0.5) {
            double p = nx * seedX + ny * seedY;
            return new double[]{p - 1.0, p + 1.0};
        }

        boolean[][] blocked = new boolean[cols][rows];
        boolean[][] visited = new boolean[cols][rows];

        for (int i = 0; i < cols; i++) {
            double px = safeLeft + (i + 0.5) * (w / cols);
            for (int j = 0; j < rows; j++) {
                double py = safeBottom + (j + 0.5) * (h / rows);
                if (hitsWallPoint(px, py, walls, halfBar * 0.9)) {
                    blocked[i][j] = true;
                }
            }
        }

        int seedI = (int) clamp(Math.floor(((seedX - safeLeft) / w) * cols), 0, cols - 1);
        int seedJ = (int) clamp(Math.floor(((seedY - safeBottom) / h) * rows), 0, rows - 1);

        // Si el punto semilla cayó justo encima de una pared, buscar la celda libre más cercana
        if (blocked[seedI][seedJ]) {
            double bestDist = Double.MAX_VALUE;
            int bestI = seedI, bestJ = seedJ;
            for (int i = 0; i < cols; i++) {
                double px = safeLeft + (i + 0.5) * (w / cols);
                for (int j = 0; j < rows; j++) {
                    if (!blocked[i][j]) {
                        double py = safeBottom + (j + 0.5) * (h / rows);
                        double d = Math.hypot(px - seedX, py - seedY);
                        if (d < bestDist) {
                            bestDist = d;
                            bestI = i;
                            bestJ = j;
                        }
                    }
                }
            }
            seedI = bestI;
            seedJ = bestJ;
        }

        int[] qI = new int[cols * rows];
        int[] qJ = new int[cols * rows];
        int head = 0, tail = 0;
        visited[seedI][seedJ] = true;
        qI[tail] = seedI;
        qJ[tail] = seedJ;
        tail++;

        double minProj = Double.MAX_VALUE;
        double maxProj = -Double.MAX_VALUE;
        int[] dI = {-1, 1, 0, 0};
        int[] dJ = {0, 0, -1, 1};

        while (head < tail) {
            int ci = qI[head];
            int cj = qJ[head];
            head++;

            double px = safeLeft + (ci + 0.5) * (w / cols);
            double py = safeBottom + (cj + 0.5) * (h / rows);
            double proj = nx * px + ny * py;
            if (proj < minProj) minProj = proj;
            if (proj > maxProj) maxProj = proj;

            for (int k = 0; k < 4; k++) {
                int ni = ci + dI[k];
                int nj = cj + dJ[k];
                if (ni >= 0 && ni < cols && nj >= 0 && nj < rows && !visited[ni][nj] && !blocked[ni][nj]) {
                    visited[ni][nj] = true;
                    qI[tail] = ni;
                    qJ[tail] = nj;
                    tail++;
                }
            }
        }

        if (minProj > maxProj) {
            double p = nx * seedX + ny * seedY;
            return new double[]{p - 1.0, p + 1.0};
        }
        return new double[]{minProj, maxProj};
    }

    private static boolean hitsWallPoint(double px, double py, List<ProjectModel.CutPiece> walls, double halfBar) {
        if (walls == null || walls.isEmpty()) return false;
        double pad = halfBar + 0.25;
        for (ProjectModel.CutPiece w : walls) {
            double x1 = w.x1, y1 = w.y1, x2 = w.x2, y2 = w.y2;
            double dx = x2 - x1, dy = y2 - y1;
            double lenSq = dx * dx + dy * dy;
            if (lenSq < 1e-6) continue;
            double t = ((px - x1) * dx + (py - y1) * dy) / lenSq;
            t = Math.max(0.0, Math.min(1.0, t));
            double cx = x1 + t * dx;
            double cy = y1 + t * dy;
            if (Math.hypot(px - cx, py - cy) <= pad) {
                return true;
            }
        }
        return false;
    }
}
