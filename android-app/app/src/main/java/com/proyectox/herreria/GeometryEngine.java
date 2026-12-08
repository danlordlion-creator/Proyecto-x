package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;

/**
 * GeometryEngine REESCRITO COMPLETO.
 * Unico punto de entrada: calculate(model) - el que usa MainActivity:491.
 * Error 1: reparto en TODO el espacio incluido triangulo, hasta poste entero o luz min 1cm.
 * Error 2: diagonales NO amontonadas, reparto en todo el vano con luz igual.
 * Error 3: luz SOLO del grupo activo, no promedio. Luz = (vano - suma grosores ESTE grupo) / huecos ESTE grupo.
 * Error 4: corte NO forzado a 90, para en la CARA de la pared, angulo real 20-90, punta acotada.
 */
public class GeometryEngine {
    public static final double MIN_GAP_CM = 1.0;

    private static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }

    // Error 4: para en CARA, no en centro. Angulo real 20-90.
    private static double[] trimRayAgainstWalls(double ox, double oy, double ux, double uy, double maxRay, List<double[]> walls, double halfBar) {
        double bestT = maxRay; double bestAng = 90.0;
        for (double[] w : walls) {
            double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
            double wdx = wx2 - wx1, wdy = wy2 - wy1;
            double wLen = Math.hypot(wdx, wdy); if (wLen < 1e-9) continue;
            double wux = wdx / wLen, wuy = wdy / wLen;
            double denom = ux * wdy - uy * wdx; if (Math.abs(denom) < 1e-9) continue;
            double wnx = -wdy / wLen, wny = wdx / wLen;
            double side = ((ox - wx1) * wnx + (oy - wy1) * wny) >= 0 ? 1.0 : -1.0;
            double ox2 = wx1 + wnx * halfBar * side, oy2 = wy1 + wny * halfBar * side;
            double qpx = ox2 - ox, qpy = oy2 - oy;
            double tRay = (qpx * wdy - qpy * wdx) / denom;
            double uSeg = (qpx * uy - qpy * ux) / denom;
            if (tRay >= 0 && tRay < bestT && uSeg >= -0.001 && uSeg <= wLen + 0.001) {
                bestT = tRay;
                double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0)));
                if (ang < 20.0) ang = 20.0; if (ang > 90.0) ang = 90.0; bestAng = ang;
            }
        }
        return new double[]{ox + ux * bestT, oy + uy * bestT, bestT, bestAng};
    }

    private static boolean hitsWallSegments(double px, double py, List<double[]> walls, double r) {
        for (double[] w : walls) {
            double dx = w[2] - w[0], dy = w[3] - w[1]; double len2 = dx * dx + dy * dy; if (len2 < 1e-9) continue;
            double t = clamp(((px - w[0]) * dx + (py - w[1]) * dy) / len2, 0.0, 1.0);
            double cx = w[0] + dx * t, cy = w[1] + dy * t;
            if (Math.hypot(px - cx, py - cy) <= r) return true;
        }
        return false;
    }

    // Error 1+2: vano por UNION de 41 muestreos, cubre triangulo.
    private static double[] computeConnectedSpanBounds(double seedX, double seedY, double hw, double hh, double ux, double uy, double nx, double ny, List<double[]> walls, double effHalfBar) {
        double seedProj = nx * seedX + ny * seedY;
        double step = Math.max(0.25, Math.min(effHalfBar * 0.5, Math.min(hw, hh) / 40.0));
        double maxSearch = Math.hypot(hw * 2.0, hh * 2.0);
        double probeRadius = Math.max(0.2, effHalfBar * 0.65);
        double gmin = seedProj, gmax = seedProj;
        for (int si = -20; si <= 20; si++) {
            double along = ux * seedX + uy * seedY + si * Math.max(2.0, effHalfBar * 2.0);
            double mn = seedProj, mx = seedProj;
            for (double d = step; d <= maxSearch; d += step) {
                double cp = seedProj - d; double px = nx * cp + ux * along, py = ny * cp + uy * along;
                if (Math.abs(px) > hw || Math.abs(py) > hh) break; if (hitsWallSegments(px, py, walls, probeRadius)) break; mn = cp;
            }
            for (double d = step; d <= maxSearch; d += step) {
                double cp = seedProj + d; double px = nx * cp + ux * along, py = ny * cp + uy * along;
                if (Math.abs(px) > hw || Math.abs(py) > hh) break; if (hitsWallSegments(px, py, walls, probeRadius)) break; mx = cp;
            }
            if (mn < gmin) gmin = mn; if (mx > gmax) gmax = mx;
        }
        if (gmax - gmin < effHalfBar * 2.0) return new double[]{seedProj - effHalfBar, seedProj + effHalfBar};
        return new double[]{gmin, gmax};
    }

    public static double computeUniformGap(double span, double barThickness, int count, double kerfCm) {
        if (count <= 0) return span;
        double free = span - count * barThickness - kerfCm * count;
        return Math.max(MIN_GAP_CM, free / (count + 1.0));
    }

    public static int maxCopiesForSpan(double span, double barThickness, double kerfCm) {
        int n = 0;
        while (n < 200) {
            int next = n + 1; double free = span - next * barThickness - kerfCm * next;
            if (free < barThickness) break; if (free / (next + 1.0) < MIN_GAP_CM) break; n = next;
        }
        return n;
    }

    public static double tipExtra(double halfBar, double wallAngleDeg) {
        if (wallAngleDeg >= 89.0) return 0.0;
        return Math.min(halfBar * 2.0, halfBar / Math.tan(Math.toRadians(Math.max(20.0, wallAngleDeg))));
    }

    private static class GenResult { double gap; int placed; int maxByClear; }

    // Genera barras paralelas en TODO el vano. Devuelve gap y placed de ESTE grupo.
    private static GenResult generateParallelBars(ProjectModel m, List<ProjectModel.CutPiece> out, List<double[]> walls,
                                                  double seedX, double seedY, double angleDeg, int wantedCopies,
                                                  double barThick, String group, int strokeIndex, List<Integer> skipped) {
        GenResult r = new GenResult();
        double hw = m.innerWidthCm / 2.0, hh = m.innerHeightCm / 2.0;
        double kerfCm = m.kerfMm / 10.0;
        double angRad = Math.toRadians(angleDeg);
        double ux = Math.cos(angRad), uy = Math.sin(angRad);
        double nx = -uy, ny = ux;
        double effHalfBar = barThick / 2.0;
        double[] span = computeConnectedSpanBounds(seedX, seedY, hw, hh, ux, uy, nx, ny, walls, effHalfBar);
        double spanLen = span[1] - span[0];
        int maxByClear = maxCopiesForSpan(spanLen, barThick, kerfCm);
        r.maxByClear = maxByClear;
        int wanted = Math.max(1, wantedCopies);
        int placed = Math.min(wanted, Math.max(1, maxByClear));
        double gap = computeUniformGap(spanLen, barThick, placed, kerfCm);
        r.gap = gap; r.placed = placed;
        double alongCenter = ux * seedX + uy * seedY;
        double cursor = span[0] + gap + effHalfBar;
        for (int i = 0; i < placed; i++) {
            int copyIdx = i;
            if (skipped != null && skipped.contains(copyIdx)) { cursor += barThick + gap; continue; }
            double proj = cursor;
            double cx = nx * proj + ux * alongCenter;
            double cy = ny * proj + uy * alongCenter;
            double maxRay = Math.hypot(hw * 2, hh * 2);
            double[] cRay = trimRayAgainstWalls(cx, cy, ux, uy, maxRay, walls, effHalfBar);
            double[] cRayBack = trimRayAgainstWalls(cx, cy, -ux, -uy, maxRay, walls, effHalfBar);
            double x1 = cx - ux * cRayBack[2], y1 = cy - uy * cRayBack[2];
            double x2 = cx + ux * cRay[2], y2 = cy + uy * cRay[2];
            double len = Math.hypot(x2 - x1, y2 - y1);
            double wallAng = Math.min(cRay[3], cRayBack[3]);
            double tip = tipExtra(effHalfBar, wallAng);
            double cutLen = Math.max(0.0, len - tip);
            String cutAngles = String.format("%.0f deg / %.0f deg", cRayBack[3], cRay[3]);
            ProjectModel.CutPiece piece = new ProjectModel.CutPiece(group, m.infillProfileName, 1, cutLen, cutAngles, x1, y1, x2, y2);
            piece.sourceStrokeIndex = strokeIndex;
            piece.generatedMemberIndex = i;
            piece.cutAngleADeg = cRayBack[3];
            piece.cutAngleBDeg = cRay[3];
            out.add(piece);
            cursor += barThick + gap;
        }
        return r;
    }

    public static void calculate(ProjectModel m) {
        if (m == null) return;
        double inToCm = 2.54;
        m.frameFaceCm = m.frameEdgeOn ? m.frameSideAIn * inToCm : m.frameSideBIn * inToCm;
        m.frameDepthCm = m.frameEdgeOn ? m.frameSideBIn * inToCm : m.frameSideAIn * inToCm;
        m.infillFaceCm = m.infillEdgeOn ? m.infillSideAIn * inToCm : m.infillSideBIn * inToCm;
        m.infillDepthCm = m.infillEdgeOn ? m.infillSideBIn * inToCm : m.infillSideAIn * inToCm;
        m.innerWidthCm = Math.max(0.0, m.widthCm - 2.0 * m.frameFaceCm);
        m.innerHeightCm = Math.max(0.0, m.heightCm - 2.0 * m.frameFaceCm);

        m.outerSegments.clear(); m.innerSegments.clear(); m.cutList.clear();
        double hwOut = m.widthCm / 2.0, hhOut = m.heightCm / 2.0;
        double hw = m.innerWidthCm / 2.0, hh = m.innerHeightCm / 2.0;
        String frameAngles = m.frameMitreCut ? "45 deg / 45 deg" : "90 deg / 90 deg";
        // Marco exterior - 4 lados
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, m.widthCm, frameAngles, -hwOut, -hhOut, hwOut, -hhOut));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, m.heightCm, frameAngles, hwOut, -hhOut, hwOut, hhOut));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, m.widthCm, frameAngles, hwOut, hhOut, -hwOut, hhOut));
        m.outerSegments.add(new ProjectModel.CutPiece("Marco", m.frameProfileName, 1, m.heightCm, frameAngles, -hwOut, hhOut, -hwOut, -hhOut));
        // Marco interior - 4 lados, son las paredes contra las que se recorta el relleno (Error 4)
        m.innerSegments.add(new ProjectModel.CutPiece("Marco interior", m.frameProfileName, 1, m.innerWidthCm, "90 deg / 90 deg", -hw, -hh, hw, -hh));
        m.innerSegments.add(new ProjectModel.CutPiece("Marco interior", m.frameProfileName, 1, m.innerHeightCm, "90 deg / 90 deg", hw, -hh, hw, hh));
        m.innerSegments.add(new ProjectModel.CutPiece("Marco interior", m.frameProfileName, 1, m.innerWidthCm, "90 deg / 90 deg", hw, hh, -hw, hh));
        m.innerSegments.add(new ProjectModel.CutPiece("Marco interior", m.frameProfileName, 1, m.innerHeightCm, "90 deg / 90 deg", -hw, hh, -hw, -hh));

        List<double[]> walls = new ArrayList<>();
        for (ProjectModel.CutPiece w : m.innerSegments) walls.add(new double[]{w.x1, w.y1, w.x2, w.y2});
        // Tambien las barras ya puestas actuan como pared para el siguiente grupo, asi no se enciman
        List<ProjectModel.CutPiece> infillPieces = new ArrayList<>();
        double barThick = m.infillFaceCm;
        double activeGap = 0.0; int activePlaced = 0; int activeMax = 40;

        if (m.infillType == ProjectModel.InfillType.NONE) {
            m.clearSpacingCm = 0.0; m.centerToCenterSpacingCm = 0.0;
        } else if (m.infillType == ProjectModel.InfillType.CUSTOM_BRUSH) {
            for (int si = 0; si < m.customStrokes.size(); si++) {
                ProjectModel.CustomStroke st = m.customStrokes.get(si);
                if (st == null || st.pointsCm.isEmpty()) continue;
                double sx = 0, sy = 0; double ex = 0, ey = 0;
                for (double[] p : st.pointsCm) { sx += p[0]; sy += p[1]; }
                sx /= st.pointsCm.size(); sy /= st.pointsCm.size();
                double[] first = st.pointsCm.get(0); double[] last = st.pointsCm.get(st.pointsCm.size() - 1);
                double baseAng = Math.toDegrees(Math.atan2(last[1] - first[1], last[0] - first[0]));
                double ang = baseAng + st.angleOffsetDeg;
                GenResult r = generateParallelBars(m, infillPieces, walls, sx, sy, ang, st.copies, barThick, "Grupo #" + (si + 1), si, st.skippedIndices);
                if (si == m.activeStrokeIndex) { activeGap = r.gap; activePlaced = r.placed; activeMax = r.maxByClear; }
                for (ProjectModel.CutPiece p : infillPieces) walls.add(new double[]{p.x1, p.y1, p.x2, p.y2});
            }
            if (m.customStrokes.isEmpty()) { activeGap = 0.0; activePlaced = 0; }
        } else {
            // Rellenos normales tambien con la misma regla de reparto total
            List<double[]> groups = new ArrayList<>();
            if (m.infillType == ProjectModel.InfillType.VERTICAL) groups.add(new double[]{0, 90, m.infillCount});
            else if (m.infillType == ProjectModel.InfillType.HORIZONTAL) groups.add(new double[]{0, 0, m.infillCount});
            else if (m.infillType == ProjectModel.InfillType.DIAGONAL) groups.add(new double[]{0, 45, m.infillCount});
            else if (m.infillType == ProjectModel.InfillType.CROSS_HV) { groups.add(new double[]{0, 90, m.infillCount}); groups.add(new double[]{0, 0, m.enableSecondDirection ? m.secondCount : m.infillCount}); }
            else if (m.infillType == ProjectModel.InfillType.CROSS_X) { groups.add(new double[]{0, 45, m.infillCount}); groups.add(new double[]{0, -45, m.infillCount}); }
            else if (m.infillType == ProjectModel.InfillType.PIZZA_RADIAL) { groups.add(new double[]{0, 0, m.infillCount}); groups.add(new double[]{0, 90, m.infillCount}); groups.add(new double[]{0, 45, m.infillCount}); groups.add(new double[]{0, -45, m.infillCount}); }
            for (int gi = 0; gi < groups.size(); gi++) {
                double[] g = groups.get(gi);
                GenResult r = generateParallelBars(m, infillPieces, walls, 0, 0, g[1], (int) g[2], barThick, "Relleno", -1, null);
                if (gi == 0) { activeGap = r.gap; activePlaced = r.placed; activeMax = r.maxByClear; }
                for (ProjectModel.CutPiece p : infillPieces) walls.add(new double[]{p.x1, p.y1, p.x2, p.y2});
            }
        }

        m.maxAllowedCopiesForActiveStroke = activeMax;
        // Error 3: luz SOLO del grupo activo
        m.clearSpacingCm = Math.max(0.0, activeGap);
        m.centerToCenterSpacingCm = m.clearSpacingCm + barThick;
        if (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size()) {
            m.spacingAdvisory = "Grupo #" + (m.activeStrokeIndex + 1) + ": " + activePlaced + " pz | Luz libre uniforme: " + String.format("%.1f cm", m.clearSpacingCm) + " (" + activePlaced + " pz activas)";
        } else if (!infillPieces.isEmpty()) {
            m.spacingAdvisory = "Relleno: " + activePlaced + " pz | Luz libre uniforme: " + String.format("%.1f cm", m.clearSpacingCm);
        } else {
            m.spacingAdvisory = "Sin relleno";
        }
        m.cornerAngleSummary = String.format("Esquina marco: %.0f deg | Corte relleno: ver lista", m.frameMitreCut ? 45.0 : 90.0);

        m.innerSegments.addAll(infillPieces);
        m.cutList.addAll(m.outerSegments);
        m.cutList.addAll(infillPieces);

        // Stock simple y compatible
        m.frameStockResult = buildStock("Marco", m.frameProfileName, m.outerSegments, m.frameStockLenM * 100.0, m.frameStockPrice);
        m.infillStockResult = buildStock("Relleno", m.infillProfileName, infillPieces, m.infillStockLenM * 100.0, m.infillStockPrice);
        double extras = m.consumablesCost + m.laborCost + m.paintCost;
        m.totalExtrasCost = extras;
        m.totalPurchaseCost = (m.frameStockResult != null ? m.frameStockResult.purchaseCost : 0) + (m.infillStockResult != null ? m.infillStockResult.purchaseCost : 0);
        m.totalProjectQuote = m.totalPurchaseCost + extras;
    }

    private static ProjectModel.StockResult buildStock(String role, String profile, List<ProjectModel.CutPiece> pieces, double stockLen, double stockPrice) {
        ProjectModel.StockResult r = new ProjectModel.StockResult();
        r.roleTitle = role; r.profileDesc = profile; r.stockLengthCm = stockLen;
        double total = 0; for (ProjectModel.CutPiece p : pieces) total += p.lengthCm * p.quantity;
        r.totalUsedNetCm = total;
        int bars = stockLen > 0 ? (int) Math.ceil(total / stockLen) : 0; if (bars < 0) bars = 0;
        r.stockBarsNeeded = bars;
        double totalStock = bars * stockLen;
        r.usableScrapCm = Math.max(0.0, totalStock - total);
        r.wasteScrapCm = 0.0;
        r.purchaseCost = bars * stockPrice;
        r.netMaterialCost = r.purchaseCost;
        r.barLayouts.add(role + ": " + bars + " barras de " + String.format("%.0f cm", stockLen));
        return r;
    }
}
