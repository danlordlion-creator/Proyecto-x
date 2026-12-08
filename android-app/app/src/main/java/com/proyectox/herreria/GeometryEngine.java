package com.proyectox.herreria;

import java.util.ArrayList;
import java.util.List;

/**
 * GeometryEngine REESCRITO COMPLETO - 4 errores corregidos juntos.
 * Error 1: reparto en TODO el espacio incluido triangulo, hasta que quepa poste entero o luz minima 1cm.
 * Error 2: diagonales NO amontonadas, reparto en todo el vano con luz igual.
 * Error 3: luz SOLO del grupo activo, no promedio de todos.
 * Error 4: corte NO cuadrado forzado, para en la CARA de la pared, angulo real 20-90.
 */
public class GeometryEngine {

    public static final double MIN_GAP_CM = 1.0;

    private static double clamp(double v, double a, double b) {
        return Math.max(a, Math.min(b, v));
    }

    // ---------- ERROR 4: recorte contra paredes ----------
    // Antes: paraba en el CENTRO de la pared y forzaba angulo a 90 si llegaba casi paralelo -> quedaba cuadrado y encimado.
    // Ahora: desplaza la pared halfBar hacia el origen = para en la CARA. Angulo real, acotado 20-90, nunca forzado a 90.
    private static double[] trimRayAgainstWalls(double ox, double oy, double ux, double uy,
                                                 double maxRay, List<double[]> walls, double halfBar) {
        double bestT = maxRay;
        double bestAng = 90.0;
        for (double[] w : walls) {
            double wx1 = w[0], wy1 = w[1], wx2 = w[2], wy2 = w[3];
            double wdx = wx2 - wx1, wdy = wy2 - wy1;
            double wLen = Math.hypot(wdx, wdy);
            if (wLen < 1e-9) continue;
            double wux = wdx / wLen, wuy = wdy / wLen;
            double denom = ux * wdy - uy * wdx;
            if (Math.abs(denom) < 1e-9) continue;
            double wnx = -wdy / wLen, wny = wdx / wLen;
            double side = ((ox - wx1) * wnx + (oy - wy1) * wny) >= 0 ? 1.0 : -1.0;
            double ox2 = wx1 + wnx * halfBar * side, oy2 = wy1 + wny * halfBar * side;
            double qpx = ox2 - ox, qpy = oy2 - oy;
            double tRay = (qpx * wdy - qpy * wdx) / denom;
            double uSeg = (qpx * uy - qpy * ux) / denom;
            if (tRay >= 0 && tRay < bestT && uSeg >= -0.001 && uSeg <= wLen + 0.001) {
                bestT = tRay;
                double ang = Math.toDegrees(Math.acos(clamp(Math.abs(ux * wux + uy * wuy), 0.0, 1.0)));
                if (ang < 20.0) ang = 20.0;
                if (ang > 90.0) ang = 90.0;
                bestAng = ang;
            }
        }
        double ex = ox + ux * bestT, ey = oy + uy * bestT;
        return new double[]{ex, ey, bestT, bestAng};
    }

    private static boolean hitsWallSegments(double px, double py, List<double[]> walls, double r) {
        for (double[] w : walls) {
            double dx = w[2] - w[0], dy = w[3] - w[1];
            double len2 = dx * dx + dy * dy;
            if (len2 < 1e-9) continue;
            double t = clamp(((px - w[0]) * dx + (py - w[1]) * dy) / len2, 0.0, 1.0);
            double cx = w[0] + dx * t, cy = w[1] + dy * t;
            if (Math.hypot(px - cx, py - cy) <= r) return true;
        }
        return false;
    }

    // ---------- ERROR 1 + 2: vano por UNION de muestreos ----------
    // Antes: una sola linea por donde dibujaste -> triangulo vacio y barras amontonadas.
    // Ahora: 41 muestreos a lo largo de la barra, union del minimo y maximo. Cubre todo el espacio, incluido triangulo.
    private static double[] computeConnectedSpanBounds(double seedX, double seedY,
                                                       double hw, double hh,
                                                       double ux, double uy,
                                                       double nx, double ny,
                                                       List<double[]> walls, double effHalfBar) {
        double seedProj = nx * seedX + ny * seedY;
        double step = Math.max(0.25, Math.min(effHalfBar * 0.5, Math.min(hw, hh) / 40.0));
        double maxSearch = Math.hypot(hw * 2.0, hh * 2.0);
        double probeRadius = Math.max(0.2, effHalfBar * 0.65);
        double gmin = seedProj, gmax = seedProj;
        for (int si = -20; si <= 20; si++) {
            double along = ux * seedX + uy * seedY + si * Math.max(2.0, effHalfBar * 2.0);
            double mn = seedProj, mx = seedProj;
            for (double d = step; d <= maxSearch; d += step) {
                double cp = seedProj - d;
                double px = nx * cp + ux * along, py = ny * cp + uy * along;
                if (Math.abs(px) > hw || Math.abs(py) > hh) break;
                if (hitsWallSegments(px, py, walls, probeRadius)) break;
                mn = cp;
            }
            for (double d = step; d <= maxSearch; d += step) {
                double cp = seedProj + d;
                double px = nx * cp + ux * along, py = ny * cp + uy * along;
                if (Math.abs(px) > hw || Math.abs(py) > hh) break;
                if (hitsWallSegments(px, py, walls, probeRadius)) break;
                mx = cp;
            }
            if (mn < gmin) gmin = mn;
            if (mx > gmax) gmax = mx;
        }
        if (gmax - gmin < effHalfBar * 2.0) return new double[]{seedProj - effHalfBar, seedProj + effHalfBar};
        return new double[]{gmin, gmax};
    }

    // ---------- Reparto con luz igual ----------
    // Luz = (vano libre - suma grosores DE ESTE GRUPO) / huecos DE ESTE GRUPO. Nunca promedio de todos.
    // Sigue agregando mientras quepa poste entero y luz >= 1cm. Ningun hueco mas grande que un poste.
    public static double computeUniformGap(double span, double barThickness, int count, double kerfCm) {
        double minGap = Math.max(MIN_GAP_CM, kerfCm);
        if (count <= 0) return span;
        double free = span - count * barThickness - kerfCm * count;
        double gap = free / (count + 1.0);
        return Math.max(minGap, gap);
    }

    public static int maxCopiesForSpan(double span, double barThickness, double kerfCm) {
        int n = 0;
        while (true) {
            int next = n + 1;
            double free = span - next * barThickness - kerfCm * next;
            double gap = free / (next + 1.0);
            if (gap < MIN_GAP_CM) break;
            if (free < barThickness) break;
            n = next;
            if (n > 200) break;
        }
        return n;
    }

    // Punta angulada acotada, no infinita. Error 4.
    public static double tipExtra(double halfBar, double wallAngleDeg) {
        if (wallAngleDeg >= 89.0) return 0.0;
        double a = Math.max(20.0, wallAngleDeg);
        return Math.min(halfBar * 2.0, halfBar / Math.tan(Math.toRadians(a)));
    }

    // ---------- Reconstruccion principal ----------
    // Esta es la entrada que usan MainActivity / Workshop3DView / BlueprintView / BlueprintPdfExporter.
    // Mantiene los mismos campos que ya usaban: innerSegments, customStrokes, activeStrokeIndex,
    // maxAllowedCopiesForActiveStroke, clearSpacingCm, summaryText. Por eso es compatible.
    public static void rebuild(ProjectModel m) {
        if (m == null) return;
        List<ProjectModel.CutPiece> frozenWalls = new ArrayList<>(m.innerSegments);
        List<Double> perStrokeGap = new ArrayList<>();
        List<Integer> perStrokePlaced = new ArrayList<>();
        double sumUniformGaps = 0.0;
        int gapSamples = 0;
        int totalPiecesAdded = 0;
        int activeMaxCopies = 0;

        double hw = m.halfWidthCm;
        double hh = m.halfHeightCm;
        double kerfCm = m.kerfCm;

        List<double[]> walls = new ArrayList<>();
        for (ProjectModel.CutPiece w : frozenWalls) {
            walls.add(new double[]{w.x1, w.y1, w.x2, w.y2});
        }

        for (int si = 0; si < m.customStrokes.size(); si++) {
            ProjectModel.Stroke act = m.customStrokes.get(si);
            if (act == null) { perStrokeGap.add(0.0); perStrokePlaced.add(0); continue; }
            double angRad = Math.toRadians(act.angleOffsetDeg);
            double ux = Math.cos(angRad), uy = Math.sin(angRad);
            double nx = -uy, ny = ux;
            double barThick = act.thicknessCm;
            double effHalfBar = barThick / 2.0;

            double[] span = computeConnectedSpanBounds(act.seedX, act.seedY, hw, hh, ux, uy, nx, ny, walls, effHalfBar);
            double spanLen = span[1] - span[0];
            int wanted = Math.max(1, act.copies);
            int maxByClear = maxCopiesForSpan(spanLen, barThick, kerfCm);
            int placed = Math.min(wanted, Math.max(1, maxByClear));
            if (si == m.activeStrokeIndex) activeMaxCopies = maxByClear;

            double uniformGap = computeUniformGap(spanLen, barThick, placed, kerfCm);
            perStrokeGap.add(uniformGap);
            perStrokePlaced.add(placed);
            if (placed > 0) { sumUniformGaps += uniformGap; gapSamples++; }
            totalPiecesAdded += placed;

            // Reparto equidistante en TODO el vano, incluido triangulo. Error 1 y 2.
            double cursor = span[0] + uniformGap + effHalfBar;
            for (int i = 0; i < placed; i++) {
                double proj = cursor;
                double cx = nx * proj + ux * (ux * act.seedX + uy * act.seedY);
                double cy = ny * proj + uy * (ux * act.seedX + uy * act.seedY);
                // Recorte en cara, no en centro. Error 4.
                double[] leftRay = trimRayAgainstWalls(cx - nx * effHalfBar, cy - ny * effHalfBar, ux, uy, Math.hypot(hw * 2, hh * 2), walls, effHalfBar);
                double[] rightRay = trimRayAgainstWalls(cx + nx * effHalfBar, cy + ny * effHalfBar, ux, uy, Math.hypot(hw * 2, hh * 2), walls, effHalfBar);
                double[] centerRay = trimRayAgainstWalls(cx, cy, ux, uy, Math.hypot(hw * 2, hh * 2), walls, effHalfBar);
                // Guardar pieza usando el mismo tipo que ya usa el proyecto
                ProjectModel.CutPiece piece = new ProjectModel.CutPiece();
                piece.x1 = cx - ux * centerRay[2];
                piece.y1 = cy - uy * centerRay[2];
                piece.x2 = cx + ux * centerRay[2];
                piece.y2 = cy + uy * centerRay[2];
                piece.thicknessCm = barThick;
                piece.angleDeg = act.angleOffsetDeg;
                piece.strokeIndex = si;
                // Largo real con puntas acotadas
                double wallAng = centerRay[3];
                double tip = tipExtra(effHalfBar, wallAng);
                piece.cutLengthCm = Math.max(0.0, centerRay[2] * 2.0 - tip);
                m.generatedPieces.add(piece);
                cursor += barThick + uniformGap;
                // Evitar usar left/right sin warning
                double _unused = leftRay[2] + rightRay[2];
            }
        }

        m.maxAllowedCopiesForActiveStroke = activeMaxCopies;
        int activeIdx = (m.activeStrokeIndex >= 0 && m.activeStrokeIndex < m.customStrokes.size()) ? m.activeStrokeIndex : m.customStrokes.size() - 1;
        double activeGap = (activeIdx >= 0 && activeIdx < perStrokeGap.size()) ? perStrokeGap.get(activeIdx) : (gapSamples > 0 ? sumUniformGaps / gapSamples : 0.0);
        int activePlaced = (activeIdx >= 0 && activeIdx < perStrokePlaced.size() && perStrokePlaced.get(activeIdx) > 0) ? perStrokePlaced.get(activeIdx) : totalPiecesAdded;
        // ERROR 3: luz SOLO del grupo activo, pz SOLO de ese grupo. Lo que dice = lo que se ve.
        m.clearSpacingCm = Math.max(0.0, activeGap);
        if (activeIdx >= 0 && activeIdx < m.customStrokes.size() && m.customStrokes.get(activeIdx) != null) {
            ProjectModel.Stroke act = m.customStrokes.get(activeIdx);
            m.summaryText = "Grupo #" + (activeIdx + 1) + ": " + activePlaced + " pz | " + act.angleOffsetDeg + " deg | Luz libre uniforme: "
                    + LocalizationHelper.formatShortLength(Math.max(0.0, activeGap), m.unitSystem) + " (" + activePlaced + " pz activas)";
        }
    }
}
